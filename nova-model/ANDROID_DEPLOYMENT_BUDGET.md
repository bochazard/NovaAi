# NOVA Android Deployment Budget

## Device target

Initial deployment target: Android ARM64 devices with 8 GB physical RAM. The additional 4 GB advertised as extended/virtual RAM is storage-backed and must not be counted as equivalent physical memory.

NOVA must leave memory for Android, the app UI, other running apps, tokenizer buffers, inference workspaces, and the KV cache. Do not allocate the entire device RAM to model weights.

## Memory planning

Four-bit weight storage has a theoretical floor of about 0.5 bytes per parameter before scales, zero-points, alignment, metadata, and runtime copies:

| Parameter count | Approximate packed 4-bit weights only |
| ---: | ---: |
| 100M | 50 MB |
| 300M | 150 MB |
| 500M | 250 MB |

These are arithmetic lower bounds, not measured Android process memory or proof that a model will run quickly. Actual memory use is higher and depends on quantization format, context length, KV-cache layout, temporary tensors, tokenizer implementation, and backend.

## Initial engineering limits

- Keep the first mobile inference experiment within a 2 GB process-memory budget, including model, runtime, tokenizer, and KV cache.
- Benchmark 100M and 300M parameter candidates before choosing the largest supported model. Do not assume the 300M candidate is faster or stable on every ARM64 device.
- Use 4-bit weight-only quantization only after validating output quality against the FP16/FP32 checkpoint.
- Keep context length configurable. Start at 512 tokens for mobile profiling; test 1,024 only after measuring peak memory and latency.
- Use memory-mapped or streaming model loading where supported, and avoid keeping duplicate full-precision and quantized weights resident.
- Measure cold-start time, peak resident memory, tokens/second, thermal throttling, battery drain, and out-of-memory behavior on the actual phone.
- Do not use Android extended RAM as a performance target or assume it is available to the inference accelerator.

## Current status

The repository currently contains a PyTorch research trainer, not an Android inference runtime. It does not yet export a mobile-ready model, implement 4-bit quantization, or benchmark the user's phone. The 100M–300M range is a candidate research range, not a verified device limit.

Before app integration, add a separately versioned export path and a supported ARM64 inference backend, then run device benchmarks. Keep the existing app AI engine unchanged until the independent NOVA checkpoint passes format, latency, memory, and regression tests.
