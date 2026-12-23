package com.example.ui.liquid

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurfaceHigh
import kotlin.math.abs
import kotlin.math.hypot

/** A Glisse-style action: clear glass normally, or a filled accent button for the primary action. */
@Composable
fun LiquidGlassBottomButton(
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    label: String? = null,
    contentDescription: String = label.orEmpty(),
    isPrimary: Boolean = false,
    isLoading: Boolean = false,
    enabled: Boolean = true
) {
    val compactHeight = LocalConfiguration.current.screenHeightDp < 450
    val densityUnit = LocalDensity.current.density
    var buttonSize by remember { mutableStateOf(IntSize(56, 56)) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var pressStart by remember { mutableStateOf(Offset.Unspecified) }
    var pressCurrent by remember { mutableStateOf(Offset.Unspecified) }
    var pressPosition by remember { mutableStateOf(Offset.Unspecified) }

    val longestSidePx = maxOf(buttonSize.width, buttonSize.height).coerceAtLeast(1).toFloat()
    val baseScale = if (pressed && enabled) 1f + 15f * densityUnit / longestSidePx else 1f
    var targetScaleX = baseScale
    var targetScaleY = baseScale
    var targetTranslationX = 0f
    var targetTranslationY = 0f
    if (pressed && enabled && pressStart != Offset.Unspecified && pressCurrent != Offset.Unspecified) {
        val width = buttonSize.width.coerceAtLeast(1).toFloat()
        val height = buttonSize.height.coerceAtLeast(1).toFloat()
        val aspect = width / height
        val dx = (pressCurrent.x - pressStart.x) / aspect
        val dy = pressCurrent.y - pressStart.y
        val length = hypot(dx, dy)
        if (length > 0.01f) {
            val nx = dx / length
            val ny = dy / length
            val rubber = 1f - 1f / (1f + length / height / (5f * aspect))
            val stretch = 1f + (6f * densityUnit / height) * rubber * abs(abs(nx) - abs(ny))
            val horizontal = abs(nx) > abs(ny)
            targetScaleX = baseScale * if (horizontal) stretch else 1f / stretch
            targetScaleY = baseScale * if (horizontal) 1f / stretch else stretch
            targetTranslationX = nx * 8f * densityUnit * rubber
            targetTranslationY = ny * 8f * densityUnit * rubber
        }
    }

    // Glisse's spring damping values divided by 2√stiffness, Compose's damping-ratio form.
    val pressSpec = spring<Float>(dampingRatio = 0.602f, stiffness = 515f)
    val releaseSpec = spring<Float>(dampingRatio = 0.373f, stiffness = 250f)
    val motionSpec = if (pressed) pressSpec else releaseSpec
    val motionScaleX by animateFloatAsState(targetScaleX, animationSpec = motionSpec, label = "liquid_bottom_btn_scale_x")
    val motionScaleY by animateFloatAsState(targetScaleY, animationSpec = motionSpec, label = "liquid_bottom_btn_scale_y")
    val motionTranslationX by animateFloatAsState(targetTranslationX, animationSpec = motionSpec, label = "liquid_bottom_btn_x")
    val motionTranslationY by animateFloatAsState(targetTranslationY, animationSpec = motionSpec, label = "liquid_bottom_btn_y")

    LaunchedEffect(pressed) {
        if (!pressed) {
            pressStart = Offset.Unspecified
            pressCurrent = Offset.Unspecified
        }
    }

    val contentColor = when {
        !enabled -> TextSecondary
        isPrimary -> WatchBlack
        else -> TextPrimary
    }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = if (compactHeight) 7.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = contentColor,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (label == null) contentDescription else null,
                    tint = contentColor,
                    modifier = Modifier.size(21.dp)
                )
            }
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    style = if (isPrimary) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                    fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (icon != null || isLoading) Modifier.padding(start = 5.dp) else Modifier
                )
            }
        }
    }

    val buttonShape = RoundedCornerShape(24.dp)
    val sharedModifier = modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = if (compactHeight) 48.dp else 56.dp)
        .onSizeChanged { buttonSize = it }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.pressed } ?: event.changes.firstOrNull() ?: continue
                    if (change.pressed) {
                        if (pressStart == Offset.Unspecified) pressStart = change.position
                        pressCurrent = change.position
                        pressPosition = change.position
                    }
                }
            }
        }
        .graphicsLayer {
            scaleX = motionScaleX
            scaleY = motionScaleY
            translationX = motionTranslationX
            translationY = motionTranslationY
        }
        .clip(buttonShape)
        .drawWithContent {
            drawContent()
            if (pressed && enabled) {
                val glowCenter = if (pressPosition == Offset.Unspecified) center else pressPosition
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.035f), Color.White.copy(alpha = 0.025f), Color.Transparent),
                        center = glowCenter,
                        radius = 240f * densityUnit
                    )
                )
            }
        }
        .testTag(testTag)
        .clickable(
            enabled = enabled && !isLoading,
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = onClick
        )

    if (isPrimary) {
        Surface(
            modifier = sharedModifier,
            shape = buttonShape,
            color = when {
                !enabled -> WatchSurfaceHigh.copy(alpha = 0.65f)
                pressed -> Color(0xFF43C1D2)
                else -> CyanPulse
            }
        ) {
            content()
        }
    } else {
        // Nested actions stay almost clear, like Glisse tab items: the parent
        // bar supplies the expensive refraction instead of rendering three panes.
        Surface(
            modifier = sharedModifier,
            shape = buttonShape,
            color = when {
                !enabled -> WatchSurfaceHigh.copy(alpha = 0.65f)
                pressed -> Color(150f / 255f, 150f / 255f, 150f / 255f, 0.4f)
                else -> Color.White.copy(alpha = 0.045f)
            },
            border = androidx.compose.foundation.BorderStroke(0.7.dp, Color.White.copy(alpha = 0.06f))
        ) {
            content()
        }
    }
}
