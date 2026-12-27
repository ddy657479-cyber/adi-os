package com.example.core

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Receives high-priority data-only FCM messages for incoming calls and chat messages
 * even when the app is in the background or completely closed.
 */
class AdiFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token rotated")
        serviceScope.launch {
            AdiFcmTokenManager.saveTokenIfSignedIn(applicationContext, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"].orEmpty().trim().uppercase()

        when (type) {
            TYPE_CALL -> {
                val callId = data["callId"].orEmpty().trim()
                val roomId = data["roomId"].orEmpty().trim()
                val callerName = data["callerName"].orEmpty().trim()
                val isVideo = data["isVideo"].equals("true", ignoreCase = true)
                if (callId.isNotBlank() && roomId.isNotBlank()) {
                    ConnectNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        callId = callId,
                        roomId = roomId,
                        callerName = callerName,
                        isVideo = isVideo
                    )
                }
            }

            TYPE_CALL_CANCEL -> {
                val callId = data["callId"].orEmpty().trim()
                if (callId.isNotBlank()) {
                    ConnectNotificationHelper.cancelCallNotification(
                        context = applicationContext,
                        callId = callId
                    )
                }
            }

            TYPE_MESSAGE -> {
                val roomId = data["roomId"].orEmpty().trim()
                val title = data["title"].orEmpty().ifBlank { "رسالة جديدة" }
                val body = data["body"].orEmpty().ifBlank { "لديك رسالة جديدة" }
                if (roomId.isNotBlank()) {
                    ConnectNotificationHelper.showMessageNotification(
                        context = applicationContext,
                        roomId = roomId,
                        title = title,
                        body = body
                    )
                }
            }

            else -> {
                val notif = message.notification ?: return
                val roomId = data["roomId"].orEmpty().trim().ifBlank { "general" }
                ConnectNotificationHelper.showMessageNotification(
                    context = applicationContext,
                    roomId = roomId,
                    title = notif.title.orEmpty().ifBlank { "ADI CONNECT" },
                    body = notif.body.orEmpty().ifBlank { "لديك إشعار جديد" }
                )
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AdiFcmService"
        const val TYPE_MESSAGE = "MESSAGE"
        const val TYPE_CALL = "CALL"
        const val TYPE_CALL_CANCEL = "CALL_CANCEL"
    }
}
