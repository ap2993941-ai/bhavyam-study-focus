package com.bhavyam.assistant.avie

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * BHAVYAM Study Focus (v10.0) — AMOLED Pure Black (#000000) + Dark Grey (#121212) theme.
 * Calm, battery-saving study palette with restrained cyan, green, amber, and red alerts.
 */
object BhavyamColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF121212)
    val SurfaceElevated = Color(0xFF1C1C1E)
    val SurfaceTranslucent = Color(0xE6121212)
    val Border = Color(0xFF2C2C2E)
    val IceWhite = Color(0xFFF5F5F7)
    val Muted = Color(0xFF98989D)
    val Cyan = Color(0xFF38BDF8)
    val CyanSoft = Color(0x2438BDF8)
    val Amber = Color(0xFFF59E0B)
    val AmberSoft = Color(0x24F59E0B)
    val Green = Color(0xFF22C55E)
    val GreenSoft = Color(0x2422C55E)
    val OpticalRed = Color(0xFFEF4444)
    val RedSoft = Color(0x26EF4444)
}

private val BhavyamDarkScheme = darkColorScheme(
    primary = BhavyamColors.Cyan,
    onPrimary = BhavyamColors.Background,
    secondary = BhavyamColors.IceWhite,
    onSecondary = BhavyamColors.Background,
    tertiary = BhavyamColors.OpticalRed,
    background = BhavyamColors.Background,
    onBackground = BhavyamColors.IceWhite,
    surface = BhavyamColors.Surface,
    onSurface = BhavyamColors.IceWhite,
    surfaceVariant = BhavyamColors.SurfaceElevated,
    onSurfaceVariant = BhavyamColors.Muted,
    outline = BhavyamColors.Border,
    error = BhavyamColors.OpticalRed
)

private val BhavyamTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
        color = BhavyamColors.IceWhite
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
        color = BhavyamColors.IceWhite
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = BhavyamColors.IceWhite
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = BhavyamColors.IceWhite
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = BhavyamColors.Muted
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
        color = BhavyamColors.IceWhite
    )
)

@Composable
fun BhavyamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BhavyamDarkScheme,
        typography = BhavyamTypography,
        content = content
    )
}
