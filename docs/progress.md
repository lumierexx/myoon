# Progres

## 2026-12-16 — Tahap 1: kerangka proyek

**Toolchain**
- JDK 21 (`~/develop/jdk-21`), Gradle wrapper 9.9.4 dengan checksum SHA-256 terkunci, AGP 9.5.3, dan Kotlin 2.5.0.
- SDK: ditambahkan `platforms;android-37.2` dan `build-tools;37.0.0` karena AndroidX terbaru (core 1.19, Compose BOM 2026.12) mensyaratkan compileSdk ≥ 37.1. targetSdk 36, minSdk 26.

**Build**
- `./gradlew :core:test :app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL.
- `./gradlew :app:assembleRelease` (R8, shrink, desugaring, aturan Rhino) → BUILD SUCCESSFUL, APK release unsigned sekitar 0,8 MB.

**Tes otomatis**
- `:core:test`: `TrackIdTest` lulus.

**Manual di perangkat (HP uji (Android 16), Android 16, wireless ADB)**
- APK debug terpasang, aktivitas terbuka dalam sekitar 1,4 detik, dan layar judul Myōon beserta disclaimer tampil.

## 2026-12-16 — Tahap 2: pemutar dengan audio uji

**Yang dibuat**
- `StreamUrlCache` (`:core`): resolve saat diputar, cache sampai `expiresAtMs` dikurangi margin 60 detik, permintaan paralel digabung, dan `withStream` dengan satu kali resolve ulang saat 403.
- `TrackDataSource` (`:app`): membuka `myoon://track/<id>`, mencari URL lewat cache, dan meneruskan ke `DefaultDataSource`. 403 memicu satu kali retry. Penolakan provider (login atau verifikasi bot) menjadi `TrackUnavailableException` dan tidak di-retry oleh `LoadErrorHandlingPolicy`.
- `PlaybackService` (`MediaSessionService`): ExoPlayer dengan audio focus, berhenti saat headset dicabut, `WAKE_MODE_NETWORK`, notifikasi Media3 dengan ikon Myōon, dan `onAddMediaItems` yang membangun ulang item dari ID.
- `TestAudioProvider`: tiga nada sintetis (60 detik, 90 detik, dan 3 menit) buatan `tools/generate-test-audio.sh`. URL-nya "kedaluwarsa" setelah 5 menit.
- UI uji (Indonesia): daftar audio uji, tambah ke antrean, antrean (ketuk untuk lompat, hapus), putar/jeda, sebelumnya/berikutnya, seek, acak, ulang (mati/semua/satu), dan banner error.

**Build**
- `:core:test :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` → BUILD SUCCESSFUL. Ada satu peringatan deprecation `Slider` yang akan diganti saat layar pemutar dirombak di tahap 5.

**Tes otomatis**
- `:core:test`: 11/11 lulus (9 `StreamUrlCacheTest`, 2 `TrackIdTest`), mencakup kedaluwarsa, margin, URL tanpa kedaluwarsa, request paralel, 403 sekali, 403 berulang (tepat 2 percobaan), error non-403 tanpa retry, kegagalan resolver tidak di-cache, dan invalidasi entri basi.
- `:app:connectedDebugAndroidTest` di HP uji (Android 16): 10/10 lulus.
  - `TrackDataSourceTest` (6): resolve saat dibuka, URL dipakai ulang, 403 sekali lalu sukses, 403 berulang gagal setelah tepat satu retry, penolakan provider menjadi `TrackUnavailableException`, dan URI non-track diteruskan.
  - `PlaybackServiceTest` (4): item berisi ID saja dibangun ulang dan mulai di indeks yang diminta, operasi antrean (tambah, hapus, lompat) mempertahankan ID, mode acak/ulang, dan ID tak dikenal menghasilkan error tanpa macet.

**Manual di perangkat (HP uji (Android 16), Android 16)**
- Setelah lagu diputar dan layar dimatikan (`KEYCODE_SLEEP`, `mWakefulness=Asleep`), 25 detik kemudian session masih `PLAYING` dan posisinya terus maju. Service tercatat `isForeground=true` dengan `types=0x2` (mediaPlayback), dan notifikasi media (`category=transport`) aktif.
- **Belum tuntas:** saat uji manual, baris "Nada Uji Tiga" diketuk lewat `adb input tap`, tetapi yang terputar "Nada Uji Satu". Dari log, playback mulai sekitar saat layar dimatikan, bukan saat tap. `PlaybackServiceTest` membuktikan service memulai di indeks yang diminta. Log `MyoonPlayback` (paket controller pengirim dan `startIndex`) sudah ditambahkan untuk memastikan sumber perintah. Uji ulang belum bisa dilakukan karena HP terkunci.
- Antrean belum persisten antar-restart aplikasi. Penyimpanan antrean akan dibuat di tahap 4 (Room).
