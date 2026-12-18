package com.example

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log

internal object DiscordRichPresence {
    private const val TAG = "NovaDiscord"
    private const val CALLBACK_INTERVAL_MS = 50L

    @Volatile
    private var started = false

    @Volatile
    private var lastDetails: String = "Using NOVA AI"

    @Volatile
    private var lastState: String = "NOVA AI • Android"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val callbackLoop = object : Runnable {
        override fun run() {
            if (!started) return
            runCatching { nativeRunCallbacks() }
                .onFailure { Log.w(TAG, "Discord callback pump failed", it) }
            if (started) mainHandler.postDelayed(this, CALLBACK_INTERVAL_MS)
        }
    }

    fun initialize(activity: Activity) {
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) return
        if (started) {
            onResume(activity)
            return
        }

        runCatching {
            val sdkInit = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            sdkInit.getMethod("setEngineActivity", Activity::class.java).invoke(null, activity)
            runCatching { System.loadLibrary("discord_partner_sdk") }
            System.loadLibrary("nova_discord")
            nativeInitialize()
            started = true
            mainHandler.removeCallbacks(callbackLoop)
            mainHandler.post(callbackLoop)
            update(lastDetails, lastState)
            Log.i(TAG, "Discord Rich Presence initialized")
        }.onFailure {
            started = false
            Log.w(TAG, "Discord Rich Presence could not initialize", it)
        }
    }

    fun onResume(activity: Activity) {
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE) return
        if (!started) {
            initialize(activity)
            return
        }
        runCatching {
            val sdkInit = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            sdkInit.getMethod("setEngineActivity", Activity::class.java).invoke(null, activity)
            nativeUpdate(lastDetails, lastState)
        }.onFailure {
            Log.w(TAG, "Discord Rich Presence resume sync failed", it)
        }
    }

    fun update(details: String, state: String = "NOVA AI • Android") {
        lastDetails = details
        lastState = state
        if (!started) return
        runCatching { nativeUpdate(details, state) }
            .onFailure { Log.w(TAG, "Discord Rich Presence update failed", it) }
    }

    fun shutdown() {
        if (!started) return
        started = false
        mainHandler.removeCallbacks(callbackLoop)
        runCatching { nativeShutdown() }
            .onFailure { Log.w(TAG, "Discord Rich Presence shutdown failed", it) }
    }

    private external fun nativeInitialize()
    private external fun nativeUpdate(details: String, state: String)
    private external fun nativeRunCallbacks()
    private external fun nativeShutdown()
}
