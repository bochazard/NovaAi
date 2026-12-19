# NOVA Foundation Model — Architecture and Training Plan

## Mission

Build an independently initialized language model for NOVA. The model must not load pretrained NVIDIA, OpenAI, Google, Meta, Qwen, Llama, Gemma, or other third-party model weights. NOVA may use open datasets only when their licenses and terms permit the intended training and distribution.

This is a long-term research program. A first Kaggle checkpoint is a training-pipeline milestone, not a ChatGPT-equivalent assistant.

## Important terminology

- **Vocabulary size** is the number of token IDs in NOVA's tokenizer. It is not the number of model parameters and does not measure intelligence.
- **Parameter count** is the number of learned numerical weights in the neural network.
- **Pretraining** learns language patterns by predicting the next token from randomly initialized weights.
- **Instruction tuning** teaches the pretrained model to follow user requests and respond in dialogue.
- **Reasoning evaluation** measures whether the model solves tasks reliably; a larger parameter count alone does not guarantee this.

NOVA's SentencePiece BPE tokenizer is configured for a 100,000-token vocabulary. Vocabulary size is not parameter count or an intelligence score; the realized vocabulary is checked after training. The current 256-wide, 6-layer experimental network is still a small prototype.

## Architecture direction

Build NOVA as a decoder-only causal Transformer with:

- learned token embeddings and causal next-token prediction;
- pre-normalization (RMSNorm in the next architecture revision);
- rotary position embeddings (RoPE) rather than a fixed learned position table;
- grouped-query attention (GQA) when scaling beyond the prototype;
- SwiGLU feed-forward blocks;
- tied input/output embeddings where appropriate;
- configurable context length, width, depth, attention heads, and key/value heads;
- mixed-precision training, gradient clipping, gradient accumulation, and checkpoint resume;
- deterministic configuration and data fingerprints recorded in every checkpoint.

Do not replace the current trainer until the next implementation has unit tests and a successful CPU smoke test. Keep old checkpoints clearly versioned; architecture changes are not checkpoint-compatible.

## Staged model sizes

These are research targets, not promises that free Kaggle hardware can train them.

| Stage | Approximate parameters | Purpose |
| --- | ---: | --- |
| Pipeline prototype | 5–15M | Verify tokenizer, training, checkpointing, and generation |
| NOVA-Base research run | 100–150M | First meaningful from-scratch language-model experiment |
| NOVA-Plus research run | 300–500M | Scale only after data quality, loss curves, and compute budget justify it |
| Larger foundation | 1B+ | Requires sustained multi-GPU compute, much larger licensed corpora, and distributed training |

Kaggle is the initial laboratory for code validation, small experiments, data preparation, and short training runs. Its session limits and GPU memory are not a substitute for a sustained multi-GPU training cluster. Do not attempt a large run until the notebook has inspected available GPU memory and selected a compatible configuration.

## Data requirements

Use a documented mixture of licensed text, technical material, and source code. Maintain a manifest recording each source, version, license, retrieval date, filtering method, and attribution requirements. Remove duplicates and malformed records, filter low-quality and unsafe content, and split train/validation/test data without leakage.

Never add private conversations, API keys, account data, or personal information to the corpus. Do not assume that publicly accessible text is automatically licensed for model training or redistribution.

## Training and evaluation gates

1. Validate tokenizer coverage and corpus quality.
2. Run a tiny CPU smoke test to verify loss decreases and checkpoints resume.
3. Run a GPU prototype and record tokens/sec, peak VRAM, training loss, and validation loss.
4. Evaluate held-out perplexity and contamination-safe language/code tasks.
5. Build a separately versioned instruction dataset and supervised fine-tuning stage.
6. Evaluate factuality, coding, multi-step reasoning, instruction following, and safety.
7. Only integrate a checkpoint into the NOVA app after format, inference, latency, and regression tests pass.

A fluent demo on a handful of prompts is not evidence of general intelligence. Publish benchmark methodology and results, including failures.

## Immediate next milestone

Upgrade the research architecture and Kaggle notebook in a separate versioned implementation. First inspect the active Kaggle accelerator and available memory; then choose a configuration that fits. Keep the existing prototype runnable while the next architecture is tested. Save checkpoints and tokenizer artifacts outside ephemeral notebook storage before the Kaggle session ends.
