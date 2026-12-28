package com.example.ui.screens

import android.net.Uri
import com.example.ui.components.AdiTopBanner
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.AdiTimeFormatter
import com.example.core.ConnectMediaHelper
import com.example.data.ConnectProfile
import com.example.data.ConnectStatus
import kotlinx.coroutines.delay

private val StatusBgColors = listOf(
    "#0B2E22",
    "#1E1138",
    "#0E223B",
    "#3B1325",
    "#19240C"
)

@Composable
fun ConnectStatusesBar(
    myProfile: ConnectProfile,
    currentUserId: String,
    statuses: List<ConnectStatus>,
    busy: Boolean,
    onCreateStatus: (text: String, imageBase64: String, bgColorHex: String, visibility: String, onDone: () -> Unit) -> Unit,
    onCreateMediaStatus: (
        text: String,
        mediaUri: Uri,
        isVideo: Boolean,
        bgColorHex: String,
        visibility: String,
        onProgress: (Float) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onReplyToStatus: (ConnectStatus, String) -> Unit = { _, _ -> },
    onMarkViewed: (ConnectStatus) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onOpenUserProfile: (String) -> Unit = {}
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiaryViolet = Color(0xFFC084FC)
    var showCreateDialog by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<ConnectStatus?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "الحالات (24 ساعة)",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Owner Add Status Circle with violet gradient ring + purple '+' badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .clickable { showCreateDialog = true }
                    .testTag("connect_add_status_button")
            ) {
                Box(contentAlignment = Alignment.BottomStart) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .border(
                                width = 2.dp,
                                brush = Brush.linearGradient(listOf(tertiaryViolet, secondary, primary)),
                                shape = CircleShape
                            )
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ConnectAvatar(myProfile.displayName, myProfile.photoUrl, size = 54.dp, accent = secondary)
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(tertiaryViolet)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "إضافة حالة",
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "حالتي",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Active status bubbles
            statuses.forEach { st ->
                val isMine = st.userId == currentUserId
                val seenByMe = isMine || currentUserId in st.viewerUids
                val ringBrush = when {
                    isMine -> Brush.linearGradient(listOf(tertiaryViolet, secondary))
                    !seenByMe -> Brush.linearGradient(listOf(primary, secondary, tertiaryViolet))
                    else -> Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(66.dp)
                        .clickable {
                            viewingStatus = st
                            if (!isMine) onMarkViewed(st)
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .border(2.dp, ringBrush, CircleShape)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ConnectAvatar(
                            displayName = st.displayName,
                            photoUrl = st.photoUrl,
                            size = 54.dp,
                            accent = if (!seenByMe) primary else secondary
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = if (isMine) "حالتك (${st.viewerUids.size})" else st.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (!seenByMe) primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateStatusDialog(
            busy = busy,
            onPublishText = { text, hex, vis, onDone ->
                onCreateStatus(text, "", hex, vis, onDone)
            },
            onPublishMedia = { text, uri, isVideo, hex, vis, onProgress, onDone, onError ->
                onCreateMediaStatus(text, uri, isVideo, hex, vis, onProgress, onDone, onError)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    viewingStatus?.let { st ->
        // Keep fresh reference from live list if available
        val fresh = statuses.firstOrNull { it.id == st.id } ?: st
        StatusViewerDialog(
            status = fresh,
            isMine = fresh.userId == currentUserId,
            onOpenProfile = {
                viewingStatus = null
                onOpenUserProfile(fresh.userId)
            },
            onReply = { replyText ->
                onReplyToStatus(fresh, replyText)
            },
            onDelete = {
                onDeleteStatus(fresh.id)
                viewingStatus = null
            },
            onDismiss = { viewingStatus = null }
        )
    }
}

@Composable
private fun CreateStatusDialog(
    busy: Boolean,
    onPublishText: (text: String, bgColorHex: String, visibility: String, onDone: () -> Unit) -> Unit,
    onPublishMedia: (
        text: String,
        mediaUri: Uri,
        isVideo: Boolean,
        bgColorHex: String,
        visibility: String,
        onProgress: (Float) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var bgHex by remember { mutableStateOf(StatusBgColors.first()) }
    var visibility by remember { mutableStateOf("EVERYONE") }
    var selectedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var selectedIsVideo by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var uploading by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedMediaUri = uri
            selectedIsVideo = false
            uploadError = null
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedMediaUri = uri
            selectedIsVideo = true
            uploadError = null
        }
    }

    val parsedColor = remember(bgHex) {
        runCatching { Color(android.graphics.Color.parseColor(bgHex)) }.getOrDefault(Color(0xFF0B2E22))
    }

    val triggerPublish: () -> Unit = {
        uploadError = null
        val uri = selectedMediaUri
        if (uri != null) {
            uploading = true
            uploadProgress = 0.05f
            onPublishMedia(
                text,
                uri,
                selectedIsVideo,
                bgHex,
                visibility,
                { p -> uploadProgress = p.coerceIn(0f, 1f) },
                {
                    uploading = false
                    onDismiss()
                },
                { err ->
                    uploading = false
                    uploadError = err
                }
            )
        } else {
            onPublishText(text, bgHex, visibility) { onDismiss() }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!uploading) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("نشر حالة جديدة (24 ساعة)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Live preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(parsedColor)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedMediaUri != null) {
                        if (selectedIsVideo) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Videocam,
                                    contentDescription = "فيديو الحالة",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "تم اختيار فيديو قصير للحالة",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        } else {
                            AsyncImage(
                                model = selectedMediaUri,
                                contentDescription = "معاينة صورة الحالة",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f)))
                        }
                        if (!uploading) {
                            IconButton(
                                onClick = {
                                    selectedMediaUri = null
                                    selectedIsVideo = false
                                    uploadError = null
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "إزالة الوسائط", tint = Color.White)
                            }
                        }
                    }
                    if (text.isNotBlank()) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(if (selectedIsVideo) Alignment.BottomCenter else Alignment.Center)
                                .padding(14.dp)
                        )
                    } else if (selectedMediaUri == null) {
                        Text(
                            "اكتب نصاً أو اختر صورة / فيديو للمعاينة",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(400) },
                    label = { Text("نص / تعليق الحالة (اختياري)") },
                    maxLines = 3,
                    enabled = !uploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_text_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBgColors.forEach { hex ->
                        val c = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (bgHex == hex) 2.5.dp else 1.dp,
                                    color = if (bgHex == hex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable(enabled = !uploading) { bgHex = hex }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !uploading,
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("صورة")
                    }
                    OutlinedButton(
                        enabled = !uploading,
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Videocam, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("فيديو قصير")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = visibility == "EVERYONE",
                        onClick = { if (!uploading) visibility = "EVERYONE" },
                        label = { Text("الجميع") }
                    )
                    FilterChip(
                        selected = visibility == "FRIENDS",
                        onClick = { if (!uploading) visibility = "FRIENDS" },
                        label = { Text("الأصدقاء فقط") }
                    )
                }

                if (uploading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "جاري رفع وسائط الحالة... ${(uploadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { uploadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                uploadError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = triggerPublish,
                enabled = !busy && !uploading && (text.isNotBlank() || selectedMediaUri != null),
                modifier = Modifier.testTag("status_publish_button")
            ) {
                Text(
                    when {
                        uploading -> "جاري الرفع..."
                        busy -> "جاري النشر..."
                        uploadError != null -> "إعادة المحاولة"
                        else -> "نشر الحالة"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!uploading) onDismiss() }, enabled = !uploading) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusViewerDialog(
    status: ConnectStatus,
    isMine: Boolean,
    onOpenProfile: () -> Unit,
    onReply: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isVideo = status.mediaType.equals("VIDEO", ignoreCase = true) && status.mediaUrl.startsWith("https://", ignoreCase = true)
    val hasCloudImage = status.mediaType.equals("IMAGE", ignoreCase = true) && status.mediaUrl.startsWith("https://", ignoreCase = true)
    var progress by remember(status.id) { mutableFloatStateOf(0f) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var isMuted by remember(status.id) { mutableStateOf(false) }
    var replyText by remember(status.id) { mutableStateOf("") }
    var replyFocused by remember { mutableStateOf(false) }
    var videoPlayerRef by remember { mutableStateOf<android.media.MediaPlayer?>(null) }

    val bmp = remember(status.imageBase64) {
        if (!hasCloudImage && status.imageBase64.isNotBlank()) ConnectMediaHelper.decodeDataUriBitmap(status.imageBase64)?.asImageBitmap() else null
    }
    val bgColor = remember(status.bgColorHex) {
        runCatching { Color(android.graphics.Color.parseColor(status.bgColorHex)) }.getOrDefault(Color(0xFF0B2E22))
    }

    LaunchedEffect(isMuted, videoPlayerRef) {
        runCatching {
            val vol = if (isMuted) 0f else 1f
            videoPlayerRef?.setVolume(vol, vol)
        }
    }

    LaunchedEffect(status.id, showViewersSheet, replyFocused, isVideo) {
        if (showViewersSheet || replyFocused) return@LaunchedEffect
        val totalMs = if (isVideo && status.durationSec > 0) (status.durationSec.coerceIn(5, 60) * 1000L) else 6500L
        val tickMs = 80L
        val inc = tickMs.toFloat() / totalMs.toFloat()
        while (progress < 1f) {
            delay(tickMs)
            progress = (progress + inc).coerceAtMost(1f)
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .safeDrawingPadding()
                .imePadding()
        ) {
            when {
                isVideo -> {
                    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
                    DisposableEffect(status.mediaUrl) {
                        onDispose {
                            runCatching { videoViewRef?.stopPlayback() }
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.parse(status.mediaUrl))
                                setOnPreparedListener { mp ->
                                    videoPlayerRef = mp
                                    val vol = if (isMuted) 0f else 1f
                                    mp.setVolume(vol, vol)
                                    mp.isLooping = false
                                    start()
                                }
                                setOnCompletionListener { onDismiss() }
                                setOnErrorListener { _, _, _ ->
                                    AdiTopBanner.show("تعذر تشغيل فيديو الحالة.")
                                    true
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.7f))
                                )
                            )
                    )
                }
                hasCloudImage -> {
                    AsyncImage(
                        model = status.mediaUrl,
                        contentDescription = "صورة الحالة",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                )
                            )
                    )
                }
                bmp != null -> {
                    Image(
                        bitmap = bmp,
                        contentDescription = "صورة الحالة",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                )
                            )
                    )
                }
            }

            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenProfile),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ConnectAvatar(status.displayName, status.photoUrl, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(status.displayName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (status.visibility == "FRIENDS") "للأصدقاء فقط" else "للجميع",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                status.createdAt?.toDate()?.let { created ->
                                    Text(
                                        text = "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.6f)
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = AdiTimeFormatter.formatTime12h(created),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (isVideo) {
                        IconButton(onClick = { isMuted = !isMuted }) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = if (isMuted) "تشغيل الصوت" else "كتم الصوت",
                                tint = Color.White
                            )
                        }
                    }
                    if (isMine) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف الحالة", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
                    }
                }

                Spacer(Modifier.weight(1f))
                if (status.text.isNotBlank()) {
                    Text(
                        text = status.text,
                        style = MaterialTheme.typography.titleLarge.copy(color = Color.White, fontWeight = FontWeight.Medium),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isVideo || hasCloudImage || bmp != null) Color.Black.copy(alpha = 0.42f) else Color.Transparent)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))

                if (isMine) {
                    OutlinedButton(
                        onClick = { showViewersSheet = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Default.Visibility, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("المشاهدات (${status.viewerUids.size})", color = Color.White)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it.take(400) },
                            placeholder = { Text("رد سريع على الحالة...", color = Color.White.copy(alpha = 0.7f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                                focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.35f)
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { replyFocused = it.isFocused }
                        )
                        IconButton(
                            onClick = {
                                val trimmed = replyText.trim()
                                if (trimmed.isNotEmpty()) {
                                    onReply(trimmed)
                                    replyText = ""
                                    AdiTopBanner.show("تم إرسال ردك على الحالة.")
                                    onDismiss()
                                }
                            },
                            enabled = replyText.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (replyText.isNotBlank()) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.2f)
                                )
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "إرسال الرد",
                                tint = if (replyText.isNotBlank()) Color.Black else Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        val entries = status.viewerEntries()
        ModalBottomSheet(
            onDismissRequest = { showViewersSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("من شاهد حالتك (${status.viewerUids.size})", style = MaterialTheme.typography.titleLarge)
                if (entries.isEmpty()) {
                    Text("لم يشاهد أحد حالتك بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
                } else {
                    LazyColumn(
                        modifier = Modifier.height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries) { (name, photo) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                ConnectAvatar(name, photo, size = 38.dp)
                                Text(name, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
