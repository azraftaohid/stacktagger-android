package me.azraftaohid.stacktagger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = SafetyAmber,
    onPrimary = Color(0xFF111418),
    primaryContainer = Color(0xFF3E2216),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = PrecisionCyan,
    onSecondary = Color(0xFF002023),
    secondaryContainer = Color(0xFF003B40),
    onSecondaryContainer = Color(0xFFA6F5FF),
    tertiary = Color(0xFF10B981),
    onTertiary = Color(0xFF002114),
    background = StudioCharcoal,
    onBackground = Color(0xFFECEFF4),
    surface = StudioSurface,
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = Color(0xFFB0B8C4),
    outline = Color(0xFF3E4756),
    error = Color(0xFFEF4444),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = SafetyAmberDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF),
    onPrimaryContainer = Color(0xFF380D00),
    secondary = PrecisionCyanDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC2F7FF),
    onSecondaryContainer = Color(0xFF001F23),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = Color(0xFF14181F),
    surface = DaylightSurface,
    onSurface = Color(0xFF14181F),
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = Color(0xFF4A5362),
    outline = Color(0xFFC5CCD8),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StackTaggerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    StackTaggerTheme(darkTheme = darkTheme, content = content)
}
