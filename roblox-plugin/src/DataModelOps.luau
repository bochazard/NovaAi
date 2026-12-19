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
local Config = require(script.Parent.Config)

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
    local trimmed = string.gsub(rawPath, "^%s*(.-)%s*$", "%1")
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
            inner = string.gsub(inner, '^["\'](.-)["\']$', "%1")
            if inner ~= "" then
                table.insert(segments, inner)
            end
            i = closeIdx + 1
        else
            local nextSep = string.find(trimmed, "[%.%[]", i)
            local seg = if nextSep then string.sub(trimmed, i, nextSep - 1) else string.sub(trimmed, i)
            seg = string.gsub(seg, "^%s*(.-)%s*$", "%1")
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
        local enumType, enumItem = string.match(val, "^Enum%.([%w_]+)%.([%w_]+)$")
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

return DataModelOps
