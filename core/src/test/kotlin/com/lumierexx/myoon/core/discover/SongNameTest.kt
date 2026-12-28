// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import org.junit.Assert.assertEquals
import org.junit.Test

class SongNameTest {
    private fun check(title: String, uploader: String, shownTitle: String, shownArtist: String = uploader) =
        assertEquals("$title / $uploader", SongName(shownTitle, shownArtist), SongName.of(title, uploader))

    @Test
    fun artistInFrontAndUploadWordsGo() {
        check("Rona Utara, Kala Embun - Selamanya (Official Lyric Video)", "Rona Utara", "Selamanya", "Rona Utara, Kala Embun")
        check("Kala Embun & Rona Utara - PULANG DULU (Official Audio)", "Kala Embun", "PULANG DULU", "Kala Embun & Rona Utara")
        check("Hindia - Merawat (Official Music Video)", "HINDIA", "Merawat")
        check("Tulus - Pelan-Pelan di Jalan (Official Lyric Video)", "Tulus", "Pelan-Pelan di Jalan")
        check("Awan [Official Video]", "Kala Embun", "Awan")
        check("KAPAL K3RTAS (Official Visualizer)", "Kala Embun", "KAPAL K3RTAS")
        check("Riang [MV]", "TERAS", "Riang")
        check("TERAS 'It's Fine' (Audio)", "TERAS", "TERAS 'It's Fine'")
        check("Kelabu | Official Lyric Video", "Tulus", "Kelabu")
        check("Gerimis - Official Music Video", "Pintu Samping", "Gerimis")
        check("Gerimis Official Music Video", "Pintu Samping", "Gerimis")
        check("Lampu Jauh (Official Video) [4K]", "RonaUtaraVEVO", "Lampu Jauh")
        check("Rona Utara - Lampu Jauh (Official Video)", "RonaUtaraVEVO", "Lampu Jauh", "Rona Utara")
        check("Rona Utara - Kota Lama", "Rona Utara, Suar Timur", "Kota Lama", "Rona Utara")
        check("Merawat - Hindia (Lirik)", "Hindia", "Merawat")
    }

    @Test
    fun whatChangesTheSongStays() {
        check("Hindia - Merawat (Live Session)", "Hindia", "Merawat (Live Session)")
        check("Selamanya (Remix) (Official Video)", "Rona Utara", "Selamanya (Remix)")
        check("jam emas (Sped Up)", "NYLA", "jam emas (Sped Up)")
        check("NYLA - jam emas - slowed", "NYLA", "jam emas - slowed")
        check("Pelajaran (Acoustic) [Official Lyric Video]", "Hindia", "Pelajaran (Acoustic)")
        check("Terikat (Cover)", "Rara", "Terikat (Cover)")
        check("Terikat (Instrumental)", "Nadin Amizah", "Terikat (Instrumental)")
        check("L!LIN ft. Kala Embun", "Bayu Selatan", "L!LIN ft. Kala Embun")
        check("nada lirih (ft. Kala Embun) [Official Video]", "Dara Barat", "nada lirih (ft. Kala Embun)")
        check("Sampai Nanti (Official Live Video)", "Band Kampung", "Sampai Nanti (Official Live Video)")
    }

    @Test
    fun aLabelOrChannelGivesWayToTheArtistInTheTitle() {
        check(
            "Kala Embun - AYO JALAN (From Film Pendek IV: The Album)", "Another Label",
            "AYO JALAN (From Film Pendek IV: The Album)", "Kala Embun",
        )
        check("Tulus - Kelabu (Lirik)", "Lirik Lagu TV", "Kelabu", "Tulus")
    }

    @Test
    fun inDoubtTheTitleStays() {
        // Sun Eater is a label, but nothing here says so.
        check("Hindia - Merawat", "Sun Eater", "Hindia - Merawat")
        check("Contoh Satu X Contoh Dua - Gaya Santai", "Kanal Contoh", "Contoh Satu X Contoh Dua - Gaya Santai")
        check("DJ MASHUP LAMA V2 X MELODI ANGIN BAWA AKU DONG BY CONTOH RMX", "C0ntoh Rmx", "DJ MASHUP LAMA V2 X MELODI ANGIN BAWA AKU DONG BY CONTOH RMX")
        check("Hindia - Live", "Hindia", "Hindia - Live")
        check("Hindia - Live (Official Video)", "Hindia", "Hindia - Live")
        check("Love - Remix", "Some Records", "Love - Remix")
        check("Pelan-Pelan di Jalan", "Tulus", "Pelan-Pelan di Jalan")
        check("30 Min", "SI KECIL", "30 Min")
        check("Video", "Audio", "Video")
        check("(Official Video)", "Hindia", "(Official Video)")
        check("Video Lama", "Laras Senja", "Video Lama")
        check("Rekaman 3", "", "Rekaman 3")
        check("Hindia - Rekaman", "", "Hindia - Rekaman")
    }

    @Test
    fun cleaningTwiceChangesNothingMore() {
        for ((t, a) in listOf("Rona Utara, Kala Embun - Selamanya (Official Lyric Video)" to "Rona Utara", "Tulus - Kelabu (Lirik)" to "Lirik Lagu TV")) {
            val once = SongName.of(t, a)
            assertEquals(once, SongName.of(once.title, once.artist))
        }
    }
}
