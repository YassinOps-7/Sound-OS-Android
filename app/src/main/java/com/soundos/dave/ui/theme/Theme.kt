package com.soundos.dave.ui.theme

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
    primary = Color(0xFF6EA8FF),
    secondary = Color(0xFF7FE3FF),
    tertiary = Color(0xFF34C759),
    background = Color(0xFF0B1020),
    surface = Color(0xFF121A2E),
    onPrimary = Color(0xFF081426),
    onBackground = Color(0xFFE6ECF8),
    onSurface = Color(0xFFE6ECF8)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2B6CB0),
    secondary = Color(0xFF0891B2),
    tertiary = Color(0xFF16A34A),
    background = Color(0xFFF6F8FC),
    surface = Color(0xFFFFFFFF),
    onPrimary = Color.White,
    onBackground = Color(0xFF1B202C),
    onSurface = Color(0xFF1B202C)
)

@Composable
fun SoundOSDaveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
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
        content = content
    )
}
