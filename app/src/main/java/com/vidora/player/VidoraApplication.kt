package com.vidora.player

import android.app.Application

class VidoraApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // A failing ad SDK must not take the whole app down at start.
        try {
            AdsManager.initialize(
                applicationContext
            )
        } catch (_: Exception) {
        }
    }
}
