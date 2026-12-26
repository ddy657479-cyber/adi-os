package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.ConnectMediaHelper
import com.example.core.ConnectQrHelper
import com.example.data.UserProfile
import com.example.data.UsernameAvailability
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun UserProfileScreen(
    profile: UserProfile?,
    publicUsername: String,
    photoUrl: String?,
    completedTasks: Int,
    vaultCount: Int,
    creativeCount: Int,
    mediaCount: Int,
    secretLogCount: Int,
    usernameAvailability: UsernameAvailability = UsernameAvailability.Idle,
    onCheckUsername: (String) -> Unit = {},
    onSaveUsername: (String) -> Unit = {},
    onSaveProfile: (
        displayName: String,
        codename: String,
        bio: String,
        photoUrl: String?,
        bannerUrl: String?,
        bannerOffsetY: Double?,
        bannerZoom: Double?
    ) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val bgColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var username by remember(publicUsername) { mutableStateOf(publicUsername) }
    var codename by remember(profile?.codename) { mutableStateOf(profile?.codename ?: "ADI-USER") }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var customPhotoUrl by remember(profile?.photoUrl, photoUrl) {
        mutableStateOf(profile?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl.orEmpty())
    }
    val canonicalUser = ConnectQrHelper.canonicalizeUsername(username)
    val userError = ConnectQrHelper.validateUsernameError(username, allowEmpty = true)
    val userTaken = usernameAvailability is UsernameAvailability.Taken &&
        usernameAvailability.username == canonicalUser
    val userValid = userError == null && !userTaken
    val bannerUrl = profile?.bannerUrl.orEmpty()
    val bannerOffsetY by remember(profile?.bannerOffsetY) { mutableDoubleStateOf(profile?.bannerOffsetY ?: 0.0) }
    val bannerZoom by remember(profile?.bannerZoom) { mutableDoubleStateOf(profile?.bannerZoom ?: 1.0) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ConnectMediaHelper.encodeAvatarToDataUri(context, uri)
                    .onSuccess { encoded ->
                        customPhotoUrl = encoded
                        onSaveProfile(displayName, codename, bio, encoded, bannerUrl, bannerOffsetY, bannerZoom)
                    }
                    .onFailure {
                        Toast.makeText(context, it.localizedMessage ?: "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val shareProfileCard: () -> Unit = {
        val text = buildString {
            appendLine("هوية ADI OS")
            appendLine("الاسم: ${profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI"}")
            if (publicUsername.isNotBlank()) appendLine("المعرّف: @$publicUsername")
            appendLine("الرمز: ${profile?.codename ?: "ADI-USER"}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة بطاقة الملف الشخصي"))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(top = 0.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Clean Profile Header & Identity Section
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                            .testTag("module_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = shareProfileCard,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                            .testTag("profile_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "مشاركة البطاقة",
                            tint = primary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.size(92.dp)) {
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

                    Text(
                        text = profile?.displayName?.ifBlank { "مستكشف ADI" } ?: "مستكشف ADI",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = buildString {
                                if (publicUsername.isNotBlank()) {
                                    append("@$publicUsername")
                                    if (!profile?.codename.isNullOrBlank()) append("  ·  ")
                                }
                                append(profile?.codename ?: "ADI-USER")
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!profile?.bio.isNullOrBlank()) {
                        Text(
                            text = profile?.bio.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = {
                                scope.launch { listState.animateScrollToItem(1) }
                            },
                            shape = RoundedCornerShape(50.dp),
                            color = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تعديل الملف", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Surface(
                            onClick = shareProfileCard,
                            shape = RoundedCornerShape(50.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(50.dp))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مشاركة الهوية", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }

        // Editable Profile Form
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AdiGlassCard(contentPadding = 16.dp) {
                    Text("تعديل بياناتك الشخصية", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(60) },
                        label = { Text("الاسم المعروض") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { raw ->
                                val sanitized = ConnectQrHelper.sanitizeUsernameInput(raw)
                                username = sanitized
                                onCheckUsername(sanitized)
                            },
                            label = { Text("اسم المستخدم الفريد (@username)") },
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
                                    canonicalUser.isEmpty() ->
                                        "اختياري: حروف إنجليزية (a-z) وأرقام (0-9) و(_) من 3 إلى 24 حرفاً." to MaterialTheme.colorScheme.onSurfaceVariant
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
                                    else -> "يُستخدم للبحث عنك وإضافتك عبر @username." to MaterialTheme.colorScheme.onSurfaceVariant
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
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = codename,
                        onValueChange = { codename = it.take(30) },
                        label = { Text("الاسم الرمزي (Codename)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(240) },
                        label = { Text("نبذة عنك") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    AdiGlowButton(
                        text = "حفظ التغييرات",
                        icon = Icons.Default.Save,
                        enabled = userValid && usernameAvailability !is UsernameAvailability.Checking,
                        onClick = {
                            onSaveProfile(displayName, codename, bio, customPhotoUrl, bannerUrl, bannerOffsetY, bannerZoom)
                            if (canonicalUser != ConnectQrHelper.canonicalizeUsername(publicUsername)) {
                                onSaveUsername(canonicalUser)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_save_button")
                    )
                }
            }
        }

        // Sign Out
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AdiGlowButton(
                    text = "تسجيل الخروج الآمن",
                    icon = Icons.AutoMirrored.Filled.Logout,
                    secondaryStyle = true,
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_sign_out_button")
                )
            }
        }
    }
}
