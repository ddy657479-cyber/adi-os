package com.example

import android.app.Application
import com.example.core.AdiOneSignalManager
import com.example.core.ConnectNotificationHelper

class AdiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ConnectNotificationHelper.ensureChannel(this)
        AdiOneSignalManager.init(this)
    }
}
