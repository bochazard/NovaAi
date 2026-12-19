--!strict
--[[
    NOVA CONNECT v2.0.0 — Secure Authentication & Backend HTTP Client
    Enforces HTTPS-only endpoints, blocks private/loopback/metadata hosts and URL credentials,
    verifies Bearer tokens via /api/roblox/plugin/status before enabling polling, and fails fast
    on 401/403/503 authentication errors without leaking token values to logs.
]]

local HttpService = game:GetService("HttpService")
local Config = require(script.Parent.Config)

export type HttpResult = {
    ok: boolean,
    statusCode: number,
    data: any,
    errorMessage: string?,
    latencyMs: number,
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

local AuthClient = {}
AuthClient.__index = AuthClient

local function trim(s: string): string
    return (string.gsub(s, "^%s*(.-)%s*$", "%1"))
end

local function isPrivateOrUnsafeHost(host: string): boolean
    local lower = string.lower(host)
    lower = string.gsub(lower, "%.+$", "")
    lower = string.gsub(lower, "^%[(.*)%]$", "%1")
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
    cleaned = string.gsub(cleaned, "/+$", "")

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
        return "(none configured)"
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

function AuthClient:getToken(): string
    local raw = self._plugin:GetSetting(Config.SETTING_KEYS.SESSION_TOKEN)
    if typeof(raw) == "string" then
        return trim(raw)
    end
    return ""
end

function AuthClient:setToken(rawToken: string): (boolean, string)
    local clean = trim(rawToken)
    if clean == "" then
        return false, "Session token cannot be empty. Use Clear Token to remove it."
    end
    if #clean < 12 then
        return false, "Session token appears too short (minimum 12 characters)."
    end
    if string.find(clean, "%s") then
        return false, "Session token must not contain whitespace."
    end
    pcall(function()
        self._plugin:SetSetting(Config.SETTING_KEYS.SESSION_TOKEN, clean)
    end)
    return true, AuthClient.maskToken(clean)
end

function AuthClient:clearToken()
    pcall(function()
        self._plugin:SetSetting(Config.SETTING_KEYS.SESSION_TOKEN, "")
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
            errorMessage = safeBase,
            latencyMs = 0,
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
                errorMessage = "Failed to encode JSON request body.",
                latencyMs = 0,
            }
        end
        payload = encoded
    end

    local lastStatus = 0
    local lastError = "Network request failed."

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
                        errorMessage = nil,
                        latencyMs = elapsed,
                    }
                end
                local decOk, decoded = pcall(function()
                    return HttpService:JSONDecode(trimmedBody)
                end)
                return {
                    ok = true,
                    statusCode = response.StatusCode,
                    data = if decOk then decoded else trimmedBody,
                    errorMessage = nil,
                    latencyMs = elapsed,
                }
            end

            if isHtmlResponse(body) then
                return {
                    ok = false,
                    statusCode = 403,
                    data = nil,
                    errorMessage = "Received HTML challenge instead of JSON. Check endpoint URL and authentication.",
                    latencyMs = elapsed,
                }
            end

            -- Fail fast on authentication / authorization / client errors (do not spam retries)
            if response.StatusCode == 401 then
                return {
                    ok = false,
                    statusCode = 401,
                    data = nil,
                    errorMessage = "Unauthorized (401). Set a valid NOVA_SESSION_TOKEN in CFG.",
                    latencyMs = elapsed,
                }
            elseif response.StatusCode == 403 then
                return {
                    ok = false,
                    statusCode = 403,
                    data = nil,
                    errorMessage = "Access denied (403). Verify plugin permissions and token.",
                    latencyMs = elapsed,
                }
            elseif response.StatusCode == 503 then
                return {
                    ok = false,
                    statusCode = 503,
                    data = nil,
                    errorMessage = "Backend auth not configured (503). Set NOVA_SESSION_TOKEN on the server.",
                    latencyMs = elapsed,
                }
            elseif response.StatusCode == 429 then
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
                    errorMessage = msg,
                    latencyMs = elapsed,
                }
            else
                lastError = "Server error (HTTP " .. tostring(response.StatusCode) .. ")."
            end
        else
            lastError = "HttpService unreachable. Enable 'Allow HTTP Requests' in Game Settings → Security."
        end

        if attempt < Config.MAX_RETRIES then
            task.wait(Config.RETRY_BASE_SEC * (2 ^ (attempt - 1)))
        end
    end

    return {
        ok = false,
        statusCode = lastStatus,
        data = nil,
        errorMessage = lastError,
        latencyMs = 0,
    }
end

function AuthClient:verifyAndConnect(placeName: string): HandshakeResult
    -- Step 1: Reachability & manifest check (public)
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

    -- Step 2: Authenticated handshake against protected status endpoint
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
        message = "Authenticated with NOVA Engine" .. (if engineVersion then (" v" .. engineVersion) else ""),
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

function AuthClient:ackOperation(operationId: string, status: string, detail: string): HttpResult
    return self:requestJson("POST", "/api/roblox/plugin/ack", {
        operationId = operationId,
        status = status,
        detail = string.sub(detail, 1, 950),
    }, true)
end

function AuthClient:sendChat(message: string, contextText: string): HttpResult
    return self:requestJson("POST", "/api/roblox/plugin/chat", {
        projectId = self._sessionId,
        message = message,
        context = contextText,
        source = "nova-roblox-plugin-v" .. Config.PLUGIN_VERSION,
    }, true)
end

function AuthClient:pushArtifact(payload: { [string]: any }): HttpResult
    return self:requestJson("POST", "/api/roblox/plugin/push-artifact", payload, true)
end

return AuthClient
