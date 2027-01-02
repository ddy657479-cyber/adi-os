package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AdiFirebaseProvider
import com.example.core.AdiMessagingKeepAliveService
import com.example.core.AdiOneSignalManager
import com.example.core.ConnectLocalStore
import com.example.core.ConnectNotificationHelper
import com.example.core.adiSignOut
import com.example.core.configureAppCheck
import com.example.data.AdiModule
import com.example.data.AdiRepository
import com.example.data.ConnectCallRepository
import com.example.data.ConnectRepository
import com.example.data.ConnectRoomType
import com.example.data.ConnectSocialRepository
import com.example.data.FriendRequestStatus
import com.example.data.ThemeAccent
import com.example.data.UiState
import com.example.data.UserLimitReachedException
import com.example.data.VaultCategory
import com.example.ui.components.AboutAppDialog
import com.example.ui.components.AdiAmbientBackground
import com.example.ui.components.AdiBottomDock
import com.example.ui.components.AdiSideDrawerContent
import com.example.ui.components.AdiThemedSnackbarHost
import com.example.ui.components.AdiTopBannerOverlay
import com.example.ui.components.AppLockPinOverlay
import com.example.ui.components.ContactUsDialog
import com.example.ui.components.HelpFaqDialog
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.components.SetAppLockPinDialog
import com.example.ui.components.UpdateDialog
import com.example.ui.components.adiDockItems
import com.example.update.RemoteUpdateConfig
import com.example.update.RemoteUpdateRepository
import com.example.update.UpdateManager
import com.example.update.UpdateUiState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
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
import com.example.ui.screens.MandatoryUsernameScreen
import com.example.ui.screens.MediaCenterScreen
import com.example.ui.screens.PersonalSpaceScreen
import com.example.ui.screens.RemoteUpdateDialog
import com.example.ui.screens.SecretLabScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SystemSettingsScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.screens.UserProfilePage
import com.example.ui.theme.AdiOsTheme
import com.example.viewmodel.AdiConnectViewModel
import com.example.viewmodel.AdiOsViewModel
import com.example.data.AdminModerationRepository
import com.example.data.AdminRepository
import com.example.data.AppFeature
import com.example.data.AppFeaturesConfig
import com.example.data.AppLimitsConfig
import com.example.data.DailyUsage
import com.example.data.RemoteThemeConfig
import com.example.data.SystemStatsConfig
import com.example.data.UsageKind
import com.example.data.UserRestrictions
import com.example.data.UserRole
import com.example.data.isFeatureEnabledForUser
import com.example.ui.components.AdiTopBanner
import com.example.ui.components.DailyUsagePill
import com.example.ui.components.FeatureDisabledScreen
import com.example.ui.screens.admin.AdminPanelScreen
import com.example.ui.screens.admin.ReportSubmissionDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    private val pendingOpenRoomId = mutableStateOf<String?>(null)
    private val pendingInviteCode = mutableStateOf<String?>(null)
    private val pendingAnswerCallId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure App Check with launch intent before UI, ViewModels, or Firebase calls
        runCatching { configureAppCheck(this, intent) }
        runCatching { ConnectNotificationHelper.ensureChannel(this) }
        runCatching { handleIncomingIntent(intent) }

        // Load persisted theme mode synchronously before first Compose frame
        val initialThemeAccent = runCatching {
            ConnectLocalStore(applicationContext).getSavedThemeAccent()
        }.getOrDefault(ThemeAccent.EMERALD)

        runCatching { enableEdgeToEdge() }

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AdiOsRoot(
                    initialThemeAccent = initialThemeAccent,
                    pendingOpenRoomId = pendingOpenRoomId.value,
                    pendingInviteCode = pendingInviteCode.value,
                    pendingAnswerCallId = pendingAnswerCallId.value,
                    onConsumeOpenRoom = { pendingOpenRoomId.value = null },
                    onConsumeInviteCode = { pendingInviteCode.value = null },
                    onConsumeAnswerCall = { pendingAnswerCallId.value = null }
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
        runCatching {
            val roomId = intent.getStringExtra(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID)
                ?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra("roomId")
            if (!roomId.isNullOrBlank()) {
                pendingOpenRoomId.value = roomId
            }
            val answerCallId = intent.getStringExtra(ConnectNotificationHelper.EXTRA_ANSWER_CALL_ID)
                ?.takeIf { it.isNotBlank() }
            if (!answerCallId.isNullOrBlank()) {
                pendingAnswerCallId.value = answerCallId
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
        }.onFailure { err ->
            android.util.Log.w("MainActivity", "Failed to parse incoming intent: ${err.message}")
        }
    }
}

@Composable
private fun AdiOsRoot(
    initialThemeAccent: ThemeAccent,
    pendingOpenRoomId: String?,
    pendingInviteCode: String?,
    pendingAnswerCallId: String?,
    onConsumeOpenRoom: () -> Unit,
    onConsumeInviteCode: () -> Unit,
    onConsumeAnswerCall: () -> Unit
) {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull()) }
    val rootContext = LocalContext.current
    val rootStore = remember(rootContext) { ConnectLocalStore(rootContext.applicationContext) }
    var authRejectionMessage by remember { mutableStateOf<String?>(null) }
    var savedThemeAccent by remember { mutableStateOf(initialThemeAccent) }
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
        runCatching { Firebase.auth.addAuthStateListener(listener) }
        onDispose { runCatching { Firebase.auth.removeAuthStateListener(listener) } }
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

    Box(modifier = Modifier.fillMaxSize()) {
        if (showSplash && !isMandatoryUpdateBlocking) {
            AdiOsTheme(accent = savedThemeAccent) {
                SplashScreen(onFinished = { showSplash = false })
            }
        } else {
            val user = currentUser
            if (user == null) {
                AdiOsTheme(accent = savedThemeAccent) {
                    AuthScreen(
                        initialError = authRejectionMessage,
                        onClearInitialError = { authRejectionMessage = null },
                        onAuthSuccess = {
                            authRejectionMessage = null
                            currentUser = Firebase.auth.currentUser
                        }
                    )
                }
            } else {
                key(user.uid) {
                    val gateContext = LocalContext.current
                    val gateCredentialManager = remember(gateContext) { CredentialManager.create(gateContext) }
                    val gateScope = rememberCoroutineScope()
                    val isCachedReady = remember(user.uid) { rootStore.isProfileReady(user.uid) }
                    val isLikelyNewSignup = remember(user.uid, isCachedReady) {
                        if (isCachedReady) return@remember false
                        val meta = user.metadata ?: return@remember false
                        val created = meta.creationTimestamp
                        val signedIn = meta.lastSignInTimestamp
                        created > 0L && (signedIn - created) in 0L..120_000L
                    }
                    var gateReady by remember(user.uid) { mutableStateOf(!isLikelyNewSignup) }
                    var gateError by remember(user.uid) { mutableStateOf<String?>(null) }
                    var gateAttempt by remember(user.uid) { mutableIntStateOf(0) }

                    LaunchedEffect(user.uid, gateAttempt) {
                        gateError = null
                        val dbId = gateContext.getString(R.string.firestore_database_id)
                        val db = AdiFirebaseProvider.getFirestore(dbId)
                        val repo = AdiRepository(db)
                        val result = if (isLikelyNewSignup && !gateReady) {
                            withTimeoutOrNull(5_000L) {
                                repo.ensureProfileInitialized(
                                    userId = user.uid,
                                    defaultDisplayName = user.displayName ?: "مستكشف ADI"
                                )
                            }
                        } else {
                            // Returning user: verify silently in background without blocking app open
                            runCatching {
                                repo.ensureProfileInitialized(
                                    userId = user.uid,
                                    defaultDisplayName = user.displayName ?: "مستكشف ADI"
                                )
                            }.getOrNull()
                        }
                        if (result == null) {
                            // Timed out (5s) or non-blocking background skip: always open the app smoothly
                            gateReady = true
                        } else {
                            result.onSuccess {
                                rootStore.setProfileReady(user.uid, true)
                                gateReady = true
                            }.onFailure { err ->
                                if (err is UserLimitReachedException) {
                                    val rejectMsg = "تم الوصول للحد الأقصى للمستخدمين — لا يمكن تسجيل حساب جديد حالياً."
                                    withContext(NonCancellable) {
                                        runCatching { Firebase.auth.currentUser?.delete()?.await() }
                                        runCatching { gateCredentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                                        Firebase.auth.signOut()
                                    }
                                    authRejectionMessage = rejectMsg
                                    AdiTopBanner.show("تم الوصول للحد الأقصى للمستخدمين", isError = true, force = true)
                                    currentUser = null
                                } else {
                                    // Never keep returning users stuck behind an error gate
                                    if (!isLikelyNewSignup) {
                                        gateReady = true
                                    } else {
                                        gateError = err.localizedMessage ?: "تعذر التحقق من تسجيل الحساب."
                                    }
                                }
                            }
                        }
                    }

                    if (gateReady) {
                        AdiAuthenticatedShell(
                            userId = user.uid,
                            displayName = user.displayName ?: "مستكشف ADI",
                            email = user.email,
                            photoUrl = user.photoUrl?.toString(),
                            localStore = rootStore,
                            activeAccent = savedThemeAccent,
                            onAccentChanged = { next ->
                                savedThemeAccent = next
                                rootStore.setSavedThemeAccent(next)
                            },
                            pendingOpenRoomId = pendingOpenRoomId,
                            pendingInviteCode = pendingInviteCode,
                            pendingAnswerCallId = pendingAnswerCallId,
                            onConsumeOpenRoom = onConsumeOpenRoom,
                            onConsumeInviteCode = onConsumeInviteCode,
                            onConsumeAnswerCall = onConsumeAnswerCall,
                            checkingUpdates = checkingUpdates,
                            onCheckUpdatesManually = { onStatus ->
                                updateManager.checkManually(updateScope, onStatus)
                            }
                        )
                    } else {
                        AdiOsTheme(accent = savedThemeAccent) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (gateError == null) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = "جاري تجهيز حسابك...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = gateError.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center
                                        )
                                        Button(onClick = { gateAttempt += 1 }) {
                                            Text("إعادة المحاولة")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                adiSignOut(gateCredentialManager, gateScope) {
                                                    currentUser = null
                                                }
                                            }
                                        ) {
                                            Text("تسجيل الخروج")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (updateUiState !is UpdateUiState.Idle && updateUiState !is UpdateUiState.Checking) {
            AdiOsTheme(accent = savedThemeAccent) {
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

        AdiOsTheme(accent = savedThemeAccent) {
            AdiTopBannerOverlay(
                modifier = Modifier.align(Alignment.TopCenter)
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
    localStore: ConnectLocalStore,
    activeAccent: ThemeAccent,
    onAccentChanged: (ThemeAccent) -> Unit,
    pendingOpenRoomId: String?,
    pendingInviteCode: String?,
    pendingAnswerCallId: String?,
    onConsumeOpenRoom: () -> Unit,
    onConsumeInviteCode: () -> Unit,
    onConsumeAnswerCall: () -> Unit,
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
    val connectProfileLoaded by connectVm.profileLoaded.collectAsStateWithLifecycle()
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
    val connectInAppNotificationsEnabled by connectVm.inAppNotificationsEnabled.collectAsStateWithLifecycle()
    val connectKeepAliveServiceEnabled by connectVm.keepAliveServiceEnabled.collectAsStateWithLifecycle()
    val connectFriendActionBusyUids by connectVm.friendActionBusyUids.collectAsStateWithLifecycle()
    val connectContactAliases by connectVm.contactAliases.collectAsStateWithLifecycle()
    val connectActivePeerProfile by connectVm.activePeerProfile.collectAsStateWithLifecycle()
    val connectVerifiedPeerUids by connectVm.verifiedPeerUids.collectAsStateWithLifecycle()
    val connectOnlinePeerUids by connectVm.onlinePeerUids.collectAsStateWithLifecycle()
    val connectThemeVersion by connectVm.roomThemeVersion.collectAsStateWithLifecycle()
    val connectSearchResult by connectVm.searchResult.collectAsStateWithLifecycle()
    val connectSearching by connectVm.searching.collectAsStateWithLifecycle()
    val connectSearchError by connectVm.searchError.collectAsStateWithLifecycle()
    val connectUsernameAvailability by connectVm.usernameAvailability.collectAsStateWithLifecycle()
    val connectViewedProfileState by connectVm.viewedProfileState.collectAsStateWithLifecycle()
    val connectViewedFriendsState by connectVm.viewedFriendsState.collectAsStateWithLifecycle()
    val connectViewedFriendshipState by connectVm.viewedFriendshipState.collectAsStateWithLifecycle()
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

    val squadRepo = remember(context) {
        val dbId = context.getString(R.string.firestore_database_id)
        com.example.data.SquadRepository(AdiFirebaseProvider.getFirestore(dbId))
    }
    val pinnedRoomsRepo = remember(context) {
        val dbId = context.getString(R.string.firestore_database_id)
        com.example.data.PinnedRoomsRepository(AdiFirebaseProvider.getFirestore(dbId))
    }
    val pinnedRoomIds by remember(pinnedRoomsRepo, userId) {
        pinnedRoomsRepo.observePinnedRoomIds(userId)
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val mySquad by remember(squadRepo, userId) {
        squadRepo.observeSquad(userId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSquadGroup = remember(connectRooms, userId) {
        connectRooms.firstOrNull { it.squad && userId in it.memberUids }
    }
    LaunchedEffect(activeSquadGroup?.id, activeSquadGroup?.memberUids, activeSquadGroup?.memberProfiles) {
        val group = activeSquadGroup ?: return@LaunchedEffect
        val membersToSync = group.memberUids
            .filter { it.isNotBlank() && it != userId }
            .map { uid ->
                val info = group.memberInfo(uid)
                com.example.data.SquadMember(
                    memberUid = uid,
                    name = info.displayName.ifBlank { "لاعب" },
                    photoUrl = info.photoUrl,
                    avatarEmoji = "🎮"
                )
            }
        if (membersToSync.isNotEmpty()) {
            squadRepo.syncSquadFromMembers(userId, membersToSync)
        }
    }
    val selectedDmPeerUid = remember(connectRooms, connectSelectedRoomId, userId) {
        val room = connectSelectedRoomId?.let { id -> connectRooms.firstOrNull { it.id == id } }
        room?.takeIf { !it.isSelfChat(userId) && ConnectRoomType.fromRaw(it.roomType) == ConnectRoomType.DIRECT }
            ?.peerUid(userId)
    }
    val peerSquad by remember(squadRepo, selectedDmPeerUid) {
        if (!selectedDmPeerUid.isNullOrBlank()) squadRepo.observeSquad(selectedDmPeerUid)
        else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    var squadBusy by remember { mutableStateOf(false) }

    val motionReduced = profile?.motionReduced ?: false

    var currentModule by remember { mutableStateOf(AdiModule.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var profileStartInEdit by remember { mutableStateOf(false) }
    var settingsInitialSection by remember { mutableStateOf<String?>(null) }
    var appLockEnabled by remember { mutableStateOf(localStore.isAppLockEnabled()) }
    var isAppUnlocked by remember { mutableStateOf(!localStore.isAppLockEnabled()) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showFaqDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var lastDarkTheme by remember {
        mutableStateOf(if (activeAccent.isLight) ThemeAccent.EMERALD else activeAccent)
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || ConnectNotificationHelper.hasNotificationPermission(context)) {
            scope.launch {
                AdiOneSignalManager.loginAndSync(context, userId, vm.databaseId)
            }
        }
    }

    val adminDb = remember(vm.databaseId) { AdiFirebaseProvider.getFirestore(vm.databaseId) }
    val adminRepo = remember(adminDb) { AdminRepository(adminDb) }
    val moderationRepo = remember(adminDb, adminRepo) { AdminModerationRepository(adminDb, adminRepo) }
    var userRole by remember { mutableStateOf(UserRole.resolve(email, null)) }
    val featuresConfig by adminRepo.observeFeaturesConfig().collectAsStateWithLifecycle(initialValue = AppFeaturesConfig())
    val userRestrictions by adminRepo.observeUserRestrictions(userId).collectAsStateWithLifecycle(initialValue = UserRestrictions())
    val limitsConfig by adminRepo.observeLimitsConfig().collectAsStateWithLifecycle(initialValue = AppLimitsConfig())
    val statsConfig by adminRepo.observeSystemStats().collectAsStateWithLifecycle(initialValue = SystemStatsConfig())
    val remoteThemeConfig by adminRepo.observeRemoteThemeConfig().collectAsStateWithLifecycle(initialValue = RemoteThemeConfig())
    val todayUsage by adminRepo.observeTodayUsage(userId).collectAsStateWithLifecycle(initialValue = DailyUsage())

    var pendingReportTarget by remember {
        mutableStateOf<Triple<String, String, Pair<String, Pair<String, String>>>?>(null)
    } // againstUid, againstName, roomId to (msgId to msgPreview)
    var submittingReport by remember { mutableStateOf(false) }

    val isCurrentUserBanned = profile?.isBanned == true || connectProfile.isBanned
    val isCurrentUserMuted = profile?.isMuted == true || connectProfile.isMuted
    val isCurrentUserVip = profile?.isVip == true || connectProfile.isVip
    val canUseFeature: (AppFeature) -> Boolean = { f ->
        isFeatureEnabledForUser(f, featuresConfig, userRestrictions, userRole)
    }
    val notifyFeatureDisabled: () -> Unit = {
        AdiTopBanner.show("هذه الميزة معطلة مؤقتاً", isError = true)
    }
    val checkSendAllowed: (UsageKind) -> Boolean = { kind ->
        when {
            isCurrentUserBanned -> {
                AdiTopBanner.show("حسابك محظور من إرسال الرسائل. يمكنك إرسال بلاغ للإدارة فقط.", isError = true)
                false
            }
            isCurrentUserMuted -> {
                AdiTopBanner.show("حسابك مكتوم مؤقتاً من الإرسال.", isError = true)
                false
            }
            !todayUsage.canConsume(kind, limitsConfig, isCurrentUserVip) -> {
                val cap = limitsConfig.limitFor(kind, isCurrentUserVip)
                AdiTopBanner.show("وصلت إلى الحد اليومي لـ${kind.labelAr} ($cap).", isError = true)
                false
            }
            else -> true
        }
    }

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

    LaunchedEffect(userId, email) {
        if (!email.isNullOrBlank()) {
            localStore.setLastUsedEmail(email)
        }
        userRole = adminRepo.resolveAndSyncUserRole()
        remoteUpdateConfig = remoteUpdateRepo.fetchUpdateConfig()
        AdiOneSignalManager.loginAndSync(context, userId, vm.databaseId)
        if (localStore.getKeepAliveServiceEnabled()) {
            AdiMessagingKeepAliveService.start(context)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ConnectNotificationHelper.hasNotificationPermission(context)
        ) {
            runCatching { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    LaunchedEffect(remoteThemeConfig.defaultTheme) {
        if (!localStore.hasSavedThemeAccent() && remoteThemeConfig.defaultTheme.isNotBlank() && profile == null) {
            onAccentChanged(remoteThemeConfig.resolvedAccent())
        }
    }

    val oneSignalOpenRoomId by AdiOneSignalManager.pendingOpenRoomId.collectAsStateWithLifecycle()
    LaunchedEffect(oneSignalOpenRoomId) {
        val targetRoom = oneSignalOpenRoomId
        if (!targetRoom.isNullOrBlank()) {
            currentModule = AdiModule.CONNECT
            connectVm.openRoom(targetRoom)
            AdiOneSignalManager.consumePendingOpenRoom()
        }
    }

    val selectThemeAccent: (ThemeAccent) -> Unit = { next ->
        if (!next.isLight) lastDarkTheme = next
        onAccentChanged(next)
        vm.setThemeAccent(next)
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

    LaunchedEffect(pendingAnswerCallId) {
        if (!pendingAnswerCallId.isNullOrBlank()) {
            connectVm.answerCallById(pendingAnswerCallId)
            onConsumeAnswerCall()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, connectVm, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    ConnectNotificationHelper.isAppInForeground = true
                    connectVm.setPresence(true)
                    if (localStore.getKeepAliveServiceEnabled()) {
                        AdiMessagingKeepAliveService.start(context)
                    }
                    scope.launch {
                        AdiOneSignalManager.loginAndSync(context, userId, vm.databaseId)
                    }
                    runCatching {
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
                }
                Lifecycle.Event.ON_STOP -> {
                    ConnectNotificationHelper.isAppInForeground = false
                    connectVm.setPresence(false)
                    if (localStore.isAppLockEnabled()) {
                        isAppUnlocked = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep foreground presence heartbeat fresh so green dot only shows for actively open users
    LaunchedEffect(lifecycleOwner, connectVm) {
        while (true) {
            kotlinx.coroutines.delay(90_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                connectVm.setPresence(true)
            }
        }
    }

    LaunchedEffect(sessionRevoked) {
        if (sessionRevoked) {
            vm.soundEngine.stopAmbient()
            AdiMessagingKeepAliveService.stop(context)
            withContext(NonCancellable) {
                withTimeoutOrNull(2500L) {
                    AdiOneSignalManager.logoutAndRemove(context, userId, vm.databaseId)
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
        AdiMessagingKeepAliveService.stop(context)
        scope.launch {
            withContext(NonCancellable) {
                withTimeoutOrNull(2500L) {
                    AdiOneSignalManager.logoutAndRemove(context, userId, vm.databaseId)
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

    val openDrawer: () -> Unit = {
        scope.launch { drawerState.open() }
    }
    val closeDrawerThen: (() -> Unit) -> Unit = { action ->
        scope.launch {
            drawerState.close()
            action()
        }
    }
    val needsMandatoryUsername = connectProfileLoaded && connectProfile.username.isBlank()
    val showAppLockOverlay = appLockEnabled && !isAppUnlocked

    AdiOsTheme(accent = activeAccent) {
        AdiAmbientBackground(motionReduced = motionReduced) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 840.dp
                val isConnectFullScreen = currentModule == AdiModule.CONNECT

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = !isConnectFullScreen && !showAppLockOverlay && !needsMandatoryUsername,
                    drawerContent = {
                        AdiSideDrawerContent(
                            displayName = profile?.displayName?.ifBlank { displayName } ?: displayName,
                            username = connectProfile.username,
                            codename = profile?.codename ?: "ADI-USER",
                            photoUrl = profile?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl.orEmpty(),
                            activeTheme = activeAccent,
                            appLockEnabled = appLockEnabled,
                            userRole = userRole,
                            isVerified = profile?.isVerified == true || connectProfile.isVerified,
                            onOpenAdminPanel = {
                                closeDrawerThen { selectModule(AdiModule.ADMIN_PANEL) }
                            },
                            onEditProfile = {
                                closeDrawerThen {
                                    profileStartInEdit = true
                                    selectModule(AdiModule.USER_PROFILE)
                                }
                            },
                            onOpenDevices = {
                                closeDrawerThen {
                                    settingsInitialSection = "devices"
                                    selectModule(AdiModule.SYSTEM_SETTINGS)
                                }
                            },
                            onOpenPrivacySettings = {
                                closeDrawerThen {
                                    settingsInitialSection = "privacy"
                                    selectModule(AdiModule.SYSTEM_SETTINGS)
                                }
                            },
                            onOpenNotificationSettings = {
                                closeDrawerThen {
                                    settingsInitialSection = "notifications"
                                    selectModule(AdiModule.SYSTEM_SETTINGS)
                                }
                            },
                            onOpenSettings = {
                                closeDrawerThen {
                                    settingsInitialSection = null
                                    selectModule(AdiModule.SYSTEM_SETTINGS)
                                }
                            },
                            onToggleLightDark = { enableLight ->
                                selectThemeAccent(if (enableLight) ThemeAccent.AURORA else lastDarkTheme)
                            },
                            onOpenAppLock = {
                                closeDrawerThen { showSetPinDialog = true }
                            },
                            onOpenFaq = {
                                closeDrawerThen { showFaqDialog = true }
                            },
                            onOpenContact = {
                                closeDrawerThen { showContactDialog = true }
                            },
                            onOpenPrivacyPolicy = {
                                closeDrawerThen { showPrivacyPolicyDialog = true }
                            },
                            onOpenAbout = {
                                closeDrawerThen { showAboutDialog = true }
                            },
                            onSignOut = {
                                closeDrawerThen { performSignOut() }
                            }
                        )
                    }
                ) {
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
                            currentModule == AdiModule.USER_PROFILE && !isWide ->
                                WindowInsets.safeDrawing.exclude(WindowInsets.statusBars).exclude(WindowInsets.navigationBars).exclude(WindowInsets.ime)
                            currentModule == AdiModule.USER_PROFILE ->
                                WindowInsets.safeDrawing.exclude(WindowInsets.statusBars)
                            !isWide -> WindowInsets.safeDrawing.exclude(WindowInsets.navigationBars).exclude(WindowInsets.ime)
                            else -> WindowInsets.safeDrawing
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
                                        onRunHealthPing = vm::runSystemHealthPing,
                                        onOpenDrawer = openDrawer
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
                                    AdiModule.DIGITAL_VAULT -> if (canUseFeature(AppFeature.VAULT)) {
                                        DigitalVaultScreen(
                                            items = vaultItems,
                                            onSaveItem = vm::saveVaultItem,
                                            onTogglePin = vm::toggleVaultPin,
                                            onDeleteItem = vm::deleteVaultItem,
                                            onBack = { selectModule(AdiModule.DASHBOARD) }
                                        )
                                    } else {
                                        FeatureDisabledScreen("الخزنة الرقمية", onBack = { selectModule(AdiModule.DASHBOARD) })
                                    }
                                    AdiModule.CREATIVE_LAB -> if (canUseFeature(AppFeature.CREATIVE)) {
                                        CreativeLabScreen(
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
                                    } else {
                                        FeatureDisabledScreen("مختبر الإبداع", onBack = { selectModule(AdiModule.DASHBOARD) })
                                    }
                                    AdiModule.MEDIA_CENTER -> MediaCenterScreen(
                                        mediaItems = mediaItems,
                                        activeAmbient = activeAmbient,
                                        onToggleAmbient = vm::toggleAmbient,
                                        onAddMedia = vm::addMediaItem,
                                        onUpdateMedia = vm::updateMediaItem,
                                        onDeleteMedia = vm::deleteMediaItem,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.SECRET_LAB -> if (canUseFeature(AppFeature.LAB)) {
                                        SecretLabScreen(
                                            oracleState = oracleAiState,
                                            logs = secretLogs,
                                            motionReduced = motionReduced,
                                            onAskOracle = vm::askOracle,
                                            onRecordExperiment = vm::recordSecretExperiment,
                                            onDeleteLog = vm::deleteSecretLog,
                                            onBack = { selectModule(AdiModule.DASHBOARD) }
                                        )
                                    } else {
                                        FeatureDisabledScreen("المختبر السري", onBack = { selectModule(AdiModule.DASHBOARD) })
                                    }
                                    AdiModule.USER_PROFILE -> UserProfileScreen(
                                        profile = profile,
                                        publicUsername = connectProfile.username,
                                        isVerifiedOverride = connectProfile.isVerified,
                                        verifiedPeerUids = connectVerifiedPeerUids,
                                        photoUrl = photoUrl,
                                        bannerUrlOverride = connectProfile.bannerUrl,
                                        friends = connectFriends,
                                        messagesCount = connectRooms.count { !it.isSelfChat(userId) && ConnectRoomType.fromRaw(it.roomType) == ConnectRoomType.DIRECT },
                                        groupsCount = connectRooms.count { ConnectRoomType.fromRaw(it.roomType) != ConnectRoomType.DIRECT },
                                        hideFriends = connectProfile.hideFriends,
                                        showOnlineStatus = connectProfile.showOnlineStatus,
                                        onlinePeerUids = connectOnlinePeerUids,
                                        searchResult = connectSearchResult,
                                        searching = connectSearching,
                                        searchError = connectSearchError,
                                        usernameAvailability = connectUsernameAvailability,
                                        startInEditMode = profileStartInEdit,
                                        onConsumeStartInEditMode = { profileStartInEdit = false },
                                        onOpenDrawer = openDrawer,
                                        onCheckUsername = connectVm::checkUsernameAvailability,
                                        onSaveUsername = { newUsername -> connectVm.updateUsernameOnly(newUsername) },
                                        onToggleHideFriends = connectVm::setHideFriends,
                                        onUploadBanner = { uri -> connectVm.uploadProfileBanner(uri) },
                                        onSearchUsername = connectVm::searchUsername,
                                        onClearUsernameSearch = connectVm::clearUsernameSearch,
                                        onSendFriendRequest = connectVm::sendFriendRequest,
                                        onOpenFriendProfile = connectVm::openUserProfile,
                                        onOpenChatWithFriend = { friend ->
                                            currentModule = AdiModule.CONNECT
                                            connectVm.openChatWithFriend(friend)
                                        },
                                        onOpenMessages = {
                                            selectModule(AdiModule.CONNECT)
                                        },
                                        onRemoveFriend = connectVm::removeFriend,
                                        onSaveProfile = { name, codename, bio, pUrl, bUrl, bOff, bZoom, badges ->
                                            vm.updateProfileDetails(name, codename, bio, pUrl, bUrl, bOff, bZoom, badges)
                                            connectVm.updateBadges(badges)
                                        },
                                        onSwitchAccount = performSignOut,
                                        onBack = {
                                            connectVm.resetUsernameAvailability()
                                            selectModule(AdiModule.DASHBOARD)
                                        }
                                    )
                                    AdiModule.SYSTEM_SETTINGS -> SystemSettingsScreen(
                                        profile = profile,
                                        connectProfile = connectProfile,
                                        activeTheme = activeAccent,
                                        currentUserId = userId,
                                        databaseId = vm.databaseId,
                                        sessions = sessions,
                                        currentDeviceId = vm.currentDeviceId,
                                        blockedUsers = connectBlockedUsers,
                                        inAppNotificationsEnabled = connectInAppNotificationsEnabled,
                                        keepAliveServiceEnabled = connectKeepAliveServiceEnabled,
                                        appLockEnabled = appLockEnabled,
                                        initialSection = settingsInitialSection,
                                        onConsumeInitialSection = { settingsInitialSection = null },
                                        onSelectAccent = selectThemeAccent,
                                        onToggleSound = vm::setSoundEnabled,
                                        onToggleMotion = vm::setMotionReduced,
                                        onToggleInAppNotifications = connectVm::setInAppNotificationsEnabled,
                                        onToggleKeepAliveService = connectVm::setKeepAliveServiceEnabled,
                                        onToggleHideFriends = connectVm::setHideFriends,
                                        onUnblockUser = connectVm::unblockUser,
                                        onTestSound = vm::playSuccess,
                                        onUpdatePrivacyAndNotifications = connectVm::updatePrivacyAndNotifications,
                                        onSaveAppLockPin = { pin ->
                                            localStore.setAppLockPin(pin)
                                            appLockEnabled = true
                                            isAppUnlocked = true
                                            scope.launch { snackbarHostState.showSnackbar("تم تفعيل قفل التطبيق.") }
                                        },
                                        onDisableAppLock = {
                                            localStore.disableAppLock()
                                            appLockEnabled = false
                                            isAppUnlocked = true
                                            scope.launch { snackbarHostState.showSnackbar("تم إيقاف قفل التطبيق.") }
                                        },
                                        onEditProfile = {
                                            profileStartInEdit = true
                                            selectModule(AdiModule.USER_PROFILE)
                                        },
                                        onClearNotifications = { vm.clearAllNotifications(notifications) },
                                        onRevokeSession = vm::revokeSession,
                                        onRevokeOtherSessions = { vm.revokeOtherSessions(sessions) },
                                        onCheckUpdates = runManualUpdateCheck,
                                        checkingUpdates = checkingUpdates,
                                        onOpenHiddenAdmin = { showHiddenAdminAuthGate = true },
                                        onSwitchAccount = performSignOut,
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
                                        verifiedPeerUids = connectVerifiedPeerUids,
                                        onlinePeerUids = connectOnlinePeerUids,
                                        friendActionBusyUids = connectFriendActionBusyUids,
                                        viewedFriendshipState = connectViewedFriendshipState,
                                        onSetContactAlias = connectVm::setContactAlias,
                                        roomThemeVersion = connectThemeVersion,
                                        getRoomTheme = connectVm::getRoomTheme,
                                        searchResult = connectSearchResult,
                                        searching = connectSearching,
                                        searchError = connectSearchError,
                                        usernameAvailability = connectUsernameAvailability,
                                        viewedProfileState = connectViewedProfileState,
                                        viewedFriendsState = connectViewedFriendsState,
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
                                        onStartCall = { room ->
                                            if (!canUseFeature(AppFeature.CALLS)) notifyFeatureDisabled()
                                            else connectVm.startCall(room, isVideo = false)
                                        },
                                        onStartVideoCall = { room ->
                                            if (!canUseFeature(AppFeature.CALLS)) notifyFeatureDisabled()
                                            else connectVm.startCall(room, isVideo = true)
                                        },
                                        onJoinGroupCall = { call ->
                                            if (!canUseFeature(AppFeature.CALLS)) notifyFeatureDisabled()
                                            else connectVm.joinGroupCall(call)
                                        },
                                        onRedeemInvite = { code, onDone ->
                                            connectVm.redeemInvite(code) { onDone() }
                                        },
                                        onCreateGroupOrPublic = { title, photo, isPublic, onDone ->
                                            if (!canUseFeature(AppFeature.GROUPS)) notifyFeatureDisabled()
                                            else connectVm.createGroupOrPublicRoom(title, photo, isPublic) { onDone() }
                                        },
                                        onJoinPublicRoom = connectVm::joinPublicRoom,
                                        onAddFriendToGroup = connectVm::addFriendToGroup,
                                        onUpdateGroupPhoto = connectVm::updateGroupPhoto,
                                        onUpdateProfile = { name, username, bio, status, photo, banner, offsetY, zoom, onDone ->
                                            connectVm.updateProfileDetails(name, username, bio, status, photo, banner, offsetY, zoom, onDone)
                                        },
                                        onUpdatePrivacyAndNotifications = connectVm::updatePrivacyAndNotifications,
                                        onCreateStatus = { text, bg, img, vis, onDone ->
                                            if (!canUseFeature(AppFeature.STORIES)) notifyFeatureDisabled()
                                            else connectVm.createStatus(text, bg, img, vis, onDone)
                                        },
                                        onCreateMediaStatus = { text, uri, isVid, bg, vis, onProg, onDone, onErr ->
                                            if (!canUseFeature(AppFeature.STORIES)) notifyFeatureDisabled()
                                            else connectVm.createMediaStatus(text, uri, isVid, bg, vis, onProg, onDone, onErr)
                                        },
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
                                        onSendFriendRequest = { p ->
                                            if (!canUseFeature(AppFeature.FRIENDS)) notifyFeatureDisabled()
                                            else connectVm.sendFriendRequest(p)
                                        },
                                        onAcceptFriendRequest = connectVm::acceptFriendRequest,
                                        onDeclineOrCancelRequest = connectVm::declineOrCancelFriendRequest,
                                        onRemoveFriend = connectVm::removeFriend,
                                        onOpenChatWithFriend = connectVm::openChatWithFriend,
                                        onSendMessage = { room, text, replyTo, onDone ->
                                            val kind = if (ConnectRoomType.fromRaw(room.roomType) == ConnectRoomType.DIRECT) {
                                                UsageKind.MESSAGES
                                            } else {
                                                UsageKind.GROUP_MESSAGES
                                            }
                                            if (checkSendAllowed(kind)) {
                                                connectVm.sendMessage(room, text, replyTo) {
                                                    scope.launch { adminRepo.incrementDailyUsage(userId, kind) }
                                                    onDone()
                                                }
                                            }
                                        },
                                        onSendSticker = { room, sticker, replyTo ->
                                            if (checkSendAllowed(UsageKind.MESSAGES)) {
                                                connectVm.sendSticker(room, sticker, replyTo)
                                                scope.launch { adminRepo.incrementDailyUsage(userId, UsageKind.MESSAGES) }
                                            }
                                        },
                                        onSendVoiceClip = { room, clip, replyTo, onDone ->
                                            if (!canUseFeature(AppFeature.VOICE_NOTES)) notifyFeatureDisabled()
                                            else if (checkSendAllowed(UsageKind.AUDIO)) {
                                                connectVm.sendVoiceClip(room, clip, replyTo) {
                                                    scope.launch { adminRepo.incrementDailyUsage(userId, UsageKind.AUDIO) }
                                                    onDone()
                                                }
                                            }
                                        },
                                        onSendImage = { room, uri, replyTo, onDone ->
                                            if (!canUseFeature(AppFeature.MEDIA_UPLOAD)) notifyFeatureDisabled()
                                            else if (checkSendAllowed(UsageKind.IMAGES)) {
                                                connectVm.sendImageMessage(room, uri, replyTo) {
                                                    scope.launch { adminRepo.incrementDailyUsage(userId, UsageKind.IMAGES) }
                                                    onDone()
                                                }
                                            }
                                        },
                                        onSendImages = { room, uris, replyTo, onDone ->
                                            if (!canUseFeature(AppFeature.MEDIA_UPLOAD)) notifyFeatureDisabled()
                                            else if (checkSendAllowed(UsageKind.IMAGES)) {
                                                connectVm.sendImageAlbumMessage(room, uris, replyTo) {
                                                    scope.launch { adminRepo.incrementDailyUsage(userId, UsageKind.IMAGES) }
                                                    onDone()
                                                }
                                            }
                                        },
                                        onSendVideo = { room, uri, replyTo, onDone ->
                                            if (!canUseFeature(AppFeature.MEDIA_UPLOAD)) notifyFeatureDisabled()
                                            else if (checkSendAllowed(UsageKind.VIDEO)) {
                                                connectVm.sendVideoMessage(room, uri, replyTo) {
                                                    scope.launch { adminRepo.incrementDailyUsage(userId, UsageKind.VIDEO) }
                                                    onDone()
                                                }
                                            }
                                        },
                                        onSendFile = { room, uri, replyTo, onDone ->
                                            if (!canUseFeature(AppFeature.MEDIA_UPLOAD)) notifyFeatureDisabled()
                                            else if (checkSendAllowed(UsageKind.MESSAGES)) {
                                                connectVm.sendFileMessage(room, uri, replyTo) {
                                                    scope.launch { adminRepo.incrementDailyUsage(userId, UsageKind.MESSAGES) }
                                                    onDone()
                                                }
                                            }
                                        },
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
                                        onReportMessage = { roomId, msgId, reportedUid, preview, reason, details ->
                                            connectVm.reportMessage(roomId, msgId, reportedUid, preview, reason, details)
                                            pendingReportTarget = Triple(reportedUid, reportedUid.take(10), roomId to (msgId to preview))
                                        },
                                        onReportUserProfile = { p ->
                                            pendingReportTarget = Triple(p.userId, p.displayName.ifBlank { p.username }, "" to ("" to ""))
                                        },
                                        onBlockUser = connectVm::blockUser,
                                        onUnblockUser = connectVm::unblockUser,
                                        onUpdateGroupTitle = connectVm::updateGroupTitle,
                                        onRegenerateInvite = connectVm::regenerateGroupInvite,
                                        onToggleAdmin = connectVm::toggleAdmin,
                                        onRemoveMember = connectVm::removeMember,
                                        onLeaveGroup = connectVm::leaveGroup,
                                        onDeleteRoom = connectVm::deleteRoom,
                                        mySquad = mySquad,
                                        peerSquad = peerSquad,
                                        squadBusy = squadBusy,
                                        pinnedRoomIds = pinnedRoomIds,
                                        onTogglePinRoom = { roomId, pin ->
                                            scope.launch {
                                                val res = if (pin) pinnedRoomsRepo.pinRoom(userId, roomId)
                                                else pinnedRoomsRepo.unpinRoom(userId, roomId)
                                                res.onSuccess {
                                                    AdiTopBanner.show(if (pin) "تم تثبيت المحادثة في الأعلى" else "تم إلغاء التثبيت")
                                                }.onFailure { err ->
                                                    AdiTopBanner.show(err.localizedMessage ?: "تعذر تحديث التثبيت", isError = true)
                                                }
                                            }
                                        },
                                        onCreateOrOpenSquadGroup = {
                                            if (activeSquadGroup != null) {
                                                connectVm.openRoom(activeSquadGroup.id)
                                            } else if (!canUseFeature(AppFeature.GROUPS)) {
                                                notifyFeatureDisabled()
                                            } else {
                                                squadBusy = true
                                                connectVm.createOrOpenSquadGroup(mySquad) {
                                                    squadBusy = false
                                                }
                                            }
                                        },
                                        onSaveSquadSlot = { slotIndex, name, photo, emoji, memberUid, onDone ->
                                            scope.launch {
                                                squadBusy = true
                                                squadRepo.saveSlot(userId, slotIndex, name, photo, emoji, memberUid)
                                                    .onSuccess {
                                                        AdiTopBanner.show("تم حفظ الخانة ${slotIndex + 1} في السكواد")
                                                        onDone()
                                                    }
                                                    .onFailure { err ->
                                                        AdiTopBanner.show(err.localizedMessage ?: "تعذر حفظ اللاعب", isError = true)
                                                    }
                                                squadBusy = false
                                            }
                                        },
                                        onDeleteSquadSlot = { slotIndex, onDone ->
                                            scope.launch {
                                                squadBusy = true
                                                squadRepo.deleteSlot(userId, slotIndex)
                                                    .onSuccess {
                                                        AdiTopBanner.show("تم حذف الخانة ${slotIndex + 1}")
                                                        onDone()
                                                    }
                                                    .onFailure { err ->
                                                        AdiTopBanner.show(err.localizedMessage ?: "تعذر حذف اللاعب", isError = true)
                                                    }
                                                squadBusy = false
                                            }
                                        },
                                        onBack = {
                                            connectVm.closeRoom()
                                            selectModule(AdiModule.DASHBOARD)
                                        }
                                    )
                                    AdiModule.ADMIN_PANEL -> if (userRole.canManageFeatures) {
                                        AdminPanelScreen(
                                            role = userRole,
                                            adminRepo = adminRepo,
                                            moderationRepo = moderationRepo,
                                            featuresConfig = featuresConfig,
                                            limitsConfig = limitsConfig,
                                            statsConfig = statsConfig,
                                            remoteThemeConfig = remoteThemeConfig,
                                            maintenanceEnabled = remoteUpdateConfig?.maintenance == true,
                                            onToggleMaintenance = { enabled ->
                                                val base = remoteUpdateConfig ?: RemoteUpdateConfig()
                                                scope.launch {
                                                    remoteUpdateRepo.publishUpdateConfig(base.copy(maintenance = enabled))
                                                        .onSuccess { remoteUpdateConfig = it }
                                                        .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر تغيير وضع الصيانة", isError = true) }
                                                }
                                            },
                                            onOpenUpdatesPanel = { showAdminUpdatePanel = true },
                                            onBack = { selectModule(AdiModule.DASHBOARD) }
                                        )
                                    } else {
                                        LaunchedEffect(Unit) { selectModule(AdiModule.DASHBOARD) }
                                    }
                                }
                            }
                        }
                    }
                }
                } // ModalNavigationDrawer

                // Mandatory @username onboarding gate (blocks until unique 3-20 char username is saved)
                if (needsMandatoryUsername) {
                    MandatoryUsernameScreen(
                        displayName = profile?.displayName?.ifBlank { displayName } ?: displayName,
                        availability = connectUsernameAvailability,
                        busy = connectBusy,
                        onCheckUsername = connectVm::checkUsernameAvailability,
                        onSubmit = { canonical ->
                            connectVm.updateUsernameOnly(canonical) { ok ->
                                if (ok) connectVm.resetUsernameAvailability()
                            }
                        },
                        onSignOut = performSignOut
                    )
                }

                // Local PIN App Lock Overlay
                if (showAppLockOverlay) {
                    AppLockPinOverlay(
                        onVerifyPin = { pin -> localStore.verifyAppLockPin(pin) },
                        onUnlocked = { isAppUnlocked = true },
                        onSignOut = performSignOut
                    )
                }

                if (showSetPinDialog) {
                    SetAppLockPinDialog(
                        isCurrentlyEnabled = appLockEnabled,
                        onSavePin = { pin ->
                            localStore.setAppLockPin(pin)
                            appLockEnabled = true
                            isAppUnlocked = true
                            scope.launch { snackbarHostState.showSnackbar("تم تفعيل قفل التطبيق.") }
                        },
                        onDisablePin = {
                            localStore.disableAppLock()
                            appLockEnabled = false
                            isAppUnlocked = true
                            scope.launch { snackbarHostState.showSnackbar("تم إيقاف قفل التطبيق.") }
                        },
                        onDismiss = { showSetPinDialog = false }
                    )
                }

                if (showFaqDialog) {
                    HelpFaqDialog(onDismiss = { showFaqDialog = false })
                }
                if (showContactDialog) {
                    ContactUsDialog(onDismiss = { showContactDialog = false })
                }
                if (showPrivacyPolicyDialog) {
                    PrivacyPolicyDialog(onDismiss = { showPrivacyPolicyDialog = false })
                }
                if (showAboutDialog) {
                    AboutAppDialog(onDismiss = { showAboutDialog = false })
                }

                // Allow viewing another user's public profile from Profile Friends Sheet too
                if (currentModule != AdiModule.CONNECT) {
                    connectViewedProfileState?.let { viewedState ->
                        val targetUid = (viewedState as? UiState.Success)?.data?.userId.orEmpty()
                        val friendSet = connectFriends.map { it.friendUid }.toSet()
                        val blockedSet = connectBlockedUsers.map { it.blockedUid }.toSet()
                        val pendingUids = connectFriendRequests
                            .filter { FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING }
                            .flatMap { listOf(it.fromUid, it.toUid) }
                            .filter { it != userId }
                            .toSet()
                        val verifiedMatch = connectViewedFriendshipState?.takeIf { it.userId == targetUid && targetUid.isNotBlank() }
                        val incomingReq = if (verifiedMatch != null) {
                            verifiedMatch.incomingRequest
                        } else {
                            connectFriendRequests.firstOrNull {
                                it.fromUid == targetUid &&
                                    it.toUid == userId &&
                                    FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
                            }
                        }
                        val outgoingReq = if (verifiedMatch != null) {
                            verifiedMatch.outgoingRequest
                        } else {
                            connectFriendRequests.firstOrNull {
                                it.fromUid == userId &&
                                    it.toUid == targetUid &&
                                    FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
                            }
                        }
                        val effectiveIsFriend = verifiedMatch?.isFriend ?: (targetUid in friendSet)
                        val effectiveHasPending = if (verifiedMatch != null) {
                            verifiedMatch.incomingRequest != null || verifiedMatch.outgoingRequest != null
                        } else {
                            targetUid in pendingUids
                        }
                        UserProfilePage(
                            profileState = viewedState,
                            currentUserId = userId,
                            isFriend = effectiveIsFriend,
                            hasPendingRequest = effectiveHasPending,
                            isBlocked = targetUid in blockedSet,
                            incomingRequest = incomingReq,
                            outgoingRequest = outgoingReq,
                            isFriendActionBusy = targetUid in connectFriendActionBusyUids,
                            localAlias = connectContactAliases[targetUid].orEmpty(),
                            viewedFriendsState = connectViewedFriendsState,
                            verifiedPeerUids = connectVerifiedPeerUids,
                            onlinePeerUids = connectOnlinePeerUids,
                            onOpenFriendProfile = connectVm::openUserProfile,
                            onSetLocalAlias = connectVm::setContactAlias,
                            onStartChat = { p ->
                                connectVm.closeUserProfile()
                                currentModule = AdiModule.CONNECT
                                connectVm.openChatWithProfile(p)
                            },
                            onSendFriendRequest = connectVm::sendFriendRequest,
                            onAcceptRequest = connectVm::acceptFriendRequest,
                            onDeclineRequest = connectVm::declineOrCancelFriendRequest,
                            onRemoveFriend = connectVm::removeFriend,
                            onBlockUser = { p ->
                                connectVm.blockUser(p.userId, p.displayName, p.photoUrl, "حظر من الملف الشخصي")
                            },
                            onUnblockUser = { p ->
                                connectVm.unblockUser(p.userId)
                            },
                            onReportUser = { p ->
                                pendingReportTarget = Triple(p.userId, p.displayName.ifBlank { p.username }, "" to ("" to ""))
                            },
                            onDismiss = connectVm::closeUserProfile
                        )
                    }
                }

                pendingReportTarget?.let { (againstUid, againstName, meta) ->
                    val (rRoomId, msgPair) = meta
                    val (rMsgId, rPreview) = msgPair
                    ReportSubmissionDialog(
                        targetName = againstName,
                        messagePreview = rPreview,
                        submitting = submittingReport,
                        onSubmit = { reason, details, screenshotUri ->
                            scope.launch {
                                submittingReport = true
                                adminRepo.submitReport(
                                    context = context,
                                    againstUid = againstUid,
                                    againstName = againstName,
                                    reason = reason,
                                    details = details,
                                    screenshotUri = screenshotUri,
                                    roomId = rRoomId,
                                    messageId = rMsgId,
                                    messagePreview = rPreview,
                                    reporterName = profile?.displayName?.ifBlank { displayName } ?: displayName,
                                    reporterBanned = isCurrentUserBanned
                                ).onSuccess {
                                    pendingReportTarget = null
                                    AdiTopBanner.show("تم إرسال البلاغ للإدارة")
                                }.onFailure {
                                    AdiTopBanner.show(it.localizedMessage ?: "تعذر إرسال البلاغ", isError = true)
                                }
                                submittingReport = false
                            }
                        },
                        onDismiss = { if (!submittingReport) pendingReportTarget = null }
                    )
                }

                if (currentModule == AdiModule.CONNECT && !isCurrentUserBanned) {
                    val remainingMsgs = todayUsage.remainingFor(UsageKind.MESSAGES, limitsConfig, isCurrentUserVip)
                    val capMsgs = limitsConfig.limitFor(UsageKind.MESSAGES, isCurrentUserVip)
                    if (remainingMsgs <= 10) {
                        DailyUsagePill(
                            label = "الرسائل المتبقية اليوم",
                            remaining = remainingMsgs,
                            limit = capMsgs,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 12.dp, bottom = 4.dp)
                        )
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

                AdiThemedSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}
