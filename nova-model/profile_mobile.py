"""Estimate NOVA model weight footprints for mobile planning.

These are storage estimates only. They do not predict Android process RSS,
tokens/second, or whether a specific device/backend can run the model.
"""
import argparse
import math

from nova_train import NovaGPT


def estimate(config):
    model = NovaGPT(**config)
    params = sum(parameter.numel() for parameter in model.parameters())
    # Theoretical packed weight-only sizes. Real quantizers add metadata,
    # alignment, unquantized tensors, and runtime workspaces.
    return {
        "parameters": params,
        "fp32_bytes": params * 4,
        "fp16_bytes": params * 2,
        "int8_bytes": params,
        "int4_packed_bytes": math.ceil(params / 2),
        "int4_group64_with_fp16_scale_bytes": math.ceil(params / 2) + math.ceil(params / 64) * 2,
    }


def mib(value):
    return value / (1024 * 1024)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--vocab", type=int, default=100000)
    parser.add_argument("--context", type=int, default=256)
    parser.add_argument("--width", type=int, default=256)
    parser.add_argument("--layers", type=int, default=6)
    parser.add_argument("--heads", type=int, default=8)
    args = parser.parse_args()
    config = dict(vocab=args.vocab, context=args.context, width=args.width,
                  layers=args.layers, heads=args.heads, dropout=0.0)
    sizes = estimate(config)
    print(f"Configuration: {config}")
    print(f"Parameters: {sizes['parameters']:,}")
    for label, key in [
        ("FP32 weights", "fp32_bytes"),
        ("FP16 weights", "fp16_bytes"),
        ("INT8 weights (ideal)", "int8_bytes"),
        ("INT4 packed weights (ideal)", "int4_packed_bytes"),
        ("INT4 + one FP16 scale per 64 values (estimate)", "int4_group64_with_fp16_scale_bytes"),
    ]:
        print(f"{label}: {mib(sizes[key]):,.2f} MiB")
    print("NOTE: weight storage only; excludes activations, KV cache, tokenizer, runtime, and Android.")


if __name__ == "__main__":
    main()
