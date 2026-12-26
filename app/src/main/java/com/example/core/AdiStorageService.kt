package com.example.core

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import java.io.File

data class StorageUploadResult(
    val downloadUrl: String,
    val storagePath: String,
    val bucket: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class StorageUploadDiagnostics(
    val errorCode: String,
    val exceptionMessage: String,
    val authUid: String,
    val bucket: String,
    val targetPath: String,
    val localSizeBytes: Long = 0L,
    val mimeType: String = ""
) {
    fun toCopyableReport(): String = buildString {
        appendLine("ADI OS Upload Diagnostics")
        appendLine("errorCode: $errorCode")
        appendLine("authUid: $authUid")
        appendLine("bucket: $bucket")
        appendLine("targetPath: $targetPath")
        appendLine("sizeBytes: $localSizeBytes")
        appendLine("mimeType: $mimeType")
        appendLine("message: $exceptionMessage")
    }.trim()
}

class MediaUploadException(
    val userMessage: String,
    val diagnostics: StorageUploadDiagnostics,
    cause: Throwable? = null
) : Exception(userMessage, cause)

/**
 * Hardened Firebase Storage upload service for chat media:
 * - Images (<= 15 MB)
 * - Videos (<= 50 MB)
 * - Voice notes (<= 15 MB / up to 10 min)
 *
 * Pre-flight checks before every upload:
 * 1. Verifies an active, non-expired Firebase Auth session (ID token check).
 *    Note: Anonymous sign-in is intentionally NOT used because ADI OS gates access behind Google Sign-In.
 * 2. Binds explicitly to the project's configured `storage_bucket` (`gs://...`).
 * 3. Validates the canonical path `chat_media/{chatId}/{userId}/{fileName}` and local cache file readability.
 * 4. Waits for full upload completion before fetching `downloadUrl` with retry backoff.
 * 5. Returns friendly Arabic user text + structured developer diagnostics separately.
 */
object AdiStorageService {
    private const val TAG = "AdiStorageService"

    const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L // 15 MB
    const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L // 50 MB
    const val MAX_VOICE_BYTES = 15L * 1024L * 1024L // 15 MB
    const val FRIENDLY_UPLOAD_ERROR = "فشل رفع الوسائط — أعد المحاولة"

    suspend fun uploadChatImage(
        roomId: String,
        messageId: String,
        senderId: String,
        file: File,
        mimeType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<StorageUploadResult> {
        val ext = when {
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        return uploadFileInternal(
            chatId = roomId,
            messageId = messageId,
            expectedSenderId = senderId,
            storagePath = AdiStoragePaths.chatImagePath(roomId, senderId, messageId, ext),
            file = file,
            maxBytes = MAX_IMAGE_BYTES,
            mimeType = mimeType,
            onProgress = onProgress
        )
    }

    suspend fun uploadChatVideo(
        roomId: String,
        messageId: String,
        senderId: String,
        file: File,
        mimeType: String = "video/mp4",
        onProgress: (Float) -> Unit = {}
    ): Result<StorageUploadResult> {
        val ext = when {
            mimeType.contains("webm", ignoreCase = true) -> "webm"
            mimeType.contains("3gpp", ignoreCase = true) -> "3gp"
            mimeType.contains("quicktime", ignoreCase = true) -> "mov"
            else -> "mp4"
        }
        return uploadFileInternal(
            chatId = roomId,
            messageId = messageId,
            expectedSenderId = senderId,
            storagePath = AdiStoragePaths.chatVideoPath(roomId, senderId, messageId, ext),
            file = file,
            maxBytes = MAX_VIDEO_BYTES,
            mimeType = mimeType,
            onProgress = onProgress
        )
    }

    suspend fun uploadChatVoice(
        roomId: String,
        messageId: String,
        senderId: String,
        file: File,
        mimeType: String = "audio/mp4",
        onProgress: (Float) -> Unit = {}
    ): Result<StorageUploadResult> {
        return uploadFileInternal(
            chatId = roomId,
            messageId = messageId,
            expectedSenderId = senderId,
            storagePath = AdiStoragePaths.chatVoicePath(roomId, senderId, messageId, "m4a"),
            file = file,
            maxBytes = MAX_VOICE_BYTES,
            mimeType = mimeType,
            onProgress = onProgress
        )
    }

    private suspend fun uploadFileInternal(
        chatId: String,
        messageId: String,
        expectedSenderId: String,
        storagePath: String,
        file: File,
        maxBytes: Long,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<StorageUploadResult> {
        val configuredBucket = AdiFirebaseProvider.getConfiguredBucketName().ifBlank { "MISSING_BUCKET" }
        val localSize = runCatching { if (file.exists()) file.length() else 0L }.getOrDefault(0L)
        var resolvedAuthUid = Firebase.auth.currentUser?.uid.orEmpty().ifBlank { "null" }
        var resolvedTargetPath = storagePath

        try {
            // 1. Validate explicit Storage bucket configuration
            if (configuredBucket == "MISSING_BUCKET") {
                return Result.failure(
                    MediaUploadException(
                        userMessage = "إعداد التخزين السحابي غير مكتمل — تحقّق من google-services.json",
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "MISSING_BUCKET",
                            exceptionMessage = "FirebaseOptions.storageBucket is blank or missing.",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }

            // 2. Verify active Firebase Auth session and valid ID token (no anonymous sign-in fallback)
            val currentUser = Firebase.auth.currentUser
            if (currentUser == null) {
                return Result.failure(
                    MediaUploadException(
                        userMessage = "يجب تسجيل الدخول عبر Google قبل رفع الوسائط.",
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "AUTH_REQUIRED",
                            exceptionMessage = "Firebase.auth.currentUser is null before putFile.",
                            authUid = "null",
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }

            resolvedAuthUid = currentUser.uid
            val tokenValid = verifyFreshIdToken(currentUser.uid)
            if (!tokenValid) {
                return Result.failure(
                    MediaUploadException(
                        userMessage = "انتهت جلسة الدخول — سجّل الدخول عبر Google ثم أعد المحاولة.",
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "AUTH_TOKEN_INVALID",
                            exceptionMessage = "getIdToken() returned null/empty or threw an error.",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }

            // Use the verified Auth UID in chat_media/{chatId}/{userId}/{fileName}
            val effectiveUserId = currentUser.uid
            if (effectiveUserId != expectedSenderId) {
                Log.w(TAG, "expectedSenderId=$expectedSenderId differs from authUid=$effectiveUserId; using authUid for Storage path.")
            }
            val fileName = storagePath.substringAfterLast('/')
            resolvedTargetPath = AdiStoragePaths.chatMediaPath(chatId, effectiveUserId, fileName)

            // 3. Validate local cache file exists, is readable, and fits size bounds
            if (chatId.isBlank() || messageId.isBlank() || !file.exists() || !file.canRead() || localSize <= 0L) {
                return Result.failure(
                    MediaUploadException(
                        userMessage = "تعذر قراءة الملف المؤقت — اختر ملفاً آخر وأعد المحاولة.",
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "LOCAL_FILE_UNREADABLE",
                            exceptionMessage = "exists=${file.exists()}, canRead=${file.canRead()}, size=$localSize, path=${file.absolutePath}",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }
            val firstByteReadable = runCatching {
                file.inputStream().use { it.read() >= 0 }
            }.getOrDefault(false)
            if (!firstByteReadable) {
                return Result.failure(
                    MediaUploadException(
                        userMessage = "الملف المؤقت تالف أو غير قابل للقراءة — أعد المحاولة.",
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "LOCAL_FILE_STREAM_ERROR",
                            exceptionMessage = "Unable to read first byte from ${file.absolutePath}",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }
            if (localSize > maxBytes) {
                val maxMb = maxBytes / (1024L * 1024L)
                return Result.failure(
                    MediaUploadException(
                        userMessage = "حجم الملف أكبر من الحد المسموح ($maxMb ميجابايت).",
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "FILE_TOO_LARGE",
                            exceptionMessage = "sizeBytes=$localSize exceeds maxBytes=$maxBytes",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }

            // 4. Bind explicitly to configured bucket gs://... and upload
            val storage = AdiFirebaseProvider.getStorage()
            val ref = storage.reference.child(resolvedTargetPath)
            val metadata = storageMetadata {
                contentType = mimeType
                setCustomMetadata("senderId", effectiveUserId)
                setCustomMetadata("roomId", chatId)
                setCustomMetadata("messageId", messageId)
            }

            Log.i(TAG, "Starting upload bucket=$configuredBucket path=$resolvedTargetPath uid=$resolvedAuthUid size=$localSize mime=$mimeType")

            val task = ref.putFile(Uri.fromFile(file), metadata)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    val frac = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.96f)
                    onProgress(frac)
                }
            }

            // Wait for FULL upload completion before requesting downloadUrl
            val snapshot = task.await()
            if (snapshot.error != null || snapshot.bytesTransferred <= 0L) {
                val err = snapshot.error
                return Result.failure(
                    MediaUploadException(
                        userMessage = FRIENDLY_UPLOAD_ERROR,
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "UPLOAD_INCOMPLETE",
                            exceptionMessage = "bytesTransferred=${snapshot.bytesTransferred}, error=${err?.message ?: "none"}",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        ),
                        cause = err
                    )
                )
            }

            // 5. Fetch downloadUrl from confirmed snapshot reference with brief eventual-consistency retry
            val confirmedRef = snapshot.metadata?.reference ?: snapshot.storage
            val downloadUrl = fetchDownloadUrlWithRetry(confirmedRef, resolvedTargetPath)
            if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
                return Result.failure(
                    MediaUploadException(
                        userMessage = FRIENDLY_UPLOAD_ERROR,
                        diagnostics = StorageUploadDiagnostics(
                            errorCode = "INVALID_DOWNLOAD_URL",
                            exceptionMessage = "Resolved URL did not start with https://",
                            authUid = resolvedAuthUid,
                            bucket = configuredBucket,
                            targetPath = resolvedTargetPath,
                            localSizeBytes = localSize,
                            mimeType = mimeType
                        )
                    )
                )
            }

            onProgress(1f)
            return Result.success(
                StorageUploadResult(
                    downloadUrl = downloadUrl,
                    storagePath = confirmedRef.path.trimStart('/'),
                    bucket = confirmedRef.bucket,
                    mimeType = mimeType,
                    sizeBytes = snapshot.totalByteCount.takeIf { it > 0L } ?: localSize
                )
            )
        } catch (e: StorageException) {
            val codeName = storageErrorCodeName(e.errorCode)
            val fullCode = "$codeName (${e.errorCode}, http=${e.httpResultCode})"
            val diag = StorageUploadDiagnostics(
                errorCode = fullCode,
                exceptionMessage = e.message ?: e.cause?.message ?: "StorageException without message",
                authUid = resolvedAuthUid,
                bucket = configuredBucket,
                targetPath = resolvedTargetPath,
                localSizeBytes = localSize,
                mimeType = mimeType
            )
            Log.e(TAG, "Storage upload failed:\n${diag.toCopyableReport()}", e)
            val userMsg = when (e.errorCode) {
                StorageException.ERROR_BUCKET_NOT_FOUND ->
                    "فشل رفع الوسائط — فعّل Firebase Storage وتأكد من الـ Bucket"
                StorageException.ERROR_OBJECT_NOT_FOUND ->
                    if (e.httpResultCode == 404) {
                        "تخزين Firebase Storage غير مفعّل أو الـ Bucket غير موجود (404) — فعّله من Firebase Console وانشر storage.rules"
                    } else {
                        FRIENDLY_UPLOAD_ERROR
                    }
                StorageException.ERROR_NOT_AUTHORIZED ->
                    "فشل رفع الوسائط — قواعد الأمان ترفض الرفع (تحقّق من Storage Rules)"
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "فشل رفع الوسائط — يرجى تسجيل الدخول عبر Google مجدداً"
                StorageException.ERROR_CANCELED ->
                    "تم إلغاء رفع الملف"
                else -> FRIENDLY_UPLOAD_ERROR
            }
            return Result.failure(MediaUploadException(userMsg, diag, e))
        } catch (e: Exception) {
            val diag = StorageUploadDiagnostics(
                errorCode = e.javaClass.simpleName,
                exceptionMessage = e.message ?: e.cause?.message ?: "Unknown upload error",
                authUid = resolvedAuthUid,
                bucket = configuredBucket,
                targetPath = resolvedTargetPath,
                localSizeBytes = localSize,
                mimeType = mimeType
            )
            Log.e(TAG, "Unexpected upload failure:\n${diag.toCopyableReport()}", e)
            return Result.failure(MediaUploadException(FRIENDLY_UPLOAD_ERROR, diag, e))
        }
    }

    private suspend fun verifyFreshIdToken(uid: String): Boolean {
        val user = Firebase.auth.currentUser ?: return false
        if (user.uid != uid) return false
        val first = runCatching { user.getIdToken(false).await()?.token }.getOrNull()
        if (!first.isNullOrBlank()) return true
        val refreshed = runCatching { user.getIdToken(true).await()?.token }.getOrNull()
        return !refreshed.isNullOrBlank()
    }

    private suspend fun fetchDownloadUrlWithRetry(
        ref: StorageReference,
        storagePath: String
    ): String {
        var lastError: Exception? = null
        val delaysMs = longArrayOf(0L, 450L, 1_100L)
        for (waitMs in delaysMs) {
            if (waitMs > 0L) delay(waitMs)
            try {
                val uri = ref.downloadUrl.await()
                val urlStr = uri.toString()
                if (urlStr.startsWith("https://", ignoreCase = true)) {
                    return urlStr
                }
            } catch (e: StorageException) {
                lastError = e
                Log.w(TAG, "downloadUrl retry failed (${e.errorCode}, http=${e.httpResultCode}) at $storagePath")
                if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND &&
                    e.errorCode != StorageException.ERROR_RETRY_LIMIT_EXCEEDED
                ) {
                    throw e
                }
            } catch (e: Exception) {
                lastError = e
                throw e
            }
        }
        throw lastError ?: IllegalStateException("downloadUrl could not be resolved after retries.")
    }

    private fun storageErrorCodeName(code: Int): String = when (code) {
        StorageException.ERROR_UNKNOWN -> "ERROR_UNKNOWN"
        StorageException.ERROR_OBJECT_NOT_FOUND -> "ERROR_OBJECT_NOT_FOUND"
        StorageException.ERROR_BUCKET_NOT_FOUND -> "ERROR_BUCKET_NOT_FOUND"
        StorageException.ERROR_PROJECT_NOT_FOUND -> "ERROR_PROJECT_NOT_FOUND"
        StorageException.ERROR_QUOTA_EXCEEDED -> "ERROR_QUOTA_EXCEEDED"
        StorageException.ERROR_NOT_AUTHENTICATED -> "ERROR_NOT_AUTHENTICATED"
        StorageException.ERROR_NOT_AUTHORIZED -> "ERROR_NOT_AUTHORIZED"
        StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> "ERROR_RETRY_LIMIT_EXCEEDED"
        StorageException.ERROR_INVALID_CHECKSUM -> "ERROR_INVALID_CHECKSUM"
        StorageException.ERROR_CANCELED -> "ERROR_CANCELED"
        else -> "STORAGE_ERROR_$code"
    }

    suspend fun verifyObjectExists(storagePath: String): Boolean {
        if (storagePath.isBlank()) return false
        return try {
            val meta = AdiFirebaseProvider.getStorage().reference.child(storagePath).metadata.await()
            meta.sizeBytes > 0L
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteByPath(storagePath: String): Result<Unit> = runCatching {
        if (storagePath.isNotBlank()) {
            AdiFirebaseProvider.getStorage().reference.child(storagePath).delete().await()
        }
    }
}
