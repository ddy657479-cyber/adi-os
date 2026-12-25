package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.ConnectMediaHelper
import com.example.data.ConnectProfile
import com.example.data.ConnectStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
            onPublish = { text, img, hex, vis ->
                onCreateStatus(text, img, hex, vis) { showCreateDialog = false }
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
    onPublish: (text: String, imageBase64: String, bgColorHex: String, visibility: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var bgHex by remember { mutableStateOf(StatusBgColors.first()) }
    var visibility by remember { mutableStateOf("EVERYONE") }
    var imageBase64 by remember { mutableStateOf("") }
    var encoding by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encoding = true
            scope.launch {
                ConnectMediaHelper.encodeStatusImageToDataUri(context, uri)
                    .onSuccess { imageBase64 = it }
                    .onFailure {
                        Toast.makeText(context, it.localizedMessage ?: "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                    }
                encoding = false
            }
        }
    }

    val previewBmp = remember(imageBase64) {
        if (imageBase64.isNotBlank()) ConnectMediaHelper.decodeDataUriBitmap(imageBase64)?.asImageBitmap() else null
    }
    val parsedColor = remember(bgHex) {
        runCatching { Color(android.graphics.Color.parseColor(bgHex)) }.getOrDefault(Color(0xFF0B2E22))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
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
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp,
                            contentDescription = "معاينة صورة الحالة",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    }
                    if (text.isNotBlank()) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else if (previewBmp == null) {
                        Text("اكتب نصاً أو اختر صورة للمعاينة", color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(400) },
                    label = { Text("نص الحالة (اختياري مع الصورة)") },
                    maxLines = 3,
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
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (bgHex == hex) 2.5.dp else 1.dp,
                                    color = if (bgHex == hex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable { bgHex = hex }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (encoding) "..." else "صورة")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = visibility == "EVERYONE",
                        onClick = { visibility = "EVERYONE" },
                        label = { Text("الجميع") }
                    )
                    FilterChip(
                        selected = visibility == "FRIENDS",
                        onClick = { visibility = "FRIENDS" },
                        label = { Text("الأصدقاء فقط") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPublish(text, imageBase64, bgHex, visibility) },
                enabled = !busy && !encoding && (text.isNotBlank() || imageBase64.isNotBlank()),
                modifier = Modifier.testTag("status_publish_button")
            ) {
                Text(if (busy) "جاري النشر..." else "نشر الحالة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusViewerDialog(
    status: ConnectStatus,
    isMine: Boolean,
    onOpenProfile: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var progress by remember { mutableFloatStateOf(0f) }
    var showViewersSheet by remember { mutableStateOf(false) }
    val bmp = remember(status.imageBase64) {
        if (status.imageBase64.isNotBlank()) ConnectMediaHelper.decodeDataUriBitmap(status.imageBase64)?.asImageBitmap() else null
    }
    val bgColor = remember(status.bgColorHex) {
        runCatching { Color(android.graphics.Color.parseColor(status.bgColorHex)) }.getOrDefault(Color(0xFF0B2E22))
    }

    LaunchedEffect(status.id, showViewersSheet) {
        if (showViewersSheet) return@LaunchedEffect
        val steps = 80
        while (progress < 1f) {
            delay(75L)
            progress = (progress + 1f / steps).coerceAtMost(1f)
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
        ) {
            if (bmp != null) {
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                            Text(
                                text = if (status.visibility == "FRIENDS") "للأصدقاء فقط" else "للجميع",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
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
                        style = MaterialTheme.typography.headlineSmall.copy(color = Color.White, fontWeight = FontWeight.Medium),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp)
                    )
                }
                Spacer(Modifier.weight(1f))

                if (isMine) {
                    OutlinedButton(
                        onClick = { showViewersSheet = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Default.Visibility, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("المشاهدات (${status.viewerUids.size})", color = Color.White)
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
