// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import com.lumierexx.myoon.ui.theme.Motion

/**
 * One thing taking the place of another, for text above all: the old one fades out, then the new
 * one fades in, together as long as [Motion.SCREEN_MS]. Never both at once, so letters do not
 * lie on top of each other. Another change halfway goes on from the brightness it has.
 */
@Stable
class Swap<T>(first: T) {
    /** What to show now: still the old one while it fades out. */
    var shown by mutableStateOf(first)
        internal set
    internal val light = Animatable(1f)
    val modifier: Modifier = Modifier.graphicsLayer { alpha = light.value }
}

/** [id]: what makes it another thing. With the same one, [target] is shown as it is, at once. */
@Composable
fun <T> rememberSwap(target: T, id: (T) -> Any? = { it }): Swap<T> {
    val swap = remember { Swap(target) }
    val now = id(target)
    val latest by rememberUpdatedState(target)
    if (id(swap.shown) == now) SideEffect { swap.shown = target }
    LaunchedEffect(now) {
        if (id(swap.shown) != now) {
            swap.light.animateTo(0f, tween(Motion.OUT_MS, easing = LinearEasing))
            swap.shown = latest
        }
        if (swap.light.value < 1f) swap.light.animateTo(1f, tween(Motion.SCREEN_MS - Motion.OUT_MS, easing = Motion.Ease))
    }
    return swap
}

/** A cover that is followed by another one: the new one fades in over the old one, which stays until then. */
@Composable
fun ChangingArtwork(url: String?, modifier: Modifier, shape: Shape) = AnimatedContent(
    targetState = url,
    transitionSpec = { fadeIn(Motion.screen()) togetherWith ExitTransition.KeepUntilTransitionsFinished using null },
    modifier = modifier,
    label = "cover",
) { Artwork(it, Modifier.fillMaxSize(), shape) }
