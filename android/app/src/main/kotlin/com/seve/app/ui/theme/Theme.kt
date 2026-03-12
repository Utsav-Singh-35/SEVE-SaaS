package com.seve.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Custom SEVE Dark Theme Colors
private val SeveRed = Color(0xFFE53E3E)
private val SeveRedLight = Color(0xFFFF6B6B)
private val SeveRedDark = Color(0xFFB91C1C)
private val SeveWhite = Color(0xFFFFFFFF)
private val SeveBlack = Color(0xFF000000)
private val SeveDarkGray = Color(0xFF1A1A1A)
private val SeveMediumGray = Color(0xFF2D2D2D)
private val SeveLightGray = Color(0xFF404040)

private val LightColorScheme = lightColorScheme(
    primary = SeveRed,
    onPrimary = SeveWhite,
    primaryContainer = Color(0xFFFFEBEE),
    onPrimaryContainer = SeveRedDark,
    secondary = SeveRedLight,
    onSecondary = SeveWhite,
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF1C1B1F),
    surface = Color.White,
    onSurface = Color(0xFF1C1B1F),
    error = SeveRed,
    onError = SeveWhite
)

private val SeveDarkColorScheme = darkColorScheme(
    primary = SeveRed,
    onPrimary = SeveWhite,
    primaryContainer = SeveDarkGray,
    onPrimaryContainer = SeveWhite,
    secondary = SeveRedLight,
    onSecondary = SeveBlack,
    secondaryContainer = SeveMediumGray,
    onSecondaryContainer = SeveWhite,
    tertiary = SeveRedDark,
    onTertiary = SeveWhite,
    background = SeveBlack,
    onBackground = SeveWhite,
    surface = SeveDarkGray,
    onSurface = SeveWhite,
    surfaceVariant = SeveMediumGray,
    onSurfaceVariant = Color(0xFFCCCCCC),
    outline = SeveLightGray,
    error = SeveRedLight,
    onError = SeveBlack,
    errorContainer = SeveRedDark,
    onErrorContainer = SeveWhite
)

@Composable
fun SeveTheme(
    darkTheme: Boolean = true, // Always use dark theme
    content: @Composable () -> Unit
) {
    val colorScheme = SeveDarkColorScheme // Always use our custom dark theme
    
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
