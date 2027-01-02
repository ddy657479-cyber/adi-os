package com.example.data

import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserLimitReachedException(
    message: String = "تم الوصول للحد الأقصى للمستخدمين"
) : IllegalStateException(message)

class AdiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google للوصول إلى البيانات.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("تغيّرت جلسة المستخدم الحالية؛ تم رفض العملية لحماية البيانات.")
        }
        return uid
    }

    private fun <T> observeSubcollection(
        userId: String,
        subcollection: String,
        clazz: Class<T>,
        limitCount: Long = 100L,
        sorter: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/$subcollection"
        emitAll(
            db.collection("users").document(uid).collection(subcollection)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    val list = snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }
                    sorter(list)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- Profile & Bootstrapping ---
    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        runCatching {
                            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?.copy(
                                    isVerified = snap.getBoolean("isVerified") == true,
                                    isVip = snap.getBoolean("isVip") == true,
                                    isBanned = snap.getBoolean("isBanned") == true,
                                    isMuted = snap.getBoolean("isMuted") == true
                                )
                        }.getOrNull()
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileInitialized(
        userId: String,
        defaultDisplayName: String
    ): Result<Boolean> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            val statsRef = db.collection("system_stats").document("config")
            val created = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    // Existing user logging in: NEVER modify totalUsers or reject
                    return@runTransaction false
                }
                val statsSnap = tx.get(statsRef)
                val currentTotal = (statsSnap.getLong("totalUsers") ?: 0L).coerceAtLeast(0L)
                val maxUsers = (statsSnap.getLong("maxUsers") ?: DEFAULT_MAX_USERS.toLong()).coerceAtLeast(1L)
                if (currentTotal >= maxUsers) {
                    throw UserLimitReachedException("تم الوصول للحد الأقصى للمستخدمين")
                }
                val safeName = defaultDisplayName.trim().ifBlank { "مستكشف ADI" }.take(60)
                val codename = "ADI-${uid.take(5).uppercase()}"
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "codename" to codename,
                    "bio" to "أستكشف إمكانيات ADI OS الرقمية.",
                    "themeAccent" to ThemeAccent.EMERALD.name,
                    "soundEnabled" to true,
                    "motionReduced" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(docRef, payload)
                if (statsSnap.exists()) {
                    val updates = mutableMapOf<String, Any>(
                        "totalUsers" to (currentTotal + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!statsSnap.contains("maxUsers") || statsSnap.getLong("maxUsers") == null) {
                        updates["maxUsers"] = maxUsers
                    }
                    tx.update(statsRef, updates)
                } else {
                    tx.set(
                        statsRef,
                        mapOf(
                            "totalUsers" to 1L,
                            "maxUsers" to DEFAULT_MAX_USERS.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            if (created) {
                Log.i("AdiRepository", "New user registered and totalUsers incremented for uid=$uid")
                addNotification(
                    userId = uid,
                    title = "مرحبا بك في ADI OS",
                    message = "مرحبا بك في ADI OS — تم تفعيل حسابك السحابي بنجاح وحماية بياناتك.",
                    category = NotificationCategory.SYSTEM
                )
            }
            Result.success(created)
        } catch (e: UserLimitReachedException) {
            Log.w("AdiRepository", "Registration rejected for $path: ${e.message}")
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        userId: String,
        displayName: String? = null,
        codename: String? = null,
        bio: String? = null,
        themeAccent: ThemeAccent? = null,
        soundEnabled: Boolean? = null,
        motionReduced: Boolean? = null,
        photoUrl: String? = null,
        bannerUrl: String? = null,
        bannerOffsetY: Double? = null,
        bannerZoom: Double? = null,
        badges: ProfileBadgesConfig? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it.take(60) }
            codename?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["codename"] = it.take(30) }
            bio?.trim()?.let { updates["bio"] = it.take(240) }
            themeAccent?.let { updates["themeAccent"] = it.name }
            soundEnabled?.let { updates["soundEnabled"] = it }
            motionReduced?.let { updates["motionReduced"] = it }
            photoUrl?.let { updates["photoUrl"] = it.take(45_000) }
            bannerUrl?.let { updates["bannerUrl"] = it.take(65_000) }
            bannerOffsetY?.let { updates["bannerOffsetY"] = it.coerceIn(-1.0, 1.0) }
            bannerZoom?.let { updates["bannerZoom"] = it.coerceIn(1.0, 3.0) }
            badges?.let { updates["badges"] = it.toFirestoreMap() }

            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacy(
        userId: String,
        hideFriends: Boolean? = null,
        showOnlineStatus: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            if (hideFriends == null && showOnlineStatus == null) return Result.success(Unit)
            val docRef = db.collection("users").document(uid)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction
                val rawPrivacy = snap.get("privacy") as? Map<*, *>
                val currentHide = (rawPrivacy?.get("hideFriends") as? Boolean) ?: false
                val currentShowOnline = (rawPrivacy?.get("showOnlineStatus") as? Boolean) ?: true
                val nextPrivacy = mapOf(
                    "hideFriends" to (hideFriends ?: currentHide),
                    "showOnlineStatus" to (showOnlineStatus ?: currentShowOnline)
                )
                tx.update(
                    docRef,
                    mapOf(
                        "privacy" to nextPrivacy,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 1. PERSONAL SPACE ---
    fun observeTasks(userId: String): Flow<List<PersonalTask>> =
        observeSubcollection(userId, "personal_tasks", PersonalTask::class.java) { list ->
            list.sortedWith(
                compareBy<PersonalTask> { it.done }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }

    suspend fun addTask(
        userId: String,
        title: String,
        notes: String,
        priority: TaskPriority
    ): Result<Unit> {
        var path = "users/$userId/personal_tasks"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty()) { "يرجى إدخال عنوان المهمة." }
            val docRef = db.collection("users").document(uid).collection("personal_tasks").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle.take(120),
                    "notes" to notes.trim().take(400),
                    "priority" to priority.name,
                    "done" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskDone(userId: String, taskId: String, done: Boolean): Result<Unit> {
        val path = "users/$userId/personal_tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(uid).collection("personal_tasks").document(taskId)
                .update(mapOf("done" to done, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(
        userId: String,
        taskId: String,
        title: String,
        notes: String,
        priority: TaskPriority
    ): Result<Unit> {
        val path = "users/$userId/personal_tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(taskId.isNotBlank() && cleanTitle.isNotEmpty()) { "يرجى إدخال عنوان صالح." }
            db.collection("users").document(uid).collection("personal_tasks").document(taskId)
                .update(
                    mapOf(
                        "title" to cleanTitle.take(120),
                        "notes" to notes.trim().take(400),
                        "priority" to priority.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> =
        deleteSubDoc(userId, "personal_tasks", taskId)

    // --- 2. DIGITAL VAULT ---
    fun observeVaultItems(userId: String): Flow<List<VaultItem>> =
        observeSubcollection(userId, "vault_items", VaultItem::class.java) { list ->
            list.sortedWith(
                compareByDescending<VaultItem> { it.pinned }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            )
        }

    suspend fun saveVaultItem(
        userId: String,
        existingId: String?,
        title: String,
        category: VaultCategory,
        content: String,
        tag: String,
        pinned: Boolean
    ): Result<Unit> {
        var path = "users/$userId/vault_items"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty()) { "يرجى إدخال عنوان العنصر." }
            val col = db.collection("users").document(uid).collection("vault_items")
            if (existingId.isNullOrBlank()) {
                val docRef = col.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle.take(120),
                        "category" to category.name,
                        "content" to content.trim().take(4000),
                        "tag" to tag.trim().take(40),
                        "pinned" to pinned,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = col.document(existingId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle.take(120),
                        "category" to category.name,
                        "content" to content.trim().take(4000),
                        "tag" to tag.trim().take(40),
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleVaultPinned(userId: String, itemId: String, pinned: Boolean): Result<Unit> {
        val path = "users/$userId/vault_items/$itemId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("vault_items").document(itemId)
                .update(mapOf("pinned" to pinned, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVaultItem(userId: String, itemId: String): Result<Unit> =
        deleteSubDoc(userId, "vault_items", itemId)

    // --- 3. CREATIVE LAB ---
    fun observeCreativeEntries(userId: String): Flow<List<CreativeEntry>> =
        observeSubcollection(userId, "creative_entries", CreativeEntry::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun saveCreativeEntry(
        userId: String,
        prompt: String,
        output: String,
        mode: CreativeMode
    ): Result<Unit> {
        var path = "users/$userId/creative_entries"
        return try {
            val uid = requireUserId(userId)
            val cleanPrompt = prompt.trim()
            val cleanOutput = output.trim()
            require(cleanPrompt.isNotEmpty() && cleanOutput.isNotEmpty()) { "المحتوى غير مكتمل للحفظ." }
            val docRef = db.collection("users").document(uid).collection("creative_entries").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "prompt" to cleanPrompt.take(1000),
                    "output" to cleanOutput.take(8000),
                    "mode" to mode.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCreativeEntry(userId: String, entryId: String): Result<Unit> =
        deleteSubDoc(userId, "creative_entries", entryId)

    // --- 4. MEDIA CENTER ---
    fun observeMediaItems(userId: String): Flow<List<MediaItem>> =
        observeSubcollection(userId, "media_items", MediaItem::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun addMediaItem(
        userId: String,
        title: String,
        mediaType: MediaKind,
        uriString: String,
        caption: String
    ): Result<Unit> {
        var path = "users/$userId/media_items"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim().ifBlank { "عنصر وسائط" }
            val cleanUri = uriString.trim()
            require(cleanUri.isNotEmpty()) { "الرابط أو المسار مطلوب." }
            val docRef = db.collection("users").document(uid).collection("media_items").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle.take(120),
                    "mediaType" to mediaType.name,
                    "uriString" to cleanUri.take(1000),
                    "caption" to caption.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMediaItem(
        userId: String,
        mediaId: String,
        title: String,
        caption: String
    ): Result<Unit> {
        val path = "users/$userId/media_items/$mediaId"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(mediaId.isNotBlank() && cleanTitle.isNotEmpty()) { "العنوان مطلوب." }
            db.collection("users").document(uid).collection("media_items").document(mediaId)
                .update(
                    mapOf(
                        "title" to cleanTitle.take(120),
                        "caption" to caption.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMediaItem(userId: String, mediaId: String): Result<Unit> =
        deleteSubDoc(userId, "media_items", mediaId)

    // --- 5. SECRET LAB ---
    fun observeSecretLogs(userId: String): Flow<List<SecretLog>> =
        observeSubcollection(userId, "secret_logs", SecretLog::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun addSecretLog(
        userId: String,
        command: String,
        response: String,
        experimentType: ExperimentType
    ): Result<Unit> {
        var path = "users/$userId/secret_logs"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("secret_logs").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "command" to command.trim().ifBlank { "EXP" }.take(200),
                    "response" to response.trim().ifBlank { "-" }.take(4000),
                    "experimentType" to experimentType.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSecretLog(userId: String, logId: String): Result<Unit> =
        deleteSubDoc(userId, "secret_logs", logId)

    // --- Notifications ---
    fun observeNotifications(userId: String): Flow<List<AdiNotification>> =
        observeSubcollection(userId, "notifications", AdiNotification::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun addNotification(
        userId: String,
        title: String,
        message: String,
        category: NotificationCategory
    ): Result<Unit> {
        var path = "users/$userId/notifications"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("notifications").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "إشعار" }.take(120),
                    "message" to message.trim().ifBlank { "-" }.take(400),
                    "category" to category.name,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(userId: String, notifId: String): Result<Unit> {
        val path = "users/$userId/notifications/$notifId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("notifications").document(notifId)
                .update(mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(userId: String, notifId: String): Result<Unit> =
        deleteSubDoc(userId, "notifications", notifId)

    // --- Connected Devices / Sessions ---
    fun observeSessions(userId: String): Flow<List<UserSession>> =
        observeSubcollection(userId, "sessions", UserSession::class.java) { list ->
            list.sortedByDescending { it.lastActiveAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun registerOrHeartbeatSession(
        userId: String,
        deviceId: String,
        deviceName: String,
        deviceModel: String,
        osVersion: String,
        deviceType: String
    ): Result<Boolean> {
        val path = "users/$userId/sessions/$deviceId"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("users").document(uid).collection("sessions").document(deviceId)
            val snap = ref.get().await()
            val safeName = deviceName.trim().ifBlank { "جهاز Android" }.take(80)
            val safeModel = deviceModel.trim().ifBlank { "Android" }.take(80)
            val safeOs = osVersion.trim().ifBlank { "Android" }.take(40)
            val safeType = if (deviceType in listOf("PHONE", "TABLET", "EMULATOR", "OTHER")) deviceType else "PHONE"

            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "deviceId" to deviceId,
                        "deviceName" to safeName,
                        "deviceModel" to safeModel,
                        "osVersion" to safeOs,
                        "deviceType" to safeType,
                        "active" to true,
                        "revoked" to false,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                // Notify user of new device login
                addNotification(
                    userId = uid,
                    title = "تسجيل دخول من جهاز جديد",
                    message = "تم تسجيل دخول حسابك من «$safeName ($safeModel)».",
                    category = NotificationCategory.SECURITY
                )
                Result.success(true)
            } else {
                val revoked = snap.getBoolean("revoked") ?: false
                if (!revoked) {
                    ref.update(
                        mapOf(
                            "deviceName" to safeName,
                            "deviceModel" to safeModel,
                            "osVersion" to safeOs,
                            "active" to true,
                            "lastActiveAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("sessions").document(sessionId)
                .update(
                    mapOf(
                        "active" to false,
                        "revoked" to true,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeAllOtherSessions(userId: String, currentDeviceId: String, sessions: List<UserSession>): Result<Int> {
        return try {
            val uid = requireUserId(userId)
            val others = sessions.filter { it.id != currentDeviceId && !it.revoked }
            if (others.isEmpty()) return Result.success(0)
            val batch = db.batch()
            val col = db.collection("users").document(uid).collection("sessions")
            others.forEach { sess ->
                batch.update(
                    col.document(sess.id),
                    mapOf(
                        "active" to false,
                        "revoked" to true,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(others.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId/sessions")
            Result.failure(e)
        }
    }

    private suspend fun deleteSubDoc(userId: String, subcollection: String, docId: String): Result<Unit> {
        val path = "users/$userId/$subcollection/$docId"
        return try {
            val uid = requireUserId(userId)
            require(docId.isNotBlank())
            db.collection("users").document(uid).collection(subcollection).document(docId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
