package com.example.data.remote

import android.content.Context
import org.json.JSONObject

data class RobloxAccountLink(
    val username: String = "",
    val displayName: String = "",
    val robloxUserId: Long = 0L,
    val placeId: String = "",
    val universeId: String = "",
    val universeName: String = "",
    val avatarUrl: String = "",
    val authMethod: String = "ROBLOX_USERNAME",
    val oauthClientId: String = "",
    val isConnected: Boolean = false,
    val lastVerifiedEpochMs: Long = 0L,
)

data class PendingRobloxOAuth(
    val state: String,
    val codeVerifier: String,
    val redirectUri: String,
    val clientId: String,
    val placeIdHint: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

class RobloxConnectionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(scopeKey: String): RobloxAccountLink {
        val raw = prefs.getString(keyFor(scopeKey), null).orEmpty()
        if (raw.isBlank()) return RobloxAccountLink()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return RobloxAccountLink()
        val username = json.optString("username", "")
        val userId = json.optLong("robloxUserId", 0L)
        if (username.isBlank() || userId <= 0L) return RobloxAccountLink()
        return RobloxAccountLink(
            username = username,
            displayName = json.optString("displayName", username),
            robloxUserId = userId,
            placeId = json.optString("placeId", ""),
            universeId = json.optString("universeId", ""),
            universeName = json.optString("universeName", ""),
            avatarUrl = json.optString("avatarUrl", ""),
            authMethod = json.optString("authMethod", "ROBLOX_USERNAME"),
            oauthClientId = json.optString("oauthClientId", ""),
            isConnected = json.optBoolean("isConnected", true),
            lastVerifiedEpochMs = json.optLong("lastVerifiedEpochMs", 0L),
        )
    }

    fun save(scopeKey: String, link: RobloxAccountLink) {
        val json = JSONObject()
            .put("username", link.username)
            .put("displayName", link.displayName)
            .put("robloxUserId", link.robloxUserId)
            .put("placeId", link.placeId)
            .put("universeId", link.universeId)
            .put("universeName", link.universeName)
            .put("avatarUrl", link.avatarUrl)
            .put("authMethod", link.authMethod)
            .put("oauthClientId", link.oauthClientId)
            .put("isConnected", link.isConnected)
            .put("lastVerifiedEpochMs", link.lastVerifiedEpochMs)
            .toString()
        prefs.edit().putString(keyFor(scopeKey), json).apply()
    }

    fun clear(scopeKey: String) {
        prefs.edit()
            .remove(keyFor(scopeKey))
            .remove(pendingKeyFor(scopeKey))
            .apply()
    }

    fun savePendingOAuth(scopeKey: String, pending: PendingRobloxOAuth) {
        val json = JSONObject()
            .put("state", pending.state)
            .put("codeVerifier", pending.codeVerifier)
            .put("redirectUri", pending.redirectUri)
            .put("clientId", pending.clientId)
            .put("placeIdHint", pending.placeIdHint)
            .put("createdAtMs", pending.createdAtMs)
            .toString()
        // Use commit() so PKCE state survives immediate browser launch / process backgrounding
        prefs.edit().putString(pendingKeyFor(scopeKey), json).commit()
    }

    fun loadPendingOAuth(scopeKey: String): PendingRobloxOAuth? {
        val raw = prefs.getString(pendingKeyFor(scopeKey), null).orEmpty()
        if (raw.isBlank()) return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val state = json.optString("state", "")
        val codeVerifier = json.optString("codeVerifier", "")
        val redirectUri = json.optString("redirectUri", "")
        val clientId = json.optString("clientId", "")
        if (state.isBlank() || codeVerifier.isBlank() || redirectUri.isBlank() || clientId.isBlank()) {
            return null
        }
        return PendingRobloxOAuth(
            state = state,
            codeVerifier = codeVerifier,
            redirectUri = redirectUri,
            clientId = clientId,
            placeIdHint = json.optString("placeIdHint", ""),
            createdAtMs = json.optLong("createdAtMs", 0L),
        )
    }

    fun clearPendingOAuth(scopeKey: String) {
        prefs.edit().remove(pendingKeyFor(scopeKey)).apply()
    }

    private fun keyFor(scopeKey: String): String =
        "roblox_link_${scopeKey.ifBlank { "default" }}"

    private fun pendingKeyFor(scopeKey: String): String =
        "roblox_oauth_pending_${scopeKey.ifBlank { "default" }}"

    private companion object {
        const val PREFS_NAME = "nova_roblox_connections"
    }
}
