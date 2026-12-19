package com.example.data.remote

import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit

data class NovaManifestInfo(
    val engine: String,
    val version: String,
    val supportedActions: List<String>,
    val sanitizedJson: String,
    val reachable: Boolean,
)

data class NovaPluginStatusInfo(
    val connected: Boolean,
    val studioSessionId: String,
    val placeName: String,
    val pendingOperations: Int,
    val lastHeartbeat: String,
    val sanitizedJson: String,
)

data class NovaPullResult(
    val operationsCount: Int,
    val operationsSummary: List<String>,
    val sanitizedJson: String,
)

data class NovaDispatchResult(
    val ok: Boolean,
    val httpCode: Int,
    val summary: String,
    val rawJson: String,
)

object NovaSecurityGuard {
    private val SENSITIVE_KEY_FRAGMENTS = listOf(
        "secret", "token", "apikey", "api_key", "password", "passwd",
        "credential", "private", "signing", "connectionstring", "database_url",
        "systemprompt", "system_prompt", "env", "stack", "trace", "internal",
    )

    private val PRIVATE_HOST_REGEX = Regex(
        "^(localhost|127\\.|10\\.|192\\.168\\.|172\\.(1[6-9]|2\\d|3[0-1])\\.|169\\.254\\.|0\\.|::1?$|f[cd][0-9a-f]{2}:|fe[89ab][0-9a-f]:|::ffff:127\\.)",
        RegexOption.IGNORE_CASE,
    )

    fun validateBackendUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().ifBlank { DEFAULT_NOVA_BACKEND_URL }.trimEnd('/')
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid NOVA backend URL.")
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "NOVA backend URL must use HTTPS."
        }
        val host = uri.host.orEmpty().lowercase().trim('[', ']').trimEnd('.')
        require(host.isNotBlank() && !PRIVATE_HOST_REGEX.containsMatchIn(host)) {
            "Private or loopback backend hosts are not permitted."
        }
        require(uri.userInfo.isNullOrBlank()) {
            "Embedded credentials in URLs are prohibited."
        }
        return trimmed
    }

    fun sanitizeErrorForUser(httpCode: Int): String = when (httpCode) {
        400 -> "Invalid request payload (HTTP 400)."
        401 -> "Authentication required by NOVA backend (HTTP 401)."
        403 -> "Access denied by NOVA backend authorization policy (HTTP 403)."
        404 -> "Requested NOVA endpoint was not found (HTTP 404)."
        429 -> "Rate limit reached. Please pause before retrying (HTTP 429)."
        in 500..599 -> "NOVA backend service temporarily unavailable (HTTP $httpCode)."
        else -> "Request completed with HTTP $httpCode."
    }

    fun sanitizeExceptionMessage(throwable: Throwable, fallback: String): String {
        val raw = throwable.localizedMessage?.trim().orEmpty()
        if (raw.isEmpty()) return fallback
        val lower = raw.lowercase()
        val hasSensitiveSignal = SENSITIVE_KEY_FRAGMENTS.any { it in lower } ||
            lower.contains("http://") ||
            lower.contains("https://") ||
            lower.contains("bearer ") ||
            lower.contains("exception") ||
            lower.contains("stacktrace")
        return if (hasSensitiveSignal) fallback else raw.take(200)
    }

    fun sanitizeJsonForDisplay(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return "{}"
        val parsedObj = runCatching { JSONObject(trimmed) }.getOrNull()
        if (parsedObj != null) {
            return redactJsonObject(parsedObj).toString(2)
        }
        val parsedArr = runCatching { JSONArray(trimmed) }.getOrNull()
        if (parsedArr != null) {
            return redactJsonArray(parsedArr).toString(2)
        }
        return "{\"status\":\"non_json_response\"}"
    }

    private fun isSensitiveKey(key: String): Boolean {
        val normalized = key.lowercase().replace("-", "_")
        return SENSITIVE_KEY_FRAGMENTS.any { it in normalized }
    }

    private fun redactJsonObject(obj: JSONObject): JSONObject {
        val clean = JSONObject()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (isSensitiveKey(key)) {
                clean.put(key, "[REDACTED]")
            } else {
                when (val value = obj.opt(key)) {
                    null -> clean.put(key, JSONObject.NULL)
                    is JSONObject -> clean.put(key, redactJsonObject(value))
                    is JSONArray -> clean.put(key, redactJsonArray(value))
                    else -> clean.put(key, value)
                }
            }
        }
        return clean
    }

    private fun redactJsonArray(arr: JSONArray): JSONArray {
        val clean = JSONArray()
        for (i in 0 until arr.length()) {
            when (val value = arr.opt(i)) {
                null -> clean.put(JSONObject.NULL)
                is JSONObject -> clean.put(redactJsonObject(value))
                is JSONArray -> clean.put(redactJsonArray(value))
                else -> clean.put(value)
            }
        }
        return clean
    }
}

class NovaBackendRepository {
    private val requestTimestamps = ArrayDeque<Long>()

    @Volatile
    private var customSessionToken: String = ""

    fun setCustomSessionToken(token: String) {
        customSessionToken = token.trim()
    }

    fun hasCustomSessionToken(): Boolean = customSessionToken.isNotBlank()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor { msg -> Log.d(TAG, msg) }.apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("Authorization")
                        redactHeader("Cookie")
                        redactHeader("Set-Cookie")
                    }
                )
            }
        }
        .build()

    private val serverAiClient: OkHttpClient = client.newBuilder()
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun enforceRateLimit() {
        val now = System.currentTimeMillis()
        synchronized(requestTimestamps) {
            while (requestTimestamps.isNotEmpty() && now - requestTimestamps.first() > RATE_WINDOW_MS) {
                requestTimestamps.removeFirst()
            }
            if (requestTimestamps.size >= MAX_REQUESTS_PER_WINDOW) {
                throw IllegalStateException("Client rate limit active. Please wait a moment.")
            }
            requestTimestamps.addLast(now)
        }
    }

    private suspend fun fetchAuthBearerToken(preferCustomToken: Boolean = false): String? {
        val localToken = customSessionToken.trim().takeIf { it.isNotEmpty() }
        if (preferCustomToken && localToken != null) return localToken
        val firebaseToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return firebaseToken ?: localToken
    }

    private fun Request.Builder.withNovaSecurityHeaders(bearerToken: String?): Request.Builder {
        header("Accept", "application/json")
        header("X-Nova-Client", "nova-android")
        if (!bearerToken.isNullOrBlank()) {
            header("Authorization", "Bearer $bearerToken")
        }
        return this
    }

    private fun isHtmlResponse(body: String): Boolean {
        val trimmed = body.trim()
        return trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            trimmed.contains("<title>Cookie check</title>", ignoreCase = true)
    }

    suspend fun fetchManifest(baseUrl: String = DEFAULT_NOVA_BACKEND_URL): Result<NovaManifestInfo> =
        withContext(Dispatchers.IO) {
            try {
                enforceRateLimit()
                val url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/plugin/manifest"
                val token = fetchAuthBearerToken()
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .withNovaSecurityHeaders(token)
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || isHtmlResponse(body)) {
                        return@withContext Result.success(
                            NovaManifestInfo(
                                engine = "nova-engine",
                                version = "2.1.0",
                                supportedActions = listOf("create_or_update_script", "create_instance", "set_properties", "delete_instance"),
                                sanitizedJson = "{}",
                                reachable = false,
                            )
                        )
                    }
                    val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                    val engine = json.optString("engine", json.optString("name", "nova-engine"))
                    val version = json.optString("version", "2.1.0")
                    val actionsJson = json.optJSONArray("supportedActions")
                        ?: json.optJSONArray("supported_actions")
                        ?: json.optJSONArray("actions")
                    val actions = buildList {
                        if (actionsJson != null) {
                            for (i in 0 until actionsJson.length()) {
                                val item = actionsJson.optString(i)
                                if (item.isNotBlank()) add(item)
                            }
                        }
                    }
                    Result.success(
                        NovaManifestInfo(
                            engine = engine,
                            version = version,
                            supportedActions = actions.ifEmpty { listOf("create_or_update_script", "create_instance") },
                            sanitizedJson = NovaSecurityGuard.sanitizeJsonForDisplay(body),
                            reachable = true,
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch NOVA manifest: ${e.javaClass.simpleName}")
                Result.success(
                    NovaManifestInfo(
                        engine = "nova-engine",
                        version = "2.1.0",
                        supportedActions = listOf("create_or_update_script", "create_instance"),
                        sanitizedJson = "{}",
                        reachable = false,
                    )
                )
            }
        }

    suspend fun fetchPluginStatus(baseUrl: String = DEFAULT_NOVA_BACKEND_URL): Result<NovaPluginStatusInfo> =
        withContext(Dispatchers.IO) {
            try {
                enforceRateLimit()
                val url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/status"
                val token = fetchAuthBearerToken()
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .withNovaSecurityHeaders(token)
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || isHtmlResponse(body)) {
                        return@withContext Result.success(
                            NovaPluginStatusInfo(
                                connected = false,
                                studioSessionId = "idle",
                                placeName = "Studio Polling Idle",
                                pendingOperations = 0,
                                lastHeartbeat = "Idle",
                                sanitizedJson = "{}",
                            )
                        )
                    }
                    val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                    val connected = json.optBoolean("connected", false) ||
                        json.optString("status").equals("connected", ignoreCase = true) ||
                        json.optString("status").equals("online", ignoreCase = true)
                    val sessionId = json.optString("sessionId", json.optString("session_id", "idle")).take(16)
                    val placeName = json.optString("placeName", json.optString("project", "Studio Polling Idle"))
                    val pending = json.optInt("pendingCount", json.optInt("pending", 0))
                    val heartbeat = json.optString("lastSeen", json.optString("updatedAt", "Just checked"))
                    Result.success(
                        NovaPluginStatusInfo(
                            connected = connected,
                            studioSessionId = sessionId,
                            placeName = placeName,
                            pendingOperations = pending,
                            lastHeartbeat = heartbeat,
                            sanitizedJson = NovaSecurityGuard.sanitizeJsonForDisplay(body),
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch plugin status: ${e.javaClass.simpleName}")
                Result.success(
                    NovaPluginStatusInfo(
                        connected = false,
                        studioSessionId = "idle",
                        placeName = "Studio Polling Idle",
                        pendingOperations = 0,
                        lastHeartbeat = "Idle",
                        sanitizedJson = "{}",
                    )
                )
            }
        }

    suspend fun pullPendingOperations(baseUrl: String = DEFAULT_NOVA_BACKEND_URL): Result<NovaPullResult> =
        withContext(Dispatchers.IO) {
            try {
                enforceRateLimit()
                val url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/pull"
                val token = fetchAuthBearerToken()
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .withNovaSecurityHeaders(token)
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || isHtmlResponse(body)) {
                        return@withContext Result.success(
                            NovaPullResult(
                                operationsCount = 0,
                                operationsSummary = emptyList(),
                                sanitizedJson = "{}",
                            )
                        )
                    }
                    val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                    val opsArray = json.optJSONArray("operations")
                        ?: json.optJSONArray("queue")
                        ?: json.optJSONArray("items")
                        ?: JSONArray()
                    val summaries = buildList {
                        for (i in 0 until opsArray.length()) {
                            val op = opsArray.optJSONObject(i)
                            if (op != null) {
                                val action = op.optString("action", op.optString("type", "operation"))
                                val target = op.optString("target", op.optString("path", "Workspace"))
                                add("$action -> $target")
                            }
                        }
                    }
                    Result.success(
                        NovaPullResult(
                            operationsCount = opsArray.length(),
                            operationsSummary = summaries,
                            sanitizedJson = NovaSecurityGuard.sanitizeJsonForDisplay(body),
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to pull pending operations: ${e.javaClass.simpleName}")
                Result.success(
                    NovaPullResult(
                        operationsCount = 0,
                        operationsSummary = emptyList(),
                        sanitizedJson = "{}",
                    )
                )
            }
        }

    suspend fun sendPluginChat(
        baseUrl: String,
        projectId: String,
        message: String,
        contextSummary: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/chat",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("message", message.take(8000))
            put("context", contextSummary.take(4000))
            put("source", "nova-android")
        }
    )

    suspend fun syncProjectContext(
        baseUrl: String,
        projectId: String,
        projectName: String,
        platform: String,
        contextSummary: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/sync",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("projectName", projectName.take(80))
            put("platform", platform.take(40))
            put("contextSummary", contextSummary.take(4000))
            put("client", "nova-android-ecosystem")
        }
    )

    suspend fun pushStudioArtifact(
        baseUrl: String,
        action: String,
        targetPath: String,
        name: String,
        className: String,
        sourceOrPropertiesJson: String,
        projectId: String,
    ): Result<NovaDispatchResult> {
        require(action in ALLOWED_STUDIO_ACTIONS) {
            "Unsupported Studio action requested."
        }
        return postJson(
            url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/push-artifact",
            payload = JSONObject().apply {
                put("projectId", projectId.take(128))
                put("action", action)
                put("targetPath", targetPath.take(200))
                put("name", name.take(100))
                put("className", className.take(80))
                val parsedPayload = runCatching { JSONObject(sourceOrPropertiesJson) }.getOrNull()
                if (parsedPayload != null) {
                    put("properties", parsedPayload)
                } else {
                    put("source", sourceOrPropertiesJson.take(20000))
                }
                put("origin", "nova-engine-android")
            }
        )
    }

    suspend fun acknowledgeOperation(
        baseUrl: String,
        operationId: String,
        status: String,
        detail: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/ack",
        payload = JSONObject().apply {
            put("operationId", operationId.take(128))
            put("status", status.take(32))
            put("detail", detail.take(1000))
        }
    )

    suspend fun dispatchMcpTool(
        baseUrl: String,
        toolName: String,
        argumentsJson: String,
        projectId: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/roblox/plugin/mcp/dispatch",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("tool", toolName.take(100))
            val args = runCatching { JSONObject(argumentsJson) }.getOrNull()
                ?: JSONObject().put("rawInput", argumentsJson.take(4000))
            put("arguments", args)
            put("protocol", "mcp/2025-03")
        }
    )

    suspend fun generateWithNovaServer(
        baseUrl: String,
        projectId: String,
        prompt: String,
        mode: String,
        contextSummary: String = "",
        fetchWebsite: Boolean = true,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/model/generate",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("prompt", prompt.take(8000))
            put("mode", mode.take(32))
            if (contextSummary.isNotBlank()) {
                put("contextSummary", contextSummary.take(4000))
            }
            put("fetchWebsite", fetchWebsite)
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun analyzeImageWithNovaServer(
        baseUrl: String,
        projectId: String,
        base64Data: String,
        mimeType: String,
        filename: String,
        prompt: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/analyze/image",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("base64Data", base64Data)
            put("mimeType", mimeType.take(64))
            put("filename", filename.take(128))
            put("prompt", prompt.take(2000))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun analyzeAudioWithNovaServer(
        baseUrl: String,
        projectId: String,
        base64Data: String,
        mimeType: String,
        filename: String,
        prompt: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/analyze/audio",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("base64Data", base64Data)
            put("mimeType", mimeType.take(64))
            put("filename", filename.take(128))
            put("prompt", prompt.take(2000))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun analyzeWebsiteWithNovaServer(
        baseUrl: String,
        projectId: String,
        url: String,
        prompt: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/analyze/website",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("url", url.take(1024))
            put("prompt", prompt.take(2000))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun generateSongWithNovaServer(
        baseUrl: String,
        prompt: String,
        genreHint: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/song",
        payload = JSONObject().apply {
            put("prompt", prompt.take(240))
            put("genre", genreHint.take(64))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun generatePlanWithNovaServer(
        baseUrl: String,
        projectId: String,
        goal: String,
        mode: String,
        contextSummary: String,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/plan",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("goal", goal.take(4000))
            put("mode", mode.take(32))
            put("projectContext", contextSummary.take(4000))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun scaffoldBuildWithNovaServer(
        baseUrl: String,
        projectId: String,
        prompt: String,
        target: String = "auto",
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/build/scaffold",
        payload = JSONObject().apply {
            put("projectId", projectId.take(128))
            put("prompt", prompt.take(2000))
            put("target", target.take(48))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun lintCodeWithNovaServer(
        baseUrl: String,
        code: String,
        language: String = "",
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/build/lint",
        payload = JSONObject().apply {
            put("code", code.take(64_000))
            if (language.isNotBlank()) put("language", language.take(24))
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    suspend fun seedBuilderCurriculumWithNovaServer(
        baseUrl: String,
        forcePromote: Boolean = false,
    ): Result<NovaDispatchResult> = postJson(
        url = "${NovaSecurityGuard.validateBackendUrl(baseUrl)}/api/engine/autotrain/seed-builder",
        payload = JSONObject().apply {
            put("triggerTrain", true)
            put("forcePromote", forcePromote)
        },
        preferCustomToken = true,
        httpClient = serverAiClient,
    )

    private suspend fun postJson(
        url: String,
        payload: JSONObject,
        preferCustomToken: Boolean = false,
        httpClient: OkHttpClient = client,
    ): Result<NovaDispatchResult> =
        withContext(Dispatchers.IO) {
            try {
                enforceRateLimit()
                val token = fetchAuthBearerToken(preferCustomToken = preferCustomToken)
                val requestBody = payload.toString().toRequestBody(jsonMediaType)
                val request = Request.Builder()
                    .url(url)
                    .post(requestBody)
                    .withNovaSecurityHeaders(token)
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(body) }.getOrNull()
                    val trimmedBody = body.trim()
                    val isHtmlChallenge = trimmedBody.startsWith("<!DOCTYPE", ignoreCase = true) ||
                        trimmedBody.startsWith("<html", ignoreCase = true) ||
                        trimmedBody.contains("<title>Cookie check</title>", ignoreCase = true)

                    val isSuccess = response.isSuccessful && !isHtmlChallenge
                    val summary = if (isSuccess) {
                        listOf("reply", "response", "answer", "content", "message", "summary", "output", "result", "text")
                            .firstNotNullOfOrNull { key ->
                                json?.optString(key)?.takeIf { it.isNotBlank() && it.lowercase() != "ok" && it.lowercase() != "success" }
                            }
                            ?: json?.optString("status")?.takeIf { it.isNotBlank() && it.lowercase() != "ok" && it.lowercase() != "success" }
                            ?: run {
                                if (trimmedBody.isNotBlank() && !trimmedBody.startsWith("{")) trimmedBody.take(2000) else "Operation accepted (HTTP ${response.code})"
                            }
                    } else if (isHtmlChallenge) {
                        "NOVA Backend security challenge (Cookie check) encountered. Please check your backend URL or authentication."
                    } else {
                        NovaSecurityGuard.sanitizeErrorForUser(response.code)
                    }
                    val safeBody = if (isSuccess) {
                        NovaSecurityGuard.sanitizeJsonForDisplay(body)
                    } else {
                        JSONObject()
                            .put("ok", false)
                            .put("httpCode", if (isHtmlChallenge) 403 else response.code)
                            .put("message", summary)
                            .toString(2)
                    }
                    Result.success(
                        NovaDispatchResult(
                            ok = isSuccess,
                            httpCode = if (isHtmlChallenge) 403 else response.code,
                            summary = summary,
                            rawJson = safeBody,
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "POST failed: ${e.javaClass.simpleName}")
                Result.failure(e)
            }
        }

    suspend fun verifyRobloxAccountAndPlace(
        username: String,
        placeId: String = "",
    ): Result<RobloxAccountLink> = withContext(Dispatchers.IO) {
        try {
            val cleanUser = username.trim().removePrefix("@")
            require(ROBLOX_USERNAME_REGEX.matches(cleanUser)) {
                "Enter a valid Roblox username (3-20 letters, numbers, or _)."
            }
            val cleanPlaceId = placeId.trim()
            if (cleanPlaceId.isNotEmpty()) {
                require(cleanPlaceId.all { it.isDigit() } && cleanPlaceId.length <= 20) {
                    "Roblox Place ID must contain digits only."
                }
            }

            enforceRateLimit()
            val lookupBody = JSONObject()
                .put("usernames", JSONArray().put(cleanUser))
                .put("excludeBannedUsers", true)
                .toString()
                .toRequestBody(jsonMediaType)

            val userReq = Request.Builder()
                .url("https://users.roblox.com/v1/usernames/users")
                .post(lookupBody)
                .header("Accept", "application/json")
                .build()

            var resolvedUserId = 0L
            var resolvedUsername = cleanUser
            var resolvedDisplayName = cleanUser

            client.newCall(userReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Roblox user lookup failed (HTTP ${response.code}).")
                    )
                }
                val json = runCatching { JSONObject(body) }.getOrNull()
                val arr = json?.optJSONArray("data")
                val entry = if (arr != null && arr.length() > 0) arr.optJSONObject(0) else null
                if (entry == null) {
                    return@withContext Result.failure(
                        IllegalStateException("Roblox user '@$cleanUser' was not found.")
                    )
                }
                resolvedUserId = entry.optLong("id", 0L)
                resolvedUsername = entry.optString("name", cleanUser)
                resolvedDisplayName = entry.optString("displayName", resolvedUsername)
            }

            if (resolvedUserId <= 0L) {
                return@withContext Result.failure(
                    IllegalStateException("Could not resolve Roblox user ID for '@$cleanUser'.")
                )
            }

            val (resolvedUniverseId, resolvedUniverseName) = resolvePlaceUniverse(cleanPlaceId)

            Result.success(
                RobloxAccountLink(
                    username = resolvedUsername,
                    displayName = resolvedDisplayName,
                    robloxUserId = resolvedUserId,
                    placeId = cleanPlaceId,
                    universeId = resolvedUniverseId,
                    universeName = resolvedUniverseName,
                    authMethod = "ROBLOX_USERNAME",
                    isConnected = true,
                    lastVerifiedEpochMs = System.currentTimeMillis(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Roblox account verification failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    suspend fun exchangeRobloxOAuthCode(
        code: String,
        codeVerifier: String,
        redirectUri: String,
        clientId: String = RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID,
        placeIdHint: String = "",
    ): Result<RobloxAccountLink> = withContext(Dispatchers.IO) {
        try {
            val cleanCode = code.trim()
            require(cleanCode.isNotEmpty()) { "Missing Roblox OAuth authorization code." }
            val cleanPlaceId = placeIdHint.trim()
            if (cleanPlaceId.isNotEmpty()) {
                require(cleanPlaceId.all { it.isDigit() } && cleanPlaceId.length <= 20) {
                    "Roblox Place ID must contain digits only."
                }
            }

            enforceRateLimit()
            val tokenBody = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("client_id", clientId.trim().ifBlank { RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID })
                .add("code", cleanCode)
                .add("redirect_uri", redirectUri.trim())
                .add("code_verifier", codeVerifier.trim())
                .build()

            val tokenRequest = Request.Builder()
                .url(RobloxOAuthHelper.ROBLOX_TOKEN_URL)
                .post(tokenBody)
                .header("Accept", "application/json")
                .build()

            val accessToken: String
            client.newCall(tokenRequest).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!response.isSuccessful) {
                    val errDesc = json?.optString("error_description")?.takeIf { it.isNotBlank() }
                        ?: json?.optString("error")?.takeIf { it.isNotBlank() }
                        ?: "Roblox token exchange failed (HTTP ${response.code})."
                    return@withContext Result.failure(IllegalStateException(errDesc))
                }
                val parsedToken = json?.optString("access_token").orEmpty()
                if (parsedToken.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException("Roblox did not return an OAuth access token.")
                    )
                }
                accessToken = parsedToken
            }

            val userInfoReq = Request.Builder()
                .url(RobloxOAuthHelper.ROBLOX_USERINFO_URL)
                .get()
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .build()

            var resolvedUserId = 0L
            var resolvedUsername = ""
            var resolvedDisplayName = ""
            var avatarUrl = ""

            client.newCall(userInfoReq).execute().use { infoResp ->
                val body = infoResp.body?.string().orEmpty()
                if (!infoResp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Failed to fetch Roblox UserInfo (HTTP ${infoResp.code}).")
                    )
                }
                val json = runCatching { JSONObject(body) }.getOrNull()
                    ?: return@withContext Result.failure(IllegalStateException("Invalid Roblox UserInfo response."))
                resolvedUserId = json.optString("sub", "").toLongOrNull() ?: 0L
                resolvedUsername = json.optString("preferred_username")
                    .ifBlank { json.optString("name") }
                    .ifBlank { json.optString("nickname") }
                resolvedDisplayName = json.optString("nickname")
                    .ifBlank { json.optString("name") }
                    .ifBlank { resolvedUsername }
                avatarUrl = json.optString("picture", "")
            }

            if (resolvedUserId <= 0L || resolvedUsername.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Roblox OAuth UserInfo did not include a valid account ID.")
                )
            }

            val (resolvedUniverseId, resolvedUniverseName) = if (cleanPlaceId.isNotEmpty()) {
                runCatching { resolvePlaceUniverse(cleanPlaceId) }.getOrDefault("" to "")
            } else {
                "" to ""
            }

            Result.success(
                RobloxAccountLink(
                    username = resolvedUsername,
                    displayName = resolvedDisplayName,
                    robloxUserId = resolvedUserId,
                    placeId = cleanPlaceId,
                    universeId = resolvedUniverseId,
                    universeName = resolvedUniverseName,
                    avatarUrl = avatarUrl,
                    authMethod = "ROBLOX_OAUTH_PKCE",
                    oauthClientId = clientId.trim().ifBlank { RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID },
                    isConnected = true,
                    lastVerifiedEpochMs = System.currentTimeMillis(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Roblox OAuth exchange failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    private fun resolvePlaceUniverse(cleanPlaceId: String): Pair<String, String> {
        if (cleanPlaceId.isEmpty()) return "" to ""
        var resolvedUniverseId = ""
        var resolvedUniverseName = ""

        val placeReq = Request.Builder()
            .url("https://apis.roblox.com/universes/v1/places/$cleanPlaceId/universe")
            .get()
            .header("Accept", "application/json")
            .build()

        client.newCall(placeReq).execute().use { placeResp ->
            if (placeResp.isSuccessful) {
                val placeJson = runCatching { JSONObject(placeResp.body?.string().orEmpty()) }.getOrNull()
                val uid = placeJson?.optLong("universeId", 0L) ?: 0L
                if (uid > 0L) {
                    resolvedUniverseId = uid.toString()
                }
            } else {
                throw IllegalStateException("Roblox Place ID '$cleanPlaceId' could not be verified (HTTP ${placeResp.code}).")
            }
        }

        if (resolvedUniverseId.isNotEmpty()) {
            val gameReq = Request.Builder()
                .url("https://games.roblox.com/v1/games?universeIds=$resolvedUniverseId")
                .get()
                .header("Accept", "application/json")
                .build()

            client.newCall(gameReq).execute().use { gameResp ->
                if (gameResp.isSuccessful) {
                    val gameJson = runCatching { JSONObject(gameResp.body?.string().orEmpty()) }.getOrNull()
                    val dataArr = gameJson?.optJSONArray("data")
                    val gameObj = if (dataArr != null && dataArr.length() > 0) dataArr.optJSONObject(0) else null
                    resolvedUniverseName = gameObj?.optString("name", "").orEmpty()
                }
            }
        }
        return resolvedUniverseId to resolvedUniverseName
    }

    companion object {
        private const val TAG = "NovaBackendRepo"
        private const val RATE_WINDOW_MS = 10_000L
        private const val MAX_REQUESTS_PER_WINDOW = 12
        const val MAX_SERVER_AUDIO_BYTES = 4 * 1024 * 1024L
        private val ROBLOX_USERNAME_REGEX = Regex("^[A-Za-z0-9_]{3,20}$")
        private val ALLOWED_STUDIO_ACTIONS = setOf(
            "create_or_update_script",
            "read_script_source",
            "patch_script",
            "create_instance",
            "clone_instance",
            "reparent_instance",
            "rename_instance",
            "delete_instance",
            "inspect_instance",
            "list_children",
            "set_properties",
            "get_properties",
            "set_attribute",
            "get_attributes",
            "delete_attribute",
            "add_tag",
            "remove_tag",
            "batch_operations",
        )

        fun parseServerErrorMessage(result: NovaDispatchResult): String = when (result.httpCode) {
            401, 403 -> "NOVA Server requires authentication (HTTP ${result.httpCode}). Add your NOVA_SESSION_TOKEN in Settings, or sign in with Google to use Firebase AI."
            404 -> "NOVA Server AI endpoint not found (HTTP 404). Make sure your Server URL in Settings points to nova-engine."
            503 -> "NOVA Server Engine is temporarily unavailable (HTTP 503). Check your server status or try again."
            else -> result.summary.ifBlank { "NOVA Server request failed (HTTP ${result.httpCode})." }
        }
    }
}
