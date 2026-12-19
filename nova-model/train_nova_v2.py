"""Train NOVA v2 from scratch or continue a NOVA v2 checkpoint.

JSONL formats:
  {"text": "plain training text"}                 -> all next-token targets train
  {"prompt": "instruction", "response": "answer"} -> response-only loss (SFT)
Prompt tokens remain in the input context but are masked out of the loss.
Only NOVA v2 checkpoints are accepted. No pretrained weights are downloaded.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import random
from pathlib import Path

import sentencepiece as spm
import torch
from torch.utils.data import Dataset, DataLoader

from nova_v2 import NovaV2, NovaV2Config


def sha256_file(filename: str) -> str:
    digest = hashlib.sha256()
    with Path(filename).open("rb") as handle:
        for block in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


class PackedTextDataset(Dataset):
    """Packs records while preserving per-token loss masks across chunk boundaries."""

    def __init__(self, files, tokenizer, context, max_records=0):
        self.samples = []
        self.context = context
        self.records_seen = 0
        self.prompt_response_records = 0
        self.text_records = 0
        eos_id = tokenizer.eos_id()
        if eos_id is None or eos_id < 0:
            raise ValueError("Tokenizer must define a valid EOS token.")
        if context < 2:
            raise ValueError("Context length must be at least 2 tokens.")

        stop = False
        for filename in files:
            path = Path(filename)
            if not path.is_file():
                raise FileNotFoundError(f"Dataset file does not exist: {path}")
            if path.suffix.lower() == ".jsonl":
                with path.open(encoding="utf-8") as handle:
                    for line_number, line in enumerate(handle, 1):
                        if not line.strip():
                            continue
                        try:
                            item = json.loads(line)
                        except json.JSONDecodeError as exc:
                            raise ValueError(f"{path}:{line_number}: invalid JSON: {exc}") from exc
                        if not isinstance(item, dict):
                            raise ValueError(f"{path}:{line_number}: each JSONL record must be an object")
                        if "prompt" in item or "response" in item:
                            prompt, response = item.get("prompt"), item.get("response")
                            if not isinstance(prompt, str) or not isinstance(response, str) or not response.strip():
                                raise ValueError(f"{path}:{line_number}: prompt/response must be strings and response cannot be empty")
                            prefix = "### Instruction:\n" + prompt.strip() + "\n### Response:\n"
                            prefix_ids = tokenizer.encode(prefix, out_type=int)
                            response_ids = tokenizer.encode(response.strip(), out_type=int)
                            ids = prefix_ids + response_ids + [eos_id]
                            target_mask = [False] * len(prefix_ids) + [True] * (len(response_ids) + 1)
                            self.prompt_response_records += 1
                        else:
                            text = item.get("text")
                            if not isinstance(text, str) or not text.strip():
                                raise ValueError(f"{path}:{line_number}: expected non-empty text or prompt/response strings")
                            ids = tokenizer.encode(text.strip(), out_type=int) + [eos_id]
                            target_mask = [True] * len(ids)
                            self.text_records += 1
                        self._pack(ids, target_mask, context)
                        self.records_seen += 1
                        if max_records and self.records_seen >= max_records:
                            stop = True
                            break
            else:
                with path.open(encoding="utf-8", errors="replace") as handle:
                    for line_number, line in enumerate(handle, 1):
                        text = line.strip()
                        if not text:
                            continue
                        ids = tokenizer.encode(text, out_type=int) + [eos_id]
                        self._pack(ids, [True] * len(ids), context)
                        self.text_records += 1
                        self.records_seen += 1
                        if max_records and self.records_seen >= max_records:
                            stop = True
                            break
            if stop:
                break

    def _pack(self, ids, target_mask, context):
        # A context+1 window gives exactly context next-token targets. Windows
        # overlap by one token so the boundary transition is not discarded.
        for start in range(0, len(ids) - 1, context):
            chunk = ids[start:start + context + 1]
            mask = target_mask[start:start + context + 1]
            if len(chunk) >= 2 and any(mask[1:]):
                self.samples.append((
                    torch.tensor(chunk, dtype=torch.long),
                    torch.tensor(mask, dtype=torch.bool),
                ))

    def __len__(self):
        return len(self.samples)

    def __getitem__(self, index):
        chunk, target_mask = self.samples[index]
        x = torch.zeros(self.context, dtype=torch.long)
        y = torch.full((self.context,), -100, dtype=torch.long)
        n = min(self.context, chunk.numel() - 1)
        x[:n] = chunk[:n]
        next_tokens = chunk[1:n + 1]
        valid_targets = target_mask[1:n + 1]
        y[:n] = torch.where(valid_targets, next_tokens, -100)
        return x, y


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--tokenizer", required=True)
    p.add_argument("--train", nargs="+", required=True)
    p.add_argument("--validation", nargs="*", default=[])
    p.add_argument("--output", default="nova-v2-checkpoints")
    p.add_argument("--resume", default="")
    p.add_argument("--steps", type=int, default=10000, help="Final total optimizer step, including resumed steps.")
    p.add_argument("--batch-size", type=int, default=2)
    p.add_argument("--grad-accum", type=int, default=8)
    p.add_argument("--lr", type=float, default=2e-4)
    p.add_argument("--min-lr", type=float, default=2e-5)
    p.add_argument("--warmup", type=int, default=200)
    p.add_argument("--eval-every", type=int, default=250)
    p.add_argument("--save-every", type=int, default=500)
    p.add_argument("--context", type=int, default=1024)
    p.add_argument("--width", type=int, default=768)
    p.add_argument("--layers", type=int, default=12)
    p.add_argument("--heads", type=int, default=12)
    p.add_argument("--kv-heads", type=int, default=4)
    p.add_argument("--dropout", type=float, default=0.0)
    p.add_argument("--max-train-records", type=int, default=0)
    p.add_argument("--max-val-records", type=int, default=0)
    p.add_argument("--seed", type=int, default=1337)
    p.add_argument("--max-grad-norm", type=float, default=1.0)
    p.add_argument("--workers", type=int, default=0)
    args = p.parse_args()

    if args.steps < 1 or args.batch_size < 1 or args.grad_accum < 1:
        p.error("--steps, --batch-size, and --grad-accum must be positive")
    if args.lr <= 0 or args.min_lr < 0 or args.min_lr > args.lr:
        p.error("Learning rates must satisfy 0 <= min-lr <= lr and lr > 0")
    if args.eval_every < 1 or args.save_every < 1:
        p.error("--eval-every and --save-every must be positive")

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)
        torch.backends.cuda.matmul.allow_tf32 = True

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    sp = spm.SentencePieceProcessor(model_file=args.tokenizer)
    tokenizer_hash = sha256_file(args.tokenizer)
    cfg = NovaV2Config(
        vocab_size=sp.get_piece_size(), context_length=args.context,
        width=args.width, layers=args.layers, query_heads=args.heads,
        kv_heads=args.kv_heads, dropout=args.dropout,
    )
    cfg.validate()
    train_ds = PackedTextDataset(args.train, sp, args.context, args.max_train_records)
    if not train_ds:
        raise RuntimeError("No training samples were produced. Check dataset paths and formats.")
    val_ds = PackedTextDataset(args.validation, sp, args.context, args.max_val_records) if args.validation else None
    train_loader = DataLoader(train_ds, batch_size=args.batch_size, shuffle=True,
                              num_workers=args.workers, pin_memory=device.type == "cuda")
    val_loader = DataLoader(val_ds, batch_size=args.batch_size, shuffle=False) if val_ds and len(val_ds) else None
    print(
        f"dataset records={train_ds.records_seen} text={train_ds.text_records} "
        f"instruction={train_ds.prompt_response_records} packed_samples={len(train_ds)} "
        f"response_only_loss=enabled",
        flush=True,
    )

    model = NovaV2(cfg).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, betas=(0.9, 0.95), weight_decay=0.1)
    use_amp = device.type == "cuda"
    amp_dtype = torch.bfloat16 if use_amp and torch.cuda.is_bf16_supported() else torch.float16
    scaler = torch.amp.GradScaler("cuda", enabled=use_amp and amp_dtype == torch.float16)
    start_step = 0

    if args.resume:
        checkpoint = torch.load(args.resume, map_location="cpu", weights_only=False)
        if checkpoint.get("format") != "nova-v2":
            raise ValueError("Resume checkpoint is not a NOVA v2 checkpoint.")
        if checkpoint.get("config") != cfg.__dict__:
            raise ValueError("Checkpoint config mismatch; refusing unsafe resume.")
        saved_tokenizer_hash = checkpoint.get("tokenizer_sha256")
        if saved_tokenizer_hash and saved_tokenizer_hash != tokenizer_hash:
            raise ValueError("Tokenizer fingerprint mismatch; refusing unsafe resume.")
        model.load_state_dict(checkpoint["model"])
        if "optimizer" in checkpoint:
            optimizer.load_state_dict(checkpoint["optimizer"])
        if checkpoint.get("scaler"):
            scaler.load_state_dict(checkpoint["scaler"])
        start_step = int(checkpoint["step"])
        if args.steps <= start_step:
            raise ValueError(f"--steps ({args.steps}) must be greater than resumed step ({start_step}).")

    os.makedirs(args.output, exist_ok=True)

    def lr_at(step):
        if step < args.warmup:
            return args.lr * (step + 1) / max(1, args.warmup)
        progress = min(1.0, (step - args.warmup) / max(1, args.steps - args.warmup))
        return args.min_lr + 0.5 * (args.lr - args.min_lr) * (1 + math.cos(math.pi * progress))

    def evaluate():
        model.eval()
        losses = []
        with torch.no_grad():
            for i, (x, y) in enumerate(val_loader):
                if i >= 50:
                    break
                x, y = x.to(device), y.to(device)
                with torch.autocast(device_type=device.type, dtype=amp_dtype, enabled=use_amp):
                    _, loss = model(x, y, return_logits=False)
                if loss is not None and torch.isfinite(loss):
                    losses.append(loss.item())
        model.train()
        return sum(losses) / max(1, len(losses))

    step = start_step
    iterator = iter(train_loader)
    model.train()
    optimizer.zero_grad(set_to_none=True)
    while step < args.steps:
        running = 0.0
        for _ in range(args.grad_accum):
            try:
                x, y = next(iterator)
            except StopIteration:
                iterator = iter(train_loader)
                x, y = next(iterator)
            x, y = x.to(device, non_blocking=True), y.to(device, non_blocking=True)
            for group in optimizer.param_groups:
                group["lr"] = lr_at(step)
            with torch.autocast(device_type=device.type, dtype=amp_dtype, enabled=use_amp):
                _, loss = model(x, y, return_logits=False)
                if loss is None or not torch.isfinite(loss):
                    raise FloatingPointError("Non-finite training loss; stopping instead of saving corrupt weights.")
                loss = loss / args.grad_accum
            scaler.scale(loss).backward()
            running += loss.item()
        scaler.unscale_(optimizer)
        torch.nn.utils.clip_grad_norm_(model.parameters(), args.max_grad_norm)
        scaler.step(optimizer)
        scaler.update()
        optimizer.zero_grad(set_to_none=True)
        step += 1

        if step % 25 == 0 or step == start_step + 1:
            print(f"step={step} train_loss={running:.5f} lr={optimizer.param_groups[0]['lr']:.3g}", flush=True)

        val_loss = None
        if val_loader and step % args.eval_every == 0:
            val_loss = evaluate()
            print(f"step={step} validation_loss={val_loss:.5f}", flush=True)

        if step % args.save_every == 0 or step == args.steps:
            target = os.path.join(args.output, f"step-{step}.pt")
            temporary = target + ".tmp"
            torch.save({
                "format": "nova-v2", "step": step, "config": cfg.__dict__,
                "model": model.state_dict(), "optimizer": optimizer.state_dict(),
                "scaler": scaler.state_dict(), "train_loss": running,
                "val_loss": val_loss, "seed": args.seed,
                "tokenizer_sha256": tokenizer_hash,
                "training_records": train_ds.records_seen,
                "response_only_sft": True,
            }, temporary)
            os.replace(temporary, target)
            print(f"saved={target}", flush=True)

    print("Training finished. Run held-out evaluation and human review before deployment.")


if __name__ == "__main__":
    main()
