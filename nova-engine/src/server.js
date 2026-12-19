import crypto from "node:crypto";
import http from "node:http";
import { pathToFileURL } from "node:url";
import { loadConfig } from "./config.js";
import { LongContextMemoryManager } from "./memory.js";
import { buildExecutionPlan } from "./planner.js";
import { generateEngineReply, MODEL_ROUTING_TABLE, routeRequest } from "./router.js";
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
  const checkRateLimit = createRateLimiter(config.rateWindowMs, config.rateMaxRequests);

  const state = {
    studioSession: {
      connected: false,
      sessionId: "idle",
      placeName: "Studio Polling Idle",
      lastSeen: null,
    },
    operationsQueue: [],
    operationHistory: [],
  };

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
          "/api/roblox/plugin/status",
          "/api/roblox/plugin/pull",
          "/api/roblox/plugin/sync",
          "/api/roblox/plugin/chat",
          "/api/roblox/plugin/push-artifact",
          "/api/roblox/plugin/ack",
          "/api/roblox/plugin/mcp/dispatch",
          "/api/engine/route",
          "/api/engine/plan",
          "/api/engine/song",
          "/api/engine/memory/:projectId",
        ],
      }, corsOrigin);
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
        });
        memory.appendMessage(projectId, {
          role: "USER",
          mode: route.mode,
          content: message,
          tags: [sanitizeText(body.source || "client", 32)],
        });
        const contextWindow = memory.buildContextWindow(projectId, message);
        const result = await generateEngineReply({
          prompt: message,
          route,
          contextBlock: contextWindow.promptBlock,
          config,
        });
        memory.appendMessage(projectId, {
          role: "NOVA",
          mode: route.mode,
          content: result.reply,
          tags: [route.channel],
        });

        sendJson(res, 200, {
          ok: true,
          projectId,
          reply: result.reply,
          provider: result.provider,
          route,
          memoryStats: {
            totalMessages: contextWindow.totalMessages,
            compactedCount: contextWindow.compactedCount,
            estimatedTokens: contextWindow.estimatedTokens,
            tokenBudget: contextWindow.tokenBudget,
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
          const route = routeRequest({ prompt: args.prompt || "", requestedMode: args.mode || "DEEP_REASONING" });
          const contextWindow = memory.buildContextWindow(projectId, args.prompt || "");
          const replyObj = await generateEngineReply({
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

      sendJson(res, 404, { ok: false, error: "Endpoint not found." }, corsOrigin);
    } catch (err) {
      const status = Number.isInteger(err?.statusCode) ? err.statusCode : 400;
      sendJson(res, status, {
        ok: false,
        error: status >= 500 ? "Internal engine error." : sanitizeText(err?.message || "Invalid request.", 240),
      }, corsOrigin);
    }
  });

  return { server, config, memory, state };
}

const isEntryPoint = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isEntryPoint) {
  const { server, config } = createNovaServer();
  server.listen(config.port, config.host, () => {
    console.log(`${config.engineName} v${config.version} listening on http://${config.host}:${config.port}`);
  });
}
