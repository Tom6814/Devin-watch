/*
 * Liquid-glass optics adapted from Glisse (https://github.com/0kzh/glisse),
 * Copyright (c) 2026 Kelvin Zhang. MIT license: licenses/GLISSE-MIT.txt.
 */
package com.example.ui.liquid

import android.os.Build
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Which of Apple's glass materials is drawn. */
enum class LiquidGlassVariant {
    Control,
    Regular,
    Clear
}

/** Physical optical settings, matching Glisse's defaults unless overridden. */
data class LiquidGlassTuning(
    val blur: Dp? = null,
    val strength: Float = 2f,
    val dispersion: Float = 0.6f,
    val depthFraction: Float = 0.3f,
    val maxDepth: Dp = 36.dp,
    val zoom: Float = 1f,
    val saturation: Float? = null,
    val gain: Float? = null,
    val rim: Float? = null
)

private data class LiquidGlassPixels(
    val blur: Float,
    val strength: Float,
    val dispersion: Float,
    val depthFraction: Float,
    val maxDepth: Float,
    val zoom: Float,
    val saturation: Float,
    val gain: Float,
    val rim: Float,
    val tintRed: Float,
    val tintGreen: Float,
    val tintBlue: Float,
    val tintAlpha: Float,
    val radius: Float,
    val exponent: Float
)

/** A superellipse-cornered shape; exponent 2 is round, 4 is the squircle-like Apple contour. */
class SuperellipseShape(
    private val radius: Dp,
    private val exponent: Float = 4f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cornerRadius = with(density) { radius.toPx() }.coerceIn(0f, min(size.width, size.height) / 2f)
        if (cornerRadius <= 0f) return Outline.Rectangle(Rect(Offset.Zero, size))
        val path = Path()
        if (exponent == 2f) {
            path.addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    rect = Rect(Offset.Zero, size),
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius)
                )
            )
            return Outline.Generic(path)
        }

        val corners = arrayOf(
            floatArrayOf(size.width - cornerRadius, cornerRadius, 1f, -1f),
            floatArrayOf(size.width - cornerRadius, size.height - cornerRadius, 1f, 1f),
            floatArrayOf(cornerRadius, size.height - cornerRadius, -1f, 1f),
            floatArrayOf(cornerRadius, cornerRadius, -1f, -1f)
        )
        corners.forEachIndexed { corner, values ->
            val cx = values[0]
            val cy = values[1]
            val across = values[2]
            val down = values[3]
            for (step in 0..32) {
                val angle = ((if (corner % 2 == 1) step else 32 - step) / 32f) * (Math.PI / 2f)
                val u = cos(angle).toFloat().pow(2f / exponent)
                val v = sin(angle).toFloat().pow(2f / exponent)
                val x = cx + across * cornerRadius * u
                val y = cy + down * cornerRadius * v
                if (corner == 0 && step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** Shared state between a captured composable backdrop and the glass surfaces over it. */
class LiquidGlassController {
    var snapshot by mutableStateOf<ImageBitmap?>(null)
        internal set
    var backdropPosition by mutableStateOf(Offset.Zero)
        internal set
    var backdropSize by mutableStateOf(IntSize.Zero)
        internal set

    internal val captureRequests = MutableStateFlow(0L)

    internal fun requestCapture() {
        captureRequests.value = captureRequests.value + 1L
    }

    internal fun updateLayout(position: Offset, size: IntSize) {
        backdropPosition = position
        backdropSize = size
    }

    internal fun updateSnapshot(bitmap: ImageBitmap) {
        snapshot = bitmap
    }
}

@Composable
fun rememberLiquidGlassController(): LiquidGlassController = remember { LiquidGlassController() }

/**
 * Marks this composable as the refracted backdrop. Its current pixels are captured through a
 * Compose graphics layer and reused by every [LiquidGlass] bound to the same controller.
 */
@Composable
fun Modifier.liquidGlassBackdrop(
    controller: LiquidGlassController,
    maxCaptureFps: Int = 10
): Modifier {
    val graphicsLayer = rememberGraphicsLayer()
    LaunchedEffect(controller, graphicsLayer, maxCaptureFps) {
        var capturedVersion = 0L
        var lastCaptureNanos = 0L
        while (isActive) {
            val version = controller.captureRequests.first { it > capturedVersion }
            capturedVersion = version
            val minInterval = 1_000L / maxCaptureFps.coerceAtLeast(1)
            val elapsed = (System.nanoTime() - lastCaptureNanos) / 1_000_000L
            if (elapsed < minInterval) delay(minInterval - elapsed)
            try {
                val bitmap = graphicsLayer.toImageBitmap()
                controller.updateSnapshot(bitmap)
                lastCaptureNanos = System.nanoTime()
            } catch (_: RuntimeException) {
                // Some devices briefly fail hardware readback while the layer is being recreated.
                delay(100)
            }
        }
    }

    return this.then(
        Modifier
            .onGloballyPositioned { coordinates ->
                controller.updateLayout(coordinates.localToWindow(Offset.Zero), coordinates.size)
            }
            .drawWithContent {
                val captureScale = if (Build.VERSION.SDK_INT >= 34) 1f else 0.5f
                val captureSize = IntSize(
                    max(1, (size.width * captureScale).roundToInt()),
                    max(1, (size.height * captureScale).roundToInt())
                )
                graphicsLayer.record(
                    density = this,
                    layoutDirection = layoutDirection,
                    size = captureSize
                ) {
                    scale(captureScale, captureScale, pivot = Offset.Zero) {
                        this@drawWithContent.drawContent()
                    }
                }
                drawContent()
                controller.requestCapture()
            }
    )
}

/** Draws liquid glass over a [liquidGlassBackdrop]. Content is clipped to the same contour. */
@Composable
fun LiquidGlass(
    controller: LiquidGlassController,
    modifier: Modifier = Modifier,
    variant: LiquidGlassVariant = LiquidGlassVariant.Control,
    cornerRadius: Dp = 28.dp,
    cornerExponent: Float = 2f,
    tint: Color? = null,
    tuning: LiquidGlassTuning = LiquidGlassTuning(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    interactive: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val defaultTint = when (variant) {
        LiquidGlassVariant.Control -> if (darkTheme) {
            Color(110f / 255f, 110f / 255f, 110f / 255f, 0.35f)
        } else {
            Color(252f / 255f, 252f / 255f, 252f / 255f, 0.5f)
        }
        LiquidGlassVariant.Regular -> if (darkTheme) Color(40f / 255f, 40f / 255f, 40f / 255f, 0.62f) else Color(1f, 1f, 1f, 0.6f)
        LiquidGlassVariant.Clear -> if (darkTheme) Color(1f, 1f, 1f, 0.12f) else Color(1f, 1f, 1f, 0.14f)
    }
    val effectiveTint = tint ?: defaultTint
    val density = LocalDensity.current
    val effectiveBlur = tuning.blur ?: when (variant) {
        LiquidGlassVariant.Control -> 3.dp
        LiquidGlassVariant.Regular -> 16.dp
        LiquidGlassVariant.Clear -> 0.5.dp
    }
    val pixels = remember(effectiveTint, effectiveBlur, tuning, darkTheme, cornerRadius, cornerExponent, density) {
        LiquidGlassPixels(
            blur = with(density) { effectiveBlur.toPx() },
            strength = tuning.strength,
            dispersion = tuning.dispersion,
            depthFraction = tuning.depthFraction,
            maxDepth = with(density) { tuning.maxDepth.toPx() },
            zoom = tuning.zoom,
            saturation = tuning.saturation ?: if (variant == LiquidGlassVariant.Control) 1.7f else 1.5f,
            gain = tuning.gain ?: if (variant == LiquidGlassVariant.Control) 1.1f else 1f,
            rim = tuning.rim ?: when {
                variant == LiquidGlassVariant.Control && darkTheme -> 0.27f
                darkTheme -> 0.13f
                else -> 0.3f
            },
            tintRed = effectiveTint.red,
            tintGreen = effectiveTint.green,
            tintBlue = effectiveTint.blue,
            tintAlpha = effectiveTint.alpha,
            radius = with(density) { cornerRadius.toPx() },
            exponent = cornerExponent
        )
    }

    var sizePixels by remember { mutableStateOf(IntSize.Zero) }
    var glassPosition by remember { mutableStateOf(Offset.Zero) }
    var glassCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rendered by remember { mutableStateOf<ImageBitmap?>(null) }
    var gpuInput by remember { mutableStateOf<RuntimeLiquidGlassInput?>(null) }
    val snapshot = controller.snapshot
    val pressed by interactionSource.collectIsPressedAsState()
    var pressPosition by remember { mutableStateOf(Offset.Unspecified) }
    var pressStart by remember { mutableStateOf(Offset.Unspecified) }
    var pressCurrent by remember { mutableStateOf(Offset.Unspecified) }

    val longestSide = max(sizePixels.width, sizePixels.height).coerceAtLeast(1).toFloat()
    val unit = density.density
    val baseScale = if (interactive && pressed) 1f + 15f * unit / longestSide else 1f
    var targetScaleX = baseScale
    var targetScaleY = baseScale
    var targetTranslationX = 0f
    var targetTranslationY = 0f
    if (interactive && pressed && pressStart != Offset.Unspecified && pressCurrent != Offset.Unspecified) {
        val width = sizePixels.width.coerceAtLeast(1).toFloat()
        val height = sizePixels.height.coerceAtLeast(1).toFloat()
        val aspect = width / height
        val dx = (pressCurrent.x - pressStart.x) / aspect
        val dy = pressCurrent.y - pressStart.y
        val length = kotlin.math.hypot(dx, dy)
        if (length > 0.01f) {
            val nx = dx / length
            val ny = dy / length
            val rubber = 1f - 1f / (1f + length / height / (5f * aspect))
            val stretch = 1f + (6f * unit / height) * rubber * kotlin.math.abs(kotlin.math.abs(nx) - kotlin.math.abs(ny))
            val horizontal = kotlin.math.abs(nx) > kotlin.math.abs(ny)
            targetScaleX = baseScale * if (horizontal) stretch else 1f / stretch
            targetScaleY = baseScale * if (horizontal) 1f / stretch else stretch
            targetTranslationX = nx * 8f * unit * rubber
            targetTranslationY = ny * 8f * unit * rubber
        }
    }
    val pressSpring = spring<Float>(dampingRatio = 0.602f, stiffness = 515f)
    val releaseSpring = spring<Float>(dampingRatio = 0.373f, stiffness = 250f)
    val motionSpec = if (pressed) pressSpring else releaseSpring
    val scaleX by animateFloatAsState(targetScaleX, animationSpec = motionSpec, label = "liquid_glass_press_scale_x")
    val scaleY by animateFloatAsState(targetScaleY, animationSpec = motionSpec, label = "liquid_glass_press_scale_y")
    val translationX by animateFloatAsState(targetTranslationX, animationSpec = motionSpec, label = "liquid_glass_pull_x")
    val translationY by animateFloatAsState(targetTranslationY, animationSpec = motionSpec, label = "liquid_glass_pull_y")

    LaunchedEffect(pressed) {
        if (!pressed) {
            pressStart = Offset.Unspecified
            pressCurrent = Offset.Unspecified
        }
    }

    LaunchedEffect(snapshot) {
        if (Build.VERSION.SDK_INT >= 34 && snapshot != null) {
            val bitmap = snapshot.asAndroidBitmap()
            val existing = gpuInput
            if (existing == null) {
                gpuInput = withContext(Dispatchers.Default) {
                    try {
                        RuntimeLiquidGlassInput(bitmap)
                    } catch (error: RuntimeException) {
                        Log.w("LiquidGlass", "RuntimeShader unavailable; using CPU renderer", error)
                        null
                    }
                }
            } else {
                val nextLevels = withContext(Dispatchers.Default) {
                    try {
                        RuntimeLiquidGlassInput.prepare(bitmap)
                    } catch (_: RuntimeException) {
                        null
                    }
                }
                if (nextLevels != null) existing.swapBackdrop(nextLevels)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            gpuInput?.close()
            gpuInput = null
        }
    }

    LaunchedEffect(snapshot, glassPosition, sizePixels, pixels, controller.backdropPosition, gpuInput) {
        if (gpuInput != null) return@LaunchedEffect
        val image = snapshot ?: return@LaunchedEffect
        if (sizePixels.width <= 0 || sizePixels.height <= 0) return@LaunchedEffect
        val source = image.asAndroidBitmap()
        val origin = glassPosition - controller.backdropPosition
        val renderScale = 0.5f
        val request = LiquidGlassRenderRequest(
            width = max(1, (sizePixels.width * renderScale).roundToInt()),
            height = max(1, (sizePixels.height * renderScale).roundToInt()),
            radius = min(pixels.radius, min(sizePixels.width, sizePixels.height) / 2f) * renderScale,
            exponent = pixels.exponent,
            originX = origin.x * renderScale,
            originY = origin.y * renderScale,
            spanWidth = (controller.backdropSize.width.takeIf { it > 0 } ?: image.width).toFloat() * renderScale,
            spanHeight = (controller.backdropSize.height.takeIf { it > 0 } ?: image.height).toFloat() * renderScale,
            blur = pixels.blur * renderScale,
            strength = pixels.strength,
            dispersion = pixels.dispersion,
            depthFraction = pixels.depthFraction,
            maxDepth = pixels.maxDepth * renderScale,
            zoom = pixels.zoom,
            saturation = pixels.saturation,
            gain = pixels.gain,
            rim = pixels.rim,
            tintRed = pixels.tintRed,
            tintGreen = pixels.tintGreen,
            tintBlue = pixels.tintBlue,
            tintAlpha = pixels.tintAlpha,
            rimAlong = variant == LiquidGlassVariant.Control,
            pixelScale = renderScale
        )
        val next = withContext(Dispatchers.Default) {
            LiquidGlassRenderer.render(source, request)
        }
        rendered = next?.asImageBitmap()
    }

    val shape = remember(cornerRadius, cornerExponent) { SuperellipseShape(cornerRadius, cornerExponent) }
    val edgeColor = when {
        variant == LiquidGlassVariant.Control -> Color(0f, 0f, 0f, 0.2f)
        darkTheme -> Color(1f, 1f, 1f, 0.08f)
        else -> Color(0f, 0f, 0f, 0.08f)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                this.scaleX = scaleX
                this.scaleY = scaleY
                this.translationX = translationX
                this.translationY = translationY
            }
            .clip(shape)
            .onSizeChanged { sizePixels = it }
            .onGloballyPositioned { coordinates ->
                glassCoordinates = coordinates
                glassPosition = coordinates.localToWindow(Offset.Zero)
            }
            .then(
                if (interactive) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: continue
                                if (change.pressed) {
                                    if (pressStart == Offset.Unspecified) pressStart = change.position
                                    pressCurrent = change.position
                                    pressPosition = change.position
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = contentAlignment
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val face = rendered
            val gpu = gpuInput
            val image = snapshot
            if (gpu != null && image != null) {
                val origin = glassPosition - controller.backdropPosition
                gpu.update(
                    LiquidGlassRenderRequest(
                        width = size.width.toInt(),
                        height = size.height.toInt(),
                        radius = min(pixels.radius, min(sizePixels.width, sizePixels.height) / 2f),
                        exponent = pixels.exponent,
                        originX = origin.x,
                        originY = origin.y,
                        spanWidth = (controller.backdropSize.width.takeIf { it > 0 } ?: image.width).toFloat(),
                        spanHeight = (controller.backdropSize.height.takeIf { it > 0 } ?: image.height).toFloat(),
                        blur = pixels.blur,
                        strength = pixels.strength,
                        dispersion = pixels.dispersion,
                        depthFraction = pixels.depthFraction,
                        maxDepth = pixels.maxDepth,
                        zoom = pixels.zoom,
                        saturation = pixels.saturation,
                        gain = pixels.gain,
                        rim = pixels.rim,
                        tintRed = pixels.tintRed,
                        tintGreen = pixels.tintGreen,
                        tintBlue = pixels.tintBlue,
                        tintAlpha = pixels.tintAlpha,
                        rimAlong = variant == LiquidGlassVariant.Control
                    )
                )
                drawRect(brush = gpu.brush)
            } else if (face != null) {
                drawImage(
                    image = face,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt())
                )
            } else {
                drawRoundRect(
                    color = effectiveTint,
                    cornerRadius = CornerRadius(pixels.radius, pixels.radius)
                )
            }
            if (interactive && pressed) {
                val center = if (pressPosition == Offset.Unspecified) center else pressPosition
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.035f), Color.White.copy(alpha = 0.02f), Color.Transparent),
                        center = center,
                        radius = 240f
                    )
                )
            }
            drawRoundRect(
                color = edgeColor,
                cornerRadius = CornerRadius(pixels.radius, pixels.radius),
                style = Stroke(width = 1f)
            )
        }
        content()
    }

    DisposableEffect(Unit) {
        onDispose {
            glassCoordinates = null
        }
    }
}

/** Clickable liquid-glass surface with the same press growth as Glisse touch glass. */
@Composable
fun LiquidGlassSurface(
    controller: LiquidGlassController,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: LiquidGlassVariant = LiquidGlassVariant.Control,
    cornerRadius: Dp = 28.dp,
    cornerExponent: Float = 2f,
    tint: Color? = null,
    tuning: LiquidGlassTuning = LiquidGlassTuning(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = remember(cornerRadius, cornerExponent) { SuperellipseShape(cornerRadius, cornerExponent) }
    LiquidGlass(
        controller = controller,
        modifier = modifier
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        variant = variant,
        cornerRadius = cornerRadius,
        cornerExponent = cornerExponent,
        tint = tint,
        tuning = tuning,
        darkTheme = darkTheme,
        interactive = true,
        interactionSource = interactionSource,
        contentAlignment = contentAlignment,
        content = content
    )
}
