package com.example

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.adiSignOut
import com.example.core.configureAppCheck
import com.example.data.AdiModule
import com.example.data.AdiRepository
import com.example.data.ThemeAccent
import com.example.data.UiState
import com.example.data.VaultCategory
import com.example.ui.components.AdiAmbientBackground
import com.example.ui.components.AdiBottomDock
import com.example.ui.components.adiDockItems
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CreativeLabScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DigitalVaultScreen
import com.example.ui.screens.MediaCenterScreen
import com.example.ui.screens.PersonalSpaceScreen
import com.example.ui.screens.SecretLabScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SystemSettingsScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.AdiOsTheme
import com.example.viewmodel.AdiOsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AdiOsRoot()
            }
        }
    }
}

@Composable
private fun AdiOsRoot() {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (showSplash) {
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
                    photoUrl = user.photoUrl?.toString()
                )
            }
        }
    }
}

@Composable
private fun AdiAuthenticatedShell(
    userId: String,
    displayName: String,
    email: String?,
    photoUrl: String?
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
                val db = FirebaseFirestore.getInstance(databaseId)
                AdiOsViewModel(
                    repository = AdiRepository(db),
                    currentUserId = userId,
                    defaultDisplayName = displayName,
                    userEmail = email,
                    photoUrl = photoUrl,
                    databaseId = databaseId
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
    val creativeAiState by vm.creativeAiState.collectAsStateWithLifecycle()
    val oracleAiState by vm.oracleAiState.collectAsStateWithLifecycle()
    val activeAmbient by vm.activeAmbient.collectAsStateWithLifecycle()
    val timerState by vm.focusTimer.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val vaultItems = (vaultState as? UiState.Success)?.data.orEmpty()
    val creativeEntries = (creativeEntriesState as? UiState.Success)?.data.orEmpty()
    val mediaItems = (mediaItemsState as? UiState.Success)?.data.orEmpty()
    val secretLogs = (secretLogsState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()

    val activeAccent = ThemeAccent.fromRaw(profile?.themeAccent)
    val motionReduced = profile?.motionReduced ?: false

    var currentModule by remember { mutableStateOf(AdiModule.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val performSignOut: () -> Unit = {
        vm.soundEngine.stopAmbient()
        adiSignOut(credentialManager = credentialManager, scope = scope)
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

                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWide) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            adiDockItems.forEach { item ->
                                val selected = currentModule == item.module
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectModule(item.module) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.iconSelected else item.iconUnselected,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = if (isWide) 12.dp else 82.dp)
                            )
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
                                        userEmail = email,
                                        photoUrl = photoUrl,
                                        completedTasks = tasks.count { it.done },
                                        vaultCount = vaultItems.size,
                                        creativeCount = creativeEntries.size,
                                        mediaCount = mediaItems.size,
                                        secretLogCount = secretLogs.size,
                                        onSaveProfile = vm::updateProfileDetails,
                                        onSignOut = performSignOut,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                    AdiModule.SYSTEM_SETTINGS -> SystemSettingsScreen(
                                        profile = profile,
                                        currentUserId = userId,
                                        databaseId = vm.databaseId,
                                        onSelectAccent = vm::setThemeAccent,
                                        onToggleSound = vm::setSoundEnabled,
                                        onToggleMotion = vm::setMotionReduced,
                                        onTestSound = vm::playSuccess,
                                        onClearNotifications = { vm.clearAllNotifications(notifications) },
                                        onSignOut = performSignOut,
                                        onBack = { selectModule(AdiModule.DASHBOARD) }
                                    )
                                }
                            }

                            if (!isWide) {
                                AdiBottomDock(
                                    currentModule = currentModule,
                                    onSelect = selectModule,
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
