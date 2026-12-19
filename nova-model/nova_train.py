"""NOVA's experimental decoder-only Transformer, trained from random initialization."""
import argparse
import math
import random
from pathlib import Path

import sentencepiece as spm
import torch
from torch import nn
from torch.nn import functional as F
from torch.nn.utils import clip_grad_norm_
from torch.utils.data import DataLoader, Dataset


class CausalBlock(nn.Module):
    def __init__(self, width: int, heads: int, dropout: float, context: int):
        super().__init__()
        self.norm1 = nn.LayerNorm(width)
        self.attn = nn.MultiheadAttention(width, heads, dropout=dropout, batch_first=True)
        self.register_buffer("mask", torch.triu(torch.ones(context, context, dtype=torch.bool), 1), persistent=False)
        self.norm2 = nn.LayerNorm(width)
        self.mlp = nn.Sequential(nn.Linear(width, 4 * width), nn.GELU(),
                                 nn.Linear(4 * width, width), nn.Dropout(dropout))
        self.dropout = nn.Dropout(dropout)

    def forward(self, x):
        n = x.size(1)
        a, _ = self.attn(self.norm1(x), self.norm1(x), self.norm1(x),
                         attn_mask=self.mask[:n, :n], need_weights=False)
        x = x + self.dropout(a)
        return x + self.mlp(self.norm2(x))


class NovaGPT(nn.Module):
    """Small causal language model; all parameters start randomly initialized."""
    def __init__(self, vocab: int, context: int = 256, width: int = 256,
                 layers: int = 6, heads: int = 8, dropout: float = 0.1):
        super().__init__()
        if vocab < 16 or context < 8 or width <= 0 or layers <= 0 or heads <= 0 or width % heads:
            raise ValueError("Invalid model dimensions or vocabulary size")
        self.config = dict(vocab=vocab, context=context, width=width,
                           layers=layers, heads=heads, dropout=dropout)
        self.token = nn.Embedding(vocab, width)
        self.position = nn.Embedding(context, width)
        self.blocks = nn.ModuleList([CausalBlock(width, heads, dropout, context) for _ in range(layers)])
        self.norm = nn.LayerNorm(width)
        self.head = nn.Linear(width, vocab, bias=False)
        self.head.weight = self.token.weight
        self.apply(self._initialize)
        self.head.weight = self.token.weight

    @staticmethod
    def _initialize(module):
        if isinstance(module, (nn.Linear, nn.Embedding)):
            nn.init.normal_(module.weight, mean=0.0, std=0.02)
            if isinstance(module, nn.Linear) and module.bias is not None:
                nn.init.zeros_(module.bias)

    def forward(self, ids, targets=None):
        if ids.size(1) > self.config["context"]:
            raise ValueError("Input exceeds model context length")
        pos = torch.arange(ids.size(1), device=ids.device)
        x = self.token(ids) + self.position(pos)[None, :, :]
        for block in self.blocks:
            x = block(x)
        logits = self.head(self.norm(x))
        loss = F.cross_entropy(logits.reshape(-1, logits.size(-1)), targets.reshape(-1)) if targets is not None else None
        return logits, loss

    @torch.no_grad()
    def generate(self, ids, count=100, temperature=0.8, top_k=50):
        if temperature <= 0 or top_k < 1:
            raise ValueError("temperature must be positive and top_k at least one")
        was_training = self.training
        self.eval()
        try:
            for _ in range(count):
                logits, _ = self(ids[:, -self.config["context"]:])
                scores = logits[:, -1] / temperature
                k = min(top_k, scores.size(-1))
                threshold = torch.topk(scores, k).values[:, -1, None]
                scores = scores.masked_fill(scores < threshold, -torch.inf)
                ids = torch.cat((ids, torch.multinomial(F.softmax(scores, dim=-1), 1)), dim=1)
            return ids
        finally:
            self.train(was_training)


class TokenStream(Dataset):
    def __init__(self, ids, context):
        if len(ids) <= context + 1:
            raise ValueError(f"Need more than {context + 1} tokens, got {len(ids)}")
        self.ids = torch.tensor(ids, dtype=torch.long)
        self.context = context

    def __len__(self):
        return len(self.ids) - self.context - 1

    def __getitem__(self, index):
        chunk = self.ids[index:index + self.context + 1]
        return chunk[:-1], chunk[1:]


def tokenizer_command(args):
    source = Path(args.input)
    if not source.is_file() or source.stat().st_size == 0:
        raise SystemExit("Input corpus must exist and be non-empty")
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    spm.SentencePieceTrainer.train(
        input=str(source), model_prefix=str(output), vocab_size=args.vocab_size,
        model_type="bpe", character_coverage=0.9995, pad_id=0, unk_id=1,
        bos_id=2, eos_id=3, shuffle_input_sentence=True, hard_vocab_limit=False,
    )
    processor = spm.SentencePieceProcessor(model_file=f"{output}.model")
    print(
        f"Tokenizer saved: {output}.model | "
        f"requested_vocab={args.vocab_size:,} | actual_vocab={processor.get_piece_size():,}"
    )


def file_sha256(path: Path) -> str:
    import hashlib
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def train_command(args):
    random.seed(args.seed)
    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)

    data_path = Path(args.data)
    tokenizer_path = Path(args.tokenizer)
    if not data_path.is_file() or not tokenizer_path.is_file():
        raise SystemExit("Training corpus and tokenizer must both exist.")
    text = data_path.read_text(encoding="utf-8")
    tokenizer = spm.SentencePieceProcessor(model_file=str(tokenizer_path))
    ids = tokenizer.encode(text, out_type=int)
    split = int(len(ids) * 0.98)
    if split <= args.context + 1 or len(ids) - split <= args.context + 1:
        raise SystemExit("Corpus too small for this context and validation split; add data or reduce --context")

    train = DataLoader(TokenStream(ids[:split], args.context), batch_size=args.batch_size, shuffle=True)
    valid = DataLoader(TokenStream(ids[split:], args.context), batch_size=args.batch_size)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    config = dict(vocab=tokenizer.get_piece_size(), context=args.context, width=args.width,
                  layers=args.layers, heads=args.heads, dropout=0.1)
    model = NovaGPT(**config).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=0.1)
    amp = device.type == "cuda"
    scaler = torch.amp.GradScaler("cuda", enabled=amp)

    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    checkpoint_path = Path(args.resume) if args.resume else out / "latest.pt"
    start_step = 0
    if args.resume:
        if not checkpoint_path.is_file():
            raise SystemExit(f"Resume checkpoint not found: {checkpoint_path}")
        checkpoint = torch.load(checkpoint_path, map_location=device, weights_only=True)
        saved_config = checkpoint.get("config")
        if saved_config != config:
            raise SystemExit(
                "Resume configuration mismatch. Keep tokenizer, context, width, layers, heads, and dropout identical."
            )
        model.load_state_dict(checkpoint["model"], strict=True)
        if "optimizer" in checkpoint:
            optimizer.load_state_dict(checkpoint["optimizer"])
        if "scaler" in checkpoint and amp:
            scaler.load_state_dict(checkpoint["scaler"])
        start_step = int(checkpoint.get("step", 0))
        if start_step >= args.steps:
            raise SystemExit(
                f"Checkpoint is already at step {start_step}; --steps must be a larger final step count."
            )
        saved_data_hash = checkpoint.get("data_sha256")
        saved_tokenizer_hash = checkpoint.get("tokenizer_sha256")
        if saved_data_hash and saved_data_hash != file_sha256(data_path):
            raise SystemExit("The corpus differs from the corpus used for this checkpoint; refusing an unsafe resume.")
        if saved_tokenizer_hash and saved_tokenizer_hash != file_sha256(tokenizer_path):
            raise SystemExit("The tokenizer differs from the tokenizer used for this checkpoint; refusing an unsafe resume.")
        print(f"Resuming NOVA from step {start_step}: {checkpoint_path}")

    params = sum(p.numel() for p in model.parameters())
    print(
        f"Device={device}; parameters={params:,}; train_tokens={split:,}; "
        f"validation_tokens={len(ids)-split:,}; target_steps={args.steps}"
    )

    def save_checkpoint(step, train_loss, val_loss):
        payload = {
            "step": step,
            "config": model.config,
            "model": model.state_dict(),
            "optimizer": optimizer.state_dict(),
            "scaler": scaler.state_dict(),
            "seed": args.seed,
            "train_loss": float(train_loss),
            "val_loss": float(val_loss),
            "data_sha256": file_sha256(data_path),
            "tokenizer_sha256": file_sha256(tokenizer_path),
        }
        temp = out / "latest.tmp"
        torch.save(payload, temp)
        temp.replace(out / "latest.pt")

    step = start_step
    last_train_loss = float("nan")
    last_val_loss = float("nan")
    optimizer.zero_grad(set_to_none=True)
    while step < args.steps:
        for batch_index, (x, y) in enumerate(train):
            x, y = x.to(device), y.to(device)
            with torch.autocast(device_type=device.type, dtype=torch.float16, enabled=amp):
                _, loss = model(x, y)
                group_start = (batch_index // args.grad_accum) * args.grad_accum
                group_size = min(args.grad_accum, len(train) - group_start)
                scaled_loss = loss / group_size
            scaler.scale(scaled_loss).backward()
            last_train_loss = loss.item()

            # Accumulate micro-batches to reduce peak activation memory.
            is_last_batch = batch_index == len(train) - 1
            if (batch_index + 1) % args.grad_accum != 0 and not is_last_batch:
                continue

            scaler.unscale_(optimizer)
            clip_grad_norm_(model.parameters(), 1.0)
            scaler.step(optimizer)
            scaler.update()
            optimizer.zero_grad(set_to_none=True)
            step += 1

            if step % args.eval_every == 0 or step == args.steps:
                model.eval()
                losses = []
                with torch.no_grad():
                    for i, (vx, vy) in enumerate(valid):
                        if i == 20:
                            break
                        _, vl = model(vx.to(device), vy.to(device))
                        losses.append(vl.item())
                model.train()
                last_val_loss = sum(losses) / max(1, len(losses))
                print(
                    f"step={step}/{args.steps} train_loss={last_train_loss:.4f} "
                    f"val_loss={last_val_loss:.4f} val_ppl={math.exp(min(last_val_loss, 20)):.2f}"
                )
                save_checkpoint(step, last_train_loss, last_val_loss)

            if step >= args.steps:
                break

    if step == start_step:
        raise SystemExit("No training steps were completed.")
    print(f"Finished. Checkpoint: {out / 'latest.pt'} | final_step={step}")


def generate_command(args):
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    checkpoint = torch.load(args.checkpoint, map_location=device, weights_only=True)
    model = NovaGPT(**checkpoint["config"]).to(device)
    model.load_state_dict(checkpoint["model"])
    tokenizer = spm.SentencePieceProcessor(model_file=args.tokenizer)
    ids = tokenizer.encode(args.prompt, out_type=int) or [tokenizer.bos_id()]
    prompt = torch.tensor([ids], dtype=torch.long, device=device)
    result = model.generate(prompt, args.new_tokens, args.temperature, args.top_k)
    print(tokenizer.decode(result[0].tolist()))


def main():
    parser = argparse.ArgumentParser(description="Train NOVA's own small language model from random weights.")
    sub = parser.add_subparsers(dest="command", required=True)
    tok = sub.add_parser("tokenizer")
    tok.add_argument("--input", required=True)
    tok.add_argument("--output", required=True)
    tok.add_argument("--vocab-size", type=int, default=100000)
    tok.set_defaults(run=tokenizer_command)
    train = sub.add_parser("train")
    train.add_argument("--data", required=True)
    train.add_argument("--tokenizer", required=True)
    train.add_argument("--out", default="artifacts/checkpoints")
    train.add_argument("--steps", type=int, default=2000)
    train.add_argument("--batch-size", type=int, default=16)
    train.add_argument("--grad-accum", type=int, default=1, help="Micro-batches per optimizer step")
    train.add_argument("--context", type=int, default=256)
    train.add_argument("--width", type=int, default=256)
    train.add_argument("--layers", type=int, default=6)
    train.add_argument("--heads", type=int, default=8)
    train.add_argument("--lr", type=float, default=3e-4)
    train.add_argument("--eval-every", type=int, default=100)
    train.add_argument("--seed", type=int, default=1337)
    train.add_argument("--resume", default=None, help="Resume from a compatible latest.pt checkpoint")
    train.set_defaults(run=train_command)
    gen = sub.add_parser("generate")
    gen.add_argument("--checkpoint", required=True)
    gen.add_argument("--tokenizer", required=True)
    gen.add_argument("--prompt", required=True)
    gen.add_argument("--new-tokens", type=int, default=100)
    gen.add_argument("--temperature", type=float, default=0.8)
    gen.add_argument("--top-k", type=int, default=50)
    gen.set_defaults(run=generate_command)
    args = parser.parse_args()
    if getattr(args, "steps", 1) < 1 or getattr(args, "batch_size", 1) < 1 or getattr(args, "grad_accum", 1) < 1:
        parser.error("steps, batch-size, and grad-accum must be positive")
    args.run(args)


if __name__ == "__main__":
    main()
