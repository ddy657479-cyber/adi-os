package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.core.ConnectMediaHelper
import com.example.data.ThemeAccent
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AdiSideDrawerContent(
    displayName: String,
    username: String,
    codename: String,
    photoUrl: String,
    activeTheme: ThemeAccent,
    appLockEnabled: Boolean,
    userRole: com.example.data.UserRole = com.example.data.UserRole.USER,
    isVerified: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    onEditProfile: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleLightDark: (Boolean) -> Unit,
    onOpenAppLock: () -> Unit,
    onOpenFaq: () -> Unit,
    onOpenContact: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit
) {
    val isLight = activeTheme.isLight
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.widthIn(max = 310.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onEditProfile)
                    .padding(14.dp)
                    .testTag("drawer_profile_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (photoUrl.isNotBlank()) {
                        val bmp = remember(photoUrl) {
                            if (photoUrl.startsWith("data:image/")) ConnectMediaHelper.decodeDataUriBitmap(photoUrl) else null
                        }
                        AsyncImage(
                            model = bmp ?: photoUrl,
                            contentDescription = "صورة الحساب",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = displayName.ifBlank { "مستكشف ADI" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        VerifiedBadge(isVerified = isVerified, size = 16.dp)
                    }
                    val formattedDrawerUser = com.example.core.ConnectQrHelper.formatUsername(username)
                    if (formattedDrawerUser.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = formattedDrawerUser,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = codename.ifBlank { "ADI-USER" },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "تعديل الملف",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            DrawerSectionLabel("الحساب")
            DrawerActionItem(Icons.Default.Edit, "تعديل الملف الشخصي", "drawer_edit_profile", onEditProfile)
            DrawerActionItem(Icons.Default.Devices, "الأجهزة المتصلة", "drawer_devices", onOpenDevices)
            DrawerActionItem(Icons.Default.PrivacyTip, "الخصوصية", "drawer_privacy", onOpenPrivacySettings)
            DrawerActionItem(Icons.Default.Notifications, "الإشعارات", "drawer_notifications", onOpenNotificationSettings)

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            DrawerSectionLabel("الإعدادات والمظهر")
            DrawerActionItem(Icons.Default.Settings, "الإعدادات الكاملة", "drawer_settings", onOpenSettings, highlight = true)
            if (userRole.canManageFeatures) {
                DrawerActionItem(
                    icon = Icons.Default.Lock,
                    label = if (userRole.isAdmin) "لوحة تحكم الأدمن" else "تقييد الميزات (مشرف)",
                    testTag = "drawer_admin_panel",
                    onClick = onOpenAdminPanel,
                    highlight = true
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleLightDark(!isLight) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("drawer_theme_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (isLight) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isLight) "المظهر الفاتح" else "المظهر الداكن",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = activeTheme.labelAr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isLight,
                    onCheckedChange = onToggleLightDark
                )
            }

            DrawerActionItem(
                icon = Icons.Default.Lock,
                label = if (appLockEnabled) "الأمان (قفل التطبيق مفعّل)" else "الأمان (قفل التطبيق)",
                testTag = "drawer_app_lock",
                onClick = onOpenAppLock
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            DrawerSectionLabel("المساعدة وحول التطبيق")
            DrawerActionItem(Icons.Default.HelpOutline, "الأسئلة الشائعة", "drawer_faq", onOpenFaq)
            DrawerActionItem(Icons.Default.SupportAgent, "تواصل معنا", "drawer_contact", onOpenContact)
            DrawerActionItem(Icons.Default.PrivacyTip, "سياسة الخصوصية", "drawer_privacy_policy", onOpenPrivacyPolicy)
            DrawerActionItem(
                icon = Icons.Default.Info,
                label = "حول التطبيق (v${BuildConfig.VERSION_NAME})",
                testTag = "drawer_about",
                onClick = onOpenAbout
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f))
                    .clickable(onClick = onSignOut)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("drawer_sign_out"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "تسجيل الخروج",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun DrawerActionItem(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (highlight) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else androidx.compose.ui.graphics.Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
