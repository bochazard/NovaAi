--!strict
--[[
    NOVA CONNECT v2.5.0 — Configuration, Purple Studio Theme & Security Allowlists
    Authoritative definitions shared by AuthClient, DataModelOps, and the DockWidget UI.
    Powered by Nova Inc.
]]

local Config = {}

Config.PLUGIN_VERSION = "2.5.0"
Config.BRAND_SUBTITLE = "Powered by Nova Inc."
Config.DEFAULT_BACKEND_URL = "https://ais-pre-tbh2yesfkcl5ekkttlgedw-11081048730.australia-southeast1.run.app"
Config.CLIENT_HEADER = "roblox-studio-plugin"

Config.POLL_INTERVAL_SEC = 2.0
Config.SCRIPT_SYNC_INTERVAL_SEC = 10.0
Config.MAX_RETRIES = 3
Config.RETRY_BASE_SEC = 0.45
Config.MAX_CHAT_HISTORY = 50
Config.MAX_LOG_HISTORY = 80
Config.MAX_BATCH_OPS = 25
Config.MAX_SYNC_SCRIPTS = 60
Config.MAX_SCRIPT_SOURCE_BYTES = 200000

Config.SETTING_KEYS = {
    BACKEND_URL = "NovaBackendUrl",
    SESSION_TOKEN = "NovaSessionToken",
    PAIRING_ID = "NovaPairingId",
    AUTO_RECONNECT = "NovaAutoReconnect",
    AUTO_SCRIPT_SYNC = "NovaAutoScriptSync",
    AUTO_EXEC_TASKS = "NovaAutoExecTasks",
    CHAT_HISTORY = "NovaChatHistoryJson",
}

-- Allowed top-level Roblox services for read/write DataModel operations.
-- Blocks sensitive/internal services such as CoreGui, ScriptContext, HttpService, PluginDebugService.
Config.ALLOWED_SERVICES = {
    Workspace = true,
    ReplicatedStorage = true,
    ReplicatedFirst = true,
    ServerScriptService = true,
    ServerStorage = true,
    StarterGui = true,
    StarterPack = true,
    StarterPlayer = true,
    Lighting = true,
    SoundService = true,
    Teams = true,
    TestService = true,
}

Config.SCRIPT_SYNC_SERVICES = {
    "ServerScriptService",
    "ReplicatedStorage",
    "ReplicatedFirst",
    "StarterPlayer",
    "StarterGui",
    "StarterPack",
    "ServerStorage",
}

Config.ALLOWED_SCRIPT_CLASSES = {
    Script = true,
    LocalScript = true,
    ModuleScript = true,
}

Config.ALLOWED_CLASSES = {
    Folder = true,
    Model = true,
    Part = true,
    WedgePart = true,
    CornerWedgePart = true,
    TrussPart = true,
    MeshPart = true,
    SpawnLocation = true,
    Seat = true,
    VehicleSeat = true,
    Script = true,
    LocalScript = true,
    ModuleScript = true,
    RemoteEvent = true,
    RemoteFunction = true,
    BindableEvent = true,
    BindableFunction = true,
    ProximityPrompt = true,
    ClickDetector = true,
    Attachment = true,
    WeldConstraint = true,
    HingeConstraint = true,
    PointLight = true,
    SpotLight = true,
    SurfaceLight = true,
    Atmosphere = true,
    Sky = true,
    BloomEffect = true,
    ColorCorrectionEffect = true,
    DepthOfFieldEffect = true,
    SurfaceGui = true,
    BillboardGui = true,
    Decal = true,
    Texture = true,
    ParticleEmitter = true,
    Trail = true,
    Beam = true,
    Highlight = true,
    ScreenGui = true,
    Frame = true,
    CanvasGroup = true,
    TextButton = true,
    TextLabel = true,
    TextBox = true,
    ScrollingFrame = true,
    ImageLabel = true,
    ImageButton = true,
    ViewportFrame = true,
    UIListLayout = true,
    UIGridLayout = true,
    UIPageLayout = true,
    UICorner = true,
    UIStroke = true,
    UIGradient = true,
    UIPadding = true,
    UIAspectRatioConstraint = true,
    UIScale = true,
    Sound = true,
    SoundGroup = true,
    Humanoid = true,
    HumanoidDescription = true,
    Animation = true,
    Animator = true,
    Tool = true,
    StringValue = true,
    NumberValue = true,
    IntValue = true,
    BoolValue = true,
    ObjectValue = true,
    Color3Value = true,
    Vector3Value = true,
}

-- Properties that cannot be mutated through generic set_properties (use dedicated validated actions).
Config.BLOCKED_PROPERTIES = {
    Parent = true,
    LinkedSource = true,
    SourceAssetId = true,
    Sandboxed = true,
    Capabilities = true,
    ClassName = true,
    UniqueId = true,
}

Config.SUPPORTED_ACTIONS = {
    create_or_update_script = true,
    read_script_source = true,
    patch_script = true,
    create_instance = true,
    clone_instance = true,
    reparent_instance = true,
    rename_instance = true,
    delete_instance = true,
    inspect_instance = true,
    list_children = true,
    set_properties = true,
    get_properties = true,
    set_attribute = true,
    get_attributes = true,
    delete_attribute = true,
    add_tag = true,
    remove_tag = true,
    batch_operations = true,
}

-- NOVA Signature Purple & Matte Obsidian Palette (ChatGPT/Claude clean hierarchy)
Config.THEME = {
    BgDeep = Color3.fromRGB(10, 9, 15),
    BgBase = Color3.fromRGB(16, 14, 24),
    Surface = Color3.fromRGB(22, 19, 34),
    SurfaceAlt = Color3.fromRGB(30, 26, 46),
    SurfaceHover = Color3.fromRGB(41, 35, 64),
    Stroke = Color3.fromRGB(64, 52, 98),
    StrokeSubtle = Color3.fromRGB(42, 35, 66),
    PurplePrimary = Color3.fromRGB(147, 51, 234),   -- #9333EA logo purple
    PurpleBright = Color3.fromRGB(192, 132, 252),   -- #C084FC highlight
    PurpleDeep = Color3.fromRGB(44, 21, 74),        -- soft violet tint
    IndigoPrimary = Color3.fromRGB(147, 51, 234),   -- alias kept for readability
    IndigoBright = Color3.fromRGB(192, 132, 252),
    IndigoDeep = Color3.fromRGB(44, 21, 74),
    Cyan = Color3.fromRGB(168, 85, 247),            -- soft lavender-violet accent
    Mint = Color3.fromRGB(52, 211, 153),
    Amber = Color3.fromRGB(251, 191, 36),
    Coral = Color3.fromRGB(248, 113, 113),
    TextPrimary = Color3.fromRGB(245, 243, 255),
    TextSecondary = Color3.fromRGB(178, 170, 206),
    TextMuted = Color3.fromRGB(124, 114, 156),
}

return Config
