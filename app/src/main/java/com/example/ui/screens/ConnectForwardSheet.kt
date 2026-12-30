package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectForwardSheet(
    rooms: List<ConnectRoom>,
    currentUserId: String,
    contactAliases: Map<String, String> = emptyMap(),
    messageCount: Int,
    busy: Boolean,
    onForward: (selectedRooms: List<ConnectRoom>, includeSavedMessages: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    var query by remember { mutableStateOf("") }
    var selectSaved by remember { mutableStateOf(false) }
    var selectedRoomIds by remember { mutableStateOf(emptySet<String>()) }

    val availableRooms = remember(rooms, currentUserId, query, contactAliases) {
        val q = query.trim().lowercase()
        rooms.filter { !it.isSelfChat(currentUserId) }.filter { r ->
            val peer = r.peerUid(currentUserId)
            val realTitle = r.displayTitleFor(currentUserId)
            val alias = peer?.let { contactAliases[it].orEmpty() }.orEmpty()
            q.isEmpty() || realTitle.lowercase().contains(q) || alias.lowercase().contains(q)
        }
    }

    val totalSelected = selectedRoomIds.size + if (selectSaved) 1 else 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (messageCount > 1) "مشاركة / إعادة توجيه ($messageCount رسائل)" else "مشاركة / إعادة توجيه",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ابحث عن محادثة أو مجموعة...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("forward_search_input")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                // Pinned Saved Messages option ("ملاحظاتي")
                item(key = "saved_messages") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selectSaved) primary.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f)
                            )
                            .border(
                                1.dp,
                                if (selectSaved) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { selectSaved = !selectSaved }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("forward_saved_messages_item"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = "ملاحظاتي", tint = primary, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ملاحظاتي (رسائلي المحفوظة)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("احفظها في محادثتك الشخصية", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(
                            imageVector = if (selectSaved) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selectSaved) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(availableRooms, key = { it.id.ifBlank { "${it.directKey}_${it.title.hashCode()}" } }) { room ->
                    val isSelected = room.id in selectedRoomIds
                    val isGroup = ConnectRoomType.fromRaw(room.roomType) != ConnectRoomType.DIRECT
                    val peerUid = room.peerUid(currentUserId)
                    val realTitle = room.displayTitleFor(currentUserId)
                    val alias = if (!isGroup && !peerUid.isNullOrBlank()) contactAliases[peerUid] else null
                    val displayTitle = alias?.takeIf { it.isNotBlank() } ?: realTitle
                    val photo = room.displayPhotoFor(currentUserId)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) secondary.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
                            )
                            .border(
                                1.dp,
                                if (isSelected) secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                selectedRoomIds = if (isSelected) selectedRoomIds - room.id else selectedRoomIds + room.id
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ConnectAvatar(displayTitle, photo, size = 40.dp, accent = if (isGroup) secondary else primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isGroup) Icon(Icons.Default.Group, null, Modifier.size(14.dp), tint = secondary)
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (isGroup) "${room.memberUids.size} أعضاء" else "محادثة خاصة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("إلغاء") }
                Button(
                    onClick = {
                        val targets = rooms.filter { it.id in selectedRoomIds }
                        onForward(targets, selectSaved)
                    },
                    enabled = !busy && totalSelected > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("forward_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (totalSelected > 0) "إرسال ($totalSelected)" else "اختر مستلماً")
                }
            }
        }
    }
}
