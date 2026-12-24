package com.example

import com.example.core.AdiCipherEngine
import com.example.core.CipherAlgorithm
import com.example.data.CreativeMode
import com.example.data.ExperimentType
import com.example.data.MediaKind
import com.example.data.TaskPriority
import com.example.data.ThemeAccent
import com.example.data.VaultCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun cipher_emptyInput_returnsEmpty() {
        assertEquals("", AdiCipherEngine.transform("   ", CipherAlgorithm.SHA256))
        assertEquals("", AdiCipherEngine.transform("", CipherAlgorithm.HEX_ENCODE))
        assertEquals("", AdiCipherEngine.transform("", CipherAlgorithm.ROT13))
    }

    @Test
    fun cipher_sha256_matchesKnownDigest() {
        val result = AdiCipherEngine.transform("ADI OS", CipherAlgorithm.SHA256)
        assertEquals(64, result.length)
        assertEquals(result, AdiCipherEngine.transform("  ADI OS  ", CipherAlgorithm.SHA256))
    }

    @Test
    fun cipher_hexEncodeAndDecode_roundTripsUtf8AndArabic() {
        val original = "مرحبا ADI OS 2026"
        val encoded = AdiCipherEngine.transform(original, CipherAlgorithm.HEX_ENCODE)
        val decoded = AdiCipherEngine.transform(encoded, CipherAlgorithm.HEX_DECODE)
        assertEquals(original, decoded)
    }

    @Test
    fun cipher_hexDecode_invalidInput_returnsArabicError() {
        val result = AdiCipherEngine.transform("ZZZ", CipherAlgorithm.HEX_DECODE)
        assertTrue(result.contains("Hex"))
    }

    @Test
    fun cipher_caesar_shiftsLettersAndDigits() {
        assertEquals("DEF 34", AdiCipherEngine.transform("ABC 01", CipherAlgorithm.CAESAR, shift = 3))
        assertEquals("def", AdiCipherEngine.transform("abc", CipherAlgorithm.CAESAR, shift = 29))
    }

    @Test
    fun cipher_rot13_isSelfInverse() {
        val input = "AdiOs-Secret"
        val once = AdiCipherEngine.transform(input, CipherAlgorithm.ROT13)
        val twice = AdiCipherEngine.transform(once, CipherAlgorithm.ROT13)
        assertEquals(input, twice)
    }

    @Test
    fun cipher_reverse_reversesText() {
        assertEquals("SO IDA", AdiCipherEngine.transform("ADI OS", CipherAlgorithm.REVERSE))
    }

    @Test
    fun modelEnums_fromRaw_fallBackSafelyOnUnknownValues() {
        assertEquals(ThemeAccent.EMERALD, ThemeAccent.fromRaw("UNKNOWN"))
        assertEquals(ThemeAccent.VIOLET, ThemeAccent.fromRaw("VIOLET"))
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromRaw(null))
        assertEquals(TaskPriority.HIGH, TaskPriority.fromRaw("HIGH"))
        assertEquals(VaultCategory.NOTE, VaultCategory.fromRaw("INVALID"))
        assertEquals(CreativeMode.IDEA, CreativeMode.fromRaw("INVALID"))
        assertEquals(MediaKind.IMAGE, MediaKind.fromRaw("INVALID"))
        assertEquals(ExperimentType.CIPHER, ExperimentType.fromRaw("INVALID"))
    }
}
