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
        if (!BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE || started) return

        runCatching {
            val sdkInit = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            sdkInit.getMethod("setEngineActivity", Activity::class.java).invoke(null, activity)
            System.loadLibrary("nova_discord")
            nativeInitialize()
            started = true
            mainHandler.removeCallbacks(callbackLoop)
            mainHandler.post(callbackLoop)
            update("Using NOVA AI", "NOVA AI • Android")
            Log.i(TAG, "Discord Rich Presence initialized")
        }.onFailure {
            started = false
            Log.w(TAG, "Discord Rich Presence could not initialize", it)
        }
    }

    fun update(details: String, state: String = "NOVA AI • Android") {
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
