package com.example.core

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import java.io.File

data class StorageUploadResult(
    val downloadUrl: String,
    val storagePath: String,
    val mimeType: String,
    val sizeBytes: Long
)

/**
 * Reliable Firebase Storage upload service for chat images (<= 15 MB),
 * videos (<= 50 MB), and long voice clips (<= 15 MB / up to 10 min).
 *
 * Guarantees upload completion before resolving `downloadUrl` via the
 * completed [UploadTask.TaskSnapshot] reference with transient retry backoff,
 * and maps raw Storage exceptions to clear, user-friendly Arabic errors.
 */
object AdiStorageService {
    private const val TAG = "AdiStorageService"

    const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L // 15 MB
    const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L // 50 MB
    const val MAX_VOICE_BYTES = 15L * 1024L * 1024L // 15 MB
    const val FRIENDLY_UPLOAD_ERROR = "فشل رفع الوسائط — أعد المحاولة"

    private val storage: FirebaseStorage
        get() = Firebase.storage

    suspend fun uploadChatImage(
        roomId: String,
        messageId: String,
        senderId: String,
        file: File,
        mimeType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<StorageUploadResult> {
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalStateException(FRIENDLY_UPLOAD_ERROR))
        }
        return uploadFileInternal(
            storagePath = AdiStoragePaths.roomImagePath(roomId, messageId),
            roomId = roomId,
            senderId = senderId,
            uri = Uri.fromFile(file),
            sizeBytes = file.length(),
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
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalStateException(FRIENDLY_UPLOAD_ERROR))
        }
        return uploadFileInternal(
            storagePath = AdiStoragePaths.roomVideoPath(roomId, messageId),
            roomId = roomId,
            senderId = senderId,
            uri = Uri.fromFile(file),
            sizeBytes = file.length(),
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
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalStateException(FRIENDLY_UPLOAD_ERROR))
        }
        return uploadFileInternal(
            storagePath = AdiStoragePaths.roomVoicePath(roomId, messageId),
            roomId = roomId,
            senderId = senderId,
            uri = Uri.fromFile(file),
            sizeBytes = file.length(),
            maxBytes = MAX_VOICE_BYTES,
            mimeType = mimeType,
            onProgress = onProgress
        )
    }

    private suspend fun uploadFileInternal(
        storagePath: String,
        roomId: String,
        senderId: String,
        uri: Uri,
        sizeBytes: Long,
        maxBytes: Long,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<StorageUploadResult> {
        return try {
            require(roomId.isNotBlank() && senderId.isNotBlank() && storagePath.isNotBlank()) {
                FRIENDLY_UPLOAD_ERROR
            }
            if (sizeBytes <= 0L) {
                return Result.failure(IllegalArgumentException("الملف المختار فارغ أو تعذر قراءة حجمه."))
            }
            if (sizeBytes > maxBytes) {
                val maxMb = maxBytes / (1024L * 1024L)
                return Result.failure(IllegalArgumentException("حجم الملف أكبر من الحد المسموح ($maxMb ميجابايت)."))
            }

            val ref = storage.reference.child(storagePath)
            val metadata = storageMetadata {
                contentType = mimeType
                setCustomMetadata("senderId", senderId)
                setCustomMetadata("roomId", roomId)
            }

            val task = ref.putFile(uri, metadata)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    val frac = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.96f)
                    onProgress(frac)
                }
            }

            // Wait for FULL upload completion before ever requesting downloadUrl
            val snapshot = task.await()
            if (snapshot.error != null || snapshot.bytesTransferred <= 0L) {
                Log.e(TAG, "Upload incomplete at $storagePath: bytes=${snapshot.bytesTransferred}", snapshot.error)
                return Result.failure(IllegalStateException(FRIENDLY_UPLOAD_ERROR, snapshot.error))
            }

            // Resolve downloadUrl from the snapshot's confirmed StorageReference with brief retry
            val confirmedRef = snapshot.metadata?.reference ?: snapshot.storage
            val downloadUrl = fetchDownloadUrlWithRetry(confirmedRef, storagePath)
            if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
                Log.e(TAG, "Invalid downloadUrl for $storagePath")
                return Result.failure(IllegalStateException(FRIENDLY_UPLOAD_ERROR))
            }

            onProgress(1f)
            Result.success(
                StorageUploadResult(
                    downloadUrl = downloadUrl,
                    storagePath = confirmedRef.path.trimStart('/'),
                    mimeType = mimeType,
                    sizeBytes = snapshot.totalByteCount.takeIf { it > 0L } ?: sizeBytes
                )
            )
        } catch (e: StorageException) {
            Log.e(TAG, "Storage upload failed (${e.errorCode}) at $storagePath: ${e.message}", e)
            val msg = when (e.errorCode) {
                StorageException.ERROR_BUCKET_NOT_FOUND ->
                    "فشل رفع الوسائط — فعّل Firebase Storage وانشر storage.rules"
                StorageException.ERROR_NOT_AUTHORIZED ->
                    "فشل رفع الوسائط — ليست لديك صلاحية الرفع"
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "فشل رفع الوسائط — يرجى تسجيل الدخول أولاً"
                StorageException.ERROR_CANCELED ->
                    "تم إلغاء رفع الملف"
                StorageException.ERROR_OBJECT_NOT_FOUND ->
                    FRIENDLY_UPLOAD_ERROR
                else -> FRIENDLY_UPLOAD_ERROR
            }
            Result.failure(IllegalStateException(msg, e))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected upload error at $storagePath", e)
            Result.failure(IllegalStateException(FRIENDLY_UPLOAD_ERROR, e))
        }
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
                Log.w(TAG, "downloadUrl attempt failed (${e.errorCode}) for $storagePath")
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
        throw lastError ?: IllegalStateException(FRIENDLY_UPLOAD_ERROR)
    }

    /**
     * Checks whether a Storage object currently exists without throwing raw errors to the UI.
     */
    suspend fun verifyObjectExists(storagePath: String): Boolean {
        if (storagePath.isBlank()) return false
        return try {
            val meta = storage.reference.child(storagePath).metadata.await()
            meta.sizeBytes > 0L
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteByPath(storagePath: String): Result<Unit> = runCatching {
        if (storagePath.isNotBlank()) {
            storage.reference.child(storagePath).delete().await()
        }
    }
}
