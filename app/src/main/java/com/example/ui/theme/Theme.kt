package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = SignalEmerald,
    onPrimary = Color.White,
    primaryContainer = SignalEmeraldContainer,
    onPrimaryContainer = OnSignalEmeraldContainer,
    secondary = SlateIndigo,
    onSecondary = Color.White,
    secondaryContainer = SlateIndigoContainer,
    onSecondaryContainer = OnSlateIndigoContainer,
    tertiary = SignalAmber,
    onTertiary = Color.White,
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = OnSignalAmberContainer,
    error = SignalError,
    onError = Color.White,
    errorContainer = SignalErrorContainer,
    onErrorContainer = OnSignalErrorContainer,
    background = CanvasLight,
    onBackground = InkLight,
    surface = SurfaceLight,
    onSurface = InkLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkMutedLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = HairlineLight,
    outlineVariant = HairlineLight.copy(alpha = 0.6f)
)

private val DarkColorScheme = darkColorScheme(
    primary = SignalEmeraldDark,
    onPrimary = OnSignalEmeraldDark,
    primaryContainer = SignalEmeraldContainerDark,
    onPrimaryContainer = OnSignalEmeraldContainerDark,
    secondary = SlateIndigoDark,
    onSecondary = OnSlateIndigoDark,
    secondaryContainer = SlateIndigoContainerDark,
    onSecondaryContainer = OnSlateIndigoContainerDark,
    tertiary = SignalAmberDark,
    onTertiary = OnSignalAmberDark,
    tertiaryContainer = SignalAmberContainerDark,
    onTertiaryContainer = OnSignalAmberContainerDark,
    error = SignalErrorDark,
    onError = OnSignalErrorDark,
    errorContainer = SignalErrorContainerDark,
    onErrorContainer = OnSignalErrorContainerDark,
    background = CanvasDark,
    onBackground = InkDark,
    surface = SurfaceDark,
    onSurface = InkDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLowest = CanvasDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    outline = HairlineDark,
    outlineVariant = HairlineDark.copy(alpha = 0.6f)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SmsAiAssistantTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
