// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.guava.future
import kotlin.math.min
import android.util.Log
import com.lumierexx.myoon.core.model.Covers

/**
 * Cover art for the media notification and the lock screen, through the app's Coil loader
 * (same cache as the screens). YouTube thumbnails are 16:9 with the picture in the middle,
 * so every cover is cropped to a centred square of at most [SIZE_PX], the shape the system
 * media player expects.
 */
@UnstableApi
class ArtworkBitmapLoader(private val context: Context) : BitmapLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = scope.future {
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size) ?: error("Cannot decode artwork")
        squared(bitmap)
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = scope.future {
        // The larger cover first, then the URL as given, then (videos) the small thumbnail.
        val candidates = listOfNotNull(Covers.sized(uri.toString()), uri.toString(), ytimgFallback(uri)).distinct()
        for (url in candidates) {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(SIZE_PX)
                .precision(Precision.INEXACT)
                // A software bitmap: it is copied into the session and the notification.
                .allowHardware(false)
                .build()
            val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: continue
            val src = image.toBitmap()
            return@future squared(src).also {
                Log.i(TAG, "cover ${src.width}x${src.height} -> ${it.width}x${it.height} (${uri.host}, try ${candidates.indexOf(url) + 1})")
            }
        }
        Log.i(TAG, "cover failed (${uri.scheme}, ${uri.host}, ${candidates.size} tries)")
        error("Cannot load artwork")
    }

    /** "hqdefault" of the same video when another thumbnail of it fails. */
    private fun ytimgFallback(uri: Uri): String? {
        if (uri.host?.endsWith("ytimg.com") != true) return null
        val id = uri.pathSegments.getOrNull(1) ?: return null
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    private fun squared(src: Bitmap): Bitmap {
        // 4:3 video thumbnails (hqdefault, sddefault) hold a 16:9 picture between black bars:
        // the square is taken from the picture only.
        val picture = if (src.width * 3 == src.height * 4) src.width * 9 / 16 else src.height
        val side = min(src.width, picture)
        val cropped = if (src.width == src.height) src else Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        return if (side <= SIZE_PX) cropped else Bitmap.createScaledBitmap(cropped, SIZE_PX, SIZE_PX, true)
    }

    private companion object {
        const val SIZE_PX = 512
        const val TAG = "MyoonArtwork"
    }
}
