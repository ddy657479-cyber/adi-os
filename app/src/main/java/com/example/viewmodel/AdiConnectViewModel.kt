package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ActiveCallUiState
import com.example.core.AdiCallRingtoneManager
import com.example.core.AdiMessagingKeepAliveService
import com.example.core.AdiOneSignalManager
import com.example.core.AdiSoundEngine
import com.example.core.CloudinaryResourceType
import com.example.core.CloudinaryUploadException
import com.example.core.CloudinaryUploader
import com.example.core.ConnectCallManager
import com.example.core.ConnectLocalStore
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectNotificationHelper
import com.example.core.ConnectQrHelper
import com.example.core.ConnectSticker
import com.example.core.ConnectVoicePlayer
import com.example.core.ConnectVoiceRecorder
import com.example.core.LargeMediaInfo
import com.example.core.RecordedVoiceClip
import com.example.core.RoomThemeConfig
import com.example.core.VoicePlaybackState
import com.example.data.AdiRepository
import com.example.data.BlockedUser
import com.example.data.CallStatus
import com.example.data.ConnectCall
import com.example.data.ConnectCallRepository
import com.example.data.ConnectFriend
import com.example.data.ConnectFriendRequest
import com.example.data.ConnectMessage
import com.example.data.ConnectMessageType
import com.example.data.ConnectProfile
import com.example.data.ConnectReport
import com.example.data.ConnectRepository
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.example.data.ConnectSocialRepository
import com.example.data.ConnectStatus
import com.example.data.FriendRequestStatus
import com.example.data.NotificationCategory
import com.example.data.PrivacyLevel
import com.example.data.ProfileBadgesConfig
import com.example.data.ReportReason
import com.example.data.TypingStatus
import com.example.data.UiState
import com.example.data.UsernameAvailability
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MediaUploadStatus(
    val label: String,
    val progress: Float
)

enum class FailedMediaKind { IMAGE, VIDEO, FILE, VOICE }

data class PendingCloudMessage(
    val roomId: String,
    val messageType: ConnectMessageType,
    val secureUrl: String,
    val publicId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val thumbDataUri: String = "",
    val durationSec: Int = 0,
    val replyTo: ConnectMessage? = null
)

data class FailedMediaUpload(
    val id: String,
    val roomId: String,
    val uri: Uri?,
    val kind: FailedMediaKind,
    val replyTo: ConnectMessage?,
    val message: String = "تعذر إرسال المرفق — أعد المحاولة",
    val pendingSavedMedia: PendingCloudMessage? = null
) {
    val isVideo: Boolean get() = kind == FailedMediaKind.VIDEO
    val needsFirestoreSaveOnly: Boolean get() = pendingSavedMedia != null
}

data class LargeMediaPrompt(
    val roomId: String,
    val info: LargeMediaInfo,
    val replyTo: ConnectMessage? = null
)

class AdiConnectViewModel(
    private val appContext: Context,
    private val connectRepo: ConnectRepository,
    private val socialRepo: ConnectSocialRepository,
    private val callRepo: ConnectCallRepository,
    private val localStore: ConnectLocalStore,
    private val adiRepo: AdiRepository,
    private val soundEngine: AdiSoundEngine,
    val currentUserId: String,
    private val defaultDisplayName: String,
    private val defaultPhotoUrl: String
) : ViewModel() {

    private companion object {
        const val TAG = "AdiConnectVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.asUiState(): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Connect stream error", root)
                emit(UiState.Error(root.localizedMessage ?: "تعذر تحميل بيانات المحادثات."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _myProfile = MutableStateFlow(
        ConnectProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = defaultDisplayName.ifBlank { "مستكشف ADI" },
            codename = "ADI-${currentUserId.take(5).uppercase()}",
            photoUrl = defaultPhotoUrl,
            inviteCode = ""
        )
    )
    val myProfile: StateFlow<ConnectProfile> = _myProfile.asStateFlow()

    private val _profileLoaded = MutableStateFlow(false)
    val profileLoaded: StateFlow<Boolean> = _profileLoaded.asStateFlow()

    val roomsState: StateFlow<UiState<List<ConnectRoom>>> =
        connectRepo.observeRooms(currentUserId).asUiState()

    val publicRoomsState: StateFlow<UiState<List<ConnectRoom>>> =
        socialRepo.observePublicRooms(currentUserId).asUiState()

    val friendsState: StateFlow<UiState<List<ConnectFriend>>> =
        socialRepo.observeFriends(currentUserId).asUiState()

    val friendRequestsState: StateFlow<UiState<List<ConnectFriendRequest>>> =
        socialRepo.observeFriendRequests(currentUserId).asUiState()

    val blockedUsersState: StateFlow<UiState<List<BlockedUser>>> =
        connectRepo.observeBlockedUsers(currentUserId).asUiState()

    val reportsState: StateFlow<UiState<List<ConnectReport>>> =
        connectRepo.observeReports(currentUserId).asUiState()

    val statusesState: StateFlow<UiState<List<ConnectStatus>>> =
        socialRepo.observeActiveStatuses(currentUserId).asUiState()

    val activeCallsState: StateFlow<UiState<List<ConnectCall>>> =
        callRepo.observeActiveCallsForUser(currentUserId).asUiState()

    private val callManager = ConnectCallManager(appContext, callRepo, currentUserId, viewModelScope)
    val activeCallState: StateFlow<ActiveCallUiState?> = callManager.activeCallState

    private val _incomingCall = MutableStateFlow<ConnectCall?>(null)
    val incomingCall: StateFlow<ConnectCall?> = _incomingCall.asStateFlow()

    private val dismissedCallIds = mutableSetOf<String>()
    private val answeredCallIds = mutableSetOf<String>()
    private var outgoingRingTimeoutJob: Job? = null
    private var lastOutgoingRoom: ConnectRoom? = null
    private var lastOutgoingCallId: String? = null

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    val selectedRoomId: StateFlow<String?> = _selectedRoomId.asStateFlow()

    private val _messagesState = MutableStateFlow<UiState<List<ConnectMessage>>>(UiState.Success(emptyList()))
    val messagesState: StateFlow<UiState<List<ConnectMessage>>> = _messagesState.asStateFlow()

    private val _typingUsers = MutableStateFlow<List<TypingStatus>>(emptyList())
    val typingUsers: StateFlow<List<TypingStatus>> = _typingUsers.asStateFlow()

    private val _unreadRoomIds = MutableStateFlow<Set<String>>(emptySet())
    val unreadRoomIds: StateFlow<Set<String>> = _unreadRoomIds.asStateFlow()

    private val _mutedRoomIds = MutableStateFlow(localStore.getMutedRoomIds())
    val mutedRoomIds: StateFlow<Set<String>> = _mutedRoomIds.asStateFlow()

    private val _inAppNotificationsEnabled = MutableStateFlow(localStore.getInAppNotificationsEnabled())
    val inAppNotificationsEnabled: StateFlow<Boolean> = _inAppNotificationsEnabled.asStateFlow()

    private val _keepAliveServiceEnabled = MutableStateFlow(localStore.getKeepAliveServiceEnabled())
    val keepAliveServiceEnabled: StateFlow<Boolean> = _keepAliveServiceEnabled.asStateFlow()

    private val _friendActionBusyUids = MutableStateFlow<Set<String>>(emptySet())
    val friendActionBusyUids: StateFlow<Set<String>> = _friendActionBusyUids.asStateFlow()

    private val _contactAliases = MutableStateFlow(localStore.getAllContactAliases())
    val contactAliases: StateFlow<Map<String, String>> = _contactAliases.asStateFlow()

    private val _activePeerProfile = MutableStateFlow<ConnectProfile?>(null)
    val activePeerProfile: StateFlow<ConnectProfile?> = _activePeerProfile.asStateFlow()

    private val _verifiedPeerUids = MutableStateFlow<Set<String>>(emptySet())
    val verifiedPeerUids: StateFlow<Set<String>> = _verifiedPeerUids.asStateFlow()
    private val _onlinePeerUids = MutableStateFlow<Set<String>>(emptySet())
    val onlinePeerUids: StateFlow<Set<String>> = _onlinePeerUids.asStateFlow()
    private val peerProfileCache = mutableMapOf<String, ConnectProfile>()
    private val verifiedPeerJobs = mutableMapOf<String, Job>()

    fun setContactAlias(uid: String, alias: String) {
        if (uid.isBlank()) return
        val cleaned = alias.trim().take(60)
        localStore.setContactAlias(uid, cleaned)
        _contactAliases.value = localStore.getAllContactAliases()
        emitFeedback(
            if (cleaned.isNotBlank()) "تم حفظ الاسم المحلي «$cleaned» على جهازك فقط."
            else "تمت استعادة الاسم الأصلي."
        )
    }

    private val _roomThemeVersion = MutableStateFlow(0)
    val roomThemeVersion: StateFlow<Int> = _roomThemeVersion.asStateFlow()

    private val _searchResult = MutableStateFlow<ConnectProfile?>(null)
    val searchResult: StateFlow<ConnectProfile?> = _searchResult.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _usernameAvailability = MutableStateFlow<UsernameAvailability>(UsernameAvailability.Idle)
    val usernameAvailability: StateFlow<UsernameAvailability> = _usernameAvailability.asStateFlow()
    private var usernameCheckJob: Job? = null

    private val _viewedProfileState = MutableStateFlow<UiState<ConnectProfile>?>(null)
    val viewedProfileState: StateFlow<UiState<ConnectProfile>?> = _viewedProfileState.asStateFlow()

    private val _viewedFriendsState = MutableStateFlow<UiState<List<ConnectFriend>>>(UiState.Success(emptyList()))
    val viewedFriendsState: StateFlow<UiState<List<ConnectFriend>>> = _viewedFriendsState.asStateFlow()

    private val _viewedFriendshipState = MutableStateFlow<ConnectSocialRepository.VerifiedFriendshipState?>(null)
    val viewedFriendshipState: StateFlow<ConnectSocialRepository.VerifiedFriendshipState?> = _viewedFriendshipState.asStateFlow()
    private var viewedFriendshipJob: Job? = null

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _mediaUploadStatus = MutableStateFlow<MediaUploadStatus?>(null)
    val mediaUploadStatus: StateFlow<MediaUploadStatus?> = _mediaUploadStatus.asStateFlow()

    private val _failedMediaUpload = MutableStateFlow<FailedMediaUpload?>(null)
    val failedMediaUpload: StateFlow<FailedMediaUpload?> = _failedMediaUpload.asStateFlow()

    private val _largeMediaPrompt = MutableStateFlow<LargeMediaPrompt?>(null)
    val largeMediaPrompt: StateFlow<LargeMediaPrompt?> = _largeMediaPrompt.asStateFlow()

    fun dismissFailedMediaUpload() {
        _failedMediaUpload.value = null
    }

    fun dismissLargeMediaPrompt() {
        _largeMediaPrompt.value = null
    }

    fun retryFailedMediaUpload(room: ConnectRoom) {
        val pending = _failedMediaUpload.value ?: return
        if (pending.roomId != room.id) return
        val saved = pending.pendingSavedMedia
        if (saved != null) {
            savePendingCloudMessageOnly(room, pending.id, pending.kind, saved)
            return
        }
        val uri = pending.uri ?: return
        _failedMediaUpload.value = null
        when (pending.kind) {
            FailedMediaKind.IMAGE -> sendImageMessage(room, uri, pending.replyTo)
            FailedMediaKind.VIDEO -> sendVideoMessage(room, uri, pending.replyTo)
            FailedMediaKind.FILE -> sendFileMessage(room, uri, pending.replyTo)
            FailedMediaKind.VOICE -> emitFeedback("أعد تسجيل الرسالة الصوتية للمحاولة مجدداً.")
        }
    }

    private fun savePendingCloudMessageOnly(
        room: ConnectRoom,
        attemptId: String,
        kind: FailedMediaKind,
        saved: PendingCloudMessage
    ) {
        viewModelScope.launch {
            _busy.value = true
            _failedMediaUpload.value = null
            _mediaUploadStatus.value = MediaUploadStatus("جاري إعادة إرسال الرابط...", 0.96f)
            try {
                connectRepo.sendCloudMediaMessage(
                    userId = currentUserId,
                    room = room,
                    myProfile = _myProfile.value,
                    messageType = saved.messageType,
                    secureUrl = saved.secureUrl,
                    publicId = saved.publicId,
                    fileName = saved.fileName,
                    mimeType = saved.mimeType,
                    sizeBytes = saved.sizeBytes,
                    thumbDataUri = saved.thumbDataUri,
                    durationSec = saved.durationSec,
                    replyTo = saved.replyTo
                ).onSuccess {
                    _failedMediaUpload.value = null
                    soundEngine.playSuccess()
                    val preview = when (saved.messageType) {
                        ConnectMessageType.VOICE -> "🎤 رسالة صوتية"
                        ConnectMessageType.IMAGE -> "📷 صورة"
                        ConnectMessageType.VIDEO -> "🎥 فيديو"
                        else -> "📎 ${saved.fileName}"
                    }
                    notifyRoomRecipientsViaOneSignal(room, preview)
                }.onFailure { err ->
                    Log.w(TAG, "Retry Firestore save-only failed ($kind)", err)
                    val msg = "تم رفع الملف مسبقاً، تعذر حفظ الرسالة — أعد المحاولة لإرسال الرابط فقط."
                    _failedMediaUpload.value = FailedMediaUpload(
                        id = attemptId,
                        roomId = room.id,
                        uri = null,
                        kind = kind,
                        replyTo = saved.replyTo,
                        message = msg,
                        pendingSavedMedia = saved
                    )
                    emitFeedback(msg)
                }
            } finally {
                _mediaUploadStatus.value = null
                _busy.value = false
            }
        }
    }

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback: SharedFlow<String> = _feedback.asSharedFlow()

    val voicePlayer = ConnectVoicePlayer()
    val voiceRecorder = ConnectVoiceRecorder(appContext)
    val voicePlaybackState: StateFlow<VoicePlaybackState> = voicePlayer.state

    private var messageListenerJob: Job? = null
    private var typingListenerJob: Job? = null
    private var peerProfileListenerJob: Job? = null
    private var viewedProfileListenerJob: Job? = null
    private var viewedFriendsListenerJob: Job? = null
    private var viewedFriendsTargetUid: String? = null
    private var onlineExpiryTickerJob: Job? = null
    private var typingResetJob: Job? = null
    private var playbackProgressJob: Job? = null
    private var lastTypingSent = false
    private var lastSeenRoomTimestamps = mutableMapOf<String, Long>()
    private var knownRoomIds = mutableSetOf<String>()
    private var roomsBaselineLoaded = false
    private var knownRequestIds = mutableSetOf<String>()
    private var requestsBaselineLoaded = false

    init {
        viewModelScope.launch {
            connectRepo.ensureConnectProfile(
                userId = currentUserId,
                displayName = defaultDisplayName,
                codename = "ADI-${currentUserId.take(5).uppercase()}",
                photoUrl = defaultPhotoUrl
            ).onSuccess {
                _myProfile.value = it
                _profileLoaded.value = true
            }
                .onFailure {
                    _profileLoaded.value = true
                    emitFeedback("تعذر تهيئة ملف الاتصال: ${it.localizedMessage ?: "خطأ"}")
                }
        }

        // Observe own connect profile updates
        viewModelScope.launch {
            connectRepo.observeConnectProfile(currentUserId)
                .catch { error ->
                    val fs = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fs == null && error is CancellationException) throw error
                }
                .collect { profile ->
                    if (profile != null) {
                        _myProfile.value = profile
                        _profileLoaded.value = true
                        updateVerifiedPeerCache(currentUserId, profile.isVerified)
                    }
                }
        }

        // Real-time sync of verifiedPeerUids for all direct peers, friends, requests, and search result
        viewModelScope.launch {
            combine(
                roomsState,
                friendsState,
                friendRequestsState,
                _searchResult
            ) { rState, fState, reqState, search ->
                val uids = LinkedHashSet<String>()
                (rState as? UiState.Success)?.data.orEmpty().forEach { room ->
                    if (!room.isSelfChat(currentUserId)) {
                        room.peerUid(currentUserId)?.takeIf { it.isNotBlank() }?.let { uids.add(it) }
                    }
                }
                (fState as? UiState.Success)?.data.orEmpty().forEach { friend ->
                    if (friend.friendUid.isNotBlank()) uids.add(friend.friendUid)
                }
                (reqState as? UiState.Success)?.data.orEmpty().forEach { req ->
                    if (req.fromUid.isNotBlank() && req.fromUid != currentUserId) uids.add(req.fromUid)
                    if (req.toUid.isNotBlank() && req.toUid != currentUserId) uids.add(req.toUid)
                }
                search?.userId?.takeIf { it.isNotBlank() && it != currentUserId }?.let { uids.add(it) }
                uids.take(80).toSet()
            }
                .distinctUntilChanged()
                .collect { desiredUids ->
                    val stale = verifiedPeerJobs.keys.filter { it !in desiredUids }
                    stale.forEach { uid ->
                        verifiedPeerJobs.remove(uid)?.cancel()
                        peerProfileCache.remove(uid)
                        _verifiedPeerUids.value = _verifiedPeerUids.value - uid
                        _onlinePeerUids.value = _onlinePeerUids.value - uid
                    }
                    desiredUids.forEach { uid ->
                        if (uid !in verifiedPeerJobs) {
                            verifiedPeerJobs[uid] = viewModelScope.launch {
                                connectRepo.observePublicConnectProfile(uid)
                                    .catch { err ->
                                        val fs = generateSequence(err) { it.cause }
                                            .filterIsInstance<FirebaseFirestoreException>()
                                            .firstOrNull()
                                        if (fs == null && err is CancellationException) throw err
                                    }
                                    .collect { peer ->
                                        if (peer != null) {
                                            peerProfileCache[uid] = peer
                                        } else {
                                            peerProfileCache.remove(uid)
                                        }
                                        updateVerifiedPeerCache(uid, peer?.isVerified == true)
                                        recomputeOnlinePeerUids()
                                    }
                            }
                        }
                    }
                }
        }

        // Periodically expire stale online dots locally with zero extra Firestore reads
        onlineExpiryTickerJob = viewModelScope.launch {
            while (true) {
                delay(30_000L)
                recomputeOnlinePeerUids()
            }
        }

        // Auto-sync real friendsCount onto connect_profiles/{uid} for read-only public profile views
        viewModelScope.launch {
            friendsState.collect { st ->
                if (st !is UiState.Success) return@collect
                if (!_profileLoaded.value) return@collect
                val realCount = st.data.size
                if (realCount != _myProfile.value.friendsCount) {
                    socialRepo.syncFriendsCount(currentUserId, realCount)
                }
            }
        }

        // Watch incoming messages AND newly added groups + sync public stats
        viewModelScope.launch {
            roomsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val rooms = state.data
                if (_profileLoaded.value) {
                    val realMsgs = rooms.count { !it.isSelfChat(currentUserId) && ConnectRoomType.fromRaw(it.roomType) == ConnectRoomType.DIRECT }
                    val realGroups = rooms.count { ConnectRoomType.fromRaw(it.roomType) != ConnectRoomType.DIRECT }
                    val cur = _myProfile.value
                    if (realMsgs != cur.messagesCount || realGroups != cur.groupsCount) {
                        socialRepo.syncProfileStats(
                            userId = currentUserId,
                            messagesCount = realMsgs,
                            groupsCount = realGroups
                        )
                    }
                }
                if (!roomsBaselineLoaded) {
                    rooms.forEach { room ->
                        lastSeenRoomTimestamps[room.id] = room.lastMessageAt?.toDate()?.time ?: 0L
                        knownRoomIds.add(room.id)
                    }
                    roomsBaselineLoaded = true
                    return@collect
                }
                val prof = _myProfile.value
                val inAppAllowed = localStore.getInAppNotificationsEnabled()
                rooms.forEach { room ->
                    val isNewRoom = room.id !in knownRoomIds
                    if (isNewRoom) {
                        knownRoomIds.add(room.id)
                        val rType = ConnectRoomType.fromRaw(room.roomType)
                        val allowAlert = ConnectNotificationHelper.isAppInForeground && inAppAllowed
                        if ((rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC) &&
                            room.ownerId != currentUserId &&
                            prof.notifyGroups &&
                            localStore.getNotifyGroups() &&
                            !localStore.isRoomMuted(room.id) &&
                            allowAlert
                        ) {
                            val title = room.displayTitleFor(currentUserId)
                            emitFeedback("تمت إضافتك لمجموعة جديدة: $title")
                            adiRepo.addNotification(
                                userId = currentUserId,
                                title = "إضافة لمجموعة جديدة",
                                message = "تمت إضافتك إلى «$title»",
                                category = NotificationCategory.CONNECT
                            )
                        }
                    }

                    val msgTime = room.lastMessageAt?.toDate()?.time ?: 0L
                    val prevTime = lastSeenRoomTimestamps[room.id] ?: 0L
                    if (msgTime > prevTime) {
                        lastSeenRoomTimestamps[room.id] = msgTime
                        val fromOther = room.lastMessageSenderId.isNotBlank() &&
                            room.lastMessageSenderId != currentUserId
                        val viewingThisRoomInForeground = ConnectNotificationHelper.isAppInForeground &&
                            _selectedRoomId.value == room.id
                        if (fromOther && !viewingThisRoomInForeground) {
                            _unreadRoomIds.value = _unreadRoomIds.value + room.id
                            val isGroupRoom = ConnectRoomType.fromRaw(room.roomType) != ConnectRoomType.DIRECT
                            val notifyAllowed = if (isGroupRoom) {
                                prof.notifyGroups && localStore.getNotifyGroups()
                            } else {
                                prof.notifyMessages && localStore.getNotifyMessages()
                            }
                            val allowAlert = if (ConnectNotificationHelper.isAppInForeground) inAppAllowed else false
                            if (notifyAllowed && !localStore.isRoomMuted(room.id) && allowAlert) {
                                soundEngine.playPulse()
                                val notifTitle = room.displayTitleFor(currentUserId)
                                val senderPrefix = if (isGroupRoom && room.lastMessageSenderName.isNotBlank()) {
                                    "${room.lastMessageSenderName}: "
                                } else ""
                                val body = "$senderPrefix${room.lastMessageText.ifBlank { "رسالة جديدة" }}"
                                emitFeedback("رسالة جديدة من $notifTitle")
                                adiRepo.addNotification(
                                    userId = currentUserId,
                                    title = "رسالة جديدة من $notifTitle",
                                    message = body.take(200),
                                    category = NotificationCategory.CONNECT
                                )
                            }
                        } else if (fromOther && viewingThisRoomInForeground) {
                            if (inAppAllowed) soundEngine.playPulse()
                            markRoomRead(room.id)
                        }
                    }
                }
            }
        }

        // Watch incoming friend requests for notifications
        viewModelScope.launch {
            friendRequestsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val reqs = state.data
                if (!requestsBaselineLoaded) {
                    reqs.forEach { knownRequestIds.add(it.id) }
                    requestsBaselineLoaded = true
                    return@collect
                }
                val prof = _myProfile.value
                val inAppAllowed = localStore.getInAppNotificationsEnabled()
                reqs.forEach { req ->
                    if (req.id !in knownRequestIds) {
                        knownRequestIds.add(req.id)
                        val allowAlert = ConnectNotificationHelper.isAppInForeground && inAppAllowed
                        if (req.toUid == currentUserId &&
                            FriendRequestStatus.fromRaw(req.status) == FriendRequestStatus.PENDING &&
                            prof.notifyFriendRequests &&
                            localStore.getNotifyFriendRequests() &&
                            allowAlert
                        ) {
                            soundEngine.playPulse()
                            emitFeedback("طلب صداقة جديد من ${req.fromName}")
                            adiRepo.addNotification(
                                userId = currentUserId,
                                title = "طلب صداقة جديد",
                                message = "أرسل لك ${req.fromName} طلب صداقة",
                                category = NotificationCategory.CONNECT
                            )
                        }
                    }
                }
            }
        }

        // Watch incoming voice & video calls
        var lastNotifiedCallId: String? = null
        viewModelScope.launch {
            activeCallsState.collect { st ->
                if (st !is UiState.Success) return@collect
                val activeCall = activeCallState.value?.call
                val activeId = activeCall?.id

                // Cancel outgoing unanswered ring timer as soon as someone else joins!
                if (activeCall != null &&
                    activeCall.id == lastOutgoingCallId &&
                    activeCall.participantUids.size > 1
                ) {
                    outgoingRingTimeoutJob?.cancel()
                    outgoingRingTimeoutJob = null
                }

                val ringing = st.data.firstOrNull { call ->
                    CallStatus.fromRaw(call.status) == CallStatus.RINGING &&
                        call.callerUid != currentUserId &&
                        call.id != activeId &&
                        call.id !in dismissedCallIds &&
                        call.id !in answeredCallIds
                }
                _incomingCall.value = ringing
                if (ringing != null) {
                    // Background incoming/missed call alerts are delivered exclusively via OneSignal Push.
                    if (ConnectNotificationHelper.isAppInForeground) {
                        AdiCallRingtoneManager.start(appContext, ringing.id)
                    }
                    lastNotifiedCallId = ringing.id
                } else {
                    lastNotifiedCallId?.let { oldId ->
                        ConnectNotificationHelper.cancelCallNotification(appContext, oldId)
                    }
                    lastNotifiedCallId = null
                    AdiCallRingtoneManager.stop()
                }
            }
        }

        // Keep voice player progress fresh while playing
        playbackProgressJob = viewModelScope.launch {
            while (true) {
                delay(250L)
                voicePlayer.refreshProgress()
            }
        }
    }

    fun getRoomTheme(roomId: String): RoomThemeConfig = localStore.getRoomTheme(roomId)

    fun saveRoomWallpaper(roomId: String, uri: Uri, dimAlpha: Float) {
        viewModelScope.launch {
            ConnectMediaHelper.saveRoomWallpaper(appContext, roomId, uri)
                .onSuccess { saved ->
                    localStore.setRoomTheme(roomId, saved.localPath, dimAlpha)
                    _roomThemeVersion.value++
                    emitFeedback("تم تطبيق خلفية المحادثة وحفظها.")
                    if (saved.backupDataUri.isNotBlank()) {
                        connectRepo.saveRoomThemeRemote(currentUserId, roomId, saved.backupDataUri, dimAlpha)
                    }
                }
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر قراءة الصورة المختارة.")
                }
        }
    }

    fun ensureRoomThemeLoaded(roomId: String) {
        if (roomId.isBlank()) return
        val current = runCatching { localStore.getRoomTheme(roomId) }.getOrNull() ?: return
        val localFile = current.wallpaperPath?.let { path ->
            runCatching { java.io.File(path) }.getOrNull()
        }
        if (localFile != null && runCatching { localFile.exists() }.getOrDefault(false)) return
        viewModelScope.launch {
            runCatching {
                val backup = connectRepo.fetchRoomThemeRemote(currentUserId, roomId) ?: return@runCatching
                if (backup.wallpaperDataUri.isBlank()) return@runCatching
                val restoredPath = ConnectMediaHelper.restoreWallpaperFromDataUri(
                    context = appContext,
                    roomId = roomId,
                    dataUri = backup.wallpaperDataUri
                ) ?: return@runCatching
                localStore.setRoomTheme(roomId, restoredPath, backup.dimAlpha.toFloat().coerceIn(0.15f, 0.85f))
                _roomThemeVersion.value++
            }
        }
    }

    fun updateRoomDimOnly(roomId: String, dimAlpha: Float) {
        val cur = localStore.getRoomTheme(roomId)
        localStore.setRoomTheme(roomId, cur.wallpaperPath, dimAlpha)
        _roomThemeVersion.value++
    }

    fun clearRoomWallpaper(roomId: String) {
        localStore.clearRoomWallpaper(roomId)
        _roomThemeVersion.value++
        viewModelScope.launch {
            connectRepo.clearRoomThemeRemote(currentUserId, roomId)
        }
        emitFeedback("تمت إزالة الخلفية المخصصة.")
    }

    fun toggleRoomMute(roomId: String) {
        val nextMuted = !localStore.isRoomMuted(roomId)
        localStore.setRoomMuted(roomId, nextMuted)
        _mutedRoomIds.value = localStore.getMutedRoomIds()
        emitFeedback(if (nextMuted) "تم كتم إشعارات هذه المحادثة." else "تم تفعيل إشعارات هذه المحادثة.")
    }

    fun setInAppNotificationsEnabled(enabled: Boolean) {
        localStore.setInAppNotificationsEnabled(enabled)
        _inAppNotificationsEnabled.value = enabled
        emitFeedback(
            if (enabled) "تم تفعيل الإشعارات داخل التطبيق."
            else "تم إيقاف الإشعارات داخل التطبيق (تبقى الإشعارات الخارجية فعّالة)."
        )
    }

    fun setKeepAliveServiceEnabled(enabled: Boolean) {
        localStore.setKeepAliveServiceEnabled(enabled)
        _keepAliveServiceEnabled.value = enabled
        if (enabled) {
            AdiMessagingKeepAliveService.start(appContext)
            emitFeedback("تم تفعيل الإشعارات خارج التطبيق.")
        } else {
            AdiMessagingKeepAliveService.stop(appContext)
            emitFeedback("تم إيقاف خدمة الإشعارات في الخلفية.")
        }
    }

    fun setHideFriends(hidden: Boolean) {
        localStore.setHideFriendsList(hidden)
        _myProfile.value = _myProfile.value.copy(hideFriends = hidden)
        viewModelScope.launch {
            launch {
                adiRepo.updatePrivacy(currentUserId, hideFriends = hidden)
            }
            socialRepo.updateHideFriends(currentUserId, hidden)
                .onSuccess {
                    emitFeedback(
                        if (hidden) "أصبحت قائمة الأصدقاء خاصة."
                        else "أصبحت قائمة الأصدقاء عامة."
                    )
                }
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر تحديث إعداد خصوصية الأصدقاء.")
                }
        }
    }

    fun uploadProfileBanner(uri: Uri, onDone: (String) -> Unit = {}) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                emitFeedback("جاري رفع صورة البانر...")
                val prepared = ConnectMediaHelper.prepareUriForCloudUpload(
                    context = appContext,
                    sourceUri = uri,
                    isImage = true,
                    isVideo = false
                ).getOrElse {
                    emitFeedback(it.localizedMessage ?: "تعذر قراءة صورة البانر.")
                    return@launch
                }
                try {
                    val uploaded = CloudinaryUploader.uploadFile(
                        file = prepared.file,
                        fileName = prepared.fileName,
                        mimeType = prepared.mimeType,
                        resourceType = CloudinaryResourceType.IMAGE,
                        folder = "adi_os_banners/$currentUserId",
                        onProgress = {}
                    ).getOrElse { err ->
                        val msg = (err as? CloudinaryUploadException)?.userMessage
                            ?: "تعذر رفع صورة البانر — أعد المحاولة."
                        emitFeedback(msg)
                        return@launch
                    }
                    val bannerUrl = uploaded.secureUrl
                    val cur = _myProfile.value
                    _myProfile.value = cur.copy(bannerUrl = bannerUrl)
                    launch {
                        runCatching {
                            adiRepo.updateProfile(
                                userId = currentUserId,
                                displayName = cur.displayName.ifBlank { defaultDisplayName },
                                bannerUrl = bannerUrl
                            )
                        }
                    }
                    if (cur.username.isNotBlank()) {
                        socialRepo.updateProfileDetails(
                            userId = currentUserId,
                            currentProfile = cur,
                            displayName = cur.displayName.ifBlank { defaultDisplayName },
                            rawUsername = cur.username,
                            bio = cur.bio,
                            statusText = cur.statusText,
                            photoUrl = cur.photoUrl,
                            bannerUrl = bannerUrl,
                            bannerOffsetY = cur.bannerOffsetY,
                            bannerZoom = cur.bannerZoom
                        )
                    }
                    soundEngine.playSuccess()
                    emitFeedback("تم تحديث صورة البانر بنجاح.")
                    onDone(bannerUrl)
                } finally {
                    runCatching { prepared.file.delete() }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun setPresence(online: Boolean) {
        viewModelScope.launch {
            socialRepo.setPresence(currentUserId, online)
        }
    }

    fun markRoomRead(roomId: String) {
        viewModelScope.launch {
            connectRepo.markRoomRead(currentUserId, roomId)
        }
    }

    fun syncProfileIdentity(displayName: String, codename: String, photoUrl: String) {
        val cur = _myProfile.value
        val preserveCustomPhoto = cur.photoUrl.startsWith("data:image/")
        val nextPhoto = if (preserveCustomPhoto) cur.photoUrl else photoUrl
        if (cur.displayName == displayName && cur.codename == codename && cur.photoUrl == nextPhoto) return
        viewModelScope.launch {
            connectRepo.ensureConnectProfile(
                userId = currentUserId,
                displayName = displayName,
                codename = codename,
                photoUrl = nextPhoto
            ).onSuccess { _myProfile.value = it }
        }
    }

    fun updateBadges(badges: ProfileBadgesConfig) {
        val clean = badges.normalized()
        _myProfile.value = _myProfile.value.copy(badges = clean)
        viewModelScope.launch {
            socialRepo.updateBadges(currentUserId, clean)
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر مزامنة الشارات.")
                }
        }
    }

    fun updateProfileDetails(
        displayName: String,
        rawUsername: String,
        bio: String,
        statusText: String,
        photoUrl: String,
        bannerUrl: String = _myProfile.value.bannerUrl,
        bannerOffsetY: Double = _myProfile.value.bannerOffsetY,
        bannerZoom: Double = _myProfile.value.bannerZoom,
        onDone: () -> Unit = {},
        onFailure: (String) -> Unit = {}
    ) {
        if (_busy.value) return
        val normalizedUsername = ConnectQrHelper.canonicalizeUsername(rawUsername)
        val validationError = ConnectQrHelper.validateUsernameError(normalizedUsername, allowEmpty = false)
        if (validationError != null) {
            emitFeedback(validationError)
            onFailure(validationError)
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val result = socialRepo.updateProfileDetails(
                userId = currentUserId,
                currentProfile = _myProfile.value,
                displayName = displayName,
                rawUsername = normalizedUsername,
                bio = bio,
                statusText = statusText,
                photoUrl = photoUrl,
                bannerUrl = bannerUrl,
                bannerOffsetY = bannerOffsetY,
                bannerZoom = bannerZoom
            )
            _busy.value = false
            result.onSuccess { updated ->
                _myProfile.value = updated
                // Keep users/{uid} displayName/photoUrl in sync so LaunchedEffect doesn't revert them
                launch {
                    runCatching {
                        adiRepo.updateProfile(
                            userId = currentUserId,
                            displayName = updated.displayName,
                            photoUrl = updated.photoUrl
                        )
                    }
                }
                _usernameAvailability.value = if (updated.username.isNotBlank()) {
                    UsernameAvailability.Current(updated.username)
                } else {
                    UsernameAvailability.Idle
                }
                soundEngine.playSuccess()
                emitFeedback("تم حفظ الملف الشخصي بنجاح.")
                onDone()
            }.onFailure {
                val msg = it.localizedMessage ?: "تعذر حفظ الملف الشخصي."
                emitFeedback(msg)
                onFailure(msg)
            }
        }
    }

    fun checkUsernameAvailability(rawUsername: String) {
        usernameCheckJob?.cancel()
        val candidate = ConnectQrHelper.canonicalizeUsername(rawUsername)
        if (candidate.isEmpty()) {
            _usernameAvailability.value = UsernameAvailability.Idle
            return
        }
        val validationError = ConnectQrHelper.validateUsernameError(candidate, allowEmpty = false)
        if (validationError != null) {
            _usernameAvailability.value = UsernameAvailability.Invalid(validationError)
            return
        }
        val currentUser = ConnectQrHelper.normalizeUsername(_myProfile.value.username)
        if (candidate == currentUser) {
            _usernameAvailability.value = UsernameAvailability.Current(candidate)
            return
        }
        _usernameAvailability.value = UsernameAvailability.Checking
        usernameCheckJob = viewModelScope.launch {
            delay(400)
            _usernameAvailability.value = socialRepo.checkUsernameAvailability(candidate, currentUserId)
        }
    }

    fun resetUsernameAvailability() {
        usernameCheckJob?.cancel()
        _usernameAvailability.value = UsernameAvailability.Idle
    }

    fun updateUsernameOnly(rawUsername: String, onDone: (Boolean) -> Unit = {}) {
        val cur = _myProfile.value
        val candidate = ConnectQrHelper.canonicalizeUsername(rawUsername)
        val err = ConnectQrHelper.validateUsernameError(candidate, allowEmpty = false)
        if (err != null) {
            emitFeedback(err)
            onDone(false)
            return
        }
        if (candidate == ConnectQrHelper.normalizeUsername(cur.username)) {
            onDone(true)
            return
        }
        updateProfileDetails(
            displayName = cur.displayName.ifBlank { defaultDisplayName },
            rawUsername = candidate,
            bio = cur.bio,
            statusText = cur.statusText,
            photoUrl = cur.photoUrl.ifBlank { defaultPhotoUrl },
            bannerUrl = cur.bannerUrl,
            bannerOffsetY = cur.bannerOffsetY,
            bannerZoom = cur.bannerZoom,
            onDone = { onDone(true) },
            onFailure = { onDone(false) }
        )
    }

    fun updatePrivacyAndNotifications(
        showOnline: Boolean,
        showLastSeen: Boolean,
        messagePrivacy: PrivacyLevel,
        photoPrivacy: PrivacyLevel,
        bioPrivacy: PrivacyLevel,
        notifyMessages: Boolean,
        notifyFriendRequests: Boolean,
        notifyGroups: Boolean
    ) {
        localStore.setNotificationPrefs(notifyMessages, notifyFriendRequests, notifyGroups)
        _myProfile.value = _myProfile.value.copy(
            showOnlineStatus = showOnline,
            showLastSeen = showLastSeen,
            messagePrivacy = messagePrivacy.name,
            photoPrivacy = photoPrivacy.name,
            bioPrivacy = bioPrivacy.name,
            notifyMessages = notifyMessages,
            notifyFriendRequests = notifyFriendRequests,
            notifyGroups = notifyGroups
        )
        viewModelScope.launch {
            launch {
                adiRepo.updatePrivacy(currentUserId, showOnlineStatus = showOnline)
            }
            socialRepo.updatePrivacyAndNotifications(
                userId = currentUserId,
                showOnlineStatus = showOnline,
                showLastSeen = showLastSeen,
                messagePrivacy = messagePrivacy,
                photoPrivacy = photoPrivacy,
                bioPrivacy = bioPrivacy,
                notifyMessages = notifyMessages,
                notifyFriendRequests = notifyFriendRequests,
                notifyGroups = notifyGroups
            ).onSuccess {
                soundEngine.playSuccess()
                emitFeedback("تم تحديث إعدادات الخصوصية والإشعارات.")
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر حفظ الإعدادات.")
            }
        }
    }

    fun searchUsername(rawUsername: String) {
        viewModelScope.launch {
            _searching.value = true
            _searchError.value = null
            _searchResult.value = null
            socialRepo.searchByUsername(rawUsername)
                .onSuccess { _searchResult.value = it }
                .onFailure { _searchError.value = it.localizedMessage ?: "لم يُعثر على الحساب." }
            _searching.value = false
        }
    }

    fun clearUsernameSearch() {
        _searchResult.value = null
        _searchError.value = null
    }

    fun handleQrPayload(rawPayload: String) {
        val target = ConnectQrHelper.parseQrTarget(rawPayload)
        if (target == null) {
            emitFeedback("رمز QR غير صالح لـ ADI CONNECT.")
            return
        }
        val (kind, value) = target
        if (kind == "USERNAME") {
            viewModelScope.launch {
                socialRepo.searchByUsername(value)
                    .onSuccess { profile ->
                        if (profile.userId == currentUserId) {
                            emitFeedback("هذا رمز QR الخاص بحسابك.")
                        } else {
                            sendFriendRequest(profile)
                        }
                    }
                    .onFailure { emitFeedback(it.localizedMessage ?: "تعذر العثور على المستخدم.") }
            }
        } else {
            redeemInvite(value)
        }
    }

    fun sendFriendRequest(target: ConnectProfile) {
        val targetUid = target.userId
        if (targetUid.isBlank() || targetUid in _friendActionBusyUids.value) return
        viewModelScope.launch {
            _friendActionBusyUids.value = _friendActionBusyUids.value + targetUid
            try {
                android.util.Log.d("AdiConnectVM", "sendFriendRequest -> to=$targetUid (${target.username})")
                socialRepo.sendFriendRequest(currentUserId, _myProfile.value, target)
                    .onSuccess {
                        soundEngine.playSuccess()
                        if (_viewedFriendshipState.value?.userId == targetUid || viewedFriendsTargetUid == targetUid) {
                            _viewedFriendshipState.value = ConnectSocialRepository.VerifiedFriendshipState(
                                userId = targetUid,
                                isFriend = false,
                                outgoingRequest = ConnectFriendRequest(
                                    id = "${currentUserId}__${targetUid}",
                                    fromUid = currentUserId,
                                    toUid = targetUid,
                                    fromName = _myProfile.value.displayName.ifBlank { defaultDisplayName },
                                    fromUsername = _myProfile.value.username,
                                    fromPhotoUrl = _myProfile.value.photoUrl,
                                    toName = target.displayName,
                                    toUsername = target.username,
                                    toPhotoUrl = target.photoUrl,
                                    status = FriendRequestStatus.PENDING.name
                                ),
                                incomingRequest = null
                            )
                        }
                        refreshViewedFriendship(targetUid)
                        val msg = "تم إرسال طلب الصداقة إلى ${target.displayName.ifBlank { target.username }}."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = false, force = true)
                        emitFeedback(msg)
                        val senderName = _myProfile.value.displayName.ifBlank { defaultDisplayName }.ifBlank { "مستخدم ADI" }
                        viewModelScope.launch {
                            AdiOneSignalManager.sendDirectPush(
                                recipientUids = listOf(targetUid),
                                roomId = "",
                                type = "FRIEND_REQUEST",
                                title = "طلب صداقة جديد",
                                body = "أرسل لك $senderName طلب صداقة داخل ADI CONNECT"
                            )
                        }
                    }
                    .onFailure {
                        android.util.Log.e("AdiConnectVM", "sendFriendRequest failed: ${it.message}", it)
                        // Re-sync actual Firestore friendship state so the button reflects reality immediately
                        refreshViewedFriendship(targetUid)
                        val msg = it.localizedMessage ?: "تعذر إرسال طلب الصداقة."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = true, force = true)
                        emitFeedback(msg)
                    }
            } finally {
                _friendActionBusyUids.value = _friendActionBusyUids.value - targetUid
            }
        }
    }

    fun acceptFriendRequest(req: ConnectFriendRequest) {
        val peerUid = if (req.fromUid == currentUserId) req.toUid else req.fromUid
        if (peerUid.isNotBlank() && peerUid in _friendActionBusyUids.value) return
        viewModelScope.launch {
            if (peerUid.isNotBlank()) _friendActionBusyUids.value = _friendActionBusyUids.value + peerUid
            try {
                socialRepo.acceptFriendRequest(currentUserId, req, _myProfile.value)
                    .onSuccess {
                        soundEngine.playSuccess()
                        if (peerUid.isNotBlank()) {
                            _viewedFriendshipState.value = ConnectSocialRepository.VerifiedFriendshipState(
                                userId = peerUid,
                                isFriend = true,
                                outgoingRequest = null,
                                incomingRequest = null
                            )
                            refreshViewedFriendship(peerUid)
                        }
                        val msg = "أصبح ${req.fromName} ضمن أصدقائك!"
                        com.example.ui.components.AdiTopBanner.show(msg, isError = false, force = true)
                        emitFeedback(msg)
                    }
                    .onFailure {
                        if (peerUid.isNotBlank()) refreshViewedFriendship(peerUid)
                        val msg = it.localizedMessage ?: "تعذر قبول الطلب."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = true, force = true)
                        emitFeedback(msg)
                    }
            } finally {
                if (peerUid.isNotBlank()) _friendActionBusyUids.value = _friendActionBusyUids.value - peerUid
            }
        }
    }

    fun declineOrCancelFriendRequest(req: ConnectFriendRequest) {
        val peerUid = if (req.fromUid == currentUserId) req.toUid else req.fromUid
        val isCancelBySender = req.fromUid == currentUserId
        if (peerUid.isNotBlank() && peerUid in _friendActionBusyUids.value) return
        viewModelScope.launch {
            if (peerUid.isNotBlank()) _friendActionBusyUids.value = _friendActionBusyUids.value + peerUid
            try {
                socialRepo.declineOrCancelFriendRequest(currentUserId, req)
                    .onSuccess {
                        if (peerUid.isNotBlank()) {
                            _viewedFriendshipState.value = ConnectSocialRepository.VerifiedFriendshipState(
                                userId = peerUid,
                                isFriend = false,
                                outgoingRequest = null,
                                incomingRequest = null
                            )
                            refreshViewedFriendship(peerUid)
                        }
                        val msg = if (isCancelBySender) "تم إلغاء طلب الصداقة." else "تم رفض طلب الصداقة."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = false, force = true)
                        emitFeedback(msg)
                    }
                    .onFailure {
                        if (peerUid.isNotBlank()) refreshViewedFriendship(peerUid)
                        val msg = it.localizedMessage ?: "تعذر تنفيذ العملية."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = true, force = true)
                        emitFeedback(msg)
                    }
            } finally {
                if (peerUid.isNotBlank()) _friendActionBusyUids.value = _friendActionBusyUids.value - peerUid
            }
        }
    }

    fun removeFriend(friendUid: String) {
        if (friendUid.isBlank() || friendUid in _friendActionBusyUids.value) return
        viewModelScope.launch {
            _friendActionBusyUids.value = _friendActionBusyUids.value + friendUid
            try {
                socialRepo.removeFriend(currentUserId, friendUid)
                    .onSuccess {
                        _viewedFriendshipState.value = ConnectSocialRepository.VerifiedFriendshipState(
                            userId = friendUid,
                            isFriend = false,
                            outgoingRequest = null,
                            incomingRequest = null
                        )
                        refreshViewedFriendship(friendUid)
                        val msg = "تمت إزالة الصديق وحذف الطلبات السابقة."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = false, force = true)
                        emitFeedback(msg)
                    }
                    .onFailure {
                        refreshViewedFriendship(friendUid)
                        val msg = it.localizedMessage ?: "تعذر الإزالة."
                        com.example.ui.components.AdiTopBanner.show(msg, isError = true, force = true)
                        emitFeedback(msg)
                    }
            } finally {
                _friendActionBusyUids.value = _friendActionBusyUids.value - friendUid
            }
        }
    }

    private fun refreshViewedFriendship(targetUid: String) {
        if (targetUid.isBlank() || targetUid == currentUserId) {
            _viewedFriendshipState.value = null
            return
        }
        viewedFriendshipJob?.cancel()
        viewedFriendshipJob = viewModelScope.launch {
            val verified = socialRepo.fetchFriendshipState(currentUserId, targetUid)
            if (viewedProfileListenerJob?.isActive == true || _viewedProfileState.value != null) {
                _viewedFriendshipState.value = verified
            }
        }
    }

    private fun updateVerifiedPeerCache(uid: String, isVerified: Boolean) {
        if (uid.isBlank()) return
        val current = _verifiedPeerUids.value
        val next = if (isVerified) current + uid else current - uid
        if (next != current) {
            _verifiedPeerUids.value = next
        }
    }

    private fun recomputeOnlinePeerUids() {
        val nowMs = System.currentTimeMillis()
        val next = peerProfileCache
            .filter { (uid, profile) -> uid != currentUserId && profile.isEffectivelyOnline(nowMs) }
            .keys
            .toSet()
        if (next != _onlinePeerUids.value) {
            _onlinePeerUids.value = next
        }
    }

    private fun syncViewedFriendsSubscription(targetUid: String, canView: Boolean) {
        if (!canView) {
            viewedFriendsListenerJob?.cancel()
            viewedFriendsListenerJob = null
            viewedFriendsTargetUid = null
            _viewedFriendsState.value = UiState.Success(emptyList())
            return
        }
        if (viewedFriendsTargetUid == targetUid && viewedFriendsListenerJob?.isActive == true) {
            return
        }
        viewedFriendsListenerJob?.cancel()
        viewedFriendsTargetUid = targetUid
        _viewedFriendsState.value = UiState.Loading
        viewedFriendsListenerJob = viewModelScope.launch {
            socialRepo.observePublicFriends(targetUid)
                .catch { error ->
                    val fs = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fs == null && error is CancellationException) throw error
                    _viewedFriendsState.value = if (fs?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        UiState.Error("هذه القائمة خاصة")
                    } else {
                        UiState.Error("تعذر تحميل قائمة الأصدقاء.")
                    }
                }
                .collect { list ->
                    _viewedFriendsState.value = UiState.Success(list)
                }
        }
    }

    fun openUserProfile(userId: String) {
        if (userId.isBlank()) return
        viewedProfileListenerJob?.cancel()
        viewedFriendsListenerJob?.cancel()
        viewedFriendshipJob?.cancel()
        viewedFriendsTargetUid = null
        _viewedFriendshipState.value = null
        _viewedFriendsState.value = UiState.Loading
        _viewedProfileState.value = UiState.Loading
        if (userId != currentUserId) {
            refreshViewedFriendship(userId)
        }
        viewedProfileListenerJob = viewModelScope.launch {
            var emittedAny = false
            connectRepo.observePublicConnectProfile(userId)
                .catch { error ->
                    val fs = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fs == null && error is CancellationException) throw error
                    if (!emittedAny) {
                        _viewedProfileState.value = UiState.Error("تعذر تحميل الملف الشخصي لهذا المستخدم.")
                        _viewedFriendsState.value = UiState.Success(emptyList())
                    }
                }
                .collect { loaded ->
                    emittedAny = true
                    if (loaded != null) {
                        val effectiveUid = loaded.userId.ifBlank { userId }
                        _viewedProfileState.value = UiState.Success(loaded)
                        peerProfileCache[effectiveUid] = loaded
                        updateVerifiedPeerCache(effectiveUid, loaded.isVerified)
                        recomputeOnlinePeerUids()
                        val isSelf = effectiveUid == currentUserId
                        syncViewedFriendsSubscription(effectiveUid, canView = isSelf || !loaded.hideFriends)
                    } else {
                        _viewedProfileState.value = UiState.Error("تعذر تحميل الملف الشخصي لهذا المستخدم.")
                        syncViewedFriendsSubscription(userId, canView = false)
                    }
                }
        }
    }

    fun closeUserProfile() {
        viewedProfileListenerJob?.cancel()
        viewedProfileListenerJob = null
        viewedFriendsListenerJob?.cancel()
        viewedFriendsListenerJob = null
        viewedFriendshipJob?.cancel()
        viewedFriendshipJob = null
        viewedFriendsTargetUid = null
        _viewedFriendshipState.value = null
        _viewedProfileState.value = null
        _viewedFriendsState.value = UiState.Success(emptyList())
    }

    fun openChatWithProfile(profile: ConnectProfile) {
        if (profile.userId.isBlank() || profile.userId == currentUserId) return
        openChatWithFriend(
            ConnectFriend(
                userId = currentUserId,
                friendUid = profile.userId,
                displayName = profile.displayName.ifBlank { "مستخدم ADI" },
                username = profile.username,
                photoUrl = profile.photoUrl
            )
        )
    }

    fun openChatWithFriend(friend: ConnectFriend) {
        viewModelScope.launch {
            _busy.value = true
            val result = socialRepo.openOrCreateDirectChatWithFriend(
                userId = currentUserId,
                myProfile = _myProfile.value,
                peerUid = friend.friendUid,
                peerName = friend.displayName,
                peerPhotoUrl = friend.photoUrl,
                peerCodename = ConnectQrHelper.formatUsername(friend.username).ifBlank { "ADI" }
            )
            _busy.value = false
            result.onSuccess { roomId -> openRoom(roomId) }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر فتح المحادثة.") }
        }
    }

    fun openSavedMessages() {
        viewModelScope.launch {
            _busy.value = true
            val result = connectRepo.openOrCreateSavedMessagesRoom(currentUserId, _myProfile.value)
            _busy.value = false
            result.onSuccess { room ->
                openRoom(room.id)
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر فتح ملاحظاتي.")
            }
        }
    }

    fun openRoom(roomId: String) {
        if (roomId.isBlank() || _selectedRoomId.value == roomId) return
        _selectedRoomId.value = roomId
        ConnectNotificationHelper.activeOpenRoomId = roomId
        _unreadRoomIds.value = _unreadRoomIds.value - roomId
        _messagesState.value = UiState.Loading
        _typingUsers.value = emptyList()
        runCatching { markRoomRead(roomId) }
        runCatching { ensureRoomThemeLoaded(roomId) }

        messageListenerJob?.cancel()
        messageListenerJob = viewModelScope.launch {
            connectRepo.observeMessages(currentUserId, roomId)
                .catch { error ->
                    val fs = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fs == null && error is CancellationException) throw error
                    _messagesState.value = UiState.Error(
                        fs?.localizedMessage ?: error.localizedMessage ?: "تعذر تحميل الرسائل."
                    )
                }
                .collect { msgs ->
                    _messagesState.value = UiState.Success(msgs)
                }
        }

        typingListenerJob?.cancel()
        typingListenerJob = viewModelScope.launch {
            connectRepo.observeTyping(currentUserId, roomId)
                .catch { /* keep quiet if room closes */ }
                .collect { list -> _typingUsers.value = list }
        }

        peerProfileListenerJob?.cancel()
        _activePeerProfile.value = null
        peerProfileListenerJob = viewModelScope.launch {
            var activeObservedPeerUid: String? = null
            var innerJob: Job? = null
            roomsState.collect { st ->
                val room = (st as? UiState.Success)?.data?.firstOrNull { it.id == roomId }
                val resolvedPeerUid = if (room != null && !room.isSelfChat(currentUserId)) {
                    room.peerUid(currentUserId)?.takeIf { it.isNotBlank() }
                } else null
                if (resolvedPeerUid == activeObservedPeerUid) return@collect
                activeObservedPeerUid = resolvedPeerUid
                innerJob?.cancel()
                if (resolvedPeerUid == null) {
                    _activePeerProfile.value = null
                } else {
                    innerJob = viewModelScope.launch {
                        connectRepo.observePublicConnectProfile(resolvedPeerUid)
                            .catch { err ->
                                val fs = generateSequence(err) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (fs == null && err is CancellationException) throw err
                            }
                            .collect { profile ->
                                _activePeerProfile.value = profile
                                updateVerifiedPeerCache(resolvedPeerUid, profile?.isVerified == true)
                            }
                    }
                }
            }
        }
    }

    fun closeRoom() {
        voicePlayer.stop()
        voiceRecorder.cancelRecording()
        messageListenerJob?.cancel()
        typingListenerJob?.cancel()
        peerProfileListenerJob?.cancel()
        typingResetJob?.cancel()
        messageListenerJob = null
        typingListenerJob = null
        peerProfileListenerJob = null
        _activePeerProfile.value = null
        _selectedRoomId.value = null
        ConnectNotificationHelper.activeOpenRoomId = null
        _typingUsers.value = emptyList()
        _messagesState.value = UiState.Success(emptyList())
    }

    fun updateTyping(room: ConnectRoom, isTyping: Boolean) {
        typingResetJob?.cancel()
        if (isTyping != lastTypingSent) {
            lastTypingSent = isTyping
            viewModelScope.launch {
                connectRepo.setTyping(currentUserId, room, _myProfile.value.displayName, isTyping)
            }
        }
        if (isTyping) {
            typingResetJob = viewModelScope.launch {
                delay(3500L)
                lastTypingSent = false
                connectRepo.setTyping(currentUserId, room, _myProfile.value.displayName, false)
            }
        }
    }

    fun redeemInvite(rawCodeOrLink: String, onOpened: (String) -> Unit = {}) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = connectRepo.redeemInviteCode(currentUserId, rawCodeOrLink, _myProfile.value)
            _busy.value = false
            result.onSuccess { (roomId, msg) ->
                soundEngine.playSuccess()
                emitFeedback(msg)
                openRoom(roomId)
                onOpened(roomId)
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر استخدام رمز الدعوة.")
            }
        }
    }

    fun createGroupOrPublicRoom(
        title: String,
        photoUrl: String,
        isPublic: Boolean,
        onCreated: (String) -> Unit = {}
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = if (isPublic) {
                socialRepo.createPublicRoom(currentUserId, title, photoUrl, _myProfile.value)
            } else {
                connectRepo.createGroup(currentUserId, title, photoUrl, _myProfile.value)
            }
            _busy.value = false
            result.onSuccess { roomId ->
                soundEngine.playSuccess()
                emitFeedback(if (isPublic) "تم إنشاء الغرفة العامة بنجاح." else "تم إنشاء المجموعة الخاصة بنجاح.")
                openRoom(roomId)
                onCreated(roomId)
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر الإنشاء.")
            }
        }
    }

    fun createOrOpenSquadGroup(
        squadMembers: List<com.example.data.SquadMember>,
        onDone: () -> Unit = {}
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = connectRepo.createOrOpenSquadGroup(currentUserId, _myProfile.value, squadMembers)
            _busy.value = false
            result.onSuccess { room ->
                soundEngine.playSuccess()
                openRoom(room.id)
                onDone()
            }.onFailure { err ->
                emitFeedback(err.localizedMessage ?: "تعذر إنشاء أو فتح مجموعة السكواد.")
                onDone()
            }
        }
    }

    fun joinPublicRoom(room: ConnectRoom) {
        viewModelScope.launch {
            _busy.value = true
            socialRepo.joinPublicRoom(currentUserId, room, _myProfile.value)
                .onSuccess {
                    soundEngine.playSuccess()
                    openRoom(room.id)
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر الانضمام للغرفة.") }
            _busy.value = false
        }
    }

    fun addFriendToGroup(room: ConnectRoom, friend: ConnectFriend) {
        viewModelScope.launch {
            socialRepo.addFriendToGroup(currentUserId, room, friend)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitFeedback("تمت إضافة ${friend.displayName} للمجموعة.")
                    viewModelScope.launch {
                        AdiOneSignalManager.sendDirectPush(
                            recipientUids = listOf(friend.friendUid),
                            roomId = room.id,
                            type = "GROUP_ADD",
                            title = "تمت إضافتك لمجموعة جديدة",
                            body = room.title.ifBlank { "مجموعة ADI CONNECT" }
                        )
                    }
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إضافة الصديق.") }
        }
    }

    fun updateGroupPhoto(room: ConnectRoom, photoUrl: String) {
        viewModelScope.launch {
            socialRepo.updateGroupPhoto(currentUserId, room, photoUrl)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitFeedback("تم تحديث صورة المجموعة.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تحديث الصورة.") }
        }
    }

    private fun notifyRoomRecipientsViaOneSignal(room: ConnectRoom, preview: String) {
        val stateRoom = (roomsState.value as? UiState.Success)?.data?.firstOrNull { it.id == room.id }
        val resolvedMembers = room.memberUids
            .ifEmpty { stateRoom?.memberUids.orEmpty() }
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
        val recipients = if (resolvedMembers.isNotEmpty()) {
            resolvedMembers
        } else if (room.id.contains("__")) {
            room.id.split("__")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != currentUserId }
                .distinct()
        } else {
            emptyList()
        }
        if (recipients.isEmpty()) {
            if (!room.isSelfChat(currentUserId)) {
                Log.w(TAG, "Skipping OneSignal push: no recipients resolved for room=${room.id}")
            }
            return
        }
        val isGroup = ConnectRoomType.fromRaw(room.roomType) != ConnectRoomType.DIRECT
        val senderName = _myProfile.value.displayName.ifBlank { defaultDisplayName }.ifBlank { "مستخدم ADI" }
        val title = if (isGroup && room.title.isNotBlank()) room.title else senderName
        val body = if (isGroup) "$senderName: $preview" else preview
        AdiOneSignalManager.enqueueMessagePush(
            recipientUids = recipients,
            roomId = room.id,
            title = title,
            body = body
        )
    }

    fun sendMessage(
        room: ConnectRoom,
        text: String,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        soundEngine.playTap()
        updateTyping(room, false)
        viewModelScope.launch {
            connectRepo.sendMessage(
                userId = currentUserId,
                room = room,
                myProfile = _myProfile.value,
                text = clean,
                messageType = ConnectMessageType.TEXT,
                replyTo = replyTo
            )
                .onSuccess {
                    notifyRoomRecipientsViaOneSignal(room, clean.take(160))
                    onSent()
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إرسال الرسالة.") }
        }
    }

    fun sendSticker(
        room: ConnectRoom,
        sticker: ConnectSticker,
        replyTo: ConnectMessage? = null
    ) {
        soundEngine.playTap()
        viewModelScope.launch {
            connectRepo.sendMessage(
                userId = currentUserId,
                room = room,
                myProfile = _myProfile.value,
                text = "${sticker.emoji} ${sticker.labelAr}",
                messageType = ConnectMessageType.STICKER,
                stickerId = sticker.id,
                replyTo = replyTo
            )
                .onSuccess {
                    notifyRoomRecipientsViaOneSignal(room, "${sticker.emoji} ملصق")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إرسال الملصق.") }
        }
    }

    fun sendVoiceClip(
        room: ConnectRoom,
        clip: RecordedVoiceClip,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            _failedMediaUpload.value = null
            _mediaUploadStatus.value = MediaUploadStatus("جاري رفع الرسالة الصوتية... 0%", 0.02f)
            val attemptId = connectRepo.newMessageId(room.id)
            try {
                val uploadResult = CloudinaryUploader.uploadFile(
                    file = clip.file,
                    fileName = "voice_${System.currentTimeMillis()}.m4a",
                    mimeType = "audio/mp4",
                    resourceType = CloudinaryResourceType.VIDEO,
                    folder = "adi_os_chat/${room.id}",
                    onProgress = { frac ->
                        val pct = (frac * 100f).toInt().coerceIn(0, 100)
                        _mediaUploadStatus.value = MediaUploadStatus(
                            label = "جاري رفع الرسالة الصوتية... $pct%",
                            progress = frac
                        )
                    }
                )
                uploadResult.onSuccess { uploaded ->
                    val dur = clip.durationSec.takeIf { it > 0 } ?: uploaded.durationSec.coerceAtLeast(1)
                    val pendingSave = PendingCloudMessage(
                        roomId = room.id,
                        messageType = ConnectMessageType.VOICE,
                        secureUrl = uploaded.secureUrl,
                        publicId = uploaded.publicId,
                        fileName = "voice.m4a",
                        mimeType = "audio/mp4",
                        sizeBytes = uploaded.bytes,
                        durationSec = dur,
                        replyTo = replyTo
                    )
                    _mediaUploadStatus.value = MediaUploadStatus("جاري حفظ الرسالة الصوتية... 98%", 0.98f)
                    connectRepo.sendCloudMediaMessage(
                        userId = currentUserId,
                        room = room,
                        myProfile = _myProfile.value,
                        messageType = ConnectMessageType.VOICE,
                        secureUrl = uploaded.secureUrl,
                        publicId = uploaded.publicId,
                        fileName = "voice.m4a",
                        mimeType = "audio/mp4",
                        sizeBytes = uploaded.bytes,
                        durationSec = dur,
                        replyTo = replyTo
                    ).onSuccess {
                        _failedMediaUpload.value = null
                        soundEngine.playSuccess()
                        runCatching { clip.file.delete() }
                        notifyRoomRecipientsViaOneSignal(room, "🎤 رسالة صوتية")
                        onSent()
                    }.onFailure { err ->
                        Log.w(TAG, "Voice metadata save failed", err)
                        val msg = "تم رفع الصوت، تعذر حفظ الرسالة — أعد المحاولة لإرسال الرابط فقط."
                        _failedMediaUpload.value = FailedMediaUpload(
                            id = attemptId,
                            roomId = room.id,
                            uri = null,
                            kind = FailedMediaKind.VOICE,
                            replyTo = replyTo,
                            message = msg,
                            pendingSavedMedia = pendingSave
                        )
                        runCatching { clip.file.delete() }
                        onSent()
                        emitFeedback(msg)
                    }
                }.onFailure { error ->
                    val friendly = (error as? CloudinaryUploadException)?.userMessage
                        ?: "تعذر رفع الرسالة الصوتية — أعد المحاولة."
                    emitFeedback(friendly)
                }
            } finally {
                _mediaUploadStatus.value = null
                _busy.value = false
            }
        }
    }

    fun togglePlayVoiceMessage(roomId: String, msg: ConnectMessage) {
        val key = "msg_${msg.id}"
        val cached = java.io.File(appContext.cacheDir, "voice_cache/$key.m4a")
        if (cached.exists() && cached.length() > 100L) {
            voicePlayer.togglePlay(key, cached)
            return
        }
        viewModelScope.launch {
            if (msg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                ConnectVoiceRecorder.downloadVoiceUrlToCache(appContext, key, msg.mediaUrl)
                    .onSuccess { file -> voicePlayer.togglePlay(key, file) }
                    .onFailure { emitFeedback("تعذر تشغيل الرسالة الصوتية — أعد المحاولة.") }
            } else {
                connectRepo.fetchVoiceNoteBase64(roomId, msg.id)
                    .onSuccess { base64 ->
                        val file = ConnectVoiceRecorder.writeBase64ToCache(appContext, key, base64)
                        voicePlayer.togglePlay(key, file)
                    }
                    .onFailure {
                        emitFeedback("تعذر تحميل الرسالة الصوتية.")
                    }
            }
        }
    }

    fun sendImageMessage(
        room: ConnectRoom,
        uri: Uri,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        uploadUriToCloudinary(
            room = room,
            uri = uri,
            kind = FailedMediaKind.IMAGE,
            messageType = ConnectMessageType.IMAGE,
            resourceType = CloudinaryResourceType.IMAGE,
            preparingLabel = "جاري تجهيز الصورة...",
            uploadingLabel = "جاري رفع الصورة...",
            replyTo = replyTo,
            onSent = onSent
        )
    }

    fun sendImageAlbumMessage(
        room: ConnectRoom,
        uris: List<Uri>,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        val cleanUris = uris.distinct().take(10)
        if (cleanUris.isEmpty()) return
        if (cleanUris.size == 1) {
            sendImageMessage(room, cleanUris.first(), replyTo, onSent)
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _failedMediaUpload.value = null
            val total = cleanUris.size
            val uploadedUrls = mutableListOf<String>()
            var firstPublicId = ""
            var firstThumbDataUri = ""
            var firstMimeType = "image/jpeg"
            var totalBytes = 0L
            try {
                for ((idx, uri) in cleanUris.withIndex()) {
                    val number = idx + 1
                    _mediaUploadStatus.value = MediaUploadStatus(
                        label = "جاري تجهيز الصورة $number من $total...",
                        progress = (idx.toFloat() / total.toFloat()).coerceIn(0.02f, 0.94f)
                    )
                    val prepared = ConnectMediaHelper.prepareUriForCloudUpload(
                        context = appContext,
                        sourceUri = uri,
                        isImage = true,
                        isVideo = false
                    ).getOrElse { err ->
                        Log.w(TAG, "Album prepare failed for item $number/$total", err)
                        emitFeedback("تعذر قراءة الصورة رقم $number — تم إلغاء إرسال الألبوم.")
                        return@launch
                    }
                    try {
                        val preCheck = CloudinaryUploader.inspectBeforeUpload(
                            file = prepared.file,
                            mimeType = prepared.mimeType,
                            isImage = true,
                            isVideo = false
                        )
                        if (!preCheck.ok) {
                            emitFeedback(preCheck.errorMessage ?: "تعذر فحص الصورة رقم $number.")
                            return@launch
                        }
                        val upload = CloudinaryUploader.uploadFile(
                            file = prepared.file,
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            resourceType = CloudinaryResourceType.IMAGE,
                            folder = "adi_os_chat/${room.id}",
                            onProgress = { frac ->
                                val overall = ((idx + frac) / total.toFloat()).coerceIn(0f, 0.95f)
                                val pct = (overall * 100f).toInt().coerceIn(0, 99)
                                _mediaUploadStatus.value = MediaUploadStatus(
                                    label = "جاري رفع الصورة $number من $total... $pct%",
                                    progress = overall
                                )
                            }
                        ).getOrElse { err ->
                            val msg = (err as? CloudinaryUploadException)?.userMessage
                                ?: "تعذر رفع الصورة رقم $number — أعد المحاولة."
                            emitFeedback(msg)
                            return@launch
                        }
                        uploadedUrls.add(upload.secureUrl)
                        if (idx == 0) {
                            firstPublicId = upload.publicId
                            firstThumbDataUri = prepared.thumbDataUri
                            firstMimeType = prepared.mimeType
                        }
                        totalBytes += if (upload.bytes > 0L) upload.bytes else prepared.sizeBytes
                    } finally {
                        runCatching { prepared.file.delete() }
                    }
                }

                if (uploadedUrls.isEmpty()) return@launch

                _mediaUploadStatus.value = MediaUploadStatus("جاري حفظ الألبوم... 98%", 0.98f)
                val albumLabel = when {
                    uploadedUrls.size == 2 -> "صورتان"
                    uploadedUrls.size in 3..10 -> "${uploadedUrls.size} صور"
                    else -> "${uploadedUrls.size} صورة"
                }
                connectRepo.sendCloudMediaMessage(
                    userId = currentUserId,
                    room = room,
                    myProfile = _myProfile.value,
                    messageType = ConnectMessageType.IMAGE,
                    secureUrl = uploadedUrls.first(),
                    publicId = firstPublicId,
                    fileName = albumLabel,
                    mimeType = firstMimeType,
                    sizeBytes = totalBytes,
                    thumbDataUri = firstThumbDataUri,
                    durationSec = 0,
                    replyTo = replyTo,
                    mediaUrls = uploadedUrls
                ).onSuccess {
                    _mediaUploadStatus.value = MediaUploadStatus("تم الإرسال 100%", 1f)
                    soundEngine.playSuccess()
                    notifyRoomRecipientsViaOneSignal(room, "📷 $albumLabel")
                    onSent()
                }.onFailure { err ->
                    Log.w(TAG, "Album metadata save failed", err)
                    emitFeedback("تم رفع الصور، تعذر حفظ الرسالة — أعد المحاولة.")
                }
            } finally {
                _mediaUploadStatus.value = null
                _busy.value = false
            }
        }
    }

    fun sendVideoMessage(
        room: ConnectRoom,
        uri: Uri,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        uploadUriToCloudinary(
            room = room,
            uri = uri,
            kind = FailedMediaKind.VIDEO,
            messageType = ConnectMessageType.VIDEO,
            resourceType = CloudinaryResourceType.VIDEO,
            preparingLabel = "جاري تجهيز الفيديو...",
            uploadingLabel = "جاري رفع الفيديو...",
            replyTo = replyTo,
            onSent = onSent
        )
    }

    fun sendFileMessage(
        room: ConnectRoom,
        uri: Uri,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        uploadUriToCloudinary(
            room = room,
            uri = uri,
            kind = FailedMediaKind.FILE,
            messageType = ConnectMessageType.FILE,
            resourceType = CloudinaryResourceType.RAW,
            preparingLabel = "جاري تجهيز الملف...",
            uploadingLabel = "جاري رفع الملف...",
            replyTo = replyTo,
            onSent = onSent
        )
    }

    private fun uploadUriToCloudinary(
        room: ConnectRoom,
        uri: Uri,
        kind: FailedMediaKind,
        messageType: ConnectMessageType,
        resourceType: CloudinaryResourceType,
        preparingLabel: String,
        uploadingLabel: String,
        replyTo: ConnectMessage?,
        onSent: () -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            _failedMediaUpload.value = null
            _mediaUploadStatus.value = MediaUploadStatus(preparingLabel, 0.02f)
            val attemptId = connectRepo.newMessageId(room.id)
            try {
                val prepareResult = ConnectMediaHelper.prepareUriForCloudUpload(
                    context = appContext,
                    sourceUri = uri,
                    isImage = kind == FailedMediaKind.IMAGE,
                    isVideo = kind == FailedMediaKind.VIDEO
                )
                prepareResult.onSuccess { prepared ->
                    try {
                        val preCheck = CloudinaryUploader.inspectBeforeUpload(
                            file = prepared.file,
                            mimeType = prepared.mimeType,
                            isImage = kind == FailedMediaKind.IMAGE,
                            isVideo = kind == FailedMediaKind.VIDEO
                        )
                        if (!preCheck.ok) {
                            val errMsg = preCheck.errorMessage ?: "تعذر فحص الملف المختار."
                            _failedMediaUpload.value = FailedMediaUpload(attemptId, room.id, uri, kind, replyTo, errMsg)
                            emitFeedback(errMsg)
                            return@onSuccess
                        }
                        preCheck.warningMessage?.let { emitFeedback(it) }

                        val sizeLabel = preCheck.approxSizeLabel
                        val prefix = if (sizeLabel.isNotBlank()) "$uploadingLabel ($sizeLabel)" else uploadingLabel
                        _mediaUploadStatus.value = MediaUploadStatus("$prefix 0%", 0.04f)

                        val uploadResult = CloudinaryUploader.uploadFile(
                            file = prepared.file,
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            resourceType = resourceType,
                            folder = "adi_os_chat/${room.id}",
                            onProgress = { frac ->
                                val pct = (frac * 100f).toInt().coerceIn(0, 100)
                                _mediaUploadStatus.value = MediaUploadStatus(
                                    label = "$prefix $pct%",
                                    progress = frac
                                )
                            }
                        )
                        uploadResult.onSuccess { uploaded ->
                            val resolvedDur = if (prepared.durationSec > 0) prepared.durationSec else uploaded.durationSec
                            val resolvedBytes = if (uploaded.bytes > 0L) uploaded.bytes else prepared.sizeBytes
                            val pendingSave = PendingCloudMessage(
                                roomId = room.id,
                                messageType = messageType,
                                secureUrl = uploaded.secureUrl,
                                publicId = uploaded.publicId,
                                fileName = prepared.fileName,
                                mimeType = prepared.mimeType,
                                sizeBytes = resolvedBytes,
                                thumbDataUri = prepared.thumbDataUri,
                                durationSec = resolvedDur,
                                replyTo = replyTo
                            )
                            _mediaUploadStatus.value = MediaUploadStatus("جاري حفظ الرسالة... 98%", 0.98f)
                            connectRepo.sendCloudMediaMessage(
                                userId = currentUserId,
                                room = room,
                                myProfile = _myProfile.value,
                                messageType = messageType,
                                secureUrl = uploaded.secureUrl,
                                publicId = uploaded.publicId,
                                fileName = prepared.fileName,
                                mimeType = prepared.mimeType,
                                sizeBytes = resolvedBytes,
                                thumbDataUri = prepared.thumbDataUri,
                                durationSec = resolvedDur,
                                replyTo = replyTo
                            ).onSuccess {
                                _mediaUploadStatus.value = MediaUploadStatus("تم الإرسال 100%", 1f)
                                _failedMediaUpload.value = null
                                soundEngine.playSuccess()
                                val preview = when (messageType) {
                                    ConnectMessageType.IMAGE -> "📷 صورة"
                                    ConnectMessageType.VIDEO -> "🎥 فيديو"
                                    else -> "📎 ${prepared.fileName}"
                                }
                                notifyRoomRecipientsViaOneSignal(room, preview)
                                onSent()
                            }.onFailure { err ->
                                Log.w(TAG, "Cloud media metadata save failed ($kind)", err)
                                val msg = "تم رفع الملف بنجاح، تعذر حفظ الرسالة — أعد المحاولة لإرسال الرابط فقط."
                                _failedMediaUpload.value = FailedMediaUpload(
                                    id = attemptId,
                                    roomId = room.id,
                                    uri = uri,
                                    kind = kind,
                                    replyTo = replyTo,
                                    message = msg,
                                    pendingSavedMedia = pendingSave
                                )
                                emitFeedback(msg)
                            }
                        }.onFailure { err ->
                            val msg = (err as? CloudinaryUploadException)?.userMessage
                                ?: "تعذر رفع المرفق — أعد المحاولة."
                            _failedMediaUpload.value = FailedMediaUpload(attemptId, room.id, uri, kind, replyTo, msg)
                            emitFeedback(msg)
                        }
                    } finally {
                        runCatching { prepared.file.delete() }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Prepare media for Cloudinary failed ($kind)", err)
                    val msg = when (kind) {
                        FailedMediaKind.IMAGE -> "تعذر قراءة الصورة المختارة — أعد المحاولة."
                        FailedMediaKind.VIDEO -> "تعذر قراءة الفيديو المختار — أعد المحاولة."
                        FailedMediaKind.FILE -> "تعذر قراءة الملف المختار — أعد المحاولة."
                        FailedMediaKind.VOICE -> "تعذر قراءة الرسالة الصوتية — أعد المحاولة."
                    }
                    _failedMediaUpload.value = FailedMediaUpload(attemptId, room.id, uri, kind, replyTo, msg)
                    emitFeedback(msg)
                }
            } finally {
                _mediaUploadStatus.value = null
                _busy.value = false
            }
        }
    }

    fun sendDirectLinkCard(
        room: ConnectRoom,
        fileName: String,
        downloadUrl: String,
        sizeBytes: Long,
        mimeType: String,
        isVideo: Boolean,
        thumbDataUri: String = "",
        durationSec: Int = 0,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        val cleanUrl = downloadUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            emitFeedback("أدخل رابط تحميل آمن يبدأ بـ https://")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            connectRepo.sendDirectLinkCardMessage(
                userId = currentUserId,
                room = room,
                myProfile = _myProfile.value,
                messageType = if (isVideo) ConnectMessageType.VIDEO else ConnectMessageType.FILE,
                fileName = fileName,
                downloadUrl = cleanUrl,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                thumbDataUri = thumbDataUri,
                durationSec = durationSec,
                replyTo = replyTo
            ).onSuccess {
                _largeMediaPrompt.value = null
                soundEngine.playSuccess()
                val preview = if (isVideo) "🎥 $fileName" else "📎 $fileName"
                notifyRoomRecipientsViaOneSignal(room, preview)
                onSent()
            }.onFailure { err ->
                Log.w(TAG, "Direct link card send failed", err)
                emitFeedback("تعذر إرسال بطاقة الرابط — أعد المحاولة.")
            }
            _busy.value = false
        }
    }

    fun loadMediaFile(
        roomId: String,
        msg: ConnectMessage,
        onReady: (java.io.File) -> Unit
    ) {
        val type = ConnectMessageType.fromRaw(msg.messageType)
        val isVideo = type == ConnectMessageType.VIDEO
        val hintName = if (type == ConnectMessageType.FILE) msg.text else ""
        val cached = ConnectMediaHelper.getCachedMediaFile(appContext, msg.id, isVideo, msg.mediaMimeType, hintName)
        if (cached.exists() && cached.length() > 0L) {
            onReady(cached)
            return
        }
        viewModelScope.launch {
            connectRepo.fetchMediaNote(roomId, msg.id)
                .onSuccess { (mime, b64) ->
                    runCatching {
                        ConnectMediaHelper.writeBase64ToMediaCache(appContext, msg.id, mime, b64, hintName)
                    }.onSuccess(onReady)
                        .onFailure { emitFeedback("تعذر حفظ الملف للعرض.") }
                }
                .onFailure {
                    emitFeedback("تعذر تحميل المرفق — أعد المحاولة.")
                }
        }
    }

    fun editMessage(roomId: String, messageId: String, newText: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            connectRepo.editMessage(currentUserId, roomId, messageId, newText)
                .onSuccess {
                    emitFeedback("تم تعديل الرسالة.")
                    onDone()
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تعديل الرسالة.") }
        }
    }

    fun pinMessage(room: ConnectRoom, msg: ConnectMessage) {
        viewModelScope.launch {
            connectRepo.pinMessage(
                userId = currentUserId,
                room = room,
                messageId = msg.id,
                messageText = msg.text,
                senderName = msg.senderName,
                pinnedByName = _myProfile.value.displayName
            )
                .onSuccess { emitFeedback("تم تثبيت الرسالة للجميع.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تثبيت الرسالة.") }
        }
    }

    fun unpinMessage(room: ConnectRoom, messageId: String? = null) {
        viewModelScope.launch {
            connectRepo.unpinMessage(currentUserId, room, messageId)
                .onSuccess { emitFeedback("تم إلغاء تثبيت الرسالة.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إلغاء التثبيت.") }
        }
    }

    fun toggleReaction(roomId: String, message: ConnectMessage, emoji: String) {
        soundEngine.playTap()
        viewModelScope.launch {
            connectRepo.toggleReaction(currentUserId, roomId, message, emoji)
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تحديث التفاعل.") }
        }
    }

    fun deleteMessageForMe(roomId: String, messageId: String) {
        viewModelScope.launch {
            connectRepo.deleteMessageForMe(currentUserId, roomId, messageId)
                .onSuccess { emitFeedback("تم حذف الرسالة لديك فقط.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر حذف الرسالة.") }
        }
    }

    fun deleteMessageForEveryone(roomId: String, messageId: String) {
        viewModelScope.launch {
            connectRepo.deleteMessageForEveryone(currentUserId, roomId, messageId)
                .onSuccess { emitFeedback("تم حذف الرسالة لدى الجميع.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "لا يمكنك حذف هذه الرسالة لدى الجميع.") }
        }
    }

    fun deleteMessage(roomId: String, messageId: String) {
        deleteMessageForEveryone(roomId, messageId)
    }

    fun deleteMultipleMessagesForMe(roomId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            messageIds.distinct().forEach { id ->
                connectRepo.deleteMessageForMe(currentUserId, roomId, id).onSuccess { count++ }
            }
            if (count > 0) emitFeedback("تم حذف $count رسالة لديك.")
        }
    }

    fun deleteMultipleMessagesForEveryone(roomId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            messageIds.distinct().forEach { id ->
                connectRepo.deleteMessageForEveryone(currentUserId, roomId, id).onSuccess { count++ }
            }
            if (count > 0) emitFeedback("تم حذف $count رسالة لدى الجميع.")
        }
    }

    fun forwardMessages(
        messages: List<ConnectMessage>,
        targetRooms: List<ConnectRoom>,
        includeSavedMessages: Boolean,
        onDone: () -> Unit = {}
    ) {
        if (messages.isEmpty() || (targetRooms.isEmpty() && !includeSavedMessages)) return
        viewModelScope.launch {
            _busy.value = true
            val finalRooms = targetRooms.toMutableList()
            if (includeSavedMessages) {
                connectRepo.openOrCreateSavedMessagesRoom(currentUserId, _myProfile.value)
                    .onSuccess { saved ->
                        if (finalRooms.none { it.id == saved.id }) {
                            finalRooms.add(0, saved)
                        }
                    }
                    .onFailure {
                        emitFeedback(it.localizedMessage ?: "تعذر الوصول إلى ملاحظاتي.")
                    }
            }
            var successCount = 0
            finalRooms.forEach { target ->
                messages.forEach { msg ->
                    connectRepo.forwardMessage(
                        userId = currentUserId,
                        myProfile = _myProfile.value,
                        sourceMsg = msg,
                        targetRoom = target
                    ).onSuccess {
                        successCount++
                        if (!target.isSelfChat(currentUserId)) {
                            val fallbackPreview = when (ConnectMessageType.fromRaw(msg.messageType)) {
                                ConnectMessageType.VOICE -> "🎤 رسالة صوتية"
                                ConnectMessageType.IMAGE -> "📷 صورة"
                                ConnectMessageType.VIDEO -> "🎥 فيديو"
                                ConnectMessageType.STICKER -> "ملصق"
                                ConnectMessageType.FILE -> "📎 ملف"
                                else -> "رسالة معاد توجيهها"
                            }
                            notifyRoomRecipientsViaOneSignal(
                                target,
                                msg.text.ifBlank { fallbackPreview }.take(160)
                            )
                        }
                    }
                }
            }
            _busy.value = false
            if (successCount > 0) {
                soundEngine.playSuccess()
                val destLabel = if (finalRooms.size == 1 && finalRooms.first().isSelfChat(currentUserId)) {
                    "إلى ملاحظاتي"
                } else {
                    "إلى ${finalRooms.size} محادثة"
                }
                emitFeedback("تمت إعادة التوجيه $destLabel.")
                onDone()
            } else {
                emitFeedback("تعذر إعادة توجيه الرسالة — حاول مجدداً.")
            }
        }
    }

    fun cycleVoiceSpeed(): Float = voicePlayer.cycleSpeed()

    fun getVideoPositionMs(messageId: String): Int = localStore.getVideoPositionMs(messageId)

    fun setVideoPositionMs(messageId: String, positionMs: Int) {
        localStore.setVideoPositionMs(messageId, positionMs)
    }

    // --- 24h Statuses / Stories (Text / Image / Short Video via Cloudinary) ---
    fun createStatus(
        text: String,
        imageBase64: String,
        bgColorHex: String,
        visibility: String,
        onDone: () -> Unit = {}
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val friendUids = (friendsState.value as? UiState.Success)?.data?.map { it.friendUid }.orEmpty()
            val result = socialRepo.createStatus(
                userId = currentUserId,
                profile = _myProfile.value,
                text = text,
                imageBase64 = imageBase64,
                bgColorHex = bgColorHex,
                visibility = visibility,
                friendUids = friendUids,
                mediaType = if (imageBase64.length >= 20) "IMAGE" else "TEXT"
            )
            _busy.value = false
            result.onSuccess {
                soundEngine.playSuccess()
                emitFeedback("تم نشر حالتك (تختفي تلقائياً بعد 24 ساعة).")
                onDone()
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر نشر الحالة.")
            }
        }
    }

    fun createMediaStatus(
        text: String,
        mediaUri: Uri,
        isVideo: Boolean,
        bgColorHex: String,
        visibility: String,
        onProgress: (Float) -> Unit = {},
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val prep = ConnectMediaHelper.prepareUriForCloudUpload(
                    context = appContext,
                    sourceUri = mediaUri,
                    isImage = !isVideo,
                    isVideo = isVideo
                )
                val prepared = prep.getOrElse {
                    val msg = it.localizedMessage ?: "تعذر قراءة وسائط الحالة."
                    emitFeedback(msg)
                    onError(msg)
                    return@launch
                }
                try {
                    val preCheck = CloudinaryUploader.inspectBeforeUpload(
                        file = prepared.file,
                        mimeType = prepared.mimeType,
                        isImage = !isVideo,
                        isVideo = isVideo
                    )
                    if (!preCheck.ok) {
                        val msg = preCheck.errorMessage ?: "الملف المختار غير صالح."
                        emitFeedback(msg)
                        onError(msg)
                        return@launch
                    }
                    preCheck.warningMessage?.let { emitFeedback(it) }

                    val uploaded = CloudinaryUploader.uploadFile(
                        file = prepared.file,
                        fileName = prepared.fileName,
                        mimeType = prepared.mimeType,
                        resourceType = if (isVideo) CloudinaryResourceType.VIDEO else CloudinaryResourceType.IMAGE,
                        folder = "adi_os_status/$currentUserId",
                        onProgress = onProgress
                    ).getOrElse { err ->
                        val msg = (err as? CloudinaryUploadException)?.userMessage
                            ?: "تعذر رفع وسائط الحالة — أعد المحاولة."
                        emitFeedback(msg)
                        onError(msg)
                        return@launch
                    }

                    val friendUids = (friendsState.value as? UiState.Success)?.data?.map { it.friendUid }.orEmpty()
                    val resolvedDur = if (prepared.durationSec > 0) prepared.durationSec else uploaded.durationSec
                    socialRepo.createStatus(
                        userId = currentUserId,
                        profile = _myProfile.value,
                        text = text,
                        imageBase64 = "",
                        bgColorHex = bgColorHex,
                        visibility = visibility,
                        friendUids = friendUids,
                        mediaUrl = uploaded.secureUrl,
                        mediaType = if (isVideo) "VIDEO" else "IMAGE",
                        durationSec = resolvedDur
                    ).onSuccess {
                        soundEngine.playSuccess()
                        emitFeedback("تم نشر حالتك (تختفي تلقائياً بعد 24 ساعة).")
                        onDone()
                    }.onFailure { err ->
                        val msg = err.localizedMessage ?: "تعذر حفظ الحالة على السحابة."
                        emitFeedback(msg)
                        onError(msg)
                    }
                } finally {
                    runCatching { prepared.file.delete() }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun replyToStatus(status: ConnectStatus, replyText: String) {
        val clean = replyText.trim()
        if (clean.isEmpty() || status.userId == currentUserId) return
        viewModelScope.launch {
            _busy.value = true
            val result = socialRepo.openOrCreateDirectChatWithFriend(
                userId = currentUserId,
                myProfile = _myProfile.value,
                peerUid = status.userId,
                peerName = status.displayName,
                peerPhotoUrl = status.photoUrl,
                peerCodename = ConnectQrHelper.formatUsername(status.username).ifBlank { "ADI" }
            )
            result.onSuccess { roomId ->
                val targetRoom = (roomsState.value as? UiState.Success)?.data?.firstOrNull { it.id == roomId }
                    ?: ConnectRoom(
                        id = roomId,
                        roomType = ConnectRoomType.DIRECT.name,
                        title = status.displayName,
                        ownerId = currentUserId,
                        memberUids = listOf(currentUserId, status.userId).sorted(),
                        adminUids = listOf(currentUserId, status.userId).sorted(),
                        directKey = roomId
                    )
                val statusPreview = status.text.ifBlank { if (status.mediaType == "VIDEO") "حالة فيديو" else "حالة صورة" }.take(60)
                val messageBody = "رد على حالتك ($statusPreview): $clean"
                connectRepo.sendMessage(
                    userId = currentUserId,
                    room = targetRoom,
                    myProfile = _myProfile.value,
                    text = messageBody
                ).onSuccess {
                    notifyRoomRecipientsViaOneSignal(targetRoom, messageBody.take(160))
                    soundEngine.playSuccess()
                    emitFeedback("تم إرسال ردك على حالة ${status.displayName}.")
                }.onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر إرسال الرد.")
                }
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر فتح المحادثة للرد على الحالة.")
            }
            _busy.value = false
        }
    }

    fun markStatusViewed(status: ConnectStatus) {
        if (status.userId == currentUserId || currentUserId in status.viewerUids) return
        viewModelScope.launch {
            socialRepo.markStatusViewed(
                userId = currentUserId,
                status = status,
                viewerName = _myProfile.value.displayName,
                viewerPhotoUrl = _myProfile.value.photoUrl
            )
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            socialRepo.deleteStatus(currentUserId, statusId)
                .onSuccess { emitFeedback("تم حذف الحالة.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر حذف الحالة.") }
        }
    }

    // --- Real WebRTC Voice & Video Calls ---
    fun startCall(room: ConnectRoom, isVideo: Boolean = false) {
        if (activeCallState.value != null) {
            emitFeedback("لديك مكالمة نشطة بالفعل.")
            return
        }
        val stateRoom = (roomsState.value as? UiState.Success)?.data?.firstOrNull { it.id == room.id }
        val resolvedMembers = room.memberUids
            .ifEmpty { stateRoom?.memberUids.orEmpty() }
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
        val recipients = if (resolvedMembers.isNotEmpty()) {
            resolvedMembers
        } else if (room.id.contains("__")) {
            room.id.split("__")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != currentUserId }
                .distinct()
        } else {
            emptyList()
        }
        viewModelScope.launch {
            soundEngine.playPulse()
            callRepo.createCall(currentUserId, room, _myProfile.value, isVideo = isVideo)
                .onSuccess { call ->
                    lastOutgoingRoom = room
                    lastOutgoingCallId = call.id
                    callManager.attachToCall(call, enableCamera = isVideo) {
                        outgoingRingTimeoutJob?.cancel()
                        outgoingRingTimeoutJob = null
                    }

                    // Wake callee devices via OneSignal push on channel "calls" (app-level scope so navigation never cancels)
                    if (recipients.isNotEmpty()) {
                        AdiOneSignalManager.enqueueCallPush(
                            recipientUids = recipients,
                            callId = call.id,
                            roomId = room.id,
                            callerUid = currentUserId,
                            callerName = _myProfile.value.displayName.ifBlank { "مستخدم ADI" },
                            roomTitle = call.roomTitle,
                            isVideo = isVideo,
                            isGroup = call.isGroupCall,
                            onResult = { ok ->
                                if (!ok) {
                                    Log.e(TAG, "Failed to deliver call push for callId=${call.id}, targets=$recipients")
                                    emitFeedback("تعذر إرسال إشعار المكالمة للطرف الآخر — تحقق من اتصاله.")
                                }
                            }
                        )
                    } else {
                        Log.w(TAG, "Skipping call push: no recipients resolved for room=${room.id}")
                    }

                    // Auto-timeout after 35s if nobody answers -> missed call notification + chat log
                    outgoingRingTimeoutJob?.cancel()
                    outgoingRingTimeoutJob = launch {
                        delay(35_000L)
                        val liveCall = callRepo.fetchCall(currentUserId, call.id) ?: call
                        val stillUnanswered = CallStatus.fromRaw(liveCall.status) == CallStatus.RINGING &&
                            liveCall.participantUids.size <= 1
                        if (stillUnanswered) {
                            callManager.detach()
                            callRepo.leaveOrEndCall(currentUserId, liveCall)
                            recordMissedCall(room, liveCall, recipients)
                            emitFeedback("لم يتم الرد على المكالمة.")
                        }
                        lastOutgoingCallId = null
                        lastOutgoingRoom = null
                    }
                }
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر بدء المكالمة.")
                }
        }
    }

    private suspend fun recordMissedCall(
        room: ConnectRoom,
        call: ConnectCall,
        recipients: List<String>
    ) {
        val text = if (call.isVideoCall) "📹 مكالمة فيديو فائتة" else "📞 مكالمة صوتية فائتة"
        runCatching {
            connectRepo.sendMessage(
                userId = currentUserId,
                room = room,
                myProfile = _myProfile.value,
                text = text,
                messageType = ConnectMessageType.SYSTEM
            )
        }
        if (recipients.isNotEmpty()) {
            AdiOneSignalManager.sendCallCancelPush(
                recipientUids = recipients,
                callId = call.id,
                roomId = room.id,
                callerName = _myProfile.value.displayName.ifBlank { call.callerName },
                isVideo = call.isVideoCall,
                missed = true
            )
        }
    }

    fun answerCallById(callId: String) {
        if (callId.isBlank()) return
        AdiCallRingtoneManager.stop(callId)
        ConnectNotificationHelper.cancelCallNotification(appContext, callId)
        viewModelScope.launch {
            val fromState = (activeCallsState.value as? UiState.Success)?.data?.firstOrNull { it.id == callId }
            val call = fromState ?: callRepo.fetchCall(currentUserId, callId)
            if (call == null) {
                emitFeedback("انتهت المكالمة قبل الرد.")
                return@launch
            }
            val status = CallStatus.fromRaw(call.status)
            if (status != CallStatus.RINGING && status != CallStatus.ACTIVE) {
                emitFeedback("انتهت المكالمة بالفعل.")
                return@launch
            }
            answerCall(call)
        }
    }

    fun answerCall(call: ConnectCall) {
        answeredCallIds.add(call.id)
        AdiCallRingtoneManager.stop(call.id)
        ConnectNotificationHelper.cancelCallNotification(appContext, call.id)
        _incomingCall.value = null
        viewModelScope.launch {
            callRepo.joinOrAnswerCall(currentUserId, call)
                .onSuccess {
                    soundEngine.playSuccess()
                    callManager.attachToCall(
                        call.copy(status = CallStatus.ACTIVE.name),
                        enableCamera = call.isVideoCall
                    ) {
                        emitFeedback("انتهت المكالمة.")
                    }
                }
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر الرد على المكالمة.")
                }
        }
    }

    fun declineCall(call: ConnectCall) {
        dismissedCallIds.add(call.id)
        AdiCallRingtoneManager.stop(call.id)
        ConnectNotificationHelper.cancelCallNotification(appContext, call.id)
        _incomingCall.value = null
        viewModelScope.launch {
            callRepo.declineCall(currentUserId, call)
        }
    }

    fun joinGroupCall(call: ConnectCall) {
        if (activeCallState.value != null) {
            emitFeedback("أنهِ المكالمة الحالية أولاً.")
            return
        }
        answerCall(call)
    }

    fun leaveOrEndCall() {
        val current = activeCallState.value?.call ?: return
        val wasOutgoingUnanswered = current.callerUid == currentUserId &&
            CallStatus.fromRaw(current.status) == CallStatus.RINGING &&
            current.participantUids.size <= 1
        val cachedRoom = lastOutgoingRoom?.takeIf { it.id == current.roomId }
            ?: (roomsState.value as? UiState.Success)?.data?.firstOrNull { it.id == current.roomId }
        val recipients = current.memberUids.filter { it != currentUserId }

        outgoingRingTimeoutJob?.cancel()
        outgoingRingTimeoutJob = null
        lastOutgoingCallId = null
        lastOutgoingRoom = null
        callManager.detach()
        AdiCallRingtoneManager.stop(current.id)
        ConnectNotificationHelper.cancelCallNotification(appContext, current.id)

        viewModelScope.launch {
            val latest = if (wasOutgoingUnanswered) {
                callRepo.fetchCall(currentUserId, current.id) ?: current
            } else current
            callRepo.leaveOrEndCall(currentUserId, latest)
            if (wasOutgoingUnanswered &&
                CallStatus.fromRaw(latest.status) == CallStatus.RINGING &&
                latest.participantUids.size <= 1 &&
                cachedRoom != null
            ) {
                recordMissedCall(cachedRoom, latest, recipients)
            } else if (wasOutgoingUnanswered && recipients.isNotEmpty()) {
                AdiOneSignalManager.sendCallCancelPush(
                    recipientUids = recipients,
                    callId = latest.id,
                    roomId = latest.roomId,
                    callerName = _myProfile.value.displayName.ifBlank { latest.callerName },
                    isVideo = latest.isVideoCall,
                    missed = false
                )
            }
            emitFeedback("تم إنهاء المكالمة.")
        }
    }

    fun toggleCallMute() = callManager.toggleMute()
    fun toggleCallSpeaker() = callManager.toggleSpeaker()
    fun toggleCallVideo() = callManager.toggleVideo()
    fun switchCallCamera() = callManager.switchCamera()

    fun updateGroupTitle(room: ConnectRoom, newTitle: String) {
        viewModelScope.launch {
            connectRepo.updateGroupTitle(currentUserId, room, newTitle)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitFeedback("تم تحديث اسم المجموعة.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تعديل الاسم.") }
        }
    }

    fun regenerateGroupInvite(room: ConnectRoom) {
        viewModelScope.launch {
            connectRepo.regenerateGroupInvite(currentUserId, room)
                .onSuccess { code ->
                    soundEngine.playSuccess()
                    emitFeedback("تم إنشاء رمز دعوة جديد: $code")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تجديد رمز الدعوة.") }
        }
    }

    fun toggleAdmin(room: ConnectRoom, targetUid: String, makeAdmin: Boolean) {
        viewModelScope.launch {
            connectRepo.toggleMemberAdmin(currentUserId, room, targetUid, makeAdmin)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitFeedback(if (makeAdmin) "تمت ترقية العضو إلى مشرف." else "تمت إزالة صلاحية الإشراف.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تحديث الصلاحية.") }
        }
    }

    fun removeMember(room: ConnectRoom, targetUid: String) {
        viewModelScope.launch {
            connectRepo.removeMember(currentUserId, room, targetUid)
                .onSuccess { emitFeedback("تمت إزالة العضو من المجموعة.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إزالة العضو.") }
        }
    }

    fun leaveGroup(room: ConnectRoom) {
        viewModelScope.launch {
            connectRepo.leaveGroup(currentUserId, room)
                .onSuccess {
                    closeRoom()
                    emitFeedback("غادرت المجموعة.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر مغادرة المجموعة.") }
        }
    }

    fun deleteRoom(room: ConnectRoom) {
        viewModelScope.launch {
            connectRepo.deleteRoom(currentUserId, room)
                .onSuccess {
                    closeRoom()
                    emitFeedback("تم حذف المحادثة بنجاح.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "ليست لديك صلاحية حذف هذه المحادثة.") }
        }
    }

    fun blockUser(targetUid: String, displayName: String, photoUrl: String, reason: String) {
        viewModelScope.launch {
            connectRepo.blockUser(currentUserId, targetUid, displayName, photoUrl, reason)
                .onSuccess {
                    soundEngine.playTap()
                    emitFeedback("تم حظر $displayName ومنع التواصل المباشر.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر حظر المستخدم.") }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            connectRepo.unblockUser(currentUserId, targetUid)
                .onSuccess { emitFeedback("تم إلغاء الحظر.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إلغاء الحظر.") }
        }
    }

    fun reportMessage(
        roomId: String,
        reportedUserId: String,
        messageId: String,
        messagePreview: String,
        reason: ReportReason,
        details: String
    ) {
        viewModelScope.launch {
            connectRepo.reportMessage(
                userId = currentUserId,
                roomId = roomId,
                reportedUserId = reportedUserId,
                messageId = messageId,
                messagePreview = messagePreview,
                reason = reason,
                details = details
            ).onSuccess {
                soundEngine.playSuccess()
                emitFeedback("تم إرسال البلاغ وحفظه للمراجعة.")
            }.onFailure { emitFeedback(it.localizedMessage ?: "تعذر إرسال البلاغ.") }
        }
    }

    private fun emitFeedback(text: String) {
        if (com.example.ui.components.AdiTopBanner.shouldDisplay(text)) {
            _feedback.tryEmit(text)
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { callManager.release() }
        runCatching { voicePlayer.stop() }
        runCatching { voiceRecorder.cancelRecording() }
        playbackProgressJob?.cancel()
        messageListenerJob?.cancel()
        typingListenerJob?.cancel()
        peerProfileListenerJob?.cancel()
        viewedProfileListenerJob?.cancel()
        viewedFriendsListenerJob?.cancel()
        onlineExpiryTickerJob?.cancel()
        typingResetJob?.cancel()
        verifiedPeerJobs.values.forEach { it.cancel() }
        verifiedPeerJobs.clear()
        peerProfileCache.clear()
    }
}
