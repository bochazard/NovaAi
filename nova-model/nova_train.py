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
    print(f"Tokenizer saved: {output}.model")


def train_command(args):
    random.seed(args.seed)
    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)
    text = Path(args.data).read_text(encoding="utf-8")
    tokenizer = spm.SentencePieceProcessor(model_file=args.tokenizer)
    ids = tokenizer.encode(text, out_type=int)
    split = int(len(ids) * 0.98)
    if split <= args.context + 1 or len(ids) - split <= args.context + 1:
        raise SystemExit("Corpus too small for this context and validation split; add data or reduce --context")
    train = DataLoader(TokenStream(ids[:split], args.context), batch_size=args.batch_size, shuffle=True)
    valid = DataLoader(TokenStream(ids[split:], args.context), batch_size=args.batch_size)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    model = NovaGPT(tokenizer.get_piece_size(), args.context, args.width, args.layers, args.heads).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=0.1)
    amp = device.type == "cuda"
    scaler = torch.amp.GradScaler("cuda", enabled=amp)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    params = sum(p.numel() for p in model.parameters())
    print(f"Device={device}; parameters={params:,}; train_tokens={split:,}; validation_tokens={len(ids)-split:,}")
    step = 0
    while step < args.steps:
        for x, y in train:
            x, y = x.to(device), y.to(device)
            optimizer.zero_grad(set_to_none=True)
            with torch.autocast(device_type=device.type, dtype=torch.float16, enabled=amp):
                _, loss = model(x, y)
            scaler.scale(loss).backward()
            scaler.unscale_(optimizer)
            clip_grad_norm_(model.parameters(), 1.0)
            scaler.step(optimizer)
            scaler.update()
            step += 1
            if step == 1 or step % args.eval_every == 0 or step == args.steps:
                model.eval()
                losses = []
                with torch.no_grad():
                    for i, (vx, vy) in enumerate(valid):
                        if i == 20:
                            break
                        _, vl = model(vx.to(device), vy.to(device))
                        losses.append(vl.item())
                model.train()
                val_loss = sum(losses) / max(1, len(losses))
                print(f"step={step}/{args.steps} train_loss={loss.item():.4f} val_loss={val_loss:.4f} val_ppl={math.exp(min(val_loss,20)):.2f}")
                payload = {"step": step, "config": model.config, "model": model.state_dict(),
                           "optimizer": optimizer.state_dict(), "seed": args.seed}
                temp = out / "latest.tmp"
                torch.save(payload, temp)
                temp.replace(out / "latest.pt")
            if step >= args.steps:
                break
    print(f"Finished. Checkpoint: {out / 'latest.pt'}")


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
    tok.add_argument("--vocab-size", type=int, default=8000)
    tok.set_defaults(run=tokenizer_command)
    train = sub.add_parser("train")
    train.add_argument("--data", required=True)
    train.add_argument("--tokenizer", required=True)
    train.add_argument("--out", default="artifacts/checkpoints")
    train.add_argument("--steps", type=int, default=2000)
    train.add_argument("--batch-size", type=int, default=16)
    train.add_argument("--context", type=int, default=256)
    train.add_argument("--width", type=int, default=256)
    train.add_argument("--layers", type=int, default=6)
    train.add_argument("--heads", type=int, default=8)
    train.add_argument("--lr", type=float, default=3e-4)
    train.add_argument("--eval-every", type=int, default=100)
    train.add_argument("--seed", type=int, default=1337)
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
    if getattr(args, "steps", 1) < 1 or getattr(args, "batch_size", 1) < 1:
        parser.error("steps and batch-size must be positive")
    args.run(args)


if __name__ == "__main__":
    main()
