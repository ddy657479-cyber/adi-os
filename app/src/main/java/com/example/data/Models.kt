package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeAccent(val labelAr: String, val subtitleAr: String) {
    EMERALD("الثيم الأصلي (الافتراضي)", "ألوان ADI OS الكلاسيكية الافتراضية"),
    VIOLET("الثيم الداكن (أسود/بنفسجي)", "خلفية #0A0A12 مع بنفسجي وتركواز"),
    AURORA("الثيم الفاتح (أبيض)", "خلفية #F5F5F5 مع بنفسجي وتركواز");

    val isLight: Boolean get() = this == AURORA

    companion object {
        fun fromRaw(raw: String?): ThemeAccent =
            entries.firstOrNull { it.name == raw } ?: EMERALD
    }
}

enum class TaskPriority(val labelAr: String) {
    HIGH("عاجل"),
    MEDIUM("متوسط"),
    LOW("هادئ");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class VaultCategory(val labelAr: String) {
    NOTE("ملاحظة"),
    LINK("رابط"),
    FILE_REF("مرجع ملف"),
    SNIPPET("مقتطف");

    companion object {
        fun fromRaw(raw: String?): VaultCategory =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class CreativeMode(val labelAr: String, val code: String) {
    IDEA("أفكار مبتكرة", "IDEAS"),
    STORY("مشهد سينمائي", "STORY"),
    STRATEGY("استراتيجية", "STRATEGY"),
    CONCEPT("مفهوم كامل", "CONCEPT");

    companion object {
        fun fromRaw(raw: String?): CreativeMode =
            entries.firstOrNull { it.name == raw } ?: IDEA
    }
}

enum class MediaKind(val labelAr: String) {
    IMAGE("صورة"),
    VIDEO("فيديو"),
    AUDIO_LINK("رابط صوتي");

    companion object {
        fun fromRaw(raw: String?): MediaKind =
            entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class ExperimentType(val labelAr: String) {
    CIPHER("تشفير"),
    SIGNAL("إشارة"),
    ORACLE("أوراكل");

    companion object {
        fun fromRaw(raw: String?): ExperimentType =
            entries.firstOrNull { it.name == raw } ?: CIPHER
    }
}

enum class NotificationCategory(val labelAr: String) {
    SYSTEM("النظام"),
    SECURITY("الأمان"),
    LAB("المختبر"),
    VAULT("الخزنة"),
    CONNECT("الاتصال");

    companion object {
        fun fromRaw(raw: String?): NotificationCategory =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class AdiModule(val titleAr: String, val codeEn: String) {
    DASHBOARD("لوحة التحكم", "COMMAND DECK"),
    CONNECT("الاتصال الآمن", "ADI CONNECT"),
    PERSONAL_SPACE("المساحة الشخصية", "PERSONAL SPACE"),
    DIGITAL_VAULT("الخزنة الرقمية", "DIGITAL VAULT"),
    CREATIVE_LAB("مختبر الإبداع", "CREATIVE LAB"),
    MEDIA_CENTER("مركز الوسائط", "MEDIA CENTER"),
    SECRET_LAB("المختبر السري", "SECRET LAB"),
    USER_PROFILE("الملف الشخصي", "USER PROFILE"),
    SYSTEM_SETTINGS("إعدادات النظام", "SYSTEM SETTINGS"),
    ADMIN_PANEL("لوحة التحكم (الإدارة)", "ADMIN PANEL")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserPrivacy(
    val hideFriends: Boolean = false,
    val showOnlineStatus: Boolean = true
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "hideFriends" to hideFriends,
        "showOnlineStatus" to showOnlineStatus
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val codename: String = "ADI-USER",
    val bio: String = "",
    val themeAccent: String = ThemeAccent.EMERALD.name,
    val soundEnabled: Boolean = true,
    val motionReduced: Boolean = false,
    val photoUrl: String = "",
    val bannerUrl: String = "",
    val bannerOffsetY: Double = 0.0,
    val bannerZoom: Double = 1.0,
    val badges: ProfileBadgesConfig = ProfileBadgesConfig(),
    val privacy: UserPrivacy = UserPrivacy(),
    @get:PropertyName("isVerified") @PropertyName("isVerified")
    val isVerified: Boolean = false,
    @get:PropertyName("isVip") @PropertyName("isVip")
    val isVip: Boolean = false,
    @get:PropertyName("isBanned") @PropertyName("isBanned")
    val isBanned: Boolean = false,
    @get:PropertyName("isMuted") @PropertyName("isMuted")
    val isMuted: Boolean = false,
    val role: String = "user",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PersonalTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val done: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = VaultCategory.NOTE.name,
    val content: String = "",
    val tag: String = "",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreativeEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val output: String = "",
    val mode: String = CreativeMode.IDEA.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val mediaType: String = MediaKind.IMAGE.name,
    val uriString: String = "",
    val caption: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecretLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val command: String = "",
    val response: String = "",
    val experimentType: String = ExperimentType.CIPHER.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdiNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = NotificationCategory.SYSTEM.name,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val deviceModel: String = "",
    val osVersion: String = "",
    val deviceType: String = "PHONE",
    val active: Boolean = true,
    val revoked: Boolean = false,
    val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
