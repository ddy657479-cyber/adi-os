package com.example.core

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

enum class CloudinaryResourceType(val endpointSegment: String) {
    IMAGE("image"),
    VIDEO("video"),
    RAW("raw"),
    AUTO("auto")
}

data class CloudinaryUploadResult(
    val secureUrl: String,
    val publicId: String,
    val resourceType: String,
    val bytes: Long,
    val format: String,
    val durationSec: Int = 0
)

data class MediaPreUploadCheck(
    val ok: Boolean,
    val errorMessage: String? = null,
    val warningMessage: String? = null,
    val sizeBytes: Long = 0L,
    val approxSizeLabel: String = ""
)

class CloudinaryUploadException(
    val userMessage: String,
    cause: Throwable? = null
) : Exception(userMessage, cause)

/**
 * Lightweight OkHttp streaming client for Cloudinary Unsigned Uploads.
 *
 * Uses zero API secrets (unsigned upload preset only) and enforces NO client-side
 * file-size cap — only the Cloudinary server validates maximum upload size.
 */
object CloudinaryUploader {
    private const val TAG = "CloudinaryUploader"

    const val CLOUD_NAME = "n4dj2cw8"
    const val UPLOAD_PRESET = "ml_default"

    private const val LARGE_UPLOAD_WARNING_BYTES = 15L * 1024L * 1024L
    private const val FRIENDLY_GENERIC_ERROR = "تعذر رفع الملف — أعد المحاولة."
    private const val FRIENDLY_NETWORK_ERROR = "تعذر الاتصال بالخادم — تحقق من الإنترنت وأعد المحاولة."
    private const val FRIENDLY_TIMEOUT_ERROR = "انتهت مهلة الرفع — تحقق من سرعة الإنترنت وأعد المحاولة."
    private const val FRIENDLY_TOO_LARGE_ERROR = "حجم الملف أكبر من الحد المسموح على الخادم."
    private const val FRIENDLY_PRESET_ERROR = "تعذر رفع الملف — تحقّق من تفعيل Unsigned preset (ml_default) في Cloudinary."

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /**
     * Quick pre-upload validation of readability, MIME/type, and approximate size.
     * Emits a non-blocking warning for very large videos/files without imposing a rigid cap.
     */
    fun inspectBeforeUpload(
        file: File,
        mimeType: String,
        isImage: Boolean,
        isVideo: Boolean
    ): MediaPreUploadCheck {
        if (!file.exists() || !file.canRead()) {
            return MediaPreUploadCheck(
                ok = false,
                errorMessage = "تعذر قراءة الملف المختار — أعد المحاولة."
            )
        }
        val size = file.length()
        if (size <= 0L) {
            return MediaPreUploadCheck(
                ok = false,
                errorMessage = "الملف المختار فارغ — اختر ملفاً آخر."
            )
        }
        val lowerMime = mimeType.lowercase()
        val typeMismatch = when {
            isImage && lowerMime.isNotBlank() && !lowerMime.startsWith("image/") && lowerMime != "application/octet-stream" ->
                "نوع الملف لا يبدو كصورة صالحة."
            isVideo && lowerMime.isNotBlank() && !lowerMime.startsWith("video/") && !lowerMime.startsWith("audio/") && lowerMime != "application/octet-stream" ->
                "نوع الملف لا يبدو كفيديو صالح."
            else -> null
        }
        if (typeMismatch != null) {
            return MediaPreUploadCheck(ok = false, errorMessage = typeMismatch, sizeBytes = size)
        }
        val label = ConnectMediaHelper.formatFileSize(size)
        val warning = when {
            isVideo && size >= LARGE_UPLOAD_WARNING_BYTES ->
                "حجم الفيديو كبير ($label) — قد يستهلك مساحة حصة Cloudinary المجانية."
            !isImage && !isVideo && size >= LARGE_UPLOAD_WARNING_BYTES ->
                "حجم الملف كبير ($label) — يُفضّل الاتصال بشبكة Wi‑Fi."
            else -> null
        }
        return MediaPreUploadCheck(
            ok = true,
            warningMessage = warning,
            sizeBytes = size,
            approxSizeLabel = label
        )
    }

    /**
     * Derives a lightweight JPG poster thumbnail URL for an uploaded Cloudinary video URL
     * without downloading the full video file.
     */
    fun deriveVideoPosterUrl(videoSecureUrl: String): String {
        val marker = "/video/upload/"
        val idx = videoSecureUrl.indexOf(marker)
        if (idx < 0 || !videoSecureUrl.startsWith("https://", ignoreCase = true)) return ""
        val prefix = videoSecureUrl.substring(0, idx + marker.length)
        val suffix = videoSecureUrl.substring(idx + marker.length)
        val withoutQuery = suffix.substringBefore('?')
        val dotIdx = withoutQuery.lastIndexOf('.')
        val jpgPath = if (dotIdx > withoutQuery.lastIndexOf('/')) {
            withoutQuery.substring(0, dotIdx) + ".jpg"
        } else {
            "$withoutQuery.jpg"
        }
        return "${prefix}so_0,w_480,c_limit/$jpgPath"
    }

    suspend fun uploadFile(
        file: File,
        fileName: String,
        mimeType: String,
        resourceType: CloudinaryResourceType,
        folder: String = "adi_os_chat",
        onProgress: (Float) -> Unit = {}
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val firstAttempt = executeSingleUpload(file, fileName, mimeType, resourceType, folder, onProgress)
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        val err = firstAttempt.exceptionOrNull()
        val shouldTryAutoFallback = resourceType == CloudinaryResourceType.VIDEO &&
            err is CloudinaryUploadException &&
            err.userMessage == FRIENDLY_GENERIC_ERROR
        if (shouldTryAutoFallback) {
            Log.i(TAG, "Retrying video upload via /auto/upload endpoint")
            onProgress(0.05f)
            return@withContext executeSingleUpload(
                file, fileName, mimeType, CloudinaryResourceType.AUTO, folder, onProgress
            )
        }
        firstAttempt
    }

    private suspend fun executeSingleUpload(
        file: File,
        fileName: String,
        mimeType: String,
        resourceType: CloudinaryResourceType,
        folder: String,
        onProgress: (Float) -> Unit
    ): Result<CloudinaryUploadResult> {
        if (!file.exists() || !file.canRead() || file.length() <= 0L) {
            return Result.failure(
                CloudinaryUploadException("تعذر قراءة الملف المختار — أعد المحاولة.")
            )
        }

        val endpoint = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/${resourceType.endpointSegment}/upload"
        val safeFileName = sanitizeFileName(fileName)
        val safeFolder = folder.replace(Regex("[^a-zA-Z0-9_/\\-]"), "_").take(120).ifBlank { "adi_os_chat" }
        val resolvedMediaType = mimeType.ifBlank { "application/octet-stream" }.toMediaTypeOrNull()

        val fileRequestBody = ProgressFileRequestBody(
            file = file,
            contentType = resolvedMediaType,
            onProgress = { fraction ->
                onProgress((fraction * 0.96f).coerceIn(0.01f, 0.96f))
            }
        )

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", UPLOAD_PRESET)
            .addFormDataPart("folder", safeFolder)
            .addFormDataPart("file", safeFileName, fileRequestBody)
            .build()

        val request = Request.Builder()
            .url(endpoint)
            .post(multipart)
            .build()

        val call = client.newCall(request)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!cont.isActive) return
                    val msg = when {
                        e is UnknownHostException -> FRIENDLY_NETWORK_ERROR
                        e is SocketTimeoutException || e is InterruptedIOException -> FRIENDLY_TIMEOUT_ERROR
                        e.message?.contains("timeout", ignoreCase = true) == true -> FRIENDLY_TIMEOUT_ERROR
                        e.message?.contains("canceled", ignoreCase = true) == true -> FRIENDLY_TIMEOUT_ERROR
                        else -> FRIENDLY_NETWORK_ERROR
                    }
                    Log.w(TAG, "Cloudinary upload failed (${resourceType.endpointSegment})", e)
                    cont.resume(Result.failure(CloudinaryUploadException(msg, e)))
                }

                override fun onResponse(call: Call, response: Response) {
                    if (!cont.isActive) {
                        response.close()
                        return
                    }
                    val result = try {
                        response.use { resp ->
                            val rawBody = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) {
                                val serverMsg = parseServerErrorMessage(rawBody)
                                Log.w(TAG, "Cloudinary HTTP ${resp.code} (${resourceType.endpointSegment}): $serverMsg")
                                return@use Result.failure(CloudinaryUploadException(mapFriendlyError(resp.code, serverMsg)))
                            }
                            val json = JSONObject(rawBody)
                            val secureUrl = json.optString("secure_url").trim()
                            if (!secureUrl.startsWith("https://", ignoreCase = true)) {
                                Log.w(TAG, "Cloudinary response missing secure_url: $rawBody")
                                return@use Result.failure(CloudinaryUploadException(FRIENDLY_GENERIC_ERROR))
                            }
                            val publicId = json.optString("public_id").trim()
                            val resType = json.optString("resource_type", resourceType.endpointSegment)
                            val uploadedBytes = json.optLong("bytes", file.length()).coerceAtLeast(0L)
                            val format = json.optString("format").trim()
                            val durationSec = json.optDouble("duration", 0.0).let { d ->
                                if (d.isFinite() && d > 0.0) d.toInt().coerceIn(0, 3600) else 0
                            }
                            onProgress(1f)
                            Result.success(
                                CloudinaryUploadResult(
                                    secureUrl = secureUrl,
                                    publicId = publicId,
                                    resourceType = resType,
                                    bytes = uploadedBytes,
                                    format = format,
                                    durationSec = durationSec
                                )
                            )
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Cloudinary response parse failed", e)
                        Result.failure(CloudinaryUploadException(FRIENDLY_GENERIC_ERROR, e))
                    }
                    if (cont.isActive) cont.resume(result)
                }
            })
        }
    }

    private fun parseServerErrorMessage(rawBody: String): String = runCatching {
        if (rawBody.isBlank()) return ""
        val json = JSONObject(rawBody)
        json.optJSONObject("error")?.optString("message").orEmpty()
    }.getOrDefault("")

    private fun mapFriendlyError(httpCode: Int, serverMessage: String): String {
        val lower = serverMessage.lowercase()
        return when {
            httpCode == 413 || lower.contains("too large") || lower.contains("maximum") || lower.contains("exceeds") ->
                FRIENDLY_TOO_LARGE_ERROR
            lower.contains("upload preset") || lower.contains("unsigned") || httpCode == 401 ->
                FRIENDLY_PRESET_ERROR
            httpCode >= 500 ->
                "الخادم مشغول حالياً — أعد المحاولة بعد لحظات."
            else -> FRIENDLY_GENERIC_ERROR
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val trimmed = raw.trim().ifBlank { "attachment.bin" }
        return trimmed.replace(Regex("[\\r\\n\"\\\\/:*?<>|]"), "_").take(140)
    }

    private class ProgressFileRequestBody(
        private val file: File,
        private val contentType: MediaType?,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType? = contentType

        override fun contentLength(): Long = file.length()

        override fun isOneShot(): Boolean = true

        override fun writeTo(sink: BufferedSink) {
            val total = file.length().coerceAtLeast(1L)
            var uploaded = 0L
            var lastReportedPct = -1
            file.source().use { source ->
                val buffer = okio.Buffer()
                var read = source.read(buffer, 16_384L)
                while (read != -1L) {
                    sink.write(buffer, read)
                    uploaded += read
                    val pct = ((uploaded * 100L) / total).toInt().coerceIn(0, 100)
                    if (pct != lastReportedPct && (pct - lastReportedPct >= 2 || pct == 100)) {
                        lastReportedPct = pct
                        onProgress(uploaded.toFloat() / total.toFloat())
                    }
                    read = source.read(buffer, 16_384L)
                }
            }
        }
    }
}
