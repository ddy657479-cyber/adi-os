package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class AdiBannerMessage(
    val id: Long,
    val text: String,
    val isError: Boolean,
    val durationMs: Long
)

/**
 * Global top-anchored alert/toast controller so feedback messages appear cleanly
 * at the top of the screen below the status bar on every Android version.
 */
object AdiTopBanner {
    private val idGen = AtomicLong(0L)
    private val _current = MutableStateFlow<AdiBannerMessage?>(null)
    val current: StateFlow<AdiBannerMessage?> = _current.asStateFlow()

    fun isLikelyError(msg: String): Boolean =
        msg.contains("تعذر") ||
            msg.contains("خطأ") ||
            msg.contains("فشل") ||
            msg.contains("غير صالح") ||
            msg.contains("مرفوض") ||
            msg.contains("تم رفض") ||
            msg.contains("مستخدم بالفعل") ||
            msg.contains("لا يوجد") ||
            msg.contains("لا يمكنك") ||
            msg.contains("يرجى السماح") ||
            msg.contains("قصير جداً") ||
            msg.contains("غير موجودة") ||
            msg.contains("أدخل رابط") ||
            msg.contains("أدخل ") ||
            msg.contains("انقطع") ||
            msg.contains("انقطاع") ||
            msg.contains("مقطوع") ||
            msg.contains("فقدان") ||
            msg.contains("لا يوجد اتصال") ||
            msg.contains("تحقق من اتصال") ||
            msg.contains("تحقق من اتصاله") ||
            msg.contains("خطأ اتصال") ||
            msg.contains("غير مشترك") ||
            msg.contains("لم يتم الرد") ||
            msg.contains("انتهت المكالمة قبل الرد") ||
            msg.contains("لديك مكالمة نشطة") ||
            msg.contains("أنهِ المكالمة") ||
            msg.contains("الحد الأقصى") ||
            msg.contains("أعد تسجيل") ||
            msg.contains("موقوفة") ||
            msg.contains("متوقفة")

    /**
     * Keep in-app banners/snackbars quiet for routine actions (copy, save, update, friend added, etc.).
     * Only allow errors, failures, connection issues, and critical account/security confirmations.
     */
    fun isImportantFeedback(msg: String): Boolean {
        if (isLikelyError(msg)) return true
        return msg.contains("حذف الحساب") ||
            msg.contains("كلمة المرور") ||
            msg.contains("تسجيل خروج الجهاز") ||
            msg.contains("إنهاء الجلسات") ||
            msg.contains("إنهاء جميع الجلسات") ||
            msg.contains("تم حظر") ||
            msg.contains("قفل التطبيق") ||
            msg.contains("تم نشر التحديث") ||
            msg.contains("تم إرسال البلاغ")
    }

    fun shouldDisplay(msg: String, isError: Boolean? = null, force: Boolean = false): Boolean {
        val clean = msg.trim()
        if (clean.isEmpty()) return false
        return force || isError == true || isImportantFeedback(clean)
    }

    fun show(
        message: String,
        isError: Boolean? = null,
        durationMs: Long = 2200L,
        force: Boolean = false
    ) {
        val clean = message.trim()
        if (!shouldDisplay(clean, isError, force)) return
        _current.value = AdiBannerMessage(
            id = idGen.incrementAndGet(),
            text = clean,
            isError = isError ?: isLikelyError(clean),
            durationMs = durationMs
        )
    }

    fun dismiss() {
        _current.value = null
    }
}

@Composable
private fun AdiBannerCard(
    message: String,
    isError: Boolean,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.78f)),
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .let { base ->
                if (onDismiss != null) base.clickable { onDismiss() } else base
            }
            .testTag("top_alert_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Top-anchored overlay rendered below the status bar for all global alerts and toasts.
 */
@Composable
fun AdiTopBannerOverlay(
    modifier: Modifier = Modifier,
    applyStatusBarsPadding: Boolean = true
) {
    val banner by AdiTopBanner.current.collectAsState()

    LaunchedEffect(banner?.id) {
        val active = banner ?: return@LaunchedEffect
        delay(active.durationMs)
        if (AdiTopBanner.current.value?.id == active.id) {
            AdiTopBanner.dismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .let { if (applyStatusBarsPadding) it.statusBarsPadding() else it }
            .padding(top = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = banner != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            banner?.let { active ->
                AdiBannerCard(
                    message = active.text,
                    isError = active.isError,
                    onDismiss = { AdiTopBanner.dismiss() }
                )
            }
        }
    }
}

/**
 * Unified themed SnackBar host positioned at the top of the screen below the status bar
 * and adapting automatically to Original / Dark / Light themes.
 */
@Composable
fun AdiThemedSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        SnackbarHost(
            hostState = hostState
        ) { data: SnackbarData ->
            val msg = data.visuals.message
            AdiBannerCard(
                message = msg,
                isError = AdiTopBanner.isLikelyError(msg),
                onDismiss = { data.dismiss() }
            )
        }
    }
}

@Composable
fun AdiThemedAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconContentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(22.dp),
        icon = icon,
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}
