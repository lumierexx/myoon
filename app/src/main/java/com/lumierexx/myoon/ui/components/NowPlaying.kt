// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.Radius
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Whether music is sounding right now (provided by the app shell). Read it as late as possible. */
val LocalPlaying = staticCompositionLocalOf<() -> Boolean> { { false } }

/** False while a page lies hidden under another screen: its small animations stop. */
val LocalPageVisible = staticCompositionLocalOf { true }

/** A song's cover in a list; the song that is playing has [EqualizerBars] over it. */
@Composable
fun SongCover(url: String?, isCurrent: Boolean, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val shape = RoundedCornerShape(Radius.cover)
    Box(modifier.size(size)) {
        Artwork(url, Modifier.fillMaxSize(), shape)
        if (isCurrent) {
            Box(Modifier.fillMaxSize().clip(shape).background(MyoonColors.Surface.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                EqualizerBars()
            }
        }
    }
}

/**
 * Three small bars that move while music sounds and rest low when it is paused. Standing
 * still in Mode ringan, with "remove animations" and while the page is hidden. Only the
 * drawing changes. Every frame, not every second one: at half the pace the test phone slows
 * its GPU down and scrolling drops frames.
 */
@Composable
fun EqualizerBars(modifier: Modifier = Modifier) {
    val playing = LocalPlaying.current()
    val moving = playing && LocalPageVisible.current && !LocalGlass.current.lightMode && !rememberReduceMotion()
    val lift = remember { Animatable(if (playing) 1f else 0f) }
    LaunchedEffect(playing) { lift.animateTo(if (playing) 1f else 0f, Motion.small()) }
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = 0L
        while (true) withInfiniteAnimationFrameNanos { now ->
            // Kept within the bars' common period, so the numbers stay small.
            if (last != 0L) seconds = (seconds + (now - last) / 1e9f) % BAR_PERIOD_S
            last = now
        }
    }
    Box(
        modifier.size(20.dp).drawBehind {
            val width = 3.dp.toPx()
            val gap = (size.width - BAR_TURNS.size * width) / (BAR_TURNS.size + 1)
            for (i in BAR_TURNS.indices) {
                val high = barHeight(i, seconds)
                val h = size.height * (BAR_LOW + (high - BAR_LOW) * lift.value)
                drawRoundRect(
                    MyoonColors.Primary,
                    topLeft = Offset(gap + i * (width + gap), (size.height + size.height * BAR_TOP) / 2 - h),
                    size = Size(width, h),
                    cornerRadius = CornerRadius(width / 2),
                )
            }
        },
    )
}

/** Height (0..1 of the box) of bar [i] at [seconds]; repeats every [BAR_PERIOD_S]. */
internal fun barHeight(i: Int, seconds: Float): Float {
    val wave = abs(sin(PI * BAR_TURNS[i] * seconds / BAR_PERIOD_S + i * 0.9)).toFloat()
    return BAR_LOW + (BAR_TOP - BAR_LOW) * wave
}

private const val BAR_LOW = 0.3f
private const val BAR_TOP = 0.85f
private const val BAR_PERIOD_S = 4f

/** Half waves of each bar in one period: whole numbers, so the loop has no jump. */
private val BAR_TURNS = intArrayOf(7, 10, 8)
