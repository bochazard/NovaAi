package com.example.data.mcp

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64
import java.util.concurrent.TimeUnit

/** MCP OAuth authorization-code flow with PKCE for Android public clients. */
object NovaMcpOAuth {
    private const val REDIRECT_URI = "com.aistudio.novaai.vqxkzm://oauth/mcp"
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private data class Pending(
        val client: NovaMcpClient,
        val tokenEndpoint: String,
        val clientId: String,
        val verifier: String,
        val state: String,
        val resource: String,
    )

    @Volatile private var pending: Pending? = null

    suspend fun begin(client: NovaMcpClient, endpoint: String): String = withContext(Dispatchers.IO) {
        val origin = Uri.parse(endpoint)
        val root = origin.scheme + "://" + (origin.authority ?: origin.host.orEmpty())
        val resourcePath = Uri.parse(endpoint).encodedPath.orEmpty().trim('/')
        val pathAwareMetadata = root + "/.well-known/oauth-protected-resource" +
            if (resourcePath.isBlank()) "" else "/$resourcePath"
        val resourceMetadata = runCatching { getJson(pathAwareMetadata) }
            .recoverCatching { getJson(root + "/.well-known/oauth-protected-resource") }
            .getOrElse { throw IOException("MCP OAuth discovery failed: " + (it.message ?: "Protected Resource Metadata unavailable.")) }
        val issuer = resourceMetadata["authorization_servers"]?.jsonArray?.firstOrNull()?.toString()?.trim('"')
            ?: throw IOException("MCP server did not publish authorization_servers in Protected Resource Metadata.")
        val issuerUri = Uri.parse(issuer)
        val issuerPath = issuerUri.encodedPath.orEmpty().trim('/')
        val issuerOrigin = issuerUri.scheme + "://" + issuerUri.authority
        val authMetadataUrl = issuerOrigin + "/.well-known/oauth-authorization-server" +
            if (issuerPath.isBlank()) "" else "/$issuerPath"
        val authMetadata = runCatching { getJson(authMetadataUrl) }
            .recoverCatching { getJson(issuer.trimEnd('/') + "/.well-known/openid-configuration") }
            .getOrElse { throw IOException("OAuth authorization-server metadata discovery failed: " + (it.message ?: "No RFC 8414 or OIDC metadata.")) }
        val authorizationEndpoint = authMetadata["authorization_endpoint"]?.toString()?.trim('"')
            ?: throw IOException("OAuth metadata is missing authorization_endpoint.")
        val tokenEndpoint = authMetadata["token_endpoint"]?.toString()?.trim('"')
            ?: throw IOException("OAuth metadata is missing token_endpoint.")
        val metadataClientId = if (authMetadata["client_id_metadata_document_supported"]?.toString()?.trim('"') == "true") {
            "https://bochazard.github.io/NovaAi/mcp-client-metadata.json"
        } else null
        val clientId = metadataClientId ?: run {
            val registrationEndpoint = authMetadata["registration_endpoint"]?.toString()?.trim('"')
                ?: throw IOException("Server supports neither NOVA client metadata documents nor dynamic registration. Add a pre-registered OAuth client.")
            val registration = buildJsonObject {
                put("client_name", "NOVA AI")
                put("application_type", "native")
                put("redirect_uris", buildJsonArray { add(JsonPrimitive(REDIRECT_URI)) })
                put("grant_types", buildJsonArray { add(JsonPrimitive("authorization_code")); add(JsonPrimitive("refresh_token")) })
                put("response_types", buildJsonArray { add(JsonPrimitive("code")) })
                put("token_endpoint_auth_method", "none")
            }
            val registered = postJson(registrationEndpoint, registration)
            registered["client_id"]?.toString()?.trim('"')
                ?: throw IOException("OAuth registration did not return a client_id.")
        }
        val verifier = randomToken(32)
        val state = randomToken(24)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        pending = Pending(client, tokenEndpoint, clientId, verifier, state, endpoint)
        Uri.parse(authorizationEndpoint).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("resource", endpoint)
            .build().toString()
    }

    suspend fun complete(callback: String) = withContext(Dispatchers.IO) {
        val p = pending ?: throw IOException("No MCP OAuth login is pending.")
        val uri = Uri.parse(callback)
        if (uri.getQueryParameter("state").isNullOrBlank() || uri.getQueryParameter("state") != p.state) {
            pending = null
            throw IOException("MCP OAuth state validation failed. Please reconnect.")
        }
        uri.getQueryParameter("error")?.let {
            pending = null
            throw IOException("MCP OAuth was declined: " + it)
        }
        val code = uri.getQueryParameter("code")?.takeIf(String::isNotBlank)
            ?: throw IOException("OAuth callback did not contain an authorization code.")
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", p.clientId)
            .add("code", code)
            .add("redirect_uri", REDIRECT_URI)
            .add("code_verifier", p.verifier)
            .add("resource", p.resource)
            .build()
        val request = Request.Builder().url(p.tokenEndpoint).post(body).build()
        val token = http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("OAuth token exchange failed (HTTP " + response.code + "): " + raw.take(300))
            json.parseToJsonElement(raw).jsonObject
        }
        p.client.bearerToken = token["access_token"]?.toString()?.trim('"')
            ?: throw IOException("OAuth token response did not include access_token.")
        val connection = p.client.connect()
        NovaMcpRegistry.register(p.resource, p.client, connection)
        pending = null
    }

    private fun getJson(url: String): JsonObject {
        val request = Request.Builder().url(url).get().header("Accept", "application/json").build()
        return http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("OAuth discovery failed (HTTP " + response.code + ") at " + url)
            json.parseToJsonElement(raw).jsonObject
        }
    }

    private fun postJson(url: String, value: JsonObject): JsonObject {
        val request = Request.Builder().url(url)
            .post(json.encodeToString(JsonObject.serializer(), value).toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json").build()
        return http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("OAuth client registration failed (HTTP " + response.code + "): " + raw.take(300))
            json.parseToJsonElement(raw).jsonObject
        }
    }

    private fun randomToken(bytes: Int): String {
        val data = ByteArray(bytes)
        SecureRandom().nextBytes(data)
        return Base64.encodeToString(data, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}
