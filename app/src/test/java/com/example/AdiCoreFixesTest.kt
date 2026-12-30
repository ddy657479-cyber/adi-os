package com.example

import com.example.core.ConnectQrHelper
import com.example.data.AppLimitsConfig
import com.example.data.ConnectProfile
import com.example.data.DailyUsage
import com.example.data.UsageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdiCoreFixesTest {

    @Test
    fun username_format_never_has_trailing_at_or_invisible_bidi() {
        assertEquals("@ahmad", ConnectQrHelper.formatUsername("ahmad"))
        assertEquals("@ahmad", ConnectQrHelper.formatUsername("@ahmad"))
        assertEquals("@ahmad", ConnectQrHelper.formatUsername("ahmad@"))
        assertEquals("@ahmad", ConnectQrHelper.formatUsername("@ahmad@"))
        assertEquals("@ahmad", ConnectQrHelper.formatUsername("\u200E@AHMAD@\u200F"))
        assertEquals("@ahmad", ConnectQrHelper.formatUsername("\u2066@ahmad\u2069"))
        assertEquals("", ConnectQrHelper.formatUsername("   "))
        assertEquals("", ConnectQrHelper.formatUsername("@@"))
    }

    @Test
    fun username_rtl_sentence_wraps_with_ltr_isolate_marks() {
        assertEquals("\u2066@ali_adi\u2069", ConnectQrHelper.formatUsernameLtrInRtl("ali_adi"))
        assertEquals("\u2066@ali_adi\u2069", ConnectQrHelper.formatUsernameLtrInRtl("@ali_adi@"))
    }

    @Test
    fun connectProfile_handleDisplay_is_clean_and_not_auto_verified() {
        val profile = ConnectProfile(
            userId = "u1",
            displayName = "Ali",
            codename = "ADI-123",
            username = "\u200E@ali_adi@"
        )
        assertEquals("@ali_adi", profile.handleDisplay)
        assertFalse(profile.isVerified)
        assertFalse(profile.handleDisplay.contains('\u200E'))
        assertFalse(profile.handleDisplay.endsWith("@"))

        val noUsername = ConnectProfile(userId = "u2", codename = "ADI-999", username = "")
        assertEquals("ADI-999", noUsername.handleDisplay)
    }

    @Test
    fun username_search_cleaning_handles_pasted_variants() {
        assertEquals("ali_adi", ConnectQrHelper.cleanUsernameForDisplay("@ali_adi@"))
        assertEquals("ali_adi", ConnectQrHelper.cleanUsernameForDisplay("\u200E@ALI_ADI"))
        assertEquals("ali_adi", ConnectQrHelper.sanitizeUsernameInput("\u2066@Ali_Adi"))
    }

    @Test
    fun quota_remaining_threshold_shows_only_at_10_or_less() {
        val limits = AppLimitsConfig(messages = 200)
        val usageNormal = DailyUsage(messages = 6) // 194 remaining
        val remNormal = usageNormal.remainingFor(UsageKind.MESSAGES, limits, isVip = false)
        assertEquals(194, remNormal)
        assertFalse(remNormal <= 10)

        val usageAt11 = DailyUsage(messages = 189) // 11 remaining
        val rem11 = usageAt11.remainingFor(UsageKind.MESSAGES, limits, isVip = false)
        assertEquals(11, rem11)
        assertFalse(rem11 <= 10)

        val usageAt10 = DailyUsage(messages = 190) // 10 remaining
        val rem10 = usageAt10.remainingFor(UsageKind.MESSAGES, limits, isVip = false)
        assertEquals(10, rem10)
        assertTrue(rem10 <= 10)

        val usageZero = DailyUsage(messages = 200) // 0 remaining
        val rem0 = usageZero.remainingFor(UsageKind.MESSAGES, limits, isVip = false)
        assertEquals(0, rem0)
        assertTrue(rem0 <= 10)
    }
}
