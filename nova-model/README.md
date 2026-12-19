# NOVA Model Training Lab

> **Project direction (December 2026):** NOVA's Android app uses the Firebase AI Logic cloud engine. The from-scratch v1/v2 model-training work in this directory is **paused research** and is not part of either Android build. Do not train, package, or integrate these checkpoints as a requirement for the app. The cloud-backed Android engine remains the supported inference path. Cloud responses require network access and a correctly configured Firebase project; usage may be subject to the project's provider quotas and billing settings.

This directory is a separate research project for training NOVA's own language model. It does not replace the Android app's current inference engine. The model in this project is initialized from random weights; it does not load Qwen, Llama, Gemma, or any other pretrained model.

## What is included

- A decoder-only causal Transformer implemented in PyTorch.
- A SentencePiece BPE tokenizer trained from your corpus, targeting up to 100,000 tokens. SentencePiece may produce fewer pieces when the corpus lacks enough useful unique subwords; the trainer reports the actual vocabulary.
- A next-token pretraining loop, response-only supervised fine-tuning (SFT), validation loss, safe checkpoint resume, and text generation.
- A deliberately small starter configuration (256 hidden dimensions, 6 layers, 8 attention heads, 256-token context by default). This is an experiment, not a ChatGPT-class model.

## Run it

Use the prepared [Kaggle GPU training notebook](kaggle_train_nova.ipynb). Open/import it in Kaggle, enable a GPU accelerator, and enable internet access. The notebook downloads a bounded starter corpus from WikiText-103 and attempts a license-filtered Python-code stream from CodeParrot; if the code stream is unavailable, it reports that and continues with WikiText only. Review source dataset terms and attribution before redistributing any data or derived artifacts. Your Android phone can manage GitHub and monitor training, but it is not a practical device for training a capable language model. Kaggle GPU sessions are temporary; download or persist the checkpoint and tokenizer before the session ends. The notebook trains NOVA from random initialization; it does not use pretrained third-party weights.

1. Install Python 3.10+ and `pip install -r nova-model/requirements.txt`.
2. Prepare `data/corpus.txt` using text/code you own or are licensed to use. Do not include private user data or scrape content against its terms.
3. Train tokenizer: `python nova-model/nova_train.py tokenizer --input data/corpus.txt --output artifacts/nova-tokenizer --vocab-size 100000`.
4. Pretrain from random initialization: `python nova-model/nova_train.py train --data data/corpus.txt --tokenizer artifacts/nova-tokenizer.model --out artifacts/checkpoints`.
5. Generate: `python nova-model/nova_train.py generate --checkpoint artifacts/checkpoints/latest.pt --tokenizer artifacts/nova-tokenizer.model --prompt "NOVA is"`.

### Resume training from a learned checkpoint

The trainer can continue from an existing `latest.pt` checkpoint without reinitializing the model. Keep the exact same corpus, tokenizer, context length, width, layer count, head count, and dropout configuration. Set `--steps` to the desired **final total step**, not the number of additional steps. Example: to continue a run from step 2,000 to step 10,000:

```bash
python nova-model/nova_train.py train \\
  --data data/corpus.txt \\
  --tokenizer artifacts/nova-tokenizer.model \\
  --out artifacts/checkpoints \\
  --resume artifacts/checkpoints/latest.pt \\
  --steps 10000
```

The trainer checks checkpoint compatibility and corpus/tokenizer fingerprints when available, restores model and optimizer state, and atomically writes updated checkpoints. Older checkpoints without fingerprints can still be resumed, but the user must ensure the original corpus and tokenizer are unchanged. Do not regenerate the tokenizer or alter the corpus before resuming.

For a smoke test, reduce `--context`, `--width`, `--layers`, `--heads`, `--steps`, and `--batch-size`. The corpus must be large enough to provide both training and validation tokens. If GPU memory runs out, reduce batch size and model dimensions.

## Android memory planning

See [ANDROID_DEPLOYMENT_BUDGET.md](ANDROID_DEPLOYMENT_BUDGET.md) for the mobile memory budget and [profile_mobile.py](profile_mobile.py) for theoretical weight-storage estimates across FP32, FP16, INT8, and packed INT4. Example:

```bash
python nova-model/profile_mobile.py --vocab 100000 --context 256 --width 256 --layers 6 --heads 8
```

The estimator is not a quantizer or Android benchmark. It reports weight-storage arithmetic only; it does not claim the model has a working 4-bit runtime.

## Important limits

A small model trained on a small corpus will mostly learn local text patterns; it will not automatically become a reliable conversational assistant. Building a capable assistant requires much more licensed data, compute, instruction tuning, evaluation, safety work, and a separately hosted inference service. This repository contains training code only—not trained weights, a hosted endpoint, or a completed AI model.

The model architecture and resulting weights are NOVA project artifacts. Dataset rights remain with their respective owners. Record corpus sources and licenses for every training run. Do not commit datasets, checkpoints, secrets, or personal information to GitHub.


## NOVA v2: independent full-training path

NOVA v2 is a new, incompatible architecture; it does not load v1 checkpoints. Use the [Kaggle v2 training notebook](kaggle_train_nova_v2.ipynb) for a ready-to-run GPU workflow. It uses RMSNorm, RoPE, grouped-query attention, SwiGLU, tied embeddings, and PyTorch scaled-dot-product attention. All weights are initialized from scratch. No pretrained model weights are fetched.

### Prepare licensed data

Create separate training and validation JSONL files (or plain-text `.txt` corpora for pretraining). The [Kaggle v2 notebook](kaggle_train_nova_v2.ipynb) auto-discovers common filenames under `/kaggle/input`; review its selected paths before starting. Each JSONL line may be either:
- `{"text":"A high-quality textbook passage..."}` for language-model pretraining.
- `{"prompt":"A user instruction","response":"A verified, high-quality answer"}` for supervised instruction examples.

Keep validation data separate from training data. Record dataset source, license, language, filtering, and deduplication in a data manifest. Do not include private conversations, credentials, personal data, or data without appropriate rights. A JSONL format does not make a dataset suitable by itself: inspect quality and licenses.

### Train NOVA v2 from scratch

Install `nova-model/requirements.txt`, then train a SentencePiece tokenizer on the permitted training corpus (the existing tokenizer training utility can be used). Example command from the repository root:

```bash
python nova-model/train_nova_v2.py \
  --tokenizer nova-tokenizer.model \
  --train /kaggle/working/train.jsonl \
  --validation /kaggle/working/validation.jsonl \
  --output /kaggle/working/nova-v2-checkpoints \
  --steps 10000 --context 1024 --width 768 --layers 12 \
  --heads 12 --kv-heads 4 --batch-size 1 --grad-accum 16
```

The example is a starting configuration, not a promise that it fits every Kaggle accelerator. Check available GPU memory first; reduce context, batch size, or model width if needed. Save checkpoints to Kaggle working output and preserve them between sessions. Resume only from a NOVA v2 checkpoint with the exact same architecture and tokenizer vocabulary.

### Evaluate generations

```bash
python nova-model/evaluate_nova_v2.py \
  --checkpoint /kaggle/working/nova-v2-checkpoints/step-10000.pt \
  --tokenizer nova-tokenizer.model
```

This produces fixed-prompt completions for human review. It is not a benchmark score. Use held-out tests for factuality, instruction following, math, coding, multilingual quality, safety, and hallucination rate before claiming capability.

For a held-out exact-match check, create a JSONL file such as `benchmark.jsonl` with records like `{"prompt":"What is 2 + 2? Answer with the number only.","expected":"4","category":"math"}`, then run:

```bash
python nova-model/evaluate_nova_v2.py \
  --checkpoint /kaggle/working/nova-v2-checkpoints/step-10000.pt \
  --tokenizer nova-tokenizer.model \
  --benchmark /kaggle/working/benchmark.jsonl \
  --max-new-tokens 32
```

The evaluator uses greedy decoding and stops at the tokenizer EOS token. Its normalized exact-match score is deliberately strict; it is a simple regression signal, not semantic grading or a recognized public benchmark.

### Critical limitations

- A model architecture and trainer are not a trained assistant. NOVA v2 must be trained on large, diverse, legally usable corpora and then instruction-tuned.
- The v2 trainer supports causal pretraining records (`text`) and response-only supervised instruction records (`prompt` + `response`). Prompt tokens remain visible as context, while their target positions are masked with `-100`; only answer tokens and the answer EOS contribute to SFT loss. Vocabulary projection for training loss is chunked to reduce peak memory on 100k-token vocabularies. Preference optimization (DPO/RLHF) is not included because it requires a curated, licensed preference-pair dataset and a separately validated reference-policy workflow.
- No benchmark result or ChatGPT-level capability is claimed. Kaggle session limits and free GPU availability constrain training scale.
- V1 and V2 checkpoints are incompatible. Keep the v1 `latest.pt` unchanged as a separate artifact.
