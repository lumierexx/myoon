// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlin.math.abs

/** One SVG stroke of the background lines: cubic segments in a 480-wide viewBox. */
data class WaveStroke(val y0: Float, val segments: List<FloatArray>, val color: Color, val width: Float)

/** Line sets used by the screens (viewBox 480 × height). */
object WaveSets {
    /** Cari, Tentang: 480 × 220, 2 lines. */
    val Two220 = listOf(
        WaveStroke(150f, listOf(floatArrayOf(60f, 100f, 150f, 170f, 240f, 110f), floatArrayOf(330f, 50f, 410f, 110f, 510f, 40f)), MyoonColors.Primary, 1.1f),
        WaveStroke(178f, listOf(floatArrayOf(70f, 128f, 160f, 198f, 250f, 138f), floatArrayOf(340f, 78f, 420f, 138f, 510f, 68f)), Color(0xFF99999F), 0.9f),
    )

    /** Beranda: 480 × 240, 3 lines. */
    val Three240 = listOf(
        WaveStroke(160f, listOf(floatArrayOf(60f, 110f, 150f, 180f, 240f, 120f), floatArrayOf(330f, 60f, 410f, 120f, 510f, 50f)), MyoonColors.Primary, 1.1f),
        WaveStroke(188f, listOf(floatArrayOf(70f, 138f, 160f, 208f, 250f, 148f), floatArrayOf(340f, 88f, 420f, 148f, 510f, 78f)), Color(0xFF99999F), 0.9f),
        WaveStroke(216f, listOf(floatArrayOf(80f, 166f, 170f, 236f, 260f, 176f), floatArrayOf(350f, 116f, 430f, 176f, 510f, 106f)), MyoonColors.Primary, 0.7f),
    )

    /** Pemutar: 480 × 240, 2 lines; the first takes the cover colour. */
    fun player(accent: Color) = listOf(
        WaveStroke(160f, listOf(floatArrayOf(60f, 110f, 150f, 180f, 240f, 120f), floatArrayOf(330f, 60f, 410f, 120f, 510f, 50f)), accent, 1.15f),
        WaveStroke(190f, listOf(floatArrayOf(70f, 140f, 160f, 210f, 250f, 150f), floatArrayOf(340f, 90f, 420f, 150f, 510f, 80f)), MyoonColors.Primary, 0.9f),
    )
}

/** False while something opaque covers the screen (Pemutar over the tabs): the lines stop drifting. */
val LocalBackdropVisible = staticCompositionLocalOf { true }

/**
 * The subtle diagonal silver lines behind screen headers
 * (`.silver-wave-anim`: rotate −14°, scale 1.15, drifting over 14 s).
 * Static when the system "remove animations" setting is on. The drift only
 * touches the layer (draw phase, no recomposition) and pauses where it is while
 * [animate] is false (e.g. during a scroll) or the screen is covered.
 */
@Composable
fun BackgroundWaves(
    strokes: List<WaveStroke>,
    areaHeight: Dp,
    svgHeight: Dp,
    opacity: Float,
    modifier: Modifier = Modifier,
    topOffset: Dp = 0.dp,
    animate: Boolean = true,
) {
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val driftAnim = remember { Animatable(0f) }
    val forward = remember { booleanArrayOf(true) }
    val running = !reduceMotion && animate && LocalBackdropVisible.current
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        // Ping-pong 0 ↔ 1, 7 s each way, resuming from where it paused.
        while (true) {
            val target = if (forward[0]) 1f else 0f
            val ms = (7_000 * abs(target - driftAnim.value)).toInt().coerceAtLeast(1)
            driftAnim.animateTo(target, tween(ms, easing = FastOutSlowInEasing))
            forward[0] = !forward[0]
        }
    }
    val drift by driftAnim.asState()
    Box(
        modifier
            .offset(y = topOffset)
            .fillMaxWidth()
            .height(areaHeight)
            .clipToBounds()
            .clearAndSetSemantics { },
        contentAlignment = Alignment.TopStart,
    ) {
        Canvas(
            Modifier
                // -ml-xl mt-sm
                .offset(x = (-24).dp, y = 8.dp)
                .requiredSize(480.dp, svgHeight)
                .graphicsLayer {
                    rotationZ = -14f
                    val s = 1.15f + 0.03f * drift
                    scaleX = s
                    scaleY = s
                    translationX = (-14).dp.toPx() * drift
                    translationY = 8.dp.toPx() * drift
                    alpha = opacity
                },
        ) {
            val unit = size.width / 480f
            strokes.forEach { w ->
                val path = Path().apply {
                    moveTo(-30f * unit, w.y0 * unit)
                    w.segments.forEach { c -> cubicTo(c[0] * unit, c[1] * unit, c[2] * unit, c[3] * unit, c[4] * unit, c[5] * unit) }
                }
                drawPath(path, w.color, style = Stroke(width = w.width * unit))
            }
        }
    }
}
