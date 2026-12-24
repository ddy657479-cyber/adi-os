package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ConnectRoomType(val labelAr: String) {
    DIRECT("محادثة خاصة"),
    GROUP("مجموعة خاصة"),
    PUBLIC("غرفة عامة");

    companion object {
        fun fromRaw(raw: String?): ConnectRoomType =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class ConnectMessageType {
    TEXT,
    SYSTEM,
    STICKER,
    VOICE;

    companion object {
        fun fromRaw(raw: String?): ConnectMessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class ConnectInviteType {
    USER,
    GROUP;

    companion object {
        fun fromRaw(raw: String?): ConnectInviteType =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class PrivacyLevel(val labelAr: String) {
    EVERYONE("الجميع"),
    FRIENDS("الأصدقاء فقط"),
    NOBODY("لا أحد");

    companion object {
        fun fromRaw(raw: String?): PrivacyLevel =
            entries.firstOrNull { it.name == raw } ?: EVERYONE
    }
}

enum class FriendRequestStatus(val labelAr: String) {
    PENDING("قيد الانتظار"),
    ACCEPTED("مقبول"),
    DECLINED("مرفوض");

    companion object {
        fun fromRaw(raw: String?): FriendRequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ReportReason(val labelAr: String) {
    SPAM("رسائل مزعجة"),
    HARASSMENT("مضايقة أو إساءة"),
    HATE("خطاب كراهية"),
    SCAM("احتيال أو روابط ضارة"),
    OTHER("سبب آخر");

    companion object {
        fun fromRaw(raw: String?): ReportReason =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class ConnectMemberInfo(
    val displayName: String = "",
    val photoUrl: String = "",
    val codename: String = ""
)

@Keep
@IgnoreExtraProperties
data class ConnectProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val codename: String = "ADI-USER",
    val photoUrl: String = "",
    val inviteCode: String = "",
    val username: String = "",
    val bio: String = "",
    val statusText: String = "",
    val online: Boolean = false,
    val lastSeenAt: Timestamp? = null,
    val showOnlineStatus: Boolean = true,
    val showLastSeen: Boolean = true,
    val messagePrivacy: String = PrivacyLevel.EVERYONE.name,
    val photoPrivacy: String = PrivacyLevel.EVERYONE.name,
    val bioPrivacy: String = PrivacyLevel.EVERYONE.name,
    val notifyMessages: Boolean = true,
    val notifyFriendRequests: Boolean = true,
    val notifyGroups: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val handleDisplay: String
        get() = if (username.isNotBlank()) "@$username" else codename
}

@Keep
@IgnoreExtraProperties
data class ConnectUsernameDoc(
    @DocumentId val id: String = "",
    val username: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectFriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromPhotoUrl: String = "",
    val toName: String = "",
    val toUsername: String = "",
    val toPhotoUrl: String = "",
    val status: String = FriendRequestStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectFriend(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUid: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectInvite(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val targetType: String = ConnectInviteType.USER.name,
    val targetId: String = "",
    val creatorId: String = "",
    val displayTitle: String = "",
    val photoUrl: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectRoom(
    @DocumentId val id: String = "",
    val roomType: String = ConnectRoomType.DIRECT.name,
    val title: String = "",
    val photoUrl: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val memberProfiles: Map<String, Map<String, String>> = emptyMap(),
    val inviteCode: String = "",
    val directKey: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageSenderName: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val pinnedMessageId: String = "",
    val pinnedMessageText: String = "",
    val pinnedByName: String = "",
    val lastReadAt: Map<String, Timestamp> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun memberInfo(uid: String): ConnectMemberInfo {
        val raw = memberProfiles[uid] ?: return ConnectMemberInfo(displayName = "مستخدم ADI")
        return ConnectMemberInfo(
            displayName = raw["displayName"].orEmpty().ifBlank { "مستخدم ADI" },
            photoUrl = raw["photoUrl"].orEmpty(),
            codename = raw["codename"].orEmpty()
        )
    }

    fun peerUid(currentUid: String): String? =
        if (ConnectRoomType.fromRaw(roomType) == ConnectRoomType.DIRECT) {
            memberUids.firstOrNull { it != currentUid }
        } else null

    fun displayTitleFor(currentUid: String): String {
        val peer = peerUid(currentUid)
        return if (peer != null) {
            memberInfo(peer).displayName.ifBlank { title.ifBlank { "محادثة خاصة" } }
        } else {
            title.ifBlank {
                if (ConnectRoomType.fromRaw(roomType) == ConnectRoomType.PUBLIC) "غرفة عامة" else "مجموعة خاصة"
            }
        }
    }

    fun displayPhotoFor(currentUid: String): String {
        val peer = peerUid(currentUid)
        return if (peer != null) memberInfo(peer).photoUrl else photoUrl
    }

    fun isAdmin(uid: String): Boolean = uid in adminUids
    fun isOwner(uid: String): Boolean = uid == ownerId

    fun isReadByOthers(currentUid: String, messageTime: Timestamp?): Boolean {
        if (messageTime == null) return false
        val msgMs = messageTime.toDate().time
        return memberUids
            .filter { it != currentUid }
            .any { otherUid ->
                val readMs = lastReadAt[otherUid]?.toDate()?.time ?: 0L
                readMs >= msgMs
            }
    }
}

@Keep
@IgnoreExtraProperties
data class ConnectMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderPhotoUrl: String = "",
    val text: String = "",
    val messageType: String = ConnectMessageType.TEXT.name,
    val memberUids: List<String> = emptyList(),
    val replyToId: String = "",
    val replyToText: String = "",
    val replyToSenderName: String = "",
    val edited: Boolean = false,
    val stickerId: String = "",
    val audioDurationSec: Int = 0,
    val hasVoiceData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TypingStatus(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val typing: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUid: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val roomId: String = "",
    val messageId: String = "",
    val messagePreview: String = "",
    val reason: String = ReportReason.OTHER.name,
    val details: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
