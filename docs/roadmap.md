# Roadmap Myōon

Setiap tahap menghasilkan satu commit lokal dan berhenti untuk laporan. Mulai tahap 2B, setiap tahap langsung membuat layarnya sesuai [desain](myoon-desain/DESIGN.md). Detail ada di [BRIEF](BRIEF.md).

| Tahap | Isi | Status |
| --- | --- | --- |
| 1 | Kerangka proyek, LICENSE, README dengan disclaimer, dan antarmuka provider | Selesai |
| 2 | Pemutar dengan audio uji: layar mati, notifikasi, antrean, resolve URL, retry 403 | Selesai |
| 2B | Fondasi desain: ikon, warna, Figtree, komponen (dock, garis gelombang, baris lagu, tombol putar), navigasi, layar Pemutar, dan Tentang | Selesai (layar mati baru terbukti 8 menit; uji penuh di akhir tahap 3) |
| 3 | Provider YouTube (NewPipe Extractor v0.27.1), `SimpleCache` 512 MB, dan **layar Cari beserta hasilnya** | Belum |
| 4 | Room (suka, playlist lokal, riwayat) dan **layar Koleksi** | Belum |
| 5 | **Beranda** lengkap dan **warna dari sampul** | Belum |
| 6 | **Lirik** tersinkron (LRCLIB) | Belum |
| 7 | Login YouTube Music opsional (WebView, cookie AES-GCM + Keystore) | Belum |
| 8 | **Auto-DJ**: rancangan diajukan dulu, lalu menu Auto-DJ di dock | Belum |
