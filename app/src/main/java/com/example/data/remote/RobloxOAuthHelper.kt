package com.example.data.remote

import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object RobloxOAuthHelper {
    const val ROBLOX_OAUTH_CLIENT_ID = "7980976243739346890"
    const val ROBLOX_REDIRECT_URI_APP = "novaai://oauth/roblox"
    const val ROBLOX_REDIRECT_URI_WEB = "https://bochazard.github.io/NovaAi/roblox-callback.html"
    const val ROBLOX_REDIRECT_URI_ROOT = "https://bochazard.github.io/NovaAi/"
    const val ROBLOX_DEFAULT_REDIRECT_URI = ROBLOX_REDIRECT_URI_WEB
    const val ROBLOX_AUTHORIZE_URL = "https://apis.roblox.com/oauth/v1/authorize"
    const val ROBLOX_TOKEN_URL = "https://apis.roblox.com/oauth/v1/token"
    const val ROBLOX_USERINFO_URL = "https://apis.roblox.com/oauth/v1/userinfo"
    const val ROBLOX_DEFAULT_SCOPES = "openid profile"

    private const val PKCE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
    private val secureRandom = SecureRandom()

    data class OAuthCallbackPayload(
        val code: String?,
        val state: String?,
        val error: String?,
        val errorDescription: String?,
    )

    fun generateCodeVerifier(length: Int = 64): String {
        val safeLen = length.coerceIn(43, 128)
        return buildString(safeLen) {
            repeat(safeLen) {
                append(PKCE_CHARS[secureRandom.nextInt(PKCE_CHARS.length)])
            }
        }
    }

    fun computeCodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }

    fun createAuthorizationRequest(
        clientId: String = ROBLOX_OAUTH_CLIENT_ID,
        redirectUri: String = ROBLOX_DEFAULT_REDIRECT_URI,
        placeIdHint: String = "",
        scopes: String = ROBLOX_DEFAULT_SCOPES,
    ): Pair<Uri, PendingRobloxOAuth> {
        val cleanClientId = clientId.trim().ifBlank { ROBLOX_OAUTH_CLIENT_ID }
        val cleanRedirect = redirectUri.trim().ifBlank { ROBLOX_DEFAULT_REDIRECT_URI }
        val verifier = generateCodeVerifier()
        val challenge = computeCodeChallenge(verifier)
        val state = generateState()

        val authUri = Uri.parse(ROBLOX_AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("redirect_uri", cleanRedirect)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", scopes)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .build()

        val pending = PendingRobloxOAuth(
            state = state,
            codeVerifier = verifier,
            redirectUri = cleanRedirect,
            clientId = cleanClientId,
            placeIdHint = placeIdHint.trim(),
        )
        return authUri to pending
    }

    fun isRobloxOAuthCallbackUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val hasOAuthParams = uri.getQueryParameter("code") != null || uri.getQueryParameter("error") != null
        val matchesAppScheme = uri.scheme.equals("novaai", ignoreCase = true) &&
            uri.host.equals("oauth", ignoreCase = true)
        val matchesPackageScheme = uri.scheme.equals("dev.nova.ai", ignoreCase = true) &&
            uri.host.equals("oauth", ignoreCase = true)
        val matchesLegacyPackageScheme = uri.scheme.equals("com.aistudio.novaai.vqxkzm", ignoreCase = true) &&
            uri.host.equals("oauth", ignoreCase = true)
        val matchesWebCallback = uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("bochazard.github.io", ignoreCase = true)
        return hasOAuthParams && (matchesAppScheme || matchesPackageScheme || matchesLegacyPackageScheme || matchesWebCallback)
    }

    fun parseCallback(input: String): OAuthCallbackPayload {
        val trimmed = input.trim()
        val uri = if (trimmed.contains("://")) {
            runCatching { Uri.parse(trimmed) }.getOrNull()
        } else if (trimmed.contains("code=") || trimmed.contains("error=")) {
            runCatching { Uri.parse("$ROBLOX_REDIRECT_URI_APP?${trimmed.trimStart('?')}") }.getOrNull()
        } else {
            return OAuthCallbackPayload(
                code = trimmed.takeIf { it.isNotBlank() },
                state = null,
                error = null,
                errorDescription = null,
            )
        }
        return OAuthCallbackPayload(
            code = uri?.getQueryParameter("code")?.takeIf { it.isNotBlank() },
            state = uri?.getQueryParameter("state")?.takeIf { it.isNotBlank() },
            error = uri?.getQueryParameter("error")?.takeIf { it.isNotBlank() },
            errorDescription = uri?.getQueryParameter("error_description")?.takeIf { it.isNotBlank() },
        )
    }
}
