package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AdiFcmTokenManager
import com.example.core.AdiFirebaseProvider
import com.example.core.ConnectLocalStore
import com.example.core.ConnectNotificationHelper
import com.example.core.adiSignOut
import com.example.core.configureAppCheck
import com.example.data.AdiModule
import com.example.data.AdiRepository
import com.example.data.ConnectCallRepository
import com.example.data.ConnectRepository
import com.example.data.ConnectSocialRepository
import com.example.data.ThemeAccent
import com.example.data.UiState
import com.example.data.VaultCategory
import com.example.ui.components.AdiAmbientBackground
import com.example.ui.components.AdiBottomDock
import com.example.ui.components.UpdateDialog
import com.example.ui.components.adiDockItems
import com.example.update.RemoteUpdateConfig
import com.example.update.RemoteUpdateRepository
import com.example.update.UpdateManager
import com.example.update.UpdateUiState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.example.ui.screens.AdiConnectScreen
import com.example.ui.screens.AdminAuthGateDialog
import com.example.ui.screens.AdminUpdatePanelDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConnectCallOverlay
import com.example.ui.screens.CreativeLabScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DigitalVaultScreen
import com.example.ui.screens.MaintenanceScreen
import com.example.ui.screens.MediaCenterScreen
import com.example.ui.screens.PersonalSpaceScreen
import com.example.ui.screens.RemoteUpdateDialog
import com.example.ui.screens.SecretLabScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SystemSettingsScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.AdiOsTheme
import com.example.viewmodel.AdiConnectViewModel
import com.example.viewmodel.AdiOsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    private val pendingOpenRoomId = mutableStateOf<String?>(null)
    private val pendingInviteCode = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        ConnectNotificationHelper.ensureChannel(this)
        handleIncomingIntent(intent)

        enableEdgeToEdge()

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AdiOsRoot(
                    pendingOpenRoomId = pendingOpenRoomId.value,
                    pendingInviteCode = pendingInviteCode.value,
                    onConsumeOpenRoom = { pendingOpenRoomId.value = null },
                    onConsumeInviteCode = { pendingInviteCode.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val roomId = intent.getStringExtra(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID)
        if (!roomId.isNullOrBlank()) {
            pendingOpenRoomId.value = roomId
        }
        val dataUri = intent.data
        val isUserQr = dataUri != null &&
            dataUri.scheme.equals("adiconnect", ignoreCase = true) &&
            dataUri.host.equals("user", ignoreCase = true)
        if (isUserQr) {
            pendingInviteCode.value = dataUri.toString()
            return
        }
        val extraInvite = intent.getStringExtra(ConnectNotificationHelper.EXTRA_INVITE_CODE)
        val uriInvite = dataUri?.takeIf {
            it.scheme.equals("adiconnect", ignoreCase = true) &&
                it.host.equals("invite", ignoreCase = true)
        }?.toString()
        val parsedCode = ConnectNotificationHelper.extractInviteCode(extraInvite ?: uriInvite)
        if (parsedCode.isNotBlank()) {
            pendingInviteCode.value = parsedCode
        }
    }
}

@Composable
private fun AdiOsRoot(
    pendingOpenRoomId: String?,
    pendingInviteCode: String?,
    onConsumeOpenRoom: () -> Unit,
    onConsumeInviteCode: () -> Unit
) {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    val rootContext = LocalContext.current
    val updateScope = rememberCoroutineScope()
    val updateManager = remember(rootContext) { UpdateManager(rootContext) }
    val updateUiState by updateManager.uiState.collectAsStateWithLifecycle()
    val checkingUpdates by updateManager.isChecking.collectAsStateWithLifecycle()
    val rootLifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        updateManager.checkOnAppLaunch(updateScope)
    }

    DisposableEffect(rootLifecycleOwner, updateManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateManager.onAppResumed()
            }
        }
        rootLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { rootLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val isMandatoryUpdateBlocking = when (val s = updateUiState) {
        is UpdateUiState.Available -> s.isMandatory
        is UpdateUiState.Downloading -> s.isMandatory
        is UpdateUiState.Verifying -> s.isMandatory
        is UpdateUiState.ReadyToInstall -> s.isMandatory
        is UpdateUiState.PermissionRequired -> s.isMandatory
        is UpdateUiState.Installing -> s.isMandatory
        is UpdateUiState.Failed -> s.isMandatory
        UpdateUiState.Idle, UpdateUiState.Checking -> false
    }

    if (showSplash && !isMandatoryUpdateBlocking) {
        AdiOsTheme(accent = ThemeAccent.EMERALD) {
            SplashScreen(onFinished = { showSplash = false })
        }
    } else {
        val user = currentUser
        if (user == null) {
            AdiOsTheme(accent = ThemeAccent.EMERALD) {
                AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
            }
        } else {
            key(user.uid) {
                AdiAuthenticatedShell(
                    userId = user.uid,
                    displayName = user.displayName ?: "مستكشف ADI",
                    email = user.email,
                    photoUrl = user.photoUrl?.toString(),
                    pendingOpenRoomId = pendingOpenRoomId,
                    pendingInviteCode = pendingInviteCode,
                    onConsumeOpenRoom = onConsumeOpenRoom,
                    onConsumeInviteCode = onConsumeInviteCode,
                    checkingUpdates = checkingUpdates,
                    onCheckUpdatesManually = { onStatus ->
                        updateManager.checkManually(updateScope, onStatus)
                    }
                )
            }
        }
    }

    if (updateUiState !is UpdateUiState.Idle && updateUiState !is UpdateUiState.Checking) {
        AdiOsTheme(accent = ThemeAccent.EMERALD) {
            UpdateDialog(
                state = updateUiState,
                onUpdateNow = { updateManager.startUpdate(updateScope) },
                onCancelDownload = updateManager::cancelDownload,
                onGrantPermission = updateManager::requestInstallPermission,
                onInstallNow = updateManager::proceedToInstall,
                onRetry = { updateManager.retry(updateScope) },
                onDismissOptional = updateManager::dismissOptional
            )
        }
    }
}

@Composable
private fun AdiAuthenticatedShell(
    userId: String,
    displayName: String,
    email: String?,
    photoUrl: String?,
    pendingOpenRoomId: String?,
    pendingInviteCode: String?,
    onConsumeOpenRoom: () -> Unit,
    onConsumeInviteCode: () -> Unit,
    checkingUpdates: Boolean,
    onCheckUpdatesManually: ((String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: AdiOsViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = AdiFirebaseProvider.getFirestore(databaseId)
                val deviceId = ConnectLocalStore(app.applicationContext).getOrCreateDeviceId()
                AdiOsViewModel(
                    repository = AdiRepository(db),
                    currentUserId = userId,
                    defaultDisplayName = displayName,
                    userEmail = email,
                    photoUrl = photoUrl,
                    databaseId = databaseId,
                    currentDeviceId = deviceId
                )
            }
        }
    )

    val connectVm: AdiConnectViewModel = viewModel(
        key = "connect_$userId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = AdiFirebaseProvider.getFirestore(databaseId)
                AdiConnectViewModel(
                    appContext = app.applicationContext,
                    connectRepo = ConnectRepository(db),
                    socialRepo = ConnectSocialRepository(db),
                    callRepo = ConnectCallRepository(db),
                    localStore = ConnectLocalStore(app.applicationContext),
                    adiRepo = AdiRepository(db),
                    soundEngine = vm.soundEngine,
                    currentUserId = userId,
                    defaultDisplayName = displayName,
                    defaultPhotoUrl = photoUrl.orEmpty()
                )
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val tasksState by vm.tasksState.collectAsStateWithLifecycle()
    val vaultState by vm.vaultState.collectAsStateWithLifecycle()
    val creativeEntriesState by vm.creativeEntriesState.collectAsStateWithLifecycle()
    val mediaItemsState by vm.mediaItemsState.collectAsStateWithLifecycle()
    val secretLogsState by vm.secretLogsState.collectAsStateWithLifecycle()
    val notificationsState by vm.notificationsState.collectAsStateWithLifecycle()
    val sessionsState by vm.sessionsState.collectAsStateWithLifecycle()
    val sessionRevoked by vm.sessionRevoked.collectAsStateWithLifecycle()
    val creativeAiState by vm.creativeAiState.collectAsStateWithLifecycle()
    val oracleAiState by vm.oracleAiState.collectAsStateWithLifecycle()
    val activeAmbient by vm.activeAmbient.collectAsStateWithLifecycle()
    val timerState by vm.focusTimer.collectAsStateWithLifecycle()

    val connectProfile by connectVm.myProfile.collectAsStateWithLifecycle()
    val connectRoomsState by connectVm.roomsState.collectAsStateWithLifecycle()
    val connectPublicRoomsState by connectVm.publicRoomsState.collectAsStateWithLifecycle()
    val connectFriendsState by connectVm.friendsState.collectAsStateWithLifecycle()
    val connectFriendRequestsState by connectVm.friendRequestsState.collectAsStateWithLifecycle()
    val connectStatusesState by connectVm.statusesState.collectAsStateWithLifecycle()
    val connectActiveCallsState by connectVm.activeCallsState.collectAsStateWithLifecycle()
    val connectIncomingCall by connectVm.incomingCall.collectAsStateWithLifecycle()
    val connectActiveCallState by connectVm.activeCallState.collectAsStateWithLifecycle()
    val connectSelectedRoomId by connectVm.selectedRoomId.collectAsStateWithLifecycle()
    val connectMessagesState by connectVm.messagesState.collectAsStateWithLifecycle()
    val connectTypingUsers by connectVm.typingUsers.collectAsStateWithLifecycle()
    val connectBlockedState by connectVm.blockedUsersState.collectAsStateWithLifecycle()
    val connectUnreadRoomIds by connectVm.unreadRoomIds.collectAsStateWithLifecycle()
    val connectMutedRoomIds by connectVm.mutedRoomIds.collectAsStateWithLifecycle()
    val connectContactAliases by connectVm.contactAliases.collectAsStateWithLifecycle()
    val connectActivePeerProfile by connectVm.activePeerProfile.collectAsStateWithLifecycle()
    val connectThemeVersion by connectVm.roomThemeVersion.collectAsStateWithLifecycle()
    val connectSearchResult by connectVm.searchResult.collectAsStateWithLifecycle()
    val connectSearching by connectVm.searching.collectAsStateWithLifecycle()
    val connectSearchError by connectVm.searchError.collectAsStateWithLifecycle()
    val connectUsernameAvailability by connectVm.usernameAvailability.collectAsStateWithLifecycle()
    val connectViewedProfileState by connectVm.viewedProfileState.collectAsStateWithLifecycle()
    val connectVoicePlayback by connectVm.voicePlaybackState.collectAsStateWithLifecycle()
    val connectMediaUploadStatus by connectVm.mediaUploadStatus.collectAsStateWithLifecycle()
    val connectFailedMediaUpload by connectVm.failedMediaUpload.collectAsStateWithLifecycle()
    val connectLargeMediaPrompt by connectVm.largeMediaPrompt.collectAsStateWithLifecycle()
    val connectBusy by connectVm.busy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val vaultItems = (vaultState as? UiState.Success)?.data.orEmpty()
    val creativeEntries = (creativeEntriesState as? UiState.Success)?.data.orEmpty()
    val mediaItems = (mediaItemsState as? UiState.Success)?.data.orEmpty()
    val secretLogs = (secretLogsState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val connectRooms = (connectRoomsState as? UiState.Success)?.data.orEmpty()
    val connectFriends = (connectFriendsState as? UiState.Success)?.data.orEmpty()
    val connectFriendRequests = (connectFriendRequestsState as? UiState.Success)?.data.orEmpty()
    val connectBlockedUsers = (connectBlockedState as? UiState.Success)?.data.orEmpty()
    val connectStatuses = (connectStatusesState as? UiState.Success)?.data.orEmpty()
    val connectActiveCalls = (connectActiveCallsState as? UiState.Success)?.data.orEmpty()

    val activeAccent = ThemeAccent.fromRaw(profile?.themeAccent)
    val motionReduced = profile?.motionReduced ?: false

    var currentModule by remember { mutableStateOf(AdiModule.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    val remoteUpdateRepo = remember(vm.databaseId) { RemoteUpdateRepository(vm.databaseId) }
    var remoteUpdateConfig by remember { mutableStateOf<RemoteUpdateConfig?>(null) }
    var remoteUpdateDismissed by remember { mutableStateOf(false) }
    var showHiddenAdminAuthGate by remember { mutableStateOf(false) }
    var showAdminUpdatePanel by remember { mutableStateOf(false) }

    val refreshRemoteConfig: () -> Unit = {
        scope.launch {
            val fetched = remoteUpdateRepo.fetchUpdateConfig()
            if (fetched != null) {
                remoteUpdateConfig = fetched
            }
        }
    }

    LaunchedEffect(userId) {
        remoteUpdateConfig = remoteUpdateRepo.fetchUpdateConfig()
        AdiFcmTokenManager.syncCurrentToken(context, userId, vm.databaseId)
    }

    val runManualUpdateCheck: () -> Unit = {
        refreshRemoteConfig()
        onCheckUpdatesManually { msg ->
            scope.launch {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    LaunchedEffect(profile?.displayName, profile?.codename, photoUrl) {
        val syncedName = profile?.displayName?.takeIf { it.isNotBlank() } ?: displayName
        val syncedCode = profile?.codename?.takeIf { it.isNotBlank() } ?: "ADI-${userId.take(5).uppercase()}"
        connectVm.syncProfileIdentity(syncedName, syncedCode, photoUrl.orEmpty())
    }

    LaunchedEffect(pendingOpenRoomId) {
        if (!pendingOpenRoomId.isNullOrBlank()) {
            currentModule = AdiModule.CONNECT
            connectVm.openRoom(pendingOpenRoomId)
            onConsumeOpenRoom()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, connectVm, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    connectVm.setPresence(true)
                    val devType = when {
                        Build.MODEL.contains("sdk", ignoreCase = true) ||
                            Build.MODEL.contains("Emulator", ignoreCase = true) -> "EMULATOR"
                        context.resources.configuration.smallestScreenWidthDp >= 600 -> "TABLET"
                        else -> "PHONE"
                    }
                    vm.registerDeviceSession(
                        deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
                        deviceModel = Build.MODEL,
                        osVersion = "Android ${Build.VERSION.RELEASE}",
                        deviceType = devType
                    )
                }
                Lifecycle.Event.ON_STOP -> connectVm.setPresence(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sessionRevoked) {
        if (sessionRevoked) {
            vm.soundEngine.stopAmbient()
            withContext(NonCancellable) {
                withTimeoutOrNull(2500L) {
                    AdiFcmTokenManager.removeCurrentToken(context, userId, vm.databaseId)
                }
            }
            adiSignOut(credentialManager = credentialManager, scope = scope)
        }
    }

    LaunchedEffect(pendingInviteCode) {
        if (!pendingInviteCode.isNullOrBlank()) {
            currentModule = AdiModule.CONNECT
            connectVm.closeRoom()
            if (pendingInviteCode.startsWith("adiconnect://user/", ignoreCase = true)) {
                connectVm.handleQrPayload(pendingInviteCode)
                onConsumeInviteCode()
            }
        }
    }

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(connectVm) {
        connectVm.feedback.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val performSignOut: () -> Unit = {
        vm.soundEngine.stopAmbient()
        scope.launch {
            withContext(NonCancellable) {
                withTimeoutOrNull(2500L) {
                    AdiFcmTokenManager.removeCurrentToken(context, userId, vm.databaseId)
                }
            }
            adiSignOut(credentialManager = credentialManager, scope = scope)
        }
    }

    val selectModule: (AdiModule) -> Unit = { next ->
        if (next != currentModule) {
            vm.playTap()
            currentModule = next
        }
    }

    AdiOsTheme(accent = activeAccent) {
        AdiAmbientBackground(motionReduced = motionReduced) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 840.dp
                val isConnectFullScreen = currentModule == AdiModule.CONNECT

                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWide && !isConnectFullScreen) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            adiDockItems.forEach { item ->
                                val selected = currentModule == item.module
                                val showBadge = item.module == AdiModule.CONNECT && connectUnreadRoomIds.isNotEmpty()
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectModule(item.module) },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (showBadge) {
                                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                                        Text(
                                                            text = if (connectUnreadRoomIds.size > 9) "9+" else "${connectUnreadRoomIds.size}",
                                                            color = MaterialTheme.colorScheme.onPrimary
                                                        )
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) item.iconSelected else item.iconUnselected,
                                                contentDescription = item.label
                                            )
                                        }
                                    },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = when {
                            isConnectFullScreen -> WindowInsets.safeDrawing.exclude(WindowInsets.ime)
                            !isWide -> WindowInsets.safeDrawing.exclude(WindowInsets.navigationBars).exclude(WindowInsets.ime)
                            else -> WindowInsets.safeDrawing
                        },
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        },
                        bottomBar = {
                            if (!isWide && !isConnectFullScreen) {
                                AdiBottomDock(
                                    currentModule = currentModule,
                                    onSelect = selectModule,
                                    connectUnreadCount = connectUnreadRoomIds.size
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            AnimatedContent(
                                targetState = currentModule,
                                transitionSpec = {
                                    (fadeIn() + scaleIn(initialScale = 0.97f)).togetherWith(fadeOut())
                                },
                                label = "adi_module_transition"
                            ) { module ->
                                when (module) {
                                    AdiModule.DASHBOARD -> DashboardScreen(
                                        profile = profile,
                                        displayNameFallback = displayName,
                                        photoUrl = photoUrl,
                                        tasks = tasks,
                                        vaultItems = vaultItems,
                                        creativeEntries = creativeEntries,
                                        mediaCount = mediaItems.size,
                                        secretLogCount = secretLogs.size,
                                        connectRoomCount = connectRooms.size,
                                        connectUnreadCount = connectUnreadRoomIds.size,
                                        notifications = notifications,
                                        timerState = timerState,
                                        activeAmbient = activeAmbient,
                                        onToggleTimer = vm::toggleFocusTimer,
                                        onStopAmbient = { activeAmbient?.let(vm::toggleAmbient) },
                                        onOpenModule = selectModule,
                                        onMarkNotificationRead = vm::markNotificationRead,
                                        onMarkAllRead = { vm.markAllNotificationsRead(notifications) },
                                        onClearNotifications = { vm.clearAllNotifications(notifications) },
                                        onRunHealthPing = vm::runSystemHealthPing
                                    )
                                    AdiModule.PERSONAL_SPACE -> PersonalSpaceScreen(
                                        tasks = tasks,
                                        timerState = timerState,
                                        activeAmbient = activeAmbient,
                                        onToggleAmbient = vm::toggleAmbient,
                                        onSelectDuration = vm::selectFocusDuration,
                                        onToggleTimer = vm::toggleFocusTimer,
                                        onResetTimer = vm::resetFocusTimer,
                                        onAddTask = vm::addTask,
                                        onUpdateTask = vm::updateTask,
                                        onToggleTask = vm::toggleTaskDone,
                                        onDeleteTask = vm::deleteTask,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.DIGITAL_VAULT -> DigitalVaultScreen(
                                        items = vaultItems,
                                        onSaveItem = vm::saveVaultItem,
                                        onTogglePin = vm::toggleVaultPin,
                                        onDeleteItem = vm::deleteVaultItem,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.CREATIVE_LAB -> CreativeLabScreen(
                                        aiState = creativeAiState,
                                        savedEntries = creativeEntries,
                                        onGenerate = vm::generateCreative,
                                        onSaveEntry = vm::saveCreativeEntry,
                                        onSaveToVault = { promptText, outputText ->
                                            vm.saveVaultItem(
                                                existingId = null,
                                                title = promptText.take(60).ifBlank { "فكرة إبداعية" },
                                                category = VaultCategory.NOTE,
                                                content = outputText,
                                                tag = "إبداع",
                                                pinned = false
                                            )
                                        },
                                        onDeleteEntry = vm::deleteCreativeEntry,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.MEDIA_CENTER -> MediaCenterScreen(
                                        mediaItems = mediaItems,
                                        activeAmbient = activeAmbient,
                                        onToggleAmbient = vm::toggleAmbient,
                                        onAddMedia = vm::addMediaItem,
                                        onUpdateMedia = vm::updateMediaItem,
                                        onDeleteMedia = vm::deleteMediaItem,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.SECRET_LAB -> SecretLabScreen(
                                        oracleState = oracleAiState,
                                        logs = secretLogs,
                                        motionReduced = motionReduced,
                                        onAskOracle = vm::askOracle,
                                        onRecordExperiment = vm::recordSecretExperiment,
                                        onDeleteLog = vm::deleteSecretLog,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.USER_PROFILE -> UserProfileScreen(
                                        profile = profile,
                                        publicUsername = connectProfile.username,
                                        photoUrl = photoUrl,
                                        completedTasks = tasks.count { it.done },
                                        vaultCount = vaultItems.size,
                                        creativeCount = creativeEntries.size,
                                        mediaCount = mediaItems.size,
                                        secretLogCount = secretLogs.size,
                                        usernameAvailability = connectUsernameAvailability,
                                        onCheckUsername = connectVm::checkUsernameAvailability,
                                        onSaveUsername = { newUsername -> connectVm.updateUsernameOnly(newUsername) },
                                        onSaveProfile = { name, codename, bio, pUrl, bUrl, bOff, bZoom ->
                                            vm.updateProfileDetails(name, codename, bio, pUrl, bUrl, bOff, bZoom)
                                        },
                                        onSignOut = performSignOut,
                                        onBack = {
                                            connectVm.resetUsernameAvailability()
                                            selectModule(AdiModule.DASHBOARD)
                                        }
                                    )
                                    AdiModule.SYSTEM_SETTINGS -> SystemSettingsScreen(
                                        profile = profile,
                                        currentUserId = userId,
                                        databaseId = vm.databaseId,
                                        sessions = sessions,
                                        currentDeviceId = vm.currentDeviceId,
                                        onSelectAccent = vm::setThemeAccent,
                                        onToggleSound = vm::setSoundEnabled,
                                        onToggleMotion = vm::setMotionReduced,
                                        onTestSound = vm::playSuccess,
                                        onClearNotifications = { vm.clearAllNotifications(notifications) },
                                        onRevokeSession = vm::revokeSession,
                                        onRevokeOtherSessions = { vm.revokeOtherSessions(sessions) },
                                        onCheckUpdates = runManualUpdateCheck,
                                        checkingUpdates = checkingUpdates,
                                        onOpenHiddenAdmin = { showHiddenAdminAuthGate = true },
                                        onSignOut = performSignOut,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.CONNECT -> AdiConnectScreen(
                                        myProfile = connectProfile,
                                        currentUserId = userId,
                                        roomsState = connectRoomsState,
                                        publicRoomsState = connectPublicRoomsState,
                                        friends = connectFriends,
                                        friendRequests = connectFriendRequests,
                                        selectedRoomId = connectSelectedRoomId,
                                        messagesState = connectMessagesState,
                                        typingUsers = connectTypingUsers,
                                        blockedUsers = connectBlockedUsers,
                                        statuses = connectStatuses,
                                        activeCalls = connectActiveCalls,
                                        unreadRoomIds = connectUnreadRoomIds,
                                        mutedRoomIds = connectMutedRoomIds,
                                        contactAliases = connectContactAliases,
                                        activePeerProfile = connectActivePeerProfile,
                                        onSetContactAlias = connectVm::setContactAlias,
                                        roomThemeVersion = connectThemeVersion,
                                        getRoomTheme = connectVm::getRoomTheme,
                                        searchResult = connectSearchResult,
                                        searching = connectSearching,
                                        searchError = connectSearchError,
                                        usernameAvailability = connectUsernameAvailability,
                                        viewedProfileState = connectViewedProfileState,
                                        pendingInviteCode = pendingInviteCode,
                                        busy = connectBusy,
                                        voiceRecorder = connectVm.voiceRecorder,
                                        voicePlayer = connectVm.voicePlayer,
                                        voicePlaybackState = connectVoicePlayback,
                                        mediaUploadStatus = connectMediaUploadStatus,
                                        failedMediaUpload = connectFailedMediaUpload,
                                        largeMediaPrompt = connectLargeMediaPrompt,
                                        onRetryFailedMediaUpload = connectVm::retryFailedMediaUpload,
                                        onDismissFailedMediaUpload = connectVm::dismissFailedMediaUpload,
                                        onDismissLargeMediaPrompt = connectVm::dismissLargeMediaPrompt,
                                        onConsumePendingInvite = onConsumeInviteCode,
                                        onOpenRoom = connectVm::openRoom,
                                        onCloseRoom = connectVm::closeRoom,
                                        onStartCall = { room -> connectVm.startCall(room, isVideo = false) },
                                        onStartVideoCall = { room -> connectVm.startCall(room, isVideo = true) },
                                        onJoinGroupCall = connectVm::joinGroupCall,
                                        onRedeemInvite = { code, onDone ->
                                            connectVm.redeemInvite(code) { onDone() }
                                        },
                                        onCreateGroupOrPublic = { title, photo, isPublic, onDone ->
                                            connectVm.createGroupOrPublicRoom(title, photo, isPublic) { onDone() }
                                        },
                                        onJoinPublicRoom = connectVm::joinPublicRoom,
                                        onAddFriendToGroup = connectVm::addFriendToGroup,
                                        onUpdateGroupPhoto = connectVm::updateGroupPhoto,
                                        onUpdateProfile = { name, username, bio, status, photo, banner, offsetY, zoom, onDone ->
                                            connectVm.updateProfileDetails(name, username, bio, status, photo, banner, offsetY, zoom, onDone)
                                        },
                                        onUpdatePrivacyAndNotifications = connectVm::updatePrivacyAndNotifications,
                                        onCreateStatus = connectVm::createStatus,
                                        onCreateMediaStatus = connectVm::createMediaStatus,
                                        onReplyToStatus = connectVm::replyToStatus,
                                        onMarkStatusViewed = connectVm::markStatusViewed,
                                        onDeleteStatus = connectVm::deleteStatus,
                                        onSearchUsername = connectVm::searchUsername,
                                        onClearUsernameSearch = connectVm::clearUsernameSearch,
                                        onCheckUsernameAvailability = connectVm::checkUsernameAvailability,
                                        onResetUsernameAvailability = connectVm::resetUsernameAvailability,
                                        onHandleQrPayload = connectVm::handleQrPayload,
                                        onOpenUserProfile = connectVm::openUserProfile,
                                        onCloseUserProfile = connectVm::closeUserProfile,
                                        onOpenChatWithProfile = connectVm::openChatWithProfile,
                                        onOpenSavedMessages = connectVm::openSavedMessages,
                                        onSendFriendRequest = connectVm::sendFriendRequest,
                                        onAcceptFriendRequest = connectVm::acceptFriendRequest,
                                        onDeclineOrCancelRequest = connectVm::declineOrCancelFriendRequest,
                                        onRemoveFriend = connectVm::removeFriend,
                                        onOpenChatWithFriend = connectVm::openChatWithFriend,
                                        onSendMessage = connectVm::sendMessage,
                                        onSendSticker = connectVm::sendSticker,
                                        onSendVoiceClip = connectVm::sendVoiceClip,
                                        onSendImage = connectVm::sendImageMessage,
                                        onSendVideo = connectVm::sendVideoMessage,
                                        onSendFile = connectVm::sendFileMessage,
                                        onSendDirectLinkCard = connectVm::sendDirectLinkCard,
                                        onLoadMediaFile = connectVm::loadMediaFile,
                                        onForwardMessages = connectVm::forwardMessages,
                                        onTogglePlayVoice = connectVm::togglePlayVoiceMessage,
                                        onCycleVoiceSpeed = { connectVm.cycleVoiceSpeed() },
                                        getVideoPositionMs = connectVm::getVideoPositionMs,
                                        setVideoPositionMs = connectVm::setVideoPositionMs,
                                        onEditMessage = connectVm::editMessage,
                                        onPinMessage = connectVm::pinMessage,
                                        onUnpinMessage = connectVm::unpinMessage,
                                        onToggleReaction = connectVm::toggleReaction,
                                        onDeleteMessageForMe = connectVm::deleteMessageForMe,
                                        onDeleteMessageForEveryone = connectVm::deleteMessageForEveryone,
                                        onDeleteMessagesForMe = connectVm::deleteMultipleMessagesForMe,
                                        onDeleteMessagesForEveryone = connectVm::deleteMultipleMessagesForEveryone,
                                        onTypingChanged = connectVm::updateTyping,
                                        onToggleMute = connectVm::toggleRoomMute,
                                        onSaveWallpaper = connectVm::saveRoomWallpaper,
                                        onUpdateWallpaperDim = connectVm::updateRoomDimOnly,
                                        onResetWallpaper = connectVm::clearRoomWallpaper,
                                        onReportMessage = connectVm::reportMessage,
                                        onBlockUser = connectVm::blockUser,
                                        onUnblockUser = connectVm::unblockUser,
                                        onUpdateGroupTitle = connectVm::updateGroupTitle,
                                        onRegenerateInvite = connectVm::regenerateGroupInvite,
                                        onToggleAdmin = connectVm::toggleAdmin,
                                        onRemoveMember = connectVm::removeMember,
                                        onLeaveGroup = connectVm::leaveGroup,
                                        onDeleteRoom = connectVm::deleteRoom,
                                        onBack = {
                                            connectVm.closeRoom()
                                            selectModule(AdiModule.DASHBOARD)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Global WebRTC Call Overlay (Incoming / Active / Group Calls)
                if (connectIncomingCall != null || connectActiveCallState != null) {
                    ConnectCallOverlay(
                        incomingCall = connectIncomingCall,
                        activeCallState = connectActiveCallState,
                        currentUserId = userId,
                        onAnswer = connectVm::answerCall,
                        onDecline = connectVm::declineCall,
                        onToggleMute = connectVm::toggleCallMute,
                        onToggleSpeaker = connectVm::toggleCallSpeaker,
                        onToggleVideo = connectVm::toggleCallVideo,
                        onSwitchCamera = connectVm::switchCallCamera,
                        onEndCall = connectVm::leaveOrEndCall
                    )
                }

                // Firebase Remote Maintenance Overlay (hidden 10-tap escape hatch keeps admin unblocked)
                val activeRemote = remoteUpdateConfig
                if (activeRemote?.maintenance == true && !showAdminUpdatePanel && !showHiddenAdminAuthGate) {
                    MaintenanceScreen(
                        message = activeRemote.message,
                        onRetry = refreshRemoteConfig,
                        onHiddenAdminTrigger = { showHiddenAdminAuthGate = true }
                    )
                } else if (activeRemote != null && activeRemote.hasNewerVersion(BuildConfig.VERSION_CODE) &&
                    (!remoteUpdateDismissed || activeRemote.forceUpdate) &&
                    !showAdminUpdatePanel && !showHiddenAdminAuthGate
                ) {
                    RemoteUpdateDialog(
                        config = activeRemote,
                        isPreview = false,
                        onDismiss = {
                            if (!activeRemote.forceUpdate) {
                                remoteUpdateDismissed = true
                            }
                        }
                    )
                }

                if (showHiddenAdminAuthGate) {
                    AdminAuthGateDialog(
                        repository = remoteUpdateRepo,
                        onAuthenticatedAdmin = {
                            showHiddenAdminAuthGate = false
                            showAdminUpdatePanel = true
                        },
                        onDismiss = { showHiddenAdminAuthGate = false }
                    )
                }

                if (showAdminUpdatePanel) {
                    AdminUpdatePanelDialog(
                        repository = remoteUpdateRepo,
                        initialConfig = remoteUpdateConfig,
                        onPublished = { updated ->
                            remoteUpdateConfig = updated
                            remoteUpdateDismissed = false
                            showAdminUpdatePanel = false
                        },
                        onDismiss = { showAdminUpdatePanel = false }
                    )
                }
            }
        }
    }
}
