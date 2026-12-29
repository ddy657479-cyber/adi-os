package com.example.core

import android.content.Context
import android.content.SharedPreferences
import com.example.data.AdiNotification
import com.example.data.ConnectFriend
import com.example.data.ConnectMemberInfo
import com.example.data.ConnectMessage
import com.example.data.ConnectMessageType
import com.example.data.ConnectProfile
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.example.data.CreativeEntry
import com.example.data.CreativeMode
import com.example.data.NotificationCategory
import com.example.data.PersonalTask
import com.example.data.TaskPriority
import com.example.data.ThemeAccent
import com.example.data.UserProfile
import com.example.data.VaultCategory
import com.example.data.VaultItem
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/**
 * Purely local, SharedPreferences-backed mock data store for Guest Preview Mode.
 * Zero Firebase Auth calls and zero Firestore reads/writes happen while active.
 */
class GuestPreviewStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isGuestMode(): Boolean = prefs.getBoolean(KEY_GUEST_ACTIVE, false)

    fun setGuestMode(active: Boolean) {
        prefs.edit().putBoolean(KEY_GUEST_ACTIVE, active).apply()
        if (active) {
            seedIfNeeded()
        }
    }

    fun getGuestAccent(): ThemeAccent =
        ThemeAccent.fromRaw(prefs.getString(KEY_GUEST_ACCENT, ThemeAccent.EMERALD.name))

    fun setGuestAccent(accent: ThemeAccent) {
        prefs.edit().putString(KEY_GUEST_ACCENT, accent.name).apply()
    }

    fun getProfile(): UserProfile {
        val accent = getGuestAccent()
        return UserProfile(
            id = GUEST_UID,
            userId = GUEST_UID,
            displayName = prefs.getString(KEY_GUEST_NAME, "زائر ADI").orEmpty().ifBlank { "زائر ADI" },
            codename = "ADI-GUEST",
            bio = "وضع المعاينة المحلية — استكشف واجهات التطبيق بحرية بدون تسجيل دخول.",
            themeAccent = accent.name,
            soundEnabled = prefs.getBoolean(KEY_GUEST_SOUND, true),
            motionReduced = prefs.getBoolean(KEY_GUEST_MOTION, false)
        )
    }

    fun getConnectProfile(): ConnectProfile = ConnectProfile(
        id = GUEST_UID,
        userId = GUEST_UID,
        displayName = prefs.getString(KEY_GUEST_NAME, "زائر ADI").orEmpty().ifBlank { "زائر ADI" },
        codename = "ADI-GUEST",
        username = "guest_preview",
        bio = "حساب معاينة محلي",
        statusText = "في وضع المعاينة",
        online = false
    )

    fun loadTasks(): List<PersonalTask> {
        seedIfNeeded()
        val raw = prefs.getString(KEY_TASKS_JSON, "[]").orEmpty()
        val arr = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        val result = mutableListOf<PersonalTask>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            result += PersonalTask(
                id = o.optString("id"),
                userId = GUEST_UID,
                title = o.optString("title"),
                notes = o.optString("notes"),
                priority = o.optString("priority", TaskPriority.MEDIUM.name),
                done = o.optBoolean("done", false),
                createdAt = Timestamp(Date(o.optLong("ts", System.currentTimeMillis())))
            )
        }
        return result.sortedWith(compareBy<PersonalTask> { it.done }.thenByDescending { it.createdAt?.seconds ?: 0L })
    }

    fun addTask(title: String, notes: String, priority: TaskPriority): List<PersonalTask> {
        val current = loadTasks().toMutableList()
        current.add(
            0,
            PersonalTask(
                id = "guest_task_${System.currentTimeMillis()}",
                userId = GUEST_UID,
                title = title.trim().take(120),
                notes = notes.trim().take(400),
                priority = priority.name,
                done = false,
                createdAt = Timestamp.now()
            )
        )
        saveTasks(current)
        return current
    }

    fun toggleTask(taskId: String, done: Boolean): List<PersonalTask> {
        val updated = loadTasks().map { if (it.id == taskId) it.copy(done = done) else it }
        saveTasks(updated)
        return updated
    }

    fun deleteTask(taskId: String): List<PersonalTask> {
        val updated = loadTasks().filterNot { it.id == taskId }
        saveTasks(updated)
        return updated
    }

    fun loadVaultItems(): List<VaultItem> {
        seedIfNeeded()
        val raw = prefs.getString(KEY_VAULT_JSON, "[]").orEmpty()
        val arr = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        val result = mutableListOf<VaultItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            result += VaultItem(
                id = o.optString("id"),
                userId = GUEST_UID,
                title = o.optString("title"),
                category = o.optString("category", VaultCategory.NOTE.name),
                content = o.optString("content"),
                tag = o.optString("tag"),
                pinned = o.optBoolean("pinned", false),
                createdAt = Timestamp(Date(o.optLong("ts", System.currentTimeMillis())))
            )
        }
        return result.sortedWith(compareByDescending<VaultItem> { it.pinned }.thenByDescending { it.createdAt?.seconds ?: 0L })
    }

    fun saveVaultItem(
        existingId: String?,
        title: String,
        category: VaultCategory,
        content: String,
        tag: String,
        pinned: Boolean
    ): List<VaultItem> {
        val current = loadVaultItems().toMutableList()
        if (existingId.isNullOrBlank()) {
            current.add(
                0,
                VaultItem(
                    id = "guest_vault_${System.currentTimeMillis()}",
                    userId = GUEST_UID,
                    title = title.trim().take(120),
                    category = category.name,
                    content = content.trim().take(4000),
                    tag = tag.trim().take(40),
                    pinned = pinned,
                    createdAt = Timestamp.now()
                )
            )
        } else {
            val idx = current.indexOfFirst { it.id == existingId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(
                    title = title.trim().take(120),
                    category = category.name,
                    content = content.trim().take(4000),
                    tag = tag.trim().take(40),
                    pinned = pinned
                )
            }
        }
        saveVaultItems(current)
        return current
    }

    fun deleteVaultItem(itemId: String): List<VaultItem> {
        val updated = loadVaultItems().filterNot { it.id == itemId }
        saveVaultItems(updated)
        return updated
    }

    fun getSampleCreativeEntries(): List<CreativeEntry> = listOf(
        CreativeEntry(
            id = "guest_cr_1",
            userId = GUEST_UID,
            prompt = "فكرة مشروع تطبيق إنتاجية ليلي",
            output = "مثال معاينة: تصميم مساحة عمل هادئة تعتمد على مؤقتات التركيز العميق وتنظيم الأفكار داخل خزنة رقمية بسيطة.",
            mode = CreativeMode.IDEA.name,
            createdAt = Timestamp.now()
        )
    )

    fun getSampleNotifications(): List<AdiNotification> = listOf(
        AdiNotification(
            id = "guest_notif_1",
            userId = GUEST_UID,
            title = "أهلاً بك في وضع المعاينة",
            message = "هذه بيانات محلية للعرض فقط. سجّل الدخول عبر Google لتفعيل المراسلة والمكالمات والمزامنة السحابية.",
            category = NotificationCategory.SYSTEM.name,
            read = false,
            createdAt = Timestamp.now()
        )
    )

    fun getSampleFriends(): List<ConnectFriend> = listOf(
        ConnectFriend(
            id = "guest_friend_1",
            friendUid = "preview_user_1",
            displayName = "فريق ADI OS (معاينة)",
            username = "adi_team",
            photoUrl = ""
        )
    )

    fun getSampleRooms(): List<ConnectRoom> {
        val now = Timestamp.now()
        return listOf(
            ConnectRoom(
                id = "guest_room_1",
                roomType = ConnectRoomType.DIRECT.name,
                title = "فريق ADI OS (معاينة)",
                ownerId = "preview_user_1",
                memberUids = listOf(GUEST_UID, "preview_user_1"),
                adminUids = listOf("preview_user_1"),
                memberProfiles = mapOf(
                    GUEST_UID to mapOf("displayName" to "زائر ADI", "photoUrl" to "", "codename" to "ADI-GUEST"),
                    "preview_user_1" to mapOf("displayName" to "فريق ADI OS", "photoUrl" to "", "codename" to "ADI-DEMO")
                ),
                lastMessageText = "سجّل الدخول لتفعيل المراسلة والمكالمات الحقيقية.",
                lastMessageSenderId = "preview_user_1",
                lastMessageSenderName = "فريق ADI OS",
                lastMessageAt = now,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun getSampleMessages(roomId: String): List<ConnectMessage> {
        val nowMs = System.currentTimeMillis()
        return listOf(
            ConnectMessage(
                id = "guest_msg_1",
                roomId = roomId,
                senderId = "preview_user_1",
                senderName = "فريق ADI OS",
                text = "مرحباً بك! أنت الآن في وضع المعاينة المحلية. يمكنك تصفح الواجهات وتجربة المظهر.",
                messageType = ConnectMessageType.TEXT.name,
                memberUids = listOf(GUEST_UID, "preview_user_1"),
                createdAt = Timestamp(Date(nowMs - 120_000L)),
                updatedAt = Timestamp(Date(nowMs - 120_000L))
            ),
            ConnectMessage(
                id = "guest_msg_2",
                roomId = roomId,
                senderId = GUEST_UID,
                senderName = "زائر ADI",
                text = "جميل جداً، التصميم سلس ومريح للعين!",
                messageType = ConnectMessageType.TEXT.name,
                memberUids = listOf(GUEST_UID, "preview_user_1"),
                createdAt = Timestamp(Date(nowMs - 60_000L)),
                updatedAt = Timestamp(Date(nowMs - 60_000L))
            ),
            ConnectMessage(
                id = "guest_msg_3",
                roomId = roomId,
                senderId = "preview_user_1",
                senderName = "فريق ADI OS",
                text = "ملاحظة: إرسال الرسائل الحقيقية والمكالمات معطّلان حتى تسجيل الدخول عبر Google.",
                messageType = ConnectMessageType.TEXT.name,
                memberUids = listOf(GUEST_UID, "preview_user_1"),
                createdAt = Timestamp(Date(nowMs - 10_000L)),
                updatedAt = Timestamp(Date(nowMs - 10_000L))
            )
        )
    }

    private fun seedIfNeeded() {
        if (prefs.getBoolean(KEY_SEEDED, false)) return
        val now = System.currentTimeMillis()
        saveTasks(
            listOf(
                PersonalTask(
                    id = "seed_t1",
                    userId = GUEST_UID,
                    title = "استكشاف واجهات ADI OS",
                    notes = "جرّب الثيمات والأقسام المختلفة داخل وضع المعاينة.",
                    priority = TaskPriority.HIGH.name,
                    done = false,
                    createdAt = Timestamp(Date(now))
                ),
                PersonalTask(
                    id = "seed_t2",
                    userId = GUEST_UID,
                    title = "تسجيل الدخول عبر Google",
                    notes = "لتفعيل المراسلة الفورية والمكالمات والمزامنة السحابية.",
                    priority = TaskPriority.MEDIUM.name,
                    done = false,
                    createdAt = Timestamp(Date(now - 60_000L))
                )
            )
        )
        saveVaultItems(
            listOf(
                VaultItem(
                    id = "seed_v1",
                    userId = GUEST_UID,
                    title = "ملاحظة معاينة سريعة",
                    category = VaultCategory.NOTE.name,
                    content = "هذه الخزنة محلية داخل جهازك أثناء وضع الزائر فقط.",
                    tag = "معاينة",
                    pinned = true,
                    createdAt = Timestamp(Date(now))
                )
            )
        )
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    private fun saveTasks(tasks: List<PersonalTask>) {
        val arr = JSONArray()
        tasks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("notes", t.notes)
                    put("priority", t.priority)
                    put("done", t.done)
                    put("ts", t.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString(KEY_TASKS_JSON, arr.toString()).apply()
    }

    private fun saveVaultItems(items: List<VaultItem>) {
        val arr = JSONArray()
        items.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("title", v.title)
                    put("category", v.category)
                    put("content", v.content)
                    put("tag", v.tag)
                    put("pinned", v.pinned)
                    put("ts", v.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString(KEY_VAULT_JSON, arr.toString()).apply()
    }

    companion object {
        const val GUEST_UID = "guest_preview_local"
        private const val PREFS_NAME = "adi_guest_preview_prefs"
        private const val KEY_GUEST_ACTIVE = "guest_active"
        private const val KEY_GUEST_NAME = "guest_name"
        private const val KEY_GUEST_ACCENT = "guest_accent"
        private const val KEY_GUEST_SOUND = "guest_sound"
        private const val KEY_GUEST_MOTION = "guest_motion"
        private const val KEY_SEEDED = "guest_seeded"
        private const val KEY_TASKS_JSON = "guest_tasks_json"
        private const val KEY_VAULT_JSON = "guest_vault_json"
    }
}
