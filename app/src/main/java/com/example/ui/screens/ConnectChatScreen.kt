package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectNotificationHelper
import com.example.core.ConnectSticker
import com.example.core.ConnectVoicePlayer
import com.example.core.ConnectVoiceRecorder
import com.example.core.RecordedVoiceClip
import com.example.core.RoomThemeConfig
import com.example.core.VoicePlaybackState
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.MediaController
import android.widget.VideoView
import coil.compose.AsyncImage
import com.example.data.ConnectCall
import com.example.data.ConnectFriend
import com.example.data.ConnectMessage
import com.example.data.ConnectMessageType
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.example.data.ReportReason
import com.example.data.TypingStatus
import com.example.data.UiState
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiErrorBanner
import com.example.ui.components.AdiGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectChatScreen(
    room: ConnectRoom,
    currentUserId: String,
    messagesState: UiState<List<ConnectMessage>>,
    typingUsers: List<TypingStatus>,
    friends: List<ConnectFriend>,
    themeConfig: RoomThemeConfig,
    isMuted: Boolean,
    aliasName: String = "",
    peerProfile: com.example.data.ConnectProfile? = null,
    onSetContactAlias: (String, String) -> Unit = { _, _ -> },
    busy: Boolean,
    mediaUploadStatus: com.example.viewmodel.MediaUploadStatus? = null,
    failedMediaUpload: com.example.viewmodel.FailedMediaUpload? = null,
    largeMediaPrompt: com.example.viewmodel.LargeMediaPrompt? = null,
    onRetryFailedMediaUpload: () -> Unit = {},
    onDismissFailedMediaUpload: () -> Unit = {},
    onDismissLargeMediaPrompt: () -> Unit = {},
    voiceRecorder: ConnectVoiceRecorder,
    voicePlayer: ConnectVoicePlayer,
    voicePlaybackState: VoicePlaybackState,
    activeGroupCall: ConnectCall? = null,
    onBack: () -> Unit,
    onStartCall: () -> Unit,
    onStartVideoCall: () -> Unit = {},
    onJoinGroupCall: (ConnectCall) -> Unit,
    onSendMessage: (String, ConnectMessage?, () -> Unit) -> Unit,
    onSendSticker: (ConnectSticker, ConnectMessage?) -> Unit,
    onSendVoiceClip: (RecordedVoiceClip, ConnectMessage?, () -> Unit) -> Unit,
    onSendImage: (Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _ -> },
    onSendVideo: (Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _ -> },
    onSendFile: (Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _ -> },
    onSendDirectLinkCard: (String, String, Long, String, Boolean, String, Int, ConnectMessage?, () -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onLoadMediaFile: (ConnectMessage, (File) -> Unit) -> Unit = { _, _ -> },
    onTogglePlayVoice: (ConnectMessage) -> Unit,
    onEditMessage: (String, String, () -> Unit) -> Unit,
    onPinMessage: (ConnectMessage) -> Unit,
    onUnpinMessage: (String?) -> Unit,
    onToggleReaction: (ConnectMessage, String) -> Unit,
    onDeleteMessageForMe: (String) -> Unit,
    onDeleteMessageForEveryone: (String) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onApplyWallpaper: (Uri, Float) -> Unit,
    onUpdateWallpaperDim: (Float) -> Unit,
    onResetWallpaper: () -> Unit,
    onReportMessage: (String, String, String, ReportReason, String) -> Unit,
    onBlockUser: (String, String, String, String) -> Unit,
    onUpdateGroupTitle: (String) -> Unit,
    onUpdateGroupPhoto: (String) -> Unit,
    onAddFriendToGroup: (ConnectFriend) -> Unit,
    onRegenerateInvite: () -> Unit,
    onToggleAdmin: (String, Boolean) -> Unit,
    onRemoveMember: (String) -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteRoom: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val rType = ConnectRoomType.fromRaw(room.roomType)
    val isGroupLike = rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC
    val isPublic = rType == ConnectRoomType.PUBLIC
    val isAdmin = room.isAdmin(currentUserId)
    val isOwner = room.isOwner(currentUserId)
    val roomTitle = room.displayTitleFor(currentUserId)
    val effectiveRoomTitle = if (!isGroupLike && aliasName.isNotBlank()) aliasName else roomTitle
    val roomPhoto = room.displayPhotoFor(currentUserId)
    val peerUid = room.peerUid(currentUserId)
    val peerIsOnline = !isGroupLike && peerProfile?.showOnlineStatus == true && peerProfile.online

    var draft by remember { mutableStateOf("") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showRoomMenu by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showManageSheet by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }
    var confirmDeleteRoom by remember { mutableStateOf(false) }
    var confirmLeaveGroup by remember { mutableStateOf(false) }
    var reportingMessage by remember { mutableStateOf<ConnectMessage?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<ConnectMessage?>(null) }
    var replyTarget by remember { mutableStateOf<ConnectMessage?>(null) }
    var editTarget by remember { mutableStateOf<ConnectMessage?>(null) }
    var pinnedDismissed by remember(room.id, room.pinnedMessageId) { mutableStateOf(false) }
    var showPinnedSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var reactionsDetailMsg by remember { mutableStateOf<ConnectMessage?>(null) }
    var deletingMessage by remember { mutableStateOf<ConnectMessage?>(null) }
    var pendingStartCall by remember { mutableStateOf(false) }
    var viewingMediaUrl by remember { mutableStateOf<Pair<ConnectMessage, String>?>(null) }
    var viewingMediaFile by remember { mutableStateOf<Pair<ConnectMessage, File>?>(null) }
    var showManualLinkDialog by remember { mutableStateOf(false) }

    val callMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingStartCall) {
                pendingStartCall = false
                onStartCall()
            }
        } else {
            pendingStartCall = false
            Toast.makeText(context, "يرجى السماح بإذن الميكروفون لإجراء المكالمات الصوتية.", Toast.LENGTH_SHORT).show()
        }
    }

    val callVideoPermsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            onStartVideoCall()
        } else {
            Toast.makeText(context, "يرجى السماح بإذن الميكروفون والكاميرا لإجراء مكالمة الفيديو.", Toast.LENGTH_SHORT).show()
        }
    }

    val requestVoiceCall: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) onStartCall() else {
            pendingStartCall = true
            callMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val requestVideoCall: () -> Unit = {
        val micOk = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val camOk = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            onStartVideoCall()
        } else {
            val missing = buildList {
                if (!micOk) add(Manifest.permission.RECORD_AUDIO)
                if (!camOk) add(Manifest.permission.CAMERA)
            }.toTypedArray()
            callVideoPermsLauncher.launch(missing)
        }
    }

    val chatImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSendImage(uri, replyTarget) {
                replyTarget = null
            }
        }
    }

    val chatVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSendVideo(uri, replyTarget) {
                replyTarget = null
            }
        }
    }

    val chatFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSendFile(uri, replyTarget) {
                replyTarget = null
            }
        }
    }

    // Voice recording & preview state
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var previewClip by remember { mutableStateOf<RecordedVoiceClip?>(null) }

    val beginRecordingNow: () -> Unit = {
        voicePlayer.stop()
        voiceRecorder.startRecording(
            onMaxDurationReached = {
                if (isRecording) {
                    isRecording = false
                    voiceRecorder.stopRecording()
                        .onSuccess { previewClip = it }
                        .onFailure {
                            Toast.makeText(context, "تم الوصول للحد الأقصى للتسجيل (10 دقائق).", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
            .onSuccess {
                isRecording = true
                recordingSeconds = 0
                showEmojiPicker = false
            }
            .onFailure {
                Toast.makeText(context, it.localizedMessage ?: "تعذر بدء التسجيل الصوتي", Toast.LENGTH_SHORT).show()
            }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginRecordingNow()
        } else {
            Toast.makeText(context, "يرجى السماح بإذن الميكروفون لإرسال الرسائل الصوتية.", Toast.LENGTH_SHORT).show()
        }
    }

    val groupPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { onUpdateGroupPhoto(it) }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "تعذر معالجة الصورة", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordingSeconds++
            if (recordingSeconds >= ConnectVoiceRecorder.MAX_DURATION_SEC) {
                isRecording = false
                voiceRecorder.stopRecording()
                    .onSuccess { previewClip = it }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "خطأ في التسجيل", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancelRecording()
            onTypingChanged(false)
        }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val rawMessagesList = (messagesState as? UiState.Success)?.data.orEmpty()
    val messagesList = remember(rawMessagesList, currentUserId) {
        rawMessagesList.filter { !it.isHiddenFor(currentUserId) }
    }
    val pinnedItems = remember(room.pinnedMessages, room.pinnedMessageId, room.pinnedMessageText, room.pinnedByName) {
        room.pinnedItems()
    }
    val searchMatches = remember(messagesList, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else messagesList.filter { !it.deletedForEveryone && it.text.lowercase().contains(q) }
    }
    val jumpToMessageId: (String) -> Unit = { targetId ->
        val idx = messagesList.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            highlightedMessageId = targetId
            scope.launch {
                listState.animateScrollToItem(idx)
                delay(2000L)
                if (highlightedMessageId == targetId) highlightedMessageId = null
            }
        } else {
            Toast.makeText(context, "الرسالة غير موجودة في القائمة الحالية.", Toast.LENGTH_SHORT).show()
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible < total - 2
        }
    }

    LaunchedEffect(messagesList.lastOrNull()?.id, messagesList.size) {
        if (messagesList.isNotEmpty() && !showScrollToBottom) {
            listState.animateScrollToItem(messagesList.size - 1)
        }
    }

    val typingSubtitle = remember(typingUsers, isGroupLike, isPublic, room.memberUids.size, peerIsOnline) {
        when {
            typingUsers.isNotEmpty() -> {
                val names = typingUsers.joinToString("، ") { it.displayName.ifBlank { "مستخدم" } }
                if (typingUsers.size == 1) "$names يكتب الآن..." else "$names يكتبون الآن..."
            }
            peerIsOnline -> "متصل الآن"
            isPublic -> "${room.memberUids.size} مشارك · غرفة عامة"
            isGroupLike -> "${room.memberUids.size} أعضاء · مجموعة خاصة"
            else -> "محادثة خاصة"
        }
    }

    val activePinnedText = if (!pinnedDismissed && room.pinnedMessageText.isNotBlank()) room.pinnedMessageText else null

    val shareGroupInvite: () -> Unit = {
        val code = room.inviteCode
        val link = if (code.isNotBlank()) ConnectNotificationHelper.buildInviteLink(code) else ""
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "انضم لمجموعة «${room.title}» داخل ADI CONNECT:\n$code\n$link")
        }
        context.startActivity(Intent.createChooser(share, "مشاركة دعوة المجموعة"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        ConnectChatWallpaper(themeConfig = themeConfig, modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            val peerUidForProfile = room.peerUid(currentUserId)
            ConnectChatHeader(
                roomTitle = effectiveRoomTitle,
                roomPhoto = roomPhoto,
                subtitle = typingSubtitle,
                isGroup = isGroupLike,
                isMuted = isMuted,
                peerOnline = peerIsOnline && typingUsers.isEmpty(),
                onBack = onBack,
                onStartCall = requestVoiceCall,
                onStartVideoCall = requestVideoCall,
                onOpenSearch = { showSearchBar = !showSearchBar },
                onManageGroup = { showManageSheet = true },
                onOpenPeerProfile = peerUidForProfile?.let { uid -> { onOpenUserProfile(uid) } },
                onShareInvite = if (isGroupLike && room.inviteCode.isNotBlank()) shareGroupInvite else null,
                menuContent = {
                    Box {
                        IconButton(onClick = { showRoomMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "خيارات المحادثة", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        DropdownMenu(
                            expanded = showRoomMenu,
                            onDismissRequest = { showRoomMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("تغيير السمة") },
                                leadingIcon = { Icon(Icons.Default.Wallpaper, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showRoomMenu = false
                                    showThemeDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("بحث في المحادثة") },
                                leadingIcon = { Icon(Icons.Default.Search, null) },
                                onClick = {
                                    showRoomMenu = false
                                    showSearchBar = !showSearchBar
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isMuted) "تفعيل الإشعارات" else "كتم إشعارات المحادثة") },
                                leadingIcon = {
                                    Icon(
                                        if (isMuted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                                        null
                                    )
                                },
                                onClick = {
                                    showRoomMenu = false
                                    onToggleMute()
                                }
                            )
                            if (isGroupLike) {
                                DropdownMenuItem(
                                    text = { Text("إدارة الأعضاء والدعوة") },
                                    leadingIcon = { Icon(Icons.Default.Group, null) },
                                    onClick = {
                                        showRoomMenu = false
                                        showManageSheet = true
                                    }
                                )
                                if (!isOwner) {
                                    DropdownMenuItem(
                                        text = { Text("مغادرة المجموعة") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) },
                                        onClick = {
                                            showRoomMenu = false
                                            confirmLeaveGroup = true
                                        }
                                    )
                                }
                            } else if (peerUid != null) {
                                DropdownMenuItem(
                                    text = { Text("تغيير الاسم عندي فقط") },
                                    leadingIcon = { Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.secondary) },
                                    onClick = {
                                        showRoomMenu = false
                                        showAliasDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("حظر المستخدم") },
                                    leadingIcon = { Icon(Icons.Default.Block, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showRoomMenu = false
                                        val info = room.memberInfo(peerUid)
                                        onBlockUser(peerUid, info.displayName, info.photoUrl, "حظر من داخل المحادثة")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("الإبلاغ عن إساءة") },
                                    leadingIcon = { Icon(Icons.Default.Flag, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showRoomMenu = false
                                        reportingMessage = ConnectMessage(senderId = peerUid, text = room.lastMessageText)
                                    }
                                )
                            }
                            if (!isGroupLike || isOwner) {
                                DropdownMenuItem(
                                    text = { Text(if (isGroupLike) "حذف الغرفة" else "حذف المحادثة", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showRoomMenu = false
                                        confirmDeleteRoom = true
                                    }
                                )
                            }
                        }
                    }
                }
            )

            if (showSearchBar) {
                InChatSearchBar(
                    query = searchQuery,
                    matches = searchMatches,
                    onQueryChange = { searchQuery = it },
                    onJumpToMessage = { m -> jumpToMessageId(m.id) },
                    onClose = {
                        showSearchBar = false
                        searchQuery = ""
                    }
                )
            }

            if (activeGroupCall != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Call, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "مكالمة جماعية نشطة (${activeGroupCall.participantUids.size} مشارك)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    TextButton(onClick = { onJoinGroupCall(activeGroupCall) }) {
                        Text("انضمام", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (!activePinnedText.isNullOrBlank()) {
                val badgeCount = if (pinnedItems.size > 1) " (${pinnedItems.size})" else ""
                PinnedMessageBanner(
                    text = activePinnedText,
                    pinnedBy = "${room.pinnedByName}$badgeCount",
                    onDismiss = {
                        if (isAdmin || !isGroupLike) onUnpinMessage(room.pinnedMessageId) else pinnedDismissed = true
                    },
                    onClick = { showPinnedSheet = true }
                )
            }

            // Messages Stream
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (messagesState) {
                    UiState.Loading -> CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    is UiState.Error -> AdiErrorBanner(
                        message = messagesState.message,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp)
                    )
                    is UiState.Success -> {
                        if (messagesList.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AdiEmptyState(
                                    icon = Icons.AutoMirrored.Filled.Send,
                                    title = "لا توجد رسائل بعد",
                                    subtitle = "ابدأ المحادثة الآن بإرسال رسالة نصية أو صوتية أو ملصق!"
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(
                                    items = messagesList,
                                    key = { it.id.ifBlank { "${it.senderId}_${it.text.hashCode()}" } }
                                ) { msg ->
                                    val isMine = msg.senderId == currentUserId
                                    val isSystem = ConnectMessageType.fromRaw(msg.messageType) == ConnectMessageType.SYSTEM
                                    val tsText = msg.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "..."

                                    if (isSystem) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50.dp))
                                                    .background(Color.Black.copy(alpha = 0.72f))
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                                                        RoundedCornerShape(50.dp)
                                                    )
                                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                            )
                                        }
                                    } else {
                                        ConnectMessageBubble(
                                            msg = msg,
                                            currentUserId = currentUserId,
                                            isMine = isMine,
                                            isGroup = isGroupLike,
                                            timestampText = tsText,
                                            isSent = msg.createdAt != null,
                                            isRead = isMine && room.isReadByOthers(currentUserId, msg.createdAt),
                                            isHighlighted = msg.id == highlightedMessageId,
                                            playbackState = voicePlaybackState,
                                            onToggleVoicePlay = { onTogglePlayVoice(msg) },
                                            onOpenMedia = {
                                                val type = ConnectMessageType.fromRaw(msg.messageType)
                                                if (type == ConnectMessageType.FILE) {
                                                    if (msg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(Intent.ACTION_VIEW, Uri.parse(msg.mediaUrl))
                                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            )
                                                        }.onFailure {
                                                            Toast.makeText(context, "تعذر فتح الرابط.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    } else if (msg.hasMediaData) {
                                                        onLoadMediaFile(msg) { file ->
                                                            ConnectMediaHelper.openFileWithSystem(context, file, msg.mediaMimeType)
                                                        }
                                                    }
                                                } else if (msg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                                    viewingMediaUrl = msg to msg.mediaUrl
                                                } else {
                                                    onLoadMediaFile(msg) { file ->
                                                        viewingMediaFile = msg to file
                                                    }
                                                }
                                            },
                                            onToggleReaction = { emoji -> onToggleReaction(msg, emoji) },
                                            onOpenReactionsDetail = { reactionsDetailMsg = msg },
                                            onJumpToReply = { targetId -> jumpToMessageId(targetId) },
                                            onOpenSenderProfile = if (!isMine) { { onOpenUserProfile(msg.senderId) } } else null,
                                            onLongClick = { selectedMessageForActions = msg }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showScrollToBottom) {
                    SmallFloatingActionButton(
                        onClick = {
                            scope.launch {
                                if (messagesList.isNotEmpty()) listState.animateScrollToItem(messagesList.size - 1)
                            }
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "الانتقال لآخر رسالة")
                    }
                }
            }

            if (mediaUploadStatus != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = mediaUploadStatus.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { mediaUploadStatus.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                }
            }

            if (failedMediaUpload != null && failedMediaUpload.roomId == room.id) {
                val failureTitle = when (failedMediaUpload.kind) {
                    com.example.viewmodel.FailedMediaKind.VIDEO -> "تعذر إرسال الفيديو"
                    com.example.viewmodel.FailedMediaKind.FILE -> "تعذر إرسال الملف"
                    com.example.viewmodel.FailedMediaKind.IMAGE -> "تعذر إرسال الصورة"
                    com.example.viewmodel.FailedMediaKind.VOICE -> "تعذر إرسال الصوتية"
                }
                val retryLabel = if (failedMediaUpload.needsFirestoreSaveOnly) "إرسال الرابط" else "إعادة"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f))
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = failureTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = failedMediaUpload.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onRetryFailedMediaUpload,
                        modifier = Modifier.testTag("retry_media_upload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "إعادة المحاولة",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = retryLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    IconButton(
                        onClick = onDismissFailedMediaUpload,
                        modifier = Modifier.testTag("dismiss_media_error_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق التنبيه",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Locked Bottom Composer
            ConnectComposerBar(
                draft = draft,
                showEmojiPicker = showEmojiPicker,
                replyTarget = replyTarget,
                editTarget = editTarget,
                isRecording = isRecording,
                recordingSeconds = recordingSeconds,
                previewClip = previewClip,
                previewPlaying = voicePlaybackState.activeKey == "preview" && voicePlaybackState.isPlaying,
                busy = busy,
                onDraftChange = {
                    draft = it
                    onTypingChanged(it.isNotBlank())
                },
                onToggleEmoji = { showEmojiPicker = !showEmojiPicker },
                onSelectSticker = { sticker ->
                    onSendSticker(sticker, replyTarget)
                    replyTarget = null
                    showEmojiPicker = false
                },
                onCancelReplyOrEdit = {
                    replyTarget = null
                    if (editTarget != null) {
                        editTarget = null
                        draft = ""
                    }
                },
                onPickImage = {
                    chatImagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPickVideo = {
                    chatVideoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onPickFile = {
                    chatFilePicker.launch(arrayOf("*/*"))
                },
                onSendDirectLink = {
                    showManualLinkDialog = true
                },
                onStartRecording = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) beginRecordingNow() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onStopRecording = {
                    isRecording = false
                    voiceRecorder.stopRecording()
                        .onSuccess { previewClip = it }
                        .onFailure { Toast.makeText(context, it.localizedMessage ?: "التسجيل قصير جداً", Toast.LENGTH_SHORT).show() }
                },
                onCancelRecording = {
                    isRecording = false
                    recordingSeconds = 0
                    voiceRecorder.cancelRecording()
                    Toast.makeText(context, "تم إلغاء التسجيل الصوتي", Toast.LENGTH_SHORT).show()
                },
                onTogglePreviewPlay = {
                    previewClip?.let { voicePlayer.togglePlay("preview", it.file) }
                },
                onDiscardPreview = {
                    voicePlayer.stop()
                    previewClip?.file?.let { runCatching { it.delete() } }
                    previewClip = null
                },
                onSendPreview = {
                    val clip = previewClip ?: return@ConnectComposerBar
                    voicePlayer.stop()
                    onSendVoiceClip(clip, replyTarget) {
                        previewClip = null
                        replyTarget = null
                    }
                },
                onSendText = {
                    val editing = editTarget
                    val text = draft
                    if (editing != null) {
                        onEditMessage(editing.id, text) {
                            editTarget = null
                            draft = ""
                        }
                    } else if (text.isNotBlank()) {
                        onSendMessage(text, replyTarget) {
                            draft = ""
                            replyTarget = null
                            showEmojiPicker = false
                        }
                    }
                }
            )
        }
    }

    // Message Long-Press Actions Dialog
    selectedMessageForActions?.let { msg ->
        val isMine = msg.senderId == currentUserId
        val msgType = ConnectMessageType.fromRaw(msg.messageType)
        val canEdit = isMine && msgType == ConnectMessageType.TEXT && msg.id.isNotBlank() && !msg.deletedForEveryone
        val canDeleteForEveryone = (isMine || (isGroupLike && isAdmin)) && !msg.deletedForEveryone
        val isPinned = pinnedItems.any { it.id == msg.id } && msg.id.isNotBlank()
        val quickReactionEmojis = listOf("❤️", "😂", "👍", "🔥")
        AlertDialog(
            onDismissRequest = { selectedMessageForActions = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("إجراءات الرسالة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!msg.deletedForEveryone && msg.id.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            quickReactionEmojis.forEach { emoji ->
                                TextButton(
                                    onClick = {
                                        onToggleReaction(msg, emoji)
                                        selectedMessageForActions = null
                                    }
                                ) {
                                    Text(emoji, style = MaterialTheme.typography.headlineSmall)
                                }
                            }
                        }
                    }
                    Text(msg.text.take(140), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    if (!msg.deletedForEveryone) {
                        OutlinedButton(
                            onClick = {
                                replyTarget = msg
                                editTarget = null
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Reply, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("الرد على الرسالة")
                        }
                    }
                    if (canEdit) {
                        OutlinedButton(
                            onClick = {
                                editTarget = msg
                                replyTarget = null
                                draft = msg.text
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تعديل الرسالة")
                        }
                    }
                    if (!msg.deletedForEveryone) {
                        OutlinedButton(
                            onClick = {
                                if (isPinned) onUnpinMessage(msg.id) else onPinMessage(msg)
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPinned) "إلغاء التثبيت" else "تثبيت الرسالة للجميع")
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(msg.text))
                                Toast.makeText(context, "تم نسخ الرسالة", Toast.LENGTH_SHORT).show()
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("نسخ النص")
                        }
                        OutlinedButton(
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg.text)
                                }
                                context.startActivity(Intent.createChooser(share, "مشاركة الرسالة"))
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("مشاركة الرسالة")
                        }
                    }
                    if (!isMine && !msg.deletedForEveryone) {
                        OutlinedButton(
                            onClick = {
                                reportingMessage = msg
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Flag, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("الإبلاغ عن هذه الرسالة", color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedButton(
                            onClick = {
                                onBlockUser(msg.senderId, msg.senderName, msg.senderPhotoUrl, "حظر من رسالة مسيئة")
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Block, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حظر المرسل (${msg.senderName})", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (msg.id.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                deletingMessage = msg
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حذف الرسالة", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedMessageForActions = null }) { Text("إغلاق") } }
        )
    }

    deletingMessage?.let { msg ->
        val isMine = msg.senderId == currentUserId
        val canEveryone = (isMine || (isGroupLike && isAdmin)) && !msg.deletedForEveryone
        DeleteMessageDialog(
            canDeleteForEveryone = canEveryone,
            onDeleteForMe = {
                onDeleteMessageForMe(msg.id)
                deletingMessage = null
            },
            onDeleteForEveryone = {
                onDeleteMessageForEveryone(msg.id)
                deletingMessage = null
            },
            onDismiss = { deletingMessage = null }
        )
    }

    if (showPinnedSheet) {
        PinnedMessagesSheet(
            items = pinnedItems,
            canUnpin = isAdmin || !isGroupLike,
            onJumpTo = jumpToMessageId,
            onUnpinOne = { id -> onUnpinMessage(id) },
            onDismiss = { showPinnedSheet = false }
        )
    }

    reactionsDetailMsg?.let { msg ->
        val fresh = messagesList.firstOrNull { it.id == msg.id } ?: msg
        ReactionsDetailDialog(
            message = fresh,
            room = room,
            currentUserId = currentUserId,
            onToggleReaction = { emoji -> onToggleReaction(fresh, emoji) },
            onDismiss = { reactionsDetailMsg = null }
        )
    }

    if (showThemeDialog) {
        ChatThemeDialog(
            currentTheme = themeConfig,
            onApplyImage = onApplyWallpaper,
            onUpdateDimOnly = onUpdateWallpaperDim,
            onResetDefault = onResetWallpaper,
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showAliasDialog && peerUid != null) {
        LocalAliasDialog(
            realName = roomTitle,
            currentAlias = aliasName,
            onSave = { next ->
                onSetContactAlias(peerUid, next)
                showAliasDialog = false
            },
            onDismiss = { showAliasDialog = false }
        )
    }

    // Group Management Sheet
    if (showManageSheet && isGroupLike) {
        var editTitle by remember(room.title) { mutableStateOf(room.title) }
        val invitableFriends = remember(friends, room.memberUids) {
            friends.filter { it.friendUid !in room.memberUids }
        }

        ModalBottomSheet(
            onDismissRequest = { showManageSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlowingConnectAvatar(room.title, room.photoUrl, size = 54.dp, ringColor = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isPublic) "إدارة الغرفة العامة" else "إدارة المجموعة الخاصة", style = MaterialTheme.typography.titleLarge)
                            Text("${room.memberUids.size} أعضاء", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isAdmin) {
                            IconButton(onClick = {
                                groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "تغيير صورة المجموعة", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                if (isAdmin) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it.take(80) },
                                label = { Text("اسم المجموعة") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onUpdateGroupTitle(editTitle) },
                                enabled = editTitle.isNotBlank() && editTitle != room.title
                            ) { Text("حفظ") }
                        }
                    }
                }

                if (room.inviteCode.isNotBlank()) {
                    item {
                        AdiGlassCard(
                            accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
                            contentPadding = 12.dp
                        ) {
                            Text("رمز دعوة المجموعة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = room.inviteCode,
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = {
                                    clipboard.setText(AnnotatedString(room.inviteCode))
                                    Toast.makeText(context, "تم نسخ رمز المجموعة", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("نسخ")
                                }
                                TextButton(onClick = shareGroupInvite) {
                                    Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مشاركة")
                                }
                                if (isAdmin) {
                                    TextButton(onClick = onRegenerateInvite) {
                                        Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("تجديد")
                                    }
                                }
                            }
                        }
                    }
                }

                if (isAdmin && invitableFriends.isNotEmpty()) {
                    item {
                        Text("إضافة أصدقائك للمجموعة", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    items(invitableFriends, key = { "add_${it.friendUid}" }) { friend ->
                        AdiGlassCard(contentPadding = 10.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ConnectAvatar(friend.displayName, friend.photoUrl, size = 36.dp)
                                Text(friend.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { onAddFriendToGroup(friend) }) {
                                    Icon(Icons.Default.PersonAdd, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إضافة")
                                }
                            }
                        }
                    }
                }

                item {
                    Text("الأعضاء (${room.memberUids.size})", style = MaterialTheme.typography.titleMedium)
                }

                items(room.memberUids, key = { it }) { memberUid ->
                    val info = room.memberInfo(memberUid)
                    val memberIsOwner = room.isOwner(memberUid)
                    val memberIsAdmin = room.isAdmin(memberUid)
                    AdiGlassCard(
                        contentPadding = 10.dp,
                        onClick = { onOpenUserProfile(memberUid) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ConnectAvatar(info.displayName, info.photoUrl, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(info.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val roleText = when {
                                    memberIsOwner -> "مؤسس"
                                    memberIsAdmin -> "مشرف"
                                    else -> "عضو"
                                }
                                AdiBadgePill(roleText, if (memberIsOwner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                            }
                            if (isAdmin && !memberIsOwner && memberUid != currentUserId) {
                                IconButton(onClick = { onToggleAdmin(memberUid, !memberIsAdmin) }) {
                                    Icon(
                                        Icons.Default.AdminPanelSettings,
                                        contentDescription = if (memberIsAdmin) "إزالة الإشراف" else "ترقية لمشرف",
                                        tint = if (memberIsAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onRemoveMember(memberUid) }) {
                                    Icon(Icons.Default.PersonRemove, contentDescription = "إزالة العضو", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    if (!isOwner) {
                        OutlinedButton(
                            onClick = {
                                showManageSheet = false
                                confirmLeaveGroup = true
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("مغادرة المجموعة")
                        }
                    } else {
                        Button(
                            onClick = {
                                showManageSheet = false
                                confirmDeleteRoom = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حذف المجموعة نهائياً")
                        }
                    }
                }
            }
        }
    }

    reportingMessage?.let { msg ->
        ReportMessageDialog(
            messagePreview = msg.text,
            onSubmit = { reason, details ->
                onReportMessage(room.id, msg.senderId, msg.id, reason, details)
                reportingMessage = null
            },
            onDismiss = { reportingMessage = null }
        )
    }

    if (confirmLeaveGroup) {
        AlertDialog(
            onDismissRequest = { confirmLeaveGroup = false },
            title = { Text("مغادرة المجموعة؟") },
            text = { Text("ستفقد صلاحية الوصول إلى رسائل «${room.title}» حتى تنضم مجدداً.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLeaveGroup = false
                        onLeaveGroup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("مغادرة") }
            },
            dismissButton = { TextButton(onClick = { confirmLeaveGroup = false }) { Text("إلغاء") } }
        )
    }

    if (confirmDeleteRoom) {
        AlertDialog(
            onDismissRequest = { confirmDeleteRoom = false },
            title = { Text(if (isGroupLike) "حذف الغرفة نهائياً؟" else "حذف المحادثة؟") },
            text = { Text("سيتم حذف هذه المحادثة من Firestore ولا يمكن التراجع.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteRoom = false
                        onDeleteRoom()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteRoom = false }) { Text("إلغاء") } }
        )
    }

    val activeLargePrompt = largeMediaPrompt?.takeIf { it.roomId == room.id }
    if (activeLargePrompt != null || showManualLinkDialog) {
        val info = activeLargePrompt?.info
        var linkName by remember(info, showManualLinkDialog) {
            mutableStateOf(info?.fileName.orEmpty())
        }
        var linkUrl by remember(info, showManualLinkDialog) {
            mutableStateOf("")
        }
        var sizeMbInput by remember(info, showManualLinkDialog) {
            val mb = info?.sizeBytes?.takeIf { it > 0L }?.let {
                String.format(Locale.US, "%.1f", it / (1024.0 * 1024.0))
            }.orEmpty()
            mutableStateOf(mb)
        }
        var linkIsVideo by remember(info, showManualLinkDialog) {
            mutableStateOf(info?.isVideo ?: false)
        }
        val dismissLinkDialog = {
            showManualLinkDialog = false
            onDismissLargeMediaPrompt()
        }
        AlertDialog(
            onDismissRequest = dismissLinkDialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = {
                Text(
                    if (info != null) {
                        if (info.isVideo) "الفيديو كبير للإرسال المباشر" else "الملف كبير للإرسال المباشر"
                    } else "بطاقة رابط تحميل مباشر"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (info != null) {
                        val sizeText = ConnectMediaHelper.formatFileSize(info.sizeBytes)
                        Text(
                            text = "حجم \"${info.fileName}\" هو $sizeText (أكبر من حد الإرسال المباشر 580 KB). ارفعه على Google Drive أو MediaFire أو رابط مباشر والصق الرابط هنا ليصل كبطاقة منظمة مع الاسم والحجم.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "شارك ملفاً أو فيديو كبير الحجم كبطاقة تحميل مباشرة منظمة تحتوي على الاسم والحجم.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = linkName,
                        onValueChange = { linkName = it.take(120) },
                        label = { Text("اسم الملف أو الفيديو") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = linkUrl,
                            onValueChange = { linkUrl = it.take(2048) },
                            label = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("direct_link_url_input")
                        )
                    }
                    OutlinedTextField(
                        value = sizeMbInput,
                        onValueChange = { raw ->
                            sizeMbInput = raw.filter { it.isDigit() || it == '.' }.take(8)
                        },
                        label = { Text("الحجم بالميجابايت (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !linkIsVideo,
                            onClick = { linkIsVideo = false },
                            label = { Text("ملف") }
                        )
                        FilterChip(
                            selected = linkIsVideo,
                            onClick = { linkIsVideo = true },
                            label = { Text("فيديو") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmedUrl = linkUrl.trim()
                        if (!trimmedUrl.startsWith("https://", ignoreCase = true)) {
                            Toast.makeText(context, "أدخل رابط تحميل يبدأ بـ https://", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val computedBytes = info?.sizeBytes?.takeIf { it > 0L && sizeMbInput.isBlank() }
                            ?: sizeMbInput.toDoubleOrNull()?.let { (it * 1024.0 * 1024.0).toLong() }
                            ?: 0L
                        val finalMime = info?.mimeType?.ifBlank {
                            if (linkIsVideo) "video/mp4" else "application/octet-stream"
                        } ?: if (linkIsVideo) "video/mp4" else "application/octet-stream"
                        onSendDirectLinkCard(
                            linkName.trim().ifBlank { if (linkIsVideo) "فيديو" else "ملف للتحميل" },
                            trimmedUrl,
                            computedBytes,
                            finalMime,
                            linkIsVideo,
                            info?.thumbDataUri.orEmpty(),
                            info?.durationSec ?: 0,
                            activeLargePrompt?.replyTo ?: replyTarget
                        ) {
                            replyTarget = null
                            dismissLinkDialog()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("send_direct_link_card_button")
                ) {
                    Text("إرسال البطاقة")
                }
            },
            dismissButton = {
                TextButton(onClick = dismissLinkDialog) { Text("إلغاء") }
            }
        )
    }

    val activeMediaView: Triple<ConnectMessage, Uri, Boolean>? = when {
        viewingMediaUrl != null -> {
            val (m, url) = viewingMediaUrl!!
            Triple(m, Uri.parse(url), ConnectMessageType.fromRaw(m.messageType) == ConnectMessageType.VIDEO)
        }
        viewingMediaFile != null -> {
            val (m, file) = viewingMediaFile!!
            Triple(m, Uri.fromFile(file), ConnectMessageType.fromRaw(m.messageType) == ConnectMessageType.VIDEO)
        }
        else -> null
    }

    activeMediaView?.let { (mediaMsg, mediaUri, isVideo) ->
        val dismissViewer = {
            viewingMediaUrl = null
            viewingMediaFile = null
        }
        Dialog(
            onDismissRequest = dismissViewer,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (isVideo) {
                    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
                    DisposableEffect(mediaUri.toString()) {
                        onDispose {
                            runCatching { videoViewRef?.stopPlayback() }
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(mediaUri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = false
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    if (mediaMsg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                        runCatching {
                                            ctx.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(mediaMsg.mediaUrl))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }.onFailure {
                                            Toast.makeText(ctx, "تعذر فتح رابط الفيديو.", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        Toast.makeText(ctx, "تعذر تشغيل الفيديو.", Toast.LENGTH_SHORT).show()
                                    }
                                    dismissViewer()
                                    true
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    var viewerImageFailed by remember(mediaUri.toString()) { mutableStateOf(false) }
                    if (viewerImageFailed) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "تعذر تحميل الصورة",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    } else {
                        AsyncImage(
                            model = coil.request.ImageRequest.Builder(context)
                                .data(mediaUri)
                                .crossfade(true)
                                .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                                .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                                .build(),
                            contentDescription = "عرض الصورة بدقة كاملة",
                            contentScale = ContentScale.Fit,
                            onError = { viewerImageFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                IconButton(
                    onClick = dismissViewer,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق",
                        tint = Color.White
                    )
                }
                if (mediaMsg.mediaSizeBytes > 0L) {
                    val sizeMb = String.format(Locale.US, "%.2f MB", mediaMsg.mediaSizeBytes / (1024.0 * 1024.0))
                    Text(
                        text = sizeMb,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(18.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
