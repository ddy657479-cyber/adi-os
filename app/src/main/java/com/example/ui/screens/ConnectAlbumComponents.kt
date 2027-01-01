package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest

fun formatArabicImageCount(count: Int): String = when {
    count <= 1 -> "صورة"
    count == 2 -> "صورتان"
    count in 3..10 -> "$count صور"
    else -> "$count صورة"
}

/**
 * Pre-send multi-image preview grid displayed right above the chat composer when the user
 * picks one or more photos from the gallery (WhatsApp-style staging area).
 */
@Composable
fun StagedImagesPreviewBar(
    uris: List<Uri>,
    maxCount: Int = 10,
    busy: Boolean,
    onRemoveAt: (Int) -> Unit,
    onAddMore: () -> Unit,
    onCancelAll: () -> Unit,
    onSendAlbum: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uris.isEmpty()) return
    val primary = MaterialTheme.colorScheme.primary
    val countLabel = formatArabicImageCount(uris.size)
    val columns = if (uris.size <= 2) uris.size.coerceAtLeast(1) else 3

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("staged_images_preview_bar"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, primary.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Collections,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "معاينة ($countLabel)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (uris.size < maxCount && !busy) {
                        OutlinedButton(
                            onClick = onAddMore,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("staged_images_add_more_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(
                        onClick = onCancelAll,
                        enabled = !busy,
                        modifier = Modifier.testTag("staged_images_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إلغاء الصور المختارة",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = 230.dp)
            ) {
                itemsIndexed(uris, key = { idx, uri -> "${uri}_$idx" }) { index, uri ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = "صورة مختارة ${index + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!busy) {
                            IconButton(
                                onClick = { onRemoveAt(index) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .testTag("staged_image_remove_$index")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "إزالة الصورة",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onSendAlbum,
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("staged_images_send_button")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جاري الإرسال...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uris.size == 1) "إرسال الصورة" else "إرسال $countLabel",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * WhatsApp-style image album grid inside a single chat message bubble.
 * - 2 images: 1x2 side-by-side
 * - 3 images: 1 wide hero + 2 side-by-side below
 * - 4 images: 2x2 grid
 * - 5+ images: 3-column grid (shows up to 9 tiles with "+N" overflow pill on the 9th tile)
 * Every tile delegates long-press straight to [onLongClick] so album-level actions always work.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatImageAlbumGrid(
    imageUrls: List<String>,
    isSelectionMode: Boolean,
    onOpenAtIndex: (Int) -> Unit,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gap = 3.dp
    val maxTiles = 9
    val visibleUrls = remember(imageUrls) { imageUrls.take(maxTiles) }
    val extraCount = (imageUrls.size - maxTiles).coerceAtLeast(0)
    val countLabel = formatArabicImageCount(imageUrls.size)

    Box(
        modifier = modifier
            .widthIn(min = 210.dp, max = 272.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .testTag("chat_image_album_grid")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            when (visibleUrls.size) {
                2 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        visibleUrls.forEachIndexed { idx, url ->
                            AlbumImageTile(
                                url = url,
                                contentDescription = "صورة ${idx + 1} من ${imageUrls.size}",
                                extraOverlayCount = 0,
                                onClick = { if (isSelectionMode) onToggleSelect() else onOpenAtIndex(idx) },
                                onLongClick = { if (isSelectionMode) onToggleSelect() else onLongClick() },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
                3 -> {
                    AlbumImageTile(
                        url = visibleUrls[0],
                        contentDescription = "صورة 1 من ${imageUrls.size}",
                        extraOverlayCount = 0,
                        onClick = { if (isSelectionMode) onToggleSelect() else onOpenAtIndex(0) },
                        onLongClick = { if (isSelectionMode) onToggleSelect() else onLongClick() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        for (idx in 1..2) {
                            AlbumImageTile(
                                url = visibleUrls[idx],
                                contentDescription = "صورة ${idx + 1} من ${imageUrls.size}",
                                extraOverlayCount = 0,
                                onClick = { if (isSelectionMode) onToggleSelect() else onOpenAtIndex(idx) },
                                onLongClick = { if (isSelectionMode) onToggleSelect() else onLongClick() },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
                4 -> {
                    // Classic 2x2 grid
                    for (rowIdx in 0..1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            for (colIdx in 0..1) {
                                val idx = rowIdx * 2 + colIdx
                                AlbumImageTile(
                                    url = visibleUrls[idx],
                                    contentDescription = "صورة ${idx + 1} من ${imageUrls.size}",
                                    extraOverlayCount = 0,
                                    onClick = { if (isSelectionMode) onToggleSelect() else onOpenAtIndex(idx) },
                                    onLongClick = { if (isSelectionMode) onToggleSelect() else onLongClick() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                )
                            }
                        }
                    }
                }
                else -> {
                    // 3-column grid (5-9+ images)
                    val rows = visibleUrls.chunked(3)
                    val rowHeight = if (rows.size >= 3) 86.dp else 104.dp
                    rows.forEachIndexed { rIdx, rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            rowItems.forEachIndexed { cIdx, url ->
                                val globalIdx = rIdx * 3 + cIdx
                                val isLastOverflow = extraCount > 0 && globalIdx == visibleUrls.lastIndex
                                AlbumImageTile(
                                    url = url,
                                    contentDescription = "صورة ${globalIdx + 1} من ${imageUrls.size}",
                                    extraOverlayCount = if (isLastOverflow) extraCount else 0,
                                    onClick = { if (isSelectionMode) onToggleSelect() else onOpenAtIndex(globalIdx) },
                                    onLongClick = { if (isSelectionMode) onToggleSelect() else onLongClick() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom subtle gradient + count pill ("3 صور")
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(34.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                    )
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("chat_album_count_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Collections,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumImageTile(
    url: String,
    contentDescription: String,
    extraOverlayCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var loadFailed by remember(url) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.5f))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!loadFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = "تعذر تحميل الصورة",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }

        if (extraOverlayCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$extraOverlayCount",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White
                )
            }
        }
    }
}
