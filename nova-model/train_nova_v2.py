"""Train NOVA v2 from scratch or continue a NOVA v2 checkpoint.

JSONL formats:
  {"text": "plain training text"}
  {"prompt": "instruction", "response": "ideal answer"}
Only NOVA v2 checkpoints are accepted. No pretrained weights are downloaded.
"""
from __future__ import annotations

import argparse
import json
import math
import os
import random
from pathlib import Path

import sentencepiece as spm
import torch
from torch.utils.data import Dataset, DataLoader

from nova_v2 import NovaV2, NovaV2Config


class PackedTextDataset(Dataset):
    def __init__(self, files, tokenizer, context, max_records=0):
        self.samples = []
        self.context = context
        for filename in files:
            path = Path(filename)
            if path.suffix.lower() == ".jsonl":
                with path.open(encoding="utf-8") as handle:
                    for line in handle:
                        if not line.strip():
                            continue
                        item = json.loads(line)
                        if "prompt" in item and "response" in item:
                            text = "### Instruction:\n" + item["prompt"] + "\n### Response:\n" + item["response"]
                        else:
                            text = item.get("text", "")
                        ids = tokenizer.encode(text, out_type=int) + [tokenizer.eos_id()]
                        self._pack(ids, context)
                        if max_records and len(self.samples) >= max_records:
                            break
            else:
                with path.open(encoding="utf-8", errors="replace") as handle:
                    for line in handle:
                        ids = tokenizer.encode(line.strip(), out_type=int) + [tokenizer.eos_id()]
                        self._pack(ids, context)
                        if max_records and len(self.samples) >= max_records:
                            break
            if max_records and len(self.samples) >= max_records:
                break

    def _pack(self, ids, context):
        for start in range(0, len(ids) - 1, context):
            chunk = ids[start:start + context + 1]
            if len(chunk) >= 2:
                self.samples.append(torch.tensor(chunk, dtype=torch.long))

    def __len__(self):
        return len(self.samples)

    def __getitem__(self, index):
        chunk = self.samples[index]
        x = torch.zeros(self.context, dtype=torch.long)
        y = torch.full((self.context,), -100, dtype=torch.long)
        n = min(self.context, chunk.numel() - 1)
        x[:n] = chunk[:n]
        y[:n] = chunk[1:n + 1]
        return x, y


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--tokenizer", required=True)
    p.add_argument("--train", nargs="+", required=True)
    p.add_argument("--validation", nargs="*", default=[])
    p.add_argument("--output", default="nova-v2-checkpoints")
    p.add_argument("--resume", default="")
    p.add_argument("--steps", type=int, default=10000)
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

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)
        torch.backends.cuda.matmul.allow_tf32 = True

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    sp = spm.SentencePieceProcessor(model_file=args.tokenizer)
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
        if checkpoint.get("config") != cfg.__dict__ and checkpoint.get("config") != {
            "vocab_size": cfg.vocab_size, "context_length": cfg.context_length,
            "width": cfg.width, "layers": cfg.layers, "query_heads": cfg.query_heads,
            "kv_heads": cfg.kv_heads, "dropout": cfg.dropout,
            "rope_theta": cfg.rope_theta, "tie_embeddings": cfg.tie_embeddings
        }:
            raise ValueError("Checkpoint config mismatch; refusing unsafe resume.")
        model.load_state_dict(checkpoint["model"])
        optimizer.load_state_dict(checkpoint["optimizer"])
        if checkpoint.get("scaler"):
            scaler.load_state_dict(checkpoint["scaler"])
        start_step = int(checkpoint["step"])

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
                    _, loss = model(x, y)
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
        for micro in range(args.grad_accum):
            try:
                x, y = next(iterator)
            except StopIteration:
                iterator = iter(train_loader)
                x, y = next(iterator)
            x, y = x.to(device, non_blocking=True), y.to(device, non_blocking=True)
            for group in optimizer.param_groups:
                group["lr"] = lr_at(step)
            with torch.autocast(device_type=device.type, dtype=amp_dtype, enabled=use_amp):
                _, loss = model(x, y)
                loss = loss / args.grad_accum
            if not torch.isfinite(loss):
                raise FloatingPointError("Non-finite training loss; stopping instead of saving corrupt weights.")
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
            torch.save({
                "format": "nova-v2", "step": step, "config": cfg.__dict__,
                "model": model.state_dict(), "optimizer": optimizer.state_dict(),
                "scaler": scaler.state_dict(), "train_loss": running,
                "val_loss": val_loss, "seed": args.seed,
                "tokenizer_sha256": __import__("hashlib").sha256(Path(args.tokenizer).read_bytes()).hexdigest(),
            }, target)
            print(f"saved={target}", flush=True)

    print("Training finished. Run evaluation and instruction-following tests before deployment.")


if __name__ == "__main__":
    main()
