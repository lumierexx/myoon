// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.pending

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.BackgroundWaves
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PageHeader
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.components.silverGlass
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonTheme
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/*
 * Screens whose data does not exist yet: Koleksi (stage 4), Lirik (stage 6),
 * Auto-DJ (stage 8) and Profil (stage 7). They are previews only, not in the
 * navigation; their texts move to string resources when they go live. The
 * sample names below are placeholders, never shown in the running app.
 */

private val ProfileCircle = Modifier
    .size(48.dp)
    .background(MyoonColors.SurfaceSecondary, CircleShape)
    .border(1.dp, MyoonColors.Outline, CircleShape)

@Composable
private fun Chip(text: String, active: Boolean) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .background(if (active) MyoonColors.Primary else MyoonColors.SurfaceSecondary, CircleShape)
            .then(if (active) Modifier else Modifier.border(1.dp, MyoonColors.Outline, CircleShape))
            .padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MyoonType.LabelMd, color = if (active) MyoonColors.OnPrimary else MyoonColors.TextSecondary)
    }
}

@Composable
private fun ChipRow(items: List<String>, active: Int) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        items.forEachIndexed { i, t -> Chip(t, i == active) }
    }
}

// ---------------------------------------------------------------- Koleksi

@Composable
fun CollectionPreviewScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        BackgroundWaves(WaveSets.Two220, areaHeight = 360.dp, svgHeight = 220.dp, opacity = 0.16f)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 164.dp)) {
            PageHeader("Koleksi") {
                IconButton48(Symbols.Add, "Buat playlist baru", {}, iconSize = 22.dp, tint = MyoonColors.TextPrimary, background = ProfileCircle)
                IconButton48(Symbols.Person, "Profil Myōon", {}, iconSize = 22.dp, background = ProfileCircle)
            }
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(MyoonColors.SurfaceSecondary, CircleShape)
                        .border(1.dp, MyoonColors.Outline, CircleShape)
                        .padding(horizontal = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Icon(Symbols.Search, null, tint = MyoonColors.TextSecondary, modifier = Modifier.padding(start = Space.sm).size(20.dp))
                    Text("Cari dalam koleksi...", style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
                }
                ChipRow(listOf("Semua", "Lagu Disukai", "Playlist", "Album", "Artis", "Riwayat"), 0)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.heightIn(min = 48.dp).weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Icon(Symbols.SwapVert, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(18.dp))
                        Text("Terbaru diputar", style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
                    }
                    IconButton48(Symbols.ViewList, "Ubah tampilan daftar atau grid", {})
                }
                val cards = listOf("Lagu Disukai" to "42 lagu", "Playlist Satu" to "Playlist · 24 lagu", "Album Satu" to "Album · Artis", "Album Dua" to "Album · Artis")
                cards.chunked(2).forEachIndexed { r, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                        pair.forEachIndexed { c, (title, sub) ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                                val shape = RoundedCornerShape(Radius.xl)
                                if (r == 0 && c == 0) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .background(MyoonColors.SurfaceElevated, shape)
                                            .border(1.dp, MyoonColors.Outline, shape),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Symbols.FavoriteFilled, null, tint = MyoonColors.Primary, modifier = Modifier.size(40.dp)) }
                                } else {
                                    Artwork(null, Modifier.fillMaxWidth().aspectRatio(1f), shape)
                                }
                                OneLine(title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                                OneLine(sub, MyoonType.ArtistName, MyoonColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Lirik

/** Lyrics states; chosen by condition when lyrics go live (stage 6), never by tabs. */
enum class LyricsPreviewState { Synced, Plain, Loading, Empty, Failed }

@Composable
fun LyricsPreviewScreen(state: LyricsPreviewState, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        Box(
            Modifier.fillMaxWidth().height(340.dp)
                .background(Brush.verticalGradient(listOf(MyoonColors.Primary.copy(alpha = 0.14f), Color.Transparent))),
        )
        BackgroundWaves(WaveSets.player(MyoonColors.Primary), areaHeight = 360.dp, svgHeight = 240.dp, opacity = 0.16f)
        Column(Modifier.fillMaxSize().padding(horizontal = Space.page, vertical = Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                IconButton48(Symbols.KeyboardArrowDown, "Kembali ke pemutar", {}, iconSize = 24.dp)
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Artwork(null, Modifier.size(36.dp), RoundedCornerShape(Radius.sm))
                    Column {
                        OneLine("Judul Lagu", MyoonType.SongTitle, MyoonColors.TextPrimary)
                        OneLine("Nama Artis", MyoonType.ArtistName, MyoonColors.TextSecondary)
                    }
                }
                PillButton("Terjemahan", {}, style = PillStyle.Secondary, horizontalPadding = Space.md)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = Space.xl), contentAlignment = Alignment.CenterStart) {
                when (state) {
                    LyricsPreviewState.Synced -> Column(verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                        listOf("Baris lirik sebelumnya", "Baris lirik yang sedang dinyanyikan", "Baris lirik berikutnya", "Baris lirik setelahnya")
                            .forEachIndexed { i, line ->
                                Text(line, style = MyoonType.LyricActive, color = MyoonColors.TextPrimary.copy(alpha = if (i == 1) 1f else 0.4f))
                            }
                    }
                    LyricsPreviewState.Plain -> Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        Text("Lirik tidak tersinkronisasi", style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
                        Text(
                            "Baris lirik pertama\nBaris lirik kedua\nBaris lirik ketiga\nBaris lirik keempat",
                            style = MyoonType.SectionHeading.copy(lineHeight = MyoonType.SectionHeading.fontSize * 1.625f),
                            color = MyoonColors.TextPrimary,
                        )
                    }
                    LyricsPreviewState.Loading -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        listOf(0.8f, 0.6f, 0.83f, 0.66f).forEach {
                            SkeletonBlock(Modifier.fillMaxWidth(it).height(24.dp), RoundedCornerShape(Radius.sm))
                        }
                    }
                    LyricsPreviewState.Empty -> StatePanel(Symbols.Lyrics, "Lirik belum tersedia", "Lagu ini belum memiliki data lirik.")
                    LyricsPreviewState.Failed -> StatePanel(
                        Symbols.Error,
                        "Gagal memuat lirik",
                        "Periksa koneksi internet Anda lalu coba lagi.",
                        iconTint = MyoonColors.Error,
                        action = "Coba lagi" to {},
                    )
                }
            }
            RowDivider()
            Column(Modifier.padding(top = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(MyoonColors.Outline, CircleShape)) {
                    Box(Modifier.fillMaxWidth(0.48f).height(4.dp).background(MyoonColors.Primary, CircleShape))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xl, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    IconButton48(Symbols.SkipPreviousFilled, "Lagu sebelumnya", {}, iconSize = 28.dp, tint = MyoonColors.TextPrimary)
                    IconButton48(
                        Symbols.PauseFilled, "Jeda lagu", {}, iconSize = 28.dp, tint = MyoonColors.OnPrimary, size = 56.dp,
                        background = Modifier.background(MyoonColors.Primary, CircleShape),
                    )
                    IconButton48(Symbols.SkipNextFilled, "Lagu berikutnya", {}, iconSize = 28.dp, tint = MyoonColors.TextPrimary)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Auto-DJ

@Composable
fun AutoDjPreviewScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        BackgroundWaves(WaveSets.Two220, areaHeight = 360.dp, svgHeight = 220.dp, opacity = 0.16f)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 164.dp)) {
            PageHeader("Auto-DJ", subtitle = "Sesi berkelanjutan dari musik pilihan") {
                IconButton48(Symbols.Person, "Profil Myōon", {}, iconSize = 22.dp, background = ProfileCircle)
            }
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                Column(
                    Modifier.fillMaxWidth().silverGlass(RoundedCornerShape(Radius.x2l)).padding(Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.lg),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                        Artwork(null, Modifier.size(88.dp), RoundedCornerShape(Radius.xl))
                        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            Text("Stasiun Aktif", style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
                            OneLine("Nama Stasiun", MyoonType.SectionHeading, MyoonColors.TextPrimary)
                            OneLine("Dasar: Artis — Lagu", MyoonType.ArtistName, MyoonColors.TextSecondary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        PillButton("Mulai Stasiun", {}, Modifier.weight(1f), style = PillStyle.Primary, icon = Symbols.PlayArrowFilled, horizontalPadding = Space.lg)
                        PillButton("Ganti", {}, style = PillStyle.Elevated, icon = Symbols.Refresh, horizontalPadding = Space.lg)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    SectionHeading("Suasana")
                    ChipRow(listOf("Fokus", "Santai", "Energik", "Malam"), 3)
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    SectionHeading("Pilih Dasar Lagu")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        listOf("Lagu Satu", "Artis Dua", "Artis Tiga").forEachIndexed { i, name ->
                            Row(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .background(if (i == 0) MyoonColors.SurfaceElevated else MyoonColors.SurfaceSecondary, CircleShape)
                                    .border(1.dp, MyoonColors.Outline, CircleShape)
                                    .padding(horizontal = Space.md, vertical = Space.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                            ) {
                                Artwork(null, Modifier.size(32.dp), CircleShape)
                                Text(name, style = MyoonType.LabelMd, color = if (i == 0) MyoonColors.TextPrimary else MyoonColors.TextSecondary)
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    SectionHeading("Antrean Stasiun")
                    listOf("Lagu Satu" to "Sedang diputar · Artis", "Lagu Dua" to "Artis · 06:01", "Lagu Tiga" to "Artis · 04:12").forEachIndexed { i, (t, s) ->
                        if (i > 0) RowDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.md),
                        ) {
                            Box(Modifier.size(48.dp)) {
                                Artwork(null, Modifier.fillMaxSize(), RoundedCornerShape(if (i == 0) Radius.sm else Radius.default))
                                if (i == 0) {
                                    Box(Modifier.fillMaxSize().background(MyoonColors.Surface.copy(alpha = 0.6f), RoundedCornerShape(Radius.sm)), contentAlignment = Alignment.Center) {
                                        Icon(Symbols.Equalizer, null, tint = MyoonColors.Primary, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                OneLine(t, MyoonType.SongTitle, if (i == 0) MyoonColors.Primary else MyoonColors.TextPrimary)
                                OneLine(s, MyoonType.ArtistName, MyoonColors.TextSecondary)
                            }
                            IconButton48(Symbols.MoreVert, "Opsi lagu $t", {})
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Profil

@Composable
fun ProfilePreviewScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        BackgroundWaves(WaveSets.Two220, areaHeight = 320.dp, svgHeight = 220.dp, opacity = 0.16f)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 164.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = Space.page, end = Space.page, top = Space.lg, bottom = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton48(Symbols.ArrowBack, "Kembali ke Beranda", {}, iconSize = 24.dp)
                Text("Profil", style = MyoonType.LabelMd, color = MyoonColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(48.dp))
            }
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                Column(
                    Modifier.fillMaxWidth().padding(top = Space.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Box(
                        Modifier.size(84.dp).background(MyoonColors.SurfaceSecondary, CircleShape).border(1.dp, MyoonColors.Outline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Symbols.Person, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(36.dp)) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text("Nama Akun", style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary)
                        Text("@akun · Perangkat Lokal", style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    listOf("0" to "Disukai", "0" to "Playlist", "0" to "Riwayat").forEach { (n, label) ->
                        Column(
                            Modifier
                                .weight(1f)
                                .background(MyoonColors.SurfaceSecondary, RoundedCornerShape(Radius.x2l))
                                .border(1.dp, MyoonColors.Outline, RoundedCornerShape(Radius.x2l))
                                .padding(Space.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Text(n, style = MyoonType.SectionHeading.copy(fontFeatureSettings = "tnum"), color = MyoonColors.TextPrimary)
                            Text(label, style = MyoonType.MetaSm, color = MyoonColors.TextSecondary)
                        }
                    }
                }
                val shape = RoundedCornerShape(Radius.x2l)
                Column(Modifier.fillMaxWidth().background(MyoonColors.SurfaceSecondary, shape).border(1.dp, MyoonColors.Outline, shape)) {
                    val rows = listOf(
                        Triple(Symbols.FavoriteFilled, "Lagu Disukai", "0 lagu tersimpan"),
                        Triple(Symbols.DeleteSweep, "Hapus riwayat putar", "0 lagu di riwayat"),
                        Triple(Symbols.Speed, "Mode ringan", "Mati · Kaca buram aktif"),
                        Triple(Symbols.Info, "Tentang Myōon", "Versi · Lisensi & kredit"),
                    )
                    rows.forEachIndexed { i, (icon, title, sub) ->
                        if (i > 0) RowDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = Space.lg, vertical = Space.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.md),
                        ) {
                            Icon(icon, null, tint = if (i == 0) MyoonColors.Primary else MyoonColors.TextSecondary, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
                                Text(sub, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                            }
                            if (i == 2) {
                                Box(
                                    Modifier.size(48.dp, 28.dp).background(MyoonColors.SurfaceElevated, CircleShape)
                                        .border(1.dp, MyoonColors.Outline, CircleShape).padding(Space.xs),
                                ) { Box(Modifier.size(20.dp).background(MyoonColors.Primary, CircleShape)) }
                            } else {
                                Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Previews

@Preview(widthDp = 393, heightDp = 852, showBackground = true, backgroundColor = 0xFF080809)
@Composable
private fun CollectionPreview() = MyoonTheme { CollectionPreviewScreen() }

@Preview(widthDp = 393, heightDp = 852, showBackground = true, backgroundColor = 0xFF080809)
@Composable
private fun LyricsSyncedPreview() = MyoonTheme { LyricsPreviewScreen(LyricsPreviewState.Synced) }

@Preview(widthDp = 393, heightDp = 852, showBackground = true, backgroundColor = 0xFF080809)
@Composable
private fun LyricsFailedPreview() = MyoonTheme { LyricsPreviewScreen(LyricsPreviewState.Failed) }

@Preview(widthDp = 393, heightDp = 852, showBackground = true, backgroundColor = 0xFF080809)
@Composable
private fun AutoDjPreview() = MyoonTheme { AutoDjPreviewScreen() }

@Preview(widthDp = 393, heightDp = 852, showBackground = true, backgroundColor = 0xFF080809)
@Composable
private fun ProfilePreview() = MyoonTheme { ProfilePreviewScreen() }
