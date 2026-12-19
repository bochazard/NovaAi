package com.example.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URL

data class NovaWebsiteSnapshot(
    val url: String,
    val title: String,
    val description: String,
    val headings: List<String>,
    val textExcerpt: String,
    val contentType: String = "text/html",
) {
    fun toPromptContext(): String = buildString {
        appendLine("Verified website content fetched from: $url")
        if (title.isNotBlank()) appendLine("Title: $title")
        if (description.isNotBlank()) appendLine("Description: $description")
        if (headings.isNotEmpty()) appendLine("Headings: ${headings.joinToString(" | ")}")
        if (textExcerpt.isNotBlank()) {
            appendLine("Page excerpt:")
            append(textExcerpt.take(3000))
        }
    }.trim()
}

/**
 * SSRF-safe HTTPS website detector and plain-text extractor for NOVA AI.
 * Strictly allows public HTTPS URLs, validates every redirect hop, caps size/timeouts,
 * and strips scripts/styles/tags before passing content into the AI model.
 */
object NovaWebsiteAnalyzer {
    private const val MAX_BYTES = 512 * 1024 // 512 KB
    private const val MAX_REDIRECTS = 3
    private const val TIMEOUT_MS = 6_000
    private val URL_REGEX = Regex("""https://[^\s<>"')\]}]+""", RegexOption.IGNORE_CASE)
    private val PRIVATE_HOST_REGEX = Regex(
        """^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[0-1])\.|169\.254\.|0\.|::1?$|f[cd][0-9a-f]{2}:|fe[89ab][0-9a-f]:|::ffff:127\.)""",
        RegexOption.IGNORE_CASE,
    )
    private val STRIP_BLOCKS_REGEX = Regex(
        """<(script|style|noscript|svg|iframe)[^>]*>[\s\S]*?</\1>""",
        RegexOption.IGNORE_CASE,
    )
    private val COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val TAG_REGEX = Regex("""<[^>]+>""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val TITLE_REGEX = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val HEADING_REGEX = Regex("""<h([1-3])[^>]*>([\s\S]*?)</h\1>""", RegexOption.IGNORE_CASE)

    fun extractFirstHttpsUrl(text: String): String? {
        val raw = URL_REGEX.find(text)?.value ?: return null
        return raw.trimEnd('.', ',', ';', ':', '!', '?')
    }

    private fun isPrivateAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isMulticastAddress) {
            return true
        }
        val bytes = addr.address
        if (addr is Inet4Address && bytes.size == 4) {
            val a = bytes[0].toInt() and 0xFF
            val b = bytes[1].toInt() and 0xFF
            if (a == 100 && b in 64..127) return true // CGNAT
        }
        if (addr is Inet6Address && bytes.size == 16) {
            val first = bytes[0].toInt() and 0xFF
            if (first == 0xFC || first == 0xFD) return true // ULA
        }
        return false
    }

    fun validateSafePublicHttpsUrl(rawUrl: String, resolveDns: Boolean = true): String {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid website URL format.")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("Only HTTPS website URLs are allowed.")
        }
        if (!uri.userInfo.isNullOrBlank()) {
            throw IllegalArgumentException("Embedded credentials in URLs are blocked.")
        }
        val host = uri.host?.trim('[', ']')?.trimEnd('.').orEmpty()
        if (host.isBlank() || PRIVATE_HOST_REGEX.containsMatchIn(host)) {
            throw IllegalArgumentException("Private or loopback website hosts are blocked.")
        }
        if (resolveDns) {
            val resolved = InetAddress.getAllByName(host)
            if (resolved.isEmpty() || resolved.any(::isPrivateAddress)) {
                throw IllegalArgumentException("Website resolves to a private or unreachable address.")
            }
        }
        return uri.toString()
    }

    fun parseHtmlSnapshot(html: String, url: String, contentType: String = "text/html"): NovaWebsiteSnapshot {
        val title = decodeEntities(TITLE_REGEX.find(html)?.groupValues?.getOrNull(1).orEmpty())
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .take(200)
        val metaDescription = extractMeta(html, "description").ifBlank { extractMeta(html, "og:description") }
        val ogTitle = extractMeta(html, "og:title")
        val headings = HEADING_REGEX.findAll(html)
            .take(10)
            .map { match ->
                decodeEntities(match.groupValues[2].replace(TAG_REGEX, " "))
                    .replace(WHITESPACE_REGEX, " ")
                    .trim()
                    .take(120)
            }
            .filter { it.isNotBlank() }
            .toList()

        val cleanedText = decodeEntities(
            html
                .replace(COMMENT_REGEX, " ")
                .replace(STRIP_BLOCKS_REGEX, " ")
                .replace(TAG_REGEX, " ")
        )
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .take(3200)

        return NovaWebsiteSnapshot(
            url = url,
            title = title.ifBlank { ogTitle },
            description = metaDescription,
            headings = headings,
            textExcerpt = cleanedText,
            contentType = contentType,
        )
    }

    suspend fun fetchAndAnalyze(rawUrl: String): Result<NovaWebsiteSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            var currentUrl = validateSafePublicHttpsUrl(rawUrl, resolveDns = true)
            for (hop in 0..MAX_REDIRECTS) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("User-Agent", "NOVA-AI-Android/2.5")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")
                            ?: throw IllegalStateException("Redirect missing Location header.")
                        if (hop == MAX_REDIRECTS) {
                            throw IllegalStateException("Website redirected too many times.")
                        }
                        val nextUri = URI(currentUrl).resolve(location).toString()
                        currentUrl = validateSafePublicHttpsUrl(nextUri, resolveDns = true)
                        continue
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("Website returned HTTP $code.")
                    }
                    val contentType = conn.contentType.orEmpty().lowercase().substringBefore(';').trim()
                        .ifBlank { "text/html" }
                    if (!contentType.startsWith("text/") &&
                        !contentType.contains("xhtml") &&
                        !contentType.contains("json")
                    ) {
                        throw IllegalArgumentException("Unsupported website content type ($contentType).")
                    }
                    val body = conn.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (total < MAX_BYTES) {
                            val read = input.read(buf, 0, minOf(buf.size, MAX_BYTES - total))
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            total += read
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                    return@runCatching if (contentType.contains("json")) {
                        NovaWebsiteSnapshot(
                            url = currentUrl,
                            title = URI(currentUrl).host.orEmpty(),
                            description = "JSON API response",
                            headings = emptyList(),
                            textExcerpt = body.take(3200),
                            contentType = contentType,
                        )
                    } else {
                        parseHtmlSnapshot(body, currentUrl, contentType)
                    }
                } finally {
                    conn.disconnect()
                }
            }
            throw IllegalStateException("Could not load website content.")
        }
    }

    private fun extractMeta(html: String, key: String): String {
        val escaped = Regex.escape(key)
        val p1 = Regex(
            """<meta[^>]+(?:name|property)=["']$escaped["'][^>]+content=["']([^"']{1,400})["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        val p2 = Regex(
            """<meta[^>]+content=["']([^"']{1,400})["'][^>]+(?:name|property)=["']$escaped["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        )
        val raw = p1.find(html)?.groupValues?.getOrNull(1)
            ?: p2.find(html)?.groupValues?.getOrNull(1)
            ?: ""
        return decodeEntities(raw).replace(WHITESPACE_REGEX, " ").trim().take(360)
    }

    private fun decodeEntities(text: String): String = text
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)
        .replace("&apos;", "'", ignoreCase = true)
}
