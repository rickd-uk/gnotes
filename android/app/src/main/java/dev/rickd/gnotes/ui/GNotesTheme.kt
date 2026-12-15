package dev.rickd.gnotes.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Website paper, ink, green accent and borders; native controls retain Android sizing.
private val LightColors = lightColorScheme(
    primary = Color(0xFF315B4C), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDEBE0), onPrimaryContainer = Color(0xFF1E4133),
    secondary = Color(0xFF657168), secondaryContainer = Color(0xFFE8ECE3),
    onSecondaryContainer = Color(0xFF344D3C),
    background = Color(0xFFF7F5EF), surface = Color(0xFFF7F5EF),
    surfaceContainerLowest = Color(0xFFFFFEFA), surfaceContainerLow = Color(0xFFF0EEE6),
    surfaceContainer = Color(0xFFECEAE2), surfaceContainerHigh = Color(0xFFE5E4DB),
    surfaceContainerHighest = Color(0xFFDEDED4),
    onBackground = Color(0xFF242D27), onSurface = Color(0xFF242D27), onSurfaceVariant = Color(0xFF626A60),
    surfaceVariant = Color(0xFFEAE9DF), outline = Color(0xFF7C8275), outlineVariant = Color(0xFFDADDD0),
    error = Color(0xFF9B3C32),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFA8D4B5), onPrimary = Color(0xFF153C29),
    primaryContainer = Color(0xFF2D4D3B), onPrimaryContainer = Color(0xFFD4EDDA),
    secondary = Color(0xFFBACCB7), secondaryContainer = Color(0xFF344438),
    onSecondaryContainer = Color(0xFFDCE8D5),
    background = Color(0xFF151B17), surface = Color(0xFF151B17),
    surfaceContainerLowest = Color(0xFF111612), surfaceContainerLow = Color(0xFF1E2520),
    surfaceContainer = Color(0xFF242C25), surfaceContainerHigh = Color(0xFF2E362E),
    surfaceContainerHighest = Color(0xFF384138),
    onBackground = Color(0xFFE2E8DD), onSurface = Color(0xFFE2E8DD),
    onSurfaceVariant = Color(0xFFBFC8B9), surfaceVariant = Color(0xFF364035),
    outline = Color(0xFF899680), outlineVariant = Color(0xFF3E4B3E),
)
private val GNotesTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Serif, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 23.sp, lineHeight = 29.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 27.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
)
@Composable
fun GNotesTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = GNotesTypography,
        shapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)),
        content = content)
}
