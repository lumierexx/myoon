// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.Log as MediaLog
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.lumierexx.myoon.data.device.DeviceCoverFetcher
import com.lumierexx.myoon.provider.youtube.signOfLife
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class MyoonApp : Application(), SingletonImageLoader.Factory {
    val graph: AppGraph by lazy { AppGraph(this) }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        MediaLog.setLogger(QuietMediaLog)
        graph.dropOldAudioCache()
        graph.appScope.launch {
            runCatching { Shortcuts.publish(this@MyoonApp) }.onFailure { Log.w("Myoon", "shortcuts not set: ${it.kind()}") }
        }
    }

    /** Covers: a small memory cache and at most 32 MB on disk, so the app stays light. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                // Device songs: the cover embedded in the file.
                add(DeviceCoverFetcher.Factory())
                add(OkHttpNetworkFetcherFactory(callFactory = { OkHttpClient.Builder().signOfLife().build() }))
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.10).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("covers"))
                    .maxSizeBytes(32L * 1024 * 1024)
                    .build()
            }
            .build()
}

val Context.appGraph: AppGraph get() = (applicationContext as MyoonApp).graph
