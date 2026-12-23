/*
 * Liquid-glass optics adapted from Glisse (https://github.com/0kzh/glisse),
 * Copyright (c) 2026 Kelvin Zhang. MIT license: licenses/GLISSE-MIT.txt.
 */
package com.example.ui.liquid

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import kotlin.math.max

private const val LIQUID_GLASS_AGSL = """
uniform shader backdrop0;
uniform shader backdrop1;
uniform shader backdrop2;
uniform shader backdrop3;
uniform shader backdrop4;
uniform shader backdrop5;
uniform vec2 backdropSize0;
uniform vec2 backdropSize1;
uniform vec2 backdropSize2;
uniform vec2 backdropSize3;
uniform vec2 backdropSize4;
uniform vec2 backdropSize5;
uniform vec2 size;
uniform float radius;
uniform float curve;
uniform float turn;
uniform float depth;
uniform float bend;
uniform float split;
uniform float zoom;
uniform float soft;
uniform vec2 origin;
uniform vec2 span;
uniform float saturation;
uniform float gain;
uniform vec3 light;
uniform vec4 tint;
uniform float rimMode;

vec2 facing(vec2 at, float e) {
    return normalize(pow(at / max(at.x, at.y), vec2(e - 1.0)));
}

vec2 onto(vec2 at, float e) {
    float most = max(at.x, at.y);
    return at / (most * pow(pow(at.x / most, e) + pow(at.y / most, e), 1.0 / e));
}

float outside(vec2 corner, float r, float e) {
    if (e == 2.0 || r <= 0.0 || corner.x <= 0.0 || corner.y <= 0.0) {
        return length(max(corner, vec2(0.0))) + min(max(corner.x, corner.y), 0.0) - r;
    }
    vec2 at = corner / r;
    vec2 near = onto(at, e);
    for (int i = 0; i < 6; i++) {
        vec2 along = facing(near, e).yx * vec2(-1.0, 1.0);
        near = onto(max(near + along * dot(at - near, along), vec2(0.000001)), e);
    }
    return sign(dot(at - near, facing(near, e))) * distance(at, near) * r;
}

vec4 evalLevel(vec2 uv, float level) {
    if (level < 0.5) return backdrop0.eval(uv * backdropSize0);
    if (level < 1.5) return backdrop1.eval(uv * backdropSize1);
    if (level < 2.5) return backdrop2.eval(uv * backdropSize2);
    if (level < 3.5) return backdrop3.eval(uv * backdropSize3);
    if (level < 4.5) return backdrop4.eval(uv * backdropSize4);
    return backdrop5.eval(uv * backdropSize5);
}

vec4 textureLevel(vec2 uv, float level) {
    float clampedLevel = clamp(level, 0.0, 5.0);
    float lower = floor(clampedLevel);
    float fraction = clampedLevel - lower;
    vec4 near = evalLevel(uv, lower);
    vec4 far = evalLevel(uv, lower + 1.0);
    return mix(near, far, fraction);
}

vec4 media(vec2 point, float level) {
    vec2 uv = clamp((origin + point) / span, vec2(0.0), vec2(1.0));
    if (level < 0.5) return textureLevel(uv, level);
    float finer = max(level - 1.0, 0.0);
    vec2 stepUv = vec2(exp2(finer)) / span;
    vec4 sum = textureLevel(uv, finer) * 4.0;
    sum += (textureLevel(uv + vec2(stepUv.x, 0.0), finer) + textureLevel(uv - vec2(stepUv.x, 0.0), finer) +
            textureLevel(uv + vec2(0.0, stepUv.y), finer) + textureLevel(uv - vec2(0.0, stepUv.y), finer)) * 2.0;
    sum += textureLevel(uv + stepUv, finer) + textureLevel(uv - stepUv, finer) +
           textureLevel(uv + vec2(stepUv.x, -stepUv.y), finer) + textureLevel(uv + vec2(-stepUv.x, stepUv.y), finer);
    return sum / 16.0;
}

vec4 main(vec2 fragCoord) {
    vec2 point = fragCoord;
    vec2 from = point - size * 0.5;
    float edge = outside(abs(from) - size * 0.5 + radius, radius, curve);

    vec2 rounded = abs(from) - size * 0.5 + turn;
    vec2 outward;
    if (rounded.x > 0.0 && rounded.y > 0.0) {
        outward = sign(from) * (curve == 2.0 ? normalize(rounded) : facing(rounded, curve));
    } else if (rounded.x > rounded.y) {
        outward = vec2(sign(from.x), 0.0);
    } else {
        outward = vec2(0.0, sign(from.y));
    }

    float x = clamp(-edge / max(depth, 0.001), 0.0, 1.0);
    float pull = bend * (1.0 - sqrt((2.0 - x) * x));
    vec2 base = size * 0.5 + from / zoom - outward * pull;
    vec2 spread = outward * pull * split;
    float level = max(0.0, soft);

    vec4 shown;
    if (dot(spread, spread) < 0.04) {
        shown = media(base, level);
    } else {
        float wide = max(level, log2(max(length(spread) / 3.0, 1.0)));
        vec4 a = media(base + spread, wide);
        vec4 b = media(base + spread * 0.6667, wide);
        vec4 c = media(base + spread * 0.3333, wide);
        vec4 d = media(base, wide);
        vec4 e = media(base - spread * 0.3333, wide);
        vec4 f = media(base - spread * 0.6667, wide);
        vec4 g = media(base - spread, wide);
        shown = vec4(
            (a.r + b.r * 0.6667 + c.r * 0.3333) * 0.5,
            (b.g * 0.3333 + c.g * 0.6667 + d.g + e.g * 0.6667 + f.g * 0.3333) / 3.0,
            (e.b * 0.3333 + f.b * 0.6667 + g.b) * 0.5,
            (a.a + b.a + c.a + d.a + e.a + f.a + g.a) / 7.0
        );
    }

    shown.rgb = min(shown.rgb * gain, shown.aaa);
    float grey = dot(shown.rgb, vec3(0.2126, 0.7152, 0.0722));
    shown.rgb = clamp(mix(vec3(grey), shown.rgb, saturation), vec3(0.0), shown.aaa);
    shown = shown * (1.0 - tint.a) + vec4(tint.rgb * tint.a, tint.a);

    if (light.y > 0.0 && edge >= -7.0) {
        float inside = max(0.0, -edge);
        float lit = 0.0;
        if (rimMode > 0.5) {
            float rimFacing = abs(outward.y);
            if (rimFacing > 0.0) {
                float along = inside / 1.22;
                float rimLine = along < 1.0 ? 1.0 - pow(along, 1.5) : 0.0;
                float rimGlow = 0.31 * exp(-inside / 2.1) * (1.0 - inside / 7.0);
                lit = light.y * pow(rimFacing, 3.0) * max(rimLine, rimGlow);
            }
        } else {
            float rimFacing = min(1.0, abs(outward.x + outward.y));
            float along = inside / (1.22 * sqrt(max(1.0, rimFacing)));
            float rimLine = along < 1.0 ? 1.0 - pow(along, 1.5) : 0.0;
            lit = light.y * pow(rimFacing, 1.5) * rimLine;
        }
        if (lit > 0.0) shown = shown * (1.0 - lit) + vec4(lit);
    }
    return shown * clamp(0.5 - edge, 0.0, 1.0);
}
"""

internal fun makeLiquidGlassBitmapLevels(source: Bitmap): List<Bitmap> {
    val levels = mutableListOf(source)
    var current = source
    while (levels.size < 6 && current.width > 8 && current.height > 8) {
        val nextWidth = max(1, current.width / 2)
        val nextHeight = max(1, current.height / 2)
        if (nextWidth == current.width && nextHeight == current.height) break
        current = Bitmap.createScaledBitmap(current, nextWidth, nextHeight, true)
        levels.add(current)
    }
    while (levels.size < 6) levels.add(levels.last())
    return levels
}

/** Owns the mipmapped textures and AGSL shader used on Android 14+. */
@RequiresApi(34)
internal class RuntimeLiquidGlassInput(source: Bitmap) {
    private var levels = emptyList<Bitmap>()
    private var appliedRequest: LiquidGlassRenderRequest? = null
    private val shader = RuntimeShader(LIQUID_GLASS_AGSL)

    val brush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader = shader
    }

    init {
        swapBackdrop(prepare(source))
    }

    fun swapBackdrop(nextLevels: List<Bitmap>) {
        levels = nextLevels
        nextLevels.forEachIndexed { index, bitmap ->
            val input = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            input.filterMode = BitmapShader.FILTER_MODE_LINEAR
            shader.setInputBuffer("backdrop$index", input)
            shader.setFloatUniform("backdropSize$index", bitmap.width.toFloat(), bitmap.height.toFloat())
        }
        // Previous levels are left to the GC: a queued frame can still reference
        // their shaders for a short time after the input bindings are swapped.
    }

    fun update(request: LiquidGlassRenderRequest) {
        if (appliedRequest == request) return
        appliedRequest = request
        val shortest = minOf(request.width, request.height).toFloat()
        val depth = minOf(request.depthFraction * shortest, request.maxDepth)
        val bend = request.strength * depth * 0.5f
        val turn = minOf(maxOf(request.radius, depth), shortest / 2f)
        shader.setFloatUniform("size", request.width.toFloat(), request.height.toFloat())
        shader.setFloatUniform("radius", request.radius)
        shader.setFloatUniform("curve", request.exponent)
        shader.setFloatUniform("turn", turn)
        shader.setFloatUniform("depth", depth)
        shader.setFloatUniform("bend", bend)
        shader.setFloatUniform("split", 0.2f * request.dispersion)
        shader.setFloatUniform("zoom", request.zoom)
        shader.setFloatUniform("soft", kotlin.math.ln(maxOf(1f, 2.5f * request.blur)) / kotlin.math.ln(2f))
        shader.setFloatUniform("origin", request.originX, request.originY)
        shader.setFloatUniform("span", request.spanWidth, request.spanHeight)
        shader.setFloatUniform("saturation", request.saturation)
        shader.setFloatUniform("gain", request.gain)
        shader.setFloatUniform("light", 1.5f, request.rim, maxOf(1.5f, 0.07f * shortest))
        shader.setFloatUniform("tint", request.tintRed, request.tintGreen, request.tintBlue, request.tintAlpha)
        shader.setFloatUniform("rimMode", if (request.rimAlong) 1f else 0f)
    }

    fun close() {
        levels = emptyList()
    }

    companion object {
        fun prepare(source: Bitmap): List<Bitmap> = makeLiquidGlassBitmapLevels(source)
    }
}
