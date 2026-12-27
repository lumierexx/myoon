# Riset streaming

## Keputusan (2026-12-16)

Pengguna menyetujui jalur implementasi berikut:

- **Katalog dan stream:** NewPipe Extractor **v0.27.1** (rilis terbaru per 2026-12-16, build JitPack berstatus `ok`) berjalan langsung di perangkat. Tidak ada VPS atau backend Myōon.
- **Status hukum:** akses ini tidak resmi dan bisa melanggar Ketentuan Layanan YouTube. Hal ini dinyatakan di README.
- **Batas tegas:** tanpa DRM bypass, tanpa pembuatan PoToken, dan tanpa unduh. Jika YouTube meminta login atau verifikasi bot, playback gagal dengan pesan yang jelas (`StreamResolveException.Reason.LOGIN_REQUIRED` / `BOT_CHECK`).
- **Login:** opsional, hanya untuk beranda personal, playlist, dan lagu disukai. Pencarian dan stream tidak pernah memakai cookie.

## Catatan teknis untuk tahap 3

- URL stream memiliki waktu kedaluwarsa (parameter `expire`). `StreamUrlCache` memakai nilai ini dengan margin keamanan.
- Rhino (`org.mozilla.javascript`) dipakai NewPipe untuk deobfuscation signature. Aturan keep sudah ada di `app/proguard-rules.pro`.
- `desugar_jdk_libs_nio` diperlukan karena NewPipe memakai API `java.nio`/`java.time` di minSdk 26.

## Lirik per kata (2026-12-27, riset; belum dipakai)

- **LRCLIB** sudah memuat waktu per kata di jawaban yang sama: tanda `hasWordSync` dan dokumen `lyricsfile` ([dokumentasi](https://lrclib.net/docs)). Tidak perlu akun atau kunci.
- Dicoba dengan 20 lagu terkenal (8 Indonesia, 6 Korea, 6 Barat): satu pencarian dan satu `/api/get` per lagu, dengan jeda 4 detik. Tidak ada yang ditolak. 18 lagu punya waktu per kata. 13 di antaranya langsung cocok dengan waktu per baris di catatan yang sama; 5 lainnya butuh satu pencarian untuk menemukan catatan yang cocok.
- Dibanding sumber lain untuk 5 lagu Barat: catatan yang juga memuat akhir tiap kata selisihnya di bawah 0,1 detik untuk 98–100% kata. Catatan yang hanya memuat awal kata lebih longgar.
- **Unison** (`better-lyrics/unison`) punya 6 dari 20 lagu itu, semuanya Barat. Datanya memakai lisensi sendiri yang mewajibkan atribusi di tempat lirik tampil. Tidak diusulkan untuk sekarang.
- Belum diperiksa: ketepatannya saat didengar bersama lagunya.
