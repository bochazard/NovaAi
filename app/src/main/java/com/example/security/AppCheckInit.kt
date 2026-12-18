package com.example.security

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val META_PREFS = "nova_app_check_meta"
private const val META_INTENT_VERIFIED = "intent_token_verified"
private const val META_CUSTOM_DEBUG_TOKEN = "custom_debug_token"
private const val META_PREFER_DEVICE_DEBUG = "prefer_device_debug"
private const val META_PREFER_RECAPTCHA = "prefer_recaptcha"

data class AppCheckDiagnostics(
    val mode: String = "Checking...",
    val isDebugBuild: Boolean = BuildConfig.DEBUG,
    val tokenReady: Boolean = false,
    val isChecking: Boolean = false,
    val detail: String = "",
    val deviceDebugToken: String = "",
    val customDebugToken: String = "",
)

fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    val existing = FirebaseApp.getApps(appContext).firstOrNull()
    if (existing != null) return existing

    val fromResources = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
    if (fromResources != null) return fromResources

    return runCatching {
        Log.w(TAG, "google-services.json resources absent; initializing FirebaseApp with explicit FirebaseOptions")
        val options = FirebaseOptions.Builder()
            .setApplicationId("1:479900078060:android:90ba4b39a067386539fac9")
            .setApiKey("AIzaSyCaXrQ6mmS-jtmMEi7brlOPn59QeaTxfJY")
            .setProjectId("gen-lang-client-0694901727")
            .setStorageBucket("gen-lang-client-0694901727.firebasestorage.app")
            .setGcmSenderId("479900078060")
            .build()
        FirebaseApp.initializeApp(appContext, options)
    }.onFailure { err ->
        Log.e(TAG, "Fallback FirebaseApp initialization failed", err)
    }.getOrNull() ?: FirebaseApp.getApps(appContext).firstOrNull()
}

private fun resolveRecaptchaSiteKey(context: Context): String {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName,
    )
    return if (resId != 0) context.getString(resId).trim() else ""
}

private fun activeModeLabel(context: Context): String {
    val appContext = context.applicationContext ?: context
    val metaPrefs = appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    val siteKey = resolveRecaptchaSiteKey(appContext)
    val preferRecaptcha = metaPrefs.getBoolean(META_PREFER_RECAPTCHA, false)
    val ciToken = BuildConfig.CI_APPCHECK_DEBUG_TOKEN.trim()
    return if (BuildConfig.DEBUG) {
        when {
            metaPrefs.getBoolean(META_INTENT_VERIFIED, false) -> "Debug Token (Launch Intent)"
            !metaPrefs.getString(META_CUSTOM_DEBUG_TOKEN, null).isNullOrBlank() -> "Debug Token (Custom)"
            ciToken.isNotEmpty() && !preferRecaptcha -> "Debug Token (Pre-configured)"
            preferRecaptcha && siteKey.isNotBlank() -> "reCAPTCHA Enterprise"
            else -> "Debug Token (Device)"
        }
    } else {
        "reCAPTCHA Enterprise"
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    try {
        val firebaseApp = ensureFirebaseInitialized(appContext) ?: return
        val siteKey = resolveRecaptchaSiteKey(appContext)

        if (BuildConfig.DEBUG) {
            val persistenceKey = firebaseApp.persistenceKey
            val prefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE,
            )
            val metaPrefs = appContext.getSharedPreferences(
                META_PREFS,
                Context.MODE_PRIVATE,
            )

            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
            val savedCustomToken = metaPrefs.getString(META_CUSTOM_DEBUG_TOKEN, null)?.trim().orEmpty()
            val ciDebugToken = BuildConfig.CI_APPCHECK_DEBUG_TOKEN.trim()
            val preferRecaptcha = metaPrefs.getBoolean(META_PREFER_RECAPTCHA, false)
            val existingSecret = prefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
            val hasIntentToken = metaPrefs.getBoolean(META_INTENT_VERIFIED, false)
            val appCheck = FirebaseAppCheck.getInstance(firebaseApp)

            when {
                intentDebugToken.isNotEmpty() -> {
                    // CRITICAL: MUST use commit() instead of apply() so the secret is written
                    // synchronously before DebugAppCheckProviderFactory reads it.
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, intentDebugToken)
                        .commit()
                    metaPrefs.edit()
                        .putBoolean(META_INTENT_VERIFIED, true)
                        .putBoolean(META_PREFER_RECAPTCHA, false)
                        .commit()
                    Log.d(TAG, "App Check debug secret configured from launch intent.")
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                }

                hasIntentToken && existingSecret.isNotEmpty() -> {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed using intent-verified secret.")
                }

                savedCustomToken.isNotEmpty() -> {
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, savedCustomToken)
                        .commit()
                    metaPrefs.edit()
                        .putBoolean(META_PREFER_RECAPTCHA, false)
                        .commit()
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed using user-configured debug token.")
                }

                ciDebugToken.isNotEmpty() && !preferRecaptcha -> {
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, ciDebugToken)
                        .commit()
                    metaPrefs.edit()
                        .putBoolean(META_PREFER_DEVICE_DEBUG, true)
                        .putBoolean(META_PREFER_RECAPTCHA, false)
                        .commit()
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed using pre-configured build debug token.")
                }

                preferRecaptcha && siteKey.isNotBlank() -> {
                    if (existingSecret.isNotEmpty()) {
                        prefs.edit().remove(DEBUG_SECRET_KEY).commit()
                    }
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (explicitly selected).")
                }

                else -> {
                    val tokenToUse = existingSecret.ifEmpty { UUID.randomUUID().toString() }
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, tokenToUse)
                        .commit()
                    metaPrefs.edit()
                        .putBoolean(META_PREFER_DEVICE_DEBUG, true)
                        .putBoolean(META_PREFER_RECAPTCHA, false)
                        .commit()
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed immediately with persistent device debug token.")
                }
            }
        } else {
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun readAppCheckSecrets(context: Context): Pair<String, String> {
    val appContext = context.applicationContext ?: context
    val firebaseApp = ensureFirebaseInitialized(appContext) ?: return "" to ""
    val prefs = appContext.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
        Context.MODE_PRIVATE,
    )
    val metaPrefs = appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    val deviceSecret = prefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
    val customSecret = metaPrefs.getString(META_CUSTOM_DEBUG_TOKEN, null)?.trim().orEmpty()
    return deviceSecret to customSecret
}

fun saveCustomDebugToken(context: Context, rawToken: String): Result<String> {
    val trimmed = rawToken.trim()
    if (trimmed.length < 8) {
        return Result.failure(IllegalArgumentException("Enter a valid Firebase App Check debug token UUID."))
    }
    val appContext = context.applicationContext ?: context
    val firebaseApp = ensureFirebaseInitialized(appContext)
        ?: return Result.failure(IllegalStateException("FirebaseApp is not initialized."))

    val prefs = appContext.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
        Context.MODE_PRIVATE,
    )
    val metaPrefs = appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)

    prefs.edit()
        .putString(DEBUG_SECRET_KEY, trimmed)
        .commit()
    metaPrefs.edit()
        .putBoolean(META_INTENT_VERIFIED, false)
        .putBoolean(META_PREFER_DEVICE_DEBUG, false)
        .putBoolean(META_PREFER_RECAPTCHA, false)
        .putString(META_CUSTOM_DEBUG_TOKEN, trimmed)
        .commit()

    if (BuildConfig.DEBUG) {
        FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance(),
        )
    }
    return Result.success(trimmed)
}

fun enableDeviceDebugTokenMode(context: Context): String {
    val appContext = context.applicationContext ?: context
    val firebaseApp = ensureFirebaseInitialized(appContext) ?: return ""
    val prefs = appContext.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
        Context.MODE_PRIVATE,
    )
    val metaPrefs = appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
    val ciToken = BuildConfig.CI_APPCHECK_DEBUG_TOKEN.trim()
    val token = existing.ifEmpty { ciToken.ifEmpty { UUID.randomUUID().toString() } }

    prefs.edit()
        .putString(DEBUG_SECRET_KEY, token)
        .commit()
    metaPrefs.edit()
        .putBoolean(META_INTENT_VERIFIED, false)
        .putString(META_CUSTOM_DEBUG_TOKEN, "")
        .putBoolean(META_PREFER_DEVICE_DEBUG, true)
        .putBoolean(META_PREFER_RECAPTCHA, false)
        .commit()

    if (BuildConfig.DEBUG) {
        FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance(),
        )
    }
    return token
}

fun switchToRecaptchaMode(context: Context): Boolean {
    val appContext = context.applicationContext ?: context
    val firebaseApp = ensureFirebaseInitialized(appContext) ?: return false
    val siteKey = resolveRecaptchaSiteKey(appContext)
    if (siteKey.isBlank()) return false

    val prefs = appContext.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
        Context.MODE_PRIVATE,
    )
    val metaPrefs = appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
    prefs.edit().remove(DEBUG_SECRET_KEY).commit()
    metaPrefs.edit()
        .putBoolean(META_INTENT_VERIFIED, false)
        .putString(META_CUSTOM_DEBUG_TOKEN, "")
        .putBoolean(META_PREFER_DEVICE_DEBUG, false)
        .putBoolean(META_PREFER_RECAPTCHA, true)
        .commit()

    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
    )
    return true
}

suspend fun verifyAppCheckToken(
    context: Context,
    forceRefresh: Boolean = false,
): AppCheckDiagnostics {
    val appContext = context.applicationContext ?: context
    val firebaseApp = ensureFirebaseInitialized(appContext)
    val (deviceSecret, customSecret) = readAppCheckSecrets(appContext)
    val mode = activeModeLabel(appContext)

    if (firebaseApp == null) {
        return AppCheckDiagnostics(
            mode = mode,
            tokenReady = false,
            detail = "FirebaseApp is not initialized (missing google-services.json).",
            deviceDebugToken = deviceSecret,
            customDebugToken = customSecret,
        )
    }

    return suspendCancellableCoroutine { cont ->
        try {
            FirebaseAppCheck.getInstance(firebaseApp)
                .getAppCheckToken(forceRefresh)
                .addOnSuccessListener { result ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val valid = result.token.isNotBlank()
                    cont.resume(
                        AppCheckDiagnostics(
                            mode = mode,
                            tokenReady = valid,
                            detail = if (valid) {
                                "Attestation token active ($mode)."
                            } else {
                                "Received blank App Check token."
                            },
                            deviceDebugToken = deviceSecret,
                            customDebugToken = customSecret,
                        )
                    )
                }
                .addOnFailureListener { err ->
                    if (!cont.isActive) return@addOnFailureListener
                    val errText = err.localizedMessage?.trim().orEmpty()
                        .ifBlank { err.javaClass.simpleName }
                    Log.w(TAG, "App Check token check failed ($mode): $errText", err)
                    cont.resume(
                        AppCheckDiagnostics(
                            mode = mode,
                            tokenReady = false,
                            detail = errText,
                            deviceDebugToken = deviceSecret,
                            customDebugToken = customSecret,
                        )
                    )
                }
        } catch (e: Exception) {
            if (cont.isActive) {
                cont.resume(
                    AppCheckDiagnostics(
                        mode = mode,
                        tokenReady = false,
                        detail = e.localizedMessage ?: "App Check invocation error.",
                        deviceDebugToken = deviceSecret,
                        customDebugToken = customSecret,
                    )
                )
            }
        }
    }
}
