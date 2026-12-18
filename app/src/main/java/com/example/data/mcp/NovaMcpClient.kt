package com.example.data.mcp

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Generic MCP Streamable HTTP client. No provider-specific assumptions:
 * any server implementing the MCP JSON-RPC HTTP transport can be registered.
 */
class NovaMcpClient(
    private val endpoint: String,
    bearerToken: String? = null,
) {
    data class Tool(
        val name: String,
        val description: String,
        val inputSchema: JsonObject,
        val readOnly: Boolean,
    )

    data class Connection(
        val serverInfo: JsonObject?,
        val protocolVersion: String,
        val tools: List<Tool>,
        val sessionId: String?,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }
    private val ids = AtomicLong(1)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS)
        .build()
    @Volatile internal var bearerToken: String? = bearerToken
    @Volatile private var sessionId: String? = null
    @Volatile private var protocolVersion = "2025-11-25"

    suspend fun beginOAuth(): String = NovaMcpOAuth.begin(this, endpoint)

    suspend fun connect(): Connection = withContext(Dispatchers.IO) {
        require(endpoint.startsWith("https://") || endpoint.startsWith("http://")) {
            "Enter a valid HTTP or HTTPS MCP endpoint."
        }
        val initialized = rpc(
            "initialize",
            buildJsonObject {
                put("protocolVersion", protocolVersion)
                put("capabilities", buildJsonObject {})
                put("clientInfo", buildJsonObject {
                    put("name", "NOVA AI")
                    put("version", BuildConfig.VERSION_NAME)
                })
            },
        )
        val negotiated = initialized["protocolVersion"]?.toString()?.trim('"')
        if (!negotiated.isNullOrBlank()) protocolVersion = negotiated
        notify("notifications/initialized")
        val listed = rpc("tools/list", buildJsonObject {})
        val tools = (listed["tools"] as? JsonArray).orEmpty().mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.toString()?.trim('"')?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            Tool(
                name = name,
                description = obj["description"]?.toString()?.trim('"').orEmpty(),
                inputSchema = obj["inputSchema"] as? JsonObject ?: buildJsonObject {},
                readOnly = ((obj["annotations"] as? JsonObject)?.get("readOnlyHint")?.toString()?.trim('"') == "true"),
            )
        }
        Connection(
            serverInfo = initialized["serverInfo"] as? JsonObject,
            protocolVersion = protocolVersion,
            tools = tools,
            sessionId = sessionId,
        )
    }

    suspend fun callTool(name: String, arguments: JsonObject = buildJsonObject {}): JsonElement =
        withContext(Dispatchers.IO) {
            require(name.isNotBlank()) { "Tool name cannot be empty." }
            rpc("tools/call", buildJsonObject {
                put("name", name)
                put("arguments", arguments)
            })
        }

    private fun notify(method: String) {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
        }
        val request = requestBuilder(payload).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 202) {
                throw IOException("MCP notification failed (HTTP ${response.code}).")
            }
        }
    }

    private fun rpc(method: String, params: JsonObject): JsonObject {
        val id = ids.getAndIncrement()
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val request = requestBuilder(payload).build()
        return client.newCall(request).execute().use { response ->
            sessionId = response.header("Mcp-Session-Id") ?: sessionId
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching {
                    json.parseToJsonElement(raw).jsonObject["error"]?.toString()
                }.getOrNull()
                throw IOException(
                    when (response.code) {
                        401, 403 -> "MCP authentication required or access denied (HTTP ${response.code})."
                        404, 405 -> "Endpoint does not expose Streamable HTTP MCP (HTTP ${response.code})."
                        else -> "MCP request failed (HTTP ${response.code})${detail?.let { ": $it" }.orEmpty()}"
                    }
                )
            }
            val contentType = response.header("Content-Type").orEmpty()
            val isSse = contentType.contains("text/event-stream", ignoreCase = true) ||
                raw.trimStart().startsWith("data:") ||
                raw.trimStart().startsWith("event:")
            val body = if (isSse) {
                raw.lineSequence()
                    .map { it.trimStart() }
                    .filter { it.startsWith("data:") }
                    .map { it.removePrefix("data:").trim() }
                    .filter(String::isNotBlank)
                    .lastOrNull()
                    ?: throw IOException("MCP returned an empty event stream.")
            } else raw
            val envelope = runCatching { json.parseToJsonElement(body).jsonObject }
                .getOrElse { throw IOException("MCP returned an invalid JSON-RPC response.", it) }
            envelope["error"]?.let { throw IOException("MCP error: $it") }
            envelope["result"] as? JsonObject
                ?: throw IOException("MCP response did not contain a result.")
        }
    }

    private fun requestBuilder(payload: JsonObject): Request.Builder {
        val body = json.encodeToString(JsonObject.serializer(), payload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        return Request.Builder()
            .url(endpoint)
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", protocolVersion)
            .apply {
                sessionId?.let { header("Mcp-Session-Id", it) }
                bearerToken?.takeIf(String::isNotBlank)?.let { header("Authorization", "Bearer $it") }
            }
    }
}
