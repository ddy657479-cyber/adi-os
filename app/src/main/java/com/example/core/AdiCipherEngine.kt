package com.example.core

import android.util.Base64
import java.security.MessageDigest

enum class CipherAlgorithm(val labelAr: String) {
    BASE64_ENCODE("تشفير Base64"),
    BASE64_DECODE("فك Base64"),
    SHA256("بصمة SHA-256"),
    CAESAR("إزاحة قيصر"),
    REVERSE("عكس النص")
}

object AdiCipherEngine {
    fun transform(input: String, algorithm: CipherAlgorithm, shift: Int = 3): String {
        val text = input.trim()
        if (text.isEmpty()) return ""
        return when (algorithm) {
            CipherAlgorithm.BASE64_ENCODE -> {
                Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }
            CipherAlgorithm.BASE64_DECODE -> {
                try {
                    String(Base64.decode(text, Base64.DEFAULT), Charsets.UTF_8)
                } catch (_: Exception) {
                    "تنسيق Base64 غير صالح."
                }
            }
            CipherAlgorithm.SHA256 -> {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.toByteArray(Charsets.UTF_8))
                digest.joinToString("") { "%02x".format(it) }
            }
            CipherAlgorithm.CAESAR -> {
                val s = ((shift % 26) + 26) % 26
                buildString {
                    for (ch in text) {
                        when (ch) {
                            in 'a'..'z' -> append(('a' + (ch - 'a' + s) % 26))
                            in 'A'..'Z' -> append(('A' + (ch - 'A' + s) % 26))
                            in '0'..'9' -> append(('0' + (ch - '0' + shift.coerceAtLeast(0)) % 10))
                            else -> append(ch)
                        }
                    }
                }
            }
            CipherAlgorithm.REVERSE -> text.reversed()
        }
    }
}
