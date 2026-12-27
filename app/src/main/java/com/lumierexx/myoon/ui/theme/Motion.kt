// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * The one rule for everything that moves: it answers at once, slows down towards its end and
 * does not bounce. Each of these goes on from where things are when it is interrupted; nothing
 * starts over. All follow the system's animation scale.
 */
object Motion {
    /** Small changes in place: a colour, an icon, a switch, a few dp. */
    const val SMALL_MS = 180

    /** One screen, page, look or song taking the place of another. */
    const val SCREEN_MS = 320

    /** The part of [SCREEN_MS] in which the old fades out, where old and new must not overlap. */
    const val OUT_MS = 120

    /** Most of the way in the first third, the rest slowly. */
    val Ease: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    fun <T> small(): TweenSpec<T> = tween(SMALL_MS, easing = Ease)

    fun <T> screen(): TweenSpec<T> = tween(SCREEN_MS, easing = Ease)

    /** What a finger can take hold of, or has just let go: goes on with its speed, about as long as [screen]. */
    fun <T> follow(threshold: T? = null): SpringSpec<T> = spring(Spring.DampingRatioNoBouncy, 380f, threshold)
}
