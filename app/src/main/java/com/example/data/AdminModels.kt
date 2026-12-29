package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val BOOTSTRAP_ADMIN_EMAIL = "ddy657479@gmail.com"
const val DEFAULT_MAX_USERS = 100

/**
 * RBAC roles stored strictly inside `admins/{uid}`.
 * Bootstrap admin email resolves to ADMIN and writes `role = "admin"` to `admins/{uid}`.
 */
enum class UserRole(val rawValue: String, val labelAr: String) {
    USER("user", "مستخدم"),
    MODERATOR("moderator", "مشرف"),
    ADMIN("admin", "أدمن");

    val canManageFeatures: Boolean get() = this == ADMIN || this == MODERATOR
    val isAdmin: Boolean get() = this == ADMIN

    companion object {
        fun fromRaw(raw: String?): UserRole {
            return when (raw?.trim()?.lowercase()) {
                "admin" -> ADMIN
                "moderator" -> MODERATOR
                else -> USER
            }
        }

        fun resolve(email: String?, storedRole: String?): UserRole {
            if (!email.isNullOrBlank() && email.trim().equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
                return ADMIN
            }
            return fromRaw(storedRole)
        }
    }
}

/**
 * Global remote feature switches stored at `app_config/features`.
 * Also used for per-user overrides in `users/{uid}/restrictions/features`.
 */
enum class AppFeature(val key: String, val labelAr: String) {
    CALLS("calls", "المكالمات"),
    VAULT("vault", "الخزنة الرقمية"),
    LAB("lab", "المختبر السري"),
    CREATIVE("creative", "مختبر الإبداع"),
    GROUPS("groups", "المجموعات"),
    STORIES("stories", "الحالات"),
    FRIENDS("friends", "الأصدقاء"),
    VOICE_NOTES("voiceNotes", "الرسائل الصوتية"),
    MEDIA_UPLOAD("mediaUpload", "رفع الوسائط");

    companion object {
        fun fromKey(key: String): AppFeature? =
            entries.firstOrNull { it.key == key }
    }
}

@Keep
@IgnoreExtraProperties
data class AppFeaturesConfig(
    val calls: Boolean = true,
    val vault: Boolean = true,
    val lab: Boolean = true,
    val creative: Boolean = true,
    val groups: Boolean = true,
    val stories: Boolean = true,
    val friends: Boolean = true,
    val voiceNotes: Boolean = true,
    val mediaUpload: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isGloballyEnabled(feature: AppFeature): Boolean = when (feature) {
        AppFeature.CALLS -> calls
        AppFeature.VAULT -> vault
        AppFeature.LAB -> lab
        AppFeature.CREATIVE -> creative
        AppFeature.GROUPS -> groups
        AppFeature.STORIES -> stories
        AppFeature.FRIENDS -> friends
        AppFeature.VOICE_NOTES -> voiceNotes
        AppFeature.MEDIA_UPLOAD -> mediaUpload
    }

    fun withFeature(feature: AppFeature, enabled: Boolean): AppFeaturesConfig = when (feature) {
        AppFeature.CALLS -> copy(calls = enabled)
        AppFeature.VAULT -> copy(vault = enabled)
        AppFeature.LAB -> copy(lab = enabled)
        AppFeature.CREATIVE -> copy(creative = enabled)
        AppFeature.GROUPS -> copy(groups = enabled)
        AppFeature.STORIES -> copy(stories = enabled)
        AppFeature.FRIENDS -> copy(friends = enabled)
        AppFeature.VOICE_NOTES -> copy(voiceNotes = enabled)
        AppFeature.MEDIA_UPLOAD -> copy(mediaUpload = enabled)
    }

    fun toMap(): Map<String, Any> = mapOf(
        AppFeature.CALLS.key to calls,
        AppFeature.VAULT.key to vault,
        AppFeature.LAB.key to lab,
        AppFeature.CREATIVE.key to creative,
        AppFeature.GROUPS.key to groups,
        AppFeature.STORIES.key to stories,
        AppFeature.FRIENDS.key to friends,
        AppFeature.VOICE_NOTES.key to voiceNotes,
        AppFeature.MEDIA_UPLOAD.key to mediaUpload
    )
}

/**
 * Per-user restrictions stored at `users/{uid}/restrictions/features`.
 * When a boolean field is `true`, that feature is disabled ONLY for that user.
 */
@Keep
@IgnoreExtraProperties
data class UserRestrictions(
    val calls: Boolean = false,
    val vault: Boolean = false,
    val lab: Boolean = false,
    val creative: Boolean = false,
    val groups: Boolean = false,
    val stories: Boolean = false,
    val friends: Boolean = false,
    val voiceNotes: Boolean = false,
    val mediaUpload: Boolean = false
) {
    fun isRestricted(feature: AppFeature): Boolean = when (feature) {
        AppFeature.CALLS -> calls
        AppFeature.VAULT -> vault
        AppFeature.LAB -> lab
        AppFeature.CREATIVE -> creative
        AppFeature.GROUPS -> groups
        AppFeature.STORIES -> stories
        AppFeature.FRIENDS -> friends
        AppFeature.VOICE_NOTES -> voiceNotes
        AppFeature.MEDIA_UPLOAD -> mediaUpload
    }

    fun withRestricted(feature: AppFeature, restricted: Boolean): UserRestrictions = when (feature) {
        AppFeature.CALLS -> copy(calls = restricted)
        AppFeature.VAULT -> copy(vault = restricted)
        AppFeature.LAB -> copy(lab = restricted)
        AppFeature.CREATIVE -> copy(creative = restricted)
        AppFeature.GROUPS -> copy(groups = restricted)
        AppFeature.STORIES -> copy(stories = restricted)
        AppFeature.FRIENDS -> copy(friends = restricted)
        AppFeature.VOICE_NOTES -> copy(voiceNotes = restricted)
        AppFeature.MEDIA_UPLOAD -> copy(mediaUpload = restricted)
    }

    fun toMap(): Map<String, Any> = mapOf(
        AppFeature.CALLS.key to calls,
        AppFeature.VAULT.key to vault,
        AppFeature.LAB.key to lab,
        AppFeature.CREATIVE.key to creative,
        AppFeature.GROUPS.key to groups,
        AppFeature.STORIES.key to stories,
        AppFeature.FRIENDS.key to friends,
        AppFeature.VOICE_NOTES.key to voiceNotes,
        AppFeature.MEDIA_UPLOAD.key to mediaUpload
    )
}

/**
 * Evaluates whether a feature is currently enabled for a user.
 * Admins bypass locks so they can inspect and recover the app.
 */
fun isFeatureEnabledForUser(
    feature: AppFeature,
    globalConfig: AppFeaturesConfig,
    restrictions: UserRestrictions,
    role: UserRole = UserRole.USER
): Boolean {
    if (role == UserRole.ADMIN) return true
    return globalConfig.isGloballyEnabled(feature) && !restrictions.isRestricted(feature)
}

/**
 * Remote daily usage quotas stored at `app_config/limits`.
 */
@Keep
@IgnoreExtraProperties
data class AppLimitsConfig(
    val messages: Int = 200,
    val images: Int = 50,
    val audio: Int = 30,
    val video: Int = 10,
    val groupMessages: Int = 100,
    val vipDailyLimit: Int = 1000
) {
    fun limitFor(kind: UsageKind, isVip: Boolean): Int {
        if (isVip) return vipDailyLimit
        return when (kind) {
            UsageKind.MESSAGES -> messages
            UsageKind.IMAGES -> images
            UsageKind.AUDIO -> audio
            UsageKind.VIDEO -> video
            UsageKind.GROUP_MESSAGES -> groupMessages
        }
    }

    fun toMap(): Map<String, Any> = mapOf(
        "messages" to messages,
        "images" to images,
        "audio" to audio,
        "video" to video,
        "groupMessages" to groupMessages,
        "vipDailyLimit" to vipDailyLimit
    )
}

enum class UsageKind(val fieldName: String, val labelAr: String) {
    MESSAGES("messages", "الرسائل"),
    IMAGES("images", "الصور"),
    AUDIO("audio", "الصوتيات"),
    VIDEO("video", "الفيديو"),
    GROUP_MESSAGES("groupMessages", "رسائل المجموعات")
}

/**
 * Per-user daily usage document at `users/{uid}/usage/{yyyy-MM-dd}`.
 */
@Keep
@IgnoreExtraProperties
data class DailyUsage(
    @DocumentId val dateKey: String = "",
    val messages: Int = 0,
    val images: Int = 0,
    val audio: Int = 0,
    val video: Int = 0,
    val groupMessages: Int = 0
) {
    fun countFor(kind: UsageKind): Int = when (kind) {
        UsageKind.MESSAGES -> messages
        UsageKind.IMAGES -> images
        UsageKind.AUDIO -> audio
        UsageKind.VIDEO -> video
        UsageKind.GROUP_MESSAGES -> groupMessages
    }

    fun remainingFor(kind: UsageKind, limits: AppLimitsConfig, isVip: Boolean): Int {
        val cap = limits.limitFor(kind, isVip)
        return (cap - countFor(kind)).coerceAtLeast(0)
    }

    fun canConsume(kind: UsageKind, limits: AppLimitsConfig, isVip: Boolean): Boolean {
        return countFor(kind) < limits.limitFor(kind, isVip)
    }
}

/**
 * System-wide user cap stored at `system_stats/config`.
 */
@Keep
@IgnoreExtraProperties
data class SystemStatsConfig(
    val totalUsers: Int = 0,
    val maxUsers: Int = DEFAULT_MAX_USERS
)

/**
 * Remote default theme settings stored at `app_config/themes`.
 */
@Keep
@IgnoreExtraProperties
data class RemoteThemeConfig(
    val defaultTheme: String = ThemeAccent.EMERALD.name,
    val primaryHex: String = "",
    val secondaryHex: String = "",
    val backgroundHex: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedAccent(): ThemeAccent = ThemeAccent.fromRaw(defaultTheme)

    fun toMap(adminUid: String): Map<String, Any> = mapOf(
        "defaultTheme" to ThemeAccent.fromRaw(defaultTheme).name,
        "primaryHex" to primaryHex.trim().take(12),
        "secondaryHex" to secondaryHex.trim().take(12),
        "backgroundHex" to backgroundHex.trim().take(12),
        "updatedBy" to adminUid
    )
}

/**
 * Report reasons required by the Reports system.
 */
enum class AdminReportReason(val labelAr: String) {
    ABUSE("إساءة"),
    SPAM("سبام"),
    INAPPROPRIATE("محتوى غير لائق");

    companion object {
        fun fromRaw(raw: String?): AdminReportReason =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.labelAr == raw } ?: ABUSE
    }
}

/**
 * Firestore document in `reports/{reportId}`.
 */
@Keep
@IgnoreExtraProperties
data class AdminReport(
    @DocumentId val id: String = "",
    val from: String = "",
    val fromName: String = "",
    val fromBanned: Boolean = false,
    val against: String = "",
    val againstName: String = "",
    val reason: String = AdminReportReason.ABUSE.labelAr,
    val details: String = "",
    val imageUrl: String = "",
    val roomId: String = "",
    val messageId: String = "",
    val messagePreview: String = "",
    val timestamp: Long = 0L,
    val status: String = "pending"
) {
    val isPending: Boolean get() = status.equals("pending", ignoreCase = true)
}

/**
 * Immutable audit log entry in `audit_logs/{logId}`.
 */
@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val targetUid: String = "",
    val details: String = "",
    val timestamp: Long = 0L
)

/**
 * Summary model used in Admin Panel user management list.
 */
data class AdminUserSummary(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val codename: String = "",
    val email: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val isVerified: Boolean = false,
    val isVip: Boolean = false,
    val isBanned: Boolean = false,
    val isMuted: Boolean = false,
    val role: UserRole = UserRole.USER,
    val todayMessages: Int = 0,
    val todayImages: Int = 0,
    val todayAudio: Int = 0,
    val todayVideo: Int = 0,
    val todayGroupMessages: Int = 0,
    val createdAtMillis: Long = 0L
) {
    val totalTodayUsage: Int get() = todayMessages + todayImages + todayAudio + todayVideo + todayGroupMessages
}
