package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ConnectNotificationHelper
import com.example.core.ConnectSticker
import com.example.core.ConnectVoicePlayer
import com.example.core.ConnectVoiceRecorder
import com.example.core.RecordedVoiceClip
import com.example.core.RoomThemeConfig
import com.example.core.VoicePlaybackState
import com.example.data.BlockedUser
import com.example.data.ConnectCall
import com.example.data.ConnectFriend
import com.example.data.ConnectFriendRequest
import com.example.data.ConnectMessage
import com.example.data.ConnectProfile
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.example.data.ConnectStatus
import com.example.data.FriendRequestStatus
import com.example.data.PrivacyLevel
import com.example.data.ReportReason
import com.example.data.TypingStatus
import com.example.data.UiState
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiErrorBanner
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.core.AdiTimeFormatter

private enum class RoomFilter(val labelAr: String) {
    ALL("الكل"),
    DIRECT("خاصة"),
    GROUP("مجموعات"),
    PUBLIC("عامة"),
    REQUESTS("طلبات الصداقة")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AdiConnectScreen(
    myProfile: ConnectProfile,
    currentUserId: String,
    roomsState: UiState<List<ConnectRoom>>,
    publicRoomsState: UiState<List<ConnectRoom>>,
    friends: List<ConnectFriend>,
    friendRequests: List<ConnectFriendRequest>,
    selectedRoomId: String?,
    messagesState: UiState<List<ConnectMessage>>,
    typingUsers: List<TypingStatus>,
    blockedUsers: List<BlockedUser>,
    statuses: List<ConnectStatus>,
    activeCalls: List<ConnectCall>,
    unreadRoomIds: Set<String>,
    mutedRoomIds: Set<String>,
    contactAliases: Map<String, String> = emptyMap(),
    activePeerProfile: ConnectProfile? = null,
    roomThemeVersion: Int,
    getRoomTheme: (String) -> RoomThemeConfig,
    searchResult: ConnectProfile?,
    searching: Boolean,
    searchError: String?,
    usernameAvailability: com.example.data.UsernameAvailability = com.example.data.UsernameAvailability.Idle,
    viewedProfileState: UiState<ConnectProfile>? = null,
    viewedFriendsState: UiState<List<ConnectFriend>> = UiState.Success(emptyList()),
    pendingInviteCode: String?,
    busy: Boolean,
    mediaUploadStatus: com.example.viewmodel.MediaUploadStatus? = null,
    failedMediaUpload: com.example.viewmodel.FailedMediaUpload? = null,
    largeMediaPrompt: com.example.viewmodel.LargeMediaPrompt? = null,
    onRetryFailedMediaUpload: (ConnectRoom) -> Unit = {},
    onDismissFailedMediaUpload: () -> Unit = {},
    onDismissLargeMediaPrompt: () -> Unit = {},
    onSetContactAlias: (String, String) -> Unit = { _, _ -> },
    voiceRecorder: ConnectVoiceRecorder,
    voicePlayer: ConnectVoicePlayer,
    voicePlaybackState: VoicePlaybackState,
    onConsumePendingInvite: () -> Unit,
    onOpenRoom: (String) -> Unit,
    onCloseRoom: () -> Unit,
    onStartCall: (ConnectRoom) -> Unit,
    onStartVideoCall: (ConnectRoom) -> Unit = {},
    onJoinGroupCall: (ConnectCall) -> Unit,
    onRedeemInvite: (String, () -> Unit) -> Unit,
    onCreateGroupOrPublic: (String, String, Boolean, () -> Unit) -> Unit,
    onJoinPublicRoom: (ConnectRoom) -> Unit,
    onAddFriendToGroup: (ConnectRoom, ConnectFriend) -> Unit,
    onUpdateGroupPhoto: (ConnectRoom, String) -> Unit,
    onUpdateProfile: (String, String, String, String, String, String, Double, Double, () -> Unit) -> Unit,
    onUpdatePrivacyAndNotifications: (
        Boolean, Boolean, PrivacyLevel, PrivacyLevel, PrivacyLevel, Boolean, Boolean, Boolean
    ) -> Unit,
    onCreateStatus: (String, String, String, String, () -> Unit) -> Unit,
    onCreateMediaStatus: (String, Uri, Boolean, String, String, (Float) -> Unit, () -> Unit, (String) -> Unit) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onReplyToStatus: (ConnectStatus, String) -> Unit = { _, _ -> },
    onMarkStatusViewed: (ConnectStatus) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onSearchUsername: (String) -> Unit,
    onClearUsernameSearch: () -> Unit = {},
    onCheckUsernameAvailability: (String) -> Unit = {},
    onResetUsernameAvailability: () -> Unit = {},
    onHandleQrPayload: (String) -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    onCloseUserProfile: () -> Unit = {},
    onOpenChatWithProfile: (ConnectProfile) -> Unit = {},
    onOpenSavedMessages: () -> Unit = {},
    onSendFriendRequest: (ConnectProfile) -> Unit,
    onAcceptFriendRequest: (ConnectFriendRequest) -> Unit,
    onDeclineOrCancelRequest: (ConnectFriendRequest) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onOpenChatWithFriend: (ConnectFriend) -> Unit,
    onSendMessage: (ConnectRoom, String, ConnectMessage?, () -> Unit) -> Unit,
    onSendSticker: (ConnectRoom, ConnectSticker, ConnectMessage?) -> Unit,
    onSendVoiceClip: (ConnectRoom, RecordedVoiceClip, ConnectMessage?, () -> Unit) -> Unit,
    onSendImage: (ConnectRoom, Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _, _ -> },
    onSendImages: (ConnectRoom, List<Uri>, ConnectMessage?, () -> Unit) -> Unit = { room, uris, reply, onDone ->
        uris.firstOrNull()?.let { onSendImage(room, it, reply, onDone) }
    },
    onSendVideo: (ConnectRoom, Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _, _ -> },
    onSendFile: (ConnectRoom, Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _, _ -> },
    onSendDirectLinkCard: (ConnectRoom, String, String, Long, String, Boolean, String, Int, ConnectMessage?, () -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onLoadMediaFile: (String, ConnectMessage, (java.io.File) -> Unit) -> Unit = { _, _, _ -> },
    onForwardMessages: (List<ConnectMessage>, List<ConnectRoom>, Boolean, () -> Unit) -> Unit = { _, _, _, _ -> },
    onTogglePlayVoice: (String, ConnectMessage) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    getVideoPositionMs: (String) -> Int = { 0 },
    setVideoPositionMs: (String, Int) -> Unit = { _, _ -> },
    onEditMessage: (String, String, String, () -> Unit) -> Unit,
    onPinMessage: (ConnectRoom, ConnectMessage) -> Unit,
    onUnpinMessage: (ConnectRoom, String?) -> Unit,
    onToggleReaction: (String, ConnectMessage, String) -> Unit,
    onDeleteMessageForMe: (String, String) -> Unit,
    onDeleteMessageForEveryone: (String, String) -> Unit,
    onDeleteMessagesForMe: (String, List<String>) -> Unit = { _, _ -> },
    onDeleteMessagesForEveryone: (String, List<String>) -> Unit = { _, _ -> },
    onTypingChanged: (ConnectRoom, Boolean) -> Unit,
    onToggleMute: (String) -> Unit,
    onSaveWallpaper: (String, Uri, Float) -> Unit,
    onUpdateWallpaperDim: (String, Float) -> Unit,
    onResetWallpaper: (String) -> Unit,
    onReportMessage: (String, String, String, String, ReportReason, String) -> Unit,
    onBlockUser: (String, String, String, String) -> Unit,
    onUnblockUser: (String) -> Unit,
    onUpdateGroupTitle: (ConnectRoom, String) -> Unit,
    onRegenerateInvite: (ConnectRoom) -> Unit,
    onToggleAdmin: (ConnectRoom, String, Boolean) -> Unit,
    onRemoveMember: (ConnectRoom, String) -> Unit,
    onLeaveGroup: (ConnectRoom) -> Unit,
    onDeleteRoom: (ConnectRoom) -> Unit,
    onReportUserProfile: (ConnectProfile) -> Unit = {},
    verifiedPeerUids: Set<String> = emptySet(),
    onlinePeerUids: Set<String> = emptySet(),
    friendActionBusyUids: Set<String> = emptySet(),
    viewedFriendshipState: com.example.data.ConnectSocialRepository.VerifiedFriendshipState? = null,
    mySquad: List<com.example.data.SquadMember> = emptyList(),
    peerSquad: List<com.example.data.SquadMember> = emptyList(),
    squadBusy: Boolean = false,
    pinnedRoomIds: Set<String> = emptySet(),
    onTogglePinRoom: (String, Boolean) -> Unit = { _, _ -> },
    onCreateOrOpenSquadGroup: () -> Unit = {},
    onSaveSquadSlot: (Int, String, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteSquadSlot: (Int, () -> Unit) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val rooms = (roomsState as? UiState.Success)?.data.orEmpty()
    val publicRooms = (publicRoomsState as? UiState.Success)?.data.orEmpty()
    val selectedRoom = remember(rooms, selectedRoomId) {
        selectedRoomId?.let { id -> rooms.firstOrNull { it.id == id } }
    }

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(RoomFilter.ALL) }
    var showQuickActionsSheet by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var prefillInvite by remember { mutableStateOf("") }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showFriendsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var roomOptionsTarget by remember { mutableStateOf<ConnectRoom?>(null) }
    var showSavedOptionsSheet by remember { mutableStateOf(false) }
    var confirmDeleteRoomTarget by remember { mutableStateOf<ConnectRoom?>(null) }
    var confirmLeaveGroupTarget by remember { mutableStateOf<ConnectRoom?>(null) }
    var aliasDialogTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // uid, realName, currentAlias
    var hasNotifPermission by remember { mutableStateOf(ConnectNotificationHelper.hasNotificationPermission(context)) }

    val pendingIncomingCount = remember(friendRequests, currentUserId) {
        friendRequests.count {
            it.toUid == currentUserId && FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasNotifPermission = granted }

    LaunchedEffect(pendingInviteCode) {
        if (!pendingInviteCode.isNullOrBlank()) {
            prefillInvite = pendingInviteCode
            showInviteDialog = true
            onConsumePendingInvite()
        }
    }

    val blockedSet = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val friendUidSet = remember(friends) { friends.map { it.friendUid }.toSet() }
    val pendingRequestUids = remember(friendRequests, currentUserId) {
        friendRequests
            .filter { FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING }
            .flatMap { listOf(it.fromUid, it.toUid) }
            .filter { it != currentUserId }
            .toSet()
    }

    val renderViewedProfileSheet: @Composable () -> Unit = {
        viewedProfileState?.let { state ->
            val targetUid = (state as? UiState.Success)?.data?.userId.orEmpty()
            val verifiedMatch = viewedFriendshipState?.takeIf { it.userId == targetUid && targetUid.isNotBlank() }
            val incomingReq = if (verifiedMatch != null) {
                verifiedMatch.incomingRequest
            } else {
                friendRequests.firstOrNull {
                    it.fromUid == targetUid &&
                        it.toUid == currentUserId &&
                        FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
                }
            }
            val outgoingReq = if (verifiedMatch != null) {
                verifiedMatch.outgoingRequest
            } else {
                friendRequests.firstOrNull {
                    it.fromUid == currentUserId &&
                        it.toUid == targetUid &&
                        FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
                }
            }
            val effectiveIsFriend = verifiedMatch?.isFriend ?: (targetUid in friendUidSet)
            val effectiveHasPending = if (verifiedMatch != null) {
                verifiedMatch.incomingRequest != null || verifiedMatch.outgoingRequest != null
            } else {
                targetUid in pendingRequestUids
            }
            UserProfilePage(
                profileState = state,
                currentUserId = currentUserId,
                isFriend = effectiveIsFriend,
                hasPendingRequest = effectiveHasPending,
                isBlocked = targetUid in blockedSet,
                incomingRequest = incomingReq,
                outgoingRequest = outgoingReq,
                isFriendActionBusy = targetUid in friendActionBusyUids,
                localAlias = contactAliases[targetUid].orEmpty(),
                viewedFriendsState = viewedFriendsState,
                verifiedPeerUids = verifiedPeerUids,
                onlinePeerUids = onlinePeerUids,
                onOpenFriendProfile = onOpenUserProfile,
                onSetLocalAlias = onSetContactAlias,
                onStartChat = { profile ->
                    onOpenChatWithProfile(profile)
                    onCloseUserProfile()
                },
                onSendFriendRequest = onSendFriendRequest,
                onAcceptRequest = onAcceptFriendRequest,
                onDeclineRequest = onDeclineOrCancelRequest,
                onRemoveFriend = onRemoveFriend,
                onBlockUser = { profile ->
                    onBlockUser(profile.userId, profile.displayName, profile.photoUrl, "حظر من الملف الشخصي")
                },
                onUnblockUser = { profile ->
                    onUnblockUser(profile.userId)
                },
                onReportUser = onReportUserProfile,
                onDismiss = onCloseUserProfile
            )
        }
    }

    if (selectedRoom != null) {
        val activeTheme = remember(selectedRoom.id, roomThemeVersion) {
            getRoomTheme(selectedRoom.id)
        }
        val activeGroupCall = remember(activeCalls, selectedRoom.id, currentUserId) {
            activeCalls.firstOrNull {
                it.roomId == selectedRoom.id &&
                    it.isGroupCall &&
                    (it.status == "RINGING" || it.status == "ACTIVE") &&
                    currentUserId !in it.participantUids
            }
        }
        val dmPeerUid = selectedRoom.peerUid(currentUserId)
        val dmAlias = dmPeerUid?.let { contactAliases[it].orEmpty() }.orEmpty()
        ConnectChatScreen(
            room = selectedRoom,
            allRooms = rooms,
            currentUserId = currentUserId,
            messagesState = messagesState,
            typingUsers = typingUsers,
            friends = friends,
            themeConfig = activeTheme,
            isMuted = selectedRoom.id in mutedRoomIds,
            aliasName = dmAlias,
            contactAliases = contactAliases,
            peerProfile = activePeerProfile?.takeIf { it.userId == dmPeerUid },
            peerSquad = if (dmPeerUid != null) peerSquad else emptyList(),
            verifiedPeerUids = verifiedPeerUids,
            onSetContactAlias = onSetContactAlias,
            busy = busy,
            mediaUploadStatus = mediaUploadStatus,
            failedMediaUpload = failedMediaUpload,
            largeMediaPrompt = largeMediaPrompt,
            onRetryFailedMediaUpload = { onRetryFailedMediaUpload(selectedRoom) },
            onDismissFailedMediaUpload = onDismissFailedMediaUpload,
            onDismissLargeMediaPrompt = onDismissLargeMediaPrompt,
            voiceRecorder = voiceRecorder,
            voicePlayer = voicePlayer,
            voicePlaybackState = voicePlaybackState,
            activeGroupCall = activeGroupCall,
            onBack = onCloseRoom,
            onStartCall = { onStartCall(selectedRoom) },
            onStartVideoCall = { onStartVideoCall(selectedRoom) },
            onJoinGroupCall = onJoinGroupCall,
            onSendMessage = { text, reply, onSent -> onSendMessage(selectedRoom, text, reply, onSent) },
            onSendSticker = { sticker, reply -> onSendSticker(selectedRoom, sticker, reply) },
            onSendVoiceClip = { clip, reply, onSent -> onSendVoiceClip(selectedRoom, clip, reply, onSent) },
            onSendImage = { uri, reply, onSent -> onSendImage(selectedRoom, uri, reply, onSent) },
            onSendImages = { uris, reply, onSent -> onSendImages(selectedRoom, uris, reply, onSent) },
            onSendVideo = { uri, reply, onSent -> onSendVideo(selectedRoom, uri, reply, onSent) },
            onSendFile = { uri, reply, onSent -> onSendFile(selectedRoom, uri, reply, onSent) },
            onSendDirectLinkCard = { name, url, sizeBytes, mime, isVideo, thumb, dur, reply, onSent ->
                onSendDirectLinkCard(selectedRoom, name, url, sizeBytes, mime, isVideo, thumb, dur, reply, onSent)
            },
            onLoadMediaFile = { msg, onReady -> onLoadMediaFile(selectedRoom.id, msg, onReady) },
            onForwardMessages = onForwardMessages,
            onTogglePlayVoice = { msg -> onTogglePlayVoice(selectedRoom.id, msg) },
            onCycleVoiceSpeed = onCycleVoiceSpeed,
            getVideoPositionMs = getVideoPositionMs,
            setVideoPositionMs = setVideoPositionMs,
            onEditMessage = { msgId, text, onDone -> onEditMessage(selectedRoom.id, msgId, text, onDone) },
            onPinMessage = { msg -> onPinMessage(selectedRoom, msg) },
            onUnpinMessage = { msgId -> onUnpinMessage(selectedRoom, msgId) },
            onToggleReaction = { msg, emoji -> onToggleReaction(selectedRoom.id, msg, emoji) },
            onDeleteMessageForMe = { msgId -> onDeleteMessageForMe(selectedRoom.id, msgId) },
            onDeleteMessageForEveryone = { msgId -> onDeleteMessageForEveryone(selectedRoom.id, msgId) },
            onDeleteMessagesForMe = { ids -> onDeleteMessagesForMe(selectedRoom.id, ids) },
            onDeleteMessagesForEveryone = { ids -> onDeleteMessagesForEveryone(selectedRoom.id, ids) },
            onTypingChanged = { typing -> onTypingChanged(selectedRoom, typing) },
            onToggleMute = { onToggleMute(selectedRoom.id) },
            onApplyWallpaper = { uri, dim -> onSaveWallpaper(selectedRoom.id, uri, dim) },
            onUpdateWallpaperDim = { dim -> onUpdateWallpaperDim(selectedRoom.id, dim) },
            onResetWallpaper = { onResetWallpaper(selectedRoom.id) },
            onReportMessage = { roomId, reportedUid, msgId, reason, details ->
                val preview = (messagesState as? UiState.Success)?.data
                    ?.firstOrNull { it.id == msgId }?.text ?: selectedRoom.lastMessageText
                onReportMessage(roomId, reportedUid, msgId, preview, reason, details)
            },
            onBlockUser = onBlockUser,
            onUpdateGroupTitle = { newTitle -> onUpdateGroupTitle(selectedRoom, newTitle) },
            onUpdateGroupPhoto = { photo -> onUpdateGroupPhoto(selectedRoom, photo) },
            onAddFriendToGroup = { friend -> onAddFriendToGroup(selectedRoom, friend) },
            onRegenerateInvite = { onRegenerateInvite(selectedRoom) },
            onToggleAdmin = { uid, makeAdmin -> onToggleAdmin(selectedRoom, uid, makeAdmin) },
            onRemoveMember = { uid -> onRemoveMember(selectedRoom, uid) },
            onLeaveGroup = { onLeaveGroup(selectedRoom) },
            onDeleteRoom = { onDeleteRoom(selectedRoom) },
            onOpenUserProfile = onOpenUserProfile
        )
        renderViewedProfileSheet()
        return
    }

    BackHandler { onBack() }

    val savedMessagesRoom = remember(rooms, currentUserId) {
        rooms.firstOrNull { it.isSelfChat(currentUserId) }
    }
    val savedRoomId = savedMessagesRoom?.id?.takeIf { it.isNotBlank() } ?: "saved__$currentUserId"
    val isSavedPinned = savedRoomId in pinnedRoomIds
    val activeSquadGroup = remember(rooms, currentUserId) {
        rooms.firstOrNull { it.squad && currentUserId in it.memberUids }
    }
    val filteredRooms = remember(rooms, searchQuery, filter, blockedSet, contactAliases, currentUserId, pinnedRoomIds) {
        rooms.filter { room ->
            if (room.isSelfChat(currentUserId)) return@filter false
            val type = ConnectRoomType.fromRaw(room.roomType)
            val peer = room.peerUid(currentUserId)
            val notBlockedDm = peer == null || peer !in blockedSet
            val typeOk = when (filter) {
                RoomFilter.ALL -> true
                RoomFilter.DIRECT -> type == ConnectRoomType.DIRECT
                RoomFilter.GROUP -> type == ConnectRoomType.GROUP
                RoomFilter.PUBLIC, RoomFilter.REQUESTS -> false
            }
            val q = searchQuery.trim().lowercase()
            val realTitle = room.displayTitleFor(currentUserId)
            val aliasTitle = peer?.let { contactAliases[it].orEmpty() }.orEmpty()
            val queryOk = q.isEmpty() ||
                aliasTitle.lowercase().contains(q) ||
                realTitle.lowercase().contains(q) ||
                room.lastMessageText.lowercase().contains(q)
            notBlockedDm && typeOk && queryOk
        }.sortedWith(
            compareByDescending<ConnectRoom> { it.id in pinnedRoomIds }
                .thenByDescending { it.squad }
        )
    }
    val filteredPublicRooms = remember(publicRooms, searchQuery) {
        val q = searchQuery.trim().lowercase()
        publicRooms.filter { q.isEmpty() || it.title.lowercase().contains(q) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AdiModuleTopBar(
                titleAr = "الرسائل",
                codeEn = "ADI CONNECT",
                onBack = onBack
            )

            // Inline collapsible Squad drawer: pushes chats downward when pulled left (never an overlay)
            if (filter == RoomFilter.ALL && searchQuery.trim().isEmpty()) {
                InlineSwipeableSquadDrawer(
                    members = mySquad,
                    editable = true,
                    friends = friends,
                    busy = squadBusy,
                    hasSquadGroup = activeSquadGroup != null,
                    squadGroupMemberCount = activeSquadGroup?.memberUids?.size ?: 0,
                    onCreateOrOpenSquadGroup = onCreateOrOpenSquadGroup,
                    onOpenMemberProfile = onOpenUserProfile,
                    onSaveSlot = onSaveSquadSlot,
                    onDeleteSlot = onDeleteSquadSlot
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Notification Permission Prompt (Android 13+ only when missing)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    item {
                        AdiGlassCard(
                            accentBorder = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                            contentPadding = 12.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.tertiary)
                                Text(
                                    text = "فعّل الإشعارات لتصلك تنبيهات الرسائل فوراً.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                ) { Text("تفعيل") }
                            }
                        }
                    }
                }

                // Clean Search Bar
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "ابحث عن شخص أو محادثة...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("connect_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "مسح البحث",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Stories / Statuses Bar (Photo & Short Video via Cloudinary)
                item {
                    ConnectStatusesBar(
                        myProfile = myProfile,
                        currentUserId = currentUserId,
                        statuses = statuses,
                        busy = busy,
                        onCreateStatus = onCreateStatus,
                        onCreateMediaStatus = onCreateMediaStatus,
                        onReplyToStatus = onReplyToStatus,
                        onMarkViewed = onMarkStatusViewed,
                        onDeleteStatus = onDeleteStatus,
                        onOpenUserProfile = onOpenUserProfile
                    )
                }

                // Compact Filter Pills
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RoomFilter.entries.forEach { rf ->
                            val selected = filter == rf
                            val showReqBadge = rf == RoomFilter.REQUESTS && pendingIncomingCount > 0
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                                        else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) primary.copy(alpha = 0.78f)
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(50.dp)
                                    )
                                    .clickable { filter = rf }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("connect_filter_${rf.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = rf.labelAr,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (showReqBadge) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$pendingIncomingCount",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pinned Saved Messages ("ملاحظاتي") Card
                if (filter == RoomFilter.ALL || filter == RoomFilter.DIRECT) {
                    val savedQueryOk = searchQuery.trim().isEmpty() || "ملاحظاتي".contains(searchQuery.trim(), ignoreCase = true) || "محفوظة".contains(searchQuery.trim(), ignoreCase = true)
                    if (savedQueryOk) {
                        item(key = "pinned_saved_messages") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                                    .border(
                                        width = if (isSavedPinned) 1.4.dp else 1.dp,
                                        color = primary.copy(alpha = if (isSavedPinned) 0.85f else 0.55f),
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                    .combinedClickable(
                                        onClick = onOpenSavedMessages,
                                        onLongClick = { showSavedOptionsSheet = true }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("connect_saved_messages_card")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(primary.copy(alpha = 0.18f))
                                            .border(1.5.dp, primary.copy(alpha = 0.85f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bookmark,
                                            contentDescription = "ملاحظاتي",
                                            tint = primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "ملاحظاتي (الرسائل المحفوظة)",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isSavedPinned) {
                                                Icon(
                                                    imageVector = Icons.Default.PushPin,
                                                    contentDescription = "مثبتة",
                                                    tint = primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = savedMessagesRoom?.lastMessageText?.ifBlank { null }
                                                ?: "مساحتك الشخصية لحفظ النصوص والصور والفيديوهات والملفات",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filter == RoomFilter.REQUESTS) {
                    val incomingPending = friendRequests.filter {
                        it.toUid == currentUserId && FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
                    }
                    val outgoingPending = friendRequests.filter {
                        it.fromUid == currentUserId && FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
                    }
                    if (incomingPending.isEmpty() && outgoingPending.isEmpty()) {
                        item {
                            AdiEmptyState(
                                icon = Icons.Default.PersonAdd,
                                title = "لا توجد طلبات صداقة حالياً",
                                subtitle = "اضغط زر (+) بالأسفل لإرسال طلب صداقة عبر \u2066@username\u2069."
                            )
                        }
                    } else {
                        if (incomingPending.isNotEmpty()) {
                            item {
                                Text(
                                    text = "طلبات واردة (${incomingPending.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = primary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            items(incomingPending, key = { "in_${it.id}" }) { req ->
                                AdiGlassCard(
                                    contentPadding = 12.dp,
                                    onClick = { onOpenUserProfile(req.fromUid) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ConnectAvatar(req.fromName, req.fromPhotoUrl, size = 44.dp, accent = primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = req.fromName,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                com.example.ui.components.VerifiedBadge(
                                                    isVerified = req.fromUid in verifiedPeerUids,
                                                    size = 14.dp
                                                )
                                            }
                                            val formattedFromUser = com.example.core.ConnectQrHelper.formatUsername(req.fromUsername)
                                            if (formattedFromUser.isNotBlank()) {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = formattedFromUser,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                                        ),
                                                        color = primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Button(
                                            onClick = { onAcceptFriendRequest(req) },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("accept_friend_req_${req.id}")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("قبول")
                                        }
                                        IconButton(
                                            onClick = { onDeclineOrCancelRequest(req) },
                                            modifier = Modifier.testTag("decline_friend_req_${req.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "رفض الطلب",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (outgoingPending.isNotEmpty()) {
                            item {
                                Text(
                                    text = "طلبات أرسلتها (${outgoingPending.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            items(outgoingPending, key = { "out_${it.id}" }) { req ->
                                AdiGlassCard(
                                    contentPadding = 12.dp,
                                    onClick = { onOpenUserProfile(req.toUid) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ConnectAvatar(req.toName, req.toPhotoUrl, size = 44.dp, accent = secondary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = req.toName,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                com.example.ui.components.VerifiedBadge(
                                                    isVerified = req.toUid in verifiedPeerUids,
                                                    size = 14.dp
                                                )
                                            }
                                            Text("بانتظار الموافقة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { onDeclineOrCancelRequest(req) }) {
                                            Text("إلغاء", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (filter == RoomFilter.PUBLIC) {
                    when (publicRoomsState) {
                        UiState.Loading -> item {
                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        is UiState.Error -> item { AdiErrorBanner(message = publicRoomsState.message) }
                        is UiState.Success -> {
                            if (filteredPublicRooms.isEmpty()) {
                                item {
                                    AdiEmptyState(
                                        icon = Icons.Default.Public,
                                        title = "لا توجد غرف عامة بعد",
                                        subtitle = "اضغط زر (+) بالأسفل لإنشاء غرفة عامة جديدة."
                                    )
                                }
                            } else {
                                items(filteredPublicRooms, key = { "pub_${it.id}" }) { room ->
                                    val joined = currentUserId in room.memberUids
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                                            .border(1.dp, primary.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                                            .clickable { if (joined) onOpenRoom(room.id) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            ConnectAvatar(room.title, room.photoUrl, size = 46.dp, accent = primary)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = room.title.ifBlank { "غرفة عامة" },
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${room.memberUids.size} مشارك · غرفة عامة",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (joined) {
                                                OutlinedButton(onClick = { onOpenRoom(room.id) }) { Text("فتح") }
                                            } else {
                                                Button(onClick = { onJoinPublicRoom(room) }) { Text("انضمام") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    when (roomsState) {
                        UiState.Loading -> item {
                            Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        is UiState.Error -> item { AdiErrorBanner(message = roomsState.message) }
                        is UiState.Success -> {
                            if (filteredRooms.isEmpty()) {
                                item {
                                    AdiEmptyState(
                                        icon = Icons.Default.Forum,
                                        title = if (rooms.isEmpty()) "لا توجد محادثات بعد" else "لا توجد نتائج مطابقة",
                                        subtitle = "اضغط زر (+) في الأسفل لإضافة صديق أو بدء مجموعة."
                                    )
                                }
                            } else {
                                items(
                                    items = filteredRooms,
                                    key = { it.id.ifBlank { "room_${it.directKey}_${it.title.hashCode()}" } }
                                ) { room ->
                                    val rType = ConnectRoomType.fromRaw(room.roomType)
                                    val isGroup = rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC
                                    val peerUid = room.peerUid(currentUserId)
                                    val isUnread = room.id in unreadRoomIds
                                    val isMuted = room.id in mutedRoomIds
                                    val isPinned = room.id in pinnedRoomIds
                                    val isSquadGroup = room.squad
                                    val hasLiveCall = activeCalls.any {
                                        it.roomId == room.id && (it.status == "RINGING" || it.status == "ACTIVE")
                                    }
                                    val realTitle = room.displayTitleFor(currentUserId)
                                    val alias = peerUid?.let { contactAliases[it].orEmpty() }.orEmpty()
                                    val title = if (!isGroup && alias.isNotBlank()) alias else realTitle
                                    val photo = room.displayPhotoFor(currentUserId)
                                    val timeText = room.lastMessageAt?.toDate()?.let {
                                        AdiTimeFormatter.formatRoomTimestamp(it)
                                    }.orEmpty()
                                    val ringAccent = if (isSquadGroup || isGroup) secondary else primary
                                    val cardBorder = when {
                                        isSquadGroup -> Brush.horizontalGradient(
                                            listOf(primary.copy(alpha = 0.85f), secondary.copy(alpha = 0.90f))
                                        )
                                        isPinned -> Brush.horizontalGradient(
                                            listOf(primary.copy(alpha = 0.75f), primary.copy(alpha = 0.45f))
                                        )
                                        isUnread -> Brush.horizontalGradient(
                                            listOf(ringAccent.copy(alpha = 0.85f), ringAccent.copy(alpha = 0.65f))
                                        )
                                        hasLiveCall -> Brush.horizontalGradient(
                                            listOf(primary.copy(alpha = 0.85f), primary.copy(alpha = 0.65f))
                                        )
                                        else -> Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                            )
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(
                                                if (isSquadGroup) {
                                                    Brush.horizontalGradient(
                                                        listOf(
                                                            secondary.copy(alpha = 0.14f),
                                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
                                                        )
                                                    )
                                                } else {
                                                    Brush.horizontalGradient(
                                                        listOf(
                                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
                                                        )
                                                    )
                                                }
                                            )
                                            .border(if (isSquadGroup || isPinned) 1.3.dp else 1.dp, cardBorder, RoundedCornerShape(18.dp))
                                            .combinedClickable(
                                                onClick = { onOpenRoom(room.id) },
                                                onLongClick = { roomOptionsTarget = room }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("connect_room_card_${room.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            // Avatar: outer Box is unclipped so top-right online dot displays completely
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clickable(enabled = !isGroup && peerUid != null) {
                                                        peerUid?.let(onOpenUserProfile)
                                                    }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .align(Alignment.Center)
                                                        .clip(CircleShape)
                                                        .border(
                                                            width = if (isUnread) 2.dp else 1.2.dp,
                                                            color = if (isUnread || isGroup) ringAccent.copy(alpha = 0.85f)
                                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                                            shape = CircleShape
                                                        )
                                                        .padding(2.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    ConnectAvatar(
                                                        displayName = title,
                                                        photoUrl = photo,
                                                        size = 46.dp,
                                                        accent = ringAccent
                                                    )
                                                }
                                                val isPeerOnline = !isGroup && peerUid != null && peerUid in onlinePeerUids
                                                if (isPeerOnline) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .offset(x = (-1).dp, y = 1.dp)
                                                            .size(13.dp)
                                                            .background(Color(0xFF22C55E), CircleShape)
                                                            .border(2.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                                    )
                                                }
                                            }

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    if (rType == ConnectRoomType.PUBLIC) {
                                                        Icon(Icons.Default.Public, null, Modifier.size(14.dp), tint = primary)
                                                    } else if (rType == ConnectRoomType.GROUP) {
                                                        Icon(Icons.Default.Group, null, Modifier.size(14.dp), tint = secondary)
                                                    }
                                                    Text(
                                                        text = title,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (!isGroup && peerUid != null && peerUid in verifiedPeerUids) {
                                                        com.example.ui.components.VerifiedBadge(
                                                            isVerified = true,
                                                            size = 15.dp
                                                        )
                                                    }
                                                    if (isSquadGroup) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(999.dp))
                                                                .background(secondary.copy(alpha = 0.22f))
                                                                .border(0.8.dp, secondary.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                                        ) {
                                                            Text(
                                                                text = "سكواد ${room.memberUids.size}/4",
                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                    fontSize = 9.5.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                ),
                                                                color = secondary
                                                            )
                                                        }
                                                    }
                                                    if (isPinned) {
                                                        Icon(
                                                            Icons.Default.PushPin,
                                                            contentDescription = "مثبتة",
                                                            tint = primary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                    if (isMuted) {
                                                        Icon(
                                                            Icons.Default.NotificationsOff,
                                                            contentDescription = "مكتومة",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (hasLiveCall) {
                                                        "مكالمة نشطة الآن"
                                                    } else {
                                                        room.lastMessageText.ifBlank {
                                                            if (isGroup) "مجموعة (${room.memberUids.size} أعضاء)" else "ابدأ المحادثة"
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = when {
                                                        hasLiveCall -> primary
                                                        isUnread -> MaterialTheme.colorScheme.onSurface
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                if (timeText.isNotBlank()) {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            text = timeText,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontSize = 11.sp
                                                            ),
                                                            color = if (isUnread) ringAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                if (isUnread) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(if (isGroup) secondary else primary)
                                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "جديد",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = Color.Black
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating (+) Action Button at bottom corner
        FloatingActionButton(
            onClick = { showQuickActionsSheet = true },
            shape = CircleShape,
            containerColor = primary,
            contentColor = Color.Black,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(18.dp)
                .testTag("connect_fab_quick_actions")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "إضافات سريعة",
                modifier = Modifier.size(26.dp)
            )
        }
    }

    // Quick Actions Bottom Sheet triggered by (+) FAB
    if (showQuickActionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuickActionsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "إجراءات سريعة",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )

                QuickActionRow(
                    icon = Icons.Default.People,
                    title = "الأصدقاء والطلبات",
                    subtitle = if (pendingIncomingCount > 0) "لديك $pendingIncomingCount طلب جديد" else "ابحث عبر \u2066@username\u2069 أو أدر أصدقاءك",
                    accent = secondary,
                    badgeCount = pendingIncomingCount,
                    onClick = {
                        showQuickActionsSheet = false
                        showFriendsSheet = true
                    }
                )
                QuickActionRow(
                    icon = Icons.Default.PersonAdd,
                    title = "دعوة أو إضافة برمز",
                    subtitle = "أدخل رمز دعوة لبدء محادثة أو الانضمام",
                    accent = primary,
                    onClick = {
                        showQuickActionsSheet = false
                        prefillInvite = ""
                        showInviteDialog = true
                    }
                )
                QuickActionRow(
                    icon = Icons.Default.GroupAdd,
                    title = "مجموعة أو غرفة عامة",
                    subtitle = "أنشئ مساحة محادثة جديدة",
                    accent = secondary,
                    onClick = {
                        showQuickActionsSheet = false
                        showCreateGroupDialog = true
                    }
                )
                QuickActionRow(
                    icon = Icons.Default.QrCode2,
                    title = "بطاقة وماسح QR",
                    subtitle = "شارك بطاقتك أو امسح رمز صديق",
                    accent = primary,
                    onClick = {
                        showQuickActionsSheet = false
                        showQrDialog = true
                    }
                )
                QuickActionRow(
                    icon = Icons.Default.Person,
                    title = "ملفي الشخصي",
                    subtitle = myProfile.displayName.ifBlank { "تعديل الاسم والصورة" },
                    accent = secondary,
                    onClick = {
                        showQuickActionsSheet = false
                        showProfileSheet = true
                    }
                )
                QuickActionRow(
                    icon = Icons.Default.Settings,
                    title = "الإعدادات والخصوصية",
                    subtitle = "الإشعارات، الخصوصية، وقائمة الحظر",
                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = {
                        showQuickActionsSheet = false
                        showSettingsSheet = true
                    }
                )
            }
        }
    }

    // Long-press Room Options BottomSheet (ModalBottomSheet):
    // - Direct user: [عرض الملف الشخصي، إرسال رسالة، كتم/تفعيل الإشعارات، حظر/إلغاء الحظر، حذف]
    // - Group / Public: [فتح المجموعة، كتم/تفعيل الإشعارات، مغادرة، حذف (للمشرف/المؤسس فقط)]
    roomOptionsTarget?.let { targetRoom ->
        val rType = ConnectRoomType.fromRaw(targetRoom.roomType)
        val isGroup = rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC
        val isOwner = targetRoom.isOwner(currentUserId)
        val isAdmin = targetRoom.isAdmin(currentUserId)
        val peerUid = targetRoom.peerUid(currentUserId)
        val realName = targetRoom.displayTitleFor(currentUserId)
        val currentAlias = peerUid?.let { contactAliases[it].orEmpty() }.orEmpty()
        val displayTitle = if (!isGroup && currentAlias.isNotBlank()) currentAlias else realName
        val isMuted = targetRoom.id in mutedRoomIds
        val isPinned = targetRoom.id in pinnedRoomIds
        val isPeerBlocked = peerUid != null && peerUid in blockedSet
        val peerPhoto = targetRoom.displayPhotoFor(currentUserId)
        ModalBottomSheet(
            onDismissRequest = { roomOptionsTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    ConnectAvatar(
                        displayName = displayTitle,
                        photoUrl = peerPhoto,
                        size = 40.dp,
                        accent = if (isGroup) secondary else primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                targetRoom.squad -> "خيارات مجموعة السكواد"
                                isGroup -> "خيارات المجموعة"
                                else -> "خيارات المحادثة"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Pin / Unpin (available for ALL chat types: DMs, groups, squad groups, saved messages)
                QuickActionRow(
                    icon = Icons.Default.PushPin,
                    title = if (isPinned) "إلغاء التثبيت" else "تثبيت",
                    subtitle = if (isPinned) "إزالة من أعلى قائمة المراسلة" else "تثبيت في أعلى قائمة المراسلة",
                    accent = primary,
                    onClick = {
                        roomOptionsTarget = null
                        onTogglePinRoom(targetRoom.id, !isPinned)
                    }
                )

                if (isGroup) {
                    QuickActionRow(
                        icon = Icons.Default.Group,
                        title = "فتح المجموعة",
                        subtitle = "الدخول إلى محادثة ${targetRoom.title}",
                        accent = primary,
                        onClick = {
                            roomOptionsTarget = null
                            onOpenRoom(targetRoom.id)
                        }
                    )
                    QuickActionRow(
                        icon = if (isMuted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                        title = if (isMuted) "تفعيل الإشعارات" else "كتم الإشعارات",
                        subtitle = if (isMuted) "إعادة استقبال تنبيهات هذه المجموعة" else "إيقاف تنبيهات هذه المجموعة مؤقتاً",
                        accent = secondary,
                        onClick = {
                            roomOptionsTarget = null
                            onToggleMute(targetRoom.id)
                        }
                    )
                    if (!isOwner) {
                        QuickActionRow(
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            title = "مغادرة المجموعة",
                            subtitle = "الخروج من قائمة الأعضاء",
                            accent = MaterialTheme.colorScheme.error,
                            onClick = {
                                roomOptionsTarget = null
                                confirmLeaveGroupTarget = targetRoom
                            }
                        )
                    }
                    if (isOwner || isAdmin) {
                        QuickActionRow(
                            icon = Icons.Default.Delete,
                            title = "حذف المجموعة",
                            subtitle = "متاح للمؤسس والمشرفين فقط",
                            accent = MaterialTheme.colorScheme.error,
                            onClick = {
                                roomOptionsTarget = null
                                confirmDeleteRoomTarget = targetRoom
                            }
                        )
                    }
                } else {
                    if (!peerUid.isNullOrBlank()) {
                        QuickActionRow(
                            icon = Icons.Default.Person,
                            title = "عرض الملف الشخصي",
                            subtitle = "مشاهدة البانر والنبذة وعدد الأصدقاء",
                            accent = primary,
                            onClick = {
                                roomOptionsTarget = null
                                onOpenUserProfile(peerUid)
                            }
                        )
                    }
                    QuickActionRow(
                        icon = Icons.Default.Forum,
                        title = "إرسال رسالة",
                        subtitle = "فتح المحادثة المباشرة",
                        accent = secondary,
                        onClick = {
                            roomOptionsTarget = null
                            onOpenRoom(targetRoom.id)
                        }
                    )
                    QuickActionRow(
                        icon = if (isMuted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                        title = if (isMuted) "تفعيل الإشعارات" else "كتم الإشعارات",
                        subtitle = if (isMuted) "إعادة استقبال تنبيهات هذه المحادثة" else "إيقاف تنبيهات هذه المحادثة",
                        accent = secondary,
                        onClick = {
                            roomOptionsTarget = null
                            onToggleMute(targetRoom.id)
                        }
                    )
                    if (!peerUid.isNullOrBlank()) {
                        if (isPeerBlocked) {
                            QuickActionRow(
                                icon = Icons.Default.Check,
                                title = "إلغاء الحظر",
                                subtitle = "السماح بالمراسلة مجدداً",
                                accent = primary,
                                onClick = {
                                    roomOptionsTarget = null
                                    onUnblockUser(peerUid)
                                }
                            )
                        } else {
                            QuickActionRow(
                                icon = Icons.Default.Block,
                                title = "حظر المستخدم",
                                subtitle = "منع التواصل المباشر وإخفاء المحادثة",
                                accent = MaterialTheme.colorScheme.error,
                                onClick = {
                                    roomOptionsTarget = null
                                    onBlockUser(peerUid, realName, peerPhoto, "حظر من قائمة الرسائل")
                                }
                            )
                        }
                    }
                    QuickActionRow(
                        icon = Icons.Default.Delete,
                        title = "حذف",
                        subtitle = "حذف هذه المحادثة",
                        accent = MaterialTheme.colorScheme.error,
                        onClick = {
                            roomOptionsTarget = null
                            confirmDeleteRoomTarget = targetRoom
                        }
                    )
                }
            }
        }
    }

    if (showSavedOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSavedOptionsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ملاحظاتي (الرسائل المحفوظة)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                QuickActionRow(
                    icon = Icons.Default.PushPin,
                    title = if (isSavedPinned) "إلغاء التثبيت" else "تثبيت",
                    subtitle = if (isSavedPinned) "إزالة من أعلى قائمة المراسلة" else "تثبيت في أعلى قائمة المراسلة",
                    accent = primary,
                    onClick = {
                        showSavedOptionsSheet = false
                        onTogglePinRoom(savedRoomId, !isSavedPinned)
                    }
                )
                QuickActionRow(
                    icon = Icons.Default.Bookmark,
                    title = "فتح ملاحظاتي",
                    subtitle = "الوصول إلى النصوص والوسائط المحفوظة",
                    accent = secondary,
                    onClick = {
                        showSavedOptionsSheet = false
                        onOpenSavedMessages()
                    }
                )
            }
        }
    }

    confirmLeaveGroupTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmLeaveGroupTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("مغادرة المجموعة؟") },
            text = { Text("هل تريد مغادرة «${target.title}»؟") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLeaveGroupTarget = null
                        onLeaveGroup(target)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("مغادرة") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeaveGroupTarget = null }) { Text("إلغاء") }
            }
        )
    }

    confirmDeleteRoomTarget?.let { target ->
        val isGrp = ConnectRoomType.fromRaw(target.roomType) != ConnectRoomType.DIRECT
        AlertDialog(
            onDismissRequest = { confirmDeleteRoomTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (isGrp) "حذف المجموعة؟" else "حذف المحادثة؟") },
            text = {
                Text(
                    if (isGrp) "سيتم حذف «${target.title}» نهائياً."
                    else "سيتم حذف هذه المحادثة مع «${target.displayTitleFor(currentUserId)}»."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteRoomTarget = null
                        onDeleteRoom(target)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteRoomTarget = null }) { Text("إلغاء") }
            }
        )
    }

    aliasDialogTarget?.let { (uid, realName, currentAlias) ->
        LocalAliasDialog(
            realName = realName,
            currentAlias = currentAlias,
            onSave = { next ->
                onSetContactAlias(uid, next)
                aliasDialogTarget = null
            },
            onDismiss = { aliasDialogTarget = null }
        )
    }

    if (showInviteDialog) {
        InviteDialog(
            myProfile = myProfile,
            initialCode = prefillInvite,
            busy = busy,
            onRedeem = { code -> onRedeemInvite(code) { showInviteDialog = false } },
            onDismiss = { showInviteDialog = false }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            busy = busy,
            onCreate = { title, photoUrl, isPublic ->
                onCreateGroupOrPublic(title, photoUrl, isPublic) { showCreateGroupDialog = false }
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }

    if (showProfileSheet) {
        ConnectProfileSheet(
            profile = myProfile,
            busy = busy,
            usernameAvailability = usernameAvailability,
            onCheckUsername = onCheckUsernameAvailability,
            onSave = { name, username, bio, status, photo, banner, offsetY, zoom ->
                onUpdateProfile(name, username, bio, status, photo, banner, offsetY, zoom) {
                    onResetUsernameAvailability()
                    showProfileSheet = false
                }
            },
            onOpenQr = {
                onResetUsernameAvailability()
                showProfileSheet = false
                showQrDialog = true
            },
            onDismiss = {
                onResetUsernameAvailability()
                showProfileSheet = false
            }
        )
    }

    if (showQrDialog) {
        ConnectQrDialog(
            profile = myProfile,
            onDecodedQr = onHandleQrPayload,
            onDismiss = { showQrDialog = false }
        )
    }

    if (showFriendsSheet) {
        ConnectFriendsSheet(
            currentUserId = currentUserId,
            friends = friends,
            requests = friendRequests,
            searchResult = searchResult,
            searching = searching,
            searchError = searchError,
            onSearch = onSearchUsername,
            onClearSearch = onClearUsernameSearch,
            onSendRequest = onSendFriendRequest,
            onAcceptRequest = onAcceptFriendRequest,
            onDeclineOrCancel = onDeclineOrCancelRequest,
            onRemoveFriend = onRemoveFriend,
            onOpenChat = onOpenChatWithFriend,
            onOpenQr = {
                showFriendsSheet = false
                showQrDialog = true
            },
            onOpenUserProfile = onOpenUserProfile,
            verifiedPeerUids = verifiedPeerUids,
            onlinePeerUids = onlinePeerUids,
            onDismiss = {
                onClearUsernameSearch()
                showFriendsSheet = false
            }
        )
    }

    if (showSettingsSheet) {
        ConnectSettingsSheet(
            profile = myProfile,
            blockedCount = blockedUsers.size,
            onSave = onUpdatePrivacyAndNotifications,
            onOpenBlocked = { showBlockedSheet = true },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showBlockedSheet) {
        BlockedUsersSheet(
            blockedUsers = blockedUsers,
            onUnblock = onUnblockUser,
            onDismiss = { showBlockedSheet = false }
        )
    }

    renderViewedProfileSheet()
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeCount > 0) {
            Badge(containerColor = MaterialTheme.colorScheme.primary) {
                Text("$badgeCount", color = Color.Black)
            }
        }
    }
}
