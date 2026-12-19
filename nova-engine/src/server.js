import crypto from "node:crypto";
import http from "node:http";
import { pathToFileURL } from "node:url";
import { NovaAutoTrainEngine } from "./autotrain.js";
import {
  analyzeAndLintCode,
  buildDiffPatch,
  formatBlueprintMarkdown,
  scaffoldBuildBlueprint,
} from "./builder.js";
import { loadConfig } from "./config.js";
import { LongContextMemoryManager } from "./memory.js";
import {
  MAX_MEDIA_JSON_BYTES,
  analyzeMediaWithGemini,
  decodeBase64Payload,
  extractFirstHttpsUrl,
  fetchAndAnalyzeWebsite,
  inspectAudioBuffer,
  inspectImageBuffer,
} from "./multimodal.js";
import { NovaCoreModel } from "./nova_model.js";
import { buildExecutionPlan } from "./planner.js";
import { MODEL_ROUTING_TABLE, routeRequest } from "./router.js";
import {
  ALLOWED_MCP_TOOLS,
  ALLOWED_ROBLOX_CLASSES,
  ALLOWED_STUDIO_ACTIONS,
  createRateLimiter,
  redactSensitiveData,
  resolveCorsOrigin,
  sanitizeId,
  sanitizeText,
  verifyBearerToken,
} from "./security.js";

function readJsonBody(req, maxBytes) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(Object.assign(new Error("Request payload too large."), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (chunks.length === 0) {
        resolve({});
        return;
      }
      const raw = Buffer.concat(chunks).toString("utf8").trim();
      if (!raw) {
        resolve({});
        return;
      }
      try {
        const parsed = JSON.parse(raw);
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
          reject(Object.assign(new Error("JSON object body required."), { statusCode: 400 }));
          return;
        }
        resolve(parsed);
      } catch {
        reject(Object.assign(new Error("Malformed JSON payload."), { statusCode: 400 }));
      }
    });
    req.on("error", (err) => reject(err));
  });
}

function sendJson(res, statusCode, payload, corsOrigin = "") {
  const safePayload = redactSensitiveData(payload);
  const body = JSON.stringify(safePayload);
  const headers = {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body, "utf8"),
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "Cache-Control": "no-store",
  };
  if (corsOrigin) {
    headers["Access-Control-Allow-Origin"] = corsOrigin;
    headers["Vary"] = "Origin";
    headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type, X-Nova-Client";
    headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS";
  }
  res.writeHead(statusCode, headers);
  res.end(body);
}

/**
 * Factory creating the NOVA Engine HTTP server and in-memory state container.
 * Exported for integration testing and clean embedding.
 */
export function createNovaServer(overrides = {}) {
  const config = loadConfig({ ...process.env, ...overrides });
  const memory = new LongContextMemoryManager({
    maxContextTokens: config.maxContextTokens,
    stateDir: config.stateDir,
  });
  const coreModel = new NovaCoreModel({
    stateDir: config.stateDir,
  });
  const autoTrain = new NovaAutoTrainEngine({
    stateDir: config.stateDir,
    enabled: config.autoTrainEnabled,
    threshold: config.autoTrainThreshold,
    minQualityScore: config.autoTrainMinQuality,
    coreModel,
    intervalMs: config.autoTrainIntervalMs,
  });
  if (config.autoTrainIntervalMs >= 10_000) {
    autoTrain.startScheduler(config.autoTrainIntervalMs);
  }
  const checkRateLimit = createRateLimiter(config.rateWindowMs, config.rateMaxRequests);
  const checkPairRateLimit = createRateLimiter(60_000, 5);
  const PAIRING_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

  const state = {
    studioSession: {
      connected: false,
      sessionId: "idle",
      placeName: "Studio Polling Idle",
      lastSeen: null,
    },
    pairingCodes: new Map(), // codeHash -> { pairingId, expiresAt, failedAttempts, createdBy }
    syncedScripts: new Map(), // projectId -> Map<path, { path, name, className, lines, bytes, hash, source, syncedAt }>
    operationsQueue: [],
    operationHistory: [],
  };

  function hashPairingCode(code) {
    return crypto.createHash("sha256").update(String(code || "").toUpperCase()).digest("hex");
  }

  function createPairingCode(createdBy = "nova-client") {
    const now = Date.now();
    for (const [k, entry] of state.pairingCodes.entries()) {
      if (entry.expiresAt <= now) state.pairingCodes.delete(k);
    }
    let code = "";
    const bytes = crypto.randomBytes(6);
    for (let i = 0; i < 6; i += 1) {
      code += PAIRING_ALPHABET[bytes[i] % PAIRING_ALPHABET.length];
    }
    const pairingId = crypto.randomUUID().slice(0, 12);
    const expiresAt = now + 5 * 60_000;
    state.pairingCodes.set(hashPairingCode(code), {
      pairingId,
      expiresAt,
      failedAttempts: 0,
      createdBy: sanitizeText(createdBy, 48),
    });
    return { code, pairingId, expiresAt: new Date(expiresAt).toISOString() };
  }

  function sendPairingJson(res, statusCode, payload, corsOrigin = "") {
    const body = JSON.stringify(payload);
    const headers = {
      "Content-Type": "application/json; charset=utf-8",
      "Content-Length": Buffer.byteLength(body, "utf8"),
      "X-Content-Type-Options": "nosniff",
      "Referrer-Policy": "no-referrer",
      "Cache-Control": "no-store",
    };
    if (corsOrigin) {
      headers["Access-Control-Allow-Origin"] = corsOrigin;
      headers["Vary"] = "Origin";
      headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type, X-Nova-Client";
      headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS";
    }
    res.writeHead(statusCode, headers);
    res.end(body);
  }

  function markStudioHeartbeat(sessionId, placeName) {
    state.studioSession.connected = true;
    state.studioSession.sessionId = sanitizeId(sessionId || state.studioSession.sessionId || "studio", "studio", 64);
    if (placeName) {
      state.studioSession.placeName = sanitizeText(placeName, 80);
    }
    state.studioSession.lastSeen = new Date().toISOString();
  }

  function isAuthorized(req) {
    if (config.sessionToken) {
      return verifyBearerToken(req.headers.authorization, config.sessionToken);
    }
    return config.allowUnauthenticated;
  }

  const server = http.createServer(async (req, res) => {
    const originHeader = typeof req.headers.origin === "string" ? req.headers.origin : "";
    const corsOrigin = resolveCorsOrigin(originHeader, config.allowedOrigins);

    if (req.method === "OPTIONS") {
      sendJson(res, 204, {}, corsOrigin);
      return;
    }

    const clientIp =
      (typeof req.headers["x-forwarded-for"] === "string" ? req.headers["x-forwarded-for"].split(",")[0].trim() : "") ||
      req.socket.remoteAddress ||
      "unknown";

    if (!checkRateLimit(clientIp)) {
      sendJson(res, 429, { ok: false, error: "Rate limit exceeded. Please retry shortly." }, corsOrigin);
      return;
    }

    let url;
    try {
      url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
    } catch {
      sendJson(res, 400, { ok: false, error: "Invalid request URL." }, corsOrigin);
      return;
    }

    const pathname = url.pathname;

    // Public health & manifest endpoints (no secrets exposed)
    if (req.method === "GET" && pathname === "/healthz") {
      sendJson(res, 200, {
        ok: true,
        engine: config.engineName,
        version: config.version,
        timestamp: new Date().toISOString(),
      }, corsOrigin);
      return;
    }

    if (req.method === "GET" && pathname === "/api/plugin/manifest") {
      sendJson(res, 200, {
        engine: config.engineName,
        version: config.version,
        models: Object.values(MODEL_ROUTING_TABLE).map(({ mode, label, modelId, thinkingLevel, priorityFocus }) => ({
          mode,
          label,
          modelId,
          thinkingLevel,
          priorityFocus,
        })),
        supportedActions: Array.from(config.supportedActions),
        mcpTools: Array.from(ALLOWED_MCP_TOOLS),
        isolationPolicy: "STUDIO_PLUGIN_ONLY_FOR_DATAMODEL",
        endpoints: [
          "/api/plugin/manifest",
          "/api/roblox/plugin/pair/create",
          "/api/roblox/plugin/pair",
          "/api/roblox/plugin/status",
          "/api/roblox/plugin/pull",
          "/api/roblox/plugin/sync",
          "/api/roblox/plugin/scripts/sync",
          "/api/roblox/plugin/scripts/:projectId",
          "/api/roblox/plugin/chat",
          "/api/roblox/plugin/push-artifact",
          "/api/roblox/plugin/ack",
          "/api/roblox/plugin/mcp/dispatch",
          "/api/engine/route",
          "/api/engine/plan",
          "/api/engine/build/scaffold",
          "/api/engine/build/lint",
          "/api/engine/build/diff",
          "/api/engine/song",
          "/api/engine/analyze/image",
          "/api/engine/analyze/audio",
          "/api/engine/analyze/website",
          "/api/engine/memory/:projectId",
          "/api/engine/model/status",
          "/api/engine/model/generate",
          "/api/engine/model/stream",
          "/api/engine/model/evaluate",
          "/api/engine/model/rollback",
          "/api/engine/autotrain/status",
          "/api/engine/autotrain/config",
          "/api/engine/autotrain/feedback",
          "/api/engine/autotrain/queue",
          "/api/engine/autotrain/curriculum",
          "/api/engine/autotrain/seed-builder",
          "/api/engine/autotrain/run",
          "/api/engine/autotrain/full-cycle",
          "/api/engine/autotrain/rollback",
          "/api/engine/autotrain/export",
        ],
      }, corsOrigin);
      return;
    }

    // Public single-use pairing code exchange (strictly rate limited & fail-closed)
    if (req.method === "POST" && pathname === "/api/roblox/plugin/pair") {
      if (!config.sessionToken) {
        sendJson(res, 503, { ok: false, error: "Server NOVA_SESSION_TOKEN is not configured." }, corsOrigin);
        return;
      }
      if (!checkPairRateLimit(clientIp)) {
        sendJson(res, 429, { ok: false, error: "Too many pairing attempts. Wait 60 seconds." }, corsOrigin);
        return;
      }
      try {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const suppliedCode = String(body.code || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
        if (suppliedCode.length !== 6) {
          sendJson(res, 400, { ok: false, error: "Valid 6-character pairing code required." }, corsOrigin);
          return;
        }
        const candidateHash = Buffer.from(hashPairingCode(suppliedCode), "hex");
        const now = Date.now();
        let matchedKey = null;
        for (const [storedHashHex, record] of state.pairingCodes.entries()) {
          if (record.expiresAt <= now) {
            state.pairingCodes.delete(storedHashHex);
            continue;
          }
          const storedBuf = Buffer.from(storedHashHex, "hex");
          if (storedBuf.length === candidateHash.length && crypto.timingSafeEqual(storedBuf, candidateHash)) {
            matchedKey = storedHashHex;
            break;
          }
        }
        if (!matchedKey) {
          sendJson(res, 401, { ok: false, error: "Invalid or expired pairing code." }, corsOrigin);
          return;
        }
        const entry = state.pairingCodes.get(matchedKey);
        state.pairingCodes.delete(matchedKey); // single-use
        markStudioHeartbeat(body.sessionId || entry.pairingId, body.placeName || "Paired Studio");
        sendPairingJson(res, 200, {
          ok: true,
          pairingId: entry.pairingId,
          sessionToken: config.sessionToken,
          placeName: state.studioSession.placeName,
        }, corsOrigin);
      } catch {
        sendJson(res, 400, { ok: false, error: "Malformed pairing request." }, corsOrigin);
      }
      return;
    }

    // Require Bearer token authentication on all ecosystem & mutation endpoints
    if (!isAuthorized(req)) {
      const code = config.sessionToken ? 401 : 503;
      const message = config.sessionToken
        ? "Valid Bearer NOVA_SESSION_TOKEN required."
        : "Server authentication is not configured. Set NOVA_SESSION_TOKEN in server environment.";
      sendJson(res, code, { ok: false, error: message }, corsOrigin);
      return;
    }

    try {
      // GET /api/roblox/plugin/status
      if (req.method === "GET" && pathname === "/api/roblox/plugin/status") {
        sendJson(res, 200, {
          connected: state.studioSession.connected,
          status: state.studioSession.connected ? "connected" : "idle",
          sessionId: state.studioSession.sessionId,
          placeName: state.studioSession.placeName,
          pendingCount: state.operationsQueue.length,
          lastSeen: state.studioSession.lastSeen || "Idle",
        }, corsOrigin);
        return;
      }

      // GET /api/roblox/plugin/pull
      if (req.method === "GET" && pathname === "/api/roblox/plugin/pull") {
        const sessionParam = url.searchParams.get("sessionId");
        const placeParam = url.searchParams.get("placeName");
        if (sessionParam || req.headers["x-nova-client"] === "roblox-studio-plugin") {
          markStudioHeartbeat(sessionParam, placeParam);
        }
        sendJson(res, 200, {
          ok: true,
          operations: state.operationsQueue,
          pendingCount: state.operationsQueue.length,
        }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/pair/create — Issue a short-lived single-use pairing code (auth required)
      if (req.method === "POST" && pathname === "/api/roblox/plugin/pair/create") {
        if (!config.sessionToken) {
          sendJson(res, 503, { ok: false, error: "Set NOVA_SESSION_TOKEN before creating pairing codes." }, corsOrigin);
          return;
        }
        const body = await readJsonBody(req, config.maxBodyBytes);
        const created = createPairingCode(body.createdBy || "nova-app");
        sendJson(res, 201, { ok: true, ...created }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/scripts/sync — Store hash-checked synced scripts from Roblox Studio
      if (req.method === "POST" && pathname === "/api/roblox/plugin/scripts/sync") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const projectId = sanitizeId(body.projectId || body.sessionId || "default-project");
        const placeName = sanitizeText(body.placeName || "Studio Place", 80);
        if (!Array.isArray(body.scripts)) {
          sendJson(res, 400, { ok: false, error: "scripts array is required." }, corsOrigin);
          return;
        }
        if (body.sessionId) markStudioHeartbeat(body.sessionId, placeName);
        if (!state.syncedScripts.has(projectId)) {
          state.syncedScripts.set(projectId, new Map());
        }
        const store = state.syncedScripts.get(projectId);
        let syncedCount = 0;
        let unchangedCount = 0;
        const nowIso = new Date().toISOString();
        for (const item of body.scripts.slice(0, 80)) {
          if (!item || typeof item !== "object" || typeof item.path !== "string") continue;
          const scriptPath = sanitizeText(item.path, 240);
          const hash = sanitizeText(String(item.hash || ""), 64);
          const existing = store.get(scriptPath);
          if (existing && hash && existing.hash === hash) {
            unchangedCount += 1;
            continue;
          }
          store.set(scriptPath, {
            path: scriptPath,
            name: sanitizeText(item.name || "Script", 80),
            className: sanitizeText(item.className || "Script", 32),
            lines: Math.max(0, Number(item.lines) || 0),
            bytes: Math.max(0, Number(item.bytes) || 0),
            hash,
            source: typeof item.source === "string" ? item.source.slice(0, 40_000) : "",
            syncedAt: nowIso,
          });
          syncedCount += 1;
        }
        const summaryNames = Array.from(store.values())
          .slice(0, 20)
          .map((s) => `${s.path} (${s.className}, ${s.lines}L)`)
          .join(", ");
        memory.updateProjectContext(projectId, {
          projectName: placeName,
          platform: "ROBLOX_STUDIO",
          contextSummary: summaryNames ? `Synced Studio scripts: ${summaryNames}` : undefined,
        });
        sendJson(res, 200, {
          ok: true,
          projectId,
          syncedCount,
          unchangedCount,
          totalScripts: store.size,
        }, corsOrigin);
        return;
      }

      // GET /api/roblox/plugin/scripts/:projectId — List synced Studio scripts
      const scriptsMatch = pathname.match(/^\/api\/roblox\/plugin\/scripts\/([A-Za-z0-9._-]{1,96})$/);
      if (req.method === "GET" && scriptsMatch) {
        const projectId = scriptsMatch[1];
        const store = state.syncedScripts.get(projectId);
        const list = store
          ? Array.from(store.values()).map(({ path: p, name, className, lines, bytes, hash, syncedAt }) => ({
              path: p,
              name,
              className,
              lines,
              bytes,
              hash,
              syncedAt,
            }))
          : [];
        sendJson(res, 200, { ok: true, projectId, total: list.length, scripts: list }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/sync
      if (req.method === "POST" && pathname === "/api/roblox/plugin/sync") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const projectId = sanitizeId(body.projectId || body.sessionId || "default-project");
        const placeName = sanitizeText(body.placeName || body.projectName || "Studio Place", 80);
        if (body.sessionId || body.explorer) {
          markStudioHeartbeat(body.sessionId, placeName);
        }
        memory.updateProjectContext(projectId, {
          projectName: placeName,
          platform: sanitizeText(body.platform || "ROBLOX_STUDIO", 40),
          contextSummary: sanitizeText(body.contextSummary || "", 6000),
          explorerSnapshot: body.explorer && typeof body.explorer === "object" ? body.explorer : undefined,
        });
        sendJson(res, 200, {
          ok: true,
          status: "synced",
          projectId,
          placeName,
          summary: `Synced project context for '${placeName}'.`,
        }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/push-artifact
      if (req.method === "POST" && pathname === "/api/roblox/plugin/push-artifact") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const action = sanitizeText(body.action, 48);
        if (!ALLOWED_STUDIO_ACTIONS.has(action)) {
          sendJson(res, 400, { ok: false, error: `Unsupported Studio action '${action}'.` }, corsOrigin);
          return;
        }
        const className = sanitizeText(body.className || "", 64);
        if (className && !ALLOWED_ROBLOX_CLASSES.has(className)) {
          sendJson(res, 400, { ok: false, error: `ClassName '${className}' is not in the Studio allowlist.` }, corsOrigin);
          return;
        }
        if (action === "delete_instance" && body.confirmDestructive !== true) {
          sendJson(res, 400, {
            ok: false,
            error: "Destructive delete_instance requires confirmDestructive: true.",
          }, corsOrigin);
          return;
        }

        const operation = {
          operationId: crypto.randomUUID(),
          projectId: sanitizeId(body.projectId || "default-project"),
          action,
          targetPath: sanitizeText(body.targetPath || "Workspace", 200),
          name: sanitizeText(body.name || "NovaArtifact", 100),
          newName: body.newName ? sanitizeText(body.newName, 100) : undefined,
          newParentPath: body.newParentPath ? sanitizeText(body.newParentPath, 200) : undefined,
          className: className || "Folder",
          properties: body.properties && typeof body.properties === "object" && !Array.isArray(body.properties)
            ? body.properties
            : undefined,
          attributes: body.attributes && typeof body.attributes === "object" && !Array.isArray(body.attributes)
            ? body.attributes
            : undefined,
          tags: Array.isArray(body.tags) ? body.tags.slice(0, 20).map((t) => sanitizeText(String(t), 64)).filter(Boolean) : undefined,
          key: body.key ? sanitizeText(body.key, 100) : undefined,
          value: body.value !== undefined ? body.value : undefined,
          tag: body.tag ? sanitizeText(body.tag, 64) : undefined,
          patch: body.patch && typeof body.patch === "object" && !Array.isArray(body.patch)
            ? {
                find: typeof body.patch.find === "string" ? body.patch.find.slice(0, 10_000) : "",
                replace: typeof body.patch.replace === "string" ? body.patch.replace.slice(0, 10_000) : "",
              }
            : undefined,
          propertyNames: Array.isArray(body.propertyNames)
            ? body.propertyNames.slice(0, 40).map((p) => sanitizeText(String(p), 64)).filter(Boolean)
            : undefined,
          children: Array.isArray(body.children) ? body.children.slice(0, 50) : undefined,
          operations: action === "batch_operations" && Array.isArray(body.operations)
            ? body.operations.slice(0, 25)
            : undefined,
          source: typeof body.source === "string" ? body.source.slice(0, 50_000) : undefined,
          confirmDestructive: body.confirmDestructive === true,
          origin: sanitizeText(body.origin || "nova-engine", 64),
          createdAt: new Date().toISOString(),
        };

        state.operationsQueue.push(operation);
        if (state.operationsQueue.length > 200) {
          state.operationsQueue.shift();
        }
        memory.appendMessage(operation.projectId, {
          role: "SYSTEM",
          mode: "STUDIO_BUILDER",
          content: `Queued Studio op ${operation.action} -> ${operation.targetPath}.${operation.name} (${operation.className}).`,
          tags: ["studio-queue", operation.action],
        });

        sendJson(res, 202, {
          ok: true,
          operationId: operation.operationId,
          pendingCount: state.operationsQueue.length,
          summary: `Queued '${operation.action}' for ${operation.targetPath}.${operation.name}.`,
        }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/ack
      if (req.method === "POST" && pathname === "/api/roblox/plugin/ack") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const operationId = sanitizeId(body.operationId, "", 128);
        if (!operationId) {
          sendJson(res, 400, { ok: false, error: "operationId is required." }, corsOrigin);
          return;
        }
        const idx = state.operationsQueue.findIndex((op) => op.operationId === operationId);
        const removed = idx >= 0 ? state.operationsQueue.splice(idx, 1)[0] : null;
        const record = {
          operationId,
          status: sanitizeText(body.status || "completed", 32),
          detail: sanitizeText(body.detail || "", 1000),
          errorCode: body.errorCode ? sanitizeText(String(body.errorCode), 48) : null,
          durationMs: Number.isFinite(Number(body.durationMs)) ? Math.max(0, Number(body.durationMs)) : null,
          failedProperties: Array.isArray(body.failedProperties) ? body.failedProperties.slice(0, 20) : null,
          action: removed?.action || "unknown",
          acknowledgedAt: new Date().toISOString(),
        };
        state.operationHistory.unshift(record);
        if (state.operationHistory.length > 200) {
          state.operationHistory.length = 200;
        }
        sendJson(res, 200, {
          ok: true,
          acknowledged: Boolean(removed),
          pendingCount: state.operationsQueue.length,
          record,
        }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/chat
      if (req.method === "POST" && pathname === "/api/roblox/plugin/chat") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const projectId = sanitizeId(body.projectId || "default-project");
        const message = sanitizeText(body.message || body.prompt || "", 8000);
        if (!message) {
          sendJson(res, 400, { ok: false, error: "message is required." }, corsOrigin);
          return;
        }
        if (typeof body.context === "string" && body.context.trim()) {
          memory.updateProjectContext(projectId, { contextSummary: body.context });
        }

        const route = routeRequest({
          prompt: message,
          requestedMode: sanitizeText(body.mode || "", 32),
          autoTrainAdapter: autoTrain,
        });
        memory.appendMessage(projectId, {
          role: "USER",
          mode: route.mode,
          content: message,
          tags: [sanitizeText(body.source || "client", 32)],
        });
        const contextWindow = memory.buildContextWindow(projectId, message);
        let websiteAnalysis = null;
        let combinedContext = contextWindow.promptBlock;
        const detectedUrl = body.fetchWebsite === false ? "" : extractFirstHttpsUrl(message);
        if (detectedUrl) {
          try {
            websiteAnalysis = await fetchAndAnalyzeWebsite(detectedUrl);
            const webBlock = `### WEBSITE_CONTEXT\nURL: ${websiteAnalysis.url}\nTitle: ${websiteAnalysis.title}\nDescription: ${websiteAnalysis.description}\nHeadings: ${websiteAnalysis.headings.join(" | ")}\nExcerpt: ${websiteAnalysis.textExcerpt.slice(0, 1800)}`;
            combinedContext = [combinedContext, webBlock].filter(Boolean).join("\n\n");
          } catch {
            // Non-fatal: continue normal reasoning without blocking chat.
          }
        }
        const result = await coreModel.generate({
          prompt: message,
          route,
          contextBlock: combinedContext,
          modality: websiteAnalysis ? "website" : body.modality || "",
          config,
        });
        memory.appendMessage(projectId, {
          role: "NOVA",
          mode: route.mode,
          content: result.reply,
          tags: [route.channel],
        });
        const capture = autoTrain.recordInteraction({
          projectId,
          prompt: message,
          response: result.reply,
          mode: route.mode,
          channel: route.channel,
          modality: websiteAnalysis ? "website" : body.modality || "",
          source: sanitizeText(body.source || "chat_auto", 32),
          tags: [route.channel],
        });

        sendJson(res, 200, {
          ok: true,
          projectId,
          reply: result.reply,
          provider: result.provider,
          modelId: result.modelId,
          qualityScore: result.qualityScore,
          ragHits: result.ragHits,
          websiteAnalysis,
          route,
          memoryStats: {
            totalMessages: contextWindow.totalMessages,
            compactedCount: contextWindow.compactedCount,
            estimatedTokens: contextWindow.estimatedTokens,
            tokenBudget: contextWindow.tokenBudget,
          },
          autoTrain: {
            recorded: capture.recorded,
            autoTrainTriggered: capture.autoTrainTriggered,
            adapterVersion: autoTrain.adapter.version,
            coreModelVersion: coreModel.version,
          },
        }, corsOrigin);
        return;
      }

      // POST /api/roblox/plugin/mcp/dispatch
      if (req.method === "POST" && pathname === "/api/roblox/plugin/mcp/dispatch") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const tool = sanitizeText(body.tool, 100);
        if (tool === "nova_studio_dispatch") {
          sendJson(res, 403, {
            ok: false,
            error: "Direct Roblox Studio mutations are disallowed over MCP. Use NOVA_CONNECT.server.lua.",
          }, corsOrigin);
          return;
        }
        if (!ALLOWED_MCP_TOOLS.has(tool)) {
          sendJson(res, 400, { ok: false, error: `Unsupported MCP tool '${tool}'.` }, corsOrigin);
          return;
        }
        const projectId = sanitizeId(body.projectId || "default-project");
        const args = body.arguments && typeof body.arguments === "object" && !Array.isArray(body.arguments)
          ? body.arguments
          : {};

        let result;
        if (tool === "nova_studio_telemetry_read") {
          result = {
            connected: state.studioSession.connected,
            placeName: state.studioSession.placeName,
            pendingCount: state.operationsQueue.length,
            recentAcks: state.operationHistory.slice(0, 5),
          };
        } else if (tool === "nova_project_sync") {
          const updated = memory.updateProjectContext(args.projectId || projectId, {
            contextSummary: sanitizeText(args.contextSummary || "", 6000),
          });
          result = {
            synced: true,
            projectId: updated.projectId,
            updatedAt: updated.updatedAt,
          };
        } else if (tool === "nova_prompt") {
          const route = routeRequest({
            prompt: args.prompt || "",
            requestedMode: args.mode || "DEEP_REASONING",
            autoTrainAdapter: autoTrain,
          });
          const contextWindow = memory.buildContextWindow(projectId, args.prompt || "");
          const replyObj = await coreModel.generate({
            prompt: args.prompt || "Provide an architecture overview.",
            route,
            contextBlock: contextWindow.promptBlock,
            config,
          });
          result = { ...replyObj, route };
        } else {
          const plan = buildExecutionPlan({
            goal: sanitizeText(args.goal || args.operation || `${tool} execution`, 2000),
            requestedMode: "MCP_ORCHESTRATOR",
          });
          result = {
            tool,
            status: "planned",
            summary: plan.reasoningSummary,
            steps: plan.steps,
          };
        }

        sendJson(res, 200, {
          ok: true,
          protocol: "mcp/2025-03",
          tool,
          projectId,
          result,
          summary: `Dispatched MCP tool '${tool}'.`,
        }, corsOrigin);
        return;
      }

      // POST /api/engine/route — Central Intelligence Router
      if (req.method === "POST" && pathname === "/api/engine/route") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const decision = routeRequest({
          prompt: body.prompt || body.message || "",
          requestedMode: body.mode || "",
          targetPlatform: body.targetPlatform || "",
          actionType: body.actionType || "",
          autoTrainAdapter: autoTrain,
        });
        sendJson(res, 200, { ok: true, route: decision }, corsOrigin);
        return;
      }

      // POST /api/engine/plan — Multi-Step Execution Planner
      if (req.method === "POST" && pathname === "/api/engine/plan") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const projectId = sanitizeId(body.projectId || "default-project");
        const contextWindow = memory.buildContextWindow(projectId, body.goal || "");
        const plan = buildExecutionPlan({
          goal: body.goal || "",
          projectContext: body.projectContext || contextWindow.promptBlock,
          requestedMode: body.mode || "",
        });
        sendJson(res, 200, { ok: true, projectId, plan }, corsOrigin);
        return;
      }

      // POST /api/engine/song — Structured Multi-Voice AI Song Generator
      if (req.method === "POST" && pathname === "/api/engine/song") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const prompt = sanitizeText(body.prompt || body.description || "Synthesizer theme", 240);
        const genre = sanitizeText(body.genre || "Synthwave", 64);
        const bpm = Math.min(Math.max(Number(body.bpm) || 120, 60), 200);

        const song = {
          title: sanitizeText(body.title || `Nova: ${prompt.slice(0, 32)}`, 64),
          genre,
          mood: sanitizeText(body.mood || "Energetic & Driving", 64),
          key: sanitizeText(body.key || "C Major", 32),
          bpm,
          chords: Array.isArray(body.chords) && body.chords.length > 0
            ? body.chords.slice(0, 8).map((c) => sanitizeText(String(c), 16))
            : ["Am", "F", "C", "G"],
          notes: Array.isArray(body.notes) && body.notes.length > 0
            ? body.notes.slice(0, 64).map((n) => ({
                note: sanitizeText(String(n.note || "C"), 8),
                durationSeconds: Math.min(Math.max(Number(n.durationSeconds) || 0.4, 0.05), 4.0),
                octave: Math.min(Math.max(Number(n.octave) || 4, 1), 7),
                voice: sanitizeText(String(n.voice || "melody"), 16),
                velocity: Math.min(Math.max(Number(n.velocity) || 0.8, 0.1), 1.0),
              }))
            : [
                { note: "A", octave: 4, durationSeconds: 0.5, voice: "melody", velocity: 0.9 },
                { note: "C", octave: 5, durationSeconds: 0.5, voice: "melody", velocity: 0.85 },
                { note: "E", octave: 5, durationSeconds: 0.75, voice: "melody", velocity: 0.9 },
                { note: "D", octave: 5, durationSeconds: 0.25, voice: "melody", velocity: 0.8 },
                { note: "C", octave: 5, durationSeconds: 0.5, voice: "melody", velocity: 0.85 },
                { note: "A", octave: 4, durationSeconds: 0.5, voice: "melody", velocity: 0.8 },
                { note: "A", octave: 2, durationSeconds: 1.0, voice: "bass", velocity: 0.85 },
                { note: "F", octave: 2, durationSeconds: 1.0, voice: "bass", velocity: 0.85 },
              ],
          lyrics: sanitizeText(
            body.lyrics ||
              `[Chorus]\nPowered by Nova Inc.\nDriving through the neon light\nCode and music harmonize tonight`,
            2000
          ),
        };

        const jsonStr = JSON.stringify(song);
        const b64 = Buffer.from(jsonStr, "utf8")
          .toString("base64")
          .replace(/\+/g, "-")
          .replace(/\//g, "_")
          .replace(/=+$/, "");
        const previewUrl = `https://bochazard.github.io/NovaAi/#song=${b64}`;

        sendJson(res, 200, { ok: true, song, previewUrl }, corsOrigin);
        return;
      }

      // POST /api/engine/analyze/image — Inspect image metadata & optionally run vision AI
      if (req.method === "POST" && pathname === "/api/engine/analyze/image") {
        const body = await readJsonBody(req, MAX_MEDIA_JSON_BYTES);
        const { buffer, embeddedMime } = decodeBase64Payload(body.base64Data);
        const analysis = inspectImageBuffer(buffer, body.mimeType || embeddedMime, body.filename || "");
        const prompt = sanitizeText(body.prompt || "Describe and analyze this image.", 2000);
        const aiDescription = await analyzeMediaWithGemini({
          buffer,
          mimeType: analysis.mimeType,
          prompt,
          config,
        });
        const reply = aiDescription || analysis.summary;
        autoTrain.recordInteraction({
          projectId: body.projectId || "default-project",
          prompt: `[image: ${analysis.filename}] ${prompt}`,
          response: reply,
          mode: "ARCHITECT",
          channel: "ENGINE_REASONING",
          modality: "image",
          source: "multimodal_image",
          tags: ["image", analysis.format],
        });
        sendJson(res, 200, {
          ok: true,
          analysis,
          aiProvider: aiDescription ? "gemini-server" : "nova-image-inspector",
          reply,
        }, corsOrigin);
        return;
      }

      // POST /api/engine/analyze/audio — Inspect music/audio metadata & optionally run audio AI
      if (req.method === "POST" && pathname === "/api/engine/analyze/audio") {
        const body = await readJsonBody(req, MAX_MEDIA_JSON_BYTES);
        const { buffer, embeddedMime } = decodeBase64Payload(body.base64Data);
        const analysis = inspectAudioBuffer(buffer, body.mimeType || embeddedMime, body.filename || "");
        const prompt = sanitizeText(
          body.prompt || "Analyze this music/audio clip: genre, mood, instruments, tempo, and key takeaways.",
          2000,
        );
        const aiDescription = await analyzeMediaWithGemini({
          buffer,
          mimeType: analysis.mimeType,
          prompt,
          config,
        });
        const reply = aiDescription || analysis.summary;
        autoTrain.recordInteraction({
          projectId: body.projectId || "default-project",
          prompt: `[audio: ${analysis.filename}] ${prompt}`,
          response: reply,
          mode: "ARCHITECT",
          channel: "ENGINE_REASONING",
          modality: "audio",
          source: "multimodal_audio",
          tags: ["audio", analysis.format],
        });
        sendJson(res, 200, {
          ok: true,
          analysis,
          aiProvider: aiDescription ? "gemini-server" : "nova-audio-inspector",
          reply,
        }, corsOrigin);
        return;
      }

      // POST /api/engine/analyze/website — SSRF-safe HTTPS website reader & AI analyzer
      if (req.method === "POST" && pathname === "/api/engine/analyze/website") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const targetUrl = sanitizeText(body.url || "", 1024);
        if (!targetUrl) {
          sendJson(res, 400, { ok: false, error: "url is required." }, corsOrigin);
          return;
        }
        const analysis = await fetchAndAnalyzeWebsite(targetUrl);
        const prompt = sanitizeText(body.prompt || `Summarize the website ${analysis.url}`, 2000);
        const webContext = [
          `URL: ${analysis.url}`,
          analysis.title ? `Title: ${analysis.title}` : "",
          analysis.description ? `Description: ${analysis.description}` : "",
          analysis.headings.length ? `Headings: ${analysis.headings.join(" | ")}` : "",
          analysis.keywords.length ? `Keywords: ${analysis.keywords.join(", ")}` : "",
          `Content excerpt: ${analysis.textExcerpt.slice(0, 2200)}`,
        ]
          .filter(Boolean)
          .join("\n");
        const route = routeRequest({ prompt, requestedMode: "ARCHITECT", autoTrainAdapter: autoTrain });
        const generated = await coreModel.generate({
          prompt: `${prompt}\n\nVerified website snapshot:\n${webContext}`,
          route,
          contextBlock: webContext,
          modality: "website",
          config,
          bypassCache: true,
        });
        autoTrain.recordInteraction({
          projectId: body.projectId || "default-project",
          prompt: `[website: ${analysis.url}] ${prompt}`,
          response: generated.reply && generated.provider !== "nova-core-local" ? generated.reply : analysis.summary,
          mode: route.mode,
          channel: "ENGINE_REASONING",
          modality: "website",
          source: "multimodal_website",
          tags: ["website"],
        });
        sendJson(res, 200, {
          ok: true,
          analysis,
          aiProvider: generated.provider,
          reply: generated.provider !== "nova-core-local" ? generated.reply : analysis.summary,
        }, corsOrigin);
        return;
      }

      // GET / POST /api/engine/memory/:projectId — Long-Context Memory Manager
      const memoryMatch = pathname.match(/^\/api\/engine\/memory\/([A-Za-z0-9._-]{1,96})$/);
      if (memoryMatch) {
        const projectId = memoryMatch[1];
        if (req.method === "GET") {
          const query = url.searchParams.get("q") || "";
          const summary = memory.getSummary(projectId);
          const window = query ? memory.buildContextWindow(projectId, query) : null;
          sendJson(res, 200, { ok: true, memory: summary, retrievedWindow: window }, corsOrigin);
          return;
        }
        if (req.method === "POST") {
          const body = await readJsonBody(req, config.maxBodyBytes);
          if (body.contextSummary || body.projectName || body.pinnedFact || body.explorerSnapshot) {
            memory.updateProjectContext(projectId, {
              projectName: body.projectName,
              platform: body.platform,
              contextSummary: body.contextSummary,
              pinnedFact: body.pinnedFact,
              explorerSnapshot: body.explorerSnapshot,
            });
          }
          if (typeof body.content === "string" && body.content.trim()) {
            memory.appendMessage(projectId, {
              role: body.role || "USER",
              mode: body.mode || "ARCHITECT",
              content: body.content,
              tags: body.tags,
            });
          }
          sendJson(res, 200, { ok: true, memory: memory.getSummary(projectId) }, corsOrigin);
          return;
        }
      }

      // GET /api/engine/model/status — NOVA Core Model & active provider configuration
      if (req.method === "GET" && pathname === "/api/engine/model/status") {
        sendJson(res, 200, {
          ok: true,
          model: coreModel.getStatus(),
          ensemble: {
            customModelConfigured: Boolean(config.customModelUrl),
            customModelName: config.customModelName,
            geminiServerConfigured: Boolean(config.geminiApiKey),
            localCoreReady: coreModel.getStatus().ready,
          },
          routerAdapterVersion: autoTrain.adapter.version,
        }, corsOrigin);
        return;
      }

      // POST /api/engine/model/generate — Direct inference via NOVA Core Model ensemble
      if (req.method === "POST" && pathname === "/api/engine/model/generate") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const prompt = sanitizeText(body.prompt || body.message || "", 8000);
        if (!prompt) {
          sendJson(res, 400, { ok: false, error: "prompt is required." }, corsOrigin);
          return;
        }
        const projectId = sanitizeId(body.projectId || "default-project");
        const route = routeRequest({
          prompt,
          requestedMode: sanitizeText(body.mode || "", 32),
          autoTrainAdapter: autoTrain,
        });
        const contextWindow = memory.buildContextWindow(projectId, prompt);
        let websiteAnalysis = null;
        let combinedContext = contextWindow.promptBlock;
        const detectedUrl = body.fetchWebsite === false ? "" : extractFirstHttpsUrl(prompt);
        if (detectedUrl) {
          try {
            websiteAnalysis = await fetchAndAnalyzeWebsite(detectedUrl);
            const webBlock = `### WEBSITE_CONTEXT\nURL: ${websiteAnalysis.url}\nTitle: ${websiteAnalysis.title}\nDescription: ${websiteAnalysis.description}\nHeadings: ${websiteAnalysis.headings.join(" | ")}\nExcerpt: ${websiteAnalysis.textExcerpt.slice(0, 1800)}`;
            combinedContext = [combinedContext, webBlock].filter(Boolean).join("\n\n");
          } catch {
            // Non-fatal fallback
          }
        }
        const generated = await coreModel.generate({
          prompt,
          route,
          contextBlock: combinedContext,
          modality: websiteAnalysis ? "website" : body.modality || "",
          config,
          bypassCache: body.bypassCache === true,
        });
        sendJson(res, 200, {
          ok: true,
          projectId,
          route,
          websiteAnalysis,
          ...generated,
        }, corsOrigin);
        return;
      }

      // POST /api/engine/model/stream — SSE streaming inference from NOVA Core Model ensemble
      if (req.method === "POST" && pathname === "/api/engine/model/stream") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const prompt = sanitizeText(body.prompt || body.message || "", 8000);
        if (!prompt) {
          sendJson(res, 400, { ok: false, error: "prompt is required." }, corsOrigin);
          return;
        }
        const projectId = sanitizeId(body.projectId || "default-project");
        const route = routeRequest({
          prompt,
          requestedMode: sanitizeText(body.mode || "", 32),
          autoTrainAdapter: autoTrain,
        });
        const contextWindow = memory.buildContextWindow(projectId, prompt);
        let websiteAnalysis = null;
        let combinedContext = contextWindow.promptBlock;
        const detectedUrl = body.fetchWebsite === false ? "" : extractFirstHttpsUrl(prompt);
        if (detectedUrl) {
          try {
            websiteAnalysis = await fetchAndAnalyzeWebsite(detectedUrl);
            const webBlock = `### WEBSITE_CONTEXT\nURL: ${websiteAnalysis.url}\nTitle: ${websiteAnalysis.title}\nDescription: ${websiteAnalysis.description}\nHeadings: ${websiteAnalysis.headings.join(" | ")}\nExcerpt: ${websiteAnalysis.textExcerpt.slice(0, 1800)}`;
            combinedContext = [combinedContext, webBlock].filter(Boolean).join("\n\n");
          } catch {
            // Non-fatal fallback
          }
        }
        const generated = await coreModel.generate({
          prompt,
          route,
          contextBlock: combinedContext,
          modality: websiteAnalysis ? "website" : body.modality || "",
          config,
          bypassCache: body.bypassCache === true,
        });

        const sseHeaders = {
          "Content-Type": "text/event-stream; charset=utf-8",
          "Cache-Control": "no-store",
          Connection: "keep-alive",
          "X-Content-Type-Options": "nosniff",
          "Referrer-Policy": "no-referrer",
        };
        if (corsOrigin) {
          sseHeaders["Access-Control-Allow-Origin"] = corsOrigin;
          sseHeaders["Vary"] = "Origin";
        }
        res.writeHead(200, sseHeaders);
        const words = String(generated.reply || "").split(/(\s+)/);
        const chunkSize = 8;
        for (let i = 0; i < words.length; i += chunkSize) {
          const delta = words.slice(i, i + chunkSize).join("");
          res.write(`event: delta\ndata: ${JSON.stringify({ delta })}\n\n`);
        }
        res.write(
          `event: done\ndata: ${JSON.stringify(
            redactSensitiveData({
              ok: true,
              provider: generated.provider,
              modelId: generated.modelId,
              qualityScore: generated.qualityScore,
              critique: generated.critique,
              ragHits: generated.ragHits,
              cacheHit: generated.cacheHit,
              latencyMs: generated.latencyMs,
              websiteAnalysis,
              route,
            }),
          )}\n\n`,
        );
        res.end();
        return;
      }

      // POST /api/engine/model/evaluate — Run structured retrieval benchmark (Top-1, Top-3, MRR)
      if (req.method === "POST" && pathname === "/api/engine/model/evaluate") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const samples = Array.isArray(body.samples) ? body.samples.slice(0, 100) : [];
        const benchmark = coreModel.evaluateBenchmark(samples);
        sendJson(res, 200, { ok: true, benchmark }, corsOrigin);
        return;
      }

      // POST /api/engine/model/rollback — Roll back NOVA Core Model to a previous checkpoint
      if (req.method === "POST" && pathname === "/api/engine/model/rollback") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const result = coreModel.rollback(body.version ?? null);
        sendJson(res, result.rolledBack ? 200 : 409, { ok: result.rolledBack, ...result }, corsOrigin);
        return;
      }

      // GET /api/engine/autotrain/status — Auto-Train status, adapter metrics & recent runs
      if (req.method === "GET" && pathname === "/api/engine/autotrain/status") {
        sendJson(res, 200, { ok: true, autoTrain: autoTrain.getStatus() }, corsOrigin);
        return;
      }

      // POST /api/engine/autotrain/config — Toggle auto-train, adjust threshold & scheduler
      if (req.method === "POST" && pathname === "/api/engine/autotrain/config") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const updated = autoTrain.updateConfig(body);
        if (body.intervalMs !== undefined) {
          const intervalMs = Number(body.intervalMs) || 0;
          if (intervalMs >= 10_000) {
            autoTrain.startScheduler(intervalMs);
          } else {
            autoTrain.stopScheduler();
          }
        }
        sendJson(res, 200, {
          ok: true,
          config: updated,
          schedulerActive: Boolean(autoTrain.schedulerTimer),
        }, corsOrigin);
        return;
      }

      // POST /api/engine/autotrain/feedback — Log labeled sample or user correction
      if (req.method === "POST" && pathname === "/api/engine/autotrain/feedback") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const result = autoTrain.recordInteraction({
          projectId: body.projectId || "default-project",
          prompt: body.prompt || body.message || "",
          response: body.response || body.output || "",
          correctedResponse: body.correctedResponse || body.correction || "",
          rejectedResponse: body.rejectedResponse || "",
          mode: body.mode || "ARCHITECT",
          channel: body.channel || "ENGINE_REASONING",
          modality: body.modality || "",
          rating: Number(body.rating) || 0,
          source: "user_feedback",
          tags: body.tags,
        });
        if (!result.recorded) {
          sendJson(res, 400, { ok: false, error: result.reason }, corsOrigin);
          return;
        }
        sendJson(res, 201, { ok: true, ...result }, corsOrigin);
        return;
      }

      // GET /api/engine/autotrain/queue — Active-learning review queue ranked by uncertainty
      if (req.method === "GET" && pathname === "/api/engine/autotrain/queue") {
        const limit = Number.parseInt(url.searchParams.get("limit") || "15", 10) || 15;
        sendJson(res, 200, {
          ok: true,
          queue: autoTrain.getActiveLearningQueue(limit),
          driftAlert: autoTrain.driftAlert,
        }, corsOrigin);
        return;
      }

      // POST /api/engine/autotrain/run & /full-cycle — Train Router Adapter + NOVA Core Model + snapshot JSONL
      if (req.method === "POST" && (pathname === "/api/engine/autotrain/run" || pathname === "/api/engine/autotrain/full-cycle")) {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const run = autoTrain.runTrainingCycle({
          trigger: pathname.endsWith("/full-cycle") ? "full_cycle_api" : "manual_api",
          forcePromote: body.forcePromote === true,
        });
        sendJson(res, 200, { ok: true, run, status: autoTrain.getStatus() }, corsOrigin);
        return;
      }

      // POST /api/engine/build/scaffold — Generate lint-checked multi-file build blueprint
      if (req.method === "POST" && pathname === "/api/engine/build/scaffold") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const prompt = sanitizeText(body.prompt || body.goal || "", 2000);
        if (!prompt) {
          sendJson(res, 400, { ok: false, error: "prompt is required." }, corsOrigin);
          return;
        }
        const blueprint = scaffoldBuildBlueprint({
          prompt,
          target: sanitizeText(body.target || "auto", 48),
        });
        const markdown = formatBlueprintMarkdown(blueprint);
        autoTrain.recordInteraction({
          projectId: body.projectId || "default-project",
          prompt,
          response: markdown.slice(0, 3600),
          mode: blueprint.platform === "ROBLOX_STUDIO" ? "STUDIO_BUILDER" : "MCP_ORCHESTRATOR",
          channel: blueprint.platform === "ROBLOX_STUDIO" ? "STUDIO_PLUGIN" : "MCP_PROTOCOL",
          source: "builder_scaffold",
          tags: ["builder", "scaffold"],
        });
        sendJson(res, 200, { ok: true, blueprint, reply: markdown }, corsOrigin);
        return;
      }

      // POST /api/engine/build/lint — Static code analyzer, security critic & auto-fixer
      if (req.method === "POST" && pathname === "/api/engine/build/lint") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const code = typeof body.code === "string" ? body.code.slice(0, 64_000) : "";
        if (!code.trim()) {
          sendJson(res, 400, { ok: false, error: "code is required." }, corsOrigin);
          return;
        }
        const report = analyzeAndLintCode({
          code,
          language: sanitizeText(body.language || "", 24),
        });
        sendJson(res, 200, { ok: true, report }, corsOrigin);
        return;
      }

      // POST /api/engine/build/diff — Surgical unified line diff generator
      if (req.method === "POST" && pathname === "/api/engine/build/diff") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const diff = buildDiffPatch({
          original: typeof body.original === "string" ? body.original.slice(0, 64_000) : "",
          modified: typeof body.modified === "string" ? body.modified.slice(0, 64_000) : "",
          filename: sanitizeText(body.filename || "script.luau", 80),
        });
        sendJson(res, 200, { ok: true, diff }, corsOrigin);
        return;
      }

      // GET /api/engine/autotrain/curriculum — Inspect missing/weak builder skills
      if (req.method === "GET" && pathname === "/api/engine/autotrain/curriculum") {
        sendJson(res, 200, { ok: true, curriculum: autoTrain.getCurriculumGaps() }, corsOrigin);
        return;
      }

      // POST /api/engine/autotrain/seed-builder — Seed verified builder curriculum & train
      if (req.method === "POST" && pathname === "/api/engine/autotrain/seed-builder") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const result = autoTrain.seedBuilderCurriculum({
          triggerTrain: body.triggerTrain !== false,
          forcePromote: body.forcePromote === true,
        });
        sendJson(res, 200, { ok: true, ...result, status: autoTrain.getStatus() }, corsOrigin);
        return;
      }

      // POST /api/engine/autotrain/rollback — Restore previous adapter + core model checkpoint
      if (req.method === "POST" && pathname === "/api/engine/autotrain/rollback") {
        const body = await readJsonBody(req, config.maxBodyBytes);
        const result = autoTrain.rollback({ includeCoreModel: body.includeCoreModel !== false });
        sendJson(res, result.rolledBack ? 200 : 409, { ok: result.rolledBack, ...result, status: autoTrain.getStatus() }, corsOrigin);
        return;
      }

      // GET /api/engine/autotrain/export?format=messages|alpaca|gemini|dpo — Export scrubbed JSONL dataset
      if (req.method === "GET" && pathname === "/api/engine/autotrain/export") {
        const format = (url.searchParams.get("format") || "messages").toLowerCase();
        const exported = autoTrain.exportDataset(format);
        const headers = {
          "Content-Type": "application/x-ndjson; charset=utf-8",
          "Content-Length": Buffer.byteLength(exported.jsonl, "utf8"),
          "Content-Disposition": `attachment; filename="nova-autotrain-${exported.format}.jsonl"`,
          "X-Content-Type-Options": "nosniff",
          "Referrer-Policy": "no-referrer",
          "Cache-Control": "no-store",
          "X-Nova-Dataset-Count": String(exported.count),
        };
        if (corsOrigin) {
          headers["Access-Control-Allow-Origin"] = corsOrigin;
          headers["Vary"] = "Origin";
        }
        res.writeHead(200, headers);
        res.end(exported.jsonl);
        return;
      }

      sendJson(res, 404, { ok: false, error: "Endpoint not found." }, corsOrigin);
    } catch (err) {
      const status = Number.isInteger(err?.statusCode) ? err.statusCode : 400;
      sendJson(res, status, {
        ok: false,
        error: status >= 500 ? "Internal engine error." : sanitizeText(err?.message || "Invalid request.", 240),
      }, corsOrigin);
    }
  });

  server.on("close", () => {
    autoTrain.stopScheduler();
  });

  return { server, config, memory, coreModel, autoTrain, state };
}

const isEntryPoint = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isEntryPoint) {
  const { server, config } = createNovaServer();
  server.listen(config.port, config.host, () => {
    console.log(`${config.engineName} v${config.version} listening on http://${config.host}:${config.port}`);
  });
}
