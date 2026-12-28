// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * The shape of Pemutar's cover: a rectangle whose lower edge is the bottom of a circle. [middle]
 * is where that circle has its lowest point and [radius] how large it is, both in shares of the
 * width. The lowest point is the lower edge of the box.
 */
internal data class CoverEdge(val middle: Float, val radius: Float) : Shape {
    /** How much higher the edge is at [x] than at its lowest point; all in shares of the width. */
    fun rise(x: Float): Float = radius - sqrt((radius * radius - (x - middle) * (x - middle)).coerceAtLeast(0f))

    fun centre(size: Size) = Offset(size.width * middle, size.height - size.width * radius)

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        fun angle(x: Float) = Math.toDegrees(acos(((x - middle) / radius).coerceIn(-1f, 1f).toDouble())).toFloat()
        val right = angle(1f)
        return Outline.Generic(
            Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                arcTo(Rect(centre(size), size.width * radius), right, angle(0f) - right, forceMoveTo = false)
                close()
            },
        )
    }
}

/**
 * Darkness on the cover: a little under the status bar and a band along the edge that the light
 * stands out from on bright covers. [dims]: all of it while the seek bar is dragged, where the
 * large time stands on the cover.
 */
@Composable
internal fun CoverShade(ui: PlayerUi, edge: CoverEdge, dims: Boolean) = Spacer(
    Modifier
        .fillMaxSize()
        .graphicsLayer { alpha = ui.open() }
        .clip(edge)
        .drawWithCache {
            val r = size.width * edge.radius
            val band = 40.dp.toPx() / r
            val rim = Brush.radialGradient(
                1f - band to Color.Transparent,
                1f - band / 2 to MyoonColors.Surface.copy(alpha = 0.10f),
                1f to MyoonColors.Surface.copy(alpha = 0.42f),
                center = edge.centre(size),
                radius = r,
            )
            val top = Brush.verticalGradient(
                0f to MyoonColors.Surface.copy(alpha = 0.42f),
                1f to Color.Transparent,
                endY = 104.dp.toPx(),
            )
            onDrawBehind {
                drawRect(top)
                drawRect(rim)
                val dim = if (dims) ui.scrub.dim else 0f
                if (dim > 0f) drawRect(MyoonColors.Surface.copy(alpha = 0.62f * dim))
            }
        },
)
