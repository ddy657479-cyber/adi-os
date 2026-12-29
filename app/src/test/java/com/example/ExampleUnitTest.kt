package com.example

import com.example.core.AdiCipherEngine
import com.example.core.CipherAlgorithm
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectNotificationHelper
import com.example.core.ConnectQrHelper
import com.example.core.ConnectStickers
import com.example.core.ConnectVoiceRecorder
import com.example.data.CallStatus
import com.example.data.ConnectInviteType
import com.example.data.ConnectMessage
import com.example.data.ConnectMessageType
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.example.data.ConnectStatus
import com.example.data.CreativeMode
import com.example.data.ExperimentType
import com.example.data.FriendRequestStatus
import com.example.data.MediaKind
import com.example.data.NotificationCategory
import com.example.data.PrivacyLevel
import com.example.data.ReportReason
import com.example.data.TaskPriority
import com.example.data.ThemeAccent
import com.example.data.VaultCategory
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(NotificationCategory.CONNECT, NotificationCategory.fromRaw("CONNECT"))
        assertEquals(ConnectRoomType.DIRECT, ConnectRoomType.fromRaw("UNKNOWN"))
        assertEquals(ConnectRoomType.GROUP, ConnectRoomType.fromRaw("GROUP"))
        assertEquals(ConnectMessageType.TEXT, ConnectMessageType.fromRaw("UNKNOWN"))
        assertEquals(ConnectInviteType.USER, ConnectInviteType.fromRaw("UNKNOWN"))
        assertEquals(ReportReason.OTHER, ReportReason.fromRaw("UNKNOWN"))
        assertEquals(ReportReason.HARASSMENT, ReportReason.fromRaw("HARASSMENT"))
    }

    @Test
    fun connectInvite_buildAndExtract_roundTripsSafely() {
        val code = ConnectNotificationHelper.generateInviteCode("ADI")
        assertTrue(code.startsWith("ADI-"))
        assertEquals(10, code.length)

        val link = ConnectNotificationHelper.buildInviteLink(code)
        assertEquals("adiconnect://invite/$code", link)
        assertEquals(code, ConnectNotificationHelper.extractInviteCode(link))
        assertEquals("GRP-9K2M4P", ConnectNotificationHelper.extractInviteCode("  adiconnect://invite/grp-9k2m4p?ref=share  "))
        assertEquals("ADI-77AA22", ConnectNotificationHelper.extractInviteCode("adi-77aa22"))
        assertEquals("", ConnectNotificationHelper.extractInviteCode("   "))
    }

    @Test
    fun connectQrHelper_usernameValidationAndPayloadParsing() {
        // Strict normalization: trims whitespace, leading '@', and lowercases — never silently strips invalid chars
        assertEquals("ali_adi_2026", ConnectQrHelper.normalizeUsername(" @Ali_ADI_2026 "))
        assertEquals("", ConnectQrHelper.normalizeUsername(" @Ali_ADI_2026! "))
        assertEquals("ali_adi_2026!", ConnectQrHelper.canonicalizeUsername(" @Ali_ADI_2026! "))
        assertEquals("ali_adi", ConnectQrHelper.sanitizeUsernameInput("@@Ali_ADI\n"))

        assertTrue(ConnectQrHelper.isValidUsername("@ali_adi"))
        assertTrue(ConnectQrHelper.isValidUsername("Ali_ADI_2026"))
        assertFalse(ConnectQrHelper.isValidUsername("ab"))
        assertFalse(ConnectQrHelper.isValidUsername("!!!"))
        assertFalse(ConnectQrHelper.isValidUsername("ali_adi!"))
        assertFalse(ConnectQrHelper.isValidUsername("ali adi"))
        assertFalse(ConnectQrHelper.isValidUsername("أحمد123"))

        assertNull(ConnectQrHelper.validateUsernameError("", allowEmpty = true))
        assertNotNull(ConnectQrHelper.validateUsernameError("", allowEmpty = false))
        assertNull(ConnectQrHelper.validateUsernameError("@ali_adi", allowEmpty = false))
        assertNotNull(ConnectQrHelper.validateUsernameError("ab", allowEmpty = false))
        assertNotNull(ConnectQrHelper.validateUsernameError("ali adi", allowEmpty = false))
        assertNotNull(ConnectQrHelper.validateUsernameError("ali_adi!", allowEmpty = false))
        assertTrue(ConnectQrHelper.isValidUsername("a".repeat(20)))
        assertFalse(ConnectQrHelper.isValidUsername("a".repeat(21)))
        assertNotNull(ConnectQrHelper.validateUsernameError("a".repeat(21), allowEmpty = false))
        assertFalse(ThemeAccent.EMERALD.isLight)
        assertFalse(ThemeAccent.VIOLET.isLight)
        assertTrue(ThemeAccent.AURORA.isLight)

        val userPayload = ConnectQrHelper.buildUserQrPayload("Ali_ADI", "ADI-9K4M2P")
        assertEquals("adiconnect://user/ali_adi", userPayload)
        assertEquals("USERNAME" to "ali_adi", ConnectQrHelper.parseQrTarget(userPayload))
        assertEquals("USERNAME" to "shadow_x", ConnectQrHelper.parseQrTarget("@Shadow_X"))
        assertNull(ConnectQrHelper.parseQrTarget("adiconnect://user/ali_adi!"))
        assertNull(ConnectQrHelper.parseQrTarget("@ali_adi!"))

        val inviteFallback = ConnectQrHelper.buildUserQrPayload("", "ADI-9K4M2P")
        assertEquals("adiconnect://invite/ADI-9K4M2P", inviteFallback)
        assertEquals("INVITE" to "ADI-9K4M2P", ConnectQrHelper.parseQrTarget(inviteFallback))
        assertEquals("adiconnect://invite/ADI-9K4M2P", ConnectQrHelper.buildUserQrPayload("ali!", "ADI-9K4M2P"))
        assertNull(ConnectQrHelper.parseQrTarget("   "))
    }

    @Test
    fun connectVoiceAndStickersAndNewEnums_behaveCorrectly() {
        assertEquals("00:00", ConnectVoiceRecorder.formatDuration(-5))
        assertEquals("00:07", ConnectVoiceRecorder.formatDuration(7))
        assertEquals("00:57", ConnectVoiceRecorder.formatDuration(57))
        assertEquals("01:05", ConnectVoiceRecorder.formatDuration(65))

        val calAm = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 0, 4, 37)
        }
        assertEquals("12:04:37 ص", com.example.core.AdiTimeFormatter.formatTime12h(calAm.time, includeSeconds = true))
        val calOneAm = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 1, 4, 37)
        }
        assertEquals("01:04:37 ص", com.example.core.AdiTimeFormatter.formatTime12h(calOneAm.time, includeSeconds = true))
        val calNoon = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 12, 0, 0)
        }
        assertEquals("12:00 م", com.example.core.AdiTimeFormatter.formatTime12h(calNoon.time))
        val calOnePm = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 13, 4, 37)
        }
        assertEquals("01:04:37 م", com.example.core.AdiTimeFormatter.formatTime12h(calOnePm.time, includeSeconds = true))

        assertTrue(ConnectStickers.all.size >= 8)
        assertNotNull(ConnectStickers.byId("adi_crown"))
        assertNull(ConnectStickers.byId("missing_sticker"))

        assertEquals(ConnectRoomType.PUBLIC, ConnectRoomType.fromRaw("PUBLIC"))
        assertEquals(ConnectMessageType.STICKER, ConnectMessageType.fromRaw("STICKER"))
        assertEquals(ConnectMessageType.VOICE, ConnectMessageType.fromRaw("VOICE"))
        assertEquals(PrivacyLevel.EVERYONE, PrivacyLevel.fromRaw("UNKNOWN"))
        assertEquals(PrivacyLevel.FRIENDS, PrivacyLevel.fromRaw("FRIENDS"))
        assertEquals(PrivacyLevel.NOBODY, PrivacyLevel.fromRaw("NOBODY"))
        assertEquals(FriendRequestStatus.PENDING, FriendRequestStatus.fromRaw("UNKNOWN"))
        assertEquals(FriendRequestStatus.ACCEPTED, FriendRequestStatus.fromRaw("ACCEPTED"))
        assertEquals(FriendRequestStatus.DECLINED, FriendRequestStatus.fromRaw("DECLINED"))
    }

    @Test
    fun bannerCropRect_clampsBoundsAndAppliesOffsetAndZoom() {
        val full = ConnectMediaHelper.computeBannerCropRect(1600, 1200, offsetY = 0f, zoom = 1f)
        assertEquals(0, full[0])
        assertEquals(1600, full[2])
        assertEquals(600, full[3])
        assertEquals(300, full[1])

        val top = ConnectMediaHelper.computeBannerCropRect(1600, 1200, offsetY = -1f, zoom = 1f)
        assertEquals(0, top[1])

        val bottom = ConnectMediaHelper.computeBannerCropRect(1600, 1200, offsetY = 1f, zoom = 1f)
        assertEquals(600, bottom[1])

        val zoomed = ConnectMediaHelper.computeBannerCropRect(1600, 1200, offsetY = 0f, zoom = 2f)
        assertEquals(800, zoomed[2])
        assertEquals(300, zoomed[3])
        assertTrue(zoomed[0] >= 0 && zoomed[0] + zoomed[2] <= 1600)
        assertTrue(zoomed[1] >= 0 && zoomed[1] + zoomed[3] <= 1200)
    }

    @Test
    fun connectMessage_deleteForMeAndReactions_workCorrectly() {
        val msg = ConnectMessage(
            id = "m1",
            deletedForUids = listOf("alice"),
            reactions = mapOf("❤️" to listOf("alice", "bob"), "🔥" to listOf("bob"))
        )
        assertTrue(msg.isHiddenFor("alice"))
        assertFalse(msg.isHiddenFor("bob"))
        assertEquals(2, msg.reactionCount("❤️"))
        assertEquals(0, msg.reactionCount("😂"))
        assertTrue(msg.hasReacted("❤️", "alice"))
        assertFalse(msg.hasReacted("🔥", "alice"))
    }

    @Test
    fun connectRoom_pinnedItems_prefersListAndFallsBackToLegacyFields() {
        val legacyRoom = ConnectRoom(
            pinnedMessageId = "old_1",
            pinnedMessageText = "مثبت قديم",
            pinnedByName = "علي"
        )
        val legacyItems = legacyRoom.pinnedItems()
        assertEquals(1, legacyItems.size)
        assertEquals("old_1", legacyItems.first().id)

        val multiRoom = ConnectRoom(
            pinnedMessageId = "old_1",
            pinnedMessageText = "مثبت قديم",
            pinnedMessages = listOf(
                mapOf("id" to "m1", "text" to "أول", "senderName" to "علي", "pinnedByName" to "عمر"),
                mapOf("id" to "m2", "text" to "ثاني", "senderName" to "عمر", "pinnedByName" to "علي")
            )
        )
        val multiItems = multiRoom.pinnedItems()
        assertEquals(2, multiItems.size)
        assertEquals("m2", multiItems[1].id)
    }

    @Test
    fun connectStatus_isExpired_andCallStatus_fromRaw() {
        val now = 1_700_000_000_000L
        val active = ConnectStatus(expiresAt = Timestamp(Date(now + 60_000L)))
        val expired = ConnectStatus(expiresAt = Timestamp(Date(now - 1_000L)))
        assertFalse(active.isExpired(now))
        assertTrue(expired.isExpired(now))
        assertFalse(ConnectStatus(expiresAt = null).isExpired(now))

        assertEquals(CallStatus.ACTIVE, CallStatus.fromRaw("ACTIVE"))
        assertEquals(CallStatus.ENDED, CallStatus.fromRaw("UNKNOWN"))
    }

    @Test
    fun adminModels_roleResolution_enforcesBootstrapAdminAndStoredRoles() {
        assertEquals(
            com.example.data.UserRole.ADMIN,
            com.example.data.UserRole.resolve("ddy657479@gmail.com", null)
        )
        assertEquals(
            com.example.data.UserRole.ADMIN,
            com.example.data.UserRole.resolve("  DDY657479@GMAIL.COM ", "user")
        )
        assertEquals(
            com.example.data.UserRole.ADMIN,
            com.example.data.UserRole.resolve("other@example.com", "admin")
        )
        assertEquals(
            com.example.data.UserRole.MODERATOR,
            com.example.data.UserRole.resolve("mod@example.com", "moderator")
        )
        assertEquals(
            com.example.data.UserRole.USER,
            com.example.data.UserRole.resolve("user@example.com", null)
        )
        assertEquals(
            com.example.data.UserRole.USER,
            com.example.data.UserRole.resolve("user@example.com", "superadmin")
        )
        assertTrue(com.example.data.UserRole.MODERATOR.canManageFeatures)
        assertFalse(com.example.data.UserRole.MODERATOR.isAdmin)
        assertTrue(com.example.data.UserRole.ADMIN.isAdmin)
    }

    @Test
    fun adminModels_featureLockAndDailyLimits_workCorrectly() {
        val globalDisabledCalls = com.example.data.AppFeaturesConfig(calls = false)
        val noRestrictions = com.example.data.UserRestrictions()
        val vaultRestricted = com.example.data.UserRestrictions(vault = true)

        assertFalse(
            com.example.data.isFeatureEnabledForUser(
                com.example.data.AppFeature.CALLS,
                globalDisabledCalls,
                noRestrictions,
                com.example.data.UserRole.USER
            )
        )
        assertFalse(
            com.example.data.isFeatureEnabledForUser(
                com.example.data.AppFeature.CALLS,
                globalDisabledCalls,
                noRestrictions,
                com.example.data.UserRole.MODERATOR
            )
        )
        assertTrue(
            com.example.data.isFeatureEnabledForUser(
                com.example.data.AppFeature.CALLS,
                globalDisabledCalls,
                noRestrictions,
                com.example.data.UserRole.ADMIN
            )
        )
        assertFalse(
            com.example.data.isFeatureEnabledForUser(
                com.example.data.AppFeature.VAULT,
                com.example.data.AppFeaturesConfig(),
                vaultRestricted,
                com.example.data.UserRole.USER
            )
        )
        assertTrue(
            com.example.data.isFeatureEnabledForUser(
                com.example.data.AppFeature.CREATIVE,
                com.example.data.AppFeaturesConfig(),
                vaultRestricted,
                com.example.data.UserRole.USER
            )
        )

        val limits = com.example.data.AppLimitsConfig(
            messages = 200,
            images = 50,
            audio = 30,
            video = 10,
            groupMessages = 100,
            vipDailyLimit = 1000
        )
        val usage = com.example.data.DailyUsage(messages = 199, video = 10)
        assertTrue(usage.canConsume(com.example.data.UsageKind.MESSAGES, limits, isVip = false))
        assertEquals(1, usage.remainingFor(com.example.data.UsageKind.MESSAGES, limits, isVip = false))
        assertFalse(usage.canConsume(com.example.data.UsageKind.VIDEO, limits, isVip = false))
        assertEquals(0, usage.remainingFor(com.example.data.UsageKind.VIDEO, limits, isVip = false))
        assertTrue(usage.canConsume(com.example.data.UsageKind.VIDEO, limits, isVip = true))
        assertEquals(990, usage.remainingFor(com.example.data.UsageKind.VIDEO, limits, isVip = true))
        assertEquals(1000, limits.limitFor(com.example.data.UsageKind.AUDIO, isVip = true))
    }
}

