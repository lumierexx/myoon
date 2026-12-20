// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.device

import android.media.MediaMetadataRetriever
import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.Buffer
import okio.FileSystem

/**
 * Cover of a device song: the picture embedded in the file's tags, read on the device
 * from its MediaStore URI (`content://media/.../audio/media/<id>`). No picture, no cover.
 */
class DeviceCoverFetcher(private val uri: String, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bytes = MediaMetadataRetriever().run {
            try {
                setDataSource(options.context, android.net.Uri.parse(uri))
                embeddedPicture
            } finally {
                release()
            }
        } ?: error("No embedded cover")
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), FileSystem.SYSTEM),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.scheme == "content" && data.path?.contains("/audio/media/") == true) DeviceCoverFetcher(data.toString(), options) else null
    }
}
