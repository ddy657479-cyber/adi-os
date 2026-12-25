package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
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
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiErrorBanner
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

private enum class RoomFilter(val labelAr: String) {
    ALL("الكل"),
    DIRECT("خاصة"),
    GROUP("مجموعات"),
    PUBLIC("عامة")
}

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
    roomThemeVersion: Int,
    getRoomTheme: (String) -> RoomThemeConfig,
    searchResult: ConnectProfile?,
    searching: Boolean,
    searchError: String?,
    pendingInviteCode: String?,
    busy: Boolean,
    voiceRecorder: ConnectVoiceRecorder,
    voicePlayer: ConnectVoicePlayer,
    voicePlaybackState: VoicePlaybackState,
    onConsumePendingInvite: () -> Unit,
    onOpenRoom: (String) -> Unit,
    onCloseRoom: () -> Unit,
    onStartCall: (ConnectRoom) -> Unit,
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
    onMarkStatusViewed: (ConnectStatus) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onSearchUsername: (String) -> Unit,
    onHandleQrPayload: (String) -> Unit,
    onSendFriendRequest: (ConnectProfile) -> Unit,
    onAcceptFriendRequest: (ConnectFriendRequest) -> Unit,
    onDeclineOrCancelRequest: (ConnectFriendRequest) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onOpenChatWithFriend: (ConnectFriend) -> Unit,
    onSendMessage: (ConnectRoom, String, ConnectMessage?, () -> Unit) -> Unit,
    onSendSticker: (ConnectRoom, ConnectSticker, ConnectMessage?) -> Unit,
    onSendVoiceClip: (ConnectRoom, RecordedVoiceClip, ConnectMessage?, () -> Unit) -> Unit,
    onTogglePlayVoice: (String, ConnectMessage) -> Unit,
    onEditMessage: (String, String, String, () -> Unit) -> Unit,
    onPinMessage: (ConnectRoom, ConnectMessage) -> Unit,
    onUnpinMessage: (ConnectRoom, String?) -> Unit,
    onToggleReaction: (String, ConnectMessage, String) -> Unit,
    onDeleteMessageForMe: (String, String) -> Unit,
    onDeleteMessageForEveryone: (String, String) -> Unit,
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
    var showInviteDialog by remember { mutableStateOf(false) }
    var prefillInvite by remember { mutableStateOf("") }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showFriendsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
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

    if (selectedRoom != null) {
        val activeTheme = remember(selectedRoom.id, roomThemeVersion) {
            getRoomTheme(selectedRoom.id)
        }
        val activeGroupCall = remember(activeCalls, selectedRoom.id, currentUserId) {
            activeCalls.firstOrNull {
                it.roomId == selectedRoom.id &&
                    it.callType == "GROUP" &&
                    (it.status == "RINGING" || it.status == "ACTIVE") &&
                    currentUserId !in it.participantUids
            }
        }
        ConnectChatScreen(
            room = selectedRoom,
            currentUserId = currentUserId,
            messagesState = messagesState,
            typingUsers = typingUsers,
            friends = friends,
            themeConfig = activeTheme,
            isMuted = selectedRoom.id in mutedRoomIds,
            busy = busy,
            voiceRecorder = voiceRecorder,
            voicePlayer = voicePlayer,
            voicePlaybackState = voicePlaybackState,
            activeGroupCall = activeGroupCall,
            onBack = onCloseRoom,
            onStartCall = { onStartCall(selectedRoom) },
            onJoinGroupCall = onJoinGroupCall,
            onSendMessage = { text, reply, onSent -> onSendMessage(selectedRoom, text, reply, onSent) },
            onSendSticker = { sticker, reply -> onSendSticker(selectedRoom, sticker, reply) },
            onSendVoiceClip = { clip, reply, onSent -> onSendVoiceClip(selectedRoom, clip, reply, onSent) },
            onTogglePlayVoice = { msg -> onTogglePlayVoice(selectedRoom.id, msg) },
            onEditMessage = { msgId, text, onDone -> onEditMessage(selectedRoom.id, msgId, text, onDone) },
            onPinMessage = { msg -> onPinMessage(selectedRoom, msg) },
            onUnpinMessage = { msgId -> onUnpinMessage(selectedRoom, msgId) },
            onToggleReaction = { msg, emoji -> onToggleReaction(selectedRoom.id, msg, emoji) },
            onDeleteMessageForMe = { msgId -> onDeleteMessageForMe(selectedRoom.id, msgId) },
            onDeleteMessageForEveryone = { msgId -> onDeleteMessageForEveryone(selectedRoom.id, msgId) },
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
            onDeleteRoom = { onDeleteRoom(selectedRoom) }
        )
        return
    }

    BackHandler { onBack() }

    val blockedSet = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val filteredRooms = remember(rooms, searchQuery, filter, blockedSet) {
        rooms.filter { room ->
            val type = ConnectRoomType.fromRaw(room.roomType)
            val peer = room.peerUid(currentUserId)
            val notBlockedDm = peer == null || peer !in blockedSet
            val typeOk = when (filter) {
                RoomFilter.ALL -> true
                RoomFilter.DIRECT -> type == ConnectRoomType.DIRECT
                RoomFilter.GROUP -> type == ConnectRoomType.GROUP
                RoomFilter.PUBLIC -> false
            }
            val q = searchQuery.trim().lowercase()
            val queryOk = q.isEmpty() ||
                room.displayTitleFor(currentUserId).lowercase().contains(q) ||
                room.lastMessageText.lowercase().contains(q)
            notBlockedDm && typeOk && queryOk
        }
    }
    val filteredPublicRooms = remember(publicRooms, searchQuery) {
        val q = searchQuery.trim().lowercase()
        publicRooms.filter { q.isEmpty() || it.title.lowercase().contains(q) }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val previewBanner = if (LocalInspectionMode.current) painterResource(R.drawable.img_adi_connect) else null

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "الاتصال الآمن",
            codeEn = "ADI CONNECT",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                )
                            ),
                            RoundedCornerShape(24.dp)
                        )
                ) {
                    AsyncImage(
                        model = R.drawable.img_adi_connect,
                        contentDescription = "بانر ADI CONNECT",
                        placeholder = previewBanner,
                        error = previewBanner,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.85f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        AdiBadgePill("دردشة فورية · صوت · سمات · QR", MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "تواصل آمن مع أصدقائك ومجموعاتك والغرف العامة",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            // Notification Permission Prompt (Android 13+)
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
                                text = "فعّل الإشعارات لتصلك تنبيهات الرسائل وطلبات الصداقة فوراً.",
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

            // Personal Profile Card + Friends/QR/Settings Shortcuts
            item {
                AdiGlassCard(contentPadding = 10.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showProfileSheet = true }
                                .testTag("connect_profile_card_button")
                        ) {
                            ConnectAvatar(myProfile.displayName, myProfile.photoUrl, size = 44.dp)
                            Column {
                                Text(myProfile.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = myProfile.handleDisplay,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showFriendsSheet = true },
                            modifier = Modifier.testTag("connect_friends_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (pendingIncomingCount > 0) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text("$pendingIncomingCount", color = MaterialTheme.colorScheme.onPrimary)
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.People, contentDescription = "الأصدقاء والطلبات", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(
                            onClick = { showQrDialog = true },
                            modifier = Modifier.testTag("connect_qr_button")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = "بطاقة QR", tint = MaterialTheme.colorScheme.secondary)
                        }
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("connect_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "الإعدادات والخصوصية", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // 24h User Statuses (Stories) Strip
            item {
                ConnectStatusesBar(
                    myProfile = myProfile,
                    currentUserId = currentUserId,
                    statuses = statuses,
                    busy = busy,
                    onCreateStatus = onCreateStatus,
                    onMarkViewed = onMarkStatusViewed,
                    onDeleteStatus = onDeleteStatus
                )
            }

            // Primary Action Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdiGlowButton(
                        text = "دعوة / إضافة",
                        icon = Icons.Default.PersonAdd,
                        onClick = {
                            prefillInvite = ""
                            showInviteDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connect_invite_button")
                    )
                    AdiGlowButton(
                        text = "مجموعة / غرفة",
                        icon = Icons.Default.GroupAdd,
                        secondaryStyle = true,
                        onClick = { showCreateGroupDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connect_new_group_button")
                    )
                }
            }

            // Search & Filter Tabs (including PUBLIC discovery)
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "مسح البحث")
                            }
                        }
                    },
                    placeholder = { Text("ابحث في المحادثات أو الغرف العامة...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoomFilter.entries.forEach { rf ->
                        FilterChip(
                            selected = filter == rf,
                            onClick = { filter = rf },
                            label = { Text(rf.labelAr) }
                        )
                    }
                }
            }

            if (filter == RoomFilter.PUBLIC) {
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
                                    subtitle = "أنشئ أول غرفة عامة ليتمكن مستخدمو ADI OS من اكتشافها والانضمام إليها."
                                )
                            }
                        } else {
                            items(filteredPublicRooms, key = { "pub_${it.id}" }) { room ->
                                val joined = currentUserId in room.memberUids
                                AdiGlassCard(
                                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                    contentPadding = 12.dp
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ConnectAvatar(room.title, room.photoUrl, size = 46.dp, accent = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(room.title.ifBlank { "غرفة عامة" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    title = if (rooms.isEmpty()) "لا توجد محادثات حقيقية بعد" else "لا توجد نتائج مطابقة",
                                    subtitle = "أضف صديقاً عبر @username أو رمز QR أو الدعوة، أو أنشئ مجموعة أو غرفة عامة."
                                )
                            }
                        } else {
                            items(filteredRooms, key = { it.id }) { room ->
                                val rType = ConnectRoomType.fromRaw(room.roomType)
                                val isGroup = rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC
                                val isUnread = room.id in unreadRoomIds
                                val isMuted = room.id in mutedRoomIds
                                val title = room.displayTitleFor(currentUserId)
                                val photo = room.displayPhotoFor(currentUserId)
                                val timeText = room.lastMessageAt?.toDate()?.let { timeFmt.format(it) }.orEmpty()

                                AdiGlassCard(
                                    accentBorder = when {
                                        isUnread -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                        isGroup -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    },
                                    onClick = { onOpenRoom(room.id) },
                                    contentPadding = 12.dp,
                                    modifier = Modifier.testTag("connect_room_card_${room.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ConnectAvatar(
                                            displayName = title,
                                            photoUrl = photo,
                                            size = 48.dp,
                                            accent = if (isGroup) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    if (rType == ConnectRoomType.PUBLIC) {
                                                        Icon(Icons.Default.Public, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                                    } else if (rType == ConnectRoomType.GROUP) {
                                                        Icon(Icons.Default.Group, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
                                                    }
                                                    Text(
                                                        text = title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (isMuted) {
                                                        Icon(
                                                            Icons.Default.NotificationsOff,
                                                            contentDescription = "مكتومة",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                if (timeText.isNotBlank()) {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            text = timeText,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontSize = 10.sp
                                                            ),
                                                            color = if (isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = room.lastMessageText.ifBlank {
                                                        if (isGroup) "مجموعة جديدة (${room.memberUids.size} أعضاء)" else "ابدأ المحادثة الآن"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isUnread) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                                        Text("جديد", color = MaterialTheme.colorScheme.onPrimary, fontSize = 9.sp)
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
            onSave = { name, username, bio, status, photo, banner, offsetY, zoom ->
                onUpdateProfile(name, username, bio, status, photo, banner, offsetY, zoom) { showProfileSheet = false }
            },
            onOpenQr = {
                showProfileSheet = false
                showQrDialog = true
            },
            onDismiss = { showProfileSheet = false }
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
            onSendRequest = onSendFriendRequest,
            onAcceptRequest = onAcceptFriendRequest,
            onDeclineOrCancel = onDeclineOrCancelRequest,
            onRemoveFriend = onRemoveFriend,
            onOpenChat = onOpenChatWithFriend,
            onOpenQr = {
                showFriendsSheet = false
                showQrDialog = true
            },
            onDismiss = { showFriendsSheet = false }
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
}
