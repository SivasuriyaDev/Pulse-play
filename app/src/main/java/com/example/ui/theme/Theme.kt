package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = YtRed,
    onPrimary = Color.White,
    primaryContainer = YtRedContainer,
    onPrimaryContainer = YtRedOnContainer,
    secondary = YtBlue,
    onSecondary = Color(0xFF041A2C),
    secondaryContainer = YtBlueContainer,
    onSecondaryContainer = YtBlueOnContainer,
    tertiary = YtMint,
    onTertiary = Color(0xFF04200A),
    tertiaryContainer = YtMintContainer,
    onTertiaryContainer = YtMintOnContainer,
    background = YtDarkBg,
    onBackground = YtDarkTextPrimary,
    surface = YtDarkSurface,
    onSurface = YtDarkTextPrimary,
    surfaceVariant = YtDarkSurfaceContainer,
    onSurfaceVariant = YtDarkTextSecondary,
    surfaceContainerLowest = YtDarkBg,
    surfaceContainerLow = YtDarkSurfaceLow,
    surfaceContainer = YtDarkSurfaceContainer,
    surfaceContainerHigh = YtDarkSurfaceHigh,
    surfaceContainerHighest = YtDarkSurfaceHighest,
    outline = YtDarkOutline,
    outlineVariant = YtDarkOutlineVariant,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0808),
)

private val LightColorScheme = lightColorScheme(
    primary = YtRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5E5),
    onPrimaryContainer = Color(0xFF4A0000),
    secondary = YtBlueLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDEF1FF),
    onSecondaryContainer = Color(0xFF002752),
    tertiary = YtMintLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD5F5DA),
    onTertiaryContainer = Color(0xFF04300C),
    background = YtLightBg,
    onBackground = YtLightTextPrimary,
    surface = YtLightSurface,
    onSurface = YtLightTextPrimary,
    surfaceVariant = YtLightSurfaceContainer,
    onSurfaceVariant = YtLightTextSecondary,
    surfaceContainerLowest = YtLightBg,
    surfaceContainerLow = Color(0xFFF9F9F9),
    surfaceContainer = YtLightSurfaceContainer,
    surfaceContainerHigh = YtLightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD6D6D6),
    outline = YtLightOutline,
    outlineVariant = YtLightOutlineVariant,
)

val PulsePlayShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PulsePlayTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PulsePlayTypography,
        shapes = PulsePlayShapes,
        content = content,
    )
}
