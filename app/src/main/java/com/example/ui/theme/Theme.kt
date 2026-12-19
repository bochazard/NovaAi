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

// Crisp technical geometry — distinct from soft chatbot pills
val NovaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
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
