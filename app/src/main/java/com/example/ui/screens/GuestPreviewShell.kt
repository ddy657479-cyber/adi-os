package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AdiTimeFormatter
import com.example.core.GuestPreviewStore
import com.example.data.AdiModule
import com.example.data.ConnectMessage
import com.example.data.ConnectRoom
import com.example.data.ThemeAccent
import com.example.data.UiState
import com.example.ui.components.AdiAmbientBackground
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiBottomDock
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.components.AdiSideDrawerContent
import com.example.ui.components.AdiTopBanner
import com.example.ui.components.GuestPreviewTopBanner
import com.example.ui.theme.AdiOsTheme
import kotlinx.coroutines.launch

/**
 * Purely local preview shell shown when user taps "دخول كزائر".
 * Zero Firebase Auth calls, zero Firestore reads/writes, zero real messaging/calls.
 */
@Composable
fun GuestPreviewShell(
    guestStore: GuestPreviewStore,
    activeAccent: ThemeAccent,
    onAccentChanged: (ThemeAccent) -> Unit,
    onExitGuestMode: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var currentModule by remember { mutableStateOf(AdiModule.DASHBOARD) }
    var tasks by remember { mutableStateOf(guestStore.loadTasks()) }
    var vaultItems by remember { mutableStateOf(guestStore.loadVaultItems()) }
    val creativeEntries = remember { guestStore.getSampleCreativeEntries() }
    val notifications = remember { guestStore.getSampleNotifications() }
    val friends = remember { guestStore.getSampleFriends() }
    val rooms = remember { guestStore.getSampleRooms() }
    var selectedRoomId by remember { mutableStateOf<String?>(null) }
    val sampleProfile = remember(activeAccent) { guestStore.getProfile() }
    val sampleConnectProfile = remember { guestStore.getConnectProfile() }

    val blockedFeatureToast: () -> Unit = {
        AdiTopBanner.show("سجّل الدخول لتفعيل هذه الميزة الحقيقية", isError = true)
    }

    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val closeDrawerThen: (() -> Unit) -> Unit = { action ->
        scope.launch {
            drawerState.close()
            action()
        }
    }

    AdiOsTheme(accent = activeAccent) {
        AdiAmbientBackground(motionReduced = false) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    AdiSideDrawerContent(
                        displayName = sampleProfile.displayName,
                        username = sampleConnectProfile.username,
                        codename = sampleProfile.codename,
                        photoUrl = "",
                        activeTheme = activeAccent,
                        appLockEnabled = false,
                        onEditProfile = { closeDrawerThen { currentModule = AdiModule.USER_PROFILE } },
                        onOpenDevices = { closeDrawerThen { blockedFeatureToast() } },
                        onOpenPrivacySettings = { closeDrawerThen { currentModule = AdiModule.SYSTEM_SETTINGS } },
                        onOpenNotificationSettings = { closeDrawerThen { currentModule = AdiModule.SYSTEM_SETTINGS } },
                        onOpenSettings = { closeDrawerThen { currentModule = AdiModule.SYSTEM_SETTINGS } },
                        onToggleLightDark = { isLight ->
                            val next = if (isLight) ThemeAccent.AURORA else ThemeAccent.EMERALD
                            guestStore.setGuestAccent(next)
                            onAccentChanged(next)
                        },
                        onOpenAppLock = { closeDrawerThen { blockedFeatureToast() } },
                        onOpenFaq = { closeDrawerThen { blockedFeatureToast() } },
                        onOpenContact = { closeDrawerThen { blockedFeatureToast() } },
                        onOpenPrivacyPolicy = { closeDrawerThen { blockedFeatureToast() } },
                        onOpenAbout = { closeDrawerThen { blockedFeatureToast() } },
                        onSignOut = { closeDrawerThen { onExitGuestMode() } }
                    )
                }
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.navigationBars).exclude(WindowInsets.ime),
                    topBar = {
                        GuestPreviewTopBanner(
                            onReturnToLogin = onExitGuestMode,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                        )
                    },
                    bottomBar = {
                        if (selectedRoomId == null) {
                            AdiBottomDock(
                                currentModule = currentModule,
                                onSelect = { currentModule = it },
                                connectUnreadCount = 0
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentModule) {
                            AdiModule.DASHBOARD -> DashboardScreen(
                                profile = sampleProfile,
                                displayNameFallback = sampleProfile.displayName,
                                photoUrl = null,
                                tasks = tasks,
                                vaultItems = vaultItems,
                                creativeEntries = creativeEntries,
                                mediaCount = 0,
                                secretLogCount = 0,
                                connectRoomCount = rooms.size,
                                connectUnreadCount = 0,
                                notifications = notifications,
                                timerState = com.example.viewmodel.FocusTimerState(),
                                activeAmbient = null,
                                onToggleTimer = { blockedFeatureToast() },
                                onStopAmbient = {},
                                onOpenModule = { currentModule = it },
                                onMarkNotificationRead = {},
                                onMarkAllRead = {},
                                onClearNotifications = {},
                                onRunHealthPing = { blockedFeatureToast() },
                                onOpenDrawer = openDrawer
                            )
                            AdiModule.PERSONAL_SPACE -> PersonalSpaceScreen(
                                tasks = tasks,
                                timerState = com.example.viewmodel.FocusTimerState(),
                                activeAmbient = null,
                                onToggleAmbient = { blockedFeatureToast() },
                                onSelectDuration = {},
                                onToggleTimer = { blockedFeatureToast() },
                                onResetTimer = {},
                                onAddTask = { title, notes, priority ->
                                    tasks = guestStore.addTask(title, notes, priority)
                                },
                                onUpdateTask = { _, _, _, _ -> blockedFeatureToast() },
                                onToggleTask = { task ->
                                    tasks = guestStore.toggleTask(task.id, !task.done)
                                },
                                onDeleteTask = { id ->
                                    tasks = guestStore.deleteTask(id)
                                },
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.DIGITAL_VAULT -> DigitalVaultScreen(
                                items = vaultItems,
                                onSaveItem = { id, title, cat, content, tag, pinned ->
                                    vaultItems = guestStore.saveVaultItem(id, title, cat, content, tag, pinned)
                                },
                                onTogglePin = { _ -> blockedFeatureToast() },
                                onDeleteItem = { id ->
                                    vaultItems = guestStore.deleteVaultItem(id)
                                },
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.CREATIVE_LAB -> CreativeLabScreen(
                                aiState = com.example.viewmodel.AiPanelState.Idle,
                                savedEntries = creativeEntries,
                                onGenerate = { _, _ -> blockedFeatureToast() },
                                onSaveEntry = { _, _, _ -> blockedFeatureToast() },
                                onSaveToVault = { _, _ -> blockedFeatureToast() },
                                onDeleteEntry = { blockedFeatureToast() },
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.MEDIA_CENTER -> MediaCenterScreen(
                                mediaItems = emptyList(),
                                activeAmbient = null,
                                onToggleAmbient = { blockedFeatureToast() },
                                onAddMedia = { _, _, _, _ -> blockedFeatureToast() },
                                onUpdateMedia = { _, _, _ -> blockedFeatureToast() },
                                onDeleteMedia = { blockedFeatureToast() },
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.SECRET_LAB -> SecretLabScreen(
                                oracleState = com.example.viewmodel.AiPanelState.Idle,
                                logs = emptyList(),
                                motionReduced = false,
                                onAskOracle = { blockedFeatureToast() },
                                onRecordExperiment = { _, _, _ -> blockedFeatureToast() },
                                onDeleteLog = { blockedFeatureToast() },
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.USER_PROFILE -> UserProfileScreen(
                                profile = sampleProfile,
                                publicUsername = sampleConnectProfile.username,
                                photoUrl = null,
                                friends = friends,
                                messagesCount = 1,
                                groupsCount = 0,
                                onOpenDrawer = openDrawer,
                                onSaveProfile = { _, _, _, _, _, _, _, _ -> blockedFeatureToast() },
                                onSwitchAccount = onExitGuestMode,
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.SYSTEM_SETTINGS -> SystemSettingsScreen(
                                profile = sampleProfile,
                                connectProfile = sampleConnectProfile,
                                activeTheme = activeAccent,
                                currentUserId = GuestPreviewStore.GUEST_UID,
                                databaseId = "",
                                sessions = emptyList(),
                                currentDeviceId = "guest_device",
                                onSelectAccent = { next ->
                                    guestStore.setGuestAccent(next)
                                    onAccentChanged(next)
                                },
                                onToggleSound = {},
                                onToggleMotion = {},
                                onTestSound = {},
                                onClearNotifications = {},
                                onRevokeSession = {},
                                onRevokeOtherSessions = {},
                                onSwitchAccount = onExitGuestMode,
                                onSignOut = onExitGuestMode,
                                onBack = { currentModule = AdiModule.DASHBOARD }
                            )
                            AdiModule.CONNECT -> GuestConnectPreview(
                                rooms = rooms,
                                selectedRoomId = selectedRoomId,
                                messagesForRoom = { guestStore.getSampleMessages(it) },
                                onOpenRoom = { selectedRoomId = it },
                                onCloseRoom = { selectedRoomId = null },
                                onOnlineActionBlocked = blockedFeatureToast,
                                onBack = {
                                    selectedRoomId = null
                                    currentModule = AdiModule.DASHBOARD
                                }
                            )
                            AdiModule.ADMIN_PANEL -> {
                                currentModule = AdiModule.DASHBOARD
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuestConnectPreview(
    rooms: List<ConnectRoom>,
    selectedRoomId: String?,
    messagesForRoom: (String) -> List<ConnectMessage>,
    onOpenRoom: (String) -> Unit,
    onCloseRoom: () -> Unit,
    onOnlineActionBlocked: () -> Unit,
    onBack: () -> Unit
) {
    val activeRoom = rooms.firstOrNull { it.id == selectedRoomId }
    if (activeRoom == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            AdiModuleTopBar(titleAr = "المحادثات (معاينة)", codeEn = "GUEST PREVIEW", onBack = onBack)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(rooms, key = { it.id }) { room ->
                    AdiGlassCard(
                        modifier = Modifier.clickable { onOpenRoom(room.id) },
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(room.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    AdiBadgePill("معاينة", MaterialTheme.colorScheme.secondary)
                                }
                                Text(room.lastMessageText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    } else {
        val msgs = remember(activeRoom.id) { messagesForRoom(activeRoom.id) }
        var draft by remember { mutableStateOf("") }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AdiModuleTopBar(titleAr = activeRoom.title, codeEn = "READ ONLY", onBack = onCloseRoom)
                }
                IconButton(onClick = onOnlineActionBlocked) {
                    Icon(Icons.Rounded.Call, contentDescription = "مكالمة معطلة", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onOnlineActionBlocked) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "فيديو معطل", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(msgs, key = { it.id }) { msg ->
                    val isMine = msg.senderId == GuestPreviewStore.GUEST_UID
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = msg.createdAt?.toDate()?.let { AdiTimeFormatter.formatTime12h(it) }.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("الإرسال معطّل في وضع المعاينة") },
                    enabled = false,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onOnlineActionBlocked) {
                    Icon(Icons.Rounded.Send, contentDescription = "إرسال", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
