// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.kyant.backdrop.Backdrop
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlin.math.cos
import kotlin.math.sin

/**
 * Where glass panels blur from, and whether "Mode ringan" turned blur off.
 * Null state (previews, tests): glass falls back to the solid surface.
 * [liquid]: the page the dock refracts, when [LiquidGlass] is available; else null.
 * [lens]: draw that liquid glass in the drag lens style (see [lensGlass]).
 */
data class GlassEnvironment(
    val hazeState: HazeState?,
    val lightMode: Boolean,
    val liquid: Backdrop? = null,
    /** Lens style (strong refraction, thin rainbow rim): dock, mini player, Pemutar's buttons, menus. Cards keep the softer glass. */
    val lens: Boolean = false,
)

val LocalGlass = compositionLocalOf { GlassEnvironment(hazeState = null, lightMode = false) }

/**
 * `.silver-glass` base over a 28 px backdrop blur: rgba(18, 18, 22, 0.58) as designed
 * (the user asked for more see-through glass again after it was raised to 0.70).
 */
private val GlassBase = Color(18, 18, 22).copy(alpha = 0.58f)

/** 1 dp rim, a little brighter along the top edge; no glow. */
private val GlassRim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.12f)))

/** Default `.silver-glass` sheen: 135deg, white 11% → white 3% (45%) → silver 6%. */
private val DefaultSheen = listOf(
    0f to Color.White.copy(alpha = 0.11f),
    0.45f to Color.White.copy(alpha = 0.03f),
    1f to MyoonColors.Primary.copy(alpha = 0.06f),
)

/**
 * Dock glass (menu and mini player): darker and calmer than the silver panels, an even
 * thin grey rim, no inner top light and only a faint sheen, as in the reference
 * photos the user picked for the dock.
 */
data class GlassLook(val base: Color, val rim: Brush, val innerLight: Boolean)

val SilverLook = GlassLook(GlassBase, GlassRim, innerLight = true)

val DockLook = GlassLook(
    // See-through smoke: the blur keeps labels readable, colours behind show through.
    base = Color(12, 12, 14).copy(alpha = 0.55f),
    rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.10f))),
    innerLight = false,
)

/** Menu sheen: dark glass with a soft silver cast (135°). */
val MenuSheen = listOf(
    0f to Color.White.copy(alpha = 0.07f),
    0.45f to Color.White.copy(alpha = 0.015f),
    1f to MyoonColors.Primary.copy(alpha = 0.05f),
)

/** Builds a CSS `linear-gradient(<deg>, …)` brush for a box of any size. */
fun cssLinearGradient(degrees: Float, stops: List<Pair<Float, Color>>): Brush =
    object : androidx.compose.ui.graphics.ShaderBrush() {
        override fun createShader(size: androidx.compose.ui.geometry.Size): androidx.compose.ui.graphics.Shader {
            // CSS angles: 0deg points up, clockwise. Gradient line length covers the box corners.
            val rad = Math.toRadians(degrees.toDouble())
            val dx = sin(rad).toFloat()
            val dy = -cos(rad).toFloat()
            val half = (kotlin.math.abs(size.width * dx) + kotlin.math.abs(size.height * dy)) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            return androidx.compose.ui.graphics.LinearGradientShader(
                from = center - Offset(dx, dy) * half,
                to = center + Offset(dx, dy) * half,
                colors = stops.map { it.second },
                colorStops = stops.map { it.first },
            )
        }
    }

/**
 * The design's Silver Frosted Glass, reserved for the dock, the mini player
 * and small floating actions over artwork:
 * blur 28 px, 1 px rim white 24 %, inner top light white 30 %, inner bottom
 * light white 6 %, drop shadow 0 16 36 black 65 %. Without blur (API < 31) it is
 * see-through smoke ([SeeThroughSmoke]); solid #121214 only in "Mode ringan".
 */
@Composable
fun Modifier.silverGlass(
    shape: Shape,
    sheen: List<Pair<Float, Color>> = DefaultSheen,
    sheenDegrees: Float = 135f,
    look: GlassLook = SilverLook,
): Modifier {
    val env = LocalGlass.current
    // Liquid glass wherever a backdrop is provided (Android 13+, not Mode ringan).
    val liquid = env.liquid
    if (liquid != null && LiquidGlass.available(env.lightMode)) {
        return if (env.lens) {
            lensGlass(liquid, shape, sheen, sheenDegrees, tint = look.base.copy(alpha = look.base.alpha * 0.85f))
        } else {
            liquidGlass(liquid, shape, sheen, sheenDegrees, tint = look.base.copy(alpha = look.base.alpha * 0.8f))
        }
    }
    val blur = env.hazeState != null && !env.lightMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val style = HazeBlurStyle {
        blurEnabled(true)
        blurRadius(28.dp)
        noiseFactor(0f)
        backgroundColor(MyoonColors.Surface)
        colorEffects(listOf(HazeColorEffect.tint(look.base)))
        fallbackColorEffect(HazeColorEffect.tint(MyoonColors.SurfaceSecondary))
    }
    // Android 8–11 (no blur): see-through smoke instead, with a lighter shadow so the inside
    // stays see-through. Mode ringan keeps the solid surface.
    val seeThrough = !blur && !env.lightMode
    return this
        .dropShadow(shape, Shadow(radius = 36.dp, color = Color.Black, offset = DpOffset(0.dp, 16.dp), alpha = if (seeThrough) 0.3f else 0.65f))
        .clip(shape)
        .then(
            when {
                blur -> Modifier.hazeBlur(input = HazeInput.Sources(env.hazeState), style = style)
                seeThrough -> Modifier.background(SeeThroughSmoke)
                else -> Modifier.background(MyoonColors.SurfaceSecondary)
            },
        )
        .background(cssLinearGradient(sheenDegrees, sheen))
        .then(
            if (look.innerLight) {
                Modifier
                    .innerShadow(shape, Shadow(radius = 0.dp, color = Color.White, offset = DpOffset(0.dp, 1.dp), alpha = 0.30f))
                    .innerShadow(shape, Shadow(radius = 0.dp, color = Color.White, offset = DpOffset(0.dp, (-1).dp), alpha = 0.06f))
            } else {
                Modifier
            },
        )
        .border(1.dp, look.rim, shape)
}

/** Glass without blur (Android 8–11): dark smoke that lets the page show through faintly. */
private val SeeThroughSmoke = Color(18, 18, 22).copy(alpha = 0.82f)

/**
 * Glass for controls inside a page (round header buttons, search fields, chips, tiles),
 * in the dock's lens style: the page background refracted with depth and a thin rainbow
 * rim, under a [fill] smoke. Android 8–12: see-through [fill] smoke with a light rim
 * (no blur). Mode ringan: the solid [fill] with a 1 dp [outline].
 */
@Composable
fun Modifier.glassControl(
    shape: Shape,
    fill: Color = MyoonColors.SurfaceSecondary,
    outline: Color = MyoonColors.Outline,
): Modifier {
    val env = LocalGlass.current
    val liquid = env.liquid
    return when {
        liquid != null && LiquidGlass.available(env.lightMode) ->
            lensGlass(liquid, shape, DefaultSheen, 135f, tint = fill.copy(alpha = 0.5f))
        env.lightMode -> background(fill, shape).border(1.dp, outline, shape)
        else -> background(fill.copy(alpha = 0.82f), shape)
            .background(cssLinearGradient(135f, DefaultSheen), shape)
            .border(1.dp, if (outline == MyoonColors.Outline) GlassRim else SolidColor(outline), shape)
    }
}
