package com.example

import android.app.Application
import com.example.core.AdiOneSignalManager
import com.example.core.ConnectNotificationHelper

class AdiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { ConnectNotificationHelper.ensureChannel(this) }
            .onFailure { android.util.Log.e("AdiApplication", "ensureChannel failed", it) }
        runCatching { AdiOneSignalManager.init(this) }
            .onFailure { android.util.Log.e("AdiApplication", "OneSignal init failed", it) }
    }
}
