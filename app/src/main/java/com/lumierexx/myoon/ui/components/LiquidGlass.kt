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
 * Liquid glass for every glass surface (Backdrop library, Apache-2.0): dock, mini player,
 * the dock's drag lens, Pemutar's round buttons and the glass cards.
 *
 * The page behind is refracted at the rim like thick glass (lens), lightly blurred, and
 * covered with the same smoke tint and silver sheen as the frosted dock, so the colours
 * stay silver and dark. A thin specular rim catches light from the top left. Everything
 * runs in RuntimeShader effects on the render thread; nothing recomposes per frame.
 *
 * Only on Android 13+ (RuntimeShader) and outside Mode ringan; anywhere else glass stays
 * the frosted glass of [silverGlass]. Each area provides its own backdrop through
 * [LocalGlass]: the dock refracts the page, Pemutar's buttons the cover, cards and controls
 * inside a page the page background (a page cannot refract a recording of itself).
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

/** Default smoke over the refracted page: lighter than the frosted dock, the lens already softens it. */
private val LiquidTint = Color(12, 12, 14).copy(alpha = 0.46f)

/** Specular rim of the dock's drag lens: a little brighter than the panels. */
internal val LensRim = Highlight(
    width = 1.dp,
    blurRadius = 0.6.dp,
    alpha = 1f,
    style = HighlightStyle.Default(color = Color.White.copy(alpha = 0.6f), angle = 45f, falloff = 1.4f),
)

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
    tint: Color = LiquidTint,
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
            drawRect(tint)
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

/** Shadow under lens glass: a little softer, the rim does most of the lifting. */
private val LensShadow = Shadow(radius = 24.dp, offset = DpOffset(0.dp, 10.dp), color = Color.Black.copy(alpha = 0.45f))

/**
 * The dock's drag lens as a surface style: strong refraction with depth and a thin
 * rainbow fringe (chromatic aberration) at the rim, hardly any blur, the bright lens rim.
 * The smoke [tint] and [sheen] stay so icons and text read on any cover.
 */
internal fun Modifier.lensGlass(
    backdrop: Backdrop,
    shape: Shape,
    sheen: List<Pair<Float, Color>>,
    sheenDegrees: Float,
    tint: Color = LiquidTint,
): Modifier {
    val sheenBrush = cssLinearGradient(sheenDegrees, sheen)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(1.5.dp.toPx())
            lens(refractionHeight = 16.dp.toPx(), refractionAmount = 28.dp.toPx(), depthEffect = true, chromaticAberration = true)
        },
        highlight = { LensRim },
        shadow = { LensShadow },
        onDrawSurface = {
            drawRect(tint)
            drawRect(sheenBrush)
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.08f),
                    0.35f to Color.Transparent,
                    startY = 0f,
                    endY = size.height,
                ),
            )
        },
    )
}

/** Rim of in-page controls: like the panels', a touch softer. */
private val ControlRim = Highlight(
    width = 0.8.dp,
    blurRadius = 0.5.dp,
    alpha = 0.8f,
    style = HighlightStyle.Default(color = Color.White.copy(alpha = 0.4f), angle = 45f, falloff = 1.6f),
)

/** Light lens (no blur, cheap) for controls inside a page; [fill] keeps labels readable. */
internal fun Modifier.controlGlass(backdrop: Backdrop, shape: Shape, fill: Color): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        lens(refractionHeight = 8.dp.toPx(), refractionAmount = 14.dp.toPx(), depthEffect = true, chromaticAberration = true)
    },
    highlight = { ControlRim },
    shadow = null,
    onDrawSurface = {
        drawRect(fill.copy(alpha = fill.alpha * 0.6f))
        drawRect(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.06f),
                0.4f to Color.Transparent,
                startY = 0f,
                endY = size.height,
            ),
        )
    },
)
