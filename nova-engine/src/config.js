import path from "node:path";

/**
 * Runtime configuration for the NOVA Engine backend.
 * All secrets are strictly sourced from environment variables.
 */
export function loadConfig(env = process.env) {
  const port = Number.parseInt(env.PORT || "8080", 10);
  const resolvedPort = Number.isFinite(port) && port > 0 && port <= 65535 ? port : 8080;

  const allowedOrigins = (env.NOVA_ALLOWED_ORIGINS || "")
    .split(",")
    .map((origin) => origin.trim())
    .filter(Boolean);

  const stateDirRaw = (env.NOVA_STATE_DIR || "").trim();
  const stateDir = stateDirRaw ? path.resolve(stateDirRaw) : "";

  return Object.freeze({
    engineName: "nova-engine",
    version: "2.1.0",
    port: resolvedPort,
    host: env.HOST || "0.0.0.0",
    sessionToken: (env.NOVA_SESSION_TOKEN || "").trim(),
    allowUnauthenticated: env.NOVA_ALLOW_UNAUTHENTICATED === "true",
    allowedOrigins,
    geminiApiKey: (env.GEMINI_API_KEY || "").trim(),
    geminiModel: (env.GEMINI_MODEL || "gemini-helium").trim(),
    stateDir,
    maxBodyBytes: 256 * 1024,
    rateWindowMs: 10_000,
    rateMaxRequests: Number.parseInt(env.NOVA_RATE_MAX_REQUESTS || "60", 10) || 60,
    maxContextTokens: Number.parseInt(env.NOVA_MAX_CONTEXT_TOKENS || "12000", 10) || 12_000,
    autoTrainEnabled: env.NOVA_AUTOTRAIN_ENABLED !== "false",
    autoTrainThreshold: Number.parseInt(env.NOVA_AUTOTRAIN_THRESHOLD || "8", 10) || 8,
    autoTrainMinQuality: Number.parseFloat(env.NOVA_AUTOTRAIN_MIN_QUALITY || "0.55") || 0.55,
    autoTrainIntervalMs: Number.parseInt(env.NOVA_AUTOTRAIN_INTERVAL_MS || "0", 10) || 0,
    customModelUrl: (env.NOVA_CUSTOM_MODEL_URL || "").trim(),
    customModelKey: (env.NOVA_CUSTOM_MODEL_KEY || "").trim(),
    customModelName: (env.NOVA_CUSTOM_MODEL_NAME || "nova-core-custom").trim(),
    supportedActions: Object.freeze([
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
    ]),
  });
}
