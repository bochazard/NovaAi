import assert from "node:assert/strict";
import { afterEach, test } from "node:test";
import { analyzeAndLintCode, buildDiffPatch, scaffoldBuildBlueprint } from "../src/builder.js";
import { LongContextMemoryManager, estimateTokens } from "../src/memory.js";
import { fetchAndAnalyzeWebsite, parseWebsiteHtml } from "../src/multimodal.js";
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

test("NovaAutoTrainEngine scrubs secrets, auto-trains on threshold, improves routing, and exports JSONL", async () => {
  const { baseUrl } = await startTestServer({
    NOVA_AUTOTRAIN_ENABLED: "true",
    NOVA_AUTOTRAIN_THRESHOLD: "4",
    NOVA_AUTOTRAIN_MIN_QUALITY: "0.5",
  });
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Unauthenticated access must fail closed.
  const unauthRes = await fetch(`${baseUrl}/api/engine/autotrain/status`);
  assert.equal(unauthRes.status, 401);

  const feedbackSamples = [
    {
      prompt: "Create a vibrant sunset soundtrack with warm synth pads",
      response: "Sure, composing a chill synthwave track with chords Am F C G.",
      mode: "ARCHITECT",
      rating: 1,
    },
    {
      prompt: "Compose a dreamy midnight melody with soft piano chords",
      response: "Composing a soft piano arrangement using email admin@example.com and token sk-test1234567890abcdef",
      mode: "ARCHITECT",
      rating: 1,
    },
    {
      prompt: "Write a custom glowing particle aura module for neon wings",
      response: "local aura = Instance.new('ParticleEmitter') -- attaches glow to character wings.",
      mode: "STUDIO_BUILDER",
      rating: 1,
    },
    {
      prompt: "Build a glowing shield aura effect for player wings",
      response: "local shield = Instance.new('Highlight') -- renders purple neon aura around wings.",
      mode: "STUDIO_BUILDER",
      rating: 1,
    },
  ];

  let lastResult = null;
  for (const sample of feedbackSamples) {
    const res = await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify(sample),
    });
    assert.equal(res.status, 201);
    lastResult = await res.json();
  }

  // 4th approved sample reaches threshold=4 and automatically triggers training.
  assert.equal(lastResult.autoTrainTriggered, true);
  assert.equal(lastResult.run.promoted, true);
  assert.equal(lastResult.run.version, 1);

  // Router should now leverage the trained adapter for a prompt without hardcoded keywords.
  const routeRes = await fetch(`${baseUrl}/api/engine/route`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Add a glowing aura for neon wings" }),
  });
  assert.equal(routeRes.status, 200);
  const routeData = await routeRes.json();
  assert.equal(routeData.route.adapterVersion, 1);
  assert.equal(routeData.route.mode, "STUDIO_BUILDER");

  // Status reflects promoted adapter.
  const statusRes = await fetch(`${baseUrl}/api/engine/autotrain/status`, { headers: authHeaders });
  assert.equal(statusRes.status, 200);
  const statusData = await statusRes.json();
  assert.equal(statusData.autoTrain.adapter.ready, true);
  assert.equal(statusData.autoTrain.samples.approved, 4);

  // Exported JSONL must contain no leaked secrets or emails.
  const exportRes = await fetch(`${baseUrl}/api/engine/autotrain/export?format=messages`, {
    headers: authHeaders,
  });
  assert.equal(exportRes.status, 200);
  assert.equal(exportRes.headers.get("x-nova-dataset-count"), "4");
  const jsonl = await exportRes.text();
  assert.ok(!jsonl.includes("sk-test1234567890abcdef"));
  assert.ok(!jsonl.includes("admin@example.com"));
  assert.ok(jsonl.includes("[REDACTED]"));
  const lines = jsonl.trim().split("\n");
  assert.equal(lines.length, 4);
  const firstRow = JSON.parse(lines[0]);
  assert.equal(firstRow.messages.length, 3);
});

test("NovaCoreModel ensemble trains via full-cycle, serves RAG replies, and toggles background scheduler", async () => {
  const { baseUrl } = await startTestServer({
    NOVA_AUTOTRAIN_ENABLED: "true",
    NOVA_AUTOTRAIN_THRESHOLD: "50",
    NOVA_AUTOTRAIN_MIN_QUALITY: "0.5",
  });
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Model status requires Bearer auth.
  const unauthStatus = await fetch(`${baseUrl}/api/engine/model/status`);
  assert.equal(unauthStatus.status, 401);

  const initialStatusRes = await fetch(`${baseUrl}/api/engine/model/status`, { headers: authHeaders });
  assert.equal(initialStatusRes.status, 200);
  const initialStatus = await initialStatusRes.json();
  assert.equal(initialStatus.model.modelName, "nova-core-local");
  assert.equal(initialStatus.model.ready, false);
  assert.equal(initialStatus.ensemble.customModelConfigured, false);
  assert.equal(initialStatus.ensemble.geminiServerConfigured, false);

  // Feed curated examples & correction.
  const samples = [
    {
      prompt: "How do I create a purple crystal portal script in Roblox Studio",
      response: "local portal = Instance.new('Part') portal.Color = Color3.fromRGB(147, 51, 234) portal.Material = Enum.Material.Neon",
      mode: "STUDIO_BUILDER",
      rating: 1,
    },
    {
      prompt: "Generate a calm space lo-fi soundtrack loop",
      response: "Use 82 BPM in A minor with warm analog pads and soft vinyl percussion.",
      mode: "ARCHITECT",
      rating: 1,
    },
    {
      prompt: "Fix datastore retry backoff error in Lua",
      correctedResponse: "Wrap DataStore GetAsync inside pcall with exponential backoff up to 3 attempts.",
      mode: "STUDIO_BUILDER",
      rating: 1,
    },
  ];
  for (const sample of samples) {
    const res = await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify(sample),
    });
    assert.equal(res.status, 201);
  }

  // Trigger full training cycle for both router adapter and NovaCoreModel.
  const cycleRes = await fetch(`${baseUrl}/api/engine/autotrain/full-cycle`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({}),
  });
  assert.equal(cycleRes.status, 200);
  const cycleData = await cycleRes.json();
  assert.equal(cycleData.run.promoted, true);
  assert.equal(cycleData.run.coreModel.promoted, true);
  assert.ok(cycleData.run.coreModel.version >= 1);
  assert.equal(cycleData.status.coreModel.ready, true);

  // Model generate endpoint retrieves learned RAG reply with quality score.
  const genRes = await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "nova-place",
      prompt: "Create a purple crystal portal script in Roblox Studio",
    }),
  });
  assert.equal(genRes.status, 200);
  const genData = await genRes.json();
  assert.equal(genData.provider, "nova-core-rag");
  assert.ok(genData.ragHits >= 1);
  assert.ok(genData.reply.includes("Color3.fromRGB(147, 51, 234)"));
  assert.ok(genData.qualityScore > 0.5);

  // MCP nova_prompt also routes through coreModel without error.
  const mcpPromptRes = await fetch(`${baseUrl}/api/roblox/plugin/mcp/dispatch`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      tool: "nova_prompt",
      arguments: { prompt: "Fix datastore retry backoff error in Lua" },
    }),
  });
  assert.equal(mcpPromptRes.status, 200);
  const mcpPromptData = await mcpPromptRes.json();
  assert.equal(mcpPromptData.result.provider, "nova-core-rag");

  // Scheduler start & stop via config endpoint.
  const startSchedRes = await fetch(`${baseUrl}/api/engine/autotrain/config`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ intervalMs: 60000 }),
  });
  assert.equal(startSchedRes.status, 200);
  const startSched = await startSchedRes.json();
  assert.equal(startSched.schedulerActive, true);

  const stopSchedRes = await fetch(`${baseUrl}/api/engine/autotrain/config`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ intervalMs: 0 }),
  });
  assert.equal(stopSchedRes.status, 200);
  const stopSched = await stopSchedRes.json();
  assert.equal(stopSched.schedulerActive, false);
  const afterStopStatus = await (await fetch(`${baseUrl}/api/engine/autotrain/status`, { headers: authHeaders })).json();
  assert.equal(afterStopStatus.autoTrain.scheduler.active, false);
  assert.equal(afterStopStatus.autoTrain.scheduler.intervalMs, 0);
});

test("Upgraded NovaCoreModel & Auto-Train support fuzzy hybrid RAG, caching, SSE stream, benchmark MRR, DPO export, active-learning queue, K-fold CV, and rollback", async () => {
  const { baseUrl } = await startTestServer({
    NOVA_AUTOTRAIN_ENABLED: "true",
    NOVA_AUTOTRAIN_THRESHOLD: "100",
    NOVA_AUTOTRAIN_MIN_QUALITY: "0.5",
  });
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Seed 10 diverse approved samples so K-fold CV engages.
  const seedSamples = [
    { prompt: "Build a purple neon teleporter pad in Roblox Studio", response: "local pad = Instance.new('Part') pad.Color = Color3.fromRGB(147, 51, 234)", mode: "STUDIO_BUILDER", rating: 1 },
    { prompt: "Write a datastore retry helper module in Luau", response: "Wrap GetAsync and SetAsync in pcall with exponential retry backoff.", mode: "STUDIO_BUILDER", rating: 1 },
    { prompt: "Create a leaderstats coins script for players", response: "local stats = Instance.new('Folder') stats.Name = 'leaderstats'", mode: "STUDIO_BUILDER", rating: 1 },
    { prompt: "Design a glowing shield highlight effect for avatars", response: "local hl = Instance.new('Highlight') hl.FillColor = Color3.fromRGB(168, 85, 247)", mode: "STUDIO_BUILDER", rating: 1 },
    { prompt: "Generate a dreamy lo-fi space beat at 84 BPM", response: "Layer warm Rhodes chords Am7-Fmaj7-C-G with soft brushed snare.", mode: "ARCHITECT", rating: 1 },
    { prompt: "Draft a catchy synthwave chorus with purple skyline imagery", response: "Neon violet echoes across the midnight highway tonight.", mode: "ARCHITECT", rating: 1 },
    { prompt: "Explain how OAuth Bearer tokens protect REST endpoints", response: "Validate signed tokens server-side with constant-time comparison and fail closed.", mode: "MCP_ORCHESTRATOR", rating: 1 },
    { prompt: "Audit database query parameterization for SQL injection safety", response: "Always use bound parameters and validate input schemas before executing SQL.", mode: "MCP_ORCHESTRATOR", rating: 1 },
    { prompt: "Compare merge sort and quicksort average and worst case runtime", response: "Merge sort guarantees O(n log n) worst case; quicksort averages O(n log n) in-place.", mode: "DEEP_REASONING", rating: 1 },
    {
      prompt: "Prove why binary search runs in logarithmic time",
      response: "Each step cuts the remaining interval in half, so after k steps n/2^k = 1.",
      correctedResponse: "Each comparison halves the search space from n to n/2, finishing in at most floor(log2 n) + 1 steps.",
      mode: "DEEP_REASONING",
      rating: 1,
    },
  ];

  for (const s of seedSamples) {
    const r = await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify(s),
    });
    assert.equal(r.status, 201);
  }

  // Near-duplicate detection merges spammy variants instead of inflating sample count.
  const dupRes = await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      prompt: "Build a purple neon teleporter pad in Roblox Studio!",
      response: "Duplicate reply variant.",
      mode: "STUDIO_BUILDER",
      rating: 1,
    }),
  });
  const dupJson = await dupRes.json();
  assert.equal(dupJson.updated, true);
  assert.equal(dupJson.deduped, true);

  // Train v1 (K-fold CV active with 10 approved samples).
  const run1 = await (await fetch(`${baseUrl}/api/engine/autotrain/full-cycle`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({}),
  })).json();
  assert.equal(run1.run.promoted, true);
  assert.ok(run1.run.cvFolds >= 2, `Expected K-fold CV >= 2, got ${run1.run.cvFolds}`);
  assert.equal(run1.run.version, 1);
  assert.ok(run1.run.coreModel.trigramStates > 0);
  assert.ok(typeof run1.run.coreModel.mrrScore === "number");

  // Train v2 (forcePromote) so a rollback checkpoint is stored.
  const run2 = await (await fetch(`${baseUrl}/api/engine/autotrain/full-cycle`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ forcePromote: true }),
  })).json();
  assert.equal(run2.run.version, 2);
  assert.ok(run2.status.checkpointsAvailable >= 1);
  assert.ok(run2.status.coreModel.checkpointsAvailable >= 1);

  // Fuzzy typo query still retrieves purple neon teleporter script.
  const gen1 = await (await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "purpl neon teleport pad roblx studio" }),
  })).json();
  assert.equal(gen1.provider, "nova-core-rag");
  assert.ok(gen1.reply.includes("Color3.fromRGB(147, 51, 234)"));
  assert.ok(gen1.critique && gen1.critique.dimensions.safety === 1);
  assert.equal(gen1.cacheHit, false);

  // Repeated identical request hits LRU response cache.
  const gen2 = await (await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "purpl neon teleport pad roblx studio" }),
  })).json();
  assert.equal(gen2.cacheHit, true);

  // SSE streaming returns delta chunks + done metadata event.
  const streamRes = await fetch(`${baseUrl}/api/engine/model/stream`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Prove why binary search runs in logarithmic time" }),
  });
  assert.equal(streamRes.status, 200);
  assert.ok(streamRes.headers.get("content-type").includes("text/event-stream"));
  const sseText = await streamRes.text();
  assert.ok(sseText.includes("event: delta"));
  assert.ok(sseText.includes("event: done"));
  assert.ok(sseText.includes("log2 n"));

  // Benchmark evaluation returns Top-1, Top-3, MRR, and per-mode accuracy.
  const evalRes = await (await fetch(`${baseUrl}/api/engine/model/evaluate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      samples: [
        { prompt: "leaderstats coins script", mode: "STUDIO_BUILDER" },
        { prompt: "OAuth Bearer tokens REST API", mode: "MCP_ORCHESTRATOR" },
      ],
    }),
  })).json();
  assert.equal(evalRes.ok, true);
  assert.equal(evalRes.benchmark.total, 2);
  assert.ok(evalRes.benchmark.top1HitRate >= 0.5);
  assert.ok(evalRes.benchmark.mrr >= 0.5);

  // Active-learning queue returns ranked items with uncertainty scores.
  const queueRes = await (await fetch(`${baseUrl}/api/engine/autotrain/queue?limit=5`, {
    headers: authHeaders,
  })).json();
  assert.equal(queueRes.ok, true);
  assert.equal(queueRes.queue.length, 5);
  assert.ok(typeof queueRes.queue[0].uncertainty === "number");

  // DPO preference pair export includes corrected vs original response.
  const dpoRes = await fetch(`${baseUrl}/api/engine/autotrain/export?format=dpo`, {
    headers: authHeaders,
  });
  assert.equal(dpoRes.status, 200);
  assert.equal(dpoRes.headers.get("x-nova-dataset-count"), "1");
  const dpoRow = JSON.parse((await dpoRes.text()).trim());
  assert.ok(dpoRow.chosen.includes("log2 n"));
  assert.ok(dpoRow.rejected.includes("n/2^k"));

  // Rollback restores router adapter and core model from v2 back to v1.
  const rollbackRes = await (await fetch(`${baseUrl}/api/engine/autotrain/rollback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ includeCoreModel: true }),
  })).json();
  assert.equal(rollbackRes.ok, true);
  assert.equal(rollbackRes.rolledBack, true);
  assert.equal(rollbackRes.fromVersion, 2);
  assert.equal(rollbackRes.adapterVersion, 1);
  assert.equal(rollbackRes.coreModelRollback.rolledBack, true);
  assert.equal(rollbackRes.coreModelRollback.version, 1);
});

test("v2.5.0 secure pairing, script syncing, rich ack diagnostics, RRF synonym search, cache invalidation, and modeHealth", async () => {
  const { baseUrl } = await startTestServer({
    NOVA_AUTOTRAIN_ENABLED: "true",
    NOVA_AUTOTRAIN_THRESHOLD: "100",
    NOVA_AUTOTRAIN_MIN_QUALITY: "0.5",
  });
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Creating a pairing code requires Bearer auth.
  const unauthCreate = await fetch(`${baseUrl}/api/roblox/plugin/pair/create`, { method: "POST" });
  assert.equal(unauthCreate.status, 401);

  const createPairRes = await fetch(`${baseUrl}/api/roblox/plugin/pair/create`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ createdBy: "test-suite" }),
  });
  assert.equal(createPairRes.status, 201);
  const createdPair = await createPairRes.json();
  assert.equal(createdPair.code.length, 6);

  // Public exchange succeeds once and returns the real session token.
  const exchange1 = await fetch(`${baseUrl}/api/roblox/plugin/pair`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ code: createdPair.code, sessionId: "studio-pair-1", placeName: "NovaTestPlace" }),
  });
  assert.equal(exchange1.status, 200);
  const pairData = await exchange1.json();
  assert.equal(pairData.ok, true);
  assert.equal(pairData.sessionToken, TEST_TOKEN);

  // Reusing the same pairing code must fail (single-use).
  const exchange2 = await fetch(`${baseUrl}/api/roblox/plugin/pair`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ code: createdPair.code, sessionId: "studio-pair-2" }),
  });
  assert.equal(exchange2.status, 401);

  // Script sync stores scripts and skips unchanged hashes on second call.
  const sync1 = await (await fetch(`${baseUrl}/api/roblox/plugin/scripts/sync`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "proj-sync",
      sessionId: "studio-pair-1",
      placeName: "NovaTestPlace",
      scripts: [
        { path: "ServerScriptService.NovaCore", name: "NovaCore", className: "Script", lines: 12, bytes: 240, hash: "abc123:240", source: "print('hi')" },
        { path: "ReplicatedStorage.Util", name: "Util", className: "ModuleScript", lines: 8, bytes: 150, hash: "def456:150", source: "return {}" },
      ],
    }),
  })).json();
  assert.equal(sync1.syncedCount, 2);
  assert.equal(sync1.unchangedCount, 0);

  const sync2 = await (await fetch(`${baseUrl}/api/roblox/plugin/scripts/sync`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      projectId: "proj-sync",
      scripts: [
        { path: "ServerScriptService.NovaCore", name: "NovaCore", className: "Script", lines: 12, bytes: 240, hash: "abc123:240", source: "print('hi')" },
        { path: "ReplicatedStorage.Util", name: "Util", className: "ModuleScript", lines: 10, bytes: 190, hash: "ghi789:190", source: "return { v = 2 }" },
      ],
    }),
  })).json();
  assert.equal(sync2.syncedCount, 1);
  assert.equal(sync2.unchangedCount, 1);

  const listScripts = await (await fetch(`${baseUrl}/api/roblox/plugin/scripts/proj-sync`, { headers: authHeaders })).json();
  assert.equal(listScripts.total, 2);

  // Rich ack diagnostics preserved in operation history.
  const pushRes = await (await fetch(`${baseUrl}/api/roblox/plugin/push-artifact`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ projectId: "proj-sync", action: "set_properties", targetPath: "Workspace.Missing" }),
  })).json();
  const ackRes = await (await fetch(`${baseUrl}/api/roblox/plugin/ack`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      operationId: pushRes.operationId,
      status: "ERROR",
      detail: "Segment 'Missing' not found",
      errorCode: "INSTANCE_NOT_FOUND",
      durationMs: 4,
      failedProperties: [{ property: "Size", reason: "Type mismatch", expectedType: "Vector3", receivedType: "string" }],
    }),
  })).json();
  assert.equal(ackRes.record.errorCode, "INSTANCE_NOT_FOUND");
  assert.equal(ackRes.record.durationMs, 4);
  assert.equal(ackRes.record.failedProperties.length, 1);

  // Synonym query expansion + RRF retrieval + cache invalidation + modeHealth.
  await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      prompt: "Create a datastore save helper in Luau",
      response: "Use DataStoreService with pcall and retry backoff.",
      mode: "STUDIO_BUILDER",
      rating: 1,
    }),
  });
  await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      prompt: "Compose a chill space soundtrack",
      response: "84 BPM with Am7 Fmaj7 C G progression.",
      mode: "ARCHITECT",
      rating: 1,
    }),
  });
  await fetch(`${baseUrl}/api/engine/autotrain/full-cycle`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({}),
  });

  // Query with synonyms ("music" -> soundtrack, "lua" -> Luau).
  const synGen1 = await (await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Create a datastore save helper in Luau" }),
  })).json();
  assert.equal(synGen1.provider, "nova-core-rag");
  const synGen2 = await (await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Create a datastore save helper in Luau" }),
  })).json();
  assert.equal(synGen2.cacheHit, true);

  // Sending a correction invalidates the stale cache entry immediately.
  await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      prompt: "Create a datastore save helper in Luau",
      correctedResponse: "Use UpdateAsync inside pcall with jittered exponential backoff.",
      mode: "STUDIO_BUILDER",
      rating: 1,
    }),
  });
  const afterCorrection = await (await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Create a datastore save helper in Luau" }),
  })).json();
  assert.equal(afterCorrection.cacheHit, false);

  const statusData = await (await fetch(`${baseUrl}/api/engine/autotrain/status`, { headers: authHeaders })).json();
  assert.ok(statusData.autoTrain.modeHealth.STUDIO_BUILDER);
  assert.ok(statusData.autoTrain.modeHealth.STUDIO_BUILDER.correctionRate > 0);
});

test("Multimodal analyzer recognizes images, WAV audio, SSRF-safe websites, and tracks modalityHealth", async () => {
  const { baseUrl } = await startTestServer({
    NOVA_AUTOTRAIN_ENABLED: "true",
    NOVA_AUTOTRAIN_THRESHOLD: "100",
    NOVA_AUTOTRAIN_MIN_QUALITY: "0.45",
  });
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Auth enforced on multimodal endpoints.
  assert.equal((await fetch(`${baseUrl}/api/engine/analyze/image`, { method: "POST" })).status, 401);
  assert.equal((await fetch(`${baseUrl}/api/engine/analyze/audio`, { method: "POST" })).status, 401);
  assert.equal((await fetch(`${baseUrl}/api/engine/analyze/website`, { method: "POST" })).status, 401);

  // Valid 1x1 transparent PNG base64.
  const png1x1Base64 =
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";
  const imgRes = await fetch(`${baseUrl}/api/engine/analyze/image`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ base64Data: png1x1Base64, filename: "pixel.png", prompt: "Inspect this PNG image" }),
  });
  assert.equal(imgRes.status, 200);
  const imgData = await imgRes.json();
  assert.equal(imgData.ok, true);
  assert.equal(imgData.analysis.format, "png");
  assert.equal(imgData.analysis.width, 1);
  assert.equal(imgData.analysis.height, 1);
  assert.equal(imgData.analysis.orientation, "square");

  // Synthetic 1-second 8kHz mono 16-bit PCM WAV buffer.
  const sampleRate = 8000;
  const numSamples = 8000;
  const dataBytes = numSamples * 2;
  const wav = Buffer.alloc(44 + dataBytes);
  wav.write("RIFF", 0);
  wav.writeUInt32LE(36 + dataBytes, 4);
  wav.write("WAVE", 8);
  wav.write("fmt ", 12);
  wav.writeUInt32LE(16, 16);
  wav.writeUInt16LE(1, 20);
  wav.writeUInt16LE(1, 22);
  wav.writeUInt32LE(sampleRate, 24);
  wav.writeUInt32LE(sampleRate * 2, 28);
  wav.writeUInt16LE(2, 32);
  wav.writeUInt16LE(16, 34);
  wav.write("data", 36);
  wav.writeUInt32LE(dataBytes, 40);

  const audioRes = await fetch(`${baseUrl}/api/engine/analyze/audio`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ base64Data: wav.toString("base64"), filename: "demo.wav", prompt: "Analyze this beat" }),
  });
  assert.equal(audioRes.status, 200);
  const audioData = await audioRes.json();
  assert.equal(audioData.ok, true);
  assert.equal(audioData.analysis.format, "wav");
  assert.equal(audioData.analysis.sampleRate, 8000);
  assert.equal(audioData.analysis.channels, 1);
  assert.equal(audioData.analysis.durationSeconds, 1);

  // SSRF guards block HTTP, localhost, and private IPs on website endpoint.
  for (const blocked of ["http://example.com", "https://127.0.0.1/secret", "https://192.168.1.5/"]) {
    const res = await fetch(`${baseUrl}/api/engine/analyze/website`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ url: blocked }),
    });
    assert.equal(res.status, 400);
  }

  // HTML parser & mocked fetchAndAnalyzeWebsite strip scripts/styles safely.
  const html = `<!doctype html><html><head>
    <title>Nova Synth Docs</title>
    <meta name="description" content="Official guide for purple audio synthesis" />
    <script>window.secret = "should-be-stripped";</script>
    <style>body { color: purple; }</style>
  </head><body>
    <h1>Welcome to Nova</h1>
    <h2>Audio Engine</h2>
    <p>Compose chords and preview waveforms in your browser.</p>
    <a href="https://example.com/more">More</a>
  </body></html>`;
  const parsed = parseWebsiteHtml(html, "https://example.com/nova");
  assert.equal(parsed.title, "Nova Synth Docs");
  assert.equal(parsed.description, "Official guide for purple audio synthesis");
  assert.deepEqual(parsed.headings, ["Welcome to Nova", "Audio Engine"]);
  assert.equal(parsed.linkCount, 1);
  assert.ok(!parsed.textExcerpt.includes("should-be-stripped"));
  assert.ok(parsed.textExcerpt.includes("Compose chords"));

  const fetched = await fetchAndAnalyzeWebsite("https://example.com/nova", {
    resolveDns: false,
    fetchImpl: async () =>
      new Response(html, { status: 200, headers: { "content-type": "text/html; charset=utf-8" } }),
  });
  assert.equal(fetched.title, "Nova Synth Docs");
  assert.equal(fetched.httpStatus, 200);

  // Redirect to private IP must be rejected even with mocked fetch.
  await assert.rejects(
    () =>
      fetchAndAnalyzeWebsite("https://example.com/redir", {
        resolveDns: false,
        fetchImpl: async () =>
          new Response("", { status: 302, headers: { location: "https://127.0.0.1/admin" } }),
      }),
    /Private or loopback/,
  );

  // Feed a website sample + verify Auto-Train modalityHealth & benchmark perModality.
  await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      prompt: "Summarize this website https://example.com/nova",
      response: "Nova Synth Docs covers purple audio synthesis and browser waveform preview.",
      mode: "ARCHITECT",
      rating: 1,
    }),
  });
  const cycle = await (await fetch(`${baseUrl}/api/engine/autotrain/full-cycle`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({}),
  })).json();
  assert.ok(cycle.status.modalityHealth.image);
  assert.ok(cycle.status.modalityHealth.audio);
  assert.ok(cycle.status.modalityHealth.website);

  const evalRes = await (await fetch(`${baseUrl}/api/engine/model/evaluate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({}),
  })).json();
  assert.ok(evalRes.benchmark.perModality);
  assert.ok(Object.keys(evalRes.benchmark.perModality).length >= 2);
});

test("Builder AI scaffolds lint-checked blueprints, lints/auto-fixes code, generates diffs, seeds Auto-Train curriculum, and enriches planner", async () => {
  // Pure unit checks for lint/auto-fix, diff, and scaffold.
  const badLuau = `local p = Instance.new("Part", workspace)\nwait(1)\nloadstring("print(1)")()`;
  const lint = analyzeAndLintCode({ code: badLuau, language: "luau" });
  assert.equal(lint.language, "luau");
  assert.ok(lint.score < 70);
  assert.ok(lint.issues.some((i) => i.rule === "no-loadstring"));
  assert.ok(lint.issues.some((i) => i.rule === "deprecated-wait"));
  assert.ok(lint.issues.some((i) => i.rule === "instance-new-parent-arg"));
  assert.ok(lint.autoFixedCode.startsWith("--!strict"));
  assert.ok(lint.autoFixedCode.includes("task.wait(1)"));

  const diff = buildDiffPatch({
    original: "local a = 1\nwait(2)",
    modified: "local a = 1\ntask.wait(2)",
    filename: "Demo.luau",
  });
  assert.equal(diff.changed, true);
  assert.equal(diff.added, 1);
  assert.equal(diff.removed, 1);
  assert.ok(diff.patch.includes("+ task.wait(2)"));

  const bp = scaffoldBuildBlueprint({ prompt: "Build a DataStore leaderstats save system in Roblox Studio" });
  assert.equal(bp.platform, "ROBLOX_STUDIO");
  assert.ok(bp.avgLintScore >= 90, `Expected high lint score on built-in blueprint, got ${bp.avgLintScore}`);
  assert.ok(bp.files[0].source.includes("--!strict"));

  const plan = buildExecutionPlan({
    goal: "Build an obby checkpoint with datastore coins and egg hatching in Roblox Studio",
  });
  assert.ok(plan.steps.some((s) => s.actionType === "lint_code"));
  assert.ok(plan.steps.some((s) => /DataStore/i.test(s.title)));
  assert.ok(plan.steps.some((s) => /Checkpoint/i.test(s.title)));
  assert.ok(plan.steps.some((s) => /Egg/i.test(s.title)));

  // HTTP API integration checks.
  const { baseUrl } = await startTestServer({
    NOVA_AUTOTRAIN_ENABLED: "true",
    NOVA_AUTOTRAIN_THRESHOLD: "100",
    NOVA_AUTOTRAIN_MIN_QUALITY: "0.5",
  });
  const authHeaders = {
    Authorization: `Bearer ${TEST_TOKEN}`,
    "Content-Type": "application/json",
  };

  assert.equal((await fetch(`${baseUrl}/api/engine/build/scaffold`, { method: "POST" })).status, 401);
  assert.equal((await fetch(`${baseUrl}/api/engine/build/lint`, { method: "POST" })).status, 401);
  assert.equal((await fetch(`${baseUrl}/api/engine/build/diff`, { method: "POST" })).status, 401);
  assert.equal((await fetch(`${baseUrl}/api/engine/autotrain/curriculum`)).status, 401);
  assert.equal((await fetch(`${baseUrl}/api/engine/autotrain/seed-builder`, { method: "POST" })).status, 401);

  // Direct local generation returns runnable blueprint instead of bare stub.
  const genBuild = await (await fetch(`${baseUrl}/api/engine/model/generate`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Build a purple neon shop ScreenGui in Roblox Studio" }),
  })).json();
  assert.equal(genBuild.provider, "nova-core-builder");
  assert.ok(genBuild.reply.includes("NovaShopServer"));
  assert.ok(genBuild.reply.includes("--!strict"));
  assert.ok(typeof genBuild.critique.dimensions.buildability === "number");
  assert.ok(genBuild.critique.dimensions.buildability >= 0.9);

  // Scaffold, lint, and diff endpoints.
  const scaffoldRes = await (await fetch(`${baseUrl}/api/engine/build/scaffold`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ prompt: "Build a secure Node.js REST API endpoint" }),
  })).json();
  assert.equal(scaffoldRes.ok, true);
  assert.equal(scaffoldRes.blueprint.platform, "BACKEND_API");
  assert.ok(scaffoldRes.blueprint.avgLintScore >= 90);

  const lintRes = await (await fetch(`${baseUrl}/api/engine/build/lint`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ code: "eval(userInput)", language: "javascript" }),
  })).json();
  assert.equal(lintRes.ok, true);
  assert.ok(lintRes.report.issues.some((i) => i.rule === "no-dynamic-eval"));

  const diffRes = await (await fetch(`${baseUrl}/api/engine/build/diff`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ original: "const x = 1;", modified: "const x = 2;", filename: "app.js" }),
  })).json();
  assert.equal(diffRes.ok, true);
  assert.equal(diffRes.diff.changed, true);

  // Unsafe code sample receives low quality score and is NOT auto-approved.
  const unsafeFb = await (await fetch(`${baseUrl}/api/engine/autotrain/feedback`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({
      prompt: "Execute arbitrary code string in Roblox",
      response: "loadstring(userCode)()",
      mode: "STUDIO_BUILDER",
      rating: 0,
    }),
  })).json();
  assert.equal(unsafeFb.recorded, true);
  assert.equal(unsafeFb.sample.approved, false);

  // Seed verified builder curriculum -> 100% skill coverage + promoted model.
  const seedRes = await (await fetch(`${baseUrl}/api/engine/autotrain/seed-builder`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({}),
  })).json();
  assert.equal(seedRes.ok, true);
  assert.ok(seedRes.seeded >= 8);
  assert.equal(seedRes.run.promoted, true);
  assert.equal(seedRes.curriculum.coverageRatio, 1);

  const currRes = await (await fetch(`${baseUrl}/api/engine/autotrain/curriculum`, {
    headers: authHeaders,
  })).json();
  assert.equal(currRes.ok, true);
  assert.equal(currRes.curriculum.coveredSkills, currRes.curriculum.totalSkills);
});
