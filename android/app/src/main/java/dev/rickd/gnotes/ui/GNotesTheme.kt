package dev.rickd.gnotes.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Website paper, ink, green accent and borders; native controls retain Android sizing.
private val LightColors = lightColorScheme(
    primary = Color(0xFF315B4C), onPrimary = Color.White,
    secondary = Color(0xFF52645D), background = Color(0xFFF4F1EA), surface = Color(0xFFF4F1EA),
    onBackground = Color(0xFF24231F), onSurface = Color(0xFF24231F),
    surfaceVariant = Color(0xFFEAE5DB), outline = Color(0xFF767269), outlineVariant = Color(0xFFD8D2C6),
    error = Color(0xFF9B3C32),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFA1D4BC), secondary = Color(0xFFB5CCC0),
    background = Color(0xFF171C19), surface = Color(0xFF171C19),
)
@Composable
fun GNotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
