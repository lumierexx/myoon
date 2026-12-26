// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.core.animate
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.ui.theme.MyoonColors
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** True when the system "remove animations" setting is on. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * Pemutar's and Lirik's light: the cover's own colours ([CoverLight]), each a soft pool in its
 * own place instead of one blurred mix, so purple and orange stay purple and orange. They are
 * already as dark as text needs. The pools drift slowly (one round per 48 s) while the song
 * plays, keep their places when paused, and stand still in Mode ringan or with "remove
 * animations". Only their layers change (draw phase); no blur.
 *
 * [beat] (0..1, asked once per frame) lets them swell with the bass that sounds at that moment.
 * At its loudest a pool has its full colour, which is still dark: far from a flash.
 */
@Composable
fun CoverGlow(url: String?, playing: Boolean, modifier: Modifier = Modifier, beat: (() -> Float)? = null) {
    val running = playing && !LocalGlass.current.lightMode && !rememberReduceMotion()
    val turn = remember { Animatable(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (true) {
            val from = turn.value % 360f
            turn.snapTo(from)
            turn.animateTo(from + 360f, tween(48_000, easing = LinearEasing))
        }
    }
    val pulse = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running, beat) {
        if (running && beat != null) {
            while (true) withInfiniteAnimationFrameNanos { pulse.floatValue = beat() }
        } else {
            animate(pulse.floatValue, 0f, animationSpec = tween(300)) { v, _ -> pulse.floatValue = v }
        }
    }
    val tones = rememberCoverLight(url)
    val main = tones.first()
    // The two strongest colours stand on the side of the cover they come from.
    val mirrored = tones.size > 1 && main.x > tones[1].x
    @Composable
    fun shown(argb: Int): State<Color> = animateColorAsState(Color(argb), tween(600), label = "light")
    // A cover of one colour is lit unevenly: its other pools are darker.
    val rest = if (tones.size > 1) main.argb else lerp(Color(main.argb), MyoonColors.Surface, 0.5f).toArgb()
    val colors = listOf(shown(main.argb), shown(tones.getOrNull(1)?.argb ?: rest), shown(tones.getOrNull(2)?.argb ?: rest))
    Box(modifier.clipToBounds().clearAndSetSemantics { }.drawBehind { drawRect(lerp(MyoonColors.Surface, colors[0].value, 0.4f)) }) {
        for (i in Pools.indices.reversed()) {
            val pool = Pools[i]
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val way = Math.toRadians(turn.value + pool.phase.toDouble())
                        translationX = size.width * 0.09f * cos(way).toFloat()
                        translationY = size.width * 0.07f * sin(way).toFloat()
                        val s = 1f + BEAT_SCALE * pulse.floatValue
                        scaleX = s
                        scaleY = s
                        alpha = REST_ALPHA + (1f - REST_ALPHA) * pulse.floatValue
                        // One gradient, nothing overlaps: no extra buffer for the opacity.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .drawWithCache {
                        val c = colors[i].value
                        val centre = Offset(size.width * (if (mirrored) 1f - pool.x else pool.x), size.height * pool.y)
                        val radius = size.width * pool.radius
                        val brush = Brush.radialGradient(
                            0f to c, 0.35f to c.copy(alpha = 0.86f), 0.6f to c.copy(alpha = 0.5f), 0.82f to c.copy(alpha = 0.15f), 1f to c.copy(alpha = 0f),
                            center = centre, radius = radius,
                        )
                        onDrawBehind { drawCircle(brush, radius, centre) }
                    },
            )
        }
    }
}

/** Where a colour stands, in shares of the screen; its radius in shares of the width. */
private class Pool(val x: Float, val y: Float, val radius: Float, val phase: Float)

/** Strongest colour first. The lower half counts: Pemutar's cover hides the upper one. */
private val Pools = listOf(Pool(0.05f, 0.56f, 0.95f, 0f), Pool(1.0f, 0.74f, 0.90f, 140f), Pool(0.12f, 1.0f, 0.75f, 250f))

private const val REST_ALPHA = 0.8f
private const val BEAT_SCALE = 0.08f

/** Top colour of each menu while no song is in the player: one hue each, faded into the black page (like a lamp above it). */
object MenuTint {
    val Home = Color(0xFFC08A3E)
    val Search = Color(0xFF3F7FD0)
    val AutoDj = Color(0xFF8B62E0)
    val Collection = Color(0xFF2F9C78)
    val Profile = Color(0xFFB85C7E)

    fun of(tab: DockTab): Color = when (tab) {
        DockTab.Home -> Home
        DockTab.Search -> Search
        DockTab.AutoDj -> AutoDj
        DockTab.Collection -> Collection
    }
}

/**
 * [color] as a gradient from the top edge. It is read only while drawing, so
 * the shell's one animated colour blends over 600 ms without recomposing any screen.
 */
@Composable
fun TopTint(color: () -> Color, modifier: Modifier = Modifier, height: Dp = 440.dp, strength: Float = 0.30f) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                val c = color()
                drawRect(
                    Brush.verticalGradient(
                        0f to c.copy(alpha = strength),
                        0.45f to c.copy(alpha = strength * 0.45f),
                        1f to c.copy(alpha = 0f),
                    ),
                )
            },
    )
}

/**
 * The light at the top of every menu and Profil: the cover colour of the song in the player,
 * or the menu's own colour while there is none. Blends over 600 ms; hand it on unread, so
 * only [TopTint] follows the frames.
 */
@Composable
fun animateAppLight(tab: DockTab, profileOpen: Boolean, hasSong: Boolean, artworkUrl: String?): State<Color> {
    val cover = rememberCoverTarget(artworkUrl)
    val menu = if (profileOpen) MenuTint.Profile else MenuTint.of(tab)
    return animateColorAsState(if (hasSong) cover else menu, tween(600), label = "appLight")
}
