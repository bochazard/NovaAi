import assert from "node:assert/strict";
import { afterEach, test } from "node:test";
import { LongContextMemoryManager, estimateTokens } from "../src/memory.js";
import { buildExecutionPlan } from "../src/planner.js";
import { routeRequest } from "../src/router.js";
import { redactSensitiveData, validateExternalHttpsUrl, verifyBearerToken } from "../src/security.js";
import { createNovaServer } from "../src/server.js";

const TEST_TOKEN = "test-nova-session-token-987654";
const activeServers = [];

async function startTestServer(envOverrides = {}) {
  const ctx = createNovaServer({
    NOVA_SESSION_TOKEN: TEST_TOKEN,
    NOVA_ALLOWED_ORIGINS: "https://bochazard.github.io",
    ...envOverrides,
  });
  await new Promise((resolve) => ctx.server.listen(0, "127.0.0.1", resolve));
  const address = ctx.server.address();
  const baseUrl = `http://127.0.0.1:${address.port}`;
  activeServers.push(ctx.server);
  return { ...ctx, baseUrl };
}

afterEach(async () => {
  while (activeServers.length > 0) {
    const srv = activeServers.pop();
    await new Promise((resolve) => srv.close(resolve));
  }
});

test("central router enforces Studio vs MCP channel isolation on gemini-helium", () => {
  const studio = routeRequest({
    prompt: "Create a ServerScriptService script and PointLight in Roblox Studio Workspace",
  });
  assert.equal(studio.channel, "STUDIO_PLUGIN");
  assert.equal(studio.mode, "STUDIO_BUILDER");
  assert.equal(studio.modelId, "gemini-helium");
  assert.equal(studio.mcpToolName, "");

  const mcp = routeRequest({
    prompt: "Audit my backend API schema and refactor the repository via MCP",
  });
  assert.equal(mcp.channel, "MCP_PROTOCOL");
  assert.equal(mcp.mode, "MCP_ORCHESTRATOR");
  assert.equal(mcp.modelId, "gemini-helium");
  assert.equal(mcp.mcpToolName, "nova_api_orchestrate");

  const math = routeRequest({
    prompt: "Prove the asymptotic complexity of Dijkstra with a Fibonacci heap",
  });
  assert.equal(math.mode, "DEEP_REASONING");
  assert.equal(math.modelId, "gemini-helium");
  assert.equal(math.thinkingLevel, "MINIMAL");

  const patchRoute = routeRequest({ prompt: "Update helper", actionType: "patch_script" });
  assert.equal(patchRoute.channel, "STUDIO_PLUGIN");
  assert.equal(patchRoute.resolvedAction, "patch_script");

  const inspectRoute = routeRequest({ prompt: "Check tree", actionType: "inspect_instance" });
  assert.equal(inspectRoute.channel, "STUDIO_PLUGIN");
  assert.equal(inspectRoute.resolvedAction, "inspect_instance");
});

test("execution planner emits ordered Studio steps and gates destructive deletion", () => {
  const plan = buildExecutionPlan({
    goal: "Build a glowing neon HUD shop ScreenGui in Roblox Studio and delete old draft",
  });
  assert.equal(plan.route.channel, "STUDIO_PLUGIN");
  assert.ok(plan.steps.length >= 4);
  const deleteStep = plan.steps.find((s) => s.actionType === "delete_instance");
  assert.ok(deleteStep, "Expected destructive delete step");
  assert.equal(deleteStep.requiresConfirmation, true);
  assert.ok(plan.steps.some((s) => s.actionType === "create_instance" && s.targetPath === "StarterGui"));
});

test("long-context memory compacts older turns into rolling summary and retrieves relevant history", () => {
  const memory = new LongContextMemoryManager({ maxContextTokens: 450, maxMessagesPerProject: 6 });
  memory.updateProjectContext("proj-alpha", {
    projectName: "GuardianIsland",
    pinnedFact: "Always use ChangeHistoryService for Studio mutations.",
  });

  memory.appendMessage("proj-alpha", {
    role: "USER",
    content: "Implement EggSpawnController using ReplicatedStorage RemoteEvent for dragon eggs",
  });

  for (let i = 0; i < 8; i++) {
    memory.appendMessage("proj-alpha", {
      role: i % 2 === 0 ? "USER" : "NOVA",
      content: `Turn ${i}: adjusting lighting brightness, anchor properties, and courtyard pillar spacing ${"x".repeat(120)}`,
    });
  }

  const summary = memory.getSummary("proj-alpha");
  assert.ok(summary.compactedCount > 0, "Expected automatic rolling compaction");
  assert.ok(summary.rollingSummary.length > 0, "Expected non-empty rolling summary");

  assert.equal(memory.appendMessage("proj-alpha", { role: "USER", content: "   " }), null);

  const window = memory.buildContextWindow("proj-alpha", "dragon eggs RemoteEvent");
  assert.ok(window.estimatedTokens <= window.tokenBudget);
  assert.ok(window.sections.every((s) => estimateTokens(s.content) <= window.tokenBudget));
  assert.ok(window.promptBlock.includes("ChangeHistoryService"));
  assert.ok(window.promptBlock.includes("ROLLING_MEMORY_SUMMARY"));
});

test("security helpers verify tokens, block private URLs, and redact sensitive keys", () => {
  assert.equal(verifyBearerToken(`Bearer ${TEST_TOKEN}`, TEST_TOKEN), true);
  assert.equal(verifyBearerToken("Bearer wrong", TEST_TOKEN), false);
  assert.equal(verifyBearerToken("", TEST_TOKEN), false);

  assert.equal(validateExternalHttpsUrl("https://api.example.com/v1"), "https://api.example.com/v1");
  assert.throws(() => validateExternalHttpsUrl("http://api.example.com"));
  assert.throws(() => validateExternalHttpsUrl("https://127.0.0.1/internal"));
  assert.throws(() => validateExternalHttpsUrl("https://localhost./internal"));
  assert.throws(() => validateExternalHttpsUrl("https://[::1]/internal"));
  assert.throws(() => validateExternalHttpsUrl("https://[fd00::1]/internal"));
  assert.throws(() => validateExternalHttpsUrl("https://[fe80::1]/internal"));
  assert.throws(() => validateExternalHttpsUrl("https://user:pass@api.example.com"));

  const redacted = redactSensitiveData({ ok: true, apiKey: "abc", nested: { sessionToken: "xyz", status: "ok" } });
  assert.equal(redacted.apiKey, "[REDACTED]");
  assert.equal(redacted.nested.sessionToken, "[REDACTED]");
  assert.equal(redacted.nested.status, "ok");
});

test("HTTP API serves manifest, enforces auth, handles Studio queue lifecycle, MCP isolation, and engine routes", async () => {
  const { baseUrl } = await startTestServer();
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
    Origin: "https://bochazard.github.io",
  };

  // Public health & manifest
  const health = await fetch(`${baseUrl}/healthz`);
  assert.equal(health.status, 200);
  const manifestRes = await fetch(`${baseUrl}/api/plugin/manifest`);
  assert.equal(manifestRes.status, 200);
  const manifest = await manifestRes.json();
  assert.equal(manifest.engine, "nova-engine");
  assert.ok(manifest.supportedActions.includes("create_or_update_script"));

  // Unauthenticated access blocked
  const unauth = await fetch(`${baseUrl}/api/roblox/plugin/status`);
  assert.equal(unauth.status, 401);

  // Sync context
  const syncRes = await fetch(`${baseUrl}/api/roblox/plugin/sync`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "nova-place",
      sessionId: "sess-01",
      placeName: "GuardianIsland",
      contextSummary: "Core egg hatch loop and violet HUD.",
      explorer: { services: ["Workspace", "StarterGui"] },
    }),
  });
  assert.equal(syncRes.status, 200);

  // Reject unconfirmed destructive delete
  const badDelete = await fetch(`${baseUrl}/api/roblox/plugin/push-artifact`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "nova-place",
      action: "delete_instance",
      targetPath: "Workspace",
      name: "OldPart",
    }),
  });
  assert.equal(badDelete.status, 400);

  // Push safe script artifact -> pull -> ack
  const pushRes = await fetch(`${baseUrl}/api/roblox/plugin/push-artifact`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "nova-place",
      action: "create_or_update_script",
      targetPath: "ServerScriptService",
      name: "NovaServerSystem",
      className: "Script",
      source: "print('ready')",
    }),
  });
  assert.equal(pushRes.status, 202);
  const pushed = await pushRes.json();
  assert.ok(pushed.operationId);

  const pullRes = await fetch(`${baseUrl}/api/roblox/plugin/pull?sessionId=sess-01&placeName=GuardianIsland`, {
    headers: authHeaders,
  });
  assert.equal(pullRes.status, 200);
  const pulled = await pullRes.json();
  assert.equal(pulled.pendingCount, 1);

  const ackRes = await fetch(`${baseUrl}/api/roblox/plugin/ack`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ operationId: pushed.operationId, status: "OK", detail: "Applied via ChangeHistoryService" }),
  });
  assert.equal(ackRes.status, 200);
  const acked = await ackRes.json();
  assert.equal(acked.acknowledged, true);
  assert.equal(acked.pendingCount, 0);

  // Status reflects active Studio session
  const statusRes = await fetch(`${baseUrl}/api/roblox/plugin/status`, { headers: authHeaders });
  const status = await statusRes.json();
  assert.equal(status.connected, true);
  assert.equal(status.placeName, "GuardianIsland");
  assert.equal(statusRes.headers.get("access-control-allow-origin"), "https://bochazard.github.io");

  // Chat endpoint stores long-context memory
  const chatRes = await fetch(`${baseUrl}/api/roblox/plugin/chat`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ projectId: "nova-place", message: "Design a violet ScreenGui shop in Studio" }),
  });
  assert.equal(chatRes.status, 200);
  const chat = await chatRes.json();
  assert.equal(chat.route.channel, "STUDIO_PLUGIN");
  assert.ok(chat.reply.includes("gemini-helium"));

  // MCP rejects direct Studio mutation tool
  const blockedMcp = await fetch(`${baseUrl}/api/roblox/plugin/mcp/dispatch`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ tool: "nova_studio_dispatch", arguments: {} }),
  });
  assert.equal(blockedMcp.status, 403);

  // MCP allows telemetry read
  const okMcp = await fetch(`${baseUrl}/api/roblox/plugin/mcp/dispatch`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ tool: "nova_studio_telemetry_read", arguments: { includeQueue: true } }),
  });
  assert.equal(okMcp.status, 200);
  const okMcpJson = await okMcp.json();
  assert.equal(okMcpJson.result.placeName, "GuardianIsland");

  // Engine router, planner, and memory endpoints
  const planRes = await fetch(`${baseUrl}/api/engine/plan`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ projectId: "nova-place", goal: "Refactor API middleware and run verification tests" }),
  });
  assert.equal(planRes.status, 200);
  const planJson = await planRes.json();
  assert.equal(planJson.plan.route.channel, "MCP_PROTOCOL");

  const memRes = await fetch(`${baseUrl}/api/engine/memory/nova-place?q=violet`, { headers: authHeaders });
  assert.equal(memRes.status, 200);
  const memJson = await memRes.json();
  assert.ok(memJson.memory.messageCount >= 2);
  assert.ok(memJson.retrievedWindow.promptBlock.includes("violet"));

  // v2.0.0 Studio manipulation actions: patch_script & batch_operations
  assert.ok(manifest.supportedActions.includes("patch_script"));
  assert.ok(manifest.supportedActions.includes("clone_instance"));
  assert.ok(manifest.supportedActions.includes("inspect_instance"));
  assert.ok(manifest.supportedActions.includes("batch_operations"));

  const patchPush = await fetch(`${baseUrl}/api/roblox/plugin/push-artifact`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "nova-place",
      action: "patch_script",
      targetPath: "ServerScriptService.NovaServerSystem",
      patch: { find: "ready", replace: "online" },
      tags: ["NovaManaged"],
    }),
  });
  assert.equal(patchPush.status, 202);
  const patchPulled = await (await fetch(`${baseUrl}/api/roblox/plugin/pull?sessionId=sess-01`, { headers: authHeaders })).json();
  const patchOp = patchPulled.operations.find((op) => op.action === "patch_script");
  assert.ok(patchOp);
  assert.equal(patchOp.patch.find, "ready");
  assert.equal(patchOp.patch.replace, "online");
  assert.deepEqual(patchOp.tags, ["NovaManaged"]);
});

test("POST /api/engine/song generates multi-voice song spec and valid web preview URL", async () => {
  const { baseUrl } = await startTestServer();
  const res = await fetch(`${baseUrl}/api/engine/song`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${TEST_TOKEN}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      prompt: "neon pulse synthwave adventure",
      genre: "Synthwave",
      bpm: 124,
    }),
  });
  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(data.ok, true);
  assert.equal(data.song.genre, "Synthwave");
  assert.equal(data.song.bpm, 124);
  assert.ok(Array.isArray(data.song.chords));
  assert.ok(data.song.notes.length > 0);
  assert.ok(data.previewUrl.startsWith("https://bochazard.github.io/NovaAi/#song="));
});

