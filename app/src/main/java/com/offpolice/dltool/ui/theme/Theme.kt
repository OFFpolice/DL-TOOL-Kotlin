package com.offpolice.dltool.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LiquidGlassColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color.White,
    primaryContainer = GlassBaseElevated,
    onPrimaryContainer = TextWhite,
    secondary = LightBlue,
    onSecondary = Color(0xFF041120),
    secondaryContainer = GlassBaseDark,
    onSecondaryContainer = TextWhite,
    tertiary = AccentCyan,
    onTertiary = Color(0xFF041120),
    background = DarkBg,
    onBackground = TextWhite,
    surface = GlassBaseElevated,
    onSurface = TextWhite,
    surfaceVariant = GlassBaseInset,
    onSurfaceVariant = TextGray,
    outline = DarkBorder,
    outlineVariant = GlassBorderSoft,
    surfaceContainer = BottomNavBg,
    error = StatusRed,
    onError = Color.White
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiquidGlassColorScheme,
        typography = Typography,
        content = content
    )
}
