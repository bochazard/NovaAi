--!strict
--[[
    NOVA CONNECT v2.0.0 — Official Roblox Studio DockWidget Plugin
    Modular Entry Point (Rojo / Plugins Folder)
    Theme: NOVA Orbital Deck (Carbon-Black, Electric Indigo, Ice Cyan, Signal Mint)
    Security: HTTPS-only, verified Bearer token auth, zero loadstring, undo-safe mutations.
]]

local HttpService = game:GetService("HttpService")
local Selection = game:GetService("Selection")
local TweenService = game:GetService("TweenService")

local Config = require(script.Parent.Config)
local AuthClient = require(script.Parent.AuthClient)
local DataModelOps = require(script.Parent.DataModelOps)

local THEME = Config.THEME

-- =========================================================================
-- Plugin State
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

local sessionId = HttpService:GenerateGUID(false)
local authClient = AuthClient.new(plugin, sessionId)

local isConnected = false
local isConnecting = false
local connectionEpoch = 0
local autoReconnect = plugin:GetSetting(Config.SETTING_KEYS.AUTO_RECONNECT)
if typeof(autoReconnect) ~= "boolean" then
    autoReconnect = true
end
local activeTab = "chat"
local settingsExpanded = false
local pendingQueueCount = 0
local selectedAction = "create_or_update_script"
local confirmDeleteArmed = false
local isSendingChat = false
local chatHistory: { ChatEntry } = {}
local logHistory: { LogEntry } = {}

-- =========================================================================
-- UI Helpers (Crisp Technical Geometry)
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

local function bindHover(btn: TextButton, normalColor: Color3, hoverColor: Color3)
    btn.MouseEnter:Connect(function()
        TweenService:Create(btn, TweenInfo.new(0.12), { BackgroundColor3 = hoverColor }):Play()
    end)
    btn.MouseLeave:Connect(function()
        TweenService:Create(btn, TweenInfo.new(0.12), { BackgroundColor3 = normalColor }):Play()
    end)
end

-- =========================================================================
-- DockWidget & Toolbar Setup
-- =========================================================================
local toolbar = plugin:CreateToolbar("NOVA CONNECT")
local toggleButton = toolbar:CreateButton(
    "NOVA CONNECT",
    "Open NOVA CONNECT v" .. Config.PLUGIN_VERSION .. " — secure Studio bridge",
    "rbxassetid://6031280882"
)

local widgetInfo = DockWidgetPluginGuiInfo.new(
    Enum.InitialDockState.Right,
    true, false, 400, 660, 320, 460
)
local widget = plugin:CreateDockWidgetPluginGui("NovaConnectWidgetV2", widgetInfo)
widget.Title = "NOVA CONNECT // v" .. Config.PLUGIN_VERSION

local root = Instance.new("Frame")
root.Name = "NovaOrbitalRoot"
root.Size = UDim2.fromScale(1, 1)
root.BackgroundColor3 = THEME.BgDeep
root.BorderSizePixel = 0
root.Parent = widget
pad(root, 10, 10, 10, 10)

local rootLayout = Instance.new("UIListLayout")
rootLayout.Padding = UDim.new(0, 8)
rootLayout.SortOrder = Enum.SortOrder.LayoutOrder
rootLayout.Parent = root

-- =========================================================================
-- 1. Command Header + Auth Status + One-Click Connect
-- =========================================================================
local headerCard = Instance.new("Frame")
headerCard.Name = "CommandHeader"
headerCard.LayoutOrder = 1
headerCard.Size = UDim2.new(1, 0, 0, 0)
headerCard.AutomaticSize = Enum.AutomaticSize.Y
headerCard.BackgroundColor3 = THEME.Surface
headerCard.BorderSizePixel = 0
headerCard.Parent = root
round(headerCard, 8)
stroke(headerCard, THEME.Stroke, 1, 0.15)
pad(headerCard, 10, 10, 12, 12)

-- Top horizontal signal accent bar (sits cleanly inside headerStack UIListLayout)
local headerAccent = Instance.new("Frame")
headerAccent.LayoutOrder = 0
headerAccent.Size = UDim2.new(1, 0, 0, 2)
headerAccent.BackgroundColor3 = THEME.IndigoPrimary
headerAccent.BorderSizePixel = 0
headerAccent.Parent = headerCard
round(headerAccent, 1)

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
logoBadge.BackgroundColor3 = THEME.IndigoDeep
logoBadge.TextColor3 = THEME.Cyan
logoBadge.Font = Enum.Font.Code
logoBadge.TextSize = 15
logoBadge.Text = "N/"
logoBadge.Parent = brandRow
round(logoBadge, 6)
stroke(logoBadge, THEME.IndigoBright, 1, 0.25)

local titleCol = Instance.new("Frame")
titleCol.Position = UDim2.fromOffset(42, 0)
titleCol.Size = UDim2.new(1, -90, 1, 0)
titleCol.BackgroundTransparency = 1
titleCol.Parent = brandRow

local titleLabel = Instance.new("TextLabel")
titleLabel.Size = UDim2.new(1, 0, 0, 18)
titleLabel.BackgroundTransparency = 1
titleLabel.TextXAlignment = Enum.TextXAlignment.Left
titleLabel.TextColor3 = THEME.TextPrimary
titleLabel.Font = Enum.Font.GothamBold
titleLabel.TextSize = 13
titleLabel.Text = "NOVA CONNECT"
titleLabel.Parent = titleCol

local subLabel = Instance.new("TextLabel")
subLabel.Position = UDim2.fromOffset(0, 18)
subLabel.Size = UDim2.new(1, 0, 0, 14)
subLabel.BackgroundTransparency = 1
subLabel.TextXAlignment = Enum.TextXAlignment.Left
subLabel.TextColor3 = THEME.Cyan
subLabel.Font = Enum.Font.Code
subLabel.TextSize = 10
subLabel.Text = "v" .. Config.PLUGIN_VERSION .. " // " .. game.Name .. " // " .. string.sub(sessionId, 1, 6)
subLabel.TextTruncate = Enum.TextTruncate.AtEnd
subLabel.Parent = titleCol

local settingsToggleBtn = Instance.new("TextButton")
settingsToggleBtn.AnchorPoint = Vector2.new(1, 0.5)
settingsToggleBtn.Position = UDim2.new(1, 0, 0.5, 0)
settingsToggleBtn.Size = UDim2.fromOffset(42, 28)
settingsToggleBtn.BackgroundColor3 = THEME.SurfaceAlt
settingsToggleBtn.TextColor3 = THEME.IndigoBright
settingsToggleBtn.Font = Enum.Font.Code
settingsToggleBtn.TextSize = 10
settingsToggleBtn.Text = "CFG"
settingsToggleBtn.AutoButtonColor = false
settingsToggleBtn.Parent = brandRow
round(settingsToggleBtn, 5)
stroke(settingsToggleBtn, THEME.Stroke, 1)
bindHover(settingsToggleBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- Live Status & Telemetry Strip
local statusRow = Instance.new("Frame")
statusRow.LayoutOrder = 2
statusRow.Size = UDim2.new(1, 0, 0, 26)
statusRow.BackgroundColor3 = THEME.BgBase
statusRow.BorderSizePixel = 0
statusRow.Parent = headerCard
round(statusRow, 5)
stroke(statusRow, THEME.StrokeSubtle, 1)

local statusDot = Instance.new("Frame")
statusDot.AnchorPoint = Vector2.new(0, 0.5)
statusDot.Position = UDim2.new(0, 9, 0.5, 0)
statusDot.Size = UDim2.fromOffset(7, 7)
statusDot.BackgroundColor3 = THEME.Amber
statusDot.BorderSizePixel = 0
statusDot.Parent = statusRow
round(statusDot, 2)

local statusLabel = Instance.new("TextLabel")
statusLabel.Position = UDim2.fromOffset(22, 0)
statusLabel.Size = UDim2.new(1, -114, 1, 0)
statusLabel.BackgroundTransparency = 1
statusLabel.TextXAlignment = Enum.TextXAlignment.Left
statusLabel.TextColor3 = THEME.TextPrimary
statusLabel.Font = Enum.Font.Code
statusLabel.TextSize = 10
statusLabel.Text = "IDLE // AUTH READY"
statusLabel.TextTruncate = Enum.TextTruncate.AtEnd
statusLabel.Parent = statusRow

local telemetryBadge = Instance.new("TextLabel")
telemetryBadge.AnchorPoint = Vector2.new(1, 0.5)
telemetryBadge.Position = UDim2.new(1, -6, 0.5, 0)
telemetryBadge.Size = UDim2.fromOffset(82, 18)
telemetryBadge.BackgroundColor3 = THEME.IndigoDeep
telemetryBadge.TextColor3 = THEME.Cyan
telemetryBadge.Font = Enum.Font.Code
telemetryBadge.TextSize = 9
telemetryBadge.Text = "Q:0 | --ms"
telemetryBadge.Parent = statusRow
round(telemetryBadge, 4)

-- One-Click Connect CTA Row
local connectRow = Instance.new("Frame")
connectRow.LayoutOrder = 3
connectRow.Size = UDim2.new(1, 0, 0, 32)
connectRow.BackgroundTransparency = 1
connectRow.Parent = headerCard

local connectBtn = Instance.new("TextButton")
connectBtn.Size = UDim2.new(1, -74, 1, 0)
connectBtn.BackgroundColor3 = THEME.IndigoPrimary
connectBtn.TextColor3 = THEME.TextPrimary
connectBtn.Font = Enum.Font.GothamBold
connectBtn.TextSize = 11
connectBtn.Text = "One-Click Connect"
connectBtn.AutoButtonColor = false
connectBtn.Parent = connectRow
round(connectBtn, 6)
stroke(connectBtn, THEME.IndigoBright, 1, 0.45)

local syncQuickBtn = Instance.new("TextButton")
syncQuickBtn.AnchorPoint = Vector2.new(1, 0)
syncQuickBtn.Position = UDim2.new(1, 0, 0, 0)
syncQuickBtn.Size = UDim2.fromOffset(66, 32)
syncQuickBtn.BackgroundColor3 = THEME.SurfaceAlt
syncQuickBtn.TextColor3 = THEME.Cyan
syncQuickBtn.Font = Enum.Font.Code
syncQuickBtn.TextSize = 10
syncQuickBtn.Text = "SYNC"
syncQuickBtn.AutoButtonColor = false
syncQuickBtn.Parent = connectRow
round(syncQuickBtn, 6)
stroke(syncQuickBtn, THEME.Stroke, 1)
bindHover(syncQuickBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- Collapsible Secure Auth & Endpoint Settings Panel
local settingsPanel = Instance.new("Frame")
settingsPanel.LayoutOrder = 4
settingsPanel.Visible = false
settingsPanel.Size = UDim2.new(1, 0, 0, 0)
settingsPanel.AutomaticSize = Enum.AutomaticSize.Y
settingsPanel.BackgroundColor3 = THEME.BgBase
settingsPanel.BorderSizePixel = 0
settingsPanel.Parent = headerCard
round(settingsPanel, 6)
stroke(settingsPanel, THEME.StrokeSubtle, 1)
pad(settingsPanel, 8, 8, 8, 8)

local settingsLayout = Instance.new("UIListLayout")
settingsLayout.Padding = UDim.new(0, 6)
settingsLayout.SortOrder = Enum.SortOrder.LayoutOrder
settingsLayout.Parent = settingsPanel

local function makeSettingsLabel(order: number, text: string, color: Color3?): TextLabel
    local l = Instance.new("TextLabel")
    l.LayoutOrder = order
    l.Size = UDim2.new(1, 0, 0, 13)
    l.BackgroundTransparency = 1
    l.TextXAlignment = Enum.TextXAlignment.Left
    l.TextColor3 = color or THEME.TextSecondary
    l.Font = Enum.Font.Code
    l.TextSize = 9
    l.Text = text
    l.Parent = settingsPanel
    return l
end

makeSettingsLabel(1, "BACKEND ENDPOINT (HTTPS ONLY)", THEME.Cyan)

local backendUrlInput = Instance.new("TextBox")
backendUrlInput.LayoutOrder = 2
backendUrlInput.Size = UDim2.new(1, 0, 0, 26)
backendUrlInput.BackgroundColor3 = THEME.Surface
backendUrlInput.TextColor3 = THEME.TextPrimary
backendUrlInput.PlaceholderColor3 = THEME.TextMuted
backendUrlInput.PlaceholderText = "https://your-nova-engine.example.com"
backendUrlInput.Font = Enum.Font.Code
backendUrlInput.TextSize = 10
backendUrlInput.ClearTextOnFocus = false
backendUrlInput.TextXAlignment = Enum.TextXAlignment.Left
backendUrlInput.Text = authClient:getBaseUrl()
backendUrlInput.Parent = settingsPanel
round(backendUrlInput, 4)
stroke(backendUrlInput, THEME.StrokeSubtle, 1)
pad(backendUrlInput, 0, 0, 7, 7)

local tokenStateLabel = makeSettingsLabel(3, "BEARER TOKEN: " .. AuthClient.maskToken(authClient:getToken()), THEME.TextSecondary)

local tokenInput = Instance.new("TextBox")
tokenInput.LayoutOrder = 4
tokenInput.Size = UDim2.new(1, 0, 0, 26)
tokenInput.BackgroundColor3 = THEME.Surface
tokenInput.TextColor3 = THEME.TextPrimary
tokenInput.PlaceholderColor3 = THEME.TextMuted
tokenInput.PlaceholderText = "Paste NOVA_SESSION_TOKEN (never logged)"
tokenInput.Font = Enum.Font.Code
tokenInput.TextSize = 10
tokenInput.ClearTextOnFocus = false
tokenInput.TextXAlignment = Enum.TextXAlignment.Left
tokenInput.Text = ""
tokenInput.Parent = settingsPanel
round(tokenInput, 4)
stroke(tokenInput, THEME.StrokeSubtle, 1)
pad(tokenInput, 0, 0, 7, 7)

local settingsBtnRow = Instance.new("Frame")
settingsBtnRow.LayoutOrder = 5
settingsBtnRow.Size = UDim2.new(1, 0, 0, 26)
settingsBtnRow.BackgroundTransparency = 1
settingsBtnRow.Parent = settingsPanel

local saveAuthBtn = Instance.new("TextButton")
saveAuthBtn.Size = UDim2.new(0.46, -2, 1, 0)
saveAuthBtn.BackgroundColor3 = THEME.IndigoDeep
saveAuthBtn.TextColor3 = THEME.Cyan
saveAuthBtn.Font = Enum.Font.Code
saveAuthBtn.TextSize = 9
saveAuthBtn.Text = "SAVE & VERIFY"
saveAuthBtn.AutoButtonColor = false
saveAuthBtn.Parent = settingsBtnRow
round(saveAuthBtn, 4)
stroke(saveAuthBtn, THEME.Cyan, 1, 0.5)

local clearTokenBtn = Instance.new("TextButton")
clearTokenBtn.Position = UDim2.new(0.46, 2, 0, 0)
clearTokenBtn.Size = UDim2.new(0.24, -2, 1, 0)
clearTokenBtn.BackgroundColor3 = THEME.SurfaceAlt
clearTokenBtn.TextColor3 = THEME.Coral
clearTokenBtn.Font = Enum.Font.Code
clearTokenBtn.TextSize = 9
clearTokenBtn.Text = "CLEAR"
clearTokenBtn.AutoButtonColor = false
clearTokenBtn.Parent = settingsBtnRow
round(clearTokenBtn, 4)
stroke(clearTokenBtn, THEME.StrokeSubtle, 1)

local autoReconnectBtn = Instance.new("TextButton")
autoReconnectBtn.AnchorPoint = Vector2.new(1, 0)
autoReconnectBtn.Position = UDim2.new(1, 0, 0, 0)
autoReconnectBtn.Size = UDim2.new(0.30, -2, 1, 0)
autoReconnectBtn.BackgroundColor3 = THEME.SurfaceAlt
autoReconnectBtn.TextColor3 = if autoReconnect then THEME.Mint else THEME.TextSecondary
autoReconnectBtn.Font = Enum.Font.Code
autoReconnectBtn.TextSize = 9
autoReconnectBtn.Text = if autoReconnect then "AUTO: ON" else "AUTO: OFF"
autoReconnectBtn.AutoButtonColor = false
autoReconnectBtn.Parent = settingsBtnRow
round(autoReconnectBtn, 4)
stroke(autoReconnectBtn, THEME.StrokeSubtle, 1)

-- =========================================================================
-- 2. Segmented Tab Bar (01 CHAT | 02 TOOLS | 03 AUDIT)
-- =========================================================================
local navBar = Instance.new("Frame")
navBar.Name = "NavBar"
navBar.LayoutOrder = 2
navBar.Size = UDim2.new(1, 0, 0, 30)
navBar.BackgroundColor3 = THEME.Surface
navBar.BorderSizePixel = 0
navBar.Parent = root
round(navBar, 6)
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
    btn.Font = Enum.Font.Code
    btn.TextSize = 10
    btn.Text = text
    btn.AutoButtonColor = false
    btn.Parent = navBar
    round(btn, 4)
    tabButtons[id] = btn
    return btn
end

local chatTabBtn = makeTabButton("chat", "01 CHAT")
local toolsTabBtn = makeTabButton("tools", "02 TOOLS")
local historyTabBtn = makeTabButton("history", "03 AUDIT")

local contentFrame = Instance.new("Frame")
contentFrame.Name = "ContentContainer"
contentFrame.LayoutOrder = 3
contentFrame.Size = UDim2.new(1, 0, 1, -180)
contentFrame.BackgroundColor3 = THEME.Surface
contentFrame.BorderSizePixel = 0
contentFrame.ClipsDescendants = true
contentFrame.Parent = root
round(contentFrame, 8)
stroke(contentFrame, THEME.StrokeSubtle, 1)

local function updateContentHeight()
    local headerHeight = headerCard.AbsoluteSize.Y
    local offset = headerHeight + 30 + 16
    contentFrame.Size = UDim2.new(1, 0, 1, -math.max(offset, 130))
end
headerCard:GetPropertyChangedSignal("AbsoluteSize"):Connect(updateContentHeight)

-- =========================================================================
-- 3. Panel A — Chat Stream (Persistent Local History)
-- =========================================================================
local chatPanel = Instance.new("Frame")
chatPanel.Size = UDim2.fromScale(1, 1)
chatPanel.BackgroundTransparency = 1
chatPanel.Parent = contentFrame
pad(chatPanel, 8, 8, 8, 8)

local chatHeader = Instance.new("Frame")
chatHeader.Size = UDim2.new(1, 0, 0, 22)
chatHeader.BackgroundTransparency = 1
chatHeader.Parent = chatPanel

local chatHeaderTitle = Instance.new("TextLabel")
chatHeaderTitle.Size = UDim2.new(1, -60, 1, 0)
chatHeaderTitle.BackgroundTransparency = 1
chatHeaderTitle.TextXAlignment = Enum.TextXAlignment.Left
chatHeaderTitle.TextColor3 = THEME.IndigoBright
chatHeaderTitle.Font = Enum.Font.Code
chatHeaderTitle.TextSize = 10
chatHeaderTitle.Text = "// CONSOLE STREAM • GEMINI HELIUM"
chatHeaderTitle.Parent = chatHeader

local clearChatBtn = Instance.new("TextButton")
clearChatBtn.AnchorPoint = Vector2.new(1, 0)
clearChatBtn.Position = UDim2.new(1, 0, 0, 0)
clearChatBtn.Size = UDim2.fromOffset(52, 20)
clearChatBtn.BackgroundColor3 = THEME.SurfaceAlt
clearChatBtn.TextColor3 = THEME.TextSecondary
clearChatBtn.Font = Enum.Font.Code
clearChatBtn.TextSize = 9
clearChatBtn.Text = "CLEAR"
clearChatBtn.AutoButtonColor = false
clearChatBtn.Parent = chatHeader
round(clearChatBtn, 4)

local chatScroll = Instance.new("ScrollingFrame")
chatScroll.Position = UDim2.fromOffset(0, 26)
chatScroll.Size = UDim2.new(1, 0, 1, -106)
chatScroll.BackgroundColor3 = THEME.BgBase
chatScroll.BorderSizePixel = 0
chatScroll.ScrollBarThickness = 4
chatScroll.ScrollBarImageColor3 = THEME.IndigoPrimary
chatScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
chatScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
chatScroll.Parent = chatPanel
round(chatScroll, 6)
stroke(chatScroll, THEME.StrokeSubtle, 1)
pad(chatScroll, 8, 8, 8, 8)

local chatListLayout = Instance.new("UIListLayout")
chatListLayout.Padding = UDim.new(0, 6)
chatListLayout.SortOrder = Enum.SortOrder.LayoutOrder
chatListLayout.Parent = chatScroll

local promptChips = Instance.new("Frame")
promptChips.AnchorPoint = Vector2.new(0, 1)
promptChips.Position = UDim2.new(0, 0, 1, -44)
promptChips.Size = UDim2.new(1, 0, 0, 24)
promptChips.BackgroundTransparency = 1
promptChips.Parent = chatPanel

local chipLayout = Instance.new("UIListLayout")
chipLayout.FillDirection = Enum.FillDirection.Horizontal
chipLayout.Padding = UDim.new(0, 4)
chipLayout.Parent = promptChips

local composerRow = Instance.new("Frame")
composerRow.AnchorPoint = Vector2.new(0, 1)
composerRow.Position = UDim2.new(0, 0, 1, 0)
composerRow.Size = UDim2.new(1, 0, 0, 38)
composerRow.BackgroundTransparency = 1
composerRow.Parent = chatPanel

local promptInput = Instance.new("TextBox")
promptInput.Size = UDim2.new(1, -68, 1, 0)
promptInput.BackgroundColor3 = THEME.BgBase
promptInput.TextColor3 = THEME.TextPrimary
promptInput.PlaceholderColor3 = THEME.TextMuted
promptInput.PlaceholderText = "> Send instruction to NOVA Engine..."
promptInput.Font = Enum.Font.Code
promptInput.TextSize = 10
promptInput.TextWrapped = true
promptInput.ClearTextOnFocus = false
promptInput.TextXAlignment = Enum.TextXAlignment.Left
promptInput.Text = ""
promptInput.Parent = composerRow
round(promptInput, 6)
stroke(promptInput, THEME.Stroke, 1)
pad(promptInput, 4, 4, 8, 8)

local sendChatBtn = Instance.new("TextButton")
sendChatBtn.AnchorPoint = Vector2.new(1, 0)
sendChatBtn.Position = UDim2.new(1, 0, 0, 0)
sendChatBtn.Size = UDim2.fromOffset(60, 38)
sendChatBtn.BackgroundColor3 = THEME.IndigoPrimary
sendChatBtn.TextColor3 = THEME.TextPrimary
sendChatBtn.Font = Enum.Font.Code
sendChatBtn.TextSize = 10
sendChatBtn.Text = "RUN"
sendChatBtn.AutoButtonColor = false
sendChatBtn.Parent = composerRow
round(sendChatBtn, 6)

-- =========================================================================
-- 4. Panel B — Direct Tool Dispatch Triggers & Full Manipulation Form
-- =========================================================================
local toolsPanel = Instance.new("ScrollingFrame")
toolsPanel.Visible = false
toolsPanel.Size = UDim2.fromScale(1, 1)
toolsPanel.BackgroundTransparency = 1
toolsPanel.BorderSizePixel = 0
toolsPanel.ScrollBarThickness = 4
toolsPanel.ScrollBarImageColor3 = THEME.IndigoPrimary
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
toolsHeader.Size = UDim2.new(1, 0, 0, 16)
toolsHeader.BackgroundTransparency = 1
toolsHeader.TextXAlignment = Enum.TextXAlignment.Left
toolsHeader.TextColor3 = THEME.Cyan
toolsHeader.Font = Enum.Font.Code
toolsHeader.TextSize = 10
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

local dispatchForm = Instance.new("Frame")
dispatchForm.LayoutOrder = 3
dispatchForm.Size = UDim2.new(1, 0, 0, 0)
dispatchForm.AutomaticSize = Enum.AutomaticSize.Y
dispatchForm.BackgroundColor3 = THEME.BgBase
dispatchForm.BorderSizePixel = 0
dispatchForm.Parent = toolsPanel
round(dispatchForm, 6)
stroke(dispatchForm, THEME.Stroke, 1)
pad(dispatchForm, 9, 9, 9, 9)

local formLayout = Instance.new("UIListLayout")
formLayout.Padding = UDim.new(0, 6)
formLayout.SortOrder = Enum.SortOrder.LayoutOrder
formLayout.Parent = dispatchForm

local formTitle = Instance.new("TextLabel")
formTitle.LayoutOrder = 1
formTitle.Size = UDim2.new(1, 0, 0, 14)
formTitle.BackgroundTransparency = 1
formTitle.TextXAlignment = Enum.TextXAlignment.Left
formTitle.TextColor3 = THEME.IndigoBright
formTitle.Font = Enum.Font.Code
formTitle.TextSize = 10
formTitle.Text = "// SCRIPT / INSTANCE / PROPERTY OP"
formTitle.Parent = dispatchForm

local actionRow = Instance.new("ScrollingFrame")
actionRow.LayoutOrder = 2
actionRow.Size = UDim2.new(1, 0, 0, 26)
actionRow.BackgroundTransparency = 1
actionRow.BorderSizePixel = 0
actionRow.ScrollBarThickness = 2
actionRow.ScrollingDirection = Enum.ScrollingDirection.X
actionRow.AutomaticCanvasSize = Enum.AutomaticSize.X
actionRow.CanvasSize = UDim2.new(0, 0, 0, 0)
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
    box.Font = Enum.Font.Code
    box.TextSize = 10
    box.MultiLine = multiline or false
    box.TextWrapped = multiline or false
    box.ClearTextOnFocus = false
    box.TextXAlignment = Enum.TextXAlignment.Left
    box.TextYAlignment = if multiline then Enum.TextYAlignment.Top else Enum.TextYAlignment.Center
    box.Text = defaultText
    box.Parent = dispatchForm
    round(box, 5)
    stroke(box, THEME.StrokeSubtle, 1)
    pad(box, if multiline then 6 else 0, if multiline then 6 else 0, 7, 7)
    return box
end

local targetPathInput = makeInput(3, "Target Path (e.g. ServerScriptService)", "ServerScriptService", 26, false)
local nameInput = makeInput(4, "Name / NewName / Key / Tag", "NovaController", 26, false)
local classNameInput = makeInput(5, "ClassName (Script, Part, ScreenGui, ...)", "Script", 26, false)
local payloadInput = makeInput(6, "Luau source or JSON {properties/patch/operations}", "--!strict\nprint(\"NOVA CONNECT v2.0.0 ready\")", 78, true)

local dispatchBtnRow = Instance.new("Frame")
dispatchBtnRow.LayoutOrder = 7
dispatchBtnRow.Size = UDim2.new(1, 0, 0, 30)
dispatchBtnRow.BackgroundTransparency = 1
dispatchBtnRow.Parent = dispatchForm

local runLocalBtn = Instance.new("TextButton")
runLocalBtn.Size = UDim2.new(0.5, -3, 1, 0)
runLocalBtn.BackgroundColor3 = THEME.IndigoPrimary
runLocalBtn.TextColor3 = THEME.TextPrimary
runLocalBtn.Font = Enum.Font.Code
runLocalBtn.TextSize = 10
runLocalBtn.Text = "EXEC LOCAL"
runLocalBtn.AutoButtonColor = false
runLocalBtn.Parent = dispatchBtnRow
round(runLocalBtn, 5)

local pushBackendBtn = Instance.new("TextButton")
pushBackendBtn.AnchorPoint = Vector2.new(1, 0)
pushBackendBtn.Position = UDim2.new(1, 0, 0, 0)
pushBackendBtn.Size = UDim2.new(0.5, -3, 1, 0)
pushBackendBtn.BackgroundColor3 = THEME.SurfaceAlt
pushBackendBtn.TextColor3 = THEME.Cyan
pushBackendBtn.Font = Enum.Font.Code
pushBackendBtn.TextSize = 10
pushBackendBtn.Text = "QUEUE REMOTE"
pushBackendBtn.AutoButtonColor = false
pushBackendBtn.Parent = dispatchBtnRow
round(pushBackendBtn, 5)
stroke(pushBackendBtn, THEME.Stroke, 1)

-- =========================================================================
-- 5. Panel C — Operation & Audit Log
-- =========================================================================
local historyPanel = Instance.new("Frame")
historyPanel.Visible = false
historyPanel.Size = UDim2.fromScale(1, 1)
historyPanel.BackgroundTransparency = 1
historyPanel.Parent = contentFrame
pad(historyPanel, 8, 8, 8, 8)

local historyHeader = Instance.new("Frame")
historyHeader.Size = UDim2.new(1, 0, 0, 22)
historyHeader.BackgroundTransparency = 1
historyHeader.Parent = historyPanel

local historyTitle = Instance.new("TextLabel")
historyTitle.Size = UDim2.new(1, -60, 1, 0)
historyTitle.BackgroundTransparency = 1
historyTitle.TextXAlignment = Enum.TextXAlignment.Left
historyTitle.TextColor3 = THEME.Cyan
historyTitle.Font = Enum.Font.Code
historyTitle.TextSize = 10
historyTitle.Text = "// AUDIT & TELEMETRY LOG"
historyTitle.Parent = historyHeader

local clearLogBtn = Instance.new("TextButton")
clearLogBtn.AnchorPoint = Vector2.new(1, 0)
clearLogBtn.Position = UDim2.new(1, 0, 0, 0)
clearLogBtn.Size = UDim2.fromOffset(52, 20)
clearLogBtn.BackgroundColor3 = THEME.SurfaceAlt
clearLogBtn.TextColor3 = THEME.TextSecondary
clearLogBtn.Font = Enum.Font.Code
clearLogBtn.TextSize = 9
clearLogBtn.Text = "CLEAR"
clearLogBtn.AutoButtonColor = false
clearLogBtn.Parent = historyHeader
round(clearLogBtn, 4)

local historyScroll = Instance.new("ScrollingFrame")
historyScroll.Position = UDim2.fromOffset(0, 26)
historyScroll.Size = UDim2.new(1, 0, 1, -26)
historyScroll.BackgroundColor3 = THEME.BgBase
historyScroll.BorderSizePixel = 0
historyScroll.ScrollBarThickness = 4
historyScroll.ScrollBarImageColor3 = THEME.IndigoPrimary
historyScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
historyScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
historyScroll.Parent = historyPanel
round(historyScroll, 6)
stroke(historyScroll, THEME.StrokeSubtle, 1)
pad(historyScroll, 8, 8, 8, 8)

local historyListLayout = Instance.new("UIListLayout")
historyListLayout.Padding = UDim.new(0, 5)
historyListLayout.SortOrder = Enum.SortOrder.LayoutOrder
historyListLayout.Parent = historyScroll

-- =========================================================================
-- Status, Audit & Persistent Chat History Rendering
-- =========================================================================
local function refreshStatusUI(stateText: string, dotColor: Color3)
    statusLabel.Text = stateText
    statusDot.BackgroundColor3 = dotColor
    headerAccent.BackgroundColor3 = dotColor
    local latency = authClient:getLastLatencyMs()
    local msText = if latency then tostring(latency) .. "ms" else "--ms"
    telemetryBadge.Text = "Q:" .. tostring(pendingQueueCount) .. " | " .. msText
end

local function appendLog(level: string, action: string, detail: string)
    table.insert(logHistory, 1, {
        level = level,
        action = action,
        detail = detail,
        timestamp = os.date("%H:%M:%S"),
    })
    if #logHistory > Config.MAX_LOG_HISTORY then
        table.remove(logHistory)
    end
    for _, child in ipairs(historyScroll:GetChildren()) do
        if child:IsA("Frame") then
            child:Destroy()
        end
    end
    for idx, entry in ipairs(logHistory) do
        local accent = if entry.level == "OK" then THEME.Mint
            elseif entry.level == "ERR" then THEME.Coral
            elseif entry.level == "AUTH" then THEME.Cyan
            elseif entry.level == "SYNC" then THEME.Cyan
            else THEME.IndigoBright
        local card = Instance.new("Frame")
        card.LayoutOrder = idx
        card.Size = UDim2.new(1, 0, 0, 0)
        card.AutomaticSize = Enum.AutomaticSize.Y
        card.BackgroundColor3 = THEME.Surface
        card.BorderSizePixel = 0
        card.Parent = historyScroll
        round(card, 4)
        stroke(card, THEME.StrokeSubtle, 1)
        pad(card, 5, 5, 8, 8)

        local bar = Instance.new("Frame")
        bar.Position = UDim2.fromOffset(-8, -5)
        bar.Size = UDim2.new(0, 2, 1, 10)
        bar.BackgroundColor3 = accent
        bar.BorderSizePixel = 0
        bar.Parent = card

        local top = Instance.new("TextLabel")
        top.Size = UDim2.new(1, 0, 0, 13)
        top.BackgroundTransparency = 1
        top.TextXAlignment = Enum.TextXAlignment.Left
        top.TextColor3 = accent
        top.Font = Enum.Font.Code
        top.TextSize = 9
        top.Text = entry.timestamp .. " // " .. entry.level .. " // " .. entry.action
        top.Parent = card

        local body = Instance.new("TextLabel")
        body.Position = UDim2.fromOffset(0, 14)
        body.Size = UDim2.new(1, 0, 0, 0)
        body.AutomaticSize = Enum.AutomaticSize.Y
        body.BackgroundTransparency = 1
        body.TextXAlignment = Enum.TextXAlignment.Left
        body.TextColor3 = THEME.TextSecondary
        body.Font = Enum.Font.Code
        body.TextSize = 9
        body.TextWrapped = true
        body.Text = entry.detail
        body.Parent = card
    end
end

local function saveChatHistory()
    pcall(function()
        plugin:SetSetting(Config.SETTING_KEYS.CHAT_HISTORY, HttpService:JSONEncode(chatHistory))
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
        local accent = if isUser then THEME.IndigoBright elseif isSystem then THEME.Cyan else THEME.Mint

        local row = Instance.new("Frame")
        row.LayoutOrder = idx
        row.Size = UDim2.new(1, 0, 0, 0)
        row.AutomaticSize = Enum.AutomaticSize.Y
        row.BackgroundColor3 = if isUser then THEME.IndigoDeep else THEME.Surface
        row.BorderSizePixel = 0
        row.Parent = chatScroll
        round(row, 4)
        stroke(row, THEME.StrokeSubtle, 1)
        pad(row, 6, 6, 10, 8)

        local bar = Instance.new("Frame")
        bar.Position = UDim2.fromOffset(-10, -6)
        bar.Size = UDim2.new(0, 2, 1, 12)
        bar.BackgroundColor3 = accent
        bar.BorderSizePixel = 0
        bar.Parent = row

        local meta = Instance.new("TextLabel")
        meta.Size = UDim2.new(1, 0, 0, 12)
        meta.BackgroundTransparency = 1
        meta.TextXAlignment = Enum.TextXAlignment.Left
        meta.TextColor3 = accent
        meta.Font = Enum.Font.Code
        meta.TextSize = 9
        meta.Text = entry.role .. " // " .. entry.timestamp
        meta.Parent = row

        local body = Instance.new("TextLabel")
        body.Position = UDim2.fromOffset(0, 14)
        body.Size = UDim2.new(1, 0, 0, 0)
        body.AutomaticSize = Enum.AutomaticSize.Y
        body.BackgroundTransparency = 1
        body.TextXAlignment = Enum.TextXAlignment.Left
        body.TextColor3 = THEME.TextPrimary
        body.Font = Enum.Font.Gotham
        body.TextSize = 10
        body.TextWrapped = true
        body.Text = entry.text
        body.Parent = row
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
    while #chatHistory > Config.MAX_CHAT_HISTORY do
        table.remove(chatHistory, 1)
    end
    saveChatHistory()
    renderChatHistory()
end

local function loadChatHistory()
    local saved = plugin:GetSetting(Config.SETTING_KEYS.CHAT_HISTORY)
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
    appendChat("NOVA", "NOVA CONNECT v" .. Config.PLUGIN_VERSION .. " ready. Configure HTTPS endpoint & Bearer token in CFG, then press One-Click Connect.")
end

local function setTab(tabId: string)
    activeTab = tabId
    chatPanel.Visible = (tabId == "chat")
    toolsPanel.Visible = (tabId == "tools")
    historyPanel.Visible = (tabId == "history")
    for id, btn in pairs(tabButtons) do
        local isActive = (id == tabId)
        btn.BackgroundColor3 = if isActive then THEME.IndigoDeep else THEME.Surface
        btn.TextColor3 = if isActive then THEME.Cyan else THEME.TextSecondary
    end
end

chatTabBtn.MouseButton1Click:Connect(function() setTab("chat") end)
toolsTabBtn.MouseButton1Click:Connect(function() setTab("tools") end)
historyTabBtn.MouseButton1Click:Connect(function() setTab("history") end)

-- =========================================================================
-- Backend Sync, Polling, Auth Handshake & Chat
-- =========================================================================
local function syncExplorerSnapshot()
    local tree = DataModelOps.buildExplorerSnapshot(40)
    local res = authClient:syncSnapshot(game.Name, tree, "Studio Explorer snapshot from v" .. Config.PLUGIN_VERSION)
    appendLog(
        if res.ok then "SYNC" else "ERR",
        "sync_snapshot",
        if res.ok then ("Synced Explorer tree for " .. game.Name) else (res.errorMessage or "Sync failed.")
    )
    if isConnected then
        refreshStatusUI(if res.ok then "ONLINE // SYNCED" else "ONLINE // SYNC ERR", if res.ok then THEME.Mint else THEME.Amber)
    end
end

local function pullQueueOnce()
    local res = authClient:pullQueue(game.Name)
    if not res.ok then
        if res.statusCode == 401 or res.statusCode == 403 or res.statusCode == 503 then
            connectionEpoch += 1
            isConnected = false
            isConnecting = false
            connectBtn.Text = "One-Click Connect"
            refreshStatusUI("AUTH FAILED (" .. tostring(res.statusCode) .. ")", THEME.Coral)
            appendLog("ERR", "auth_rejected", res.errorMessage or "Bearer token rejected.")
            return
        end
        if isConnected and autoReconnect then
            refreshStatusUI("RECONNECTING...", THEME.Amber)
        elseif isConnected then
            refreshStatusUI("LINK LOST", THEME.Coral)
        end
        appendLog("ERR", "pull_queue", res.errorMessage or "Unable to pull queue.")
        return
    end

    if typeof(res.data) == "table" and typeof(res.data.operations) == "table" then
        local ops = res.data.operations
        pendingQueueCount = #ops
        refreshStatusUI("ONLINE // CONNECTED", THEME.Mint)
        for _, op in ipairs(ops) do
            local execRes = DataModelOps.execute(op)
            appendLog(if execRes.ok then "OK" else "ERR", execRes.action, execRes.summary)
            local opId = tostring(op.operationId or op.id or "")
            if opId ~= "" then
                authClient:ackOperation(opId, if execRes.ok then "SUCCESS" else "ERROR", execRes.summary)
            end
        end
        pendingQueueCount = 0
        refreshStatusUI("ONLINE // CONNECTED", THEME.Mint)
    end
end

local function disconnect(reason: string?)
    connectionEpoch += 1
    isConnected = false
    isConnecting = false
    connectBtn.Text = "One-Click Connect"
    refreshStatusUI(reason or "DISCONNECTED", THEME.Amber)
    appendLog("INFO", "disconnect", reason or "Session closed.")
end

local function startConnectionLoop()
    if isConnecting or isConnected then return end
    isConnecting = true
    connectionEpoch += 1
    local myEpoch = connectionEpoch
    connectBtn.Text = "Authenticating..."
    refreshStatusUI("VERIFYING AUTH...", THEME.Cyan)
    appendLog("AUTH", "handshake", "Verifying endpoint & Bearer token...")

    task.spawn(function()
        local handshake = authClient:verifyAndConnect(game.Name)
        if myEpoch ~= connectionEpoch then return end
        isConnecting = false

        if not handshake.ok then
            connectBtn.Text = "One-Click Connect"
            refreshStatusUI(
                if handshake.authFailed then "AUTH REQUIRED" else "UNREACHABLE",
                THEME.Coral
            )
            appendLog("ERR", "handshake_failed", handshake.message)
            appendChat("SYSTEM", "Connection failed: " .. handshake.message)
            return
        end

        isConnected = true
        pendingQueueCount = handshake.pendingCount
        connectBtn.Text = "Disconnect"
        refreshStatusUI("ONLINE // CONNECTED", THEME.Mint)
        appendLog("AUTH", "connected", handshake.message)
        appendChat("SYSTEM", handshake.message .. ". Polling every " .. tostring(Config.POLL_INTERVAL_SEC) .. "s.")

        syncExplorerSnapshot()
        while isConnected and myEpoch == connectionEpoch do
            pullQueueOnce()
            task.wait(Config.POLL_INTERVAL_SEC)
        end
    end)
end

local function sendChatMessage(rawPrompt: string)
    if isSendingChat then return end
    local trimmed = string.gsub(rawPrompt, "^%s*(.-)%s*$", "%1")
    if trimmed == "" then return end
    isSendingChat = true
    promptInput.Text = ""
    appendChat("USER", trimmed)
    sendChatBtn.Text = "..."
    sendChatBtn.Active = false

    task.spawn(function()
        local selectedNames = {}
        for _, inst in ipairs(Selection:Get()) do
            table.insert(selectedNames, inst:GetFullName() .. " (" .. inst.ClassName .. ")")
        end
        local ctx = "Place: " .. game.Name .. " | Selected: " .. table.concat(selectedNames, ", ")
        local res = authClient:sendChat(trimmed, ctx)
        if res.ok then
            local reply = ""
            if typeof(res.data) == "table" then
                reply = tostring(res.data.reply or res.data.message or res.data.text or HttpService:JSONEncode(res.data))
            else
                reply = tostring(res.data)
            end
            appendChat("NOVA", reply)
            appendLog("OK", "plugin_chat", "Response received (" .. tostring(res.latencyMs) .. "ms).")
        else
            appendChat("SYSTEM", "Chat error: " .. (res.errorMessage or "Backend unreachable."))
            appendLog("ERR", "plugin_chat", res.errorMessage or "Request failed.")
        end
        isSendingChat = false
        sendChatBtn.Text = "RUN"
        sendChatBtn.Active = true
    end)
end

-- =========================================================================
-- Populate Quick Prompt Chips & Action Selector
-- =========================================================================
local quickPrompts = {
    { label = "Audit Place", prompt = "Audit my Roblox Studio Explorer hierarchy and suggest improvements." },
    { label = "Luau Module", prompt = "Write a strict Luau ModuleScript for safe RemoteEvent validation." },
    { label = "Orbital HUD", prompt = "Generate a crisp ScreenGui HUD layout using the NOVA Orbital Deck theme." },
}
for i, item in ipairs(quickPrompts) do
    local chip = Instance.new("TextButton")
    chip.LayoutOrder = i
    chip.Size = UDim2.new(1 / 3, -3, 1, 0)
    chip.BackgroundColor3 = THEME.SurfaceAlt
    chip.TextColor3 = THEME.Cyan
    chip.Font = Enum.Font.Code
    chip.TextSize = 9
    chip.Text = item.label
    chip.AutoButtonColor = false
    chip.Parent = promptChips
    round(chip, 4)
    stroke(chip, THEME.StrokeSubtle, 1)
    bindHover(chip, THEME.SurfaceAlt, THEME.SurfaceHover)
    chip.MouseButton1Click:Connect(function()
        sendChatMessage(item.prompt)
    end)
end

local actionChips: { [string]: TextButton } = {}
local formActions = {
    { id = "create_or_update_script", label = "Script" },
    { id = "patch_script", label = "Patch" },
    { id = "read_script_source", label = "ReadLua" },
    { id = "create_instance", label = "Create" },
    { id = "set_properties", label = "SetProp" },
    { id = "get_properties", label = "GetProp" },
    { id = "inspect_instance", label = "Inspect" },
    { id = "clone_instance", label = "Clone" },
    { id = "reparent_instance", label = "Move" },
    { id = "rename_instance", label = "Rename" },
    { id = "set_attribute", label = "Attr" },
    { id = "add_tag", label = "Tag" },
    { id = "delete_instance", label = "Delete" },
}

local function syncDeleteButtons()
    if selectedAction == "delete_instance" then
        runLocalBtn.Text = if confirmDeleteArmed then "CONFIRM DEL" else "ARM DELETE"
        pushBackendBtn.Text = if confirmDeleteArmed then "CONFIRM QUEUE" else "QUEUE REMOTE"
    else
        runLocalBtn.Text = "EXEC LOCAL"
        pushBackendBtn.Text = "QUEUE REMOTE"
    end
end

local function selectFormAction(id: string)
    selectedAction = id
    confirmDeleteArmed = false
    syncDeleteButtons()
    for k, btn in pairs(actionChips) do
        local active = (k == id)
        btn.BackgroundColor3 = if active then (if id == "delete_instance" then THEME.Coral else THEME.IndigoPrimary) else THEME.Surface
        btn.TextColor3 = if active then THEME.TextPrimary else THEME.TextSecondary
    end
end

targetPathInput:GetPropertyChangedSignal("Text"):Connect(function()
    if confirmDeleteArmed then
        confirmDeleteArmed = false
        syncDeleteButtons()
    end
end)

for idx, spec in ipairs(formActions) do
    local btn = Instance.new("TextButton")
    btn.LayoutOrder = idx
    btn.Size = UDim2.fromOffset(58, 22)
    btn.BackgroundColor3 = THEME.Surface
    btn.TextColor3 = THEME.TextSecondary
    btn.Font = Enum.Font.Code
    btn.TextSize = 9
    btn.Text = spec.label
    btn.AutoButtonColor = false
    btn.Parent = actionRow
    round(btn, 4)
    stroke(btn, THEME.StrokeSubtle, 1)
    actionChips[spec.id] = btn
    btn.MouseButton1Click:Connect(function()
        selectFormAction(spec.id)
    end)
end
selectFormAction("create_or_update_script")

local function addQuickTool(order: number, title: string, subtitle: string, accent: Color3, onTrigger: () -> ())
    local card = Instance.new("TextButton")
    card.LayoutOrder = order
    card.BackgroundColor3 = THEME.BgBase
    card.Text = ""
    card.AutoButtonColor = false
    card.Parent = quickGridFrame
    round(card, 5)
    stroke(card, THEME.StrokeSubtle, 1)
    bindHover(card, THEME.BgBase, THEME.SurfaceHover)

    local bar = Instance.new("Frame")
    bar.Position = UDim2.fromOffset(0, 5)
    bar.Size = UDim2.new(0, 3, 1, -10)
    bar.BackgroundColor3 = accent
    bar.BorderSizePixel = 0
    bar.Parent = card

    local lbl = Instance.new("TextLabel")
    lbl.Position = UDim2.fromOffset(9, 5)
    lbl.Size = UDim2.new(1, -12, 0, 15)
    lbl.BackgroundTransparency = 1
    lbl.TextXAlignment = Enum.TextXAlignment.Left
    lbl.TextColor3 = THEME.TextPrimary
    lbl.Font = Enum.Font.GothamBold
    lbl.TextSize = 10
    lbl.Text = title
    lbl.TextTruncate = Enum.TextTruncate.AtEnd
    lbl.Parent = card

    local sub = Instance.new("TextLabel")
    sub.Position = UDim2.fromOffset(9, 21)
    sub.Size = UDim2.new(1, -12, 0, 13)
    sub.BackgroundTransparency = 1
    sub.TextXAlignment = Enum.TextXAlignment.Left
    sub.TextColor3 = THEME.TextMuted
    sub.Font = Enum.Font.Code
    sub.TextSize = 8
    sub.Text = subtitle
    sub.TextTruncate = Enum.TextTruncate.AtEnd
    sub.Parent = card

    card.MouseButton1Click:Connect(onTrigger)
end

local function runAndLogQuickTool(label: string, op: { [string]: any })
    local res = DataModelOps.execute(op)
    appendLog(if res.ok then "OK" else "ERR", label, res.summary)
    if res.data ~= nil then
        local encOk, encoded = pcall(function() return HttpService:JSONEncode(res.data) end)
        if encOk and #encoded <= 600 then
            appendChat("SYSTEM", res.summary .. "\n" .. encoded)
            return
        end
    end
    appendChat("SYSTEM", (if res.ok then "OK: " else "ERR: ") .. res.summary)
end

addQuickTool(1, "Server Script", "ServerScriptService", THEME.IndigoBright, function()
    runAndLogQuickTool("quick_script", {
        action = "create_or_update_script",
        targetPath = "ServerScriptService",
        name = "NovaServerSystem",
        className = "Script",
        source = "--!strict\n-- NOVA CONNECT v2.0.0 Server System\nprint(\"NOVA Server System active\")\n",
    })
end)

addQuickTool(2, "Local Script", "StarterPlayerScripts", THEME.IndigoPrimary, function()
    runAndLogQuickTool("quick_local_script", {
        action = "create_or_update_script",
        targetPath = "StarterPlayer.StarterPlayerScripts",
        name = "NovaClientController",
        className = "LocalScript",
        source = "--!strict\n-- NOVA CONNECT v2.0.0 Client Controller\nprint(\"NOVA Client ready\")\n",
    })
end)

addQuickTool(3, "Remote Event", "ReplicatedStorage", THEME.Cyan, function()
    runAndLogQuickTool("quick_remote", {
        action = "create_instance",
        targetPath = "ReplicatedStorage",
        name = "NovaActionEvent",
        className = "RemoteEvent",
    })
end)

addQuickTool(4, "NovaBeacon Part", "Workspace Anchor", THEME.IndigoPrimary, function()
    runAndLogQuickTool("quick_part", {
        action = "create_instance",
        targetPath = "Workspace",
        name = "NovaBeacon",
        className = "Part",
        properties = {
            Size = { 6, 6, 6 },
            Position = { 0, 8, 0 },
            Anchored = true,
            Color = "#7C5CFF",
            Material = "Neon",
        },
        tags = { "NovaArtifact" },
    })
end)

addQuickTool(5, "ScreenGui Shell", "StarterGui HUD", THEME.IndigoBright, function()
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
            Color = "#38E8FF",
            Brightness = 2,
            Range = 18,
        },
    })
end)

addQuickTool(7, "Inspect Selected", "Props / Attrs / Tags", THEME.Mint, function()
    local selected = Selection:Get()[1]
    local targetPath = if selected then selected:GetFullName() else "Workspace"
    runAndLogQuickTool("inspect_selected", {
        action = "inspect_instance",
        targetPath = targetPath,
    })
end)

addQuickTool(8, "Sync Snapshot", "Push Explorer tree", THEME.Cyan, function()
    task.spawn(syncExplorerSnapshot)
end)

-- =========================================================================
-- Event Wiring
-- =========================================================================
connectBtn.MouseButton1Click:Connect(function()
    if isConnected or isConnecting then disconnect("Disconnected by user.") else startConnectionLoop() end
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
    plugin:SetSetting(Config.SETTING_KEYS.AUTO_RECONNECT, autoReconnect)
    autoReconnectBtn.Text = if autoReconnect then "AUTO: ON" else "AUTO: OFF"
    autoReconnectBtn.TextColor3 = if autoReconnect then THEME.Mint else THEME.TextSecondary
end)

saveAuthBtn.MouseButton1Click:Connect(function()
    local urlOk, urlResult = authClient:setBaseUrl(backendUrlInput.Text)
    if not urlOk then
        appendLog("ERR", "invalid_url", urlResult)
        refreshStatusUI("INVALID URL", THEME.Coral)
        return
    end
    backendUrlInput.Text = urlResult

    local rawToken = tokenInput.Text
    if rawToken ~= "" then
        local tokOk, tokResult = authClient:setToken(rawToken)
        tokenInput.Text = ""
        if not tokOk then
            appendLog("ERR", "invalid_token", tokResult)
            refreshStatusUI("TOKEN INVALID", THEME.Coral)
            return
        end
        tokenStateLabel.Text = "BEARER TOKEN: " .. tokResult
        appendLog("AUTH", "token_saved", "Session token stored locally (" .. tokResult .. ").")
    end

    task.spawn(function()
        refreshStatusUI("VERIFYING...", THEME.Cyan)
        local handshake = authClient:verifyAndConnect(game.Name)
        appendLog(if handshake.ok then "AUTH" else "ERR", "verify_auth", handshake.message)
        refreshStatusUI(if handshake.ok then "AUTH VERIFIED" else "AUTH FAILED", if handshake.ok then THEME.Mint else THEME.Coral)
    end)
end)

clearTokenBtn.MouseButton1Click:Connect(function()
    authClient:clearToken()
    tokenInput.Text = ""
    tokenStateLabel.Text = "BEARER TOKEN: " .. AuthClient.maskToken("")
    disconnect("Token cleared.")
    appendLog("AUTH", "token_cleared", "Stored Bearer token removed.")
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
    appendChat("NOVA", "Chat history cleared.")
end)

clearLogBtn.MouseButton1Click:Connect(function()
    logHistory = {}
    appendLog("INFO", "clear", "Audit stream cleared.")
end)

local function buildOperationFromForm(): { [string]: any }
    local op: { [string]: any } = {
        action = selectedAction,
        targetPath = targetPathInput.Text,
        name = nameInput.Text,
        newName = nameInput.Text,
        className = classNameInput.Text,
        key = nameInput.Text,
        tag = nameInput.Text,
        confirmDestructive = confirmDeleteArmed,
    }
    if selectedAction == "create_or_update_script" then
        op.source = payloadInput.Text
    elseif selectedAction == "set_attribute" then
        local ok, parsed = pcall(function() return HttpService:JSONDecode(payloadInput.Text) end)
        op.value = if ok then parsed else payloadInput.Text
    elseif selectedAction == "patch_script" then
        local ok, parsed = pcall(function() return HttpService:JSONDecode(payloadInput.Text) end)
        if ok and typeof(parsed) == "table" then
            op.patch = parsed
        end
    elseif selectedAction == "reparent_instance" or selectedAction == "clone_instance" then
        op.newParentPath = payloadInput.Text
    else
        local ok, parsed = pcall(function() return HttpService:JSONDecode(payloadInput.Text) end)
        if ok and typeof(parsed) == "table" then
            op.properties = parsed
        end
    end
    return op
end

runLocalBtn.MouseButton1Click:Connect(function()
    if selectedAction == "delete_instance" and not confirmDeleteArmed then
        confirmDeleteArmed = true
        syncDeleteButtons()
        appendLog("INFO", "delete_armed", "Press CONFIRM DEL again to delete " .. targetPathInput.Text)
        return
    end
    local op = buildOperationFromForm()
    confirmDeleteArmed = false
    syncDeleteButtons()
    runAndLogQuickTool(selectedAction, op)
end)

pushBackendBtn.MouseButton1Click:Connect(function()
    if selectedAction == "delete_instance" and not confirmDeleteArmed then
        confirmDeleteArmed = true
        syncDeleteButtons()
        appendLog("INFO", "delete_armed", "Destructive delete armed. Press CONFIRM QUEUE again to confirm.")
        return
    end
    local op = buildOperationFromForm()
    op.projectId = sessionId
    op.origin = "nova-roblox-plugin-v" .. Config.PLUGIN_VERSION
    confirmDeleteArmed = false
    syncDeleteButtons()
    task.spawn(function()
        local res = authClient:pushArtifact(op)
        appendLog(
            if res.ok then "OK" else "ERR",
            "push_artifact",
            if res.ok then "Queued '" .. selectedAction .. "' on NOVA backend." else (res.errorMessage or "Push failed.")
        )
    end)
end)

toggleButton.Click:Connect(function()
    widget.Enabled = not widget.Enabled
end)

-- Initial Boot
setTab("chat")
loadChatHistory()
appendLog("INFO", "boot", "NOVA CONNECT v" .. Config.PLUGIN_VERSION .. " loaded (" .. authClient:getBaseUrl() .. ")")
updateContentHeight()
