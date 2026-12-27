package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectQrHelper
import com.example.data.ConnectFriend
import com.example.data.UserProfile
import com.example.data.UsernameAvailability
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun UserProfileScreen(
    profile: UserProfile?,
    publicUsername: String,
    photoUrl: String?,
    bannerUrlOverride: String? = null,
    friends: List<ConnectFriend> = emptyList(),
    messagesCount: Int = 0,
    groupsCount: Int = 0,
    hideFriends: Boolean = false,
    usernameAvailability: UsernameAvailability = UsernameAvailability.Idle,
    startInEditMode: Boolean = false,
    onConsumeStartInEditMode: () -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    onCheckUsername: (String) -> Unit = {},
    onSaveUsername: (String) -> Unit = {},
    onToggleHideFriends: (Boolean) -> Unit = {},
    onUploadBanner: (Uri) -> Unit = {},
    onOpenFriendProfile: (String) -> Unit = {},
    onOpenChatWithFriend: (ConnectFriend) -> Unit = {},
    onRemoveFriend: (String) -> Unit = {},
    onSaveProfile: (
        displayName: String,
        codename: String,
        bio: String,
        photoUrl: String?,
        bannerUrl: String?,
        bannerOffsetY: Double?,
        bannerZoom: Double?
    ) -> Unit,
    onSwitchAccount: () -> Unit = {},
    onBack: () -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var showFriendsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(startInEditMode) {
        if (startInEditMode) {
            isEditing = true
            onConsumeStartInEditMode()
        }
    }

    if (isEditing) {
        EditProfileView(
            profile = profile,
            publicUsername = publicUsername,
            photoUrl = photoUrl,
            usernameAvailability = usernameAvailability,
            onCheckUsername = onCheckUsername,
            onSaveProfile = { name, codename, bio, photo, banner, offsetY, zoom, newUsername ->
                onSaveProfile(name, codename, bio, photo, banner, offsetY, zoom)
                if (newUsername != ConnectQrHelper.canonicalizeUsername(publicUsername)) {
                    onSaveUsername(newUsername)
                }
                isEditing = false
            },
            onClose = { isEditing = false }
        )
        return
    }

    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bgColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val displayName = profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI"
    val codename = profile?.codename?.ifBlank { "ADI-USER" } ?: "ADI-USER"
    val bio = profile?.bio.orEmpty()
    val effectivePhoto = profile?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl.orEmpty()
    val effectiveBanner = bannerUrlOverride?.takeIf { it.isNotBlank() } ?: profile?.bannerUrl.orEmpty()
    val bannerOffsetY by remember(profile?.bannerOffsetY) { mutableDoubleStateOf(profile?.bannerOffsetY ?: 0.0) }
    val bannerZoom by remember(profile?.bannerZoom) { mutableDoubleStateOf(profile?.bannerZoom ?: 1.0) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { encoded ->
                        onSaveProfile(displayName, codename, bio, encoded, effectiveBanner, bannerOffsetY, bannerZoom)
                    }
                    .onFailure {
                        Toast.makeText(context, it.localizedMessage ?: "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadBanner(uri)
        }
    }

    val badges = remember(friends.size, messagesCount, groupsCount, publicUsername) {
        buildList {
            add(ProfileBadgeItem("موثّق", Icons.Default.Verified, primary))
            if (friends.isNotEmpty()) {
                add(ProfileBadgeItem("اجتماعي", Icons.Default.People, secondary))
            }
            if (messagesCount >= 3) {
                add(ProfileBadgeItem("متواصل", Icons.Default.Forum, primary))
            }
            if (groupsCount >= 1) {
                add(ProfileBadgeItem("قائد", Icons.Default.Groups, secondary))
            }
            if (publicUsername.isNotBlank()) {
                add(ProfileBadgeItem("مستكشف", Icons.Default.Star, primary))
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(top = 0.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Banner (176.dp with transparent gradient) + Top Bar Overlay
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                if (effectiveBanner.isNotBlank()) {
                    val bannerBmp = remember(effectiveBanner) {
                        if (effectiveBanner.startsWith("data:image/")) {
                            ConnectMediaHelper.decodeDataUriBitmap(effectiveBanner)
                        } else null
                    }
                    AsyncImage(
                        model = bannerBmp ?: effectiveBanner,
                        contentDescription = "خلفية الملف الشخصي",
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
                                        primary.copy(alpha = 0.34f),
                                        secondary.copy(alpha = 0.22f),
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                )
                            )
                    )
                }

                // Smooth transparent vertical gradient into background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.32f),
                                    Color.Transparent,
                                    bgColor.copy(alpha = 0.65f),
                                    bgColor
                                )
                            )
                        )
                )

                // Top Bar: Menu, Account Switch, and Friends Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(bgColor.copy(alpha = 0.68f))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape)
                                .testTag("profile_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "القائمة الجانبية",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onSwitchAccount,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(bgColor.copy(alpha = 0.68f))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape)
                                .testTag("profile_switch_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwitchAccount,
                                contentDescription = "تبديل الحساب",
                                tint = primary
                            )
                        }
                    }

                    // Friends count badge (top corner of header)
                    Surface(
                        onClick = { showFriendsSheet = true },
                        shape = RoundedCornerShape(50.dp),
                        color = bgColor.copy(alpha = 0.78f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, primary.copy(alpha = 0.6f), RoundedCornerShape(50.dp))
                            .testTag("profile_friends_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = "قائمة الأصدقاء",
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "الأصدقاء (${friends.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // Banner Edit Camera Button (bottom-start inside banner)
                IconButton(
                    onClick = {
                        bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(bgColor.copy(alpha = 0.76f))
                        .border(1.dp, primary.copy(alpha = 0.55f), CircleShape)
                        .testTag("profile_edit_banner_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "تغيير صورة البانر",
                        tint = primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Identity Row Header: Avatar visually LEFT, Name/@username/Codename/Bio visually RIGHT
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Avatar on the LEFT
                        Box(modifier = Modifier.size(92.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(2.5.dp, primary, CircleShape)
                                    .clickable {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (effectivePhoto.isNotBlank()) {
                                    val bmp = remember(effectivePhoto) {
                                        if (effectivePhoto.startsWith("data:image/")) {
                                            ConnectMediaHelper.decodeDataUriBitmap(effectivePhoto)
                                        } else null
                                    }
                                    AsyncImage(
                                        model = bmp ?: effectivePhoto,
                                        contentDescription = "صورة المستخدم",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(primary)
                                    .border(2.dp, bgColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "تغيير الصورة الشخصية",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        // Name, @username, Codename, Bio on the RIGHT
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Start
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = buildString {
                                            if (publicUsername.isNotBlank()) {
                                                append("@$publicUsername")
                                                append("  ·  ")
                                            }
                                            append(codename)
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (bio.isNotBlank()) {
                                    Text(
                                        text = bio,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Start
                                    )
                                }
                            }
                        }
                    }
                }

                // Achievement Badges Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    badges.forEach { badge ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(badge.color.copy(alpha = 0.14f))
                                .border(1.dp, badge.color.copy(alpha = 0.45f), RoundedCornerShape(50.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = badge.icon,
                                contentDescription = null,
                                tint = badge.color,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = badge.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = badge.color
                            )
                        }
                    }
                }

                // 3 Sleek Stats (الأصدقاء، الرسائل، المجموعات)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileStatCounter(
                        label = "الأصدقاء",
                        count = friends.size,
                        onClick = { showFriendsSheet = true },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    )
                    ProfileStatCounter(
                        label = "الرسائل",
                        count = messagesCount,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    )
                    ProfileStatCounter(
                        label = "المجموعات",
                        count = groupsCount,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Primary Emerald "تعديل الملف" Button
                Surface(
                    onClick = { isEditing = true },
                    shape = RoundedCornerShape(50.dp),
                    color = primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_edit_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تعديل الملف", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }

    if (showFriendsSheet) {
        ProfileFriendsSheet(
            friends = friends,
            hideFriends = hideFriends,
            onToggleHideFriends = onToggleHideFriends,
            onOpenFriendProfile = { uid ->
                showFriendsSheet = false
                onOpenFriendProfile(uid)
            },
            onOpenChat = { friend ->
                showFriendsSheet = false
                onOpenChatWithFriend(friend)
            },
            onRemoveFriend = onRemoveFriend,
            onDismiss = { showFriendsSheet = false }
        )
    }
}

private data class ProfileBadgeItem(
    val label: String,
    val icon: ImageVector,
    val color: Color
)

@Composable
private fun ProfileStatCounter(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileFriendsSheet(
    friends: List<ConnectFriend>,
    hideFriends: Boolean,
    onToggleHideFriends: (Boolean) -> Unit,
    onOpenFriendProfile: (String) -> Unit,
    onOpenChat: (ConnectFriend) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "قائمة الأصدقاء (${friends.size})",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            // Hide Friends List Toggle (users/{uid} / connect_profiles/{uid}.hideFriends)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (hideFriends) Icons.Default.VisibilityOff else Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("إخفاء قائمة الأصدقاء", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = if (hideFriends) "ستظهر رسالة «القائمة مخفية» للآخرين" else "يمكن للآخرين رؤية عدد أصدقائك",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = hideFriends,
                    onCheckedChange = onToggleHideFriends,
                    modifier = Modifier.testTag("profile_hide_friends_switch")
                )
            }

            if (friends.isEmpty()) {
                AdiEmptyState(
                    icon = Icons.Default.Person,
                    title = "لا يوجد أصدقاء بعد",
                    subtitle = "أضف أصدقاء عبر البحث بـ @username من شاشة الرسائل."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(friends, key = { it.friendUid }) { friend ->
                        AdiGlassCard(
                            contentPadding = 10.dp,
                            onClick = { onOpenFriendProfile(friend.friendUid) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ConnectAvatar(friend.displayName, friend.photoUrl, size = 42.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = friend.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (friend.username.isNotBlank()) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = "@${friend.username}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { onOpenChat(friend) }) {
                                    Icon(Icons.Default.Forum, contentDescription = "إرسال رسالة", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onRemoveFriend(friend.friendUid) }) {
                                    Icon(Icons.Default.PersonRemove, contentDescription = "إزالة صديق", tint = MaterialTheme.colorScheme.error)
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
private fun EditProfileView(
    profile: UserProfile?,
    publicUsername: String,
    photoUrl: String?,
    usernameAvailability: UsernameAvailability,
    onCheckUsername: (String) -> Unit,
    onSaveProfile: (
        displayName: String,
        codename: String,
        bio: String,
        photoUrl: String?,
        bannerUrl: String?,
        bannerOffsetY: Double?,
        bannerZoom: Double?,
        canonicalUsername: String
    ) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.background

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var username by remember(publicUsername) { mutableStateOf(publicUsername) }
    var codename by remember(profile?.codename) { mutableStateOf(profile?.codename ?: "ADI-USER") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var customPhotoUrl by remember(profile?.photoUrl, photoUrl) {
        mutableStateOf(profile?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl.orEmpty())
    }
    val bannerUrl = profile?.bannerUrl.orEmpty()
    val bannerOffsetY = profile?.bannerOffsetY ?: 0.0
    val bannerZoom = profile?.bannerZoom ?: 1.0

    val canonicalUser = ConnectQrHelper.canonicalizeUsername(username)
    val userError = ConnectQrHelper.validateUsernameError(username, allowEmpty = false)
    val userTaken = usernameAvailability is UsernameAvailability.Taken &&
        usernameAvailability.username == canonicalUser
    val userValid = userError == null && !userTaken && canonicalUser.isNotEmpty()

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { encoded -> customPhotoUrl = encoded }
                    .onFailure {
                        Toast.makeText(context, it.localizedMessage ?: "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .imePadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f))
                    .testTag("edit_profile_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "إلغاء",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "تعديل الملف الشخصي",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.size(100.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.dp, primary, CircleShape)
                                .clickable {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (customPhotoUrl.isNotBlank()) {
                                val bmp = remember(customPhotoUrl) {
                                    if (customPhotoUrl.startsWith("data:image/")) {
                                        ConnectMediaHelper.decodeDataUriBitmap(customPhotoUrl)
                                    } else null
                                }
                                AsyncImage(
                                    model = bmp ?: customPhotoUrl,
                                    contentDescription = "الصورة الشخصية",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Default.Person, contentDescription = null, tint = primary, modifier = Modifier.size(44.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(primary)
                                .border(2.dp, bgColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "اختر صورة جديدة",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = "اضغط على الصورة لتغييرها",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                AdiGlassCard(contentPadding = 16.dp) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(60) },
                        label = { Text("الاسم المعروض") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { raw ->
                                val sanitized = ConnectQrHelper.sanitizeUsernameInput(raw)
                                username = sanitized
                                onCheckUsername(sanitized)
                            },
                            label = { Text("Username (required)") },
                            placeholder = { Text("ali_adi") },
                            prefix = { Text("@") },
                            trailingIcon = if (username.isNotEmpty()) {
                                {
                                    IconButton(onClick = {
                                        username = ""
                                        onCheckUsername("")
                                    }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "مسح اسم المستخدم",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            isError = !userValid,
                            supportingText = {
                                val (hint, color) = when {
                                    userError != null -> userError to MaterialTheme.colorScheme.error
                                    usernameAvailability is UsernameAvailability.Checking ->
                                        "جاري التحقق من التوفر..." to MaterialTheme.colorScheme.onSurfaceVariant
                                    usernameAvailability is UsernameAvailability.Available &&
                                        usernameAvailability.username == canonicalUser ->
                                        "@$canonicalUser متاح للحجز ✓" to primary
                                    usernameAvailability is UsernameAvailability.Current &&
                                        usernameAvailability.username == canonicalUser ->
                                        "هذا هو اسم المستخدم الحالي لحسابك." to primary
                                    usernameAvailability is UsernameAvailability.Taken &&
                                        usernameAvailability.username == canonicalUser ->
                                        "@$canonicalUser مستخدم بالفعل — اختر اسماً آخر." to MaterialTheme.colorScheme.error
                                    usernameAvailability is UsernameAvailability.Error ->
                                        usernameAvailability.message to MaterialTheme.colorScheme.error
                                    else -> "حروف إنجليزية صغيرة (a-z)، أرقام، و(_) من 3 إلى 20 حرفاً." to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(hint, color = color)
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next,
                                autoCorrectEnabled = false
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_username_input")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = codename,
                        onValueChange = { codename = it.take(30) },
                        label = { Text("الاسم الرمزي (Codename)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(240) },
                        label = { Text("النبذة التعريفية (Bio)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    AdiGlowButton(
                        text = "حفظ التغييرات",
                        icon = Icons.Default.Save,
                        enabled = userValid && usernameAvailability !is UsernameAvailability.Checking,
                        onClick = {
                            onSaveProfile(
                                displayName.trim().ifBlank { "مستكشف ADI" },
                                codename.trim().ifBlank { "ADI-USER" },
                                bio.trim(),
                                customPhotoUrl,
                                bannerUrl,
                                bannerOffsetY,
                                bannerZoom,
                                canonicalUser
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_save_button")
                    )
                }
            }
        }
    }
}
