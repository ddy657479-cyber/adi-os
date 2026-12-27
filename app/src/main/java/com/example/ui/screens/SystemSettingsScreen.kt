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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.BuildConfig
import com.example.core.ConnectNotificationHelper
import com.example.data.ThemeAccent
import com.example.data.UserProfile
import com.example.data.UserSession
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.AdiAuroraPrimary
import com.example.ui.theme.AdiEmeraldPrimary
import com.example.ui.theme.AdiVioletPrimary

@Composable
fun SystemSettingsScreen(
    profile: UserProfile?,
    currentUserId: String,
    databaseId: String,
    sessions: List<UserSession>,
    currentDeviceId: String,
    onSelectAccent: (ThemeAccent) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleMotion: (Boolean) -> Unit,
    onTestSound: () -> Unit,
    onClearNotifications: () -> Unit,
    onRevokeSession: (String) -> Unit,
    onRevokeOtherSessions: () -> Unit,
    onCheckUpdates: () -> Unit = {},
    checkingUpdates: Boolean = false,
    onOpenHiddenAdmin: () -> Unit = {},
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val activeAccent = ThemeAccent.fromRaw(profile?.themeAccent)
    val soundEnabled = profile?.soundEnabled ?: true
    val motionReduced = profile?.motionReduced ?: false

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notifGranted by remember { mutableStateOf(ConnectNotificationHelper.hasNotificationPermission(context)) }
    var batteryUnrestricted by remember { mutableStateOf(ConnectNotificationHelper.isIgnoringBatteryOptimizations(context)) }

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

    var confirmClearNotifications by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var showDevicesSheet by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapMs by remember { mutableLongStateOf(0L) }

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "إعدادات النظام",
            codeEn = "SYSTEM SETTINGS",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Theme Accent Switcher
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ColorLens, null, tint = MaterialTheme.colorScheme.primary)
                        Text("هوية الإضاءة والألوان", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ThemeAccent.entries.forEach { accent ->
                        val swatch = when (accent) {
                            ThemeAccent.EMERALD -> AdiEmeraldPrimary
                            ThemeAccent.VIOLET -> AdiVioletPrimary
                            ThemeAccent.AURORA -> AdiAuroraPrimary
                        }
                        val selected = activeAccent == accent
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) swatch.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)
                                )
                                .border(
                                    1.dp,
                                    if (selected) swatch else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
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
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(accent.labelAr, style = MaterialTheme.typography.titleMedium)
                                Text(accent.subtitleAr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) {
                                AdiBadgePill("مفعّل", swatch)
                            }
                        }
                    }
                }
            }

            // Experience Toggles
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

            // Minimal Security Assurance Card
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
                        Text(
                            text = "بياناتك مؤمّنة",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Connected Devices Card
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

            // Notifications & Battery Optimization Card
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
                        Text("الإشعارات والعمل في الخلفية", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("صلاحية الإشعارات", style = MaterialTheme.typography.titleSmall)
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

            // App Updates Card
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
                                text = "تحديثات التطبيق",
                                style = MaterialTheme.typography.titleMedium,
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
                }
            }

            // Maintenance Actions
            item {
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
    }

    if (confirmClearNotifications) {
        AlertDialog(
            onDismissRequest = { confirmClearNotifications = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
}

@Composable
private fun SettingSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
