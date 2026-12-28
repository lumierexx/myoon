// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import com.lumierexx.myoon.core.discover.CoverCrop
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lumierexx.myoon.core.discover.CoverAccent
import com.lumierexx.myoon.core.discover.CoverFrame
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.core.model.Covers
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Accents already computed, by artwork URL (0 = grey cover, stays silver). */
private val accents = LruCache<String, Int>(128)

/**
 * The atmosphere colour of [artworkUrl]: the cover's muted dominant hue, or silver
 * when there is no cover or it is grey. Only the atmosphere (the light at the top of the
 * app, Pemutar, the mini player's sheen) uses it; buttons and navigation stay white.
 * Changes together with the cover.
 */
@Composable
fun rememberCoverAccent(artworkUrl: String?): Color =
    animateColorAsState(rememberCoverTarget(artworkUrl), Motion.screen(), label = "coverAccent").value

/** The cover's colour as light: the same hue, bright and clear; silver stays silver. */
@Composable
internal fun rememberNeon(artworkUrl: String?): State<Color> =
    animateColorAsState(neonOf(rememberCoverTarget(artworkUrl)), Motion.screen(), label = "neon")

internal fun neonOf(accent: Color): Color {
    if (accent == MyoonColors.Silver) return accent
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    return Color.hsv(hsv[0], hsv[1].coerceIn(0.55f, 0.75f), 1f)
}

/**
 * [neon] for a bright cover, [bright] of the way (0..1): light cannot be seen on white, a strong
 * deep colour can. A cover without a colour of its own gets [PlainInk].
 */
internal fun inkOf(neon: Color, bright: Float): Color {
    if (bright <= 0f) return neon
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(neon.toArgb(), hsv)
    var ink = PlainInk
    if (hsv[1] >= 0.15f) {
        // A deep yellow is a muddy olive: a warm orange instead.
        val hue = if (hsv[0] in 28f..75f) 28f else hsv[0]
        // Green and cyan are bright by nature: deeper until they stand out from white.
        var value = 0.95f
        do {
            ink = Color.hsv(hue, 0.92f, value)
            value -= 0.05f
        } while (ink.luminance() > 0.30f && value >= 0.6f)
    }
    return lerp(neon, ink, bright)
}

/** Deep enough to stand out from white; a light blue would drown in it. */
private val PlainInk = Color(0xFF2F6BFF)

/** How far a cover whose lower edge is this bright ([CoverLight.rim]) needs ink instead of light. */
internal fun inkShare(rim: Float): Float = ((rim - 0.5f) / 0.2f).coerceIn(0f, 1f)

/** The colour [rememberCoverAccent] is on its way to; changes once per cover, never per frame. */
@Composable
internal fun rememberCoverTarget(artworkUrl: String?): Color {
    val context = LocalContext.current
    val online = LocalOnline.current
    val target by produceState(initialValue = cachedAccent(artworkUrl) ?: MyoonColors.Silver, artworkUrl) {
        if (artworkUrl == null) {
            value = MyoonColors.Silver
            return@produceState
        }
        cachedAccent(artworkUrl)?.let { value = it; return@produceState }
        val argb = awaitCover(online, onMissing = { value = MyoonColors.Silver }) {
            Covers.candidates(artworkUrl).firstNotNullOfOrNull { coverPixels(context, it, SAMPLE) }
        }.let { CoverAccent.fromPixels(it.argb) ?: 0 }
        accents.put(artworkUrl, argb)
        value = if (argb == 0) MyoonColors.Silver else Color(argb)
    }
    return target
}

private fun cachedAccent(url: String?): Color? {
    url ?: return null
    val argb = accents.get(url) ?: return null
    return if (argb == 0) MyoonColors.Silver else Color(argb)
}

/** A small copy of a cover, ARGB row by row. */
internal class CoverPixels(val argb: IntArray, val width: Int, val height: Int)

/** Loads [url] with at most [px] pixels to a side; null when it cannot be had. */
internal suspend fun coverPixels(context: Context, url: String, px: Int): CoverPixels? {
    val request = ImageRequest.Builder(context).data(url).size(px * 4, px * 4).allowHardware(false).build()
    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
    return withContext(Dispatchers.Default) { image.toBitmap().pixels(px) }
}

/** A copy with at most [px] pixels to a side. Brought down by halves: one big step skips pixels, and thin writing turns into noise. */
internal fun Bitmap.pixels(px: Int): CoverPixels {
    var bitmap = this
    while (maxOf(bitmap.width, bitmap.height) >= px * 2 && minOf(bitmap.width, bitmap.height) >= 2) {
        bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true)
    }
    val side = maxOf(bitmap.width, bitmap.height)
    val small = if (side > px) {
        Bitmap.createScaledBitmap(bitmap, (bitmap.width * px / side).coerceAtLeast(1), (bitmap.height * px / side).coerceAtLeast(1), true)
    } else bitmap
    return CoverPixels(IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }, small.width, small.height)
}

/** Asks [load] again whenever a missing cover is worth another try. */
private suspend fun awaitCover(online: StateFlow<Int>, onMissing: () -> Unit, load: suspend () -> CoverPixels?): CoverPixels {
    var round = 0
    while (true) {
        load()?.let { return it }
        onMissing()
        awaitCoverRetry(online, round++)
    }
}

/** Works out every colour of a cover before it is shown, so that they change together with it. */
internal suspend fun prepareCover(context: Context, artworkUrl: String) {
    if (accents.get(artworkUrl) != null && lights.get(artworkUrl) != null && rims.get(artworkUrl) != null) return
    val pixels = Covers.candidates(artworkUrl).firstNotNullOfOrNull { coverPixels(context, it, SAMPLE) } ?: return
    withContext(Dispatchers.Default) {
        accents.put(artworkUrl, CoverAccent.fromPixels(pixels.argb) ?: 0)
        lights.put(artworkUrl, CoverLight.tones(pixels.argb, pixels.width).ifEmpty { NoCoverLight })
        rims.put(artworkUrl, CoverLight.rim(pixels.argb, pixels.width))
    }
}

/** Lights already computed, by artwork URL. */
private val lights = LruCache<String, List<CoverLight.Tone>>(128)

/** The colours [artworkUrl] throws on the page behind it; silver light without a cover. The last ones stay until these are known. */
@Composable
internal fun rememberCoverLight(artworkUrl: String?): List<CoverLight.Tone> {
    val context = LocalContext.current
    val online = LocalOnline.current
    val light by produceState(artworkUrl?.let(lights::get) ?: NoCoverLight, artworkUrl) {
        (if (artworkUrl == null) NoCoverLight else lights.get(artworkUrl))?.let { value = it }
        if (artworkUrl == null || lights.get(artworkUrl) != null) return@produceState
        val pixels = awaitCover(online, onMissing = { value = NoCoverLight }) { Covers.candidates(artworkUrl).firstNotNullOfOrNull { coverPixels(context, it, SAMPLE) } }
        value = withContext(Dispatchers.Default) { CoverLight.tones(pixels.argb, pixels.width) }.ifEmpty { NoCoverLight }
            .also { lights.put(artworkUrl, it) }
    }
    return light
}

/** Brightness already measured, by artwork URL. */
private val rims = LruCache<String, Float>(128)

/** [CoverLight.rim] of [artworkUrl]; until it is known the last one, or 0. */
@Composable
internal fun rememberCoverRim(artworkUrl: String?): Float {
    val context = LocalContext.current
    val rim by produceState(artworkUrl?.let(rims::get) ?: 0f, artworkUrl) {
        (if (artworkUrl == null) 0f else rims.get(artworkUrl))?.let { value = it }
        if (artworkUrl == null || rims.get(artworkUrl) != null) return@produceState
        val pixels = Covers.candidates(artworkUrl).firstNotNullOfOrNull { coverPixels(context, it, SAMPLE) }
        if (pixels == null) {
            value = 0f
            return@produceState
        }
        value = CoverLight.rim(pixels.argb, pixels.width).also { rims.put(artworkUrl, it) }
    }
    return rim
}

internal val NoCoverLight = listOf(CoverLight.Tone(0xFF26272A.toInt(), 0.5f))

/** Frames already found, by the address of the image itself: the bars are in that file only. */
private val frames = LruCache<String, CoverFrame>(128)

/** The picture inside the image at [address], without baked-in black bars; the whole image until that is known. */
@Composable
internal fun rememberCoverFrame(address: String?): CoverFrame {
    val context = LocalContext.current
    val frame by produceState(address?.let(frames::get) ?: CoverFrame.WHOLE, address) {
        value = address?.let(frames::get) ?: CoverFrame.WHOLE
        if (address == null || frames.get(address) != null) return@produceState
        val pixels = coverPixels(context, address, FRAME_SAMPLE) ?: return@produceState
        value = withContext(Dispatchers.Default) { CoverFrame.detect(pixels.argb, pixels.width, pixels.height) }.also { frames.put(address, it) }
    }
    return frame
}

/** Crops already worked out, like [frames]. */
private val crops = LruCache<String, CoverCrop>(64)

/** Where the writing is in the picture at [address]; null until that is known, or when it cannot be told. */
@Composable
internal fun rememberCoverCrop(address: String?): CoverCrop? {
    val context = LocalContext.current
    val crop by produceState(address?.let(crops::get), address) {
        value = address?.let(crops::get)
        if (address == null || value != null) return@produceState
        val pixels = coverPixels(context, address, FRAME_SAMPLE) ?: return@produceState
        value = withContext(Dispatchers.Default) { CoverCrop.of(pixels.argb, pixels.width, pixels.height) }?.also { crops.put(address, it) }
    }
    return crop
}

internal const val SAMPLE = 32

/** Fine enough for bars of two or three percent. */
internal const val FRAME_SAMPLE = 256
