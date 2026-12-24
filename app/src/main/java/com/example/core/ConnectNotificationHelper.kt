package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object ConnectNotificationHelper {
    const val CHANNEL_ID = "adi_connect_messages"
    const val EXTRA_OPEN_CONNECT_ROOM_ID = "extra_open_connect_room_id"
    const val EXTRA_INVITE_CODE = "extra_invite_code"
    private const val INVITE_ALLOWED_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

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
            val channel = NotificationChannel(
                CHANNEL_ID,
                "رسائل ADI CONNECT",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات فورية للرسائل الخاصة والمجموعات داخل ADI CONNECT"
                enableVibration(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun showMessageNotification(
        context: Context,
        roomId: String,
        title: String,
        body: String
    ) {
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
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(roomId.hashCode(), notification)
        }
    }
}
