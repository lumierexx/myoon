// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import com.lumierexx.myoon.ui.theme.MyoonColors

/**
 * Liquid glass for the dock and the mini player (experiment, Backdrop library, Apache-2.0).
 *
 * The page behind is refracted at the rim like thick glass (lens), lightly blurred, and
 * covered with the same smoke tint and silver sheen as the frosted dock, so the colours
 * stay silver and dark. A thin specular rim catches light from the top left. Everything
 * runs in RuntimeShader effects on the render thread; nothing recomposes per frame.
 *
 * Only on Android 13+ (RuntimeShader) and outside Mode ringan; anywhere else the dock
 * keeps the frosted glass of [silverGlass].
 */
object LiquidGlass {
    /** The one switch: false brings back the frosted dock everywhere. */
    const val ENABLED = true

    /** Whether liquid glass may draw here (feature switch, Android 13+, not Mode ringan). */
    fun available(lightMode: Boolean): Boolean =
        ENABLED && !lightMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/** A backdrop that records a page for the dock to refract, the app surface under it. */
@Composable
fun rememberPageBackdrop(): LayerBackdrop = rememberLayerBackdrop(
    onDraw = {
        drawRect(MyoonColors.Surface)
        drawContent()
    },
)

/** Smoke over the refracted page: lighter than the frosted dock, the lens already softens it. */
private val LiquidTint = Color(12, 12, 14).copy(alpha = 0.46f)

/** Specular rim: thin, white at 45 % where light falls (top left), fading round the shape. */
private val LiquidRim = Highlight(
    width = 0.8.dp,
    blurRadius = 0.6.dp,
    alpha = 0.9f,
    style = HighlightStyle.Default(color = Color.White.copy(alpha = 0.45f), angle = 45f, falloff = 1.6f),
)

private val LiquidShadow = Shadow(radius = 28.dp, offset = DpOffset(0.dp, 12.dp), color = Color.Black.copy(alpha = 0.5f))

/**
 * The liquid version of the dock glass: [backdrop] refracted through [shape], then the
 * smoke tint, the [sheen] (CSS angle [sheenDegrees]) and a faint top-edge reflection.
 */
internal fun Modifier.liquidGlass(
    backdrop: Backdrop,
    shape: Shape,
    sheen: List<Pair<Float, Color>>,
    sheenDegrees: Float,
): Modifier {
    val sheenBrush = cssLinearGradient(sheenDegrees, sheen)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(4.dp.toPx())
            lens(refractionHeight = 14.dp.toPx(), refractionAmount = 22.dp.toPx(), depthEffect = true)
        },
        highlight = { LiquidRim },
        shadow = { LiquidShadow },
        onDrawSurface = {
            drawRect(LiquidTint)
            drawRect(sheenBrush)
            // Reflection: a soft band of light along the upper third.
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.07f),
                    0.35f to Color.Transparent,
                    startY = 0f,
                    endY = size.height,
                ),
                topLeft = Offset.Zero,
            )
        },
    )
}
