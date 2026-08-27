package com.davidkirsch.snapreturn.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Modern Teal Color Palette based on dashboard design
val TealPrimary = Color(0xFF23767E)
val TealSecondary = Color(0xFF339DA5)
val TealBackground = Color(0xFF287983)
val TealSurface = Color(0x99BDE0E2)

val TextDarkPrimary = Color(0xFF0F171B)
val TextMutedSecondary = Color(0xFF5A6E75)
val FreeItem = Color(0xFF0E68A4)


private val DarkColorScheme = darkColorScheme(
    primary = DarkAccentTeal,
    secondary = DarkMutedTeal,
    background = DarkBackgroundMain,
    surface = DarkSurfaceCard,
    onPrimary = Color.Black,
    onSecondary = Color.Black,
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkMutedTeal,
    onSecondaryFixedVariant = FreeItem
)

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    secondary = TealSecondary,
    background = LightCanvas,
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = TextDarkPrimary,
    onSurface = TextDarkPrimary,
    onSurfaceVariant = TextMutedSecondary,
    onSecondaryFixedVariant = FreeItem
)

@Composable
fun SnapReturnTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // Set status bar transparent so the top background gradient bleeds through seamlessly
            window.statusBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}