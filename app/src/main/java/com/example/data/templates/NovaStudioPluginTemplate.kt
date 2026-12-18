package com.example.data.templates

import com.example.data.model.DEFAULT_NOVA_BACKEND_URL

/**
 * Full-featured, strict Luau source for the official NOVA CONNECT Roblox Studio DockWidget plugin.
 * Features a sleek obsidian-purple & violet theme, persistent chat history panel,
 * one-click connection status bar, and direct trusted tool dispatch triggers.
 */
object NovaStudioPluginTemplate {

    fun build(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
--!strict
--[[
    NOVA CONNECT — Official Roblox Studio Plugin UI (Full Edition)
    Engine: NOVA Engine (Unified Ecosystem • Gemini Helium)
    Theme: Obsidian Purple & Luminous Violet
    Features:
      • One-Click Connection Status Bar & Auto-Reconnect
      • Persistent Chat History Panel (/api/roblox/plugin/chat)
      • Direct Tool Dispatch Triggers (ChangeHistoryService-safe)
      • Operation & Audit Log Panel with Status Badges
      • Session Token Settings & Explorer Snapshot Sync
    Security: Trusted local allowlist handlers only. No arbitrary dynamic code execution.
    Install: Save as NOVA_CONNECT.server.lua in Roblox Studio's Plugins folder.
]]

local HttpService = game:GetService("HttpService")
local ChangeHistoryService = game:GetService("ChangeHistoryService")
local Selection = game:GetService("Selection")
local CollectionService = game:GetService("CollectionService")
local TweenService = game:GetService("TweenService")

local BASE_URL = "$backendUrl"
local PLUGIN_VERSION = "1.0.0"
local POLL_INTERVAL_SEC = 2.0
local MAX_RETRIES = 3
local MAX_CHAT_HISTORY = 40
local MAX_LOG_HISTORY = 40
local CHAT_SETTING_KEY = "NovaChatHistoryJson"
local TOKEN_SETTING_KEY = "NovaSessionToken"
local AUTOCONNECT_SETTING_KEY = "NovaAutoReconnect"

-- =========================================================================
-- Theme Palette: Obsidian Purple & Luminous Violet
-- =========================================================================
local THEME = {
    BgDeep = Color3.fromRGB(11, 8, 22),
    BgBase = Color3.fromRGB(16, 11, 32),
    Surface = Color3.fromRGB(24, 17, 46),
    SurfaceAlt = Color3.fromRGB(33, 24, 62),
    SurfaceHover = Color3.fromRGB(45, 32, 82),
    Stroke = Color3.fromRGB(92, 62, 168),
    StrokeSubtle = Color3.fromRGB(56, 39, 102),
    VioletPrimary = Color3.fromRGB(147, 51, 234),
    VioletBright = Color3.fromRGB(192, 132, 252),
    VioletSoft = Color3.fromRGB(168, 85, 247),
    VioletDark = Color3.fromRGB(68, 29, 128),
    CyanAccent = Color3.fromRGB(139, 211, 255),
    Emerald = Color3.fromRGB(74, 222, 128),
    Amber = Color3.fromRGB(251, 191, 36),
    Rose = Color3.fromRGB(251, 113, 133),
    TextPrimary = Color3.fromRGB(244, 240, 255),
    TextSecondary = Color3.fromRGB(186, 174, 220),
    TextMuted = Color3.fromRGB(134, 120, 172),
}

-- =========================================================================
-- State & Trusted Instance Allowlist
-- =========================================================================
type ChatEntry = {
    role: string,
    text: string,
    timestamp: string,
}

type LogEntry = {
    level: string,
    action: string,
    detail: string,
    timestamp: string,
}

local isConnected = false
local isConnecting = false
local autoReconnect = plugin:GetSetting(AUTOCONNECT_SETTING_KEY)
if typeof(autoReconnect) ~= "boolean" then
    autoReconnect = true
end
local sessionId = HttpService:GenerateGUID(false)
local activeTab = "chat"
local settingsExpanded = false
local pendingQueueCount = 0
local lastLatencyMs: number? = nil
local selectedAction = "create_or_update_script"
local chatHistory: { ChatEntry } = {}
local logHistory: { LogEntry } = {}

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

-- =========================================================================
-- UI Helpers
-- =========================================================================
local function round(inst: GuiObject, radius: number)
    local corner = Instance.new("UICorner")
    corner.CornerRadius = UDim.new(0, radius)
    corner.Parent = inst
end

local function stroke(inst: GuiObject, color: Color3, thickness: number?, transparency: number?): UIStroke
    local s = Instance.new("UIStroke")
    s.Color = color
    s.Thickness = thickness or 1
    s.Transparency = transparency or 0
    s.ApplyStrokeMode = Enum.ApplyStrokeMode.Border
    s.Parent = inst
    return s
end

local function pad(inst: GuiObject, top: number, bottom: number, left: number, right: number)
    local p = Instance.new("UIPadding")
    p.PaddingTop = UDim.new(0, top)
    p.PaddingBottom = UDim.new(0, bottom)
    p.PaddingLeft = UDim.new(0, left)
    p.PaddingRight = UDim.new(0, right)
    p.Parent = inst
end

local function makeGradient(parent: GuiObject, c0: Color3, c1: Color3, rotation: number?)
    local g = Instance.new("UIGradient")
    g.Color = ColorSequence.new(c0, c1)
    g.Rotation = rotation or 90
    g.Parent = parent
end

local function bindHover(btn: TextButton, normalColor: Color3, hoverColor: Color3)
    btn.MouseEnter:Connect(function()
        TweenService:Create(btn, TweenInfo.new(0.14), { BackgroundColor3 = hoverColor }):Play()
    end)
    btn.MouseLeave:Connect(function()
        TweenService:Create(btn, TweenInfo.new(0.14), { BackgroundColor3 = normalColor }):Play()
    end)
end

-- =========================================================================
-- DockWidget & Toolbar Setup
-- =========================================================================
local toolbar = plugin:CreateToolbar("NOVA CONNECT")
local toggleButton = toolbar:CreateButton(
    "NOVA CONNECT",
    "Open the NOVA CONNECT purple & violet AI Studio bridge",
    "rbxassetid://6031280882"
)

local widgetInfo = DockWidgetPluginGuiInfo.new(
    Enum.InitialDockState.Right,
    true, false, 380, 620, 310, 440
)
local widget = plugin:CreateDockWidgetPluginGui("NovaConnectWidget", widgetInfo)
widget.Title = "NOVA CONNECT • Studio Plugin v" .. PLUGIN_VERSION

local root = Instance.new("Frame")
root.Name = "NovaRoot"
root.Size = UDim2.fromScale(1, 1)
root.BackgroundColor3 = THEME.BgDeep
root.BorderSizePixel = 0
root.Parent = widget
makeGradient(root, THEME.BgBase, THEME.BgDeep, 135)
pad(root, 10, 10, 10, 10)

local rootLayout = Instance.new("UIListLayout")
rootLayout.Padding = UDim.new(0, 8)
rootLayout.SortOrder = Enum.SortOrder.LayoutOrder
rootLayout.Parent = root

-- =========================================================================
-- 1. Header Card + One-Click Connection Status Bar
-- =========================================================================
local headerCard = Instance.new("Frame")
headerCard.Name = "HeaderCard"
headerCard.LayoutOrder = 1
headerCard.Size = UDim2.new(1, 0, 0, 0)
headerCard.AutomaticSize = Enum.AutomaticSize.Y
headerCard.BackgroundColor3 = THEME.Surface
headerCard.BorderSizePixel = 0
headerCard.Parent = root
round(headerCard, 12)
stroke(headerCard, THEME.Stroke, 1, 0.25)
pad(headerCard, 10, 10, 12, 12)

local headerStack = Instance.new("UIListLayout")
headerStack.Padding = UDim.new(0, 8)
headerStack.SortOrder = Enum.SortOrder.LayoutOrder
headerStack.Parent = headerCard

local brandRow = Instance.new("Frame")
brandRow.LayoutOrder = 1
brandRow.Size = UDim2.new(1, 0, 0, 34)
brandRow.BackgroundTransparency = 1
brandRow.Parent = headerCard

local logoBadge = Instance.new("TextLabel")
logoBadge.Size = UDim2.fromOffset(32, 32)
logoBadge.BackgroundColor3 = THEME.VioletPrimary
logoBadge.TextColor3 = THEME.TextPrimary
logoBadge.Font = Enum.Font.GothamBold
logoBadge.TextSize = 15
logoBadge.Text = "N"
logoBadge.Parent = brandRow
round(logoBadge, 9)
makeGradient(logoBadge, THEME.VioletBright, THEME.VioletPrimary, 135)

local titleCol = Instance.new("Frame")
titleCol.Position = UDim2.fromOffset(42, 0)
titleCol.Size = UDim2.new(1, -84, 1, 0)
titleCol.BackgroundTransparency = 1
titleCol.Parent = brandRow

local titleLabel = Instance.new("TextLabel")
titleLabel.Size = UDim2.new(1, 0, 0, 18)
titleLabel.BackgroundTransparency = 1
titleLabel.TextXAlignment = Enum.TextXAlignment.Left
titleLabel.TextColor3 = THEME.TextPrimary
titleLabel.Font = Enum.Font.GothamBold
titleLabel.TextSize = 14
titleLabel.Text = "NOVA CONNECT"
titleLabel.Parent = titleCol

local subLabel = Instance.new("TextLabel")
subLabel.Position = UDim2.fromOffset(0, 18)
subLabel.Size = UDim2.new(1, 0, 0, 14)
subLabel.BackgroundTransparency = 1
subLabel.TextXAlignment = Enum.TextXAlignment.Left
subLabel.TextColor3 = THEME.VioletBright
subLabel.Font = Enum.Font.GothamMedium
subLabel.TextSize = 10
subLabel.Text = "v" .. PLUGIN_VERSION .. " • " .. game.Name .. " • " .. string.sub(sessionId, 1, 6)
subLabel.TextTruncate = Enum.TextTruncate.AtEnd
subLabel.Parent = titleCol

local settingsToggleBtn = Instance.new("TextButton")
settingsToggleBtn.AnchorPoint = Vector2.new(1, 0.5)
settingsToggleBtn.Position = UDim2.new(1, 0, 0.5, 0)
settingsToggleBtn.Size = UDim2.fromOffset(30, 30)
settingsToggleBtn.BackgroundColor3 = THEME.SurfaceAlt
settingsToggleBtn.TextColor3 = THEME.TextSecondary
settingsToggleBtn.Font = Enum.Font.GothamBold
settingsToggleBtn.TextSize = 13
settingsToggleBtn.Text = "CFG"
settingsToggleBtn.AutoButtonColor = false
settingsToggleBtn.Parent = brandRow
round(settingsToggleBtn, 8)
stroke(settingsToggleBtn, THEME.StrokeSubtle, 1)
bindHover(settingsToggleBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- One-Click Status Pill Row
local statusRow = Instance.new("Frame")
statusRow.LayoutOrder = 2
statusRow.Size = UDim2.new(1, 0, 0, 26)
statusRow.BackgroundColor3 = THEME.BgBase
statusRow.BorderSizePixel = 0
statusRow.Parent = headerCard
round(statusRow, 8)
stroke(statusRow, THEME.StrokeSubtle, 1)

local statusDot = Instance.new("Frame")
statusDot.AnchorPoint = Vector2.new(0, 0.5)
statusDot.Position = UDim2.new(0, 9, 0.5, 0)
statusDot.Size = UDim2.fromOffset(8, 8)
statusDot.BackgroundColor3 = THEME.Amber
statusDot.BorderSizePixel = 0
statusDot.Parent = statusRow
round(statusDot, 4)

local statusLabel = Instance.new("TextLabel")
statusLabel.Position = UDim2.fromOffset(24, 0)
statusLabel.Size = UDim2.new(1, -110, 1, 0)
statusLabel.BackgroundTransparency = 1
statusLabel.TextXAlignment = Enum.TextXAlignment.Left
statusLabel.TextColor3 = THEME.TextPrimary
statusLabel.Font = Enum.Font.GothamMedium
statusLabel.TextSize = 11
statusLabel.Text = "Disconnected • Ready"
statusLabel.TextTruncate = Enum.TextTruncate.AtEnd
statusLabel.Parent = statusRow

local telemetryBadge = Instance.new("TextLabel")
telemetryBadge.AnchorPoint = Vector2.new(1, 0.5)
telemetryBadge.Position = UDim2.new(1, -8, 0.5, 0)
telemetryBadge.Size = UDim2.fromOffset(80, 18)
telemetryBadge.BackgroundColor3 = THEME.VioletDark
telemetryBadge.TextColor3 = THEME.VioletBright
telemetryBadge.Font = Enum.Font.Code
telemetryBadge.TextSize = 10
telemetryBadge.Text = "Q:0 | --ms"
telemetryBadge.Parent = statusRow
round(telemetryBadge, 6)

-- One-Click Connect CTA Row
local connectRow = Instance.new("Frame")
connectRow.LayoutOrder = 3
connectRow.Size = UDim2.new(1, 0, 0, 34)
connectRow.BackgroundTransparency = 1
connectRow.Parent = headerCard

local connectBtn = Instance.new("TextButton")
connectBtn.Size = UDim2.new(1, -76, 1, 0)
connectBtn.BackgroundColor3 = THEME.VioletPrimary
connectBtn.TextColor3 = THEME.TextPrimary
connectBtn.Font = Enum.Font.GothamBold
connectBtn.TextSize = 12
connectBtn.Text = "One-Click Connect"
connectBtn.AutoButtonColor = false
connectBtn.Parent = connectRow
round(connectBtn, 9)
makeGradient(connectBtn, THEME.VioletSoft, THEME.VioletPrimary, 0)
stroke(connectBtn, THEME.VioletBright, 1, 0.55)

local syncQuickBtn = Instance.new("TextButton")
syncQuickBtn.AnchorPoint = Vector2.new(1, 0)
syncQuickBtn.Position = UDim2.new(1, 0, 0, 0)
syncQuickBtn.Size = UDim2.fromOffset(68, 34)
syncQuickBtn.BackgroundColor3 = THEME.SurfaceAlt
syncQuickBtn.TextColor3 = THEME.CyanAccent
syncQuickBtn.Font = Enum.Font.GothamBold
syncQuickBtn.TextSize = 11
syncQuickBtn.Text = "Sync"
syncQuickBtn.AutoButtonColor = false
syncQuickBtn.Parent = connectRow
round(syncQuickBtn, 9)
stroke(syncQuickBtn, THEME.Stroke, 1, 0.35)
bindHover(syncQuickBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- Collapsible Settings Panel
local settingsPanel = Instance.new("Frame")
settingsPanel.LayoutOrder = 4
settingsPanel.Visible = false
settingsPanel.Size = UDim2.new(1, 0, 0, 0)
settingsPanel.AutomaticSize = Enum.AutomaticSize.Y
settingsPanel.BackgroundColor3 = THEME.BgBase
settingsPanel.BorderSizePixel = 0
settingsPanel.Parent = headerCard
round(settingsPanel, 8)
stroke(settingsPanel, THEME.StrokeSubtle, 1)
pad(settingsPanel, 8, 8, 8, 8)

local settingsLayout = Instance.new("UIListLayout")
settingsLayout.Padding = UDim.new(0, 6)
settingsLayout.SortOrder = Enum.SortOrder.LayoutOrder
settingsLayout.Parent = settingsPanel

local tokenLabel = Instance.new("TextLabel")
tokenLabel.LayoutOrder = 1
tokenLabel.Size = UDim2.new(1, 0, 0, 14)
tokenLabel.BackgroundTransparency = 1
tokenLabel.TextXAlignment = Enum.TextXAlignment.Left
tokenLabel.TextColor3 = THEME.TextSecondary
tokenLabel.Font = Enum.Font.GothamMedium
tokenLabel.TextSize = 10
tokenLabel.Text = "Session Bearer Token (stored locally in Studio)"
tokenLabel.Parent = settingsPanel

local tokenInput = Instance.new("TextBox")
tokenInput.LayoutOrder = 2
tokenInput.Size = UDim2.new(1, 0, 0, 28)
tokenInput.BackgroundColor3 = THEME.Surface
tokenInput.TextColor3 = THEME.TextPrimary
tokenInput.PlaceholderColor3 = THEME.TextMuted
tokenInput.PlaceholderText = "Optional session token..."
tokenInput.Font = Enum.Font.Code
tokenInput.TextSize = 11
tokenInput.ClearTextOnFocus = false
tokenInput.TextXAlignment = Enum.TextXAlignment.Left
tokenInput.Text = tostring(plugin:GetSetting(TOKEN_SETTING_KEY) or "")
tokenInput.Parent = settingsPanel
round(tokenInput, 6)
stroke(tokenInput, THEME.StrokeSubtle, 1)
pad(tokenInput, 0, 0, 8, 8)

local settingsBtnRow = Instance.new("Frame")
settingsBtnRow.LayoutOrder = 3
settingsBtnRow.Size = UDim2.new(1, 0, 0, 26)
settingsBtnRow.BackgroundTransparency = 1
settingsBtnRow.Parent = settingsPanel

local autoReconnectBtn = Instance.new("TextButton")
autoReconnectBtn.Size = UDim2.new(0.55, -3, 1, 0)
autoReconnectBtn.BackgroundColor3 = THEME.SurfaceAlt
autoReconnectBtn.TextColor3 = THEME.TextPrimary
autoReconnectBtn.Font = Enum.Font.GothamMedium
autoReconnectBtn.TextSize = 10
autoReconnectBtn.Text = if autoReconnect then "Auto-Reconnect: ON" else "Auto-Reconnect: OFF"
autoReconnectBtn.AutoButtonColor = false
autoReconnectBtn.Parent = settingsBtnRow
round(autoReconnectBtn, 6)
stroke(autoReconnectBtn, THEME.StrokeSubtle, 1)

local saveTokenBtn = Instance.new("TextButton")
saveTokenBtn.AnchorPoint = Vector2.new(1, 0)
saveTokenBtn.Position = UDim2.new(1, 0, 0, 0)
saveTokenBtn.Size = UDim2.new(0.45, -3, 1, 0)
saveTokenBtn.BackgroundColor3 = THEME.VioletDark
saveTokenBtn.TextColor3 = THEME.VioletBright
saveTokenBtn.Font = Enum.Font.GothamBold
saveTokenBtn.TextSize = 10
saveTokenBtn.Text = "Save Token"
saveTokenBtn.AutoButtonColor = false
saveTokenBtn.Parent = settingsBtnRow
round(saveTokenBtn, 6)
stroke(saveTokenBtn, THEME.Stroke, 1, 0.35)

-- =========================================================================
-- 2. Segmented Navigation Bar (Chat | Tools | History)
-- =========================================================================
local navBar = Instance.new("Frame")
navBar.Name = "NavBar"
navBar.LayoutOrder = 2
navBar.Size = UDim2.new(1, 0, 0, 32)
navBar.BackgroundColor3 = THEME.Surface
navBar.BorderSizePixel = 0
navBar.Parent = root
round(navBar, 10)
stroke(navBar, THEME.StrokeSubtle, 1)
pad(navBar, 3, 3, 3, 3)

local navLayout = Instance.new("UIListLayout")
navLayout.FillDirection = Enum.FillDirection.Horizontal
navLayout.Padding = UDim.new(0, 4)
navLayout.Parent = navBar

local tabButtons: { [string]: TextButton } = {}
local function makeTabButton(id: string, text: string): TextButton
    local btn = Instance.new("TextButton")
    btn.Name = "Tab_" .. id
    btn.Size = UDim2.new(1 / 3, -3, 1, 0)
    btn.BackgroundColor3 = THEME.Surface
    btn.TextColor3 = THEME.TextSecondary
    btn.Font = Enum.Font.GothamBold
    btn.TextSize = 11
    btn.Text = text
    btn.AutoButtonColor = false
    btn.Parent = navBar
    round(btn, 7)
    tabButtons[id] = btn
    return btn
end

local chatTabBtn = makeTabButton("chat", "Chat")
local toolsTabBtn = makeTabButton("tools", "Tools")
local historyTabBtn = makeTabButton("history", "History")

-- Content Container
local contentFrame = Instance.new("Frame")
contentFrame.Name = "ContentContainer"
contentFrame.LayoutOrder = 3
contentFrame.Size = UDim2.new(1, 0, 1, -182)
contentFrame.BackgroundColor3 = THEME.Surface
contentFrame.BorderSizePixel = 0
contentFrame.ClipsDescendants = true
contentFrame.Parent = root
round(contentFrame, 12)
stroke(contentFrame, THEME.StrokeSubtle, 1)

local function updateContentHeight()
    local headerHeight = headerCard.AbsoluteSize.Y
    local offset = headerHeight + 32 + 16 + 20
    contentFrame.Size = UDim2.new(1, 0, 1, -math.max(offset, 150))
end
headerCard:GetPropertyChangedSignal("AbsoluteSize"):Connect(updateContentHeight)

-- =========================================================================
-- 3. Panel A — Chat History & Composer
-- =========================================================================
local chatPanel = Instance.new("Frame")
chatPanel.Name = "ChatPanel"
chatPanel.Size = UDim2.fromScale(1, 1)
chatPanel.BackgroundTransparency = 1
chatPanel.Parent = contentFrame
pad(chatPanel, 8, 8, 8, 8)

local chatHeader = Instance.new("Frame")
chatHeader.Size = UDim2.new(1, 0, 0, 24)
chatHeader.BackgroundTransparency = 1
chatHeader.Parent = chatPanel

local chatHeaderTitle = Instance.new("TextLabel")
chatHeaderTitle.Size = UDim2.new(1, -64, 1, 0)
chatHeaderTitle.BackgroundTransparency = 1
chatHeaderTitle.TextXAlignment = Enum.TextXAlignment.Left
chatHeaderTitle.TextColor3 = THEME.VioletBright
chatHeaderTitle.Font = Enum.Font.GothamBold
chatHeaderTitle.TextSize = 11
chatHeaderTitle.Text = "CHAT HISTORY • GEMINI HELIUM"
chatHeaderTitle.Parent = chatHeader

local clearChatBtn = Instance.new("TextButton")
clearChatBtn.AnchorPoint = Vector2.new(1, 0)
clearChatBtn.Position = UDim2.new(1, 0, 0, 0)
clearChatBtn.Size = UDim2.fromOffset(54, 22)
clearChatBtn.BackgroundColor3 = THEME.SurfaceAlt
clearChatBtn.TextColor3 = THEME.TextSecondary
clearChatBtn.Font = Enum.Font.GothamMedium
clearChatBtn.TextSize = 10
clearChatBtn.Text = "Clear"
clearChatBtn.AutoButtonColor = false
clearChatBtn.Parent = chatHeader
round(clearChatBtn, 6)
bindHover(clearChatBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

local chatScroll = Instance.new("ScrollingFrame")
chatScroll.Name = "ChatHistoryScroll"
chatScroll.Position = UDim2.fromOffset(0, 28)
chatScroll.Size = UDim2.new(1, 0, 1, -110)
chatScroll.BackgroundColor3 = THEME.BgBase
chatScroll.BorderSizePixel = 0
chatScroll.ScrollBarThickness = 5
chatScroll.ScrollBarImageColor3 = THEME.VioletPrimary
chatScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
chatScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
chatScroll.Parent = chatPanel
round(chatScroll, 9)
stroke(chatScroll, THEME.StrokeSubtle, 1)
pad(chatScroll, 8, 8, 8, 8)

local chatListLayout = Instance.new("UIListLayout")
chatListLayout.Padding = UDim.new(0, 6)
chatListLayout.SortOrder = Enum.SortOrder.LayoutOrder
chatListLayout.Parent = chatScroll

-- Quick Prompt Strip
local promptChips = Instance.new("Frame")
promptChips.AnchorPoint = Vector2.new(0, 1)
promptChips.Position = UDim2.new(0, 0, 1, -46)
promptChips.Size = UDim2.new(1, 0, 0, 24)
promptChips.BackgroundTransparency = 1
promptChips.Parent = chatPanel

local chipLayout = Instance.new("UIListLayout")
chipLayout.FillDirection = Enum.FillDirection.Horizontal
chipLayout.Padding = UDim.new(0, 4)
chipLayout.Parent = promptChips

-- Composer Row
local composerRow = Instance.new("Frame")
composerRow.AnchorPoint = Vector2.new(0, 1)
composerRow.Position = UDim2.new(0, 0, 1, 0)
composerRow.Size = UDim2.new(1, 0, 0, 40)
composerRow.BackgroundTransparency = 1
composerRow.Parent = chatPanel

local promptInput = Instance.new("TextBox")
promptInput.Size = UDim2.new(1, -70, 1, 0)
promptInput.BackgroundColor3 = THEME.BgBase
promptInput.TextColor3 = THEME.TextPrimary
promptInput.PlaceholderColor3 = THEME.TextMuted
promptInput.PlaceholderText = "Ask NOVA AI about this place..."
promptInput.Font = Enum.Font.Gotham
promptInput.TextSize = 11
promptInput.TextWrapped = true
promptInput.ClearTextOnFocus = false
promptInput.TextXAlignment = Enum.TextXAlignment.Left
promptInput.Text = ""
promptInput.Parent = composerRow
round(promptInput, 9)
stroke(promptInput, THEME.Stroke, 1, 0.35)
pad(promptInput, 4, 4, 10, 8)

local sendChatBtn = Instance.new("TextButton")
sendChatBtn.AnchorPoint = Vector2.new(1, 0)
sendChatBtn.Position = UDim2.new(1, 0, 0, 0)
sendChatBtn.Size = UDim2.fromOffset(62, 40)
sendChatBtn.BackgroundColor3 = THEME.VioletPrimary
sendChatBtn.TextColor3 = THEME.TextPrimary
sendChatBtn.Font = Enum.Font.GothamBold
sendChatBtn.TextSize = 12
sendChatBtn.Text = "Send"
sendChatBtn.AutoButtonColor = false
sendChatBtn.Parent = composerRow
round(sendChatBtn, 9)
makeGradient(sendChatBtn, THEME.VioletBright, THEME.VioletPrimary, 135)

-- =========================================================================
-- 4. Panel B — Direct Tool Dispatch Triggers
-- =========================================================================
local toolsPanel = Instance.new("ScrollingFrame")
toolsPanel.Name = "ToolsPanel"
toolsPanel.Visible = false
toolsPanel.Size = UDim2.fromScale(1, 1)
toolsPanel.BackgroundTransparency = 1
toolsPanel.BorderSizePixel = 0
toolsPanel.ScrollBarThickness = 5
toolsPanel.ScrollBarImageColor3 = THEME.VioletPrimary
toolsPanel.AutomaticCanvasSize = Enum.AutomaticSize.Y
toolsPanel.CanvasSize = UDim2.new(0, 0, 0, 0)
toolsPanel.Parent = contentFrame
pad(toolsPanel, 8, 8, 8, 8)

local toolsLayout = Instance.new("UIListLayout")
toolsLayout.Padding = UDim.new(0, 7)
toolsLayout.SortOrder = Enum.SortOrder.LayoutOrder
toolsLayout.Parent = toolsPanel

local toolsHeader = Instance.new("TextLabel")
toolsHeader.LayoutOrder = 1
toolsHeader.Size = UDim2.new(1, 0, 0, 18)
toolsHeader.BackgroundTransparency = 1
toolsHeader.TextXAlignment = Enum.TextXAlignment.Left
toolsHeader.TextColor3 = THEME.VioletBright
toolsHeader.Font = Enum.Font.GothamBold
toolsHeader.TextSize = 11
toolsHeader.Text = "DIRECT TOOL DISPATCH TRIGGERS"
toolsHeader.Parent = toolsPanel

local quickGridFrame = Instance.new("Frame")
quickGridFrame.LayoutOrder = 2
quickGridFrame.Size = UDim2.new(1, 0, 0, 0)
quickGridFrame.AutomaticSize = Enum.AutomaticSize.Y
quickGridFrame.BackgroundTransparency = 1
quickGridFrame.Parent = toolsPanel

local quickGrid = Instance.new("UIGridLayout")
quickGrid.CellSize = UDim2.new(0.5, -4, 0, 42)
quickGrid.CellPadding = UDim2.fromOffset(6, 6)
quickGrid.SortOrder = Enum.SortOrder.LayoutOrder
quickGrid.Parent = quickGridFrame

-- Direct Dispatch Form
local dispatchForm = Instance.new("Frame")
dispatchForm.LayoutOrder = 3
dispatchForm.Size = UDim2.new(1, 0, 0, 0)
dispatchForm.AutomaticSize = Enum.AutomaticSize.Y
dispatchForm.BackgroundColor3 = THEME.BgBase
dispatchForm.BorderSizePixel = 0
dispatchForm.Parent = toolsPanel
round(dispatchForm, 10)
stroke(dispatchForm, THEME.Stroke, 1, 0.35)
pad(dispatchForm, 10, 10, 10, 10)

local formLayout = Instance.new("UIListLayout")
formLayout.Padding = UDim.new(0, 6)
formLayout.SortOrder = Enum.SortOrder.LayoutOrder
formLayout.Parent = dispatchForm

local formTitle = Instance.new("TextLabel")
formTitle.LayoutOrder = 1
formTitle.Size = UDim2.new(1, 0, 0, 16)
formTitle.BackgroundTransparency = 1
formTitle.TextXAlignment = Enum.TextXAlignment.Left
formTitle.TextColor3 = THEME.TextPrimary
formTitle.Font = Enum.Font.GothamBold
formTitle.TextSize = 11
formTitle.Text = "Custom Studio Operation"
formTitle.Parent = dispatchForm

local actionRow = Instance.new("Frame")
actionRow.LayoutOrder = 2
actionRow.Size = UDim2.new(1, 0, 0, 26)
actionRow.BackgroundTransparency = 1
actionRow.Parent = dispatchForm

local actionRowLayout = Instance.new("UIListLayout")
actionRowLayout.FillDirection = Enum.FillDirection.Horizontal
actionRowLayout.Padding = UDim.new(0, 4)
actionRowLayout.Parent = actionRow

local function makeInput(order: number, placeholder: string, defaultText: string, height: number, multiline: boolean?): TextBox
    local box = Instance.new("TextBox")
    box.LayoutOrder = order
    box.Size = UDim2.new(1, 0, 0, height)
    box.BackgroundColor3 = THEME.Surface
    box.TextColor3 = THEME.TextPrimary
    box.PlaceholderColor3 = THEME.TextMuted
    box.PlaceholderText = placeholder
    box.Font = if multiline then Enum.Font.Code else Enum.Font.Gotham
    box.TextSize = 11
    box.MultiLine = multiline or false
    box.TextWrapped = multiline or false
    box.ClearTextOnFocus = false
    box.TextXAlignment = Enum.TextXAlignment.Left
    box.TextYAlignment = if multiline then Enum.TextYAlignment.Top else Enum.TextYAlignment.Center
    box.Text = defaultText
    box.Parent = dispatchForm
    round(box, 7)
    stroke(box, THEME.StrokeSubtle, 1)
    pad(box, if multiline then 6 else 0, if multiline then 6 else 0, 8, 8)
    return box
end

local targetPathInput = makeInput(3, "Target Path (e.g. ServerScriptService)", "ServerScriptService", 28, false)
local nameInput = makeInput(4, "Instance Name (e.g. NovaController)", "NovaController", 28, false)
local classNameInput = makeInput(5, "ClassName (Script, Part, RemoteEvent, ScreenGui)", "Script", 28, false)
local payloadInput = makeInput(6, "Luau Source or JSON Properties", "-- Generated via NOVA CONNECT\nprint(\"NOVA ready\")", 72, true)

local dispatchBtnRow = Instance.new("Frame")
dispatchBtnRow.LayoutOrder = 7
dispatchBtnRow.Size = UDim2.new(1, 0, 0, 32)
dispatchBtnRow.BackgroundTransparency = 1
dispatchBtnRow.Parent = dispatchForm

local runLocalBtn = Instance.new("TextButton")
runLocalBtn.Size = UDim2.new(0.5, -3, 1, 0)
runLocalBtn.BackgroundColor3 = THEME.VioletPrimary
runLocalBtn.TextColor3 = THEME.TextPrimary
runLocalBtn.Font = Enum.Font.GothamBold
runLocalBtn.TextSize = 11
runLocalBtn.Text = "Run in Studio"
runLocalBtn.AutoButtonColor = false
runLocalBtn.Parent = dispatchBtnRow
round(runLocalBtn, 8)
makeGradient(runLocalBtn, THEME.VioletSoft, THEME.VioletPrimary, 0)

local pushBackendBtn = Instance.new("TextButton")
pushBackendBtn.AnchorPoint = Vector2.new(1, 0)
pushBackendBtn.Position = UDim2.new(1, 0, 0, 0)
pushBackendBtn.Size = UDim2.new(0.5, -3, 1, 0)
pushBackendBtn.BackgroundColor3 = THEME.SurfaceAlt
pushBackendBtn.TextColor3 = THEME.CyanAccent
pushBackendBtn.Font = Enum.Font.GothamBold
pushBackendBtn.TextSize = 11
pushBackendBtn.Text = "Push to Backend"
pushBackendBtn.AutoButtonColor = false
pushBackendBtn.Parent = dispatchBtnRow
round(pushBackendBtn, 8)
stroke(pushBackendBtn, THEME.Stroke, 1, 0.3)
bindHover(pushBackendBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- =========================================================================
-- 5. Panel C — Operation & Audit History
-- =========================================================================
local historyPanel = Instance.new("Frame")
historyPanel.Name = "HistoryPanel"
historyPanel.Visible = false
historyPanel.Size = UDim2.fromScale(1, 1)
historyPanel.BackgroundTransparency = 1
historyPanel.Parent = contentFrame
pad(historyPanel, 8, 8, 8, 8)

local historyHeader = Instance.new("Frame")
historyHeader.Size = UDim2.new(1, 0, 0, 24)
historyHeader.BackgroundTransparency = 1
historyHeader.Parent = historyPanel

local historyTitle = Instance.new("TextLabel")
historyTitle.Size = UDim2.new(1, -64, 1, 0)
historyTitle.BackgroundTransparency = 1
historyTitle.TextXAlignment = Enum.TextXAlignment.Left
historyTitle.TextColor3 = THEME.VioletBright
historyTitle.Font = Enum.Font.GothamBold
historyTitle.TextSize = 11
historyTitle.Text = "OPERATION & AUDIT LOG"
historyTitle.Parent = historyHeader

local clearLogBtn = Instance.new("TextButton")
clearLogBtn.AnchorPoint = Vector2.new(1, 0)
clearLogBtn.Position = UDim2.new(1, 0, 0, 0)
clearLogBtn.Size = UDim2.fromOffset(54, 22)
clearLogBtn.BackgroundColor3 = THEME.SurfaceAlt
clearLogBtn.TextColor3 = THEME.TextSecondary
clearLogBtn.Font = Enum.Font.GothamMedium
clearLogBtn.TextSize = 10
clearLogBtn.Text = "Clear"
clearLogBtn.AutoButtonColor = false
clearLogBtn.Parent = historyHeader
round(clearLogBtn, 6)
bindHover(clearLogBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

local historyScroll = Instance.new("ScrollingFrame")
historyScroll.Position = UDim2.fromOffset(0, 28)
historyScroll.Size = UDim2.new(1, 0, 1, -28)
historyScroll.BackgroundColor3 = THEME.BgBase
historyScroll.BorderSizePixel = 0
historyScroll.ScrollBarThickness = 5
historyScroll.ScrollBarImageColor3 = THEME.VioletPrimary
historyScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
historyScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
historyScroll.Parent = historyPanel
round(historyScroll, 9)
stroke(historyScroll, THEME.StrokeSubtle, 1)
pad(historyScroll, 8, 8, 8, 8)

local historyListLayout = Instance.new("UIListLayout")
historyListLayout.Padding = UDim.new(0, 5)
historyListLayout.SortOrder = Enum.SortOrder.LayoutOrder
historyListLayout.Parent = historyScroll

-- =========================================================================
-- Status, Logging & Persistent Chat History Rendering
-- =========================================================================
local function refreshStatusUI(stateText: string, dotColor: Color3)
    statusLabel.Text = stateText
    statusDot.BackgroundColor3 = dotColor
    local msText = if lastLatencyMs then tostring(lastLatencyMs) .. "ms" else "--ms"
    telemetryBadge.Text = "Q:" .. tostring(pendingQueueCount) .. " | " .. msText
end

local function appendLog(level: string, action: string, detail: string)
    table.insert(logHistory, 1, {
        level = level,
        action = action,
        detail = detail,
        timestamp = os.date("%H:%M:%S"),
    })
    if #logHistory > MAX_LOG_HISTORY then
        table.remove(logHistory)
    end
    for _, child in ipairs(historyScroll:GetChildren()) do
        if child:IsA("Frame") then
            child:Destroy()
        end
    end
    for idx, entry in ipairs(logHistory) do
        local accent = if entry.level == "OK" then THEME.Emerald
            elseif entry.level == "ERR" then THEME.Rose
            elseif entry.level == "SYNC" then THEME.CyanAccent
            else THEME.VioletBright
        local card = Instance.new("Frame")
        card.LayoutOrder = idx
        card.Size = UDim2.new(1, 0, 0, 0)
        card.AutomaticSize = Enum.AutomaticSize.Y
        card.BackgroundColor3 = THEME.Surface
        card.BorderSizePixel = 0
        card.Parent = historyScroll
        round(card, 7)
        stroke(card, THEME.StrokeSubtle, 1)
        pad(card, 6, 6, 8, 8)

        local top = Instance.new("TextLabel")
        top.Size = UDim2.new(1, 0, 0, 14)
        top.BackgroundTransparency = 1
        top.TextXAlignment = Enum.TextXAlignment.Left
        top.TextColor3 = accent
        top.Font = Enum.Font.GothamBold
        top.TextSize = 10
        top.Text = "[" .. entry.timestamp .. "] " .. entry.level .. " • " .. entry.action
        top.Parent = card

        local body = Instance.new("TextLabel")
        body.Position = UDim2.fromOffset(0, 15)
        body.Size = UDim2.new(1, 0, 0, 0)
        body.AutomaticSize = Enum.AutomaticSize.Y
        body.BackgroundTransparency = 1
        body.TextXAlignment = Enum.TextXAlignment.Left
        body.TextColor3 = THEME.TextSecondary
        body.Font = Enum.Font.Code
        body.TextSize = 10
        body.TextWrapped = true
        body.Text = entry.detail
        body.Parent = card
    end
end

local function saveChatHistory()
    pcall(function()
        plugin:SetSetting(CHAT_SETTING_KEY, HttpService:JSONEncode(chatHistory))
    end)
end

local function renderChatHistory()
    for _, child in ipairs(chatScroll:GetChildren()) do
        if child:IsA("Frame") then
            child:Destroy()
        end
    end
    for idx, entry in ipairs(chatHistory) do
        local isUser = entry.role == "USER"
        local isSystem = entry.role == "SYSTEM"

        local row = Instance.new("Frame")
        row.LayoutOrder = idx
        row.Size = UDim2.new(1, 0, 0, 0)
        row.AutomaticSize = Enum.AutomaticSize.Y
        row.BackgroundTransparency = 1
        row.Parent = chatScroll

        local bubble = Instance.new("Frame")
        bubble.Size = UDim2.new(if isSystem then 1 else 0.9, 0, 0, 0)
        bubble.AutomaticSize = Enum.AutomaticSize.Y
        bubble.AnchorPoint = Vector2.new(if isUser then 1 else 0, 0)
        bubble.Position = UDim2.new(if isUser then 1 else 0, 0, 0, 0)
        bubble.BackgroundColor3 = if isUser then THEME.VioletDark
            elseif isSystem then THEME.SurfaceAlt
            else THEME.Surface
        bubble.BorderSizePixel = 0
        bubble.Parent = row
        round(bubble, 9)
        stroke(bubble, if isUser then THEME.VioletBright else THEME.StrokeSubtle, 1, if isUser then 0.45 else 0)
        pad(bubble, 6, 6, 9, 9)

        local meta = Instance.new("TextLabel")
        meta.Size = UDim2.new(1, 0, 0, 12)
        meta.BackgroundTransparency = 1
        meta.TextXAlignment = Enum.TextXAlignment.Left
        meta.TextColor3 = if isUser then THEME.VioletBright elseif isSystem then THEME.CyanAccent else THEME.Emerald
        meta.Font = Enum.Font.GothamBold
        meta.TextSize = 9
        meta.Text = entry.role .. " • " .. entry.timestamp
        meta.Parent = bubble

        local body = Instance.new("TextLabel")
        body.Position = UDim2.fromOffset(0, 14)
        body.Size = UDim2.new(1, 0, 0, 0)
        body.AutomaticSize = Enum.AutomaticSize.Y
        body.BackgroundTransparency = 1
        body.TextXAlignment = Enum.TextXAlignment.Left
        body.TextColor3 = THEME.TextPrimary
        body.Font = Enum.Font.Gotham
        body.TextSize = 11
        body.TextWrapped = true
        body.Text = entry.text
        body.Parent = bubble
    end
    task.defer(function()
        chatScroll.CanvasPosition = Vector2.new(0, math.max(0, chatScroll.AbsoluteCanvasSize.Y))
    end)
end

local function appendChat(role: string, text: string)
    table.insert(chatHistory, {
        role = role,
        text = text,
        timestamp = os.date("%H:%M"),
    })
    while #chatHistory > MAX_CHAT_HISTORY do
        table.remove(chatHistory, 1)
    end
    saveChatHistory()
    renderChatHistory()
end

local function loadChatHistory()
    local saved = plugin:GetSetting(CHAT_SETTING_KEY)
    if typeof(saved) == "string" and #saved > 0 then
        local ok, decoded = pcall(function()
            return HttpService:JSONDecode(saved)
        end)
        if ok and typeof(decoded) == "table" then
            chatHistory = decoded :: { ChatEntry }
            renderChatHistory()
            return
        end
    end
    appendChat("NOVA", "Welcome to NOVA CONNECT v" .. PLUGIN_VERSION .. ". Click 'One-Click Connect' to link Studio, chat with history saved locally, or trigger direct Studio tools.")
end

local function setTab(tabId: string)
    activeTab = tabId
    chatPanel.Visible = (tabId == "chat")
    toolsPanel.Visible = (tabId == "tools")
    historyPanel.Visible = (tabId == "history")
    for id, btn in pairs(tabButtons) do
        local isActive = (id == tabId)
        btn.BackgroundColor3 = if isActive then THEME.VioletPrimary else THEME.Surface
        btn.TextColor3 = if isActive then THEME.TextPrimary else THEME.TextSecondary
    end
end

chatTabBtn.MouseButton1Click:Connect(function() setTab("chat") end)
toolsTabBtn.MouseButton1Click:Connect(function() setTab("tools") end)
historyTabBtn.MouseButton1Click:Connect(function() setTab("history") end)

-- =========================================================================
-- Safe DataModel Operations & HTTP Bridge
-- =========================================================================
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
            Selection:Set({ scriptInst })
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
    local sessionToken = plugin:GetSetting(TOKEN_SETTING_KEY)
    local headers: { [string]: string } = { ["Content-Type"] = "application/json" }
    if typeof(sessionToken) == "string" and #sessionToken > 0 then
        headers["Authorization"] = "Bearer " .. sessionToken
    end
    for attempt = 1, MAX_RETRIES do
        local startClock = os.clock()
        local ok, response = pcall(function()
            return HttpService:RequestAsync({
                Url = BASE_URL .. path,
                Method = method,
                Headers = headers,
                Body = payload,
            })
        end)
        if ok and response.Success then
            lastLatencyMs = math.floor((os.clock() - startClock) * 1000)
            local decodedOk, decoded = pcall(function()
                return HttpService:JSONDecode(response.Body)
            end)
            return true, if decodedOk then decoded else response.Body
        end
        task.wait(0.4 * attempt)
    end
    return false, "Request failed after retries"
end

local function syncExplorerSnapshot()
    local services = { "Workspace", "ReplicatedStorage", "ServerScriptService", "StarterGui", "StarterPlayer" }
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
    local ok, _ = httpJson("POST", "/api/roblox/plugin/sync", {
        sessionId = sessionId,
        placeName = game.Name,
        explorer = tree,
    })
    appendLog(if ok then "SYNC" else "ERR", "sync_snapshot", if ok then "Synced Explorer snapshot to NOVA backend." else "Unable to reach /api/roblox/plugin/sync.")
    if isConnected then
        refreshStatusUI(if ok then "Online • Synced" else "Online • Sync retry", if ok then THEME.Emerald else THEME.Amber)
    end
end

local function pullQueueOnce()
    local ok, pullData = httpJson("GET", "/api/roblox/plugin/pull", nil)
    if ok and typeof(pullData) == "table" and typeof(pullData.operations) == "table" then
        pendingQueueCount = #pullData.operations
        refreshStatusUI("Online • Connected", THEME.Emerald)
        for _, op in ipairs(pullData.operations) do
            local execOk, msg = executeTrustedOperation(op)
            appendLog(if execOk then "OK" else "ERR", tostring(op.action or "operation"), msg)
            httpJson("POST", "/api/roblox/plugin/ack", {
                operationId = op.id or "",
                status = if execOk then "SUCCESS" else "ERROR",
                detail = msg,
            })
        end
        pendingQueueCount = 0
        refreshStatusUI("Online • Connected", THEME.Emerald)
    elseif not ok then
        if isConnected and autoReconnect then
            refreshStatusUI("Reconnecting...", THEME.Amber)
        elseif isConnected then
            refreshStatusUI("Connection lost", THEME.Rose)
        end
        appendLog("ERR", "pull_queue", "Failed to pull pending operations.")
    end
end

local function sendChatMessage(rawPrompt: string)
    local trimmed = string.gsub(rawPrompt, "^%s*(.-)%s*$", "%1")
    if trimmed == "" then return end
    promptInput.Text = ""
    appendChat("USER", trimmed)
    sendChatBtn.Text = "..."
    sendChatBtn.Active = false

    task.spawn(function()
        local selectedNames = {}
        for _, inst in ipairs(Selection:Get()) do
            table.insert(selectedNames, inst:GetFullName())
        end
        local ctx = "Place: " .. game.Name .. " | Selected: " .. table.concat(selectedNames, ", ")
        local ok, resp = httpJson("POST", "/api/roblox/plugin/chat", {
            projectId = sessionId,
            message = trimmed,
            context = ctx,
            source = "nova-roblox-plugin",
        })
        if ok then
            local reply = ""
            if typeof(resp) == "table" then
                reply = tostring(resp.reply or resp.message or resp.text or HttpService:JSONEncode(resp))
            else
                reply = tostring(resp)
            end
            appendChat("NOVA", reply)
            appendLog("OK", "plugin_chat", "Received NOVA response.")
        else
            appendChat("SYSTEM", "Backend chat unavailable (" .. tostring(resp) .. "). Ensure HttpService is enabled and click One-Click Connect.")
            appendLog("ERR", "plugin_chat", tostring(resp))
        end
        sendChatBtn.Text = "Send"
        sendChatBtn.Active = true
    end)
end

-- Populate Quick Prompt Chips
local quickPrompts = {
    { label = "Audit Place", prompt = "Audit the current Roblox place architecture and suggest improvements." },
    { label = "Luau Helper", prompt = "Write a clean server-authoritative DataStore wrapper ModuleScript." },
    { label = "UI Idea", prompt = "Design a sleek purple and violet HUD layout for this experience." },
}
for i, item in ipairs(quickPrompts) do
    local chip = Instance.new("TextButton")
    chip.LayoutOrder = i
    chip.Size = UDim2.new(1 / 3, -3, 1, 0)
    chip.BackgroundColor3 = THEME.SurfaceAlt
    chip.TextColor3 = THEME.VioletBright
    chip.Font = Enum.Font.GothamMedium
    chip.TextSize = 10
    chip.Text = item.label
    chip.AutoButtonColor = false
    chip.Parent = promptChips
    round(chip, 12)
    stroke(chip, THEME.StrokeSubtle, 1)
    bindHover(chip, THEME.SurfaceAlt, THEME.SurfaceHover)
    chip.MouseButton1Click:Connect(function()
        sendChatMessage(item.prompt)
    end)
end

-- Populate Direct Tool Dispatch Action Selector Chips
local actionChips: { [string]: TextButton } = {}
local formActions = {
    { id = "create_or_update_script", label = "Script" },
    { id = "create_instance", label = "Instance" },
    { id = "set_properties", label = "Props" },
    { id = "add_tag", label = "Tag" },
}
local function selectFormAction(id: string)
    selectedAction = id
    for k, btn in pairs(actionChips) do
        local active = (k == id)
        btn.BackgroundColor3 = if active then THEME.VioletPrimary else THEME.Surface
        btn.TextColor3 = if active then THEME.TextPrimary else THEME.TextSecondary
    end
end
for idx, spec in ipairs(formActions) do
    local btn = Instance.new("TextButton")
    btn.LayoutOrder = idx
    btn.Size = UDim2.new(0.25, -3, 1, 0)
    btn.BackgroundColor3 = THEME.Surface
    btn.TextColor3 = THEME.TextSecondary
    btn.Font = Enum.Font.GothamBold
    btn.TextSize = 10
    btn.Text = spec.label
    btn.AutoButtonColor = false
    btn.Parent = actionRow
    round(btn, 6)
    stroke(btn, THEME.StrokeSubtle, 1)
    actionChips[spec.id] = btn
    btn.MouseButton1Click:Connect(function()
        selectFormAction(spec.id)
    end)
end
selectFormAction("create_or_update_script")

-- Populate Direct Tool Dispatch Trigger Cards
local function addQuickTool(order: number, title: string, subtitle: string, accent: Color3, onTrigger: () -> ())
    local card = Instance.new("TextButton")
    card.LayoutOrder = order
    card.BackgroundColor3 = THEME.BgBase
    card.Text = ""
    card.AutoButtonColor = false
    card.Parent = quickGridFrame
    round(card, 9)
    stroke(card, THEME.StrokeSubtle, 1)
    bindHover(card, THEME.BgBase, THEME.SurfaceHover)

    local bar = Instance.new("Frame")
    bar.Position = UDim2.fromOffset(0, 6)
    bar.Size = UDim2.new(0, 3, 1, -12)
    bar.BackgroundColor3 = accent
    bar.BorderSizePixel = 0
    bar.Parent = card
    round(bar, 2)

    local lbl = Instance.new("TextLabel")
    lbl.Position = UDim2.fromOffset(10, 5)
    lbl.Size = UDim2.new(1, -14, 0, 16)
    lbl.BackgroundTransparency = 1
    lbl.TextXAlignment = Enum.TextXAlignment.Left
    lbl.TextColor3 = THEME.TextPrimary
    lbl.Font = Enum.Font.GothamBold
    lbl.TextSize = 11
    lbl.Text = title
    lbl.TextTruncate = Enum.TextTruncate.AtEnd
    lbl.Parent = card

    local sub = Instance.new("TextLabel")
    sub.Position = UDim2.fromOffset(10, 22)
    sub.Size = UDim2.new(1, -14, 0, 14)
    sub.BackgroundTransparency = 1
    sub.TextXAlignment = Enum.TextXAlignment.Left
    sub.TextColor3 = THEME.TextMuted
    sub.Font = Enum.Font.Gotham
    sub.TextSize = 9
    sub.Text = subtitle
    sub.TextTruncate = Enum.TextTruncate.AtEnd
    sub.Parent = card

    card.MouseButton1Click:Connect(onTrigger)
end

local function runAndLogQuickTool(label: string, op: { [string]: any })
    local ok, msg = executeTrustedOperation(op)
    appendLog(if ok then "OK" else "ERR", label, msg)
    appendChat("SYSTEM", (if ok then "Tool dispatched: " else "Tool error: ") .. msg)
end

addQuickTool(1, "Server Script", "ServerScriptService", THEME.VioletBright, function()
    runAndLogQuickTool("quick_script", {
        action = "create_or_update_script",
        targetPath = "ServerScriptService",
        name = "NovaServerSystem",
        className = "Script",
        source = "-- NOVA CONNECT Server System\nprint(\"NOVA Server System active\")\n",
    })
end)

addQuickTool(2, "Local Script", "StarterPlayerScripts", THEME.VioletSoft, function()
    runAndLogQuickTool("quick_local_script", {
        action = "create_or_update_script",
        targetPath = "StarterPlayer.StarterPlayerScripts",
        name = "NovaClientController",
        className = "LocalScript",
        source = "-- NOVA CONNECT Client Controller\nprint(\"NOVA Client ready\")\n",
    })
end)

addQuickTool(3, "Remote Event", "ReplicatedStorage", THEME.CyanAccent, function()
    runAndLogQuickTool("quick_remote", {
        action = "create_instance",
        targetPath = "ReplicatedStorage",
        name = "NovaActionEvent",
        className = "RemoteEvent",
    })
end)

addQuickTool(4, "Violet Part", "Workspace Anchor", THEME.VioletPrimary, function()
    runAndLogQuickTool("quick_part", {
        action = "create_instance",
        targetPath = "Workspace",
        name = "NovaBeacon",
        className = "Part",
        properties = {
            Size = { 6, 6, 6 },
            Position = { 0, 8, 0 },
            Anchored = true,
            Color = { 147, 51, 234 },
            Material = "Neon",
        },
    })
end)

addQuickTool(5, "ScreenGui Shell", "StarterGui HUD", THEME.VioletBright, function()
    runAndLogQuickTool("quick_gui", {
        action = "create_instance",
        targetPath = "StarterGui",
        name = "NovaHudGui",
        className = "ScreenGui",
        properties = { ResetOnSpawn = false, Enabled = true },
    })
end)

addQuickTool(6, "PointLight", "On selection / WS", THEME.Amber, function()
    local selected = Selection:Get()[1]
    local targetPath = if selected then selected:GetFullName() else "Workspace"
    runAndLogQuickTool("quick_light", {
        action = "create_instance",
        targetPath = targetPath,
        name = "NovaPointLight",
        className = "PointLight",
        properties = {
            Color = { 192, 132, 252 },
            Brightness = 2,
            Range = 18,
        },
    })
end)

addQuickTool(7, "Sync Snapshot", "Push Explorer tree", THEME.Emerald, function()
    task.spawn(syncExplorerSnapshot)
end)

addQuickTool(8, "Pull Queue", "Fetch backend ops", THEME.CyanAccent, function()
    task.spawn(pullQueueOnce)
end)

-- =========================================================================
-- Event Wiring & Connection Loop
-- =========================================================================
local function startConnectionLoop()
    if isConnecting or isConnected then return end
    isConnecting = true
    isConnected = true
    connectBtn.Text = "Disconnect"
    refreshStatusUI("Connecting...", THEME.Amber)
    appendLog("INFO", "connect", "Binding Studio session " .. string.sub(sessionId, 1, 8))
    task.spawn(function()
        syncExplorerSnapshot()
        isConnecting = false
        refreshStatusUI("Online • Connected", THEME.Emerald)
        appendChat("SYSTEM", "One-Click Connect active. Polling NOVA backend every " .. tostring(POLL_INTERVAL_SEC) .. "s.")
        while isConnected do
            pullQueueOnce()
            task.wait(POLL_INTERVAL_SEC)
        end
    end)
end

local function disconnect()
    isConnected = false
    isConnecting = false
    connectBtn.Text = "One-Click Connect"
    refreshStatusUI("Disconnected", THEME.Amber)
    appendLog("INFO", "disconnect", "Disconnected cleanly.")
    appendChat("SYSTEM", "Disconnected from NOVA backend.")
end

connectBtn.MouseButton1Click:Connect(function()
    if isConnected then disconnect() else startConnectionLoop() end
end)

syncQuickBtn.MouseButton1Click:Connect(function()
    task.spawn(syncExplorerSnapshot)
end)

settingsToggleBtn.MouseButton1Click:Connect(function()
    settingsExpanded = not settingsExpanded
    settingsPanel.Visible = settingsExpanded
    updateContentHeight()
end)

autoReconnectBtn.MouseButton1Click:Connect(function()
    autoReconnect = not autoReconnect
    plugin:SetSetting(AUTOCONNECT_SETTING_KEY, autoReconnect)
    autoReconnectBtn.Text = if autoReconnect then "Auto-Reconnect: ON" else "Auto-Reconnect: OFF"
end)

saveTokenBtn.MouseButton1Click:Connect(function()
    plugin:SetSetting(TOKEN_SETTING_KEY, tokenInput.Text)
    appendLog("OK", "save_token", "Session token saved locally.")
end)

sendChatBtn.MouseButton1Click:Connect(function()
    sendChatMessage(promptInput.Text)
end)

promptInput.FocusLost:Connect(function(enterPressed: boolean)
    if enterPressed and #promptInput.Text > 0 then
        sendChatMessage(promptInput.Text)
    end
end)

clearChatBtn.MouseButton1Click:Connect(function()
    chatHistory = {}
    saveChatHistory()
    appendChat("NOVA", "Chat history cleared. Ready for your next Studio request.")
end)

clearLogBtn.MouseButton1Click:Connect(function()
    logHistory = {}
    appendLog("INFO", "clear", "Audit log cleared.")
end)

runLocalBtn.MouseButton1Click:Connect(function()
    local op: { [string]: any } = {
        action = selectedAction,
        targetPath = targetPathInput.Text,
        name = nameInput.Text,
        className = classNameInput.Text,
        tag = nameInput.Text,
    }
    if selectedAction == "create_or_update_script" then
        op.source = payloadInput.Text
    else
        local ok, parsed = pcall(function() return HttpService:JSONDecode(payloadInput.Text) end)
        if ok and typeof(parsed) == "table" then
            op.properties = parsed
        end
    end
    runAndLogQuickTool(selectedAction, op)
end)

pushBackendBtn.MouseButton1Click:Connect(function()
    task.spawn(function()
        local body: { [string]: any } = {
            projectId = sessionId,
            action = selectedAction,
            targetPath = targetPathInput.Text,
            name = nameInput.Text,
            className = classNameInput.Text,
            origin = "nova-roblox-plugin",
        }
        if selectedAction == "create_or_update_script" then
            body.source = payloadInput.Text
        else
            local ok, parsed = pcall(function() return HttpService:JSONDecode(payloadInput.Text) end)
            if ok and typeof(parsed) == "table" then
                body.properties = parsed
            else
                body.source = payloadInput.Text
            end
        end
        local ok, resp = httpJson("POST", "/api/roblox/plugin/push-artifact", body)
        appendLog(if ok then "OK" else "ERR", "push_artifact", if ok then "Queued operation on NOVA backend." else tostring(resp))
    end)
end)

toggleButton.Click:Connect(function()
    widget.Enabled = not widget.Enabled
end)

-- Initial Boot
setTab("chat")
loadChatHistory()
appendLog("INFO", "boot", "NOVA CONNECT v" .. PLUGIN_VERSION .. " loaded (" .. BASE_URL .. ")")
updateContentHeight()
    """.trimIndent()
}
