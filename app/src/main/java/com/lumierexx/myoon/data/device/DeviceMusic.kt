// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.device

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.data.db.Limits
import com.lumierexx.myoon.kind
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One audio file found by MediaStore. [folder] is shown for grouping ("Music/Pop"). */
data class DeviceSong(val track: Track, val folder: String?, val path: String?, val addedAt: Long)

/**
 * Music already on the phone, read from MediaStore (Audio) only, with READ_MEDIA_AUDIO
 * (Android 13+) or READ_EXTERNAL_STORAGE. Files under [MIN_DURATION_MS] (ringtones,
 * voice notes) are skipped. Nothing here leaves the device: these songs play from their
 * content URI and are never looked up in a catalog.
 */
class DeviceMusic(private val context: Context, private val scope: CoroutineScope) {
    private val _songs = MutableStateFlow<List<DeviceSong>?>(null)
    /** Null until the first scan with permission. */
    val songs: StateFlow<List<DeviceSong>?> = _songs.asStateFlow()
    private var scanJob: Job? = null
    private var observing = false

    fun hasPermission(): Boolean = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Scans again (and from then on after each MediaStore change); without permission nothing happens. */
    fun refresh() {
        if (!hasPermission()) return
        observe()
        scanJob?.cancel()
        scanJob = scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { query() }.onFailure { Log.w(TAG, "scan failed: ${it.kind()}") }.getOrNull() }
            if (found != null) {
                _songs.value = found
                Log.i(TAG, "device songs: ${found.size}")
            }
        }
    }

    /** The songs on this device right now; null without permission or when they cannot be read. */
    suspend fun scan(): List<Track>? {
        if (!hasPermission()) return null
        return withContext(Dispatchers.IO) { runCatching { query() }.getOrNull() }?.map { it.track }
    }

    /** A device song that is gone (deleted, or its storage removed); false while not scanned. */
    fun isMissing(id: TrackId): Boolean {
        val list = _songs.value ?: return false
        return id.isLocal && list.none { it.track.id == id }
    }

    /** Text of "<same name>.lrc" next to the file, when it can be read. */
    fun lrcFor(id: TrackId): String? {
        val path = _songs.value?.firstOrNull { it.track.id == id }?.path ?: return null
        val lrc = File(path.substringBeforeLast('.') + ".lrc")
        return runCatching { lrc.takeIf { it.isFile && it.canRead() && it.length() <= MAX_LRC_BYTES }?.readBytes()?.let(LrcParser::decode) }.getOrNull()
    }

    private fun observe() {
        if (observing) return
        observing = true
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh()
            },
        )
    }

    private fun query(): List<DeviceSong> {
        val columns = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATE_ADDED)
            @Suppress("DEPRECATION") add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= 29) add(MediaStore.Audio.Media.RELATIVE_PATH)
        }.toTypedArray()
        val selection = "${MediaStore.Audio.Media.DURATION} >= ? AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND ${MediaStore.Audio.Media.IS_ALARM} = 0"
        val out = ArrayList<DeviceSong>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns, selection, arrayOf(MIN_DURATION_MS.toString()),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        )?.use { c ->
            fun str(col: String) = c.getColumnIndex(col).takeIf { it >= 0 }?.let(c::getString)
            /** A tag inside the file: of any length. */
            fun tag(col: String) = str(col)?.take(Limits.TEXT)
            fun long(col: String) = c.getColumnIndex(col).takeIf { it >= 0 }?.let(c::getLong) ?: 0L
            while (c.moveToNext()) {
                val id = long(MediaStore.Audio.Media._ID)
                val name = str(MediaStore.Audio.Media.DISPLAY_NAME)?.substringBeforeLast('.')
                val title = tag(MediaStore.Audio.Media.TITLE)?.takeIf { it.isNotBlank() } ?: name ?: continue
                @Suppress("DEPRECATION") val path = str(MediaStore.Audio.Media.DATA)
                val folder = if (Build.VERSION.SDK_INT >= 29) str(MediaStore.Audio.Media.RELATIVE_PATH)?.trimEnd('/')
                else path?.let { File(it).parent?.substringAfterLast("/0/", it) }
                out += DeviceSong(
                    track = Track(
                        id = TrackId(TrackId.LOCAL_PREFIX + id),
                        title = title,
                        artist = known(tag(MediaStore.Audio.Media.ARTIST)).orEmpty(),
                        album = known(tag(MediaStore.Audio.Media.ALBUM)),
                        durationMs = long(MediaStore.Audio.Media.DURATION).takeIf { it in 1..Limits.DURATION_MS },
                        // Read by DeviceCoverFetcher from the file's own tags.
                        artworkUrl = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                        kind = TrackKind.Song,
                    ),
                    folder = folder?.takeIf { it.isNotBlank() },
                    path = path,
                    addedAt = long(MediaStore.Audio.Media.DATE_ADDED),
                )
            }
        }
        return out
    }

    private fun known(s: String?) = s?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }

    companion object {
        private const val TAG = "MyoonDevice"
        const val MIN_DURATION_MS = 30_000L
        private const val MAX_LRC_BYTES = 1_000_000L

        val PERMISSION: String =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

        /** Where a device song plays from. */
        fun contentUri(id: TrackId): Uri? =
            id.value.removePrefix(TrackId.LOCAL_PREFIX).toLongOrNull()
                ?.takeIf { id.isLocal }
                ?.let { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it) }
    }
}
