// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.foundation.LocalIndication

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.sign

/**
 * Chip: a flat pill, lighter with bright text when active. The colours move to the new state
 * in the draw phase (the chip is not recomposed per frame). [toggle]: can be
 * switched off again (Suasana), so TalkBack calls it a switch instead of a tab.
 */
@Composable
fun FilterChip(text: String, active: Boolean, toggle: Boolean = false, onClick: () -> Unit) {
    val spec = Motion.small<androidx.compose.ui.graphics.Color>()
    val fill = animateColorAsState(if (active) MyoonColors.Active else MyoonColors.Card, spec, label = "chipFill")
    val label = animateColorAsState(if (active) MyoonColors.TextPrimary else MyoonColors.TextSecondary, spec, label = "chipLabel")
    val press = rememberPressSource()
    Box(
        Modifier
            .pressScale(press)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(fill.value) }
            .then(
                if (toggle) {
                    Modifier.toggleable(active, press, LocalIndication.current, role = Role.Switch) { onClick() }
                } else {
                    Modifier.selectable(active, press, LocalIndication.current, role = Role.Tab, onClick = onClick)
                },
            )
            .padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = MyoonType.LabelMd, color = { label.value })
    }
}

/**
 * Switches the list below the chips: the new content appears, sliding 16 dp from the side of its
 * chip, while a photo of the old one fades away in the same place. The list goes back to the top.
 * [shown] is what the list renders; the chips use the target straight away.
 * Durations follow the system animation scale (off = instant).
 */
@Stable
class FilterSwap<T>(initial: T) {
    var shown by mutableStateOf(initial)
        internal set
    internal val come = Animatable(1f)
    internal var direction = 0f

    /** A photo of the old content. Not its layer: that one would go on showing what the list shows. */
    internal var old by mutableStateOf<ImageBitmap?>(null)

    /** Set until the next frame is drawn: where to put what is on the screen now. */
    internal var taking by mutableStateOf<GraphicsLayer?>(null)
    internal var taken = false
}

@Composable
fun <T> rememberFilterSwap(target: T, order: (T) -> Int, listState: LazyListState): FilterSwap<T> {
    val swap = remember { FilterSwap(target) }
    val graphics = LocalGraphicsContext.current
    LaunchedEffect(target) {
        if (target != swap.shown) {
            swap.old = swap.photo(graphics)
            swap.direction = sign((order(target) - order(swap.shown)).toFloat())
            swap.come.snapTo(0f)
            swap.shown = target
            listState.scrollToItem(0)
        }
        swap.come.animateTo(1f, Motion.small())
        swap.old = null
    }
    return swap
}

/** The part below the chips as it is on the screen now, or null when it is not being drawn. */
private suspend fun FilterSwap<*>.photo(graphics: GraphicsContext): ImageBitmap? {
    val layer = graphics.createGraphicsLayer()
    try {
        taken = false
        taking = layer
        // Two frames at most: a list that lies hidden has nothing to wait for.
        repeat(2) { if (!taken) withFrameNanos {} }
        return if (taken && layer.size.width > 0 && layer.size.height > 0) layer.toImageBitmap() else null
    } finally {
        taking = null
        graphics.releaseGraphicsLayer(layer)
    }
}

/**
 * Draws everything under the item [boundaryKey] (the chips row or the sort bar) as the [swap] has
 * it: the new content over the fading photo of the old. The part above is drawn as is. Draw phase only.
 */
fun Modifier.filterSwap(swap: FilterSwap<*>, listState: LazyListState, boundaryKey: Any): Modifier = drawWithContent {
    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == boundaryKey }
    val top = (info?.let { it.offset + it.size }?.toFloat() ?: 0f).coerceIn(0f, size.height)
    // Worked out here: while a layer is recorded, asking this scope for its density never ends.
    val slide = 16.dp.toPx()
    fun DrawScope.below() {
        val t = swap.come.value
        swap.old?.let { drawImage(it, Offset(0f, top), alpha = 1f - t) }
        if (t >= 1f) {
            clipRect(top = top) { this@drawWithContent.drawContent() }
        } else {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(0f, top, size.width, size.height), Paint().apply { alpha = arriving(t) })
                clipRect(top = top) { translate(left = (1f - t) * slide * swap.direction) { this@drawWithContent.drawContent() } }
                canvas.restore()
            }
        }
    }
    val layer = swap.taking
    if (layer != null && !swap.taken) {
        layer.record(IntSize(size.width.toInt(), (size.height - top).toInt())) { translate(top = -top) { this@drawWithContent.below() } }
        swap.taken = true
    }
    if (swap.come.value >= 1f && swap.old == null) {
        drawContent()
    } else {
        clipRect(bottom = top) { this@drawWithContent.drawContent() }
        below()
    }
}
