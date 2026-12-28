package com.example.ui.screens

import android.net.Uri
import com.example.ui.components.AdiTopBanner
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.data.ConnectMessage
import com.example.data.ConnectRoom
import com.example.data.PinnedMessageItem
import com.example.data.UserSession
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun BannerCropDialog(
    sourceUri: Uri,
    initialOffsetY: Float = 0f,
    initialZoom: Float = 1f,
    onApply: (bannerDataUri: String, offsetY: Float, zoom: Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var offsetY by remember(initialOffsetY) { mutableFloatStateOf(initialOffsetY.coerceIn(-1f, 1f)) }
    var zoom by remember(initialZoom) { mutableFloatStateOf(initialZoom.coerceIn(1f, 3f)) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("قص وتحديد موضع الغلاف") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "اسحب الصورة للأعلى أو الأسفل واضبط التكبير لتحديد الجزء المناسب من البانر.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(8f / 3f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                offsetY = (offsetY - dragAmount / 220f).coerceIn(-1f, 1f)
                            }
                        }
                ) {
                    AsyncImage(
                        model = sourceUri,
                        contentDescription = "معاينة قص صورة الغلاف",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationY = -offsetY * 65f * zoom
                            }
                    )
                }
                Column {
                    Text("التكبير (${"%.1f".format(zoom)}x)", style = MaterialTheme.typography.bodySmall)
                    Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..3f)
                }
                Column {
                    Text("الموضع العمودي", style = MaterialTheme.typography.bodySmall)
                    Slider(value = offsetY, onValueChange = { offsetY = it }, valueRange = -1f..1f)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    saving = true
                    scope.launch {
                        ConnectMediaHelper.encodeCroppedBannerToDataUri(context, sourceUri, offsetY, zoom)
                            .onSuccess { encoded ->
                                onApply(encoded, offsetY, zoom)
                            }
                            .onFailure {
                                AdiTopBanner.show(it.localizedMessage ?: "تعذر قص الصورة", isError = true)
                            }
                        saving = false
                    }
                },
                enabled = !saving,
                modifier = Modifier.testTag("banner_crop_apply_button")
            ) {
                Text(if (saving) "جاري المعالجة..." else "تطبيق الغلاف")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ProfileBannerImage(
    bannerUrl: String,
    modifier: Modifier = Modifier
) {
    val bmp = remember(bannerUrl) {
        if (bannerUrl.startsWith("data:image/")) ConnectMediaHelper.decodeDataUriBitmap(bannerUrl)?.asImageBitmap() else null
    }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = "بانر الملف الشخصي",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else if (bannerUrl.isNotBlank()) {
        AsyncImage(
            model = bannerUrl,
            contentDescription = "بانر الملف الشخصي",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinnedMessagesSheet(
    items: List<PinnedMessageItem>,
    canUnpin: Boolean,
    onJumpTo: (String) -> Unit,
    onUnpinOne: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.primary)
                Text("الرسائل المثبتة (${items.size})", style = MaterialTheme.typography.titleLarge)
            }
            if (items.isEmpty()) {
                Text("لا توجد رسائل مثبتة حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        AdiGlassCard(
                            onClick = {
                                onJumpTo(item.id)
                                onDismiss()
                            },
                            contentPadding = 12.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.senderName.ifBlank { "رسالة مثبتة" },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(item.text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    if (item.pinnedByName.isNotBlank()) {
                                        Text(
                                            text = "ثبّتها ${item.pinnedByName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (canUnpin) {
                                    IconButton(onClick = { onUnpinOne(item.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = "إلغاء تثبيت الرسالة", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun InChatSearchBar(
    query: String,
    matches: List<ConnectMessage>,
    onQueryChange: (String) -> Unit,
    onJumpToMessage: (ConnectMessage) -> Unit,
    onClose: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.US) }
    Surface(
        color = Color.Black.copy(alpha = 0.92f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("ابحث داخل المحادثة...") },
                    leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("in_chat_search_input")
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق البحث")
                }
            }
            if (query.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (matches.isEmpty()) "لا توجد نتائج مطابقة" else "النتائج: ${matches.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (matches.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.height(140.dp)) {
                        items(matches.take(25), key = { it.id }) { m ->
                            val dateStr = m.createdAt?.toDate()?.let { dateFmt.format(it) }.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToMessage(m) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${m.senderName}: ${m.text}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (dateStr.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = dateStr,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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

@Composable
fun ReactionsDetailDialog(
    message: ConnectMessage,
    room: ConnectRoom,
    currentUserId: String,
    onToggleReaction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("التفاعلات على الرسالة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                message.reactions.entries.filter { it.value.isNotEmpty() }.forEach { (emoji, uids) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleReaction(emoji) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$emoji  (${uids.size})", style = MaterialTheme.typography.titleMedium)
                            if (currentUserId in uids) {
                                AdiBadgePill("تفاعلت بها", MaterialTheme.colorScheme.primary)
                            }
                        }
                        val names = uids.joinToString("، ") { uid ->
                            if (uid == currentUserId) "أنت" else room.memberInfo(uid).displayName
                        }
                        Text(names, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun DeleteMessageDialog(
    canDeleteForEveryone: Boolean,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmEveryone by remember { mutableStateOf(false) }

    if (confirmEveryone) {
        AlertDialog(
            onDismissRequest = { confirmEveryone = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("تأكيد الحذف لدى الجميع") },
            text = { Text("سيتم استبدال محتوى هذه الرسالة بعبارة «تم حذف هذه الرسالة» لدى جميع الأعضاء. هل تريد المتابعة؟") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEveryone = false
                        onDeleteForEveryone()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("نعم، احذف لدى الجميع") }
            },
            dismissButton = {
                TextButton(onClick = { confirmEveryone = false }) { Text("إلغاء") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("خيارات حذف الرسالة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDeleteForMe,
                    modifier = Modifier.fillMaxWidth().testTag("delete_for_me_button")
                ) {
                    Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حذف لدي فقط")
                }
                if (canDeleteForEveryone) {
                    Button(
                        onClick = { confirmEveryone = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().testTag("delete_for_everyone_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("حذف لدى الجميع")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectedDevicesSheet(
    sessions: List<UserSession>,
    currentDeviceId: String,
    onRevokeDevice: (String) -> Unit,
    onRevokeAllOthers: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US) }
    val activeOtherCount = sessions.count { it.id != currentDeviceId && !it.revoked }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Devices, null, tint = MaterialTheme.colorScheme.primary)
                Text("الأجهزة المتصلة", style = MaterialTheme.typography.titleLarge)
            }
            if (activeOtherCount > 0) {
                Button(
                    onClick = onRevokeAllOthers,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("revoke_all_other_sessions_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إنهاء جميع الجلسات الأخرى ($activeOtherCount)")
                }
            }
            LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sessions, key = { it.id }) { sess ->
                    val isCurrent = sess.id == currentDeviceId
                    val lastSeen = (sess.lastActiveAt ?: sess.updatedAt ?: sess.createdAt)?.toDate()?.let { dateFmt.format(it) } ?: "الآن"
                    AdiGlassCard(
                        accentBorder = when {
                            isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            sess.revoked -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        },
                        contentPadding = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (sess.deviceType == "TABLET") Icons.Default.TabletAndroid else Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = if (sess.revoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(sess.deviceName.ifBlank { sess.deviceModel }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (isCurrent) AdiBadgePill("هذا الجهاز", MaterialTheme.colorScheme.primary)
                                    else if (sess.revoked) AdiBadgePill("تم إنهاؤه", MaterialTheme.colorScheme.error)
                                }
                                Text("${sess.deviceModel} · ${sess.osVersion}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text("آخر نشاط: $lastSeen", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (!isCurrent && !sess.revoked) {
                                IconButton(onClick = { onRevokeDevice(sess.id) }) {
                                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل خروج الجهاز", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
