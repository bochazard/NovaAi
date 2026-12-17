package com.example.security

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            try {
                FirebaseApp.initializeApp(context)
            } catch (e: Exception) {
                Log.w(TAG, "google-services.json absent; using programmatic fallback FirebaseOptions", e)
                val options = com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:479900078060:android:90ba4b39a067386539fac9")
                    .setApiKey("AIzaSyCaXrQ6mmS-jtmMEi7brlOPn59QeaTxfJY")
                    .setProjectId("gen-lang-client-0694901727")
                    .setStorageBucket("gen-lang-client-0694901727.firebasestorage.app")
                    .setGcmSenderId("479900078060")
                    .build()
                FirebaseApp.initializeApp(context, options)
            }
        }

        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName,
        )
        val siteKey = if (resId != 0) context.getString(resId).trim() else ""

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE,
            )
            val metaPrefs = context.getSharedPreferences(
                "nova_app_check_meta",
                Context.MODE_PRIVATE,
            )
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val existingSecret = prefs.getString(DEBUG_SECRET_KEY, null)
            val hasIntentToken = metaPrefs.getBoolean("intent_token_verified", false)

            if (!debugToken.isNullOrEmpty()) {
                // CRITICAL: MUST use commit() instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean("intent_token_verified", true)
                    .commit()
                Log.d(TAG, "App Check debug secret configured from launch intent.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            } else if (hasIntentToken && !existingSecret.isNullOrEmpty()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed using intent-verified secret.")
            } else if (siteKey.isNotBlank()) {
                if (!existingSecret.isNullOrEmpty()) {
                    prefs.edit().remove(DEBUG_SECRET_KEY).commit()
                }
                // Physical device launches (e.g. APK from GitHub Releases) carry no emulator
                // Intent debug token; attest via provisioned reCAPTCHA Enterprise site key instead.
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (no intent debug token).")
            } else {
                Log.w(TAG, "No debug token or recaptcha_site_key found; installing DebugAppCheckProviderFactory.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
            }
        } else {
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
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
