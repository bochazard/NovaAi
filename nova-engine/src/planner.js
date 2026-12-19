import { routeRequest } from "./router.js";
import { sanitizeText } from "./security.js";

/**
 * Multi-step execution planner decomposing user goals into ordered, verifiable steps.
 * Preserves NOVA's prototype-first Roblox Studio pipeline and strict MCP isolation.
 */
export function buildExecutionPlan({ goal = "", projectContext = "", requestedMode = "" } = {}) {
  const cleanGoal = sanitizeText(goal, 4000);
  if (!cleanGoal) {
    throw new Error("Plan goal is required.");
  }
  const lower = cleanGoal.toLowerCase();
  const route = routeRequest({ prompt: cleanGoal, requestedMode });

  const steps = [];
  let architectureNotes = "";

  if (route.channel === "STUDIO_PLUGIN") {
    const wantsGui = /\b(gui|hud|ui|shop|menu|interface|panel)\b/.test(lower);
    const wantsLighting = /\b(light|lamp|chandelier|glow|neon|atmosphere|night)\b/.test(lower);
    const wantsDataStore = /\b(datastore|save|leaderstats|coins|currency|persistence)\b/.test(lower);
    const wantsObby = /\b(obby|checkpoint|teleporter|portal|parkour|stage)\b/.test(lower);
    const wantsEgg = /\b(egg|pet|hatch|gacha)\b/.test(lower);
    const wantsDelete = /\b(delete|remove|clear|destroy)\b/.test(lower);

    architectureNotes =
      "Prototype-first Roblox Studio pipeline: verify Explorer hierarchy, create safe anchored geometry/UI shells, attach strict Luau server/client scripts via ChangeHistoryService, and validate with a snapshot sync.";

    steps.push({
      stepNumber: 1,
      title: "Capture Explorer & Context Snapshot",
      targetPlatform: "ROBLOX_STUDIO",
      actionType: "sync_snapshot",
      targetPath: "game",
      payloadPreview: JSON.stringify({ includeServices: ["Workspace", "ServerScriptService", "ReplicatedStorage", "StarterGui"] }),
      verificationCheck: "Confirm /api/roblox/plugin/sync returns HTTP 200 and updates place state.",
      requiresConfirmation: false,
    });

    steps.push({
      stepNumber: 2,
      title: "Create Structural Prototype Container",
      targetPlatform: "ROBLOX_STUDIO",
      actionType: "create_instance",
      targetPath: "Workspace",
      payloadPreview: JSON.stringify({ name: "NovaPrototypeRoot", className: "Folder" }),
      verificationCheck: "Verify Workspace.NovaPrototypeRoot exists before adding child assets.",
      requiresConfirmation: false,
    });

    if (wantsLighting) {
      steps.push({
        stepNumber: steps.length + 1,
        title: "Add Ambient PointLight Rig",
        targetPlatform: "ROBLOX_STUDIO",
        actionType: "create_instance",
        targetPath: "Workspace.NovaPrototypeRoot",
        payloadPreview: JSON.stringify({
          name: "NovaPointLight",
          className: "PointLight",
          properties: { Color: [192, 132, 252], Brightness: 2, Range: 18 },
        }),
        verificationCheck: "Confirm lighting radiates cleanly without clipping nearby parts.",
        requiresConfirmation: false,
      });
    }

    if (wantsGui) {
      steps.push({
        stepNumber: steps.length + 1,
        title: "Scaffold ScreenGui Shell",
        targetPlatform: "ROBLOX_STUDIO",
        actionType: "create_instance",
        targetPath: "StarterGui",
        payloadPreview: JSON.stringify({
          name: "NovaHudGui",
          className: "ScreenGui",
          properties: { ResetOnSpawn: false, Enabled: true },
        }),
        verificationCheck: "Verify StarterGui.NovaHudGui renders properly across phone and desktop aspect ratios.",
        requiresConfirmation: false,
      });
    }

    if (wantsDataStore) {
      steps.push({
        stepNumber: steps.length + 1,
        title: "Provision Retry-Safe DataStore + Leaderstats",
        targetPlatform: "ROBLOX_STUDIO",
        actionType: "create_or_update_script",
        targetPath: "ServerScriptService",
        payloadPreview: "--!strict\n-- Retry-safe DataStoreService with pcall + BindToClose\n",
        verificationCheck: "Confirm API Services enabled and Coins save across Play Solo sessions.",
        requiresConfirmation: false,
      });
    }

    if (wantsObby) {
      steps.push({
        stepNumber: steps.length + 1,
        title: "Create Tagged Obby Checkpoint Pads",
        targetPlatform: "ROBLOX_STUDIO",
        actionType: "create_instance",
        targetPath: "Workspace.NovaPrototypeRoot",
        payloadPreview: JSON.stringify({ name: "NovaCheckpoints", className: "Folder", tags: ["NovaCheckpoint"] }),
        verificationCheck: "Verify checkpoint Parts are anchored and tagged `NovaCheckpoint`.",
        requiresConfirmation: false,
      });
    }

    if (wantsEgg) {
      steps.push({
        stepNumber: steps.length + 1,
        title: "Add Server-Side Egg Hatch RemoteFunction",
        targetPlatform: "ROBLOX_STUDIO",
        actionType: "create_instance",
        targetPath: "ReplicatedStorage",
        payloadPreview: JSON.stringify({ name: "HatchEgg", className: "RemoteFunction" }),
        verificationCheck: "Confirm drop weights and cooldown checks run only on the server.",
        requiresConfirmation: false,
      });
    }

    steps.push({
      stepNumber: steps.length + 1,
      title: "Deploy Strict Luau Controller Script",
      targetPlatform: "ROBLOX_STUDIO",
      actionType: "create_or_update_script",
      targetPath: "ServerScriptService",
      payloadPreview: "--!strict\n-- Generated by NOVA Engine Planner\nprint(\"NOVA Controller ready\")\n",
      verificationCheck: "Run Play Solo and inspect Output for zero Luau runtime errors.",
      requiresConfirmation: false,
    });

    steps.push({
      stepNumber: steps.length + 1,
      title: "Lint & Security-Check Generated Luau",
      targetPlatform: "ROBLOX_STUDIO",
      actionType: "lint_code",
      targetPath: "ServerScriptService",
      payloadPreview: JSON.stringify({ checks: ["--!strict", "no-loadstring", "task.wait", "pcall-datastore"] }),
      verificationCheck: "Confirm POST /api/engine/build/lint returns Grade A or B with zero errors.",
      requiresConfirmation: false,
    });

    if (wantsDelete) {
      steps.push({
        stepNumber: steps.length + 1,
        title: "Remove Obsolete Studio Instance",
        targetPlatform: "ROBLOX_STUDIO",
        actionType: "delete_instance",
        targetPath: "Workspace.NovaPrototypeRoot",
        payloadPreview: JSON.stringify({ confirmDestructive: true }),
        verificationCheck: "Confirm only the approved target instance was removed (undoable via Ctrl+Z).",
        requiresConfirmation: true,
      });
    }
  } else if (route.channel === "MCP_PROTOCOL") {
    architectureNotes =
      "External engineering workflow executed via MCP protocol, keeping Roblox Studio mutations isolated to the Studio Plugin.";

    steps.push({
      stepNumber: 1,
      title: "Analyze Target Architecture & Boundaries",
      targetPlatform: "CODEBASE",
      actionType: "mcp_dispatch",
      targetPath: "nova_codebase_analyze",
      payloadPreview: JSON.stringify({ goal: cleanGoal, strict: true }),
      verificationCheck: "Review affected files, interfaces, and potential regression surfaces.",
      requiresConfirmation: false,
    });

    steps.push({
      stepNumber: 2,
      title: "Orchestrate Service / API Changes",
      targetPlatform: "BACKEND_API",
      actionType: "mcp_dispatch",
      targetPath: "nova_api_orchestrate",
      payloadPreview: JSON.stringify({ operation: "apply_plan", goal: cleanGoal }),
      verificationCheck: "Confirm request validation, auth checks, and schema contracts hold.",
      requiresConfirmation: false,
    });

    steps.push({
      stepNumber: 3,
      title: "Run Automated Verification Suite",
      targetPlatform: "CODEBASE",
      actionType: "mcp_dispatch",
      targetPath: "nova_verify_system",
      payloadPreview: JSON.stringify({ suite: "unit_and_security", target: "all" }),
      verificationCheck: "Verify all tests and static checks pass cleanly.",
      requiresConfirmation: false,
    });
  } else {
    architectureNotes =
      "Structured reasoning plan dividing analysis, synthesis, and verification into explicit checkpoints.";

    steps.push({
      stepNumber: 1,
      title: "Frame Problem & Constraints",
      targetPlatform: "NOVA_ENGINE",
      actionType: "analyze",
      targetPath: "engine.context",
      payloadPreview: JSON.stringify({ goal: cleanGoal, hasProjectContext: Boolean(projectContext) }),
      verificationCheck: "All explicit requirements and edge cases are enumerated.",
      requiresConfirmation: false,
    });

    steps.push({
      stepNumber: 2,
      title: "Synthesize Solution Blueprint",
      targetPlatform: "NOVA_ENGINE",
      actionType: "synthesize",
      targetPath: "engine.output",
      payloadPreview: JSON.stringify({ mode: route.mode, modelId: route.modelId }),
      verificationCheck: "Check internal consistency and feasibility against target constraints.",
      requiresConfirmation: false,
    });

    steps.push({
      stepNumber: 3,
      title: "Validate Output & Edge Cases",
      targetPlatform: "NOVA_ENGINE",
      actionType: "verify",
      targetPath: "engine.verify",
      payloadPreview: JSON.stringify({ checks: ["correctness", "safety", "minimal_diff"] }),
      verificationCheck: "Confirm no regressions or missing requirements remain.",
      requiresConfirmation: false,
    });
  }

  return {
    goal: cleanGoal,
    route,
    reasoningSummary: `Decomposed into ${steps.length} ordered step(s) routed via ${route.channel} (${route.modelId}).`,
    architectureNotes,
    steps,
    generatedAt: new Date().toISOString(),
  };
}
