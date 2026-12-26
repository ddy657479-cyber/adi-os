package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ActiveCallUiState
import com.example.core.AdiFirebaseProvider
import com.example.core.AdiSoundEngine
import com.example.core.AdiStoragePaths
import com.example.core.AdiStorageService
import com.example.core.ConnectCallManager
import com.example.core.ConnectLocalStore
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectNotificationHelper
import com.example.core.ConnectQrHelper
import com.example.core.ConnectSticker
import com.example.core.ConnectVoicePlayer
import com.example.core.ConnectVoiceRecorder
import com.example.core.MediaUploadException
import com.example.core.RecordedVoiceClip
import com.example.core.RoomThemeConfig
import com.example.core.StorageUploadDiagnostics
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
import com.example.data.ReportReason
import com.example.data.TypingStatus
import com.example.data.UiState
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MediaUploadStatus(
    val label: String,
    val progress: Float
)

data class FailedMediaUpload(
    val id: String,
    val roomId: String,
    val uri: Uri,
    val isVideo: Boolean,
    val replyTo: ConnectMessage?,
    val message: String = AdiStorageService.FRIENDLY_UPLOAD_ERROR,
    val diagnostics: StorageUploadDiagnostics? = null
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

    private val _roomThemeVersion = MutableStateFlow(0)
    val roomThemeVersion: StateFlow<Int> = _roomThemeVersion.asStateFlow()

    private val _searchResult = MutableStateFlow<ConnectProfile?>(null)
    val searchResult: StateFlow<ConnectProfile?> = _searchResult.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _viewedProfileState = MutableStateFlow<UiState<ConnectProfile>?>(null)
    val viewedProfileState: StateFlow<UiState<ConnectProfile>?> = _viewedProfileState.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _mediaUploadStatus = MutableStateFlow<MediaUploadStatus?>(null)
    val mediaUploadStatus: StateFlow<MediaUploadStatus?> = _mediaUploadStatus.asStateFlow()

    private val _failedMediaUpload = MutableStateFlow<FailedMediaUpload?>(null)
    val failedMediaUpload: StateFlow<FailedMediaUpload?> = _failedMediaUpload.asStateFlow()

    fun dismissFailedMediaUpload() {
        _failedMediaUpload.value = null
    }

    fun retryFailedMediaUpload(room: ConnectRoom) {
        val pending = _failedMediaUpload.value ?: return
        if (pending.roomId != room.id) return
        _failedMediaUpload.value = null
        if (pending.isVideo) {
            sendVideoMessage(room, pending.uri, pending.replyTo)
        } else {
            sendImageMessage(room, pending.uri, pending.replyTo)
        }
    }

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback: SharedFlow<String> = _feedback.asSharedFlow()

    val voicePlayer = ConnectVoicePlayer()
    val voiceRecorder = ConnectVoiceRecorder(appContext)
    val voicePlaybackState: StateFlow<VoicePlaybackState> = voicePlayer.state

    private var messageListenerJob: Job? = null
    private var typingListenerJob: Job? = null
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
            ).onSuccess { _myProfile.value = it }
                .onFailure { emitFeedback("تعذر تهيئة ملف الاتصال: ${it.localizedMessage ?: "خطأ"}") }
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
                    if (profile != null) _myProfile.value = profile
                }
        }

        // Watch incoming messages AND newly added groups
        viewModelScope.launch {
            roomsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val rooms = state.data
                if (!roomsBaselineLoaded) {
                    rooms.forEach { room ->
                        lastSeenRoomTimestamps[room.id] = room.lastMessageAt?.toDate()?.time ?: 0L
                        knownRoomIds.add(room.id)
                    }
                    roomsBaselineLoaded = true
                    return@collect
                }
                val prof = _myProfile.value
                rooms.forEach { room ->
                    val isNewRoom = room.id !in knownRoomIds
                    if (isNewRoom) {
                        knownRoomIds.add(room.id)
                        val rType = ConnectRoomType.fromRaw(room.roomType)
                        if ((rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC) &&
                            room.ownerId != currentUserId &&
                            prof.notifyGroups &&
                            localStore.getNotifyGroups() &&
                            !localStore.isRoomMuted(room.id)
                        ) {
                            val title = room.displayTitleFor(currentUserId)
                            ConnectNotificationHelper.showMessageNotification(
                                context = appContext,
                                roomId = room.id,
                                title = "تمت إضافتك لمجموعة جديدة",
                                body = title
                            )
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
                        if (fromOther && _selectedRoomId.value != room.id) {
                            _unreadRoomIds.value = _unreadRoomIds.value + room.id
                            if (prof.notifyMessages &&
                                localStore.getNotifyMessages() &&
                                !localStore.isRoomMuted(room.id)
                            ) {
                                soundEngine.playPulse()
                                val notifTitle = room.displayTitleFor(currentUserId)
                                val senderPrefix = if (ConnectRoomType.fromRaw(room.roomType) != ConnectRoomType.DIRECT &&
                                    room.lastMessageSenderName.isNotBlank()
                                ) {
                                    "${room.lastMessageSenderName}: "
                                } else ""
                                val body = "$senderPrefix${room.lastMessageText.ifBlank { "رسالة جديدة" }}"
                                ConnectNotificationHelper.showMessageNotification(
                                    context = appContext,
                                    roomId = room.id,
                                    title = notifTitle,
                                    body = body
                                )
                                adiRepo.addNotification(
                                    userId = currentUserId,
                                    title = "رسالة جديدة من $notifTitle",
                                    message = body.take(200),
                                    category = NotificationCategory.CONNECT
                                )
                            }
                        } else if (fromOther && _selectedRoomId.value == room.id) {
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
                reqs.forEach { req ->
                    if (req.id !in knownRequestIds) {
                        knownRequestIds.add(req.id)
                        if (req.toUid == currentUserId &&
                            FriendRequestStatus.fromRaw(req.status) == FriendRequestStatus.PENDING &&
                            prof.notifyFriendRequests &&
                            localStore.getNotifyFriendRequests()
                        ) {
                            soundEngine.playPulse()
                            ConnectNotificationHelper.showMessageNotification(
                                context = appContext,
                                roomId = "",
                                title = "طلب صداقة جديد",
                                body = "أرسل لك ${req.fromName} طلب صداقة داخل ADI CONNECT"
                            )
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

        // Watch incoming voice calls
        viewModelScope.launch {
            activeCallsState.collect { st ->
                if (st !is UiState.Success) return@collect
                val activeId = activeCallState.value?.call?.id
                val ringing = st.data.firstOrNull { call ->
                    CallStatus.fromRaw(call.status) == CallStatus.RINGING &&
                        call.callerUid != currentUserId &&
                        call.id != activeId &&
                        call.id !in dismissedCallIds
                }
                _incomingCall.value = ringing
                if (ringing != null) {
                    soundEngine.playPulse()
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
        val current = localStore.getRoomTheme(roomId)
        val localFile = current.wallpaperPath?.let { java.io.File(it) }
        if (localFile != null && localFile.exists()) return
        viewModelScope.launch {
            val backup = connectRepo.fetchRoomThemeRemote(currentUserId, roomId) ?: return@launch
            if (backup.wallpaperDataUri.isBlank()) return@launch
            val restoredPath = ConnectMediaHelper.restoreWallpaperFromDataUri(
                context = appContext,
                roomId = roomId,
                dataUri = backup.wallpaperDataUri
            ) ?: return@launch
            localStore.setRoomTheme(roomId, restoredPath, backup.dimAlpha.toFloat().coerceIn(0.15f, 0.85f))
            _roomThemeVersion.value++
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

    fun updateProfileDetails(
        displayName: String,
        rawUsername: String,
        bio: String,
        statusText: String,
        photoUrl: String,
        bannerUrl: String = _myProfile.value.bannerUrl,
        bannerOffsetY: Double = _myProfile.value.bannerOffsetY,
        bannerZoom: Double = _myProfile.value.bannerZoom,
        onDone: () -> Unit = {}
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = socialRepo.updateProfileDetails(
                userId = currentUserId,
                currentProfile = _myProfile.value,
                displayName = displayName,
                rawUsername = rawUsername,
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
                soundEngine.playSuccess()
                emitFeedback("تم حفظ الملف الشخصي بنجاح.")
                onDone()
            }.onFailure {
                emitFeedback(it.localizedMessage ?: "تعذر حفظ الملف الشخصي.")
            }
        }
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
        viewModelScope.launch {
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
        viewModelScope.launch {
            socialRepo.sendFriendRequest(currentUserId, _myProfile.value, target)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitFeedback("تم إرسال طلب الصداقة إلى ${target.displayName}.")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر إرسال طلب الصداقة.") }
        }
    }

    fun acceptFriendRequest(req: ConnectFriendRequest) {
        viewModelScope.launch {
            socialRepo.acceptFriendRequest(currentUserId, req, _myProfile.value)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitFeedback("أصبح ${req.fromName} ضمن أصدقائك!")
                }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر قبول الطلب.") }
        }
    }

    fun declineOrCancelFriendRequest(req: ConnectFriendRequest) {
        viewModelScope.launch {
            socialRepo.declineOrCancelFriendRequest(currentUserId, req)
                .onSuccess { emitFeedback("تم تحديث الطلب.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر تنفيذ العملية.") }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            socialRepo.removeFriend(currentUserId, friendUid)
                .onSuccess { emitFeedback("تمت إزالة الصديق من القائمة.") }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر الإزالة.") }
        }
    }

    fun openUserProfile(userId: String) {
        if (userId.isBlank()) return
        _viewedProfileState.value = UiState.Loading
        viewModelScope.launch {
            val loaded = socialRepo.fetchUserProfile(userId)
            if (loaded != null) {
                _viewedProfileState.value = UiState.Success(loaded)
            } else {
                _viewedProfileState.value = UiState.Error("تعذر تحميل الملف الشخصي لهذا المستخدم.")
            }
        }
    }

    fun closeUserProfile() {
        _viewedProfileState.value = null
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
                peerCodename = if (friend.username.isNotBlank()) "@${friend.username}" else "ADI"
            )
            _busy.value = false
            result.onSuccess { roomId -> openRoom(roomId) }
                .onFailure { emitFeedback(it.localizedMessage ?: "تعذر فتح المحادثة.") }
        }
    }

    fun openRoom(roomId: String) {
        if (_selectedRoomId.value == roomId) return
        _selectedRoomId.value = roomId
        _unreadRoomIds.value = _unreadRoomIds.value - roomId
        _messagesState.value = UiState.Loading
        _typingUsers.value = emptyList()
        markRoomRead(roomId)
        ensureRoomThemeLoaded(roomId)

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
    }

    fun closeRoom() {
        voicePlayer.stop()
        voiceRecorder.cancelRecording()
        messageListenerJob?.cancel()
        typingListenerJob?.cancel()
        typingResetJob?.cancel()
        messageListenerJob = null
        typingListenerJob = null
        _selectedRoomId.value = null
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
                .onSuccess { onSent() }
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
            ).onFailure { emitFeedback(it.localizedMessage ?: "تعذر إرسال الملصق.") }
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
            val canUseDirectBase64 = clip.sizeBytes <= ConnectVoiceRecorder.DIRECT_BASE64_MAX_BYTES
            if (canUseDirectBase64) {
                val encoded = voiceRecorder.encodeClipToBase64(clip.file)
                val base64 = encoded.getOrNull()
                if (base64 != null) {
                    connectRepo.sendVoiceMessage(
                        userId = currentUserId,
                        room = room,
                        myProfile = _myProfile.value,
                        audioBase64 = base64,
                        durationSec = clip.durationSec,
                        replyTo = replyTo
                    ).onSuccess {
                        soundEngine.playSuccess()
                        runCatching { clip.file.delete() }
                        onSent()
                        _busy.value = false
                        return@launch
                    }.onFailure {
                        Log.w(TAG, "Direct voice send failed, falling back to Storage", it)
                    }
                }
            }

            // Long or large voice notes (up to 10 min / 15 MB) upload reliably to Firebase Storage
            val messageId = connectRepo.newMessageId(room.id)
            _mediaUploadStatus.value = MediaUploadStatus("جاري رفع الرسالة الصوتية...", 0.08f)
            AdiStorageService.uploadChatVoice(
                roomId = room.id,
                messageId = messageId,
                senderId = currentUserId,
                file = clip.file,
                mimeType = "audio/mp4",
                onProgress = { frac ->
                    _mediaUploadStatus.value = MediaUploadStatus(
                        label = "جاري رفع الرسالة الصوتية... ${(frac * 100).toInt()}%",
                        progress = frac
                    )
                }
            ).onSuccess { uploaded ->
                connectRepo.sendStorageVoiceMessage(
                    userId = currentUserId,
                    room = room,
                    myProfile = _myProfile.value,
                    messageId = messageId,
                    downloadUrl = uploaded.downloadUrl,
                    storagePath = uploaded.storagePath,
                    mimeType = uploaded.mimeType,
                    sizeBytes = uploaded.sizeBytes,
                    durationSec = clip.durationSec,
                    replyTo = replyTo
                ).onSuccess {
                    soundEngine.playSuccess()
                    runCatching { clip.file.delete() }
                    onSent()
                }.onFailure {
                    emitFeedback(AdiStorageService.FRIENDLY_UPLOAD_ERROR)
                }
            }.onFailure { error ->
                val uploadErr = error as? MediaUploadException
                val friendly = uploadErr?.userMessage ?: AdiStorageService.FRIENDLY_UPLOAD_ERROR
                emitFeedback(friendly)
            }
            _mediaUploadStatus.value = null
            _busy.value = false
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

    private fun buildLocalDiagnostics(
        errorCode: String,
        error: Throwable,
        roomId: String,
        messageId: String,
        ext: String,
        mimeType: String,
        sizeBytes: Long = 0L
    ): StorageUploadDiagnostics = StorageUploadDiagnostics(
        errorCode = errorCode,
        exceptionMessage = error.message ?: error.javaClass.simpleName,
        authUid = currentUserId.ifBlank { "null" },
        bucket = AdiFirebaseProvider.getConfiguredBucketName().ifBlank { "MISSING_BUCKET" },
        targetPath = AdiStoragePaths.chatMediaPath(roomId, currentUserId, "$messageId.$ext"),
        localSizeBytes = sizeBytes,
        mimeType = mimeType
    )

    fun sendImageMessage(
        room: ConnectRoom,
        uri: Uri,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            _failedMediaUpload.value = null
            _mediaUploadStatus.value = MediaUploadStatus("جاري تجهيز الصورة بجودة عالية...", 0.05f)
            val messageId = connectRepo.newMessageId(room.id)
            ConnectMediaHelper.prepareChatImageHd(appContext, uri)
                .onSuccess { prepared ->
                    try {
                        _mediaUploadStatus.value = MediaUploadStatus("جاري رفع الصورة...", 0.1f)
                        AdiStorageService.uploadChatImage(
                            roomId = room.id,
                            messageId = messageId,
                            senderId = currentUserId,
                            file = prepared.file,
                            mimeType = prepared.mimeType,
                            onProgress = { frac ->
                                _mediaUploadStatus.value = MediaUploadStatus(
                                    label = "جاري رفع الصورة... ${(frac * 100).toInt()}%",
                                    progress = frac
                                )
                            }
                        ).onSuccess { uploaded ->
                            connectRepo.sendStorageMediaMessage(
                                userId = currentUserId,
                                room = room,
                                myProfile = _myProfile.value,
                                messageId = messageId,
                                messageType = ConnectMessageType.IMAGE,
                                downloadUrl = uploaded.downloadUrl,
                                storagePath = uploaded.storagePath,
                                mimeType = uploaded.mimeType,
                                sizeBytes = uploaded.sizeBytes,
                                thumbDataUri = prepared.thumbDataUri,
                                durationSec = 0,
                                replyTo = replyTo
                            ).onSuccess {
                                _failedMediaUpload.value = null
                                soundEngine.playSuccess()
                                onSent()
                            }.onFailure { err ->
                                val msg = AdiStorageService.FRIENDLY_UPLOAD_ERROR
                                val diag = buildLocalDiagnostics(
                                    errorCode = "FIRESTORE_SAVE_FAILED",
                                    error = err,
                                    roomId = room.id,
                                    messageId = messageId,
                                    ext = "jpg",
                                    mimeType = uploaded.mimeType,
                                    sizeBytes = uploaded.sizeBytes
                                )
                                _failedMediaUpload.value = FailedMediaUpload(messageId, room.id, uri, isVideo = false, replyTo = replyTo, message = msg, diagnostics = diag)
                                emitFeedback(msg)
                            }
                        }.onFailure { error ->
                            val uploadErr = error as? MediaUploadException
                            val msg = uploadErr?.userMessage ?: AdiStorageService.FRIENDLY_UPLOAD_ERROR
                            val diag = uploadErr?.diagnostics ?: buildLocalDiagnostics(
                                errorCode = error.javaClass.simpleName,
                                error = error,
                                roomId = room.id,
                                messageId = messageId,
                                ext = "jpg",
                                mimeType = prepared.mimeType,
                                sizeBytes = prepared.sizeBytes
                            )
                            _failedMediaUpload.value = FailedMediaUpload(messageId, room.id, uri, isVideo = false, replyTo = replyTo, message = msg, diagnostics = diag)
                            emitFeedback(msg)
                        }
                    } finally {
                        if (prepared.isTempFile) runCatching { prepared.file.delete() }
                    }
                }
                .onFailure { err ->
                    val msg = "تعذر قراءة الصورة المختارة — أعد المحاولة"
                    val diag = buildLocalDiagnostics(
                        errorCode = "PREPARE_IMAGE_FAILED",
                        error = err,
                        roomId = room.id,
                        messageId = messageId,
                        ext = "jpg",
                        mimeType = "image/*"
                    )
                    _failedMediaUpload.value = FailedMediaUpload(messageId, room.id, uri, isVideo = false, replyTo = replyTo, message = msg, diagnostics = diag)
                    emitFeedback(msg)
                }
            _mediaUploadStatus.value = null
            _busy.value = false
        }
    }

    fun sendVideoMessage(
        room: ConnectRoom,
        uri: Uri,
        replyTo: ConnectMessage? = null,
        onSent: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            _failedMediaUpload.value = null
            _mediaUploadStatus.value = MediaUploadStatus("جاري تجهيز الفيديو...", 0.04f)
            val messageId = connectRepo.newMessageId(room.id)
            ConnectMediaHelper.prepareChatVideoUpload(appContext, uri)
                .onSuccess { prepared ->
                    try {
                        val sizeMb = prepared.sizeBytes / (1024.0 * 1024.0)
                        val sizeLabel = String.format(java.util.Locale.US, "%.1f MB", sizeMb)
                        _mediaUploadStatus.value = MediaUploadStatus("جاري رفع الفيديو ($sizeLabel)...", 0.06f)
                        AdiStorageService.uploadChatVideo(
                            roomId = room.id,
                            messageId = messageId,
                            senderId = currentUserId,
                            file = prepared.file,
                            mimeType = prepared.mimeType,
                            onProgress = { frac ->
                                _mediaUploadStatus.value = MediaUploadStatus(
                                    label = "جاري رفع الفيديو ($sizeLabel)... ${(frac * 100).toInt()}%",
                                    progress = frac
                                )
                            }
                        ).onSuccess { uploaded ->
                            connectRepo.sendStorageMediaMessage(
                                userId = currentUserId,
                                room = room,
                                myProfile = _myProfile.value,
                                messageId = messageId,
                                messageType = ConnectMessageType.VIDEO,
                                downloadUrl = uploaded.downloadUrl,
                                storagePath = uploaded.storagePath,
                                mimeType = uploaded.mimeType,
                                sizeBytes = uploaded.sizeBytes,
                                thumbDataUri = prepared.thumbDataUri,
                                durationSec = prepared.durationSec,
                                replyTo = replyTo
                            ).onSuccess {
                                _failedMediaUpload.value = null
                                soundEngine.playSuccess()
                                onSent()
                            }.onFailure { err ->
                                val msg = AdiStorageService.FRIENDLY_UPLOAD_ERROR
                                val diag = buildLocalDiagnostics(
                                    errorCode = "FIRESTORE_SAVE_FAILED",
                                    error = err,
                                    roomId = room.id,
                                    messageId = messageId,
                                    ext = "mp4",
                                    mimeType = uploaded.mimeType,
                                    sizeBytes = uploaded.sizeBytes
                                )
                                _failedMediaUpload.value = FailedMediaUpload(messageId, room.id, uri, isVideo = true, replyTo = replyTo, message = msg, diagnostics = diag)
                                emitFeedback(msg)
                            }
                        }.onFailure { error ->
                            val uploadErr = error as? MediaUploadException
                            val msg = uploadErr?.userMessage ?: AdiStorageService.FRIENDLY_UPLOAD_ERROR
                            val diag = uploadErr?.diagnostics ?: buildLocalDiagnostics(
                                errorCode = error.javaClass.simpleName,
                                error = error,
                                roomId = room.id,
                                messageId = messageId,
                                ext = "mp4",
                                mimeType = prepared.mimeType,
                                sizeBytes = prepared.sizeBytes
                            )
                            _failedMediaUpload.value = FailedMediaUpload(messageId, room.id, uri, isVideo = true, replyTo = replyTo, message = msg, diagnostics = diag)
                            emitFeedback(msg)
                        }
                    } finally {
                        if (prepared.isTempFile) runCatching { prepared.file.delete() }
                    }
                }
                .onFailure { err ->
                    val msg = err.message?.takeIf { it.contains("50") } ?: "تعذر قراءة الفيديو المختار — أعد المحاولة"
                    val diag = buildLocalDiagnostics(
                        errorCode = "PREPARE_VIDEO_FAILED",
                        error = err,
                        roomId = room.id,
                        messageId = messageId,
                        ext = "mp4",
                        mimeType = "video/*"
                    )
                    _failedMediaUpload.value = FailedMediaUpload(messageId, room.id, uri, isVideo = true, replyTo = replyTo, message = msg, diagnostics = diag)
                    emitFeedback(msg)
                }
            _mediaUploadStatus.value = null
            _busy.value = false
        }
    }

    fun loadMediaFile(
        roomId: String,
        msg: ConnectMessage,
        onReady: (java.io.File) -> Unit
    ) {
        val isVideo = ConnectMessageType.fromRaw(msg.messageType) == ConnectMessageType.VIDEO
        val cached = ConnectMediaHelper.getCachedMediaFile(appContext, msg.id, isVideo)
        if (cached.exists() && cached.length() > 100L) {
            onReady(cached)
            return
        }
        viewModelScope.launch {
            connectRepo.fetchMediaNote(roomId, msg.id)
                .onSuccess { (mime, b64) ->
                    runCatching {
                        ConnectMediaHelper.writeBase64ToMediaCache(appContext, msg.id, mime, b64)
                    }.onSuccess(onReady)
                        .onFailure { emitFeedback("تعذر حفظ الوسائط للعرض.") }
                }
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر تحميل الوسائط.")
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

    // --- 24h Statuses / Stories ---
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
                friendUids = friendUids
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
        viewModelScope.launch {
            soundEngine.playPulse()
            callRepo.createCall(currentUserId, room, _myProfile.value, isVideo = isVideo)
                .onSuccess { call ->
                    callManager.attachToCall(call, enableCamera = isVideo) {
                        emitFeedback("انتهت المكالمة.")
                    }
                }
                .onFailure {
                    emitFeedback(it.localizedMessage ?: "تعذر بدء المكالمة.")
                }
        }
    }

    fun answerCall(call: ConnectCall) {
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
        callManager.detach()
        viewModelScope.launch {
            callRepo.leaveOrEndCall(currentUserId, current)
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
        _feedback.tryEmit(text)
    }

    override fun onCleared() {
        super.onCleared()
        callManager.release()
        voicePlayer.stop()
        voiceRecorder.cancelRecording()
        playbackProgressJob?.cancel()
        messageListenerJob?.cancel()
        typingListenerJob?.cancel()
        typingResetJob?.cancel()
    }
}
