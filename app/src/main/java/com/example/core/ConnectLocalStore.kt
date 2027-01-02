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

    fun getRoomTheme(roomId: String): RoomThemeConfig = runCatching {
        val rawPath = prefs.getString("wp_path_$roomId", null)
        val validPath = rawPath?.takeIf { runCatching { File(it).exists() }.getOrDefault(false) }
        val dim = prefs.getFloat("wp_dim_$roomId", 0.52f).coerceIn(0.15f, 0.85f)
        RoomThemeConfig(wallpaperPath = validPath, dimAlpha = dim)
    }.getOrDefault(RoomThemeConfig())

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

    fun getMutedRoomIds(): Set<String> = runCatching {
        prefs.getStringSet(KEY_MUTED_ROOMS, emptySet())?.toSet().orEmpty()
    }.getOrDefault(emptySet())

    fun isRoomMuted(roomId: String): Boolean = roomId in getMutedRoomIds()

    fun setRoomMuted(roomId: String, muted: Boolean) {
        val next = getMutedRoomIds().toMutableSet()
        if (muted) next.add(roomId) else next.remove(roomId)
        prefs.edit().putStringSet(KEY_MUTED_ROOMS, next).apply()
    }

    fun getNotifyMessages(): Boolean = runCatching { prefs.getBoolean(KEY_NOTIFY_MESSAGES, true) }.getOrDefault(true)
    fun getNotifyFriendRequests(): Boolean = runCatching { prefs.getBoolean(KEY_NOTIFY_FRIENDS, true) }.getOrDefault(true)
    fun getNotifyGroups(): Boolean = runCatching { prefs.getBoolean(KEY_NOTIFY_GROUPS, true) }.getOrDefault(true)

    fun setNotificationPrefs(messages: Boolean, friendRequests: Boolean, groups: Boolean) {
        prefs.edit()
            .putBoolean(KEY_NOTIFY_MESSAGES, messages)
            .putBoolean(KEY_NOTIFY_FRIENDS, friendRequests)
            .putBoolean(KEY_NOTIFY_GROUPS, groups)
            .apply()
    }

    fun getOrCreateDeviceId(): String {
        val existing = runCatching { prefs.getString(KEY_DEVICE_ID, null) }.getOrNull()
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_" + java.util.UUID.randomUUID().toString().replace("-", "").take(24)
        runCatching { prefs.edit().putString(KEY_DEVICE_ID, generated).apply() }
        return generated
    }

    /**
     * Local contact aliases (nicknames) stored strictly on this device.
     * Never written to Firestore and never changes the user's real name for others.
     */
    fun getAllContactAliases(): Map<String, String> = runCatching {
        val raw = prefs.getString(KEY_CONTACT_ALIASES, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val json = org.json.JSONObject(raw)
        val out = linkedMapOf<String, String>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val uid = keys.next()
            val value = json.optString(uid).trim()
            if (uid.isNotBlank() && value.isNotBlank()) {
                out[uid] = value
            }
        }
        out
    }.getOrDefault(emptyMap())

    fun getContactAlias(uid: String): String? =
        if (uid.isBlank()) null else getAllContactAliases()[uid]

    fun setContactAlias(uid: String, alias: String) {
        if (uid.isBlank()) return
        val map = getAllContactAliases().toMutableMap()
        val trimmed = alias.trim().take(60)
        if (trimmed.isBlank()) map.remove(uid) else map[uid] = trimmed
        val json = org.json.JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        prefs.edit().putString(KEY_CONTACT_ALIASES, json.toString()).apply()
    }

    fun getVideoPositionMs(messageId: String): Int {
        if (messageId.isBlank()) return 0
        return getVideoPositionsMap()[messageId]?.coerceAtLeast(0) ?: 0
    }

    fun setVideoPositionMs(messageId: String, positionMs: Int) {
        if (messageId.isBlank()) return
        val map = getVideoPositionsMap().toMutableMap()
        if (positionMs <= 1500) {
            map.remove(messageId)
        } else {
            map[messageId] = positionMs
        }
        val trimmed = if (map.size > 120) {
            map.entries.toList().takeLast(120).associate { it.key to it.value }
        } else map
        val json = org.json.JSONObject()
        trimmed.forEach { (k, v) -> json.put(k, v) }
        prefs.edit().putString(KEY_VIDEO_POSITIONS, json.toString()).apply()
    }

    private fun getVideoPositionsMap(): Map<String, Int> = runCatching {
        val raw = prefs.getString(KEY_VIDEO_POSITIONS, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val json = org.json.JSONObject(raw)
        val out = linkedMapOf<String, Int>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val pos = json.optInt(id, 0)
            if (id.isNotBlank() && pos > 0) out[id] = pos
        }
        out
    }.getOrDefault(emptyMap())

    fun hasSavedThemeAccent(): Boolean =
        prefs.contains(KEY_THEME_MODE) || prefs.contains(KEY_THEME_ACCENT)

    fun getSavedThemeAccent(): com.example.data.ThemeAccent = runCatching {
        val raw = prefs.getString(KEY_THEME_MODE, null)
            ?: prefs.getString(KEY_THEME_ACCENT, null)
        com.example.data.ThemeAccent.fromRaw(raw)
    }.getOrDefault(com.example.data.ThemeAccent.EMERALD)

    fun setSavedThemeAccent(accent: com.example.data.ThemeAccent) {
        runCatching {
            prefs.edit()
                .putString(KEY_THEME_MODE, accent.name)
                .putString(KEY_THEME_ACCENT, accent.name)
                .commit()
        }
    }

    fun getLastUsedEmail(): String = runCatching { prefs.getString(KEY_LAST_EMAIL, "").orEmpty() }.getOrDefault("")

    fun setLastUsedEmail(email: String) {
        val clean = email.trim()
        if (clean.isNotBlank()) {
            runCatching { prefs.edit().putString(KEY_LAST_EMAIL, clean).apply() }
        }
    }

    fun getInAppNotificationsEnabled(): Boolean = runCatching {
        prefs.getBoolean(KEY_IN_APP_NOTIFICATIONS, true)
    }.getOrDefault(true)

    fun setInAppNotificationsEnabled(enabled: Boolean) {
        runCatching { prefs.edit().putBoolean(KEY_IN_APP_NOTIFICATIONS, enabled).apply() }
    }

    fun getKeepAliveServiceEnabled(): Boolean = runCatching {
        prefs.getBoolean(KEY_KEEP_ALIVE_SERVICE, true)
    }.getOrDefault(true)

    fun setKeepAliveServiceEnabled(enabled: Boolean) {
        runCatching { prefs.edit().putBoolean(KEY_KEEP_ALIVE_SERVICE, enabled).apply() }
    }

    fun getHideFriendsList(): Boolean = runCatching {
        prefs.getBoolean(KEY_HIDE_FRIENDS, false)
    }.getOrDefault(false)

    fun setHideFriendsList(hidden: Boolean) {
        runCatching { prefs.edit().putBoolean(KEY_HIDE_FRIENDS, hidden).apply() }
    }

    fun isAppLockEnabled(): Boolean = runCatching {
        prefs.getBoolean(KEY_APP_LOCK_ENABLED, false) &&
            !prefs.getString(KEY_APP_LOCK_HASH, null).isNullOrBlank()
    }.getOrDefault(false)

    fun setAppLockPin(pin: String) {
        val clean = pin.filter { it.isDigit() }
        require(clean.length in 4..8) { "رمز القفل يجب أن يكون من 4 إلى 8 أرقام." }
        val salt = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        val hash = hashPin(clean, salt)
        prefs.edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, true)
            .putString(KEY_APP_LOCK_SALT, salt)
            .putString(KEY_APP_LOCK_HASH, hash)
            .apply()
    }

    fun verifyAppLockPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_APP_LOCK_SALT, null).orEmpty()
        val storedHash = prefs.getString(KEY_APP_LOCK_HASH, null).orEmpty()
        if (salt.isBlank() || storedHash.isBlank()) return false
        return hashPin(pin.filter { it.isDigit() }, salt) == storedHash
    }

    fun disableAppLock() {
        prefs.edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, false)
            .remove(KEY_APP_LOCK_SALT)
            .remove(KEY_APP_LOCK_HASH)
            .apply()
    }

    private fun hashPin(pin: String, salt: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin:ADI_OS_LOCK".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isProfileReady(uid: String): Boolean {
        val clean = uid.trim()
        if (clean.isBlank()) return false
        return runCatching { prefs.getBoolean("$KEY_PROFILE_READY_PREFIX$clean", false) }.getOrDefault(false)
    }

    fun setProfileReady(uid: String, ready: Boolean) {
        val clean = uid.trim()
        if (clean.isBlank()) return
        runCatching { prefs.edit().putBoolean("$KEY_PROFILE_READY_PREFIX$clean", ready).apply() }
    }

    private companion object {
        const val PREFS_NAME = "adi_connect_local_prefs"
        const val KEY_MUTED_ROOMS = "muted_room_ids"
        const val KEY_NOTIFY_MESSAGES = "notify_messages"
        const val KEY_NOTIFY_FRIENDS = "notify_friends"
        const val KEY_NOTIFY_GROUPS = "notify_groups"
        const val KEY_DEVICE_ID = "device_session_id"
        const val KEY_CONTACT_ALIASES = "local_contact_aliases_json"
        const val KEY_VIDEO_POSITIONS = "video_playback_positions_json"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_THEME_ACCENT = "selected_theme_accent"
        const val KEY_LAST_EMAIL = "last_used_email"
        const val KEY_IN_APP_NOTIFICATIONS = "in_app_notifications"
        const val KEY_KEEP_ALIVE_SERVICE = "keep_alive_service_enabled"
        const val KEY_HIDE_FRIENDS = "hide_friends_list"
        const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        const val KEY_APP_LOCK_SALT = "app_lock_salt"
        const val KEY_APP_LOCK_HASH = "app_lock_hash"
        const val KEY_PROFILE_READY_PREFIX = "profile_ready_"
    }
}
