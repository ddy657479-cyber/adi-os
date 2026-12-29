package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AdiTimeFormatter
import com.example.data.AppFeature
import com.example.data.AppFeaturesConfig
import com.example.data.AppLimitsConfig
import com.example.data.AuditLogEntry
import com.example.data.RemoteThemeConfig
import com.example.data.SystemStatsConfig
import com.example.data.ThemeAccent
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import java.util.Date

@Composable
fun AdminStatsTab(
    stats: SystemStatsConfig,
    loadedUsersCount: Int,
    pendingReportsCount: Int,
    roomsCount: Int,
    featuresConfig: AppFeaturesConfig
) {
    val lockedCount = AppFeature.entries.count { !featuresConfig.isGloballyEnabled(it) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdiGlassCard(accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), contentPadding = 16.dp) {
                Text("إحصائيات مباشرة", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox("المستخدمون", "${stats.totalUsers} / ${stats.maxUsers}", Modifier.weight(1f))
                    StatBox("بلاغات معلقة", "$pendingReportsCount", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox("المحادثات", "$roomsCount", Modifier.weight(1f))
                    StatBox("ميزات موقوفة", "$lockedCount / ${AppFeature.entries.size}", Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "تم تحميل $loadedUsersCount حساب للعرض والإدارة.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    AdiGlassCard(modifier = modifier, contentPadding = 12.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AdminFeatureLocksTab(
    config: AppFeaturesConfig,
    onToggleFeature: (AppFeature, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "تقييد الميزات فورياً لجميع المستخدمين (app_config/features)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(AppFeature.entries) { feature ->
            val enabled = config.isGloballyEnabled(feature)
            AdiGlassCard(contentPadding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(feature.labelAr, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = if (enabled) "مفعّلة للجميع" else "هذه الميزة معطلة مؤقتاً",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { onToggleFeature(feature, it) },
                        modifier = Modifier.testTag("admin_feature_switch_${feature.key}")
                    )
                }
            }
        }
    }
}

@Composable
fun AdminLimitsTab(
    stats: SystemStatsConfig,
    limits: AppLimitsConfig,
    onSaveMaxUsers: (Int) -> Unit,
    onSaveLimits: (AppLimitsConfig) -> Unit
) {
    var maxUsersText by remember(stats.maxUsers) { mutableStateOf(stats.maxUsers.toString()) }
    var messagesText by remember(limits.messages) { mutableStateOf(limits.messages.toString()) }
    var imagesText by remember(limits.images) { mutableStateOf(limits.images.toString()) }
    var audioText by remember(limits.audio) { mutableStateOf(limits.audio.toString()) }
    var videoText by remember(limits.video) { mutableStateOf(limits.video.toString()) }
    var groupText by remember(limits.groupMessages) { mutableStateOf(limits.groupMessages.toString()) }
    var vipText by remember(limits.vipDailyLimit) { mutableStateOf(limits.vipDailyLimit.toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdiGlassCard(contentPadding = 16.dp) {
                Text("الحد الأقصى للمستخدمين", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(6.dp))
                Text("المستخدمون الحاليون: ${stats.totalUsers}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = maxUsersText,
                    onValueChange = { maxUsersText = it.filter(Char::isDigit).take(7) },
                    label = { Text("maxUsers") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                AdiGlowButton(
                    text = "حفظ الحد الأقصى",
                    icon = Icons.Rounded.Save,
                    onClick = { onSaveMaxUsers(maxUsersText.toIntOrNull()?.coerceAtLeast(1) ?: 100) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            AdiGlassCard(contentPadding = 16.dp) {
                Text("الحدود اليومية (app_config/limits)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField("الرسائل الخاصة / يوم", messagesText) { messagesText = it }
                    NumericField("الصور / يوم", imagesText) { imagesText = it }
                    NumericField("الصوتيات / يوم", audioText) { audioText = it }
                    NumericField("الفيديو / يوم", videoText) { videoText = it }
                    NumericField("رسائل المجموعات / يوم", groupText) { groupText = it }
                    NumericField("حد VIP اليومي", vipText) { vipText = it }
                }
                Spacer(Modifier.height(10.dp))
                AdiGlowButton(
                    text = "حفظ الحدود اليومية",
                    icon = Icons.Rounded.Save,
                    onClick = {
                        onSaveLimits(
                            AppLimitsConfig(
                                messages = messagesText.toIntOrNull()?.coerceAtLeast(1) ?: 200,
                                images = imagesText.toIntOrNull()?.coerceAtLeast(1) ?: 50,
                                audio = audioText.toIntOrNull()?.coerceAtLeast(1) ?: 30,
                                video = videoText.toIntOrNull()?.coerceAtLeast(1) ?: 10,
                                groupMessages = groupText.toIntOrNull()?.coerceAtLeast(1) ?: 100,
                                vipDailyLimit = vipText.toIntOrNull()?.coerceAtLeast(1) ?: 1000
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun NumericField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(6)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun AdminBroadcastTab(
    onSendNotification: (targetUid: String?, title: String, body: String, link: String, onSuccess: () -> Unit) -> Unit
) {
    var targetUid by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdiGlassCard(contentPadding = 16.dp) {
                Text("إرسال إشعار للجميع أو لمستخدم محدد", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetUid,
                    onValueChange = { targetUid = it },
                    label = { Text("UID المستخدم (اتركه فارغاً للإرسال للجميع)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("العنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(400) },
                    label = { Text("نص الإشعار") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it.take(300) },
                    label = { Text("رابط اختياري") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                AdiGlowButton(
                    text = "إرسال الإشعار",
                    icon = Icons.Rounded.Campaign,
                    onClick = {
                        onSendNotification(targetUid.trim().ifBlank { null }, title, body, link) {
                            title = ""
                            body = ""
                            link = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_send_notification_button")
                )
            }
        }
    }
}

@Composable
fun AdminSystemThemesTab(
    maintenanceEnabled: Boolean,
    remoteTheme: RemoteThemeConfig,
    onToggleMaintenance: (Boolean) -> Unit,
    onSaveRemoteTheme: (RemoteThemeConfig) -> Unit,
    onOpenUpdatesPanel: () -> Unit
) {
    var selectedTheme by remember(remoteTheme.defaultTheme) { mutableStateOf(remoteTheme.resolvedAccent()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdiGlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Build, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Column {
                            Text("وضع الصيانة", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("إيقاف التطبيق مؤقتاً لجميع المستخدمين", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Switch(checked = maintenanceEnabled, onCheckedChange = onToggleMaintenance)
                }
                Spacer(Modifier.height(12.dp))
                AdiGlowButton(
                    text = "إدارة التحديثات (forceUpdate / downloadUrl)",
                    icon = Icons.Rounded.SystemUpdate,
                    onClick = onOpenUpdatesPanel,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            AdiGlassCard(contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.ColorLens, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("التحكم بالثيمات عن بُعد (app_config/themes)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(10.dp))
                ThemeAccent.entries.forEach { accent ->
                    FilterChip(
                        selected = selectedTheme == accent,
                        onClick = { selectedTheme = accent },
                        label = { Text(accent.labelAr) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(10.dp))
                AdiGlowButton(
                    text = "تطبيق الثيم الافتراضي عن بُعد",
                    icon = Icons.Rounded.Save,
                    onClick = { onSaveRemoteTheme(remoteTheme.copy(defaultTheme = selectedTheme.name)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun AdminAuditLogTab(
    logs: List<AuditLogEntry>,
    onRefresh: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("سجل النشاطات (${logs.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث السجل")
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(logs, key = { it.id }) { entry ->
                AdiGlassCard(contentPadding = 10.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AdiBadgePill(entry.action, MaterialTheme.colorScheme.secondary)
                            Text(
                                text = AdiTimeFormatter.formatDateTime12h(Date(entry.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${entry.actorName}: ${entry.details}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
