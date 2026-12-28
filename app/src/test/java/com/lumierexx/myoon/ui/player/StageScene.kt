// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.LyricWord
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.lyrics.LyricsUiState
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.File
import java.lang.reflect.Proxy

/** Pemutar as "Panggung" with everything around it, for tests and pictures. */
internal class StageScene(private val rule: ComposeContentTestRule) {
    val called = mutableListOf<String>()
    val sought = mutableListOf<Float>()
    val position = mutableLongStateOf(52_000L)
    var look by mutableStateOf(PlayerLook.Stage)
    var lyrics by mutableStateOf<LyricsUiState>(LyricsUiState.Idle)
    var ui by mutableStateOf(PlayerUiState())
    var cover: String? = drawn(Color.rgb(20, 60, 120), Color.rgb(60, 220, 160), Color.rgb(240, 250, 220))
    lateinit var player: PlayerMotion
    lateinit var lirik: PlayerMotion

    /** Where the lines are. */
    var card: Rect? = null

    private val actions = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlayerActions::class.java)) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args[0]
            "hashCode" -> 1
            else -> {
                called += method.name
                if (method.name == "seekToFraction") sought += args[0] as Float
                if (method.name == "chooseLook") look = args[0] as PlayerLook
                null
            }
        }
    } as PlayerActions

    fun song(title: String = "Lampu Kota", artist: String = "Arah Pulang", playing: Boolean = false) {
        val queue = listOf("Sebelumnya" to "Artis lain", title to artist, "Berikutnya" to "Artis lain").mapIndexed { i, (t, a) ->
            QueueEntry("song$i", t, a, artworkUrl = cover, durationMs = 200_000, shareUrl = "https://music.youtube.com/watch?v=x")
        }
        ui = PlayerUiState(queue = queue, currentIndex = 1, previousIndex = 0, nextIndex = 2, durationMs = 200_000, isPlaying = playing)
    }

    fun show(fontScale: Float = 1f, lightMode: Boolean = false, beat: (() -> Float)? = null, wave: ((FloatArray) -> Unit)? = null) {
        if (ui.queue.isEmpty()) song()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalGlass provides GlassEnvironment(null, lightMode)) {
                MyoonTheme {
                    val scope = rememberCoroutineScope()
                    val p = remember { PlayerMotion(true, scope).also { player = it } }
                    val m = remember { PlayerMotion(false, scope).also { lirik = it } }
                    PlayerScreen(
                        ui, position, liked = false, actions = actions, look = look, motion = p, modifier = Modifier.fillMaxSize(),
                        onRelease = { p.settle(true, it, 1_200f) },
                        lyrics = lyrics,
                        onLyrics = { called += "openLyrics" },
                        lyricsCard = Modifier.pullCard(p, m, {}, { p.settle(true, it, 1_200f) }) { if (m.settle(false, it, 1_200f)) called += "openLyrics" },
                        now = { position.longValue },
                        onLyricsPlaced = { card = it },
                        beat = beat, wave = wave,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    fun picture(): Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()

    /** For looking at it: set MYOON_SHOTS to a folder. */
    fun shot(name: String) {
        val dir = System.getenv("MYOON_SHOTS")?.ifEmpty { null } ?: return
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        fun drawn(vararg colors: Int): String = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).let { b ->
            Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 640f, 640f, colors, null, Shader.TileMode.CLAMP) })
            File.createTempFile("cover", ".png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }.let { "file://${it.path}" }

        /** "word@ms word@ms-end": a line whose words have times. */
        fun timed(line: String): LyricLine {
            val text = StringBuilder()
            val words = line.split(' ').map { part ->
                val (word, times) = part.split('@')
                val (from, to) = times.split('-').let { it[0].toLong() to it.getOrNull(1)?.toLong() }
                if (text.isNotEmpty()) text.append(' ')
                val start = text.length
                text.append(word)
                LyricWord(from, start, text.length, to)
            }
            return LyricLine(words.first().timeMs, text.toString(), words)
        }

        fun ready(vararg lines: LyricLine, shiftMs: Long = 0) = LyricsUiState.Ready("song1", SongLyrics(Lyrics.Synced(lines.toList()), shiftMs = shiftMs))
    }
}
