package com.lito.brief.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CD67A),
    onPrimary = Color(0xFF0C2A00),
    primaryContainer = Color(0xFF234D16),
    onPrimaryContainer = Color(0xFFB9F39A),
    secondary = Color(0xFF9FCFCA),
    secondaryContainer = Color(0xFF1E3B39),
    onSecondaryContainer = Color(0xFFD0EFEA),
    surface = Color(0xFF101411),
    surfaceVariant = Color(0xFF262B26),
    surfaceContainer = Color(0xFF1B211C),
    surfaceContainerHigh = Color(0xFF252B26),
    onSurface = Color(0xFFE1E5DE),
    onSurfaceVariant = Color(0xFFBFC5BC),
    outline = Color(0xFF8A9388),
    error = Color(0xFFFFB4AB),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B6E1E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBCF39A),
    onPrimaryContainer = Color(0xFF0C2A00),
    secondary = Color(0xFF2C6B67),
    secondaryContainer = Color(0xFFB2ECE7),
    onSecondaryContainer = Color(0xFF00201E),
    surface = Color(0xFFF8FAF3),
    surfaceVariant = Color(0xFFE0E5DA),
    surfaceContainer = Color(0xFFEDF1E7),
    surfaceContainerHigh = Color(0xFFE6EBE1),
    onSurface = Color(0xFF191D18),
    onSurfaceVariant = Color(0xFF41493F),
    outline = Color(0xFF737A6F),
)

@Composable
fun BriefTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
