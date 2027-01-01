package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

data class PagedUsersResult(
    val users: List<AdminUserSummary>,
    val lastCursor: DocumentSnapshot?,
    val hasMore: Boolean
)

/**
 * Privileged admin moderation operations:
 * - Paginated users management (ban/unban, verify/unverify, VIP, mute, delete, role assign, JSON export)
 * - Reports queue resolution
 * - Read-only chats & digital vault viewers (with mandatory audit log entry on every view)
 * - Message / group / status / vault item deletion & message pinning
 */
class AdminModerationRepository(
    private val db: FirebaseFirestore,
    private val adminRepo: AdminRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    suspend fun fetchUsersPage(
        pageSize: Long = 25L,
        afterDoc: DocumentSnapshot? = null
    ): Result<PagedUsersResult> = try {
        var query: Query = db.collection("users")
            .orderBy("displayName")
            .limit(pageSize + 1)
        if (afterDoc != null) {
            query = query.startAfter(afterDoc)
        }
        val snap = query.get().await()
        val hasMore = snap.documents.size > pageSize
        val pageDocs = if (hasMore) snap.documents.dropLast(1) else snap.documents
        val today = adminRepo.todayKey()

        val summaries = pageDocs.map { doc ->
            val uid = doc.id
            val cpSnap = runCatching { db.collection("connect_profiles").document(uid).get().await() }.getOrNull()
            val usageSnap = runCatching {
                db.collection("users").document(uid).collection("usage").document(today).get().await()
            }.getOrNull()
            val adminSnap = runCatching { db.collection("admins").document(uid).get().await() }.getOrNull()

            AdminUserSummary(
                uid = uid,
                displayName = doc.getString("displayName").orEmpty(),
                username = cpSnap?.getString("username").orEmpty(),
                codename = doc.getString("codename").orEmpty(),
                bio = doc.getString("bio").orEmpty(),
                photoUrl = doc.getString("photoUrl").orEmpty().ifBlank { cpSnap?.getString("photoUrl").orEmpty() },
                isVerified = doc.getBoolean("isVerified") ?: cpSnap?.getBoolean("isVerified") ?: false,
                isVip = doc.getBoolean("isVip") ?: cpSnap?.getBoolean("isVip") ?: false,
                isBanned = doc.getBoolean("isBanned") ?: cpSnap?.getBoolean("isBanned") ?: false,
                isMuted = doc.getBoolean("isMuted") ?: cpSnap?.getBoolean("isMuted") ?: false,
                role = UserRole.fromRaw(adminSnap?.getString("role") ?: doc.getString("role")),
                todayMessages = (usageSnap?.getLong("messages") ?: 0L).toInt(),
                todayImages = (usageSnap?.getLong("images") ?: 0L).toInt(),
                todayAudio = (usageSnap?.getLong("audio") ?: 0L).toInt(),
                todayVideo = (usageSnap?.getLong("video") ?: 0L).toInt(),
                todayGroupMessages = (usageSnap?.getLong("groupMessages") ?: 0L).toInt(),
                createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
            )
        }
        Result.success(PagedUsersResult(summaries, pageDocs.lastOrNull(), hasMore))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun setUserFlag(targetUid: String, field: String, value: Boolean, actionLabel: String): Result<Unit> = try {
        val updates = mapOf(
            field to value,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(targetUid).set(updates, SetOptions.merge()).await()
        Log.d(TAG, "setUserFlag users/$targetUid.$field=$value SUCCESS")
        val cpRef = db.collection("connect_profiles").document(targetUid)
        val cpSnap = runCatching { cpRef.get().await() }.getOrNull()
        if (cpSnap?.exists() == true) {
            cpRef.set(updates, SetOptions.merge()).await()
            Log.d(TAG, "setUserFlag connect_profiles/$targetUid.$field=$value SUCCESS")
        } else {
            runCatching {
                cpRef.set(updates, SetOptions.merge()).await()
                Log.d(TAG, "setUserFlag connect_profiles/$targetUid.$field=$value SUCCESS (fallback)")
            }.onFailure { err ->
                Log.w(TAG, "setUserFlag connect_profiles/$targetUid.$field=$value skipped/missing: ${err.message}")
            }
        }
        adminRepo.writeAuditLog(actionLabel, targetUid, "$field = $value")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "setUserFlag $targetUid.$field=$value FAILED: ${e.message}", e)
        Result.failure(e)
    }

    suspend fun setUserRole(targetUid: String, role: UserRole): Result<Unit> = try {
        if (role == UserRole.USER) {
            runCatching {
                db.collection("admins").document(targetUid).delete().await()
            }.onFailure { err ->
                Log.w(TAG, "setUserRole delete admins/$targetUid failed: ${err.message}", err)
            }
        } else {
            db.collection("admins").document(targetUid).set(
                mapOf(
                    "role" to role.rawValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }
        db.collection("users").document(targetUid).set(
            mapOf("role" to role.rawValue, "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
        Log.d(TAG, "setUserRole $targetUid -> ${role.rawValue} SUCCESS")
        adminRepo.writeAuditLog("assign_role", targetUid, "تعيين الدور إلى ${role.labelAr}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "setUserRole $targetUid -> ${role.rawValue} FAILED: ${e.message}", e)
        Result.failure(e)
    }

    suspend fun fetchUserRestrictions(targetUid: String): UserRestrictions = try {
        val snap = db.collection("users").document(targetUid)
            .collection("restrictions").document("features").get().await()
        if (snap.exists()) snap.toObject(UserRestrictions::class.java) ?: UserRestrictions() else UserRestrictions()
    } catch (e: Exception) {
        Log.w(TAG, "fetchUserRestrictions $targetUid failed: ${e.message}")
        UserRestrictions()
    }

    suspend fun setUserRestrictions(targetUid: String, restrictions: UserRestrictions): Result<Unit> = try {
        val payload = restrictions.toMap().toMutableMap().apply {
            put("updatedAt", FieldValue.serverTimestamp())
        }
        db.collection("users").document(targetUid)
            .collection("restrictions").document("features")
            .set(payload, SetOptions.merge()).await()
        Log.d(TAG, "setUserRestrictions $targetUid SUCCESS")
        adminRepo.writeAuditLog("update_user_restrictions", targetUid, "تحديث تقييدات المستخدم")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "setUserRestrictions $targetUid FAILED: ${e.message}", e)
        Result.failure(e)
    }

    suspend fun deleteUserAccount(targetUid: String): Result<Unit> = try {
        val cpSnap = runCatching { db.collection("connect_profiles").document(targetUid).get().await() }.getOrNull()
        val username = cpSnap?.getString("username")?.trim()?.lowercase().orEmpty()
        db.collection("users").document(targetUid).delete().await()
        runCatching { db.collection("connect_profiles").document(targetUid).delete().await() }
            .onFailure { Log.w(TAG, "delete connect_profiles/$targetUid failed: ${it.message}") }
        if (username.length in 3..24) {
            runCatching { db.collection("connect_usernames").document(username).delete().await() }
                .onFailure { Log.w(TAG, "delete connect_usernames/$username failed: ${it.message}") }
        }
        runCatching { db.collection("admins").document(targetUid).delete().await() }
            .onFailure { Log.w(TAG, "delete admins/$targetUid failed: ${it.message}") }
        runCatching {
            db.collection("system_stats").document("config").update(
                "totalUsers", FieldValue.increment(-1L),
                "updatedAt", FieldValue.serverTimestamp()
            ).await()
        }
        Log.d(TAG, "deleteUserAccount $targetUid SUCCESS")
        adminRepo.writeAuditLog("delete_user", targetUid, "حذف بيانات المستخدم")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "deleteUserAccount $targetUid FAILED: ${e.message}", e)
        Result.failure(e)
    }

    private fun toJsonSafe(value: Any?): Any? = when (value) {
        null -> JSONObject.NULL
        is com.google.firebase.Timestamp -> java.text.SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            java.util.Locale.US
        ).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(value.toDate())
        is com.google.firebase.firestore.GeoPoint -> JSONObject().put("lat", value.latitude).put("lng", value.longitude)
        is Map<*, *> -> JSONObject().apply {
            value.forEach { (k, v) ->
                if (k != null) put(k.toString(), toJsonSafe(v))
            }
        }
        is Iterable<*> -> JSONArray().apply {
            value.forEach { put(toJsonSafe(it)) }
        }
        is Boolean, is Number, is String -> value
        else -> value.toString()
    }

    suspend fun exportUserJson(targetUid: String): Result<String> = try {
        val userDoc = db.collection("users").document(targetUid).get().await()
        val cpDoc = runCatching { db.collection("connect_profiles").document(targetUid).get().await() }.getOrNull()
        val vaultDocs = runCatching { db.collection("users").document(targetUid).collection("vault_items").get().await().documents }.getOrDefault(emptyList())
        val taskDocs = runCatching { db.collection("users").document(targetUid).collection("personal_tasks").get().await().documents }.getOrDefault(emptyList())
        val root = JSONObject().apply {
            put("uid", targetUid)
            put("profile", toJsonSafe(userDoc.data ?: emptyMap<String, Any>()))
            if (cpDoc?.exists() == true) put("connectProfile", toJsonSafe(cpDoc.data ?: emptyMap<String, Any>()))
            put("vaultItems", JSONArray().apply { vaultDocs.forEach { put(toJsonSafe(it.data ?: emptyMap<String, Any>())) } })
            put("tasks", JSONArray().apply { taskDocs.forEach { put(toJsonSafe(it.data ?: emptyMap<String, Any>())) } })
        }
        adminRepo.writeAuditLog("export_user_json", targetUid, "تصدير بيانات المستخدم JSON")
        Result.success(root.toString(2))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchReports(): Result<List<AdminReport>> = try {
        val snap = db.collection("reports")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .get().await()
        Result.success(snap.toObjects(AdminReport::class.java))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun resolveReport(reportId: String, status: String = "resolved"): Result<Unit> = try {
        db.collection("reports").document(reportId).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Log.d(TAG, "resolveReport $reportId -> $status SUCCESS")
        adminRepo.writeAuditLog("resolve_report", reportId, "تحديث حالة البلاغ إلى $status")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "resolveReport $reportId FAILED: ${e.message}", e)
        Result.failure(e)
    }

    suspend fun fetchAuditLogs(): Result<List<AuditLogEntry>> = try {
        val snap = db.collection("audit_logs")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .get().await()
        Result.success(snap.toObjects(AuditLogEntry::class.java))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Admin Chats Viewer (Read-Only + Audit Logged) ---
    suspend fun fetchAllRooms(): Result<List<Pair<ConnectRoom, Int>>> = try {
        val snap = db.collection("connect_rooms").limit(100).get().await()
        val rooms = snap.toObjects(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val result = rooms.map { room ->
            val msgCount = runCatching {
                db.collection("connect_rooms").document(room.id).collection("messages").limit(500).get().await().size()
            }.getOrDefault(0)
            room to msgCount
        }.sortedByDescending { it.first.lastMessageAt?.toDate()?.time ?: 0L }
        adminRepo.writeAuditLog("view_chats_list", "", "استعراض قائمة جميع المحادثات (${result.size})")
        Result.success(result)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchRoomMessagesReadOnly(roomId: String): Result<List<ConnectMessage>> = try {
        adminRepo.writeAuditLog("view_chat_messages", roomId, "قراءة رسائل المحادثة $roomId")
        val snap = db.collection("connect_rooms").document(roomId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(250)
            .get().await()
        Result.success(snap.toObjects(ConnectMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteMessageAsAdmin(roomId: String, messageId: String): Result<Unit> = try {
        db.collection("connect_rooms").document(roomId)
            .collection("messages").document(messageId).delete().await()
        adminRepo.writeAuditLog("delete_message", roomId, "حذف رسالة $messageId")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun pinMessageAsAdmin(roomId: String, messageId: String, textPreview: String): Result<Unit> = try {
        val actor = auth.currentUser?.displayName.orEmpty().ifBlank { "الأدمن" }
        db.collection("connect_rooms").document(roomId).update(
            mapOf(
                "pinnedMessageId" to messageId,
                "pinnedMessageText" to textPreview.take(200),
                "pinnedByName" to actor,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        adminRepo.writeAuditLog("pin_message", roomId, "تثبيت رسالة $messageId")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteRoomAsAdmin(roomId: String): Result<Unit> = try {
        db.collection("connect_rooms").document(roomId).delete().await()
        adminRepo.writeAuditLog("delete_room", roomId, "حذف مجموعة/محادثة")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchRecentStatuses(): Result<List<ConnectStatus>> = try {
        val snap = db.collection("connect_statuses").limit(60).get().await()
        Result.success(snap.toObjects(ConnectStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteStatusAsAdmin(statusId: String): Result<Unit> = try {
        db.collection("connect_statuses").document(statusId).delete().await()
        adminRepo.writeAuditLog("delete_status", statusId, "حذف حالة")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Admin Digital Vault Viewer (Read-Only + Delete Violating Item + Audit Logged) ---
    suspend fun fetchUserVaultItemsAsAdmin(targetUid: String): Result<List<VaultItem>> = try {
        adminRepo.writeAuditLog("view_user_vault", targetUid, "استعراض الخزنة الرقمية للمستخدم $targetUid")
        val snap = db.collection("users").document(targetUid)
            .collection("vault_items")
            .limit(150)
            .get().await()
        val items = snap.toObjects(VaultItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt }
        Result.success(items)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteVaultItemAsAdmin(targetUid: String, itemId: String): Result<Unit> = try {
        db.collection("users").document(targetUid)
            .collection("vault_items").document(itemId).delete().await()
        Log.d(TAG, "deleteVaultItemAsAdmin $targetUid/$itemId SUCCESS")
        adminRepo.writeAuditLog("delete_vault_item", targetUid, "حذف عنصر خزنة مخالف $itemId")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "deleteVaultItemAsAdmin $targetUid/$itemId FAILED: ${e.message}", e)
        Result.failure(e)
    }

    companion object {
        private const val TAG = "AdminModerationRepo"
    }
}
