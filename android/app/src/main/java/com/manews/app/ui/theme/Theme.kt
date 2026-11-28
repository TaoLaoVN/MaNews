package com.manews.app.ui.theme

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

private val LightColorScheme = lightColorScheme(
    primary = AmberTerminal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF7C2D12),
    secondary = RedPrimary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4E6),
    onSecondaryContainer = Color(0xFF9F1239),
    background = SlateBackground,
    onBackground = TextPrimary,
    surface = SlateCard,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = TextSecondaryLight,
    outline = SlateBorder,
    outlineVariant = Color(0xFFCBD5E1),
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFF8FAFC),
    inversePrimary = AmberTerminalDark
)

private val DarkColorScheme = darkColorScheme(
    primary = AmberTerminalDark,
    onPrimary = Color(0xFF1F1300),
    primaryContainer = Color(0xFF3A2208),
    onPrimaryContainer = Color(0xFFFFD8A8),
    secondary = RedPrimaryDark,
    onSecondary = Color(0xFF2B0A0C),
    secondaryContainer = Color(0xFF4C0519),
    onSecondaryContainer = Color(0xFFFFCDD2),
    background = SlateBackgroundDark,
    onBackground = TextPrimaryDark,
    surface = SlateCardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateSurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = SlateBorderDark,
    outlineVariant = SlateBorderHighlightDark,
    inverseSurface = Color(0xFF2A2D33),
    inverseOnSurface = Color(0xFFF8FAFC),
    inversePrimary = AmberTerminal
)

@Composable
fun MaNewsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Keep false to preserve bespoke Sharp Tech & Finance Pro branding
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
