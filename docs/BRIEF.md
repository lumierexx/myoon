# Brief Myōon

Acuan kerja lintas sesi, disetujui pengguna pada 2026-12-16. Nama aplikasi referensi dan proyek upstream dicatat di `.myoon-internal/`, yang tidak masuk Git. Nama proyek upstream yang kodenya dipakai tercantum di [NOTICE](../NOTICE).

## Produk

Myōon adalah klien streaming musik Android tidak resmi untuk katalog YouTube Music. Myōon:

- tanpa iklan;
- tidak mewajibkan Premium;
- tetap berjalan saat layar mati;
- tidak memerlukan VPS;
- open source di bawah GPL-3.0-or-later.

Fitur dan alurnya menargetkan aplikasi referensi internal, tetapi desainnya milik Myōon sendiri. Aplikasi referensi hanya acuan: jangan salin kode, logo, atau asetnya. Kode GPL dari proyek open-source upstream yang kompatibel boleh dipakai jika atribusinya dipertahankan di `NOTICE` dan perubahannya ditandai.

## Stack

- Kotlin, Jetpack Compose, Media3 stabil, Room, dan Coroutines/Flow, dengan minSdk 26.
- NewPipe Extractor **v0.27.1** via JitPack. Versi ini adalah rilis terbaru per 2026-12-16 dan sudah dikunci. Jangan pakai SNAPSHOT.
- Desugaring dengan `desugar_jdk_libs_nio` dan aturan ProGuard untuk `org.mozilla.javascript`.

## Arsitektur

- Antarmuka terpisah: `CatalogProvider`, `StreamResolver`, `AccountProvider`.
- NewPipe Extractor hanya boleh diimpor di modul provider YouTube.
- `PlaybackService` memakai `MediaSessionService`.
- Antrean menyimpan ID lagu, bukan URL. URL dicari saat lagu akan diputar dan dipakai sampai kedaluwarsa. Jika server membalas 403, URL dicari ulang satu kali.

## Layar

- **Beranda:** terakhir diputar, sering diputar, dan rekomendasi dari lagu terkait.
- **Cari:** saran saat mengetik, riwayat pencarian, dan pencarian suara.
- **Koleksi:** lagu disukai, playlist, dan filter.
- **Pemutar:** warna mengikuti sampul, antrean, acak, ulang, bagikan, dan pilihan perangkat output.
- **Lirik:** tersinkron dari LRCLIB dan bisa layar penuh.
- **Navigasi:** navigasi bawah dan mini player bergaya kaca blur dengan pustaka Haze.
- **Bahasa antarmuka:** Indonesia.

## Batasan

- Tanpa DRM bypass, pembuatan PoToken, atau fitur unduh.
- Jika YouTube meminta login atau verifikasi bot saat memutar lagu, tampilkan error yang jelas. Jangan mencari jalan memutar.
- Jangan ganti katalog dengan Audius, Jamendo, atau musik lokal.
- Jangan pakai nama atau logo YouTube sebagai identitas aplikasi.
- Jangan commit API key, secret, cookie, atau keystore.

## Urutan kerja

Buat satu commit lokal per tahap dan jangan push. Berhenti untuk laporan singkat di akhir setiap tahap, lalu tunggu persetujuan pengguna sebelum lanjut.

1. Kerangka proyek, LICENSE, dan README dengan disclaimer bahwa aplikasi ini tidak resmi dan bisa melanggar ketentuan YouTube.
2. Pemutar dengan audio uji: tetap berjalan saat layar mati, notifikasi, dan antrean.
3. Provider YouTube: cari lagu, lalu putar. Tambahkan `SimpleCache` Media3 di folder cache aplikasi dengan batas 512 MB dan penghapusan otomatis lagu lama. Jangan sediakan fitur ekspor.
4. Koleksi dengan Room: lagu disukai, playlist lokal, dan riwayat.
5. Beranda, layar pemutar, dan tampilan kaca.
6. Lirik.
7. Login YouTube Music, opsional:
   - Aplikasi tetap bisa dipakai penuh tanpa login.
   - Pengguna login sendiri di halaman Google dalam WebView. Jangan membaca atau menyimpan kata sandinya. Jika Google menolak WebView, berhenti dan laporkan.
   - Cookie dienkripsi AES-GCM dengan kunci Android Keystore, dikecualikan dari backup, tidak pernah masuk log, dan hanya dikirim ke `music.youtube.com`.
   - Cookie hanya dipakai untuk beranda personal, playlist, dan lagu disukai. Pencarian dan stream tetap tanpa login.
   - Tombol keluar menghapus cookie, kunci, dan data WebView.
   - Tampilkan peringatan risiko akun sebelum login.
8. Auto-DJ: antrean otomatis dari riwayat dan lagu disukai, dengan transisi halus. Semua dihitung di HP. Ajukan rancangannya dulu sebelum menulis kode.
