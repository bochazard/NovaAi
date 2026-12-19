# NOVA CONNECT — Official Roblox Studio Plugin (v2.0.0)

Official strict-Luau source code for **NOVA CONNECT**, bridging Roblox Studio directly to the NOVA Engine backend with verified Bearer token authentication, one-click connection handshake, and undo-safe DataModel manipulation.

## Project Structure

```
roblox-plugin/
├── default.project.json          # Rojo build configuration
├── src/
│   ├── Config.luau               # Version, Orbital Deck theme, service/class/property allowlists
│   ├── AuthClient.luau           # HTTPS validation, Bearer auth handshake, backoff, queue polling
│   ├── DataModelOps.luau         # Script, instance, property, attribute, tag & batch operations
│   └── NovaConnect.server.lua    # DockWidget UI (Chat, Direct Tools, Audit Stream, Secure Auth)
└── dist/
    └── NOVA_CONNECT.server.lua   # Self-contained single-file drop-in bundle
```

## Quick Install (Single File)

1. Open **Roblox Studio → Plugins → Plugins Folder**.
2. Copy `dist/NOVA_CONNECT.server.lua` into the folder (or copy it from the **LUA** tab inside the NOVA AI Android app).
3. Enable **Game Settings → Security → Allow HTTP Requests**.
4. Open **NOVA CONNECT** from the toolbar, tap **CFG**, enter your HTTPS backend URL and `NOVA_SESSION_TOKEN`, tap **Save & Verify**, then press **One-Click Connect**.

## Build with Rojo (Modular Source)

```bash
rojo build roblox-plugin/default.project.json -o NOVA_CONNECT.rbxm
```

## Supported Operations

- **Scripts**: `create_or_update_script`, `read_script_source`, `patch_script`
- **Instances**: `create_instance` (with nested `children`), `clone_instance`, `reparent_instance`, `rename_instance`, `delete_instance` (requires `confirmDestructive = true`), `inspect_instance`, `list_children`
- **Properties / Metadata**: `set_properties`, `get_properties`, `set_attribute`, `get_attributes`, `delete_attribute`, `add_tag`, `remove_tag`
- **Atomic Batch**: `batch_operations` (single `ChangeHistoryService` undo step)

## Security Safeguards

- HTTPS-only endpoints; blocks private, loopback, link-local hosts, and embedded URL credentials.
- Bearer token is stored locally via `plugin:SetSetting()`, never logged, and can be cleared with one click.
- No `loadstring` or dynamic code execution.
- Service, className, and property allowlists protect restricted services and properties.
