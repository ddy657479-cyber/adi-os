package com.example.core

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.tasks.await
import java.io.File

data class StorageUploadResult(
    val downloadUrl: String,
    val storagePath: String,
    val mimeType: String,
    val sizeBytes: Long
)

/**
 * Firebase Storage upload/delete service for high-resolution chat images (up to 15 MB)
 * and chat videos (up to 50 MB), replacing Base64 Firestore payloads.
 *
 * Emits upload progress (0f..1f) so the chat UI can display a smooth real-time progress bar.
 */
object AdiStorageService {
    private const val TAG = "AdiStorageService"

    const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L // 15 MB
    const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L // 50 MB

    private val storage: FirebaseStorage
        get() = Firebase.storage

    suspend fun uploadChatImage(
        roomId: String,
        messageId: String,
        senderId: String,
        file: File,
        mimeType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<StorageUploadResult> = uploadFileInternal(
        storagePath = AdiStoragePaths.roomImagePath(roomId, messageId),
        roomId = roomId,
        senderId = senderId,
        uri = Uri.fromFile(file),
        sizeBytes = file.length(),
        maxBytes = MAX_IMAGE_BYTES,
        mimeType = mimeType,
        onProgress = onProgress
    )

    suspend fun uploadChatVideo(
        roomId: String,
        messageId: String,
        senderId: String,
        videoUri: Uri,
        sizeBytes: Long,
        mimeType: String = "video/mp4",
        onProgress: (Float) -> Unit = {}
    ): Result<StorageUploadResult> = uploadFileInternal(
        storagePath = AdiStoragePaths.roomVideoPath(roomId, messageId),
        roomId = roomId,
        senderId = senderId,
        uri = videoUri,
        sizeBytes = sizeBytes,
        maxBytes = MAX_VIDEO_BYTES,
        mimeType = mimeType,
        onProgress = onProgress
    )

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
                    val frac = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    onProgress(frac)
                }
            }
            task.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            onProgress(1f)
            Result.success(
                StorageUploadResult(
                    downloadUrl = downloadUrl,
                    storagePath = storagePath,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes
                )
            )
        } catch (e: StorageException) {
            Log.e(TAG, "Storage upload failed (${e.errorCode}): ${e.message}", e)
            val msg = when (e.errorCode) {
                StorageException.ERROR_BUCKET_NOT_FOUND ->
                    "Firebase Storage غير مفعّل بعد في المشروع. فعّل خدمة Storage من Firebase Console ثم انشر قواعد storage.rules."
                StorageException.ERROR_NOT_AUTHORIZED ->
                    "ليست لديك صلاحية رفع الملف. تأكد من تسجيل الدخول ونشر قواعد storage.rules."
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "يرجى تسجيل الدخول عبر Google قبل رفع الوسائط."
                StorageException.ERROR_CANCELED ->
                    "تم إلغاء رفع الملف."
                else -> e.localizedMessage ?: "تعذر رفع الملف إلى Firebase Storage."
            }
            Result.failure(IllegalStateException(msg, e))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected upload error", e)
            Result.failure(e)
        }
    }

    suspend fun deleteByPath(storagePath: String): Result<Unit> = runCatching {
        if (storagePath.isNotBlank()) {
            storage.reference.child(storagePath).delete().await()
        }
    }
}
