# Roadmap Myōon

Setiap tahap menghasilkan satu commit lokal dan berhenti untuk laporan. Mulai tahap 2B, setiap tahap langsung membuat layarnya sesuai [desain](design.md). Detail ada di [BRIEF](BRIEF.md).

| Tahap | Isi | Status |
| --- | --- | --- |
| 1 | Kerangka proyek, LICENSE, README dengan disclaimer, dan antarmuka provider | Selesai |
| 2 | Pemutar dengan audio uji: layar mati, notifikasi, antrean, resolve URL, retry 403 | Selesai |
| 2B | Fondasi desain: ikon, warna, Figtree, komponen (dock, garis gelombang, baris lagu, tombol putar), navigasi, layar Pemutar, dan Tentang | Selesai (layar mati baru terbukti 8 menit; uji penuh di akhir tahap 3) |
| 3A | Bukti provider: `:provider-youtube`, cari dan putar 5 lagu di HP uji (Android 16) tanpa mengubah UI | Selesai (5/5 lagu, 60 detik tiap lagu, di Wi-Fi tanpa VPN) |
| 3B | Desain final (Obsidian & Silver Glass) diterapkan ke semua layar; layar tanpa data jadi `@Preview` | Selesai (screenshot HP uji (Android 16) dibandingkan dengan HTML) |
| 3C | Cari tersambung ke YouTube Music, alasan gagal, `SimpleCache` 512 MB, audio uji hanya debug, uji jaringan dan release | Selesai (layar mati 40 menit dengan lagu asli lolos, sambil diisi daya) |
| 4 | Room (suka, playlist lokal, riwayat, antrean terakhir), **Koleksi**, **Profil**, Beranda dari data lokal, lanjut otomatis setelah jaringan putus, tanda tangan rilis | Selesai (uji manual di HP; suite instrumentasi penuh macet sekali, lihat progres) |
| 5 | **Beranda** dari suka, riwayat, dan lagu terkait (tanpa login, di-cache) dan **warna dari sampul** | Selesai |
| 6 | **Auto-DJ** sebagai menu keempat dock (antrean dari lagu terkait, dipengaruhi suasana) | Selesai |
| 7 | **Lirik** LRCLIB: sinkron, biasa, memuat, kosong, error, cache; tanpa Terjemahan | Selesai |
| 8 | **Rilis 1.0.0**: rapikan beda dari desain, Tentang, lisensi, README, APK rilis bertanda tangan, suite instrumentasi | Selesai (2026-12-17) |
| 1.1 | Login YouTube Music opsional (WebView, cookie AES-GCM + Keystore), crossfade, normalisasi volume, equalizer, halaman artis, Recap, musik di perangkat | Beta, dirilis 2026-12-21 sebagai `v1.1.0-beta` |
| 1.1.1 | Rilis keamanan dari `v1.1.0-beta` (branch `security-1.1.1`): perbaikan audit 25 dan 26 Desember 2026, tanpa fitur baru | Terbit sebagai beta pada 27 Desember 2026; login di versi itu belum diuji di HP |
| 1.2 dasar | Lagu lebih cepat mulai, pemeriksaan kategori tidak berulang, lint bersih | Selesai; masuk ke 1.2 |
| 1.2 A | Gerakan: tarik mini player jadi Pemutar dan kembali, geser sampul untuk ganti lagu, sampul membesar dari mini player, getaran halus | Selesai di laptop; belum diuji di HP |
| 1.2 B | Halaman album dan playlist, artis dengan foto serta album dan single, Cari album/artis/playlist | Selesai di laptop; belum diuji di HP |
| 1.2 C | Widget (digambar ulang di alpha16: 2x2, 4x1, 4x2), pintasan ikon, lanjut dari panel media (diperbaiki di alpha14), buka link YouTube Music | Widget diuji pengguna di HP (alpha19); pintasan dan link belum diuji di HP |
| 1.2 D | Pemutar baru: sampul tinggi, judul besar, seek bar tebal, satu panel opsi, kartu lirik dan antrean yang ditarik ke atas | Selesai di laptop; menunggu penilaian pengguna di HP |
| 1.2 E | Seek bar berbentuk suara lagu, cahaya Pemutar mengikuti bas | Selesai di laptop; belum diuji di HP |
| 1.2 F1 | Fondasi rombak UI: warna, teks, dan baris lagu baru, cahaya dari sampul di semua menu | Selesai dan dicek di HP uji; disetujui pengguna |
| 1.2 F2A | Pemutar "Busur" dengan seek bar neon, tiga baris lirik, kapsul opsi, dan mini player baru | Sudah di HP uji (alpha10); TalkBack dan font besar menunggu pengguna |
| 1.2 F2B | Perapian Pemutar, kode audio tanpa kunci dan alokasi, gelombang di garis neon | Disetujui pengguna; warna gelombang di sampul terang dan lirik di tepi kanan sudah diperiksa di HP (alpha14) |
| 1.2 G | Hemat data, kabar versi baru, `PRIVACY.md`, geser antrean dan "Urungkan", "Jangan sarankan lagi", geser waktu dan pilih lirik | Selesai dan diuji di HP (alpha17 dan alpha19, Hemat data oleh pengguna), kecuali kabar versi baru |
| 1.2 F2L | Lirik per kata | Selesai; diuji pengguna di HP (alpha19) |
| 1.2 F2C | Tampilan Pemutar kedua, "Sorot", dan pemilihnya di ⋮ | Selesai; diuji pengguna di HP (alpha19) |
| 1.2 H | Polesan: satu aturan gerak, perpindahan tanpa kedip, playlist sebagai halaman, Profil ringkas, satu set ukuran, 120 Hz selama jari bergerak | Selesai; diukur di HP uji (alpha21). TalkBack, huruf 2x, layar 60 Hz, dan Hemat Baterai di HP menunggu pengguna |
| 1.2 beta | Kode 1.2 digabung dengan 1.1.1 di branch `release-1.2`, pembaruan dari 1.1.0 dan 1.1.1 diuji, dokumen disesuaikan | Terbit sebagai beta pada 28 Desember 2026; yang belum diuji tertulis di catatan rilisnya |
| 1.2.1 beta | Menggeser posisi tidak lagi mengganti lagu, lagu tidak menunggu sambungan yang sudah mati, "Panggung" bernama "Sorot", README dengan animasi | Terbit sebagai beta pada 29 Desember 2026; yang belum diuji tertulis di catatan rilisnya |
| 1.2.2 beta | Perbaikan Acak, antrean, Auto-DJ, dan tombol Kembali | Terbit sebagai beta pada 1 Januari 2027. Uji pemutar, Acak, dan pembaruan dari 1.2.1-beta lolos di Android 17. |
| 1.3 T3b | Equalizer 10 pita dan penguat bass di jalur PCM, dengan percobaan buffer pendek saat halaman Equalizer terlihat | Integrasi lolos di laptop. Perubahan ukuran buffer dan satu crossfade terverifikasi di speaker Android 17. Uji earphone dan target 15 menit layar mati berturut-turut masih terbuka. |
| 1.3 T4 | Layar Equalizer "Garis suara" | Pratinjau 1.3.0-alpha1 diuji di Android 17. |
| 1.3 T3c | Audio 8D | Tahap berikutnya untuk integrasi. |
