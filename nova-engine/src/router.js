import { ALLOWED_STUDIO_ACTIONS, sanitizeText } from "./security.js";

export const MODEL_ROUTING_TABLE = Object.freeze({
  ARCHITECT: {
    mode: "ARCHITECT",
    label: "General AI",
    modelId: "gemini-helium",
    thinkingLevel: "MINIMAL",
    priorityFocus: "Faster replies",
  },
  MCP_ORCHESTRATOR: {
    mode: "MCP_ORCHESTRATOR",
    label: "MCP Agent",
    modelId: "gemini-helium",
    thinkingLevel: "MINIMAL",
    priorityFocus: "Faster responses",
  },
  STUDIO_BUILDER: {
    mode: "STUDIO_BUILDER",
    label: "Roblox Studio",
    modelId: "gemini-helium",
    thinkingLevel: "MINIMAL",
    priorityFocus: "Strong coding",
  },
  DEEP_REASONING: {
    mode: "DEEP_REASONING",
    label: "Deep Reasoning",
    modelId: "gemini-helium",
    thinkingLevel: "MINIMAL",
    priorityFocus: "Complex reasoning",
  },
});

const STUDIO_KEYWORDS = [
  "roblox", "luau", "studio", "workspace", "serverscriptservice", "startergui",
  "replicatedstorage", "screengui", "remoteevent", "part", "pointlight",
  "proximityprompt", "mansion", "obby", "egg", "localscript", "modulescript",
];

const MCP_KEYWORDS = [
  "mcp", "endpoint", "api", "webhook", "backend", "database", "sql",
  "codebase", "refactor", "repository", "test suite", "verify", "ci", "deploy",
];

const REASONING_KEYWORDS = [
  "prove", "proof", "theorem", "algorithm", "complexity", "differential",
  "physics", "matrix", "architecture", "trade-off", "optimize", "benchmark",
];

/**
 * Central intelligence router enforcing NOVA's strict execution isolation:
 * - Roblox Studio mutations route strictly to STUDIO_PLUGIN (NOVA_CONNECT.server.lua).
 * - External codebase/API/verification tasks route strictly to MCP_PROTOCOL.
 * - Pure analysis/Q&A routes to ENGINE_REASONING.
 */
export function routeRequest({
  prompt = "",
  requestedMode = "",
  targetPlatform = "",
  actionType = "",
  autoTrainAdapter = null,
} = {}) {
  const cleanPrompt = sanitizeText(prompt, 12_000);
  const lower = cleanPrompt.toLowerCase();
  const normalizedPlatform = sanitizeText(targetPlatform, 40).toUpperCase();
  const normalizedAction = sanitizeText(actionType, 48).toLowerCase();

  const studioScore = STUDIO_KEYWORDS.reduce((n, kw) => n + (lower.includes(kw) ? 1 : 0), 0);
  const mcpScore = MCP_KEYWORDS.reduce((n, kw) => n + (lower.includes(kw) ? 1 : 0), 0);
  const reasoningScore = REASONING_KEYWORDS.reduce((n, kw) => n + (lower.includes(kw) ? 1 : 0), 0);

  const learnedPrediction =
    autoTrainAdapter && typeof autoTrainAdapter.predictMode === "function"
      ? autoTrainAdapter.predictMode(cleanPrompt)
      : null;

  const hasStrongRuleSignal = Math.max(studioScore, mcpScore, reasoningScore) > 0;
  let modeKey = MODEL_ROUTING_TABLE[requestedMode] ? requestedMode : "";
  if (!modeKey) {
    if (normalizedPlatform === "ROBLOX_STUDIO" || studioScore > Math.max(mcpScore, reasoningScore)) {
      modeKey = "STUDIO_BUILDER";
    } else if (normalizedPlatform === "CODEBASE" || normalizedPlatform === "BACKEND_API" || mcpScore > reasoningScore) {
      modeKey = "MCP_ORCHESTRATOR";
    } else if (reasoningScore > 0) {
      modeKey = "DEEP_REASONING";
    } else if (
      learnedPrediction &&
      learnedPrediction.confidence >= 0.55 &&
      MODEL_ROUTING_TABLE[learnedPrediction.mode]
    ) {
      // Use the auto-trained NOVA router adapter when rules have no explicit match.
      modeKey = learnedPrediction.mode;
    } else {
      modeKey = "ARCHITECT";
    }
  }

  let channel = "ENGINE_REASONING";
  let mcpToolName = "";
  let resolvedAction = normalizedAction || "analyze";

  const isStudioTarget =
    normalizedPlatform === "ROBLOX_STUDIO" ||
    ALLOWED_STUDIO_ACTIONS.has(normalizedAction) ||
    (studioScore >= 2 && mcpScore === 0);

  if (isStudioTarget) {
    channel = "STUDIO_PLUGIN";
    mcpToolName = "";
    resolvedAction = ALLOWED_STUDIO_ACTIONS.has(normalizedAction)
      ? normalizedAction
      : lower.includes("script") || lower.includes("luau")
        ? "create_or_update_script"
        : "create_instance";
  } else if (
    normalizedPlatform === "CODEBASE" ||
    normalizedPlatform === "BACKEND_API" ||
    normalizedAction === "mcp_dispatch" ||
    mcpScore >= 1
  ) {
    channel = "MCP_PROTOCOL";
    resolvedAction = "mcp_dispatch";
    if (lower.includes("api") || lower.includes("webhook") || lower.includes("database")) {
      mcpToolName = "nova_api_orchestrate";
    } else if (lower.includes("test") || lower.includes("verify")) {
      mcpToolName = "nova_verify_system";
    } else if (lower.includes("telemetry") || lower.includes("status")) {
      mcpToolName = "nova_studio_telemetry_read";
    } else {
      mcpToolName = "nova_codebase_analyze";
    }
  }

  const profile = MODEL_ROUTING_TABLE[modeKey];
  const requiresConfirmation = resolvedAction === "delete_instance" || /\b(delete|drop|remove|wipe)\b/.test(lower);
  const baseConfidence = Math.min(0.98, 0.62 + Math.max(studioScore, mcpScore, reasoningScore) * 0.08);
  const confidence =
    !hasStrongRuleSignal && learnedPrediction && learnedPrediction.mode === profile.mode
      ? Math.max(baseConfidence, learnedPrediction.confidence)
      : baseConfidence;

  return {
    mode: profile.mode,
    modeLabel: profile.label,
    modelId: profile.modelId,
    thinkingLevel: profile.thinkingLevel,
    priorityFocus: profile.priorityFocus,
    channel,
    resolvedAction,
    mcpToolName,
    requiresConfirmation,
    confidence: Number(confidence.toFixed(4)),
    adapterVersion: learnedPrediction?.adapterVersion || 0,
    learnedPrediction: learnedPrediction
      ? {
          mode: learnedPrediction.mode,
          confidence: learnedPrediction.confidence,
        }
      : null,
    isolationRule:
      channel === "STUDIO_PLUGIN"
        ? "Roblox Studio mutations execute strictly via NOVA_CONNECT.server.lua."
        : channel === "MCP_PROTOCOL"
          ? "External codebase, API, and verification workflows execute via MCP."
          : "Reasoning and planning execute within NOVA Engine.",
  };
}

/**
 * Optional server-side Gemini call used only when GEMINI_API_KEY is supplied in server env.
 * Falls back cleanly to a deterministic response when unconfigured.
 */
export async function generateEngineReply({
  prompt,
  route,
  contextBlock,
  config,
  fetchImpl = fetch,
}) {
  const cleanPrompt = sanitizeText(prompt, 12_000);

  if (config?.geminiApiKey) {
    const model = config.geminiModel || route.modelId || "gemini-helium";
    const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
    const systemText = [
      `You are NOVA Engine (${route.modeLabel}).`,
      route.isolationRule,
      "Never output hardcoded secrets or unsafe dynamic code execution.",
      contextBlock ? `\n${contextBlock}` : "",
    ].join("\n");

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 15_000);
    try {
      const response = await fetchImpl(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": config.geminiApiKey,
        },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: systemText }] },
          contents: [{ role: "user", parts: [{ text: cleanPrompt }] }],
        }),
        signal: controller.signal,
      });
      if (response.ok) {
        const data = await response.json();
        const candidateText = data?.candidates?.[0]?.content?.parts
          ?.map((p) => p?.text || "")
          .join("")
          .trim();
        if (candidateText) {
          return {
            reply: candidateText,
            provider: "gemini-server",
            modelId: model,
          };
        }
      }
    } catch {
      // Fall through cleanly to deterministic engine reply without leaking internal details.
    } finally {
      clearTimeout(timer);
    }
  }

  const replyLines = [
    `[${route.modeLabel} • ${route.channel}] Request routed via ${route.modelId} (${route.thinkingLevel} thinking).`,
    route.isolationRule,
  ];
  if (route.mcpToolName) {
    replyLines.push(`Recommended MCP tool: ${route.mcpToolName}.`);
  } else if (route.channel === "STUDIO_PLUGIN") {
    replyLines.push(`Recommended Studio Plugin action: ${route.resolvedAction}.`);
  }
  if (route.requiresConfirmation) {
    replyLines.push("Safety gate: explicit user confirmation is required before destructive execution.");
  }
  if (contextBlock) {
    replyLines.push("Long-context memory window attached.");
  }

  return {
    reply: replyLines.join(" "),
    provider: "nova-deterministic-router",
    modelId: route.modelId,
  };
}
