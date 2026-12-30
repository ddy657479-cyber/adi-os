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
import java.util.Locale

object ConnectQrHelper {
    private val usernameRegex = Regex("^[a-z0-9_]{3,20}$")
    private val bidiControlRegex = Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]")

    /**
     * Removes invisible BiDi control characters (LRM/RLM/LRI/PDI, etc.)
     * so pasted or copied usernames never carry hidden marks.
     */
    fun stripBidiControls(raw: String?): String =
        raw.orEmpty().replace(bidiControlRegex, "")

    /**
     * Returns the bare lowercase username without surrounding whitespace,
     * leading/trailing '@' symbols, or invisible BiDi marks.
     */
    fun cleanUsernameForDisplay(raw: String?): String =
        stripBidiControls(raw)
            .trim()
            .trim('@')
            .lowercase(Locale.ROOT)

    /**
     * Formats a username cleanly for standalone LTR display and clipboard copying: "@username".
     * Returns empty string when blank. Never emits trailing '@' or invisible control chars.
     */
    fun formatUsername(raw: String?): String {
        val clean = cleanUsernameForDisplay(raw)
        return if (clean.isNotEmpty()) "@$clean" else ""
    }

    /**
     * Wraps "@username" in Unicode LTR Isolate marks (U+2066 / U+2069) for embedding
     * inside mixed Arabic RTL sentences (toasts, validation hints, errors) so BiDi never
     * moves '@' to the right side of the username.
     */
    fun formatUsernameLtrInRtl(raw: String?): String {
        val formatted = formatUsername(raw)
        return if (formatted.isNotEmpty()) "\u2066$formatted\u2069" else ""
    }

    /**
     * Strips invisible BiDi marks, leading '@' and surrounding whitespace and lowercases with Locale.ROOT.
     * Does NOT delete invalid characters inside the name so validation can accurately inform the user.
     */
    fun canonicalizeUsername(raw: String?): String =
        stripBidiControls(raw)
            .trim()
            .trimStart('@')
            .lowercase(Locale.ROOT)

    /**
     * Keeps typing responsive in text fields: strips BiDi marks and leading '@',
     * rejects newlines/tabs, lowercases ASCII letters, and caps at 20 characters
     * without swallowing Arabic/symbols so the user immediately sees why a character isn't allowed.
     */
    fun sanitizeUsernameInput(raw: String): String =
        stripBidiControls(raw)
            .replace("\n", "")
            .replace("\r", "")
            .replace("\t", "")
            .trimStart('@')
            .lowercase(Locale.ROOT)
            .take(20)

    /**
     * Best-effort normalized username strictly matching ^[a-z0-9_]{3,20}$ (or empty).
     * Never silently strips bad characters inside an otherwise invalid name.
     */
    fun normalizeUsername(raw: String?): String {
        val candidate = canonicalizeUsername(raw)
        return if (usernameRegex.matches(candidate)) candidate else ""
    }

    fun validateUsernameError(raw: String?, allowEmpty: Boolean = false): String? {
        val candidate = canonicalizeUsername(raw)
        if (candidate.isEmpty()) {
            return if (allowEmpty) null else "اسم المستخدم إلزامي (3 إلى 20 حرفاً، مثال: ali_adi)."
        }
        if (candidate.length < 3) {
            return "اسم المستخدم يجب أن يكون 3 أحرف على الأقل."
        }
        if (candidate.length > 20) {
            return "اسم المستخدم يجب ألا يتجاوز 20 حرفاً."
        }
        if (candidate.any { it.isWhitespace() }) {
            return "لا يمكن استخدام مسافات في اسم المستخدم. استخدم (_) بدلاً منها."
        }
        if (!usernameRegex.matches(candidate)) {
            return "مسموح فقط بالأحرف الإنجليزية الصغيرة (a-z) والأرقام (0-9) والشرطة السفلية (_)."
        }
        return null
    }

    fun isValidUsername(raw: String?): Boolean =
        usernameRegex.matches(canonicalizeUsername(raw))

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
                val u = canonicalizeUsername(
                    text.substringAfterLast("user/").substringBefore("?").substringBefore("/")
                )
                if (usernameRegex.matches(u)) "USERNAME" to u else null
            }
            text.startsWith("@") -> {
                val u = canonicalizeUsername(text)
                if (usernameRegex.matches(u)) "USERNAME" to u else null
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
