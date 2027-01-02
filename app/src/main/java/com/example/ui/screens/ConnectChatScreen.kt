package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.example.ui.components.AdiTopBanner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.ConnectDownloadHelper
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
import com.example.core.AdiTimeFormatter
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectChatScreen(
    room: ConnectRoom,
    allRooms: List<ConnectRoom> = emptyList(),
    currentUserId: String,
    messagesState: UiState<List<ConnectMessage>>,
    typingUsers: List<TypingStatus>,
    friends: List<ConnectFriend>,
    themeConfig: RoomThemeConfig,
    isMuted: Boolean,
    aliasName: String = "",
    contactAliases: Map<String, String> = emptyMap(),
    peerProfile: com.example.data.ConnectProfile? = null,
    verifiedPeerUids: Set<String> = emptySet(),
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
    peerSquad: List<com.example.data.SquadMember> = emptyList(),
    onBack: () -> Unit,
    onStartCall: () -> Unit,
    onStartVideoCall: () -> Unit = {},
    onJoinGroupCall: (ConnectCall) -> Unit,
    onSendMessage: (String, ConnectMessage?, () -> Unit) -> Unit,
    onSendSticker: (ConnectSticker, ConnectMessage?) -> Unit,
    onSendVoiceClip: (RecordedVoiceClip, ConnectMessage?, () -> Unit) -> Unit,
    onSendImage: (Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _ -> },
    onSendImages: (List<Uri>, ConnectMessage?, () -> Unit) -> Unit = { uris, reply, onDone ->
        uris.firstOrNull()?.let { onSendImage(it, reply, onDone) }
    },
    onSendVideo: (Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _ -> },
    onSendFile: (Uri, ConnectMessage?, () -> Unit) -> Unit = { _, _, _ -> },
    onSendDirectLinkCard: (String, String, Long, String, Boolean, String, Int, ConnectMessage?, () -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onLoadMediaFile: (ConnectMessage, (File) -> Unit) -> Unit = { _, _ -> },
    onForwardMessages: (List<ConnectMessage>, List<ConnectRoom>, Boolean, () -> Unit) -> Unit = { _, _, _, _ -> },
    onTogglePlayVoice: (ConnectMessage) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    getVideoPositionMs: (String) -> Int = { 0 },
    setVideoPositionMs: (String, Int) -> Unit = { _, _ -> },
    onEditMessage: (String, String, () -> Unit) -> Unit,
    onPinMessage: (ConnectMessage) -> Unit,
    onUnpinMessage: (String?) -> Unit,
    onToggleReaction: (ConnectMessage, String) -> Unit,
    onDeleteMessageForMe: (String) -> Unit,
    onDeleteMessageForEveryone: (String) -> Unit,
    onDeleteMessagesForMe: (List<String>) -> Unit = {},
    onDeleteMessagesForEveryone: (List<String>) -> Unit = {},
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val rType = ConnectRoomType.fromRaw(room.roomType)
    val isSelfChat = room.isSelfChat(currentUserId)
    val isGroupLike = !isSelfChat && (rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC)
    val isPublic = rType == ConnectRoomType.PUBLIC
    val isAdmin = room.isAdmin(currentUserId)
    val isOwner = room.isOwner(currentUserId)
    val roomTitle = room.displayTitleFor(currentUserId)
    val effectiveRoomTitle = if (!isGroupLike && !isSelfChat && aliasName.isNotBlank()) aliasName else roomTitle
    val roomPhoto = room.displayPhotoFor(currentUserId)
    val peerUid = if (isSelfChat) null else room.peerUid(currentUserId)
    val peerIsOnline = !isGroupLike && !isSelfChat && peerProfile?.isEffectivelyOnline() == true
    val peerIsVerified = !isGroupLike && !isSelfChat && (
        peerProfile?.isVerified == true || (peerUid != null && peerUid in verifiedPeerUids)
        )

    var draft by remember { mutableStateOf("") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showRoomMenu by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showManageSheet by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }
    var confirmDeleteRoom by remember { mutableStateOf(false) }
    var confirmLeaveGroup by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var reportingMessage by remember { mutableStateOf<ConnectMessage?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<ConnectMessage?>(null) }
    var selectedMessageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showForwardSheet by remember { mutableStateOf(false) }
    var forwardTargetMessages by remember { mutableStateOf<List<ConnectMessage>>(emptyList()) }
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
    var viewingMediaIndex by remember { mutableIntStateOf(0) }
    var viewingMediaFile by remember { mutableStateOf<Pair<ConnectMessage, File>?>(null) }
    var stagedImageUris by remember(room.id) { mutableStateOf<List<Uri>>(emptyList()) }
    var showManualLinkDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (stagedImageUris.isNotEmpty()) {
            stagedImageUris = emptyList()
        } else if (selectedMessageIds.isNotEmpty()) {
            selectedMessageIds = emptySet()
        } else {
            onBack()
        }
    }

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
            AdiTopBanner.show("يرجى السماح بإذن الميكروفون لإجراء المكالمات الصوتية.", isError = true)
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
            AdiTopBanner.show("يرجى السماح بإذن الميكروفون والكاميرا لإجراء مكالمة الفيديو.", isError = true)
        }
    }

    val requestVoiceCall: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) onStartCall() else {
            pendingStartCall = true
            runCatching { callMicLauncher.launch(Manifest.permission.RECORD_AUDIO) }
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
            runCatching { callVideoPermsLauncher.launch(missing) }
        }
    }

    val chatImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            stagedImageUris = (stagedImageUris + uris).distinct().take(10)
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
    var isRecordingLocked by remember { mutableStateOf(false) }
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
                            AdiTopBanner.show("تم الوصول للحد الأقصى للتسجيل (10 دقائق).", isError = true)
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
                AdiTopBanner.show(it.localizedMessage ?: "تعذر بدء التسجيل الصوتي", isError = true)
            }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginRecordingNow()
        } else {
            AdiTopBanner.show("يرجى السماح بإذن الميكروفون لإرسال الرسائل الصوتية.", isError = true)
        }
    }

    val groupPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { onUpdateGroupPhoto(it) }
                    .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر معالجة الصورة", isError = true) }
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
                    .onFailure { AdiTopBanner.show(it.localizedMessage ?: "خطأ في التسجيل", isError = true) }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancelRecording()
            onTypingChanged(false)
        }
    }

    val rawMessagesList = (messagesState as? UiState.Success)?.data.orEmpty()
    val messagesList = remember(rawMessagesList, currentUserId) {
        rawMessagesList.filter { !it.isHiddenFor(currentUserId) }
    }
    val messagePhotosById = remember(messagesList) {
        messagesList.associate { it.id to it.senderPhotoUrl }
    }
    val messagePhotosByName = remember(messagesList) {
        messagesList
            .filter { it.senderName.isNotBlank() && it.senderPhotoUrl.isNotBlank() }
            .associate { it.senderName to it.senderPhotoUrl }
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
                runCatching {
                    val safeIdx = idx.coerceIn(0, (messagesList.size - 1).coerceAtLeast(0))
                    listState.animateScrollToItem(safeIdx)
                }
                delay(2000L)
                if (highlightedMessageId == targetId) highlightedMessageId = null
            }
        } else {
            AdiTopBanner.show("الرسالة غير موجودة في القائمة الحالية.", isError = true)
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible < total - 2
        }
    }

    var didInitialScrollForRoom by remember(room.id) { mutableStateOf(false) }
    LaunchedEffect(room.id, messagesList.lastOrNull()?.id, messagesList.size) {
        if (messagesList.isNotEmpty()) {
            val targetIdx = (messagesList.size - 1).coerceAtLeast(0)
            val isMineLast = messagesList.lastOrNull()?.senderId == currentUserId
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val nearBottom = total == 0 || lastVisible >= total - 5
            if (!didInitialScrollForRoom) {
                didInitialScrollForRoom = true
                runCatching { listState.scrollToItem(targetIdx) }
            } else if (nearBottom || isMineLast) {
                runCatching { listState.animateScrollToItem(targetIdx) }
            }
        }
    }

    val typingSubtitle = remember(typingUsers, isGroupLike, isPublic, isSelfChat, room.memberUids.size, peerIsOnline) {
        when {
            isSelfChat -> "مساحة شخصية لحفظ الملاحظات والوسائط"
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
        runCatching { context.startActivity(Intent.createChooser(share, "مشاركة دعوة المجموعة")) }
            .onFailure { AdiTopBanner.show("تعذر فتح نافذة المشاركة.", isError = true) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ConnectChatWallpaper(themeConfig = themeConfig, modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            val peerUidForProfile = if (isSelfChat) null else room.peerUid(currentUserId)
            val isSelectionMode = selectedMessageIds.isNotEmpty()
            if (isSelectionMode) {
                Surface(
                    color = Color.Black.copy(alpha = 0.94f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { selectedMessageIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "إلغاء التحديد", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        Text(
                            text = "${selectedMessageIds.size} محدد",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val combined = messagesList
                                    .filter { it.id in selectedMessageIds && !it.deletedForEveryone && it.text.isNotBlank() }
                                    .joinToString("\n") { it.text }
                                if (combined.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(combined))
                                    AdiTopBanner.show("تم نسخ الرسائل المحددة")
                                }
                                selectedMessageIds = emptySet()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "نسخ المحدد", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        IconButton(
                            onClick = {
                                val picked = messagesList.filter { it.id in selectedMessageIds && !it.deletedForEveryone }
                                if (picked.isNotEmpty()) {
                                    forwardTargetMessages = picked
                                    showForwardSheet = true
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = "إعادة توجيه المحدد", tint = MaterialTheme.colorScheme.secondary)
                        }
                        IconButton(
                            onClick = { confirmBulkDelete = true }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف المحدد", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            } else {
                ConnectChatHeader(
                    roomTitle = effectiveRoomTitle,
                    roomPhoto = roomPhoto,
                    subtitle = typingSubtitle,
                    isGroup = isGroupLike,
                    isSelfChat = isSelfChat,
                    isMuted = isMuted,
                    peerOnline = peerIsOnline && typingUsers.isEmpty(),
                    peerVerified = peerIsVerified,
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
                                    text = { Text("الوسائط والروابط والملفات") },
                                    leadingIcon = { Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        showRoomMenu = false
                                        showMediaSheet = true
                                    }
                                )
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
                                if (!isSelfChat) {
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
                                }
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
                                if (!isSelfChat && (!isGroupLike || isOwner || isAdmin)) {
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
            }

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

            // Inline collapsible read-only peer Squad drawer: pushes messages downward (never an overlay)
            if (!isGroupLike && !isSelfChat && peerSquad.isNotEmpty()) {
                InlineSwipeableSquadDrawer(
                    members = peerSquad,
                    editable = false,
                    title = "سكواد $effectiveRoomTitle",
                    onOpenMemberProfile = onOpenUserProfile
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
                            val messageKeys = remember(messagesList) {
                                val seen = HashSet<String>(messagesList.size)
                                messagesList.mapIndexed { idx, msg ->
                                    val base = msg.id.ifBlank { "msg_${msg.senderId}_${msg.text.hashCode()}" }
                                    if (seen.add(base)) base else "${base}_dup_$idx"
                                }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(
                                    items = messagesList,
                                    key = { index, _ -> messageKeys.getOrElse(index) { "msg_idx_$index" } }
                                ) { _, msg ->
                                    val isMine = msg.senderId == currentUserId
                                    val isSystem = ConnectMessageType.fromRaw(msg.messageType) == ConnectMessageType.SYSTEM
                                    val tsText = msg.createdAt?.toDate()?.let { AdiTimeFormatter.formatTime12h(it) } ?: "..."
                                    val replyPhotoUrl = if (msg.replyToId.isNotBlank()) {
                                        messagePhotosById[msg.replyToId]?.takeIf { it.isNotBlank() }
                                            ?: messagePhotosByName[msg.replyToSenderName].orEmpty()
                                    } else ""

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
                                        val openMsgMedia: () -> Unit = {
                                            val type = ConnectMessageType.fromRaw(msg.messageType)
                                            if (type == ConnectMessageType.FILE) {
                                                if (msg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(msg.mediaUrl))
                                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        )
                                                    }.onFailure {
                                                        AdiTopBanner.show("تعذر فتح الرابط.")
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
                                        }
                                        ConnectMessageBubble(
                                            msg = msg,
                                            currentUserId = currentUserId,
                                            isMine = isMine,
                                            isGroup = isGroupLike,
                                            timestampText = tsText,
                                            replySenderPhotoUrl = replyPhotoUrl,
                                            isSent = msg.createdAt != null,
                                            isRead = isMine && !isSelfChat && room.isReadByOthers(currentUserId, msg.createdAt),
                                            isHighlighted = msg.id == highlightedMessageId,
                                            isSelectionMode = selectedMessageIds.isNotEmpty(),
                                            isSelected = msg.id in selectedMessageIds,
                                            playbackState = voicePlaybackState,
                                            savedVideoPosMs = if (ConnectMessageType.fromRaw(msg.messageType) == ConnectMessageType.VIDEO) {
                                                getVideoPositionMs(msg.id)
                                            } else 0,
                                            onToggleSelect = {
                                                if (msg.id.isNotBlank()) {
                                                    selectedMessageIds = if (msg.id in selectedMessageIds) {
                                                        selectedMessageIds - msg.id
                                                    } else {
                                                        selectedMessageIds + msg.id
                                                    }
                                                }
                                            },
                                            onSwipeReply = {
                                                replyTarget = msg
                                                editTarget = null
                                            },
                                            onToggleVoicePlay = { onTogglePlayVoice(msg) },
                                            onCycleVoiceSpeed = {
                                                val speed = onCycleVoiceSpeed()
                                            },
                                            onOpenMedia = openMsgMedia,
                                            onOpenMediaAtIndex = { idx ->
                                                val urls = msg.allImageUrls()
                                                if (urls.isNotEmpty()) {
                                                    viewingMediaIndex = idx.coerceIn(0, urls.lastIndex)
                                                    viewingMediaUrl = msg to urls[viewingMediaIndex]
                                                } else {
                                                    openMsgMedia()
                                                }
                                            },
                                            onDownloadMedia = {
                                                if (msg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                                    val fallbackName = msg.text.ifBlank {
                                                        if (ConnectMessageType.fromRaw(msg.messageType) == ConnectMessageType.VIDEO) "ADI_video.mp4" else "ADI_file"
                                                    }
                                                    ConnectDownloadHelper.enqueueDownloadUrl(
                                                        context = context,
                                                        httpsUrl = msg.mediaUrl,
                                                        fileName = fallbackName,
                                                        mimeType = msg.mediaMimeType
                                                    )
                                                } else if (msg.hasMediaData) {
                                                    onLoadMediaFile(msg) { file ->
                                                        scope.launch {
                                                            ConnectDownloadHelper.saveLocalFileToDownloads(
                                                                context = context,
                                                                file = file,
                                                                fileName = msg.text.ifBlank { file.name },
                                                                mimeType = msg.mediaMimeType
                                                            ).onSuccess {
                                                                AdiTopBanner.show("تم حفظ الملف في التنزيلات")
                                                            }.onFailure {
                                                                AdiTopBanner.show("تعذر حفظ الملف")
                                                            }
                                                        }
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
                                if (messagesList.isNotEmpty()) {
                                    runCatching { listState.animateScrollToItem((messagesList.size - 1).coerceAtLeast(0)) }
                                }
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

            // Multi-image pre-send preview grid (WhatsApp-style staging)
            if (stagedImageUris.isNotEmpty()) {
                StagedImagesPreviewBar(
                    uris = stagedImageUris,
                    maxCount = 10,
                    busy = busy,
                    onRemoveAt = { idx ->
                        stagedImageUris = stagedImageUris.filterIndexed { i, _ -> i != idx }
                    },
                    onAddMore = {
                        runCatching {
                            chatImagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }.onFailure { AdiTopBanner.show("تعذر فتح معرض الصور.", isError = true) }
                    },
                    onCancelAll = { stagedImageUris = emptyList() },
                    onSendAlbum = {
                        val toSend = stagedImageUris
                        onSendImages(toSend, replyTarget) {
                            stagedImageUris = emptyList()
                            replyTarget = null
                        }
                    }
                )
            }

            // Locked Bottom Composer
            ConnectComposerBar(
                draft = draft,
                showEmojiPicker = showEmojiPicker,
                replyTarget = replyTarget,
                editTarget = editTarget,
                isRecording = isRecording,
                isRecordingLocked = isRecordingLocked,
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
                    runCatching {
                        chatImagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }.onFailure { AdiTopBanner.show("تعذر فتح معرض الصور.", isError = true) }
                },
                onPickVideo = {
                    runCatching {
                        chatVideoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }.onFailure { AdiTopBanner.show("تعذر فتح معرض الفيديو.", isError = true) }
                },
                onPickFile = {
                    runCatching { chatFilePicker.launch(arrayOf("*/*")) }
                        .onFailure { AdiTopBanner.show("تعذر فتح مستعرض الملفات.", isError = true) }
                },
                onSendDirectLink = {
                    showManualLinkDialog = true
                },
                onStartRecording = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    isRecordingLocked = false
                    if (granted) beginRecordingNow() else runCatching {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onToggleLockRecording = {
                    isRecordingLocked = !isRecordingLocked
                },
                onStopRecording = {
                    isRecording = false
                    isRecordingLocked = false
                    voiceRecorder.stopRecording()
                        .onSuccess { previewClip = it }
                        .onFailure { AdiTopBanner.show(it.localizedMessage ?: "التسجيل قصير جداً", isError = true) }
                },
                onCancelRecording = {
                    isRecording = false
                    isRecordingLocked = false
                    recordingSeconds = 0
                    voiceRecorder.cancelRecording()
                    AdiTopBanner.show("تم إلغاء التسجيل الصوتي")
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

    // Instagram-Style Long-Press Message Menu
    selectedMessageForActions?.let { msg ->
        val isMine = msg.senderId == currentUserId
        val msgType = ConnectMessageType.fromRaw(msg.messageType)
        val canEdit = isMine && msgType == ConnectMessageType.TEXT && msg.id.isNotBlank() && !msg.deletedForEveryone
        val canDeleteForEveryone = (isMine || (isGroupLike && isAdmin)) && !msg.deletedForEveryone
        val isPinned = pinnedItems.any { it.id == msg.id } && msg.id.isNotBlank()
        var showMoreEmojis by remember(msg.id) { mutableStateOf(false) }
        val quickReactionEmojis = listOf("❤️", "😂", "👍", "🔥", "😮", "😢")
        val extraReactionEmojis = listOf("😍", "👏", "🙏", "🎉", "💯", "🤝", "😎", "🥺", "✨", "⚡")

        Dialog(
            onDismissRequest = { selectedMessageForActions = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable(onClick = { selectedMessageForActions = null })
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false, onClick = {})
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1) Quick Reaction Pill Bar
                        if (!msg.deletedForEveryone && msg.id.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 10.dp,
                                tonalElevation = 6.dp,
                                modifier = Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                    RoundedCornerShape(32.dp)
                                )
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Row(
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        quickReactionEmojis.forEach { emoji ->
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        onToggleReaction(msg, emoji)
                                                        selectedMessageForActions = null
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(emoji, style = MaterialTheme.typography.titleLarge)
                                            }
                                        }
                                        IconButton(
                                            onClick = { showMoreEmojis = !showMoreEmojis },
                                            modifier = Modifier.testTag("message_action_more_emojis")
                                        ) {
                                            Icon(
                                                imageVector = if (showMoreEmojis) Icons.Default.Close else Icons.Default.Add,
                                                contentDescription = "المزيد من التفاعلات",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (showMoreEmojis) {
                                        Row(
                                            modifier = Modifier
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            extraReactionEmojis.forEach { emoji ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            onToggleReaction(msg, emoji)
                                                            selectedMessageForActions = null
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2) Compact Message Preview Bubble
                        if (msg.text.isNotBlank() && !msg.deletedForEveryone) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isMine) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                shadowElevation = 6.dp
                            ) {
                                Text(
                                    text = msg.text.take(120),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // 3) Clean Instagram-Style Action List Card
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shadowElevation = 12.dp,
                            tonalElevation = 8.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    RoundedCornerShape(22.dp)
                                )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                if (!msg.deletedForEveryone) {
                                    InstagramActionRow(
                                        icon = Icons.AutoMirrored.Filled.Reply,
                                        label = "رد",
                                        testTag = "message_action_reply"
                                    ) {
                                        replyTarget = msg
                                        editTarget = null
                                        selectedMessageForActions = null
                                    }
                                    HorizontalDivider(color = dividerColor)
                                }
                                if (canEdit) {
                                    InstagramActionRow(
                                        icon = Icons.Default.Edit,
                                        label = "تعديل"
                                    ) {
                                        editTarget = msg
                                        replyTarget = null
                                        draft = msg.text
                                        selectedMessageForActions = null
                                    }
                                    HorizontalDivider(color = dividerColor)
                                }
                                if (!msg.deletedForEveryone) {
                                    InstagramActionRow(
                                        icon = Icons.Default.PushPin,
                                        label = if (isPinned) "إلغاء التثبيت" else "تثبيت الرسالة"
                                    ) {
                                        if (isPinned) onUnpinMessage(msg.id) else onPinMessage(msg)
                                        selectedMessageForActions = null
                                    }
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = Icons.AutoMirrored.Filled.Forward,
                                        label = "إعادة توجيه",
                                        testTag = "message_action_forward"
                                    ) {
                                        forwardTargetMessages = listOf(msg)
                                        showForwardSheet = true
                                        selectedMessageForActions = null
                                    }
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = Icons.Default.ContentCopy,
                                        label = "نسخ"
                                    ) {
                                        clipboard.setText(AnnotatedString(msg.text))
                                        selectedMessageForActions = null
                                    }
                                    if (msgType == ConnectMessageType.TEXT && msg.text.isNotBlank()) {
                                        HorizontalDivider(color = dividerColor)
                                        InstagramActionRow(
                                            icon = Icons.Default.Translate,
                                            label = "ترجمة"
                                        ) {
                                            val encoded = Uri.encode(msg.text.take(600))
                                            val intent = Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://translate.google.com/?sl=auto&tl=ar&text=$encoded&op=translate")
                                            )
                                            runCatching { context.startActivity(intent) }
                                                .onFailure { AdiTopBanner.show("تعذر فتح خدمة الترجمة", isError = true, force = true) }
                                            selectedMessageForActions = null
                                        }
                                    }
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = Icons.Default.SentimentSatisfiedAlt,
                                        label = "إضافة ملصق"
                                    ) {
                                        selectedMessageForActions = null
                                        showEmojiPicker = true
                                    }
                                    if (msg.id.isNotBlank()) {
                                        HorizontalDivider(color = dividerColor)
                                        InstagramActionRow(
                                            icon = Icons.Default.CheckBox,
                                            label = "تحديد متعدد"
                                        ) {
                                            selectedMessageIds = selectedMessageIds + msg.id
                                            selectedMessageForActions = null
                                        }
                                    }
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = Icons.Default.Share,
                                        label = "مشاركة خارجية"
                                    ) {
                                        val albumUrls = msg.allImageUrls()
                                        val shareText = when {
                                            albumUrls.size > 1 -> albumUrls.joinToString("\n")
                                            msg.mediaUrl.startsWith("https://", ignoreCase = true) -> msg.mediaUrl
                                            else -> msg.text
                                        }
                                        ConnectDownloadHelper.shareExternal(context, shareText)
                                        selectedMessageForActions = null
                                    }
                                }
                                if (!isMine && !msg.deletedForEveryone) {
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = Icons.Default.Flag,
                                        label = "إبلاغ",
                                        tint = MaterialTheme.colorScheme.error
                                    ) {
                                        reportingMessage = msg
                                        selectedMessageForActions = null
                                    }
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = Icons.Default.Block,
                                        label = "حظر ${msg.senderName}",
                                        tint = MaterialTheme.colorScheme.error
                                    ) {
                                        onBlockUser(msg.senderId, msg.senderName, msg.senderPhotoUrl, "حظر من رسالة مسيئة")
                                        selectedMessageForActions = null
                                    }
                                }
                                if (msg.id.isNotBlank()) {
                                    HorizontalDivider(color = dividerColor)
                                    InstagramActionRow(
                                        icon = if (canDeleteForEveryone) Icons.Default.Undo else Icons.Default.Delete,
                                        label = if (canDeleteForEveryone) "إلغاء الإرسال / حذف" else "حذف لدي",
                                        tint = MaterialTheme.colorScheme.error,
                                        testTag = "message_action_delete"
                                    ) {
                                        deletingMessage = msg
                                        selectedMessageForActions = null
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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

    // Group Management Sheet (redesigned with top 3-dots menu for leave/delete)
    if (showManageSheet && isGroupLike) {
        ConnectGroupManageSheet(
            room = room,
            currentUserId = currentUserId,
            isPublic = isPublic,
            isAdmin = isAdmin,
            isOwner = isOwner,
            isMuted = isMuted,
            friends = friends,
            onPickGroupPhoto = {
                groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onUpdateGroupTitle = onUpdateGroupTitle,
            onShareInvite = shareGroupInvite,
            onRegenerateInvite = onRegenerateInvite,
            onToggleMute = onToggleMute,
            onAddFriendToGroup = onAddFriendToGroup,
            onOpenUserProfile = onOpenUserProfile,
            onToggleAdmin = onToggleAdmin,
            onRemoveMember = onRemoveMember,
            onRequestLeaveGroup = {
                showManageSheet = false
                confirmLeaveGroup = true
            },
            onRequestDeleteGroup = {
                showManageSheet = false
                confirmDeleteRoom = true
            },
            onDismiss = { showManageSheet = false }
        )
    }

    if (showForwardSheet && forwardTargetMessages.isNotEmpty()) {
        ConnectForwardSheet(
            rooms = allRooms,
            currentUserId = currentUserId,
            contactAliases = contactAliases,
            messageCount = forwardTargetMessages.size,
            busy = busy,
            onForward = { targetRooms, includeSaved ->
                onForwardMessages(forwardTargetMessages, targetRooms, includeSaved) {
                    showForwardSheet = false
                    forwardTargetMessages = emptyList()
                    selectedMessageIds = emptySet()
                }
            },
            onDismiss = {
                showForwardSheet = false
                forwardTargetMessages = emptyList()
            }
        )
    }

    if (showMediaSheet) {
        ConnectRoomMediaSheet(
            messages = messagesList,
            onOpenMedia = { m ->
                showMediaSheet = false
                val type = ConnectMessageType.fromRaw(m.messageType)
                if (type == ConnectMessageType.FILE) {
                    if (m.mediaUrl.startsWith("https://", ignoreCase = true)) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(m.mediaUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    } else if (m.hasMediaData) {
                        onLoadMediaFile(m) { file ->
                            ConnectMediaHelper.openFileWithSystem(context, file, m.mediaMimeType)
                        }
                    }
                } else if (m.mediaUrl.startsWith("https://", ignoreCase = true)) {
                    viewingMediaIndex = 0
                    viewingMediaUrl = m to m.mediaUrl
                } else {
                    onLoadMediaFile(m) { file ->
                        viewingMediaFile = m to file
                    }
                }
            },
            onDismiss = { showMediaSheet = false }
        )
    }

    if (confirmBulkDelete && selectedMessageIds.isNotEmpty()) {
        val selectedList = messagesList.filter { it.id in selectedMessageIds }
        val canAllEveryone = selectedList.all { (it.senderId == currentUserId || (isGroupLike && isAdmin)) && !it.deletedForEveryone }
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("حذف ${selectedMessageIds.size} رسالة") },
            text = { Text("اختر طريقة الحذف للرسائل المحددة:") },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            onDeleteMessagesForMe(selectedMessageIds.toList())
                            selectedMessageIds = emptySet()
                            confirmBulkDelete = false
                        }
                    ) { Text("حذف لدي فقط") }
                    if (canAllEveryone) {
                        TextButton(
                            onClick = {
                                onDeleteMessagesForEveryone(selectedMessageIds.toList())
                                selectedMessageIds = emptySet()
                                confirmBulkDelete = false
                            }
                        ) { Text("حذف للجميع", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) { Text("إلغاء") }
            }
        )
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
                            AdiTopBanner.show("أدخل رابط تحميل يبدأ بـ https://", isError = true)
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

    val urlPair = viewingMediaUrl
    val filePair = viewingMediaFile
    val activeMediaView: Triple<ConnectMessage, Uri, Boolean>? = when {
        urlPair != null -> runCatching {
            val (m, url) = urlPair
            Triple(m, Uri.parse(url), ConnectMessageType.fromRaw(m.messageType) == ConnectMessageType.VIDEO)
        }.getOrNull()
        filePair != null -> runCatching {
            val (m, file) = filePair
            Triple(m, Uri.fromFile(file), ConnectMessageType.fromRaw(m.messageType) == ConnectMessageType.VIDEO)
        }.getOrNull()
        else -> null
    }

    activeMediaView?.let { (mediaMsg, mediaUri, isVideo) ->
        val albumUrls = if (!isVideo && urlPair != null) mediaMsg.allImageUrls() else emptyList()
        ConnectMediaViewerDialog(
            mediaMsg = mediaMsg,
            mediaUri = mediaUri,
            isVideo = isVideo,
            imageUrls = albumUrls,
            initialIndex = viewingMediaIndex,
            savedVideoPosMs = if (isVideo) getVideoPositionMs(mediaMsg.id) else 0,
            onSaveVideoPosMs = { posMs ->
                if (isVideo) setVideoPositionMs(mediaMsg.id, posMs)
            },
            onDismiss = {
                viewingMediaUrl = null
                viewingMediaIndex = 0
                viewingMediaFile = null
            }
        )
    }
}

@Composable
private fun InstagramActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .let { base -> if (testTag != null) base.testTag(testTag) else base }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

