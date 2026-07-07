package com.example.petu.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = PetuLavender,
    onPrimary = PetuInk,
    secondary = AppIconPurplePrimary,
    tertiary = AppIconPurpleTertiary,
    background = Color(0xFF1E1B23),
    surface = Color(0xFF1E1B23),
    onBackground = Color(0xFFEAE6EF),
    onSurface = Color(0xFFEAE6EF),
)

private val LightColorScheme = lightColorScheme(
    primary = PetuLavenderDeep,
    onPrimary = Color.White,
    secondary = PetuInk,
    onSecondary = PetuCream,
    tertiary = NutritionOnContainer,
    background = PetuCream,
    surface = PetuCream,
    onBackground = PetuInk,
    onSurface = PetuInk,
    surfaceVariant = PetuCreamDeep,
    onSurfaceVariant = PetuInkMuted,
)

@Composable
fun PetuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
