package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ConnectMediaHelper {
    private const val MAX_AVATAR_BYTES = 30_000
    private const val MAX_WALLPAPER_PX = 1440

    suspend fun saveRoomWallpaper(context: Context, roomId: String, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeId = roomId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
                val dir = File(context.filesDir, "connect_themes").apply { mkdirs() }
                val dest = File(dir, "wp_${safeId}_${System.currentTimeMillis()}.jpg")

                // Delete previous wallpaper files for this room
                dir.listFiles()?.filter { it.name.startsWith("wp_${safeId}_") }?.forEach {
                    runCatching { it.delete() }
                }

                val bitmap = decodeScaledBitmap(context, sourceUri, MAX_WALLPAPER_PX)
                    ?: error("تعذر قراءة الصورة المختارة.")
                FileOutputStream(dest).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                }
                bitmap.recycle()
                dest.absolutePath
            }
        }

    suspend fun encodeAvatarToDataUri(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val scaled = decodeScaledBitmap(context, sourceUri, 192)
                    ?: error("تعذر قراءة الصورة المختارة.")
                var quality = 78
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    bytes = out.toByteArray()
                    quality -= 12
                } while (bytes.size > MAX_AVATAR_BYTES && quality >= 24)
                scaled.recycle()

                require(bytes.size <= MAX_AVATAR_BYTES) { "حجم الصورة كبير؛ اختر صورة أبسط." }
                "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }

    fun decodeDataUriBitmap(photoUrl: String): Bitmap? {
        if (!photoUrl.startsWith("data:image/")) return null
        return runCatching {
            val base64 = photoUrl.substringAfter("base64,", "")
            if (base64.isBlank()) return null
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null

        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val width = raw.width
        val height = raw.height
        val largest = maxOf(width, height)
        return if (largest > maxDim) {
            val ratio = maxDim.toFloat() / largest.toFloat()
            val targetW = (width * ratio).toInt().coerceAtLeast(1)
            val targetH = (height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, targetW, targetH, true).also {
                if (it != raw) raw.recycle()
            }
        } else {
            raw
        }
    }
}
