package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.ThemeAccent

private val AdiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

fun buildAdiColorScheme(accent: ThemeAccent): ColorScheme {
    return when (accent) {
        // 1. Original Default Theme (unchanged ADI OS colors)
        ThemeAccent.EMERALD -> darkColorScheme(
            primary = AdiEmeraldPrimary,
            onPrimary = AdiVoidBlack,
            primaryContainer = AdiEmeraldContainer,
            onPrimaryContainer = AdiTextPrimary,
            secondary = AdiVioletPrimary,
            onSecondary = AdiTextPrimary,
            secondaryContainer = AdiVioletContainer,
            onSecondaryContainer = AdiTextPrimary,
            tertiary = AdiEmeraldGlow,
            onTertiary = AdiVoidBlack,
            background = AdiVoidBlack,
            onBackground = AdiTextPrimary,
            surface = AdiDeepObsidian,
            onSurface = AdiTextPrimary,
            surfaceVariant = AdiSurfaceDark,
            onSurfaceVariant = AdiTextSecondary,
            surfaceContainerLowest = AdiVoidBlack,
            surfaceContainerLow = AdiDeepObsidian,
            surfaceContainer = AdiSurfaceDark,
            surfaceContainerHigh = AdiSurfaceElevated,
            surfaceContainerHighest = Color(0xFF1A2933),
            outline = AdiSurfaceOutline,
            outlineVariant = Color(0xFF15242A),
            error = AdiDanger,
            onError = Color.White,
            errorContainer = Color(0xFF3B1214),
            onErrorContainer = Color(0xFFFCA5A5)
        )

        // 2. Dark Theme (Black/Violet: #0A0A12 bg, #8A4FFF purple, #00D4AA teal)
        ThemeAccent.VIOLET -> darkColorScheme(
            primary = AdiThemePurple,
            onPrimary = Color.White,
            primaryContainer = AdiThemePurpleContainer,
            onPrimaryContainer = Color(0xFFEDE7FF),
            secondary = AdiThemeTeal,
            onSecondary = AdiDarkVioletBg,
            secondaryContainer = AdiThemeTealContainer,
            onSecondaryContainer = Color(0xFFD8FFF7),
            tertiary = AdiThemeTeal,
            onTertiary = AdiDarkVioletBg,
            background = AdiDarkVioletBg,
            onBackground = Color(0xFFF3F1FF),
            surface = AdiDarkVioletSurface,
            onSurface = Color(0xFFF3F1FF),
            surfaceVariant = AdiDarkVioletSurfaceHigh,
            onSurfaceVariant = Color(0xFFA7A2C4),
            surfaceContainerLowest = Color(0xFF07070D),
            surfaceContainerLow = AdiDarkVioletSurface,
            surfaceContainer = AdiDarkVioletSurfaceHigh,
            surfaceContainerHigh = AdiDarkVioletSurfaceHighest,
            surfaceContainerHighest = Color(0xFF2B2B46),
            outline = AdiDarkVioletOutline,
            outlineVariant = Color(0xFF201E34),
            error = AdiDanger,
            onError = Color.White,
            errorContainer = Color(0xFF3B1214),
            onErrorContainer = Color(0xFFFCA5A5)
        )

        // 3. Light Theme (White/Light Gray: #F5F5F5 bg, #8A4FFF purple, #00D4AA teal)
        ThemeAccent.AURORA -> lightColorScheme(
            primary = AdiThemePurple,
            onPrimary = Color.White,
            primaryContainer = AdiLightPurpleContainer,
            onPrimaryContainer = Color(0xFF2B1068),
            secondary = Color(0xFF00A887),
            onSecondary = Color.White,
            secondaryContainer = AdiLightTealContainer,
            onSecondaryContainer = Color(0xFF003B2F),
            tertiary = AdiThemeTeal,
            onTertiary = Color(0xFF002920),
            background = AdiLightBg,
            onBackground = AdiLightTextPrimary,
            surface = AdiLightSurface,
            onSurface = AdiLightTextPrimary,
            surfaceVariant = AdiLightSurfaceHigh,
            onSurfaceVariant = AdiLightTextSecondary,
            surfaceContainerLowest = AdiLightSurface,
            surfaceContainerLow = AdiLightSurfaceLow,
            surfaceContainer = AdiLightSurface,
            surfaceContainerHigh = AdiLightSurfaceHigh,
            surfaceContainerHighest = AdiLightSurfaceHighest,
            outline = AdiLightOutline,
            outlineVariant = AdiLightOutlineVariant,
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D)
        )
    }
}

@Composable
fun AdiOsTheme(
    accent: ThemeAccent = ThemeAccent.EMERALD,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = buildAdiColorScheme(accent),
        typography = Typography,
        shapes = AdiShapes,
        content = content
    )
}
