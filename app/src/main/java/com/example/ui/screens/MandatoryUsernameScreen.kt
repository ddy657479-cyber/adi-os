package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.ConnectQrHelper
import com.example.data.UsernameAvailability
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton

@Composable
fun MandatoryUsernameScreen(
    displayName: String,
    availability: UsernameAvailability,
    busy: Boolean,
    onCheckUsername: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    val canonical = ConnectQrHelper.canonicalizeUsername(username)
    val validationError = ConnectQrHelper.validateUsernameError(username, allowEmpty = false)
    val isAvailable = availability is UsernameAvailability.Available && availability.username == canonical
    val isTaken = availability is UsernameAvailability.Taken && availability.username == canonical
    val isChecking = availability is UsernameAvailability.Checking
    val canContinue = canonical.isNotEmpty() && validationError == null && !isTaken && !isChecking && !busy && isAvailable

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("mandatory_username_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AlternateEmail,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "اختر اسم المستخدم الخاص بك",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (displayName.isNotBlank()) {
                    "أهلاً $displayName — اسم المستخدم (\u2066@username\u2069) إلزامي لإكمال حسابك والبدء في المراسلة."
                } else {
                    "اسم المستخدم (\u2066@username\u2069) إلزامي لإكمال حسابك والبدء في المراسلة."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))

            AdiGlassCard(
                accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                contentPadding = 18.dp
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { raw ->
                            val clean = ConnectQrHelper.sanitizeUsernameInput(raw)
                            username = clean
                            onCheckUsername(clean)
                        },
                        label = { Text("Username") },
                        placeholder = { Text("ali_adi") },
                        prefix = { Text("@") },
                        singleLine = true,
                        isError = username.isNotEmpty() && (validationError != null || isTaken),
                        supportingText = {
                            val (hint, color) = when {
                                username.isEmpty() ->
                                    "إلزامي: أحرف إنجليزية صغيرة (a-z)، أرقام، و(_) من 3 إلى 20 حرفاً." to MaterialTheme.colorScheme.onSurfaceVariant
                                validationError != null ->
                                    validationError to MaterialTheme.colorScheme.error
                                isChecking ->
                                    "جاري التحقق من توفر الاسم..." to MaterialTheme.colorScheme.onSurfaceVariant
                                isAvailable ->
                                    "${ConnectQrHelper.formatUsernameLtrInRtl(canonical)} متاح للحجز ✓" to MaterialTheme.colorScheme.primary
                                isTaken ->
                                    "${ConnectQrHelper.formatUsernameLtrInRtl(canonical)} مستخدم بالفعل — اختر اسماً آخر." to MaterialTheme.colorScheme.error
                                availability is UsernameAvailability.Error ->
                                    availability.message to MaterialTheme.colorScheme.error
                                else ->
                                    "تحقق من التوفر قبل المتابعة." to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(hint, color = color)
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mandatory_username_input")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                AdiGlowButton(
                    text = if (busy) "جاري الحفظ..." else "متابعة إلى ADI OS",
                    icon = Icons.Default.CheckCircle,
                    enabled = canContinue,
                    onClick = { onSubmit(canonical) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mandatory_username_submit")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("mandatory_username_sign_out")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("تسجيل الخروج واستخدام حساب آخر", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
