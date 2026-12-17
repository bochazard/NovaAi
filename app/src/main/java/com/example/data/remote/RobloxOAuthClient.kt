package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.TimeUnit
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class RobloxOAuthResult(
    val account: RobloxAccountLink,
)

object RobloxOAuthCallbackBus {
    private val callbacks = Channel<Uri>(Channel.BUFFERED)

    val events = callbacks.receiveAsFlow()

    fun publish(uri: Uri?) {
        if (uri != null && uri.scheme == RobloxOAuthClient.REDIRECT_SCHEME) {
            callbacks.trySend(uri)
        }
    }
}

/**
 * Roblox OAuth for a public Android client. Uses Authorization Code + PKCE;
 * no client secret is embedded in the APK.
 */
class RobloxOAuthClient(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("nova_roblox_oauth_secure", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    fun authorizationIntent(): Intent {
        val verifier = randomUrlSafe(64)
        val state = randomUrlSafe(32)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        writeSecret("pending_verifier", verifier)
        writeSecret("pending_state", state)

        val url = Uri.parse(AUTHORIZE_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", "openid profile")
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .build()

        return Intent(Intent.ACTION_VIEW, url)
    }

    suspend fun completeCallback(uri: Uri): RobloxOAuthResult = withContext(Dispatchers.IO) {
        require(uri.scheme == REDIRECT_SCHEME && uri.host == REDIRECT_HOST && uri.path == REDIRECT_PATH) {
            "Unexpected Roblox sign-in callback."
        }
        uri.getQueryParameter("error")?.let { error ->
            val description = uri.getQueryParameter("error_description").orEmpty()
            clearPending()
            throw IllegalStateException(description.ifBlank { "Roblox sign-in failed: $error" })
        }

        val returnedState = uri.getQueryParameter("state").orEmpty()
        val expectedState = readSecret("pending_state")
        val verifier = readSecret("pending_verifier")
        clearPending()
        require(returnedState.isNotBlank() && expectedState.isNotBlank() &&
            MessageDigest.isEqual(returnedState.toByteArray(), expectedState.toByteArray())) {
            "Roblox sign-in could not be verified. Please try again."
        }
        require(verifier.isNotBlank()) { "The sign-in session expired. Please connect again." }
        val code = uri.getQueryParameter("code").orEmpty()
        require(code.isNotBlank()) { "Roblox did not return an authorization code." }

        val tokenBody = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", CLIENT_ID)
            .add("redirect_uri", REDIRECT_URI)
            .add("code", code)
            .add("code_verifier", verifier)
            .build()
        val tokenJson = executeJson(
            Request.Builder().url(TOKEN_ENDPOINT).post(tokenBody).build(),
            "Roblox token exchange failed",
        )
        val accessToken = tokenJson.optString("access_token")
        require(accessToken.isNotBlank()) { "Roblox did not return an access token." }
        writeSecret("access_token", accessToken)
        writeSecret("refresh_token", tokenJson.optString("refresh_token"))

        val userJson = executeJson(
            Request.Builder()
                .url(USERINFO_ENDPOINT)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build(),
            "Could not retrieve the authenticated Roblox profile",
        )
        val userId = userJson.optString("sub").toLongOrNull()
            ?: throw IllegalStateException("Roblox returned an invalid account ID.")
        val username = userJson.optString("preferred_username")
            .ifBlank { userJson.optString("username") }
        val displayName = userJson.optString("nickname")
            .ifBlank { userJson.optString("name") }
            .ifBlank { username }
        require(username.isNotBlank()) { "Roblox did not return a username for this account." }

        RobloxOAuthResult(
            RobloxAccountLink(
                username = username,
                displayName = displayName,
                robloxUserId = userId,
                isConnected = true,
                isOAuthVerified = true,
                lastVerifiedEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    fun clearTokens() {
        listOf("access_token", "refresh_token", "pending_state", "pending_verifier").forEach(::removeSecret)
    }

    private fun executeJson(request: Request, failurePrefix: String): JSONObject {
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(body).optString("error_description") }.getOrNull()
                    .orEmpty()
                throw IllegalStateException(detail.ifBlank { "$failurePrefix (HTTP ${response.code})." })
            }
            return JSONObject(body)
        }
    }

    private fun clearPending() {
        removeSecret("pending_state")
        removeSecret("pending_verifier")
    }

    private fun randomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private fun writeSecret(name: String, value: String) {
        if (value.isBlank()) {
            removeSecret(name)
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("${name}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(name, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    private fun readSecret(name: String): String {
        val encoded = prefs.getString(name, null) ?: return ""
        val iv = prefs.getString("${name}_iv", null) ?: return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun removeSecret(name: String) {
        prefs.edit().remove(name).remove("${name}_iv").apply()
    }

    companion object {
        const val CLIENT_ID = "7980976243739346890"
        const val REDIRECT_URI = "com.aistudio.novaai.vqxkzm://oauth/roblox"
        const val REDIRECT_SCHEME = "com.aistudio.novaai.vqxkzm"
        const val REDIRECT_HOST = "oauth"
        const val REDIRECT_PATH = "/roblox"
        private const val AUTHORIZE_ENDPOINT = "https://apis.roblox.com/oauth/v1/authorize"
        private const val TOKEN_ENDPOINT = "https://apis.roblox.com/oauth/v1/token"
        private const val USERINFO_ENDPOINT = "https://apis.roblox.com/oauth/v1/userinfo"
        private const val KEY_ALIAS = "nova.roblox.oauth.aes.v1"
    }
}
