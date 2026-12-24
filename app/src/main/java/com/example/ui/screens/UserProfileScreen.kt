package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.UserProfile
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily

private data class AchievementItem(
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val icon: ImageVector
)

private data class ActivityBar(
    val label: String,
    val value: Int,
    val useSecondary: Boolean = false
)

@Composable
fun UserProfileScreen(
    profile: UserProfile?,
    userEmail: String?,
    photoUrl: String?,
    completedTasks: Int,
    vaultCount: Int,
    creativeCount: Int,
    mediaCount: Int,
    secretLogCount: Int,
    onSaveProfile: (String, String, String) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var codename by remember(profile?.codename) { mutableStateOf(profile?.codename ?: "ADI-USER") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }

    val totalXp = remember(completedTasks, vaultCount, creativeCount, mediaCount, secretLogCount) {
        completedTasks * 30 + vaultCount * 20 + creativeCount * 40 + mediaCount * 15 + secretLogCount * 25
    }
    val level = (totalXp / 150) + 1
    val levelProgress = (totalXp % 150) / 150f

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
            ActivityBar("المهام المنجزة", completedTasks, false),
            ActivityBar("الخزنة الرقمية", vaultCount, true),
            ActivityBar("مختبر الإبداع", creativeCount, false),
            ActivityBar("مركز الوسائط", mediaCount, true),
            ActivityBar("المختبر السري", secretLogCount, false)
        )
    }
    val maxBarValue = remember(activityBars) { activityBars.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1 }

    val shareProfileCard: () -> Unit = {
        val text = buildString {
            appendLine("هوية ADI OS")
            appendLine("الاسم: ${profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI"}")
            appendLine("الرمز: ${profile?.codename ?: "ADI-USER"}")
            appendLine("المستوى: $level ($totalXp XP)")
            appendLine("الإنجازات المفتوحة: ${achievements.count { it.unlocked }}/${achievements.size}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة بطاقة الملف الشخصي"))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "الملف الشخصي",
            codeEn = "USER PROFILE",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = shareProfileCard,
                    modifier = Modifier.testTag("profile_share_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = "مشاركة البطاقة", tint = MaterialTheme.colorScheme.primary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Identity Header Card
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                    contentPadding = 18.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = "صورة المستخدم",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = profile?.codename ?: "ADI-USER",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!userEmail.isNullOrBlank()) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المستوى $level", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "$totalXp XP",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { levelProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    )
                }
            }

            // Activity Distribution Bar Chart (Canvas)
            item {
                val primary = MaterialTheme.colorScheme.primary
                val secondary = MaterialTheme.colorScheme.secondary
                val tertiary = MaterialTheme.colorScheme.tertiary
                val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)

                AdiGlassCard(
                    accentBorder = secondary.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Text("توزيع نشاطك عبر الوحدات", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(12.dp))
                    activityBars.forEach { bar ->
                        val ratio = (bar.value.toFloat() / maxBarValue.toFloat()).coerceIn(0f, 1f)
                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(bar.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "${bar.value}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (bar.useSecondary) secondary else primary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                            ) {
                                drawRoundRect(
                                    color = track,
                                    size = Size(size.width, size.height),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                if (ratio > 0f) {
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            colors = if (bar.useSecondary) listOf(secondary.copy(alpha = 0.7f), secondary)
                                            else listOf(primary.copy(alpha = 0.7f), tertiary)
                                        ),
                                        size = Size((size.width * ratio).coerceAtLeast(10f), size.height),
                                        cornerRadius = CornerRadius(12f, 12f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Editable Profile Form
            item {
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
                    Spacer(modifier = Modifier.height(12.dp))
                    AdiGlowButton(
                        text = "حفظ التغييرات",
                        icon = Icons.Default.Save,
                        onClick = { onSaveProfile(displayName, codename, bio) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_save_button")
                    )
                }
            }

            // Achievements
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary)
                        Text("الإنجازات المحققة", style = MaterialTheme.typography.titleLarge)
                    }
                    AdiBadgePill("${achievements.count { it.unlocked }}/${achievements.size}", MaterialTheme.colorScheme.primary)
                }
            }
            items(achievements) { ach ->
                AdiGlassCard(
                    accentBorder = if (ach.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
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
                            tint = if (ach.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ach.title, style = MaterialTheme.typography.titleMedium)
                            Text(ach.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AdiBadgePill(
                            text = if (ach.unlocked) "مفتوح" else "مغلق",
                            color = if (ach.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Sign Out
            item {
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
}
