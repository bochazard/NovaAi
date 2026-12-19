# NOVA CONNECT — Official Roblox Studio Plugin (v2.5.0)

Official strict-Luau source code for **NOVA CONNECT** (*Powered by Nova Inc.*), bridging Roblox Studio directly to the NOVA Engine backend with one-time secure pairing, automated task execution, hash-checked script syncing, and structured error diagnostics.

## Project Structure

```
roblox-plugin/
├── default.project.json          # Rojo build configuration
├── src/
│   ├── Config.luau               # v2.5.0 purple theme, sync config & allowlists
│   ├── AuthClient.luau           # 6-char secure pairing, HTTPS validation, Bearer auth, feedback & sync client
│   ├── DataModelOps.luau         # Script, instance, property, attribute, tag, batch ops + FNV-1a script sync + error codes
│   └── NovaConnect.server.lua    # Modern 4-tab DockWidget UI (CHAT | SYNC | TOOLS | AUDIT)
└── dist/
    └── NOVA_CONNECT.server.lua   # Self-contained single-file drop-in bundle
```

## Quick Install (Single File)

1. Open **Roblox Studio → Plugins → Plugins Folder**.
2. Copy `dist/NOVA_CONNECT.server.lua` into the folder (or copy it from the **LUA** tab inside the NOVA AI Android app).
3. Enable **Game Settings → Security → Allow HTTP Requests**.
4. Open **NOVA CONNECT** from the toolbar, tap **PAIR**, enter your HTTPS backend URL and either a **6-character pairing code** (generated via `POST /api/roblox/plugin/pair/create`) or your `NOVA_SESSION_TOKEN`, then press **One-Click Connect**.

## Rebuild Bundle & Sync Android Template

```bash
node roblox-plugin/build_bundle.mjs
```

## Features

- **Modern Purple Obsidian UI**: Clean 4-tab DockWidget (`CHAT | SYNC | TOOLS | AUDIT`) matching the NOVA brand palette.
- **Secure Pairing & Auth**: One-time 6-char pairing code exchange (`POST /api/roblox/plugin/pair`), HTTPS-only enforcement, blocked private/loopback hosts, masked token storage, and fail-fast 401/403 handling.
- **Automated Task Execution**: Queue polling with backoff, pause/auto toggle, and native `ChangeHistoryService` Ctrl+Z undo safety.
- **Hash-Checked Script Syncing**: Scans scripts across allowed services, detects `NEW` / `CHANGED` / `SYNCED` via FNV-1a hashes, and syncs only modified scripts (`POST /api/roblox/plugin/scripts/sync`).
- **Robust Error Reporting**: Every DataModel operation returns structured `errorCode`, `durationMs`, and per-property mismatch diagnostics (`expectedType` vs `receivedType`), displayed in the Tools diagnostic banner, filterable Audit log, and backend ack records.
- **Inline Auto-Train Feedback**: Rate NOVA replies (`+` / `-`) directly from Studio Chat or trigger a full Auto-Train cycle from the Quick Actions grid.

## Security Safeguards

- HTTPS-only endpoints; blocks private, loopback, link-local hosts, and embedded URL credentials.
- Pairing codes are single-use, 5-minute TTL, and rate-limited server-side.
- Bearer token is stored locally via `plugin:SetSetting()`, never logged, and can be cleared with one click.
- No `loadstring` or dynamic code execution; `delete_instance` requires two-step confirmation (`confirmDestructive = true`).
