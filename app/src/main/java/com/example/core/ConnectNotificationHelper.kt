package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object ConnectNotificationHelper {
    const val CHANNEL_ID = "adi_connect_messages"
    const val CALL_CHANNEL_ID = "calls"
    const val EXTRA_OPEN_CONNECT_ROOM_ID = "extra_open_connect_room_id"
    const val EXTRA_INVITE_CODE = "extra_invite_code"
    const val EXTRA_CALL_ID = "extra_call_id"
    const val EXTRA_ANSWER_CALL_ID = "extra_answer_call_id"
    const val EXTRA_CALL_CALLER_UID = "extra_call_caller_uid"
    const val EXTRA_CALL_CALLER_NAME = "extra_call_caller_name"
    const val EXTRA_CALL_CALLER_PHOTO = "extra_call_caller_photo"
    const val EXTRA_CALL_ROOM_TITLE = "extra_call_room_title"
    const val EXTRA_CALL_IS_VIDEO = "extra_call_is_video"
    const val EXTRA_CALL_IS_GROUP = "extra_call_is_group"
    private const val INVITE_ALLOWED_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val CALL_NOTIF_BASE_ID = 420_000
    private const val MISSED_CALL_NOTIF_BASE_ID = 430_000
    const val KEEP_ALIVE_CHANNEL_ID = "adi_keep_alive_service"
    const val KEEP_ALIVE_NOTIFICATION_ID = 9001

    @Volatile
    var activeOpenRoomId: String? = null

    @Volatile
    var isAppInForeground: Boolean = false

    private val seenEventKeys = object : LinkedHashMap<String, Long>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 180
    }

    /**
     * Returns true if this event key has not yet been notified (claims it atomically).
     * Shared to prevent duplicate alerts for the same notification event.
     */
    fun claimNotificationEvent(key: String): Boolean {
        if (key.isBlank()) return true
        val now = System.currentTimeMillis()
        synchronized(seenEventKeys) {
            val prev = seenEventKeys[key]
            if (prev != null && now - prev < 60_000L) return false
            seenEventKeys[key] = now
            return true
        }
    }

    fun generateInviteCode(prefix: String): String {
        val random = java.security.SecureRandom()
        val suffix = buildString {
            repeat(6) {
                append(INVITE_ALLOWED_CHARS[random.nextInt(INVITE_ALLOWED_CHARS.length)])
            }
        }
        return "$prefix-$suffix"
    }

    fun buildInviteLink(code: String): String = "adiconnect://invite/${code.trim().uppercase()}"

    fun extractInviteCode(rawInput: String?): String {
        val trimmed = rawInput.orEmpty().trim()
        if (trimmed.isEmpty()) return ""
        val afterSlash = when {
            trimmed.contains("invite/", ignoreCase = true) ->
                trimmed.substringAfterLast("invite/").substringBefore("?").substringBefore("/")
            else -> trimmed
        }
        return afterSlash.uppercase().replace(Regex("[^A-Z0-9\\-]"), "").take(24)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                // Create silent low-importance channel for background messaging & call listener service
                runCatching {
                    val keepAliveChannel = NotificationChannel(
                        KEEP_ALIVE_CHANNEL_ID,
                        "خدمة إشعارات الخلفية",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "تبقِي التطبيق متصلاً بالخلفية لاستقبال الرسائل والمكالمات بدون صوت أو اهتزاز"
                        setSound(null, null)
                        enableVibration(false)
                        enableLights(false)
                        setShowBadge(false)
                        lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
                    }
                    manager.createNotificationChannel(keepAliveChannel)
                }
                runCatching {
                    val notifSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    val notifAudioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val messagesChannel = NotificationChannel(
                        CHANNEL_ID,
                        "رسائل ADI CONNECT",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "إشعارات فورية للرسائل الخاصة والمجموعات داخل ADI CONNECT"
                        enableVibration(true)
                        if (notifSoundUri != null) setSound(notifSoundUri, notifAudioAttrs)
                    }
                    manager.createNotificationChannel(messagesChannel)
                }

                runCatching {
                    val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val callsChannel = NotificationChannel(
                        CALL_CHANNEL_ID,
                        "مكالمات ADI CONNECT",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "إشعارات عالية الأولوية للمكالمات الصوتية والمرئية الواردة"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0L, 800L, 500L, 800L, 500L)
                        if (ringtoneUri != null) setSound(ringtoneUri, audioAttrs)
                        lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                        runCatching { setBypassDnd(true) }
                    }
                    manager.createNotificationChannel(callsChannel)
                }
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
        return runtimeOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val direct = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(direct) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    fun buildKeepAliveNotification(context: Context): android.app.Notification {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            KEEP_ALIVE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, KEEP_ALIVE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ADI OS")
            .setContentText("متصل بالخلفية لاستقبال الرسائل والمكالمات")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(pi)
            .build()
    }

    fun showMessageNotification(
        context: Context,
        roomId: String,
        title: String,
        body: String
    ) {
        // Suppress duplicate notification only when the user is actively viewing this room in foreground
        if (isAppInForeground && roomId.isNotBlank() && activeOpenRoomId == roomId) return
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            roomId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.take(60))
            .setContentText(body.take(160))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(400)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(roomId.hashCode(), notification)
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        roomId: String,
        callerUid: String = "",
        callerName: String,
        callerPhotoUrl: String = "",
        roomTitle: String = "",
        isVideo: Boolean,
        isGroup: Boolean = false,
        launchFullScreenDirectly: Boolean = false
    ) {
        ensureChannel(context)
        // Always start looping ringtone & vibration immediately (even before shade draws)
        AdiCallRingtoneManager.start(context, callId)

        val fullScreenIntent = com.example.ui.screens.IncomingCallActivity.buildIntent(
            context = context,
            callId = callId,
            roomId = roomId,
            callerUid = callerUid,
            callerName = callerName,
            callerPhotoUrl = callerPhotoUrl,
            roomTitle = roomTitle,
            isVideo = isVideo,
            isGroup = isGroup
        )

        if (launchFullScreenDirectly) {
            runCatching { context.startActivity(fullScreenIntent) }
        }

        if (!hasNotificationPermission(context)) return

        val reqCodeBase = (callId.hashCode() and 0x7FFF)
        val fullScreenPi = PendingIntent.getActivity(
            context,
            CALL_NOTIF_BASE_ID + reqCodeBase,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
            putExtra(EXTRA_ANSWER_CALL_ID, callId)
            putExtra(EXTRA_CALL_IS_VIDEO, isVideo)
        }
        val answerPi = PendingIntent.getActivity(
            context,
            CALL_NOTIF_BASE_ID + reqCodeBase + 1,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = CallActionReceiver.ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, callId)
        }
        val declinePi = PendingIntent.getBroadcast(
            context,
            CALL_NOTIF_BASE_ID + reqCodeBase + 2,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val avatarBmp = rememberCallerBitmap(callerPhotoUrl)
        val displayTitle = if (isGroup && roomTitle.isNotBlank()) roomTitle else callerName.ifBlank { "مكالمة واردة" }
        val callTypeLabel = when {
            isGroup && isVideo -> "مكالمة فيديو جماعية واردة"
            isGroup -> "مكالمة صوتية جماعية واردة"
            isVideo -> "مكالمة فيديو واردة"
            else -> "مكالمة صوتية واردة"
        }

        val builder = NotificationCompat.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(displayTitle.take(60))
            .setContentText(callTypeLabel)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVibrate(longArrayOf(0L, 800L, 500L, 800L, 500L))
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(0, "رفض", declinePi)
            .addAction(0, if (isVideo) "رد فيديو" else "رد", answerPi)

        if (avatarBmp != null) {
            builder.setLargeIcon(avatarBmp)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm != null && !nm.canUseFullScreenIntent()) {
                android.util.Log.w("ConnectNotifHelper", "USE_FULL_SCREEN_INTENT not granted by user; call will show as heads-up banner.")
            }
        }

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(CALL_NOTIF_BASE_ID + (callId.hashCode() and 0xFFFF), builder.build())
        }.onFailure { err ->
            android.util.Log.e("ConnectNotifHelper", "Failed to post incoming call notification: ${err.message}", err)
        }
    }

    fun showMissedCallNotification(
        context: Context,
        roomId: String,
        callerName: String,
        isVideo: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
        }
        val reqId = MISSED_CALL_NOTIF_BASE_ID + ((roomId + callerName + System.currentTimeMillis()).hashCode() and 0xFFFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            reqId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val typeLabel = if (isVideo) "مكالمة فيديو فائتة" else "مكالمة صوتية فائتة"
        val notification = NotificationCompat.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("مكالمة فائتة")
            .setContentText("$typeLabel من ${callerName.ifBlank { "مستخدم ADI" }}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(reqId, notification)
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        AdiCallRingtoneManager.stop(callId)
        runCatching {
            NotificationManagerCompat.from(context).cancel(CALL_NOTIF_BASE_ID + (callId.hashCode() and 0xFFFF))
        }
    }

    private fun rememberCallerBitmap(photoUrl: String): android.graphics.Bitmap? {
        if (photoUrl.isBlank()) return null
        return runCatching {
            if (photoUrl.startsWith("data:image/")) {
                ConnectMediaHelper.decodeDataUriBitmap(photoUrl)
            } else null
        }.getOrNull()
    }
}
