package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import com.example.ui.components.AdiTopBanner
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

data class SavedWallpaper(
    val localPath: String,
    val backupDataUri: String
)

data class PreparedChatMedia(
    val mimeType: String,
    val mediaBase64: String,
    val thumbDataUri: String,
    val durationSec: Int = 0
)

data class PreparedUploadMedia(
    val file: File,
    val isTempFile: Boolean,
    val mimeType: String,
    val sizeBytes: Long,
    val thumbDataUri: String,
    val durationSec: Int = 0
)

data class LargeMediaInfo(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSec: Int = 0,
    val thumbDataUri: String = "",
    val isVideo: Boolean = false
)

sealed interface MediaPrepareOutcome {
    data class ReadyInline(
        val fileName: String,
        val mimeType: String,
        val mediaBase64: String,
        val thumbDataUri: String,
        val sizeBytes: Long,
        val durationSec: Int = 0
    ) : MediaPrepareOutcome

    data class TooLarge(val info: LargeMediaInfo) : MediaPrepareOutcome
}

data class PreparedCloudinaryUpload(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val thumbDataUri: String = "",
    val durationSec: Int = 0
)

object ConnectMediaHelper {
    private const val MAX_AVATAR_BYTES = 30_000
    private const val MAX_BANNER_BYTES = 45_000
    private const val MAX_WALLPAPER_BACKUP_BYTES = 120_000
    private const val MAX_STATUS_IMAGE_BYTES = 120_000
    private const val MAX_CHAT_IMAGE_BYTES = 200_000
    private const val MAX_CHAT_THUMB_BYTES = 26_000
    private const val MAX_CHAT_IMAGE_HD_PX = 1920
    private const val MAX_CHAT_VIDEO_BYTES = 580_000L
    const val INLINE_SAFE_RAW_BYTES = 580_000L // ~773 KB Base64 — safely under Firestore 850k rule ceiling
    private const val MAX_INLINE_IMAGE_BYTES = 380_000 // crisp auto-compressed JPEG inline in Firestore
    private const val MAX_CHAT_VIDEO_UPLOAD_BYTES = 50L * 1024L * 1024L // kept for legacy helper compatibility
    private const val MAX_WALLPAPER_PX = 1440

    private val allowedFileMimes = setOf(
        "application/pdf",
        "text/plain",
        "application/json",
        "application/zip",
        "application/x-zip-compressed",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/octet-stream"
    )

    fun formatFileSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun fileTypeBadge(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(6)
        if (ext.isNotBlank() && fileName.contains('.')) return ext
        return when {
            mimeType.contains("pdf", ignoreCase = true) -> "PDF"
            mimeType.contains("zip", ignoreCase = true) -> "ZIP"
            mimeType.contains("wordprocessingml", ignoreCase = true) -> "DOCX"
            mimeType.contains("msword", ignoreCase = true) -> "DOC"
            mimeType.contains("spreadsheetml", ignoreCase = true) -> "XLSX"
            mimeType.contains("ms-excel", ignoreCase = true) -> "XLS"
            mimeType.contains("plain", ignoreCase = true) -> "TXT"
            mimeType.contains("json", ignoreCase = true) -> "JSON"
            mimeType.contains("apk", ignoreCase = true) || mimeType.contains("android.package", ignoreCase = true) -> "APK"
            mimeType.startsWith("video/", ignoreCase = true) -> "VIDEO"
            mimeType.startsWith("image/", ignoreCase = true) -> "IMAGE"
            mimeType.startsWith("audio/", ignoreCase = true) -> "AUDIO"
            else -> "FILE"
        }
    }

    /**
     * Copies any selected image, video, or document URI into `cacheDir/media_upload` safely
     * (64 KB streaming) with NO hardcoded file-size limit for direct Cloudinary Unsigned Upload.
     */
    suspend fun prepareUriForCloudUpload(
        context: Context,
        sourceUri: Uri,
        isImage: Boolean,
        isVideo: Boolean
    ): Result<PreparedCloudinaryUpload> = withContext(Dispatchers.IO) {
        runCatching {
            tryPersistReadPermission(context, sourceUri)
            val fallbackName = when {
                isImage -> "image.jpg"
                isVideo -> "video.mp4"
                else -> "file"
            }
            val fileName = resolveFileDisplayName(context, sourceUri, fallbackName)
            val detectedMime = context.contentResolver.getType(sourceUri)?.trim().orEmpty()
            val safeMime = when {
                detectedMime.isNotBlank() -> detectedMime
                isImage -> "image/jpeg"
                isVideo -> "video/mp4"
                else -> normalizeAllowedFileMime(null, fileName)
            }
            val ext = safeExtensionForMimeOrName(safeMime, fileName)
            val tempFile = copyUriToTempFileResult(context, sourceUri, ext).getOrThrow()
            try {
                verifyTempFileReadable(tempFile)
                var thumbDataUri = ""
                var durationSec = 0
                if (isVideo) {
                    val retriever = MediaMetadataRetriever()
                    runCatching {
                        retriever.setDataSource(tempFile.absolutePath)
                        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        durationSec = ((durMs + 500L) / 1000L).toInt().coerceIn(0, 3600)
                        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            try {
                                thumbDataUri = compressBitmapToDataUri(
                                    source = frame,
                                    maxDim = 360,
                                    maxBytes = MAX_CHAT_THUMB_BYTES,
                                    startQuality = 64
                                ).orEmpty()
                            } finally {
                                frame.recycle()
                            }
                        }
                    }
                    runCatching { retriever.release() }
                } else if (isImage) {
                    runCatching {
                        val bmp = decodeFileOrUriRobust(context, sourceUri, tempFile, 420)
                        if (bmp != null) {
                            try {
                                thumbDataUri = compressBitmapToDataUri(
                                    source = bmp,
                                    maxDim = 360,
                                    maxBytes = MAX_CHAT_THUMB_BYTES,
                                    startQuality = 66
                                ).orEmpty()
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
                PreparedCloudinaryUpload(
                    file = tempFile,
                    fileName = fileName,
                    mimeType = safeMime,
                    sizeBytes = tempFile.length(),
                    thumbDataUri = thumbDataUri,
                    durationSec = durationSec
                )
            } catch (e: Exception) {
                runCatching { tempFile.delete() }
                throw e
            }
        }
    }

    fun resolveFileDisplayName(context: Context, uri: Uri, fallback: String = "ملف مرفق"): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.trim() else null
            }
        }.getOrNull()
        if (!queried.isNullOrBlank()) return queried.take(120)
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }?.take(120) ?: fallback
    }

    fun safeExtensionForMimeOrName(mimeType: String, fileName: String): String {
        val nameExt = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
            .take(8)
        if (nameExt.isNotBlank() && nameExt.length <= 6) return nameExt
        return when {
            mimeType.contains("pdf") -> "pdf"
            mimeType.contains("plain") -> "txt"
            mimeType.contains("json") -> "json"
            mimeType.contains("zip") -> "zip"
            mimeType.contains("wordprocessingml") -> "docx"
            mimeType.contains("msword") -> "doc"
            mimeType.contains("spreadsheetml") -> "xlsx"
            mimeType.contains("ms-excel") -> "xls"
            mimeType.contains("webm") -> "webm"
            mimeType.contains("3gpp") -> "3gp"
            mimeType.startsWith("video/") -> "mp4"
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            mimeType.startsWith("image/") -> "jpg"
            else -> "bin"
        }
    }

    fun normalizeAllowedFileMime(rawMime: String?, fileName: String): String {
        val lower = rawMime?.lowercase(Locale.US)?.trim().orEmpty()
        if (lower in allowedFileMimes) return lower
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "pdf" -> "application/pdf"
            "txt", "md", "csv", "log" -> "text/plain"
            "json" -> "application/json"
            "zip" -> "application/zip"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "3gp", "3gpp" -> "video/3gpp"
            else -> "application/octet-stream"
        }
    }

    /**
     * Auto-compresses any picked photo so it always fits safely inside Firestore `media_notes`
     * with zero Firebase Storage dependency and crisp visual quality.
     */
    suspend fun prepareChatImageInline(context: Context, sourceUri: Uri): Result<MediaPrepareOutcome.ReadyInline> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val fileName = resolveFileDisplayName(context, sourceUri, "image.jpg")
                val full = decodeUriRobust(context, sourceUri, 1280)
                    ?: error("تعذر قراءة الصورة المختارة — تأكد أنها JPG أو PNG أو WEBP.")
                try {
                    val thumbUri = compressBitmapToDataUri(
                        source = full,
                        maxDim = 360,
                        maxBytes = MAX_CHAT_THUMB_BYTES,
                        startQuality = 68
                    ).orEmpty()
                    val fullUri = compressBitmapToDataUri(
                        source = full,
                        maxDim = 1200,
                        maxBytes = MAX_INLINE_IMAGE_BYTES,
                        startQuality = 82
                    ) ?: error("تعذر ضغط الصورة — اختر صورة أخرى.")
                    val b64 = fullUri.substringAfter("base64,", "")
                    require(b64.length in 10..840_000) { "تعذر ضغط الصورة — اختر صورة أخرى." }
                    val approxBytes = (b64.length * 3L) / 4L
                    MediaPrepareOutcome.ReadyInline(
                        fileName = fileName,
                        mimeType = "image/jpeg",
                        mediaBase64 = b64,
                        thumbDataUri = thumbUri,
                        sizeBytes = approxBytes,
                        durationSec = 0
                    )
                } finally {
                    full.recycle()
                }
            }
        }

    /**
     * Checks picked video size and extracts duration + thumbnail.
     * - If <= 580 KB: prepares inline Base64 payload for direct in-app Firestore delivery.
     * - If > 580 KB: returns [MediaPrepareOutcome.TooLarge] so user can send a clean direct download link card.
     */
    suspend fun prepareChatVideoInlineOrLarge(context: Context, sourceUri: Uri): Result<MediaPrepareOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val fileName = resolveFileDisplayName(context, sourceUri, "video.mp4")
                val detectedMime = context.contentResolver.getType(sourceUri)?.lowercase(Locale.US).orEmpty()
                val safeMime = when {
                    detectedMime.contains("webm") -> "video/webm"
                    detectedMime.contains("3gpp") -> "video/3gpp"
                    else -> "video/mp4"
                }
                val ext = safeExtensionForMimeOrName(safeMime, fileName)
                val tempFile = copyUriToTempFileResult(context, sourceUri, ext).getOrThrow()
                try {
                    verifyTempFileReadable(tempFile)
                    val size = tempFile.length()
                    var durationSec = 0
                    var thumbDataUri = ""
                    val retriever = MediaMetadataRetriever()
                    runCatching {
                        retriever.setDataSource(tempFile.absolutePath)
                        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        durationSec = ((durMs + 500L) / 1000L).toInt().coerceIn(0, 600)
                        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            try {
                                thumbDataUri = compressBitmapToDataUri(
                                    source = frame,
                                    maxDim = 360,
                                    maxBytes = MAX_CHAT_THUMB_BYTES,
                                    startQuality = 62
                                ).orEmpty()
                            } finally {
                                frame.recycle()
                            }
                        }
                    }
                    runCatching { retriever.release() }

                    if (size <= INLINE_SAFE_RAW_BYTES) {
                        val b64 = Base64.encodeToString(tempFile.readBytes(), Base64.NO_WRAP)
                        if (b64.length <= 845_000) {
                            return@runCatching MediaPrepareOutcome.ReadyInline(
                                fileName = fileName,
                                mimeType = safeMime,
                                mediaBase64 = b64,
                                thumbDataUri = thumbDataUri,
                                sizeBytes = size,
                                durationSec = durationSec
                            )
                        }
                    }
                    MediaPrepareOutcome.TooLarge(
                        LargeMediaInfo(
                            fileName = fileName,
                            mimeType = safeMime,
                            sizeBytes = size,
                            durationSec = durationSec,
                            thumbDataUri = thumbDataUri,
                            isVideo = true
                        )
                    )
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
        }

    /**
     * Checks picked document/file size via SAF.
     * - If <= 580 KB: encodes inline Base64 for direct Firestore delivery.
     * - If > 580 KB: returns [MediaPrepareOutcome.TooLarge] to offer a direct download link card.
     */
    suspend fun prepareChatFileInlineOrLarge(context: Context, sourceUri: Uri): Result<MediaPrepareOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val fileName = resolveFileDisplayName(context, sourceUri, "document")
                val rawMime = context.contentResolver.getType(sourceUri)
                val safeMime = normalizeAllowedFileMime(rawMime, fileName)
                val ext = safeExtensionForMimeOrName(safeMime, fileName)

                // Fast size check before copying huge files
                val reportedSize = runCatching {
                    context.contentResolver.query(sourceUri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
                    } ?: -1L
                }.getOrDefault(-1L)

                if (reportedSize > INLINE_SAFE_RAW_BYTES) {
                    return@runCatching MediaPrepareOutcome.TooLarge(
                        LargeMediaInfo(
                            fileName = fileName,
                            mimeType = safeMime,
                            sizeBytes = reportedSize,
                            isVideo = false
                        )
                    )
                }

                val tempFile = copyUriToTempFileResult(context, sourceUri, ext).getOrThrow()
                try {
                    verifyTempFileReadable(tempFile)
                    val size = tempFile.length()
                    if (size <= INLINE_SAFE_RAW_BYTES) {
                        val b64 = Base64.encodeToString(tempFile.readBytes(), Base64.NO_WRAP)
                        if (b64.length <= 845_000) {
                            return@runCatching MediaPrepareOutcome.ReadyInline(
                                fileName = fileName,
                                mimeType = safeMime,
                                mediaBase64 = b64,
                                thumbDataUri = "",
                                sizeBytes = size,
                                durationSec = 0
                            )
                        }
                    }
                    MediaPrepareOutcome.TooLarge(
                        LargeMediaInfo(
                            fileName = fileName,
                            mimeType = safeMime,
                            sizeBytes = size,
                            isVideo = false
                        )
                    )
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
        }

    fun openFileWithSystem(context: Context, file: File, mimeType: String) {
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "فتح الملف"))
        }.onFailure {
            AdiTopBanner.show("لا يوجد تطبيق مناسب لفتح هذا الملف.")
        }
    }

    /**
     * Decodes a gallery image (JPG, PNG, WEBP, HEIF) reliably across Android Photo Picker,
     * SAF documents, and legacy content URIs, saves full-quality local copy, and produces a
     * compact backup data URI for Firestore sync so wallpapers survive reinstalls/restarts.
     */
    suspend fun saveRoomWallpaper(context: Context, roomId: String, sourceUri: Uri): Result<SavedWallpaper> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val safeId = roomId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
                val dir = File(context.filesDir, "connect_themes").apply { mkdirs() }
                val dest = File(dir, "wp_${safeId}_${System.currentTimeMillis()}.jpg")

                val bitmap = decodeUriRobust(context, sourceUri, MAX_WALLPAPER_PX)
                    ?: error("تعذر قراءة الصورة المختارة. تأكد أنها بصيغة JPG أو PNG أو WEBP وجرب صورة أخرى.")

                try {
                    // Delete previous wallpaper files for this room only after successful decode
                    dir.listFiles()?.filter { it.name.startsWith("wp_${safeId}_") }?.forEach {
                        runCatching { it.delete() }
                    }
                    FileOutputStream(dest).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    }
                    val backupUri = compressBitmapToDataUri(
                        source = bitmap,
                        maxDim = 720,
                        maxBytes = MAX_WALLPAPER_BACKUP_BYTES,
                        startQuality = 70
                    ).orEmpty()
                    SavedWallpaper(localPath = dest.absolutePath, backupDataUri = backupUri)
                } finally {
                    bitmap.recycle()
                }
            }
        }

    /**
     * Restores a wallpaper data URI downloaded from Firestore into local filesDir cache
     * so Coil loads it fast with zero repeat network cost.
     */
    suspend fun restoreWallpaperFromDataUri(
        context: Context,
        roomId: String,
        dataUri: String
    ): String? = withContext(Dispatchers.IO) {
        if (!dataUri.startsWith("data:image/")) return@withContext null
        runCatching {
            val base64 = dataUri.substringAfter("base64,", "")
            if (base64.isBlank()) return@runCatching null
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val safeId = roomId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
            val dir = File(context.filesDir, "connect_themes").apply { mkdirs() }
            val dest = File(dir, "wp_${safeId}_restored.jpg")
            FileOutputStream(dest).use { it.write(bytes) }
            dest.absolutePath
        }.getOrNull()
    }

    suspend fun encodeAvatarToDataUri(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val scaled = decodeUriRobust(context, sourceUri, 240)
                    ?: error("تعذر قراءة الصورة المختارة. تأكد أنها بصيغة JPG أو PNG أو WEBP.")
                try {
                    compressBitmapToDataUri(
                        source = scaled,
                        maxDim = 192,
                        maxBytes = MAX_AVATAR_BYTES,
                        startQuality = 78
                    ) ?: error("حجم الصورة كبير؛ اختر صورة أبسط.")
                } finally {
                    scaled.recycle()
                }
            }
        }

    /**
     * Crops and encodes a profile banner (16:6 aspect ratio) using user-selected vertical
     * offset (-1f..1f) and zoom (1f..3f).
     */
    suspend fun encodeCroppedBannerToDataUri(
        context: Context,
        sourceUri: Uri,
        offsetY: Float,
        zoom: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            tryPersistReadPermission(context, sourceUri)
            val raw = decodeUriRobust(context, sourceUri, 1280)
                ?: error("تعذر قراءة صورة الغلاف المختارة. جرّب صورة بصيغة JPG أو PNG أو WEBP.")
            try {
                val cropped = cropBannerBitmap(raw, offsetY, zoom)
                try {
                    compressBitmapToDataUri(
                        source = cropped,
                        maxDim = 640,
                        maxBytes = MAX_BANNER_BYTES,
                        startQuality = 80
                    ) ?: error("حجم صورة الغلاف كبير؛ جرّب صورة أخرى.")
                } finally {
                    if (cropped !== raw) cropped.recycle()
                }
            } finally {
                raw.recycle()
            }
        }
    }

    suspend fun encodeStatusImageToDataUri(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val scaled = decodeUriRobust(context, sourceUri, 960)
                    ?: error("تعذر قراءة صورة الحالة المختارة.")
                try {
                    compressBitmapToDataUri(
                        source = scaled,
                        maxDim = 640,
                        maxBytes = MAX_STATUS_IMAGE_BYTES,
                        startQuality = 76
                    ) ?: error("حجم الصورة كبير؛ اختر صورة أصغر.")
                } finally {
                    scaled.recycle()
                }
            }
        }

    suspend fun prepareChatImage(context: Context, sourceUri: Uri): Result<PreparedChatMedia> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val full = decodeUriRobust(context, sourceUri, 1080)
                    ?: error("تعذر قراءة الصورة المختارة. جرّب صورة بصيغة JPG أو PNG أو WEBP.")
                try {
                    val thumbUri = compressBitmapToDataUri(
                        source = full,
                        maxDim = 300,
                        maxBytes = MAX_CHAT_THUMB_BYTES,
                        startQuality = 62
                    ).orEmpty()
                    val fullUri = compressBitmapToDataUri(
                        source = full,
                        maxDim = 960,
                        maxBytes = MAX_CHAT_IMAGE_BYTES,
                        startQuality = 78
                    ) ?: error("حجم الصورة كبير جداً بعد الضغط؛ اختر صورة أصغر.")
                    val b64 = fullUri.substringAfter("base64,", "")
                    PreparedChatMedia(
                        mimeType = "image/jpeg",
                        mediaBase64 = b64,
                        thumbDataUri = thumbUri,
                        durationSec = 0
                    )
                } finally {
                    full.recycle()
                }
            }
        }

    suspend fun prepareChatVideo(context: Context, sourceUri: Uri): Result<PreparedChatMedia> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val tempFile = copyUriToTempFileResult(context, sourceUri, "mp4").getOrThrow()
                try {
                    if (tempFile.length() > MAX_CHAT_VIDEO_BYTES) {
                        error("الفيديو كبير (الحد الأقصى 580 كيلوبايت للحفاظ على سرعة الشات والبيانات). اختر مقطعاً أقصر أو مضغوطاً.")
                    }
                    val detectedMime = context.contentResolver.getType(sourceUri)?.lowercase().orEmpty()
                    val safeMime = when {
                        detectedMime.contains("webm") -> "video/webm"
                        detectedMime.contains("3gpp") -> "video/3gpp"
                        else -> "video/mp4"
                    }
                    val retriever = MediaMetadataRetriever()
                    var durationSec = 0
                    var thumbDataUri = ""
                    runCatching {
                        retriever.setDataSource(tempFile.absolutePath)
                        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        durationSec = ((durMs + 500L) / 1000L).toInt().coerceIn(0, 180)
                        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            try {
                                thumbDataUri = compressBitmapToDataUri(
                                    source = frame,
                                    maxDim = 300,
                                    maxBytes = MAX_CHAT_THUMB_BYTES,
                                    startQuality = 60
                                ).orEmpty()
                            } finally {
                                frame.recycle()
                            }
                        }
                    }
                    runCatching { retriever.release() }
                    val b64 = Base64.encodeToString(tempFile.readBytes(), Base64.NO_WRAP)
                    PreparedChatMedia(
                        mimeType = safeMime,
                        mediaBase64 = b64,
                        thumbDataUri = thumbDataUri,
                        durationSec = durationSec
                    )
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
        }

    /**
     * Prepares a high-definition chat image for Firebase Storage upload (no Base64).
     * Copies safely via ContentResolver into `cacheDir/media_upload` on Android 13+,
     * validates readability and size, and smart-compresses only when dimensions exceed 1920px.
     */
    suspend fun prepareChatImageHd(context: Context, sourceUri: Uri): Result<PreparedUploadMedia> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val detectedMime = context.contentResolver.getType(sourceUri)?.lowercase().orEmpty()
                val sourceExt = when {
                    detectedMime.contains("png") -> "png"
                    detectedMime.contains("webp") -> "webp"
                    detectedMime.contains("heif") || detectedMime.contains("heic") -> "heic"
                    else -> "jpg"
                }
                val copiedSource = copyUriToTempFileResult(context, sourceUri, sourceExt)
                    .getOrElse { err ->
                        throw IllegalStateException(
                            "تعذر نسخ الصورة المختارة إلى الذاكرة المؤقتة (${err.javaClass.simpleName}: ${err.message})",
                            err
                        )
                    }
                try {
                    val decoded = decodeFileOrUriRobust(context, sourceUri, copiedSource, MAX_CHAT_IMAGE_HD_PX)
                    if (decoded != null) {
                        try {
                            val thumbUri = compressBitmapToDataUri(
                                source = decoded,
                                maxDim = 420,
                                maxBytes = MAX_CHAT_THUMB_BYTES,
                                startQuality = 72
                            ).orEmpty()
                            val dir = File(context.cacheDir, "media_upload").apply { mkdirs() }
                            val outFile = File(dir, "img_${System.currentTimeMillis()}.jpg")
                            FileOutputStream(outFile).use { out ->
                                decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
                                out.flush()
                            }
                            verifyTempFileReadable(outFile)
                            runCatching { copiedSource.delete() }
                            return@runCatching PreparedUploadMedia(
                                file = outFile,
                                isTempFile = true,
                                mimeType = "image/jpeg",
                                sizeBytes = outFile.length(),
                                thumbDataUri = thumbUri,
                                durationSec = 0
                            )
                        } finally {
                            decoded.recycle()
                        }
                    }

                    // Fallback: if bitmap decode failed (e.g. exotic HEIC), upload verified original copy directly
                    val safeMime = when {
                        detectedMime.contains("png") -> "image/png"
                        detectedMime.contains("webp") -> "image/webp"
                        detectedMime.contains("heif") -> "image/heif"
                        detectedMime.contains("heic") -> "image/heic"
                        else -> "image/jpeg"
                    }
                    verifyTempFileReadable(copiedSource)
                    if (copiedSource.length() > AdiStorageService.MAX_IMAGE_BYTES) {
                        error("حجم الصورة يتجاوز الحد المسموح (15 ميجابايت).")
                    }
                    PreparedUploadMedia(
                        file = copiedSource,
                        isTempFile = true,
                        mimeType = safeMime,
                        sizeBytes = copiedSource.length(),
                        thumbDataUri = "",
                        durationSec = 0
                    )
                } catch (e: Exception) {
                    if (copiedSource.exists()) runCatching { copiedSource.delete() }
                    throw e
                }
            }
        }

    /**
     * Prepares a chat video (up to 50 MB) for direct Firebase Storage upload (zero Base64).
     * Streams via ContentResolver into `cacheDir/media_upload` using 64 KB chunks to avoid OOM
     * on Android 13+ Photo Picker / cloud URIs, then verifies size & readability before `putFile`.
     */
    suspend fun prepareChatVideoUpload(context: Context, sourceUri: Uri): Result<PreparedUploadMedia> =
        withContext(Dispatchers.IO) {
            runCatching {
                tryPersistReadPermission(context, sourceUri)
                val detectedMime = context.contentResolver.getType(sourceUri)?.lowercase().orEmpty()
                val safeMime = when {
                    detectedMime.contains("webm") -> "video/webm"
                    detectedMime.contains("3gpp") -> "video/3gpp"
                    detectedMime.contains("quicktime") -> "video/quicktime"
                    else -> "video/mp4"
                }
                val ext = when (safeMime) {
                    "video/webm" -> "webm"
                    "video/3gpp" -> "3gp"
                    "video/quicktime" -> "mov"
                    else -> "mp4"
                }
                val tempFile = copyUriToTempFileResult(context, sourceUri, ext)
                    .getOrElse { err ->
                        throw IllegalStateException(
                            "تعذر نسخ الفيديو المختار إلى الذاكرة المؤقتة (${err.javaClass.simpleName}: ${err.message})",
                            err
                        )
                    }
                try {
                    verifyTempFileReadable(tempFile)
                    val size = tempFile.length()
                    if (size > MAX_CHAT_VIDEO_UPLOAD_BYTES) {
                        error("حجم الفيديو يتجاوز الحد المسموح (50 ميجابايت). اختر مقطعاً أصغر.")
                    }
                    val retriever = MediaMetadataRetriever()
                    var durationSec = 0
                    var thumbDataUri = ""
                    runCatching {
                        retriever.setDataSource(tempFile.absolutePath)
                        val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        durationSec = ((durMs + 500L) / 1000L).toInt().coerceIn(0, 600)
                        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            try {
                                thumbDataUri = compressBitmapToDataUri(
                                    source = frame,
                                    maxDim = 420,
                                    maxBytes = MAX_CHAT_THUMB_BYTES,
                                    startQuality = 68
                                ).orEmpty()
                            } finally {
                                frame.recycle()
                            }
                        }
                    }
                    runCatching { retriever.release() }
                    PreparedUploadMedia(
                        file = tempFile,
                        isTempFile = true,
                        mimeType = safeMime,
                        sizeBytes = size,
                        thumbDataUri = thumbDataUri,
                        durationSec = durationSec
                    )
                } catch (e: Exception) {
                    runCatching { tempFile.delete() }
                    throw e
                }
            }
        }

    fun getCachedMediaFile(
        context: Context,
        messageId: String,
        isVideo: Boolean,
        mimeType: String = "",
        fileName: String = ""
    ): File {
        val dir = File(context.cacheDir, "media_cache").apply { mkdirs() }
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
        val ext = when {
            fileName.isNotBlank() || mimeType.isNotBlank() -> safeExtensionForMimeOrName(mimeType, fileName)
            isVideo -> "mp4"
            else -> "jpg"
        }
        return File(dir, "m_${safeId}.$ext")
    }

    suspend fun writeBase64ToMediaCache(
        context: Context,
        messageId: String,
        mimeType: String,
        base64: String,
        fileName: String = ""
    ): File = withContext(Dispatchers.IO) {
        val isVideo = mimeType.startsWith("video/")
        val ext = if (fileName.isNotBlank() || !isVideo && !mimeType.startsWith("image/")) {
            safeExtensionForMimeOrName(mimeType, fileName)
        } else {
            when {
                mimeType.contains("webm") -> "webm"
                mimeType.contains("3gpp") -> "3gp"
                isVideo -> "mp4"
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                else -> "jpg"
            }
        }
        val dir = File(context.cacheDir, "media_cache").apply { mkdirs() }
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
        val target = File(dir, "m_${safeId}.$ext")
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        FileOutputStream(target).use { it.write(bytes) }
        target
    }

    /**
     * Pure helper to compute banner crop rectangle bounds for unit testing and cropping.
     * targetAspect defaults to 8:3 (2.667f).
     */
    fun computeBannerCropRect(
        srcW: Int,
        srcH: Int,
        offsetY: Float,
        zoom: Float,
        targetAspect: Float = 8f / 3f
    ): IntArray {
        val safeW = srcW.coerceAtLeast(1)
        val safeH = srcH.coerceAtLeast(1)
        val safeZoom = zoom.coerceIn(1f, 3f)
        val safeOffsetY = offsetY.coerceIn(-1f, 1f)

        val srcAspect = safeW.toFloat() / safeH.toFloat()
        val baseCropW: Float
        val baseCropH: Float
        if (srcAspect > targetAspect) {
            baseCropH = safeH.toFloat()
            baseCropW = baseCropH * targetAspect
        } else {
            baseCropW = safeW.toFloat()
            baseCropH = baseCropW / targetAspect
        }

        val cropW = (baseCropW / safeZoom).roundToInt().coerceIn(1, safeW)
        val cropH = (baseCropH / safeZoom).roundToInt().coerceIn(1, safeH)
        val left = ((safeW - cropW) / 2f).roundToInt().coerceIn(0, safeW - cropW)
        val maxTop = (safeH - cropH).coerceAtLeast(0)
        val topFraction = ((safeOffsetY + 1f) / 2f).coerceIn(0f, 1f)
        val top = (maxTop * topFraction).roundToInt().coerceIn(0, maxTop)
        return intArrayOf(left, top, cropW, cropH)
    }

    private fun cropBannerBitmap(raw: Bitmap, offsetY: Float, zoom: Float): Bitmap {
        val rect = computeBannerCropRect(raw.width, raw.height, offsetY, zoom)
        val cropped = Bitmap.createBitmap(raw, rect[0], rect[1], rect[2], rect[3])
        val targetW = min(640, cropped.width)
        val targetH = (targetW * 3f / 8f).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    fun decodeDataUriBitmap(photoUrl: String): Bitmap? {
        if (!photoUrl.startsWith("data:image/")) return null
        return try {
            val base64 = photoUrl.substringAfter("base64,", "")
            if (base64.isBlank()) return null
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Public helper for QR scanner and any feature that needs a safe software ARGB_8888 Bitmap.
     */
    fun decodeUriRobust(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        // Strategy 1: Android ImageDecoder (API 28+) handles JPG, PNG, WEBP, HEIF, animated WEBP, EXIF automatically
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val w = info.size.width.coerceAtLeast(1)
                    val h = info.size.height.coerceAtLeast(1)
                    val largest = maxOf(w, h)
                    if (largest > maxDim) {
                        val ratio = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).roundToInt().coerceAtLeast(1),
                            (h * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) return scaleDownIfNeeded(decoded, maxDim)
        }

        // Strategy 2: Copy stream into a local temp file first (fixes non-seekable Photo Picker / Cloud URIs)
        val tempFile = copyUriToTempFile(context, uri) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                // Strategy 3: Attempt direct byte-array decode without bounds pass
                val rawBytes = runCatching { tempFile.readBytes() }.getOrNull() ?: return null
                val direct = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
                return scaleDownIfNeeded(applyExifRotation(tempFile, direct), maxDim)
            }

            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(tempFile.absolutePath, opts) ?: return null
            val rotated = applyExifRotation(tempFile, raw)
            scaleDownIfNeeded(rotated, maxDim)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun decodeFileOrUriRobust(
        context: Context,
        sourceUri: Uri,
        localFile: File,
        maxDim: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val fromFile = runCatching {
                val source = ImageDecoder.createSource(localFile)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val w = info.size.width.coerceAtLeast(1)
                    val h = info.size.height.coerceAtLeast(1)
                    val largest = maxOf(w, h)
                    if (largest > maxDim) {
                        val ratio = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).roundToInt().coerceAtLeast(1),
                            (h * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (fromFile != null) return scaleDownIfNeeded(fromFile, maxDim)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localFile.absolutePath, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(localFile.absolutePath, opts)
            if (raw != null) {
                return scaleDownIfNeeded(applyExifRotation(localFile, raw), maxDim)
            }
        }
        return decodeUriRobust(context, sourceUri, maxDim)
    }

    private fun verifyTempFileReadable(file: File) {
        if (!file.exists()) error("الملف المؤقت غير موجود.")
        if (!file.canRead()) error("لا توجد صلاحية لقراءة الملف المؤقت.")
        if (file.length() <= 0L) error("الملف المختار فارغ.")
        val readable = runCatching { file.inputStream().use { it.read() >= 0 } }.getOrDefault(false)
        if (!readable) error("تعذر قراءة بيانات الملف المؤقت.")
    }

    private fun copyUriToTempFile(context: Context, uri: Uri): File? =
        copyUriToTempFileResult(context, uri, "bin").getOrNull()

    /**
     * Streams content from any Android 13+ Photo Picker / SAF / ContentProvider [Uri]
     * into `cacheDir/media_upload` using a 64 KB buffer (never `.readBytes()`).
     */
    fun copyUriToTempFileResult(
        context: Context,
        uri: Uri,
        extension: String
    ): Result<File> = runCatching {
        val safeExt = extension.trim().trimStart('.').lowercase().ifBlank { "bin" }
        val dir = File(context.cacheDir, "media_upload").apply { mkdirs() }
        val tmp = File(dir, "u_${System.currentTimeMillis()}_${uri.hashCode().toUInt()}.$safeExt")
        try {
            val copiedViaStream = context.contentResolver.openInputStream(uri)?.use { src ->
                FileOutputStream(tmp).use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                    dst.flush()
                }
                true
            } ?: false

            if (!copiedViaStream) {
                val copiedViaPfd = context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    java.io.FileInputStream(pfd.fileDescriptor).use { src ->
                        FileOutputStream(tmp).use { dst ->
                            src.copyTo(dst, bufferSize = 64 * 1024)
                            dst.flush()
                        }
                    }
                    true
                } ?: false
                if (!copiedViaPfd) {
                    error("ContentResolver returned null InputStream and ParcelFileDescriptor for $uri")
                }
            }

            verifyTempFileReadable(tmp)
            tmp
        } catch (e: Exception) {
            if (tmp.exists()) runCatching { tmp.delete() }
            throw e
        }
    }

    private fun applyExifRotation(file: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun scaleDownIfNeeded(raw: Bitmap, maxDim: Int): Bitmap {
        val width = raw.width
        val height = raw.height
        val largest = maxOf(width, height)
        if (largest <= maxDim) return raw
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(raw, targetW, targetH, true).also {
            if (it !== raw) raw.recycle()
        }
    }

    private fun compressBitmapToDataUri(
        source: Bitmap,
        maxDim: Int,
        maxBytes: Int,
        startQuality: Int
    ): String? {
        var current = scaleDownIfNeeded(
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return null,
            maxDim
        )
        try {
            var attempt = 0
            while (attempt < 4) {
                var quality = startQuality
                while (quality >= 28) {
                    val out = ByteArrayOutputStream()
                    current.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val bytes = out.toByteArray()
                    if (bytes.size <= maxBytes) {
                        return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                    }
                    quality -= 12
                }
                val nextDim = (maxOf(current.width, current.height) * 0.72f).roundToInt().coerceAtLeast(128)
                val smaller = scaleDownIfNeeded(current, nextDim)
                if (smaller !== current) {
                    current.recycle()
                    current = smaller
                }
                attempt++
            }
            return null
        } finally {
            current.recycle()
        }
    }

    private fun tryPersistReadPermission(context: Context, uri: Uri) {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }
}
