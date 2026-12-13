package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val UltronDarkColorScheme = darkColorScheme(
    primary = MatrixEmerald,
    onPrimary = MatrixVoid,
    primaryContainer = MatrixGlassElevated,
    onPrimaryContainer = MatrixEmerald,
    secondary = CyberCyan,
    onSecondary = MatrixVoid,
    secondaryContainer = MatrixDeepBg,
    onSecondaryContainer = CyberCyan,
    tertiary = ReactorAmber,
    onTertiary = MatrixVoid,
    background = MatrixVoid,
    onBackground = TextPrimary,
    surface = MatrixDeepBg,
    onSurface = TextPrimary,
    surfaceVariant = MatrixGlassSurface,
    onSurfaceVariant = TextSecondary,
    outline = MatrixCardBorder,
    error = AlertCrimson,
    onError = TextPrimary
)

val UltronShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp)
)

@Composable
fun UltronTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UltronDarkColorScheme,
        typography = UltronTypography,
        shapes = UltronShapes,
        content = content
    )
}
