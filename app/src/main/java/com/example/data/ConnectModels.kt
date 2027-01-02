package com.example.data

import androidx.annotation.Keep
import com.example.core.ConnectQrHelper
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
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
    VOICE,
    IMAGE,
    VIDEO,
    FILE;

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

enum class BadgeBorderColor(val hex: Long?, val labelAr: String) {
    NONE(null, "بدون إطار"),
    BLUE(0xFF3B82F6, "أزرق"),
    PURPLE(0xFF8A4FFF, "بنفسجي"),
    RED(0xFFEF4444, "أحمر");

    companion object {
        fun fromRaw(raw: String?): BadgeBorderColor =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class ProfileBadgeConfig(
    val text: String = "",
    val color: String = BadgeBorderColor.NONE.name
) {
    fun normalized(): ProfileBadgeConfig = copy(
        text = text.trim().take(11),
        color = BadgeBorderColor.fromRaw(color).name
    )

    fun toFirestoreMap(): Map<String, Any> {
        val clean = normalized()
        return mapOf(
            "text" to clean.text,
            "color" to clean.color
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ProfileBadgesConfig(
    val leader: ProfileBadgeConfig = ProfileBadgeConfig(text = "قائد", color = BadgeBorderColor.NONE.name),
    val social: ProfileBadgeConfig = ProfileBadgeConfig(text = "اجتماعي", color = BadgeBorderColor.NONE.name),
    val explorer: ProfileBadgeConfig = ProfileBadgeConfig(text = "مستكشف", color = BadgeBorderColor.NONE.name)
) {
    fun normalized(): ProfileBadgesConfig = ProfileBadgesConfig(
        leader = leader.normalized(),
        social = social.normalized(),
        explorer = explorer.normalized()
    )

    fun toFirestoreMap(): Map<String, Any> {
        val clean = normalized()
        return mapOf(
            "leader" to clean.leader.toFirestoreMap(),
            "social" to clean.social.toFirestoreMap(),
            "explorer" to clean.explorer.toFirestoreMap()
        )
    }
}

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
    val bannerUrl: String = "",
    val bannerOffsetY: Double = 0.0,
    val bannerZoom: Double = 1.0,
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
    val hideFriends: Boolean = false,
    val friendsCount: Int = 0,
    val messagesCount: Int = 0,
    val groupsCount: Int = 0,
    val badges: ProfileBadgesConfig = ProfileBadgesConfig(),
    @get:PropertyName("isVerified") @PropertyName("isVerified")
    val isVerified: Boolean = false,
    @get:PropertyName("isVip") @PropertyName("isVip")
    val isVip: Boolean = false,
    @get:PropertyName("isBanned") @PropertyName("isBanned")
    val isBanned: Boolean = false,
    @get:PropertyName("isMuted") @PropertyName("isMuted")
    val isMuted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val handleDisplay: String
        get() = ConnectQrHelper.formatUsername(username).ifBlank { codename }

    /**
     * Returns true only when the user enabled showOnlineStatus, is marked online,
     * and has recorded recent foreground activity within [maxStaleMs].
     */
    fun isEffectivelyOnline(
        nowMs: Long = System.currentTimeMillis(),
        maxStaleMs: Long = ONLINE_STALE_WINDOW_MS
    ): Boolean {
        if (!showOnlineStatus || !online) return false
        val lastMs = lastSeenAt?.toDate()?.time ?: return false
        return (nowMs - lastMs) in -60_000L..maxStaleMs
    }

    companion object {
        const val ONLINE_STALE_WINDOW_MS: Long = 3 * 60_000L
    }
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
    val squad: Boolean = false,
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageSenderName: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val pinnedMessageId: String = "",
    val pinnedMessageText: String = "",
    val pinnedByName: String = "",
    val pinnedMessages: List<Map<String, String>> = emptyList(),
    val lastReadAt: Map<String, Timestamp> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun pinnedItems(): List<PinnedMessageItem> {
        val list = pinnedMessages.mapNotNull { m ->
            val id = m["id"].orEmpty()
            val text = m["text"].orEmpty()
            if (id.isBlank() || text.isBlank()) null
            else PinnedMessageItem(
                id = id,
                text = text,
                senderName = m["senderName"].orEmpty(),
                pinnedByName = m["pinnedByName"].orEmpty()
            )
        }
        return if (list.isNotEmpty()) list
        else if (pinnedMessageId.isNotBlank() && pinnedMessageText.isNotBlank()) {
            listOf(
                PinnedMessageItem(
                    id = pinnedMessageId,
                    text = pinnedMessageText,
                    senderName = "",
                    pinnedByName = pinnedByName
                )
            )
        } else emptyList()
    }
    fun memberInfo(uid: String): ConnectMemberInfo {
        val raw = memberProfiles[uid] ?: return ConnectMemberInfo(displayName = "مستخدم ADI")
        return ConnectMemberInfo(
            displayName = raw["displayName"].orEmpty().ifBlank { "مستخدم ADI" },
            photoUrl = raw["photoUrl"].orEmpty(),
            codename = raw["codename"].orEmpty()
        )
    }

    fun isSelfChat(currentUid: String): Boolean =
        ConnectRoomType.fromRaw(roomType) == ConnectRoomType.DIRECT &&
            (directKey == "saved__$currentUid" || (memberUids.size == 1 && memberUids.firstOrNull() == currentUid))

    fun peerUid(currentUid: String): String? =
        if (ConnectRoomType.fromRaw(roomType) == ConnectRoomType.DIRECT && !isSelfChat(currentUid)) {
            memberUids.firstOrNull { it != currentUid }
        } else null

    fun displayTitleFor(currentUid: String): String {
        if (isSelfChat(currentUid)) return "ملاحظاتي"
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
        if (isSelfChat(currentUid)) return ""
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
    val forwarded: Boolean = false,
    val stickerId: String = "",
    val audioDurationSec: Int = 0,
    val hasVoiceData: Boolean = false,
    val mediaThumbUrl: String = "",
    val mediaUrl: String = "",
    val mediaUrls: List<String> = emptyList(),
    val storagePath: String = "",
    val mediaMimeType: String = "",
    val mediaSizeBytes: Long = 0L,
    val mediaDurationSec: Int = 0,
    val hasMediaData: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val deletedForUids: List<String> = emptyList(),
    val reactions: Map<String, List<String>> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isHiddenFor(uid: String): Boolean = uid in deletedForUids

    fun reactionCount(emoji: String): Int = reactions[emoji]?.size ?: 0

    fun hasReacted(emoji: String, uid: String): Boolean = reactions[emoji]?.contains(uid) == true

    fun allImageUrls(): List<String> {
        val list = mediaUrls.filter { it.startsWith("https://", ignoreCase = true) }
        if (list.isNotEmpty()) return list
        val single = mediaUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
        return if (single != null) listOf(single) else emptyList()
    }

    val isImageAlbum: Boolean
        get() = ConnectMessageType.fromRaw(messageType) == ConnectMessageType.IMAGE && allImageUrls().size > 1
}

@Keep
@IgnoreExtraProperties
data class PinnedMessageItem(
    val id: String = "",
    val text: String = "",
    val senderName: String = "",
    val pinnedByName: String = ""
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

@Keep
@IgnoreExtraProperties
data class RoomThemeBackup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val wallpaperDataUri: String = "",
    val dimAlpha: Double = 0.52,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectStatus(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = "",
    val text: String = "",
    val bgColorHex: String = "#0B2E22",
    val imageBase64: String = "",
    val mediaUrl: String = "",
    val mediaType: String = "TEXT",
    val durationSec: Int = 0,
    val visibility: String = "EVERYONE",
    val allowedUids: List<String> = emptyList(),
    val expiresAt: Timestamp? = null,
    val viewerUids: List<String> = emptyList(),
    val viewers: Map<String, Map<String, Any>> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt?.toDate()?.time ?: return false
        return exp <= nowMs
    }

    fun viewerEntries(): List<Pair<String, String>> = viewers.entries.mapNotNull { (_, raw) ->
        val name = raw["displayName"] as? String ?: return@mapNotNull null
        val photo = raw["photoUrl"] as? String ?: ""
        name to photo
    }
}

enum class CallStatus {
    RINGING, ACTIVE, ENDED, DECLINED;

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class ConnectCall(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val roomType: String = ConnectRoomType.DIRECT.name,
    val callType: String = "audio",
    val callScope: String = "DIRECT",
    val roomTitle: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerPhotoUrl: String = "",
    val memberUids: List<String> = emptyList(),
    val participantUids: List<String> = emptyList(),
    val status: String = CallStatus.RINGING.name,
    @get:PropertyName("isVideo") @set:PropertyName("isVideo") var isVideo: Boolean = false,
    val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isVideoCall: Boolean
        get() = callType.equals("video", ignoreCase = true) || isVideo

    val isGroupCall: Boolean
        get() = callScope.equals("GROUP", ignoreCase = true) ||
            callType.equals("GROUP", ignoreCase = true) ||
            !roomType.equals(ConnectRoomType.DIRECT.name, ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val callId: String = "",
    val roomId: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val signalType: String = "OFFER",
    val sdp: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallCandidate(
    @DocumentId val id: String = "",
    val callId: String = "",
    val roomId: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
