package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.data.BadgeBorderColor
import com.example.data.ConnectFriendRequest
import com.example.data.ConnectProfile
import com.example.data.PrivacyLevel
import com.example.data.ProfileBadgeConfig
import com.example.data.ProfileBadgesConfig
import com.example.data.UiState
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiErrorBanner
import com.example.ui.components.AdiTopBanner
import com.example.ui.components.AdiTopBannerOverlay
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ProfileBadgesRow(
    badges: ProfileBadgesConfig,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh

    val entries = remember(badges) {
        listOf(
            Triple(badges.leader.normalized(), Icons.Default.Groups, secondary),
            Triple(badges.social.normalized(), Icons.Default.People, primary),
            Triple(badges.explorer.normalized(), Icons.Default.Star, primary)
        ).filter { it.first.text.isNotBlank() }
    }

    if (entries.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        entries.forEach { (cfg, icon, defaultAccent) ->
            ProfileBadgeChip(
                config = cfg,
                icon = icon,
                defaultAccent = defaultAccent,
                neutralBg = surfaceHigh.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
internal fun ProfileBadgeChip(
    config: ProfileBadgeConfig,
    icon: ImageVector,
    defaultAccent: Color,
    neutralBg: Color,
    modifier: Modifier = Modifier
) {
    val borderSpec = BadgeBorderColor.fromRaw(config.color)
    val borderColor = borderSpec.hex?.let { Color(it) }
    val chipBg = borderColor?.copy(alpha = 0.14f) ?: neutralBg
    val contentColor = borderColor ?: defaultAccent

    val base = modifier
        .clip(RoundedCornerShape(50.dp))
        .background(chipBg)
    val bordered = if (borderColor != null) {
        base.border(1.5.dp, borderColor, RoundedCornerShape(50.dp))
    } else {
        base
    }

    Row(
        modifier = bordered.padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = config.text.trim().take(11),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (borderColor != null) contentColor else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/**
 * Full-screen read-only user profile page (replaces the old compact bottom sheet).
 * Kept named `UserPublicProfileSheet` as a compatibility wrapper alongside `UserProfilePage`.
 */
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
    UserProfilePage(
        profileState = profileState,
        currentUserId = currentUserId,
        isFriend = isFriend,
        hasPendingRequest = hasPendingRequest,
        isBlocked = isBlocked,
        incomingRequest = incomingRequest,
        localAlias = localAlias,
        onSetLocalAlias = onSetLocalAlias,
        onStartChat = onStartChat,
        onSendFriendRequest = onSendFriendRequest,
        onAcceptRequest = onAcceptRequest,
        onDeclineRequest = onDeclineRequest,
        onBlockUser = onBlockUser,
        onUnblockUser = onUnblockUser,
        onDismiss = onDismiss
    )
}

@Composable
fun UserProfilePage(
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
    onReportUser: (ConnectProfile) -> Unit = {},
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val bgColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    var showAliasDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onDismiss() }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("user_profile_full_screen"),
            color = bgColor
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (profileState) {
                    UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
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
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(12.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                                .testTag("public_profile_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    is UiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(16.dp)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                                    .testTag("public_profile_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "رجوع",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(24.dp))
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

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(bottom = 36.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Edge-to-edge 180dp Banner + Back overlay + Avatar overlapping bottom edge (28dp)
                            item {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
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
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.linearGradient(
                                                            colors = listOf(
                                                                primary.copy(alpha = 0.4f),
                                                                secondary.copy(alpha = 0.28f),
                                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                                            )
                                                        )
                                                    )
                                            )
                                        }
                                        // Bottom transparent fade into page background
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color.Black.copy(alpha = 0.28f),
                                                            Color.Transparent,
                                                            bgColor.copy(alpha = 0.92f)
                                                        )
                                                    )
                                                )
                                        )
                                        // Back button overlay
                                        IconButton(
                                            onClick = onDismiss,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .statusBarsPadding()
                                                .padding(10.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.45f))
                                                .testTag("public_profile_back_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "رجوع",
                                                tint = Color.White
                                            )
                                        }
                                    }

                                    // Avatar + aligned identity block directly under banner
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 152.dp, start = 16.dp, end = 16.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(modifier = Modifier.size(88.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape)
                                                        .background(bgColor)
                                                        .padding(3.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                                        .border(2.dp, primary, CircleShape),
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
                                                            .align(Alignment.BottomEnd)
                                                            .offset(x = (-2).dp, y = (-2).dp)
                                                            .size(18.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF22C55E))
                                                            .border(3.dp, bgColor, CircleShape)
                                                    )
                                                }
                                            }

                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(top = 30.dp),
                                                    horizontalAlignment = Alignment.Start,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = effectiveName,
                                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.onBackground,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textAlign = TextAlign.Start,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        com.example.ui.components.VerifiedBadge(
                                                            isVerified = profile.isVerified,
                                                            size = 20.dp
                                                        )
                                                    }

                                                    if (!isSelf && localAlias.isNotBlank() && localAlias != realName) {
                                                        Text(
                                                            text = "الاسم الأصلي: $realName",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }

                                                    // Up to 3 custom editable badges directly below the name
                                                    ProfileBadgesRow(badges = profile.badges)

                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        val formattedHandle = com.example.core.ConnectQrHelper.formatUsername(profile.username)
                                                        Text(
                                                            text = buildString {
                                                                if (formattedHandle.isNotBlank()) {
                                                                    append(formattedHandle)
                                                                    append(" · ")
                                                                }
                                                                append(profile.codename.ifBlank { "ADI-USER" })
                                                            },
                                                            style = MaterialTheme.typography.labelMedium.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontWeight = FontWeight.Medium,
                                                                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                                            ),
                                                            color = primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }

                                                    if (showOnline) {
                                                        Text(
                                                            text = "متصل الآن",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = Color(0xFF22C55E)
                                                        )
                                                    } else if (profile.statusText.isNotBlank()) {
                                                        AdiBadgePill(
                                                            text = profile.statusText,
                                                            color = secondary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Bio
                            if (canShowBio && profile.bio.isNotBlank()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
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
                            }

                            // 3-column Stats Card (الأصدقاء / الرسائل / المجموعات)
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                        .padding(vertical = 14.dp, horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PublicProfileStatItem(
                                        label = "الأصدقاء",
                                        value = if (!isSelf && profile.hideFriends) "مخفي" else "${profile.friendsCount}",
                                        isHidden = !isSelf && profile.hideFriends,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(30.dp)
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
                                    )
                                    PublicProfileStatItem(
                                        label = "الرسائل",
                                        value = "${profile.messagesCount}",
                                        isHidden = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(30.dp)
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.32f))
                                    )
                                    PublicProfileStatItem(
                                        label = "المجموعات",
                                        value = "${profile.groupsCount}",
                                        isHidden = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Invite code chip
                            if (profile.inviteCode.isNotBlank()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(50.dp))
                                                .clickable {
                                                    clipboard.setText(AnnotatedString(profile.inviteCode))
                                                    AdiTopBanner.show("تم نسخ الرمز ${profile.inviteCode}")
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.ContentCopy,
                                                contentDescription = "نسخ الرمز",
                                                tint = primary,
                                                modifier = Modifier.size(16.dp)
                                            )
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
                                }
                            }

                            // Action Buttons
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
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
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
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
                                                        Text("صديق", color = primary)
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
                                                    Button(
                                                        onClick = { onSendFriendRequest(profile) },
                                                        shape = RoundedCornerShape(14.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("public_profile_add_friend_button")
                                                    ) {
                                                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("إضافة صديق", fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }

                                        if (incomingRequest != null && !isBlocked) {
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

                                        OutlinedButton(
                                            onClick = { onReportUser(profile) },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("public_profile_report_button")
                                        ) {
                                            Icon(Icons.Default.Report, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("إبلاغ")
                                        }
                                    }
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

                // Top-aligned global toast banner overlay inside the full-screen dialog
                AdiTopBannerOverlay()
            }
        }
    }
}

@Composable
private fun PublicProfileStatItem(
    label: String,
    value: String,
    isHidden: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (isHidden) {
            Icon(
                imageVector = Icons.Default.VisibilityOff,
                contentDescription = "القائمة مخفية",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = if (isHidden) "$label (مخفي)" else label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
