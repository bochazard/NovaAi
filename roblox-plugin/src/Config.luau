--!strict
--[[
    NOVA CONNECT v2.0.0 — Configuration & Security Allowlists
    Authoritative definitions shared by AuthClient, DataModelOps, and the DockWidget UI.
]]

local Config = {}

Config.PLUGIN_VERSION = "2.0.0"
Config.DEFAULT_BACKEND_URL = "https://ais-pre-tbh2yesfkcl5ekkttlgedw-11081048730.australia-southeast1.run.app"
Config.CLIENT_HEADER = "roblox-studio-plugin"

Config.POLL_INTERVAL_SEC = 2.0
Config.MAX_RETRIES = 3
Config.RETRY_BASE_SEC = 0.45
Config.MAX_CHAT_HISTORY = 40
Config.MAX_LOG_HISTORY = 60
Config.MAX_BATCH_OPS = 25
Config.MAX_SCRIPT_SOURCE_BYTES = 200000

Config.SETTING_KEYS = {
    BACKEND_URL = "NovaBackendUrl",
    SESSION_TOKEN = "NovaSessionToken",
    AUTO_RECONNECT = "NovaAutoReconnect",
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

-- Matte Carbon-Black, Electric Indigo-Violet, Ice Cyan & Signal Mint (NOVA Orbital Deck)
Config.THEME = {
    BgDeep = Color3.fromRGB(6, 7, 11),
    BgBase = Color3.fromRGB(11, 13, 20),
    Surface = Color3.fromRGB(17, 20, 31),
    SurfaceAlt = Color3.fromRGB(23, 27, 42),
    SurfaceHover = Color3.fromRGB(32, 38, 59),
    Stroke = Color3.fromRGB(48, 56, 86),
    StrokeSubtle = Color3.fromRGB(32, 38, 59),
    IndigoPrimary = Color3.fromRGB(124, 92, 255),
    IndigoBright = Color3.fromRGB(169, 148, 255),
    IndigoDeep = Color3.fromRGB(33, 25, 71),
    Cyan = Color3.fromRGB(56, 232, 255),
    Mint = Color3.fromRGB(42, 245, 152),
    Amber = Color3.fromRGB(255, 176, 32),
    Coral = Color3.fromRGB(255, 77, 109),
    TextPrimary = Color3.fromRGB(238, 241, 251),
    TextSecondary = Color3.fromRGB(154, 163, 194),
    TextMuted = Color3.fromRGB(102, 111, 144),
}

return Config
