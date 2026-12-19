import { sanitizeText } from "./security.js";

const SECRET_RE = /\b(AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z_-]{16,}|gh[pousr]_[0-9A-Za-z]{20,})\b/;

/**
 * Curated, zero-secret builder curriculum used to bootstrap Auto-Train
 * so NOVA's local core model & RAG engine excel at building out of the box.
 */
export const BUILDER_CURRICULUM = Object.freeze([
  {
    skill: "datastore",
    mode: "STUDIO_BUILDER",
    channel: "STUDIO_PLUGIN",
    prompt: "Build a safe DataStore leaderstats save system in Roblox Studio with retry backoff",
    response:
      "Place a strict Luau `Script` in `ServerScriptService.NovaDataStoreService` that loads data with `pcall` + exponential backoff, tracks `leaderstats.Coins`, auto-saves periodically, and saves inside `game:BindToClose()`.",
  },
  {
    skill: "shop_gui",
    mode: "STUDIO_BUILDER",
    channel: "STUDIO_PLUGIN",
    prompt: "Build a purple neon Shop ScreenGui with server-validated purchases in Roblox Studio",
    response:
      "Create `StarterGui.NovaShopGui` (`ResetOnSpawn = false`) styled with deep slate and violet accents (`#9333EA`), paired with `ReplicatedStorage.NovaRemotes.PurchaseItem` (`RemoteFunction`) and server-side price/balance validation in `ServerScriptService.NovaShopServer`.",
  },
  {
    skill: "obby_checkpoint",
    mode: "STUDIO_BUILDER",
    channel: "STUDIO_PLUGIN",
    prompt: "Build an obby checkpoint and glowing teleporter pad system in Roblox Studio",
    response:
      "Anchor neon purple `Part` checkpoints inside `Workspace.NovaCheckpoints` tagged via `CollectionService` (`NovaCheckpoint`). Use server-side `Touched` handlers with per-player debounce tables and `task.wait()` instead of deprecated `wait()`.",
  },
  {
    skill: "mansion_prototype",
    mode: "STUDIO_BUILDER",
    channel: "STUDIO_PLUGIN",
    prompt: "Build a prototype luxury mansion with courtyard lighting and interactive doors in Roblox Studio",
    response:
      "Organize anchored floor, wall, and pillar shells under `Workspace.NovaPrototypeRoot`. Add warm `PointLight` fixtures (`Range = 18`, `Brightness = 2`), a purple `Highlight` entrance trim, and `ProximityPrompt`-driven hinged doors validated on the server.",
  },
  {
    skill: "egg_pet",
    mode: "STUDIO_BUILDER",
    channel: "STUDIO_PLUGIN",
    prompt: "Build a weighted egg hatching and pet inventory system in Roblox Studio",
    response:
      "Keep all drop weights and currency checks strictly on the server in `ServerScriptService.NovaEggServer`. Trigger hatches via `ReplicatedStorage.NovaRemotes.HatchEgg` with cooldown validation, returning the rolled pet table to the client UI.",
  },
  {
    skill: "combat_npc",
    mode: "STUDIO_BUILDER",
    channel: "STUDIO_PLUGIN",
    prompt: "Build a server-authoritative melee hit check and quest tracker in Roblox Studio",
    response:
      "Validate attack cooldowns, player distance (`<= 12` studs), and line-of-sight on the server before applying `Humanoid:TakeDamage()`. Update quest progress in player attributes and replicate UI updates via `RemoteEvent`.",
  },
  {
    skill: "api_security",
    mode: "MCP_ORCHESTRATOR",
    channel: "MCP_PROTOCOL",
    prompt: "Build a secure Node.js REST API endpoint with validation, Bearer auth, and safe errors",
    response:
      "Fail closed when the Bearer token is missing or invalid using constant-time comparison (`crypto.timingSafeEqual`). Validate body sizes and field types before execution, parameterize database queries, and return sanitized errors without stack traces.",
  },
  {
    skill: "compose_mvvm",
    mode: "MCP_ORCHESTRATOR",
    channel: "MCP_PROTOCOL",
    prompt: "Build a Jetpack Compose feature screen with ViewModel, StateFlow, and accessible controls",
    response:
      "Use a sealed `UiState` (`Loading`, `Success`, `Error`), expose `StateFlow` collected with `collectAsStateWithLifecycle()`, keep composables stateless where possible, assign `Modifier.testTag()` in `snake_case`, and enforce `48.dp` minimum touch targets.",
  },
  {
    skill: "debugging_lint",
    mode: "DEEP_REASONING",
    channel: "ENGINE_REASONING",
    prompt: "Debug deprecated Luau wait calls and unguarded Instance.new parent performance issues",
    response:
      "Replace `wait()`, `spawn()`, and `delay()` with `task.wait()`, `task.spawn()`, and `task.delay()`. Add `--!strict` at line 1, remove the second `parent` argument from `Instance.new(className)` so properties are configured before parenting, and guard `DataStore` calls with `pcall`.",
  },
  {
    skill: "testing_strategy",
    mode: "MCP_ORCHESTRATOR",
    channel: "MCP_PROTOCOL",
    prompt: "Build an automated verification strategy for API routes and UI state logic",
    response:
      "Write fast deterministic unit tests covering happy paths, auth failure (401/403), malformed payloads (400), SSRF/injection guards, and state transitions. Prefer pure helper tests and local JVM Robolectric checks before shipping.",
  },
]);

/**
 * Detects code language when omitted.
 */
export function detectCodeLanguage(code = "", hint = "") {
  const cleanHint = String(hint || "").trim().toLowerCase();
  if (cleanHint) {
    if (cleanHint === "lua" || cleanHint === "luau") return "luau";
    if (cleanHint === "js" || cleanHint === "node" || cleanHint === "javascript") return "javascript";
    if (cleanHint === "ts" || cleanHint === "typescript") return "typescript";
    if (cleanHint === "kt" || cleanHint === "kotlin") return "kotlin";
    if (cleanHint === "json") return "json";
    return cleanHint;
  }
  const text = String(code || "");
  if (/^\s*--!strict|\blocal\s+\w+|\bInstance\.new\b|\bgame:GetService\b|\bend\s*$/m.test(text)) return "luau";
  if (/^\s*\{[\s\S]*\}\s*$|^\s*\[[\s\S]*\]\s*$/.test(text.trim())) return "json";
  if (/\bfun\s+\w+\(|\bval\s+\w+\s*[:=]|\bStateFlow\b|\b@Composable\b/.test(text)) return "kotlin";
  if (/\binterface\s+\w+|:\s*(string|number|boolean)\b/.test(text)) return "typescript";
  return "javascript";
}

function countKeyword(text, regex) {
  const m = text.match(regex);
  return m ? m.length : 0;
}

/**
 * Zero-dependency static analyzer, security critic, and deterministic auto-fixer
 * for Luau/Lua, JavaScript/TypeScript, Kotlin, and JSON.
 */
export function analyzeAndLintCode({ code = "", language = "" } = {}) {
  const raw = String(code || "");
  const lang = detectCodeLanguage(raw, language);
  const issues = [];
  const lines = raw.split(/\r?\n/);

  if (!raw.trim()) {
    return {
      language: lang,
      score: 0,
      grade: "D",
      issueCount: 1,
      issues: [{ severity: "error", line: 1, rule: "empty-code", message: "Code input is empty.", suggestion: "Provide source code to analyze." }],
      autoFixedCode: "",
      appliedFixes: [],
    };
  }

  let autoFixed = raw;
  const appliedFixes = [];

  // Universal secret check.
  lines.forEach((line, idx) => {
    if (SECRET_RE.test(line)) {
      issues.push({
        severity: "error",
        line: idx + 1,
        rule: "no-hardcoded-secret",
        message: "Potential hardcoded API key or token detected.",
        suggestion: "Move credentials to environment variables or secure Secrets storage.",
      });
    }
  });

  if (lang === "json") {
    try {
      const parsed = JSON.parse(raw);
      autoFixed = JSON.stringify(parsed, null, 2);
      if (autoFixed !== raw.trim()) appliedFixes.push("Formatted JSON indentation");
    } catch (err) {
      issues.push({
        severity: "error",
        line: 1,
        rule: "invalid-json",
        message: `JSON syntax error: ${err.message}`,
        suggestion: "Check trailing commas, quotes, and matching braces.",
      });
    }
  } else if (lang === "luau") {
    if (!/^\s*--!strict/.test(raw)) {
      issues.push({
        severity: "info",
        line: 1,
        rule: "luau-strict-header",
        message: "Missing `--!strict` type-checking header.",
        suggestion: "Add `--!strict` at line 1 to catch type bugs before Play Solo.",
      });
      autoFixed = `--!strict\n${autoFixed}`;
      appliedFixes.push("Prepended --!strict header");
    }

    lines.forEach((line, idx) => {
      const trimmed = line.trim();
      if (trimmed.startsWith("--")) return;
      if (/\bloadstring\s*\(/.test(line)) {
        issues.push({
          severity: "error",
          line: idx + 1,
          rule: "no-loadstring",
          message: "Dynamic code execution (`loadstring`) is unsafe and disallowed.",
          suggestion: "Use explicit ModuleScripts or safe lookup tables instead.",
        });
      }
      if (/(?<![\w.])wait\s*\(/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "deprecated-wait",
          message: "Deprecated `wait()` detected.",
          suggestion: "Replace with `task.wait()` for accurate scheduling.",
        });
      }
      if (/(?<![\w.])spawn\s*\(/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "deprecated-spawn",
          message: "Deprecated `spawn()` detected.",
          suggestion: "Replace with `task.spawn()`.",
        });
      }
      if (/(?<![\w.])delay\s*\(/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "deprecated-delay",
          message: "Deprecated `delay()` detected.",
          suggestion: "Replace with `task.delay()`.",
        });
      }
      if (/Instance\.new\s*\(\s*["'][^"']+["']\s*,/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "instance-new-parent-arg",
          message: "Passing parent to `Instance.new(class, parent)` hurts replication performance.",
          suggestion: "Configure properties first and assign `.Parent` last.",
        });
      }
    });

    if (/\b(GetAsync|SetAsync|UpdateAsync|RemoveAsync)\s*\(/.test(raw) && !/\bpcall\s*\(/.test(raw)) {
      issues.push({
        severity: "error",
        line: 1,
        rule: "datastore-requires-pcall",
        message: "DataStore call found without `pcall` error handling.",
        suggestion: "Wrap DataStore network calls inside `pcall` with retry backoff.",
      });
    }

    // Check rough block balance (strip single-line comments and strings).
    const stripped = raw
      .replace(/--[^\n]*/g, "")
      .replace(/(["'])(?:\\.|(?!\1).)*\1/g, '""');
    const opens =
      countKeyword(stripped, /\bfunction\b/g) +
      countKeyword(stripped, /\bthen\b/g) +
      countKeyword(stripped, /\bdo\b/g);
    const closes = countKeyword(stripped, /\bend\b/g);
    if (opens !== closes) {
      issues.push({
        severity: "warning",
        line: lines.length,
        rule: "luau-block-balance",
        message: `Possible mismatched block count (${opens} opener(s) vs ${closes} 'end').`,
        suggestion: "Verify every `function`, `if...then`, and `for/while...do` closes with `end`.",
      });
    }

    // Safe deterministic replacements for deprecated globals.
    const nextWait = autoFixed.replace(/(?<![\w.])wait\s*\(/g, "task.wait(");
    if (nextWait !== autoFixed) {
      autoFixed = nextWait;
      appliedFixes.push("Replaced wait() with task.wait()");
    }
    const nextSpawn = autoFixed.replace(/(?<![\w.])spawn\s*\(/g, "task.spawn(");
    if (nextSpawn !== autoFixed) {
      autoFixed = nextSpawn;
      appliedFixes.push("Replaced spawn() with task.spawn()");
    }
    const nextDelay = autoFixed.replace(/(?<![\w.])delay\s*\(/g, "task.delay(");
    if (nextDelay !== autoFixed) {
      autoFixed = nextDelay;
      appliedFixes.push("Replaced delay() with task.delay()");
    }
  } else if (lang === "javascript" || lang === "typescript") {
    lines.forEach((line, idx) => {
      if (/\beval\s*\(|\bnew\s+Function\s*\(/.test(line)) {
        issues.push({
          severity: "error",
          line: idx + 1,
          rule: "no-dynamic-eval",
          message: "Dynamic code execution (`eval` / `new Function`) is prohibited.",
          suggestion: "Use JSON parsing or explicit dispatch maps instead.",
        });
      }
      if (/\.innerHTML\s*=/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "xss-innerhtml",
          message: "Direct `innerHTML` assignment may introduce XSS vulnerabilities.",
          suggestion: "Use `textContent` or safe DOM creation (`createElement`).",
        });
      }
      if (/http:\/\/(?!127\.0\.0\.1|localhost)/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "prefer-https",
          message: "Insecure `http://` URL detected.",
          suggestion: "Use `https://` for external requests.",
        });
      }
    });
    if (/\bJSON\.parse\s*\(/.test(raw) && !/\btry\s*\{/.test(raw)) {
      issues.push({
        severity: "info",
        line: 1,
        rule: "json-parse-try-catch",
        message: "`JSON.parse()` is called without a `try/catch` block.",
        suggestion: "Guard untrusted JSON parsing to prevent runtime crashes.",
      });
    }
    const braceDiff = (raw.match(/\{/g) || []).length - (raw.match(/\}/g) || []).length;
    if (braceDiff !== 0) {
      issues.push({
        severity: "error",
        line: lines.length,
        rule: "unbalanced-braces",
        message: `Unbalanced curly braces (diff=${braceDiff}).`,
        suggestion: "Check for a missing `{` or `}`.",
      });
    }
  } else if (lang === "kotlin") {
    lines.forEach((line, idx) => {
      if (/\bGlobalScope\.launch\b/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "no-global-scope",
          message: "`GlobalScope.launch` can leak coroutines across lifecycles.",
          suggestion: "Use `viewModelScope` or a lifecycle-aware coroutine scope.",
        });
      }
      if (/\brunBlocking\b/.test(line)) {
        issues.push({
          severity: "warning",
          line: idx + 1,
          rule: "avoid-run-blocking",
          message: "`runBlocking` can freeze the Android UI thread.",
          suggestion: "Prefer `suspend` functions inside a coroutine scope.",
        });
      }
      if (/!!/.test(line) && !line.trim().startsWith("//")) {
        issues.push({
          severity: "info",
          line: idx + 1,
          rule: "avoid-force-unwrap",
          message: "Non-null assertion (`!!`) risks `NullPointerException`.",
          suggestion: "Use safe calls (`?.`), Elvis (`?:`), or `requireNotNull()`.",
        });
      }
    });
    const braceDiff = (raw.match(/\{/g) || []).length - (raw.match(/\}/g) || []).length;
    if (braceDiff !== 0) {
      issues.push({
        severity: "error",
        line: lines.length,
        rule: "unbalanced-braces",
        message: `Unbalanced curly braces (diff=${braceDiff}).`,
        suggestion: "Check for a missing `{` or `}`.",
      });
    }
  }

  let penalty = 0;
  for (const issue of issues) {
    if (issue.severity === "error") penalty += 25;
    else if (issue.severity === "warning") penalty += 10;
    else penalty += 3;
  }
  const score = Math.max(0, Math.min(100, 100 - penalty));
  const grade = score >= 90 ? "A" : score >= 75 ? "B" : score >= 55 ? "C" : "D";

  return {
    language: lang,
    score,
    grade,
    issueCount: issues.length,
    issues,
    autoFixedCode: autoFixed,
    appliedFixes,
  };
}

/**
 * Generates a surgical unified-style line diff between two versions of a file.
 */
export function buildDiffPatch({ original = "", modified = "", filename = "script.luau" } = {}) {
  const aLines = String(original || "").split(/\r?\n/);
  const bLines = String(modified || "").split(/\r?\n/);
  const diffLines = [`--- a/${sanitizeText(filename, 80)}`, `+++ b/${sanitizeText(filename, 80)}`];
  let added = 0;
  let removed = 0;
  const maxLen = Math.max(aLines.length, bLines.length);
  for (let i = 0; i < maxLen; i += 1) {
    const a = aLines[i];
    const b = bLines[i];
    if (a === b) {
      diffLines.push(`  ${a ?? ""}`);
    } else {
      if (a !== undefined) {
        diffLines.push(`- ${a}`);
        removed += 1;
      }
      if (b !== undefined) {
        diffLines.push(`+ ${b}`);
        added += 1;
      }
    }
  }
  return {
    filename: sanitizeText(filename, 80),
    added,
    removed,
    changed: added > 0 || removed > 0,
    patch: diffLines.join("\n"),
  };
}

const BLUEPRINTS = {
  datastore: {
    id: "roblox_datastore_leaderstats",
    title: "Roblox DataStore + Leaderstats (Retry-Safe)",
    platform: "ROBLOX_STUDIO",
    summary: "Server-authoritative player currency/stats persistence with pcall, exponential backoff, periodic auto-save, and BindToClose.",
    files: [
      {
        targetPath: "ServerScriptService",
        name: "NovaDataStoreService",
        className: "Script",
        language: "luau",
        source: `--!strict
-- Generated by NOVA Builder Engine — Retry-Safe DataStore + Leaderstats
local DataStoreService = game:GetService("DataStoreService")
local Players = game:GetService("Players")

local STORE_NAME = "NovaPlayerData_v1"
local playerStore = DataStoreService:GetDataStore(STORE_NAME)
local MAX_RETRIES = 3

local function withRetry<T>(operation: () -> T): (boolean, T | string)
\tlocal lastErr = "Unknown error"
\tfor attempt = 1, MAX_RETRIES do
\t\tlocal ok, result = pcall(operation)
\t\tif ok then
\t\t\treturn true, result
\t\tend
\t\tlastErr = tostring(result)
\t\ttask.wait(0.5 * (2 ^ (attempt - 1)))
\tend
\treturn false, lastErr
end

local function loadPlayerData(player: Player)
\tlocal key = "player_" .. tostring(player.UserId)
\tlocal ok, data = withRetry(function()
\t\treturn playerStore:GetAsync(key)
\tend)
\tlocal stats = Instance.new("Folder")
\tstats.Name = "leaderstats"
\tlocal coins = Instance.new("IntValue")
\tcoins.Name = "Coins"
\tcoins.Value = if ok and type(data) == "table" and type(data.Coins) == "number" then data.Coins else 0
\tcoins.Parent = stats
\tstats.Parent = player
end

local function savePlayerData(player: Player)
\tlocal stats = player:FindFirstChild("leaderstats")
\tlocal coins = if stats then stats:FindFirstChild("Coins") else nil
\tif not coins or not coins:IsA("IntValue") then return end
\tlocal key = "player_" .. tostring(player.UserId)
\tlocal payload = { Coins = coins.Value, UpdatedAt = os.time() }
\twithRetry(function()
\t\tplayerStore:UpdateAsync(key, function()
\t\t\treturn payload
\t\tend)
\t\treturn true
\tend)
end

Players.PlayerAdded:Connect(loadPlayerData)
Players.PlayerRemoving:Connect(savePlayerData)

game:BindToClose(function()
\tfor _, player in ipairs(Players:GetPlayers()) do
\t\tsavePlayerData(player)
\tend
end)

task.spawn(function()
\twhile task.wait(60) do
\t\tfor _, player in ipairs(Players:GetPlayers()) do
\t\t\tsavePlayerData(player)
\t\tend
\tend
end)
`,
      },
    ],
    studioOperations: [
      { action: "create_or_update_script", targetPath: "ServerScriptService", name: "NovaDataStoreService", className: "Script" },
    ],
    verificationChecklist: [
      "Enable Studio Access to API Services in Game Settings -> Security.",
      "Verify `leaderstats.Coins` spawns cleanly in Explorer under Players.<You>.",
      "Confirm leaving Play Solo saves without red errors in Output.",
    ],
  },
  shop_gui: {
    id: "roblox_purple_shop_gui",
    title: "Roblox Purple Shop ScreenGui + Server Validator",
    platform: "ROBLOX_STUDIO",
    summary: "NOVA-themed violet Shop HUD paired with server-authoritative RemoteFunction purchase validation.",
    files: [
      {
        targetPath: "ServerScriptService",
        name: "NovaShopServer",
        className: "Script",
        language: "luau",
        source: `--!strict
-- Generated by NOVA Builder Engine — Server-Authoritative Shop Handler
local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local remotes = ReplicatedStorage:FindFirstChild("NovaRemotes") or Instance.new("Folder")
remotes.Name = "NovaRemotes"
remotes.Parent = ReplicatedStorage

local purchaseFn = remotes:FindFirstChild("PurchaseItem") or Instance.new("RemoteFunction")
purchaseFn.Name = "PurchaseItem"
purchaseFn.Parent = remotes

local CATALOG: { [string]: number } = {
\tVioletSpeed = 100,
\tNeonJump = 150,
\tStarAura = 250,
}

purchaseFn.OnServerInvoke = function(player: Player, itemId: unknown)
\tif type(itemId) ~= "string" then
\t\treturn { ok = false, error = "Invalid item ID." }
\tend
\tlocal price = CATALOG[itemId]
\tif not price then
\t\treturn { ok = false, error = "Item not found." }
\tend
\tlocal stats = player:FindFirstChild("leaderstats")
\tlocal coins = if stats then stats:FindFirstChild("Coins") else nil
\tif not coins or not coins:IsA("IntValue") or coins.Value < price then
\t\treturn { ok = false, error = "Not enough Coins." }
\tend
\tcoins.Value -= price
\tplayer:SetAttribute("Owned_" .. itemId, true)
\treturn { ok = true, itemId = itemId, remaining = coins.Value }
end

Players.PlayerAdded:Connect(function(player)
\tif not player:FindFirstChild("leaderstats") then
\t\tlocal stats = Instance.new("Folder")
\t\tstats.Name = "leaderstats"
\t\tlocal coins = Instance.new("IntValue")
\t\tcoins.Name = "Coins"
\t\tcoins.Value = 300
\t\tcoins.Parent = stats
\t\tstats.Parent = player
\tend
end)
`,
      },
      {
        targetPath: "StarterPlayer.StarterPlayerScripts",
        name: "NovaShopClient",
        className: "LocalScript",
        language: "luau",
        source: `--!strict
-- Generated by NOVA Builder Engine — Purple Shop ScreenGui Builder
local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local player = Players.LocalPlayer
local playerGui = player:WaitForChild("PlayerGui")
local purchaseFn = ReplicatedStorage:WaitForChild("NovaRemotes"):WaitForChild("PurchaseItem") :: RemoteFunction

local screenGui = Instance.new("ScreenGui")
screenGui.Name = "NovaShopGui"
screenGui.ResetOnSpawn = false

local panel = Instance.new("Frame")
panel.Size = UDim2.fromOffset(280, 210)
panel.Position = UDim2.new(0, 18, 0.5, -105)
panel.BackgroundColor3 = Color3.fromRGB(22, 18, 36)
panel.BorderSizePixel = 0
local corner = Instance.new("UICorner")
corner.CornerRadius = UDim.new(0, 14)
corner.Parent = panel
local stroke = Instance.new("UIStroke")
stroke.Color = Color3.fromRGB(147, 51, 234)
stroke.Thickness = 1.5
stroke.Parent = panel

local title = Instance.new("TextLabel")
title.Size = UDim2.new(1, -24, 0, 32)
title.Position = UDim2.fromOffset(12, 10)
title.BackgroundTransparency = 1
title.Text = "NOVA SHOP"
title.TextColor3 = Color3.fromRGB(233, 213, 255)
title.Font = Enum.Font.GothamBold
title.TextSize = 18
title.TextXAlignment = Enum.TextXAlignment.Left
title.Parent = panel

local statusLabel = Instance.new("TextLabel")
statusLabel.Size = UDim2.new(1, -24, 0, 24)
statusLabel.Position = UDim2.new(0, 12, 1, -30)
statusLabel.BackgroundTransparency = 1
statusLabel.Text = "Powered by Nova Inc."
statusLabel.TextColor3 = Color3.fromRGB(167, 139, 250)
statusLabel.Font = Enum.Font.Gotham
statusLabel.TextSize = 12
statusLabel.Parent = panel

local ITEMS = {
\t{ id = "VioletSpeed", label = "Violet Speed  •  100" },
\t{ id = "NeonJump", label = "Neon Jump  •  150" },
\t{ id = "StarAura", label = "Star Aura  •  250" },
}

for idx, item in ipairs(ITEMS) do
\tlocal btn = Instance.new("TextButton")
\tbtn.Size = UDim2.new(1, -24, 0, 36)
\tbtn.Position = UDim2.fromOffset(12, 48 + (idx - 1) * 42)
\tbtn.BackgroundColor3 = Color3.fromRGB(124, 58, 237)
\tbtn.TextColor3 = Color3.fromRGB(255, 255, 255)
\tbtn.Font = Enum.Font.GothamSemibold
\tbtn.TextSize = 14
\tbtn.Text = item.label
\tlocal btnCorner = Instance.new("UICorner")
\tbtnCorner.CornerRadius = UDim.new(0, 10)
\tbtnCorner.Parent = btn
\tbtn.Activated:Connect(function()
\t\tlocal ok, res = pcall(function()
\t\t\treturn purchaseFn:InvokeServer(item.id)
\t\tend)
\t\tif ok and type(res) == "table" and res.ok then
\t\t\tstatusLabel.Text = "Purchased " .. item.id .. " (" .. tostring(res.remaining) .. " left)"
\t\telse
\t\t\tstatusLabel.Text = if ok and type(res) == "table" then tostring(res.error) else "Request failed"
\t\tend
\tend)
\tbtn.Parent = panel
end

panel.Parent = screenGui
screenGui.Parent = playerGui
`,
      },
    ],
    studioOperations: [
      { action: "create_instance", targetPath: "ReplicatedStorage", name: "NovaRemotes", className: "Folder" },
      { action: "create_or_update_script", targetPath: "ServerScriptService", name: "NovaShopServer", className: "Script" },
      { action: "create_or_update_script", targetPath: "StarterPlayer.StarterPlayerScripts", name: "NovaShopClient", className: "LocalScript" },
    ],
    verificationChecklist: [
      "Confirm clicking a shop button deducts Coins on the server only.",
      "Verify invalid item names are rejected by `NovaShopServer`.",
      "Check GUI fits cleanly on mobile and desktop viewports.",
    ],
  },
  obby_checkpoint: {
    id: "roblox_obby_checkpoints",
    title: "Roblox Obby Checkpoints + Neon Teleporter",
    platform: "ROBLOX_STUDIO",
    summary: "Anchored purple neon checkpoint pads using CollectionService tags and server-side debounce tracking.",
    files: [
      {
        targetPath: "ServerScriptService",
        name: "NovaCheckpointSystem",
        className: "Script",
        language: "luau",
        source: `--!strict
-- Generated by NOVA Builder Engine — Obby Checkpoint & Teleporter System
local CollectionService = game:GetService("CollectionService")
local Players = game:GetService("Players")

local TAG = "NovaCheckpoint"
local stageParts: { [number]: BasePart } = {}
local debounce: { [number]: number } = {}

local function registerPad(instance: Instance)
\tif not instance:IsA("BasePart") then return end
\tlocal stage = tonumber(instance:GetAttribute("Stage")) or 1
\tstageParts[stage] = instance
\tinstance.Anchored = true
\tinstance.Touched:Connect(function(hit)
\t\tlocal char = hit.Parent
\t\tlocal player = if char then Players:GetPlayerFromCharacter(char) else nil
\t\tif not player then return end
\t\tlocal now = os.clock()
\t\tif (debounce[player.UserId] or 0) > now then return end
\t\tdebounce[player.UserId] = now + 0.75
\t\tlocal stats = player:FindFirstChild("leaderstats")
\t\tlocal stageValue = if stats then stats:FindFirstChild("Stage") else nil
\t\tif stageValue and stageValue:IsA("IntValue") and stage > stageValue.Value then
\t\t\tstageValue.Value = stage
\t\tend
\tend)
end

for _, inst in ipairs(CollectionService:GetTagged(TAG)) do
\tregisterPad(inst)
end
CollectionService:GetInstanceAddedSignal(TAG):Connect(registerPad)

Players.PlayerAdded:Connect(function(player)
\tlocal stats = player:FindFirstChild("leaderstats") or Instance.new("Folder")
\tstats.Name = "leaderstats"
\tlocal stageValue = Instance.new("IntValue")
\tstageValue.Name = "Stage"
\tstageValue.Value = 1
\tstageValue.Parent = stats
\tstats.Parent = player

\tplayer.CharacterAdded:Connect(function(character)
\t\ttask.wait(0.15)
\t\tlocal target = stageParts[stageValue.Value]
\t\tif target then
\t\t\tcharacter:PivotTo(target.CFrame + Vector3.new(0, 4, 0))
\t\tend
\tend)
end)
`,
      },
    ],
    studioOperations: [
      { action: "create_instance", targetPath: "Workspace", name: "NovaCheckpoints", className: "Folder" },
      { action: "create_instance", targetPath: "Workspace.NovaCheckpoints", name: "Checkpoint_1", className: "Part" },
      { action: "create_or_update_script", targetPath: "ServerScriptService", name: "NovaCheckpointSystem", className: "Script" },
    ],
    verificationChecklist: [
      "Tag each checkpoint Part with `NovaCheckpoint` and set numeric Attribute `Stage`.",
      "Confirm touching Stage 2 advances `leaderstats.Stage` and respawns above the pad.",
    ],
  },
  mansion_prototype: {
    id: "roblox_mansion_prototype",
    title: "Roblox Prototype Mansion + Lighting + Doors",
    platform: "ROBLOX_STUDIO",
    summary: "Anchored prototype-first shell under Workspace.NovaPrototypeRoot with warm PointLights and ProximityPrompt doors.",
    files: [
      {
        targetPath: "ServerScriptService",
        name: "NovaMansionBuilder",
        className: "Script",
        language: "luau",
        source: `--!strict
-- Generated by NOVA Builder Engine — Prototype Mansion Shell & Doors
local TweenService = game:GetService("TweenService")

local existing = workspace:FindFirstChild("NovaPrototypeRoot")
if existing then existing:Destroy() end

local root = Instance.new("Folder")
root.Name = "NovaPrototypeRoot"

local function makePart(name: string, size: Vector3, pos: Vector3, color: Color3, material: Enum.Material): Part
\tlocal p = Instance.new("Part")
\tp.Name = name
\tp.Size = size
\tp.Position = pos
\tp.Anchored = true
\tp.Color = color
\tp.Material = material
\tp.Parent = root
\treturn p
end

makePart("Foundation", Vector3.new(56, 2, 44), Vector3.new(0, 1, 0), Color3.fromRGB(40, 34, 62), Enum.Material.SmoothPlastic)
makePart("BackWall", Vector3.new(56, 18, 2), Vector3.new(0, 11, -21), Color3.fromRGB(56, 48, 86), Enum.Material.Concrete)
makePart("LeftWall", Vector3.new(2, 18, 44), Vector3.new(-27, 11, 0), Color3.fromRGB(56, 48, 86), Enum.Material.Concrete)
makePart("RightWall", Vector3.new(2, 18, 44), Vector3.new(27, 11, 0), Color3.fromRGB(56, 48, 86), Enum.Material.Concrete)

local lamp = makePart("CourtyardLight", Vector3.new(2, 2, 2), Vector3.new(0, 16, 0), Color3.fromRGB(168, 85, 247), Enum.Material.Neon)
local light = Instance.new("PointLight")
light.Color = Color3.fromRGB(216, 180, 254)
light.Brightness = 2
light.Range = 28
light.Parent = lamp

local door = makePart("FrontDoor", Vector3.new(8, 12, 1), Vector3.new(0, 8, 21), Color3.fromRGB(124, 58, 237), Enum.Material.SmoothPlastic)
local prompt = Instance.new("ProximityPrompt")
prompt.ActionText = "Toggle Door"
prompt.ObjectText = "NOVA Mansion"
prompt.MaxActivationDistance = 10
local isOpen = false
local closedCf = door.CFrame
local openCf = door.CFrame * CFrame.new(8, 0, 0)
prompt.Triggered:Connect(function()
\tisOpen = not isOpen
\tTweenService:Create(door, TweenInfo.new(0.45, Enum.EasingStyle.Quad), { CFrame = if isOpen then openCf else closedCf }):Play()
end)
prompt.Parent = door

root.Parent = workspace
`,
      },
    ],
    studioOperations: [
      { action: "create_instance", targetPath: "Workspace", name: "NovaPrototypeRoot", className: "Folder" },
      { action: "create_or_update_script", targetPath: "ServerScriptService", name: "NovaMansionBuilder", className: "Script" },
    ],
    verificationChecklist: [
      "Verify all structural parts are anchored inside `Workspace.NovaPrototypeRoot`.",
      "Press E near `FrontDoor` in Play Solo to verify the TweenService door toggle.",
    ],
  },
  egg_pet: {
    id: "roblox_egg_hatch_system",
    title: "Roblox Weighted Egg Hatching System",
    platform: "ROBLOX_STUDIO",
    summary: "Server-side weighted RNG pet hatching with cooldowns, currency check, and RemoteFunction response.",
    files: [
      {
        targetPath: "ServerScriptService",
        name: "NovaEggHatchServer",
        className: "Script",
        language: "luau",
        source: `--!strict
-- Generated by NOVA Builder Engine — Weighted Egg Hatching Server
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local EGG_COST = 50
local COOLDOWN_SECONDS = 1.5
local lastHatch: { [number]: number } = {}

local POOL = {
\t{ name = "Violet Slime", rarity = "Common", weight = 60 },
\t{ name = "Nebula Fox", rarity = "Rare", weight = 28 },
\t{ name = "Starlight Dragon", rarity = "Epic", weight = 10 },
\t{ name = "Nova Sovereign", rarity = "Legendary", weight = 2 },
}

local function rollPet()
\tlocal total = 0
\tfor _, entry in ipairs(POOL) do total += entry.weight end
\tlocal pick = math.random() * total
\tlocal acc = 0
\tfor _, entry in ipairs(POOL) do
\t\tacc += entry.weight
\t\tif pick <= acc then return entry end
\tend
\treturn POOL[1]
end

local remotes = ReplicatedStorage:FindFirstChild("NovaRemotes") or Instance.new("Folder")
remotes.Name = "NovaRemotes"
remotes.Parent = ReplicatedStorage
local hatchFn = remotes:FindFirstChild("HatchEgg") or Instance.new("RemoteFunction")
hatchFn.Name = "HatchEgg"
hatchFn.Parent = remotes

hatchFn.OnServerInvoke = function(player: Player)
\tlocal now = os.clock()
\tif (lastHatch[player.UserId] or 0) > now then
\t\treturn { ok = false, error = "Cooling down." }
\tend
\tlocal stats = player:FindFirstChild("leaderstats")
\tlocal coins = if stats then stats:FindFirstChild("Coins") else nil
\tif not coins or not coins:IsA("IntValue") or coins.Value < EGG_COST then
\t\treturn { ok = false, error = "Need " .. tostring(EGG_COST) .. " Coins." }
\tend
\tlastHatch[player.UserId] = now + COOLDOWN_SECONDS
\tcoins.Value -= EGG_COST
\tlocal pet = rollPet()
\treturn { ok = true, pet = pet, remainingCoins = coins.Value }
end
`,
      },
    ],
    studioOperations: [
      { action: "create_instance", targetPath: "ReplicatedStorage", name: "NovaRemotes", className: "Folder" },
      { action: "create_or_update_script", targetPath: "ServerScriptService", name: "NovaEggHatchServer", className: "Script" },
    ],
    verificationChecklist: [
      "Verify egg RNG runs only on the server (never trust client-sent pet names).",
      "Confirm spam clicks hit the 1.5s cooldown guard.",
    ],
  },
  api_endpoint: {
    id: "nodejs_secure_api_route",
    title: "Secure Node.js REST API Endpoint",
    platform: "BACKEND_API",
    summary: "Fail-closed Bearer authentication, input validation, parameterized data access, and sanitized error responses.",
    files: [
      {
        targetPath: "src/routes",
        name: "resourceHandler.js",
        className: "Module",
        language: "javascript",
        source: `import crypto from "node:crypto";

function verifyToken(authHeader, expectedToken) {
  if (!expectedToken || typeof authHeader !== "string") return false;
  const match = authHeader.match(/^Bearer\\s+(.+)$/i);
  if (!match) return false;
  const a = Buffer.from(match[1].trim(), "utf8");
  const b = Buffer.from(expectedToken, "utf8");
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

export async function handleCreateItem(req, res, { sessionToken, db }) {
  try {
    if (!verifyToken(req.headers.authorization, sessionToken)) {
      res.writeHead(401, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ ok: false, error: "Unauthorized." }));
      return;
    }
    const name = typeof req.body?.name === "string" ? req.body.name.trim().slice(0, 80) : "";
    if (!name) {
      res.writeHead(400, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ ok: false, error: "name is required." }));
      return;
    }
    const created = await db.query("INSERT INTO items (name) VALUES ($1) RETURNING id, name", [name]);
    res.writeHead(201, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: true, item: created.rows[0] }));
  } catch {
    res.writeHead(500, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: false, error: "Internal server error." }));
  }
}
`,
      },
    ],
    studioOperations: [],
    verificationChecklist: [
      "Test 401 response when Authorization header is missing or invalid.",
      "Test 400 response when `name` is empty.",
      "Verify SQL uses bound parameters (`$1`).",
    ],
  },
  compose_feature: {
    id: "android_compose_mvvm_feature",
    title: "Android Jetpack Compose MVVM Screen + StateFlow",
    platform: "CODEBASE",
    summary: "Material 3 Compose screen backed by a ViewModel with sealed UiState, collectAsStateWithLifecycle, testTags, and 48.dp touch targets.",
    files: [
      {
        targetPath: "app/src/main/java/com/example/ui/feature",
        name: "FeatureScreen.kt",
        className: "Kotlin",
        language: "kotlin",
        source: `package com.example.ui.feature

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface FeatureUiState {
    data object Loading : FeatureUiState
    data class Success(val items: List<String>) : FeatureUiState
    data class Error(val message: String) : FeatureUiState
}

class FeatureViewModel : ViewModel() {
    private val _state = MutableStateFlow<FeatureUiState>(FeatureUiState.Success(emptyList()))
    val state: StateFlow<FeatureUiState> = _state.asStateFlow()

    fun refresh() {
        _state.value = FeatureUiState.Success(listOf("Item ready"))
    }
}

@Composable
fun FeatureScreen(viewModel: FeatureViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (val current = state) {
            FeatureUiState.Loading -> CircularProgressIndicator()
            is FeatureUiState.Error -> Text(current.message, color = MaterialTheme.colorScheme.error)
            is FeatureUiState.Success -> {
                current.items.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                Button(
                    onClick = viewModel::refresh,
                    modifier = Modifier.height(48.dp).testTag("feature_refresh_button"),
                ) {
                    Text("Refresh")
                }
            }
        }
    }
}
`,
      },
    ],
    studioOperations: [],
    verificationChecklist: [
      "Confirm state flows cleanly through `collectAsStateWithLifecycle()`.",
      "Verify all interactive controls have `>= 48.dp` touch targets and `testTag` modifiers.",
    ],
  },
};

/**
 * Selects and customizes a complete, lint-checked multi-file build blueprint for a prompt.
 */
export function scaffoldBuildBlueprint({ prompt = "", target = "auto" } = {}) {
  const cleanPrompt = sanitizeText(prompt, 2000);
  const lower = cleanPrompt.toLowerCase();
  const normTarget = String(target || "auto").toLowerCase().trim();

  let key = "";
  if (normTarget && Object.prototype.hasOwnProperty.call(BLUEPRINTS, normTarget)) {
    key = normTarget;
  } else if (/\b(datastore|leaderstats|save system|coins save|persistence)\b/.test(lower)) {
    key = "datastore";
  } else if (/\b(shop|store|hud|screengui|buy button|purchase)\b/.test(lower)) {
    key = "shop_gui";
  } else if (/\b(obby|checkpoint|teleporter|portal|parkour|stage)\b/.test(lower)) {
    key = "obby_checkpoint";
  } else if (/\b(mansion|house|building|courtyard|door|villa|castle)\b/.test(lower)) {
    key = "mansion_prototype";
  } else if (/\b(egg|pet|hatch|gacha|rarity)\b/.test(lower)) {
    key = "egg_pet";
  } else if (/\b(compose|kotlin|viewmodel|stateflow|android screen)\b/.test(lower)) {
    key = "compose_feature";
  } else if (/\b(api|endpoint|rest|backend|express|node\.js|route|server)\b/.test(lower)) {
    key = "api_endpoint";
  } else {
    key = "mansion_prototype";
  }

  const base = BLUEPRINTS[key];
  const files = base.files.map((file) => {
    const lint = analyzeAndLintCode({ code: file.source, language: file.language });
    return {
      ...file,
      lintScore: lint.score,
      lintGrade: lint.grade,
      lintIssues: lint.issues,
    };
  });

  return {
    id: base.id,
    goal: cleanPrompt || base.title,
    title: base.title,
    platform: base.platform,
    summary: base.summary,
    files,
    studioOperations: base.studioOperations,
    verificationChecklist: base.verificationChecklist,
    avgLintScore: Math.round(files.reduce((acc, f) => acc + f.lintScore, 0) / Math.max(1, files.length)),
    generatedAt: new Date().toISOString(),
  };
}

export function isBuildIntent(prompt = "") {
  const lower = String(prompt || "").toLowerCase();
  return /\b(build|create|scaffold|generate|make|write|implement)\b/.test(lower) &&
    /\b(datastore|leaderstats|shop|store|hud|screengui|obby|checkpoint|teleporter|mansion|house|door|egg|pet|hatch|api|endpoint|rest|compose|kotlin|viewmodel)\b/.test(lower);
}

export function formatBlueprintMarkdown(blueprint) {
  const lines = [
    `## ${blueprint.title}`,
    blueprint.summary,
    `Platform: \`${blueprint.platform}\` · Quality Score: **${blueprint.avgLintScore}/100**`,
    "",
  ];
  for (const file of blueprint.files) {
    lines.push(`### ${file.targetPath}.${file.name} (${file.className} · Grade ${file.lintGrade})`);
    lines.push("```" + file.language);
    lines.push(file.source.trim());
    lines.push("```");
    lines.push("");
  }
  if (blueprint.verificationChecklist?.length) {
    lines.push("### Verification Checklist");
    for (const check of blueprint.verificationChecklist) {
      lines.push(`- ${check}`);
    }
  }
  return lines.join("\n");
}
