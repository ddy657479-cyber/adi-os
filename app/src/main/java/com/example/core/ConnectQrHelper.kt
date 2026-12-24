package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ConnectQrHelper {
    private val usernameRegex = Regex("^[a-z0-9_]{3,24}$")

    fun normalizeUsername(raw: String?): String =
        raw.orEmpty()
            .trim()
            .removePrefix("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "")
            .take(24)

    fun isValidUsername(raw: String?): Boolean =
        usernameRegex.matches(normalizeUsername(raw))

    fun buildUserQrPayload(username: String, inviteCode: String): String {
        val cleanUser = normalizeUsername(username)
        return if (cleanUser.length >= 3) {
            "adiconnect://user/$cleanUser"
        } else {
            ConnectNotificationHelper.buildInviteLink(inviteCode)
        }
    }

    fun parseQrTarget(raw: String?): Pair<String, String>? {
        val text = raw.orEmpty().trim()
        if (text.isEmpty()) return null
        return when {
            text.contains("user/", ignoreCase = true) -> {
                val u = normalizeUsername(text.substringAfterLast("user/").substringBefore("?").substringBefore("/"))
                if (u.length >= 3) "USERNAME" to u else null
            }
            text.startsWith("@") -> {
                val u = normalizeUsername(text)
                if (u.length >= 3) "USERNAME" to u else null
            }
            else -> {
                val code = ConnectNotificationHelper.extractInviteCode(text)
                if (code.length >= 6) "INVITE" to code else null
            }
        }
    }

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        fgColor: Int = Color.parseColor("#10B981"),
        bgColor: Int = Color.parseColor("#060B0E")
    ): Bitmap? = runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                bitmap.setPixel(x, y, if (matrix.get(x, y)) fgColor else bgColor)
            }
        }
        bitmap
    }.getOrNull()

    suspend fun decodeQrFromImage(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: error("تعذر قراءة صورة QR.")
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()

            val source = RGBLuminanceSource(width, height, pixels)
            val binary = BinaryBitmap(HybridBinarizer(source))
            val result = QRCodeReader().decode(binary)
            result.text?.takeIf { it.isNotBlank() } ?: error("لم يتم العثور على رمز QR واضح في الصورة.")
        }
    }
}
