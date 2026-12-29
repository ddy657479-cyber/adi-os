package com.example

import android.app.Application
import com.example.core.AdiMessagingKeepAliveService
import com.example.core.AdiOneSignalManager
import com.example.core.ConnectLocalStore
import com.example.core.ConnectNotificationHelper

class AdiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ConnectNotificationHelper.ensureChannel(this)
        AdiOneSignalManager.init(this)

        // Ensure background listener starts immediately whenever enabled and signed in
        runCatching {
            val savedUid = AdiOneSignalManager.getLastUserId(this)
            val savedDb = AdiOneSignalManager.getLastDatabaseId(this)
            if (savedUid.isNotBlank() && savedDb.isNotBlank() &&
                ConnectLocalStore(this).getKeepAliveServiceEnabled()
            ) {
                AdiMessagingKeepAliveService.start(this, savedDb)
            }
        }
    }
}
