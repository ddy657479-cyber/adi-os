package com.example.ui.screens

import android.net.Uri
import com.example.ui.components.AdiTopBanner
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.BadgeBorderColor
import com.example.data.ConnectFriend
import com.example.data.ConnectProfile
import com.example.data.ProfileBadgeConfig
import com.example.data.ProfileBadgesConfig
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
    isVerifiedOverride: Boolean = false,
    verifiedPeerUids: Set<String> = emptySet(),
    photoUrl: String?,
    bannerUrlOverride: String? = null,
    friends: List<ConnectFriend> = emptyList(),
    messagesCount: Int = 0,
    groupsCount: Int = 0,
    hideFriends: Boolean = false,
    showOnlineStatus: Boolean = true,
    onlinePeerUids: Set<String> = emptySet(),
    searchResult: ConnectProfile? = null,
    searching: Boolean = false,
    searchError: String? = null,
    usernameAvailability: UsernameAvailability = UsernameAvailability.Idle,
    startInEditMode: Boolean = false,
    onConsumeStartInEditMode: () -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    onCheckUsername: (String) -> Unit = {},
    onSaveUsername: (String) -> Unit = {},
    onToggleHideFriends: (Boolean) -> Unit = {},
    onUploadBanner: (Uri) -> Unit = {},
    onSearchUsername: (String) -> Unit = {},
    onClearUsernameSearch: () -> Unit = {},
    onSendFriendRequest: (ConnectProfile) -> Unit = {},
    onOpenFriendProfile: (String) -> Unit = {},
    onOpenChatWithFriend: (ConnectFriend) -> Unit = {},
    onOpenMessages: () -> Unit = {},
    onRemoveFriend: (String) -> Unit = {},
    onSaveProfile: (
        displayName: String,
        codename: String,
        bio: String,
        photoUrl: String?,
        bannerUrl: String?,
        bannerOffsetY: Double?,
        bannerZoom: Double?,
        badges: ProfileBadgesConfig
    ) -> Unit,
    onSwitchAccount: () -> Unit = {},
    onBack: () -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var showFriendsSheet by remember { mutableStateOf(false) }
    var showAddFriendSheet by remember { mutableStateOf(false) }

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
            onSaveProfile = { name, codename, bio, photo, banner, offsetY, zoom, newUsername, newBadges ->
                onSaveProfile(name, codename, bio, photo, banner, offsetY, zoom, newBadges)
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

    val effectiveBadges = profile?.badges ?: ProfileBadgesConfig()

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { encoded ->
                        onSaveProfile(
                            displayName,
                            codename,
                            bio,
                            encoded,
                            effectiveBanner,
                            bannerOffsetY,
                            bannerZoom,
                            effectiveBadges
                        )
                    }
                    .onFailure {
                        AdiTopBanner.show(it.localizedMessage ?: "تعذر قراءة الصورة", isError = true)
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(top = 0.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Edge-to-edge 180dp Banner + Overlays + Overlapping Avatar (28dp) & Aligned Identity Row
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                // 1) Full-bleed Banner (180dp) with smooth bottom fade
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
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
                                            primary.copy(alpha = 0.38f),
                                            secondary.copy(alpha = 0.24f),
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                    )
                                )
                        )
                    }

                    // Transparent vertical gradient fading cleanly into screen background
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.38f),
                                        Color.Transparent,
                                        bgColor.copy(alpha = 0.55f),
                                        bgColor
                                    )
                                )
                            )
                    )

                    // Banner Overlays (explicit LTR coordinates: Menu+Switch left, Camera right)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Top-left: Menu (☰) + Account Switch
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .statusBarsPadding()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onOpenDrawer,
                                    modifier = Modifier.testTag("profile_menu_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(bgColor.copy(alpha = 0.68f))
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "القائمة الجانبية",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onSwitchAccount,
                                    modifier = Modifier.testTag("profile_switch_account_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(bgColor.copy(alpha = 0.68f))
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwitchAccount,
                                            contentDescription = "تبديل الحساب",
                                            tint = primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Bottom-right (يمين البانر): Camera edit banner button
                            IconButton(
                                onClick = {
                                    bannerPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("profile_edit_banner_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(bgColor.copy(alpha = 0.78f))
                                        .border(1.dp, primary.copy(alpha = 0.65f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = "تغيير صورة البانر",
                                        tint = primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2) Overlapping Avatar (fixed 88dp, LEFT, overlaps banner by 28dp) + Aligned Identity Column (RIGHT)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 152.dp, start = 14.dp, end = 14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Fixed-size Avatar overlapping bottom of banner by 28dp
                        Box(modifier = Modifier.size(88.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(bgColor)
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(2.dp, primary, CircleShape)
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
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                            if (showOnlineStatus) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22C55E))
                                        .border(3.dp, bgColor, CircleShape)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(primary)
                                    .border(2.dp, bgColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "تغيير الصورة الشخصية",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        // Single-aligned RTL column to the RIGHT of the avatar, starting just below banner edge
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 30.dp),
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Name + verified badge
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    com.example.ui.components.VerifiedBadge(
                                        isVerified = profile?.isVerified == true || isVerifiedOverride,
                                        size = 18.dp
                                    )
                                }

                                // Up to 3 editable custom badges directly under the name
                                ProfileBadgesRow(badges = effectiveBadges)

                                // @username · Codename aligned directly below badges
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    val cleanUser = ConnectQrHelper.formatUsername(publicUsername)
                                    Text(
                                        text = buildString {
                                            if (cleanUser.isNotBlank()) {
                                                append(cleanUser)
                                                append(" · ")
                                            }
                                            append(codename)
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

                                // Bio aligned on the same edge
                                if (bio.isNotBlank()) {
                                    Text(
                                        text = bio,
                                        style = MaterialTheme.typography.bodySmall,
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
            }
        }

        // Theme-matched Action Row: Add Friend + Message + Clickable Friends (count) + Edit Button
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            onClearUsernameSearch()
                            showAddFriendSheet = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_add_friend_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إضافة صديق",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenMessages,
                        shape = RoundedCornerShape(14.dp),
                        color = primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_message_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "مراسلة",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Clickable Friends count pill directly below the action buttons
                Surface(
                    onClick = { showFriendsSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .testTag("profile_friends_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Icon(
                            imageVector = if (hideFriends) Icons.Default.VisibilityOff else Icons.Default.People,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "الأصدقاء (${friends.size})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (hideFriends) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "· خاص",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Primary "تعديل الملف" Button
                Surface(
                    onClick = { isEditing = true },
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(50.dp))
                        .testTag("profile_edit_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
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
            verifiedPeerUids = verifiedPeerUids,
            onlinePeerUids = onlinePeerUids,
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

    if (showAddFriendSheet) {
        ProfileAddFriendSheet(
            searchResult = searchResult,
            verifiedPeerUids = verifiedPeerUids,
            searching = searching,
            searchError = searchError,
            onSearch = onSearchUsername,
            onOpenProfile = { uid ->
                showAddFriendSheet = false
                onOpenFriendProfile(uid)
            },
            onSendRequest = { target ->
                onSendFriendRequest(target)
                showAddFriendSheet = false
            },
            onDismiss = {
                onClearUsernameSearch()
                showAddFriendSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileAddFriendSheet(
    searchResult: ConnectProfile?,
    verifiedPeerUids: Set<String> = emptySet(),
    searching: Boolean,
    searchError: String?,
    onSearch: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onSendRequest: (ConnectProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PersonAdd, null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "إضافة صديق عبر \u2066@username\u2069",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = com.example.core.ConnectQrHelper.sanitizeUsernameInput(it) },
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_add_friend_input")
                    )
                }
                Button(
                    onClick = { onSearch(query) },
                    enabled = query.length >= 3 && !searching,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    if (searching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Search, contentDescription = "بحث")
                    }
                }
            }
            if (!searchError.isNullOrBlank()) {
                Text(
                    text = searchError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (searchResult != null) {
                AdiGlassCard(
                    contentPadding = 12.dp,
                    onClick = { onOpenProfile(searchResult.userId) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ConnectAvatar(searchResult.displayName, searchResult.photoUrl, size = 44.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = searchResult.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                com.example.ui.components.VerifiedBadge(
                                    isVerified = searchResult.isVerified || searchResult.userId in verifiedPeerUids,
                                    size = 14.dp
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = searchResult.handleDisplay,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Button(
                            onClick = { onSendRequest(searchResult) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("إرسال طلب")
                        }
                    }
                }
            }
        }
    }
}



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
    verifiedPeerUids: Set<String> = emptySet(),
    onlinePeerUids: Set<String> = emptySet(),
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

            // Friends List Privacy Toggle (users/{uid}.privacy.hideFriends & connect_profiles/{uid}.hideFriends)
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
                    Text(
                        text = "خصوصية قائمة الأصدقاء: ${if (hideFriends) "خاص" else "عام"}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (hideFriends) "هذه القائمة خاصة — لا أحد يستطيع رؤيتها" else "يمكن للجميع رؤية قائمة أصدقائك",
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
                    subtitle = "أضف أصدقاء عبر البحث بـ \u2066@username\u2069 من شاشة الرسائل."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(friends, key = { it.friendUid }) { friend ->
                        val isOnline = friend.friendUid in onlinePeerUids
                        AdiGlassCard(
                            contentPadding = 10.dp,
                            onClick = { onOpenFriendProfile(friend.friendUid) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(modifier = Modifier.size(42.dp)) {
                                    ConnectAvatar(friend.displayName, friend.photoUrl, size = 42.dp)
                                    if (isOnline) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E))
                                                .border(2.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = friend.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        com.example.ui.components.VerifiedBadge(
                                            isVerified = friend.friendUid in verifiedPeerUids,
                                            size = 14.dp
                                        )
                                    }
                                    val formattedFriendUser = ConnectQrHelper.formatUsername(friend.username)
                                    if (formattedFriendUser.isNotBlank()) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = formattedFriendUser,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
        canonicalUsername: String,
        badges: ProfileBadgesConfig
    ) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bgColor = MaterialTheme.colorScheme.background

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var username by remember(publicUsername) { mutableStateOf(publicUsername) }
    var codename by remember(profile?.codename) { mutableStateOf(profile?.codename ?: "ADI-USER") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var customPhotoUrl by remember(profile?.photoUrl, photoUrl) {
        mutableStateOf(profile?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl.orEmpty())
    }
    var leaderBadge by remember(profile?.badges?.leader) {
        mutableStateOf(profile?.badges?.leader ?: ProfileBadgeConfig("قائد", BadgeBorderColor.NONE.name))
    }
    var socialBadge by remember(profile?.badges?.social) {
        mutableStateOf(profile?.badges?.social ?: ProfileBadgeConfig("اجتماعي", BadgeBorderColor.NONE.name))
    }
    var explorerBadge by remember(profile?.badges?.explorer) {
        mutableStateOf(profile?.badges?.explorer ?: ProfileBadgeConfig("مستكشف", BadgeBorderColor.NONE.name))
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
                        AdiTopBanner.show(it.localizedMessage ?: "تعذر قراءة الصورة", isError = true)
                    }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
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
                                        "${ConnectQrHelper.formatUsernameLtrInRtl(canonicalUser)} متاح للحجز ✓" to primary
                                    usernameAvailability is UsernameAvailability.Current &&
                                        usernameAvailability.username == canonicalUser ->
                                        "هذا هو اسم المستخدم الحالي لحسابك." to primary
                                    usernameAvailability is UsernameAvailability.Taken &&
                                        usernameAvailability.username == canonicalUser ->
                                        "${ConnectQrHelper.formatUsernameLtrInRtl(canonicalUser)} مستخدم بالفعل — اختر اسماً آخر." to MaterialTheme.colorScheme.error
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
                }
            }

            // Custom 3 Badges Editor Card (leader / social / explorer)
            item {
                AdiGlassCard(contentPadding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "الشارات (3 شارات مخصصة)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "عدّل النص (حد أقصى 11 حرفاً) واختر لون الإطار. اترك الحقل فارغاً لإخفاء الشارة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        BadgeSlotEditor(
                            title = "شارة القائد (Leader)",
                            config = leaderBadge,
                            icon = Icons.Default.Groups,
                            defaultAccent = secondary,
                            testTagPrefix = "badge_leader",
                            onChange = { leaderBadge = it }
                        )
                        BadgeSlotEditor(
                            title = "شارة الاجتماعي (Social)",
                            config = socialBadge,
                            icon = Icons.Default.People,
                            defaultAccent = primary,
                            testTagPrefix = "badge_social",
                            onChange = { socialBadge = it }
                        )
                        BadgeSlotEditor(
                            title = "شارة المستكشف (Explorer)",
                            config = explorerBadge,
                            icon = Icons.Default.Star,
                            defaultAccent = primary,
                            testTagPrefix = "badge_explorer",
                            onChange = { explorerBadge = it }
                        )
                    }
                }
            }

            item {
                AdiGlowButton(
                    text = "حفظ التغييرات",
                    icon = Icons.Default.Save,
                    enabled = userValid && usernameAvailability !is UsernameAvailability.Checking,
                    onClick = {
                        val updatedBadges = ProfileBadgesConfig(
                            leader = leaderBadge.normalized(),
                            social = socialBadge.normalized(),
                            explorer = explorerBadge.normalized()
                        )
                        onSaveProfile(
                            displayName.trim().ifBlank { "مستكشف ADI" },
                            codename.trim().ifBlank { "ADI-USER" },
                            bio.trim(),
                            customPhotoUrl,
                            bannerUrl,
                            bannerOffsetY,
                            bannerZoom,
                            canonicalUser,
                            updatedBadges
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

@Composable
private fun BadgeSlotEditor(
    title: String,
    config: ProfileBadgeConfig,
    icon: ImageVector,
    defaultAccent: Color,
    testTagPrefix: String,
    onChange: (ProfileBadgeConfig) -> Unit
) {
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val selectedBorder = BadgeBorderColor.fromRaw(config.color)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (config.text.isNotBlank()) {
                ProfileBadgeChip(
                    config = config,
                    icon = icon,
                    defaultAccent = defaultAccent,
                    neutralBg = surfaceHigh
                )
            } else {
                Text(
                    text = "مخفية",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedTextField(
            value = config.text,
            onValueChange = { onChange(config.copy(text = it.take(11))) },
            placeholder = { Text("اتركها فارغة لإخفاء الشارة") },
            singleLine = true,
            supportingText = {
                Text("${config.text.length}/11")
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BadgeBorderColor.entries.forEach { option ->
                val isSelected = selectedBorder == option
                val swatchColor = option.hex?.let { Color(it) } ?: MaterialTheme.colorScheme.outline
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50.dp))
                        .background(
                            if (isSelected) swatchColor.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) swatchColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(50.dp)
                        )
                        .clickable { onChange(config.copy(color = option.name)) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("${testTagPrefix}_color_${option.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (option.hex != null) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(option.hex))
                            )
                        }
                        Text(
                            text = option.labelAr,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (isSelected && option.hex != null) Color(option.hex)
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
