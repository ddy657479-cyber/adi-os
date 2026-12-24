package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AdiModule
import com.example.data.CreativeEntry
import com.example.data.PersonalTask
import com.example.data.VaultItem

private data class CommandEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val action: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdiCommandPaletteSheet(
    tasks: List<PersonalTask>,
    vaultItems: List<VaultItem>,
    creativeEntries: List<CreativeEntry>,
    onOpenModule: (AdiModule) -> Unit,
    onRunHealthPing: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    val allEntries = remember(tasks, vaultItems, creativeEntries) {
        buildList {
            add(CommandEntry("mod_connect", "الاتصال الآمن ADI CONNECT", "محادثات خاصة ومجموعات فورية", "وحدة", Icons.Default.Forum) { onOpenModule(AdiModule.CONNECT) })
            add(CommandEntry("mod_personal", "المساحة الشخصية", "مؤقت التركيز والمهام اليومية", "وحدة", Icons.Default.SpaceDashboard) { onOpenModule(AdiModule.PERSONAL_SPACE) })
            add(CommandEntry("mod_vault", "الخزنة الرقمية", "الملاحظات والروابط والملفات", "وحدة", Icons.Default.FolderSpecial) { onOpenModule(AdiModule.DIGITAL_VAULT) })
            add(CommandEntry("mod_creative", "مختبر الإبداع", "توليد أفكار ومحتوى عبر Gemini", "وحدة", Icons.Default.AutoAwesome) { onOpenModule(AdiModule.CREATIVE_LAB) })
            add(CommandEntry("mod_media", "مركز الوسائط", "المعرض والترددات الصوتية المحيطية", "وحدة", Icons.Default.PlayCircle) { onOpenModule(AdiModule.MEDIA_CENTER) })
            add(CommandEntry("mod_secret", "المختبر السري", "التشفير، الأوراكل، ورادار الإشارات", "وحدة", Icons.Default.Science) { onOpenModule(AdiModule.SECRET_LAB) })
            add(CommandEntry("mod_profile", "الملف الشخصي", "الإنجازات والمستوى وبيانات الحساب", "وحدة", Icons.Default.Person) { onOpenModule(AdiModule.USER_PROFILE) })
            add(CommandEntry("mod_settings", "إعدادات النظام", "السمات اللونية والصوت والأمان", "وحدة", Icons.Default.Settings) { onOpenModule(AdiModule.SYSTEM_SETTINGS) })
            add(CommandEntry("act_ping", "تشغيل فحص النظام", "إرسال تقرير جاهزية إلى الإشعارات", "أمر", Icons.Default.VerifiedUser) { onRunHealthPing() })

            tasks.take(6).forEach { task ->
                add(CommandEntry("t_${task.id}", task.title, task.notes.ifBlank { "مهمة شخصية" }, "مهمة", Icons.Default.TaskAlt) { onOpenModule(AdiModule.PERSONAL_SPACE) })
            }
            vaultItems.take(6).forEach { item ->
                add(CommandEntry("v_${item.id}", item.title, item.content.take(60), "خزنة", Icons.Default.FolderSpecial) { onOpenModule(AdiModule.DIGITAL_VAULT) })
            }
            creativeEntries.take(4).forEach { c ->
                add(CommandEntry("c_${c.id}", c.prompt.take(50), c.output.take(60), "إبداع", Icons.Default.AutoAwesome) { onOpenModule(AdiModule.CREATIVE_LAB) })
            }
        }
    }

    val filtered = remember(allEntries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allEntries
        else allEntries.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.badge.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Text(
                text = "موجه أوامر ADI OS",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("ابحث في الوحدات والمهام والخزنة والإبداعات...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_palette_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                items(filtered, key = { it.id }) { entry ->
                    AdiGlassCard(
                        onClick = {
                            entry.action()
                            onDismiss()
                        },
                        contentPadding = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = entry.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    entry.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            AdiBadgePill(entry.badge, MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}
