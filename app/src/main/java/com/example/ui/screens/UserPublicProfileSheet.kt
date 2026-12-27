package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.data.ConnectFriendRequest
import com.example.data.ConnectProfile
import com.example.data.PrivacyLevel
import com.example.data.UiState
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiErrorBanner
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserPublicProfileSheet(
    profileState: UiState<ConnectProfile>,
    currentUserId: String,
    isFriend: Boolean,
    hasPendingRequest: Boolean,
    isBlocked: Boolean,
    incomingRequest: ConnectFriendRequest? = null,
    localAlias: String = "",
    onSetLocalAlias: (String, String) -> Unit = { _, _ -> },
    onStartChat: (ConnectProfile) -> Unit,
    onSendFriendRequest: (ConnectProfile) -> Unit,
    onAcceptRequest: (ConnectFriendRequest) -> Unit = {},
    onDeclineRequest: (ConnectFriendRequest) -> Unit = {},
    onBlockUser: (ConnectProfile) -> Unit,
    onUnblockUser: (ConnectProfile) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    var showAliasDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (profileState) {
                UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = primary)
                            Text(
                                text = "جاري تحميل الملف الشخصي...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.padding(vertical = 24.dp)) {
                        AdiErrorBanner(message = profileState.message)
                    }
                }
                is UiState.Success -> {
                    val profile = profileState.data
                    val isSelf = profile.userId == currentUserId
                    val realName = profile.displayName.ifBlank { "مستخدم ADI" }
                    val effectiveName = if (!isSelf && localAlias.isNotBlank()) localAlias else realName
                    val bioPrivacy = PrivacyLevel.fromRaw(profile.bioPrivacy)
                    val canShowBio = isSelf || bioPrivacy == PrivacyLevel.EVERYONE ||
                        (bioPrivacy == PrivacyLevel.FRIENDS && isFriend)
                    val photoPrivacy = PrivacyLevel.fromRaw(profile.photoPrivacy)
                    val shownPhoto = if (
                        isSelf || photoPrivacy == PrivacyLevel.EVERYONE ||
                        (photoPrivacy == PrivacyLevel.FRIENDS && isFriend)
                    ) profile.photoUrl else ""
                    val showOnline = !isSelf && profile.showOnlineStatus && profile.online

                    // Banner header with transparent gradient + Avatar overlay
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        if (profile.bannerUrl.isNotBlank()) {
                            val bannerBmp = remember(profile.bannerUrl) {
                                if (profile.bannerUrl.startsWith("data:image/")) {
                                    ConnectMediaHelper.decodeDataUriBitmap(profile.bannerUrl)
                                } else null
                            }
                            AsyncImage(
                                model = bannerBmp ?: profile.bannerUrl,
                                contentDescription = "بانر المستخدم",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(130.dp),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(130.dp)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                primary.copy(alpha = 0.34f),
                                                secondary.copy(alpha = 0.24f),
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                        )
                                    )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f)
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier.align(Alignment.BottomCenter),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(
                                        2.5.dp,
                                        Brush.linearGradient(listOf(primary, secondary)),
                                        CircleShape
                                    )
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                ConnectAvatar(
                                    displayName = effectiveName,
                                    photoUrl = shownPhoto,
                                    size = 82.dp,
                                    accent = primary
                                )
                            }
                            if (showOnline) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22C55E))
                                        .border(3.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Display name (local alias if set)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = effectiveName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "حساب موثق",
                            tint = primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    if (!isSelf && localAlias.isNotBlank() && localAlias != realName) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "الاسم الأصلي: $realName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = profile.handleDisplay,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = secondary
                        )
                    }

                    if (showOnline) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "متصل الآن",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF22C55E)
                        )
                    } else if (profile.statusText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        AdiBadgePill(
                            text = profile.statusText,
                            color = primary
                        )
                    }

                    // Friends count OR "القائمة مخفية" when hideFriends is enabled
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(50.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (!isSelf && profile.hideFriends) Icons.Default.VisibilityOff else Icons.Default.People,
                            contentDescription = null,
                            tint = if (!isSelf && profile.hideFriends) MaterialTheme.colorScheme.onSurfaceVariant else primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (!isSelf && profile.hideFriends) {
                                "الأصدقاء: القائمة مخفية"
                            } else {
                                "الأصدقاء: ${profile.friendsCount}"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (!isSelf && profile.hideFriends) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Bio (shown only when present or privacy allows)
                    if (canShowBio && profile.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = profile.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start
                            )
                        }
                    }

                    // Copyable invite code
                    if (profile.inviteCode.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(50.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(profile.inviteCode))
                                    Toast.makeText(context, "تم نسخ الرمز ${profile.inviteCode}", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "نسخ الرمز", tint = primary, modifier = Modifier.size(15.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = profile.inviteCode,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    if (isSelf) {
                        AdiBadgePill("هذا ملفك الشخصي", secondary)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onStartChat(profile)
                                    onDismiss()
                                },
                                enabled = !isBlocked,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = primary,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("public_profile_chat_button")
                            ) {
                                Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مراسلة", fontWeight = FontWeight.Bold)
                            }

                            when {
                                isFriend -> {
                                    OutlinedButton(
                                        onClick = {},
                                        enabled = false,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text("صديق ✓", color = primary)
                                    }
                                }
                                incomingRequest != null && !isBlocked -> {
                                    Button(
                                        onClick = { onAcceptRequest(incomingRequest) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("public_profile_accept_request_button")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("قبول")
                                    }
                                }
                                hasPendingRequest -> {
                                    OutlinedButton(
                                        onClick = {},
                                        enabled = false,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text("طلب مُرسل")
                                    }
                                }
                                !isBlocked -> {
                                    OutlinedButton(
                                        onClick = { onSendFriendRequest(profile) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("public_profile_add_friend_button")
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("إضافة صديق")
                                    }
                                }
                            }
                        }

                        if (incomingRequest != null && !isBlocked) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onDeclineRequest(incomingRequest) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("public_profile_decline_request_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("رفض طلب الصداقة")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showAliasDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("public_profile_edit_alias_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (localAlias.isNotBlank()) "تعديل الاسم المحلي ($localAlias)" else "تغيير الاسم عندي فقط")
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        if (!isBlocked) {
                            OutlinedButton(
                                onClick = {
                                    onBlockUser(profile)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("public_profile_block_button")
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حظر")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onUnblockUser(profile)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("public_profile_unblock_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("إلغاء الحظر")
                            }
                        }
                    }

                    if (showAliasDialog) {
                        LocalAliasDialog(
                            realName = realName,
                            currentAlias = localAlias,
                            onSave = { next ->
                                onSetLocalAlias(profile.userId, next)
                                showAliasDialog = false
                            },
                            onDismiss = { showAliasDialog = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LocalAliasDialog(
    realName: String,
    currentAlias: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftAlias by remember(currentAlias) { mutableStateOf(currentAlias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("تغيير الاسم محلياً") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "هذا الاسم يظهر لك على جهازك فقط ولن يتغير الاسم الحقيقي ($realName) عند باقي المستخدمين.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draftAlias,
                    onValueChange = { draftAlias = it.take(60) },
                    label = { Text("الاسم المحلي") },
                    placeholder = { Text(realName) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_alias_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draftAlias.trim()) },
                modifier = Modifier.testTag("save_local_alias_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (currentAlias.isNotBlank()) {
                    TextButton(onClick = { onSave("") }) {
                        Text("الأصلي", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("إلغاء")
                }
            }
        }
    )
}
