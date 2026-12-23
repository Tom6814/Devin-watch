package com.example.ui.liquid

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurfaceHigh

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
    var longestSidePx by remember { mutableStateOf(56f * densityUnit) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressSpec = spring<Float>(dampingRatio = 0.55f, stiffness = 515f)
    val releaseSpec = spring<Float>(dampingRatio = 0.38f, stiffness = 250f)
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f + 15f * densityUnit / longestSidePx else 1f,
        animationSpec = if (pressed) pressSpec else releaseSpec,
        label = "liquid_bottom_btn_scale"
    )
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

    val sharedModifier = modifier
        .minimumInteractiveComponentSize()
        .heightIn(min = if (compactHeight) 48.dp else 56.dp)
        .onSizeChanged { longestSidePx = maxOf(it.width, it.height).toFloat().coerceAtLeast(1f) }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .testTag(testTag)

    if (isPrimary) {
        Surface(
            modifier = sharedModifier
                .clip(RoundedCornerShape(24.dp))
                .clickable(
                    enabled = enabled && !isLoading,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                ),
            shape = RoundedCornerShape(24.dp),
            color = if (enabled) CyanPulse else WatchSurfaceHigh.copy(alpha = 0.65f)
        ) {
            content()
        }
    } else {
        // Nested actions stay almost clear, like Glisse tab items: the parent
        // bar supplies the expensive refraction instead of rendering three panes.
        Surface(
            modifier = sharedModifier
                .clip(RoundedCornerShape(24.dp))
                .clickable(
                    enabled = enabled && !isLoading,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                ),
            shape = RoundedCornerShape(24.dp),
            color = if (enabled) {
                Color.White.copy(alpha = 0.045f)
            } else {
                WatchSurfaceHigh.copy(alpha = 0.65f)
            },
            border = androidx.compose.foundation.BorderStroke(0.7.dp, Color.White.copy(alpha = 0.06f))
        ) {
            content()
        }
    }
}
