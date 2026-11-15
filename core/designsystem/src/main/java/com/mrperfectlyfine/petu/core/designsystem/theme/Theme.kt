package com.mrperfectlyfine.petu.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = PetuCream,
        surfaceContainer = PetuCream,
        surfaceContainerHigh = PetuCreamDeep,
        surfaceContainerHighest = PetuCreamDeep,
        onBackground = PetuInk,
        onSurface = PetuInk,
        surfaceVariant = PetuCreamDeep,
        onSurfaceVariant = PetuInkMuted,
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Shapes(small = RoundedCornerShape(16.dp)),
        content = content
    )
}
