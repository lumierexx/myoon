// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lumierexx.myoon.core.discover.CoverAccent
import com.lumierexx.myoon.core.model.Covers
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Accents already computed, by artwork URL (0 = grey cover, stays silver). */
private val accents = LruCache<String, Int>(128)

/**
 * The atmosphere colour of [artworkUrl]: the cover's muted dominant hue, or silver
 * when there is no cover or it is grey. Only the atmosphere (the light at the top of the
 * app, Pemutar, the mini player's sheen) uses it; buttons and navigation stay white.
 * Cross-fades in 400 ms like the design's artwork cross-fade.
 */
@Composable
fun rememberCoverAccent(artworkUrl: String?): Color =
    animateColorAsState(rememberCoverTarget(artworkUrl), tween(400), label = "coverAccent").value

/** The cover's colour as light: the same hue, bright and clear; silver stays silver. */
@Composable
internal fun rememberNeon(artworkUrl: String?): State<Color> =
    animateColorAsState(neonOf(rememberCoverTarget(artworkUrl)), tween(400), label = "neon")

internal fun neonOf(accent: Color): Color {
    if (accent == MyoonColors.Silver) return accent
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    return Color.hsv(hsv[0], hsv[1].coerceIn(0.55f, 0.75f), 1f)
}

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
        val candidates = Covers.candidates(artworkUrl)
        var result: SuccessResult? = null
        var round = 0
        while (true) {
            for (url in candidates) {
                val request = ImageRequest.Builder(context).data(url).size(SAMPLE, SAMPLE).allowHardware(false).build()
                result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                if (result != null) break
            }
            if (result != null) break
            value = MyoonColors.Silver
            awaitCoverRetry(online, if (candidates.any { it.startsWith("http") }) round++ else 1)
        }
        val image = checkNotNull(result).image
        val argb = withContext(Dispatchers.Default) {
            val bitmap = image.toBitmap()
            val small = if (bitmap.width > SAMPLE || bitmap.height > SAMPLE) Bitmap.createScaledBitmap(bitmap, SAMPLE, SAMPLE, true) else bitmap
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            CoverAccent.fromPixels(pixels) ?: 0
        }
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

private const val SAMPLE = 32
