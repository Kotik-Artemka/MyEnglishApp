package com.lito.brief.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * BRIEF visual language, ported from public/styles.css.
 * Dark graphite, Metro-like flat panels, line icons, restrained accent.
 */
object BriefColors {
    val bg = Color(0xFF0C0D0F)
    val bg2 = Color(0xFF101114)
    val surface = Color(0xFF17191D)
    val surface2 = Color(0xFF1E2126)
    val line = Color(0xFF2B2F36)
    val line2 = Color(0xFF3A4049)
    val text = Color(0xFFF0F1F3)
    val muted = Color(0xFFA5AAB2)
    val dim = Color(0xFF6F747C)
    val accent = Color(0xFFCFD8E4)
    val accentSoft = Color(0x1FCFD8E4)
    val accentStrong = Color(0x3DCFD8E4)
    val danger = Color(0xFFDC7878)
    val ok = Color(0xFFA9C7A9)
}

private val BriefScheme = darkColorScheme(
    primary = BriefColors.accent,
    onPrimary = BriefColors.bg,
    primaryContainer = BriefColors.accentSoft,
    onPrimaryContainer = BriefColors.text,
    secondary = BriefColors.accent,
    onSecondary = BriefColors.bg,
    secondaryContainer = BriefColors.surface2,
    onSecondaryContainer = BriefColors.text,
    background = BriefColors.bg,
    onBackground = BriefColors.text,
    surface = BriefColors.surface,
    onSurface = BriefColors.text,
    surfaceVariant = BriefColors.surface2,
    onSurfaceVariant = BriefColors.muted,
    outline = BriefColors.line2,
    outlineVariant = BriefColors.line,
    error = BriefColors.danger,
    onError = BriefColors.bg,
)

private val BriefTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.5.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.5.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
    ),
)

private val BriefShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(3.dp),
    large = RoundedCornerShape(3.dp),
    extraLarge = RoundedCornerShape(3.dp),
)

@Composable
fun BriefTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BriefScheme,
        typography = BriefTypography,
        shapes = BriefShapes,
        content = content,
    )
}
