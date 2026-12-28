package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AdiTimeFormatter
import com.example.core.AmbientTrack
import com.example.data.AdiModule
import com.example.data.AdiNotification
import com.example.data.CreativeEntry
import com.example.data.NotificationCategory
import com.example.data.PersonalTask
import com.example.data.UserProfile
import com.example.data.VaultItem
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiCommandPaletteSheet
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.FocusTimerState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ModuleShortcut(
    val module: AdiModule,
    val subtitleAr: String,
    val icon: ImageVector,
    val useSecondary: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    profile: UserProfile?,
    displayNameFallback: String,
    photoUrl: String?,
    tasks: List<PersonalTask>,
    vaultItems: List<VaultItem>,
    creativeEntries: List<CreativeEntry>,
    mediaCount: Int,
    secretLogCount: Int,
    connectRoomCount: Int = 0,
    connectUnreadCount: Int = 0,
    notifications: List<AdiNotification>,
    timerState: FocusTimerState,
    activeAmbient: AmbientTrack?,
    onToggleTimer: () -> Unit,
    onStopAmbient: () -> Unit,
    onOpenModule: (AdiModule) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearNotifications: () -> Unit,
    onRunHealthPing: () -> Unit,
    onOpenDrawer: () -> Unit = {}
) {
    var now by remember { mutableStateOf(Date()) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var unreadOnly by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000L)
        }
    }

    val timeClockStr = remember(now) { AdiTimeFormatter.clockOnly12h(now, includeSeconds = true) }
    val timePeriodStr = remember(now) { AdiTimeFormatter.periodAr(now) }
    val dateStr = remember(now) { SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(now) }
    val greeting = remember(now) {
        val hour = SimpleDateFormat("HH", Locale.US).format(now).toIntOrNull() ?: 12
        when (hour) {
            in 5..11 -> "صباح الإلهام"
            in 12..16 -> "طاب يومك"
            in 17..21 -> "مساء الهدوء"
            else -> "ليلة الإبداع"
        }
    }

    val activeTaskCount = remember(tasks) { tasks.count { !it.done } }
    val completedTaskCount = remember(tasks) { tasks.count { it.done } }
    val completionRatio = remember(tasks) {
        if (tasks.isEmpty()) 0f else completedTaskCount.toFloat() / tasks.size.toFloat()
    }
    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val userName = profile?.displayName?.takeIf { it.isNotBlank() } ?: displayNameFallback

    val modules = remember(activeTaskCount, vaultItems.size, creativeEntries.size, mediaCount, secretLogCount) {
        listOf(
            ModuleShortcut(AdiModule.PERSONAL_SPACE, "$activeTaskCount مهام نشطة · مؤقت تركيز", Icons.Default.SpaceDashboard),
            ModuleShortcut(AdiModule.DIGITAL_VAULT, "${vaultItems.size} عناصر محفوظة في الخزنة", Icons.Default.FolderSpecial, useSecondary = true),
            ModuleShortcut(AdiModule.CREATIVE_LAB, "${creativeEntries.size} أفكار مولدة بالذكاء", Icons.Default.AutoAwesome),
            ModuleShortcut(AdiModule.MEDIA_CENTER, "$mediaCount وسائط · صوتيات محيطية", Icons.Default.PlayCircle, useSecondary = true),
            ModuleShortcut(AdiModule.SECRET_LAB, "$secretLogCount تجارب · أوراكل وتشفير", Icons.Default.Science, useSecondary = true),
            ModuleShortcut(AdiModule.USER_PROFILE, "الشارات والإنجازات والحساب", Icons.Default.Person),
            ModuleShortcut(AdiModule.SYSTEM_SETTINGS, "المظهر والصوت والأمان السحابي", Icons.Default.Settings)
        )
    }

    val previewHero = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_adi_hero)
    } else null
    val previewConnect = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_adi_connect)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Command Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenModule(AdiModule.USER_PROFILE) }
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = "صورة الحساب",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(Icons.Default.Person, "الحساب", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Column {
                        Text(
                            text = "$greeting، $userName",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = profile?.codename ?: "ADI-CORE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { showNotificationsSheet = true },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), CircleShape)
                            .testTag("notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                        Text("$unreadCount", color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, "مركز الإشعارات", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), CircleShape)
                            .testTag("dashboard_menu_button")
                    ) {
                        Icon(Icons.Default.Menu, "القائمة الجانبية", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Hero Clock & Atmospheric Deck
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                            )
                        ),
                        RoundedCornerShape(26.dp)
                    )
            ) {
                AsyncImage(
                    model = R.drawable.img_adi_hero,
                    contentDescription = "بانر لوحة تحكم ADI OS",
                    placeholder = previewHero,
                    error = previewHero,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.82f),
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AdiBadgePill("الجلسة محمية ونشطة", MaterialTheme.colorScheme.primary)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text("ADI OS v2.1", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }

                    Column {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = timeClockStr,
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1
                                )
                                Text(
                                    text = timePeriodStr,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                        }
                        Text(dateStr, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Quick Command Palette Trigger Pill
        item {
            AdiGlassCard(
                accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                onClick = { showCommandPalette = true },
                contentPadding = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_command_palette")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "ابحث أو افتح وحدة أو عنصراً فوراً...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    AdiBadgePill("أوامر سريعة", MaterialTheme.colorScheme.secondary)
                }
            }
        }

        // Live Focus / Ambient Mini-Bar (only shown when active!)
        item {
            AnimatedVisibility(visible = timerState.running || activeAmbient != null) {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (timerState.running) {
                            Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary)
                            val m = timerState.remainingSeconds / 60
                            val s = timerState.remainingSeconds % 60
                            Column(modifier = Modifier.weight(1f)) {
                                Text("جلسة التركيز نشطة", style = MaterialTheme.typography.titleMedium)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "%02d:%02d".format(m, s),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = onToggleTimer) {
                                Icon(Icons.Default.Pause, "إيقاف مؤقت", tint = MaterialTheme.colorScheme.primary)
                            }
                        } else if (activeAmbient != null) {
                            Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.secondary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("تردد محيطي يعمل الآن", style = MaterialTheme.typography.titleMedium)
                                Text(activeAmbient.labelAr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                            }
                            IconButton(onClick = onStopAmbient) {
                                Icon(Icons.Default.Stop, "إيقاف الصوت", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Live Telemetry Metrics Row + Completion Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile("مهام نشطة", "$activeTaskCount", MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    onOpenModule(AdiModule.PERSONAL_SPACE)
                }
                MetricTile("الخزنة", "${vaultItems.size}", MaterialTheme.colorScheme.secondary, Modifier.weight(1f)) {
                    onOpenModule(AdiModule.DIGITAL_VAULT)
                }
                MetricTile("إبداعات", "${creativeEntries.size}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f)) {
                    onOpenModule(AdiModule.CREATIVE_LAB)
                }
            }
            if (tasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                AdiGlassCard(contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تقدم إنجاز مهامك اليوم", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                "${(completionRatio * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { completionRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    )
                }
            }
        }

        // Section Label
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الوحدات الداخلية", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                TextButton(
                    onClick = onRunHealthPing,
                    modifier = Modifier.testTag("health_ping_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("فحص النظام", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Featured ADI CONNECT Module Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                            )
                        ),
                        RoundedCornerShape(22.dp)
                    )
                    .clickable { onOpenModule(AdiModule.CONNECT) }
                    .testTag("module_card_connect")
            ) {
                AsyncImage(
                    model = R.drawable.img_adi_connect,
                    contentDescription = "وحدة ADI CONNECT للدردشة الخاصة",
                    placeholder = previewConnect,
                    error = previewConnect,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.88f),
                                    Color.Black.copy(alpha = 0.62f),
                                    Color.Black.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        BadgedBox(
                            badge = {
                                if (connectUnreadCount > 0) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                        Text("$connectUnreadCount", color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Forum, "ADI CONNECT", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "ADI CONNECT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            AdiBadgePill(
                                text = if (connectUnreadCount > 0) "$connectUnreadCount رسائل جديدة" else "فوري ومؤمّن",
                                color = if (connectUnreadCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "الاتصال الآمن والدردشة الفورية",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (connectRoomCount > 0) "$connectRoomCount محادثات ومجموعات نشطة" else "محادثات خاصة · مجموعات · دعوات فورية",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "فتح ADI CONNECT",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2-Column Module Grid
        items(modules.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { item ->
                    val accent = if (item.useSecondary) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    AdiGlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("module_card_${item.module.name.lowercase()}"),
                        accentBorder = accent.copy(alpha = 0.46f),
                        onClick = { onOpenModule(item.module) },
                        contentPadding = 14.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, item.module.titleAr, tint = accent, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = item.module.codeEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.module.titleAr,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.subtitleAr,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (pair.size == 1) {
                    AdiGlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_ai_card"),
                        accentBorder = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.48f),
                        onClick = { onOpenModule(AdiModule.CREATIVE_LAB) },
                        contentPadding = 14.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Psychology, "بدء جلسة إبداعية", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text("QUICK LAUNCH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("جلسة إبداع فورية", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("اطلق فكرة جديدة عبر محرك Gemini", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showCommandPalette) {
        AdiCommandPaletteSheet(
            tasks = tasks,
            vaultItems = vaultItems,
            creativeEntries = creativeEntries,
            onOpenModule = onOpenModule,
            onRunHealthPing = onRunHealthPing,
            onDismiss = { showCommandPalette = false }
        )
    }

    if (showNotificationsSheet) {
        val displayed = remember(notifications, unreadOnly) {
            if (unreadOnly) notifications.filter { !it.read } else notifications
        }
        ModalBottomSheet(
            onDismissRequest = { showNotificationsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "مركز الإشعارات ($unreadCount غير مقروء)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row {
                        IconButton(onClick = onMarkAllRead) {
                            Icon(Icons.Default.DoneAll, "تحديد الكل كمقروء", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onClearNotifications) {
                            Icon(Icons.Default.DeleteSweep, "مسح الإشعارات", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                FilterChip(
                    selected = unreadOnly,
                    onClick = { unreadOnly = !unreadOnly },
                    label = { Text("غير المقروء فقط") }
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (displayed.isEmpty()) {
                    AdiEmptyState(
                        icon = Icons.Default.CheckCircle,
                        title = "لا توجد إشعارات حالياً",
                        subtitle = "ستظهر هنا تنبيهات الأمان والمختبر وفحوصات النظام."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        modifier = Modifier.height(320.dp)
                    ) {
                        items(displayed, key = { it.id }) { notif ->
                            val cat = NotificationCategory.fromRaw(notif.category)
                            AdiGlassCard(
                                accentBorder = if (!notif.read) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                onClick = { if (!notif.read) onMarkNotificationRead(notif.id) },
                                contentPadding = 12.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(notif.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AdiBadgePill(cat.labelAr, MaterialTheme.colorScheme.secondary)
                                        if (!notif.read) AdiBadgePill("جديد", MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                notif.createdAt?.toDate()?.let { createdDate ->
                                    Spacer(modifier = Modifier.height(6.dp))
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = AdiTimeFormatter.formatRoomTimestamp(createdDate),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp
                                            ),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    AdiGlassCard(
        modifier = modifier,
        accentBorder = accent.copy(alpha = 0.45f),
        onClick = onClick,
        contentPadding = 12.dp
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                color = accent
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
