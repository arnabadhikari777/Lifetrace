package com.lifetrace.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    secondary = Color(0xFF22C55E),
    background = Color(0xFF0F1419),
    surface = Color(0xFF1A2332),
    onPrimary = Color.White,
    onBackground = Color(0xFFE7ECF3),
    onSurface = Color(0xFFE7ECF3)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    secondary = Color(0xFF16A34A),
    background = Color(0xFFF8FAFC),
    surface = Color.White
)

@Composable
fun LifeTraceTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
