// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Lirik opening out of the "Pratinjau lirik" card: at [progress] 0 the screen is clipped
 * to the card's bounds ([from], in window coordinates) with the card's corners, and its
 * content starts at the card's top; at 1 it fills the screen. The header (small cover and
 * title) therefore travels from the card up to its place, and the rest is revealed as the
 * box grows. The screen fades in over the first third so the glass card under it hands
 * over without a dark flash. Everything happens in the layer (draw phase).
 *
 * [fadeSpeed]: the screen is opaque after 1/fadeSpeed of the way.
 *
 * Without known card bounds, it rises a little from below and fades instead.
 */
internal fun Modifier.expandFromCard(progress: () -> Float, from: () -> Rect?, cardCorner: Dp, fadeSpeed: Float = 3f): Modifier {
    var origin = Offset.Zero
    return this
        .onPlaced { origin = it.positionInWindow() }
        .graphicsLayer {
            val p = progress()
            val card = from()?.translate(-origin)
            alpha = (p * fadeSpeed).coerceIn(0f, 1f)
            if (card == null || card.isEmpty) {
                translationY = (1f - p) * size.height * 0.06f
                clip = false
                shape = RectangleShape
                return@graphicsLayer
            }
            translationY = 0f
            val box = lerp(card, Rect(Offset.Zero, size), p)
            val corner = cardCorner.toPx() * (1f - p)
            clip = p < 1f
            shape = BoxShape(box, corner)
        }
        .graphicsLayer {
            // The content's top follows the box's top.
            val card = from()?.translate(-origin)
            translationY = if (card == null || card.isEmpty) 0f else card.top * (1f - progress())
        }
}

private class BoxShape(private val box: Rect, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(box, CornerRadius(corner)))
}
