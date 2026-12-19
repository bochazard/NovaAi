#!/usr/bin/env python3
"""
NOVA Auto-Train LoRA & DPO Fine-Tuning Script

Pulls scrubbed training data from your NOVA Engine backend:
  - SFT mode: GET /api/engine/autotrain/export?format=messages (trl SFTTrainer)
  - DPO mode: GET /api/engine/autotrain/export?format=dpo      (trl DPOTrainer)
or reads a local JSONL file, then fine-tunes an open-weight model with LoRA.

Install dependencies on your GPU machine / Colab:
  pip install torch transformers datasets peft trl accelerate

Examples:
  export NOVA_BACKEND_URL="https://your-nova-engine.example.com"
  export NOVA_SESSION_TOKEN="your-session-token"
  python train/auto_train_lora.py --mode sft --base-model Qwen/Qwen2.5-1.5B-Instruct --output-dir ./nova-lora-out
  python train/auto_train_lora.py --mode dpo --base-model ./nova-lora-out --output-dir ./nova-dpo-out
  python train/auto_train_lora.py --auto-loop --interval-minutes 60 --keep-versions 3
"""

import argparse
import json
import os
import shutil
import tempfile
import time
import urllib.request
from pathlib import Path
from urllib.parse import urlparse


def fetch_dataset_from_nova(backend_url: str, session_token: str, dest_path: Path, fmt: str = "messages") -> Path:
    parsed = urlparse(backend_url)
    is_local = parsed.hostname in ("localhost", "127.0.0.1")
    if parsed.scheme != "https" and not (parsed.scheme == "http" and is_local):
        raise ValueError("NOVA_BACKEND_URL must use https:// (http:// is allowed only for localhost).")
    safe_fmt = "dpo" if fmt == "dpo" else "messages"
    url = f"{backend_url.rstrip('/')}/api/engine/autotrain/export?format={safe_fmt}"
    req = urllib.request.Request(
        url,
        headers={"Authorization": f"Bearer {session_token}", "Accept": "application/x-ndjson"},
        method="GET",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = resp.read()
    dest_path.write_bytes(data)
    return dest_path


def cleanup_old_versions(base_out: Path, keep_versions: int) -> None:
    if keep_versions <= 0 or not base_out.exists():
        return
    version_dirs = sorted(
        [p for p in base_out.iterdir() if p.is_dir() and p.name.startswith("v") and p.name[1:].isdigit()],
        key=lambda p: int(p.name[1:]),
    )
    while len(version_dirs) > keep_versions:
        oldest = version_dirs.pop(0)
        shutil.rmtree(oldest, ignore_errors=True)


def run_training(args: argparse.Namespace) -> None:
    from datasets import load_dataset
    from peft import LoraConfig
    from transformers import AutoModelForCausalLM, AutoTokenizer

    export_fmt = "dpo" if args.mode == "dpo" else "messages"
    dataset_path = Path(args.dataset).resolve() if args.dataset else None
    temp_file = None

    if dataset_path is None:
        backend_url = os.environ.get("NOVA_BACKEND_URL", "").strip()
        session_token = os.environ.get("NOVA_SESSION_TOKEN", "").strip()
        if not backend_url or not session_token:
            raise SystemExit(
                "Provide --dataset <path.jsonl> or set NOVA_BACKEND_URL and NOVA_SESSION_TOKEN env vars."
            )
        fd, tmp_name = tempfile.mkstemp(prefix=f"nova-{export_fmt}-", suffix=".jsonl")
        os.close(fd)
        temp_file = Path(tmp_name)
        dataset_path = fetch_dataset_from_nova(backend_url, session_token, temp_file, fmt=export_fmt)

    try:
        ds = load_dataset("json", data_files=str(dataset_path), split="train")
        if len(ds) < 2:
            raise SystemExit(f"Need at least 2 approved {export_fmt} samples to fine-tune (found {len(ds)}).")

        tokenizer = AutoTokenizer.from_pretrained(args.base_model, use_fast=True)
        if tokenizer.pad_token is None:
            tokenizer.pad_token = tokenizer.eos_token

        model = AutoModelForCausalLM.from_pretrained(
            args.base_model,
            device_map="auto",
        )

        peft_config = LoraConfig(
            r=args.lora_r,
            lora_alpha=args.lora_alpha or args.lora_r * 2,
            lora_dropout=0.05,
            bias="none",
            task_type="CAUSAL_LM",
            target_modules=["q_proj", "k_proj", "v_proj", "o_proj"],
        )

        output_dir = Path(args.output_dir).resolve()
        output_dir.mkdir(parents=True, exist_ok=True)

        if args.mode == "dpo":
            from trl import DPOConfig, DPOTrainer

            dpo_args = DPOConfig(
                output_dir=str(output_dir),
                num_train_epochs=args.epochs,
                per_device_train_batch_size=args.batch_size,
                learning_rate=args.learning_rate,
                lr_scheduler_type="cosine",
                beta=args.dpo_beta,
                logging_steps=1,
                save_strategy="epoch",
                bf16=False,
                fp16=False,
            )
            trainer = DPOTrainer(
                model=model,
                args=dpo_args,
                train_dataset=ds,
                processing_class=tokenizer,
                peft_config=peft_config,
            )
        else:
            from trl import SFTConfig, SFTTrainer

            sft_args = SFTConfig(
                output_dir=str(output_dir),
                num_train_epochs=args.epochs,
                per_device_train_batch_size=args.batch_size,
                learning_rate=args.learning_rate,
                lr_scheduler_type="cosine",
                logging_steps=1,
                save_strategy="epoch",
                bf16=False,
                fp16=False,
            )
            trainer = SFTTrainer(
                model=model,
                args=sft_args,
                train_dataset=ds,
                processing_class=tokenizer,
                peft_config=peft_config,
            )

        train_result = trainer.train()
        trainer.save_model(str(output_dir))
        tokenizer.save_pretrained(str(output_dir))

        metrics = {
            "mode": args.mode,
            "baseModel": args.base_model,
            "samples": len(ds),
            "loraRank": args.lora_r,
            "loraAlpha": args.lora_alpha or args.lora_r * 2,
            "epochs": args.epochs,
            "trainLoss": getattr(train_result, "training_loss", None),
            "completedAt": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        }
        (output_dir / "nova_training_report.json").write_text(json.dumps(metrics, indent=2), encoding="utf-8")
        print(f"NOVA {args.mode.upper()} LoRA adapter saved to: {output_dir} (samples={len(ds)})")
    finally:
        if temp_file and temp_file.exists():
            temp_file.unlink()


def main() -> None:
    parser = argparse.ArgumentParser(description="Fine-tune an open-weight model on NOVA Auto-Train SFT or DPO exports.")
    parser.add_argument("--mode", choices=["sft", "dpo"], default="sft", help="Training objective: sft or dpo preference alignment")
    parser.add_argument("--base-model", default="Qwen/Qwen2.5-1.5B-Instruct", help="Hugging Face base model ID or local adapter path")
    parser.add_argument("--dataset", default="", help="Local JSONL file exported from /api/engine/autotrain/export")
    parser.add_argument("--output-dir", default="./nova-lora-out", help="Output folder for trained LoRA weights")
    parser.add_argument("--epochs", type=int, default=2, help="Number of training epochs")
    parser.add_argument("--batch-size", type=int, default=2, help="Per-device batch size")
    parser.add_argument("--learning-rate", type=float, default=2e-4, help="Optimizer learning rate")
    parser.add_argument("--lora-r", type=int, default=16, help="LoRA adapter rank")
    parser.add_argument("--lora-alpha", type=int, default=0, help="LoRA alpha (defaults to 2 * lora-r)")
    parser.add_argument("--dpo-beta", type=float, default=0.1, help="DPO KL penalty beta")
    parser.add_argument("--auto-loop", action="store_true", help="Continuously re-fetch and retrain on a schedule")
    parser.add_argument("--interval-minutes", type=int, default=60, help="Minutes between --auto-loop runs")
    parser.add_argument("--keep-versions", type=int, default=3, help="Number of recent vN checkpoints to retain in --auto-loop")
    args = parser.parse_args()

    if not args.auto_loop:
        run_training(args)
        return

    interval_sec = max(60, args.interval_minutes * 60)
    run_idx = 1
    base_out = Path(args.output_dir).resolve()
    while True:
        print(f"[NOVA Auto-Loop] Starting {args.mode.upper()} training cycle #{run_idx}...")
        try:
            args.output_dir = str(base_out / f"v{run_idx}")
            run_training(args)
            cleanup_old_versions(base_out, args.keep_versions)
            run_idx += 1
        except BaseException as exc:
            if isinstance(exc, KeyboardInterrupt):
                raise
            print(f"[NOVA Auto-Loop] Cycle skipped or failed: {exc}")
        time.sleep(interval_sec)


if __name__ == "__main__":
    main()
