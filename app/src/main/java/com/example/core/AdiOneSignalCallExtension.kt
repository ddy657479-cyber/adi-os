package com.example.core

import android.util.Log
import androidx.annotation.Keep
import com.onesignal.notifications.INotificationReceivedEvent
import com.onesignal.notifications.INotificationServiceExtension

/**
 * OneSignal v5 background extension executed even when the app process is killed.
 * Ensures the "calls" NotificationChannel exists, wakes up the optional KeepAliveService,
 * and presents the full-screen incoming call UI, looping ringtone, and vibration immediately.
 */
@Keep
class AdiOneSignalCallExtension : INotificationServiceExtension {
    override fun onNotificationReceived(event: INotificationReceivedEvent) {
        val context = event.context.applicationContext
        val data = event.notification.additionalData ?: return
        val type = data.optString("type").trim().uppercase()
        ConnectNotificationHelper.ensureChannel(context)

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

                Log.d(TAG, "Received CALL push: callId=$callId, roomId=$roomId, caller=$callerName, isVideo=$isVideo")
                if (callId.isBlank()) {
                    Log.w(TAG, "CALL push missing callId; allowing default notification display.")
                    return
                }

                // Prevent OneSignal's plain notification only when our native full-screen call alert can post
                if (ConnectNotificationHelper.hasNotificationPermission(context)) {
                    event.preventDefault()
                }

                // Wake up foreground listener service when enabled (default ON)
                if (ConnectLocalStore(context).getKeepAliveServiceEnabled()) {
                    val dbId = AdiOneSignalManager.getLastDatabaseId(context)
                    if (dbId.isNotBlank()) {
                        AdiMessagingKeepAliveService.start(context, dbId)
                    }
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

                Log.d(TAG, "Received CALL_CANCEL push: callId=$callId, missed=$isMissed")
                if (ConnectNotificationHelper.hasNotificationPermission(context) || !isMissed) {
                    event.preventDefault()
                }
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
                Log.d(TAG, "Received MISSED_CALL push: callId=$callId, roomId=$roomId")
                if (ConnectNotificationHelper.hasNotificationPermission(context)) {
                    event.preventDefault()
                }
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

    companion object {
        private const val TAG = "AdiOneSignalCallExt"
    }
}
