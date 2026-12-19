"""Generate samples or score a held-out JSONL exact-match benchmark for NOVA v2.

Benchmark records: {"prompt": "...", "expected": "..."} or
{"prompt": "...", "answers": ["...", "..."], "category": "math"}.
Exact match is intentionally strict and is not a substitute for human grading.
"""
import argparse
import json
import re
from collections import defaultdict
from pathlib import Path

import sentencepiece as spm
import torch

from nova_v2 import NovaV2, NovaV2Config


def normalize_answer(text):
    text = re.sub(r"[^\w\s]", "", text.lower())
    return " ".join(text.split())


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
    p.add_argument("--benchmark", default="", help="Held-out JSONL with prompt and expected/answers fields.")
    p.add_argument("--max-benchmark-items", type=int, default=0)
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

    cases = []
    if args.benchmark:
        benchmark_path = Path(args.benchmark)
        with benchmark_path.open(encoding="utf-8") as handle:
            for line_no, line in enumerate(handle, 1):
                if not line.strip():
                    continue
                item = json.loads(line)
                if not isinstance(item, dict) or not isinstance(item.get("prompt"), str):
                    raise ValueError(f"{benchmark_path}:{line_no}: expected a JSON object with a prompt")
                expected = item.get("answers", item.get("expected"))
                if isinstance(expected, str):
                    expected = [expected]
                if not isinstance(expected, list) or not expected or not all(isinstance(x, str) for x in expected):
                    raise ValueError(f"{benchmark_path}:{line_no}: expected must be a string or non-empty list of strings")
                cases.append({
                    "prompt": item["prompt"],
                    "expected_answers": expected,
                    "category": str(item.get("category", "uncategorized")),
                })
                if args.max_benchmark_items and len(cases) >= args.max_benchmark_items:
                    break
        if not cases:
            raise ValueError("Benchmark file contains no usable records.")
    else:
        cases = [{"prompt": prompt, "expected_answers": None, "category": "generation"} for prompt in args.prompts]

    results = []
    category_counts = defaultdict(lambda: {"correct": 0, "total": 0})
    for case in cases:
        ids = torch.tensor([tokenizer.encode(case["prompt"], out_type=int)], dtype=torch.long, device=device)
        if ids.size(1) > cfg.context_length:
            ids = ids[:, -cfg.context_length:]
        # top_k=1 is deterministic greedy decoding for benchmark reproducibility.
        generation_top_k = 1 if args.benchmark else args.top_k
        with torch.inference_mode():
            generated = model.generate(ids, args.max_new_tokens, args.temperature, generation_top_k, eos_token_id=tokenizer.eos_id())
        answer = tokenizer.decode(generated[0, ids.size(1):].tolist())
        result = {
            "prompt": case["prompt"],
            "completion": answer,
            "category": case["category"],
        }
        if case["expected_answers"] is not None:
            normalized = normalize_answer(answer)
            accepted = [normalize_answer(x) for x in case["expected_answers"]]
            matched = normalized in accepted
            result.update({
                "expected_answers": case["expected_answers"],
                "normalized_exact_match": matched,
            })
            counts = category_counts[case["category"]]
            counts["total"] += 1
            counts["correct"] += int(matched)
        results.append(result)
        print("\nPROMPT:", case["prompt"], "\nCOMPLETION:", answer, flush=True)

    metrics = None
    if args.benchmark:
        total = sum(x["total"] for x in category_counts.values())
        correct = sum(x["correct"] for x in category_counts.values())
        metrics = {
            "strict_normalized_exact_match": correct / max(1, total),
            "correct": correct,
            "total": total,
            "by_category": {
                key: {
                    "accuracy": value["correct"] / max(1, value["total"]),
                    **value,
                }
                for key, value in sorted(category_counts.items())
            },
            "warning": "Strict string matching is not semantic grading. Inspect completions manually; use held-out, non-training examples.",
        }

    Path(args.output).write_text(json.dumps({
        "checkpoint": str(args.checkpoint), "step": ckpt["step"],
        "config": ckpt["config"], "results": results,
        "benchmark_metrics": metrics,
        "warning": "Human review required; this script is not a validated third-party benchmark."
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    if metrics:
        print("\nSTRICT EXACT-MATCH:", metrics["correct"], "/", metrics["total"])
    print("\nSaved:", args.output)


if __name__ == "__main__":
    main()
