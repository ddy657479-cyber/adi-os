package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.core.ConnectDownloadHelper
import com.example.core.ConnectMediaHelper
import com.example.data.ConnectMessage
import com.example.ui.components.AdiTopBanner
import com.example.ui.components.AdiTopBannerOverlay
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ConnectMediaViewerDialog(
    mediaMsg: ConnectMessage,
    mediaUri: Uri,
    isVideo: Boolean,
    imageUrls: List<String> = emptyList(),
    initialIndex: Int = 0,
    savedVideoPosMs: Int = 0,
    onSaveVideoPosMs: (Int) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    val isAlbum = !isVideo && imageUrls.size > 1
    val safeStart = initialIndex.coerceIn(0, (imageUrls.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeStart,
        pageCount = { if (isAlbum) imageUrls.size else 1 }
    )
    var currentPageZoomed by remember { mutableStateOf(false) }

    val activeUri: Uri = if (isAlbum) {
        val currentUrl = imageUrls.getOrNull(pagerState.currentPage).orEmpty()
        runCatching { Uri.parse(currentUrl) }.getOrDefault(mediaUri)
    } else {
        mediaUri
    }
    val activeUrlString: String = if (isAlbum) {
        imageUrls.getOrNull(pagerState.currentPage).orEmpty()
    } else {
        mediaMsg.mediaUrl
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            if (isVideo) {
                var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
                var resumeOffered by remember { mutableStateOf(savedVideoPosMs > 2_000) }
                DisposableEffect(mediaUri.toString()) {
                    onDispose {
                        val pos = runCatching { videoViewRef?.currentPosition ?: 0 }.getOrDefault(0)
                        val dur = runCatching { videoViewRef?.duration ?: 0 }.getOrDefault(0)
                        if (dur > 0 && pos >= dur - 2000) {
                            onSaveVideoPosMs(0)
                        } else if (pos > 1500) {
                            onSaveVideoPosMs(pos)
                        }
                        runCatching { videoViewRef?.stopPlayback() }
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(mediaUri)
                            setOnPreparedListener { mp ->
                                mp.isLooping = false
                                if (savedVideoPosMs > 2_000 && savedVideoPosMs < mp.duration - 2_000) {
                                    seekTo(savedVideoPosMs)
                                }
                                start()
                            }
                            setOnCompletionListener {
                                onSaveVideoPosMs(0)
                            }
                            setOnErrorListener { _, _, _ ->
                                if (mediaMsg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                    runCatching {
                                        ctx.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(mediaMsg.mediaUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        AdiTopBanner.show("تعذر فتح رابط الفيديو.")
                                    }
                                } else {
                                    AdiTopBanner.show("تعذر تشغيل الفيديو.")
                                }
                                onDismiss()
                                true
                            }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (resumeOffered) {
                    TextButton(
                        onClick = {
                            resumeOffered = false
                            onSaveVideoPosMs(0)
                            runCatching {
                                videoViewRef?.seekTo(0)
                                videoViewRef?.start()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 72.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 8.dp)
                            .testTag("viewer_video_replay_button")
                    ) {
                        Icon(Icons.Default.Replay, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("  إعادة من البداية", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else if (isAlbum) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !currentPageZoomed,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("viewer_album_pager")
                ) { page ->
                    val pageUri = runCatching { Uri.parse(imageUrls[page]) }.getOrDefault(mediaUri)
                    ZoomableImagePage(
                        imageUri = pageUri,
                        contentDescription = "صورة ${page + 1} من ${imageUrls.size}",
                        allowTransformWhenUnzoomed = false,
                        onZoomChanged = { zoomed ->
                            if (page == pagerState.currentPage) {
                                currentPageZoomed = zoomed
                            }
                        }
                    )
                }

                // Bottom page indicator dots for album navigation
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 26.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    imageUrls.indices.forEach { idx ->
                        val active = idx == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .size(if (active) 9.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color.White else Color.White.copy(alpha = 0.42f)
                                )
                        )
                    }
                }
            } else {
                ZoomableImagePage(
                    imageUri = mediaUri,
                    contentDescription = "عرض الصورة بدقة كاملة",
                    allowTransformWhenUnzoomed = true,
                    onZoomChanged = {}
                )
            }

            // Top Toolbar: Download + Share + Counter/Size + Close
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (saving) return@IconButton
                            if (isVideo) {
                                if (mediaMsg.mediaUrl.startsWith("https://", ignoreCase = true)) {
                                    val fileName = mediaMsg.text.ifBlank { "adi_video_${mediaMsg.id}.mp4" }
                                        .let { if (it.contains('.')) it else "$it.mp4" }
                                    ConnectDownloadHelper.enqueueDownloadUrl(
                                        context, mediaMsg.mediaUrl, fileName, mediaMsg.mediaMimeType.ifBlank { "video/mp4" }
                                    )
                                } else if (mediaUri.scheme == "file" && !mediaUri.path.isNullOrBlank()) {
                                    val path = mediaUri.path.orEmpty()
                                    saving = true
                                    scope.launch {
                                        val res = ConnectDownloadHelper.saveLocalFileToDownloads(
                                            context, File(path), "adi_video_${mediaMsg.id}.mp4", "video/mp4"
                                        )
                                        saving = false
                                        AdiTopBanner.show(
                                            res.getOrElse { it.localizedMessage ?: "تعذر حفظ الفيديو." },
                                            isError = res.isFailure
                                        )
                                    }
                                }
                            } else {
                                saving = true
                                scope.launch {
                                    val ext = if (mediaMsg.mediaMimeType.contains("png")) "png" else "jpg"
                                    val suffix = if (isAlbum) "_${pagerState.currentPage + 1}" else ""
                                    val res = ConnectDownloadHelper.saveImageToGallery(
                                        context = context,
                                        sourceUri = activeUri,
                                        fileNameHint = "adi_${mediaMsg.id.ifBlank { System.currentTimeMillis().toString() }}$suffix.$ext"
                                    )
                                    saving = false
                                    AdiTopBanner.show(
                                        res.getOrElse { it.localizedMessage ?: "تعذر حفظ الصورة في المعرض." },
                                        isError = res.isFailure
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("viewer_download_button")
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = if (isVideo) "تنزيل الفيديو" else "حفظ في المعرض",
                                tint = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val localFile = if (!isAlbum && activeUri.scheme == "file") {
                                activeUri.path?.takeIf { it.isNotBlank() }?.let { File(it) }
                            } else null
                            val shareText = activeUrlString.ifBlank { mediaMsg.text }
                            ConnectDownloadHelper.shareExternal(
                                context = context,
                                text = shareText,
                                localFile = localFile,
                                mimeType = mediaMsg.mediaMimeType.ifBlank { if (isVideo) "video/mp4" else "image/jpeg" }
                            )
                        },
                        modifier = Modifier.testTag("viewer_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "مشاركة",
                            tint = Color.White
                        )
                    }

                    if (isAlbum) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${imageUrls.size}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("viewer_album_counter")
                        )
                    } else if (mediaMsg.mediaSizeBytes > 0L) {
                        Text(
                            text = ConnectMediaHelper.formatFileSize(mediaMsg.mediaSizeBytes),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق",
                        tint = Color.White
                    )
                }
            }

            AdiTopBannerOverlay(
                modifier = Modifier.align(Alignment.TopCenter),
                applyStatusBarsPadding = false
            )
        }
    }
}

@Composable
private fun ZoomableImagePage(
    imageUri: Uri,
    contentDescription: String,
    allowTransformWhenUnzoomed: Boolean,
    onZoomChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var viewerImageFailed by remember(imageUri.toString()) { mutableStateOf(false) }
    var scale by remember(imageUri.toString()) { mutableFloatStateOf(1f) }
    var offset by remember(imageUri.toString()) { mutableStateOf(Offset.Zero) }

    if (viewerImageFailed) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "تعذر تحميل الصورة",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imageUri.toString()) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                                onZoomChanged(false)
                            } else {
                                scale = 2.5f
                                onZoomChanged(true)
                            }
                        }
                    )
                }
                .then(
                    if (allowTransformWhenUnzoomed || scale > 1.05f) {
                        Modifier.pointerInput(imageUri.toString()) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                val maxOffset = (newScale - 1f) * 650f
                                offset = if (newScale > 1.02f) {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxOffset, maxOffset),
                                        y = (offset.y + pan.y).coerceIn(-maxOffset, maxOffset)
                                    )
                                } else Offset.Zero
                                scale = newScale
                                onZoomChanged(newScale > 1.05f)
                            }
                        }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUri)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                onError = { viewerImageFailed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
    }
}
