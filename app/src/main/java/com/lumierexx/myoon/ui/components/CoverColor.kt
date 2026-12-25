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
 * when there is no cover or it is grey. Only the atmosphere (tint, waves, mini-player
 * sheen and its equalizer icon) uses it; buttons and navigation stay silver.
 * Cross-fades in 400 ms like the design's artwork cross-fade.
 */
@Composable
fun rememberCoverAccent(artworkUrl: String?): Color {
    val context = LocalContext.current
    val online = LocalOnline.current
    val target by produceState(initialValue = cachedAccent(artworkUrl) ?: MyoonColors.Primary, artworkUrl) {
        if (artworkUrl == null) {
            value = MyoonColors.Primary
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
            value = MyoonColors.Primary
            if (candidates.none { it.startsWith("http") }) return@produceState
            awaitCoverRetry(online, round++)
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
        value = if (argb == 0) MyoonColors.Primary else Color(argb)
    }
    val animated: State<Color> = animateColorAsState(target, tween(400), label = "coverAccent")
    return animated.value
}

private fun cachedAccent(url: String?): Color? {
    url ?: return null
    val argb = accents.get(url) ?: return null
    return if (argb == 0) MyoonColors.Primary else Color(argb)
}

private const val SAMPLE = 32
