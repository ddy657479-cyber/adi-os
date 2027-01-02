package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ConnectFriend
import com.example.data.DefaultSquadEmojis
import com.example.data.SQUAD_GROUP_MAX_MEMBERS
import com.example.data.SQUAD_MAX_SLOTS
import com.example.data.SquadMember
import com.example.ui.theme.AdiEmeraldPrimary
import com.example.ui.theme.AdiThemePurple
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Compact 4-slot Squad strip rendered INSIDE Messaging (never as a separate Profile section).
 * Shows real circular profile photos (with initial-letter fallback), supports opening a
 * player's profile on avatar tap, and includes the Create/Open Squad Group button.
 */
@Composable
fun ConnectSquadSection(
    members: List<SquadMember>,
    editable: Boolean,
    title: String = "السكواد الرباعي",
    friends: List<ConnectFriend> = emptyList(),
    busy: Boolean = false,
    hasSquadGroup: Boolean = false,
    squadGroupMemberCount: Int = 0,
    onCreateOrOpenSquadGroup: () -> Unit = {},
    onOpenMemberProfile: (String) -> Unit = {},
    onSaveSlot: (slotIndex: Int, name: String, photoUrl: String, emoji: String, memberUid: String, onDone: () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteSlot: (slotIndex: Int, onDone: () -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val slotMap = remember(members) { members.associateBy { it.slotIndex } }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (editable) "connect_squad_section" else "peer_squad_section"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    primary.copy(alpha = 0.45f),
                    AdiThemePurple.copy(alpha = 0.40f)
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!editable) {
                        Text(
                            text = "للعرض فقط",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = primary.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, primary.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = "${slotMap.size}/$SQUAD_MAX_SLOTS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in 0 until SQUAD_MAX_SLOTS) {
                    val member = slotMap[index]
                    SquadSlotCard(
                        slotIndex = index,
                        member = member,
                        editable = editable,
                        onAvatarClick = {
                            val uid = member?.memberUid.orEmpty()
                            if (uid.isNotBlank()) {
                                onOpenMemberProfile(uid)
                            } else if (editable) {
                                editingSlotIndex = index
                            }
                        },
                        onEditClick = {
                            if (editable) editingSlotIndex = index
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (editable) {
                    SquadGroupActionSlot(
                        hasSquadGroup = hasSquadGroup,
                        memberCount = squadGroupMemberCount,
                        busy = busy,
                        onClick = onCreateOrOpenSquadGroup,
                        modifier = Modifier.width(68.dp)
                    )
                }
            }
        }
    }

    val activeSlot = editingSlotIndex
    if (editable && activeSlot != null) {
        SquadSlotEditorDialog(
            slotIndex = activeSlot,
            existing = slotMap[activeSlot],
            friends = friends,
            busy = busy,
            onDismiss = { editingSlotIndex = null },
            onSave = { name, photoUrl, emoji, memberUid ->
                onSaveSlot(activeSlot, name, photoUrl, emoji, memberUid) {
                    editingSlotIndex = null
                }
            },
            onDelete = {
                onDeleteSlot(activeSlot) {
                    editingSlotIndex = null
                }
            }
        )
    }
}

@Composable
private fun SquadGroupActionSlot(
    hasSquadGroup: Boolean,
    memberCount: Int,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (hasSquadGroup) AdiEmeraldPrimary else AdiThemePurple
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.18f),
                        accent.copy(alpha = 0.08f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag(if (hasSquadGroup) "open_squad_group_button" else "create_squad_group_button"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f))
                .border(1.4.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = accent
                )
            } else {
                Icon(
                    imageVector = if (hasSquadGroup) Icons.Default.Groups else Icons.Default.GroupAdd,
                    contentDescription = if (hasSquadGroup) "فتح مجموعة السكواد" else "إنشاء مجموعة السكواد",
                    tint = accent,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = if (hasSquadGroup) "فتح المجموعة" else "إنشاء مجموعة",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                lineHeight = 11.sp
            ),
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        if (hasSquadGroup && memberCount > 0) {
            Text(
                text = "$memberCount/$SQUAD_GROUP_MAX_MEMBERS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SquadSlotCard(
    slotIndex: Int,
    member: SquadMember?,
    editable: Boolean,
    onAvatarClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val isFilled = member != null && member.name.isNotBlank()
    val slotAccent = when (slotIndex) {
        0 -> AdiEmeraldPrimary
        1 -> AdiThemePurple
        2 -> Color(0xFF4F8DFF)
        else -> Color(0xFFFFB74D)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isFilled) slotAccent.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
            )
            .border(
                width = 1.dp,
                color = if (isFilled) slotAccent.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp)
            )
            .then(
                if (!isFilled && editable) Modifier.clickable(onClick = onEditClick)
                else if (isFilled) Modifier.clickable(onClick = onAvatarClick)
                else Modifier
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag("squad_slot_$slotIndex"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isFilled -> {
                    ConnectAvatar(
                        displayName = member!!.name,
                        photoUrl = member.photoUrl,
                        size = 44.dp,
                        accent = slotAccent
                    )
                }
                editable -> {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "إضافة لاعب للخانة ${slotIndex + 1}",
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "خانة فارغة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (isFilled && editable) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(0.9.dp, slotAccent.copy(alpha = 0.8f), CircleShape)
                        .clickable(onClick = onEditClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "تعديل الخانة ${slotIndex + 1}",
                        tint = slotAccent,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
        Text(
            text = when {
                isFilled -> member!!.name
                editable -> "إضافة"
                else -> "فارغ"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isFilled) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp
            ),
            color = if (isFilled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFilled && editable) Modifier.clickable(onClick = onEditClick) else Modifier)
        )
    }
}

@Composable
private fun SquadSlotEditorDialog(
    slotIndex: Int,
    existing: SquadMember?,
    friends: List<ConnectFriend>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, photoUrl: String, emoji: String, memberUid: String) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var photoUrl by remember(existing) { mutableStateOf(existing?.photoUrl.orEmpty()) }
    var selectedMemberUid by remember(existing) { mutableStateOf(existing?.memberUid.orEmpty()) }
    var selectedEmoji by remember(existing) { mutableStateOf(existing?.avatarEmoji?.ifBlank { "🎮" } ?: "🎮") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text(
                text = if (existing == null) "إضافة لاعب — الخانة ${slotIndex + 1}" else "تعديل الخانة ${slotIndex + 1}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(40)
                        errorMsg = null
                    },
                    label = { Text("اسم اللاعب") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { err -> { Text(err) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("squad_name_input")
                )

                Text(
                    text = "اختر أيقونة احتياطية",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    DefaultSquadEmojis.forEach { emoji ->
                        val active = selectedEmoji == emoji
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { selectedEmoji = emoji },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .border(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 18.sp)
                            }
                        }
                    }
                }

                if (friends.isNotEmpty()) {
                    Text(
                        text = "اختيار سريع من الأصدقاء",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        friends.take(12).forEach { friend ->
                            OutlinedButton(
                                onClick = {
                                    name = friend.displayName.take(40)
                                    photoUrl = friend.photoUrl.trim().take(45_000)
                                    selectedMemberUid = friend.friendUid
                                    errorMsg = null
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                ConnectAvatar(
                                    displayName = friend.displayName,
                                    photoUrl = friend.photoUrl,
                                    size = 24.dp,
                                    accent = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(friend.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (photoUrl.startsWith("data:image/")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ConnectAvatar(
                            displayName = name.ifBlank { "A" },
                            photoUrl = photoUrl,
                            size = 34.dp,
                            accent = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "تم جلب صورة البروفايل تلقائياً",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = photoUrl,
                        onValueChange = { photoUrl = it.take(600) },
                        label = { Text("رابط صورة (اختياري https://)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (existing != null) {
                    TextButton(
                        onClick = onDelete,
                        enabled = !busy,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("squad_delete_slot_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("حذف الخانة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isBlank()) {
                        errorMsg = "يرجى كتابة اسم اللاعب."
                    } else {
                        val cleanUrl = photoUrl.trim().take(45_000).let { url ->
                            if (url.startsWith("https://", ignoreCase = true) ||
                                url.startsWith("data:image/", ignoreCase = true)
                            ) url else ""
                        }
                        onSave(trimmed, cleanUrl, selectedEmoji, selectedMemberUid)
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("squad_save_slot_button")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("حفظ")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.height(48.dp)) {
                Text("إلغاء")
            }
        }
    )
}
