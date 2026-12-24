package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CreativeEntry
import com.example.data.CreativeMode
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiErrorBanner
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.viewmodel.AiPanelState

private val quickInspirationPrompts = listOf(
    "تطبيق موسيقي مستقبلي بإضاءة زمردية",
    "مشهد افتتاحي لفيلم خيال علمي عربي",
    "نظام عادات يومي ذكي بأسلوب سينمائي",
    "منشور إطلاق منتج فاخر وغامض"
)

@Composable
fun CreativeLabScreen(
    aiState: AiPanelState,
    savedEntries: List<CreativeEntry>,
    onGenerate: (CreativeMode, String) -> Unit,
    onSaveEntry: (CreativeMode, String, String) -> Unit,
    onSaveToVault: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedMode by remember { mutableStateOf(CreativeMode.IDEA) }
    var prompt by remember { mutableStateOf("") }
    var archiveQuery by remember { mutableStateOf("") }
    var archiveModeFilter by remember { mutableStateOf<CreativeMode?>(null) }

    val filteredEntries = remember(savedEntries, archiveQuery, archiveModeFilter) {
        savedEntries.filter { entry ->
            val modeOk = archiveModeFilter == null || CreativeMode.fromRaw(entry.mode) == archiveModeFilter
            val q = archiveQuery.trim().lowercase()
            val queryOk = q.isEmpty() || entry.prompt.lowercase().contains(q) || entry.output.lowercase().contains(q)
            modeOk && queryOk
        }
    }

    val previewArt = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_adi_creative)
    } else null

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "مختبر الإبداع",
            codeEn = "CREATIVE LAB",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.img_adi_creative,
                        contentDescription = "صورة مختبر الإبداع",
                        placeholder = previewArt,
                        error = previewArt,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.85f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        AdiBadgePill("مدعوم بـ Firebase AI Logic", MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "حوّل فكرتك إلى مفهوم سينمائي متكامل",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            // Input Studio
            item {
                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Text(
                        text = "اختر نمط التوليد",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CreativeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode },
                                label = { Text(mode.labelAr) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "أفكار سريعة للإلهام",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickInspirationPrompts.forEach { idea ->
                            FilterChip(
                                selected = prompt == idea,
                                onClick = { prompt = idea },
                                label = { Text(idea) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it.take(1000) },
                        label = { Text("اكتب فكرتك أو موضوعك...") },
                        placeholder = { Text("مثال: تطبيق موسيقي مستقبلي بإضاءة نيون زمردية") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("creative_prompt_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    AdiGlowButton(
                        text = "توليد عبر Gemini",
                        icon = Icons.Default.AutoAwesome,
                        loading = aiState is AiPanelState.Loading,
                        onClick = { onGenerate(selectedMode, prompt) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("creative_generate_button")
                    )
                }
            }

            // Live AI Result Panel
            if (aiState !is AiPanelState.Idle) {
                item {
                    AdiGlassCard(
                        accentBorder = when (aiState) {
                            is AiPanelState.Error -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                        },
                        contentPadding = 16.dp
                    ) {
                        when (aiState) {
                            AiPanelState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("جاري التوليد المباشر من النواة السحابية...", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            is AiPanelState.Streaming -> {
                                AdiBadgePill("بث مباشر...", MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = aiState.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            is AiPanelState.Success -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AdiBadgePill("مكتمل", MaterialTheme.colorScheme.primary)
                                    Row {
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(aiState.text))
                                                Toast.makeText(context, "تم نسخ المحتوى", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "نسخ", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(
                                            onClick = {
                                                val send = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, aiState.text)
                                                }
                                                context.startActivity(Intent.createChooser(send, "مشاركة الإبداع"))
                                            }
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = "مشاركة", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = aiState.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val expanded = "وسّع الفكرة التالية بتفاصيل تنفيذية ومشاهد أعمق:\n${aiState.text.take(600)}"
                                            prompt = expanded.take(1000)
                                            onGenerate(selectedMode, expanded)
                                        },
                                        leadingIcon = { Icon(Icons.Default.UnfoldMore, null, Modifier.size(16.dp)) },
                                        label = { Text("توسيع الفكرة") },
                                        modifier = Modifier.testTag("creative_expand_chip")
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val summary = "لخّص المحتوى التالي في 3 نقاط تنفيذية مركزة:\n${aiState.text.take(600)}"
                                            prompt = summary.take(1000)
                                            onGenerate(selectedMode, summary)
                                        },
                                        leadingIcon = { Icon(Icons.Default.Compress, null, Modifier.size(16.dp)) },
                                        label = { Text("تلخيص") },
                                        modifier = Modifier.testTag("creative_summarize_chip")
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AdiGlowButton(
                                        text = "حفظ بالأرشيف",
                                        icon = Icons.Default.BookmarkAdd,
                                        secondaryStyle = true,
                                        onClick = { onSaveEntry(selectedMode, aiState.prompt, aiState.text) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("creative_save_button")
                                    )
                                    AdiGlowButton(
                                        text = "نقل إلى الخزنة",
                                        icon = Icons.Default.FolderSpecial,
                                        onClick = { onSaveToVault(aiState.prompt, aiState.text) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("creative_move_to_vault_button")
                                    )
                                }
                            }
                            is AiPanelState.Error -> {
                                AdiErrorBanner(message = aiState.message)
                            }
                            AiPanelState.Idle -> Unit
                        }
                    }
                }
            }

            // Archive Header & Search/Filter
            item {
                Text(
                    text = "أرشيف أفكارك المحفوظة (${filteredEntries.size}/${savedEntries.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (savedEntries.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = archiveQuery,
                        onValueChange = { archiveQuery = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (archiveQuery.isNotEmpty()) {
                                IconButton(onClick = { archiveQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        placeholder = { Text("ابحث داخل أرشيف الإبداع...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("creative_archive_search")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = archiveModeFilter == null,
                            onClick = { archiveModeFilter = null },
                            label = { Text("الكل (${savedEntries.size})") }
                        )
                        CreativeMode.entries.forEach { mode ->
                            val count = savedEntries.count { CreativeMode.fromRaw(it.mode) == mode }
                            FilterChip(
                                selected = archiveModeFilter == mode,
                                onClick = { archiveModeFilter = if (archiveModeFilter == mode) null else mode },
                                label = { Text("${mode.labelAr} ($count)") }
                            )
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item {
                    AdiEmptyState(
                        icon = Icons.Default.AutoAwesome,
                        title = if (savedEntries.isEmpty()) "لا توجد إبداعات محفوظة بعد" else "لا توجد نتائج مطابقة",
                        subtitle = if (savedEntries.isEmpty()) {
                            "ولّد أول فكرة أو مشهد عبر Gemini واحفظه للرجوع إليه في أي وقت."
                        } else {
                            "جرّب تعديل عبارة البحث أو تصفية نمط التوليد."
                        }
                    )
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    val mode = CreativeMode.fromRaw(entry.mode)
                    AdiGlassCard(contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AdiBadgePill(mode.labelAr, MaterialTheme.colorScheme.primary)
                            Row {
                                IconButton(
                                    onClick = { onSaveToVault(entry.prompt, entry.output) }
                                ) {
                                    Icon(Icons.Default.FolderSpecial, contentDescription = "نقل إلى الخزنة", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(entry.output))
                                        Toast.makeText(context, "تم نسخ الفكرة", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "نسخ", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "${entry.prompt}\n\n${entry.output}")
                                        }
                                        context.startActivity(Intent.createChooser(send, "مشاركة الفكرة"))
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.prompt,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = entry.output,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
