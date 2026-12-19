import fs from "node:fs";
import path from "node:path";

const root = path.resolve(import.meta.dirname);
const srcDir = path.join(root, "src");
const distDir = path.join(root, "dist");
const ktTarget = path.resolve(root, "..", "app/src/main/java/com/example/data/templates/NovaStudioPluginTemplate.kt");

function readModule(fileName) {
  return fs.readFileSync(path.join(srcDir, fileName), "utf8").trim();
}

function stripRequireAndReturn(source, replacementLocal, requirePattern, returnName) {
  return source
    .replace(requirePattern, "")
    .replace(new RegExp(`\\nreturn\\s+${returnName}\\s*$`), `\n-- [bundled ${replacementLocal}]`)
    .trim();
}

const configSrc = stripRequireAndReturn(
  readModule("Config.luau"),
  "Config",
  /^local\s+Config\s*=.*$/m,
  "Config"
);
const authSrc = stripRequireAndReturn(
  readModule("AuthClient.luau"),
  "AuthClient",
  /^local\s+Config\s*=\s*require\(script\.Parent\.Config\)\s*$/m,
  "AuthClient"
);
const opsSrc = stripRequireAndReturn(
  readModule("DataModelOps.luau"),
  "DataModelOps",
  /^local\s+Config\s*=\s*require\(script\.Parent\.Config\)\s*$/m,
  "DataModelOps"
);
const entrySrc = readModule("NovaConnect.server.lua")
  .replace(/^local\s+Config\s*=\s*require\(script\.Parent\.Config\)\s*$/m, "")
  .replace(/^local\s+AuthClient\s*=\s*require\(script\.Parent\.AuthClient\)\s*$/m, "")
  .replace(/^local\s+DataModelOps\s*=\s*require\(script\.Parent\.DataModelOps\)\s*$/m, "")
  .trim();

const bundle = `--!strict
--[[
    NOVA CONNECT v2.5.0 — Official Roblox Studio Plugin (Standalone Single-File Bundle)
    Powered by Nova Inc.
    Generated from roblox-plugin/src/ (Config, AuthClient, DataModelOps, NovaConnect.server.lua)
    Install: Save as NOVA_CONNECT.server.lua in Roblox Studio's Plugins folder.
    Features:
      • Secure 6-char Pairing Code Exchange & Bearer Token Auth (HTTPS-only, fail-fast 401/403)
      • Modern Purple Obsidian UI Widget (CHAT | SYNC | TOOLS | AUDIT)
      • Automated Task Execution Queue (ChangeHistoryService Ctrl+Z undo-safe)
      • Hash-Checked Script Syncing Dashboard & Auto-Sync Watcher
      • Robust Error Reporting (structured errorCode + per-property diagnostics)
      • Inline Chat Feedback (+ / -) Feeding NOVA Auto-Train
    Security: Trusted local allowlists only. Zero dynamic code execution. Zero hardcoded credentials.
]]

-- =========================================================================
-- [1/4] Module: Config
-- =========================================================================
local Config = (function()
    local Config = {}
${configSrc.split("\n").map((l) => "    " + l).join("\n")}
    return Config
end)()

-- =========================================================================
-- [2/4] Module: AuthClient
-- =========================================================================
local AuthClient = (function()
${authSrc.split("\n").map((l) => "    " + l).join("\n")}
    return AuthClient
end)()

-- =========================================================================
-- [3/4] Module: DataModelOps
-- =========================================================================
local DataModelOps = (function()
${opsSrc.split("\n").map((l) => "    " + l).join("\n")}
    return DataModelOps
end)()

-- =========================================================================
-- [4/4] Entry: NovaConnect DockWidget UI
-- =========================================================================
${entrySrc}
`;

fs.mkdirSync(distDir, { recursive: true });
fs.writeFileSync(path.join(distDir, "NOVA_CONNECT.server.lua"), bundle, "utf8");

// Escape Luau pattern end-anchor '$' safely for Kotlin raw triple-quoted strings
const defaultUrl = "https://ais-pre-tbh2yesfkcl5ekkttlgedw-11081048730.australia-southeast1.run.app";
if (bundle.includes('"""')) {
  throw new Error('Bundle contains Kotlin triple-quote delimiter """');
}

const ktBundle = bundle
  .replace(/\$/g, () => "${'$'}")
  .replace(
    `Config.DEFAULT_BACKEND_URL = "${defaultUrl}"`,
    'Config.DEFAULT_BACKEND_URL = "$backendUrl"'
  );

const ktFile = `package com.example.data.templates

import com.example.data.model.DEFAULT_NOVA_BACKEND_URL

/**
 * Full-featured, strict Luau source for the official NOVA CONNECT v2.5.0 Roblox Studio plugin.
 * Generated from roblox-plugin/src/ via roblox-plugin/build_bundle.mjs.
 * Integrates secure 6-char pairing, automated task execution, hash-checked script syncing,
 * structured error reporting, and full ChangeHistoryService-safe Studio manipulation.
 */
object NovaStudioPluginTemplate {

    fun build(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
${ktBundle}
    """.trimIndent()
}
`;

fs.writeFileSync(ktTarget, ktFile, "utf8");
console.log("Built roblox-plugin/dist/NOVA_CONNECT.server.lua (" + bundle.length + " bytes) and synced NovaStudioPluginTemplate.kt");
