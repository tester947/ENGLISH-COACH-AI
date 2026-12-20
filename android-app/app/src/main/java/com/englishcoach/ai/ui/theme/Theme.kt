package com.englishcoach.ai.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density

val DeepBlue = Color(0xFF0D2C6C)
val BrightBlue = Color(0xFF2F6BFF)
val Success = Color(0xFF1E9E5A)
val Warning = Color(0xFFE59E0B)
val ErrorRed = Color(0xFFD93B3B)
val Background = Color(0xFFF5F7FB)
val PremiumGold = Color(0xFFF2B705)

private val colors = lightColorScheme(
    primary = BrightBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = DeepBlue,
    secondary = DeepBlue,
    onSecondary = Color.White,
    tertiary = Success,
    background = Background,
    surface = Color.White,
    surfaceVariant = Color(0xFFEEF1F7),
    error = ErrorRed,
)

@Composable
fun EnglishCoachTheme(textScale: Float = 1f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * textScale)) {
        MaterialTheme(colorScheme = colors, typography = Typography(), content = content)
    }
}
