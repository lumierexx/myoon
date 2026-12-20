// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.foundation.LocalIndication

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.sign

/**
 * Filter chip of Beranda and Koleksi. Background, outline and label colour move to the
 * new state over 200 ms in the draw phase (the chip is not recomposed per frame).
 */
@Composable
fun FilterChip(text: String, active: Boolean, onClick: () -> Unit) {
    val spec = tween<androidx.compose.ui.graphics.Color>(200)
    val fill = animateColorAsState(if (active) MyoonColors.Primary else MyoonColors.SurfaceSecondary, spec, label = "chipFill")
    val outline = animateColorAsState(if (active) MyoonColors.Primary.copy(alpha = 0f) else MyoonColors.Outline, spec, label = "chipOutline")
    val label = animateColorAsState(if (active) MyoonColors.OnPrimary else MyoonColors.TextSecondary, spec, label = "chipLabel")
    val press = rememberPressSource()
    Box(
        Modifier
            .pressScale(press)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(fill.value, cornerRadius = r)
                val w = 1.dp.toPx()
                drawRoundRect(
                    outline.value,
                    topLeft = Offset(w / 2, w / 2),
                    size = size.copy(width = size.width - w, height = size.height - w),
                    cornerRadius = CornerRadius(size.height / 2 - w / 2),
                    style = Stroke(w),
                )
            }
            .selectable(selected = active, interactionSource = press, indication = LocalIndication.current, role = Role.Tab, onClick = onClick)
            .padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = MyoonType.LabelMd, color = { label.value })
    }
}

/**
 * Switches the list below the chips: the old content fades out (90 ms), the list goes back
 * to the top, the new content fades in while sliding 16 dp from the side of its chip (160 ms).
 * [shown] is what the list renders; the chips use the target straight away.
 * Durations follow the system animation scale (off = instant).
 */
@Stable
class FilterSwap<T>(initial: T) {
    var shown by mutableStateOf(initial)
        internal set
    internal val fade = Animatable(1f)
    internal var entering by mutableStateOf(false)
    internal var direction by mutableStateOf(0f)
}

@Composable
fun <T> rememberFilterSwap(target: T, order: (T) -> Int, listState: LazyListState): FilterSwap<T> {
    val swap = remember { FilterSwap(target) }
    LaunchedEffect(target) {
        if (target == swap.shown) {
            swap.fade.animateTo(1f, tween(120))
            return@LaunchedEffect
        }
        swap.direction = sign((order(target) - order(swap.shown)).toFloat())
        swap.entering = false
        swap.fade.animateTo(0f, tween(90, easing = LinearEasing))
        swap.shown = target
        listState.scrollToItem(0)
        swap.entering = true
        swap.fade.snapTo(0f)
        swap.fade.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
    }
    return swap
}

/**
 * Draws everything under the item [boundaryKey] (the chips row or the sort bar) with the
 * [swap]'s fade and slide; the part above is drawn as is. Draw phase only.
 */
fun Modifier.filterSwap(swap: FilterSwap<*>, listState: LazyListState, boundaryKey: Any): Modifier = drawWithContent {
    val t = swap.fade.value
    if (t >= 1f) {
        drawContent()
        return@drawWithContent
    }
    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == boundaryKey }
    val boundary = (info?.let { it.offset + it.size }?.toFloat() ?: 0f).coerceIn(0f, size.height)
    clipRect(bottom = boundary) { this@drawWithContent.drawContent() }
    val dx = if (swap.entering) (1f - t) * 16.dp.toPx() * swap.direction else 0f
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, boundary, size.width, size.height), Paint().apply { alpha = t })
        clipRect(top = boundary) { translate(left = dx) { this@drawWithContent.drawContent() } }
        canvas.restore()
    }
}
