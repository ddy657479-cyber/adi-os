package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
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
    val primary: Color
    val primaryContainer: Color
    val secondary: Color
    val secondaryContainer: Color
    val tertiary: Color

    when (accent) {
        ThemeAccent.EMERALD -> {
            primary = AdiEmeraldPrimary
            primaryContainer = AdiEmeraldContainer
            secondary = AdiVioletPrimary
            secondaryContainer = AdiVioletContainer
            tertiary = AdiEmeraldGlow
        }
        ThemeAccent.VIOLET -> {
            primary = AdiVioletPrimary
            primaryContainer = AdiVioletContainer
            secondary = AdiEmeraldPrimary
            secondaryContainer = AdiEmeraldContainer
            tertiary = AdiVioletGlow
        }
        ThemeAccent.AURORA -> {
            primary = AdiAuroraPrimary
            primaryContainer = AdiAuroraContainer
            secondary = AdiVioletGlow
            secondaryContainer = AdiVioletContainer
            tertiary = AdiEmeraldGlow
        }
    }

    return darkColorScheme(
        primary = primary,
        onPrimary = AdiVoidBlack,
        primaryContainer = primaryContainer,
        onPrimaryContainer = AdiTextPrimary,
        secondary = secondary,
        onSecondary = AdiTextPrimary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = AdiTextPrimary,
        tertiary = tertiary,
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
