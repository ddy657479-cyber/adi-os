package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ThemeAccent
import com.example.data.UserProfile
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.AdiAuroraPrimary
import com.example.ui.theme.AdiEmeraldPrimary
import com.example.ui.theme.AdiVioletPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SystemSettingsScreen(
    profile: UserProfile?,
    currentUserId: String,
    databaseId: String,
    onSelectAccent: (ThemeAccent) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleMotion: (Boolean) -> Unit,
    onClearNotifications: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val activeAccent = ThemeAccent.fromRaw(profile?.themeAccent)
    val soundEnabled = profile?.soundEnabled ?: true
    val motionReduced = profile?.motionReduced ?: false

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "إعدادات النظام",
            codeEn = "SYSTEM SETTINGS",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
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

            // Cloud & Security Diagnostics
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.secondary)
                        Text("الأمان والتكامل السحابي", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    DiagnosticRow("المزوّد السحابي", "Firebase (Firestore + Auth + AI Logic)")
                    DiagnosticRow("عزل البيانات", "قواعد مالك الحساب فقط (/users/{uid})")
                    DiagnosticRow("معرّف الجلسة", "${currentUserId.take(8)}••••")
                    DiagnosticRow("قاعدة البيانات", databaseId.take(26) + "…")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CloudDone, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "App Check مفعّل لحماية استدعاءات Gemini دون مفاتيح داخل التطبيق.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Maintenance Actions
            item {
                AdiGlowButton(
                    text = "مسح جميع الإشعارات",
                    icon = Icons.Default.DeleteSweep,
                    secondaryStyle = true,
                    onClick = onClearNotifications,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                AdiGlowButton(
                    text = "تسجيل الخروج من الجلسة",
                    icon = Icons.AutoMirrored.Filled.Logout,
                    secondaryStyle = true,
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sign_out_button")
                )
            }
        }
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

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
