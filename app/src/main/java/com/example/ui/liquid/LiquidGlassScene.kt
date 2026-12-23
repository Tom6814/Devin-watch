package com.example.ui.liquid

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** A very dark ambient scene so translucent glass has colour to refract without costing OLED power. */
fun Modifier.liquidGlassScene(): Modifier = background(
    Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color(0xFF031820),
            0.38f to Color(0xFF000000),
            0.74f to Color(0xFF050A14),
            1f to Color(0xFF160B28)
        )
    )
)
