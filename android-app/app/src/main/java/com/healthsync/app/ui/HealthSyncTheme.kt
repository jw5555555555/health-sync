package com.healthsync.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ColorOS Aquamorphic Design tokens (ColorOS 15/16/17 inspired):
 * - Cool off-white canvas (#F7F8FA) with pure white floating cards (#FFFFFF) in Light Mode
 * - Pure black / deep obsidian canvas (#000000) with elevated charcoal cards (#191B1F) in Dark Mode
 * - Aquamorphic Blue (#007AFF / #2E90FA) & Water Cyan (#00A8E8 / #38BDF8) accents
 * - Generous 24dp card radii, capsule pills, subtle 0.6dp hairlines instead of heavy drop shadows
 */
data class ColorOsPalette(
    val isDark: Boolean,
    val canvasBackground: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val hairlineDivider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val brandBlue: Color,
    val brandBlueSoft: Color,
    val waterCyan: Color,
    val waterHeroStart: Color,
    val waterHeroEnd: Color,
    val statusSuccess: Color,
    val statusSuccessSoft: Color,
    val statusWarning: Color,
    val statusWarningSoft: Color,
    val statusDanger: Color,
    val statusDangerSoft: Color,
    val pillNeutralBg: Color,
    val fluidCapsuleBg: Color,
    val fluidCapsuleContent: Color,
    val fluidCapsuleBorder: Color,
)

private val ColorOsLightPalette = ColorOsPalette(
    isDark = false,
    canvasBackground = Color(0xFFF7F8FA),
    cardBackground = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFECEFF4),
    hairlineDivider = Color(0xFFF0F2F6),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF5C667A),
    textTertiary = Color(0xFF8C96A9),
    brandBlue = Color(0xFF007AFF),
    brandBlueSoft = Color(0xFFEAF3FF),
    waterCyan = Color(0xFF00A8E8),
    waterHeroStart = Color(0xFFE9F6FF),
    waterHeroEnd = Color(0xFFF7FBFF),
    statusSuccess = Color(0xFF00B578),
    statusSuccessSoft = Color(0xFFE6F8F1),
    statusWarning = Color(0xFFFF8F1F),
    statusWarningSoft = Color(0xFFFFF3E6),
    statusDanger = Color(0xFFFF4D4F),
    statusDangerSoft = Color(0xFFFFF1F0),
    pillNeutralBg = Color(0xFFF1F3F7),
    fluidCapsuleBg = Color(0xFF151922),
    fluidCapsuleContent = Color(0xFFFFFFFF),
    fluidCapsuleBorder = Color(0xFF232836),
)

private val ColorOsDarkPalette = ColorOsPalette(
    isDark = true,
    canvasBackground = Color(0xFF000000),
    cardBackground = Color(0xFF191B1F),
    cardBorder = Color(0xFF262A32),
    hairlineDivider = Color(0xFF252830),
    textPrimary = Color(0xFFF4F6FA),
    textSecondary = Color(0xFFA0A8B8),
    textTertiary = Color(0xFF6B7385),
    brandBlue = Color(0xFF2E90FA),
    brandBlueSoft = Color(0xFF132740),
    waterCyan = Color(0xFF38BDF8),
    waterHeroStart = Color(0xFF102436),
    waterHeroEnd = Color(0xFF171C24),
    statusSuccess = Color(0xFF22C58B),
    statusSuccessSoft = Color(0xFF102B22),
    statusWarning = Color(0xFFFFA040),
    statusWarningSoft = Color(0xFF2F2112),
    statusDanger = Color(0xFFFF6B6B),
    statusDangerSoft = Color(0xFF331719),
    pillNeutralBg = Color(0xFF252932),
    fluidCapsuleBg = Color(0xFF222630),
    fluidCapsuleContent = Color(0xFFF4F6FA),
    fluidCapsuleBorder = Color(0xFF343A48),
)

val LocalColorOsPalette = staticCompositionLocalOf { ColorOsLightPalette }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEAF3FF),
    onPrimaryContainer = Color(0xFF004A9F),
    secondary = Color(0xFF00A8E8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4F6FD),
    onSecondaryContainer = Color(0xFF005B80),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFF1F3F7),
    onSurfaceVariant = Color(0xFF5C667A),
    outline = Color(0xFFDDE2EB),
    error = Color(0xFFFF4D4F),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF2E90FA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF132740),
    onPrimaryContainer = Color(0xFFB3D9FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF002233),
    secondaryContainer = Color(0xFF0E293B),
    onSecondaryContainer = Color(0xFFBAE6FD),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F6FA),
    surface = Color(0xFF191B1F),
    onSurface = Color(0xFFF4F6FA),
    surfaceVariant = Color(0xFF252932),
    onSurfaceVariant = Color(0xFFA0A8B8),
    outline = Color(0xFF303540),
    error = Color(0xFFFF6B6B),
)

private val ColorOsTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
)

private val ColorOsShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HealthSyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) ColorOsDarkPalette else ColorOsLightPalette
    val scheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalColorOsPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ColorOsTypography,
            shapes = ColorOsShapes,
            content = content,
        )
    }
}
