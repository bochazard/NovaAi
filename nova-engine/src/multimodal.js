import dns from "node:dns/promises";
import net from "node:net";
import { sanitizeText, validateExternalHttpsUrl } from "./security.js";

export const MAX_MEDIA_BYTES = 4 * 1024 * 1024; // 4 MB decoded binary cap on server API
export const MAX_MEDIA_JSON_BYTES = 6 * 1024 * 1024; // ~4 MB binary base64-encoded + envelope
export const MAX_WEBSITE_BYTES = 512 * 1024; // 512 KB HTML cap
export const MAX_WEBSITE_REDIRECTS = 3;

const ALLOWED_IMAGE_MIMES = new Set(["image/png", "image/jpeg", "image/webp", "image/gif"]);
const ALLOWED_AUDIO_MIMES = new Set([
  "audio/mpeg",
  "audio/mp3",
  "audio/wav",
  "audio/x-wav",
  "audio/wave",
  "audio/ogg",
  "audio/flac",
  "audio/x-flac",
  "audio/mp4",
  "audio/x-m4a",
  "audio/aac",
  "audio/webm",
]);

const URL_REGEX = /https:\/\/[^\s<>"')\]}]+/i;

function isPrivateIp(ip) {
  const clean = String(ip || "").replace(/^\[|\]$/g, "").toLowerCase();
  if (!clean) return true;
  if (net.isIPv4(clean)) {
    const parts = clean.split(".").map((n) => Number.parseInt(n, 10));
    if (parts.length !== 4 || parts.some((n) => Number.isNaN(n) || n < 0 || n > 255)) return true;
    const [a, b] = parts;
    if (a === 0 || a === 10 || a === 127) return true;
    if (a === 169 && b === 254) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 168) return true;
    if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT
    return false;
  }
  if (net.isIPv6(clean)) {
    if (clean === "::1" || clean === "::") return true;
    if (clean.startsWith("fc") || clean.startsWith("fd")) return true; // ULA
    if (clean.startsWith("fe8") || clean.startsWith("fe9") || clean.startsWith("fea") || clean.startsWith("feb")) return true; // link-local
    if (clean.startsWith("::ffff:")) {
      return isPrivateIp(clean.slice("::ffff:".length));
    }
    return false;
  }
  return true;
}

/**
 * Validates that a URL is HTTPS, non-private, has no embedded credentials,
 * and (when not skipped for mocked tests) resolves only to public IP addresses.
 */
export async function validateSafePublicHttpsUrl(rawUrl, { resolveDns = true } = {}) {
  const safeUrl = validateExternalHttpsUrl(rawUrl);
  const parsed = new URL(safeUrl);
  const host = parsed.hostname.replace(/^\[|\]$/g, "").replace(/\.+$/, "");

  if (net.isIP(host)) {
    if (isPrivateIp(host)) {
      throw new Error("Private or loopback IP addresses are blocked.");
    }
    return safeUrl;
  }

  if (resolveDns) {
    let records;
    try {
      records = await dns.lookup(host, { all: true, verbatim: true });
    } catch {
      throw new Error("Could not resolve website hostname.");
    }
    if (!Array.isArray(records) || records.length === 0) {
      throw new Error("Website hostname resolved to no addresses.");
    }
    for (const rec of records) {
      if (isPrivateIp(rec.address)) {
        throw new Error("Website resolves to a private or loopback address.");
      }
    }
  }
  return safeUrl;
}

export function extractFirstHttpsUrl(text) {
  const match = String(text || "").match(URL_REGEX);
  if (!match) return "";
  return match[0].replace(/[.,;:!?]+$/, "");
}

export function decodeBase64Payload(base64Raw, maxBytes = MAX_MEDIA_BYTES) {
  if (typeof base64Raw !== "string" || !base64Raw.trim()) {
    throw Object.assign(new Error("base64Data is required."), { statusCode: 400 });
  }
  let cleaned = base64Raw.trim();
  let embeddedMime = "";
  const dataUriMatch = cleaned.match(/^data:([a-z0-9.+\-\/]+);base64,(.+)$/i);
  if (dataUriMatch) {
    embeddedMime = dataUriMatch[1].toLowerCase();
    cleaned = dataUriMatch[2];
  }
  cleaned = cleaned.replace(/\s+/g, "");
  const estimatedBytes = Math.floor((cleaned.length * 3) / 4);
  if (estimatedBytes > maxBytes) {
    throw Object.assign(
      new Error(`Media payload exceeds ${Math.round(maxBytes / (1024 * 1024))} MB limit.`),
      { statusCode: 413 },
    );
  }
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(cleaned)) {
    throw Object.assign(new Error("Invalid base64 encoding."), { statusCode: 400 });
  }
  const buffer = Buffer.from(cleaned, "base64");
  if (buffer.length === 0) {
    throw Object.assign(new Error("Decoded media buffer is empty."), { statusCode: 400 });
  }
  if (buffer.length > maxBytes) {
    throw Object.assign(
      new Error(`Media payload exceeds ${Math.round(maxBytes / (1024 * 1024))} MB limit.`),
      { statusCode: 413 },
    );
  }
  return { buffer, embeddedMime };
}

function parsePngDimensions(buf) {
  if (buf.length < 24) return null;
  const width = buf.readUInt32BE(16);
  const height = buf.readUInt32BE(20);
  const bitDepth = buf[24] ?? null;
  const colorType = buf[25] ?? null;
  return { width, height, bitDepth, colorType };
}

function parseGifDimensions(buf) {
  if (buf.length < 10) return null;
  return {
    width: buf.readUInt16LE(6),
    height: buf.readUInt16LE(8),
  };
}

function parseJpegDimensions(buf) {
  let offset = 2;
  while (offset + 9 < buf.length) {
    if (buf[offset] !== 0xff) {
      offset += 1;
      continue;
    }
    const marker = buf[offset + 1];
    offset += 2;
    if (marker === 0xd8 || marker === 0xd9) continue;
    if (offset + 2 > buf.length) break;
    const len = buf.readUInt16BE(offset);
    if (len < 2 || offset + len > buf.length) break;
    // SOF0..SOF3, SOF5..SOF7, SOF9..SOF11, SOF13..SOF15
    if (
      (marker >= 0xc0 && marker <= 0xc3) ||
      (marker >= 0xc5 && marker <= 0xc7) ||
      (marker >= 0xc9 && marker <= 0xcb) ||
      (marker >= 0xcd && marker <= 0xcf)
    ) {
      const height = buf.readUInt16BE(offset + 3);
      const width = buf.readUInt16BE(offset + 5);
      return { width, height };
    }
    offset += len;
  }
  return null;
}

function parseWebpDimensions(buf) {
  if (buf.length < 30) return null;
  const chunkType = buf.toString("ascii", 12, 16);
  if (chunkType === "VP8X") {
    const width = 1 + (buf[24] | (buf[25] << 8) | (buf[26] << 16));
    const height = 1 + (buf[27] | (buf[28] << 8) | (buf[29] << 16));
    return { width, height };
  }
  if (chunkType === "VP8L" && buf.length >= 25) {
    const bits = buf.readUInt32LE(21);
    const width = (bits & 0x3fff) + 1;
    const height = ((bits >> 14) & 0x3fff) + 1;
    return { width, height };
  }
  if (chunkType === "VP8 " && buf.length >= 30) {
    const width = buf.readUInt16LE(26) & 0x3fff;
    const height = buf.readUInt16LE(28) & 0x3fff;
    return { width, height };
  }
  return null;
}

/**
 * Inspects an image buffer via magic bytes and extracts dimensions/aspect metadata.
 */
export function inspectImageBuffer(buffer, declaredMime = "", filename = "") {
  if (!Buffer.isBuffer(buffer) || buffer.length < 8) {
    throw Object.assign(new Error("Invalid or truncated image buffer."), { statusCode: 400 });
  }
  let format = "unknown";
  let detectedMime = "";
  let dims = null;

  if (buffer.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) {
    format = "png";
    detectedMime = "image/png";
    dims = parsePngDimensions(buffer);
  } else if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    format = "jpeg";
    detectedMime = "image/jpeg";
    dims = parseJpegDimensions(buffer);
  } else if (buffer.toString("ascii", 0, 6) === "GIF87a" || buffer.toString("ascii", 0, 6) === "GIF89a") {
    format = "gif";
    detectedMime = "image/gif";
    dims = parseGifDimensions(buffer);
  } else if (buffer.toString("ascii", 0, 4) === "RIFF" && buffer.toString("ascii", 8, 12) === "WEBP") {
    format = "webp";
    detectedMime = "image/webp";
    dims = parseWebpDimensions(buffer);
  }

  const normalizedDeclared = String(declaredMime || "").toLowerCase().trim();
  const mimeType = detectedMime || (ALLOWED_IMAGE_MIMES.has(normalizedDeclared) ? normalizedDeclared : "application/octet-stream");
  if (format === "unknown") {
    throw Object.assign(new Error("Unsupported image format. Use PNG, JPEG, GIF, or WebP."), { statusCode: 415 });
  }

  const width = dims?.width || null;
  const height = dims?.height || null;
  const aspectRatio = width && height ? Number((width / height).toFixed(3)) : null;
  const orientation =
    width && height ? (width === height ? "square" : width > height ? "landscape" : "portrait") : "unknown";

  const summary = [
    `Detected ${format.toUpperCase()} image`,
    width && height ? `(${width}×${height}, ${orientation})` : "",
    `${(buffer.length / 1024).toFixed(1)} KB`,
  ]
    .filter(Boolean)
    .join(" ");

  return {
    modality: "image",
    filename: sanitizeText(filename, 120) || `image.${format}`,
    format,
    mimeType,
    sizeBytes: buffer.length,
    width,
    height,
    aspectRatio,
    orientation,
    summary,
  };
}

function readSynchsafeInt(buf, offset) {
  return (
    ((buf[offset] & 0x7f) << 21) |
    ((buf[offset + 1] & 0x7f) << 14) |
    ((buf[offset + 2] & 0x7f) << 7) |
    (buf[offset + 3] & 0x7f)
  );
}

function parseId3TextFrame(frameBytes) {
  if (!frameBytes || frameBytes.length < 2) return "";
  const encoding = frameBytes[0];
  const body = frameBytes.subarray(1);
  if (encoding === 0) return body.toString("latin1").replace(/\0/g, "").trim();
  if (encoding === 3) return body.toString("utf8").replace(/\0/g, "").trim();
  if (encoding === 1 || encoding === 2) {
    const text = body.toString("utf16le").replace(/^\uFEFF/, "").replace(/\0/g, "").trim();
    return text;
  }
  return body.toString("utf8").replace(/\0/g, "").trim();
}

function parseId3Tags(buf) {
  const tags = {};
  if (buf.length >= 10 && buf.toString("ascii", 0, 3) === "ID3") {
    const version = buf[3];
    const tagSize = Math.min(buf.length - 10, readSynchsafeInt(buf, 6));
    let offset = 10;
    while (offset + 10 <= 10 + tagSize) {
      const frameId = buf.toString("ascii", offset, offset + 4);
      if (!/^[A-Z0-9]{4}$/.test(frameId)) break;
      const frameSize =
        version === 4 ? readSynchsafeInt(buf, offset + 4) : buf.readUInt32BE(offset + 4);
      if (frameSize <= 0 || offset + 10 + frameSize > buf.length) break;
      const frameData = buf.subarray(offset + 10, offset + 10 + frameSize);
      if (frameId === "TIT2") tags.title = sanitizeText(parseId3TextFrame(frameData), 120);
      if (frameId === "TPE1") tags.artist = sanitizeText(parseId3TextFrame(frameData), 120);
      if (frameId === "TALB") tags.album = sanitizeText(parseId3TextFrame(frameData), 120);
      if (frameId === "TCON") tags.genre = sanitizeText(parseId3TextFrame(frameData), 80);
      offset += 10 + frameSize;
    }
  } else if (buf.length >= 128 && buf.toString("ascii", buf.length - 128, buf.length - 125) === "TAG") {
    const base = buf.length - 128;
    const title = sanitizeText(buf.toString("latin1", base + 3, base + 33).replace(/\0/g, ""), 120);
    const artist = sanitizeText(buf.toString("latin1", base + 33, base + 63).replace(/\0/g, ""), 120);
    const album = sanitizeText(buf.toString("latin1", base + 63, base + 93).replace(/\0/g, ""), 120);
    if (title) tags.title = title;
    if (artist) tags.artist = artist;
    if (album) tags.album = album;
  }
  return tags;
}

function parseWavMetadata(buf) {
  if (buf.length < 44) return null;
  let offset = 12;
  let channels = null;
  let sampleRate = null;
  let bitsPerSample = null;
  let byteRate = null;
  let dataSize = null;

  while (offset + 8 <= buf.length) {
    const chunkId = buf.toString("ascii", offset, offset + 4);
    const chunkSize = buf.readUInt32LE(offset + 4);
    if (chunkId === "fmt " && offset + 24 <= buf.length) {
      channels = buf.readUInt16LE(offset + 10);
      sampleRate = buf.readUInt32LE(offset + 12);
      byteRate = buf.readUInt32LE(offset + 16);
      bitsPerSample = buf.readUInt16LE(offset + 22);
    } else if (chunkId === "data") {
      dataSize = Math.min(chunkSize, buf.length - (offset + 8));
      break;
    }
    const next = offset + 8 + chunkSize + (chunkSize % 2);
    if (next <= offset) break;
    offset = next;
  }

  const durationSeconds = byteRate && dataSize !== null ? Number((dataSize / byteRate).toFixed(2)) : null;
  return { channels, sampleRate, bitsPerSample, durationSeconds };
}

/**
 * Inspects an audio/music buffer via magic bytes, WAV header parsing, and MP3 ID3 tags.
 */
export function inspectAudioBuffer(buffer, declaredMime = "", filename = "") {
  if (!Buffer.isBuffer(buffer) || buffer.length < 4) {
    throw Object.assign(new Error("Invalid or truncated audio buffer."), { statusCode: 400 });
  }
  let format = "unknown";
  let detectedMime = "";
  let wavMeta = null;
  let tags = {};

  if (buffer.length >= 12 && buffer.toString("ascii", 0, 4) === "RIFF" && buffer.toString("ascii", 8, 12) === "WAVE") {
    format = "wav";
    detectedMime = "audio/wav";
    wavMeta = parseWavMetadata(buffer);
  } else if (
    buffer.toString("ascii", 0, 3) === "ID3" ||
    (buffer[0] === 0xff && (buffer[1] & 0xe0) === 0xe0)
  ) {
    format = "mp3";
    detectedMime = "audio/mpeg";
    tags = parseId3Tags(buffer);
  } else if (buffer.toString("ascii", 0, 4) === "fLaC") {
    format = "flac";
    detectedMime = "audio/flac";
  } else if (buffer.toString("ascii", 0, 4) === "OggS") {
    format = "ogg";
    detectedMime = "audio/ogg";
  } else if (buffer.length >= 12 && buffer.toString("ascii", 4, 8) === "ftyp") {
    format = "m4a";
    detectedMime = "audio/mp4";
  } else if (buffer.subarray(0, 4).equals(Buffer.from([0x1a, 0x45, 0xdf, 0xa3]))) {
    format = "webm";
    detectedMime = "audio/webm";
  }

  const normalizedDeclared = String(declaredMime || "").toLowerCase().trim();
  if (format === "unknown") {
    if (ALLOWED_AUDIO_MIMES.has(normalizedDeclared)) {
      format = normalizedDeclared.split("/")[1] || "audio";
      detectedMime = normalizedDeclared;
    } else {
      throw Object.assign(new Error("Unsupported audio format. Use WAV, MP3, OGG, FLAC, M4A, or WebM."), {
        statusCode: 415,
      });
    }
  }

  const durationSeconds = wavMeta?.durationSeconds ?? null;
  const qualityTier =
    format === "flac" || (wavMeta?.sampleRate && wavMeta.sampleRate >= 44_100)
      ? "studio"
      : wavMeta?.sampleRate && wavMeta.sampleRate >= 22_050
        ? "standard"
        : "compressed";

  const summary = [
    `Detected ${format.toUpperCase()} audio`,
    wavMeta?.sampleRate ? `${wavMeta.sampleRate} Hz` : "",
    wavMeta?.channels ? (wavMeta.channels === 1 ? "mono" : `${wavMeta.channels}-ch`) : "",
    durationSeconds !== null ? `${durationSeconds}s` : "",
    tags.title ? `title "${tags.title}"` : "",
    tags.artist ? `by ${tags.artist}` : "",
    `${(buffer.length / 1024).toFixed(1)} KB`,
  ]
    .filter(Boolean)
    .join(" · ");

  return {
    modality: "audio",
    filename: sanitizeText(filename, 120) || `audio.${format}`,
    format,
    mimeType: detectedMime || normalizedDeclared,
    sizeBytes: buffer.length,
    sampleRate: wavMeta?.sampleRate ?? null,
    channels: wavMeta?.channels ?? null,
    bitsPerSample: wavMeta?.bitsPerSample ?? null,
    durationSeconds,
    qualityTier,
    tags,
    summary,
  };
}

function decodeHtmlEntities(text) {
  return String(text || "")
    .replace(/&nbsp;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">")
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&#(\d+);/g, (_, code) => {
      const n = Number.parseInt(code, 10);
      return Number.isFinite(n) && n >= 32 && n <= 126 ? String.fromCharCode(n) : " ";
    });
}

function extractMetaTag(html, key) {
  const escaped = key.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const patterns = [
    new RegExp(`<meta[^>]+(?:name|property)=["']${escaped}["'][^>]+content=["']([^"']{1,500})["'][^>]*>`, "i"),
    new RegExp(`<meta[^>]+content=["']([^"']{1,500})["'][^>]+(?:name|property)=["']${escaped}["'][^>]*>`, "i"),
  ];
  for (const re of patterns) {
    const m = html.match(re);
    if (m?.[1]) return sanitizeText(decodeHtmlEntities(m[1]), 400);
  }
  return "";
}

/**
 * Extracts structured, sanitized plain-text metadata from HTML without executing scripts.
 */
export function parseWebsiteHtml(htmlRaw, finalUrl = "") {
  const html = String(htmlRaw || "");
  const titleMatch = html.match(/<title[^>]*>([\s\S]*?)<\/title>/i);
  const title = sanitizeText(decodeHtmlEntities(titleMatch?.[1] || ""), 200);
  const metaDescription = extractMetaTag(html, "description");
  const ogTitle = extractMetaTag(html, "og:title");
  const ogDescription = extractMetaTag(html, "og:description");

  const headings = [];
  const headingRe = /<h([1-3])[^>]*>([\s\S]*?)<\/h\1>/gi;
  let hm;
  while ((hm = headingRe.exec(html)) !== null && headings.length < 12) {
    const clean = sanitizeText(decodeHtmlEntities(hm[2].replace(/<[^>]+>/g, " ")).replace(/\s+/g, " "), 120);
    if (clean) headings.push(clean);
  }

  const linkCount = (html.match(/<a\b[^>]*href=/gi) || []).length;
  const imageCount = (html.match(/<img\b/gi) || []).length;
  const audioCount = (html.match(/<audio\b/gi) || []).length;

  const bodyText = sanitizeText(
    decodeHtmlEntities(
      html
        .replace(/<!--[\s\S]*?-->/g, " ")
        .replace(/<(script|style|noscript|svg|iframe)[^>]*>[\s\S]*?<\/\1>/gi, " ")
        .replace(/<[^>]+>/g, " ")
        .replace(/\s+/g, " "),
    ),
    6000,
  );

  // Extract lightweight topical keywords from title + headings + excerpt.
  const wordCounts = new Map();
  const skip = new Set(["the", "and", "for", "with", "that", "this", "from", "your", "are", "was", "have", "has", "not", "but", "you", "all", "can", "will", "more", "about", "into", "http", "https"]);
  const words = `${title} ${headings.join(" ")} ${bodyText.slice(0, 2000)}`.toLowerCase().match(/[a-z0-9]{3,}/g) || [];
  for (const w of words) {
    if (skip.has(w)) continue;
    wordCounts.set(w, (wordCounts.get(w) || 0) + 1);
  }
  const keywords = Array.from(wordCounts.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 10)
    .map(([word]) => word);

  const summary = [
    ogTitle || title || finalUrl || "Website",
    (ogDescription || metaDescription) ? `— ${ogDescription || metaDescription}` : "",
    headings.length ? `Sections: ${headings.slice(0, 4).join(", ")}` : "",
  ]
    .filter(Boolean)
    .join(" ");

  return {
    modality: "website",
    url: finalUrl,
    title: title || ogTitle || "",
    description: metaDescription || ogDescription || "",
    ogTitle,
    ogDescription,
    headings,
    linkCount,
    imageCount,
    audioCount,
    keywords,
    textExcerpt: bodyText.slice(0, 3200),
    textLength: bodyText.length,
    summary: sanitizeText(summary, 500),
  };
}

/**
 * Safely fetches an external HTTPS website (SSRF-guarded, redirect-validated, capped bytes & timeout)
 * and extracts plain text and metadata.
 */
export async function fetchAndAnalyzeWebsite(
  rawUrl,
  { fetchImpl = fetch, maxBytes = MAX_WEBSITE_BYTES, timeoutMs = 8_000, resolveDns = true } = {},
) {
  let currentUrl = await validateSafePublicHttpsUrl(rawUrl, { resolveDns });

  for (let hop = 0; hop <= MAX_WEBSITE_REDIRECTS; hop += 1) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    let response;
    try {
      response = await fetchImpl(currentUrl, {
        method: "GET",
        redirect: "manual",
        headers: {
          "User-Agent": "NOVA-AI-Analyzer/2.5 (+https://bochazard.github.io/NovaAi/)",
          Accept: "text/html,application/xhtml+xml,text/plain;q=0.9",
        },
        signal: controller.signal,
      });

      if (response.status >= 300 && response.status < 400) {
        const location = response.headers?.get?.("location");
        if (!location || hop === MAX_WEBSITE_REDIRECTS) {
          throw new Error("Website redirected too many times or missing Location header.");
        }
        const nextUrl = new URL(location, currentUrl).toString();
        currentUrl = await validateSafePublicHttpsUrl(nextUrl, { resolveDns });
        continue;
      }

      if (!response.ok) {
        throw Object.assign(new Error(`Website returned HTTP ${response.status}.`), { statusCode: 502 });
      }

      const contentType = String(response.headers?.get?.("content-type") || "text/html").toLowerCase();
      if (
        !contentType.includes("text/") &&
        !contentType.includes("application/xhtml") &&
        !contentType.includes("application/json")
      ) {
        throw Object.assign(new Error(`Unsupported website content type '${contentType.split(";")[0]}'.`), {
          statusCode: 415,
        });
      }

      let rawText = "";
      if (response.body && typeof response.body.getReader === "function") {
        const reader = response.body.getReader();
        const chunks = [];
        let total = 0;
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          total += value.byteLength;
          chunks.push(Buffer.from(value));
          if (total >= maxBytes) {
            await reader.cancel().catch(() => {});
            break;
          }
        }
        rawText = Buffer.concat(chunks).subarray(0, maxBytes).toString("utf8");
      } else {
        rawText = (await response.text()).slice(0, maxBytes);
      }

      const parsed = contentType.includes("application/json")
        ? {
            modality: "website",
            url: currentUrl,
            title: new URL(currentUrl).hostname,
            description: "JSON endpoint response",
            headings: [],
            linkCount: 0,
            imageCount: 0,
            audioCount: 0,
            keywords: [],
            textExcerpt: sanitizeText(rawText, 3200),
            textLength: rawText.length,
            summary: `Fetched JSON from ${currentUrl} (${rawText.length} chars).`,
          }
        : parseWebsiteHtml(rawText, currentUrl);

      return {
        ...parsed,
        contentType: contentType.split(";")[0],
        httpStatus: response.status,
      };
    } finally {
      clearTimeout(timer);
    }
  }

  throw new Error("Could not fetch website.");
}

/**
 * Optional server-side multimodal reasoning via GEMINI_API_KEY (never exposes keys to clients).
 */
export async function analyzeMediaWithGemini({
  buffer,
  mimeType,
  prompt,
  config = {},
  fetchImpl = fetch,
}) {
  if (!config.geminiApiKey) return null;
  const model = config.geminiModel || "gemini-helium";
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 20_000);
  try {
    const resp = await fetchImpl(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": config.geminiApiKey,
      },
      body: JSON.stringify({
        contents: [
          {
            role: "user",
            parts: [
              { inlineData: { mimeType, data: buffer.toString("base64") } },
              { text: sanitizeText(prompt, 4000) || "Describe and analyze this media in detail." },
            ],
          },
        ],
      }),
      signal: controller.signal,
    });
    if (!resp.ok) return null;
    const data = await resp.json();
    const text = data?.candidates?.[0]?.content?.parts
      ?.map((p) => p?.text || "")
      .join("")
      .trim();
    return text || null;
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}
