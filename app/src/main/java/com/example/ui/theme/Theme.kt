package com.example.ui.theme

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

// BITS Vizag masthead navy, action blue and warm gold.
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1556CF), onPrimary = Color.White,
    primaryContainer = Color(0xFFE7F0FF), onPrimaryContainer = Color(0xFF0A3E98),
    secondary = Color(0xFF0A2E5C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6EEFA), onSecondaryContainer = Color(0xFF0A2E5C),
    tertiary = Color(0xFF006954), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDDF7ED), onTertiaryContainer = Color(0xFF00634F),
    background = Color(0xFFF3F6FB), onBackground = Color(0xFF102B4F),
    surface = Color.White, onSurface = Color(0xFF102B4F),
    surfaceVariant = Color(0xFFEDF2FA), onSurfaceVariant = Color(0xFF50647E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF1F5FB), surfaceContainerHigh = Color(0xFFE8EFF9),
    surfaceContainerHighest = Color(0xFFE1EAF7),
    outline = Color(0xFF70839D), outlineVariant = Color(0xFFDBE4F1),
    error = Color(0xFFB22938), errorContainer = Color(0xFFFFEAEC), onErrorContainer = Color(0xFF821827)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA7C7FF), onPrimary = Color(0xFF072A58),
    primaryContainer = Color(0xFF193C6E), onPrimaryContainer = Color(0xFFD9E9FF),
    secondary = Color(0xFFBDD5FF), onSecondary = Color(0xFF082440),
    secondaryContainer = Color(0xFF263C59), onSecondaryContainer = Color(0xFFD9E9FF),
    tertiary = Color(0xFF7DE2C9), onTertiary = Color(0xFF00372D),
    tertiaryContainer = Color(0xFF103E39), onTertiaryContainer = Color(0xFF9DECD6),
    background = Color(0xFF081323), onBackground = Color(0xFFE8F1FF),
    surface = Color(0xFF112239), onSurface = Color(0xFFE8F1FF),
    surfaceVariant = Color(0xFF1C314B), onSurfaceVariant = Color(0xFFB2C4DC),
    surfaceContainerLowest = Color(0xFF0B192C), surfaceContainerLow = Color(0xFF112239),
    surfaceContainer = Color(0xFF172A43), surfaceContainerHigh = Color(0xFF203753),
    surfaceContainerHighest = Color(0xFF2A4362),
    outline = Color(0xFF869DB9), outlineVariant = Color(0xFF2C435F),
    error = Color(0xFFFFB3B9), errorContainer = Color(0xFF501E29), onErrorContainer = Color(0xFFFFDADD)
)

@Composable
fun StudentPortalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Keep branded Deep Indigo identity by default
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
