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
    val isConnected: Boolean = false,
    val isOAuthVerified: Boolean = false,
    val lastVerifiedEpochMs: Long = 0L,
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
        if (username.isBlank() || userId <= 0L || !json.optBoolean("isOAuthVerified", false)) return RobloxAccountLink()
        return RobloxAccountLink(
            username = username,
            displayName = json.optString("displayName", username),
            robloxUserId = userId,
            placeId = json.optString("placeId", ""),
            universeId = json.optString("universeId", ""),
            universeName = json.optString("universeName", ""),
            isConnected = json.optBoolean("isConnected", true),
            isOAuthVerified = true,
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
            .put("isConnected", link.isConnected)
            .put("isOAuthVerified", link.isOAuthVerified)
            .put("lastVerifiedEpochMs", link.lastVerifiedEpochMs)
            .toString()
        prefs.edit().putString(keyFor(scopeKey), json).apply()
    }

    fun clear(scopeKey: String) {
        prefs.edit().remove(keyFor(scopeKey)).apply()
    }

    private fun keyFor(scopeKey: String): String =
        "roblox_link_${scopeKey.ifBlank { "default" }}"

    private companion object {
        const val PREFS_NAME = "nova_roblox_connections"
    }
}
