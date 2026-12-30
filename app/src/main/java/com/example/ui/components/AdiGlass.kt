package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
// Toast replaced by AdiTopBanner
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.example.BuildConfig
import com.example.core.getAppCheckDebugToken
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.data.AdiModule
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class StarSeed(val x: Float, val y: Float, val r: Float, val alpha: Float, val speed: Float, val secondary: Boolean)

private val ambientStars = listOf(
    StarSeed(0.12f, 0.14f, 2.2f, 0.45f, 0.7f, false),
    StarSeed(0.28f, 0.32f, 1.4f, 0.30f, 1.1f, true),
    StarSeed(0.45f, 0.19f, 1.8f, 0.38f, 0.9f, false),
    StarSeed(0.66f, 0.11f, 2.4f, 0.42f, 0.6f, true),
    StarSeed(0.84f, 0.27f, 1.6f, 0.35f, 1.3f, false),
    StarSeed(0.18f, 0.56f, 1.5f, 0.28f, 0.8f, true),
    StarSeed(0.75f, 0.48f, 2.0f, 0.36f, 1.0f, false),
    StarSeed(0.35f, 0.74f, 1.7f, 0.30f, 0.75f, false),
    StarSeed(0.58f, 0.66f, 2.3f, 0.40f, 1.2f, true),
    StarSeed(0.91f, 0.79f, 1.6f, 0.33f, 0.85f, false),
    StarSeed(0.08f, 0.88f, 2.1f, 0.36f, 1.05f, true),
    StarSeed(0.49f, 0.91f, 1.5f, 0.26f, 0.95f, false)
)

@Composable
fun AdiAmbientBackground(
    motionReduced: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bg = MaterialTheme.colorScheme.background

    val phase = if (motionReduced) {
        0.35f
    } else {
        val infinite = rememberInfiniteTransition(label = "adi_ambient")
        val anim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "adi_ambient_phase"
        )
        anim
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top emerald nebula
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(w * (0.18f + 0.16f * phase), h * 0.07f),
                    radius = w * 0.88f
                ),
                radius = w * 0.88f,
                center = Offset(w * (0.18f + 0.16f * phase), h * 0.07f)
            )

            // Diagonal aurora sheen
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        primary.copy(alpha = 0.045f),
                        secondary.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    start = Offset(0f, h * (0.15f + 0.2f * phase)),
                    end = Offset(w, h * (0.65f - 0.15f * phase))
                )
            )

            // Bottom subtle violet haze
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = 0.17f), Color.Transparent),
                    center = Offset(w * (0.86f - 0.20f * phase), h * 0.86f),
                    radius = w * 0.82f
                ),
                radius = w * 0.82f,
                center = Offset(w * (0.86f - 0.20f * phase), h * 0.86f)
            )

            // Precision glass grid
            val step = 72.dp.toPx()
            val gridColor = primary.copy(alpha = 0.030f)
            var x = 0f
            while (x < w) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < h) {
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += step
            }

            // Drifting ambient starlight particles
            ambientStars.forEach { star ->
                val drift = sin((phase * 2.0 * PI * star.speed)).toFloat()
                val px = (star.x + drift * 0.018f) * w
                val py = (star.y - phase * 0.03f * star.speed) * h
                val twinkle = 0.55f + 0.45f * cos(phase * 2.0 * PI * star.speed).toFloat()
                drawCircle(
                    color = (if (star.secondary) secondary else primary).copy(alpha = star.alpha * twinkle),
                    radius = star.r.dp.toPx(),
                    center = Offset(px, (py + h) % h)
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

@Composable
fun AdiHexLogo(
    size: Dp = 84.dp,
    pulseProgress: Float = 0.5f,
    orbitAngle: Float = 0f,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val secondary = MaterialTheme.colorScheme.secondary

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = this.size.minDimension * 0.42f

        // Outer ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = 0.28f + 0.12f * pulseProgress),
                    secondary.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = r * 1.45f
            ),
            radius = r * 1.45f,
            center = Offset(cx, cy)
        )

        // Subtle orbital ring
        val orbitR = r * 1.15f
        drawCircle(
            color = primary.copy(alpha = 0.18f),
            radius = orbitR,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f)
        )
        val dotRad = orbitAngle * (PI / 180.0)
        drawCircle(
            color = tertiary.copy(alpha = 0.9f),
            radius = 3.2f,
            center = Offset(
                cx + orbitR * cos(dotRad).toFloat(),
                cy + orbitR * sin(dotRad).toFloat()
            )
        )
        drawCircle(
            color = secondary.copy(alpha = 0.8f),
            radius = 2.6f,
            center = Offset(
                cx + orbitR * cos(dotRad + PI).toFloat(),
                cy + orbitR * sin(dotRad + PI).toFloat()
            )
        )

        // Outer hexagon
        val hexPath = Path().apply {
            for (i in 0 until 6) {
                val angle = (PI / 3.0 * i - PI / 2.0)
                val px = cx + r * cos(angle).toFloat()
                val py = cy + r * sin(angle).toFloat()
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(path = hexPath, color = primary.copy(alpha = 0.09f))
        drawPath(
            path = hexPath,
            brush = Brush.linearGradient(
                colors = listOf(tertiary, primary, secondary),
                start = Offset(cx - r, cy - r),
                end = Offset(cx + r, cy + r)
            ),
            style = Stroke(width = 3.4f, cap = StrokeCap.Round)
        )

        // Inner delta A core
        val innerR = r * 0.52f
        val deltaPath = Path().apply {
            moveTo(cx, cy - innerR)
            lineTo(cx + innerR * 0.9f, cy + innerR * 0.72f)
            lineTo(cx - innerR * 0.9f, cy + innerR * 0.72f)
            close()
        }
        drawPath(
            path = deltaPath,
            brush = Brush.verticalGradient(
                colors = listOf(tertiary, primary.copy(alpha = 0.48f)),
                startY = cy - innerR,
                endY = cy + innerR
            ),
            style = Stroke(width = 4.2f, cap = StrokeCap.Round)
        )

        drawCircle(
            color = tertiary,
            radius = r * 0.13f,
            center = Offset(cx, cy + innerR * 0.15f)
        )
    }
}

@Composable
fun AdiGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    accentBorder: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "adi_card_scale"
    )

    val cardModifier = modifier
        .scale(scale)
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    surfaceColor,
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f)
                )
            )
        )
        .border(
            BorderStroke(
                1.dp,
                Brush.linearGradient(
                    colors = listOf(
                        accentBorder.copy(alpha = 0.80f),
                        highlight,
                        accentBorder.copy(alpha = 0.32f)
                    )
                )
            ),
            shape
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(color = accentBorder),
                    onClick = onClick
                )
            } else Modifier
        )
        .padding(contentPadding)

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(modifier = cardModifier, content = content)
    }
}

@Composable
fun AdiModuleTopBar(
    titleAr: String,
    codeEn: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), CircleShape)
                .testTag("module_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "العودة إلى لوحة التحكم",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = codeEn,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = titleAr,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun AdiGlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    secondaryStyle: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (secondaryStyle) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.primary
            },
            contentColor = if (secondaryStyle) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
        ),
        modifier = modifier
            .height(50.dp)
            .border(
                width = 1.dp,
                color = if (secondaryStyle) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = if (secondaryStyle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary
            )
        } else {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AdiBadgePill(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(50.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MaterialTheme.typography.bodyMedium.fontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textDirection = if (text.startsWith("@")) {
                    androidx.compose.ui.text.style.TextDirection.Ltr
                } else {
                    androidx.compose.ui.text.style.TextDirection.ContentOrRtl
                }
            ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AdiErrorBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isAppCheckError = remember(message) {
        message.contains("app check", ignoreCase = true) ||
            message.contains("attestation", ignoreCase = true)
    }
    val debugToken = remember(isAppCheckError) {
        if (isAppCheckError && BuildConfig.DEBUG) getAppCheckDebugToken(context) else null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f))
            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
        if (debugToken != null) {
            Text(
                text = "هذه النسخة التجريبية أنشأت رمز App Check خاصاً بهذا الهاتف لم يُسجّل بعد في المشروع:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = debugToken,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(debugToken))
                    AdiTopBanner.show("تم نسخ رمز App Check")
                },
                modifier = Modifier.testTag("copy_appcheck_token_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "نسخ رمز App Check",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "نسخ رمز App Check",
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
fun AdiEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    AdiGlassCard(
        modifier = modifier.fillMaxWidth(),
        accentBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        contentPadding = 24.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

data class DockItem(
    val module: AdiModule,
    val label: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector,
    val testTag: String
)

val adiDockItems = listOf(
    DockItem(AdiModule.DASHBOARD, "الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "dock_home"),
    DockItem(AdiModule.SECRET_LAB, "المختبر", Icons.Filled.Science, Icons.Outlined.Science, "dock_secret"),
    DockItem(AdiModule.DIGITAL_VAULT, "الخزنة", Icons.Filled.FolderSpecial, Icons.Outlined.FolderSpecial, "dock_vault"),
    DockItem(AdiModule.CREATIVE_LAB, "الإبداع", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "dock_creative"),
    DockItem(AdiModule.CONNECT, "الرسائل", Icons.Filled.Forum, Icons.Outlined.Forum, "dock_connect"),
    DockItem(AdiModule.USER_PROFILE, "الحساب", Icons.Filled.Person, Icons.Outlined.Person, "dock_profile")
)

@Composable
fun AdiBottomDock(
    currentModule: AdiModule,
    onSelect: (AdiModule) -> Unit,
    connectUnreadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.40f)
                )
            )
        ),
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            adiDockItems.forEach { item ->
                val selected = currentModule == item.module
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
                        )
                        .clickable { onSelect(item.module) }
                        .padding(vertical = 8.dp)
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val showBadge = item.module == AdiModule.CONNECT && connectUnreadCount > 0
                    BadgedBox(
                        badge = {
                            if (showBadge) {
                                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                    Text(
                                        text = if (connectUnreadCount > 9) "9+" else "$connectUnreadCount",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 8.sp
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (selected) item.iconSelected else item.iconUnselected,
                            contentDescription = item.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MaterialTheme.typography.bodyMedium.fontFamily,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
