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
        val request = ImageRequest.Builder(context)
            .data(com.lumierexx.myoon.core.model.Covers.sized(uri.toString()))
            .size(SIZE_PX)
            .precision(Precision.INEXACT)
            // A software bitmap: it is copied into the session and the notification.
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val image = (result as? SuccessResult)?.image ?: run {
            android.util.Log.i("MyoonArtwork", "cover failed (${uri.scheme})")
            error("Cannot load artwork")
        }
        squared(image.toBitmap()).also { android.util.Log.i("MyoonArtwork", "cover ${it.width}x${it.height} (${uri.scheme})") }
    }

    private fun squared(src: Bitmap): Bitmap {
        val side = min(src.width, src.height)
        val cropped = if (src.width == src.height) src else Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        return if (side <= SIZE_PX) cropped else Bitmap.createScaledBitmap(cropped, SIZE_PX, SIZE_PX, true)
    }

    private companion object {
        const val SIZE_PX = 512
    }
}
