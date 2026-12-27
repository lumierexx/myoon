// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** A page that is on its way out: nothing on it can be touched or read out anymore. */
internal val Leaving = Modifier
    .clearAndSetSemantics {}
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

/**
 * How bright the new one of two see-through things is at [t] (0 to 1) of the change, while the old
 * one is at 1 - [t]. A little ahead, so that the two together are never clearly darker than one.
 */
internal fun arriving(t: Float): Float = t * (2f - t)

/** A page on the pile and how much of it is there. [from]: the side it comes from, 1 for the right. */
@Stable
private class PageLayer<T>(val page: T, val from: Int, start: Float) {
    val shown = Animatable(start)
}

/**
 * Pages that take each other's place. The new one appears on top of the old one, which stays as it
 * is until it is covered, so the screen never gets darker in between. Going back to a page that is
 * still there takes away what lies on it, from the point it had reached.
 *
 * Each page keeps what it remembers (its scroll position, its choices) while another one is shown.
 * [side]: the side the second page comes from when it follows the first, 1 for the right.
 * [solid]: pages with a ground of their own. Without one it is a part of a screen: what lies behind
 * goes on showing, the old part fades away while the new one appears, and each part starts afresh.
 */
@Composable
fun <T : Any> PageSwap(
    target: T,
    modifier: Modifier = Modifier,
    side: (from: T, to: T) -> Int = { _, _ -> 0 },
    solid: Boolean = true,
    background: @Composable () -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    val saved = rememberSaveableStateHolder()
    val pile = remember { mutableStateListOf(PageLayer(target, 0, 1f)) }
    LaunchedEffect(target) {
        val place = pile.indexOfFirst { it.page == target }.takeIf { it >= 0 } ?: run {
            pile += PageLayer(target, side(pile.last().page, target), 0f)
            pile.lastIndex
        }
        val top = pile[place]
        val above = pile.drop(place + 1)
        coroutineScope {
            launch { top.shown.animateTo(1f, Motion.screen()) }
            above.forEach { launch { it.shown.animateTo(0f, Motion.screen()) } }
        }
        pile.retainAll { it === top }
    }
    Box(modifier) {
        pile.forEachIndexed { place, layer ->
            key(layer.page) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (solid) layer.shown.value else arriving(layer.shown.value)
                            if (!solid) for (i in place + 1..pile.lastIndex) alpha *= 1f - pile[i].shown.value
                        }
                        .then(if (solid) Modifier.drawBehind { drawRect(MyoonColors.Surface) } else Modifier)
                        .then(if (layer.page == target) Modifier else Leaving),
                ) {
                    background()
                    Box(Modifier.fillMaxSize().graphicsLayer { translationX = layer.from * (1f - layer.shown.value) * size.width / 12f }) {
                        if (solid) saved.SaveableStateProvider(layer.page) { content(layer.page) } else content(layer.page)
                    }
                }
            }
        }
    }
}
