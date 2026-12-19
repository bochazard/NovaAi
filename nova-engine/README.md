# NOVA Engine Backend

Zero-dependency Node.js (v20+/v22+) backend infrastructure serving the NOVA AI ecosystem:

- **Central Intelligence Router** (`src/router.js`): Routes requests across `ARCHITECT`, `MCP_ORCHESTRATOR`, `STUDIO_BUILDER`, and `DEEP_REASONING` on `gemini-helium` while enforcing strict channel isolation (`STUDIO_PLUGIN` vs `MCP_PROTOCOL` vs `ENGINE_REASONING`).
- **NOVA Core Model & Ensemble Engine** (`src/nova_model.js`): Unified 3-layer inference stack combining (1) an optional user-hosted fine-tuned OpenAI-compatible HTTPS model (`NOVA_CUSTOM_MODEL_URL`), (2) optional server-side Gemini (`GEMINI_API_KEY`), and (3) NOVA's upgraded local model (`nova-core-local`: modality-aware hybrid BM25 + TF-IDF cosine + character-trigram fuzzy RAG with RRF, MMR diversity re-ranking, adaptive thresholds, trigram-to-bigram interpolated generator, circuit breakers with retry backoff, LRU semantic response cache, multi-dimension self-critique, checkpoint rollback, benchmark MRR/perModality evaluation, and telemetry).
- **Multimodal Analyzer** (`src/multimodal.js`): Zero-dependency inspector for **images** (magic-byte format, dimensions, orientation), **music/audio** (WAV sample-rate/channels/duration, MP3 ID3 tags, OGG/FLAC/M4A/WebM detection), and **websites** (SSRF-safe HTTPS fetch with DNS private-IP blocking, redirect re-validation, HTML-to-text/title/meta/headings/keywords extraction). Optional server-side Gemini analysis runs only when `GEMINI_API_KEY` is configured on the server.
- **Multi-Step Execution Planner** (`src/planner.js`): Produces ordered, verifiable step plans with destructive action confirmation gates.
- **Long-Context Memory Manager** (`src/memory.js`): Tracks per-project history, pinned facts, and Explorer snapshots with automatic rolling compaction and keyword-scored relevance retrieval within a token budget.
- **Auto-Train Engine & Active Learning** (`src/autotrain.js`): Automatically scrubs secrets/emails, detects modality (`text`, `image`, `audio`, `website`), deduplicates exact and near-duplicate prompts, ranks uncertain examples in an active-learning review queue, applies safe modality-aware prompt augmentation, retrains a TF-IDF-weighted class-balanced Naive Bayes router with K-fold cross-validation plus `NovaCoreModel` in one cycle, tracks `modeHealth` & `modalityHealth`, detects accuracy drift, keeps rollback checkpoints, supports background scheduling (`NOVA_AUTOTRAIN_INTERVAL_MS`), and exports clean JSONL datasets (`messages`, `alpaca`, `gemini`, `dpo` preference pairs).
- **LoRA & DPO Fine-Tuning Script** (`train/auto_train_lora.py`): Standalone Python script using Hugging Face `transformers`, `peft`, and `trl` supporting both SFT (`--mode sft`) and Direct Preference Optimization (`--mode dpo`) with cosine LR scheduling, metrics reports (`nova_training_report.json`), `--auto-loop`, and `--keep-versions`.
- **Ecosystem API Server** (`src/server.js`): Serves `/healthz`, `/api/plugin/manifest`, `/api/roblox/plugin/{pair/create,pair,status,pull,sync,scripts/sync,scripts/:projectId,chat,push-artifact,ack,mcp/dispatch}`, `/api/engine/route`, `/api/engine/plan`, `/api/engine/song`, `/api/engine/analyze/{image,audio,website}`, `/api/engine/memory/:projectId`, `/api/engine/model/{status,generate,stream,evaluate,rollback}`, and `/api/engine/autotrain/{status,config,feedback,queue,run,full-cycle,rollback,export}`.

## Quick Start

```bash
cd nova-engine
NOVA_SESSION_TOKEN="replace-with-strong-token" npm start
```

Optional environment variables (see `.env.example`):

- `GEMINI_API_KEY` / `GEMINI_MODEL`: Enables server-side Gemini fallback inside the ensemble.
- `NOVA_CUSTOM_MODEL_URL` / `NOVA_CUSTOM_MODEL_KEY` / `NOVA_CUSTOM_MODEL_NAME`: Connects your own HTTPS OpenAI-compatible fine-tuned model (e.g. vLLM, Ollama behind HTTPS, or Hugging Face Inference Endpoint).
- `NOVA_AUTOTRAIN_INTERVAL_MS`: Background Auto-Train scheduler interval (minimum `10000` ms; `0` disables).

Continuous SFT / DPO LoRA fine-tuning loop (on your own GPU machine):

```bash
NOVA_BACKEND_URL="https://your-nova-backend.example.com" \
NOVA_SESSION_TOKEN="replace-with-strong-token" \
python3 train/auto_train_lora.py --mode sft --auto-loop --interval-minutes 60 --keep-versions 3
```

Run tests:

```bash
npm test
```

## Security Notes

- All API endpoints except `/healthz` and `/api/plugin/manifest` require `Authorization: Bearer <NOVA_SESSION_TOKEN>` (fail-closed if unset unless `NOVA_ALLOW_UNAUTHENTICATED=true` is explicitly set for local dev).
- Direct Roblox Studio DataModel mutations are rejected on `/api/roblox/plugin/mcp/dispatch` and must run through `NOVA_CONNECT.server.lua`.
- `delete_instance` requires `confirmDestructive: true`.
- Optional `GEMINI_API_KEY` and `NOVA_CUSTOM_MODEL_KEY` stay strictly server-side in `process.env`.
- Custom model and remote LoRA pull URLs enforce HTTPS (loopback HTTP allowed only for local `localhost`/`127.0.0.1` testing).
- Auto-Train scrubs API keys, bearer tokens, inline credentials, and emails before storing or exporting datasets.
