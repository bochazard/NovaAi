import crypto from "node:crypto";
import fs from "node:fs";
import { safeResolveWithin, sanitizeId, sanitizeText } from "./security.js";
import { BUILDER_CURRICULUM } from "./builder.js";

const VALID_MODES = new Set([
  "ARCHITECT",
  "MCP_ORCHESTRATOR",
  "STUDIO_BUILDER",
  "DEEP_REASONING",
]);

const VALID_CHANNELS = new Set([
  "ENGINE_REASONING",
  "MCP_PROTOCOL",
  "STUDIO_PLUGIN",
]);

const EXPORT_FORMATS = new Set(["messages", "alpaca", "gemini", "dpo"]);
const VALID_MODALITIES = new Set(["text", "image", "audio", "website"]);
const MAX_CHECKPOINTS = 5;

export function detectModality(prompt, explicitModality = "") {
  const normExplicit = String(explicitModality || "").toLowerCase().trim();
  if (VALID_MODALITIES.has(normExplicit)) return normExplicit;
  const text = String(prompt || "").toLowerCase();
  if (/https:\/\/[^\s]+/i.test(text) || /\b(website|webpage|web page|landing page|site url|analyze (this |the )?url|scrape|html page)\b/i.test(text)) {
    return "website";
  }
  if (/\b(mp3|wav|ogg|flac|m4a|audio clip|audio file|music track|listen to|beat|melody|chords|song|soundtrack|tempo|bpm)\b/i.test(text)) {
    return "audio";
  }
  if (/\b(image|photo|picture|screenshot|png|jpe?g|webp|gif|vision|what is in this|describe this picture)\b/i.test(text)) {
    return "image";
  }
  return "text";
}

const STOP_WORDS = new Set([
  "the", "and", "for", "that", "this", "with", "from", "your", "have", "will",
  "about", "into", "what", "when", "where", "how", "can", "you", "please",
  "just", "make", "need", "want", "like", "also", "then", "than", "them",
]);

const SECRET_PATTERNS = [
  /AIza[0-9A-Za-z_-]{20,}/g,
  /sk-[0-9A-Za-z_-]{16,}/g,
  /gh[pousr]_[0-9A-Za-z]{20,}/g,
  /Bearer\s+[A-Za-z0-9._~+/=-]{12,}/gi,
  /(?:api[_-]?key|secret|token|password|passwd)\s*[:=]\s*["']?[^\s"']{6,}["']?/gi,
  /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g,
];

/**
 * Scrubs potential API keys, bearer tokens, inline credentials, and email addresses
 * before any prompt or response enters training data or model exports.
 */
export function scrubTrainingText(raw, maxLen = 8000) {
  let clean = sanitizeText(raw, maxLen);
  if (!clean) return "";
  for (const pattern of SECRET_PATTERNS) {
    clean = clean.replace(pattern, "[REDACTED]");
  }
  return clean;
}

export function tokenizeForModel(text) {
  const tokens = String(text || "")
    .toLowerCase()
    .split(/[^a-z0-9_]+/)
    .filter((token) => token.length >= 2 && !STOP_WORDS.has(token));

  // Include bigrams so short phrases like "roblox studio" or "unit test" carry strong signal.
  const features = [...tokens];
  for (let i = 0; i < tokens.length - 1 && i < 64; i += 1) {
    features.push(`${tokens[i]}_${tokens[i + 1]}`);
  }
  return features;
}

function hashSample(prompt, mode) {
  return crypto
    .createHash("sha256")
    .update(`${mode}::${prompt.toLowerCase().replace(/\s+/g, " ").trim()}`)
    .digest("hex")
    .slice(0, 16);
}

function tokenJaccard(tokensA, tokensB) {
  const setA = new Set(tokensA);
  const setB = new Set(tokensB);
  if (!setA.size || !setB.size) return 0;
  let shared = 0;
  for (const t of setA) {
    if (setB.has(t)) shared += 1;
  }
  return shared / (setA.size + setB.size - shared);
}

/**
 * Generates safe deterministic prompt paraphrases for high-value examples
 * (corrections & thumbs-up samples) without fabricating factual content.
 */
function augmentPromptVariants(sample) {
  const base = sample.prompt.trim();
  if (base.length < 16 || base.length > 500) return [];
  const lower = base.toLowerCase();
  const variants = [];
  if (!lower.startsWith("help me ") && !lower.startsWith("can you ")) {
    variants.push({ ...sample, prompt: `Help me ${base.charAt(0).toLowerCase()}${base.slice(1)}`, weight: 1, augmented: true });
  }
  if (sample.mode === "STUDIO_BUILDER" && !lower.includes("roblox")) {
    variants.push({ ...sample, prompt: `${base} in Roblox Studio`, weight: 1, augmented: true });
  }
  if (sample.modality === "website" && !lower.includes("website") && !lower.includes("webpage")) {
    variants.push({ ...sample, prompt: `Analyze website: ${base}`, weight: 1, augmented: true });
  }
  if (sample.modality === "audio" && !lower.includes("audio") && !lower.includes("music")) {
    variants.push({ ...sample, prompt: `Analyze music audio: ${base}`, weight: 1, augmented: true });
  }
  if (sample.modality === "image" && !lower.includes("image") && !lower.includes("photo")) {
    variants.push({ ...sample, prompt: `Analyze image: ${base}`, weight: 1, augmented: true });
  }
  return variants.slice(0, 1);
}

/**
 * TF-IDF Weighted Multinomial Naive Bayes Classifier with class-balanced smoothing
 * and temperature-calibrated softmax probabilities.
 */
function trainWeightedNaiveBayes(samples) {
  const classCounts = {};
  const classTokenTotals = {};
  const tokenCountsByClass = {};
  const docFreq = {};
  const vocabulary = new Set();

  const tokenizedSamples = samples.map((sample) => {
    const tokens = tokenizeForModel(sample.prompt);
    const unique = new Set(tokens);
    for (const tok of unique) {
      docFreq[tok] = (docFreq[tok] || 0) + 1;
    }
    return { sample, tokens };
  });

  const nDocs = Math.max(1, tokenizedSamples.length);
  const idf = {};
  for (const [tok, df] of Object.entries(docFreq)) {
    idf[tok] = Math.log((nDocs + 1) / (df + 1) + 1);
  }

  for (const { sample, tokens } of tokenizedSamples) {
    const label = VALID_MODES.has(sample.mode) ? sample.mode : "ARCHITECT";
    const weight = Math.max(1, Math.min(5, Math.round(sample.weight || 1)));
    classCounts[label] = (classCounts[label] || 0) + weight;
    classTokenTotals[label] = classTokenTotals[label] || 0;
    tokenCountsByClass[label] = tokenCountsByClass[label] || {};

    for (const token of tokens) {
      const tfidfWeight = weight * (idf[token] || 1);
      vocabulary.add(token);
      tokenCountsByClass[label][token] = (tokenCountsByClass[label][token] || 0) + tfidfWeight;
      classTokenTotals[label] += tfidfWeight;
    }
  }

  const vocabSize = Math.max(1, vocabulary.size);
  const numClasses = Math.max(1, Object.keys(classCounts).length);
  const totalWeight = Object.values(classCounts).reduce((a, b) => a + b, 0) || 1;
  const priors = {};
  const tokenLogProbs = {};

  for (const label of Object.keys(classCounts)) {
    // Blend empirical prior with uniform prior so minority modes remain reachable.
    const empirical = classCounts[label] / totalWeight;
    const balancedPrior = 0.7 * empirical + 0.3 * (1 / numClasses);
    priors[label] = Math.log(balancedPrior);
    tokenLogProbs[label] = {};
    const denom = classTokenTotals[label] + vocabSize;
    for (const token of vocabulary) {
      const count = tokenCountsByClass[label][token] || 0;
      tokenLogProbs[label][token] = Math.log((count + 1) / denom);
    }
  }

  return {
    classCounts,
    priors,
    tokenLogProbs,
    defaultLogProb: Object.fromEntries(
      Object.keys(classCounts).map((label) => [label, Math.log(1 / (classTokenTotals[label] + vocabSize))]),
    ),
    vocabSize,
  };
}

function predictWithModel(model, prompt, temperature = 1.0) {
  if (!model || !model.priors || Object.keys(model.priors).length === 0) {
    return null;
  }
  const tokens = tokenizeForModel(prompt);
  if (tokens.length === 0) return null;

  const labels = Object.keys(model.priors);
  const logScores = {};
  let maxLog = -Infinity;
  const temp = Math.max(0.25, Math.min(4.0, Number(temperature) || 1.0));

  for (const label of labels) {
    let score = model.priors[label];
    const table = model.tokenLogProbs[label] || {};
    const fallback = model.defaultLogProb[label] ?? -10;
    for (const token of tokens) {
      score += Object.prototype.hasOwnProperty.call(table, token) ? table[token] : fallback;
    }
    logScores[label] = score / temp;
    if (logScores[label] > maxLog) maxLog = logScores[label];
  }

  const exps = {};
  let sumExp = 0;
  for (const label of labels) {
    const val = Math.exp(logScores[label] - maxLog);
    exps[label] = val;
    sumExp += val;
  }

  let bestLabel = labels[0];
  let bestProb = 0;
  let entropy = 0;
  const probabilities = {};
  for (const label of labels) {
    const prob = sumExp > 0 ? exps[label] / sumExp : 0;
    probabilities[label] = Number(prob.toFixed(4));
    if (prob > 0) entropy -= prob * Math.log(prob);
    if (prob > bestProb) {
      bestProb = prob;
      bestLabel = label;
    }
  }

  const maxEntropy = labels.length > 1 ? Math.log(labels.length) : 1;
  const uncertainty = Number(Math.max(0, Math.min(1, entropy / maxEntropy)).toFixed(4));

  return {
    mode: bestLabel,
    confidence: Number(bestProb.toFixed(4)),
    uncertainty,
    probabilities,
  };
}

function scoreCandidate({ prompt, response, rating, hasCorrection }) {
  let score = 0.45;
  if (prompt.length >= 12) score += 0.1;
  if (response.length >= 24) score += 0.1;
  if (/```|\b(function|local |const |class |SELECT |Instance\.new|RemoteEvent|StateFlow)\b/i.test(response)) score += 0.08;
  // Reward modern, safe building practices so Auto-Train reinforces high-quality code.
  if (response.includes("--!strict") || /\b(pcall|task\.wait|ChangeHistoryService|timingSafeEqual|collectAsStateWithLifecycle)\b/.test(response)) {
    score += 0.07;
  }
  // Penalize unsafe dynamic execution or deprecated Luau globals unless explicitly explaining a fix.
  const isFixExplanation = /\b(replace|avoid|never|instead of|unsafe|deprecated)\b/i.test(response);
  if (!isFixExplanation && /\b(loadstring|eval)\s*\(|\bnew\s+Function\s*\(/.test(response)) {
    score -= 0.4;
  }
  if (!isFixExplanation && /(?<![\w.])(wait|spawn|delay)\s*\(/.test(response)) {
    score -= 0.12;
  }
  if (rating === 1) score += 0.25;
  if (rating === -1 && !hasCorrection) score -= 0.45;
  if (hasCorrection) score += 0.3;
  return Number(Math.max(0, Math.min(1, score)).toFixed(3));
}

/**
 * NOVA Auto-Train Engine (Upgraded):
 * - Scrubs secrets/emails from every interaction & feedback record.
 * - Exact SHA-256 + near-duplicate Jaccard deduplication.
 * - Active-learning uncertainty scoring & review queue (`/api/engine/autotrain/queue`).
 * - TF-IDF weighted, class-balanced Naive Bayes router with safe prompt augmentation
 *   and K-fold cross-validation (up to 5 folds).
 * - Jointly retrains `NovaCoreModel` and writes scrubbed JSONL snapshots.
 * - Tracks DPO preference pairs (`rejectedResponse` vs `response`) for `?format=dpo` export.
 * - Detects accuracy/uncertainty drift and supports instant checkpoint rollback.
 */
export class NovaAutoTrainEngine {
  constructor({
    stateDir = "",
    enabled = true,
    threshold = 8,
    minQualityScore = 0.55,
    maxSamples = 3000,
    maxRunsHistory = 60,
    coreModel = null,
    intervalMs = 0,
    enableAugmentation = true,
  } = {}) {
    this.stateDir = stateDir;
    this.coreModel = coreModel;
    this.config = {
      enabled: Boolean(enabled),
      threshold: Math.max(2, Math.min(500, Number(threshold) || 8)),
      minQualityScore: Math.max(0.1, Math.min(0.95, Number(minQualityScore) || 0.55)),
      maxSamples: Math.max(50, Math.min(15_000, Number(maxSamples) || 3000)),
      intervalMs: Math.max(0, Number(intervalMs) || 0),
      enableAugmentation: Boolean(enableAugmentation),
    };
    this.maxRunsHistory = maxRunsHistory;
    this.samples = [];
    this.sampleHashes = new Map();
    this.samplesSinceLastTrain = 0;
    this.schedulerTimer = null;
    this.driftAlert = false;
    this.checkpoints = [];
    this.adapter = {
      version: 0,
      model: null,
      evalAccuracy: 0,
      cvFolds: 0,
      sampleCount: 0,
      trainedAt: null,
      classDistribution: {},
    };
    this.runs = [];
    this._loadFromDisk();
  }

  setCoreModel(coreModel) {
    this.coreModel = coreModel;
  }

  startScheduler(intervalMs = this.config.intervalMs) {
    this.stopScheduler();
    const ms = Number(intervalMs) || 0;
    if (ms < 10_000) return false;
    this.config.intervalMs = ms;
    this.schedulerTimer = setInterval(() => {
      if (this.config.enabled && (this.samplesSinceLastTrain > 0 || this.driftAlert)) {
        this.runTrainingCycle({ trigger: "scheduled_background" });
      }
    }, ms);
    if (typeof this.schedulerTimer.unref === "function") {
      this.schedulerTimer.unref();
    }
    return true;
  }

  stopScheduler() {
    if (this.schedulerTimer) {
      clearInterval(this.schedulerTimer);
      this.schedulerTimer = null;
    }
    this.config.intervalMs = 0;
  }

  _writeLatestDatasetSnapshot() {
    if (!this.stateDir) return false;
    try {
      const exported = this.exportDataset("messages");
      if (exported.count === 0) return false;
      fs.mkdirSync(this.stateDir, { recursive: true });
      const target = this._stateFilePath("nova-autotrain-latest.jsonl");
      const tempTarget = this._stateFilePath("nova-autotrain-latest.tmp");
      fs.writeFileSync(tempTarget, exported.jsonl, "utf8");
      fs.renameSync(tempTarget, target);

      const dpo = this.exportDataset("dpo");
      if (dpo.count > 0) {
        const dpoTarget = this._stateFilePath("nova-autotrain-dpo-latest.jsonl");
        const dpoTemp = this._stateFilePath("nova-autotrain-dpo-latest.tmp");
        fs.writeFileSync(dpoTemp, dpo.jsonl, "utf8");
        fs.renameSync(dpoTemp, dpoTarget);
      }
      return true;
    } catch {
      return false;
    }
  }

  _stateFilePath(fileName) {
    return safeResolveWithin(this.stateDir, fileName);
  }

  _loadFromDisk() {
    if (!this.stateDir) return;
    try {
      const target = this._stateFilePath("autotrain-state.json");
      if (!fs.existsSync(target)) return;
      const parsed = JSON.parse(fs.readFileSync(target, "utf8"));
      if (!parsed || typeof parsed !== "object") return;
      if (parsed.config && typeof parsed.config === "object") {
        this.updateConfig(parsed.config, { persist: false });
      }
      if (Array.isArray(parsed.samples)) {
        this.samples = parsed.samples.slice(-this.config.maxSamples);
        this.sampleHashes.clear();
        for (const s of this.samples) {
          if (s?.hash) this.sampleHashes.set(s.hash, s);
        }
      }
      if (parsed.adapter && typeof parsed.adapter === "object") {
        this.adapter = { ...this.adapter, ...parsed.adapter };
      }
      if (Array.isArray(parsed.checkpoints)) {
        this.checkpoints = parsed.checkpoints.slice(0, MAX_CHECKPOINTS);
      }
      if (Array.isArray(parsed.runs)) {
        this.runs = parsed.runs.slice(0, this.maxRunsHistory);
      }
      if (Number.isFinite(parsed.samplesSinceLastTrain)) {
        this.samplesSinceLastTrain = Math.max(0, parsed.samplesSinceLastTrain);
      }
      this.driftAlert = Boolean(parsed.driftAlert);
    } catch {
      // Start cleanly in memory if state file is missing or malformed.
    }
  }

  _persistToDisk() {
    if (!this.stateDir) return;
    try {
      fs.mkdirSync(this.stateDir, { recursive: true });
      const target = this._stateFilePath("autotrain-state.json");
      const tempTarget = this._stateFilePath("autotrain-state.tmp");
      const payload = {
        config: this.config,
        samples: this.samples,
        samplesSinceLastTrain: this.samplesSinceLastTrain,
        adapter: this.adapter,
        checkpoints: this.checkpoints,
        driftAlert: this.driftAlert,
        runs: this.runs,
      };
      fs.writeFileSync(tempTarget, JSON.stringify(payload, null, 2), "utf8");
      fs.renameSync(tempTarget, target);
    } catch {
      // Non-fatal in read-only or ephemeral containers.
    }
  }

  updateConfig(patch = {}, { persist = true } = {}) {
    if (typeof patch.enabled === "boolean") {
      this.config.enabled = patch.enabled;
    }
    if (typeof patch.enableAugmentation === "boolean") {
      this.config.enableAugmentation = patch.enableAugmentation;
    }
    if (patch.threshold !== undefined) {
      const val = Number.parseInt(String(patch.threshold), 10);
      if (Number.isFinite(val)) {
        this.config.threshold = Math.max(2, Math.min(500, val));
      }
    }
    if (patch.minQualityScore !== undefined) {
      const val = Number(patch.minQualityScore);
      if (Number.isFinite(val)) {
        this.config.minQualityScore = Math.max(0.1, Math.min(0.95, val));
      }
    }
    if (patch.maxSamples !== undefined) {
      const val = Number.parseInt(String(patch.maxSamples), 10);
      if (Number.isFinite(val)) {
        this.config.maxSamples = Math.max(50, Math.min(15_000, val));
      }
    }
    if (persist) this._persistToDisk();
    return { ...this.config };
  }

  _findNearDuplicate(cleanPrompt, normalizedMode) {
    const promptTokens = tokenizeForModel(cleanPrompt);
    if (promptTokens.length < 4) return null;
    const recent = this.samples.slice(-120);
    for (let i = recent.length - 1; i >= 0; i -= 1) {
      const candidate = recent[i];
      if (candidate.mode !== normalizedMode) continue;
      if (tokenJaccard(promptTokens, tokenizeForModel(candidate.prompt)) >= 0.92) {
        return candidate;
      }
    }
    return null;
  }

  /**
   * Records a chat turn or explicit user feedback sample (plus optional rejectedResponse for DPO).
   * Sensitive secrets and emails are scrubbed before storage.
   */
  recordInteraction({
    projectId = "default-project",
    prompt = "",
    response = "",
    correctedResponse = "",
    rejectedResponse = "",
    mode = "ARCHITECT",
    channel = "ENGINE_REASONING",
    rating = 0,
    source = "auto_capture",
    modality = "",
    tags = [],
  } = {}) {
    const cleanPrompt = scrubTrainingText(prompt, 6000);
    const cleanCorrection = scrubTrainingText(correctedResponse, 8000);
    const cleanOriginal = scrubTrainingText(response, 8000);
    const cleanExplicitRejected = scrubTrainingText(rejectedResponse, 8000);
    const cleanResponse = cleanCorrection || cleanOriginal;

    if (!cleanPrompt || !cleanResponse) {
      return { recorded: false, reason: "Prompt and response are required." };
    }

    const normalizedMode = VALID_MODES.has(String(mode).toUpperCase())
      ? String(mode).toUpperCase()
      : "ARCHITECT";
    const normalizedChannel = VALID_CHANNELS.has(String(channel).toUpperCase())
      ? String(channel).toUpperCase()
      : "ENGINE_REASONING";
    const normalizedModality = detectModality(cleanPrompt, modality);
    const normalizedRating = rating === 1 || rating === -1 ? rating : 0;
    const hasCorrection = Boolean(cleanCorrection);
    const inferredRejected =
      cleanExplicitRejected ||
      (hasCorrection && cleanOriginal && cleanOriginal !== cleanCorrection ? cleanOriginal : "");

    const qualityScore = scoreCandidate({
      prompt: cleanPrompt,
      response: cleanResponse,
      rating: normalizedRating,
      hasCorrection,
    });

    const pred = this.adapter.model ? predictWithModel(this.adapter.model, cleanPrompt) : null;
    const uncertainty = pred ? pred.uncertainty : 0.75;

    const hash = hashSample(cleanPrompt, normalizedMode);
    const existing = this.sampleHashes.get(hash) || this._findNearDuplicate(cleanPrompt, normalizedMode);

    if (existing) {
      if (hasCorrection) {
        if (!existing.rejectedResponse && existing.response && existing.response !== cleanCorrection) {
          existing.rejectedResponse = existing.response;
        }
        existing.response = cleanCorrection;
        existing.hasCorrection = true;
      }
      if (inferredRejected && !existing.rejectedResponse && inferredRejected !== existing.response) {
        existing.rejectedResponse = inferredRejected;
      }
      if (normalizedRating !== 0) {
        existing.rating = normalizedRating;
      }
      existing.qualityScore = Math.max(existing.qualityScore, qualityScore);
      existing.uncertainty = uncertainty;
      existing.weight = Math.min(5, (existing.weight || 1) + (hasCorrection || normalizedRating === 1 ? 1 : 0));
      existing.approved = existing.qualityScore >= this.config.minQualityScore;
      existing.updatedAt = new Date().toISOString();
      if ((hasCorrection || normalizedRating === -1) && this.coreModel && typeof this.coreModel.invalidatePrompt === "function") {
        this.coreModel.invalidatePrompt(cleanPrompt);
      }
      this._persistToDisk();
      return {
        recorded: true,
        updated: true,
        deduped: existing.hash !== hash,
        sample: this._publicSample(existing),
        autoTrainTriggered: false,
        run: null,
      };
    }

    const approved = qualityScore >= this.config.minQualityScore && (normalizedRating !== -1 || hasCorrection);
    const sample = {
      id: crypto.randomUUID(),
      hash,
      projectId: sanitizeId(projectId, "default-project", 64),
      prompt: cleanPrompt,
      response: cleanResponse,
      rejectedResponse: inferredRejected,
      mode: normalizedMode,
      channel: normalizedChannel,
      modality: normalizedModality,
      rating: normalizedRating,
      hasCorrection,
      qualityScore,
      uncertainty,
      weight: hasCorrection ? 4 : normalizedRating === 1 ? 2 : 1,
      approved,
      source: sanitizeText(source, 32) || "auto_capture",
      tags: Array.isArray(tags)
        ? tags.slice(0, 8).map((t) => sanitizeText(String(t), 32)).filter(Boolean)
        : [],
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };

    this.samples.push(sample);
    this.sampleHashes.set(hash, sample);

    while (this.samples.length > this.config.maxSamples) {
      const evicted = this.samples.shift();
      if (evicted?.hash) this.sampleHashes.delete(evicted.hash);
    }

    let autoTrainRun = null;
    if (approved) {
      this.samplesSinceLastTrain += 1;
      const effectiveThreshold = this.driftAlert
        ? Math.max(2, Math.floor(this.config.threshold / 2))
        : this.config.threshold;
      if (this.config.enabled && this.samplesSinceLastTrain >= effectiveThreshold) {
        autoTrainRun = this.runTrainingCycle({ trigger: this.driftAlert ? "drift_auto_retrain" : "auto_threshold" });
      }
    }

    if ((hasCorrection || normalizedRating === -1) && this.coreModel && typeof this.coreModel.invalidatePrompt === "function") {
      this.coreModel.invalidatePrompt(cleanPrompt);
    }
    this._persistToDisk();
    return {
      recorded: true,
      updated: false,
      deduped: false,
      sample: this._publicSample(sample),
      autoTrainTriggered: Boolean(autoTrainRun),
      run: autoTrainRun,
    };
  }

  _publicSample(sample) {
    return {
      id: sample.id,
      projectId: sample.projectId,
      mode: sample.mode,
      channel: sample.channel,
      modality: sample.modality || detectModality(sample.prompt),
      rating: sample.rating,
      hasCorrection: sample.hasCorrection,
      hasPreferencePair: Boolean(sample.rejectedResponse),
      qualityScore: sample.qualityScore,
      uncertainty: sample.uncertainty ?? 0.5,
      approved: sample.approved,
      source: sample.source,
      createdAt: sample.createdAt,
    };
  }

  _approvedSamples() {
    return this.samples.filter((s) => s.approved);
  }

  /**
   * Returns highest-value samples needing human verification/correction (active learning queue).
   */
  getActiveLearningQueue(limit = 15) {
    const safeLimit = Math.max(1, Math.min(50, Number(limit) || 15));
    return [...this.samples]
      .map((sample) => {
        const pred = this.adapter.model ? predictWithModel(this.adapter.model, sample.prompt) : null;
        const uncertainty = pred ? pred.uncertainty : sample.uncertainty ?? 0.75;
        const priority =
          (sample.rating === -1 && !sample.hasCorrection ? 0.5 : 0) +
          (!sample.approved ? 0.25 : 0) +
          uncertainty * 0.6 +
          (sample.hasCorrection ? -0.15 : 0);
        return {
          id: sample.id,
          mode: sample.mode,
          predictedMode: pred?.mode || sample.mode,
          promptPreview: sample.prompt.slice(0, 160),
          rating: sample.rating,
          approved: sample.approved,
          hasCorrection: sample.hasCorrection,
          uncertainty: Number(uncertainty.toFixed(4)),
          priorityScore: Number(priority.toFixed(4)),
          updatedAt: sample.updatedAt,
        };
      })
      .sort((a, b) => b.priorityScore - a.priorityScore)
      .slice(0, safeLimit);
  }

  /**
   * Analyzes which core builder skills are missing or weak in the training corpus.
   */
  getCurriculumGaps() {
    const skills = BUILDER_CURRICULUM.map((item) => {
      const keywords = item.skill.split("_").filter(Boolean);
      const matches = this.samples.filter((s) => {
        if (Array.isArray(s.tags) && s.tags.includes(item.skill)) return true;
        const lower = `${s.prompt} ${s.response}`.toLowerCase();
        return keywords.some((kw) => lower.includes(kw));
      });
      const avgQuality = matches.length
        ? Number((matches.reduce((sum, s) => sum + (s.qualityScore || 0), 0) / matches.length).toFixed(3))
        : 0;
      const status = matches.length === 0 ? "missing" : avgQuality < 0.72 ? "needs_boost" : "strong";
      return {
        skill: item.skill,
        mode: item.mode,
        channel: item.channel,
        sampleCount: matches.length,
        avgQuality,
        status,
        recommendedPrompt: item.prompt,
      };
    });
    const covered = skills.filter((s) => s.status !== "missing").length;
    return {
      totalSkills: skills.length,
      coveredSkills: covered,
      coverageRatio: Number((covered / Math.max(1, skills.length)).toFixed(3)),
      skills,
    };
  }

  /**
   * Seeds the verified built-in builder curriculum into Auto-Train and runs a full training cycle.
   */
  seedBuilderCurriculum({ triggerTrain = true, forcePromote = false } = {}) {
    let seeded = 0;
    let updated = 0;
    for (const item of BUILDER_CURRICULUM) {
      const res = this.recordInteraction({
        projectId: "nova-builder-curriculum",
        prompt: item.prompt,
        response: item.response,
        mode: item.mode,
        channel: item.channel,
        rating: 1,
        source: "builder_curriculum",
        tags: ["builder", item.skill],
      });
      if (res.recorded) {
        if (res.updated) updated += 1;
        else seeded += 1;
      }
    }
    const run = triggerTrain
      ? this.runTrainingCycle({ trigger: "builder_curriculum_seed", forcePromote })
      : null;
    return {
      seeded,
      updated,
      totalCurriculumItems: BUILDER_CURRICULUM.length,
      run,
      curriculum: this.getCurriculumGaps(),
    };
  }

  /**
   * Trains and evaluates a new upgraded NOVA router adapter + local NovaCoreModel.
   * Uses stratified K-fold cross-validation (up to 5 folds) when >= 10 samples exist,
   * safe prompt augmentation, accuracy guardrail, and checkpoint rollback snapshots.
   */
  runTrainingCycle({ trigger = "manual", forcePromote = false } = {}) {
    const startMs = Date.now();
    const approved = this._approvedSamples();

    if (approved.length < 2) {
      const skippedRun = {
        runId: crypto.randomUUID(),
        version: this.adapter.version,
        status: "skipped",
        trigger,
        reason: "At least 2 approved training samples are required.",
        sampleCount: approved.length,
        evalAccuracy: this.adapter.evalAccuracy,
        promoted: false,
        durationMs: Date.now() - startMs,
        createdAt: new Date().toISOString(),
      };
      this.runs.unshift(skippedRun);
      this.runs.length = Math.min(this.runs.length, this.maxRunsHistory);
      this._persistToDisk();
      return skippedRun;
    }

    // Build augmented training pool from high-value samples (corrections or thumbs-up).
    const augmentedPool = [...approved];
    let augmentedCount = 0;
    if (this.config.enableAugmentation) {
      for (const sample of approved) {
        if (sample.hasCorrection || sample.rating === 1) {
          const extras = augmentPromptVariants(sample);
          augmentedPool.push(...extras);
          augmentedCount += extras.length;
        }
      }
    }

    // K-fold cross-validation when >= 10 approved samples exist; otherwise deterministic split.
    const cvFolds = approved.length >= 10 ? Math.min(5, Math.floor(approved.length / 2)) : 1;
    let totalCorrect = 0;
    let totalEvaluated = 0;

    if (cvFolds >= 2) {
      for (let fold = 0; fold < cvFolds; fold += 1) {
        const foldTrain = [];
        const foldEval = [];
        approved.forEach((sample, idx) => {
          if (idx % cvFolds === fold) foldEval.push(sample);
          else foldTrain.push(sample);
        });
        if (foldTrain.length < 2 || foldEval.length === 0) continue;
        const foldModel = trainWeightedNaiveBayes(foldTrain);
        for (const item of foldEval) {
          const pred = predictWithModel(foldModel, item.prompt);
          if (pred && pred.mode === item.mode) totalCorrect += 1;
          totalEvaluated += 1;
        }
      }
    }

    // Fit final candidate model on full approved + safely augmented dataset.
    const candidateModel = trainWeightedNaiveBayes(augmentedPool);
    if (totalEvaluated === 0) {
      const fallbackEval = approved.length >= 8 ? approved.filter((_, i) => i % 4 === 3) : approved;
      for (const item of fallbackEval) {
        const pred = predictWithModel(candidateModel, item.prompt);
        if (pred && pred.mode === item.mode) totalCorrect += 1;
        totalEvaluated += 1;
      }
    }

    const previousAccuracy = this.adapter.evalAccuracy;
    const evalAccuracy = Number((totalCorrect / Math.max(1, totalEvaluated)).toFixed(4));
    const shouldPromote =
      forcePromote ||
      this.adapter.version === 0 ||
      evalAccuracy >= previousAccuracy - 0.025;

    const newVersion = shouldPromote ? this.adapter.version + 1 : this.adapter.version;
    if (shouldPromote) {
      if (this.adapter.version > 0 && this.adapter.model) {
        this.checkpoints.unshift({ ...this.adapter });
        this.checkpoints.length = Math.min(this.checkpoints.length, MAX_CHECKPOINTS);
      }
      this.adapter = {
        version: newVersion,
        model: candidateModel,
        evalAccuracy,
        cvFolds,
        sampleCount: approved.length,
        trainedAt: new Date().toISOString(),
        classDistribution: { ...candidateModel.classCounts },
      };
      this.driftAlert = false;
    } else if (evalAccuracy < previousAccuracy - 0.06) {
      this.driftAlert = true;
    }

    this.samplesSinceLastTrain = 0;

    // Retrain NOVA's own upgraded hybrid RAG + trigram Core Model in the same cycle.
    const coreModelResult = this.coreModel
      ? this.coreModel.trainFromSamples(approved, { forcePromote })
      : null;
    const datasetSnapshotWritten = this._writeLatestDatasetSnapshot();

    const run = {
      runId: crypto.randomUUID(),
      version: newVersion,
      status: shouldPromote ? "promoted" : "rejected_by_guardrail",
      trigger,
      sampleCount: approved.length,
      augmentedCount,
      cvFolds,
      evalSize: totalEvaluated,
      evalAccuracy,
      previousAccuracy,
      promoted: shouldPromote,
      driftAlert: this.driftAlert,
      vocabSize: candidateModel.vocabSize,
      coreModel: coreModelResult,
      datasetSnapshotWritten,
      durationMs: Date.now() - startMs,
      createdAt: new Date().toISOString(),
    };

    this.runs.unshift(run);
    this.runs.length = Math.min(this.runs.length, this.maxRunsHistory);
    this._persistToDisk();
    return run;
  }

  /**
   * Rolls back both the router adapter and (optionally) the core model to prior checkpoints.
   */
  rollback({ includeCoreModel = true } = {}) {
    if (this.checkpoints.length === 0) {
      return {
        rolledBack: false,
        reason: "No previous adapter checkpoints available.",
        adapterVersion: this.adapter.version,
        coreModelRollback: includeCoreModel && this.coreModel ? this.coreModel.rollback() : null,
      };
    }
    const fromVersion = this.adapter.version;
    this.adapter = this.checkpoints.shift();
    const coreModelRollback = includeCoreModel && this.coreModel ? this.coreModel.rollback() : null;
    this._persistToDisk();
    return {
      rolledBack: true,
      fromVersion,
      adapterVersion: this.adapter.version,
      checkpointsAvailable: this.checkpoints.length,
      coreModelRollback,
    };
  }

  predictMode(prompt) {
    if (!this.adapter.model) return null;
    const prediction = predictWithModel(this.adapter.model, prompt);
    if (!prediction) return null;
    return {
      ...prediction,
      adapterVersion: this.adapter.version,
    };
  }

  /**
   * Exports scrubbed approved examples as JSONL ready for SFT, Alpaca, Gemini, or DPO alignment.
   */
  exportDataset(format = "messages") {
    const cleanFormat = EXPORT_FORMATS.has(format) ? format : "messages";

    if (cleanFormat === "dpo") {
      const pairs = this.samples.filter(
        (s) => s.approved && s.rejectedResponse && s.rejectedResponse !== s.response,
      );
      const lines = pairs.map((sample) =>
        JSON.stringify({
          prompt: sample.prompt,
          chosen: sample.response,
          rejected: sample.rejectedResponse,
          metadata: {
            mode: sample.mode,
            channel: sample.channel,
            modality: sample.modality || detectModality(sample.prompt),
            qualityScore: sample.qualityScore,
          },
        }),
      );
      return {
        format: "dpo",
        count: lines.length,
        jsonl: lines.join("\n") + (lines.length ? "\n" : ""),
      };
    }

    const approved = this._approvedSamples();
    const lines = approved.map((sample) => {
      const sampleModality = sample.modality || detectModality(sample.prompt);
      if (cleanFormat === "alpaca") {
        return JSON.stringify({
          instruction: sample.prompt,
          input: `Mode: ${sample.mode} | Channel: ${sample.channel} | Modality: ${sampleModality}`,
          output: sample.response,
        });
      }
      if (cleanFormat === "gemini") {
        return JSON.stringify({
          contents: [
            { role: "user", parts: [{ text: sample.prompt }] },
            { role: "model", parts: [{ text: sample.response }] },
          ],
        });
      }
      return JSON.stringify({
        messages: [
          {
            role: "system",
            content: `You are NOVA AI (${sample.mode}). Operate strictly within channel ${sample.channel}.`,
          },
          { role: "user", content: sample.prompt },
          { role: "assistant", content: sample.response },
        ],
        metadata: {
          mode: sample.mode,
          channel: sample.channel,
          modality: sampleModality,
          qualityScore: sample.qualityScore,
        },
      });
    });

    return {
      format: cleanFormat,
      count: lines.length,
      jsonl: lines.join("\n") + (lines.length ? "\n" : ""),
    };
  }

  getStatus() {
    const approvedCount = this._approvedSamples().length;
    const dpoPairCount = this.samples.filter(
      (s) => s.approved && s.rejectedResponse && s.rejectedResponse !== s.response,
    ).length;
    const effectiveThreshold = this.driftAlert
      ? Math.max(2, Math.floor(this.config.threshold / 2))
      : this.config.threshold;
    const modeHealth = {};
    const modalityHealth = {};
    for (const sample of this.samples) {
      const m = sample.mode || "ARCHITECT";
      if (!modeHealth[m]) modeHealth[m] = { count: 0, qualitySum: 0, corrections: 0, downvotes: 0 };
      modeHealth[m].count += 1;
      modeHealth[m].qualitySum += sample.qualityScore || 0;
      if (sample.hasCorrection) modeHealth[m].corrections += 1;
      if (sample.rating === -1) modeHealth[m].downvotes += 1;

      const mod = sample.modality || detectModality(sample.prompt);
      if (!modalityHealth[mod]) modalityHealth[mod] = { count: 0, qualitySum: 0, corrections: 0 };
      modalityHealth[mod].count += 1;
      modalityHealth[mod].qualitySum += sample.qualityScore || 0;
      if (sample.hasCorrection) modalityHealth[mod].corrections += 1;
    }
    const modeHealthSummary = {};
    for (const [m, stats] of Object.entries(modeHealth)) {
      modeHealthSummary[m] = {
        count: stats.count,
        avgQuality: Number((stats.qualitySum / Math.max(1, stats.count)).toFixed(3)),
        correctionRate: Number((stats.corrections / Math.max(1, stats.count)).toFixed(3)),
        downvotes: stats.downvotes,
      };
    }
    const modalityHealthSummary = {};
    for (const [mod, stats] of Object.entries(modalityHealth)) {
      modalityHealthSummary[mod] = {
        count: stats.count,
        avgQuality: Number((stats.qualitySum / Math.max(1, stats.count)).toFixed(3)),
        correctionRate: Number((stats.corrections / Math.max(1, stats.count)).toFixed(3)),
      };
    }

    return {
      config: { ...this.config },
      driftAlert: this.driftAlert,
      checkpointsAvailable: this.checkpoints.length,
      samples: {
        total: this.samples.length,
        approved: approvedCount,
        dpoPairs: dpoPairCount,
        pendingSinceLastTrain: this.samplesSinceLastTrain,
        remainingUntilAutoTrain: Math.max(0, effectiveThreshold - this.samplesSinceLastTrain),
      },
      modeHealth: modeHealthSummary,
      modalityHealth: modalityHealthSummary,
      buildHealth: this.getCurriculumGaps(),
      adapter: {
        version: this.adapter.version,
        ready: Boolean(this.adapter.model),
        evalAccuracy: this.adapter.evalAccuracy,
        cvFolds: this.adapter.cvFolds || 0,
        sampleCount: this.adapter.sampleCount,
        vocabSize: this.adapter.model?.vocabSize || 0,
        trainedAt: this.adapter.trainedAt,
        classDistribution: this.adapter.classDistribution,
      },
      coreModel: this.coreModel ? this.coreModel.getStatus() : null,
      scheduler: {
        active: Boolean(this.schedulerTimer),
        intervalMs: this.config.intervalMs,
      },
      recentRuns: this.runs.slice(0, 12),
    };
  }
}
