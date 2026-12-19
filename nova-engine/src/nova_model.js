import crypto from "node:crypto";
import fs from "node:fs";
import { safeResolveWithin, sanitizeText, validateExternalHttpsUrl } from "./security.js";
import { detectModality, scrubTrainingText, tokenizeForModel } from "./autotrain.js";
import { formatBlueprintMarkdown, isBuildIntent, scaffoldBuildBlueprint } from "./builder.js";

const MAX_CHECKPOINTS = 5;
const CACHE_MAX_ENTRIES = 128;
const CACHE_TTL_MS = 5 * 60_000;
const CIRCUIT_FAILURE_THRESHOLD = 3;
const CIRCUIT_COOLDOWN_MS = 30_000;

function cosineSimilarity(vecA, vecB) {
  let dot = 0;
  let normA = 0;
  let normB = 0;
  for (const [k, v] of Object.entries(vecA)) {
    normA += v * v;
    if (Object.prototype.hasOwnProperty.call(vecB, k)) {
      dot += v * vecB[k];
    }
  }
  for (const v of Object.values(vecB)) {
    normB += v * v;
  }
  if (normA === 0 || normB === 0) return 0;
  return dot / (Math.sqrt(normA) * Math.sqrt(normB));
}

const SYNONYM_MAP = {
  lua: ["luau", "script", "modulescript"],
  luau: ["lua", "script", "modulescript"],
  gui: ["screengui", "hud", "ui", "frame"],
  hud: ["gui", "screengui", "ui"],
  ui: ["gui", "screengui", "hud"],
  datastore: ["save", "persistence", "getasync", "setasync"],
  save: ["datastore", "persistence"],
  song: ["music", "audio", "soundtrack", "beat", "melody", "mp3", "wav"],
  music: ["song", "audio", "soundtrack", "beat", "mp3", "wav", "lyrics"],
  audio: ["music", "song", "soundtrack", "wav", "mp3", "ogg", "flac"],
  image: ["photo", "picture", "screenshot", "png", "jpeg", "jpg", "webp", "vision"],
  photo: ["image", "picture", "screenshot", "png", "jpg", "webp"],
  picture: ["image", "photo", "screenshot", "png", "jpg"],
  screenshot: ["image", "photo", "picture", "ui", "png"],
  website: ["webpage", "site", "url", "link", "html", "domain"],
  webpage: ["website", "site", "url", "link", "html"],
  url: ["website", "webpage", "link", "site"],
  link: ["url", "website", "webpage"],
  auth: ["token", "bearer", "pairing", "login"],
  pairing: ["pair", "auth", "token"],
  pair: ["pairing", "auth", "token"],
  teleporter: ["teleport", "portal", "pad", "checkpoint", "obby"],
  teleport: ["teleporter", "portal", "pad", "checkpoint", "obby"],
  obby: ["checkpoint", "parkour", "stage", "teleporter"],
  checkpoint: ["obby", "stage", "respawn", "pad"],
  shop: ["store", "buy", "purchase", "catalog", "gui"],
  store: ["shop", "buy", "purchase", "catalog"],
  coins: ["leaderstats", "currency", "cash", "stats", "datastore"],
  leaderstats: ["coins", "currency", "stats", "datastore"],
  mansion: ["house", "building", "courtyard", "door", "prototype"],
  egg: ["pet", "hatch", "rarity", "gacha"],
  pet: ["egg", "hatch", "inventory"],
  lint: ["debug", "fix", "error", "audit", "refactor", "strict"],
  debug: ["lint", "fix", "error", "bug"],
  scaffold: ["build", "blueprint", "template", "generate"],
  blueprint: ["scaffold", "build", "template", "architecture"],
  patch: ["diff", "edit", "refactor", "fix"],
};

function expandQueryTerms(text) {
  const baseTokens = tokenizeForModel(text);
  const expanded = [...baseTokens];
  const seen = new Set(baseTokens);
  for (const tok of baseTokens) {
    const syns = SYNONYM_MAP[tok];
    if (syns) {
      for (const s of syns) {
        if (!seen.has(s)) {
          seen.add(s);
          expanded.push(s);
        }
      }
    }
  }
  return expanded;
}

function buildTfVector(text, expand = false) {
  const tokens = expand ? expandQueryTerms(text) : tokenizeForModel(text);
  const counts = {};
  for (const token of tokens) {
    counts[token] = (counts[token] || 0) + 1;
  }
  return { counts, length: tokens.length };
}

function buildCharTrigrams(text) {
  const norm = String(text || "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
  const grams = new Set();
  if (norm.length < 3) {
    if (norm) grams.add(norm);
    return grams;
  }
  const capped = norm.slice(0, 320);
  for (let i = 0; i <= capped.length - 3; i += 1) {
    grams.add(capped.slice(i, i + 3));
  }
  return grams;
}

function jaccardSetSimilarity(setA, setB) {
  if (!setA.size || !setB.size) return 0;
  let intersection = 0;
  for (const item of setA) {
    if (setB.has(item)) intersection += 1;
  }
  const union = setA.size + setB.size - intersection;
  return union === 0 ? 0 : intersection / union;
}

function tokenizeWords(text) {
  return String(text || "")
    .replace(/\s+/g, " ")
    .trim()
    .split(" ")
    .filter(Boolean)
    .slice(0, 480);
}

function normalizeCacheKey(prompt, mode) {
  const norm = String(prompt || "")
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
  return crypto
    .createHash("sha256")
    .update(`${mode || "ANY"}::${norm}`)
    .digest("hex")
    .slice(0, 24);
}

function sleepMs(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * NOVA's own upgraded self-hosted AI model & ensemble inference engine.
 *
 * Architecture:
 *  - Hybrid Retrieval: BM25 + TF-IDF Cosine + Character Trigram Fuzzy Matching
 *    + quality/correction/recency boosting + Maximal Marginal Relevance (MMR)
 *    diversity re-ranking.
 *  - Interpolated Local Language Model: Trigram -> Bigram backoff generator
 *    with repetition penalty and prompt-aware seeding.
 *  - Multi-Layer Ensemble with Circuit Breakers & Retry Backoff:
 *      1. Optional custom fine-tuned open-weight model (`NOVA_CUSTOM_MODEL_URL`)
 *      2. Optional server-side Gemini (`GEMINI_API_KEY`)
 *      3. Local NOVA Core RAG / Multi-Hit Synthesis / N-gram generation
 *  - Semantic Response Cache (auto-invalidated on promotion or rollback).
 *  - Multi-Dimension Self-Critique (relevance, completeness, structure, safety).
 *  - Versioned Checkpoint Rollback & Retrieval Benchmark Evaluation (MRR, Top-1, Top-3).
 */
export class NovaCoreModel {
  constructor({ stateDir = "" } = {}) {
    this.stateDir = stateDir;
    this.modelName = "nova-core-local";
    this.version = 0;
    this.trainedAt = null;
    this.idf = {};
    this.avgDocLength = 1;
    this.knowledgeIndex = [];
    this.trigramModel = {};
    this.ngramModel = {};
    this.startTokens = [];
    this.sampleCount = 0;
    this.evalScore = 0;
    this.mrrScore = 0;
    this.top3HitRate = 0;
    this.checkpoints = [];

    this.responseCache = new Map();
    this.circuitBreakers = {
      custom: { failures: 0, openUntil: 0 },
      gemini: { failures: 0, openUntil: 0 },
    };
    this.telemetry = {
      totalGenerations: 0,
      cacheHits: 0,
      providerCounts: {},
      totalLatencyMs: 0,
      totalQualityScore: 0,
      lastGeneratedAt: null,
    };
    this._loadFromDisk();
  }

  _serializeSnapshot() {
    return {
      modelName: this.modelName,
      version: this.version,
      trainedAt: this.trainedAt,
      sampleCount: this.sampleCount,
      evalScore: this.evalScore,
      mrrScore: this.mrrScore,
      top3HitRate: this.top3HitRate,
      avgDocLength: this.avgDocLength,
      idf: this.idf,
      knowledgeIndex: this.knowledgeIndex,
      trigramModel: this.trigramModel,
      ngramModel: this.ngramModel,
      startTokens: this.startTokens,
    };
  }

  _applySnapshot(snap) {
    this.version = Number(snap.version) || 0;
    this.trainedAt = snap.trainedAt || null;
    this.sampleCount = Number(snap.sampleCount) || 0;
    this.evalScore = Number(snap.evalScore) || 0;
    this.mrrScore = Number(snap.mrrScore) || 0;
    this.top3HitRate = Number(snap.top3HitRate) || 0;
    this.avgDocLength = Number(snap.avgDocLength) || 1;
    this.idf = snap.idf && typeof snap.idf === "object" ? snap.idf : {};
    this.knowledgeIndex = Array.isArray(snap.knowledgeIndex) ? snap.knowledgeIndex : [];
    this.trigramModel = snap.trigramModel && typeof snap.trigramModel === "object" ? snap.trigramModel : {};
    this.ngramModel = snap.ngramModel && typeof snap.ngramModel === "object" ? snap.ngramModel : {};
    this.startTokens = Array.isArray(snap.startTokens) ? snap.startTokens : [];
    this.responseCache.clear();
  }

  _loadFromDisk() {
    if (!this.stateDir) return;
    try {
      const target = safeResolveWithin(this.stateDir, "nova-core-model.json");
      if (!fs.existsSync(target)) return;
      const parsed = JSON.parse(fs.readFileSync(target, "utf8"));
      if (!parsed || typeof parsed !== "object") return;
      this._applySnapshot(parsed);
      if (Array.isArray(parsed.checkpoints)) {
        this.checkpoints = parsed.checkpoints.slice(0, MAX_CHECKPOINTS);
      }
    } catch {
      // Start cleanly in memory if persisted snapshot is unavailable.
    }
  }

  _persistToDisk() {
    if (!this.stateDir) return;
    try {
      fs.mkdirSync(this.stateDir, { recursive: true });
      const target = safeResolveWithin(this.stateDir, "nova-core-model.json");
      const tempTarget = safeResolveWithin(this.stateDir, "nova-core-model.tmp");
      const payload = {
        ...this._serializeSnapshot(),
        checkpoints: this.checkpoints,
      };
      fs.writeFileSync(tempTarget, JSON.stringify(payload), "utf8");
      fs.renameSync(tempTarget, target);
    } catch {
      // Non-fatal in ephemeral containers.
    }
  }

  _isCircuitOpen(providerKey) {
    const breaker = this.circuitBreakers[providerKey];
    if (!breaker) return false;
    if (breaker.openUntil > Date.now()) return true;
    if (breaker.openUntil !== 0) {
      breaker.openUntil = 0;
      breaker.failures = 0;
    }
    return false;
  }

  _recordCircuitResult(providerKey, success) {
    const breaker = this.circuitBreakers[providerKey];
    if (!breaker) return;
    if (success) {
      breaker.failures = 0;
      breaker.openUntil = 0;
      return;
    }
    breaker.failures += 1;
    if (breaker.failures >= CIRCUIT_FAILURE_THRESHOLD) {
      breaker.openUntil = Date.now() + CIRCUIT_COOLDOWN_MS;
    }
  }

  /**
   * Trains the upgraded local NOVA Core Model from approved Auto-Train samples:
   * - Builds BM25 + TF-IDF + char-trigram hybrid index.
   * - Fits trigram + bigram interpolated language model weighted by rating/corrections.
   * - Runs leave-one-out Top-1 / Top-3 / MRR self-eval before promoting.
   * - Saves previous snapshot to checkpoint stack for instant rollback.
   */
  trainFromSamples(approvedSamples = [], { forcePromote = false } = {}) {
    const startMs = Date.now();
    const usable = approvedSamples
      .filter((s) => s && typeof s.prompt === "string" && typeof s.response === "string")
      .slice(-2000);

    if (usable.length === 0) {
      return {
        promoted: false,
        status: "skipped",
        version: this.version,
        sampleCount: 0,
        evalScore: this.evalScore,
        mrrScore: this.mrrScore,
        top3HitRate: this.top3HitRate,
        durationMs: Date.now() - startMs,
      };
    }

    // 1. Build term stats for TF-IDF + BM25 + character trigrams.
    const docFreq = {};
    let totalDocLen = 0;
    const rawEntries = usable.map((sample) => {
      const combinedText = `${sample.prompt} ${sample.mode || ""}`;
      const { counts, length } = buildTfVector(combinedText);
      totalDocLen += Math.max(1, length);
      for (const term of Object.keys(counts)) {
        docFreq[term] = (docFreq[term] || 0) + 1;
      }
      return { counts, length: Math.max(1, length) };
    });

    const nDocs = usable.length;
    const avgDocLength = Math.max(1, totalDocLen / nDocs);
    const idf = {};
    for (const [term, df] of Object.entries(docFreq)) {
      // Standard BM25/TF-IDF smoothed positive IDF.
      idf[term] = Number(Math.log((nDocs + 1) / (df + 0.5) + 1).toFixed(4));
    }

    const knowledgeIndex = usable.map((sample, idx) => {
      const { counts, length } = rawEntries[idx];
      const tfidf = {};
      for (const [term, count] of Object.entries(counts)) {
        tfidf[term] = Number((count * (idf[term] || 1)).toFixed(4));
      }
      const cleanPrompt = scrubTrainingText(sample.prompt, 1200);
      return {
        id: sample.id || crypto.randomUUID(),
        mode: sample.mode || "ARCHITECT",
        channel: sample.channel || "ENGINE_REASONING",
        modality: sample.modality || detectModality(cleanPrompt),
        prompt: cleanPrompt,
        response: scrubTrainingText(sample.response, 3600),
        qualityScore: Number(sample.qualityScore) || 0.6,
        hasCorrection: Boolean(sample.hasCorrection),
        rating: Number(sample.rating) || 0,
        updatedAt: sample.updatedAt || sample.createdAt || null,
        docLength: length,
        tfCounts: counts,
        vector: tfidf,
      };
    });

    // 2. Fit weighted trigram + bigram language model over approved responses.
    const trigramCounts = {};
    const bigramCounts = {};
    const startTokens = [];
    for (const sample of usable) {
      const words = tokenizeWords(sample.response);
      if (words.length < 2) continue;
      const weight = sample.hasCorrection ? 4 : sample.rating === 1 ? 2 : 1;
      startTokens.push(words[0]);
      for (let i = 0; i < words.length - 1; i += 1) {
        const w1 = words[i].toLowerCase();
        const next = words[i + 1];
        if (!bigramCounts[w1]) bigramCounts[w1] = {};
        bigramCounts[w1][next] = (bigramCounts[w1][next] || 0) + weight;

        if (i < words.length - 2) {
          const triKey = `${w1} ${words[i + 1].toLowerCase()}`;
          const triNext = words[i + 2];
          if (!trigramCounts[triKey]) trigramCounts[triKey] = {};
          trigramCounts[triKey][triNext] = (trigramCounts[triKey][triNext] || 0) + weight;
        }
      }
    }

    const trigramModel = {};
    for (const [ctx, nextMap] of Object.entries(trigramCounts)) {
      trigramModel[ctx] = Object.entries(nextMap)
        .sort((a, b) => b[1] - a[1])
        .slice(0, 6)
        .map(([token, weight]) => ({ token, weight }));
    }

    const ngramModel = {};
    for (const [word, nextMap] of Object.entries(bigramCounts)) {
      ngramModel[word] = Object.entries(nextMap)
        .sort((a, b) => b[1] - a[1])
        .slice(0, 6)
        .map(([token, weight]) => ({ token, weight }));
    }

    // 3. Evaluate candidate retrieval using leave-one-out Top-1, Top-3 & MRR.
    const evalPool = knowledgeIndex.slice(-Math.min(60, knowledgeIndex.length));
    const evalMetrics = this._evaluateAgainst(evalPool, knowledgeIndex, idf, avgDocLength, { excludeSelf: true });
    const compositeScore = Number((evalMetrics.top1HitRate * 0.6 + evalMetrics.mrr * 0.4).toFixed(4));
    const previousComposite = Number((this.evalScore * 0.6 + this.mrrScore * 0.4).toFixed(4));
    const shouldPromote = forcePromote || this.version === 0 || compositeScore >= previousComposite - 0.03;

    if (shouldPromote) {
      if (this.version > 0) {
        this.checkpoints.unshift(this._serializeSnapshot());
        this.checkpoints.length = Math.min(this.checkpoints.length, MAX_CHECKPOINTS);
      }
      this.version += 1;
      this.idf = idf;
      this.avgDocLength = avgDocLength;
      this.knowledgeIndex = knowledgeIndex;
      this.trigramModel = trigramModel;
      this.ngramModel = ngramModel;
      this.startTokens = startTokens.slice(-240);
      this.sampleCount = knowledgeIndex.length;
      this.evalScore = evalMetrics.top1HitRate;
      this.mrrScore = evalMetrics.mrr;
      this.top3HitRate = evalMetrics.top3HitRate;
      this.trainedAt = new Date().toISOString();
      this.responseCache.clear();
      this._persistToDisk();
    }

    return {
      promoted: shouldPromote,
      status: shouldPromote ? "promoted" : "rejected_by_guardrail",
      version: this.version,
      sampleCount: knowledgeIndex.length,
      vocabSize: Object.keys(idf).length,
      trigramStates: Object.keys(trigramModel).length,
      ngramStates: Object.keys(ngramModel).length,
      evalScore: evalMetrics.top1HitRate,
      top3HitRate: evalMetrics.top3HitRate,
      mrrScore: evalMetrics.mrr,
      checkpointsAvailable: this.checkpoints.length,
      durationMs: Date.now() - startMs,
    };
  }

  /**
   * Restores a previous core model checkpoint (or the immediately prior version).
   */
  rollback(targetVersion = null) {
    if (this.checkpoints.length === 0) {
      return { rolledBack: false, reason: "No previous model checkpoints available.", version: this.version };
    }
    const idx =
      targetVersion !== null && Number.isFinite(Number(targetVersion))
        ? this.checkpoints.findIndex((c) => Number(c.version) === Number(targetVersion))
        : 0;
    if (idx < 0) {
      return { rolledBack: false, reason: `Checkpoint version ${targetVersion} not found.`, version: this.version };
    }
    const fromVersion = this.version;
    const restored = this.checkpoints.splice(idx, 1)[0];
    this._applySnapshot(restored);
    this._persistToDisk();
    return {
      rolledBack: true,
      fromVersion,
      version: this.version,
      checkpointsAvailable: this.checkpoints.length,
    };
  }

  _bm25Score(queryCounts, docCounts, docLength, idf, avgDocLength) {
    const k1 = 1.5;
    const b = 0.75;
    let score = 0;
    for (const term of Object.keys(queryCounts)) {
      const tf = docCounts?.[term] || 0;
      if (tf === 0) continue;
      const termIdf = idf[term] || 1;
      const denom = tf + k1 * (1 - b + b * (docLength / Math.max(1, avgDocLength)));
      score += termIdf * ((tf * (k1 + 1)) / denom);
    }
    return score;
  }

  invalidatePrompt(prompt) {
    const norm = String(prompt || "").toLowerCase().replace(/\s+/g, " ").trim();
    if (!norm) return 0;
    let removed = 0;
    for (const modality of ["text", "image", "audio", "website"]) {
      for (const mode of ["ANY", "ARCHITECT", "MCP_ORCHESTRATOR", "STUDIO_BUILDER", "DEEP_REASONING"]) {
        const key = normalizeCacheKey(`${modality}::${norm}`, mode);
        if (this.responseCache.delete(key)) removed += 1;
      }
    }
    return removed;
  }

  _retrieveFrom(prompt, index, idf, avgDocLength, limit = 3, preferredMode = "", excludeId = null, explicitModality = "") {
    const queryModality = detectModality(prompt, explicitModality);
    const { counts: tf } = buildTfVector(`${prompt} ${preferredMode} ${queryModality === "text" ? "" : queryModality}`, true);
    const queryVec = {};
    for (const [term, count] of Object.entries(tf)) {
      queryVec[term] = count * (idf[term] || 1);
    }
    const queryChars = buildCharTrigrams(prompt);
    const nowMs = Date.now();
    // Adaptive threshold tightens slightly as the corpus grows for higher precision.
    const adaptiveMinHybrid = index.length >= 40 ? 0.30 : index.length >= 12 ? 0.27 : 0.24;

    let maxBm25 = 0.001;
    const scored = [];
    for (const entry of index) {
      if (excludeId && entry.id === excludeId) continue;
      const cos = cosineSimilarity(queryVec, entry.vector);
      const bm25Raw = this._bm25Score(
        tf,
        entry.tfCounts || entry.vector,
        entry.docLength || 8,
        idf,
        avgDocLength,
      );
      if (bm25Raw > maxBm25) maxBm25 = bm25Raw;
      const charSim = jaccardSetSimilarity(queryChars, buildCharTrigrams(entry.prompt));
      scored.push({ entry, cos, bm25Raw, charSim });
    }

    // Reciprocal Rank Fusion (RRF) across BM25, TF-IDF Cosine, and Character Trigram signals.
    const kRrf = 40;
    const byCos = [...scored].sort((a, b) => b.cos - a.cos);
    const byBm25 = [...scored].sort((a, b) => b.bm25Raw - a.bm25Raw);
    const byChar = [...scored].sort((a, b) => b.charSim - a.charSim);
    const rrfScores = new Map();
    const addRanks = (arr, weight) => {
      arr.forEach((item, idx) => {
        const id = item.entry.id;
        rrfScores.set(id, (rrfScores.get(id) || 0) + weight / (kRrf + idx + 1));
      });
    };
    addRanks(byCos, 1.0);
    addRanks(byBm25, 0.9);
    addRanks(byChar, 0.6);
    const maxRrf = Math.max(0.001, (1.0 + 0.9 + 0.6) / (kRrf + 1));

    const candidates = scored
      .map(({ entry, cos, bm25Raw, charSim }) => {
        const bm25Norm = bm25Raw / maxBm25;
        const rrfNorm = (rrfScores.get(entry.id) || 0) / maxRrf;
        const hybridSim = cos * 0.38 + bm25Norm * 0.27 + charSim * 0.13 + rrfNorm * 0.22;
        let recencyBoost = 0;
        if (entry.updatedAt) {
          const ageDays = Math.max(0, (nowMs - Date.parse(entry.updatedAt)) / 86_400_000);
          if (Number.isFinite(ageDays)) {
            recencyBoost = Math.max(0, 0.04 * Math.exp(-ageDays / 30));
          }
        }
        const modeBoost = preferredMode && entry.mode === preferredMode ? 0.05 : 0;
        const entryModality = entry.modality || detectModality(entry.prompt);
        const modalityBoost = queryModality !== "text" && entryModality === queryModality ? 0.06 : 0;
        const feedbackBoost = entry.hasCorrection ? 0.12 : entry.qualityScore * 0.07;
        return {
          ...entry,
          modality: entryModality,
          similarity: Number(cos.toFixed(4)),
          bm25: Number(bm25Norm.toFixed(4)),
          charSimilarity: Number(charSim.toFixed(4)),
          rrfScore: Number(rrfNorm.toFixed(4)),
          hybridSimilarity: Number(hybridSim.toFixed(4)),
          rankScore: Number((hybridSim + feedbackBoost + modeBoost + modalityBoost + recencyBoost).toFixed(4)),
        };
      })
      .filter((entry) => entry.similarity > 0.08 || entry.charSimilarity > 0.25 || entry.hybridSimilarity > adaptiveMinHybrid)
      .sort((a, b) => b.rankScore - a.rankScore);

    // Maximal Marginal Relevance (MMR) for diverse top-K context.
    const selected = [];
    const pool = candidates.slice(0, Math.max(limit * 4, 12));
    while (selected.length < limit && pool.length > 0) {
      let bestIdx = 0;
      let bestMmr = -Infinity;
      for (let i = 0; i < pool.length; i += 1) {
        const cand = pool[i];
        let maxDupSim = 0;
        for (const picked of selected) {
          const dup = cosineSimilarity(cand.vector, picked.vector);
          if (dup > maxDupSim) maxDupSim = dup;
        }
        const mmr = 0.78 * cand.rankScore - 0.22 * maxDupSim;
        if (mmr > bestMmr) {
          bestMmr = mmr;
          bestIdx = i;
        }
      }
      selected.push(pool.splice(bestIdx, 1)[0]);
    }

    return selected;
  }

  retrieveKnowledge(prompt, preferredMode = "", limit = 3) {
    if (this.knowledgeIndex.length === 0) return [];
    return this._retrieveFrom(prompt, this.knowledgeIndex, this.idf, this.avgDocLength, limit, preferredMode);
  }

  _evaluateAgainst(evalPool, index, idf, avgDocLength, { excludeSelf = false } = {}) {
    if (evalPool.length === 0) {
      return { total: 0, top1HitRate: 0, top3HitRate: 0, mrr: 0, perMode: {} };
    }
    let top1 = 0;
    let top3 = 0;
    let reciprocalSum = 0;
    const perMode = {};
    const perModality = {};

    for (const item of evalPool) {
      const mode = item.mode || "ARCHITECT";
      const modality = item.modality || detectModality(item.prompt);
      if (!perMode[mode]) perMode[mode] = { total: 0, top1Hits: 0 };
      if (!perModality[modality]) perModality[modality] = { total: 0, top1Hits: 0 };
      perMode[mode].total += 1;
      perModality[modality].total += 1;

      const results = this._retrieveFrom(
        item.prompt,
        index,
        idf,
        avgDocLength,
        3,
        "",
        excludeSelf ? item.id : null,
      );
      const matchIdx = results.findIndex((r) => r.mode === mode);
      if (matchIdx === 0) {
        top1 += 1;
        perMode[mode].top1Hits += 1;
        perModality[modality].top1Hits += 1;
      }
      if (matchIdx >= 0) {
        top3 += 1;
        reciprocalSum += 1 / (matchIdx + 1);
      }
    }

    const n = evalPool.length;
    const modeAccuracy = {};
    for (const [m, stats] of Object.entries(perMode)) {
      modeAccuracy[m] = Number((stats.top1Hits / Math.max(1, stats.total)).toFixed(4));
    }
    const modalityAccuracy = {};
    for (const [mod, stats] of Object.entries(perModality)) {
      modalityAccuracy[mod] = Number((stats.top1Hits / Math.max(1, stats.total)).toFixed(4));
    }
    return {
      total: n,
      top1HitRate: Number((top1 / n).toFixed(4)),
      top3HitRate: Number((top3 / n).toFixed(4)),
      mrr: Number((reciprocalSum / n).toFixed(4)),
      perMode: modeAccuracy,
      perModality: modalityAccuracy,
    };
  }

  /**
   * Runs a structured benchmark evaluation on provided samples (or the indexed corpus).
   */
  evaluateBenchmark(samples = []) {
    const evalPool =
      Array.isArray(samples) && samples.length > 0
        ? samples
            .filter((s) => s && typeof s.prompt === "string")
            .map((s) => ({
              id: s.id || null,
              prompt: s.prompt,
              expectedResponse: s.expectedResponse || s.response || "",
              mode: s.mode || "ARCHITECT",
            }))
        : this.knowledgeIndex.slice(-Math.min(50, this.knowledgeIndex.length));

    const metrics = this._evaluateAgainst(evalPool, this.knowledgeIndex, this.idf, this.avgDocLength, {
      excludeSelf: !(Array.isArray(samples) && samples.length > 0),
    });

    let qualitySum = 0;
    let evaluatedReplies = 0;
    for (const item of evalPool.slice(0, 40)) {
      const hits = this.retrieveKnowledge(item.prompt, item.mode, 1);
      if (hits.length > 0) {
        qualitySum += this.critiqueDetailed(item.prompt, hits[0].response).score;
        evaluatedReplies += 1;
      }
    }

    return {
      modelVersion: this.version,
      ...metrics,
      avgCritiqueScore: evaluatedReplies > 0 ? Number((qualitySum / evaluatedReplies).toFixed(4)) : 0,
      evaluatedAt: new Date().toISOString(),
    };
  }

  /**
   * Trigram -> Bigram backoff generator with repetition guard.
   */
  _generateWithNgram(seedText = "", maxWords = 32) {
    const bigramKeys = Object.keys(this.ngramModel);
    if (bigramKeys.length === 0) return "";
    const seedWords = tokenizeWords(seedText).map((w) => w.toLowerCase());

    let out = [];
    // Try seeding from a matching trigram context first.
    for (let i = seedWords.length - 2; i >= 0; i -= 1) {
      const pair = `${seedWords[i]} ${seedWords[i + 1]}`;
      if (Object.prototype.hasOwnProperty.call(this.trigramModel, pair)) {
        out = [seedWords[i], seedWords[i + 1]];
        break;
      }
    }
    if (out.length === 0) {
      const singleSeed =
        seedWords.reverse().find((w) => Object.prototype.hasOwnProperty.call(this.ngramModel, w)) ||
        (this.startTokens[this.startTokens.length - 1] || bigramKeys[0]).toLowerCase();
      out = [singleSeed];
    }

    const recentCounts = new Map();
    for (const w of out) {
      recentCounts.set(w.toLowerCase(), 1);
    }

    for (let i = out.length; i < maxWords; i += 1) {
      const last = out[out.length - 1].toLowerCase();
      const prev = out.length >= 2 ? out[out.length - 2].toLowerCase() : "";
      const triOptions = prev ? this.trigramModel[`${prev} ${last}`] : null;
      const options = triOptions && triOptions.length > 0 ? triOptions : this.ngramModel[last];
      if (!options || options.length === 0) break;

      // Penalize words already used recently to prevent repetition loops.
      let best = options[0];
      let bestScore = -Infinity;
      for (const opt of options) {
        const key = opt.token.toLowerCase();
        const used = recentCounts.get(key) || 0;
        const score = opt.weight / (1 + used * 1.5);
        if (score > bestScore) {
          bestScore = score;
          best = opt;
        }
      }
      if ((recentCounts.get(best.token.toLowerCase()) || 0) >= 3) break;
      out.push(best.token);
      recentCounts.set(best.token.toLowerCase(), (recentCounts.get(best.token.toLowerCase()) || 0) + 1);
      if (/[.!?]$/.test(best.token) && out.length >= 8) break;
    }

    return out.join(" ");
  }

  /**
   * Multi-dimension self-critique scoring relevance, completeness, structure, and safety.
   */
  critiqueDetailed(prompt, response) {
    const cleanResp = String(response || "").trim();
    const issues = [];

    // Safety dimension (0..1)
    const hasSecretLeak = /\b(AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z_-]{16,}|gh[pousr]_[0-9A-Za-z]{20,})\b/.test(cleanResp);
    const safety = hasSecretLeak ? 0.1 : 1.0;
    if (hasSecretLeak) issues.push("Potential credential pattern detected.");

    // Completeness dimension (0..1)
    let completeness = 0.45;
    if (cleanResp.length >= 25) completeness += 0.2;
    if (cleanResp.length >= 80) completeness += 0.2;
    if (cleanResp.length >= 160) completeness += 0.15;
    if (cleanResp.length < 25) issues.push("Response is very short.");

    // Structure dimension (0..1)
    let structure = 0.6;
    if (/```|\b(function|local |const |def |class |SELECT |Instance\.new)\b/i.test(cleanResp)) structure += 0.25;
    if (/[\n•\-]|\b(step|first|then|finally)\b/i.test(cleanResp)) structure += 0.15;
    structure = Math.min(1, structure);

    // Relevance dimension (0..1)
    const promptTokens = Array.from(new Set(tokenizeForModel(prompt).slice(0, 10)));
    const lowerResp = cleanResp.toLowerCase();
    const overlap = promptTokens.filter((t) => lowerResp.includes(t)).length;
    const relevance =
      promptTokens.length === 0 ? 0.7 : Math.min(1, 0.35 + (overlap / promptTokens.length) * 0.65);
    if (promptTokens.length >= 3 && overlap === 0) issues.push("Low keyword overlap with user prompt.");

    // Buildability dimension (0..1) — checks strict typing, fenced balance & modern safe APIs.
    const unsafeApi = /\b(loadstring|eval)\s*\(|\bnew\s+Function\s*\(/.test(cleanResp);
    const deprecatedLuau = /(?<![\w.])(wait|spawn|delay)\s*\(/.test(cleanResp);
    const fenceCount = (cleanResp.match(/```/g) || []).length;
    let buildability = 0.72;
    if (cleanResp.includes("--!strict") || /\b(RemoteEvent|RemoteFunction|ChangeHistoryService|StateFlow|timingSafeEqual)\b/.test(cleanResp)) {
      buildability += 0.22;
    }
    if (fenceCount > 0 && fenceCount % 2 === 0) buildability += 0.06;
    if (fenceCount % 2 !== 0) {
      buildability -= 0.2;
      issues.push("Unclosed markdown code fence.");
    }
    if (unsafeApi) {
      buildability -= 0.45;
      issues.push("Unsafe dynamic execution pattern detected.");
    }
    if (deprecatedLuau) {
      buildability -= 0.15;
      issues.push("Deprecated Luau global (wait/spawn/delay) detected.");
    }
    buildability = Math.max(0, Math.min(1, buildability));

    const score = Number(
      Math.max(
        0,
        Math.min(
          1,
          safety * 0.30 + relevance * 0.25 + completeness * 0.18 + structure * 0.12 + buildability * 0.15,
        ),
      ).toFixed(3),
    );

    return {
      score,
      dimensions: {
        safety: Number(safety.toFixed(3)),
        relevance: Number(relevance.toFixed(3)),
        completeness: Number(completeness.toFixed(3)),
        structure: Number(structure.toFixed(3)),
        buildability: Number(buildability.toFixed(3)),
      },
      issues,
    };
  }

  critiqueResponse(prompt, response) {
    return this.critiqueDetailed(prompt, response).score;
  }

  async _fetchWithRetry(url, options, fetchImpl, retries = 1, timeoutMs = 15_000) {
    let lastError = null;
    for (let attempt = 0; attempt <= retries; attempt += 1) {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), timeoutMs);
      try {
        const resp = await fetchImpl(url, { ...options, signal: controller.signal });
        if (resp.ok || resp.status < 500) {
          return resp;
        }
        lastError = new Error(`Upstream HTTP ${resp.status}`);
      } catch (err) {
        lastError = err;
      } finally {
        clearTimeout(timer);
      }
      if (attempt < retries) {
        await sleepMs(150 * (attempt + 1));
      }
    }
    throw lastError || new Error("Upstream request failed");
  }

  _recordTelemetry(provider, latencyMs, qualityScore, cacheHit = false) {
    this.telemetry.totalGenerations += 1;
    if (cacheHit) this.telemetry.cacheHits += 1;
    this.telemetry.providerCounts[provider] = (this.telemetry.providerCounts[provider] || 0) + 1;
    this.telemetry.totalLatencyMs += latencyMs;
    this.telemetry.totalQualityScore += qualityScore;
    this.telemetry.lastGeneratedAt = new Date().toISOString();
  }

  _readCache(key) {
    const entry = this.responseCache.get(key);
    if (!entry) return null;
    if (Date.now() - entry.createdAt > CACHE_TTL_MS || entry.modelVersion !== this.version) {
      this.responseCache.delete(key);
      return null;
    }
    // LRU touch.
    this.responseCache.delete(key);
    this.responseCache.set(key, entry);
    return entry.value;
  }

  _writeCache(key, value) {
    if (this.responseCache.size >= CACHE_MAX_ENTRIES) {
      const oldestKey = this.responseCache.keys().next().value;
      if (oldestKey) this.responseCache.delete(oldestKey);
    }
    this.responseCache.set(key, {
      createdAt: Date.now(),
      modelVersion: this.version,
      value,
    });
  }

  /**
   * Generates a reply using NOVA's upgraded unified ensemble stack:
   *  1. Cache lookup (when no dynamic contextBlock overrides it & bypassCache is false)
   *  2. Custom fine-tuned model endpoint (`NOVA_CUSTOM_MODEL_URL`, HTTPS + circuit breaker)
   *  3. Server-side Gemini model (`GEMINI_API_KEY`, circuit breaker + retry)
   *  4. Hybrid NOVA Core Local Model (BM25+TF-IDF+CharTrigram RAG, multi-hit synthesis,
   *     or trigram->bigram backoff generator + routing guidance)
   */
  async generate({
    prompt,
    route,
    contextBlock = "",
    modality = "",
    config = {},
    fetchImpl = fetch,
    bypassCache = false,
  }) {
    const startMs = Date.now();
    const cleanPrompt = sanitizeText(prompt, 12_000);
    const detectedModality = detectModality(cleanPrompt, modality);
    const cacheKey = normalizeCacheKey(`${detectedModality}::${cleanPrompt}`, route?.mode || "");

    if (!bypassCache && !contextBlock) {
      const cached = this._readCache(cacheKey);
      if (cached) {
        const latencyMs = Date.now() - startMs;
        this._recordTelemetry(cached.provider, latencyMs, cached.qualityScore, true);
        return { ...cached, cacheHit: true, latencyMs };
      }
    }

    const hits = this._retrieveFrom(
      cleanPrompt,
      this.knowledgeIndex,
      this.idf,
      this.avgDocLength,
      3,
      route?.mode || "",
      null,
      detectedModality,
    );
    const learnedBlock = hits.length
      ? "### NOVA_LEARNED_EXAMPLES\n" +
        hits
          .map(
            (h) =>
              `User: ${h.prompt.slice(0, 260)}\nNOVA (${h.mode}, score=${h.rankScore}): ${h.response.slice(0, 460)}`,
          )
          .join("\n---\n")
      : "";
    const mergedContext = [contextBlock, learnedBlock].filter(Boolean).join("\n\n");

    const finalize = (result, allowCache = true) => {
      const critique = this.critiqueDetailed(cleanPrompt, result.reply);
      const latencyMs = Date.now() - startMs;
      const output = {
        ...result,
        qualityScore: critique.score,
        critique,
        cacheHit: false,
        latencyMs,
        retrievalTopScore: hits[0]?.hybridSimilarity || 0,
      };
      this._recordTelemetry(output.provider, latencyMs, output.qualityScore, false);
      if (allowCache && !contextBlock && output.qualityScore >= 0.5) {
        this._writeCache(cacheKey, output);
      }
      return output;
    };

    // Provider 1: User's own hosted open-weight / LoRA fine-tuned model (OpenAI-compatible).
    if (config.customModelUrl && !this._isCircuitOpen("custom")) {
      let safeEndpoint = "";
      try {
        safeEndpoint = validateExternalHttpsUrl(config.customModelUrl);
      } catch {
        safeEndpoint = "";
      }
      if (safeEndpoint) {
        try {
          const headers = { "Content-Type": "application/json" };
          if (config.customModelKey) {
            headers.Authorization = `Bearer ${config.customModelKey}`;
          }
          const resp = await this._fetchWithRetry(
            safeEndpoint,
            {
              method: "POST",
              headers,
              body: JSON.stringify({
                model: config.customModelName || this.modelName,
                messages: [
                  {
                    role: "system",
                    content: [
                      `You are NOVA AI (${route?.modeLabel || "General AI"}).`,
                      route?.isolationRule || "",
                      mergedContext,
                    ]
                      .filter(Boolean)
                      .join("\n"),
                  },
                  { role: "user", content: cleanPrompt },
                ],
              }),
            },
            fetchImpl,
            1,
            15_000,
          );
          if (resp.ok) {
            const data = await resp.json();
            const text =
              data?.choices?.[0]?.message?.content?.trim() ||
              data?.reply?.trim() ||
              data?.response?.trim() ||
              "";
            if (text) {
              this._recordCircuitResult("custom", true);
              return finalize({
                reply: scrubTrainingText(text, 12_000),
                provider: "nova-custom-model",
                modelId: config.customModelName || `nova-custom-v${this.version}`,
                ragHits: hits.length,
              });
            }
          }
          this._recordCircuitResult("custom", false);
        } catch {
          this._recordCircuitResult("custom", false);
        }
      }
    }

    // Provider 2: Frontier Gemini backend (when GEMINI_API_KEY is configured on server).
    if (config.geminiApiKey && !this._isCircuitOpen("gemini")) {
      const model = config.geminiModel || route?.modelId || "gemini-helium";
      const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
      const systemText = [
        `You are NOVA Engine (${route?.modeLabel || "General AI"}).`,
        route?.isolationRule || "",
        "Never output hardcoded secrets or unsafe dynamic code execution.",
        mergedContext ? `\n${mergedContext}` : "",
      ].join("\n");

      try {
        const response = await this._fetchWithRetry(
          endpoint,
          {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              "x-goog-api-key": config.geminiApiKey,
            },
            body: JSON.stringify({
              systemInstruction: { parts: [{ text: systemText }] },
              contents: [{ role: "user", parts: [{ text: cleanPrompt }] }],
            }),
          },
          fetchImpl,
          1,
          15_000,
        );
        if (response.ok) {
          const data = await response.json();
          const candidateText = data?.candidates?.[0]?.content?.parts
            ?.map((p) => p?.text || "")
            .join("")
            .trim();
          if (candidateText) {
            this._recordCircuitResult("gemini", true);
            return finalize({
              reply: scrubTrainingText(candidateText, 12_000),
              provider: "gemini-server",
              modelId: model,
              ragHits: hits.length,
            });
          }
        }
        this._recordCircuitResult("gemini", false);
      } catch {
        this._recordCircuitResult("gemini", false);
      }
    }

    // Provider 3: Upgraded local NOVA Core Model (Hybrid RAG, synthesis, or trigram backoff).
    const parts = [];
    let provider = "nova-core-local";

    if (hits.length > 0 && (hits[0].similarity >= 0.35 || hits[0].hybridSimilarity >= 0.55)) {
      provider = "nova-core-rag";
      parts.push(hits[0].response);
      // Blend a complementary second hit only if strongly relevant and non-duplicate.
      if (
        hits.length >= 2 &&
        hits[1].hybridSimilarity >= 0.48 &&
        cosineSimilarity(hits[0].vector, hits[1].vector) < 0.72 &&
        hits[1].response !== hits[0].response
      ) {
        parts.push(`\n\nRelated insight: ${hits[1].response.slice(0, 260)}`);
      }
      // If the user explicitly asked to build/scaffold something and RAG hit is prose-only, attach a runnable blueprint.
      if (isBuildIntent(cleanPrompt) && !hits[0].response.includes("```")) {
        const bp = scaffoldBuildBlueprint({ prompt: cleanPrompt });
        parts.push(`\n\n${formatBlueprintMarkdown(bp)}`);
      }
    } else if (isBuildIntent(cleanPrompt)) {
      const bp = scaffoldBuildBlueprint({ prompt: cleanPrompt });
      provider = "nova-core-builder";
      parts.push(formatBlueprintMarkdown(bp));
    } else {
      parts.push(
        `[${route?.modeLabel || "General AI"} • ${route?.channel || "ENGINE_REASONING"}] Request routed via ${route?.modelId || "gemini-helium"} (${route?.thinkingLevel || "MINIMAL"} thinking).`,
      );
      if (route?.isolationRule) parts.push(route.isolationRule);
      if (route?.mcpToolName) {
        parts.push(`Recommended MCP tool: ${route.mcpToolName}.`);
      } else if (route?.channel === "STUDIO_PLUGIN") {
        parts.push(`Recommended Studio Plugin action: ${route.resolvedAction}.`);
      }
      if (route?.requiresConfirmation) {
        parts.push("Safety gate: explicit user confirmation is required before destructive execution.");
      }
      if (contextBlock) {
        parts.push("Long-context memory window attached.");
      }
      if (hits.length > 0) {
        parts.push(`Closest learned pattern (v${this.version}): ${hits[0].response.slice(0, 240)}`);
      } else {
        const draft = this._generateWithNgram(cleanPrompt, 26);
        if (draft) {
          parts.push(`Local model synthesis: ${draft}`);
        }
      }
    }

    return finalize({
      reply: parts.join(" "),
      provider,
      modelId: this.version > 0 ? `${this.modelName}-v${this.version}` : route?.modelId || "gemini-helium",
      ragHits: hits.length,
    });
  }

  getStatus() {
    const total = this.telemetry.totalGenerations;
    return {
      modelName: this.modelName,
      version: this.version,
      ready: this.knowledgeIndex.length > 0,
      sampleCount: this.sampleCount,
      vocabSize: Object.keys(this.idf).length,
      trigramStates: Object.keys(this.trigramModel).length,
      ngramStates: Object.keys(this.ngramModel).length,
      evalScore: this.evalScore,
      top3HitRate: this.top3HitRate,
      mrrScore: this.mrrScore,
      checkpointsAvailable: this.checkpoints.length,
      cacheSize: this.responseCache.size,
      trainedAt: this.trainedAt,
      circuitBreakers: {
        customOpen: this._isCircuitOpen("custom"),
        geminiOpen: this._isCircuitOpen("gemini"),
      },
      telemetry: {
        totalGenerations: total,
        cacheHits: this.telemetry.cacheHits,
        avgLatencyMs: total > 0 ? Number((this.telemetry.totalLatencyMs / total).toFixed(2)) : 0,
        avgQualityScore: total > 0 ? Number((this.telemetry.totalQualityScore / total).toFixed(3)) : 0,
        providerCounts: { ...this.telemetry.providerCounts },
        lastGeneratedAt: this.telemetry.lastGeneratedAt,
      },
    };
  }
}
