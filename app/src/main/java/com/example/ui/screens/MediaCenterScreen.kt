package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.AmbientTrack
import com.example.data.MediaItem
import com.example.data.MediaKind
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun MediaCenterScreen(
    mediaItems: List<MediaItem>,
    activeAmbient: AmbientTrack?,
    onToggleAmbient: (AmbientTrack) -> Unit,
    onAddMedia: (String, MediaKind, String, String) -> Unit,
    onUpdateMedia: (String, String, String) -> Unit,
    onDeleteMedia: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showAddUrlDialog by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    var editingItem by remember { mutableStateOf<MediaItem?>(null) }
    var selectedKindFilter by remember { mutableStateOf<MediaKind?>(null) }

    val filteredMedia = remember(mediaItems, selectedKindFilter) {
        if (selectedKindFilter == null) mediaItems
        else mediaItems.filter { MediaKind.fromRaw(it.mediaType) == selectedKindFilter }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Temporary read permission still works for session preview
            }
            val mime = context.contentResolver.getType(uri).orEmpty()
            val kind = if (mime.startsWith("video")) MediaKind.VIDEO else MediaKind.IMAGE
            onAddMedia(
                if (kind == MediaKind.VIDEO) "مقطع فيديو" else "صورة مختارة",
                kind,
                uri.toString(),
                "تم الاستيراد عبر منتقي الوسائط الآمن"
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "مركز الوسائط",
            codeEn = "MEDIA CENTER",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = { showAddUrlDialog = true },
                    modifier = Modifier.testTag("media_add_link_button")
                ) {
                    Icon(Icons.Default.AddLink, contentDescription = "إضافة رابط وسائط", tint = MaterialTheme.colorScheme.secondary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Ambient Sound Synthesizer + Live Equalizer
            item {
                val primary = MaterialTheme.colorScheme.primary
                val secondary = MaterialTheme.colorScheme.secondary
                val eqPhase = if (activeAmbient == null) {
                    0f
                } else {
                    val infinite = rememberInfiniteTransition(label = "media_eq")
                    val anim by infinite.animateFloat(
                        initialValue = 0f,
                        targetValue = (2 * PI).toFloat(),
                        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
                        label = "media_eq_phase"
                    )
                    anim
                }

                AdiGlassCard(
                    accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = secondary)
                            Text(
                                text = "مولّد الترددات المحيطية",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (activeAmbient != null) {
                            AdiBadgePill("بث حي", primary)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "صوتيات سينمائية حقيقية مولدة محلياً لدعم التركيز والاسترخاء.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    // Animated equalizer visualizer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f))
                            .border(1.dp, (if (activeAmbient != null) primary else MaterialTheme.colorScheme.outline).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val bars = 24
                            val gap = 4.dp.toPx()
                            val barW = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(2f)
                            val maxH = size.height
                            for (i in 0 until bars) {
                                val factor = if (activeAmbient == null) {
                                    0.14f + 0.08f * sin(i * 0.8f).let { kotlin.math.abs(it) }
                                } else {
                                    val wave = (sin(eqPhase + i * 0.55f) + 1f) * 0.5f
                                    val harmonic = (sin(eqPhase * 2f - i * 0.35f) + 1f) * 0.5f
                                    (0.18f + 0.82f * (wave * 0.65f + harmonic * 0.35f)).coerceIn(0.18f, 1f)
                                }
                                val barH = maxH * factor
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(secondary.copy(alpha = 0.9f), primary.copy(alpha = 0.85f))
                                    ),
                                    topLeft = Offset(i * (barW + gap), (maxH - barH) / 2f),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    AmbientTrack.entries.forEach { track ->
                        val playing = activeAmbient == track
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (playing) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)
                                )
                                .border(
                                    1.dp,
                                    if (playing) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onToggleAmbient(track) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (playing) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (playing) "إيقاف" else "تشغيل",
                                    tint = if (playing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.labelAr, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(track.subtitleAr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (playing) {
                                AdiBadgePill("يعمل", MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            // Pickers Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdiGlowButton(
                        text = "استيراد صورة / فيديو",
                        icon = Icons.Default.AddPhotoAlternate,
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_pick_visual_button")
                    )
                }
            }

            // Gallery Header + Filters
            item {
                Text(
                    text = "مكتبتك المحفوظة (${filteredMedia.size}/${mediaItems.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (mediaItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedKindFilter == null,
                            onClick = { selectedKindFilter = null },
                            label = { Text("الكل (${mediaItems.size})") }
                        )
                        MediaKind.entries.forEach { kind ->
                            val count = mediaItems.count { MediaKind.fromRaw(it.mediaType) == kind }
                            FilterChip(
                                selected = selectedKindFilter == kind,
                                onClick = { selectedKindFilter = if (selectedKindFilter == kind) null else kind },
                                label = { Text("${kind.labelAr} ($count)") }
                            )
                        }
                    }
                }
            }

            if (filteredMedia.isEmpty()) {
                item {
                    AdiEmptyState(
                        icon = Icons.Default.AddPhotoAlternate,
                        title = if (mediaItems.isEmpty()) "المكتبة فارغة حالياً" else "لا توجد عناصر من هذا النوع",
                        subtitle = if (mediaItems.isEmpty()) {
                            "استورد صورة أو فيديو عبر منتقي الوسائط الآمن بدون أذونات تخزين أو أضف رابطاً صوتياً."
                        } else {
                            "جرّب اختيار تصفية أخرى لعرض وسائطك المحفوظة."
                        }
                    )
                }
            } else {
                items(filteredMedia.chunked(2)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { item ->
                            val kind = MediaKind.fromRaw(item.mediaType)
                            AdiGlassCard(
                                modifier = Modifier.weight(1f),
                                onClick = { previewItem = item },
                                contentPadding = 10.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (kind == MediaKind.IMAGE) {
                                        AsyncImage(
                                            model = item.uriString,
                                            contentDescription = item.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (kind == MediaKind.VIDEO) Icons.Default.Videocam else Icons.Default.Audiotrack,
                                            contentDescription = kind.labelAr,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AdiBadgePill(kind.labelAr, MaterialTheme.colorScheme.secondary)
                                    Row {
                                        IconButton(onClick = { editingItem = item }) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "تعديل الوسائط",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(onClick = { onDeleteMedia(item.id) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "حذف الوسائط",
                                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showAddUrlDialog) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var caption by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddUrlDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("إضافة رابط صوتي أو وسائط") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        label = { Text("العنوان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it.take(1000) },
                        label = { Text("الرابط (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it.take(300) },
                        label = { Text("وصف اختياري") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (url.isNotBlank()) {
                            onAddMedia(title.ifBlank { "رابط وسائط" }, MediaKind.AUDIO_LINK, url, caption)
                            showAddUrlDialog = false
                        }
                    }
                ) {
                    Text("حفظ", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddUrlDialog = false }) { Text("إلغاء") }
            }
        )
    }

    editingItem?.let { item ->
        var editTitle by remember(item.id) { mutableStateOf(item.title) }
        var editCaption by remember(item.id) { mutableStateOf(item.caption) }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("تعديل بيانات الوسائط") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it.take(120) },
                        label = { Text("العنوان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editCaption,
                        onValueChange = { editCaption = it.take(300) },
                        label = { Text("الوصف") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editTitle.isNotBlank()) {
                            onUpdateMedia(item.id, editTitle.trim(), editCaption.trim())
                            editingItem = null
                        }
                    }
                ) {
                    Text("حفظ", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("إلغاء") }
            }
        )
    }

    previewItem?.let { item ->
        AlertDialog(
            onDismissRequest = { previewItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(item.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (MediaKind.fromRaw(item.mediaType) == MediaKind.IMAGE) {
                        AsyncImage(
                            model = item.uriString,
                            contentDescription = item.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (item.caption.isNotBlank()) {
                        Text(item.caption, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(item.uriString, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.uriString)))
                        } catch (_: Exception) {
                            Toast.makeText(context, "تعذر فتح الوسائط خارجياً.", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("فتح")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    editingItem = item
                    previewItem = null
                }) { Text("تعديل") }
            }
        )
    }
}
