package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import com.example.ui.components.AdiTopBanner
import com.example.ui.components.AdiTopBannerOverlay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.core.onGoogleSignInClicked
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiHexLogo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.update.RemoteUpdateConfig
import com.example.update.RemoteUpdateRepository
import com.example.update.UrlCheckResult
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Hidden authentication gate opened only after 10 quick taps on the app version line.
 * Authenticates via Firebase Authentication (Google Sign-In / CredentialManager) and verifies
 * server-side admin role inside Firestore (`admins/{uid}` == `"ADMIN"`).
 * Zero emails, passwords, or UIDs are hardcoded in the client.
 */
@Composable
fun AdminAuthGateDialog(
    repository: RemoteUpdateRepository,
    onAuthenticatedAdmin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var checkingRole by remember { mutableStateOf(true) }
    var signingIn by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val verifyAdminRole: () -> Unit = {
        scope.launch {
            checkingRole = true
            statusError = null
            val isAdmin = repository.isCurrentUserAdmin()
            checkingRole = false
            if (isAdmin) {
                onAuthenticatedAdmin()
            } else {
                statusError = "هذا الحساب لا يملك صلاحية الإدارة. سجّل الدخول بحساب الأدمن المصرّح به."
            }
        }
    }

    LaunchedEffect(Unit) {
        verifyAdminRole()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 400.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "التحقق من الهوية",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
                            }
                        }

                        Text(
                            text = "سجّل الدخول عبر Firebase Authentication بحساب الإدارة للوصول إلى إدارة التحديثات.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (checkingRole) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (!statusError.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.errorContainer)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = statusError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }

                        AdiGlowButton(
                            text = "تسجيل الدخول بحساب Google",
                            icon = Icons.Rounded.Login,
                            loading = signingIn,
                            onClick = {
                                statusError = null
                                signingIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        signingIn = false
                                        verifyAdminRole()
                                    },
                                    onAuthError = { msg ->
                                        signingIn = false
                                        statusError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { hint ->
                                        signingIn = false
                                        if (!hint.isNullOrBlank()) statusError = hint
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full Update Control Panel shown ONLY after server-side admin verification succeeds.
 */
@Composable
fun AdminUpdatePanelDialog(
    repository: RemoteUpdateRepository,
    initialConfig: RemoteUpdateConfig?,
    onPublished: (RemoteUpdateConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var versionCodeText by remember(initialConfig) {
        mutableStateOf((initialConfig?.versionCode ?: (BuildConfig.VERSION_CODE + 1)).toString())
    }
    var versionName by remember(initialConfig) {
        mutableStateOf(initialConfig?.versionName ?: "1.1")
    }
    var message by remember(initialConfig) {
        mutableStateOf(initialConfig?.message.orEmpty())
    }
    var downloadUrl by remember(initialConfig) {
        mutableStateOf(initialConfig?.downloadUrl.orEmpty())
    }
    var forceUpdate by remember(initialConfig) {
        mutableStateOf(initialConfig?.forceUpdate ?: false)
    }
    var maintenance by remember(initialConfig) {
        mutableStateOf(initialConfig?.maintenance ?: false)
    }

    var testingUrl by remember { mutableStateOf(false) }
    var urlCheckStatus by remember { mutableStateOf<UrlCheckResult?>(null) }
    var publishing by remember { mutableStateOf(false) }
    var publishError by remember { mutableStateOf<String?>(null) }
    var lastUpdatedMs by remember(initialConfig) { mutableStateOf(initialConfig?.updatedAtMillis) }
    var showPreview by remember { mutableStateOf(false) }

    val buildDraftConfig: () -> RemoteUpdateConfig = {
        RemoteUpdateConfig(
            versionCode = versionCodeText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            versionName = versionName.trim().ifBlank { "1.0" },
            message = message.trim(),
            downloadUrl = downloadUrl.trim(),
            forceUpdate = forceUpdate,
            maintenance = maintenance,
            updatedAtMillis = lastUpdatedMs
        )
    }

    val updatedAtText = remember(lastUpdatedMs) {
        lastUpdatedMs?.let {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(it))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "لوحة تحكم التحديثات",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "مستند السحابة: app_config/update",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
                            }
                        }

                        if (!updatedAtText.isNullOrBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                AdiBadgePill(
                                    text = "آخر نشر: $updatedAtText",
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = versionCodeText,
                                onValueChange = { raw ->
                                    versionCodeText = raw.filter { it.isDigit() }.take(8)
                                },
                                label = { Text("versionCode") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = versionName,
                                onValueChange = { versionName = it.take(40) },
                                label = { Text("versionName") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = message,
                            onValueChange = { message = it.take(1000) },
                            label = { Text("رسالة التحديث / الصيانة") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = downloadUrl,
                                onValueChange = {
                                    downloadUrl = it.trim().take(1000)
                                    urlCheckStatus = null
                                },
                                label = { Text("downloadUrl (https://...)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        testingUrl = true
                                        urlCheckStatus = repository.testDownloadUrl(downloadUrl)
                                        testingUrl = false
                                    }
                                },
                                enabled = !testingUrl,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                if (testingUrl) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("اختبار الرابط")
                            }

                            OutlinedButton(
                                onClick = { showPreview = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("معاينة النافذة")
                            }
                        }

                        urlCheckStatus?.let { check ->
                            val isValid = check is UrlCheckResult.Valid
                            val msgText = when (check) {
                                is UrlCheckResult.Valid -> check.message
                                is UrlCheckResult.Invalid -> check.message
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isValid) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                                    )
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isValid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = msgText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isValid) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }

                        AdiGlassCard(contentPadding = 12.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("تحديث إجباري (forceUpdate)", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "يمنع المستخدم من إغلاق النافذة حتى التحديث",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = forceUpdate,
                                        onCheckedChange = { forceUpdate = it }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("وضع الصيانة (maintenance)", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "يعرض شاشة صيانة لجميع المستخدمين مؤقتاً",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = maintenance,
                                        onCheckedChange = { maintenance = it }
                                    )
                                }
                            }
                        }

                        if (!publishError.isNullOrBlank()) {
                            Text(
                                text = publishError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        AdiGlowButton(
                            text = "نشر التحديث",
                            icon = Icons.Rounded.CloudUpload,
                            loading = publishing,
                            onClick = {
                                publishError = null
                                publishing = true
                                val draft = buildDraftConfig()
                                scope.launch {
                                    repository.publishUpdateConfig(draft)
                                        .onSuccess { saved ->
                                            publishing = false
                                            lastUpdatedMs = saved.updatedAtMillis
                                            AdiTopBanner.show("تم نشر التحديث في Firebase بنجاح")
                                            onPublished(saved)
                                        }
                                        .onFailure { err ->
                                            publishing = false
                                            publishError = err.localizedMessage ?: "تعذر نشر التحديث."
                                        }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_publish_update_button")
                        )
                    }
                }
            }
        }
    }

    if (showPreview) {
        RemoteUpdateDialog(
            config = buildDraftConfig(),
            isPreview = true,
            onDismiss = { showPreview = false }
        )
    }
}

/**
 * Remote update modal shown to users when Firestore `app_config/update` has a higher `versionCode`.
 * Non-dismissible when `forceUpdate` is enabled (except in admin preview mode).
 */
@Composable
fun RemoteUpdateDialog(
    config: RemoteUpdateConfig,
    isPreview: Boolean = false,
    onDismiss: () -> Unit = {}
) {
    val context = LocalContext.current
    val mandatory = config.forceUpdate && !isPreview

    Dialog(
        onDismissRequest = { if (!mandatory) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !mandatory,
            dismissOnClickOutside = !mandatory,
            usePlatformDefaultWidth = false
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (mandatory) 0.8f else 0.56f))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (config.forceUpdate) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (isPreview) {
                            AdiBadgePill("معاينة فقط", MaterialTheme.colorScheme.secondary)
                        }
                        AdiHexLogo(size = 58.dp, pulseProgress = 0.6f, orbitAngle = 45f)
                        Text(
                            text = if (config.forceUpdate) "تحديث إجباري مطلوب" else "تحديث جديد متاح",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        AdiBadgePill(
                            text = "v${config.versionName} (${config.versionCode}) • الحالي v${BuildConfig.VERSION_NAME}",
                            color = if (config.forceUpdate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        if (config.message.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = config.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Start
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (isPreview) {
                                    AdiTopBanner.show("معاينة زر التحميل")
                                    return@Button
                                }
                                val url = config.downloadUrl.trim()
                                if (url.startsWith("https://", ignoreCase = true)) {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        context.startActivity(intent)
                                    }.onFailure {
                                        AdiTopBanner.show("تعذر فتح رابط التحميل")
                                    }
                                } else {
                                    AdiTopBanner.show("رابط التحميل غير صالح")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تحميل التحديث", fontWeight = FontWeight.SemiBold)
                        }

                        if (!mandatory) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = if (isPreview) "إغلاق المعاينة" else "لاحقاً",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                AdiTopBannerOverlay(
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}

/**
 * Full-screen maintenance overlay shown when `app_config/update.maintenance == true`.
 * Includes a hidden 10-tap escape hatch on the version text so admins can always re-enter
 * to disable maintenance mode.
 */
@Composable
fun MaintenanceScreen(
    message: String,
    onRetry: () -> Unit,
    onHiddenAdminTrigger: () -> Unit
) {
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        AdiGlassCard(
            accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
            contentPadding = 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
                        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = "التطبيق تحت الصيانة حالياً",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message.ifBlank { "نقوم بإجراء تحسينات مهمة الآن. يرجى المحاولة بعد قليل." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                AdiGlowButton(
                    text = "إعادة المحاولة",
                    icon = Icons.Rounded.Refresh,
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val now = System.currentTimeMillis()
                            tapCount = if (now - lastTapMs <= 2_500L) tapCount + 1 else 1
                            lastTapMs = now
                            if (tapCount >= 10) {
                                tapCount = 0
                                onHiddenAdminTrigger()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
