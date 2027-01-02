package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.core.AdiOneSignalManager
import com.example.core.CloudinaryResourceType
import com.example.core.CloudinaryUploader
import com.example.core.ConnectMediaHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val dayFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun todayKey(): String = dayFormat.get()?.format(Date()).orEmpty()

    /**
     * Resolves user role from `admins/{uid}` + bootstrap admin email.
     * Automatically ensures `admins/{uid}.role = "admin"` when signed in as `ddy657479@gmail.com`.
     */
    suspend fun resolveAndSyncUserRole(): UserRole {
        val user = auth.currentUser ?: return UserRole.USER
        val uid = user.uid
        val email = user.email?.trim().orEmpty()
        val isBootstrapAdmin = email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)

        return try {
            val adminRef = db.collection("admins").document(uid)
            val snap = adminRef.get().await()
            val storedRole = snap.getString("role")
            val resolved = UserRole.resolve(email, storedRole)
            if (isBootstrapAdmin && !storedRole.equals("admin", ignoreCase = true)) {
                runCatching {
                    adminRef.set(
                        mapOf(
                            "role" to "admin",
                            "email" to email,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }.onFailure { err ->
                    Log.w(TAG, "Auto-write admins/$uid failed: ${err.message}")
                }
            }
            resolved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Role resolution fallback: ${e.message}")
            if (isBootstrapAdmin) UserRole.ADMIN else UserRole.USER
        }
    }

    fun observeFeaturesConfig(): Flow<AppFeaturesConfig> {
        if (auth.currentUser == null) return flowOf(AppFeaturesConfig())
        return db.collection("app_config").document("features")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(AppFeaturesConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AppFeaturesConfig()
                } else {
                    AppFeaturesConfig()
                }
            }
            .catch { emit(AppFeaturesConfig()) }
    }

    fun observeUserRestrictions(userId: String): Flow<UserRestrictions> {
        if (userId.isBlank() || auth.currentUser == null) return flowOf(UserRestrictions())
        return db.collection("users").document(userId)
            .collection("restrictions").document("features")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(UserRestrictions::class.java) ?: UserRestrictions()
                } else {
                    UserRestrictions()
                }
            }
            .catch { emit(UserRestrictions()) }
    }

    fun observeLimitsConfig(): Flow<AppLimitsConfig> {
        if (auth.currentUser == null) return flowOf(AppLimitsConfig())
        return db.collection("app_config").document("limits")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(AppLimitsConfig::class.java) ?: AppLimitsConfig()
                } else {
                    AppLimitsConfig()
                }
            }
            .catch { emit(AppLimitsConfig()) }
    }

    fun observeSystemStats(): Flow<SystemStatsConfig> {
        if (auth.currentUser == null) return flowOf(SystemStatsConfig())
        return db.collection("system_stats").document("config")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    SystemStatsConfig(
                        totalUsers = (snap.getLong("totalUsers") ?: 0L).toInt(),
                        maxUsers = (snap.getLong("maxUsers") ?: DEFAULT_MAX_USERS.toLong()).toInt().coerceAtLeast(1)
                    )
                } else {
                    SystemStatsConfig()
                }
            }
            .catch { emit(SystemStatsConfig()) }
    }

    fun observeRemoteThemeConfig(): Flow<RemoteThemeConfig> {
        if (auth.currentUser == null) return flowOf(RemoteThemeConfig())
        return db.collection("app_config").document("themes")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(RemoteThemeConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: RemoteThemeConfig()
                } else {
                    RemoteThemeConfig()
                }
            }
            .catch { emit(RemoteThemeConfig()) }
    }

    fun observeTodayUsage(userId: String): Flow<DailyUsage> {
        if (userId.isBlank() || auth.currentUser == null) return flowOf(DailyUsage())
        val day = todayKey()
        return db.collection("users").document(userId)
            .collection("usage").document(day)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(DailyUsage::class.java) ?: DailyUsage(dateKey = day)
                } else {
                    DailyUsage(dateKey = day)
                }
            }
            .catch { emit(DailyUsage(dateKey = day)) }
    }

    suspend fun incrementDailyUsage(userId: String, kind: UsageKind): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        if (uid != userId) return Result.failure(IllegalStateException("عدم تطابق الحساب"))
        return try {
            val day = todayKey()
            val ref = db.collection("users").document(uid).collection("usage").document(day)
            ref.set(
                mapOf(
                    kind.fieldName to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Usage increment failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateGlobalFeatures(config: AppFeaturesConfig): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        return try {
            val payload = config.toMap().toMutableMap().apply {
                put("updatedBy", uid)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("app_config").document("features")
                .set(payload, SetOptions.merge())
                .await()
            Log.d(TAG, "updateGlobalFeatures SUCCESS by $uid")
            writeAuditLog("update_features", "", "تحديث حالة الميزات العالمية")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateGlobalFeatures FAILED: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun updateLimitsConfig(limits: AppLimitsConfig): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        return try {
            val payload = limits.toMap().toMutableMap().apply {
                put("updatedBy", uid)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("app_config").document("limits")
                .set(payload, SetOptions.merge())
                .await()
            Log.d(TAG, "updateLimitsConfig SUCCESS by $uid")
            writeAuditLog("update_limits", "", "تحديث الحدود اليومية")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateLimitsConfig FAILED: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun updateMaxUsers(maxUsers: Int): Result<Unit> {
        val safeMax = maxUsers.coerceIn(1, 1_000_000)
        return try {
            val statsRef = db.collection("system_stats").document("config")
            db.runTransaction { tx ->
                val snap = tx.get(statsRef)
                if (snap.exists()) {
                    val updates = mutableMapOf<String, Any>(
                        "maxUsers" to safeMax.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!snap.contains("totalUsers") || snap.getLong("totalUsers") == null) {
                        updates["totalUsers"] = 0L
                    }
                    tx.update(statsRef, updates)
                } else {
                    tx.set(
                        statsRef,
                        mapOf(
                            "totalUsers" to 0L,
                            "maxUsers" to safeMax.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Log.d(TAG, "updateMaxUsers SUCCESS: $safeMax")
            writeAuditLog("update_max_users", "", "تعديل الحد الأقصى للمستخدمين إلى $safeMax")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateMaxUsers FAILED: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun updateRemoteTheme(config: RemoteThemeConfig): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        return try {
            val payload = config.toMap(uid).toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("app_config").document("themes")
                .set(payload, SetOptions.merge())
                .await()
            Log.d(TAG, "updateRemoteTheme SUCCESS: ${config.defaultTheme}")
            writeAuditLog("update_theme", "", "تغيير الثيم الافتراضي إلى ${config.defaultTheme}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateRemoteTheme FAILED: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        context: Context,
        againstUid: String,
        againstName: String,
        reason: AdminReportReason,
        details: String,
        screenshotUri: Uri? = null,
        roomId: String = "",
        messageId: String = "",
        messagePreview: String = "",
        reporterName: String = "",
        reporterBanned: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول للإبلاغ."))
        return try {
            var uploadedUrl = ""
            if (screenshotUri != null) {
                val staged = withContext(Dispatchers.IO) {
                    ConnectMediaHelper.prepareUriForCloudUpload(context, screenshotUri, isImage = true, isVideo = false)
                }.getOrNull()
                if (staged != null) {
                    val upload = CloudinaryUploader.uploadFile(
                        file = staged.file,
                        fileName = staged.fileName,
                        mimeType = staged.mimeType,
                        resourceType = CloudinaryResourceType.IMAGE,
                        folder = "adi_os_reports"
                    )
                    runCatching { staged.file.delete() }
                    upload.onSuccess { uploadedUrl = it.secureUrl }
                }
            }

            val ref = db.collection("reports").document()
            val payload = mapOf(
                "from" to uid,
                "fromName" to reporterName.trim().ifBlank { auth.currentUser?.displayName.orEmpty().ifBlank { "مستخدم" } }.take(60),
                "fromBanned" to reporterBanned,
                "against" to againstUid.trim().take(128),
                "againstName" to againstName.trim().take(60),
                "reason" to reason.labelAr,
                "details" to details.trim().take(600),
                "imageUrl" to uploadedUrl.take(1000),
                "roomId" to roomId.trim().take(260),
                "messageId" to messageId.trim().take(128),
                "messagePreview" to messagePreview.trim().take(240),
                "timestamp" to System.currentTimeMillis(),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()

            // Notify admins via OneSignal push (best effort)
            runCatching {
                val adminSnap = db.collection("admins").limit(10).get().await()
                val adminUids = adminSnap.documents.map { it.id }.filter { it != uid }
                if (adminUids.isNotEmpty()) {
                    val prefix = if (reporterBanned) "[محظور] " else ""
                    AdiOneSignalManager.enqueueMessagePush(
                        recipientUids = adminUids,
                        roomId = "admin_reports",
                        title = "${prefix}بلاغ جديد (${reason.labelAr})",
                        body = "ضد: ${againstName.ifBlank { againstUid }} — ${details.take(80)}"
                    )
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendAdminNotification(
        targetUid: String?,
        title: String,
        body: String,
        link: String
    ): Result<Int> {
        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(400)
        if (cleanTitle.isEmpty() || cleanBody.isEmpty()) {
            return Result.failure(IllegalArgumentException("العنوان والنص مطلوبان."))
        }
        return try {
            val recipients = if (!targetUid.isNullOrBlank()) {
                listOf(targetUid.trim())
            } else {
                db.collection("users").limit(200).get().await().documents.map { it.id }
            }
            var sentCount = 0
            val messageWithLink = if (link.isNotBlank()) "$cleanBody\n$link" else cleanBody
            recipients.forEach { rUid ->
                runCatching {
                    db.collection("users").document(rUid).collection("notifications").document()
                        .set(
                            mapOf(
                                "userId" to rUid,
                                "title" to cleanTitle,
                                "message" to messageWithLink.take(400),
                                "category" to NotificationCategory.SYSTEM.name,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    sentCount++
                }
            }
            if (recipients.isNotEmpty()) {
                AdiOneSignalManager.enqueueMessagePush(
                    recipientUids = recipients,
                    roomId = link.trim(),
                    title = cleanTitle,
                    body = cleanBody
                )
            }
            writeAuditLog(
                action = "send_notification",
                targetUid = targetUid.orEmpty(),
                details = "إرسال إشعار '$cleanTitle' إلى $sentCount مستخدم"
            )
            Log.d(TAG, "sendAdminNotification SUCCESS: sentCount=$sentCount target=${targetUid ?: "ALL"}")
            Result.success(sentCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendAdminNotification FAILED: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun writeAuditLog(action: String, targetUid: String, details: String) {
        val user = auth.currentUser ?: return
        runCatching {
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorName" to (user.displayName?.ifBlank { user.email.orEmpty() } ?: "أدمن").take(60),
                    "action" to action.take(64),
                    "targetUid" to targetUid.take(128),
                    "details" to details.take(400),
                    "timestamp" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure {
            Log.w(TAG, "Audit log write failed: ${it.message}")
        }
    }

    companion object {
        private const val TAG = "AdminRepository"
    }
}
