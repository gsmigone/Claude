package com.unanimo.party.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Purple = Color(0xFF7C4DFF)
private val PurpleDark = Color(0xFF4527A0)
private val Lime = Color(0xFFCDDC39)
private val Coral = Color(0xFFFF6E6E)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB39DFF),
    onPrimary = Color(0xFF25105E),
    primaryContainer = PurpleDark,
    onPrimaryContainer = Color(0xFFEDE7FF),
    secondary = Lime,
    onSecondary = Color(0xFF23260A),
    secondaryContainer = Color(0xFF3A3F12),
    onSecondaryContainer = Color(0xFFE8EDB2),
    tertiary = Coral,
    background = Color(0xFF12101A),
    onBackground = Color(0xFFEDE9F5),
    surface = Color(0xFF1B1826),
    onSurface = Color(0xFFEDE9F5),
    surfaceVariant = Color(0xFF2A2638),
    onSurfaceVariant = Color(0xFFC9C2DC),
    error = Color(0xFFFF8A80)
)

private val LightColors = lightColorScheme(
    primary = Purple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7DEFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF6B7A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F08A),
    onSecondaryContainer = Color(0xFF1E2400),
    tertiary = Color(0xFFC0392B),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1826),
    surface = Color.White,
    onSurface = Color(0xFF1B1826),
    surfaceVariant = Color(0xFFEDE7F6),
    onSurfaceVariant = Color(0xFF4A4458)
)

@Composable
fun UnanimoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
