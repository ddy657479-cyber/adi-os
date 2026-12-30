package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import com.example.ui.components.AdiTopBanner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectQrHelper
import com.example.core.RoomThemeConfig
import com.example.data.ConnectFriend
import com.example.data.ConnectFriendRequest
import com.example.data.ConnectProfile
import com.example.data.FriendRequestStatus
import com.example.data.PrivacyLevel
import com.example.data.UsernameAvailability
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectProfileSheet(
    profile: ConnectProfile,
    busy: Boolean,
    usernameAvailability: UsernameAvailability = UsernameAvailability.Idle,
    onCheckUsername: (String) -> Unit = {},
    onSave: (
        displayName: String,
        rawUsername: String,
        bio: String,
        statusText: String,
        photoUrl: String,
        bannerUrl: String,
        bannerOffsetY: Double,
        bannerZoom: Double
    ) -> Unit,
    onOpenQr: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var username by remember(profile.username) { mutableStateOf(profile.username) }
    var bio by remember(profile.bio) { mutableStateOf(profile.bio) }
    var statusText by remember(profile.statusText) { mutableStateOf(profile.statusText) }
    var photoUrl by remember(profile.photoUrl) { mutableStateOf(profile.photoUrl) }
    var bannerUrl by remember(profile.bannerUrl) { mutableStateOf(profile.bannerUrl) }
    var bannerOffsetY by remember(profile.bannerOffsetY) { mutableDoubleStateOf(profile.bannerOffsetY) }
    var bannerZoom by remember(profile.bannerZoom) { mutableDoubleStateOf(profile.bannerZoom) }
    var pendingBannerUri by remember { mutableStateOf<Uri?>(null) }
    var encodingPhoto by remember { mutableStateOf(false) }

    val canonicalUser = ConnectQrHelper.canonicalizeUsername(username)
    val userError = ConnectQrHelper.validateUsernameError(username, allowEmpty = true)
    val userTaken = usernameAvailability is UsernameAvailability.Taken &&
        usernameAvailability.username == canonicalUser
    val userValid = userError == null && !userTaken

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pendingBannerUri = uri }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodingPhoto = true
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { photoUrl = it }
                    .onFailure {
                        AdiTopBanner.show(it.localizedMessage ?: "تعذر قراءة الصورة", isError = true)
                    }
                encodingPhoto = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("الملف الشخصي في ADI CONNECT", style = MaterialTheme.typography.titleLarge)

            // Banner Preview & Controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(8f / 3f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    )
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable {
                        bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
            ) {
                if (bannerUrl.isNotBlank()) {
                    ProfileBannerImage(bannerUrl = bannerUrl, modifier = Modifier.fillMaxSize())
                } else {
                    Text(
                        text = "اضغط لإضافة بانر الغلاف",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "اختيار بانر الغلاف", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    if (bannerUrl.isNotBlank()) {
                        IconButton(
                            onClick = {
                                bannerUrl = ""
                                bannerOffsetY = 0.0
                                bannerZoom = 1.0
                            },
                            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "إزالة بانر الغلاف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Box(
                modifier = Modifier.clickable {
                    avatarPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                contentAlignment = Alignment.BottomEnd
            ) {
                GlowingConnectAvatar(
                    displayName = displayName.ifBlank { "ADI" },
                    photoUrl = photoUrl,
                    size = 86.dp,
                    ringColor = MaterialTheme.colorScheme.primary
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "تغيير الصورة الشخصية",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (encodingPhoto) {
                Text("جاري ضغط الصورة...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            if (profile.username.isNotBlank()) {
                val cleanHandle = ConnectQrHelper.formatUsername(profile.username)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        AdiBadgePill(cleanHandle, MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(cleanHandle))
                        AdiTopBanner.show("تم نسخ اسم المستخدم")
                    }) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("نسخ")
                    }
                    TextButton(onClick = onOpenQr) {
                        Icon(Icons.Default.QrCode2, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("QR")
                    }
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(60) },
                label = { Text("اسم العرض") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connect_profile_name_input")
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { raw ->
                        val sanitized = ConnectQrHelper.sanitizeUsernameInput(raw)
                        username = sanitized
                        onCheckUsername(sanitized)
                    },
                    label = { Text("اسم المستخدم الفريد (\u2066@username\u2069)") },
                    placeholder = { Text("ali_adi") },
                    prefix = { Text("@") },
                    trailingIcon = if (username.isNotEmpty()) {
                        {
                            IconButton(onClick = {
                                username = ""
                                onCheckUsername("")
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "مسح اسم المستخدم", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    isError = !userValid,
                    supportingText = {
                        val (hint, color) = when {
                            userError != null -> userError to MaterialTheme.colorScheme.error
                            canonicalUser.isEmpty() ->
                                "اختياري: حروف إنجليزية (a-z) وأرقام (0-9) و(_) من 3 إلى 24 حرفاً." to MaterialTheme.colorScheme.onSurfaceVariant
                            usernameAvailability is UsernameAvailability.Checking ->
                                "جاري التحقق من التوفر..." to MaterialTheme.colorScheme.onSurfaceVariant
                            usernameAvailability is UsernameAvailability.Available &&
                                usernameAvailability.username == canonicalUser ->
                                "${ConnectQrHelper.formatUsernameLtrInRtl(canonicalUser)} متاح للحجز ✓" to MaterialTheme.colorScheme.primary
                            usernameAvailability is UsernameAvailability.Current &&
                                usernameAvailability.username == canonicalUser ->
                                "هذا هو اسم المستخدم الحالي لحسابك." to MaterialTheme.colorScheme.primary
                            usernameAvailability is UsernameAvailability.Taken &&
                                usernameAvailability.username == canonicalUser ->
                                "${ConnectQrHelper.formatUsernameLtrInRtl(canonicalUser)} مستخدم بالفعل — اختر اسماً آخر." to MaterialTheme.colorScheme.error
                            usernameAvailability is UsernameAvailability.Error ->
                                usernameAvailability.message to MaterialTheme.colorScheme.error
                            else -> "حروف إنجليزية صغيرة وأرقام و(_) فقط (3–24)." to MaterialTheme.colorScheme.onSurfaceVariant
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
                        .testTag("connect_profile_username_input")
                )
            }
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(200) },
                label = { Text("نبذة تعريفية قصيرة") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = statusText,
                onValueChange = { statusText = it.take(60) },
                label = { Text("حالة شخصية اختيارية") },
                placeholder = { Text("مثال: متاح للعمل / مشغول حالياً") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val validUser = ConnectQrHelper.normalizeUsername(canonicalUser)
                        val shareText = if (validUser.length >= 3) {
                            "أضفني على ADI CONNECT عبر اسم المستخدم:\n@$validUser\n${ConnectQrHelper.buildUserQrPayload(validUser, profile.inviteCode)}"
                        } else {
                            "أضفني على ADI CONNECT عبر رمز الدعوة:\n${profile.inviteCode}"
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "مشاركة حساب ADI CONNECT"))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("مشاركة الحساب")
                }
                Button(
                    onClick = {
                        onSave(displayName, canonicalUser, bio, statusText, photoUrl, bannerUrl, bannerOffsetY, bannerZoom)
                    },
                    enabled = !busy && !encodingPhoto && userValid && displayName.isNotBlank() &&
                        usernameAvailability !is UsernameAvailability.Checking,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("connect_profile_save_button")
                ) {
                    Text(if (busy) "جاري الحفظ..." else "حفظ التعديلات")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    pendingBannerUri?.let { uri ->
        BannerCropDialog(
            sourceUri = uri,
            initialOffsetY = bannerOffsetY.toFloat(),
            initialZoom = bannerZoom.toFloat(),
            onApply = { encoded, offY, zm ->
                bannerUrl = encoded
                bannerOffsetY = offY.toDouble()
                bannerZoom = zm.toDouble()
                pendingBannerUri = null
            },
            onDismiss = { pendingBannerUri = null }
        )
    }
}

@Composable
fun ConnectQrDialog(
    profile: ConnectProfile,
    onDecodedQr: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val payload = remember(profile.username, profile.inviteCode) {
        ConnectQrHelper.buildUserQrPayload(profile.username, profile.inviteCode)
    }
    val qrBitmap = remember(payload) {
        ConnectQrHelper.generateQrBitmap(payload, sizePx = 560)?.asImageBitmap()
    }
    var scanning by remember { mutableStateOf(false) }

    val scanPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scanning = true
            scope.launch {
                ConnectQrHelper.decodeQrFromImage(context, uri)
                    .onSuccess { text ->
                        onDecodedQr(text)
                        onDismiss()
                    }
                    .onFailure {
                        AdiTopBanner.show(
                            it.localizedMessage ?: "لم يُعثر على رمز QR واضح في الصورة",
                            isError = true
                        )
                    }
                scanning = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = { Icon(Icons.Default.QrCode2, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("بطاقة QR الخاصة بك") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                1.5.dp,
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                ),
                                RoundedCornerShape(20.dp)
                            )
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "رمز QR للحساب",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = profile.handleDisplay,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "شارك الرمز ليضيفك أصدقاؤك فوراً، أو اختر صورة QR من المعرض لإضافة صديق.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(payload))
                            AdiTopBanner.show("تم نسخ رابط الحساب")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("نسخ")
                    }
                    OutlinedButton(
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "أضفني على ADI CONNECT:\n$payload")
                            }
                            context.startActivity(Intent.createChooser(share, "مشاركة رابط QR"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة")
                    }
                }
                Button(
                    onClick = {
                        scanPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !scanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_scan_qr_button")
                ) {
                    Icon(Icons.Default.QrCodeScanner, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (scanning) "جاري القراءة..." else "مسح QR من المعرض")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectFriendsSheet(
    currentUserId: String,
    friends: List<ConnectFriend>,
    requests: List<ConnectFriendRequest>,
    searchResult: ConnectProfile?,
    searching: Boolean,
    searchError: String?,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit = {},
    onSendRequest: (ConnectProfile) -> Unit,
    onAcceptRequest: (ConnectFriendRequest) -> Unit,
    onDeclineOrCancel: (ConnectFriendRequest) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onOpenChat: (ConnectFriend) -> Unit,
    onOpenQr: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    verifiedPeerUids: Set<String> = emptySet(),
    onlinePeerUids: Set<String> = emptySet(),
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = friends, 1 = requests, 2 = search
    var query by remember { mutableStateOf("") }
    val incomingPending = requests.filter {
        it.toUid == currentUserId && FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
    }
    val outgoingPending = requests.filter {
        it.fromUid == currentUserId && FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING
    }
    val friendUids = remember(friends) { friends.map { it.friendUid }.toSet() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الأصدقاء وطلبات الصداقة", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onOpenQr) {
                    Icon(Icons.Default.QrCode2, contentDescription = "رمز QR", tint = MaterialTheme.colorScheme.primary)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    label = { Text("الأصدقاء (${friends.size})") }
                )
                FilterChip(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    label = {
                        Text(
                            if (incomingPending.isNotEmpty()) "الطلبات (${incomingPending.size})"
                            else "الطلبات"
                        )
                    }
                )
                FilterChip(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    label = { Text("بحث بـ \u2066@username\u2069") }
                )
            }

            when (tab) {
                0 -> {
                    if (friends.isEmpty()) {
                        AdiEmptyState(
                            icon = Icons.Default.Person,
                            title = "لا يوجد أصدقاء بعد",
                            subtitle = "ابحث عن أصدقائك عبر اسم المستخدم \u2066@username\u2069 أو شارك بطاقة QR."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(friends, key = { it.friendUid }) { friend ->
                                val isOnline = friend.friendUid in onlinePeerUids
                                AdiGlassCard(
                                    contentPadding = 10.dp,
                                    onClick = { onOpenUserProfile(friend.friendUid) }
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
                                                    friend.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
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
                                                        formattedFriendUser,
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
                                        IconButton(onClick = {
                                            onOpenChat(friend)
                                            onDismiss()
                                        }) {
                                            Icon(Icons.Default.Forum, contentDescription = "بدء محادثة", tint = MaterialTheme.colorScheme.primary)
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
                1 -> {
                    if (incomingPending.isEmpty() && outgoingPending.isEmpty()) {
                        AdiEmptyState(
                            icon = Icons.Default.PersonAdd,
                            title = "لا توجد طلبات صداقة حالياً",
                            subtitle = "ستظهر هنا الطلبات الواردة والصادرة فور وصولها."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            if (incomingPending.isNotEmpty()) {
                                item {
                                    Text("طلبات واردة", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                items(incomingPending, key = { it.id }) { req ->
                                    AdiGlassCard(
                                        contentPadding = 10.dp,
                                        onClick = { onOpenUserProfile(req.fromUid) }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ConnectAvatar(req.fromName, req.fromPhotoUrl, size = 40.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        req.fromName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    com.example.ui.components.VerifiedBadge(
                                                        isVerified = req.fromUid in verifiedPeerUids,
                                                        size = 14.dp
                                                    )
                                                }
                                                val formattedReqUser = ConnectQrHelper.formatUsername(req.fromUsername)
                                                if (formattedReqUser.isNotBlank()) {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            formattedReqUser,
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                            IconButton(onClick = { onAcceptRequest(req) }) {
                                                Icon(Icons.Default.Check, contentDescription = "قبول", tint = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { onDeclineOrCancel(req) }) {
                                                Icon(Icons.Default.Close, contentDescription = "رفض", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                            if (outgoingPending.isNotEmpty()) {
                                item {
                                    Text("طلبات أرسلتها", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                items(outgoingPending, key = { it.id }) { req ->
                                    AdiGlassCard(
                                        contentPadding = 10.dp,
                                        onClick = { onOpenUserProfile(req.toUid) }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ConnectAvatar(req.toName, req.toPhotoUrl, size = 40.dp, accent = MaterialTheme.colorScheme.secondary)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        req.toName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    com.example.ui.components.VerifiedBadge(
                                                        isVerified = req.toUid in verifiedPeerUids,
                                                        size = 14.dp
                                                    )
                                                }
                                                Text("بانتظار الموافقة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            TextButton(onClick = { onDeclineOrCancel(req) }) {
                                                Text("إلغاء", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(bottom = 24.dp)
                    ) {
                        val queryError = if (query.isNotEmpty()) {
                            ConnectQrHelper.validateUsernameError(query, allowEmpty = true)
                        } else null
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { raw ->
                                        query = ConnectQrHelper.sanitizeUsernameInput(raw)
                                        onClearSearch()
                                    },
                                    label = { Text("اسم المستخدم الدقيق") },
                                    placeholder = { Text("ali_adi") },
                                    prefix = { Text("@") },
                                    trailingIcon = if (query.isNotEmpty()) {
                                        {
                                            IconButton(onClick = {
                                                query = ""
                                                onClearSearch()
                                            }) {
                                                Icon(Icons.Default.Close, contentDescription = "مسح البحث", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    } else null,
                                    isError = queryError != null,
                                    supportingText = {
                                        Text(
                                            queryError ?: "أدخل اسم المستخدم بدون مسافات (3–24 حرفاً).",
                                            color = if (queryError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Ascii,
                                        imeAction = ImeAction.Search,
                                        autoCorrectEnabled = false
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (!searching && query.isNotBlank() && queryError == null) {
                                                onSearch(query)
                                            }
                                        }
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("connect_username_search_input")
                                )
                            }
                            Button(
                                onClick = { onSearch(query) },
                                enabled = !searching && query.isNotBlank() && queryError == null,
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .height(52.dp)
                                    .testTag("connect_username_search_button")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "بحث", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (searching) {
                            Text(
                                "جاري البحث...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!searchError.isNullOrBlank()) {
                            Text(searchError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (searchResult != null) {
                            val isSelf = searchResult.userId == currentUserId
                            val alreadyFriend = searchResult.userId in friendUids
                            val outgoingReq = outgoingPending.firstOrNull { it.toUid == searchResult.userId }
                            val incomingReq = incomingPending.firstOrNull { it.fromUid == searchResult.userId }
                            AdiGlassCard(
                                accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                contentPadding = 12.dp,
                                onClick = { onOpenUserProfile(searchResult.userId) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ConnectAvatar(searchResult.displayName, searchResult.photoUrl, size = 46.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                searchResult.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            com.example.ui.components.VerifiedBadge(
                                                isVerified = searchResult.isVerified || searchResult.userId in verifiedPeerUids,
                                                size = 15.dp
                                            )
                                        }
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                searchResult.handleDisplay,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (searchResult.bio.isNotBlank()) {
                                            Text(searchResult.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                        }
                                    }
                                    when {
                                        isSelf -> AdiBadgePill("أنت", MaterialTheme.colorScheme.secondary)
                                        alreadyFriend -> AdiBadgePill("صديق", MaterialTheme.colorScheme.primary)
                                        incomingReq != null -> Button(
                                            onClick = { onAcceptRequest(incomingReq) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("قبول")
                                        }
                                        outgoingReq != null -> AdiBadgePill("طلب مرسل", MaterialTheme.colorScheme.secondary)
                                        else -> Button(
                                            onClick = { onSendRequest(searchResult) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("إضافة")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectSettingsSheet(
    profile: ConnectProfile,
    blockedCount: Int,
    onSave: (
        showOnline: Boolean,
        showLastSeen: Boolean,
        messagePrivacy: PrivacyLevel,
        photoPrivacy: PrivacyLevel,
        bioPrivacy: PrivacyLevel,
        notifyMessages: Boolean,
        notifyFriendRequests: Boolean,
        notifyGroups: Boolean
    ) -> Unit,
    onOpenBlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    var showOnline by remember(profile.showOnlineStatus) { mutableStateOf(profile.showOnlineStatus) }
    var showLastSeen by remember(profile.showLastSeen) { mutableStateOf(profile.showLastSeen) }
    var msgPrivacy by remember(profile.messagePrivacy) { mutableStateOf(PrivacyLevel.fromRaw(profile.messagePrivacy)) }
    var photoPrivacy by remember(profile.photoPrivacy) { mutableStateOf(PrivacyLevel.fromRaw(profile.photoPrivacy)) }
    var bioPrivacy by remember(profile.bioPrivacy) { mutableStateOf(PrivacyLevel.fromRaw(profile.bioPrivacy)) }
    var notifyMessages by remember(profile.notifyMessages) { mutableStateOf(profile.notifyMessages) }
    var notifyFriends by remember(profile.notifyFriendRequests) { mutableStateOf(profile.notifyFriendRequests) }
    var notifyGroups by remember(profile.notifyGroups) { mutableStateOf(profile.notifyGroups) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary)
                Text("الخصوصية والإشعارات", style = MaterialTheme.typography.titleLarge)
            }

            AdiGlassCard(contentPadding = 12.dp) {
                Text("حالة الاتصال", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                SettingToggleRow("إظهار حالة الاتصال", showOnline) { showOnline = it }
                SettingToggleRow("إظهار آخر ظهور", showLastSeen) { showLastSeen = it }
            }

            AdiGlassCard(contentPadding = 12.dp) {
                Text("صلاحيات الظهور والتواصل", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                PrivacySelectorRow("من يستطيع مراسلتي؟", msgPrivacy) { msgPrivacy = it }
                PrivacySelectorRow("من يستطيع رؤية صورتي الشخصية؟", photoPrivacy) { photoPrivacy = it }
                PrivacySelectorRow("من يستطيع رؤية نبذتي؟", bioPrivacy) { bioPrivacy = it }
            }

            AdiGlassCard(contentPadding = 12.dp) {
                Text("الإشعارات", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                SettingToggleRow("إشعارات الرسائل الجديدة", notifyMessages) { notifyMessages = it }
                SettingToggleRow("إشعارات طلبات الصداقة", notifyFriends) { notifyFriends = it }
                SettingToggleRow("إشعارات الإضافة للمجموعات", notifyGroups) { notifyGroups = it }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenBlocked()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Block, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("إدارة المحظورين ($blockedCount)", color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = {
                    onSave(
                        showOnline,
                        showLastSeen,
                        msgPrivacy,
                        photoPrivacy,
                        bioPrivacy,
                        notifyMessages,
                        notifyFriends,
                        notifyGroups
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connect_settings_save_button")
            ) {
                Text("حفظ إعدادات الخصوصية والإشعارات")
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PrivacySelectorRow(
    label: String,
    selected: PrivacyLevel,
    onSelect: (PrivacyLevel) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PrivacyLevel.entries.forEach { level ->
                FilterChip(
                    selected = selected == level,
                    onClick = { onSelect(level) },
                    label = { Text(level.labelAr, fontSize = 12.sp) }
                )
            }
        }
    }
}

@Composable
fun ChatThemeDialog(
    currentTheme: RoomThemeConfig,
    onApplyImage: (Uri, Float) -> Unit,
    onUpdateDimOnly: (Float) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var dimAlpha by remember(currentTheme.dimAlpha) { mutableFloatStateOf(currentTheme.dimAlpha) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pickedUri = uri
    }

    val previewModel: Any = pickedUri
        ?: currentTheme.wallpaperPath?.let { File(it) }
        ?: R.drawable.img_connect_wallpaper

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        icon = { Icon(Icons.Default.Wallpaper, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("تغيير السمة والخلفية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Live preview card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                ) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = "معاينة خلفية المحادثة",
                        placeholder = painterResource(R.drawable.img_connect_wallpaper),
                        error = painterResource(R.drawable.img_connect_wallpaper),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = dimAlpha))
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("أهلاً! كيف تبدو الخلفية؟", fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .align(Alignment.Start)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("رائعة وواضحة تماماً!", fontSize = 12.sp)
                        }
                    }
                }

                Column {
                    Text(
                        text = "درجة التعتيم لقراءة مريحة (${(dimAlpha * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = dimAlpha,
                        onValueChange = { dimAlpha = it },
                        valueRange = 0.15f..0.85f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connect_pick_wallpaper_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("من المعرض")
                    }
                    if (currentTheme.wallpaperPath != null || pickedUri != null) {
                        OutlinedButton(
                            onClick = {
                                pickedUri = null
                                onResetDefault()
                                onDismiss()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Delete, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إزالة")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val uri = pickedUri
                    if (uri != null) onApplyImage(uri, dimAlpha) else onUpdateDimOnly(dimAlpha)
                    onDismiss()
                },
                modifier = Modifier.testTag("connect_apply_wallpaper_button")
            ) {
                Text("تطبيق الخلفية")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
