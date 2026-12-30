package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.BuildConfig
import com.example.core.AdiOneSignalManager
import com.example.core.ConnectNotificationHelper
import com.example.data.BlockedUser
import com.example.data.ConnectProfile
import com.example.data.PrivacyLevel
import com.example.data.ThemeAccent
import com.example.data.UserProfile
import com.example.data.UserSession
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.components.AdiThemedAlertDialog
import com.example.ui.components.SetAppLockPinDialog
import com.example.ui.theme.AdiEmeraldPrimary
import com.example.ui.theme.AdiLightBg
import com.example.ui.theme.AdiThemePurple
import com.example.ui.theme.AdiThemeTeal

@Composable
fun SystemSettingsScreen(
    profile: UserProfile?,
    connectProfile: ConnectProfile? = null,
    activeTheme: ThemeAccent = ThemeAccent.fromRaw(profile?.themeAccent),
    currentUserId: String,
    databaseId: String,
    sessions: List<UserSession>,
    currentDeviceId: String,
    blockedUsers: List<BlockedUser> = emptyList(),
    inAppNotificationsEnabled: Boolean = true,
    keepAliveServiceEnabled: Boolean = true,
    appLockEnabled: Boolean = false,
    initialSection: String? = null,
    onConsumeInitialSection: () -> Unit = {},
    onSelectAccent: (ThemeAccent) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleMotion: (Boolean) -> Unit,
    onToggleInAppNotifications: (Boolean) -> Unit = {},
    onToggleKeepAliveService: (Boolean) -> Unit = {},
    onToggleHideFriends: (Boolean) -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onTestSound: () -> Unit,
    onUpdatePrivacyAndNotifications: (
        showOnline: Boolean,
        showLastSeen: Boolean,
        messagePrivacy: PrivacyLevel,
        photoPrivacy: PrivacyLevel,
        bioPrivacy: PrivacyLevel,
        notifyMessages: Boolean,
        notifyFriendRequests: Boolean,
        notifyGroups: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSaveAppLockPin: (String) -> Unit = {},
    onDisableAppLock: () -> Unit = {},
    onEditProfile: () -> Unit = {},
    onClearNotifications: () -> Unit,
    onRevokeSession: (String) -> Unit,
    onRevokeOtherSessions: () -> Unit,
    onCheckUpdates: () -> Unit = {},
    checkingUpdates: Boolean = false,
    onOpenHiddenAdmin: () -> Unit = {},
    onSwitchAccount: () -> Unit = {},
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val soundEnabled = profile?.soundEnabled ?: true
    val motionReduced = profile?.motionReduced ?: false

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    var notifGranted by remember { mutableStateOf(ConnectNotificationHelper.hasNotificationPermission(context)) }
    var batteryUnrestricted by remember { mutableStateOf(ConnectNotificationHelper.isIgnoringBatteryOptimizations(context)) }
    val oneSignalDiag by AdiOneSignalManager.pushDiagnostics.collectAsState()
    val oneSignalReady = AdiOneSignalManager.isConfigured()
    val oneSignalRestReady = AdiOneSignalManager.isRestApiConfigured()

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = ConnectNotificationHelper.hasNotificationPermission(context)
                batteryUnrestricted = ConnectNotificationHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showOnline by remember(connectProfile?.showOnlineStatus) { mutableStateOf(connectProfile?.showOnlineStatus ?: true) }
    var showLastSeen by remember(connectProfile?.showLastSeen) { mutableStateOf(connectProfile?.showLastSeen ?: true) }
    var hideFriends by remember(connectProfile?.hideFriends) { mutableStateOf(connectProfile?.hideFriends ?: false) }
    var messagePrivacy by remember(connectProfile?.messagePrivacy) { mutableStateOf(PrivacyLevel.fromRaw(connectProfile?.messagePrivacy)) }
    var photoPrivacy by remember(connectProfile?.photoPrivacy) { mutableStateOf(PrivacyLevel.fromRaw(connectProfile?.photoPrivacy)) }
    var bioPrivacy by remember(connectProfile?.bioPrivacy) { mutableStateOf(PrivacyLevel.fromRaw(connectProfile?.bioPrivacy)) }
    var notifyMessages by remember(connectProfile?.notifyMessages) { mutableStateOf(connectProfile?.notifyMessages ?: true) }
    var notifyFriendRequests by remember(connectProfile?.notifyFriendRequests) { mutableStateOf(connectProfile?.notifyFriendRequests ?: true) }
    var notifyGroups by remember(connectProfile?.notifyGroups) { mutableStateOf(connectProfile?.notifyGroups ?: true) }

    val pushPrivacyUpdate = {
        onUpdatePrivacyAndNotifications(
            showOnline,
            showLastSeen,
            messagePrivacy,
            photoPrivacy,
            bioPrivacy,
            notifyMessages,
            notifyFriendRequests,
            notifyGroups
        )
    }

    var confirmClearNotifications by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var showDevicesSheet by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(initialSection) {
        when (initialSection) {
            "privacy" -> listState.animateScrollToItem(1)
            "notifications" -> listState.animateScrollToItem(2)
            "devices" -> showDevicesSheet = true
            "security" -> showPinDialog = true
        }
        if (initialSection != null) onConsumeInitialSection()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "الإعدادات",
            codeEn = "SYSTEM SETTINGS",
            onBack = onBack
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. 3 Themes Switcher (Saved in SharedPreferences + Firestore)
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ColorLens, null, tint = MaterialTheme.colorScheme.primary)
                        Text("الثيمات (3 ألوان)", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ThemeAccent.entries.forEach { accent ->
                        val swatch = when (accent) {
                            ThemeAccent.EMERALD -> AdiEmeraldPrimary
                            ThemeAccent.VIOLET -> AdiThemePurple
                            ThemeAccent.AURORA -> AdiLightBg
                        }
                        val borderColor = when (accent) {
                            ThemeAccent.AURORA -> AdiThemeTeal
                            else -> swatch
                        }
                        val selected = activeTheme == accent
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
                                )
                                .border(
                                    1.2.dp,
                                    if (selected) borderColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectAccent(accent) }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                .testTag("accent_${accent.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        2.dp,
                                        if (accent == ThemeAccent.AURORA) AdiThemePurple else borderColor.copy(alpha = 0.6f),
                                        CircleShape
                                    )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(accent.labelAr, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text(accent.subtitleAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) {
                                AdiBadgePill("مفعّل", if (accent == ThemeAccent.AURORA) AdiThemePurple else swatch)
                            }
                        }
                    }
                }
            }

            // 1. Privacy Card
            item {
                AdiGlassCard(contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.PrivacyTip, null, tint = MaterialTheme.colorScheme.primary)
                        Text("الخصوصية", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.PrivacyTip,
                        title = "إظهار حالة الاتصال",
                        subtitle = "عرض النقطة الخضراء بجانب صورتك عند نشاطك الحالي",
                        checked = showOnline,
                        onCheckedChange = {
                            showOnline = it
                            pushPrivacyUpdate()
                        },
                        testTag = "privacy_show_online_switch"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.PrivacyTip,
                        title = "إظهار آخر ظهور",
                        subtitle = "عرض وقت آخر تواجد لك في المحادثات",
                        checked = showLastSeen,
                        onCheckedChange = {
                            showLastSeen = it
                            pushPrivacyUpdate()
                        },
                        testTag = "privacy_last_seen_switch"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("خصوصية قائمة الأصدقاء", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (hideFriends) "خاص — تظهر رسالة «هذه القائمة خاصة» للآخرين" else "عام — يمكن للجميع رؤية قائمة أصدقائك",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !hideFriends,
                                onClick = {
                                    if (hideFriends) {
                                        hideFriends = false
                                        onToggleHideFriends(false)
                                    }
                                },
                                label = { Text("عام", style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("privacy_friends_public_chip")
                            )
                            FilterChip(
                                selected = hideFriends,
                                onClick = {
                                    if (!hideFriends) {
                                        hideFriends = true
                                        onToggleHideFriends(true)
                                    }
                                },
                                label = { Text("خاص", style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("privacy_friends_private_chip")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    PrivacyLevelSelector(
                        title = "من يمكنه مراسلتي",
                        selected = messagePrivacy,
                        onSelect = {
                            messagePrivacy = it
                            pushPrivacyUpdate()
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PrivacyLevelSelector(
                        title = "من يمكنه رؤية صورتي الشخصية",
                        selected = photoPrivacy,
                        onSelect = {
                            photoPrivacy = it
                            pushPrivacyUpdate()
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PrivacyLevelSelector(
                        title = "من يمكنه رؤية نبذتي",
                        selected = bioPrivacy,
                        onSelect = {
                            bioPrivacy = it
                            pushPrivacyUpdate()
                        }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    AdiGlowButton(
                        text = "قائمة المحظورين (${blockedUsers.size})",
                        icon = Icons.Default.Block,
                        secondaryStyle = true,
                        onClick = { showBlockedSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_blocked_users_button")
                    )
                }
            }

            // 2. Notifications & Battery Optimization Card
            item {
                AdiGlassCard(
                    accentBorder = if (notifGranted && batteryUnrestricted) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                    },
                    contentPadding = 16.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                        Text("الإشعارات", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "تشغيل الإشعارات خارج التطبيق",
                        subtitle = "إبقاء استقبال إشعارات الرسائل والمكالمات نشطاً في الخلفية",
                        checked = keepAliveServiceEnabled,
                        onCheckedChange = onToggleKeepAliveService,
                        testTag = "settings_keep_alive_service_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.NotificationsPaused,
                        title = "الإشعارات داخل التطبيق",
                        subtitle = "إظهار تنبيه وصوت عند وصول رسالة والتطبيق مفتوح",
                        checked = inAppNotificationsEnabled,
                        onCheckedChange = onToggleInAppNotifications,
                        testTag = "settings_in_app_notifications_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.Message,
                        title = "إشعارات الرسائل الخاصة",
                        subtitle = "تنبيه وصوت عند وصول رسالة جديدة",
                        checked = notifyMessages,
                        onCheckedChange = {
                            notifyMessages = it
                            pushPrivacyUpdate()
                        },
                        testTag = "notify_messages_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.Groups,
                        title = "إشعارات المجموعات",
                        subtitle = "تنبيه عند وصول رسالة داخل مجموعة",
                        checked = notifyGroups,
                        onCheckedChange = {
                            notifyGroups = it
                            pushPrivacyUpdate()
                        },
                        testTag = "notify_groups_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.PersonAdd,
                        title = "إشعارات طلبات الصداقة",
                        subtitle = "تنبيه عند استلام طلب إضافة جديد",
                        checked = notifyFriendRequests,
                        onCheckedChange = {
                            notifyFriendRequests = it
                            pushPrivacyUpdate()
                        },
                        testTag = "notify_friends_switch"
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("صلاحية إشعارات أندرويد", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "لإشعارات الرسائل والمكالمات الواردة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AdiBadgePill(
                            text = if (notifGranted) "مفعّلة" else "موقفة",
                            color = if (notifGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تجاهل قيود البطارية", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "يساعد في استمرار استقبال المكالمات والرسائل",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AdiBadgePill(
                            text = if (batteryUnrestricted) "مسموح" else "مقيّد",
                            color = if (batteryUnrestricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("حالة إشعارات OneSignal Push", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = oneSignalDiag,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AdiBadgePill(
                            text = when {
                                oneSignalRestReady -> "مفعّل"
                                oneSignalReady -> "OneSignal جاهز"
                                else -> "غير مضبوط"
                            },
                            color = when {
                                oneSignalRestReady || oneSignalReady -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.tertiary
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdiGlowButton(
                            text = "إعدادات الإشعارات",
                            icon = Icons.Default.NotificationsActive,
                            secondaryStyle = true,
                            onClick = { ConnectNotificationHelper.openNotificationSettings(context) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_notification_settings")
                        )
                        AdiGlowButton(
                            text = "البطارية",
                            icon = Icons.Default.BatteryChargingFull,
                            secondaryStyle = true,
                            onClick = { ConnectNotificationHelper.openBatteryOptimizationSettings(context) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_battery_settings")
                        )
                    }
                }
            }

            // 3. Experience & Sound Toggles
            item {
                AdiGlassCard(contentPadding = 16.dp) {
                    Text("التجربة والصوت", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.VolumeUp,
                        title = "المؤثرات الصوتية والترددات",
                        subtitle = "تشغيل نغمات التفاعل ومولّد الترددات المحيطية",
                        checked = soundEnabled,
                        onCheckedChange = onToggleSound,
                        testTag = "settings_sound_switch"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = "اختبار نغمة النظام",
                        icon = Icons.Default.GraphicEq,
                        secondaryStyle = true,
                        enabled = soundEnabled,
                        onClick = onTestSound,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_test_sound_button")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.Animation,
                        title = "تقليل الحركة المحيطية",
                        subtitle = "تثبيت الإضاءة والرادار لراحة أكبر وتوفير الطاقة",
                        checked = motionReduced,
                        onCheckedChange = onToggleMotion,
                        testTag = "settings_motion_switch"
                    )
                }
            }

            // 4. Security & App Lock PIN Card
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الأمان — بياناتك مؤمّنة",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (appLockEnabled) "قفل التطبيق برمز PIN مفعّل" else "قفل التطبيق برمز PIN غير مفعّل",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AdiBadgePill(
                            text = if (appLockEnabled) "مقفل" else "مفتوح",
                            color = if (appLockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = if (appLockEnabled) "إدارة / تغيير رمز القفل" else "تفعيل قفل التطبيق (PIN)",
                        icon = Icons.Default.Lock,
                        secondaryStyle = true,
                        onClick = { showPinDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_app_lock_button")
                    )
                }
            }

            // 5. Connected Devices Card
            item {
                val activeCount = sessions.count { !it.revoked }
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Devices, null, tint = MaterialTheme.colorScheme.primary)
                        Text("الأجهزة المتصلة", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "راجع الأجهزة التي سجّلت دخولها بحسابك ($activeCount نشط) وأنهِ أي جلسة غير معروفة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = "إدارة الأجهزة المتصلة",
                        icon = Icons.Default.Devices,
                        secondaryStyle = true,
                        onClick = { showDevicesSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_connected_devices_button")
                    )
                }
            }

            // 6. Account Card (Edit + Logout)
            item {
                AdiGlassCard(contentPadding = 16.dp) {
                    Text("الحساب", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = "تعديل الملف الشخصي",
                        icon = Icons.Default.Edit,
                        secondaryStyle = true,
                        onClick = onEditProfile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_edit_profile_button")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = "مسح جميع الإشعارات",
                        icon = Icons.Default.DeleteSweep,
                        secondaryStyle = true,
                        onClick = { confirmClearNotifications = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_notifications_button")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = "تبديل الحساب",
                        icon = Icons.Default.SwitchAccount,
                        secondaryStyle = true,
                        onClick = onSwitchAccount,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_switch_account_button")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AdiGlowButton(
                        text = "تسجيل الخروج من الجلسة",
                        icon = Icons.AutoMirrored.Filled.Logout,
                        secondaryStyle = true,
                        onClick = { confirmSignOut = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_out_button")
                    )
                }
            }

            // 7. About & App Updates Card (preserves 10-tap hidden admin trigger)
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "حول التطبيق وتحديثاته",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "الإصدار الحالي: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        val now = System.currentTimeMillis()
                                        versionTapCount = if (now - lastVersionTapMs <= 2_500L) versionTapCount + 1 else 1
                                        lastVersionTapMs = now
                                        if (versionTapCount >= 10) {
                                            versionTapCount = 0
                                            onOpenHiddenAdmin()
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            )
                            Text(
                                text = "المطور: ADI Studio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (checkingUpdates) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            TextButton(
                                onClick = onCheckUpdates,
                                modifier = Modifier.testTag("settings_check_updates_button")
                            ) {
                                Text("تحقق من التحديث الآن")
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "ADI OS — نظام التشغيل الشخصي والمراسلة الذكية",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        SetAppLockPinDialog(
            isCurrentlyEnabled = appLockEnabled,
            onSavePin = onSaveAppLockPin,
            onDisablePin = onDisableAppLock,
            onDismiss = { showPinDialog = false }
        )
    }

    if (confirmClearNotifications) {
        AdiThemedAlertDialog(
            onDismissRequest = { confirmClearNotifications = false },
            title = { Text("تأكيد مسح الإشعارات") },
            text = { Text("هل تريد حذف جميع الإشعارات المحفوظة في مركز الإشعارات؟ لا يمكن التراجع عن هذا الإجراء.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearNotifications = false
                        onClearNotifications()
                    }
                ) {
                    Text("مسح الكل", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearNotifications = false }) { Text("إلغاء") }
            }
        )
    }

    if (confirmSignOut) {
        AdiThemedAlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("تسجيل الخروج") },
            text = { Text("سيتم إنهاء جلستك الحالية وإيقاف الصوتيات المحيطية. ستبقى جميع بياناتك محفوظة بأمان في حسابك.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        onSignOut()
                    }
                ) {
                    Text("تسجيل الخروج", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("إلغاء") }
            }
        )
    }

    if (showDevicesSheet) {
        ConnectedDevicesSheet(
            sessions = sessions,
            currentDeviceId = currentDeviceId,
            onRevokeDevice = onRevokeSession,
            onRevokeAllOthers = onRevokeOtherSessions,
            onDismiss = { showDevicesSheet = false }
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

@Composable
private fun PrivacyLevelSelector(
    title: String,
    selected: PrivacyLevel,
    onSelect: (PrivacyLevel) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PrivacyLevel.entries.forEach { level ->
                FilterChip(
                    selected = selected == level,
                    onClick = { onSelect(level) },
                    label = { Text(level.labelAr, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
