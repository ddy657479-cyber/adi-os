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
    const val CALL_CHANNEL_ID = "adi_connect_calls"
    const val EXTRA_OPEN_CONNECT_ROOM_ID = "extra_open_connect_room_id"
    const val EXTRA_INVITE_CODE = "extra_invite_code"
    private const val INVITE_ALLOWED_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val CALL_NOTIF_BASE_ID = 420_000

    @Volatile
    var activeOpenRoomId: String? = null

    @Volatile
    var isAppInForeground: Boolean = false

    private val seenEventKeys = object : LinkedHashMap<String, Long>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 180
    }

    /**
     * Returns true if this event key has not yet been notified (claims it atomically).
     * Shared across AdiConnectViewModel and AdiMessagingKeepAliveService to prevent duplicate alerts.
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
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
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
                setSound(notifSoundUri, notifAudioAttrs)
            }
            manager.createNotificationChannel(messagesChannel)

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
                vibrationPattern = longArrayOf(0L, 600L, 400L, 600L, 400L)
                setSound(ringtoneUri, audioAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(callsChannel)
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
        callerName: String,
        isVideo: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            CALL_NOTIF_BASE_ID + callId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callTypeLabel = if (isVideo) "مكالمة فيديو واردة" else "مكالمة صوتية واردة"
        val notification = NotificationCompat.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(callerName.ifBlank { "مكالمة واردة" }.take(60))
            .setContentText(callTypeLabel)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0L, 600L, 400L, 600L, 400L))
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .addAction(0, "فتح المكالمة", pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(CALL_NOTIF_BASE_ID + (callId.hashCode() and 0xFFFF), notification)
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(CALL_NOTIF_BASE_ID + (callId.hashCode() and 0xFFFF))
        }
    }
}
