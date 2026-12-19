import crypto from "node:crypto";
import path from "node:path";

export const ALLOWED_STUDIO_ACTIONS = new Set([
  "create_or_update_script",
  "read_script_source",
  "patch_script",
  "create_instance",
  "clone_instance",
  "reparent_instance",
  "rename_instance",
  "delete_instance",
  "inspect_instance",
  "list_children",
  "set_properties",
  "get_properties",
  "set_attribute",
  "get_attributes",
  "delete_attribute",
  "add_tag",
  "remove_tag",
  "batch_operations",
]);

export const ALLOWED_ROBLOX_CLASSES = new Set([
  "Folder", "Model", "Part", "WedgePart", "CornerWedgePart", "MeshPart",
  "SpawnLocation", "Seat", "VehicleSeat", "TrussPart", "Script", "LocalScript",
  "ModuleScript", "RemoteEvent", "RemoteFunction", "BindableEvent", "BindableFunction",
  "ProximityPrompt", "ClickDetector", "Attachment", "WeldConstraint", "HingeConstraint",
  "PointLight", "SpotLight", "SurfaceLight", "Atmosphere", "Sky", "BloomEffect",
  "ColorCorrectionEffect", "DepthOfFieldEffect", "SurfaceGui", "BillboardGui",
  "Decal", "Texture", "ParticleEmitter", "Trail", "Beam", "Highlight",
  "ScreenGui", "Frame", "CanvasGroup", "TextButton", "TextLabel", "TextBox",
  "ScrollingFrame", "ImageLabel", "ImageButton", "ViewportFrame", "UIListLayout",
  "UIGridLayout", "UIPageLayout", "UICorner", "UIStroke", "UIGradient", "UIPadding",
  "UIAspectRatioConstraint", "UIScale", "Sound", "SoundGroup", "Humanoid",
  "HumanoidDescription", "Animation", "Animator", "Tool", "StringValue",
  "NumberValue", "IntValue", "BoolValue", "ObjectValue", "Color3Value", "Vector3Value",
]);

export const ALLOWED_MCP_TOOLS = new Set([
  "nova_prompt",
  "nova_codebase_analyze",
  "nova_api_orchestrate",
  "nova_verify_system",
  "nova_studio_telemetry_read",
  "nova_project_sync",
]);

const SENSITIVE_KEY_FRAGMENTS = [
  "secret", "token", "apikey", "api_key", "password", "passwd",
  "credential", "private", "signing", "connectionstring", "database_url",
  "systemprompt", "system_prompt", "authorization", "cookie",
];

const PRIVATE_HOST_REGEX =
  /^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[0-1])\.|169\.254\.|0\.|::1?$|f[cd][0-9a-f]{2}:|fe[89ab][0-9a-f]:|::ffff:127\.)/i;

export function sanitizeId(raw, fallback = "default-project", maxLen = 96) {
  if (typeof raw !== "string") return fallback;
  const cleaned = raw.trim().replace(/[^A-Za-z0-9._-]/g, "-").slice(0, maxLen);
  return cleaned || fallback;
}

export function sanitizeText(raw, maxLen = 8000) {
  if (typeof raw !== "string") return "";
  return raw.replace(/\u0000/g, "").trim().slice(0, maxLen);
}

export function safeResolveWithin(baseDir, fileName) {
  const resolvedBase = path.resolve(baseDir);
  const safeName = sanitizeId(fileName, "state", 120);
  const resolvedTarget = path.resolve(resolvedBase, safeName);
  if (!resolvedTarget.startsWith(resolvedBase + path.sep)) {
    throw new Error("Resolved path escapes configured state directory.");
  }
  return resolvedTarget;
}

export function redactSensitiveData(value) {
  if (Array.isArray(value)) {
    return value.map((item) => redactSensitiveData(item));
  }
  if (value && typeof value === "object") {
    const clean = {};
    for (const [key, entry] of Object.entries(value)) {
      const normalized = key.toLowerCase().replace(/-/g, "_");
      if (SENSITIVE_KEY_FRAGMENTS.some((frag) => normalized.includes(frag))) {
        clean[key] = "[REDACTED]";
      } else {
        clean[key] = redactSensitiveData(entry);
      }
    }
    return clean;
  }
  return value;
}

export function validateExternalHttpsUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error("Invalid URL format.");
  }
  if (parsed.protocol !== "https:") {
    throw new Error("Only HTTPS URLs are allowed.");
  }
  const normalizedHost = parsed.hostname.replace(/^\[|\]$/g, "").replace(/\.+$/, "");
  if (!normalizedHost || PRIVATE_HOST_REGEX.test(normalizedHost)) {
    throw new Error("Private or loopback hosts are blocked.");
  }
  if (parsed.username || parsed.password) {
    throw new Error("Embedded URL credentials are not allowed.");
  }
  return parsed.toString();
}

export function verifyBearerToken(authHeader, expectedToken) {
  if (!expectedToken) {
    return false;
  }
  if (typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
    return false;
  }
  const supplied = authHeader.slice("Bearer ".length).trim();
  const a = Buffer.from(supplied, "utf8");
  const b = Buffer.from(expectedToken, "utf8");
  if (a.length !== b.length || a.length === 0) {
    return false;
  }
  return crypto.timingSafeEqual(a, b);
}

export function createRateLimiter(windowMs, maxRequests) {
  const hits = new Map();

  return function checkRateLimit(clientKey) {
    const now = Date.now();
    const key = String(clientKey || "unknown").slice(0, 128);
    const list = hits.get(key) || [];
    const active = list.filter((ts) => now - ts <= windowMs);
    if (active.length >= maxRequests) {
      hits.set(key, active);
      return false;
    }
    active.push(now);
    hits.set(key, active);
    if (hits.size > 2000) {
      for (const [k, timestamps] of hits.entries()) {
        if (timestamps.every((ts) => now - ts > windowMs)) {
          hits.delete(k);
        }
      }
    }
    return true;
  };
}

export function resolveCorsOrigin(originHeader, allowedOrigins) {
  if (!originHeader || !allowedOrigins || allowedOrigins.length === 0) {
    return "";
  }
  return allowedOrigins.includes(originHeader) ? originHeader : "";
}
