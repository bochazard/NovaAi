import fs from "node:fs";
import { safeResolveWithin, sanitizeId, sanitizeText } from "./security.js";

/**
 * Rough token estimate (~4 chars per token) suitable for fast budget enforcement.
 */
export function estimateTokens(text) {
  if (!text) return 0;
  return Math.ceil(String(text).length / 4);
}

function tokenizeQuery(text) {
  return String(text || "")
    .toLowerCase()
    .split(/[^a-z0-9_]+/)
    .filter((token) => token.length >= 3);
}

function scoreEntry(entry, queryTerms) {
  if (!queryTerms.length) return 0;
  const hay = `${entry.role || ""} ${entry.content || ""} ${entry.tags?.join(" ") || ""}`.toLowerCase();
  let score = 0;
  for (const term of queryTerms) {
    if (hay.includes(term)) score += 1;
  }
  return score;
}

/**
 * Hierarchical long-context memory manager:
 * - Tracks per-project conversation messages, pinned facts/decisions, and Roblox Explorer snapshots.
 * - Automatically compacts older messages into a structured rolling summary once the raw token budget is exceeded.
 * - Retrieves a token-bounded context window combining rolling summary, pinned context, top relevant historical hits, and recent turns.
 */
export class LongContextMemoryManager {
  constructor({ maxContextTokens = 12_000, maxMessagesPerProject = 120, stateDir = "" } = {}) {
    this.maxContextTokens = maxContextTokens;
    this.maxMessagesPerProject = maxMessagesPerProject;
    this.stateDir = stateDir;
    this.projects = new Map();
  }

  _defaultProjectState(projectId) {
    return {
      projectId,
      projectName: projectId,
      platform: "ROBLOX_STUDIO",
      contextSummary: "",
      rollingSummary: "",
      explorerSnapshot: null,
      pinnedFacts: [],
      messages: [],
      compactedCount: 0,
      updatedAt: new Date().toISOString(),
    };
  }

  _loadFromDisk(projectId) {
    if (!this.stateDir) return null;
    try {
      const target = safeResolveWithin(this.stateDir, `memory-${projectId}.json`);
      if (!fs.existsSync(target)) return null;
      const parsed = JSON.parse(fs.readFileSync(target, "utf8"));
      if (parsed && typeof parsed === "object" && Array.isArray(parsed.messages)) {
        return { ...this._defaultProjectState(projectId), ...parsed, projectId };
      }
    } catch {
      return null;
    }
    return null;
  }

  _persistToDisk(projectId, state) {
    if (!this.stateDir) return;
    try {
      fs.mkdirSync(this.stateDir, { recursive: true });
      const target = safeResolveWithin(this.stateDir, `memory-${projectId}.json`);
      const tempTarget = safeResolveWithin(this.stateDir, `memory-${projectId}.tmp`);
      fs.writeFileSync(tempTarget, JSON.stringify(state, null, 2), "utf8");
      fs.renameSync(tempTarget, target);
    } catch {
      // Non-fatal in read-only or ephemeral containers.
    }
  }

  ensureProject(rawProjectId) {
    const projectId = sanitizeId(rawProjectId, "default-project");
    let state = this.projects.get(projectId);
    if (!state) {
      state = this._loadFromDisk(projectId) || this._defaultProjectState(projectId);
      this.projects.set(projectId, state);
    }
    return state;
  }

  updateProjectContext(rawProjectId, { projectName, platform, contextSummary, explorerSnapshot, pinnedFact } = {}) {
    const state = this.ensureProject(rawProjectId);
    if (typeof projectName === "string" && projectName.trim()) {
      state.projectName = sanitizeText(projectName, 80);
    }
    if (typeof platform === "string" && platform.trim()) {
      state.platform = sanitizeText(platform, 40);
    }
    if (typeof contextSummary === "string" && contextSummary.trim()) {
      state.contextSummary = sanitizeText(contextSummary, 6000);
    }
    if (explorerSnapshot && typeof explorerSnapshot === "object") {
      state.explorerSnapshot = explorerSnapshot;
    }
    if (typeof pinnedFact === "string" && pinnedFact.trim()) {
      const fact = sanitizeText(pinnedFact, 400);
      if (!state.pinnedFacts.includes(fact)) {
        state.pinnedFacts.push(fact);
        if (state.pinnedFacts.length > 24) {
          state.pinnedFacts.shift();
        }
      }
    }
    state.updatedAt = new Date().toISOString();
    this._persistToDisk(state.projectId, state);
    return state;
  }

  appendMessage(rawProjectId, { role = "USER", content = "", mode = "ARCHITECT", tags = [] } = {}) {
    const state = this.ensureProject(rawProjectId);
    const cleanContent = sanitizeText(content, 16_000);
    if (!cleanContent) return null;

    const entry = {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      role: sanitizeText(role, 20).toUpperCase() || "USER",
      mode: sanitizeText(mode, 32) || "ARCHITECT",
      content: cleanContent,
      tags: Array.isArray(tags) ? tags.slice(0, 8).map((t) => sanitizeText(String(t), 32)).filter(Boolean) : [],
      tokens: estimateTokens(cleanContent),
      createdAt: new Date().toISOString(),
    };

    state.messages.push(entry);
    this._compactIfNeeded(state);
    state.updatedAt = new Date().toISOString();
    this._persistToDisk(state.projectId, state);
    return entry;
  }

  _compactIfNeeded(state) {
    const totalTokens = state.messages.reduce((sum, msg) => sum + (msg.tokens || estimateTokens(msg.content)), 0);
    if (state.messages.length <= this.maxMessagesPerProject && totalTokens <= this.maxContextTokens) {
      return;
    }

    const keepRecent = Math.min(12, Math.max(4, Math.floor(state.messages.length / 2)));
    const splitIndex = Math.max(1, state.messages.length - keepRecent);
    const evicted = state.messages.splice(0, splitIndex);
    state.compactedCount += evicted.length;

    const bullets = evicted
      .slice(-16)
      .map((msg) => {
        const snippet = msg.content.replace(/\s+/g, " ").slice(0, 140);
        return `- [${msg.role}] ${snippet}`;
      });

    const combined = [state.rollingSummary, ...bullets].filter(Boolean).join("\n");
    state.rollingSummary = combined.length > 4000 ? combined.slice(-4000) : combined;
  }

  buildContextWindow(rawProjectId, query = "", tokenBudget = this.maxContextTokens) {
    const state = this.ensureProject(rawProjectId);
    const effectiveBudget = Math.max(400, Math.min(tokenBudget, this.maxContextTokens));
    let usedTokens = 0;

    const sections = [];
    const addSection = (label, text, maxTokens) => {
      if (!text || usedTokens >= effectiveBudget) return;
      const remaining = Math.min(maxTokens, effectiveBudget - usedTokens);
      if (remaining < 40) return;
      const suffix = "\n...[truncated]";
      const maxChars = Math.max(0, remaining * 4 - suffix.length);
      const trimmed = estimateTokens(text) > remaining ? text.slice(0, maxChars) + suffix : text;
      usedTokens += estimateTokens(trimmed);
      sections.push({ label, content: trimmed });
    };

    if (state.contextSummary) {
      addSection("PROJECT_CONTEXT", state.contextSummary, Math.floor(effectiveBudget * 0.2));
    }
    if (state.pinnedFacts.length > 0) {
      addSection("PINNED_FACTS", state.pinnedFacts.map((f) => `- ${f}`).join("\n"), Math.floor(effectiveBudget * 0.12));
    }
    if (state.rollingSummary) {
      addSection("ROLLING_MEMORY_SUMMARY", state.rollingSummary, Math.floor(effectiveBudget * 0.22));
    }

    const queryTerms = tokenizeQuery(query);
    const recentSlice = state.messages.slice(-8);
    const recentIds = new Set(recentSlice.map((m) => m.id));

    const olderRelevant = state.messages
      .filter((m) => !recentIds.has(m.id))
      .map((m) => ({ msg: m, score: scoreEntry(m, queryTerms) }))
      .filter((item) => item.score > 0)
      .sort((a, b) => b.score - a.score)
      .slice(0, 6)
      .map((item) => `[${item.msg.role}] ${item.msg.content}`);

    if (olderRelevant.length > 0) {
      addSection("RELEVANT_HISTORY", olderRelevant.join("\n---\n"), Math.floor(effectiveBudget * 0.2));
    }

    if (recentSlice.length > 0) {
      const formattedRecent = recentSlice.map((m) => `[${m.role}] ${m.content}`).join("\n");
      addSection("RECENT_TURNS", formattedRecent, Math.floor(effectiveBudget * 0.26));
    }

    return {
      projectId: state.projectId,
      projectName: state.projectName,
      platform: state.platform,
      totalMessages: state.messages.length,
      compactedCount: state.compactedCount,
      estimatedTokens: usedTokens,
      tokenBudget: effectiveBudget,
      hasExplorerSnapshot: Boolean(state.explorerSnapshot),
      sections,
      promptBlock: sections.map((s) => `### ${s.label}\n${s.content}`).join("\n\n"),
    };
  }

  getSummary(rawProjectId) {
    const state = this.ensureProject(rawProjectId);
    const rawTokens = state.messages.reduce((sum, msg) => sum + (msg.tokens || estimateTokens(msg.content)), 0);
    return {
      projectId: state.projectId,
      projectName: state.projectName,
      platform: state.platform,
      contextSummary: state.contextSummary,
      rollingSummary: state.rollingSummary,
      pinnedFacts: state.pinnedFacts,
      messageCount: state.messages.length,
      compactedCount: state.compactedCount,
      rawTokens,
      hasExplorerSnapshot: Boolean(state.explorerSnapshot),
      updatedAt: state.updatedAt,
      recentMessages: state.messages.slice(-15).map(({ id, role, mode, content, createdAt }) => ({
        id,
        role,
        mode,
        content,
        createdAt,
      })),
    };
  }
}
