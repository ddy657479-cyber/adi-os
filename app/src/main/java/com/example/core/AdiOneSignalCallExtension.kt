package com.example.core

import androidx.annotation.Keep
import com.onesignal.notifications.INotificationReceivedEvent
import com.onesignal.notifications.INotificationServiceExtension

/**
 * OneSignal v5 background extension executed even when the app process is killed.
 * Wakes up AdiMessagingKeepAliveService and presents the full-screen incoming call UI,
 * looping ringtone, and vibration immediately for incoming CALL pushes.
 */
@Keep
class AdiOneSignalCallExtension : INotificationServiceExtension {
    override fun onNotificationReceived(event: INotificationReceivedEvent) {
        val context = event.context.applicationContext
        val data = event.notification.additionalData ?: return
        val type = data.optString("type").trim().uppercase()

        when (type) {
            "CALL" -> {
                val callId = data.optString("callId").trim()
                val roomId = data.optString("roomId").trim()
                val callerUid = data.optString("callerUid").trim()
                val callerName = data.optString("callerName").trim()
                    .ifBlank { event.notification.title.orEmpty().trim() }
                    .ifBlank { "مكالمة واردة" }
                val roomTitle = data.optString("roomTitle").trim()
                val isVideo = data.optBoolean("isVideo", false)
                val isGroup = data.optBoolean("isGroup", false)

                if (callId.isBlank()) return

                // Prevent OneSignal's default plain notification from duplicating our full-screen call alert
                event.preventDefault()

                // Wake up optional foreground listener service only if the user opted in
                if (ConnectLocalStore(context).getKeepAliveServiceEnabled()) {
                    val dbId = AdiOneSignalManager.getLastDatabaseId(context)
                    AdiMessagingKeepAliveService.start(context, dbId)
                }

                if (ConnectNotificationHelper.claimNotificationEvent("call:$callId")) {
                    ConnectNotificationHelper.showIncomingCallNotification(
                        context = context,
                        callId = callId,
                        roomId = roomId,
                        callerUid = callerUid,
                        callerName = callerName,
                        callerPhotoUrl = "",
                        roomTitle = roomTitle,
                        isVideo = isVideo,
                        isGroup = isGroup,
                        launchFullScreenDirectly = true
                    )
                }
            }

            "CALL_CANCEL" -> {
                val callId = data.optString("callId").trim()
                val roomId = data.optString("roomId").trim()
                val callerName = data.optString("callerName").trim()
                val isVideo = data.optBoolean("isVideo", false)
                val isMissed = data.optBoolean("missed", false)

                event.preventDefault()
                AdiCallRingtoneManager.stop(callId.ifBlank { null })
                if (callId.isNotBlank()) {
                    ConnectNotificationHelper.cancelCallNotification(context, callId)
                }
                if (isMissed && ConnectNotificationHelper.claimNotificationEvent("missed:$callId")) {
                    ConnectNotificationHelper.showMissedCallNotification(
                        context = context,
                        roomId = roomId,
                        callerName = callerName.ifBlank { "مستخدم ADI" },
                        isVideo = isVideo
                    )
                }
            }

            "MISSED_CALL" -> {
                val callId = data.optString("callId").trim()
                val roomId = data.optString("roomId").trim()
                val callerName = data.optString("callerName").trim()
                val isVideo = data.optBoolean("isVideo", false)
                event.preventDefault()
                AdiCallRingtoneManager.stop(callId.ifBlank { null })
                if (callId.isNotBlank()) {
                    ConnectNotificationHelper.cancelCallNotification(context, callId)
                }
                if (callId.isBlank() || ConnectNotificationHelper.claimNotificationEvent("missed:$callId")) {
                    ConnectNotificationHelper.showMissedCallNotification(
                        context = context,
                        roomId = roomId,
                        callerName = callerName.ifBlank { "مستخدم ADI" },
                        isVideo = isVideo
                    )
                }
            }
        }
    }
}
