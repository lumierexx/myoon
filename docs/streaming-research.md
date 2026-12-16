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
