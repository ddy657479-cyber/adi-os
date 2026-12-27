package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// 1. Original Theme (Default — Current ADI OS Colors, unchanged)
val AdiVoidBlack = Color(0xFF030608)
val AdiDeepObsidian = Color(0xFF060B0E)
val AdiSurfaceDark = Color(0xFF0B1217)
val AdiSurfaceGlass = Color(0xCC0F181F)
val AdiSurfaceElevated = Color(0xFF142029)
val AdiSurfaceOutline = Color(0xFF1F3338)

// Emerald Accent Spectrum (Original Default)
val AdiEmeraldPrimary = Color(0xFF10B981)
val AdiEmeraldGlow = Color(0xFF34D399)
val AdiEmeraldSoft = Color(0xFF065F46)
val AdiEmeraldContainer = Color(0xFF092A22)

// Subtle Violet Accent Spectrum (Original secondary)
val AdiVioletPrimary = Color(0xFF8B5CF6)
val AdiVioletGlow = Color(0xFFA78BFA)
val AdiVioletSoft = Color(0xFF4C1D95)
val AdiVioletContainer = Color(0xFF1F1635)

// 2. Dark Theme (Black/Violet — #0A0A12 bg, #8A4FFF + #00D4AA)
val AdiDarkVioletBg = Color(0xFF0A0A12)
val AdiDarkVioletSurface = Color(0xFF12121F)
val AdiDarkVioletSurfaceHigh = Color(0xFF1A1A2D)
val AdiDarkVioletSurfaceHighest = Color(0xFF23233A)
val AdiDarkVioletOutline = Color(0xFF2E2A4A)
val AdiThemePurple = Color(0xFF8A4FFF)
val AdiThemePurpleContainer = Color(0xFF26174B)
val AdiThemeTeal = Color(0xFF00D4AA)
val AdiThemeTealContainer = Color(0xFF092F29)

// 3. Light Theme (White/Light Gray — #F5F5F5 bg, #8A4FFF + #00D4AA)
val AdiLightBg = Color(0xFFF5F5F5)
val AdiLightSurface = Color(0xFFFFFFFF)
val AdiLightSurfaceLow = Color(0xFFF9F9FC)
val AdiLightSurfaceHigh = Color(0xFFECECF2)
val AdiLightSurfaceHighest = Color(0xFFE2E2EC)
val AdiLightOutline = Color(0xFFD0CFE0)
val AdiLightOutlineVariant = Color(0xFFE6E5F0)
val AdiLightTextPrimary = Color(0xFF14141F)
val AdiLightTextSecondary = Color(0xFF56556B)
val AdiLightPurpleContainer = Color(0xFFECE3FF)
val AdiLightTealContainer = Color(0xFFD6F7EE)

// Legacy aliases kept for compatibility
val AdiAuroraPrimary = AdiThemeTeal
val AdiAuroraGlow = AdiThemeTeal
val AdiAuroraContainer = AdiThemeTealContainer

// Neutrals & Semantics
val AdiTextPrimary = Color(0xFFF1F7F5)
val AdiTextSecondary = Color(0xFF96ABA4)
val AdiTextMuted = Color(0xFF60756F)
val AdiDanger = Color(0xFFEF4444)
val AdiWarning = Color(0xFFF59E0B)
val AdiInfo = Color(0xFF38BDF8)
