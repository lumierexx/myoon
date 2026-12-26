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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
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
 * Pemutar's moving light: the cover, loaded tiny (64 px) and blown up so it reads as a
 * soft wash of its colours, turning slowly (one turn per 48 s) and breathing a little.
 * It moves only while the song plays, keeps its angle when paused, and stands still in
 * Mode ringan or with "remove animations". Only the layer changes (draw phase).
 *
 * [beat] (0..1, asked once per frame) makes it swell with the bass that sounds at that moment.
 * The swell is kept gentle on purpose ([BEAT_ALPHA]): even on a white cover the brightness
 * changes by less than a tenth, well under what counts as flashing.
 */
@Composable
fun CoverGlow(url: String?, playing: Boolean, modifier: Modifier = Modifier, alpha: Float = 0.6f, beat: (() -> Float)? = null) {
    val context = LocalContext.current
    val lightMode = LocalGlass.current.lightMode
    val running = playing && !lightMode && !rememberReduceMotion()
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
    val source = rememberCoverSource(url)
    val address = source.url
    val request = remember(address, source.round) { address?.let { ImageRequest.Builder(context).data(it).size(64).build() } }
    Box(modifier.clipToBounds().clearAndSetSemantics { }) {
        if (request != null) key(source.round) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { source.onError() },
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val angle = turn.value
                        rotationZ = angle
                        // Big enough that the corners never show while it turns.
                        val s = (2.3f + 0.12f * sin(Math.toRadians(angle * 2.0)).toFloat()) * (1 + BEAT_SCALE * pulse.floatValue)
                        scaleX = s
                        scaleY = s
                        this.alpha = alpha + BEAT_ALPHA * pulse.floatValue
                    }
                    .then(if (lightMode) Modifier else Modifier.blur(40.dp)),
            )
        }
    }
}

private const val BEAT_ALPHA = 0.2f
private const val BEAT_SCALE = 0.06f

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
