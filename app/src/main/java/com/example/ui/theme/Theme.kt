package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object ExpressiveMotion {
    val SpatialDp = spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val SpatialFloat = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val EffectsColor = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

val ExpressiveWatchShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val WatchExpressiveDarkScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = WatchBlack,
    primaryContainer = CyanMuted,
    onPrimaryContainer = CyanOnContainer,
    secondary = EmeraldMint,
    onSecondary = WatchBlack,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldOnContainer,
    tertiary = AmberSignal,
    onTertiary = WatchBlack,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    error = CoralAlert,
    onError = WatchBlack,
    errorContainer = CoralContainer,
    onErrorContainer = CoralOnContainer,
    background = WatchBlack,
    onBackground = TextPrimary,
    surface = WatchSurface,
    onSurface = TextPrimary,
    surfaceVariant = WatchSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = WatchBlack,
    surfaceContainerLow = WatchSurfaceLow,
    surfaceContainer = WatchSurface,
    surfaceContainerHigh = WatchSurfaceHigh,
    surfaceContainerHighest = WatchSurfaceHighest,
    outline = WatchBorderSubtle,
    outlineVariant = WatchBorderSubtle
)

@Composable
fun DevinWatchTheme(
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val typography = remember(fontScale) { buildWatchTypography(fontScale) }
    MaterialTheme(
        colorScheme = WatchExpressiveDarkScheme,
        typography = typography,
        shapes = ExpressiveWatchShapes,
        content = content
    )
}
