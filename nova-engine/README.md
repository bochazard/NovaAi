# NOVA Engine Backend

Zero-dependency Node.js (v20+/v22+) backend infrastructure serving the NOVA AI ecosystem:

- **Central Intelligence Router** (`src/router.js`): Routes requests across `ARCHITECT`, `MCP_ORCHESTRATOR`, `STUDIO_BUILDER`, and `DEEP_REASONING` on `gemini-helium` while enforcing strict channel isolation (`STUDIO_PLUGIN` vs `MCP_PROTOCOL` vs `ENGINE_REASONING`).
- **Multi-Step Execution Planner** (`src/planner.js`): Produces ordered, verifiable step plans with destructive action confirmation gates.
- **Long-Context Memory Manager** (`src/memory.js`): Tracks per-project history, pinned facts, and Explorer snapshots with automatic rolling compaction and keyword-scored relevance retrieval within a token budget.
- **Ecosystem API Server** (`src/server.js`): Serves `/healthz`, `/api/plugin/manifest`, `/api/roblox/plugin/{status,pull,sync,chat,push-artifact,ack,mcp/dispatch}`, `/api/engine/route`, `/api/engine/plan`, and `/api/engine/memory/:projectId`.

## Quick Start

```bash
cd nova-engine
NOVA_SESSION_TOKEN="replace-with-strong-token" npm start
```

Run tests:

```bash
npm test
```

## Security Notes

- All API endpoints except `/healthz` and `/api/plugin/manifest` require `Authorization: Bearer <NOVA_SESSION_TOKEN>` (fail-closed if unset unless `NOVA_ALLOW_UNAUTHENTICATED=true` is explicitly set for local dev).
- Direct Roblox Studio DataModel mutations are rejected on `/api/roblox/plugin/mcp/dispatch` and must run through `NOVA_CONNECT.server.lua`.
- `delete_instance` requires `confirmDestructive: true`.
- Optional `GEMINI_API_KEY` stays strictly server-side in `process.env`.
