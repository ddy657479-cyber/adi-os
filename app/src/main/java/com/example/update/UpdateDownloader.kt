package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

data class DownloadProgress(
    val percent: Int?,
    val downloadedBytes: Long,
    val totalBytes: Long
)

sealed interface DownloadResult {
    data class Success(val file: File) : DownloadResult
    data class Failure(val message: String) : DownloadResult
    data object Cancelled : DownloadResult
}

/**
 * Downloads release APKs via Android's official [DownloadManager] into app-specific
 * external files storage (`Download/updates/`) so zero broad storage permissions are required.
 */
class UpdateDownloader(private val context: Context) {
    private val appContext = context.applicationContext
    private val downloadManager =
        appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    @Volatile
    private var activeDownloadId: Long = -1L

    suspend fun download(
        info: UpdateInfo,
        onProgress: (DownloadProgress) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val url = info.downloadUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            return@withContext DownloadResult.Failure("رابط تحميل التحديث غير آمن (يجب استخدام HTTPS).")
        }

        val manager = downloadManager
            ?: return@withContext DownloadResult.Failure("خدمة التنزيل غير متاحة على هذا الجهاز.")

        val updatesDir = getUpdatesDirectory(appContext)
            ?: return@withContext DownloadResult.Failure("تعذر الوصول إلى مساحة التخزين المؤقتة للتنزيل.")

        cleanupOldApks(updatesDir)

        val fileName = "adi-os-update-v${info.latestVersionCode}.apk"
        val targetFile = File(updatesDir, fileName)
        if (targetFile.exists()) {
            runCatching { targetFile.delete() }
        }

        val request = try {
            DownloadManager.Request(Uri.parse(url))
                .setTitle("تحديث ADI OS v${info.latestVersionName}")
                .setDescription("جارٍ تنزيل الإصدار الجديد بأمان...")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_DOWNLOADS,
                    "${UpdateConfig.UPDATES_SUBDIR}/$fileName"
                )
        } catch (_: Exception) {
            return@withContext DownloadResult.Failure("رابط تنزيل APK غير صالح.")
        }

        val downloadId = try {
            manager.enqueue(request)
        } catch (_: Exception) {
            return@withContext DownloadResult.Failure("تعذر بدء تنزيل التحديث. تحقق من الإنترنت والمساحة المتاحة.")
        }
        activeDownloadId = downloadId

        try {
            val query = DownloadManager.Query().setFilterById(downloadId)
            while (true) {
                currentCoroutineContext().ensureActive()

                val cursor = try {
                    manager.query(query)
                } catch (_: Exception) {
                    null
                }

                if (cursor == null) {
                    return@withContext DownloadResult.Failure("انقطع التنزيل. يرجى إعادة المحاولة.")
                }

                val outcome: DownloadResult? = cursor.use { c ->
                    if (!c.moveToFirst()) {
                        return@use DownloadResult.Cancelled
                    }
                    val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val downloadedIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val reasonIdx = c.getColumnIndex(DownloadManager.COLUMN_REASON)

                    val status = if (statusIdx >= 0) c.getInt(statusIdx) else -1
                    val downloaded = if (downloadedIdx >= 0) c.getLong(downloadedIdx).coerceAtLeast(0L) else 0L
                    val total = if (totalIdx >= 0) c.getLong(totalIdx) else -1L
                    val percent = if (total > 0L) {
                        ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                    } else {
                        null
                    }

                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            onProgress(DownloadProgress(100, downloaded, total))
                            if (targetFile.exists() && targetFile.length() > 0L) {
                                DownloadResult.Success(targetFile)
                            } else {
                                DownloadResult.Failure("اكتمل التنزيل لكن تعذر العثور على ملف APK.")
                            }
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reason = if (reasonIdx >= 0) c.getInt(reasonIdx) else -1
                            DownloadResult.Failure(mapFailureReason(reason))
                        }
                        DownloadManager.STATUS_PAUSED,
                        DownloadManager.STATUS_PENDING,
                        DownloadManager.STATUS_RUNNING -> {
                            onProgress(DownloadProgress(percent, downloaded, total))
                            null
                        }
                        else -> null
                    }
                }

                if (outcome != null) {
                    return@withContext outcome
                }
                delay(350L)
            }
            @Suppress("UNREACHABLE_CODE")
            DownloadResult.Cancelled
        } catch (_: CancellationException) {
            cancel()
            DownloadResult.Cancelled
        } finally {
            if (activeDownloadId == downloadId) {
                activeDownloadId = -1L
            }
        }
    }

    fun cancel() {
        val id = activeDownloadId
        activeDownloadId = -1L
        if (id != -1L) {
            runCatching { downloadManager?.remove(id) }
        }
    }

    private fun mapFailureReason(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE ->
            "المساحة التخزينية غير كافية لتنزيل التحديث."
        DownloadManager.ERROR_FILE_ERROR ->
            "تعذر حفظ ملف التحديث على الجهاز."
        DownloadManager.ERROR_HTTP_DATA_ERROR,
        DownloadManager.ERROR_TOO_MANY_REDIRECTS ->
            "حدث خطأ في الاتصال أثناء تنزيل التحديث."
        DownloadManager.ERROR_CANNOT_RESUME ->
            "انقطع التنزيل وتعذر استكماله. حاول مرة أخرى."
        DownloadManager.ERROR_DEVICE_NOT_FOUND ->
            "وحدة التخزين غير متاحة حالياً."
        in 400..499 ->
            "تعذر الوصول إلى ملف APK في GitHub Releases ($reason)."
        in 500..599 ->
            "خادم التحديثات غير متاح مؤقتاً ($reason)."
        else ->
            "فشل تنزيل التحديث. تحقق من الاتصال بالإنترنت وأعد المحاولة."
    }

    companion object {
        fun getUpdatesDirectory(context: Context): File? {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
            val dir = File(base, UpdateConfig.UPDATES_SUBDIR)
            if (!dir.exists() && !dir.mkdirs()) return null
            return dir
        }

        fun cleanupOldApks(dir: File) {
            runCatching {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.startsWith("adi-os-update-") && file.name.endsWith(".apk")) {
                        file.delete()
                    }
                }
            }
        }
    }
}
