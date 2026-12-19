package com.example.data.templates

import com.example.data.model.DEFAULT_NOVA_BACKEND_URL

/**
 * Full-featured, strict Luau source for the official NOVA CONNECT v2.5.0 Roblox Studio plugin.
 * Generated from roblox-plugin/src/ via roblox-plugin/build_bundle.mjs.
 * Integrates secure 6-char pairing, automated task execution, hash-checked script syncing,
 * structured error reporting, and full ChangeHistoryService-safe Studio manipulation.
 */
object NovaStudioPluginTemplate {

    fun build(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
--!strict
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
    --!strict
    --[[
        NOVA CONNECT v2.5.0 — Configuration, Purple Studio Theme & Security Allowlists
        Authoritative definitions shared by AuthClient, DataModelOps, and the DockWidget UI.
        Powered by Nova Inc.
    ]]
    
    
    
    Config.PLUGIN_VERSION = "2.5.0"
    Config.BRAND_SUBTITLE = "Powered by Nova Inc."
    Config.DEFAULT_BACKEND_URL = "$backendUrl"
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
    
    -- [bundled Config]
    return Config
end)()

-- =========================================================================
-- [2/4] Module: AuthClient
-- =========================================================================
local AuthClient = (function()
    --!strict
    --[[
        NOVA CONNECT v2.5.0 — Secure Pairing, Authentication & Backend HTTP Client
        Supports:
          • One-time 6-character secure pairing code exchange (POST /api/roblox/plugin/pair)
          • Manual HTTPS endpoint + Bearer token auth (masked display, never logged)
          • Private/loopback/link-local host & embedded credential blocking
          • Exponential backoff retries on transient errors; fail-fast on 401/403/429/503
          • Script sync push, AI feedback (Auto-Train), model status & full-cycle triggers
    ]]
    
    local HttpService = game:GetService("HttpService")
    
    export type HttpResult = {
        ok: boolean,
        statusCode: number,
        data: any,
        errorCode: string?,
        errorMessage: string?,
        latencyMs: number,
        retryable: boolean,
    }
    
    export type HandshakeResult = {
        ok: boolean,
        authFailed: boolean,
        statusCode: number,
        engineVersion: string?,
        placeName: string?,
        pendingCount: number,
        message: string,
    }
    
    export type PairResult = {
        ok: boolean,
        pairingId: string?,
        maskedToken: string?,
        message: string,
    }
    
    local AuthClient = {}
    AuthClient.__index = AuthClient
    
    local function trim(s: string): string
        return (string.gsub(s, "^%s*(.-)%s*${'$'}", "%1"))
    end
    
    local function isPrivateOrUnsafeHost(host: string): boolean
        local lower = string.lower(host)
        lower = string.gsub(lower, "%.+${'$'}", "")
        lower = string.gsub(lower, "^%[(.*)%]${'$'}", "%1")
        if lower == "" or lower == "localhost" or lower == "::1" or lower == "::" then
            return true
        end
        if string.match(lower, "^127%.") ~= nil then return true end
        if string.match(lower, "^10%.") ~= nil then return true end
        if string.match(lower, "^192%.168%.") ~= nil then return true end
        if string.match(lower, "^169%.254%.") ~= nil then return true end
        if string.match(lower, "^0%.") ~= nil or lower == "0.0.0.0" then return true end
        if string.match(lower, "^f[cd][0-9a-f][0-9a-f]:") ~= nil then return true end
        if string.match(lower, "^fe[89ab][0-9a-f]:") ~= nil then return true end
        if string.match(lower, "^::ffff:127%.") ~= nil then return true end
        local octet2 = string.match(lower, "^172%.(%d+)%.")
        if octet2 then
            local n = tonumber(octet2)
            if n and n >= 16 and n <= 31 then return true end
        end
        return false
    end
    
    function AuthClient.validateBackendUrl(rawUrl: string): (boolean, string)
        local cleaned = trim(rawUrl)
        if cleaned == "" then
            cleaned = Config.DEFAULT_BACKEND_URL
        end
        cleaned = string.gsub(cleaned, "/+${'$'}", "")
    
        if string.sub(string.lower(cleaned), 1, 8) ~= "https://" then
            return false, "Backend URL must use HTTPS (https://...)."
        end
    
        local afterScheme = string.sub(cleaned, 9)
        local authority = string.match(afterScheme, "^([^/?#]+)") or ""
        if string.find(authority, "@", 1, true) then
            return false, "Embedded credentials in URLs are prohibited."
        end
        local host = string.match(authority, "^(%[[^%]]+%])") or string.match(authority, "^([^:]+)") or ""
        if isPrivateOrUnsafeHost(host) then
            return false, "Private, loopback, or link-local hosts are blocked."
        end
        if not string.find(host, ".", 1, true) then
            return false, "Enter a valid fully-qualified HTTPS hostname."
        end
    
        return true, cleaned
    end
    
    function AuthClient.maskToken(token: string): string
        local clean = trim(token)
        if clean == "" then
            return "(not paired)"
        end
        if #clean <= 8 then
            return string.rep("*", #clean)
        end
        return string.sub(clean, 1, 4) .. string.rep("*", math.min(12, #clean - 8)) .. string.sub(clean, -4)
    end
    
    function AuthClient.new(pluginRef: Plugin, sessionId: string)
        local savedUrl = pluginRef:GetSetting(Config.SETTING_KEYS.BACKEND_URL)
        local validUrl, normalizedUrl = AuthClient.validateBackendUrl(
            if typeof(savedUrl) == "string" and savedUrl ~= "" then savedUrl else Config.DEFAULT_BACKEND_URL
        )
        local self = setmetatable({
            _plugin = pluginRef,
            _sessionId = sessionId,
            _baseUrl = if validUrl then normalizedUrl else Config.DEFAULT_BACKEND_URL,
            _lastLatencyMs = nil :: number?,
        }, AuthClient)
        return self
    end
    
    function AuthClient:getBaseUrl(): string
        return self._baseUrl
    end
    
    function AuthClient:setBaseUrl(rawUrl: string): (boolean, string)
        local ok, result = AuthClient.validateBackendUrl(rawUrl)
        if not ok then
            return false, result
        end
        self._baseUrl = result
        pcall(function()
            self._plugin:SetSetting(Config.SETTING_KEYS.BACKEND_URL, result)
        end)
        return true, result
    end
    
    function AuthClient:getPairingId(): string
        local raw = self._plugin:GetSetting(Config.SETTING_KEYS.PAIRING_ID)
        if typeof(raw) == "string" then
            return trim(raw)
        end
        return ""
    end
    
    function AuthClient:getToken(): string
        local raw = self._plugin:GetSetting(Config.SETTING_KEYS.SESSION_TOKEN)
        if typeof(raw) == "string" then
            return trim(raw)
        end
        return ""
    end
    
    function AuthClient:isPaired(): boolean
        return self:getToken() ~= ""
    end
    
    function AuthClient:setToken(rawToken: string, pairingId: string?): (boolean, string)
        local clean = trim(rawToken)
        if clean == "" then
            return false, "Session token cannot be empty. Use Clear to remove it."
        end
        if #clean < 12 then
            return false, "Session token appears too short (minimum 12 characters)."
        end
        if string.find(clean, "%s") then
            return false, "Session token must not contain whitespace."
        end
        pcall(function()
            self._plugin:SetSetting(Config.SETTING_KEYS.SESSION_TOKEN, clean)
            if pairingId and pairingId ~= "" then
                self._plugin:SetSetting(Config.SETTING_KEYS.PAIRING_ID, pairingId)
            end
        end)
        return true, AuthClient.maskToken(clean)
    end
    
    function AuthClient:clearToken()
        pcall(function()
            self._plugin:SetSetting(Config.SETTING_KEYS.SESSION_TOKEN, "")
            self._plugin:SetSetting(Config.SETTING_KEYS.PAIRING_ID, "")
        end)
    end
    
    function AuthClient:getLastLatencyMs(): number?
        return self._lastLatencyMs
    end
    
    local function isHtmlResponse(body: string): boolean
        local head = string.lower(string.sub(trim(body), 1, 80))
        return string.sub(head, 1, 9) == "<!doctype" or string.sub(head, 1, 5) == "<html"
    end
    
    function AuthClient:requestJson(method: string, path: string, bodyTable: any?, includeAuth: boolean?): HttpResult
        local useAuth = if includeAuth == nil then true else includeAuth
        local validUrl, safeBase = AuthClient.validateBackendUrl(self._baseUrl)
        if not validUrl then
            return {
                ok = false,
                statusCode = 0,
                data = nil,
                errorCode = "INVALID_URL",
                errorMessage = safeBase,
                latencyMs = 0,
                retryable = false,
            }
        end
    
        local headers: { [string]: string } = {
            ["Content-Type"] = "application/json",
            ["Accept"] = "application/json",
            ["X-Nova-Client"] = Config.CLIENT_HEADER,
            ["X-Nova-Plugin-Version"] = Config.PLUGIN_VERSION,
            ["X-Nova-Session-Id"] = self._sessionId,
        }
        if useAuth then
            local token = self:getToken()
            if token ~= "" then
                headers["Authorization"] = "Bearer " .. token
            end
        end
    
        local payload: string? = nil
        if bodyTable ~= nil then
            local encOk, encoded = pcall(function()
                return HttpService:JSONEncode(bodyTable)
            end)
            if not encOk then
                return {
                    ok = false,
                    statusCode = 0,
                    data = nil,
                    errorCode = "JSON_ENCODE_FAILED",
                    errorMessage = "Failed to encode JSON request body.",
                    latencyMs = 0,
                    retryable = false,
                }
            end
            payload = encoded
        end
    
        local lastStatus = 0
        local lastError = "Network request failed."
        local lastCode = "NETWORK_ERROR"
    
        for attempt = 1, Config.MAX_RETRIES do
            local startClock = os.clock()
            local ok, response = pcall(function()
                return HttpService:RequestAsync({
                    Url = safeBase .. path,
                    Method = method,
                    Headers = headers,
                    Body = payload,
                })
            end)
            local elapsed = math.floor((os.clock() - startClock) * 1000)
    
            if ok and response then
                lastStatus = response.StatusCode
                local body = response.Body or ""
                if response.Success and not isHtmlResponse(body) then
                    self._lastLatencyMs = elapsed
                    local trimmedBody = trim(body)
                    if trimmedBody == "" or response.StatusCode == 204 or response.StatusCode == 304 then
                        return {
                            ok = true,
                            statusCode = response.StatusCode,
                            data = nil,
                            errorCode = nil,
                            errorMessage = nil,
                            latencyMs = elapsed,
                            retryable = false,
                        }
                    end
                    local decOk, decoded = pcall(function()
                        return HttpService:JSONDecode(trimmedBody)
                    end)
                    return {
                        ok = true,
                        statusCode = response.StatusCode,
                        data = if decOk then decoded else trimmedBody,
                        errorCode = nil,
                        errorMessage = nil,
                        latencyMs = elapsed,
                        retryable = false,
                    }
                end
    
                if isHtmlResponse(body) then
                    return {
                        ok = false,
                        statusCode = 403,
                        data = nil,
                        errorCode = "HTML_CHALLENGE",
                        errorMessage = "Received HTML challenge instead of JSON. Verify endpoint URL and auth.",
                        latencyMs = elapsed,
                        retryable = false,
                    }
                end
    
                if response.StatusCode == 401 then
                    return {
                        ok = false,
                        statusCode = 401,
                        data = nil,
                        errorCode = "UNAUTHORIZED",
                        errorMessage = "Unauthorized (401). Pair with a valid code or paste NOVA_SESSION_TOKEN in Pair.",
                        latencyMs = elapsed,
                        retryable = false,
                    }
                elseif response.StatusCode == 403 then
                    return {
                        ok = false,
                        statusCode = 403,
                        data = nil,
                        errorCode = "FORBIDDEN",
                        errorMessage = "Access denied (403). Verify plugin permissions and token.",
                        latencyMs = elapsed,
                        retryable = false,
                    }
                elseif response.StatusCode == 503 then
                    return {
                        ok = false,
                        statusCode = 503,
                        data = nil,
                        errorCode = "AUTH_UNCONFIGURED",
                        errorMessage = "Backend auth not configured (503). Set NOVA_SESSION_TOKEN on server.",
                        latencyMs = elapsed,
                        retryable = false,
                    }
                elseif response.StatusCode == 429 then
                    lastCode = "RATE_LIMITED"
                    lastError = "Rate limited (429). Backing off..."
                elseif response.StatusCode >= 400 and response.StatusCode < 500 then
                    local msg = "Client error (HTTP " .. tostring(response.StatusCode) .. ")."
                    local decOk, errObj = pcall(function()
                        return HttpService:JSONDecode(body)
                    end)
                    if decOk and typeof(errObj) == "table" and errObj.error then
                        msg = tostring(errObj.error)
                    end
                    return {
                        ok = false,
                        statusCode = response.StatusCode,
                        data = nil,
                        errorCode = "HTTP_" .. tostring(response.StatusCode),
                        errorMessage = msg,
                        latencyMs = elapsed,
                        retryable = false,
                    }
                else
                    lastCode = "SERVER_ERROR"
                    lastError = "Server error (HTTP " .. tostring(response.StatusCode) .. ")."
                end
            else
                lastCode = "HTTP_UNREACHABLE"
                lastError = "HttpService unreachable. Enable Game Settings -> Security -> Allow HTTP Requests."
            end
    
            if attempt < Config.MAX_RETRIES then
                task.wait(Config.RETRY_BASE_SEC * (2 ^ (attempt - 1)))
            end
        end
    
        return {
            ok = false,
            statusCode = lastStatus,
            data = nil,
            errorCode = lastCode,
            errorMessage = lastError,
            latencyMs = 0,
            retryable = true,
        }
    end
    
    --[[
        Exchanges a short-lived, single-use 6-character pairing code from the NOVA app/web UI
        for a verified session token over HTTPS. Never logs the code or returned token.
    ]]
    function AuthClient:pairWithCode(rawCode: string, placeName: string): PairResult
        local cleanCode = string.upper(string.gsub(trim(rawCode), "[^A-Za-z0-9]", ""))
        if #cleanCode < 6 then
            return {
                ok = false,
                pairingId = nil,
                maskedToken = nil,
                message = "Enter a valid 6-character pairing code.",
            }
        end
        local res = self:requestJson("POST", "/api/roblox/plugin/pair", {
            code = cleanCode,
            sessionId = self._sessionId,
            placeName = placeName,
            pluginVersion = Config.PLUGIN_VERSION,
        }, false)
        if not res.ok or typeof(res.data) ~= "table" then
            return {
                ok = false,
                pairingId = nil,
                maskedToken = nil,
                message = res.errorMessage or "Pairing rejected or expired.",
            }
        end
        local issuedToken = tostring(res.data.sessionToken or "")
        local pairingId = tostring(res.data.pairingId or "")
        if issuedToken == "" then
            return {
                ok = false,
                pairingId = nil,
                maskedToken = nil,
                message = "Pairing response missing session token.",
            }
        end
        local savedOk, maskedOrErr = self:setToken(issuedToken, pairingId)
        if not savedOk then
            return {
                ok = false,
                pairingId = nil,
                maskedToken = nil,
                message = maskedOrErr,
            }
        end
        return {
            ok = true,
            pairingId = pairingId,
            maskedToken = maskedOrErr,
            message = "Securely paired Studio session (" .. maskedOrErr .. ").",
        }
    end
    
    function AuthClient:verifyAndConnect(placeName: string): HandshakeResult
        local manifestRes = self:requestJson("GET", "/api/plugin/manifest", nil, false)
        local engineVersion: string? = nil
        if manifestRes.ok and typeof(manifestRes.data) == "table" then
            engineVersion = tostring(manifestRes.data.version or "2.1.0")
        elseif manifestRes.statusCode == 0 then
            return {
                ok = false,
                authFailed = false,
                statusCode = 0,
                engineVersion = nil,
                placeName = placeName,
                pendingCount = 0,
                message = manifestRes.errorMessage or "Unable to reach NOVA backend.",
            }
        end
    
        local statusRes = self:requestJson("GET", "/api/roblox/plugin/status", nil, true)
        if not statusRes.ok then
            local isAuthFailure = (statusRes.statusCode == 401 or statusRes.statusCode == 403 or statusRes.statusCode == 503)
            return {
                ok = false,
                authFailed = isAuthFailure,
                statusCode = statusRes.statusCode,
                engineVersion = engineVersion,
                placeName = placeName,
                pendingCount = 0,
                message = statusRes.errorMessage or "Authentication check failed.",
            }
        end
    
        local pending = 0
        if typeof(statusRes.data) == "table" then
            pending = tonumber(statusRes.data.pendingCount) or 0
        end
    
        return {
            ok = true,
            authFailed = false,
            statusCode = statusRes.statusCode,
            engineVersion = engineVersion,
            placeName = placeName,
            pendingCount = pending,
            message = "Connected to NOVA Engine" .. (if engineVersion then (" v" .. engineVersion) else ""),
        }
    end
    
    function AuthClient:pullQueue(placeName: string): HttpResult
        local qSession = HttpService:UrlEncode(self._sessionId)
        local qPlace = HttpService:UrlEncode(placeName)
        return self:requestJson("GET", "/api/roblox/plugin/pull?sessionId=" .. qSession .. "&placeName=" .. qPlace, nil, true)
    end
    
    function AuthClient:syncSnapshot(placeName: string, explorerTree: { [string]: { string } }, summary: string?): HttpResult
        return self:requestJson("POST", "/api/roblox/plugin/sync", {
            projectId = self._sessionId,
            sessionId = self._sessionId,
            placeName = placeName,
            platform = "ROBLOX_STUDIO",
            contextSummary = summary or "",
            explorer = explorerTree,
        }, true)
    end
    
    function AuthClient:pushScriptSync(placeName: string, scripts: { any }): HttpResult
        return self:requestJson("POST", "/api/roblox/plugin/scripts/sync", {
            projectId = self._sessionId,
            sessionId = self._sessionId,
            placeName = placeName,
            scripts = scripts,
        }, true)
    end
    
    function AuthClient:ackOperation(
        operationId: string,
        status: string,
        detail: string,
        diagnostics: { [string]: any }?
    ): HttpResult
        local payload: { [string]: any } = {
            operationId = operationId,
            status = status,
            detail = string.sub(detail, 1, 950),
        }
        if diagnostics then
            payload.errorCode = diagnostics.errorCode
            payload.durationMs = diagnostics.durationMs
            payload.failedProperties = diagnostics.failedProperties
        end
        return self:requestJson("POST", "/api/roblox/plugin/ack", payload, true)
    end
    
    function AuthClient:sendChat(message: string, contextText: string): HttpResult
        return self:requestJson("POST", "/api/roblox/plugin/chat", {
            projectId = self._sessionId,
            message = message,
            context = contextText,
            source = "nova-roblox-plugin-v" .. Config.PLUGIN_VERSION,
        }, true)
    end
    
    function AuthClient:sendFeedback(prompt: string, response: string, rating: number, mode: string?): HttpResult
        return self:requestJson("POST", "/api/engine/autotrain/feedback", {
            projectId = self._sessionId,
            prompt = prompt,
            response = response,
            rating = rating,
            mode = mode or "STUDIO_BUILDER",
            channel = "STUDIO_PLUGIN",
        }, true)
    end
    
    function AuthClient:triggerAutoTrain(): HttpResult
        return self:requestJson("POST", "/api/engine/autotrain/full-cycle", {}, true)
    end
    
    function AuthClient:getModelStatus(): HttpResult
        return self:requestJson("GET", "/api/engine/model/status", nil, true)
    end
    
    function AuthClient:pushArtifact(payload: { [string]: any }): HttpResult
        return self:requestJson("POST", "/api/roblox/plugin/push-artifact", payload, true)
    end
    
    -- [bundled AuthClient]
    return AuthClient
end)()

-- =========================================================================
-- [3/4] Module: DataModelOps
-- =========================================================================
local DataModelOps = (function()
    --!strict
    --[[
        NOVA CONNECT v2.5.0 — Safe DataModel Operations, Script Sync & Diagnostic Engine
        Full support for script, instance, property, attribute, tag, and atomic batch manipulation.
        Every mutation executes inside ChangeHistoryService recordings for native Ctrl+Z undo.
        Provides structured error codes, per-property failure diagnostics, and hash-based script syncing.
        Zero dynamic code execution (no loadstring). Strict allowlists for services, classes, and properties.
    ]]
    
    local ChangeHistoryService = game:GetService("ChangeHistoryService")
    local CollectionService = game:GetService("CollectionService")
    local Selection = game:GetService("Selection")
    
    export type PropertyFailure = {
        property: string,
        reason: string,
        expectedType: string?,
        receivedType: string,
    }
    
    export type ScriptSyncEntry = {
        path: string,
        name: string,
        className: string,
        lines: number,
        bytes: number,
        hash: string,
        source: string,
    }
    
    export type OpResult = {
        ok: boolean,
        action: string,
        summary: string,
        errorCode: string?,
        failedProperties: { PropertyFailure }?,
        durationMs: number,
        data: any?,
    }
    
    local DataModelOps = {}
    
    local function fail(
        action: string,
        errorCode: string,
        summary: string,
        failedProps: { PropertyFailure }?,
        data: any?
    ): OpResult
        return {
            ok = false,
            action = action,
            errorCode = errorCode,
            summary = summary,
            failedProperties = failedProps,
            durationMs = 0,
            data = data,
        }
    end
    
    local function succeed(action: string, summary: string, data: any?, failedProps: { PropertyFailure }?): OpResult
        return {
            ok = true,
            action = action,
            errorCode = nil,
            summary = summary,
            failedProperties = if failedProps and #failedProps > 0 then failedProps else nil,
            durationMs = 0,
            data = data,
        }
    end
    
    -- Lightweight deterministic FNV-1a style hash for change detection during script sync.
    function DataModelOps.computeHash(text: string): string
        local h = 2166136261
        local len = #text
        for i = 1, len do
            h = bit32.bxor(h, string.byte(text, i))
            h = (h * 16777619) % 4294967296
        end
        return string.format("%08x", h) .. ":" .. tostring(len)
    end
    
    local function countLines(text: string): number
        if text == "" then return 0 end
        local _, count = string.gsub(text, "\n", "\n")
        return count + 1
    end
    
    local function parsePathSegments(rawPath: string): { string }
        local segments: { string } = {}
        local trimmed = string.gsub(rawPath, "^%s*(.-)%s*${'$'}", "%1")
        if trimmed == "" or trimmed == "game" then
            return segments
        end
        local i = 1
        local len = #trimmed
        while i <= len do
            local ch = string.sub(trimmed, i, i)
            if ch == "." then
                i += 1
            elseif ch == "[" then
                local closeIdx = string.find(trimmed, "]", i + 1, true)
                if not closeIdx then break end
                local inner = string.sub(trimmed, i + 1, closeIdx - 1)
                inner = string.gsub(inner, '^["\'](.-)["\']${'$'}', "%1")
                if inner ~= "" then
                    table.insert(segments, inner)
                end
                i = closeIdx + 1
            else
                local nextSep = string.find(trimmed, "[%.%[]", i)
                local seg = if nextSep then string.sub(trimmed, i, nextSep - 1) else string.sub(trimmed, i)
                seg = string.gsub(seg, "^%s*(.-)%s*${'$'}", "%1")
                if seg ~= "" and seg ~= "game" then
                    table.insert(segments, seg)
                end
                i = if nextSep then nextSep else len + 1
            end
        end
        return segments
    end
    
    function DataModelOps.resolvePath(rawPath: string): (Instance?, string?, string?)
        local segments = parsePathSegments(rawPath)
        if #segments == 0 then
            return nil, "INVALID_PATH", "Target path must start with an allowlisted service (e.g. Workspace, ServerScriptService)."
        end
        local rootName = segments[1]
        if not Config.ALLOWED_SERVICES[rootName] then
            return nil, "SERVICE_BLOCKED", "Service '" .. rootName .. "' is not in the NOVA CONNECT allowlist."
        end
        local okSvc, svc = pcall(function()
            return game:GetService(rootName)
        end)
        if not okSvc or not svc then
            return nil, "INSTANCE_NOT_FOUND", "Could not access service '" .. rootName .. "'."
        end
        local current: Instance = svc
        for idx = 2, #segments do
            local nextChild = current:FindFirstChild(segments[idx])
            if not nextChild then
                return nil, "INSTANCE_NOT_FOUND", "Segment '" .. segments[idx] .. "' not found under " .. current:GetFullName()
            end
            current = nextChild
        end
        return current, nil, nil
    end
    
    local function isTopLevelService(inst: Instance): boolean
        return inst.Parent == game
    end
    
    local function isDescendantOrSelf(candidate: Instance, ancestor: Instance): boolean
        return candidate == ancestor or candidate:IsDescendantOf(ancestor)
    end
    
    -- =========================================================================
    -- Typed Property Codec (JSON <-> Roblox Datatypes)
    -- =========================================================================
    local function parseHexColor(hex: string): Color3?
        local clean = string.gsub(hex, "^#", "")
        if #clean ~= 6 then return nil end
        local r = tonumber(string.sub(clean, 1, 2), 16)
        local g = tonumber(string.sub(clean, 3, 4), 16)
        local b = tonumber(string.sub(clean, 5, 6), 16)
        if r and g and b then
            return Color3.fromRGB(r, g, b)
        end
        return nil
    end
    
    function DataModelOps.decodePropertyValue(key: string, val: any): any
        if typeof(val) == "string" then
            if (key == "Color" or string.sub(key, -6) == "Color3" or key == "BackgroundColor3" or key == "TextColor3" or key == "BorderColor3" or key == "ImageColor3" or key == "FillColor" or key == "OutlineColor") and string.sub(val, 1, 1) == "#" then
                local parsed = parseHexColor(val)
                if parsed then return parsed end
            end
            local enumType, enumItem = string.match(val, "^Enum%.([%w_]+)%.([%w_]+)${'$'}")
            if enumType and enumItem then
                local enumOk, resolved = pcall(function()
                    return (Enum :: any)[enumType][enumItem]
                end)
                if enumOk and resolved ~= nil then return resolved end
            end
            if key == "Material" then
                local ok, mat = pcall(function() return (Enum.Material :: any)[val] end)
                if ok and mat then return mat end
            elseif key == "Font" then
                local ok, f = pcall(function() return (Enum.Font :: any)[val] end)
                if ok and f then return f end
            elseif key == "BrickColor" then
                local ok, bc = pcall(function() return BrickColor.new(val) end)
                if ok and bc then return bc end
            elseif key == "RunContext" then
                local ok, rc = pcall(function() return (Enum.RunContext :: any)[val] end)
                if ok and rc then return rc end
            elseif key == "TextXAlignment" then
                local ok, tx = pcall(function() return (Enum.TextXAlignment :: any)[val] end)
                if ok and tx then return tx end
            elseif key == "TextYAlignment" then
                local ok, ty = pcall(function() return (Enum.TextYAlignment :: any)[val] end)
                if ok and ty then return ty end
            elseif key == "ApplyStrokeMode" then
                local ok, sm = pcall(function() return (Enum.ApplyStrokeMode :: any)[val] end)
                if ok and sm then return sm end
            end
            return val
        elseif typeof(val) == "table" then
            if typeof(val.__ref) == "string" then
                local target = DataModelOps.resolvePath(val.__ref)
                return target
            end
            if val.__type == "CFrame" and typeof(val.position) == "table" then
                local p = val.position
                local base = CFrame.new(tonumber(p[1]) or 0, tonumber(p[2]) or 0, tonumber(p[3]) or 0)
                if typeof(val.rotation) == "table" then
                    local r = val.rotation
                    return base * CFrame.Angles(math.rad(tonumber(r[1]) or 0), math.rad(tonumber(r[2]) or 0), math.rad(tonumber(r[3]) or 0))
                end
                return base
            elseif val.__type == "UDim2" then
                return UDim2.new(tonumber(val.sx) or 0, tonumber(val.ox) or 0, tonumber(val.sy) or 0, tonumber(val.oy) or 0)
            elseif val.__type == "UDim" then
                return UDim.new(tonumber(val.s) or 0, tonumber(val.o) or 0)
            elseif val.__type == "Vector2" then
                return Vector2.new(tonumber(val.x) or 0, tonumber(val.y) or 0)
            elseif val.__type == "Vector3" then
                return Vector3.new(tonumber(val.x) or 0, tonumber(val.y) or 0, tonumber(val.z) or 0)
            elseif val.__type == "Color3" then
                return Color3.fromRGB(tonumber(val.r) or 255, tonumber(val.g) or 255, tonumber(val.b) or 255)
            elseif val.__type == "NumberRange" then
                return NumberRange.new(tonumber(val.min) or 0, tonumber(val.max) or tonumber(val.min) or 0)
            elseif val.__type == "NumberSequence" then
                if typeof(val.keypoints) == "table" and #val.keypoints >= 2 then
                    local kps = {}
                    for _, kp in ipairs(val.keypoints) do
                        if typeof(kp) == "table" then
                            table.insert(kps, NumberSequenceKeypoint.new(tonumber(kp.t) or 0, tonumber(kp.v) or 0, tonumber(kp.e) or 0))
                        end
                    end
                    if #kps >= 2 then
                        local ok, ns = pcall(function() return NumberSequence.new(kps) end)
                        if ok and ns then return ns end
                    end
                elseif val.value ~= nil then
                    return NumberSequence.new(tonumber(val.value) or 0)
                end
            elseif val.__type == "ColorSequence" then
                if typeof(val.keypoints) == "table" and #val.keypoints >= 2 then
                    local kps = {}
                    for _, kp in ipairs(val.keypoints) do
                        if typeof(kp) == "table" then
                            local c = if typeof(kp.color) == "string" then parseHexColor(kp.color)
                                elseif typeof(kp.color) == "table" then Color3.fromRGB(tonumber(kp.color[1]) or 255, tonumber(kp.color[2]) or 255, tonumber(kp.color[3]) or 255)
                                else Color3.new(1, 1, 1)
                            table.insert(kps, ColorSequenceKeypoint.new(tonumber(kp.t) or 0, c or Color3.new(1, 1, 1)))
                        end
                    end
                    if #kps >= 2 then
                        local ok, cs = pcall(function() return ColorSequence.new(kps) end)
                        if ok and cs then return cs end
                    end
                elseif typeof(val.color) == "string" then
                    local c = parseHexColor(val.color)
                    if c then return ColorSequence.new(c) end
                end
            end
    
            local len = #val
            if len == 12 and key == "CFrame" then
                return CFrame.new(
                    val[1], val[2], val[3], val[4], val[5], val[6],
                    val[7], val[8], val[9], val[10], val[11], val[12]
                )
            elseif len == 4 and (key == "Size" or key == "Position" or key == "UDim2") then
                return UDim2.new(val[1], val[2], val[3], val[4])
            elseif len == 3 then
                if key == "Position" or key == "Size" or key == "Orientation" or key == "Velocity" or key == "AssemblyLinearVelocity" or key == "ExtentsSize" or key == "StudsOffset" then
                    return Vector3.new(val[1], val[2], val[3])
                elseif key == "CFrame" then
                    return CFrame.new(val[1], val[2], val[3])
                elseif key == "Color" or string.sub(key, -6) == "Color3" or key == "BackgroundColor3" or key == "TextColor3" or key == "BorderColor3" or key == "ImageColor3" or key == "FillColor" or key == "OutlineColor" or key == "Ambient" or key == "OutdoorAmbient" then
                    return Color3.fromRGB(val[1], val[2], val[3])
                end
            elseif len == 2 then
                if key == "AnchorPoint" or key == "Vector2" or key == "CanvasPosition" then
                    return Vector2.new(val[1], val[2])
                elseif key == "CornerRadius" or key == "PaddingTop" or key == "PaddingBottom" or key == "PaddingLeft" or key == "PaddingRight" or key == "Padding" then
                    return UDim.new(val[1], val[2])
                elseif key == "Lifetime" or key == "Speed" or key == "NumberRange" then
                    return NumberRange.new(val[1], val[2])
                end
            end
        end
        return val
    end
    
    function DataModelOps.encodePropertyValue(val: any): any
        local t = typeof(val)
        if t == "Vector3" then
            return { val.X, val.Y, val.Z }
        elseif t == "Vector2" then
            return { val.X, val.Y }
        elseif t == "CFrame" then
            return { val:GetComponents() }
        elseif t == "Color3" then
            return { math.round(val.R * 255), math.round(val.G * 255), math.round(val.B * 255) }
        elseif t == "BrickColor" then
            return val.Name
        elseif t == "UDim2" then
            return { val.X.Scale, val.X.Offset, val.Y.Scale, val.Y.Offset }
        elseif t == "UDim" then
            return { val.Scale, val.Offset }
        elseif t == "NumberRange" then
            return { val.Min, val.Max }
        elseif t == "EnumItem" then
            return tostring(val)
        elseif t == "Instance" then
            return val:GetFullName()
        elseif t == "boolean" or t == "number" or t == "string" then
            return val
        end
        return tostring(val)
    end
    
    function DataModelOps.applyProperties(inst: Instance, props: { [string]: any }): ({ string }, { PropertyFailure })
        local applied: { string } = {}
        local failed: { PropertyFailure } = {}
        for key, rawVal in pairs(props) do
            local propName = tostring(key)
            if Config.BLOCKED_PROPERTIES[propName] == true then
                table.insert(failed, {
                    property = propName,
                    reason = "Blocked protected property (use dedicated action).",
                    expectedType = nil,
                    receivedType = typeof(rawVal),
                })
            else
                local decoded = DataModelOps.decodePropertyValue(propName, rawVal)
                local readOk, currentVal = pcall(function()
                    return (inst :: any)[propName]
                end)
                local expectedType = if readOk then typeof(currentVal) else nil
    
                local ok, err = pcall(function()
                    (inst :: any)[propName] = decoded
                end)
                if ok then
                    table.insert(applied, propName)
                else
                    table.insert(failed, {
                        property = propName,
                        reason = string.sub(tostring(err), 1, 140),
                        expectedType = expectedType,
                        receivedType = typeof(decoded),
                    })
                end
            end
        end
        return applied, failed
    end
    
    local function formatPropertyFailures(failed: { PropertyFailure }): string
        local parts: { string } = {}
        for _, f in ipairs(failed) do
            local typeNote = if f.expectedType and f.expectedType ~= f.receivedType
                then (" [expected " .. f.expectedType .. ", got " .. f.receivedType .. "]")
                else ""
            table.insert(parts, f.property .. typeNote .. ": " .. f.reason)
        end
        return table.concat(parts, "; ")
    end
    
    local function setScriptSource(inst: LuaSourceContainer, source: string)
        (inst :: any).Source = source
    end
    
    local function applyAttributesAndTags(inst: Instance, op: { [string]: any }): { PropertyFailure }
        local attrErrors: { PropertyFailure } = {}
        if typeof(op.attributes) == "table" then
            for k, v in pairs(op.attributes) do
                local attrKey = tostring(k)
                local decoded = DataModelOps.decodePropertyValue(attrKey, v)
                local ok, err = pcall(function()
                    inst:SetAttribute(attrKey, decoded)
                end)
                if not ok then
                    table.insert(attrErrors, {
                        property = "attr:" .. attrKey,
                        reason = string.sub(tostring(err), 1, 120),
                        expectedType = nil,
                        receivedType = typeof(decoded),
                    })
                end
            end
        end
        if typeof(op.tags) == "table" then
            for _, tag in ipairs(op.tags) do
                if typeof(tag) == "string" and tag ~= "" then
                    CollectionService:AddTag(inst, tag)
                end
            end
        end
        return attrErrors
    end
    
    local function buildChildTree(parentInst: Instance, childrenSpec: { any }): (number, { PropertyFailure })
        local createdCount = 0
        local errors: { PropertyFailure } = {}
        for _, spec in ipairs(childrenSpec) do
            if typeof(spec) == "table" then
                local cls = tostring(spec.className or "Folder")
                if Config.ALLOWED_CLASSES[cls] then
                    local ok, childOrErr = pcall(function()
                        return Instance.new(cls)
                    end)
                    if ok and childOrErr then
                        local child = childOrErr :: Instance
                        child.Name = tostring(spec.name or cls)
                        if typeof(spec.properties) == "table" then
                            local _, propFailed = DataModelOps.applyProperties(child, spec.properties)
                            for _, pf in ipairs(propFailed) do
                                pf.property = child.Name .. "." .. pf.property
                                table.insert(errors, pf)
                            end
                        end
                        if typeof(spec.source) == "string" and child:IsA("LuaSourceContainer") then
                            setScriptSource(child :: LuaSourceContainer, spec.source)
                        end
                        local attrErrs = applyAttributesAndTags(child, spec)
                        for _, ae in ipairs(attrErrs) do
                            ae.property = child.Name .. "." .. ae.property
                            table.insert(errors, ae)
                        end
                        child.Parent = parentInst
                        createdCount += 1
                        if typeof(spec.children) == "table" then
                            local subCount, subErrors = buildChildTree(child, spec.children)
                            createdCount += subCount
                            for _, se in ipairs(subErrors) do table.insert(errors, se) end
                        end
                    else
                        table.insert(errors, {
                            property = cls,
                            reason = "Instance.new failed: " .. tostring(childOrErr),
                            expectedType = nil,
                            receivedType = "Instance",
                        })
                    end
                else
                    table.insert(errors, {
                        property = cls,
                        reason = "Disallowed child className.",
                        expectedType = "AllowlistedClass",
                        receivedType = cls,
                    })
                end
            end
        end
        return createdCount, errors
    end
    
    -- =========================================================================
    -- Explorer Snapshot & Script Sync Scanner
    -- =========================================================================
    function DataModelOps.buildExplorerSnapshot(maxChildrenPerService: number?): { [string]: { string } }
        local limit = maxChildrenPerService or 40
        local tree: { [string]: { string } } = {}
        for svcName, allowed in pairs(Config.ALLOWED_SERVICES) do
            if allowed then
                local ok, svc = pcall(function() return game:GetService(svcName) end)
                if ok and svc then
                    local list: { string } = {}
                    local children = svc:GetChildren()
                    for idx = 1, math.min(#children, limit) do
                        local c = children[idx]
                        table.insert(list, c.Name .. " (" .. c.ClassName .. ")")
                    end
                    if #children > limit then
                        table.insert(list, "... +" .. tostring(#children - limit) .. " more")
                    end
                    tree[svcName] = list
                end
            end
        end
        return tree
    end
    
    function DataModelOps.collectScriptsForSync(maxScripts: number?): { ScriptSyncEntry }
        local limit = maxScripts or Config.MAX_SYNC_SCRIPTS
        local scripts: { ScriptSyncEntry } = {}
        for _, svcName in ipairs(Config.SCRIPT_SYNC_SERVICES) do
            if #scripts >= limit then break end
            local ok, svc = pcall(function() return game:GetService(svcName) end)
            if ok and svc then
                local descendants = svc:GetDescendants()
                for _, inst in ipairs(descendants) do
                    if #scripts >= limit then break end
                    if inst:IsA("LuaSourceContainer") then
                        local srcOk, src = pcall(function() return tostring((inst :: any).Source or "") end)
                        if srcOk and #src <= Config.MAX_SCRIPT_SOURCE_BYTES then
                            table.insert(scripts, {
                                path = inst:GetFullName(),
                                name = inst.Name,
                                className = inst.ClassName,
                                lines = countLines(src),
                                bytes = #src,
                                hash = DataModelOps.computeHash(src),
                                source = string.sub(src, 1, 40000),
                            })
                        end
                    end
                end
            end
        end
        return scripts
    end
    
    -- =========================================================================
    -- Single Operation Dispatcher (Internal, wrapped by execute())
    -- =========================================================================
    local function runOperationInner(op: { [string]: any }): OpResult
        local action = tostring(op.action or "")
        if not Config.SUPPORTED_ACTIONS[action] then
            return fail(action, "INVALID_ACTION", "Unsupported action: " .. action)
        end
    
        -- 1. SCRIPT MANIPULATION ------------------------------------------------
        if action == "create_or_update_script" then
            local parentInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or "ServerScriptService"))
            if not parentInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Parent path not found.")
            end
            local name = tostring(op.name or "NovaScript")
            local className = tostring(op.className or "Script")
            if not Config.ALLOWED_SCRIPT_CLASSES[className] then
                return fail(action, "CLASS_BLOCKED", "Invalid script className: " .. className)
            end
            local source = tostring(op.source or "")
            if #source > Config.MAX_SCRIPT_SOURCE_BYTES then
                return fail(action, "SCRIPT_TOO_LARGE", "Script source exceeds maximum allowed size (" .. tostring(Config.MAX_SCRIPT_SOURCE_BYTES) .. " bytes).")
            end
            local existing = parentInst:FindFirstChild(name)
            local scriptInst: LuaSourceContainer
            local createdNew = false
            if existing then
                if existing:IsA("LuaSourceContainer") then
                    scriptInst = existing
                else
                    return fail(
                        action,
                        "SCRIPT_TYPE_CONFLICT",
                        "Cannot overwrite non-script '" .. existing:GetFullName() .. "' (" .. existing.ClassName .. ")."
                    )
                end
            else
                scriptInst = Instance.new(className) :: LuaSourceContainer
                scriptInst.Name = name
                scriptInst.Parent = parentInst
                createdNew = true
            end
            setScriptSource(scriptInst, source)
            local failedProps: { PropertyFailure } = {}
            if typeof(op.properties) == "table" then
                local _, pf = DataModelOps.applyProperties(scriptInst, op.properties)
                for _, item in ipairs(pf) do table.insert(failedProps, item) end
            end
            local attrErrs = applyAttributesAndTags(scriptInst, op)
            for _, item in ipairs(attrErrs) do table.insert(failedProps, item) end
            Selection:Set({ scriptInst })
            local lines = countLines(source)
            local hash = DataModelOps.computeHash(source)
            local note = if #failedProps > 0 then (" | warnings: " .. formatPropertyFailures(failedProps)) else ""
            return succeed(
                action,
                (if createdNew then "Created " else "Updated ") .. scriptInst:GetFullName() .. " (" .. tostring(lines) .. " lines)" .. note,
                { fullName = scriptInst:GetFullName(), className = scriptInst.ClassName, lines = lines, hash = hash, created = createdNew },
                failedProps
            )
    
        elseif action == "read_script_source" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target script not found.")
            end
            if not targetInst:IsA("LuaSourceContainer") then
                return fail(action, "TYPE_MISMATCH", targetInst:GetFullName() .. " is a " .. targetInst.ClassName .. ", not a script.")
            end
            local src = tostring((targetInst :: any).Source or "")
            return succeed(
                action,
                "Read " .. targetInst:GetFullName() .. " (" .. tostring(countLines(src)) .. " lines)",
                {
                    fullName = targetInst:GetFullName(),
                    className = targetInst.ClassName,
                    lines = countLines(src),
                    hash = DataModelOps.computeHash(src),
                    source = string.sub(src, 1, 50000),
                }
            )
    
        elseif action == "patch_script" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target script not found.")
            end
            if not targetInst:IsA("LuaSourceContainer") then
                return fail(action, "TYPE_MISMATCH", targetInst:GetFullName() .. " is not a LuaSourceContainer.")
            end
            local patch = op.patch
            if typeof(patch) ~= "table" then
                return fail(action, "INVALID_PAYLOAD", "patch object { find, replace } is required.")
            end
            local findStr = tostring(patch.find or "")
            local replaceStr = tostring(patch.replace or "")
            if findStr == "" then
                return fail(action, "INVALID_PAYLOAD", "patch.find cannot be empty.")
            end
            local currentSrc = tostring((targetInst :: any).Source or "")
            local startIdx, endIdx = string.find(currentSrc, findStr, 1, true)
            if not startIdx or not endIdx then
                return fail(action, "PATCH_NOT_FOUND", "Patch target snippet not found in " .. targetInst:GetFullName())
            end
            local updatedSrc = string.sub(currentSrc, 1, startIdx - 1) .. replaceStr .. string.sub(currentSrc, endIdx + 1)
            if #updatedSrc > Config.MAX_SCRIPT_SOURCE_BYTES then
                return fail(action, "SCRIPT_TOO_LARGE", "Patched script exceeds maximum allowed size.")
            end
            setScriptSource(targetInst :: LuaSourceContainer, updatedSrc)
            Selection:Set({ targetInst })
            return succeed(
                action,
                "Patched " .. targetInst:GetFullName() .. " (" .. tostring(countLines(updatedSrc)) .. " lines)",
                { fullName = targetInst:GetFullName(), lines = countLines(updatedSrc), hash = DataModelOps.computeHash(updatedSrc) }
            )
    
        -- 2. INSTANCE MANIPULATION ----------------------------------------------
        elseif action == "create_instance" then
            local className = tostring(op.className or "Folder")
            if not Config.ALLOWED_CLASSES[className] then
                return fail(action, "CLASS_BLOCKED", "Class not in allowlist: " .. className)
            end
            local parentInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or "Workspace"))
            if not parentInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Parent path not found.")
            end
            local created = Instance.new(className)
            created.Name = tostring(op.name or className)
            local applied: { string } = {}
            local failed: { PropertyFailure } = {}
            if typeof(op.properties) == "table" then
                applied, failed = DataModelOps.applyProperties(created, op.properties)
            end
            if typeof(op.source) == "string" and created:IsA("LuaSourceContainer") then
                setScriptSource(created :: LuaSourceContainer, op.source)
            end
            local attrErrs = applyAttributesAndTags(created, op)
            for _, ae in ipairs(attrErrs) do table.insert(failed, ae) end
            local childCount = 0
            if typeof(op.children) == "table" then
                local cCount, cErrs = buildChildTree(created, op.children)
                childCount = cCount
                for _, ce in ipairs(cErrs) do table.insert(failed, ce) end
            end
            created.Parent = parentInst
            Selection:Set({ created })
            local note = if #failed > 0 then (" | warnings: " .. formatPropertyFailures(failed)) else ""
            return succeed(
                action,
                "Created " .. created:GetFullName() .. (if childCount > 0 then (" +" .. tostring(childCount) .. " children") else "") .. note,
                { fullName = created:GetFullName(), className = className, applied = applied, failedCount = #failed, childCount = childCount },
                failed
            )
    
        elseif action == "clone_instance" then
            local sourceInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not sourceInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Source instance not found.")
            end
            if isTopLevelService(sourceInst) then
                return fail(action, "TOP_LEVEL_PROTECTED", "Cannot clone top-level Roblox service.")
            end
            local destParent = sourceInst.Parent
            if typeof(op.newParentPath) == "string" and op.newParentPath ~= "" then
                local resolvedDest, destCode, destErr = DataModelOps.resolvePath(op.newParentPath)
                if not resolvedDest then
                    return fail(action, destCode or "INSTANCE_NOT_FOUND", destErr or "Destination parent not found.")
                end
                destParent = resolvedDest
            end
            local cloned = sourceInst:Clone()
            if not cloned then
                return fail(action, "NOT_CLONEABLE", "Instance '" .. sourceInst:GetFullName() .. "' is not Archivable/cloneable.")
            end
            if typeof(op.name) == "string" and op.name ~= "" then
                cloned.Name = op.name
            end
            local failedProps: { PropertyFailure } = {}
            if typeof(op.properties) == "table" then
                _, failedProps = DataModelOps.applyProperties(cloned, op.properties)
            end
            cloned.Parent = destParent
            Selection:Set({ cloned })
            return succeed(action, "Cloned to " .. cloned:GetFullName(), { fullName = cloned:GetFullName() }, failedProps)
    
        elseif action == "reparent_instance" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            if isTopLevelService(targetInst) then
                return fail(action, "TOP_LEVEL_PROTECTED", "Cannot reparent top-level Roblox service.")
            end
            local newParent, destCode, destErr = DataModelOps.resolvePath(tostring(op.newParentPath or ""))
            if not newParent then
                return fail(action, destCode or "INSTANCE_NOT_FOUND", destErr or "Destination parent not found.")
            end
            if isDescendantOrSelf(newParent, targetInst) then
                return fail(action, "CIRCULAR_REPARENT", "Cannot move an instance inside itself or its descendant.")
            end
            targetInst.Parent = newParent
            if typeof(op.newName) == "string" and op.newName ~= "" then
                targetInst.Name = op.newName
            end
            Selection:Set({ targetInst })
            return succeed(action, "Moved to " .. targetInst:GetFullName(), { fullName = targetInst:GetFullName() })
    
        elseif action == "rename_instance" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            if isTopLevelService(targetInst) then
                return fail(action, "TOP_LEVEL_PROTECTED", "Cannot rename top-level Roblox service.")
            end
            local newName = tostring(op.newName or op.name or "")
            if newName == "" then
                return fail(action, "INVALID_PAYLOAD", "newName is required.")
            end
            local oldName = targetInst.Name
            targetInst.Name = newName
            return succeed(action, "Renamed " .. oldName .. " -> " .. targetInst:GetFullName(), { fullName = targetInst:GetFullName() })
    
        elseif action == "delete_instance" then
            if op.confirmDestructive ~= true then
                return fail(action, "DESTRUCTIVE_NOT_CONFIRMED", "Destructive delete_instance requires confirmDestructive = true.")
            end
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            if isTopLevelService(targetInst) then
                return fail(action, "TOP_LEVEL_PROTECTED", "Refusing to delete top-level Roblox service.")
            end
            local fullName = targetInst:GetFullName()
            targetInst:Destroy()
            return succeed(action, "Deleted " .. fullName, { deleted = fullName })
    
        elseif action == "inspect_instance" or action == "list_children" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or "Workspace"))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local childrenInfo = {}
            for _, child in ipairs(targetInst:GetChildren()) do
                table.insert(childrenInfo, {
                    name = child.Name,
                    className = child.ClassName,
                    childCount = #child:GetChildren(),
                })
            end
            local attrs = {}
            for k, v in pairs(targetInst:GetAttributes()) do
                attrs[k] = DataModelOps.encodePropertyValue(v)
            end
            local tags = CollectionService:GetTags(targetInst)
            return succeed(
                action,
                targetInst:GetFullName() .. " (" .. targetInst.ClassName .. ", " .. tostring(#childrenInfo) .. " children, " .. tostring(#tags) .. " tags)",
                {
                    fullName = targetInst:GetFullName(),
                    name = targetInst.Name,
                    className = targetInst.ClassName,
                    children = childrenInfo,
                    attributes = attrs,
                    tags = tags,
                }
            )
    
        -- 3. PROPERTY, ATTRIBUTE & TAG MANIPULATION -----------------------------
        elseif action == "set_properties" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            if typeof(op.properties) ~= "table" then
                return fail(action, "INVALID_PAYLOAD", "properties JSON object is required.")
            end
            local applied, failed = DataModelOps.applyProperties(targetInst, op.properties)
            Selection:Set({ targetInst })
            local detail = "Set " .. tostring(#applied) .. " prop(s) on " .. targetInst:GetFullName()
            if #failed > 0 then
                detail ..= " | errors: " .. formatPropertyFailures(failed)
            end
            if #applied == 0 and #failed > 0 then
                return fail(action, "PROPERTY_WRITE_FAILED", detail, failed, { applied = applied, failedCount = #failed })
            end
            return succeed(action, detail, { applied = applied, failedCount = #failed }, failed)
    
        elseif action == "get_properties" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local propList: { string } = if typeof(op.propertyNames) == "table"
                then op.propertyNames :: { string }
                else { "Name", "ClassName", "Archivable", "Position", "Size", "Color", "Material", "Anchored", "Transparency", "CanCollide", "Visible", "Enabled", "Text", "Brightness", "Range" }
            local out: { [string]: any } = {}
            local missing: { PropertyFailure } = {}
            for _, pName in ipairs(propList) do
                local key = tostring(pName)
                local ok, val = pcall(function()
                    return (targetInst :: any)[key]
                end)
                if ok then
                    out[key] = DataModelOps.encodePropertyValue(val)
                elseif typeof(op.propertyNames) == "table" then
                    table.insert(missing, {
                        property = key,
                        reason = "Property unavailable on " .. targetInst.ClassName,
                        expectedType = nil,
                        receivedType = "nil",
                    })
                end
            end
            return succeed(
                action,
                "Read " .. tostring(next(out) ~= nil and "properties" or "0 properties") .. " from " .. targetInst:GetFullName(),
                { fullName = targetInst:GetFullName(), properties = out },
                missing
            )
    
        elseif action == "set_attribute" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local key = tostring(op.key or "")
            if key == "" then
                return fail(action, "INVALID_PAYLOAD", "Attribute key is required.")
            end
            local decoded = DataModelOps.decodePropertyValue(key, op.value)
            local setOk, setErr = pcall(function()
                targetInst:SetAttribute(key, decoded)
            end)
            if not setOk then
                return fail(action, "ATTRIBUTE_WRITE_FAILED", "Failed setting attribute '" .. key .. "': " .. tostring(setErr))
            end
            return succeed(action, "Set attribute '" .. key .. "' on " .. targetInst:GetFullName(), { key = key, value = op.value })
    
        elseif action == "get_attributes" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local attrs = {}
            for k, v in pairs(targetInst:GetAttributes()) do
                attrs[k] = DataModelOps.encodePropertyValue(v)
            end
            return succeed(action, "Read attributes from " .. targetInst:GetFullName(), attrs)
    
        elseif action == "delete_attribute" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local key = tostring(op.key or "")
            if key == "" then
                return fail(action, "INVALID_PAYLOAD", "Attribute key is required.")
            end
            targetInst:SetAttribute(key, nil)
            return succeed(action, "Removed attribute '" .. key .. "' from " .. targetInst:GetFullName(), { key = key })
    
        elseif action == "add_tag" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local tag = tostring(op.tag or "")
            if tag == "" then
                return fail(action, "INVALID_PAYLOAD", "Tag name is required.")
            end
            CollectionService:AddTag(targetInst, tag)
            return succeed(action, "Added tag '" .. tag .. "' to " .. targetInst:GetFullName(), { tag = tag })
    
        elseif action == "remove_tag" then
            local targetInst, pathCode, pathErr = DataModelOps.resolvePath(tostring(op.targetPath or ""))
            if not targetInst then
                return fail(action, pathCode or "INSTANCE_NOT_FOUND", pathErr or "Target instance not found.")
            end
            local tag = tostring(op.tag or "")
            if tag == "" then
                return fail(action, "INVALID_PAYLOAD", "Tag name is required.")
            end
            CollectionService:RemoveTag(targetInst, tag)
            return succeed(action, "Removed tag '" .. tag .. "' from " .. targetInst:GetFullName(), { tag = tag })
    
        elseif action == "batch_operations" then
            local ops = op.operations
            if typeof(ops) ~= "table" or #ops == 0 then
                return fail(action, "INVALID_PAYLOAD", "operations array is required for batch_operations.")
            end
            if #ops > Config.MAX_BATCH_OPS then
                return fail(action, "BATCH_TOO_LARGE", "Batch exceeds max size (" .. tostring(Config.MAX_BATCH_OPS) .. ").")
            end
            local results = {}
            local okCount = 0
            local errorsSummary: { string } = {}
            for idx, subOp in ipairs(ops) do
                if typeof(subOp) == "table" and tostring(subOp.action or "") ~= "batch_operations" then
                    local r = runOperationInner(subOp)
                    table.insert(results, r)
                    if r.ok then
                        okCount += 1
                    else
                        table.insert(errorsSummary, "#" .. tostring(idx) .. " [" .. tostring(r.errorCode or "ERR") .. "] " .. r.summary)
                    end
                end
            end
            local summary = "Batch: " .. tostring(okCount) .. "/" .. tostring(#results) .. " succeeded"
            if #errorsSummary > 0 then
                summary ..= " | " .. table.concat(errorsSummary, "; ")
                return fail(action, "BATCH_PARTIAL_FAILURE", summary, nil, results)
            end
            return succeed(action, summary, results)
        end
    
        return fail(action, "UNHANDLED_ACTION", "Unhandled action: " .. action)
    end
    
    function DataModelOps.execute(op: { [string]: any }): OpResult
        local startClock = os.clock()
        local action = tostring(op.action or "operation")
        local isReadOnly = (
            action == "read_script_source"
            or action == "inspect_instance"
            or action == "list_children"
            or action == "get_properties"
            or action == "get_attributes"
        )
        local recording = if isReadOnly then nil else ChangeHistoryService:TryBeginRecording("NOVA: " .. action)
    
        local callOk, outcome = pcall(function(): OpResult
            return runOperationInner(op)
        end)
    
        if recording then
            ChangeHistoryService:FinishRecording(
                recording,
                if callOk and outcome.ok then Enum.FinishRecordingOperation.Commit else Enum.FinishRecordingOperation.Cancel
            )
        end
    
        local elapsed = math.floor((os.clock() - startClock) * 1000)
        if not callOk then
            local errRes = fail(action, "RUNTIME_EXCEPTION", tostring(outcome))
            errRes.durationMs = elapsed
            return errRes
        end
        outcome.durationMs = elapsed
        return outcome
    end
    
    -- [bundled DataModelOps]
    return DataModelOps
end)()

-- =========================================================================
-- [4/4] Entry: NovaConnect DockWidget UI
-- =========================================================================
--!strict
--[[
    NOVA CONNECT v2.5.0 — Official Roblox Studio DockWidget Plugin
    Modern Purple Obsidian UI • Powered by Nova Inc.
    Features:
      • Secure 6-char one-time Pairing Code exchange & manual Bearer token auth
      • Automated task execution queue with ChangeHistoryService Ctrl+Z undo
      • Two-way hash-checked Script Syncing dashboard & auto-sync watcher
      • Robust error reporting with structured error codes & property diagnostics
      • ChatGPT/Claude-inspired Chat with inline 👍/👎 Auto-Train feedback
]]

local HttpService = game:GetService("HttpService")
local Selection = game:GetService("Selection")
local TweenService = game:GetService("TweenService")




local THEME = Config.THEME

-- =========================================================================
-- Plugin State
-- =========================================================================
type ChatEntry = {
    role: string,
    text: string,
    promptRef: string?,
    rated: number?,
    timestamp: string,
}

type LogEntry = {
    level: string,
    action: string,
    errorCode: string?,
    durationMs: number?,
    detail: string,
    timestamp: string,
}

local sessionId = HttpService:GenerateGUID(false)
local authClient = AuthClient.new(plugin, sessionId)

local isConnected = false
local isConnecting = false
local connectionEpoch = 0
local autoReconnect = plugin:GetSetting(Config.SETTING_KEYS.AUTO_RECONNECT)
if typeof(autoReconnect) ~= "boolean" then autoReconnect = true end
local autoScriptSync = plugin:GetSetting(Config.SETTING_KEYS.AUTO_SCRIPT_SYNC)
if typeof(autoScriptSync) ~= "boolean" then autoScriptSync = true end
local autoExecTasks = plugin:GetSetting(Config.SETTING_KEYS.AUTO_EXEC_TASKS)
if typeof(autoExecTasks) ~= "boolean" then autoExecTasks = true end

local activeTab = "chat"
local activeLogFilter = "ALL"
local settingsExpanded = false
local pendingQueueCount = 0
local selectedAction = "create_or_update_script"
local confirmDeleteArmed = false
local isSendingChat = false
local isSyncingScripts = false
local lastSyncedHashes: { [string]: string } = {}
local lastScannedScripts: { DataModelOps.ScriptSyncEntry } = {}
local chatHistory: { ChatEntry } = {}
local logHistory: { LogEntry } = {}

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
    "Open NOVA CONNECT v" .. Config.PLUGIN_VERSION .. " — " .. Config.BRAND_SUBTITLE,
    "rbxassetid://6031280882"
)

local widgetInfo = DockWidgetPluginGuiInfo.new(
    Enum.InitialDockState.Right,
    true, false, 410, 680, 330, 480
)
local widget = plugin:CreateDockWidgetPluginGui("NovaConnectWidgetV25", widgetInfo)
widget.Title = "NOVA CONNECT • v" .. Config.PLUGIN_VERSION

local root = Instance.new("Frame")
root.Name = "NovaConnectRoot"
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
-- 1. Command Header + Pairing Status + One-Click Connect
-- =========================================================================
local headerCard = Instance.new("Frame")
headerCard.Name = "CommandHeader"
headerCard.LayoutOrder = 1
headerCard.Size = UDim2.new(1, 0, 0, 0)
headerCard.AutomaticSize = Enum.AutomaticSize.Y
headerCard.BackgroundColor3 = THEME.Surface
headerCard.BorderSizePixel = 0
headerCard.Parent = root
round(headerCard, 10)
stroke(headerCard, THEME.Stroke, 1, 0.2)
pad(headerCard, 10, 10, 12, 12)

local headerAccent = Instance.new("Frame")
headerAccent.LayoutOrder = 0
headerAccent.Size = UDim2.new(1, 0, 0, 3)
headerAccent.BackgroundColor3 = THEME.PurplePrimary
headerAccent.BorderSizePixel = 0
headerAccent.Parent = headerCard
round(headerAccent, 2)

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
logoBadge.BackgroundColor3 = THEME.PurplePrimary
logoBadge.TextColor3 = THEME.TextPrimary
logoBadge.Font = Enum.Font.GothamBold
logoBadge.TextSize = 15
logoBadge.Text = "N"
logoBadge.Parent = brandRow
round(logoBadge, 8)
stroke(logoBadge, THEME.PurpleBright, 1, 0.35)

local titleCol = Instance.new("Frame")
titleCol.Position = UDim2.fromOffset(42, 0)
titleCol.Size = UDim2.new(1, -102, 1, 0)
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
subLabel.TextColor3 = THEME.PurpleBright
subLabel.Font = Enum.Font.Gotham
subLabel.TextSize = 10
subLabel.Text = Config.BRAND_SUBTITLE .. " • " .. game.Name
subLabel.TextTruncate = Enum.TextTruncate.AtEnd
subLabel.Parent = titleCol

local settingsToggleBtn = Instance.new("TextButton")
settingsToggleBtn.AnchorPoint = Vector2.new(1, 0.5)
settingsToggleBtn.Position = UDim2.new(1, 0, 0.5, 0)
settingsToggleBtn.Size = UDim2.fromOffset(52, 28)
settingsToggleBtn.BackgroundColor3 = THEME.SurfaceAlt
settingsToggleBtn.TextColor3 = THEME.PurpleBright
settingsToggleBtn.Font = Enum.Font.GothamBold
settingsToggleBtn.TextSize = 10
settingsToggleBtn.Text = "PAIR"
settingsToggleBtn.AutoButtonColor = false
settingsToggleBtn.Parent = brandRow
round(settingsToggleBtn, 6)
stroke(settingsToggleBtn, THEME.Stroke, 1)
bindHover(settingsToggleBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- Live Status & Telemetry Strip
local statusRow = Instance.new("Frame")
statusRow.LayoutOrder = 2
statusRow.Size = UDim2.new(1, 0, 0, 26)
statusRow.BackgroundColor3 = THEME.BgBase
statusRow.BorderSizePixel = 0
statusRow.Parent = headerCard
round(statusRow, 6)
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
statusLabel.Position = UDim2.fromOffset(23, 0)
statusLabel.Size = UDim2.new(1, -124, 1, 0)
statusLabel.BackgroundTransparency = 1
statusLabel.TextXAlignment = Enum.TextXAlignment.Left
statusLabel.TextColor3 = THEME.TextPrimary
statusLabel.Font = Enum.Font.GothamMedium
statusLabel.TextSize = 10
statusLabel.Text = if authClient:isPaired() then "Ready • Paired" else "Pair required"
statusLabel.TextTruncate = Enum.TextTruncate.AtEnd
statusLabel.Parent = statusRow

local telemetryBadge = Instance.new("TextLabel")
telemetryBadge.AnchorPoint = Vector2.new(1, 0.5)
telemetryBadge.Position = UDim2.new(1, -6, 0.5, 0)
telemetryBadge.Size = UDim2.fromOffset(92, 18)
telemetryBadge.BackgroundColor3 = THEME.PurpleDeep
telemetryBadge.TextColor3 = THEME.PurpleBright
telemetryBadge.Font = Enum.Font.Code
telemetryBadge.TextSize = 9
telemetryBadge.Text = "Q:0 | --ms"
telemetryBadge.Parent = statusRow
round(telemetryBadge, 5)

-- One-Click Connect CTA Row
local connectRow = Instance.new("Frame")
connectRow.LayoutOrder = 3
connectRow.Size = UDim2.new(1, 0, 0, 32)
connectRow.BackgroundTransparency = 1
connectRow.Parent = headerCard

local connectBtn = Instance.new("TextButton")
connectBtn.Size = UDim2.new(1, -76, 1, 0)
connectBtn.BackgroundColor3 = THEME.PurplePrimary
connectBtn.TextColor3 = THEME.TextPrimary
connectBtn.Font = Enum.Font.GothamBold
connectBtn.TextSize = 11
connectBtn.Text = "One-Click Connect"
connectBtn.AutoButtonColor = false
connectBtn.Parent = connectRow
round(connectBtn, 8)
stroke(connectBtn, THEME.PurpleBright, 1, 0.45)

local syncQuickBtn = Instance.new("TextButton")
syncQuickBtn.AnchorPoint = Vector2.new(1, 0)
syncQuickBtn.Position = UDim2.new(1, 0, 0, 0)
syncQuickBtn.Size = UDim2.fromOffset(68, 32)
syncQuickBtn.BackgroundColor3 = THEME.SurfaceAlt
syncQuickBtn.TextColor3 = THEME.PurpleBright
syncQuickBtn.Font = Enum.Font.GothamBold
syncQuickBtn.TextSize = 10
syncQuickBtn.Text = "SYNC"
syncQuickBtn.AutoButtonColor = false
syncQuickBtn.Parent = connectRow
round(syncQuickBtn, 8)
stroke(syncQuickBtn, THEME.Stroke, 1)
bindHover(syncQuickBtn, THEME.SurfaceAlt, THEME.SurfaceHover)

-- Collapsible Secure Pairing & Auth Panel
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
pad(settingsPanel, 9, 9, 9, 9)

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
    l.Font = Enum.Font.GothamBold
    l.TextSize = 9
    l.Text = text
    l.Parent = settingsPanel
    return l
end

makeSettingsLabel(1, "SECURE PAIRING CODE (ONE-TIME)", THEME.PurpleBright)

local pairRow = Instance.new("Frame")
pairRow.LayoutOrder = 2
pairRow.Size = UDim2.new(1, 0, 0, 26)
pairRow.BackgroundTransparency = 1
pairRow.Parent = settingsPanel

local pairCodeInput = Instance.new("TextBox")
pairCodeInput.Size = UDim2.new(1, -80, 1, 0)
pairCodeInput.BackgroundColor3 = THEME.Surface
pairCodeInput.TextColor3 = THEME.TextPrimary
pairCodeInput.PlaceholderColor3 = THEME.TextMuted
pairCodeInput.PlaceholderText = "6-char code (e.g. A7K9Q2)"
pairCodeInput.Font = Enum.Font.Code
pairCodeInput.TextSize = 10
pairCodeInput.ClearTextOnFocus = false
pairCodeInput.TextXAlignment = Enum.TextXAlignment.Left
pairCodeInput.Text = ""
pairCodeInput.Parent = pairRow
round(pairCodeInput, 5)
stroke(pairCodeInput, THEME.StrokeSubtle, 1)
pad(pairCodeInput, 0, 0, 7, 7)

local pairNowBtn = Instance.new("TextButton")
pairNowBtn.AnchorPoint = Vector2.new(1, 0)
pairNowBtn.Position = UDim2.new(1, 0, 0, 0)
pairNowBtn.Size = UDim2.fromOffset(74, 26)
pairNowBtn.BackgroundColor3 = THEME.PurplePrimary
pairNowBtn.TextColor3 = THEME.TextPrimary
pairNowBtn.Font = Enum.Font.GothamBold
pairNowBtn.TextSize = 9
pairNowBtn.Text = "PAIR NOW"
pairNowBtn.AutoButtonColor = false
pairNowBtn.Parent = pairRow
round(pairNowBtn, 5)

makeSettingsLabel(3, "BACKEND URL (HTTPS ONLY)", THEME.TextSecondary)

local backendUrlInput = Instance.new("TextBox")
backendUrlInput.LayoutOrder = 4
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
round(backendUrlInput, 5)
stroke(backendUrlInput, THEME.StrokeSubtle, 1)
pad(backendUrlInput, 0, 0, 7, 7)

local tokenStateLabel = makeSettingsLabel(5, "TOKEN: " .. AuthClient.maskToken(authClient:getToken()), THEME.TextSecondary)

local tokenInput = Instance.new("TextBox")
tokenInput.LayoutOrder = 6
tokenInput.Size = UDim2.new(1, 0, 0, 26)
tokenInput.BackgroundColor3 = THEME.Surface
tokenInput.TextColor3 = THEME.TextPrimary
tokenInput.PlaceholderColor3 = THEME.TextMuted
tokenInput.PlaceholderText = "Or paste NOVA_SESSION_TOKEN directly"
tokenInput.Font = Enum.Font.Code
tokenInput.TextSize = 10
tokenInput.ClearTextOnFocus = false
tokenInput.TextXAlignment = Enum.TextXAlignment.Left
tokenInput.Text = ""
tokenInput.Parent = settingsPanel
round(tokenInput, 5)
stroke(tokenInput, THEME.StrokeSubtle, 1)
pad(tokenInput, 0, 0, 7, 7)

local settingsBtnRow = Instance.new("Frame")
settingsBtnRow.LayoutOrder = 7
settingsBtnRow.Size = UDim2.new(1, 0, 0, 26)
settingsBtnRow.BackgroundTransparency = 1
settingsBtnRow.Parent = settingsPanel

local saveAuthBtn = Instance.new("TextButton")
saveAuthBtn.Size = UDim2.new(0.46, -2, 1, 0)
saveAuthBtn.BackgroundColor3 = THEME.PurpleDeep
saveAuthBtn.TextColor3 = THEME.PurpleBright
saveAuthBtn.Font = Enum.Font.GothamBold
saveAuthBtn.TextSize = 9
saveAuthBtn.Text = "SAVE & VERIFY"
saveAuthBtn.AutoButtonColor = false
saveAuthBtn.Parent = settingsBtnRow
round(saveAuthBtn, 5)
stroke(saveAuthBtn, THEME.PurpleBright, 1, 0.5)

local clearTokenBtn = Instance.new("TextButton")
clearTokenBtn.Position = UDim2.new(0.46, 2, 0, 0)
clearTokenBtn.Size = UDim2.new(0.24, -2, 1, 0)
clearTokenBtn.BackgroundColor3 = THEME.SurfaceAlt
clearTokenBtn.TextColor3 = THEME.Coral
clearTokenBtn.Font = Enum.Font.GothamBold
clearTokenBtn.TextSize = 9
clearTokenBtn.Text = "CLEAR"
clearTokenBtn.AutoButtonColor = false
clearTokenBtn.Parent = settingsBtnRow
round(clearTokenBtn, 5)
stroke(clearTokenBtn, THEME.StrokeSubtle, 1)

local autoReconnectBtn = Instance.new("TextButton")
autoReconnectBtn.AnchorPoint = Vector2.new(1, 0)
autoReconnectBtn.Position = UDim2.new(1, 0, 0, 0)
autoReconnectBtn.Size = UDim2.new(0.30, -2, 1, 0)
autoReconnectBtn.BackgroundColor3 = THEME.SurfaceAlt
autoReconnectBtn.TextColor3 = if autoReconnect then THEME.Mint else THEME.TextSecondary
autoReconnectBtn.Font = Enum.Font.GothamBold
autoReconnectBtn.TextSize = 9
autoReconnectBtn.Text = if autoReconnect then "AUTO: ON" else "AUTO: OFF"
autoReconnectBtn.AutoButtonColor = false
autoReconnectBtn.Parent = settingsBtnRow
round(autoReconnectBtn, 5)
stroke(autoReconnectBtn, THEME.StrokeSubtle, 1)

local automationRow = Instance.new("Frame")
automationRow.LayoutOrder = 8
automationRow.Size = UDim2.new(1, 0, 0, 24)
automationRow.BackgroundTransparency = 1
automationRow.Parent = settingsPanel

local autoExecBtn = Instance.new("TextButton")
autoExecBtn.Size = UDim2.new(0.5, -2, 1, 0)
autoExecBtn.BackgroundColor3 = THEME.Surface
autoExecBtn.TextColor3 = if autoExecTasks then THEME.Mint else THEME.TextSecondary
autoExecBtn.Font = Enum.Font.Code
autoExecBtn.TextSize = 9
autoExecBtn.Text = if autoExecTasks then "TASKS: AUTO" else "TASKS: PAUSE"
autoExecBtn.AutoButtonColor = false
autoExecBtn.Parent = automationRow
round(autoExecBtn, 5)
stroke(autoExecBtn, THEME.StrokeSubtle, 1)

local autoSyncBtn = Instance.new("TextButton")
autoSyncBtn.AnchorPoint = Vector2.new(1, 0)
autoSyncBtn.Position = UDim2.new(1, 0, 0, 0)
autoSyncBtn.Size = UDim2.new(0.5, -2, 1, 0)
autoSyncBtn.BackgroundColor3 = THEME.Surface
autoSyncBtn.TextColor3 = if autoScriptSync then THEME.Mint else THEME.TextSecondary
autoSyncBtn.Font = Enum.Font.Code
autoSyncBtn.TextSize = 9
autoSyncBtn.Text = if autoScriptSync then "SCRIPTS: AUTO" else "SCRIPTS: MANUAL"
autoSyncBtn.AutoButtonColor = false
autoSyncBtn.Parent = automationRow
round(autoSyncBtn, 5)
stroke(autoSyncBtn, THEME.StrokeSubtle, 1)

-- =========================================================================
-- 2. Modern 4-Tab Bar (CHAT | SYNC | TOOLS | AUDIT)
-- =========================================================================
local navBar = Instance.new("Frame")
navBar.Name = "NavBar"
navBar.LayoutOrder = 2
navBar.Size = UDim2.new(1, 0, 0, 30)
navBar.BackgroundColor3 = THEME.Surface
navBar.BorderSizePixel = 0
navBar.Parent = root
round(navBar, 8)
stroke(navBar, THEME.StrokeSubtle, 1)
pad(navBar, 3, 3, 3, 3)

local navLayout = Instance.new("UIListLayout")
navLayout.FillDirection = Enum.FillDirection.Horizontal
navLayout.Padding = UDim.new(0, 3)
navLayout.Parent = navBar

local tabButtons: { [string]: TextButton } = {}
local function makeTabButton(id: string, text: string): TextButton
    local btn = Instance.new("TextButton")
    btn.Name = "Tab_" .. id
    btn.Size = UDim2.new(0.25, -2, 1, 0)
    btn.BackgroundColor3 = THEME.Surface
    btn.TextColor3 = THEME.TextSecondary
    btn.Font = Enum.Font.GothamBold
    btn.TextSize = 9
    btn.Text = text
    btn.AutoButtonColor = false
    btn.Parent = navBar
    round(btn, 6)
    tabButtons[id] = btn
    return btn
end

local chatTabBtn = makeTabButton("chat", "CHAT")
local syncTabBtn = makeTabButton("sync", "SYNC")
local toolsTabBtn = makeTabButton("tools", "TOOLS")
local historyTabBtn = makeTabButton("history", "AUDIT")

local contentFrame = Instance.new("Frame")
contentFrame.Name = "ContentContainer"
contentFrame.LayoutOrder = 3
contentFrame.Size = UDim2.new(1, 0, 1, -180)
contentFrame.BackgroundColor3 = THEME.Surface
contentFrame.BorderSizePixel = 0
contentFrame.ClipsDescendants = true
contentFrame.Parent = root
round(contentFrame, 10)
stroke(contentFrame, THEME.StrokeSubtle, 1)

local function updateContentHeight()
    local headerHeight = headerCard.AbsoluteSize.Y
    local offset = headerHeight + 30 + 18
    contentFrame.Size = UDim2.new(1, 0, 1, -math.max(offset, 130))
end
headerCard:GetPropertyChangedSignal("AbsoluteSize"):Connect(updateContentHeight)

-- =========================================================================
-- 3. Panel A — Chat Stream (with Inline 👍/👎 Auto-Train Feedback)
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
chatHeaderTitle.TextColor3 = THEME.PurpleBright
chatHeaderTitle.Font = Enum.Font.GothamBold
chatHeaderTitle.TextSize = 10
chatHeaderTitle.Text = "NOVA AI • " .. Config.BRAND_SUBTITLE
chatHeaderTitle.Parent = chatHeader

local clearChatBtn = Instance.new("TextButton")
clearChatBtn.AnchorPoint = Vector2.new(1, 0)
clearChatBtn.Position = UDim2.new(1, 0, 0, 0)
clearChatBtn.Size = UDim2.fromOffset(50, 20)
clearChatBtn.BackgroundColor3 = THEME.SurfaceAlt
clearChatBtn.TextColor3 = THEME.TextSecondary
clearChatBtn.Font = Enum.Font.GothamBold
clearChatBtn.TextSize = 9
clearChatBtn.Text = "Clear"
clearChatBtn.AutoButtonColor = false
clearChatBtn.Parent = chatHeader
round(clearChatBtn, 5)

local chatScroll = Instance.new("ScrollingFrame")
chatScroll.Position = UDim2.fromOffset(0, 26)
chatScroll.Size = UDim2.new(1, 0, 1, -106)
chatScroll.BackgroundColor3 = THEME.BgBase
chatScroll.BorderSizePixel = 0
chatScroll.ScrollBarThickness = 4
chatScroll.ScrollBarImageColor3 = THEME.PurplePrimary
chatScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
chatScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
chatScroll.Parent = chatPanel
round(chatScroll, 8)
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
promptInput.Size = UDim2.new(1, -66, 1, 0)
promptInput.BackgroundColor3 = THEME.BgBase
promptInput.TextColor3 = THEME.TextPrimary
promptInput.PlaceholderColor3 = THEME.TextMuted
promptInput.PlaceholderText = "Ask NOVA anything about your place..."
promptInput.Font = Enum.Font.Gotham
promptInput.TextSize = 10
promptInput.TextWrapped = true
promptInput.ClearTextOnFocus = false
promptInput.TextXAlignment = Enum.TextXAlignment.Left
promptInput.Text = ""
promptInput.Parent = composerRow
round(promptInput, 8)
stroke(promptInput, THEME.Stroke, 1)
pad(promptInput, 4, 4, 9, 9)

local sendChatBtn = Instance.new("TextButton")
sendChatBtn.AnchorPoint = Vector2.new(1, 0)
sendChatBtn.Position = UDim2.new(1, 0, 0, 0)
sendChatBtn.Size = UDim2.fromOffset(58, 38)
sendChatBtn.BackgroundColor3 = THEME.PurplePrimary
sendChatBtn.TextColor3 = THEME.TextPrimary
sendChatBtn.Font = Enum.Font.GothamBold
sendChatBtn.TextSize = 10
sendChatBtn.Text = "Send"
sendChatBtn.AutoButtonColor = false
sendChatBtn.Parent = composerRow
round(sendChatBtn, 8)

-- =========================================================================
-- 4. Panel B — Script Sync Dashboard
-- =========================================================================
local syncPanel = Instance.new("Frame")
syncPanel.Visible = false
syncPanel.Size = UDim2.fromScale(1, 1)
syncPanel.BackgroundTransparency = 1
syncPanel.Parent = contentFrame
pad(syncPanel, 8, 8, 8, 8)

local syncHeader = Instance.new("Frame")
syncHeader.Size = UDim2.new(1, 0, 0, 28)
syncHeader.BackgroundTransparency = 1
syncHeader.Parent = syncPanel

local syncStatsLabel = Instance.new("TextLabel")
syncStatsLabel.Size = UDim2.new(1, -138, 1, 0)
syncStatsLabel.BackgroundTransparency = 1
syncStatsLabel.TextXAlignment = Enum.TextXAlignment.Left
syncStatsLabel.TextColor3 = THEME.PurpleBright
syncStatsLabel.Font = Enum.Font.GothamBold
syncStatsLabel.TextSize = 10
syncStatsLabel.Text = "Scripts: 0 found"
syncStatsLabel.Parent = syncHeader

local scanScriptsBtn = Instance.new("TextButton")
scanScriptsBtn.AnchorPoint = Vector2.new(1, 0)
scanScriptsBtn.Position = UDim2.new(1, -72, 0, 0)
scanScriptsBtn.Size = UDim2.fromOffset(60, 26)
scanScriptsBtn.BackgroundColor3 = THEME.SurfaceAlt
scanScriptsBtn.TextColor3 = THEME.TextPrimary
scanScriptsBtn.Font = Enum.Font.GothamBold
scanScriptsBtn.TextSize = 9
scanScriptsBtn.Text = "SCAN"
scanScriptsBtn.AutoButtonColor = false
scanScriptsBtn.Parent = syncHeader
round(scanScriptsBtn, 6)
stroke(scanScriptsBtn, THEME.Stroke, 1)

local pushScriptsBtn = Instance.new("TextButton")
pushScriptsBtn.AnchorPoint = Vector2.new(1, 0)
pushScriptsBtn.Position = UDim2.new(1, 0, 0, 0)
pushScriptsBtn.Size = UDim2.fromOffset(68, 26)
pushScriptsBtn.BackgroundColor3 = THEME.PurplePrimary
pushScriptsBtn.TextColor3 = THEME.TextPrimary
pushScriptsBtn.Font = Enum.Font.GothamBold
pushScriptsBtn.TextSize = 9
pushScriptsBtn.Text = "SYNC ALL"
pushScriptsBtn.AutoButtonColor = false
pushScriptsBtn.Parent = syncHeader
round(pushScriptsBtn, 6)

local syncScroll = Instance.new("ScrollingFrame")
syncScroll.Position = UDim2.fromOffset(0, 34)
syncScroll.Size = UDim2.new(1, 0, 1, -34)
syncScroll.BackgroundColor3 = THEME.BgBase
syncScroll.BorderSizePixel = 0
syncScroll.ScrollBarThickness = 4
syncScroll.ScrollBarImageColor3 = THEME.PurplePrimary
syncScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
syncScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
syncScroll.Parent = syncPanel
round(syncScroll, 8)
stroke(syncScroll, THEME.StrokeSubtle, 1)
pad(syncScroll, 8, 8, 8, 8)

local syncListLayout = Instance.new("UIListLayout")
syncListLayout.Padding = UDim.new(0, 5)
syncListLayout.SortOrder = Enum.SortOrder.LayoutOrder
syncListLayout.Parent = syncScroll

-- =========================================================================
-- 5. Panel C — Direct Tools, Error Diagnostics Banner & Op Form
-- =========================================================================
local toolsPanel = Instance.new("ScrollingFrame")
toolsPanel.Visible = false
toolsPanel.Size = UDim2.fromScale(1, 1)
toolsPanel.BackgroundTransparency = 1
toolsPanel.BorderSizePixel = 0
toolsPanel.ScrollBarThickness = 4
toolsPanel.ScrollBarImageColor3 = THEME.PurplePrimary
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
toolsHeader.TextColor3 = THEME.PurpleBright
toolsHeader.Font = Enum.Font.GothamBold
toolsHeader.TextSize = 10
toolsHeader.Text = "Quick Actions"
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

local diagBanner = Instance.new("Frame")
diagBanner.LayoutOrder = 3
diagBanner.Visible = false
diagBanner.Size = UDim2.new(1, 0, 0, 0)
diagBanner.AutomaticSize = Enum.AutomaticSize.Y
diagBanner.BackgroundColor3 = Color3.fromRGB(48, 18, 28)
diagBanner.BorderSizePixel = 0
diagBanner.Parent = toolsPanel
round(diagBanner, 6)
stroke(diagBanner, THEME.Coral, 1, 0.35)
pad(diagBanner, 6, 6, 8, 8)

local diagText = Instance.new("TextLabel")
diagText.Size = UDim2.new(1, 0, 0, 0)
diagText.AutomaticSize = Enum.AutomaticSize.Y
diagText.BackgroundTransparency = 1
diagText.TextXAlignment = Enum.TextXAlignment.Left
diagText.TextColor3 = THEME.Coral
diagText.Font = Enum.Font.Code
diagText.TextSize = 9
diagText.TextWrapped = true
diagText.Text = ""
diagText.Parent = diagBanner

local dispatchForm = Instance.new("Frame")
dispatchForm.LayoutOrder = 4
dispatchForm.Size = UDim2.new(1, 0, 0, 0)
dispatchForm.AutomaticSize = Enum.AutomaticSize.Y
dispatchForm.BackgroundColor3 = THEME.BgBase
dispatchForm.BorderSizePixel = 0
dispatchForm.Parent = toolsPanel
round(dispatchForm, 8)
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
formTitle.TextColor3 = THEME.PurpleBright
formTitle.Font = Enum.Font.GothamBold
formTitle.TextSize = 10
formTitle.Text = "Script, Instance & Property Operation"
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
    round(box, 6)
    stroke(box, THEME.StrokeSubtle, 1)
    pad(box, if multiline then 6 else 0, if multiline then 6 else 0, 7, 7)
    return box
end

local targetPathInput = makeInput(3, "Target Path (e.g. ServerScriptService)", "ServerScriptService", 26, false)
local nameInput = makeInput(4, "Name / NewName / Key / Tag", "NovaController", 26, false)
local classNameInput = makeInput(5, "ClassName (Script, Part, ScreenGui, ...)", "Script", 26, false)
local payloadInput = makeInput(6, "Luau source or JSON {properties/patch/operations}", "--!strict\nprint(\"NOVA CONNECT v2.5.0 ready\")", 78, true)

local dispatchBtnRow = Instance.new("Frame")
dispatchBtnRow.LayoutOrder = 7
dispatchBtnRow.Size = UDim2.new(1, 0, 0, 30)
dispatchBtnRow.BackgroundTransparency = 1
dispatchBtnRow.Parent = dispatchForm

local runLocalBtn = Instance.new("TextButton")
runLocalBtn.Size = UDim2.new(0.5, -3, 1, 0)
runLocalBtn.BackgroundColor3 = THEME.PurplePrimary
runLocalBtn.TextColor3 = THEME.TextPrimary
runLocalBtn.Font = Enum.Font.GothamBold
runLocalBtn.TextSize = 10
runLocalBtn.Text = "EXEC LOCAL"
runLocalBtn.AutoButtonColor = false
runLocalBtn.Parent = dispatchBtnRow
round(runLocalBtn, 6)

local pushBackendBtn = Instance.new("TextButton")
pushBackendBtn.AnchorPoint = Vector2.new(1, 0)
pushBackendBtn.Position = UDim2.new(1, 0, 0, 0)
pushBackendBtn.Size = UDim2.new(0.5, -3, 1, 0)
pushBackendBtn.BackgroundColor3 = THEME.SurfaceAlt
pushBackendBtn.TextColor3 = THEME.PurpleBright
pushBackendBtn.Font = Enum.Font.GothamBold
pushBackendBtn.TextSize = 10
pushBackendBtn.Text = "QUEUE REMOTE"
pushBackendBtn.AutoButtonColor = false
pushBackendBtn.Parent = dispatchBtnRow
round(pushBackendBtn, 6)
stroke(pushBackendBtn, THEME.Stroke, 1)

-- =========================================================================
-- 6. Panel D — Filterable Audit & Error Diagnostics Log
-- =========================================================================
local historyPanel = Instance.new("Frame")
historyPanel.Visible = false
historyPanel.Size = UDim2.fromScale(1, 1)
historyPanel.BackgroundTransparency = 1
historyPanel.Parent = contentFrame
pad(historyPanel, 8, 8, 8, 8)

local historyHeader = Instance.new("Frame")
historyHeader.Size = UDim2.new(1, 0, 0, 24)
historyHeader.BackgroundTransparency = 1
historyHeader.Parent = historyPanel

local filterBar = Instance.new("Frame")
filterBar.Size = UDim2.new(1, -56, 1, 0)
filterBar.BackgroundTransparency = 1
filterBar.Parent = historyHeader

local filterLayout = Instance.new("UIListLayout")
filterLayout.FillDirection = Enum.FillDirection.Horizontal
filterLayout.Padding = UDim.new(0, 4)
filterLayout.Parent = filterBar

local filterButtons: { [string]: TextButton } = {}
local clearLogBtn = Instance.new("TextButton")
clearLogBtn.AnchorPoint = Vector2.new(1, 0)
clearLogBtn.Position = UDim2.new(1, 0, 0, 0)
clearLogBtn.Size = UDim2.fromOffset(50, 22)
clearLogBtn.BackgroundColor3 = THEME.SurfaceAlt
clearLogBtn.TextColor3 = THEME.TextSecondary
clearLogBtn.Font = Enum.Font.GothamBold
clearLogBtn.TextSize = 9
clearLogBtn.Text = "Clear"
clearLogBtn.AutoButtonColor = false
clearLogBtn.Parent = historyHeader
round(clearLogBtn, 5)

local historyScroll = Instance.new("ScrollingFrame")
historyScroll.Position = UDim2.fromOffset(0, 30)
historyScroll.Size = UDim2.new(1, 0, 1, -30)
historyScroll.BackgroundColor3 = THEME.BgBase
historyScroll.BorderSizePixel = 0
historyScroll.ScrollBarThickness = 4
historyScroll.ScrollBarImageColor3 = THEME.PurplePrimary
historyScroll.AutomaticCanvasSize = Enum.AutomaticSize.Y
historyScroll.CanvasSize = UDim2.new(0, 0, 0, 0)
historyScroll.Parent = historyPanel
round(historyScroll, 8)
stroke(historyScroll, THEME.StrokeSubtle, 1)
pad(historyScroll, 8, 8, 8, 8)

local historyListLayout = Instance.new("UIListLayout")
historyListLayout.Padding = UDim.new(0, 5)
historyListLayout.SortOrder = Enum.SortOrder.LayoutOrder
historyListLayout.Parent = historyScroll

-- =========================================================================
-- Status, Audit, Script Sync & Chat Rendering
-- =========================================================================
local function refreshStatusUI(stateText: string, dotColor: Color3)
    statusLabel.Text = stateText
    statusDot.BackgroundColor3 = dotColor
    headerAccent.BackgroundColor3 = dotColor
    local latency = authClient:getLastLatencyMs()
    local msText = if latency then tostring(latency) .. "ms" else "--ms"
    telemetryBadge.Text = "Q:" .. tostring(pendingQueueCount) .. " | " .. msText
end

local function showDiagnostic(ok: boolean, code: string?, detail: string)
    if ok and not code then
        diagBanner.Visible = false
        return
    end
    diagBanner.Visible = true
    diagBanner.BackgroundColor3 = if ok then Color3.fromRGB(16, 40, 32) else Color3.fromRGB(48, 18, 28)
    local color = if ok then THEME.Mint else THEME.Coral
    diagText.TextColor3 = color
    diagText.Text = (if code then ("[" .. code .. "] ") else "") .. detail
end

local function renderLogs()
    for _, child in ipairs(historyScroll:GetChildren()) do
        if child:IsA("Frame") then child:Destroy() end
    end
    local idx = 0
    for _, entry in ipairs(logHistory) do
        if activeLogFilter == "ALL" or entry.level == activeLogFilter then
            idx += 1
            local accent = if entry.level == "OK" then THEME.Mint
                elseif entry.level == "ERR" then THEME.Coral
                elseif entry.level == "AUTH" or entry.level == "SYNC" then THEME.PurpleBright
                else THEME.TextSecondary
            local card = Instance.new("Frame")
            card.LayoutOrder = idx
            card.Size = UDim2.new(1, 0, 0, 0)
            card.AutomaticSize = Enum.AutomaticSize.Y
            card.BackgroundColor3 = THEME.Surface
            card.BorderSizePixel = 0
            card.Parent = historyScroll
            round(card, 6)
            stroke(card, THEME.StrokeSubtle, 1)
            pad(card, 6, 6, 9, 8)

            local bar = Instance.new("Frame")
            bar.Position = UDim2.fromOffset(-9, -6)
            bar.Size = UDim2.new(0, 3, 1, 12)
            bar.BackgroundColor3 = accent
            bar.BorderSizePixel = 0
            bar.Parent = card

            local headerStr = entry.timestamp .. " • " .. entry.level .. " • " .. entry.action
            if entry.errorCode and entry.errorCode ~= "" then
                headerStr ..= " [" .. entry.errorCode .. "]"
            end
            if entry.durationMs and entry.durationMs > 0 then
                headerStr ..= " (" .. tostring(entry.durationMs) .. "ms)"
            end

            local top = Instance.new("TextLabel")
            top.Size = UDim2.new(1, 0, 0, 13)
            top.BackgroundTransparency = 1
            top.TextXAlignment = Enum.TextXAlignment.Left
            top.TextColor3 = accent
            top.Font = Enum.Font.Code
            top.TextSize = 9
            top.Text = headerStr
            top.TextTruncate = Enum.TextTruncate.AtEnd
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
end

local function appendLog(level: string, action: string, detail: string, errorCode: string?, durationMs: number?)
    table.insert(logHistory, 1, {
        level = level,
        action = action,
        errorCode = errorCode,
        durationMs = durationMs,
        detail = detail,
        timestamp = os.date("%H:%M:%S"),
    })
    if #logHistory > Config.MAX_LOG_HISTORY then
        table.remove(logHistory)
    end
    renderLogs()
end

for _, filterKey in ipairs({ "ALL", "ERR", "SYNC", "AUTH" }) do
    local fb = Instance.new("TextButton")
    fb.Size = UDim2.fromOffset(48, 22)
    fb.BackgroundColor3 = if filterKey == "ALL" then THEME.PurpleDeep else THEME.SurfaceAlt
    fb.TextColor3 = if filterKey == "ALL" then THEME.PurpleBright else THEME.TextSecondary
    fb.Font = Enum.Font.GothamBold
    fb.TextSize = 9
    fb.Text = filterKey
    fb.AutoButtonColor = false
    fb.Parent = filterBar
    round(fb, 5)
    filterButtons[filterKey] = fb
    fb.MouseButton1Click:Connect(function()
        activeLogFilter = filterKey
        for k, b in pairs(filterButtons) do
            b.BackgroundColor3 = if k == filterKey then THEME.PurpleDeep else THEME.SurfaceAlt
            b.TextColor3 = if k == filterKey then THEME.PurpleBright else THEME.TextSecondary
        end
        renderLogs()
    end)
end

local function saveChatHistory()
    pcall(function()
        plugin:SetSetting(Config.SETTING_KEYS.CHAT_HISTORY, HttpService:JSONEncode(chatHistory))
    end)
end

local function renderChatHistory()
    for _, child in ipairs(chatScroll:GetChildren()) do
        if child:IsA("Frame") then child:Destroy() end
    end
    for idx, entry in ipairs(chatHistory) do
        local isUser = entry.role == "USER"
        local isNova = entry.role == "NOVA"
        local accent = if isUser then THEME.PurpleBright elseif isNova then THEME.Mint else THEME.TextSecondary

        local row = Instance.new("Frame")
        row.LayoutOrder = idx
        row.Size = UDim2.new(1, 0, 0, 0)
        row.AutomaticSize = Enum.AutomaticSize.Y
        row.BackgroundColor3 = if isUser then THEME.PurpleDeep else THEME.Surface
        row.BorderSizePixel = 0
        row.Parent = chatScroll
        round(row, 8)
        stroke(row, THEME.StrokeSubtle, 1)
        pad(row, 7, 7, 10, 8)

        local meta = Instance.new("TextLabel")
        meta.Size = UDim2.new(1, -56, 0, 14)
        meta.BackgroundTransparency = 1
        meta.TextXAlignment = Enum.TextXAlignment.Left
        meta.TextColor3 = accent
        meta.Font = Enum.Font.GothamBold
        meta.TextSize = 9
        meta.Text = entry.role .. " • " .. entry.timestamp
        meta.Parent = row

        -- Inline 👍 / 👎 feedback controls on NOVA replies to continuously train Auto-Train!
        if isNova and entry.promptRef and entry.promptRef ~= "" then
            local upBtn = Instance.new("TextButton")
            upBtn.AnchorPoint = Vector2.new(1, 0)
            upBtn.Position = UDim2.new(1, -24, 0, -1)
            upBtn.Size = UDim2.fromOffset(22, 16)
            upBtn.BackgroundColor3 = if entry.rated == 1 then Color3.fromRGB(20, 62, 46) else THEME.SurfaceAlt
            upBtn.TextColor3 = if entry.rated == 1 then THEME.Mint else THEME.TextSecondary
            upBtn.Font = Enum.Font.GothamBold
            upBtn.TextSize = 9
            upBtn.Text = "+"
            upBtn.AutoButtonColor = false
            upBtn.Parent = row
            round(upBtn, 4)

            local downBtn = Instance.new("TextButton")
            downBtn.AnchorPoint = Vector2.new(1, 0)
            downBtn.Position = UDim2.new(1, 0, 0, -1)
            downBtn.Size = UDim2.fromOffset(22, 16)
            downBtn.BackgroundColor3 = if entry.rated == -1 then Color3.fromRGB(64, 24, 34) else THEME.SurfaceAlt
            downBtn.TextColor3 = if entry.rated == -1 then THEME.Coral else THEME.TextSecondary
            downBtn.Font = Enum.Font.GothamBold
            downBtn.TextSize = 9
            downBtn.Text = "-"
            downBtn.AutoButtonColor = false
            downBtn.Parent = row
            round(downBtn, 4)

            local function sendRating(rating: number)
                entry.rated = rating
                saveChatHistory()
                renderChatHistory()
                task.spawn(function()
                    local fbRes = authClient:sendFeedback(entry.promptRef :: string, entry.text, rating, "STUDIO_BUILDER")
                    appendLog(
                        if fbRes.ok then "OK" else "ERR",
                        "autotrain_feedback",
                        if fbRes.ok then ("Saved Auto-Train rating (" .. tostring(rating) .. ")") else (fbRes.errorMessage or "Feedback failed."),
                        fbRes.errorCode,
                        fbRes.latencyMs
                    )
                end)
            end
            upBtn.MouseButton1Click:Connect(function() sendRating(1) end)
            downBtn.MouseButton1Click:Connect(function() sendRating(-1) end)
        end

        local body = Instance.new("TextLabel")
        body.Position = UDim2.fromOffset(0, 16)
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

local function appendChat(role: string, text: string, promptRef: string?)
    table.insert(chatHistory, {
        role = role,
        text = text,
        promptRef = promptRef,
        rated = nil,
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
        local ok, decoded = pcall(function() return HttpService:JSONDecode(saved) end)
        if ok and typeof(decoded) == "table" then
            chatHistory = decoded :: { ChatEntry }
            renderChatHistory()
            return
        end
    end
    appendChat(
        "NOVA",
        "Welcome to NOVA CONNECT v" .. Config.PLUGIN_VERSION .. " (" .. Config.BRAND_SUBTITLE .. "). Open PAIR to link Studio with a 6-char pairing code or token, then tap One-Click Connect."
    )
end

local function renderScriptList()
    for _, child in ipairs(syncScroll:GetChildren()) do
        if child:IsA("Frame") then child:Destroy() end
    end
    local changedCount = 0
    for idx, entry in ipairs(lastScannedScripts) do
        local prevHash = lastSyncedHashes[entry.path]
        local status = if not prevHash then "NEW" elseif prevHash ~= entry.hash then "CHANGED" else "SYNCED"
        if status ~= "SYNCED" then changedCount += 1 end
        local color = if status == "SYNCED" then THEME.Mint elseif status == "CHANGED" then THEME.Amber else THEME.PurpleBright

        local row = Instance.new("Frame")
        row.LayoutOrder = idx
        row.Size = UDim2.new(1, 0, 0, 36)
        row.BackgroundColor3 = THEME.Surface
        row.BorderSizePixel = 0
        row.Parent = syncScroll
        round(row, 6)
        stroke(row, THEME.StrokeSubtle, 1)
        pad(row, 5, 5, 8, 8)

        local nameLbl = Instance.new("TextLabel")
        nameLbl.Size = UDim2.new(1, -68, 0, 14)
        nameLbl.BackgroundTransparency = 1
        nameLbl.TextXAlignment = Enum.TextXAlignment.Left
        nameLbl.TextColor3 = THEME.TextPrimary
        nameLbl.Font = Enum.Font.GothamBold
        nameLbl.TextSize = 10
        nameLbl.Text = entry.name .. " (" .. entry.className .. ")"
        nameLbl.TextTruncate = Enum.TextTruncate.AtEnd
        nameLbl.Parent = row

        local pathLbl = Instance.new("TextLabel")
        pathLbl.Position = UDim2.fromOffset(0, 14)
        pathLbl.Size = UDim2.new(1, -68, 0, 12)
        pathLbl.BackgroundTransparency = 1
        pathLbl.TextXAlignment = Enum.TextXAlignment.Left
        pathLbl.TextColor3 = THEME.TextMuted
        pathLbl.Font = Enum.Font.Code
        pathLbl.TextSize = 8
        pathLbl.Text = entry.path .. " • " .. tostring(entry.lines) .. "L"
        pathLbl.TextTruncate = Enum.TextTruncate.AtEnd
        pathLbl.Parent = row

        local badge = Instance.new("TextLabel")
        badge.AnchorPoint = Vector2.new(1, 0.5)
        badge.Position = UDim2.new(1, 0, 0.5, 0)
        badge.Size = UDim2.fromOffset(60, 18)
        badge.BackgroundColor3 = THEME.BgDeep
        badge.TextColor3 = color
        badge.Font = Enum.Font.Code
        badge.TextSize = 8
        badge.Text = status
        badge.Parent = row
        round(badge, 4)
    end
    syncStatsLabel.Text = "Scripts: " .. tostring(#lastScannedScripts) .. " (" .. tostring(changedCount) .. " pending)"
end

local function setTab(tabId: string)
    activeTab = tabId
    chatPanel.Visible = (tabId == "chat")
    syncPanel.Visible = (tabId == "sync")
    toolsPanel.Visible = (tabId == "tools")
    historyPanel.Visible = (tabId == "history")
    for id, btn in pairs(tabButtons) do
        local isActive = (id == tabId)
        btn.BackgroundColor3 = if isActive then THEME.PurpleDeep else THEME.Surface
        btn.TextColor3 = if isActive then THEME.PurpleBright else THEME.TextSecondary
    end
end

chatTabBtn.MouseButton1Click:Connect(function() setTab("chat") end)
syncTabBtn.MouseButton1Click:Connect(function() setTab("sync") end)
toolsTabBtn.MouseButton1Click:Connect(function() setTab("tools") end)
historyTabBtn.MouseButton1Click:Connect(function() setTab("history") end)

-- =========================================================================
-- Backend Sync, Script Syncing, Automated Task Loop & Chat
-- =========================================================================
local function scanLocalScripts()
    lastScannedScripts = DataModelOps.collectScriptsForSync(Config.MAX_SYNC_SCRIPTS)
    renderScriptList()
end

local function syncScriptsToBackend(onlyChanged: boolean?)
    if isSyncingScripts then return end
    isSyncingScripts = true
    scanLocalScripts()

    local payloadScripts = {}
    for _, entry in ipairs(lastScannedScripts) do
        if not onlyChanged or lastSyncedHashes[entry.path] ~= entry.hash then
            table.insert(payloadScripts, entry)
        end
    end

    if #payloadScripts == 0 then
        isSyncingScripts = false
        if not onlyChanged then
            appendLog("SYNC", "scripts_sync", "All " .. tostring(#lastScannedScripts) .. " scripts already up to date.")
        end
        return
    end

    local res = authClient:pushScriptSync(game.Name, payloadScripts)
    isSyncingScripts = false
    if res.ok then
        for _, entry in ipairs(payloadScripts) do
            lastSyncedHashes[entry.path] = entry.hash
        end
        renderScriptList()
        appendLog("SYNC", "scripts_sync", "Synced " .. tostring(#payloadScripts) .. " script(s) to NOVA Engine.", nil, res.latencyMs)
    else
        appendLog("ERR", "scripts_sync", res.errorMessage or "Script sync failed.", res.errorCode, res.latencyMs)
    end
end

local function syncExplorerSnapshot()
    local tree = DataModelOps.buildExplorerSnapshot(40)
    local res = authClient:syncSnapshot(game.Name, tree, "Studio Explorer snapshot from v" .. Config.PLUGIN_VERSION)
    appendLog(
        if res.ok then "SYNC" else "ERR",
        "sync_snapshot",
        if res.ok then ("Synced Explorer tree for " .. game.Name) else (res.errorMessage or "Sync failed."),
        res.errorCode,
        res.latencyMs
    )
    if isConnected then
        refreshStatusUI(if res.ok then "Online • Synced" else "Online • Sync Err", if res.ok then THEME.Mint else THEME.Amber)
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
            refreshStatusUI("Auth Error (" .. tostring(res.statusCode) .. ")", THEME.Coral)
            appendLog("ERR", "auth_rejected", res.errorMessage or "Token rejected.", res.errorCode, res.latencyMs)
            return
        end
        if isConnected and autoReconnect then
            refreshStatusUI("Reconnecting...", THEME.Amber)
        elseif isConnected then
            refreshStatusUI("Link Lost", THEME.Coral)
        end
        appendLog("ERR", "pull_queue", res.errorMessage or "Unable to pull queue.", res.errorCode, res.latencyMs)
        return
    end

    if typeof(res.data) == "table" and typeof(res.data.operations) == "table" then
        local ops = res.data.operations
        pendingQueueCount = #ops
        refreshStatusUI("Online • Connected", THEME.Mint)
        if not autoExecTasks and #ops > 0 then
            appendLog("INFO", "tasks_paused", tostring(#ops) .. " task(s) waiting (auto-exec paused).")
            return
        end
        for _, op in ipairs(ops) do
            local execRes = DataModelOps.execute(op)
            appendLog(
                if execRes.ok then "OK" else "ERR",
                execRes.action,
                execRes.summary,
                execRes.errorCode,
                execRes.durationMs
            )
            if not execRes.ok or (execRes.failedProperties and #execRes.failedProperties > 0) then
                showDiagnostic(execRes.ok, execRes.errorCode, execRes.summary)
            end
            local opId = tostring(op.operationId or op.id or "")
            if opId ~= "" then
                authClient:ackOperation(
                    opId,
                    if execRes.ok then "SUCCESS" else "ERROR",
                    execRes.summary,
                    {
                        errorCode = execRes.errorCode,
                        durationMs = execRes.durationMs,
                        failedProperties = execRes.failedProperties,
                    }
                )
            end
        end
        pendingQueueCount = 0
        refreshStatusUI("Online • Connected", THEME.Mint)
    end
end

local function disconnect(reason: string?)
    connectionEpoch += 1
    isConnected = false
    isConnecting = false
    connectBtn.Text = "One-Click Connect"
    refreshStatusUI(reason or "Disconnected", THEME.Amber)
    appendLog("INFO", "disconnect", reason or "Session closed.")
end

local function startConnectionLoop()
    if isConnecting or isConnected then return end
    isConnecting = true
    connectionEpoch += 1
    local myEpoch = connectionEpoch
    connectBtn.Text = "Connecting..."
    refreshStatusUI("Verifying...", THEME.PurpleBright)
    appendLog("AUTH", "handshake", "Verifying HTTPS endpoint & paired session...")

    task.spawn(function()
        local handshake = authClient:verifyAndConnect(game.Name)
        if myEpoch ~= connectionEpoch then return end
        isConnecting = false

        if not handshake.ok then
            connectBtn.Text = "One-Click Connect"
            refreshStatusUI(if handshake.authFailed then "Pair Required" else "Unreachable", THEME.Coral)
            appendLog("ERR", "handshake_failed", handshake.message, if handshake.authFailed then "AUTH_REQUIRED" else "UNREACHABLE")
            appendChat("SYSTEM", "Connection failed: " .. handshake.message)
            return
        end

        isConnected = true
        pendingQueueCount = handshake.pendingCount
        connectBtn.Text = "Disconnect"
        refreshStatusUI("Online • Connected", THEME.Mint)
        appendLog("AUTH", "connected", handshake.message)
        appendChat("SYSTEM", handshake.message .. ". Automated tasks & script sync active.")

        syncExplorerSnapshot()
        if autoScriptSync then
            syncScriptsToBackend(false)
        end
        local lastSyncClock = os.clock()
        while isConnected and myEpoch == connectionEpoch do
            pullQueueOnce()
            if autoScriptSync and (os.clock() - lastSyncClock >= Config.SCRIPT_SYNC_INTERVAL_SEC) then
                lastSyncClock = os.clock()
                syncScriptsToBackend(true)
            end
            task.wait(Config.POLL_INTERVAL_SEC)
        end
    end)
end

local function sendChatMessage(rawPrompt: string)
    if isSendingChat then return end
    local trimmed = string.gsub(rawPrompt, "^%s*(.-)%s*${'$'}", "%1")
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
            appendChat("NOVA", reply, trimmed)
            appendLog("OK", "plugin_chat", "Reply received (" .. tostring(res.latencyMs) .. "ms).", nil, res.latencyMs)
        else
            appendChat("SYSTEM", "Chat error: " .. (res.errorMessage or "Backend unreachable."))
            appendLog("ERR", "plugin_chat", res.errorMessage or "Request failed.", res.errorCode, res.latencyMs)
        end
        isSendingChat = false
        sendChatBtn.Text = "Send"
        sendChatBtn.Active = true
    end)
end

-- =========================================================================
-- Quick Prompt Chips, Action Chips & Quick Tools
-- =========================================================================
local quickPrompts = {
    { label = "Audit Place", prompt = "Audit my Roblox Studio Explorer hierarchy and suggest improvements." },
    { label = "Luau Module", prompt = "Write a strict Luau ModuleScript for safe RemoteEvent validation." },
    { label = "Purple HUD", prompt = "Generate a clean modern ScreenGui HUD layout using NOVA purple (#9333EA)." },
}
for i, item in ipairs(quickPrompts) do
    local chip = Instance.new("TextButton")
    chip.LayoutOrder = i
    chip.Size = UDim2.new(1 / 3, -3, 1, 0)
    chip.BackgroundColor3 = THEME.SurfaceAlt
    chip.TextColor3 = THEME.PurpleBright
    chip.Font = Enum.Font.GothamBold
    chip.TextSize = 9
    chip.Text = item.label
    chip.AutoButtonColor = false
    chip.Parent = promptChips
    round(chip, 5)
    stroke(chip, THEME.StrokeSubtle, 1)
    bindHover(chip, THEME.SurfaceAlt, THEME.SurfaceHover)
    chip.MouseButton1Click:Connect(function() sendChatMessage(item.prompt) end)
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
        btn.BackgroundColor3 = if active then (if id == "delete_instance" then THEME.Coral else THEME.PurplePrimary) else THEME.Surface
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
    round(btn, 5)
    stroke(btn, THEME.StrokeSubtle, 1)
    actionChips[spec.id] = btn
    btn.MouseButton1Click:Connect(function() selectFormAction(spec.id) end)
end
selectFormAction("create_or_update_script")

local function addQuickTool(order: number, title: string, subtitle: string, accent: Color3, onTrigger: () -> ())
    local card = Instance.new("TextButton")
    card.LayoutOrder = order
    card.BackgroundColor3 = THEME.BgBase
    card.Text = ""
    card.AutoButtonColor = false
    card.Parent = quickGridFrame
    round(card, 6)
    stroke(card, THEME.StrokeSubtle, 1)
    bindHover(card, THEME.BgBase, THEME.SurfaceHover)

    local bar = Instance.new("Frame")
    bar.Position = UDim2.fromOffset(0, 6)
    bar.Size = UDim2.new(0, 3, 1, -12)
    bar.BackgroundColor3 = accent
    bar.BorderSizePixel = 0
    bar.Parent = card

    local lbl = Instance.new("TextLabel")
    lbl.Position = UDim2.fromOffset(10, 5)
    lbl.Size = UDim2.new(1, -14, 0, 15)
    lbl.BackgroundTransparency = 1
    lbl.TextXAlignment = Enum.TextXAlignment.Left
    lbl.TextColor3 = THEME.TextPrimary
    lbl.Font = Enum.Font.GothamBold
    lbl.TextSize = 10
    lbl.Text = title
    lbl.TextTruncate = Enum.TextTruncate.AtEnd
    lbl.Parent = card

    local sub = Instance.new("TextLabel")
    sub.Position = UDim2.fromOffset(10, 21)
    sub.Size = UDim2.new(1, -14, 0, 13)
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
    appendLog(if res.ok then "OK" else "ERR", label, res.summary, res.errorCode, res.durationMs)
    showDiagnostic(res.ok, res.errorCode, res.summary)
    if res.data ~= nil then
        local encOk, encoded = pcall(function() return HttpService:JSONEncode(res.data) end)
        if encOk and #encoded <= 600 then
            appendChat("SYSTEM", res.summary .. "\n" .. encoded)
            return
        end
    end
    appendChat("SYSTEM", (if res.ok then "OK: " else "ERR: ") .. res.summary)
end

addQuickTool(1, "Server Script", "ServerScriptService", THEME.PurpleBright, function()
    runAndLogQuickTool("quick_script", {
        action = "create_or_update_script",
        targetPath = "ServerScriptService",
        name = "NovaServerSystem",
        className = "Script",
        source = "--!strict\n-- NOVA CONNECT v2.5.0 Server System (" .. Config.BRAND_SUBTITLE .. ")\nprint(\"NOVA Server System active\")\n",
    })
end)

addQuickTool(2, "Local Script", "StarterPlayerScripts", THEME.PurplePrimary, function()
    runAndLogQuickTool("quick_local_script", {
        action = "create_or_update_script",
        targetPath = "StarterPlayer.StarterPlayerScripts",
        name = "NovaClientController",
        className = "LocalScript",
        source = "--!strict\n-- NOVA CONNECT v2.5.0 Client Controller\nprint(\"NOVA Client ready\")\n",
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

addQuickTool(4, "NovaBeacon Part", "Purple Neon Anchor", THEME.PurplePrimary, function()
    runAndLogQuickTool("quick_part", {
        action = "create_instance",
        targetPath = "Workspace",
        name = "NovaBeacon",
        className = "Part",
        properties = {
            Size = { 6, 6, 6 },
            Position = { 0, 8, 0 },
            Anchored = true,
            Color = "#9333EA",
            Material = "Neon",
        },
        tags = { "NovaArtifact" },
    })
end)

addQuickTool(5, "ScreenGui Shell", "StarterGui HUD", THEME.PurpleBright, function()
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
            Color = "#A855F7",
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

addQuickTool(8, "Train AI Now", "Auto-Train Full Cycle", THEME.Mint, function()
    task.spawn(function()
        local res = authClient:triggerAutoTrain()
        appendLog(
            if res.ok then "OK" else "ERR",
            "autotrain_cycle",
            if res.ok then "Completed NOVA Auto-Train cycle." else (res.errorMessage or "Auto-Train failed."),
            res.errorCode,
            res.latencyMs
        )
        showDiagnostic(res.ok, res.errorCode, if res.ok then "Auto-Train cycle complete!" else (res.errorMessage or "Auto-Train failed."))
    end)
end)

-- =========================================================================
-- Event Wiring
-- =========================================================================
connectBtn.MouseButton1Click:Connect(function()
    if isConnected or isConnecting then disconnect("Disconnected by user.") else startConnectionLoop() end
end)

syncQuickBtn.MouseButton1Click:Connect(function()
    task.spawn(function()
        syncExplorerSnapshot()
        syncScriptsToBackend(false)
    end)
end)

scanScriptsBtn.MouseButton1Click:Connect(scanLocalScripts)
pushScriptsBtn.MouseButton1Click:Connect(function()
    task.spawn(function() syncScriptsToBackend(false) end)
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

autoExecBtn.MouseButton1Click:Connect(function()
    autoExecTasks = not autoExecTasks
    plugin:SetSetting(Config.SETTING_KEYS.AUTO_EXEC_TASKS, autoExecTasks)
    autoExecBtn.Text = if autoExecTasks then "TASKS: AUTO" else "TASKS: PAUSE"
    autoExecBtn.TextColor3 = if autoExecTasks then THEME.Mint else THEME.TextSecondary
end)

autoSyncBtn.MouseButton1Click:Connect(function()
    autoScriptSync = not autoScriptSync
    plugin:SetSetting(Config.SETTING_KEYS.AUTO_SCRIPT_SYNC, autoScriptSync)
    autoSyncBtn.Text = if autoScriptSync then "SCRIPTS: AUTO" else "SCRIPTS: MANUAL"
    autoSyncBtn.TextColor3 = if autoScriptSync then THEME.Mint else THEME.TextSecondary
end)

pairNowBtn.MouseButton1Click:Connect(function()
    local urlOk, urlResult = authClient:setBaseUrl(backendUrlInput.Text)
    if not urlOk then
        appendLog("ERR", "invalid_url", urlResult, "INVALID_URL")
        refreshStatusUI("Invalid URL", THEME.Coral)
        return
    end
    backendUrlInput.Text = urlResult
    local code = pairCodeInput.Text
    pairCodeInput.Text = ""
    refreshStatusUI("Pairing...", THEME.PurpleBright)

    task.spawn(function()
        local pairRes = authClient:pairWithCode(code, game.Name)
        if not pairRes.ok then
            appendLog("ERR", "pair_failed", pairRes.message, "PAIR_FAILED")
            refreshStatusUI("Pair Failed", THEME.Coral)
            return
        end
        tokenStateLabel.Text = "TOKEN: " .. (pairRes.maskedToken or "(paired)")
        appendLog("AUTH", "paired", pairRes.message)
        refreshStatusUI("Paired • Connecting...", THEME.Mint)
        startConnectionLoop()
    end)
end)

saveAuthBtn.MouseButton1Click:Connect(function()
    local urlOk, urlResult = authClient:setBaseUrl(backendUrlInput.Text)
    if not urlOk then
        appendLog("ERR", "invalid_url", urlResult, "INVALID_URL")
        refreshStatusUI("Invalid URL", THEME.Coral)
        return
    end
    backendUrlInput.Text = urlResult

    local rawToken = tokenInput.Text
    if rawToken ~= "" then
        local tokOk, tokResult = authClient:setToken(rawToken)
        tokenInput.Text = ""
        if not tokOk then
            appendLog("ERR", "invalid_token", tokResult, "INVALID_TOKEN")
            refreshStatusUI("Token Invalid", THEME.Coral)
            return
        end
        tokenStateLabel.Text = "TOKEN: " .. tokResult
        appendLog("AUTH", "token_saved", "Session token stored locally (" .. tokResult .. ").")
    end

    task.spawn(function()
        refreshStatusUI("Verifying...", THEME.PurpleBright)
        local handshake = authClient:verifyAndConnect(game.Name)
        appendLog(if handshake.ok then "AUTH" else "ERR", "verify_auth", handshake.message)
        refreshStatusUI(if handshake.ok then "Auth Verified" else "Auth Failed", if handshake.ok then THEME.Mint else THEME.Coral)
    end)
end)

clearTokenBtn.MouseButton1Click:Connect(function()
    authClient:clearToken()
    tokenInput.Text = ""
    tokenStateLabel.Text = "TOKEN: " .. AuthClient.maskToken("")
    disconnect("Token cleared.")
    appendLog("AUTH", "token_cleared", "Stored pairing & session token removed.")
end)

sendChatBtn.MouseButton1Click:Connect(function() sendChatMessage(promptInput.Text) end)
promptInput.FocusLost:Connect(function(enterPressed: boolean)
    if enterPressed and #promptInput.Text > 0 then sendChatMessage(promptInput.Text) end
end)

clearChatBtn.MouseButton1Click:Connect(function()
    chatHistory = {}
    saveChatHistory()
    appendChat("NOVA", "Chat history cleared.")
end)

clearLogBtn.MouseButton1Click:Connect(function()
    logHistory = {}
    renderLogs()
    appendLog("INFO", "clear", "Audit log cleared.")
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
        appendLog("INFO", "delete_armed", "Destructive delete armed. Press CONFIRM QUEUE to confirm.")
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
            if res.ok then ("Queued '" .. selectedAction .. "' on NOVA backend.") else (res.errorMessage or "Push failed."),
            res.errorCode,
            res.latencyMs
        )
    end)
end)

toggleButton.Click:Connect(function()
    widget.Enabled = not widget.Enabled
end)

plugin.Unloading:Connect(function()
    connectionEpoch += 1
    isConnected = false
    isConnecting = false
end)

-- Initial Boot
setTab("chat")
loadChatHistory()
scanLocalScripts()
appendLog("INFO", "boot", "NOVA CONNECT v" .. Config.PLUGIN_VERSION .. " loaded (" .. authClient:getBaseUrl() .. ")")
updateContentHeight()

    """.trimIndent()
}
