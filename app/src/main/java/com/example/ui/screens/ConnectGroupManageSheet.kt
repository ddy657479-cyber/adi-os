package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ConnectFriend
import com.example.data.ConnectRoom
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectGroupManageSheet(
    room: ConnectRoom,
    currentUserId: String,
    isPublic: Boolean,
    isAdmin: Boolean,
    isOwner: Boolean,
    isMuted: Boolean,
    friends: List<ConnectFriend>,
    onPickGroupPhoto: () -> Unit,
    onUpdateGroupTitle: (String) -> Unit,
    onShareInvite: () -> Unit,
    onRegenerateInvite: () -> Unit,
    onToggleMute: () -> Unit,
    onAddFriendToGroup: (ConnectFriend) -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onToggleAdmin: (String, Boolean) -> Unit,
    onRemoveMember: (String) -> Unit,
    onRequestLeaveGroup: () -> Unit,
    onRequestDeleteGroup: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    var editTitle by remember(room.title) { mutableStateOf(room.title) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val invitableFriends = remember(friends, room.memberUids) {
        friends.filter { it.friendUid !in room.memberUids }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header with 3-dots menu (Leave / Delete moved here cleanly — no big bottom delete button)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isPublic) "إدارة الغرفة العامة" else "إدارة المجموعة",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.testTag("group_manage_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "خيارات المجموعة",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            if (!isOwner) {
                                DropdownMenuItem(
                                    text = { Text("مغادرة المجموعة", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.ExitToApp, null, tint = MaterialTheme.colorScheme.error)
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onDismiss()
                                        onRequestLeaveGroup()
                                    }
                                )
                            }
                            if (isOwner || isAdmin) {
                                DropdownMenuItem(
                                    text = { Text("حذف المجموعة", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onDismiss()
                                        onRequestDeleteGroup()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Group Header Card
            item {
                AdiGlassCard(
                    accentBorder = primary.copy(alpha = 0.45f),
                    contentPadding = 14.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            GlowingConnectAvatar(
                                displayName = room.title,
                                photoUrl = room.photoUrl,
                                size = 64.dp,
                                ringColor = primary
                            )
                            if (isAdmin) {
                                IconButton(
                                    onClick = onPickGroupPhoto,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                ) {
                                    Icon(
                                        Icons.Default.AddPhotoAlternate,
                                        contentDescription = "تغيير صورة المجموعة",
                                        tint = primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = room.title.ifBlank { if (isPublic) "غرفة عامة" else "مجموعة خاصة" },
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AdiBadgePill("${room.memberUids.size} أعضاء", secondary)
                                AdiBadgePill(
                                    when {
                                        isOwner -> "مؤسس"
                                        isAdmin -> "مشرف"
                                        else -> "عضو"
                                    },
                                    primary
                                )
                            }
                        }
                    }
                }
            }

            // Invite Code Card with Copy / Share / Regenerate buttons
            if (room.inviteCode.isNotBlank()) {
                item {
                    AdiGlassCard(
                        accentBorder = secondary.copy(alpha = 0.55f),
                        contentPadding = 14.dp
                    ) {
                        Text(
                            text = "رمز دعوة المجموعة",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                .border(1.dp, secondary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = room.inviteCode,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = secondary
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(room.inviteCode))
                                Toast.makeText(context, "تم نسخ رمز المجموعة", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ")
                            }
                            TextButton(onClick = onShareInvite) {
                                Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                            if (isAdmin) {
                                TextButton(onClick = onRegenerateInvite) {
                                    Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تجديد")
                                }
                            }
                        }
                    }
                }
            }

            // Group Settings Card
            item {
                AdiGlassCard(contentPadding = 14.dp) {
                    Text(
                        text = "إعدادات المجموعة",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(10.dp))
                    if (isAdmin) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it.take(80) },
                                label = { Text("اسم المجموعة") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onUpdateGroupTitle(editTitle) },
                                enabled = editTitle.isNotBlank() && editTitle != room.title
                            ) { Text("حفظ") }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                            contentDescription = null,
                            tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("إشعارات المجموعة", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (isMuted) "الإشعارات مكتومة حالياً" else "تصلك إشعارات الرسائل الجديدة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = !isMuted,
                            onCheckedChange = { onToggleMute() }
                        )
                    }
                }
            }

            // Add Friends Section (Admins)
            if (isAdmin && invitableFriends.isNotEmpty()) {
                item {
                    Text(
                        text = "إضافة أصدقائك للمجموعة",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = primary
                    )
                }
                items(invitableFriends, key = { "add_${it.friendUid}" }) { friend ->
                    AdiGlassCard(
                        contentPadding = 10.dp,
                        onClick = { onOpenUserProfile(friend.friendUid) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ConnectAvatar(friend.displayName, friend.photoUrl, size = 38.dp)
                            Text(friend.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onAddFriendToGroup(friend) }) {
                                Icon(Icons.Default.PersonAdd, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إضافة")
                            }
                        }
                    }
                }
            }

            // Members List
            item {
                Text(
                    text = "قائمة الأعضاء (${room.memberUids.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            items(room.memberUids, key = { it }) { memberUid ->
                val info = room.memberInfo(memberUid)
                val memberIsOwner = room.isOwner(memberUid)
                val memberIsAdmin = room.isAdmin(memberUid)
                AdiGlassCard(
                    contentPadding = 10.dp,
                    onClick = { onOpenUserProfile(memberUid) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ConnectAvatar(info.displayName, info.photoUrl, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = info.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val roleText = when {
                                memberIsOwner -> "مؤسس"
                                memberIsAdmin -> "مشرف"
                                else -> "عضو"
                            }
                            AdiBadgePill(roleText, if (memberIsOwner) primary else secondary)
                        }
                        if (isAdmin && !memberIsOwner && memberUid != currentUserId) {
                            IconButton(onClick = { onToggleAdmin(memberUid, !memberIsAdmin) }) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = if (memberIsAdmin) "إزالة الإشراف" else "ترقية لمشرف",
                                    tint = if (memberIsAdmin) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRemoveMember(memberUid) }) {
                                Icon(Icons.Default.PersonRemove, contentDescription = "إزالة العضو", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
