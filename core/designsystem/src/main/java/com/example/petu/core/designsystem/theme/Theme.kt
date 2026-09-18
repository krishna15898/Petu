package com.example.petu.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Petu is light-only by design (no dark theme) - only the accent colour is user-adjustable. */
@Composable
fun PetuTheme(
    accentColor: AccentColor = AccentColor.LILAC,
    content: @Composable () -> Unit
) {
    val colorScheme = lightColorScheme(
        primary = accentColor.primary,
        onPrimary = Color.White,
        primaryContainer = accentColor.container,
        onPrimaryContainer = accentColor.onContainer,
        secondary = accentColor.primary,
        onSecondary = Color.White,
        secondaryContainer = accentColor.container,
        onSecondaryContainer = accentColor.onContainer,
        tertiary = accentColor.primary,
        onTertiary = Color.White,
        tertiaryContainer = accentColor.container,
        onTertiaryContainer = accentColor.onContainer,
        background = PetuCream,
        surface = PetuCream,
        onBackground = PetuInk,
        onSurface = PetuInk,
        surfaceVariant = PetuCreamDeep,
        onSurfaceVariant = PetuInkMuted,
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
