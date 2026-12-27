package com.example.core

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

object ConnectDownloadHelper {

    fun enqueueDownloadUrl(
        context: Context,
        httpsUrl: String,
        fileName: String,
        mimeType: String = ""
    ): Boolean {
        if (!httpsUrl.startsWith("https://", ignoreCase = true)) {
            Toast.makeText(context, "رابط التنزيل غير صالح.", Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            val safeName = sanitizeName(fileName.ifBlank { "adi_media_${System.currentTimeMillis()}" })
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(httpsUrl)).apply {
                setTitle(safeName)
                setDescription("جاري التنزيل من ADI CONNECT...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
                if (mimeType.isNotBlank()) setMimeType(mimeType)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }
            dm.enqueue(req)
            Toast.makeText(context, "بدأ التنزيل في مجلد التنزيلات.", Toast.LENGTH_SHORT).show()
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(httpsUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            false
        }
    }

    suspend fun saveImageToGallery(
        context: Context,
        sourceUri: Uri,
        fileNameHint: String = "adi_image_${System.currentTimeMillis()}.jpg"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = sanitizeName(fileNameHint).let {
                if (it.contains('.')) it else "$it.jpg"
            }
            val mime = when (rawName.substringAfterLast('.', "jpg").lowercase()) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }

            val scheme = sourceUri.scheme.orEmpty().lowercase()
            val inputStream: InputStream = when {
                scheme == "https" || scheme == "http" -> {
                    val conn = (URL(sourceUri.toString()).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 25_000
                        instanceFollowRedirects = true
                    }
                    if (conn.responseCode !in 200..299) {
                        error("تعذر تحميل الصورة من الرابط.")
                    }
                    conn.inputStream
                }
                scheme == "file" -> FileInputStream(File(sourceUri.path ?: error("مسار غير صالح.")))
                else -> context.contentResolver.openInputStream(sourceUri) ?: error("تعذر قراءة الصورة.")
            }

            inputStream.use { input ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, rawName)
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ADI_CONNECT")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("تعذر الحفظ في المعرض.")
                    try {
                        resolver.openOutputStream(outUri)?.use { out ->
                            input.copyTo(out)
                        } ?: error("تعذر فتح ملف الحفظ.")
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(outUri, values, null, null)
                    } catch (e: Exception) {
                        runCatching { resolver.delete(outUri, null, null) }
                        throw e
                    }
                } else {
                    val dir = File(
                        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                        "ADI_CONNECT"
                    ).apply { mkdirs() }
                    val target = File(dir, rawName)
                    target.outputStream().use { out -> input.copyTo(out) }
                }
            }
            "تم حفظ الصورة في المعرض."
        }
    }

    suspend fun saveLocalFileToDownloads(
        context: Context,
        file: File,
        fileName: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeName(fileName.ifBlank { file.name })
            val safeMime = mimeType.ifBlank { "application/octet-stream" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, safeMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/ADI_CONNECT")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("تعذر حفظ الملف.")
                try {
                    FileInputStream(file).use { input ->
                        resolver.openOutputStream(outUri)?.use { out -> input.copyTo(out) }
                            ?: error("تعذر كتابة الملف.")
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(outUri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(outUri, null, null) }
                    throw e
                }
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "ADI_CONNECT"
                ).apply { mkdirs() }
                file.copyTo(File(dir, safeName), overwrite = true)
            }
            "تم حفظ الملف في التنزيلات."
        }
    }

    fun shareExternal(context: Context, text: String, localFile: File? = null, mimeType: String = "text/plain") {
        runCatching {
            val intent = if (localFile != null && localFile.exists()) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uri)
                    if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
            }
            context.startActivity(Intent.createChooser(intent, "مشاركة"))
        }.onFailure {
            Toast.makeText(context, "تعذر فتح قائمة المشاركة.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sanitizeName(raw: String): String =
        raw.trim().replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(100)
            .ifBlank { "adi_file_${System.currentTimeMillis()}" }
}
