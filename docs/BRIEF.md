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

## Desain

Desain final "Obsidian & Silver Glass" (diterapkan 2026-12-16) ada di `.myoon-internal/desain-final/`, di luar Git. Ringkasannya ada di [design.md](design.md). Buka 8 file `code.html` di 393 × 852 sebelum menulis UI. Jika dokumen sistem desain dan HTML berbeda, ikuti HTML. Terapkan persis, tanpa menafsirkan ulang. Dari paket lama hanya ikon perak dan font Figtree ([myoon-desain/](myoon-desain/)) yang dipertahankan. Nama, lagu, sampul, angka, dan versi di HTML hanya contoh; aplikasi memakai data asli. Komentar HTML yang menyebut aplikasi referensi tidak boleh masuk Git.

- Keadaan layar (hasil, riwayat, saran, memuat, kosong, gagal; lirik sinkron, biasa, dan seterusnya) dipilih otomatis menurut kondisi, tanpa tab demo.
- Layar yang datanya belum ada cukup dibuat sebagai `@Preview` dan belum masuk navigasi.
- Jangan tampilkan tombol atau menu yang belum berfungsi. Menu Auto-DJ baru muncul di tahap 6, setelah fiturnya berfungsi.
- Bagian "Catatan" pendek (proyek independen) ada di halaman Tentang, yang dibuka dari tombol akun, sama dengan README.

## Layar

- **Beranda:** terakhir diputar, sering diputar, dan rekomendasi dari lagu terkait.
- **Cari:** saran saat mengetik, riwayat pencarian, dan pencarian suara.
- **Koleksi:** lagu disukai, playlist, dan filter.
- **Pemutar:** warna mengikuti sampul, antrean, acak, ulang, bagikan, dan pilihan perangkat output.
- **Lirik:** tersinkron dari LRCLIB dan bisa layar penuh.
- **Navigasi:** mini player dan menu sebagai dua kapsul kaca blur (pustaka Haze) yang terpisah.
- **Bahasa antarmuka:** Indonesia.

## Batasan

- Tanpa DRM bypass, pembuatan PoToken, atau fitur unduh.
- Jika YouTube meminta login atau verifikasi bot saat memutar lagu, tampilkan error yang jelas. Jangan mencari jalan memutar.
- Jangan ganti katalog dengan Audius, Jamendo, atau musik lokal. "Musik di perangkat" (file audio yang sudah ada di HP) boleh sebagai pelengkap atas permintaan pengguna 2026-12-20: katalog tetap YouTube Music, lagu lokal tidak dikirim ke mana pun, Auto-DJ dan rekomendasi tetap dari YouTube Music.
- Jangan pakai nama atau logo YouTube sebagai identitas aplikasi.
- Jangan commit API key, secret, cookie, atau keystore.

## Urutan kerja

Buat satu commit lokal per tahap dan jangan push. Berhenti untuk laporan singkat di akhir setiap tahap, lalu tunggu persetujuan pengguna sebelum lanjut. Mulai tahap 2B, setiap tahap langsung membuat layarnya sesuai desain.

1. Kerangka proyek, LICENSE, dan README dengan disclaimer bahwa aplikasi ini tidak resmi dan bisa melanggar ketentuan YouTube.
2. Pemutar dengan audio uji: tetap berjalan saat layar mati, notifikasi, dan antrean.

   **2B. Fondasi desain** (disetujui pengguna 2026-12-16):
   1. Ganti ikon, ikon notifikasi, warna, dan font. Hapus tema oranye-ungu dan tagline lama. Catat Figtree (OFL) di `NOTICE`.
   2. Buat komponen yang dipakai ulang: dock, garis gelombang, baris lagu, dan tombol putar.
   3. Buat navigasi dan layar Pemutar sesuai desain, masih dengan audio uji. Daftar audio uji sementara ditaruh di Beranda.
   4. Jangan tampilkan tombol atau menu yang belum berfungsi. Dock sementara berisi tiga menu, tanpa Auto-DJ.
   5. Pindahkan disclaimer ke halaman Tentang, yang dibuka dari tombol akun.
   - Uji di HP uji (Android 16): screenshot tiap layar dibandingkan dengan gambar desain; putar dengan ulang semua dan layar mati minimal 15 menit; cek ukuran font besar dan TalkBack pada dock dan garis gelombang.
3. Provider YouTube: cari lagu, lalu putar. Tambahkan `SimpleCache` Media3 di folder cache aplikasi dengan batas 512 MB dan penghapusan otomatis lagu lama, tanpa fitur ekspor. **Layar: Cari dan hasilnya.**
   - **3A.** Buktikan dulu: 5 lagu berbeda bersuara minimal 60 detik di HP uji (Android 16) lewat Wi-Fi, tanpa rute default lewat VPN.
   - **3B.** Terapkan desain final ke semua layar yang ada. Bandingkan screenshot HP uji (Android 16) dengan screenshot HTML satu per satu.
   - **3C.** Hubungkan Cari ke YouTube Music: hasil, sampul asli, riwayat, memuat, kosong, gagal. Tampilkan alasan gagal yang jelas; untuk verifikasi bot tambahkan "Kalau memakai VPN, coba matikan dulu." Tambahkan SimpleCache 512 MB; audio uji hanya di build debug. Uji lagu panjang, lagu tidak tersedia, mode pesawat, pindah Wi-Fi ke data seluler, build release di HP, dan layar mati 30 menit dengan lagu asli (tanya pengguna dulu kapan HP bebas).
4. Koleksi dengan Room: lagu disukai, playlist lokal, dan riwayat. **Layar: Koleksi.** (Disetujui pengguna 2026-12-17.)
   - Room untuk lagu disukai, playlist lokal, riwayat putar, dan antrean terakhir. Riwayat pencarian dan Mode Ringan pindah ke penyimpanan permanen tanpa menghilangkan data yang ada.
   - Koleksi dan Profil aktif sesuai desain final dan masuk ke navigasi. Profil hanya menampilkan data lokal, tanpa nama atau foto contoh.
   - Tombol yang kini berfungsi dimunculkan: suka, tambah ke playlist, dan menu ⋮ di baris lagu dan Pemutar.
   - Playlist: buat, ganti nama, hapus dengan konfirmasi, tambah, hapus, dan urutkan lagu.
   - Beranda berisi "Baru Diputar" dan "Lagu Disukai" dari data asli.
   - Antrean dan posisi lagu kembali dalam keadaan jeda setelah aplikasi ditutup.
   - Lagu yang berhenti karena jaringan putus dilanjutkan otomatis saat online lagi, maksimal 10 menit setelah putus. Tidak berlaku jika pengguna sudah menekan jeda, dan tidak untuk verifikasi bot atau lagu tidak tersedia.
   - Tes database, migrasi data lama, antrean, dan lanjut otomatis. Screenshot Koleksi, Profil, dan Beranda dibandingkan dengan desain final.
5. **Layar: Beranda dan warna dari sampul.**
6. **Auto-DJ**: antrean otomatis dari lagu dasar dan lagu terkait, ditambah sebelum habis, tanpa lagu berulang atau satu artis menumpuk; suasana memengaruhi pilihan. "Ganti" membuat antrean baru dengan konfirmasi sebelum menimpa antrean manual. Semua dihitung di HP. **Layar: Auto-DJ**, menu keempat di dock antara Cari dan Koleksi. (Usulan tidak perlu diajukan dulu, 2026-12-17.)
7. **Layar: Lirik** dari LRCLIB: sinkron, biasa, memuat, kosong, error, dengan cache. Kecocokan meragukan ditampilkan kosong. Terjemahan disembunyikan.
8. **Rilis 1.0.0:** rapikan beda dari desain, lengkapi Tentang, lisensi, dan README, lalu APK rilis bertanda tangan.

**Versi 1.1.** Login YouTube Music, opsional:
   - Aplikasi tetap bisa dipakai penuh tanpa login.
   - Pengguna login sendiri di halaman Google dalam WebView. Jangan membaca atau menyimpan kata sandinya. Jika Google menolak WebView, berhenti dan laporkan.
   - Cookie dienkripsi AES-GCM dengan kunci Android Keystore, dikecualikan dari backup, tidak pernah masuk log, dan hanya dikirim ke `music.youtube.com`.
   - Cookie hanya dipakai untuk beranda personal, playlist, dan lagu disukai. Pencarian dan stream tetap tanpa login.
   - Tombol keluar menghapus cookie, kunci, dan data WebView.
   - Tampilkan peringatan risiko akun sebelum login.
