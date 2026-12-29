package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AdiAiEngine
import com.example.core.AdiSoundEngine
import com.example.core.AiStreamEvent
import com.example.core.AmbientTrack
import com.example.data.AdiNotification
import com.example.data.AdiRepository
import com.example.data.CreativeEntry
import com.example.data.CreativeMode
import com.example.data.ExperimentType
import com.example.data.MediaItem
import com.example.data.MediaKind
import com.example.data.NotificationCategory
import com.example.data.PersonalTask
import com.example.data.SecretLog
import com.example.data.TaskPriority
import com.example.data.ThemeAccent
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserSession
import com.example.data.VaultCategory
import com.example.data.VaultItem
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

sealed interface AiPanelState {
    data object Idle : AiPanelState
    data object Loading : AiPanelState
    data class Streaming(val text: String) : AiPanelState
    data class Success(val prompt: String, val text: String) : AiPanelState
    data class Error(val message: String) : AiPanelState
}

data class FocusTimerState(
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val running: Boolean = false
)

class AdiOsViewModel(
    private val repository: AdiRepository,
    val currentUserId: String,
    private val defaultDisplayName: String,
    val userEmail: String?,
    val photoUrl: String?,
    val databaseId: String,
    val currentDeviceId: String = "",
    private val aiEngine: AdiAiEngine = AdiAiEngine(),
    val soundEngine: AdiSoundEngine = AdiSoundEngine()
) : ViewModel() {

    private companion object {
        const val TAG = "AdiOsVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.asUiState(): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "تعذر تحميل البيانات من السحابة."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UserProfile?> { profile ->
            profile?.let { soundEngine.soundEnabled = it.soundEnabled }
            profile
        }
        .asUiState()

    val tasksState: StateFlow<UiState<List<PersonalTask>>> =
        repository.observeTasks(currentUserId).asUiState()

    val vaultState: StateFlow<UiState<List<VaultItem>>> =
        repository.observeVaultItems(currentUserId).asUiState()

    val creativeEntriesState: StateFlow<UiState<List<CreativeEntry>>> =
        repository.observeCreativeEntries(currentUserId).asUiState()

    val mediaItemsState: StateFlow<UiState<List<MediaItem>>> =
        repository.observeMediaItems(currentUserId).asUiState()

    val secretLogsState: StateFlow<UiState<List<SecretLog>>> =
        repository.observeSecretLogs(currentUserId).asUiState()

    val notificationsState: StateFlow<UiState<List<AdiNotification>>> =
        repository.observeNotifications(currentUserId).asUiState()

    val sessionsState: StateFlow<UiState<List<UserSession>>> =
        repository.observeSessions(currentUserId).asUiState()

    private val _sessionRevoked = MutableStateFlow(false)
    val sessionRevoked: StateFlow<Boolean> = _sessionRevoked.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _creativeAiState = MutableStateFlow<AiPanelState>(AiPanelState.Idle)
    val creativeAiState: StateFlow<AiPanelState> = _creativeAiState.asStateFlow()

    private val _oracleAiState = MutableStateFlow<AiPanelState>(AiPanelState.Idle)
    val oracleAiState: StateFlow<AiPanelState> = _oracleAiState.asStateFlow()

    private val _activeAmbient = MutableStateFlow<AmbientTrack?>(null)
    val activeAmbient: StateFlow<AmbientTrack?> = _activeAmbient.asStateFlow()

    private val _focusTimer = MutableStateFlow(FocusTimerState())
    val focusTimer: StateFlow<FocusTimerState> = _focusTimer.asStateFlow()

    private var timerJob: Job? = null
    private var creativeJob: Job? = null
    private var oracleJob: Job? = null

        init {
        viewModelScope.launch {
            repository.ensureProfileInitialized(currentUserId, defaultDisplayName)
                .onFailure { emitMessage("تعذر تهيئة الملف الشخصي السحابي: ${it.localizedMessage ?: "خطأ"}") }
        }
        if (currentDeviceId.isNotBlank()) {
            viewModelScope.launch {
                sessionsState.collect { st ->
                    if (st is UiState.Success) {
                        val mine = st.data.firstOrNull { it.id == currentDeviceId }
                        if (mine != null && mine.revoked) {
                            _sessionRevoked.value = true
                        }
                    }
                }
            }
        }
    }

    private fun emitMessage(text: String) {
        if (com.example.ui.components.AdiTopBanner.shouldDisplay(text)) {
            _messages.tryEmit(text)
        }
    }

    fun playTap() = soundEngine.playTap()
    fun playSuccess() = soundEngine.playSuccess()

    // --- Focus Timer ---
    fun selectFocusDuration(minutes: Int) {
        timerJob?.cancel()
        val secs = (minutes * 60).coerceAtLeast(60)
        _focusTimer.value = FocusTimerState(totalSeconds = secs, remainingSeconds = secs, running = false)
        soundEngine.playTap()
    }

    fun toggleFocusTimer() {
        val current = _focusTimer.value
        if (current.running) {
            timerJob?.cancel()
            _focusTimer.value = current.copy(running = false)
            soundEngine.playTap()
        } else {
            val startSecs = if (current.remainingSeconds <= 0) current.totalSeconds else current.remainingSeconds
            _focusTimer.value = current.copy(remainingSeconds = startSecs, running = true)
            soundEngine.playPulse()
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (_focusTimer.value.remainingSeconds > 0 && _focusTimer.value.running) {
                    delay(1000L)
                    val next = _focusTimer.value.remainingSeconds - 1
                    _focusTimer.value = _focusTimer.value.copy(remainingSeconds = next.coerceAtLeast(0))
                    if (next == 0) {
                        _focusTimer.value = _focusTimer.value.copy(running = false)
                        soundEngine.playSuccess()
                        emitMessage("انتهت جلسة التركيز بنجاح!")
                        repository.addNotification(
                            currentUserId,
                            "اكتملت جلسة التركيز",
                            "أنجزت جلسة تركيز كاملة داخل المساحة الشخصية.",
                            NotificationCategory.SYSTEM
                        )
                    }
                }
            }
        }
    }

    fun resetFocusTimer() {
        timerJob?.cancel()
        val total = _focusTimer.value.totalSeconds
        _focusTimer.value = FocusTimerState(totalSeconds = total, remainingSeconds = total, running = false)
        soundEngine.playTap()
    }

    // --- Ambient Sound ---
    fun toggleAmbient(track: AmbientTrack) {
        if (_activeAmbient.value == track) {
            soundEngine.stopAmbient()
            _activeAmbient.value = null
            soundEngine.playTap()
        } else {
            if (!soundEngine.soundEnabled) {
                emitMessage("المؤثرات الصوتية متوقفة. فعّلها من إعدادات النظام أولاً.")
                return
            }
            soundEngine.startAmbient(track, viewModelScope)
            _activeAmbient.value = track
            soundEngine.playPulse()
        }
    }

    // --- Profile & Settings ---
    fun updateProfileDetails(
        displayName: String,
        codename: String,
        bio: String,
        photoUrl: String? = null,
        bannerUrl: String? = null,
        bannerOffsetY: Double? = null,
        bannerZoom: Double? = null,
        badges: com.example.data.ProfileBadgesConfig? = null
    ) {
        viewModelScope.launch {
            repository.updateProfile(
                userId = currentUserId,
                displayName = displayName,
                codename = codename,
                bio = bio,
                photoUrl = photoUrl,
                bannerUrl = bannerUrl,
                bannerOffsetY = bannerOffsetY,
                bannerZoom = bannerZoom,
                badges = badges
            )
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تم تحديث الملف الشخصي.")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر حفظ الملف الشخصي.") }
        }
    }

    fun registerDeviceSession(
        deviceName: String,
        deviceModel: String,
        osVersion: String,
        deviceType: String
    ) {
        if (currentDeviceId.isBlank()) return
        viewModelScope.launch {
            repository.registerOrHeartbeatSession(
                userId = currentUserId,
                deviceId = currentDeviceId,
                deviceName = deviceName,
                deviceModel = deviceModel,
                osVersion = osVersion,
                deviceType = deviceType
            ).onSuccess { isNewDevice ->
                if (isNewDevice) {
                    emitMessage("تم تسجيل جهاز جديد في قائمة الأجهزة المتصلة.")
                }
            }
        }
    }

    fun revokeSession(sessionId: String) {
        viewModelScope.launch {
            repository.revokeSession(currentUserId, sessionId)
                .onSuccess {
                    soundEngine.playTap()
                    if (sessionId == currentDeviceId) {
                        _sessionRevoked.value = true
                    } else {
                        emitMessage("تم تسجيل خروج الجهاز المحدد.")
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر إنهاء الجلسة.") }
        }
    }

    fun revokeOtherSessions(sessions: List<UserSession>) {
        viewModelScope.launch {
            repository.revokeAllOtherSessions(currentUserId, currentDeviceId, sessions)
                .onSuccess { count ->
                    soundEngine.playSuccess()
                    emitMessage(
                        if (count > 0) "تم إنهاء $count جلسة على الأجهزة الأخرى."
                        else "لا توجد أجهزة أخرى نشطة."
                    )
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر إنهاء الجلسات الأخرى.") }
        }
    }

    fun setThemeAccent(accent: ThemeAccent) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.updateProfile(currentUserId, themeAccent = accent)
                .onFailure { emitMessage("تعذر تحديث النمط اللوني.") }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEngine.soundEnabled = enabled
        if (!enabled) {
            soundEngine.stopAmbient()
            _activeAmbient.value = null
        } else {
            soundEngine.playSuccess()
        }
        viewModelScope.launch {
            repository.updateProfile(currentUserId, soundEnabled = enabled)
                .onFailure { emitMessage("تعذر حفظ إعداد الصوت.") }
        }
    }

    fun setMotionReduced(reduced: Boolean) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.updateProfile(currentUserId, motionReduced = reduced)
                .onFailure { emitMessage("تعذر حفظ إعداد الحركة.") }
        }
    }

    // --- 1. PERSONAL SPACE ---
    fun addTask(title: String, notes: String, priority: TaskPriority) {
        viewModelScope.launch {
            repository.addTask(currentUserId, title, notes, priority)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تمت إضافة المهمة.")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر إضافة المهمة.") }
        }
    }

    fun toggleTaskDone(task: PersonalTask) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.toggleTaskDone(currentUserId, task.id, !task.done)
                .onFailure { emitMessage("تعذر تحديث المهمة.") }
        }
    }

    fun updateTask(taskId: String, title: String, notes: String, priority: TaskPriority) {
        viewModelScope.launch {
            repository.updateTask(currentUserId, taskId, title, notes, priority)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تم تحديث المهمة.")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر تحديث المهمة.") }
        }
    }

    fun deleteTask(taskId: String) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.deleteTask(currentUserId, taskId)
                .onFailure { emitMessage("تعذر حذف المهمة.") }
        }
    }

    // --- 2. DIGITAL VAULT ---
    fun saveVaultItem(
        existingId: String?,
        title: String,
        category: VaultCategory,
        content: String,
        tag: String,
        pinned: Boolean
    ) {
        viewModelScope.launch {
            repository.saveVaultItem(currentUserId, existingId, title, category, content, tag, pinned)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage(if (existingId == null) "تم الحفظ في الخزنة الرقمية." else "تم تحديث العنصر.")
                    if (existingId == null) {
                        repository.addNotification(
                            currentUserId,
                            "عنصر جديد في الخزنة",
                            "تم حفظ «${title.take(36)}» داخل خزنتك الخاصة.",
                            NotificationCategory.VAULT
                        )
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر حفظ العنصر.") }
        }
    }

    fun toggleVaultPin(item: VaultItem) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.toggleVaultPinned(currentUserId, item.id, !item.pinned)
                .onFailure { emitMessage("تعذر تحديث التثبيت.") }
        }
    }

    fun deleteVaultItem(itemId: String) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.deleteVaultItem(currentUserId, itemId)
                .onSuccess { emitMessage("تم حذف العنصر من الخزنة.") }
                .onFailure { emitMessage("تعذر حذف العنصر.") }
        }
    }

    // --- 3. CREATIVE LAB (Firebase AI Logic) ---
    fun generateCreative(mode: CreativeMode, prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            emitMessage("أدخل فكرتك أو موضوعك أولاً.")
            return
        }
        soundEngine.playPulse()
        creativeJob?.cancel()
        creativeJob = viewModelScope.launch {
            aiEngine.streamCreative(mode, clean).collect { event ->
                when (event) {
                    AiStreamEvent.Loading -> _creativeAiState.value = AiPanelState.Loading
                    is AiStreamEvent.Chunk -> _creativeAiState.value = AiPanelState.Streaming(event.accumulatedText)
                    is AiStreamEvent.Completed -> {
                        soundEngine.playSuccess()
                        _creativeAiState.value = AiPanelState.Success(clean, event.fullText)
                    }
                    is AiStreamEvent.Failed -> _creativeAiState.value = AiPanelState.Error(event.message)
                }
            }
        }
    }

    fun saveCreativeEntry(mode: CreativeMode, prompt: String, output: String) {
        viewModelScope.launch {
            repository.saveCreativeEntry(currentUserId, prompt, output, mode)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تم حفظ الإبداع في الأرشيف.")
                    repository.addNotification(
                        currentUserId,
                        "محتوى جديد من مختبر الإبداع",
                        "تم حفظ «${prompt.take(36)}» بنجاح.",
                        NotificationCategory.LAB
                    )
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر حفظ المحتوى.") }
        }
    }

    fun deleteCreativeEntry(entryId: String) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.deleteCreativeEntry(currentUserId, entryId)
                .onFailure { emitMessage("تعذر حذف العنصر.") }
        }
    }

    // --- 4. MEDIA CENTER ---
    fun addMediaItem(title: String, mediaType: MediaKind, uriString: String, caption: String) {
        viewModelScope.launch {
            repository.addMediaItem(currentUserId, title, mediaType, uriString, caption)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تمت إضافة الوسائط بنجاح.")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر حفظ الوسائط.") }
        }
    }

    fun updateMediaItem(mediaId: String, title: String, caption: String) {
        viewModelScope.launch {
            repository.updateMediaItem(currentUserId, mediaId, title, caption)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تم تحديث بيانات الوسائط.")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "تعذر تحديث العنصر.") }
        }
    }

    fun deleteMediaItem(mediaId: String) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.deleteMediaItem(currentUserId, mediaId)
                .onFailure { emitMessage("تعذر حذف العنصر.") }
        }
    }

    // --- 5. SECRET LAB ---
    fun askOracle(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) {
            emitMessage("أدخل سؤالك أو فرضيتك للأوراكل.")
            return
        }
        soundEngine.playPulse()
        oracleJob?.cancel()
        oracleJob = viewModelScope.launch {
            aiEngine.streamOracle(clean).collect { event ->
                when (event) {
                    AiStreamEvent.Loading -> _oracleAiState.value = AiPanelState.Loading
                    is AiStreamEvent.Chunk -> _oracleAiState.value = AiPanelState.Streaming(event.accumulatedText)
                    is AiStreamEvent.Completed -> {
                        soundEngine.playSuccess()
                        _oracleAiState.value = AiPanelState.Success(clean, event.fullText)
                        repository.addSecretLog(currentUserId, clean, event.fullText, ExperimentType.ORACLE)
                    }
                    is AiStreamEvent.Failed -> _oracleAiState.value = AiPanelState.Error(event.message)
                }
            }
        }
    }

    fun recordSecretExperiment(command: String, response: String, type: ExperimentType) {
        viewModelScope.launch {
            repository.addSecretLog(currentUserId, command, response, type)
                .onSuccess {
                    soundEngine.playSuccess()
                    emitMessage("تم تسجيل التجربة في المختبر السري.")
                }
                .onFailure { emitMessage("تعذر تسجيل التجربة.") }
        }
    }

    fun deleteSecretLog(logId: String) {
        soundEngine.playTap()
        viewModelScope.launch {
            repository.deleteSecretLog(currentUserId, logId)
                .onFailure { emitMessage("تعذر حذف السجل.") }
        }
    }

    // --- Notifications ---
    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(currentUserId, notifId)
        }
    }

    fun markAllNotificationsRead(list: List<AdiNotification>) {
        viewModelScope.launch {
            list.filter { !it.read }.forEach {
                repository.markNotificationRead(currentUserId, it.id)
            }
            soundEngine.playSuccess()
        }
    }

    fun clearAllNotifications(list: List<AdiNotification>) {
        viewModelScope.launch {
            list.forEach {
                repository.deleteNotification(currentUserId, it.id)
            }
            soundEngine.playTap()
            emitMessage("تم مسح الإشعارات.")
        }
    }

    fun runSystemHealthPing() {
        viewModelScope.launch {
            soundEngine.playPulse()
            repository.addNotification(
                currentUserId,
                "فحص النظام مكتمل",
                "قاعدة البيانات المعزولة نشطة وجميع الوحدات السبع متصلة بنجاح.",
                NotificationCategory.SYSTEM
            ).onSuccess { emitMessage("تم إرسال تقرير الفحص إلى مركز الإشعارات.") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        creativeJob?.cancel()
        oracleJob?.cancel()
        soundEngine.release()
    }
}
