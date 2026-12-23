/*
 * Liquid-glass optics adapted from Glisse (https://github.com/0kzh/glisse),
 * Copyright (c) 2026 Kelvin Zhang. MIT license: licenses/GLISSE-MIT.txt.
 */
package com.example.ui.liquid

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class LiquidGlassRenderRequest(
    val width: Int,
    val height: Int,
    val radius: Float,
    val exponent: Float,
    val originX: Float,
    val originY: Float,
    val spanWidth: Float,
    val spanHeight: Float,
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
    val rimAlong: Boolean = true,
    val pixelScale: Float = 1f
)

private data class Raster(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
)

private data class ShapeKey(
    val width: Int,
    val height: Int,
    val radius: Float,
    val exponent: Float,
    val turn: Float
)

private class ShapeField(
    val edges: FloatArray,
    val outX: FloatArray,
    val outY: FloatArray
)

private object LiquidGlassMath {
    fun clamp(value: Float, minValue: Float, maxValue: Float): Float = min(maxValue, max(minValue, value))

    fun outside(cornerX: Float, cornerY: Float, radius: Float, exponent: Float): Float {
        if (exponent == 2f || radius <= 0f || cornerX <= 0f || cornerY <= 0f) {
            val mx = max(cornerX, 0f)
            val my = max(cornerY, 0f)
            return hypot(mx, my) + min(max(cornerX, cornerY), 0f) - radius
        }

        var atX = cornerX / radius
        var atY = cornerY / radius
        var near = onto(atX, atY, exponent)
        repeat(6) {
            val face = facing(near.first, near.second, exponent)
            val alongX = face.second
            val alongY = -face.first
            val dx = atX - near.first
            val dy = atY - near.second
            val amount = dx * alongX + dy * alongY
            near = onto(
                max(near.first + alongX * amount, 1e-6f),
                max(near.second + alongY * amount, 1e-6f),
                exponent
            )
        }
        val face = facing(near.first, near.second, exponent)
        val side = if ((atX - near.first) * face.first + (atY - near.second) * face.second >= 0f) 1f else -1f
        return side * hypot(atX - near.first, atY - near.second) * radius
    }

    private fun facing(x: Float, y: Float, exponent: Float): Pair<Float, Float> {
        val most = max(x, y)
        val nx = (x / most).pow(exponent - 1f)
        val ny = (y / most).pow(exponent - 1f)
        val length = hypot(nx, ny)
        return if (length == 0f) 0f to 0f else nx / length to ny / length
    }

    private fun onto(x: Float, y: Float, exponent: Float): Pair<Float, Float> {
        val most = max(x, y)
        val sx = x / most
        val sy = y / most
        val scale = most * (sx.pow(exponent) + sy.pow(exponent)).pow(1f / exponent)
        return x / scale to y / scale
    }
}

internal object LiquidGlassRenderer {
    private val rasterCacheLock = Any()
    private var cachedSource: Bitmap? = null
    private var cachedLevels: List<Raster>? = null
    private val shapeCacheLock = Any()
    private val shapeCache = object : LinkedHashMap<ShapeKey, ShapeField>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ShapeKey, ShapeField>?): Boolean = size > 8
    }

    suspend fun render(source: Bitmap, request: LiquidGlassRenderRequest): Bitmap? {
        if (request.width <= 0 || request.height <= 0 || source.isRecycled) return null
        val levels = rasterLevels(source) ?: return null
        return renderWithLevels(levels, request)
    }

    private fun rasterLevels(source: Bitmap): List<Raster>? {
        synchronized(rasterCacheLock) {
            cachedLevels?.let { levels ->
                if (cachedSource === source) return levels
            }

            val readable = if (source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                source
            }
            if (readable == null) return null

            val bitmapLevels = makeBitmapLevels(readable)
            if (bitmapLevels.isEmpty()) {
                if (readable !== source && !readable.isRecycled) readable.recycle()
                return null
            }
            val levels = try {
                bitmapLevels.map { bitmap ->
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    Raster(bitmap.width, bitmap.height, pixels)
                }
            } finally {
                bitmapLevels.forEach { bitmap ->
                    if (bitmap !== readable && bitmap !== source && !bitmap.isRecycled) bitmap.recycle()
                }
                if (readable !== source && !readable.isRecycled) readable.recycle()
            }
            cachedSource = source
            cachedLevels = levels
            return levels
        }
    }

    private fun makeBitmapLevels(source: Bitmap): List<Bitmap> {
        val levels = mutableListOf(source)
        var current = source
        while (levels.size < 6 && current.width > 8 && current.height > 8) {
            val nextWidth = max(1, current.width / 2)
            val nextHeight = max(1, current.height / 2)
            if (nextWidth == current.width && nextHeight == current.height) break
            current = Bitmap.createScaledBitmap(current, nextWidth, nextHeight, true)
            levels.add(current)
        }
        return levels
    }

    private fun shapeFor(request: LiquidGlassRenderRequest, turn: Float): ShapeField {
        val key = ShapeKey(request.width, request.height, request.radius, request.exponent, turn)
        synchronized(shapeCacheLock) {
            shapeCache[key]?.let { return it }
        }

        val width = request.width
        val height = request.height
        val halfWidth = width / 2f
        val halfHeight = height / 2f
        val count = width * height
        val edges = FloatArray(count)
        val outX = FloatArray(count)
        val outY = FloatArray(count)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val fromX = x + 0.5f - halfWidth
                val fromY = y + 0.5f - halfHeight
                edges[index] = LiquidGlassMath.outside(
                    abs(fromX) - halfWidth + request.radius,
                    abs(fromY) - halfHeight + request.radius,
                    request.radius,
                    request.exponent
                )
                val roundX = abs(fromX) - halfWidth + turn
                val roundY = abs(fromY) - halfHeight + turn
                var facingX: Float
                var facingY: Float
                if (roundX > 0f && roundY > 0f) {
                    if (request.exponent == 2f) {
                        val length = hypot(roundX, roundY)
                        facingX = if (length == 0f) 0f else roundX / length
                        facingY = if (length == 0f) 0f else roundY / length
                    } else {
                        val face = facingPublic(roundX, roundY, request.exponent)
                        facingX = face.first
                        facingY = face.second
                    }
                    facingX *= if (fromX >= 0f) 1f else -1f
                    facingY *= if (fromY >= 0f) 1f else -1f
                } else if (roundX > roundY) {
                    facingX = if (fromX >= 0f) 1f else -1f
                    facingY = 0f
                } else {
                    facingX = 0f
                    facingY = if (fromY >= 0f) 1f else -1f
                }
                outX[index] = facingX
                outY[index] = facingY
            }
        }

        val field = ShapeField(edges, outX, outY)
        synchronized(shapeCacheLock) {
            shapeCache[key] = field
        }
        return field
    }

    private suspend fun renderWithLevels(
        levels: List<Raster>,
        request: LiquidGlassRenderRequest,
    ): Bitmap? {
        val width = request.width
        val height = request.height
        val pixels = IntArray(width * height)
        val halfWidth = width / 2f
        val halfHeight = height / 2f
        val shortest = min(width, height).toFloat()
        val depth = min(request.depthFraction * shortest, request.maxDepth)
        val bend = request.strength * depth * 0.5f
        val turn = min(max(request.radius, depth), shortest / 2f)
        val shape = shapeFor(request, turn)
        val split = 0.2f * request.dispersion
        val soft = ln(max(1f, 2.5f * request.blur)) / ln(2f)
        suspend fun renderRows(startY: Int, endY: Int) {
            val scratch = FloatArray(4)
            for (y in startY until endY) {
                if (y % 8 == 0) currentCoroutineContext().ensureActive()
                for (x in 0 until width) {
                val px = x + 0.5f
                val py = y + 0.5f
                val fromX = px - halfWidth
                val fromY = py - halfHeight
                val shapeIndex = y * width + x
                val edge = shape.edges[shapeIndex]

                if (edge > 0.5f) {
                    pixels[shapeIndex] = 0
                    continue
                }

                val outX = shape.outX[shapeIndex]
                val outY = shape.outY[shapeIndex]

                val bendX = LiquidGlassMath.clamp(-edge / max(depth, 0.001f), 0f, 1f)
                val pull = bend * (1f - sqrt((2f - bendX) * bendX))
                val baseX = halfWidth + fromX / request.zoom - outX * pull
                val baseY = halfHeight + fromY / request.zoom - outY * pull
                val spreadX = outX * pull * split
                val spreadY = outY * pull * split

                var shownRed: Float
                var shownGreen: Float
                var shownBlue: Float
                var alpha: Float
                if (spreadX * spreadX + spreadY * spreadY < 0.04f) {
                    mediaInto(levels, request, baseX, baseY, soft, scratch, needRed = true, needGreen = true, needBlue = true)
                    shownRed = scratch[0]
                    shownGreen = scratch[1]
                    shownBlue = scratch[2]
                    alpha = scratch[3]
                } else {
                    val spreadLength = hypot(spreadX, spreadY)
                    val wide = max(soft, ln(max(spreadLength / 3f, 1f)) / ln(2f))
                    var redAcc = 0f
                    var greenAcc = 0f
                    var blueAcc = 0f
                    var alphaAcc = 0f
                    fun addSample(sampleX: Float, sampleY: Float, redWeight: Float, greenWeight: Float, blueWeight: Float) {
                        mediaInto(levels, request, sampleX, sampleY, wide, scratch, redWeight != 0f, greenWeight != 0f, blueWeight != 0f)
                        redAcc += scratch[0] * redWeight
                        greenAcc += scratch[1] * greenWeight
                        blueAcc += scratch[2] * blueWeight
                        alphaAcc += scratch[3]
                    }
                    addSample(baseX + spreadX, baseY + spreadY, 1f, 0f, 0f)
                    addSample(baseX + spreadX * 0.6667f, baseY + spreadY * 0.6667f, 0.6667f, 0.3333f, 0f)
                    addSample(baseX + spreadX * 0.3333f, baseY + spreadY * 0.3333f, 0.3333f, 0.6667f, 0f)
                    addSample(baseX, baseY, 0f, 1f, 0f)
                    addSample(baseX - spreadX * 0.3333f, baseY - spreadY * 0.3333f, 0f, 0.6667f, 0.3333f)
                    addSample(baseX - spreadX * 0.6667f, baseY - spreadY * 0.6667f, 0f, 0.3333f, 0.6667f)
                    addSample(baseX - spreadX, baseY - spreadY, 0f, 0f, 1f)
                    shownRed = redAcc * 0.5f
                    shownGreen = greenAcc / 3f
                    shownBlue = blueAcc * 0.5f
                    alpha = alphaAcc / 7f
                }

                var red = min(shownRed * request.gain, alpha)
                var green = min(shownGreen * request.gain, alpha)
                var blue = min(shownBlue * request.gain, alpha)
                val grey = red * 0.2126f + green * 0.7152f + blue * 0.0722f
                red = LiquidGlassMath.clamp(grey + (red - grey) * request.saturation, 0f, alpha)
                green = LiquidGlassMath.clamp(grey + (green - grey) * request.saturation, 0f, alpha)
                blue = LiquidGlassMath.clamp(grey + (blue - grey) * request.saturation, 0f, alpha)

                red = red * (1f - request.tintAlpha) + request.tintRed * request.tintAlpha
                green = green * (1f - request.tintAlpha) + request.tintGreen * request.tintAlpha
                blue = blue * (1f - request.tintAlpha) + request.tintBlue * request.tintAlpha
                var outAlpha = alpha * (1f - request.tintAlpha) + request.tintAlpha

                if (request.rim > 0f && edge >= -7f * request.pixelScale) {
                    val inside = max(0f, -edge)
                    val lit = if (request.rimAlong) {
                        val facing = abs(outY)
                        if (facing <= 0f) {
                            0f
                        } else {
                            val along = inside / (1.22f * request.pixelScale)
                            val line = if (along < 1f) 1f - along.pow(1.5f) else 0f
                            val glowWidth = 2.1f * request.pixelScale
                            val glowReach = 7f * request.pixelScale
                            val glow = 0.31f * kotlin.math.exp(-inside / glowWidth) * (1f - inside / glowReach)
                            request.rim * facing.pow(3f) * max(line, glow)
                        }
                    } else {
                        val facing = min(1f, abs(outX + outY))
                        val along = inside / (1.22f * request.pixelScale * sqrt(max(1f, facing)))
                        val line = if (along < 1f) 1f - along.pow(1.5f) else 0f
                        request.rim * facing.pow(1.5f) * line
                    }
                    if (lit > 0f) {
                        red = red * (1f - lit) + lit
                        green = green * (1f - lit) + lit
                        blue = blue * (1f - lit) + lit
                        outAlpha = outAlpha * (1f - lit) + lit
                    }
                }

                val coverage = LiquidGlassMath.clamp(0.5f - edge, 0f, 1f)
                red *= coverage
                green *= coverage
                blue *= coverage
                outAlpha *= coverage

                pixels[y * width + x] = packStraight(red, green, blue, outAlpha)
                }
            }
        }

        val pixelCount = width * height
        if (pixelCount < 1_500 || height < 8) {
            renderRows(0, height)
        } else {
            val workers = min(4, Runtime.getRuntime().availableProcessors()).coerceAtLeast(2)
            coroutineScope {
                val rowsPerWorker = (height + workers - 1) / workers
                val jobs = (0 until workers).map { worker ->
                    val startY = worker * rowsPerWorker
                    val endY = min(height, startY + rowsPerWorker)
                    async {
                        if (startY < endY) renderRows(startY, endY)
                    }
                }
                jobs.forEach { it.await() }
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    private fun facingPublic(x: Float, y: Float, exponent: Float): Pair<Float, Float> {
        val most = max(x, y)
        val nx = (x / most).pow(exponent - 1f)
        val ny = (y / most).pow(exponent - 1f)
        val length = hypot(nx, ny)
        return if (length == 0f) 0f to 0f else nx / length to ny / length
    }

    private fun mediaInto(
        levels: List<Raster>,
        request: LiquidGlassRenderRequest,
        x: Float,
        y: Float,
        level: Float,
        out: FloatArray,
        needRed: Boolean,
        needGreen: Boolean,
        needBlue: Boolean
    ) {
        // The CPU compatibility path uses one bilinear mip instead of Glisse's
        // nine-tap reconstruction. Android 14+ uses the exact shader path.
        val u = LiquidGlassMath.clamp((request.originX + x) / request.spanWidth, 0f, 1f)
        val v = LiquidGlassMath.clamp((request.originY + y) / request.spanHeight, 0f, 1f)
        val mip = LiquidGlassMath.clamp(level + 0.5f, 0f, (levels.size - 1).toFloat()).toInt()
        val raster = levels[mip]
        val sampleX = u * (raster.width - 1)
        val sampleY = v * (raster.height - 1)
        val x0 = floor(sampleX).toInt()
        val y0 = floor(sampleY).toInt()
        val x1 = min(raster.width - 1, x0 + 1)
        val y1 = min(raster.height - 1, y0 + 1)
        val ix = ((sampleX - x0) * 256f).toInt().coerceIn(0, 256)
        val iy = ((sampleY - y0) * 256f).toInt().coerceIn(0, 256)
        val w00 = (256 - ix) * (256 - iy)
        val w10 = ix * (256 - iy)
        val w01 = (256 - ix) * iy
        val w11 = ix * iy
        val row0 = y0 * raster.width
        val row1 = y1 * raster.width
        val c00 = raster.pixels[row0 + x0]
        val c10 = raster.pixels[row0 + x1]
        val c01 = raster.pixels[row1 + x0]
        val c11 = raster.pixels[row1 + x1]
        val scale = 1f / (255f * 65536f)
        val alpha = (((c00 ushr 24) and 0xff) * w00 +
            ((c10 ushr 24) and 0xff) * w10 +
            ((c01 ushr 24) and 0xff) * w01 +
            ((c11 ushr 24) and 0xff) * w11) * scale
        out[0] = if (needRed) {
            (((c00 ushr 16) and 0xff) * w00 +
                ((c10 ushr 16) and 0xff) * w10 +
                ((c01 ushr 16) and 0xff) * w01 +
                ((c11 ushr 16) and 0xff) * w11) * scale * alpha
        } else {
            0f
        }
        out[1] = if (needGreen) {
            (((c00 ushr 8) and 0xff) * w00 +
                ((c10 ushr 8) and 0xff) * w10 +
                ((c01 ushr 8) and 0xff) * w01 +
                ((c11 ushr 8) and 0xff) * w11) * scale * alpha
        } else {
            0f
        }
        out[2] = if (needBlue) {
            ((c00 and 0xff) * w00 +
                (c10 and 0xff) * w10 +
                (c01 and 0xff) * w01 +
                (c11 and 0xff) * w11) * scale * alpha
        } else {
            0f
        }
        out[3] = alpha
    }

    private fun packStraight(redPremultiplied: Float, greenPremultiplied: Float, bluePremultiplied: Float, alpha: Float): Int {
        val a = (LiquidGlassMath.clamp(alpha, 0f, 1f) * 255f + 0.5f).toInt()
        if (a == 0) return 0
        val straightAlpha = alpha.coerceAtLeast(1e-5f)
        val r = (LiquidGlassMath.clamp(redPremultiplied / straightAlpha, 0f, 1f) * 255f + 0.5f).toInt()
        val g = (LiquidGlassMath.clamp(greenPremultiplied / straightAlpha, 0f, 1f) * 255f + 0.5f).toInt()
        val b = (LiquidGlassMath.clamp(bluePremultiplied / straightAlpha, 0f, 1f) * 255f + 0.5f).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
