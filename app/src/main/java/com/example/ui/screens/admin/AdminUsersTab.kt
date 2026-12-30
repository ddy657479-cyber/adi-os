package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.data.AdminUserSummary
import com.example.data.AppFeature
import com.example.data.UserRestrictions
import com.example.data.UserRole
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AdminUsersTab(
    users: List<AdminUserSummary>,
    loading: Boolean,
    hasMore: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleVerify: (AdminUserSummary) -> Unit,
    onToggleVip: (AdminUserSummary) -> Unit,
    onToggleBan: (AdminUserSummary) -> Unit,
    onToggleMute: (AdminUserSummary) -> Unit,
    onSetRole: (AdminUserSummary, UserRole) -> Unit,
    onLoadUserRestrictions: (String, (UserRestrictions) -> Unit) -> Unit,
    onSaveUserRestrictions: (String, UserRestrictions) -> Unit,
    onExportJson: (AdminUserSummary) -> Unit,
    onDeleteUser: (AdminUserSummary) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<AdminUserSummary?>(null) }
    var restrictionTarget by remember { mutableStateOf<AdminUserSummary?>(null) }
    var restrictionDraft by remember { mutableStateOf(UserRestrictions()) }
    var roleTarget by remember { mutableStateOf<AdminUserSummary?>(null) }

    val filtered = remember(users, query) {
        val q = com.example.core.ConnectQrHelper.stripBidiControls(query).trim().lowercase()
        val qUser = q.trimStart('@')
        val sorted = users.sortedBy { it.displayName.lowercase() }
        if (q.isEmpty()) sorted
        else sorted.filter {
            it.displayName.lowercase().contains(q) ||
                (qUser.isNotEmpty() && it.username.lowercase().contains(qUser)) ||
                it.uid.lowercase().contains(q)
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
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ابحث بالاسم أو \u2066@username\u2069") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_users_search_input")
            )
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("admin_users_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث المستخدمين")
            }
        }

        if (loading && users.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.uid }) { user ->
                    AdminUserCard(
                        user = user,
                        onToggleVerify = { onToggleVerify(user) },
                        onToggleVip = { onToggleVip(user) },
                        onToggleBan = { onToggleBan(user) },
                        onToggleMute = { onToggleMute(user) },
                        onOpenRoles = { roleTarget = user },
                        onOpenRestrictions = {
                            restrictionTarget = user
                            onLoadUserRestrictions(user.uid) { loaded ->
                                restrictionDraft = loaded
                            }
                        },
                        onExportJson = { onExportJson(user) },
                        onDelete = { deleteCandidate = user }
                    )
                }

                if (hasMore) {
                    item {
                        OutlinedButton(
                            onClick = onLoadMore,
                            enabled = !loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_users_load_more")
                        ) {
                            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("تحميل المزيد (25 مستخدم)")
                        }
                    }
                }
            }
        }
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("تأكيد حذف المستخدم") },
            text = { Text("سيتم حذف بيانات «${target.displayName.ifBlank { target.uid }}» من قاعدة البيانات. لا يمكن التراجع.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteUser(target)
                    deleteCandidate = null
                }) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("إلغاء") }
            }
        )
    }

    roleTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { roleTarget = null },
            title = { Text("تعيين دور ${target.displayName.ifBlank { "المستخدم" }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserRole.entries.forEach { role ->
                        FilterChip(
                            selected = target.role == role,
                            onClick = {
                                onSetRole(target, role)
                                roleTarget = null
                            },
                            label = { Text("${role.labelAr} (${role.rawValue})") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { roleTarget = null }) { Text("إغلاق") }
            }
        )
    }

    restrictionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { restrictionTarget = null },
            title = { Text("تقييد الميزات: ${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppFeature.entries.forEach { feature ->
                        val restricted = restrictionDraft.isRestricted(feature)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("حظر ${feature.labelAr}", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = restricted,
                                onCheckedChange = { checked ->
                                    restrictionDraft = restrictionDraft.withRestricted(feature, checked)
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveUserRestrictions(target.uid, restrictionDraft)
                    restrictionTarget = null
                }) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { restrictionTarget = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUserSummary,
    onToggleVerify: () -> Unit,
    onToggleVip: () -> Unit,
    onToggleBan: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenRoles: () -> Unit,
    onOpenRestrictions: () -> Unit,
    onExportJson: () -> Unit,
    onDelete: () -> Unit
) {
    AdiGlassCard(
        accentBorder = when {
            user.isBanned -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            user.isVip -> Color(0xFFF59E0B).copy(alpha = 0.6f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        },
        contentPadding = 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (user.photoUrl.isNotBlank()) {
                        val bmp = remember(user.photoUrl) {
                            if (user.photoUrl.startsWith("data:image/")) ConnectMediaHelper.decodeDataUriBitmap(user.photoUrl) else null
                        }
                        AsyncImage(
                            model = bmp ?: user.photoUrl,
                            contentDescription = "صورة المستخدم",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = user.displayName.ifBlank { "بدون اسم" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        VerifiedBadge(isVerified = user.isVerified, size = 15.dp)
                    }
                    val formattedAdminUser = com.example.core.ConnectQrHelper.formatUsername(user.username)
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                    ) {
                        Text(
                            text = formattedAdminUser.ifBlank { user.uid.take(12) },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "اليوم: ${user.todayMessages} رسالة • ${user.todayImages} صورة • ${user.todayAudio} صوت • ${user.todayVideo} فيديو",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AdiBadgePill(user.role.labelAr, MaterialTheme.colorScheme.secondary)
                if (user.isVerified) AdiBadgePill("موثق", Color(0xFF3B82F6))
                if (user.isVip) AdiBadgePill("VIP", Color(0xFFF59E0B))
                if (user.isBanned) AdiBadgePill("محظور", MaterialTheme.colorScheme.error)
                if (user.isMuted) AdiBadgePill("مكتوم", MaterialTheme.colorScheme.tertiary)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactAdminChip(
                    label = if (user.isVerified) "إلغاء توثيق" else "توثيق",
                    icon = Icons.Rounded.Verified,
                    tint = Color(0xFF3B82F6),
                    onClick = onToggleVerify
                )
                CompactAdminChip(
                    label = if (user.isVip) "إلغاء VIP" else "VIP",
                    icon = Icons.Rounded.Star,
                    tint = Color(0xFFF59E0B),
                    onClick = onToggleVip
                )
                CompactAdminChip(
                    label = if (user.isBanned) "فك حظر" else "حظر",
                    icon = Icons.Rounded.Block,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onToggleBan
                )
                CompactAdminChip(
                    label = if (user.isMuted) "فك كتم" else "كتم",
                    icon = Icons.Rounded.VolumeOff,
                    tint = MaterialTheme.colorScheme.tertiary,
                    onClick = onToggleMute
                )
                CompactAdminChip("الدور", Icons.Rounded.Person, MaterialTheme.colorScheme.secondary, onOpenRoles)
                CompactAdminChip("تقييد", Icons.Rounded.Lock, MaterialTheme.colorScheme.primary, onOpenRestrictions)
                CompactAdminChip("JSON", Icons.Rounded.Code, MaterialTheme.colorScheme.onSurfaceVariant, onExportJson)
                CompactAdminChip("حذف", Icons.Rounded.Delete, MaterialTheme.colorScheme.error, onDelete)
            }
        }
    }
}

@Composable
fun CompactAdminChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = tint
            )
        }
    }
}
