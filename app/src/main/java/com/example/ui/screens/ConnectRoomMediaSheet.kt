package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import com.example.ui.components.AdiTopBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.CloudinaryUploader
import com.example.core.ConnectDownloadHelper
import com.example.core.ConnectMediaHelper
import com.example.data.ConnectMessage
import com.example.data.ConnectMessageType

private val UrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectRoomMediaSheet(
    messages: List<ConnectMessage>,
    onOpenMedia: (ConnectMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var tabIndex by remember { mutableIntStateOf(0) }

    val mediaItems = remember(messages) {
        messages.filter {
            !it.deletedForEveryone &&
                (ConnectMessageType.fromRaw(it.messageType) == ConnectMessageType.IMAGE ||
                    ConnectMessageType.fromRaw(it.messageType) == ConnectMessageType.VIDEO)
        }.reversed()
    }
    val fileItems = remember(messages) {
        messages.filter {
            !it.deletedForEveryone && ConnectMessageType.fromRaw(it.messageType) == ConnectMessageType.FILE
        }.reversed()
    }
    val linkItems = remember(messages) {
        messages.filter { !it.deletedForEveryone }
            .flatMap { msg ->
                UrlPattern.findAll(msg.text).map { match ->
                    match.value.trimEnd('.', ',', ')', ']') to msg.senderName
                }.toList()
            }
            .distinctBy { it.first }
            .reversed()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "الوسائط والروابط والملفات",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            TabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("الوسائط (${mediaItems.size})") }
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("الملفات (${fileItems.size})") }
                )
                Tab(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2 },
                    text = { Text("الروابط (${linkItems.size})") }
                )
            }

            when (tabIndex) {
                0 -> {
                    if (mediaItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("لا توجد صور أو فيديوهات في هذه المحادثة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().height(360.dp),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(mediaItems, key = { it.id.ifBlank { "med_${it.senderId}_${it.mediaUrl.hashCode()}" } }) { msg ->
                                val isVideo = ConnectMessageType.fromRaw(msg.messageType) == ConnectMessageType.VIDEO
                                val thumbBmp = remember(msg.mediaThumbUrl) {
                                    ConnectMediaHelper.decodeDataUriBitmap(msg.mediaThumbUrl)
                                }
                                val model: Any? = when {
                                    !isVideo && msg.mediaUrl.startsWith("https://", ignoreCase = true) -> msg.mediaUrl
                                    thumbBmp != null -> thumbBmp
                                    isVideo -> CloudinaryUploader.deriveVideoPosterUrl(msg.mediaUrl).takeIf { it.isNotBlank() }
                                    else -> null
                                }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .clickable {
                                            onDismiss()
                                            onOpenMedia(msg)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (model != null) {
                                        AsyncImage(
                                            model = model,
                                            contentDescription = if (isVideo) "فيديو" else "صورة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (isVideo) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                    } else if (msg.isImageAlbum) {
                                        val albumCount = msg.allImageUrls().size
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Collections,
                                                contentDescription = "ألبوم صور",
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "$albumCount",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (fileItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("لا توجد ملفات في هذه المحادثة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(340.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(fileItems, key = { it.id.ifBlank { "file_${it.senderId}_${it.text.hashCode()}" } }) { msg ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            onDismiss()
                                            onOpenMedia(msg)
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Description, null, tint = primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(msg.text.ifBlank { "ملف مرفق" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            ConnectMediaHelper.formatFileSize(msg.mediaSizeBytes).ifBlank { msg.senderName },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (msg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                        IconButton(onClick = {
                                            ConnectDownloadHelper.enqueueDownloadUrl(context, msg.mediaUrl, msg.text, msg.mediaMimeType)
                                        }) {
                                            Icon(Icons.Default.Download, contentDescription = "تنزيل الملف", tint = primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (linkItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("لا توجد روابط مشاركة في هذه المحادثة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(340.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(linkItems.distinctBy { it.first }, key = { it.first }) { (url, sender) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }.onFailure {
                                                AdiTopBanner.show("تعذر فتح الرابط.")
                                            }
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Link, null, tint = MaterialTheme.colorScheme.secondary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(url, style = MaterialTheme.typography.bodySmall, color = primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("أرسله: $sender", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
