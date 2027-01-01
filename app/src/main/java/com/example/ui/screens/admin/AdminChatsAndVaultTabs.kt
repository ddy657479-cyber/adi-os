package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AdiTimeFormatter
import com.example.data.AdminUserSummary
import com.example.data.ConnectMessage
import com.example.data.ConnectRoom
import com.example.data.ConnectStatus
import com.example.data.VaultItem
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard

@Composable
fun AdminChatsViewerTab(
    roomsWithCounts: List<Pair<ConnectRoom, Int>>,
    statuses: List<ConnectStatus>,
    selectedRoom: ConnectRoom?,
    roomMessages: List<ConnectMessage>,
    loading: Boolean,
    onRefresh: () -> Unit,
    onOpenRoom: (ConnectRoom) -> Unit,
    onCloseRoom: () -> Unit,
    onDeleteMessage: (String, String) -> Unit,
    onPinMessage: (String, ConnectMessage) -> Unit,
    onDeleteRoom: (String) -> Unit,
    onDeleteStatus: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showStatuses by remember { mutableStateOf(false) }

    if (selectedRoom != null) {
        BackHandler(onBack = onCloseRoom)
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onCloseRoom) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع للقائمة")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedRoom.title.ifBlank { "محادثة ${selectedRoom.id.take(10)}" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "قراءة فقط — مسجّلة في سجل النشاطات",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                IconButton(onClick = { onDeleteRoom(selectedRoom.id) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "حذف المحادثة", tint = MaterialTheme.colorScheme.error)
                }
            }

            if (loading && roomMessages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(roomMessages, key = { it.id }) { msg ->
                        AdiGlassCard(contentPadding = 10.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = msg.senderName.ifBlank { msg.senderId.take(10) },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = msg.createdAt?.toDate()?.let { AdiTimeFormatter.formatDateTime12h(it) }.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = msg.text.ifBlank { "[${msg.messageType}]" },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactAdminChip(
                                        label = "تثبيت",
                                        icon = Icons.Rounded.PushPin,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        onClick = { onPinMessage(selectedRoom.id, msg) }
                                    )
                                    CompactAdminChip(
                                        label = "حذف",
                                        icon = Icons.Rounded.Delete,
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = { onDeleteMessage(selectedRoom.id, msg.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val filteredRooms = remember(roomsWithCounts, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) roomsWithCounts
        else roomsWithCounts.filter { (room, _) ->
            room.title.lowercase().contains(q) ||
                room.memberProfiles.values.any { profile ->
                    profile["displayName"].orEmpty().lowercase().contains(q) ||
                        profile["codename"].orEmpty().lowercase().contains(q)
                }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showStatuses,
                onClick = { showStatuses = false },
                label = { Text("المحادثات (${roomsWithCounts.size})") }
            )
            FilterChip(
                selected = showStatuses,
                onClick = { showStatuses = true },
                label = { Text("الحالات (${statuses.size})") }
            )
            Box(modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
            }
        }

        if (!showStatuses) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("بحث باسم المستخدم أو المجموعة") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("admin_chats_search")
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredRooms, key = { it.first.id }) { (room, count) ->
                    val participants = room.memberProfiles.values.mapNotNull { profile ->
                        profile["displayName"].orEmpty().ifBlank { profile["codename"].orEmpty() }.takeIf { it.isNotBlank() }
                    }.joinToString(" • ")
                    AdiGlassCard(
                        modifier = Modifier.clickable { onOpenRoom(room) },
                        contentPadding = 12.dp
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = room.title.ifBlank { participants.ifBlank { room.id.take(12) } },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                AdiBadgePill("$count رسالة", MaterialTheme.colorScheme.primary)
                            }
                            if (participants.isNotBlank()) {
                                Text(
                                    text = "الأطراف: $participants",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = room.lastMessageText.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = room.lastMessageAt?.toDate()?.let { AdiTimeFormatter.formatRoomTimestamp(it) }.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(statuses, key = { it.id }) { status ->
                    AdiGlassCard(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = status.displayName.ifBlank { status.username },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = status.text.ifBlank { "[وسائط]" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2
                                )
                            }
                            IconButton(onClick = { onDeleteStatus(status.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف الحالة", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminVaultViewerTab(
    users: List<AdminUserSummary>,
    selectedUser: AdminUserSummary?,
    vaultItems: List<VaultItem>,
    loading: Boolean,
    onSelectUser: (AdminUserSummary) -> Unit,
    onClearUser: () -> Unit,
    onDeleteItem: (String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }

    if (selectedUser != null) {
        BackHandler(onBack = onClearUser)
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onClearUser) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع للمستخدمين")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "خزنة: ${selectedUser.displayName.ifBlank { selectedUser.uid }}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "قراءة فقط — مسجّلة في سجل النشاطات",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (vaultItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("الخزنة الرقمية فارغة لهذا المستخدم.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(vaultItems, key = { it.id }) { item ->
                        AdiGlassCard(contentPadding = 12.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdiBadgePill(item.category, MaterialTheme.colorScheme.secondary)
                                }
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                CompactAdminChip(
                                    label = "حذف العنصر المخالف",
                                    icon = Icons.Rounded.Delete,
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = { onDeleteItem(selectedUser.uid, item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val filteredUsers = remember(users, query) {
        val q = com.example.core.ConnectQrHelper.stripBidiControls(query).trim().lowercase()
        val qUser = q.trimStart('@')
        if (q.isEmpty()) users
        else users.filter {
            it.displayName.lowercase().contains(q) ||
                (qUser.isNotEmpty() && it.username.lowercase().contains(qUser))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("ابحث بالاسم أو \u2066@username\u2069 لاستعراض الخزنة") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("admin_vault_search")
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredUsers, key = { it.uid }) { user ->
                AdiGlassCard(
                    modifier = Modifier.clickable { onSelectUser(user) },
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = user.displayName.ifBlank { "بدون اسم" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            val formattedVaultUser = com.example.core.ConnectQrHelper.formatUsername(user.username)
                            androidx.compose.runtime.CompositionLocalProvider(
                                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                            ) {
                                Text(
                                    text = formattedVaultUser.ifBlank { user.uid.take(12) },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        AdiBadgePill("عرض الخزنة", MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}
