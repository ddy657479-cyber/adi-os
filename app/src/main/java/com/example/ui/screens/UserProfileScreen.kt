package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.data.UserProfile
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

private data class AchievementItem(
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val icon: ImageVector
)

private data class ActivityBar(
    val label: String,
    val value: Int,
    val xpEach: Int,
    val icon: ImageVector,
    val useSecondary: Boolean = false
) {
    val xpTotal: Int get() = value * xpEach
}

@Composable
fun UserProfileScreen(
    profile: UserProfile?,
    publicUsername: String,
    photoUrl: String?,
    completedTasks: Int,
    vaultCount: Int,
    creativeCount: Int,
    mediaCount: Int,
    secretLogCount: Int,
    onSaveProfile: (
        displayName: String,
        codename: String,
        bio: String,
        photoUrl: String?,
        bannerUrl: String?,
        bannerOffsetY: Double?,
        bannerZoom: Double?
    ) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val bgColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var codename by remember(profile?.codename) { mutableStateOf(profile?.codename ?: "ADI-USER") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var customPhotoUrl by remember(profile?.photoUrl, photoUrl) {
        mutableStateOf(profile?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl.orEmpty())
    }
    var bannerUrl by remember(profile?.bannerUrl) { mutableStateOf(profile?.bannerUrl.orEmpty()) }
    var bannerOffsetY by remember(profile?.bannerOffsetY) { mutableDoubleStateOf(profile?.bannerOffsetY ?: 0.0) }
    var bannerZoom by remember(profile?.bannerZoom) { mutableDoubleStateOf(profile?.bannerZoom ?: 1.0) }
    var pendingBannerUri by remember { mutableStateOf<Uri?>(null) }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pendingBannerUri = uri }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { encoded ->
                        customPhotoUrl = encoded
                        onSaveProfile(displayName, codename, bio, encoded, bannerUrl, bannerOffsetY, bannerZoom)
                    }
                    .onFailure {
                        Toast.makeText(context, it.localizedMessage ?: "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val totalXp = remember(completedTasks, vaultCount, creativeCount, mediaCount, secretLogCount) {
        completedTasks * 30 + vaultCount * 20 + creativeCount * 40 + mediaCount * 15 + secretLogCount * 25
    }
    val level = (totalXp / 150) + 1
    val xpIntoLevel = totalXp % 150
    val levelProgress = (xpIntoLevel / 150f).coerceIn(0f, 1f)
    val xpToNextLevel = 150 - xpIntoLevel

    val achievements = remember(completedTasks, vaultCount, creativeCount, mediaCount, secretLogCount, totalXp) {
        listOf(
            AchievementItem("منظّم النواة", "أنجز 3 مهام داخل المساحة الشخصية", completedTasks >= 3, Icons.Default.CheckCircle),
            AchievementItem("حارس الخزنة", "احفظ 3 عناصر داخل الخزنة الرقمية", vaultCount >= 3, Icons.Default.FolderSpecial),
            AchievementItem("صانع الأفكار", "ولّد واحفظ أول محتوى في مختبر الإبداع", creativeCount >= 1, Icons.Default.AutoAwesome),
            AchievementItem("منسّق الوسائط", "أضف 2 من الصور أو الروابط الصوتية", mediaCount >= 2, Icons.Default.PermMedia),
            AchievementItem("عالم المختبر", "سجّل تجربتين في المختبر السري", secretLogCount >= 2, Icons.Default.Science),
            AchievementItem("أسطورة ADI", "اجمع 300 نقطة خبرة XP عبر وحدات النظام", totalXp >= 300, Icons.Default.WorkspacePremium)
        )
    }

    val activityBars = remember(completedTasks, vaultCount, creativeCount, mediaCount, secretLogCount) {
        listOf(
            ActivityBar("المهام المنجزة", completedTasks, 30, Icons.Default.CheckCircle, false),
            ActivityBar("الخزنة الرقمية", vaultCount, 20, Icons.Default.FolderSpecial, true),
            ActivityBar("مختبر الإبداع", creativeCount, 40, Icons.Default.AutoAwesome, false),
            ActivityBar("مركز الوسائط", mediaCount, 15, Icons.Default.PermMedia, true),
            ActivityBar("المختبر السري", secretLogCount, 25, Icons.Default.Science, false)
        )
    }
    val maxBarXp = remember(activityBars) { activityBars.maxOfOrNull { it.xpTotal }?.coerceAtLeast(1) ?: 1 }
    val unlockedCount = remember(achievements) { achievements.count { it.unlocked } }

    val shareProfileCard: () -> Unit = {
        val text = buildString {
            appendLine("هوية ADI OS")
            appendLine("الاسم: ${profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI"}")
            appendLine("الرمز: ${profile?.codename ?: "ADI-USER"}")
            appendLine("المستوى: $level ($totalXp XP)")
            appendLine("الإنجازات المفتوحة: $unlockedCount/${achievements.size}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة بطاقة الملف الشخصي"))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(top = 0.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Full-Bleed Edge-to-Edge Banner + Overlapping Avatar + Identity Section
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(268.dp)
                ) {
                    // Edge-to-edge cover image / gradient banner (zero side margins)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(224.dp)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer,
                                        bgColor
                                    )
                                )
                            )
                            .clickable {
                                bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .testTag("profile_banner_box")
                    ) {
                        if (bannerUrl.isNotBlank()) {
                            ProfileBannerImage(
                                bannerUrl = bannerUrl,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        // Top subtle scrim for crisp floating icon contrast
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent)
                                    )
                                )
                        )
                        // Smooth bottom vertical gradient blending banner into dark background
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            bgColor.copy(alpha = 0.58f),
                                            bgColor
                                        )
                                    )
                                )
                        )
                        // Floating top action buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.48f))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                    .testTag("module_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "رجوع",
                                    tint = Color.White
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.48f))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .testTag("profile_pick_banner_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddPhotoAlternate,
                                        contentDescription = "تغيير صورة الغلاف",
                                        tint = Color.White
                                    )
                                }
                                if (bannerUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            bannerUrl = ""
                                            bannerOffsetY = 0.0
                                            bannerZoom = 1.0
                                            onSaveProfile(displayName, codename, bio, customPhotoUrl, "", 0.0, 1.0)
                                        },
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.48f))
                                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "حذف صورة الغلاف",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = shareProfileCard,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.48f))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .testTag("profile_share_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "مشاركة البطاقة",
                                        tint = primary
                                    )
                                }
                            }
                        }
                    }

                    // Overlapping 88.dp Avatar anchored cleanly on bottom-start (right in RTL)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 18.dp)
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(bgColor)
                            .padding(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.2.dp, primary, CircleShape)
                                .clickable {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (customPhotoUrl.isNotBlank()) {
                                val bmp = remember(customPhotoUrl) {
                                    if (customPhotoUrl.startsWith("data:image/")) {
                                        ConnectMediaHelper.decodeDataUriBitmap(customPhotoUrl)
                                    } else null
                                }
                                AsyncImage(
                                    model = bmp ?: customPhotoUrl,
                                    contentDescription = "صورة المستخدم",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(primary)
                                .border(2.dp, bgColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "تغيير الصورة الشخصية",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Level badge beside avatar at bottom-end (left in RTL)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 18.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AdiBadgePill("المستوى $level", primary)
                        AdiBadgePill("$unlockedCount/${achievements.size} إنجاز", secondary)
                    }
                }

                // Identity Info + Balanced Action Pills
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = buildString {
                                if (publicUsername.isNotBlank()) {
                                    append("@$publicUsername")
                                    if (!profile?.codename.isNullOrBlank()) append("  ·  ")
                                }
                                append(profile?.codename ?: "ADI-USER")
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!profile?.bio.isNullOrBlank()) {
                        Text(
                            text = profile?.bio.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = {
                                scope.launch { listState.animateScrollToItem(2) }
                            },
                            shape = RoundedCornerShape(50.dp),
                            color = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تعديل الملف", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Surface(
                            onClick = shareProfileCard,
                            shape = RoundedCornerShape(50.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(50.dp))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مشاركة الهوية", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }

        // Expanded Activity Distribution synced harmoniously with Level & XP progress
        item {
            val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AdiGlassCard(
                    accentBorder = primary.copy(alpha = 0.48f),
                    contentPadding = 18.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "توزيع نشاطك عبر الوحدات",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "يتزامن تلقائياً مع مستواك ونقاط الخبرة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "$totalXp XP",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tertiary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Unified Level & XP Progress Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "التقدم نحو المستوى ${level + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = primary
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "$xpIntoLevel / 150 XP  ·  متبقٍ $xpToNextLevel",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        drawRoundRect(
                            color = track,
                            size = Size(size.width, size.height),
                            cornerRadius = CornerRadius(20f, 20f)
                        )
                        if (levelProgress > 0f) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(primary, secondary, tertiary)
                                ),
                                size = Size((size.width * levelProgress).coerceAtLeast(14f), size.height),
                                cornerRadius = CornerRadius(20f, 20f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Expanded Module Activity Bars with count, XP contribution, and % share
                    activityBars.forEachIndexed { idx, bar ->
                        val ratio = (bar.xpTotal.toFloat() / maxBarXp.toFloat()).coerceIn(0f, 1f)
                        val sharePct = if (totalXp > 0) ((bar.xpTotal * 100f) / totalXp).toInt() else 0
                        val barAccent = if (bar.useSecondary) secondary else primary

                        Column(modifier = Modifier.padding(vertical = 7.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = bar.icon,
                                        contentDescription = null,
                                        tint = barAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = bar.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "(${bar.value})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "+${bar.xpTotal} XP · $sharePct%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = barAccent
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                            ) {
                                drawRoundRect(
                                    color = track,
                                    size = Size(size.width, size.height),
                                    cornerRadius = CornerRadius(16f, 16f)
                                )
                                if (ratio > 0f) {
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            colors = if (bar.useSecondary) {
                                                listOf(secondary.copy(alpha = 0.72f), secondary, tertiary)
                                            } else {
                                                listOf(primary.copy(alpha = 0.72f), primary, tertiary)
                                            }
                                        ),
                                        size = Size((size.width * ratio).coerceAtLeast(14f), size.height),
                                        cornerRadius = CornerRadius(16f, 16f)
                                    )
                                }
                            }
                        }
                        if (idx < activityBars.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
        }

        // Editable Profile Form (index 2 for smooth scroll from "تعديل الملف")
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AdiGlassCard(contentPadding = 16.dp) {
                    Text("تعديل بياناتك الشخصية", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(60) },
                        label = { Text("الاسم المعروض") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = codename,
                        onValueChange = { codename = it.take(30) },
                        label = { Text("الاسم الرمزي (Codename)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(240) },
                        label = { Text("نبذة عنك") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    AdiGlowButton(
                        text = "حفظ التغييرات",
                        icon = Icons.Default.Save,
                        onClick = { onSaveProfile(displayName, codename, bio, customPhotoUrl, bannerUrl, bannerOffsetY, bannerZoom) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_save_button")
                    )
                }
            }
        }

        // Achievements Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.EmojiEvents, null, tint = primary)
                    Text("الإنجازات المحققة", style = MaterialTheme.typography.titleLarge)
                }
                AdiBadgePill("$unlockedCount/${achievements.size}", primary)
            }
        }
        items(achievements) { ach ->
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AdiGlassCard(
                    accentBorder = if (ach.unlocked) primary.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (ach.unlocked) ach.icon else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (ach.unlocked) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ach.title, style = MaterialTheme.typography.titleMedium)
                            Text(ach.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AdiBadgePill(
                            text = if (ach.unlocked) "مفتوح" else "مغلق",
                            color = if (ach.unlocked) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Sign Out
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AdiGlowButton(
                    text = "تسجيل الخروج الآمن",
                    icon = Icons.AutoMirrored.Filled.Logout,
                    secondaryStyle = true,
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_sign_out_button")
                )
            }
        }
    }

    pendingBannerUri?.let { uri ->
        BannerCropDialog(
            sourceUri = uri,
            initialOffsetY = bannerOffsetY.toFloat(),
            initialZoom = bannerZoom.toFloat(),
            onApply = { encoded, offY, zm ->
                bannerUrl = encoded
                bannerOffsetY = offY.toDouble()
                bannerZoom = zm.toDouble()
                pendingBannerUri = null
                onSaveProfile(displayName, codename, bio, customPhotoUrl, encoded, offY.toDouble(), zm.toDouble())
            },
            onDismiss = { pendingBannerUri = null }
        )
    }
}
