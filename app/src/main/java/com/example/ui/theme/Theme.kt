package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = ElectricCoral,
    onPrimary = Color.White,
    primaryContainer = ElectricCoralDark,
    onPrimaryContainer = ElectricCoralLight,
    secondary = LuminousCyan,
    onSecondary = StudioVoid,
    secondaryContainer = LuminousCyanContainer,
    onSecondaryContainer = LuminousCyan,
    tertiary = VividAmber,
    onTertiary = StudioVoid,
    tertiaryContainer = VividAmberContainer,
    onTertiaryContainer = VividAmber,
    background = StudioVoid,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = StudioVoid,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ElectricCoralLight,
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AutoEditToolTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content,
    )
}
