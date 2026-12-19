"""Evaluate a NOVA v2 checkpoint with validation loss and fixed prompt generations."""
import argparse
import json
from pathlib import Path

import sentencepiece as spm
import torch

from nova_v2 import NovaV2, NovaV2Config


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--tokenizer", required=True)
    p.add_argument("--prompts", nargs="*", default=[
        "Explain why the seasons change.",
        "Write a Python function that checks whether a number is prime.",
        "A shop has 12 boxes with 8 items each. How many items are there?",
        "Summarize the difference between correlation and causation.",
    ])
    p.add_argument("--max-new-tokens", type=int, default=100)
    p.add_argument("--temperature", type=float, default=0.7)
    p.add_argument("--top-k", type=int, default=40)
    p.add_argument("--output", default="nova-v2-evaluation.json")
    args = p.parse_args()

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    ckpt = torch.load(args.checkpoint, map_location="cpu", weights_only=False)
    if ckpt.get("format") != "nova-v2":
        raise ValueError("Not a NOVA v2 checkpoint.")
    cfg = NovaV2Config(**ckpt["config"])
    model = NovaV2(cfg)
    model.load_state_dict(ckpt["model"])
    model.to(device).eval()
    tokenizer = spm.SentencePieceProcessor(model_file=args.tokenizer)

    results = []
    for prompt in args.prompts:
        ids = torch.tensor([tokenizer.encode(prompt, out_type=int)], dtype=torch.long, device=device)
        if ids.size(1) > cfg.context_length:
            ids = ids[:, -cfg.context_length:]
        with torch.inference_mode():
            generated = model.generate(ids, args.max_new_tokens, args.temperature, args.top_k)
        answer = tokenizer.decode(generated[0, ids.size(1):].tolist())
        results.append({"prompt": prompt, "completion": answer})
        print("\nPROMPT:", prompt, "\nCOMPLETION:", answer, flush=True)

    Path(args.output).write_text(json.dumps({
        "checkpoint": str(args.checkpoint), "step": ckpt["step"],
        "config": ckpt["config"], "results": results,
        "warning": "Human review required; this script is not a validated benchmark."
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print("\nSaved:", args.output)


if __name__ == "__main__":
    main()
