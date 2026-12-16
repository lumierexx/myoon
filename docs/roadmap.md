# Roadmap Myōon

Setiap tahap menghasilkan satu commit lokal dan berhenti untuk laporan. Mulai tahap 2B, setiap tahap langsung membuat layarnya sesuai [desain](design.md). Detail ada di [BRIEF](BRIEF.md).

| Tahap | Isi | Status |
| --- | --- | --- |
| 1 | Kerangka proyek, LICENSE, README dengan disclaimer, dan antarmuka provider | Selesai |
| 2 | Pemutar dengan audio uji: layar mati, notifikasi, antrean, resolve URL, retry 403 | Selesai |
| 2B | Fondasi desain: ikon, warna, Figtree, komponen (dock, garis gelombang, baris lagu, tombol putar), navigasi, layar Pemutar, dan Tentang | Selesai (layar mati baru terbukti 8 menit; uji penuh di akhir tahap 3) |
| 3A | Bukti provider: `:provider-youtube`, cari dan putar 5 lagu di HP uji (Android 16) tanpa mengubah UI | Selesai (5/5 lagu, 60 detik tiap lagu, di Wi-Fi tanpa exit node VPN) |
| 3B | Desain final (Obsidian & Silver Glass) diterapkan ke semua layar; layar tanpa data jadi `@Preview` | Selesai (screenshot HP uji (Android 16) dibandingkan dengan HTML) |
| 3C | Cari tersambung ke YouTube Music, alasan gagal, `SimpleCache` 512 MB, audio uji hanya debug, uji jaringan dan release | Selesai (layar mati 40 menit dengan lagu asli lolos, sambil diisi daya) |
| 4 | Room (suka, playlist lokal, riwayat, antrean terakhir), **Koleksi**, **Profil**, Beranda dari data lokal, lanjut otomatis setelah jaringan putus | Berjalan: kode dan tes laptop selesai; uji HP dan screenshot menunggu pagi |
| 5 | **Beranda** lengkap dan **warna dari sampul** | Belum |
| 6 | **Lirik** tersinkron (LRCLIB) | Belum |
| 7 | Login YouTube Music opsional (WebView, cookie AES-GCM + Keystore) | Belum |
| 8 | **Auto-DJ**: rancangan diajukan dulu, lalu menu Auto-DJ di dock | Belum |
