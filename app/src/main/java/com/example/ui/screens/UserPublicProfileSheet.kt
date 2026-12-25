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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    onStartChat: (ConnectProfile) -> Unit,
    onSendFriendRequest: (ConnectProfile) -> Unit,
    onBlockUser: (ConnectProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (profileState) {
                UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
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
                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                        AdiErrorBanner(message = profileState.message)
                    }
                }
                is UiState.Success -> {
                    val profile = profileState.data
                    val isSelf = profile.userId == currentUserId
                    val bioPrivacy = PrivacyLevel.fromRaw(profile.bioPrivacy)
                    val canShowBio = isSelf || bioPrivacy == PrivacyLevel.EVERYONE ||
                        (bioPrivacy == PrivacyLevel.FRIENDS && isFriend)
                    val photoPrivacy = PrivacyLevel.fromRaw(profile.photoPrivacy)
                    val shownPhoto = if (
                        isSelf || photoPrivacy == PrivacyLevel.EVERYONE ||
                        (photoPrivacy == PrivacyLevel.FRIENDS && isFriend)
                    ) profile.photoUrl else ""

                    // Banner + overlapping avatar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .border(
                                    1.dp,
                                    Brush.linearGradient(
                                        listOf(secondary.copy(alpha = 0.65f), primary.copy(alpha = 0.5f))
                                    ),
                                    RoundedCornerShape(22.dp)
                                )
                        ) {
                            ProfileBannerImage(
                                bannerUrl = profile.bannerUrl,
                                modifier = Modifier.fillMaxWidth().height(132.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                                        )
                                    )
                            )
                        }

                        // Overlapping avatar
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = 36.dp)
                                .size(86.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(
                                    2.5.dp,
                                    Brush.linearGradient(listOf(primary, secondary)),
                                    CircleShape
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ConnectAvatar(
                                displayName = profile.displayName,
                                photoUrl = shownPhoto,
                                size = 76.dp,
                                accent = primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(44.dp))

                    // Name & handle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    ) {
                        Text(
                            text = profile.displayName.ifBlank { "مستخدم ADI" },
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "حساب موثق",
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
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

                    if (profile.statusText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        AdiBadgePill(
                            text = profile.statusText,
                            color = primary
                        )
                    }

                    // Bio card
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "النبذة التعريفية",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when {
                                    !canShowBio -> "النبذة مخفية حسب إعدادات الخصوصية."
                                    profile.bio.isBlank() -> "لم يضف المستخدم نبذة تعريفية بعد."
                                    else -> profile.bio
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (canShowBio && profile.bio.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Start
                            )
                        }
                    }

                    // Copyable invite code
                    if (profile.inviteCode.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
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

                    // Action buttons
                    if (isSelf) {
                        AdiBadgePill("هذا ملفك الشخصي", secondary)
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onStartChat(profile)
                                    onDismiss()
                                },
                                enabled = !isBlocked,
                                shape = RoundedCornerShape(16.dp),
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
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text("صديق ✓", color = primary)
                                    }
                                }
                                hasPendingRequest -> {
                                    OutlinedButton(
                                        onClick = {},
                                        enabled = false,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text("طلب مُرسل")
                                    }
                                }
                                !isBlocked -> {
                                    OutlinedButton(
                                        onClick = { onSendFriendRequest(profile) },
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("public_profile_add_friend_button")
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("إضافة")
                                    }
                                }
                            }
                        }

                        if (!isBlocked) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    onBlockUser(profile)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حظر المستخدم")
                            }
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            AdiBadgePill("هذا المستخدم محظور", MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
