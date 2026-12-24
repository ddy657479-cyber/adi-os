package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectNotificationHelper
import com.example.data.BlockedUser
import com.example.data.ConnectProfile
import com.example.data.ReportReason
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun ConnectAvatar(
    displayName: String,
    photoUrl: String,
    size: Dp = 46.dp,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
    val decodedBitmap = remember(photoUrl) {
        if (photoUrl.startsWith("data:image/")) {
            ConnectMediaHelper.decodeDataUriBitmap(photoUrl)?.asImageBitmap()
        } else null
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.28f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                    )
                )
            )
            .border(1.2.dp, accent.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "صورة $displayName",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            photoUrl.isNotBlank() && !photoUrl.startsWith("data:image/") -> {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = "صورة $displayName",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.42f).sp
                    ),
                    color = accent
                )
            }
        }
    }
}

@Composable
fun InviteDialog(
    myProfile: ConnectProfile,
    initialCode: String,
    busy: Boolean,
    onRedeem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var codeInput by remember(initialCode) { mutableStateOf(initialCode) }
    val myCode = myProfile.inviteCode
    val myLink = if (myCode.isNotBlank()) ConnectNotificationHelper.buildInviteLink(myCode) else ""

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = { Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("دعوة الأصدقاء أو الانضمام لمجموعة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (myCode.isNotBlank()) {
                    AdiGlassCard(
                        accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        contentPadding = 12.dp
                    ) {
                        Text(
                            text = "رمز الدعوة الشخصي الخاص بك",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = myCode,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    letterSpacing = 1.5.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(myCode))
                                    Toast.makeText(context, "تم نسخ رمز الدعوة", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("الرمز")
                            }
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(myLink))
                                    Toast.makeText(context, "تم نسخ رابط الدعوة", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.Link, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("الرابط")
                            }
                            TextButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "انضم إليّ داخل ADI CONNECT عبر الرمز:\n$myCode\nأو الرابط:\n$myLink"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(share, "مشاركة دعوة ADI CONNECT"))
                                }
                            ) {
                                Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.take(120) },
                    label = { Text("أدخل رمز أو رابط صديق / مجموعة") },
                    placeholder = { Text("مثال: ADI-9K4M2P أو GRP-...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_invite_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRedeem(codeInput) },
                enabled = !busy && codeInput.isNotBlank(),
                modifier = Modifier.testTag("connect_redeem_button")
            ) {
                Text(if (busy) "جاري التحقق..." else "بدء / انضمام")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun CreateGroupDialog(
    busy: Boolean,
    onCreate: (title: String, photoUrl: String, isPublic: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var photoDataUri by remember { mutableStateOf("") }
    var encodingPhoto by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodingPhoto = true
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { photoDataUri = it }
                    .onFailure {
                        Toast.makeText(context, it.localizedMessage ?: "تعذر معالجة الصورة", Toast.LENGTH_SHORT).show()
                    }
                encodingPhoto = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = {
            Icon(
                if (isPublic) Icons.Default.Public else Icons.Default.GroupAdd,
                contentDescription = null,
                tint = if (isPublic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            )
        },
        title = { Text(if (isPublic) "إنشاء غرفة عامة" else "إنشاء مجموعة خاصة") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = !isPublic,
                        onClick = { isPublic = false },
                        label = { Text("مجموعة خاصة") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isPublic,
                        onClick = { isPublic = true },
                        label = { Text("غرفة عامة") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                        .clickable {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(10.dp)
                ) {
                    ConnectAvatar(
                        displayName = title.ifBlank { "G" },
                        photoUrl = photoDataUri,
                        size = 46.dp,
                        accent = if (isPublic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (encodingPhoto) "جاري ضغط الصورة..." else "صورة المجموعة (اختياري)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "اضغط لاختيار صورة من المعرض",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.AddPhotoAlternate, null, tint = MaterialTheme.colorScheme.primary)
                }

                Text(
                    text = if (isPublic) {
                        "الغرفة العامة تظهر في تبويب «عامة» ويمكن لأي مستخدم ADI OS الانضمام إليها."
                    } else {
                        "ستحصل المجموعة على رمز ورابط دعوة خاص ويمكنك إضافة أصدقائك وتعيين المشرفين."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(if (isPublic) "اسم الغرفة العامة" else "اسم المجموعة") },
                    placeholder = { Text(if (isPublic) "مثال: مجتمع المبدعين" else "مثال: فريق المشروع") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_group_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, photoDataUri, isPublic) },
                enabled = !busy && !encodingPhoto && title.trim().isNotEmpty(),
                modifier = Modifier.testTag("connect_create_group_confirm")
            ) {
                Text(if (busy) "جاري الإنشاء..." else "إنشاء")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ReportMessageDialog(
    messagePreview: String,
    onSubmit: (ReportReason, String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf(ReportReason.HARASSMENT) }
    var details by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("الإبلاغ عن رسالة مسيئة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (messagePreview.isNotBlank()) {
                    AdiGlassCard(
                        accentBorder = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                        contentPadding = 10.dp
                    ) {
                        Text(
                            text = messagePreview.take(180),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportReason.entries.forEach { item ->
                        FilterChip(
                            selected = reason == item,
                            onClick = { reason = item },
                            label = { Text(item.labelAr) }
                        )
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(500) },
                    label = { Text("تفاصيل إضافية (اختياري)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(reason, details) },
                modifier = Modifier.testTag("connect_report_submit")
            ) {
                Text("إرسال البلاغ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersSheet(
    blockedUsers: List<BlockedUser>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Block, null, tint = MaterialTheme.colorScheme.error)
                Text(
                    text = "المستخدمون المحظورون (${blockedUsers.size})",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (blockedUsers.isEmpty()) {
                AdiEmptyState(
                    icon = Icons.Default.Block,
                    title = "لا يوجد مستخدمون محظورون",
                    subtitle = "عند حظر أي مستخدم سيُمنع من إرسال رسائل خاصة لك."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    modifier = Modifier.height(280.dp)
                ) {
                    items(blockedUsers, key = { it.blockedUid }) { blocked ->
                        AdiGlassCard(contentPadding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    ConnectAvatar(blocked.displayName, blocked.photoUrl, size = 40.dp, accent = MaterialTheme.colorScheme.error)
                                    Column {
                                        Text(blocked.displayName, style = MaterialTheme.typography.titleMedium)
                                        if (blocked.reason.isNotBlank()) {
                                            Text(blocked.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                OutlinedButton(onClick = { onUnblock(blocked.blockedUid) }) {
                                    Text("إلغاء الحظر")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
