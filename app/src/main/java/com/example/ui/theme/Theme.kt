package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaVioletPrimary,
    onPrimary = NovaOnViolet,
    primaryContainer = NovaVioletDeep,
    onPrimaryContainer = NovaTextPrimary,
    secondary = NovaCyanAccent,
    onSecondary = NovaObsidian,
    secondaryContainer = NovaCyanContainer,
    onSecondaryContainer = NovaTextPrimary,
    tertiary = NovaEmerald,
    onTertiary = NovaObsidian,
    background = NovaAbyss,
    onBackground = NovaTextPrimary,
    surface = NovaAbyss,
    onSurface = NovaTextPrimary,
    surfaceVariant = NovaSurface,
    onSurfaceVariant = NovaTextSecondary,
    surfaceContainerLowest = NovaObsidian,
    surfaceContainerLow = NovaAbyss,
    surfaceContainer = NovaSurface,
    surfaceContainerHigh = NovaSurfaceElevated,
    surfaceContainerHighest = NovaSurfaceBright,
    outline = NovaOutline,
    outlineVariant = NovaOutlineSubtle,
    error = NovaRoseError,
    onError = NovaObsidian,
    errorContainer = NovaRoseContainer,
    onErrorContainer = NovaTextPrimary,
)

// Soft, approachable geometry matching ChatGPT and Claude
val NovaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NovaAiTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = NovaDarkColorScheme,
        typography = NovaTypography,
        shapes = NovaShapes,
        content = content,
    )
}
