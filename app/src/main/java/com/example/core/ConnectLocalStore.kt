package com.example.core

import android.content.Context
import java.io.File

data class RoomThemeConfig(
    val wallpaperPath: String? = null,
    val dimAlpha: Float = 0.52f
)

class ConnectLocalStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getRoomTheme(roomId: String): RoomThemeConfig {
        val rawPath = prefs.getString("wp_path_$roomId", null)
        val validPath = rawPath?.takeIf { File(it).exists() }
        val dim = prefs.getFloat("wp_dim_$roomId", 0.52f).coerceIn(0.15f, 0.85f)
        return RoomThemeConfig(wallpaperPath = validPath, dimAlpha = dim)
    }

    fun setRoomTheme(roomId: String, wallpaperPath: String?, dimAlpha: Float) {
        val editor = prefs.edit()
        if (wallpaperPath.isNullOrBlank()) {
            val old = prefs.getString("wp_path_$roomId", null)
            if (!old.isNullOrBlank()) runCatching { File(old).delete() }
            editor.remove("wp_path_$roomId")
        } else {
            editor.putString("wp_path_$roomId", wallpaperPath)
        }
        editor.putFloat("wp_dim_$roomId", dimAlpha.coerceIn(0.15f, 0.85f))
        editor.apply()
    }

    fun clearRoomWallpaper(roomId: String) {
        val old = prefs.getString("wp_path_$roomId", null)
        if (!old.isNullOrBlank()) runCatching { File(old).delete() }
        prefs.edit()
            .remove("wp_path_$roomId")
            .remove("wp_dim_$roomId")
            .apply()
    }

    fun getMutedRoomIds(): Set<String> =
        prefs.getStringSet(KEY_MUTED_ROOMS, emptySet())?.toSet().orEmpty()

    fun isRoomMuted(roomId: String): Boolean = roomId in getMutedRoomIds()

    fun setRoomMuted(roomId: String, muted: Boolean) {
        val next = getMutedRoomIds().toMutableSet()
        if (muted) next.add(roomId) else next.remove(roomId)
        prefs.edit().putStringSet(KEY_MUTED_ROOMS, next).apply()
    }

    fun getNotifyMessages(): Boolean = prefs.getBoolean(KEY_NOTIFY_MESSAGES, true)
    fun getNotifyFriendRequests(): Boolean = prefs.getBoolean(KEY_NOTIFY_FRIENDS, true)
    fun getNotifyGroups(): Boolean = prefs.getBoolean(KEY_NOTIFY_GROUPS, true)

    fun setNotificationPrefs(messages: Boolean, friendRequests: Boolean, groups: Boolean) {
        prefs.edit()
            .putBoolean(KEY_NOTIFY_MESSAGES, messages)
            .putBoolean(KEY_NOTIFY_FRIENDS, friendRequests)
            .putBoolean(KEY_NOTIFY_GROUPS, groups)
            .apply()
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_" + java.util.UUID.randomUUID().toString().replace("-", "").take(24)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    private companion object {
        const val PREFS_NAME = "adi_connect_local_prefs"
        const val KEY_MUTED_ROOMS = "muted_room_ids"
        const val KEY_NOTIFY_MESSAGES = "notify_messages"
        const val KEY_NOTIFY_FRIENDS = "notify_friends"
        const val KEY_NOTIFY_GROUPS = "notify_groups"
        const val KEY_DEVICE_ID = "device_session_id"
    }
}
