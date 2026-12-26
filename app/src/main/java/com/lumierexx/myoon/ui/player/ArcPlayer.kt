// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.components.ArcTrack
import com.lumierexx.myoon.ui.components.NEON_TOUCH
import com.lumierexx.myoon.ui.lyrics.PeekSize
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.asin
import kotlin.math.sqrt

/**
 * The look "Busur": a tall cover with a round lower edge, the seek bar glowing along that edge,
 * and below it title, three sung lines, the controls and the capsule. Scrolls only when the
 * screen is too short or the text too large to show it all.
 */
@Composable
internal fun ArcPlayer(ui: PlayerUi, screen: DpSize, modifier: Modifier = Modifier, lyrics: @Composable (PeekSize) -> Unit) {
    val roomy = screen.height >= 720.dp
    val fontScale = LocalDensity.current.fontScale
    // Half of a tall screen, as far as the text below leaves it; otherwise a little less.
    val tall = if (roomy) minOf(screen.height * 0.5f, screen.height - 210.dp - 240.dp * fontScale, 540.dp) else 0.dp
    val cover = maxOf(minOf(screen.height * 0.46f, screen.height - 360.dp).coerceIn(240.dp, 480.dp), tall)
    val peek = when {
        !roomy || fontScale >= 1.6f -> PeekSize.Small
        screen.height >= 840.dp && fontScale < 1.3f -> PeekSize.Large
        else -> PeekSize.Medium
    }
    val radius = screen.width * ARC
    // The rim of the cover ends this much higher at the sides of the screen.
    val shape = remember { BowlShape(ARC) }
    val timeSize = with(LocalDensity.current) { MyoonType.PlayerTime.fontSize.toDp() }
    // The times, from the lowest point of the cover: beside the arc, clear of it however wide they are.
    val times = 10.dp - bowlRise(radius, (screen.width / 2 - ENDS - timeSize * 2.9f).coerceAtLeast(0.dp))
    val below = maxOf(if (roomy) Space.lg else Space.sm, times + timeSize * 1.5f)
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Fills the screen, so the capsule rests at its bottom.
            .heightIn(min = screen.height),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(cover).swipeCover(ui.state, ui.swipe, ui.actions::skipTo)) {
            // Kept as one finished picture: cutting along the arc is worked out by the processor,
            // and would be again for every frame of the light around it.
            Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                PlayerCover(ui, shape, Modifier.fillMaxSize())
                Shade(ui, shape)
            }
            PlayerTopButtons(ui)
            ScrubTime(ui, Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp))
            // Below the ends of the arc, low enough that wide times clear it too.
            Row(
                Modifier
                    .fillMaxWidth()
                    .offset(y = cover + times)
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .padding(horizontal = ENDS),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ElapsedTime(ui)
                TotalTime(ui)
            }
            // Half of its touch band hangs below the cover.
            PlayerNeon(
                ui,
                { size -> ArcTrack.bowl(size.width / 2, size.height - (NEON_TOUCH / 2).toPx(), size.width * ARC, size.width / 2 - ENDS.toPx()) },
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = NEON_TOUCH / 2)
                    .fillMaxWidth()
                    .requiredHeight(bowlRise(radius, screen.width / 2 - ENDS) + NEON_TOUCH),
            )
        }
        Column(Modifier.padding(horizontal = Space.page).padding(top = below)) {
            PlayerError(ui, Modifier.padding(top = Space.sm, bottom = Space.lg))
            SongTitles(ui)
        }
        // What room is left goes between the parts, not all of it above the capsule.
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().then(ui.controls)) { lyrics(peek) }
        Spacer(Modifier.weight(1f))
        PlayerControls(ui, Modifier.padding(top = if (roomy) Space.lg else Space.xs, bottom = if (roomy) Space.lg else Space.sm))
        Spacer(Modifier.weight(1f))
        PlayerCapsule(ui, height = if (roomy) 56.dp else 48.dp)
        Spacer(Modifier.navigationBarsPadding().height(Space.sm))
    }
}

/** Radius of the arc as a share of the width. */
private const val ARC = 0.85f

/** The seek bar stops this far from the sides of the screen. */
private val ENDS = 24.dp

/** How much higher a circle of [radius] is [x] beside its lowest point. */
private fun bowlRise(radius: Dp, x: Dp): Dp = radius - sqrt((radius.value * radius.value - x.value * x.value).coerceAtLeast(0f)).dp

/** A rectangle whose lower edge is the bottom of a circle, [share] of the width in radius. */
private class BowlShape(private val share: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = size.width * share
        val tilt = Math.toDegrees(asin(0.5 / share)).toFloat()
        return Outline.Generic(
            Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                arcTo(Rect(Offset(size.width / 2, size.height - r), r), 90f - tilt, 2 * tilt, forceMoveTo = false)
                close()
            },
        )
    }
}

/**
 * Darkness on the cover: a little under the status bar, a band along the rim that the light
 * stands out from on bright covers, and all of it while the seek bar is dragged.
 */
@Composable
private fun Shade(ui: PlayerUi, shape: Shape) = Spacer(
    Modifier
        .fillMaxSize()
        .graphicsLayer { alpha = ui.open() }
        .clip(shape)
        .drawWithCache {
            val r = size.width * ARC
            val band = 40.dp.toPx() / r
            val rim = Brush.radialGradient(
                1f - band to Color.Transparent,
                1f - band / 2 to MyoonColors.Surface.copy(alpha = 0.10f),
                1f to MyoonColors.Surface.copy(alpha = 0.42f),
                center = Offset(size.width / 2, size.height - r),
                radius = r,
            )
            val top = Brush.verticalGradient(
                0f to MyoonColors.Surface.copy(alpha = 0.42f),
                1f to Color.Transparent,
                endY = 104.dp.toPx(),
            )
            onDrawBehind {
                drawRect(top)
                drawRect(rim)
                val dim = ui.scrub.dim
                if (dim > 0f) drawRect(MyoonColors.Surface.copy(alpha = 0.62f * dim))
            }
        },
)
