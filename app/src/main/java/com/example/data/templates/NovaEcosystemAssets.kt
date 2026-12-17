package com.example.data.templates

import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.McpToolSpec

object NovaEcosystemAssets {

    // MCP is strictly scoped to non-Roblox-Studio orchestration, codebase, backend API, and read-only telemetry.
    // Direct Roblox Studio DataModel mutations execute exclusively via NOVA_CONNECT.server.lua (Studio Plugin).
    val mcpTools: List<McpToolSpec> = listOf(
        McpToolSpec(
            name = "nova_prompt",
            category = "NOVA Engine",
            description = "Send a deep engineering, mathematical, scientific, or architectural prompt to NOVA Engine.",
            requiredParams = listOf("prompt", "mode"),
            samplePayloadJson = """{"prompt":"Design a modular server-authoritative inventory and DataStoreService session-lock architecture.","mode":"DEEP_REASONING"}""",
        ),
        McpToolSpec(
            name = "nova_codebase_analyze",
            category = "Codebase & Software",
            description = "Analyze multi-language repositories, diagnose bugs, design refactors, and audit security boundaries via MCP.",
            requiredParams = listOf("language", "targetPath", "goal"),
            samplePayloadJson = """{"language":"typescript","targetPath":"src/server.ts","goal":"Audit auth middleware, rate limits, and input validation."}""",
        ),
        McpToolSpec(
            name = "nova_api_orchestrate",
            category = "Backend & APIs",
            description = "Orchestrate REST/GraphQL/database workflows, schema migrations, and webhook integrations outside Roblox Studio.",
            requiredParams = listOf("service", "operation", "payload"),
            samplePayloadJson = """{"service":"backend-api","operation":"health_and_schema_check","payload":{"strict":true}}""",
        ),
        McpToolSpec(
            name = "nova_verify_system",
            category = "Verification",
            description = "Run automated test verification, static checks, and invariant validation across non-Studio systems.",
            requiredParams = listOf("suite", "target"),
            samplePayloadJson = """{"suite":"unit_and_security","target":"all"}""",
        ),
        McpToolSpec(
            name = "nova_studio_telemetry_read",
            category = "Studio Telemetry (Read-Only)",
            description = "Read Roblox Studio connection status and pending queue telemetry (mutations require the Roblox Studio Plugin).",
            requiredParams = listOf("includeQueue"),
            samplePayloadJson = """{"includeQueue":true}""",
        ),
        McpToolSpec(
            name = "nova_project_sync",
            category = "Context Memory",
            description = "Synchronize workspace memory, architectural decisions, and audit summaries across clients via MCP.",
            requiredParams = listOf("projectId", "contextSummary"),
            samplePayloadJson = """{"projectId":"nova-core","contextSummary":"Studio plugin handles Roblox DataModel; MCP handles external tools."}""",
        ),
    )

    fun robloxStudioPluginSource(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
--!strict
--[[
    NOVA CONNECT — Official Roblox Studio Plugin
    Engine: NOVA Engine (Unified Ecosystem)
    Scope: Exclusive Roblox Studio connection & DataModel operations bridge.
    Security: Trusted local handlers only. No arbitrary dynamic code execution.
    Install: Save as a Local Plugin (.lua) in Roblox Studio Plugins folder.
]]

local HttpService = game:GetService("HttpService")
local ChangeHistoryService = game:GetService("ChangeHistoryService")
local Selection = game:GetService("Selection")
local CollectionService = game:GetService("CollectionService")

local BASE_URL = "$backendUrl"
local POLL_INTERVAL_SEC = 2.0
local MAX_RETRIES = 3

local isConnected = false
local autoReconnect = true
local sessionId = HttpService:GenerateGUID(false)
local executionHistory: { string } = {}

-- Allowed Instance classes for safe creation
local ALLOWED_CLASSES: { [string]: boolean } = {
    Folder = true, Model = true, Part = true, WedgePart = true,
    CornerWedgePart = true, MeshPart = true, SpawnLocation = true,
    Seat = true, TrussPart = true, Script = true,
    LocalScript = true, ModuleScript = true, RemoteEvent = true,
    RemoteFunction = true, ProximityPrompt = true, ClickDetector = true,
    Attachment = true, PointLight = true, SpotLight = true,
    SurfaceLight = true, SurfaceGui = true, BillboardGui = true,
    Decal = true, Texture = true, ParticleEmitter = true,
    Highlight = true, ScreenGui = true, Frame = true, TextButton = true,
    TextLabel = true, TextBox = true, ScrollingFrame = true,
    ImageLabel = true, ImageButton = true, UIListLayout = true,
    UIGridLayout = true, UICorner = true, UIStroke = true,
    UIGradient = true, Sound = true, SoundGroup = true,
    Humanoid = true, Animation = true, Tool = true,
}

-- DockWidget UI Setup
local toolbar = plugin:CreateToolbar("NOVA CONNECT")
local toggleButton = toolbar:CreateButton(
    "NOVA CONNECT",
    "Connect Roblox Studio directly to NOVA Engine",
    "rbxassetid://6031280882"
)

local widgetInfo = DockWidgetPluginGuiInfo.new(
    Enum.InitialDockState.Right,
    true, false, 340, 520, 280, 380
)
local widget = plugin:CreateDockWidgetPluginGui("NovaConnectWidget", widgetInfo)
widget.Title = "NOVA CONNECT • Studio Plugin"

local rootFrame = Instance.new("Frame")
rootFrame.Size = UDim2.fromScale(1, 1)
rootFrame.BackgroundColor3 = Color3.fromRGB(14, 10, 28)
rootFrame.Parent = widget

local padding = Instance.new("UIPadding")
padding.PaddingTop = UDim.new(0, 12)
padding.PaddingBottom = UDim.new(0, 12)
padding.PaddingLeft = UDim.new(0, 12)
padding.PaddingRight = UDim.new(0, 12)
padding.Parent = rootFrame

local layout = Instance.new("UIListLayout")
layout.Padding = UDim.new(0, 8)
layout.Parent = rootFrame

local statusLabel = Instance.new("TextLabel")
statusLabel.Size = UDim2.new(1, 0, 0, 28)
statusLabel.BackgroundColor3 = Color3.fromRGB(28, 20, 54)
statusLabel.TextColor3 = Color3.fromRGB(220, 205, 255)
statusLabel.Font = Enum.Font.GothamBold
statusLabel.TextSize = 13
statusLabel.Text = "NOVA CONNECT: Disconnected"
statusLabel.Parent = rootFrame
Instance.new("UICorner", statusLabel).CornerRadius = UDim.new(0, 8)

local connectBtn = Instance.new("TextButton")
connectBtn.Size = UDim2.new(1, 0, 0, 36)
connectBtn.BackgroundColor3 = Color3.fromRGB(147, 51, 234)
connectBtn.TextColor3 = Color3.new(1, 1, 1)
connectBtn.Font = Enum.Font.GothamBold
connectBtn.TextSize = 14
connectBtn.Text = "One-Click Connect"
connectBtn.Parent = rootFrame
Instance.new("UICorner", connectBtn).CornerRadius = UDim.new(0, 8)

local logBox = Instance.new("TextBox")
logBox.Size = UDim2.new(1, 0, 1, -84)
logBox.BackgroundColor3 = Color3.fromRGB(10, 7, 20)
logBox.TextColor3 = Color3.fromRGB(185, 210, 255)
logBox.Font = Enum.Font.Code
logBox.TextSize = 12
logBox.MultiLine = true
logBox.TextEditable = false
logBox.ClearTextOnFocus = false
logBox.TextXAlignment = Enum.TextXAlignment.Left
logBox.TextYAlignment = Enum.TextYAlignment.Top
logBox.Text = "[NOVA] Ready. Click 'One-Click Connect' to bind Studio."
logBox.Parent = rootFrame
Instance.new("UICorner", logBox).CornerRadius = UDim.new(0, 8)

local function appendLog(line: string)
    table.insert(executionHistory, 1, os.date("[%H:%M:%S] ") .. line)
    if #executionHistory > 30 then
        table.remove(executionHistory)
    end
    logBox.Text = table.concat(executionHistory, "\n")
end

local function resolvePath(pathStr: string): Instance?
    if pathStr == "" or pathStr == "game" then return game end
    local current: Instance = game
    for segment in string.gmatch(pathStr, "[^%.]+") do
        local child = current:FindFirstChild(segment)
        if not child then
            local ok, service = pcall(function() return game:GetService(segment) end)
            if ok and service then
                child = service
            end
        end
        if not child then return nil end
        current = child
    end
    return current
end

local function applyProperties(inst: Instance, props: { [string]: any })
    for key, val in pairs(props) do
        if typeof(val) == "table" and #val == 3 then
            if key == "Position" or key == "Size" or key == "Orientation" then
                (inst :: any)[key] = Vector3.new(val[1], val[2], val[3])
            elseif key == "Color" then
                (inst :: any)[key] = Color3.fromRGB(val[1], val[2], val[3])
            end
        elseif key == "Material" and typeof(val) == "string" then
            (inst :: any).Material = (Enum.Material :: any)[val]
        else
            pcall(function()
                (inst :: any)[key] = val
            end)
        end
    end
end

local function executeTrustedOperation(op: { [string]: any }): (boolean, string)
    local action = tostring(op.action or "")
    local recording = ChangeHistoryService:TryBeginRecording("NOVA: " .. action)

    local ok, result = pcall(function(): string
        if action == "create_or_update_script" then
            local parentInst = resolvePath(tostring(op.targetPath or "ServerScriptService"))
            assert(parentInst, "Target parent not found")
            local name = tostring(op.name or "NovaScript")
            local className = tostring(op.className or "Script")
            assert(className == "Script" or className == "LocalScript" or className == "ModuleScript", "Invalid script class")
            local existing = parentInst:FindFirstChild(name)
            local scriptInst: LuaSourceContainer
            if existing and existing:IsA("LuaSourceContainer") then
                scriptInst = existing
            else
                scriptInst = Instance.new(className) :: LuaSourceContainer
                scriptInst.Name = name
                scriptInst.Parent = parentInst
            end
            (scriptInst :: any).Source = tostring(op.source or "")
            return "Updated " .. scriptInst:GetFullName()

        elseif action == "create_instance" then
            local className = tostring(op.className or "Folder")
            assert(ALLOWED_CLASSES[className], "Class not in trusted allowlist: " .. className)
            local parentInst = resolvePath(tostring(op.targetPath or "Workspace"))
            assert(parentInst, "Parent path not found")
            local created = Instance.new(className)
            created.Name = tostring(op.name or className)
            if typeof(op.properties) == "table" then
                applyProperties(created, op.properties)
            end
            created.Parent = parentInst
            Selection:Set({ created })
            return "Created " .. created:GetFullName()

        elseif action == "set_properties" then
            local targetInst = resolvePath(tostring(op.targetPath or ""))
            assert(targetInst, "Target instance not found")
            if typeof(op.properties) == "table" then
                applyProperties(targetInst, op.properties)
            end
            return "Configured " .. targetInst:GetFullName()

        elseif action == "delete_instance" then
            assert(op.confirmDestructive == true, "Destructive action requires explicit confirmation")
            local targetInst = resolvePath(tostring(op.targetPath or ""))
            assert(targetInst and targetInst ~= game, "Invalid target for deletion")
            local fullName = targetInst:GetFullName()
            targetInst:Destroy()
            return "Deleted " .. fullName

        elseif action == "set_attribute" then
            local targetInst = resolvePath(tostring(op.targetPath or ""))
            assert(targetInst, "Target instance not found")
            targetInst:SetAttribute(tostring(op.key), op.value)
            return "Set attribute on " .. targetInst:GetFullName()

        elseif action == "add_tag" then
            local targetInst = resolvePath(tostring(op.targetPath or ""))
            assert(targetInst, "Target instance not found")
            CollectionService:AddTag(targetInst, tostring(op.tag))
            return "Tagged " .. targetInst:GetFullName()
        end

        error("Unsupported action: " .. action)
    end)

    if recording then
        ChangeHistoryService:FinishRecording(
            recording,
            if ok then Enum.FinishRecordingOperation.Commit else Enum.FinishRecordingOperation.Cancel
        )
    end
    return ok, tostring(result)
end

local function httpJson(method: string, path: string, bodyTable: any?): (boolean, any)
    local payload = if bodyTable then HttpService:JSONEncode(bodyTable) else nil
    local sessionToken = plugin:GetSetting("NovaSessionToken")
    local headers: { [string]: string } = { ["Content-Type"] = "application/json" }
    if typeof(sessionToken) == "string" and #sessionToken > 0 then
        headers["Authorization"] = "Bearer " .. sessionToken
    end
    for attempt = 1, MAX_RETRIES do
        local ok, response = pcall(function()
            return HttpService:RequestAsync({
                Url = BASE_URL .. path,
                Method = method,
                Headers = headers,
                Body = payload,
            })
        end)
        if ok and response.Success then
            local decodedOk, decoded = pcall(function()
                return HttpService:JSONDecode(response.Body)
            end)
            return true, if decodedOk then decoded else response.Body
        end
        task.wait(0.5 * attempt)
    end
    return false, "Request failed after retries"
end

local function syncExplorerSnapshot()
    local services = { "Workspace", "ReplicatedStorage", "ServerScriptService", "StarterGui" }
    local tree: { [string]: { string } } = {}
    for _, svcName in ipairs(services) do
        local svc = game:FindFirstChild(svcName)
        if svc then
            local children = {}
            for _, child in ipairs(svc:GetChildren()) do
                table.insert(children, child.Name .. " (" .. child.ClassName .. ")")
            end
            tree[svcName] = children
        end
    end
    httpJson("POST", "/api/roblox/plugin/sync", {
        sessionId = sessionId,
        placeName = game.Name,
        explorer = tree,
    })
end

local function startConnectionLoop()
    isConnected = true
    statusLabel.Text = "NOVA CONNECT: Online (" .. string.sub(sessionId, 1, 8) .. ")"
    connectBtn.Text = "Disconnect"
    appendLog("Connected to NOVA Engine backend.")
    syncExplorerSnapshot()

    task.spawn(function()
        while isConnected do
            local ok, pullData = httpJson("GET", "/api/roblox/plugin/pull", nil)
            if ok and typeof(pullData) == "table" and typeof(pullData.operations) == "table" then
                for _, op in ipairs(pullData.operations) do
                    local execOk, msg = executeTrustedOperation(op)
                    appendLog((if execOk then "OK: " else "ERR: ") .. msg)
                    httpJson("POST", "/api/roblox/plugin/ack", {
                        operationId = op.id or "",
                        status = if execOk then "SUCCESS" else "ERROR",
                        detail = msg,
                    })
                end
            elseif not ok and autoReconnect then
                statusLabel.Text = "NOVA CONNECT: Reconnecting..."
            else
                statusLabel.Text = "NOVA CONNECT: Online (" .. string.sub(sessionId, 1, 8) .. ")"
            end
            task.wait(POLL_INTERVAL_SEC)
        end
    end)
end

connectBtn.MouseButton1Click:Connect(function()
    if isConnected then
        isConnected = false
        statusLabel.Text = "NOVA CONNECT: Disconnected"
        connectBtn.Text = "One-Click Connect"
        appendLog("Disconnected cleanly.")
    else
        startConnectionLoop()
    end
end)

toggleButton.Click:Connect(function()
    widget.Enabled = not widget.Enabled
end)
    """.trimIndent()

    fun mcpServerSource(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
#!/usr/bin/env node
/**
 * NOVA MCP — Official Model Context Protocol Server
 * Scope: External AI clients, codebase/API/verification tools, and read-only Studio telemetry.
 * Note: Roblox Studio DataModel mutations execute strictly through NOVA_CONNECT.server.lua.
 * Transport: stdio JSON-RPC 2.0
 */
import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { CallToolRequestSchema, ListToolsRequestSchema } from "@modelcontextprotocol/sdk/types.js";

const NOVA_BASE_URL = process.env.NOVA_BACKEND_URL || "$backendUrl";
const NOVA_SESSION_TOKEN = process.env.NOVA_SESSION_TOKEN || "";

async function callNova(path, method = "GET", body = undefined) {
  const headers = { "Content-Type": "application/json", "Accept": "application/json" };
  if (NOVA_SESSION_TOKEN) {
    headers["Authorization"] = `Bearer ${'$'}{NOVA_SESSION_TOKEN}`;
  }
  const res = await fetch(`${'$'}{NOVA_BASE_URL}${'$'}{path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`NOVA HTTP ${'$'}{res.status}: ${'$'}{text}`);
  try { return JSON.parse(text); } catch { return { raw: text }; }
}

const server = new Server(
  { name: "nova-mcp", version: "2.1.0" },
  { capabilities: { tools: {} } }
);

server.setRequestHandler(ListToolsRequestSchema, async () => ({
  tools: [
    {
      name: "nova_manifest",
      description: "Inspect NOVA Engine manifest, version, and supported capabilities",
      inputSchema: { type: "object", properties: {} }
    },
    {
      name: "nova_studio_telemetry_read",
      description: "Read-only check of NOVA CONNECT Roblox Studio plugin session and pending queue",
      inputSchema: { type: "object", properties: {} }
    },
    {
      name: "nova_mcp_dispatch",
      description: "Invoke an authorized NOVA Engine MCP tool for codebase, API, math, or verification tasks",
      inputSchema: {
        type: "object",
        required: ["tool", "arguments"],
        properties: {
          tool: { type: "string" },
          arguments: { type: "object" }
        }
      }
    }
  ]
}));

server.setRequestHandler(CallToolRequestSchema, async (request) => {
  const { name, arguments: args = {} } = request.params;
  let data;
  if (name === "nova_manifest") {
    data = await callNova("/api/plugin/manifest");
  } else if (name === "nova_studio_telemetry_read") {
    const [status, pull] = await Promise.all([
      callNova("/api/roblox/plugin/status"),
      callNova("/api/roblox/plugin/pull")
    ]);
    data = { status, pull };
  } else if (name === "nova_mcp_dispatch") {
    data = await callNova("/api/roblox/plugin/mcp/dispatch", "POST", args);
  } else {
    throw new Error(`Unknown NOVA MCP tool: ${'$'}{name}`);
  }
  return { content: [{ type: "text", text: JSON.stringify(data, null, 2) }] };
});

const transport = new StdioServerTransport();
await server.connect(transport);
    """.trimIndent()

    fun mcpClientConfigJson(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
{
  "mcpServers": {
    "nova-engine": {
      "command": "node",
      "args": ["./nova-mcp-server.mjs"],
      "env": {
        "NOVA_BACKEND_URL": "$backendUrl"
      }
    }
  }
}
    """.trimIndent()
}
