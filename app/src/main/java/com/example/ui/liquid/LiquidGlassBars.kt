package com.example.ui.liquid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration

/** Floating bottom bar made from refractive liquid glass. */
@Composable
fun LiquidGlassBottomBar(
    controller: LiquidGlassController,
    modifier: Modifier = Modifier,
    bottomPadding: Dp? = null,
    content: @Composable RowScope.() -> Unit
) {
    val compactHeight = LocalConfiguration.current.screenHeightDp < 450
    val effectiveBottomPadding = bottomPadding ?: if (compactHeight) 7.dp else 16.dp
    LiquidGlass(
        controller = controller,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = effectiveBottomPadding),
        variant = LiquidGlassVariant.Control,
        darkTheme = true,
        cornerRadius = 999.dp,
        cornerExponent = 2f,
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}
