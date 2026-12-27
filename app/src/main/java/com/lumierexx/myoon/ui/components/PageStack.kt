// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** What lies on what: how much of the pages above each level is there. */
@Stable
class PagePile {
    private val levels = mutableStateMapOf<Int, () -> Float>()

    internal fun put(level: Int, shown: () -> Float) { levels[level] = shown }

    internal fun remove(level: Int) { levels -= level }

    /** 0: nothing lies on [level], 1: it is hidden. Read it while drawing. */
    fun above(level: Int): Float = levels.entries.maxOfOrNull { (l, shown) -> if (l > level) shown() else 0f } ?: 0f
}

/** For what can be covered: makes way a little, gets darker, and is not drawn once it is hidden. */
private fun Modifier.makesWay(above: () -> Float): Modifier = this
    .graphicsLayer { translationX = -above() * size.width / WAY }
    .drawWithContent {
        val hidden = above()
        if (hidden >= 1f) return@drawWithContent
        drawContent()
        if (hidden > 0f) drawRect(MyoonColors.Surface.copy(alpha = DARK * hidden))
    }

/** For what lies at [level] and is no [PageStack]. */
fun Modifier.under(pile: PagePile, level: Int): Modifier = makesWay { pile.above(level) }

/** [page]: as it was last seen, for the time it takes to leave. */
private class StackLayer<T>(var page: T, start: Float) {
    val shown = Animatable(start)
}

/**
 * Pages over each other: the last of [pages] is the one to see. A page that opens comes in from
 * the right, solid, while the one below makes way; closing it is the same backwards, and both can
 * turn around at any point. A page further down keeps what it remembers until it is seen again.
 * [level]: what else is in the [pile] lies under or over all of them.
 */
@Composable
fun <T : Any> PageStack(pages: List<T>, pile: PagePile, level: Int, modifier: Modifier = Modifier, id: (T) -> Any = { it }, content: @Composable (T) -> Unit) {
    val saved = rememberSaveableStateHolder()
    val layers = remember { mutableStateListOf<StackLayer<T>>().apply { pages.lastOrNull()?.let { add(StackLayer(it, 1f)) } } }
    val top = pages.lastOrNull()
    val ids = pages.map(id)
    val known = remember { mutableListOf<Any>().apply { addAll(ids) } }
    LaunchedEffect(top?.let(id)) {
        val wanted = top?.let(id)
        if (wanted != null && layers.none { id(it.page) == wanted }) {
            // Back to a page that was hidden: it is there already, under the one that leaves.
            if (wanted in known) layers.add(0, StackLayer(top, 1f)) else layers += StackLayer(top, 0f)
        }
        val place = layers.indexOfFirst { id(it.page) == wanted }
        val now = layers.toList()
        coroutineScope {
            now.forEachIndexed { i, layer ->
                if (i == place) launch { layer.shown.animateTo(1f, Motion.screen()) }
                // Closed ones leave, and stay out of the way if another one opens meanwhile.
                if (i > place || id(layer.page) !in ids) launch { layer.shown.animateTo(0f, Motion.screen()) }
            }
        }
        layers.retainAll { id(it.page) == wanted }
    }
    LaunchedEffect(ids) {
        (known - ids.toSet()).forEach { saved.removeState(it) }
        known.clear()
        known.addAll(ids)
    }
    DisposableEffect(pile, level) {
        pile.put(level) { layers.maxOfOrNull { it.shown.value } ?: 0f }
        onDispose { pile.remove(level) }
    }
    Box(modifier) {
        layers.forEachIndexed { i, layer ->
            val key = id(layer.page)
            val page = pages.firstOrNull { id(it) == key } ?: layer.page
            SideEffect { layer.page = page }
            key(key) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = (1f - layer.shown.value) * size.width }
                        // Nothing on a page passes a touch on to what lies under it.
                        .then(if (key == top?.let(id)) Modifier.pointerInput(Unit) {} else Leaving)
                        .makesWay { maxOf(pile.above(level), layers.drop(i + 1).maxOfOrNull { it.shown.value } ?: 0f) },
                ) {
                    saved.SaveableStateProvider(key) { content(page) }
                }
            }
        }
    }
}

/** One page that is open or not. */
@Composable
fun PageOver(open: Boolean, pile: PagePile, level: Int, content: @Composable () -> Unit) =
    PageStack(if (open) OPEN else emptyList(), pile, level) { content() }

private val OPEN = listOf("page")

/** The page below moves this part of the width. */
private const val WAY = 5f
private const val DARK = 0.5f
