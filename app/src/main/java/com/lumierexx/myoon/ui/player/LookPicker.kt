// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.ui.components.ArcTrack
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.pressSelectable
import com.lumierexx.myoon.ui.components.rememberNeon
import com.lumierexx.myoon.ui.theme.IconSize
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The looks of Pemutar as small pictures of the song that is playing; the chosen one has a check mark. */
@Composable
internal fun LookPicker(look: PlayerLook, artworkUrl: String?, modifier: Modifier = Modifier, onPick: (PlayerLook) -> Unit) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        PlayerLook.entries.forEach { option ->
            val chosen = option == look
            Column(
                Modifier.pressSelectable(chosen, role = Role.RadioButton, pressedScale = PressScale.Wide) { onPick(option) },
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Box(Modifier.size(108.dp, 150.dp).clip(RoundedCornerShape(Radius.cover))) {
                    LookPicture(option, artworkUrl)
                    if (chosen) {
                        Box(Modifier.align(Alignment.TopEnd).padding(Space.sm).size(24.dp).background(MyoonColors.Primary, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Symbols.Check, null, tint = MyoonColors.OnPrimary, modifier = Modifier.size(IconSize.inline))
                        }
                    }
                }
                Text(
                    stringResource(if (option == PlayerLook.Arc) R.string.look_arc else R.string.look_stage),
                    style = MyoonType.StageTitle,
                    color = if (chosen) MyoonColors.TextPrimary else MyoonColors.TextSecondary,
                )
            }
        }
    }
}

/** Not a copy of the screen: its cover, its light, and bars where the text is. */
@Composable
private fun LookPicture(look: PlayerLook, artworkUrl: String?) {
    val neon by rememberNeon(artworkUrl)
    val edge = if (look == PlayerLook.Arc) CoverEdge(0.5f, 0.85f) else CoverEdge(0.92f, 1.2f)
    CoverGlow(artworkUrl, playing = false, modifier = Modifier.fillMaxSize())
    Artwork(artworkUrl, Modifier.fillMaxWidth().height(COVER), edge, px = 320)
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val centre = edge.centre(Size(size.width, COVER.toPx()))
            val r = size.width * edge.radius
            if (look == PlayerLook.Arc) {
                val line = ArcTrack.under(centre, r, 8.dp.toPx(), size.width - 8.dp.toPx())
                fun part(share: Float, width: Float, color: Color) = drawArc(
                    color, line.startDeg, line.sweepDeg * share, useCenter = false,
                    topLeft = centre - Offset(r, r), size = Size(2 * r, 2 * r), style = Stroke(width.dp.toPx(), cap = StrokeCap.Round),
                )
                part(1f, 1f, Color.White.copy(alpha = 0.32f))
                part(PLAYED, 5f, neon.copy(alpha = 0.35f))
                part(PLAYED, 1.8f, lerp(neon, Color.White, 0.5f))
                drawCircle(Color.White, 3.dp.toPx(), line.pointAt(PLAYED))
                bar(8f, 104f, 44f, 6f, 0.95f)
                bar(8f, 119f, 78f, 8f, 0.95f)
                bar(8f, 132f, 56f, 5f, 0.4f)
            } else {
                val rays = ArcTrack.under(centre, r + 3.dp.toPx(), 8.dp.toPx(), size.width - 8.dp.toPx())
                val here = (RAYS * PLAYED).toInt()
                for (i in 0..RAYS) {
                    val a = rays.angleAt(i / RAYS.toFloat()) * PI / 180
                    val out = Offset(cos(a).toFloat(), sin(a).toFloat())
                    // Longest in the middle of what is played, where the bass is.
                    val long = if (i == here) 9f else if (i < here) 4f + 5f * sin(PI * i / here).toFloat() else 3f
                    val color = if (i == here) Color.White else if (i < here) lerp(neon, Color.White, 0.35f) else Color.White.copy(alpha = 0.32f)
                    drawLine(color, centre + out * rays.radius, centre + out * (rays.radius + long.dp.toPx()), (if (i == here) 2.2f else 1.2f).dp.toPx(), StrokeCap.Round)
                }
                bar(8f, 106f, 62f, 11f, 0.95f)
                bar(8f, 122f, 84f, 11f, 0.95f)
                bar(8f, 138f, 52f, 5f, 0.4f)
            }
        },
    )
}

private fun DrawScope.bar(x: Float, y: Float, width: Float, height: Float, alpha: Float) = drawRoundRect(
    Color.White.copy(alpha = alpha), Offset(x.dp.toPx(), y.dp.toPx()), Size(width.dp.toPx(), height.dp.toPx()), CornerRadius(height.dp.toPx() / 2),
)

private val COVER = 92.dp
private const val PLAYED = 0.42f
private const val RAYS = 24
