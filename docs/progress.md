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
- Saat uji manual, baris "Nada Uji Tiga" diketuk tetapi yang terputar "Nada Uji Satu". Dugaan: tap terjadi sebelum `MediaController` tersambung sehingga perintahnya hilang. Dugaan ini belum menjelaskan siapa yang kemudian memutar lagu pertama. Lihat tahap 2B.
- Antrean belum persisten antar-restart aplikasi. Penyimpanan antrean akan dibuat di tahap 4 (Room).

## 2026-12-16 — Tahap 2B: desain resmi, navigasi, dan layar Pemutar

**Yang dibuat**
- Desain resmi dari `docs/myoon-desain/` diterapkan: ikon peluncur dan notifikasi gelombang, palet gelap (#0B0B0C), font Figtree (OFL, dicatat di `NOTICE` dan `assets/licenses/`), tanpa dynamic color. Tema oranye-ungu dan tagline lama dihapus.
- Komponen yang bisa dipakai ulang: dock kaca (Haze, blur 24 dp di API 31+, solid di bawahnya), garis gelombang (`WaveProgress` hanya-baca di dock, `WaveSeekBar` 48 dp di Pemutar), baris lagu, tombol putar, dan ikon garis buatan sendiri.
- Navigasi tiga menu dock (Beranda, Cari, Koleksi). Auto-DJ baru muncul di tahap 8. Pemutar dibuka dari dock, Tentang dibuka dari tombol akun dan memuat disclaimer.
- Pemutar: sampul, judul, gelombang seek, waktu "m.ss", acak/sebelumnya/putar/berikutnya/ulang, Antrean (bottom sheet: lompat, hapus), dan Output (pemilih output sistem, API 34+, tombol disembunyikan di bawahnya).
- Beranda sementara berisi daftar audio uji. Cari mencari di katalog audio uji (debounce 300 ms). Koleksi berisi keadaan kosong dengan tombol "Cari lagu".
- Dugaan tap yang hilang ditangani: `PlayerViewModel.withController` sekarang menunggu controller tersambung, bukan membuang perintah. Log `MyoonPlayback` mencatat pengirim `setMediaItems` dan `startIndex`. Penyebab pasti "Nada Uji Satu" di tahap 2 masih dugaan: tap yang hilang tidak menjelaskan siapa yang memutar lagu pertama (kemungkinan perintah play dari luar aplikasi, mis. tombol media atau resumption sistem, tetapi belum terbukti). Gejalanya tidak muncul lagi di uji 2B.

**Build**
- `:core:test :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` → BUILD SUCCESSFUL tanpa peringatan Kotlin. APK release unsigned 5,5 MB (Compose, Figtree, logo).

**Tes otomatis**
- `:core:test`: 11/11 lulus.
- `:app:connectedDebugAndroidTest` di HP uji (Android 16): 15/15 lulus.
  - Baru: `AccessibilityTest` (5): tab dock berperan Tab dan bisa dipilih, tidak ada Auto-DJ, target 48 dp untuk Jeda/Berikutnya/Beranda, gelombang dock membawa rentang progres dan state "0.45 dari 3.00" tanpa aksi seek, semua item dock tampil di skala font 2,0, serta `WaveSeekBar` punya aksi `SetProgress` dan tinggi 48 dp.
  - `PlaybackServiceTest.queueOperationsKeepIds` sempat gagal (timeout) saat dijalankan setelah aplikasi dipakai. Penyebabnya, `seekToNextMediaItem()` dipanggil sebelum perintah "berikutnya" tersedia di controller. Tes sekarang mulai dari pemutar bersih dan menunggu perintah tersebut. Diagnostik keadaan pemutar ditambahkan pada timeout.

**Manual di perangkat (HP uji (Android 16), Android 16)**
- Ketuk "Nada Uji Tiga" → log `ui play index=2 of 3` dan `setMediaItems from=com.lumierexx.myoon.debug count=3 startIndex=2`, dan lagu yang benar terputar.
- Screenshot tiap layar dibandingkan dengan `docs/myoon-desain/layar/`: Beranda, Beranda dengan dock memutar, Cari kosong, Cari dengan hasil (dock naik di atas keyboard), Koleksi, Pemutar, Antrean, dan Tentang. Perbaikan setelah perbandingan: judul Cari dinaikkan, jarak menu dock dilonggarkan, dan kontrol Pemutar dipindah ke bawah dekat ibu jari.
- Font besar (`font_scale` 2,0): dock dan Pemutar tidak terpotong atau bertumpuk. Judul panjang dipotong dengan "…" dan judul Pemutar dibungkus dua baris. Nilai dikembalikan ke 1,15.
- TalkBack: tab dock terfokus sebagai satu unit (ikon + label), double-tap memindahkan tab, dan pohon aksesibilitas berisi label Indonesia untuk semua kontrol dock ("Jeda", "Berikutnya", "Progres lagu"). Tutorial TalkBack terus muncul di atas aplikasi sehingga pembacaan gelombang dock tidak didengar langsung. Isinya dibuktikan lewat `AccessibilityTest`. TalkBack dimatikan lagi setelah uji.
- Layar mati dengan ulang semua: **baru terbukti sekitar 8 menit**, lalu layar dinyalakan. Selama itu lagu berganti Tiga → Satu → Dua → Tiga → Satu (ulang semua kembali ke awal), PID proses tetap sama, service `isForeground=true`, dan notifikasi media ada. Uji 15 menit belum terpenuhi. Uji penuh (30 menit dengan lagu asli) dipindah ke akhir tahap 3.

**Catatan untuk tahap 3**
- Alasan error dari provider (`StreamResolveException`, mis. diminta login atau verifikasi bot) belum sampai ke UI melewati batas MediaSession. UI baru menampilkan pesan umum. Di tahap 3, alasan ini perlu dipetakan (mis. lewat extras `PlaybackException` dari service) agar pesan "perlu login/verifikasi" jelas.
- Lisensi aset desain (logo, ikon, piringan Auto-DJ) dikonfirmasi pemilik proyek: GPL-3.0-or-later.

## 2026-12-16 — Tahap 3A: bukti provider YouTube Music di perangkat

**Yang dibuat**
- Modul `:provider-youtube` (Kotlin JVM): NewPipe Extractor v0.27.1 dan OkHttp 5.5.1. Ini satu-satunya modul yang mengimpor NewPipe. Pencarian memakai filter YouTube Music "songs", bukan pencarian video biasa. Stream diambil tanpa login dan tanpa PoToken. URL stream VisionOS diputar dengan User-Agent klien yang sama seperti yang diminta extractor.
- Pemetaan kegagalan: verifikasi bot (`SignInConfirmNotBotException`, captcha/429) → `BOT_CHECK`, dibatasi umur → `LOGIN_REQUIRED`, konten tidak tersedia → `UNAVAILABLE`, IO → `NETWORK`. Tidak ada retry atau jalan memutar.
- `RoutingProvider` di aplikasi: ID `uji-*` ke audio uji, selain itu ke YouTube Music. UI tidak diubah.
- `PlaybackService` mencatat alasan `playWhenReady` berubah (fokus audio, headset, controller) di log `MyoonPlayback`.

**Tes manual/otomatis di HP uji (Android 16) (`YouTubePlaybackDeviceTest`, argumen `myoonNetwork=1`)**
- Percobaan 1 (lewat VPN): pencarian berhasil untuk 5 lagu, tetapi semua stream ditolak dengan `LOGIN_REQUIRED: "Sign in to confirm that you're not a bot"`. Kode yang sama dari laptop tanpa VPN berhasil. Kesimpulan: alamat VPN-nya yang diblokir, bukan kode.
- Tanpa VPN, tes diubah: tiap lagu harus berbunyi minimal 60 detik dengan posisi naik di tiap titik cek 10 detik.
  - Percobaan 2: 4/5 lolos. Lagu pertama berhenti di detik 26 dalam keadaan READY tanpa error, bersamaan dengan perubahan jaringan. Alasan pause belum dicatat waktu itu, lalu log alasan ditambahkan.
  - Percobaan 3: 5/5 lolos (log per lagu hilang karena buffer logcat).
  - Percobaan 4 (log direkam ke laptop): 5/5 lolos. Lima lagu uji dari Indonesia, Inggris, dan Korea; masing-masing 60 detik, titik cek posisi [5–7, 15–17, 24–27, 35–37, 45–47, 55–57] detik, tanpa error dan tanpa pause.

## 2026-12-16 — Tahap 3B: desain final "Obsidian & Silver Glass"

**Yang dibuat**
- **Desain baru:**
  - Desain final dari `.myoon-internal/desain-final/` (di luar Git) menggantikan `docs/myoon-desain/`. Dari paket lama hanya ikon perak dan Figtree yang tersisa.
  - Ringkasan token ada di [design.md](design.md).
  - Screenshot acuan HTML dibuat dengan Chrome headless 393 × 852.
- **Token, komponen, dan layar:**
  - Tema, tipografi, jarak, dan radius ditulis ulang sesuai token.
  - Komponen baru: kaca perak, garis latar, dock dua kapsul, seek bar bergelombang, dan 49 Material Symbols.
  - Layar Beranda, Cari, Pemutar, dan Tentang ditulis ulang. Koleksi, Lirik, Auto-DJ, dan Profil menjadi `@Preview`.
- **Cari tersambung ke YouTube Music:** riwayat, saran, memuat (skeleton), hasil dengan sampul asli, kosong, dan gagal. Pencarian suara tersedia lewat recognizer sistem (tombol mic disembunyikan jika recognizer tidak ada).
- **Pemutar:**
  - Hero artwork resolusi besar.
  - Timer tidur (15/30/45/60 menit, akhir lagu) di service.
  - Tombol bagikan dan kartu gagal dengan alasan dari provider lewat session extras.
- **Tentang:** ikon launcher di kotak ikon, versi asli dari `PackageInfo`, Mode Ringan (mematikan blur), daftar lisensi asli, dan penafian bahwa aplikasi tidak resmi dan bisa melanggar ketentuan YouTube.
- **Audio uji dan lisensi:**
  - Audio uji pindah ke build debug saja; APK release tidak memuatnya.
  - NOTICE ditambah Coil dan Material Symbols.

**Build**
- `:app:compileDebugKotlin :app:compileReleaseKotlin :app:compileDebugAndroidTestKotlin` dan `:app:assembleDebug` → sukses tanpa error.

**Tes otomatis**
- `:core:test` dan `:app:testDebugUnitTest`: semua lulus (core 11/11).
- `:app:connectedDebugAndroidTest` di HP uji (Android 16): 14 lulus, 1 dilewati.
  - `PlaybackServiceTest` 4, `TrackDataSourceTest` 6, `AccessibilityTest` 4.
  - `YouTubePlaybackDeviceTest` dilewati tanpa argumen jaringan.
  - `AccessibilityTest` diperbarui: tab Beranda/Cari berperan Tab, Koleksi dan Auto-DJ tidak muncul, target 48 dp untuk "Jeda lagu" dan "Lagu berikutnya", semua item dock tampil di skala font 2,0, dan `WavySeekBar` punya aksi `SetProgress`.

**Manual di HP uji (Android 16)**

Lebar layar dan ukuran font HP uji berbeda dari desain. Karena itu perbandingan dengan screenshot HTML (393 dp) dihitung dalam dp.

- **Beranda:** header "Myōon" (teks Figtree) dengan salam waktu, garis latar, dan dua kapsul dock sesuai HTML. Rak konten di HTML belum punya data dan baru dibuat di tahap 4–5.
- **Cari:**
  - Riwayat, saran (6 buah), skeleton, dan hasil pencarian tampil dengan sampul asli. Kaca dock memburamkan daftar di belakangnya.
  - Perbaikan setelah perbandingan: teks input digeser 12 dp (padding `<input>` di HTML). Baris hasil memakai "Artis · Album", atau durasi jika provider tidak memberi album.
- **Pemutar:**
  - Satu lagu diputar dengan hero sampul penuh. Posisi judul (330 dp) dan tombol putar (64 dp) cocok dengan HTML.
  - Perbaikan: tint sampul dipindah ke atas artwork (urutan z di HTML) sehingga sambungan di bawah hero hilang.
  - Sheet antrean dan timer sesuai desain. Timer 15 menit tercatat di service ("Timer tidur: 14:56 lagi" di UI), lalu dimatikan lagi.
- **Tentang:**
  - Perbaikan: isi tidak lagi menggulir ke bawah status bar. Kotak ikon memakai ikon launcher utuh, bukan wordmark kecil.
  - Mode Ringan aktif membuat dock solid #121214 di atas daftar hasil. Setelah uji dikembalikan ke mati.
- **Galeri debug:** Koleksi, Auto-DJ, Profil, dan Lirik (5 keadaan) dibandingkan dengan screenshot HTML. Tab demo tidak ditampilkan.

## 2026-12-17 — Tahap 3C: Cari tersambung, cache, uji jaringan dan release

**Yang dibuat**
- **Cari (sudah di 3B):** tersambung ke YouTube Music dengan alasan gagal yang jelas: jaringan, verifikasi bot (dengan "Kalau memakai VPN, coba matikan dulu."), perlu login, tidak tersedia, dan umum.
- **Cache:**
  - `SimpleCache` 512 MB (`MediaCache`), kunci = ID lagu.
  - Lagu yang sudah ter-cache diputar ulang tanpa resolve dan tanpa jaringan.
- **Release:**
  - Aturan R8 untuk NewPipe (`timeago`) dan protobuf-lite.
  - API Media3/Material yang deprecated diganti.
- **Tes baru:**
  - `TrackDataSourceTest.fullyCachedTrackReplaysWithoutResolving`.
  - `YouTubePlaybackDeviceTest.unavailableSongReportsReason`.
  - `LocalPrefsTest` (riwayat: urutan, tanpa duplikat, maksimal 20, bertahan; Mode Ringan).

**Build**
- `:app:assembleRelease` → APK 3,5 MB tanpa audio uji (dicek dengan `unzip -l`), tanpa peringatan Kotlin.
- Untuk uji di HP, APK ditandatangani lokal dengan debug keystore SDK (di luar Git). Signing rilis tetap urusan pemilik proyek.

**Tes otomatis**
- `:app:connectedDebugAndroidTest` di HP uji (Android 16): 17 lulus, 2 dilewati (tes jaringan tanpa argumen).
  - `LocalPrefsTest` 2, `PlaybackServiceTest` 4, `TrackDataSourceTest` 7, `AccessibilityTest` 4.
- Dengan `myoonNetwork=1`: `unavailableSongReportsReason` lulus. ID `Zz0000000Zz` gagal dengan `ERROR_CODE_IO_UNSPECIFIED` dan alasan `UNAVAILABLE` sampai ke controller dalam ±3 detik, tanpa retry.

**Manual di HP uji (Android 16) (build release `com.lumierexx.myoon`, kecuali disebut lain)**
- **Release:**
  - Beranda menampilkan keadaan kosong "Belum ada yang diputar" dengan tombol "Cari lagu" (tidak ada audio uji).
  - Cari satu judul → 20 hasil dengan sampul.
  - Lagunya diputar: PLAYING di 68,8 detik lalu 129,5 detik. R8 tidak merusak extractor maupun dekripsi signature.
- **Lagu panjang:** satu rekaman lebih dari tiga jam. Ketuk seek bar di dekat ujung → posisi 3:15:00, terus maju (11.699 → 11.722 detik) dan buffer bertambah.
- **Mode pesawat** (skrip di HP karena ADB ikut putus):
  - Lagu yang sedang jalan terus bersuara dari buffer sekitar 22 detik, lalu berhenti (ERROR) dengan kartu "Koneksi terputus" di atas dock.
  - Lagu baru yang diketuk saat offline juga gagal dengan alasan jaringan.
  - Setelah mode pesawat dimatikan, pemutar tidak mencoba ulang sendiri. "Coba lagi" melanjutkan pemutaran (2,9 → 14,8 detik).
  - Cari saat offline → keadaan "Koneksi terputus" persis desain.
  - Catatan: sekitar 12 detik setelah online, hasil pencarian muncul tanpa "Coba lagi" diketuk. Log menunjukkan `clearFocus` dari IME pada saat itu, jadi dugaan sementara keyboard HP uji mengirim ulang aksi "cari" yang tertunda. Kode Myōon tidak punya pencarian ulang otomatis.
- **Wi-Fi → data seluler** (data seluler dinyalakan sementara lalu dimatikan lagi):
  - Percobaan 1: saat Wi-Fi dimatikan lagu sudah ter-buffer penuh. Lagu berikutnya di-resolve dan di-stream lewat seluler (buffer 62 → 137 detik).
  - Percobaan 2: Wi-Fi dimatikan saat buffer baru 11,9 detik. Pemutaran tertahan sekitar 5 detik, lalu unduhan lanjut lewat seluler (buffer 65 → 120 → 177 detik) tanpa error.
  - Saat Wi-Fi kembali, pemutaran tidak terganggu.
- **Layar mati 40 menit dengan lagu asli (build release), lolos.**
  - **Persiapan:**
    - Dua lagu pertama yang dicoba ditolak YouTube (`LOGIN_REQUIRED: "Sign in to confirm that you're not a bot"`; diblokir sementara). Aplikasi menampilkan kartu "YouTube meminta verifikasi". Tidak ada jalan memutar yang dicoba.
    - Beberapa menit kemudian lagu bisa diputar lagi.
    - Antrean: 20 hasil dari satu pencarian, dengan "Ulangi: semua", lewat Wi-Fi.
  - **Pencatatan:**
    - Skrip di HP menunggu layar mati, lalu mencatat status setiap 60 detik selama 40 menit: status sesi, lagu, posisi, PID, daya, Doze, dan jaringan.
    - ADB diputus selama uji dan log baru diambil setelah selesai (`.myoon-internal/logs/3c-screenoff-30min.log`).
  - **Hasil (40 menit):**
    - PLAYING di semua 41 catatan, prosesnya tetap sama dari awal sampai akhir, dan posisi selalu maju.
    - Ada 10 pergantian lagu.
    - Pemutaran tidak berhenti; setelah uji, musik dijeda dengan `cmd media_session dispatch pause`.
  - **Catatan daya:** HP sedang diisi daya. Layar dimatikan dengan `KEYCODE_SLEEP` (`mWakefulness=Asleep`). Karena diisi daya, Doze tidak masuk (`mState=ACTIVE`). Uji tanpa charger masih bisa diulang kalau perlu.

## 2026-12-17 — Tahap 4: Koleksi, Profil, Beranda dari data asli (kode dan tes laptop)

**Yang dibuat**
- **Penyimpanan:**
  - Room 2.8.5 (KSP 2.3.15) menyimpan lagu disukai, playlist lokal, riwayat putar (maksimal 500), riwayat pencarian (maksimal 20), Mode Ringan, dan antrean terakhir. Skema diekspor ke `app/schemas/1.json`.
  - SharedPreferences tahap 3 dipindahkan otomatis ke Room, lalu file lamanya dikosongkan.
- **Navigasi:**
  - Dock berisi Beranda, Cari, dan Koleksi.
  - Tombol akun membuka Profil, dan Profil membuka Tentang.
  - Pratinjau Koleksi dan Profil dihapus dari `ui/pending`.
- **Koleksi:**
  - Cari di koleksi; chip Semua, Lagu Disukai, Playlist, dan Riwayat; urutan "Terbaru diputar" atau "Nama A–Z"; tampilan grid atau daftar.
  - Detail playlist: putar, ganti nama, hapus dengan konfirmasi, pindah lagu ke atas/bawah, dan hapus lagu.
  - Chip Album dan Artis tidak ditampilkan karena datanya belum ada.
- **Profil:**
  - Tanpa nama dan foto: ikon orang, "Tanpa akun", dan "Perangkat Lokal".
  - Jumlah lagu disukai, playlist, dan riwayat; hapus riwayat putar (dengan konfirmasi); Mode Ringan; Tentang.
- **Beranda:**
  - Chip Semua, Lagu, dan Playlist; akses cepat; "Baru Diputar"; "Lagu Disukai" dengan "Lihat semua".
  - Bagian rekomendasi dari desain (Pilihan Cepat, Rekomendasi, Artis Favorit, Lanjutkan Mendengarkan) belum ada sampai tahap 5.
- **Tombol yang kini berfungsi:**
  - Menu ⋮ di setiap baris lagu: Putar berikutnya, Tambah ke antrean, Sukai, dan Tambahkan ke playlist.
  - Pemutar: hati di samping judul, ⋮ "Opsi Lagu", dan "Tambahkan ke playlist" di baris utilitas.
  - Sheet "Tambahkan ke Playlist" dan dialog "Buat Playlist Baru" mengikuti desain.
- **Antrean terakhir:** kembali dalam keadaan jeda di lagu dan posisi yang sama. Belum ada resolve sampai tombol putar ditekan.
- **Lanjut otomatis:**
  - Hanya untuk kegagalan jaringan, saat HP online lagi, maksimal 10 menit sejak putus.
  - Tidak berlaku jika pengguna sudah menjeda, dan tidak untuk verifikasi bot, perlu login, atau lagu tidak tersedia.
  - Kartu error memberi tahu bahwa lagu akan dilanjutkan otomatis.

**Build**
- `:app:assembleRelease` berhasil (APK 3,7 MB) tanpa peringatan Kotlin.
- Dependensi runtime baru hanya `androidx.room` dan `androidx.sqlite` (Apache 2.0), dicatat di NOTICE. Robolectric hanya untuk tes.

**Tes otomatis di laptop**
- `:core:test`: 20 lulus, termasuk 9 untuk `NetworkResume`:
  - hanya jaringan;
  - tidak setelah jeda;
  - kedaluwarsa setelah 10 menit;
  - kegagalan berulang tidak memperpanjang batas;
  - error lain membatalkan.
- `:app:testDebugUnitTest` (Robolectric, Room asli di SQLite): 19 lulus.
  - `LibraryRepositoryTest` 8: suka, playlist (buat, ganti nama, tolak nama kosong, tanpa duplikat, hapus dan susun ulang, pindah, hapus berantai), urutan, dan riwayat (satu baris per lagu, batas 500, hapus).
  - `QueueStoreTest` 5: simpan, muat, posisi, indeks dibatasi, antrean kosong.
  - `LocalPrefsTest` 6: migrasi format tahap 3, migrasi ganda tanpa duplikat, pencarian baru tetap teratas, nilai awal Mode Ringan tanpa kedip, tanpa duplikat beda huruf besar, batas 20.
- Bug yang ditemukan dan diperbaiki oleh tes:
  - Penulisan riwayat pencarian berjalan paralel, sehingga urutannya bisa tertukar. Sekarang lewat satu antrean berurutan.
  - Hal yang sama diterapkan untuk penulisan dari service.
- Tes instrumentasi baru `PlaybackServiceTest.playedSongGoesToHistoryAndQueueIsSaved` belum dijalankan karena butuh HP.

**Uji di HP (2026-12-17 pagi, HP uji (Android 16), font 1,15×)**
- **Upgrade tanpa copot:** build release tahap 4 (kunci debug SDK yang sama dengan 3C) dipasang di atas 3C. Riwayat pencarian (urutan sama) dan Mode Ringan (dinyalakan dulu di 3C) ikut pindah.
- **Audio uji (build debug):**
  - Lolos: menu ⋮ (Putar berikutnya, Tambah ke antrean, Sukai), hati di Pemutar, dan riwayat ("Baru Diputar" langsung terisi).
  - Lolos, semua fungsi playlist: buat dari Pemutar dan dari tombol +, tambah, tolak duplikat ("Sudah ada di …"), pindah atas/bawah, hapus lagu, ganti nama, hapus dengan konfirmasi (Batal mempertahankan).
  - Lolos, antrean setelah tutup paksa saat memutar: kembali di lagu dan posisi yang sama, jeda, belum di-resolve; Putar melanjutkan dari sana.
- **Lanjut otomatis (release, 1 lagu YouTube, tanpa verifikasi bot):** skrip di HP menyalakan dan mematikan mode pesawat, lalu mencatat status setiap 5 detik. Log ada di `.myoon-internal/logs/`.
  - A: putus 8 detik setelah offline, lalu lanjut sendiri dalam 5 detik setelah online di posisi yang sama.
  - B: jeda ditekan saat offline, tetap jeda setelah online.
  - C: jeda ditekan setelah error, tidak lanjut setelah online.
- **Ditemukan dan diperbaiki saat uji:**
  - Detail playlist: cari, chip, dan baris urutan tetap tampil seperti desain, dan baris lagu berisi "artis · durasi".
  - Profil tampil dengan dock tanpa menu aktif, dan labelnya "Mode ringan".
  - Pesan singkat untuk Putar berikutnya dan Tambah ke antrean.
  - Saat menunggu koneksi, mini player dan Pemutar menampilkan Jeda ("Menunggu koneksi") supaya lanjut otomatis bisa dibatalkan. Sebelumnya hanya ada Putar, yang justru mencoba lagi.
- **Screenshot:** Beranda, Koleksi, detail playlist, Profil, dan Pemutar dibandingkan dengan desain final. Beda yang tersisa disengaja:
  - Belum ada data rekomendasi, Album/Artis, dan lirik.
  - Ada kartu Riwayat Putar, serta tombol Putar dan ⋮ di detail playlist.
- **Tes instrumentasi:** suite penuh pernah macet di `PlaybackServiceTest.shuffleAndRepeatModesApply` (lebih dari 20 menit tanpa log dari service). Tes yang sama lulus dalam 2 detik saat dijalankan sendiri. Atas arahan pengguna, suite dihentikan dan tidak diulang; uji manual dianggap cukup. Suite dijalankan lagi sekali di akhir rilis 1.0.
- **Tanda tangan rilis:** `keystore.properties` (diisi pengguna, tidak dibaca) dan `keystore.properties.example`. Build release gagal dengan pesan jelas jika file tidak ada atau tidak lengkap.
- **Dock:** tes baru memastikan label tetap muat di sel 4 kolom (font 1,3×) untuk Auto-DJ nanti.

## Tahap 5: Beranda dan warna sampul (2026-12-17)

- **Tes laptop:** `:core:test`, `:app:testDebugUnitTest`, dan `TitleTest` lulus semua (53 + 1).
  - Tes baru: `DiscoverTest` 10 (artis utama, artis favorit, seed, keberagaman, warna sampul), `DiscoverRepositoryTest` 4 (cache segar/basi, error tetap memakai cache, verifikasi bot menghentikan request, migrasi skema 1→2 dengan data).
- **HP (release, dipasang di atas tahap 4 tanpa copot):**
  - Migrasi Room 1→2 berhasil, dan suka, riwayat, serta antrean tetap ada.
  - Beranda menampilkan "Mirip …", Baru Diputar, Pilihan Cepat, Artis Favorit, dan Lanjutkan Mendengarkan.
  - Tint dan garis gelombang Pemutar serta kilau mini player mengikuti warna sampul.
  - YouTube: 0 lagu diputar, 1 request lagu terkait, tanpa verifikasi bot.
- Aplikasi debug dicopot dari HP atas permintaan pengguna.


## Kelancaran dan dock (2026-12-17)

**Pengukuran** (release, musik berjalan, `dumpsys gfxinfo` per bagian: scroll 3× turun dan naik, 9 pindah menu, buka/tutup Pemutar 3×). Angka menunjukkan persentase frame lambat. Log ada di `.myoon-internal/logs/smooth-gfxinfo.log`.

| | Beranda | Cari | Koleksi | Pindah menu | Pemutar |
|---|---|---|---|---|---|
| Mode Ringan mati, sebelum | 0,00 | 0,00 | 0,20 | 0,13 | 0,76 |
| Mode Ringan nyala, sebelum (sebagian di 120 Hz) | 0,23 | 0,00 | 0,19 | 1,65 | 1,72 |
| Mode Ringan nyala, sesudah | 0,47 | 0,72 | 1,23 | 0,50 | 0,45 |
| Mode Ringan mati, sesudah | 0,44 | 0,71 | 1,71 | 0,37 | 0,88 |

- **Refresh rate:** layar mendukung 60, 90, dan 120 Hz, tapi Myōon dikunci di 60 Hz oleh manajer daya HP uji. Vote `FRAME_RATE_CATEGORY_HIGH` dan 120 fps dari aplikasi diabaikan (`mIgnorePreferredRefreshRate: true`), sedangkan Setelan berjalan di 120 Hz. Ini kebijakan sistem; pengguna mengatur fps sendiri di HP. Vote dari aplikasi tidak disimpan.
- **Kesimpulan:** frame lambat di semua bagian di bawah 2% dan selisih sebelum/sesudah hanya 2–7 frame, masih dalam variasi antar-run. Rasa kurang mulus terutama berasal dari batas 60 Hz.
- **Waktu buka dari kondisi mati:** 324–376 ms. Baseline Profile khusus aplikasi tidak dibuat karena perlu menjalankan instrumentasi di HP, sementara profil bawaan Compose dan Media3 sudah terpasang lewat profileinstaller.
- **Perbaikan tetap dipasang** (mengurangi kerja, tampilan tidak berubah):
  - Posisi lagu kini punya `StateFlow` sendiri, jadi tik 500 ms hanya me-recompose seek bar, bukan seluruh shell.
  - Garis latar berhenti di tempat saat daftar di-scroll dan saat tertutup Pemutar, Profil, atau Tentang. Animasinya tetap hanya di `graphicsLayer`.
- **Haze:** input blur sudah adaptif (skala 0,25–0,75) dan GPU hanya 4–8 ms per frame, jadi tidak diubah.
- **Dock:**
  - Kaca dibuat lebih gelap (dasar 0,70, sebelumnya 0,58) supaya terbaca di atas sampul terang. Garis tepi 1 dp memakai gradien (atas 26%, bawah 12%).
  - Penanda menu kini satu kapsul yang hanya digambar di tahap draw. Ketuk membuatnya meluncur. Tekan lama mengangkatnya (skala 1,08 dengan kilau perak) supaya bisa digeser, dengan getaran halus tiap pindah menu. Layar baru pindah saat jari dilepas, dan batal mengembalikan penanda.
  - Uji di HP lolos: ketuk, geser Beranda→Cari, batal di atas Koleksi (kembali ke Cari), Mode Ringan, dan dari Profil (penanda muncul di bawah jari). Satu bug ditemukan dan diperbaiki: saat batal, penanda memakai pilihan lama.

## Tahap 6: Auto-DJ (2026-12-17)

- **Tes laptop:** `:core:test` lulus, termasuk `AutoDjTest` 6 dan `SongKeyTest` 2 (suasana, jendela artis, pelonggaran, tanpa pengulangan, pemicu tambah, seed, unggahan ganda). `:app:testDebugUnitTest` juga lulus.
  - `LocalPrefsTest` kadang membocorkan penulisan IO ke tes berikutnya. Sekarang teardown menunggu scope selesai.
- **HP (release):**
  - Menu keempat Auto-DJ ada di dock.
  - "Mulai Stasiun" dengan antrean manual memunculkan konfirmasi "Ganti antrean?". Setelah dikonfirmasi, stasiun Malam dari lagu dasarnya langsung berputar.
  - Saat sisa 1 lagu, service menambah 5 lagu (`refill +5`).
  - "Ganti" saat stasiun aktif tidak meminta konfirmasi, dan antreannya baru seluruhnya selain lagu dasar.
- **Ditemukan dan diperbaiki saat uji:**
  - Batch awal hanya 3 lagu kalau daftar terkait pendek. Sekarang diperluas dengan lagu terkait dari 2 pilihan pertama.
  - Lagu yang sama dari kanal label muncul dua kali (dengan dan tanpa nama artis di depan). Sekarang dicegah dengan kunci lagu dan artis efektif, termasuk saat "Ganti".
- **YouTube:** 2 lagu diputar, tanpa verifikasi bot.

## Tahap 7: Lirik (2026-12-17)

- **Tes laptop:**
  - `LyricsTest` 7 lulus: LRC dengan offset dan multi-stamp, baris aktif, kecocokan ≤3 detik, penolakan versi remix/live/beda artis, sinkron lebih dulu dari biasa, instrumental dianggap kosong.
  - `LyricsRepositoryTest` 4 lulus: cache, hasil meragukan disimpan sebagai kosong selama 7 hari, error tidak di-cache, parsing JSON LRCLIB.
  - Seluruh `:app:testDebugUnitTest` lulus (27 tes). Room naik ke skema 3 dengan auto-migration.
- **HP (release):**
  - Kartu "Pratinjau lirik" muncul di Pemutar.
  - "Tampilkan lirik" membuka Lirik dengan lirik sinkron dari LRCLIB, dengan baris aktif penuh dan lainnya 40%.
  - Pemutar belum menyala, jadi tidak ada lagu YouTube yang diputar.
  - Status memuat, kosong, dan error dipilih otomatis menurut data dan hanya diuji di laptop.
- `ui/pending` dan `DesignGalleryActivity` dihapus karena semua layar sudah nyata.

## Dock mengikuti foto acuan pengguna (2026-12-17)

- Atas permintaan pengguna (3 foto), dock dan mini player memakai `DockLook`, sedangkan panel lain tetap memakai silver glass desain:
  - Kaca asap gelap, bingkai abu tipis rata, tanpa garis terang di atas.
  - Penanda aktif berupa kapsul abu (lebih terang di kiri atas) dengan bingkai tipis.
  - Label semi-bold 13 sp, ikon 24 dp, dan menu tidak aktif berwarna abu terang.
- Saat ditekan lama, penanda menjadi lensa gelap bening dengan bingkai lebih terang. Menu yang tertutup lensa ikut terang.
- Dicek di HP (release): tampilan diam dan saat digeser, lalu gerakan dibatalkan.

## Dock mengecil saat scroll dan animasi pindah menu (2026-12-17)

- **Perilaku dock:**
  - Scroll ke bawah ≥48 dp melipat menu jadi lingkaran berisi ikon aktif. Mini player turun ke sebelahnya dan menampilkan judul dan artis.
  - Dock terbuka lagi saat scroll ke atas ≥48 dp, saat daftar ditarik di posisi paling atas, atau saat lingkaran diketuk. Mengetuk lingkaran tidak memindahkan layar.
  - Dock tetap penuh saat pindah menu, saat tidak ada lagu, di daftar yang tidak bisa di-scroll, saat TalkBack aktif, dan di Profil.
  - Satu pegas yang bisa berbalik arah, dibaca di tahap layout dan gambar. Tinggi area dock tetap, jadi padding daftar tidak berubah.
- **Tampilan:**
  - Pindah menu memakai animasi fade dan geser kecil sesuai arah menu.
  - Mini player diberi tint gelap dari sampul, menu tetap silver, dan penanda yang diangkat mendapat kilau perak.
  - Kaca lebih tembus: base desain 0,58 dan dock 0,55.
  - Kartu "Pratinjau lirik" di Pemutar sekarang padat, karena sebelumnya bayangan tab di bawahnya ikut ter-blur dan tembus.
- **Tes laptop:** `DockScrollTest` 3 lulus (ambang, gerakan kecil bolak-balik, buka di atas, ketuk). Seluruh unit test app lulus (30 tes).
- **HP (release):**
  - Lulus: scroll turun/naik, ketuk lingkaran (tetap di Beranda), gerakan kecil tidak membuat dock berkedip, geser penanda Beranda→Cari (layar pindah ke Cari), serta Mode Ringan (permukaan solid, lipat dan geser tetap jalan). Mode Ringan dikembalikan ke mati.
  - Scroll Beranda: 755 frame, 0,26% lambat (sebelumnya 0,47%), jadi blur tidak perlu diringankan.
  - Tombol Back dari skrip uji keluar dari aplikasi. Sejak itu skrip tidak pernah mengirim Back.

## Bug sebelum 1.0 (2026-12-17)

- **Suasana Auto-DJ:**
  - Di HP, pilih Malam lalu Mulai Stasiun menghasilkan "Stasiun Aktif · Malam · Akustik & Ambien".
  - `AutoDjControllerTest` membuktikan suasana Malam menaikkan lagu bernuansa malam ke urutan depan dan tersimpan di sesi untuk penambahan lagu.
  - Laporan "Campuran" tadi pagi berasal dari ketukan uji yang gagal tanpa ketahuan, karena layar belum selesai dimuat.
- **Lirik setelah skip (HP, release):**
  - Ketuk baris saat dijeda: posisi pindah ke 0:56,9, lagu tetap dijeda, dan baris itu langsung tersorot. Sebelumnya ketukan baris ikut memutar lagu.
  - "Lagu berikutnya" di layar Lirik: dalam 0,6 detik lirik lagu barunya tampil dari atas tanpa sisa lirik lama.
- **Jumlah tes:** angka 39 adalah `core` 20 + `app` 19 di tahap 4. Sekarang `core` 45 + `app` 31 + `provider-youtube` 2. Tidak ada tes yang dihapus: jumlah `@Test` per commit selalu naik.
- **Input HP:** semua input lewat `tools/device-input.sh`, yang berhenti kalau Myōon tidak di layar depan.
- **YouTube:** 2 lagu.

## Fitur terakhir 1.0: cadangan dan impor link (2026-12-17)

- **Cadangkan/Pulihkan data (Profil):**
  - File JSON (`myoon-backup` versi 1) berisi suka, playlist, dan riwayat, disimpan lewat pemilih file Android.
  - Pemulihan memeriksa seluruh file dulu: format, versi, setiap field, setiap rujukan lagu, dan batas 20 MB. Setelah lolos, data digabung dalam satu transaksi.
  - Aturan gabung: suka dan riwayat yang belum ada ditambahkan, riwayat yang sudah ada memakai waktu terbaru dan hitungan terbesar, dan playlist bernama sama mendapat lagu yang belum ada.
  - Pulihkan dua kali tidak menambah apa pun. File rusak ditolak dengan pesan "Data tidak diubah".
- **Impor dari link (Koleksi):**
  - Menerima link `music.youtube.com`, `youtube.com`, `youtu.be`, `watch?…&list=`, dan ID polos. Daftar akun (LM, LL, WL) dan mix RD ditolak sebelum ada permintaan ke YouTube.
  - Playlist publik atau tidak publik dibaca lewat `PlaylistExtractor` NewPipe tanpa login, maksimal 20 halaman atau 1.000 lagu. Lagu privat, terhapus, tanpa durasi, atau ganda dihitung "dilewati".
  - Hasilnya disimpan sebagai playlist lokal baru. Nama yang sama otomatis diberi " (2)". Verifikasi bot dilaporkan apa adanya.
- **Kartu "Pratinjau lirik":** sekarang selalu tampil, dengan isi memuat, lirik, "Lirik belum tersedia", atau gagal dengan "Coba lagi" (permintaan pengguna).
- **Tes laptop:**
  - `BackupTest` 3: bolak-balik, gabung dua kali, 7 jenis file rusak tanpa perubahan.
  - `PlaylistLinkTest` 2 (15 bentuk link) dan `PlaylistImporterTest` 2.
  - Total `core` 47 + `provider-youtube` 2 + `app` 36 = 85, semua lulus.
- **HP (release):**
  - Impor link sebuah album menghasilkan playlist lokal 10 lagu (42 menit) yang langsung terbuka.
  - Link Spotify ditolak di dalam dialog dengan pesan yang jelas.
  - Cadangkan/Pulihkan belum diuji di HP, karena pemilih file adalah aplikasi lain dan menurut aturan input aku tidak boleh mengetuknya. Bagian ini butuh ketukan pengguna.


## Pengecekan HP gabungan dan persiapan 1.0 (2026-12-17)

- **Lirik di HP (release):**
  - Error: jaringan Myōon diblokir per aplikasi (`cmd connectivity`). Kartu menampilkan "Gagal memuat lirik" + "Coba lagi".
  - Setelah jaringan dibuka, "Coba lagi" menampilkan skeleton memuat kira-kira 0,2 detik, lalu liriknya.
  - Kosong: belum terbukti di HP. Lagu tanpa lirik di daftar tes ternyata punya lirik di LRCLIB. Status ini tercakup tes laptop.
- **Animasi pindah menu:** rekaman layar Koleksi → Beranda memperlihatkan fade + geser pendek selama ±150 ms tanpa layar kosong.
- **Font 1,3×:** Auto-DJ, Lirik, dan dock kecil tetap terbaca, tidak terpotong, dan tidak tumpang-tindih. Setelan dikembalikan ke 1,15.
- **TalkBack:** pemeriksaan pohon aksesibilitas menemukan 0 tombol tanpa label di Auto-DJ dan Lirik. Di Beranda, sampul kartu "Mirip …" belum berlabel, lalu diperbaiki ("Putar <judul>"). Saat TalkBack dinyalakan, TalkBack membuka tutorialnya sendiri (aplikasi lain), jadi pembacaan dock tidak dicek lewat input. TalkBack dimatikan lagi.
- **Tentang:** baris Lisensi (GPL-3.0-or-later), kredit LRCLIB, dan slot "Kode sumber" yang tersembunyi selama `source_url` di `res/values/config.xml` masih kosong.
- **NOTICE:** dilengkapi dengan dependensi transitif dari `releaseRuntimeClasspath`: kotlinx.serialization, Accompanist drawablepainter, anotasi (Apache 2.0 / MIT), dan LRCLIB sebagai layanan daring.
- **Rilis:** versionName 1.0.0 (versionCode 100), ditandatangani dengan skema v2 memakai kunci rilis.
- **Layar mati 15 menit:** Auto-DJ berjalan tanpa charger dan dengan ADB diputus. Setelah 4 menit stasiun menambah 8 lagu sendiri (`refill +8`), dan di akhir lagu masih diputar.
- **Suite instrumentasi (sekali, HP terbuka):**
  - 19 tes OK, termasuk 2 tes YouTube yang sengaja dilewati.
  - Percobaan pertama gagal karena HP terkunci. Percobaan berikutnya menemukan bug nyata: dengan font 1,3× di lebar 369 dp, label "Beranda" terpotong. Label dock sekarang mengecil otomatis hanya saat tidak muat.
  - Aplikasi debug sudah dihapus lagi.
- **8 layar vs desain final:** cocok. Bedanya hanya keadaan data dan koreksi pengguna (dock, seek bar, garis latar).

## 1.0.1: Auto-DJ hanya musik, cache kecil (2026-12-18)

- **Penyebab:** lagu terkait diambil dari daftar "Berikutnya" di halaman tonton YouTube biasa, yang mencampur vlog, episode, dan Shorts. Saringannya cuma durasi.
- **Sumber baru:** radio YouTube Music (`RDAMVM<id>`) lewat `PlaylistExtractor`. Probe ke dua lagu: masing-masing 24 item, semuanya lagu atau video musik dengan durasi.
- **Saringan `AutoPickFilter` (`:core`)** untuk semua lagu yang masuk otomatis:
  - Menolak Short, Live, Video biasa, item tanpa durasi, dan durasi di bawah 60 detik atau di atas 15 menit (lebih panjang hanya kalau lagu dasarnya panjang).
  - Menolak judul bukan musik (vlog, #shorts, podcast, full episode).
  - Item bukan musik dibuang sebelum disimpan ke cache.
  - Kalau kurang, sisanya diisi dari lagu artis lagu dasar (pencarian berfilter lagu) dan lagu disukai, dengan saringan yang sama.
  - Lagu yang dipilih manual tidak lewat saringan ini.
- **Cache kecil:**
  - Cache audio dihapus seluruhnya (keputusan pengguna): semua lagu di-stream. Sisa cache versi lama dihapus saat aplikasi dibuka.
  - Sampul maksimal 32 MB di disk dan 10% memori.
  - Lirik maksimal 300 lagu.
  - Daftar lagu terkait disimpan 7 hari. Daftar dari sumber lama dan lagu yang tidak dipakai lagi dihapus.
- **Tes laptop:** `AutoPickFilterTest` 3 (campuran lagu, Short, vlog 12 menit, live) dan tes controller untuk build, refill, dan pengisian. Tes controller sempat menemukan vlog yang lolos lewat cache Room, dan sudah diperbaiki. Total core 50 + provider 2 + app 37.
- **HP (1.0.1 dipasang di atas 1.0.0):**
  - Data utuh: suka, playlist, dan riwayat.
  - Satu stasiun berisi 8 lagu, dan refill pertama (`refill +8`) juga 8 lagu. Semuanya lagu atau video musik berdurasi 3–6 menit, tanpa vlog atau Shorts.
  - Rak "Mirip …" menampilkan lagu.
  - Lagu YouTube yang dipakai: 2.
- **Tanpa cache audio:**
  - Putar dan lompat posisi (ke 3.43) berjalan.
  - Blokir jaringan per aplikasi tidak memicu lanjut otomatis, karena status jaringan HP tidak berubah. Setelah sinyal jaringan berubah, log menunjukkan "online again: resuming" dan lagu diputar lagi.
  - Uji Wi-Fi mati 2 menit gagal diselesaikan: Wi-Fi tidak menyala lagi dari skrip, jadi hasil lanjut otomatis setelah Wi-Fi kembali belum terbukti.
- **Catatan:** riwayat dari sesi 1.0.0 masih berisi video bukan musik, yang muncul sebagai pilihan "Dasar" dan di Baru Diputar.
- **Riwayat bukan musik (permintaan pengguna):** riwayat lama tidak dihapus.
  - Item bukan musik disembunyikan dari pilihan "Dasar" Auto-DJ dan dari bahan rekomendasi Beranda. Riwayat dan Koleksi tetap menampilkannya.
  - Penentunya kategori video di halaman tonton ("Music", atau kanal "- Topic"). Dicek dengan tiga video: satu berkategori Education, dua Music.
  - Hanya lagu yang akan dipakai yang dicek, maksimal 6 per kali. Hasilnya disimpan di tabel Room `music_check` (skema 4, AutoMigration), jadi tiap lagu cukup dicek sekali. Lookup yang gagal tidak disimpan.
  - Tes `MusicCheckTest` 2. Total core 50 + provider 2 + app 39.
- **Aturan baru di AGENTS.md:** tidak ada perintah yang memengaruhi seluruh HP atau aplikasi lain. Perubahan seperti itu dilakukan pengguna.
- **Uji jaringan putus (HP, 1.0.1, pengguna yang memutus internet):**
  - Log: lagu error jaringan (2001). Wi-Fi tervalidasi lagi 4 detik kemudian, dan audio jalan lagi sendiri 2 detik sesudahnya tanpa ketukan. Lagu diputar terus 6 menit, lalu dijeda karena headset dilepas.
  - Putusnya yang terekam di log hanya beberapa detik, bukan 2 menit penuh.
  - Pilihan "Dasar" dan Beranda tidak lagi menampilkan video bukan musik, dan riwayat tetap utuh.

## 1.1.0: login YouTube Music opsional (2026-12-19)

- **Profil:** baris "Masuk ke YouTube Music". Sebelum login muncul peringatan: cara tidak resmi, sesi bisa keluar, akun bisa dibatasi, dan saran memakai akun cadangan. Setelah login, profil menampilkan nama akun dan baris "Keluar dari akun".
- **Login:** WebView membuka halaman Google asli, tanpa JavaScript bridge dan tanpa injeksi, jadi password tidak dibaca. Hanya halaman https Google/YouTube yang dibuka. Kalau Google menolak WebView (`/signin/rejected`), layar berhenti dengan pesan dan tidak mencoba cara lain.
- **Sesi:**
  - Cookie diperiksa dulu ke akun, baru disimpan.
  - Penyimpanan AES-256-GCM dengan kunci Android Keystore (`myoon_session`) di `no_backup/session.bin`.
  - Dikecualikan dari backup dan device transfer (`data_extraction_rules`) serta dari "Cadangkan data" (cadangan hanya berisi Room).
  - Cookie tidak pernah masuk log. Cookie hanya dikirim ke `music.youtube.com`: redirect tidak diikuti, cookie jar dimatikan, dan network guard menolak host lain.
  - Cookie, storage, dan cache WebView dihapus tepat setelah login.
- **Baca:** Koleksi mendapat chip "YouTube Music" (lagu disukai akun dan playlist akun, bisa diputar). Beranda mendapat maksimal 3 baris rekomendasi akun, khusus lagu. Data akun hanya disimpan di memori. Lewat API web YouTube Music (InnerTube WEB_REMIX + SAPISIDHASH) di `:provider-youtube`.
- **Tulis:** hanya suka dan batal suka. Kalau gagal, muncul pesan dan tidak diulang otomatis. Sesi kedaluwarsa langsung keluar dengan pesan.
- **Keluar:** menghapus file sesi, kunci Keystore, serta cookie, storage, dan cache WebView.
- **Pencarian dan stream** tetap tanpa login.
- **Tes laptop:** `AccountRepositoryTest` 4 (cookie terenkripsi dan bertahan setelah restart, keluar menghapus semua, login gagal tidak menyimpan apa pun, file rusak atau sesi kedaluwarsa) dan `YouTubeMusicAccountTest` 4 (SAPISIDHASH, cookie hanya ke music.youtube.com, error, parser). Total core 50 + provider 6 + app 43.

### 1.1.0: crossfade dan "Dengarkan Lagi" (2026-12-20)

- **Crossfade 4 detik:** antrean dan sesi tetap di satu ExoPlayer. Pemutar kedua tanpa sesi dan tanpa audio focus memuat 4 detik terakhir lagu lama 10 detik sebelumnya, lalu memudar keluar (equal power) sementara pemutar utama pindah ke lagu berikutnya. Jeda, seek, skip, atau error langsung menghentikan transisi. Kalau ekor lagu belum siap, perpindahan tetap gapless. Tidak berlaku untuk repeat-one, timer "akhir lagu", lagu di bawah 30 detik, atau lagu terakhir.
- **Profil:** "Transisi halus antarlagu" (default aktif, untuk Auto-DJ dan antrean) dan "Juga di playlist" (default mati, berlaku untuk playlist, Lagu Disukai, dan playlist akun). Asal antrean disimpan supaya antrean yang dipulihkan tetap mengikuti aturan yang sama.
- **Beranda "Dengarkan Lagi":** lagu musik yang diputar minimal 2 kali, di luar 10 putaran terbaru (yang sudah tampil di "Baru Diputar"). Urutannya dari yang paling sering diputar, lalu yang paling lama tidak diputar. Rak baru muncul kalau ada minimal 4 lagu.
- **Tes laptop:** core 56, provider 6, app 48, semua lulus. Pengecekan di HP belum dilakukan karena ADB tidak tersambung.
- **HP:** fade awalnya batal ~50 ms setelah mulai, karena pemutar melaporkan `SEEK_ADJUSTMENT` saat lagu berikutnya siap. Sekarang hanya seek oleh pengguna, jeda, ganti lagu, atau berhenti yang membatalkan. Log `MyoonCrossfade` mencatat satu baris per perpindahan lagu (start, done, cancelled, atau off beserta alasannya). Pengguna sudah mendengar crossfade di HP.

### 1.1.0: perapian animasi (2026-12-20)

- **Tekan:** satu modifier `pressScale` (`ui/components/Press.kt`). Tombol, chip, dan kartu kecil mengecil ke 0,92, baris dan kartu lebar ke 0,97, lalu kembali dengan pegas. Hanya layer yang berubah. Ikon putar/jeda dan suka berganti dengan fade dan skala.
- **Buka Lirik:** layar Lirik membesar dari kartu "Pratinjau lirik" (340 ms; menutup 300 ms). Klip dan sudut kartu berubah di layer, dan header (sampul kecil, judul) bergerak dari atas kartu ke tempatnya. Daftar lirik disembunyikan sampai posisi pertamanya siap, jadi tidak ada lompatan.
- **Baris lirik:** daftar meluncur ke baris baru (520 ms). Baris aktif menyala dan membesar 3 % dalam 380 ms, baris sebelumnya meredup. Saat pengguna menggulir, daftar berhenti mengikuti lalu lanjut 3 detik setelah berhenti. Perpindahan baris hanya me-recompose dua baris yang terlibat.

### Eksperimen liquid glass (branch `liquid-glass`, 2026-12-20)

- Backdrop 2.0.2 (Apache-2.0) dipakai untuk dock dan mini player, Android 13+ di luar Mode Ringan. Bisa dimatikan lewat `LiquidGlass.ENABLED`.
- Scroll Beranda di release, 12 geser dalam 30 detik. Build main: jank 0,32 %, p90 19 ms, p99 24 ms, GPU p90 8 ms. Build liquid: jank 0,51 %, p90 21 ms, p99 26 ms, GPU p90 10 ms. Kenaikannya kecil, dan pengukuran liquid diambil tepat setelah aplikasi dibuka (gambar masih dimuat).
- Pemutar 30 detik di main, lagu berjalan: 1806 frame, jank 0,06 %.

### Penyederhanaan layar lisensi (2026-12-20)

- Layar Lisensi sumber terbuka menampilkan ringkasan GPL Myōon. Berkas lisensi dan NOTICE tetap disertakan di APK.
- Build debug dan release berhasil dengan JDK 21. Ketiga tes `LicenseAssetsTest` lulus.
- Build release terpasang lewat wireless ADB di HP uji (Android 16). Alur Profil → Tentang → Lisensi sumber terbuka berhasil. Pada skala font 1,15×, ringkasan GPL terlihat utuh dan bagian yang ditandai sudah hilang. Screenshot disimpan di `.myoon-internal/verification/licenses-hp-uji.png`.
- Katalog di Tentang menampilkan “YouTube Music”. Layar lisensi memuat imbauan agar Myōon tetap dibagikan gratis. Build release dan tiga tes lisensi lulus lagi. Kedua teks terlihat utuh di HP uji (Android 16). Screenshot disimpan di `.myoon-internal/verification/about-katalog.png` dan `.myoon-internal/verification/lisensi-gratis-hp-uji.png`.

### Cari: chip Semua, Lagu, Video (2026-12-20)

- Penyebab lagu tidak muncul: Cari hanya memakai filter "songs" YouTube Music. Untuk satu lagu bergaya slowed, filter itu mengembalikan 22 lagu yang tidak terkait. Versi yang dicari hanya muncul di filter video YouTube Music dan di pencarian YouTube biasa.
- Chip baru: Semua (bawaan; lagu YouTube Music dan hasil YouTube biasa), Lagu, dan Video. Di Semua, lagu resmi yang cocok dengan kata kunci ada di atas, lalu unggahan lewat `AutoPickFilter` (tanpa Shorts, siaran langsung, durasi di bawah 1 menit atau di atas 15 menit), lalu lagu lainnya. Remix dan cover tidak dibuang. Video yang sama atau unggahan dari lagu yang sudah tercantum dilewati.
- Uji jaringan: 3 pencarian (lagu, video musik, video biasa), tanpa memutar lagu. Gabungan Semua menaruh versi yang dicari di urutan ke-6, setelah 5 lagu resmi. Itu kemudian diperbaiki: lagu yang tidak cocok dengan kata kunci sekarang turun ke bawah (tes `SearchMergeTest`). Urutan baru ini belum diuji ulang ke jaringan.
- Tes `:core`, `:provider-youtube`, dan `:app` lulus. Build release berhasil, belum dipasang.

### Lima fitur terakhir 1.1 (2026-12-20)

- **Normalisasi volume** (Profil, default aktif): memakai loudness dari YouTube. Lagu keras dipelankan, lagu pelan dikeraskan maksimal +4 dB lewat limiter `LoudnessEnhancer`. Berlaku juga di pemutar ekor crossfade. Lagu tanpa data loudness (termasuk file lokal) tetap di levelnya.
- **Simpan antrean** sebagai playlist lokal dari sheet antrean Pemutar.
- **Halaman artis**: ketuk nama artis di Pemutar, di baris lagu, atau di Artis Favorit; baris lagu juga punya menu "Lihat artis". Isinya pencarian lagu untuk nama itu, disaring ke artis tersebut, dengan tombol Putar semua dan Acak. Artis Favorit melewati kanal kompilasi.
- **Equalizer** (Profil dan ⋮ Pemutar): band dari perangkat, preset, Kustom yang tersimpan, penguat bass, headroom otomatis, dan tombol Equalizer sistem kalau panelnya ada. Default mati.
- **Musik di perangkat** (chip Koleksi): MediaStore Audio dengan izin audio saja, diminta saat chip dibuka pertama kali. File di bawah 30 detik dilewati. Bisa dikelompokkan per artis, album, atau folder. File yang hilang ditandai "Tidak tersedia di perangkat". Lirik dari `.lrc` di sebelah file kalau bisa dibaca; di Android 11+ izin audio biasanya tidak mencakup file `.lrc`, jadi lirik jatuh ke LRCLIB berdasarkan tag.

### 1.1.1: lagu lebih cepat mulai (2026-12-25)

- **Laporan:** lagu lama mulai setelah aplikasi dipasang ulang, datanya dihapus, atau lama tidak dipakai.
- **Penyebab:** setiap resolve juga mengunduh `next` (475–487 KB, 717–819 ms di laptop) yang tidak dipakai untuk memutar. Lagu pertama juga menunggu DNS dan TLS. Selain itu, lagu berkategori selain Music tidak mendapat jawaban tersimpan di `MusicCheck`, jadi bisa diperiksa lagi saat aplikasi dibuka, bersamaan dengan lagu yang mau diputar.
- **Perbaikan:** `next` dilewati, koneksi disiapkan saat aplikasi dibuka, dan setiap kategori yang diketahui mendapat jawaban yang disimpan.
- **Ukuran di laptop** (`ResolveTimingLiveTest`, 2 lagu, tanpa memutar): lagu pertama 1.315–2.252 ms tanpa persiapan koneksi, 568–777 ms dengan persiapan (masing-masing 3 kali). Resolve berikutnya 1.167 ms sebelum dan 416–710 ms sesudah perubahan.
- **Tes laptop:** `:core`, `:provider-youtube`, dan `:app` lulus. `lintDebug` lulus (sebelumnya 27 error anotasi Media3 di `Crossfader`).
- **Belum diuji di HP.**

### 1.1.1: audit keamanan (2026-12-25)

- Ditutup: sisa cookie login yang batal, penyaring alamat login yang terlalu longgar, tangkapan layar saat login, file cadangan berbahaya, akses aplikasi lain ke antrean, dan dependensi tanpa checksum. Rinciannya di [arsitektur](architecture.md).
- Terbukti sebelum perbaikan: judul 3 juta karakter di file cadangan membuat Lagu Disukai gagal dibaca (`SQLiteBlobTooBigException`), dan `accounts.google.x.com` lolos penyaring.
- **HP uji (Android 16), 1.1.1 sebelum audit:** setelah pasang baru, lagu pertama bersuara sekitar 1,3 detik sesudah perintah putar (satu lagu).
- Tes `:core`, `:provider-youtube`, `:app`, dan `lintDebug` lulus. Build dengan checksum yang diubah ditolak. Login, tombol headset, dan notifikasi belum diuji di HP.

### 1.1.1: audit bug (2026-12-25)

Dari membaca kode dan uji server gambar/lirik, bukan dari log HP.

- **Pemutaran:** putus jaringan sebentar saat lagu berikutnya disiapkan dicoba lagi. Berikutnya/Sebelumnya setelah error langsung memutar. HTTP 403 mencari ulang URL tepat satu kali. Stasiun Auto-DJ lama tidak mengisi yang baru, dan mode acak menghitung sisa lagu menurut urutan acaknya. Crossfade berhenti saat ada telepon.
- **Sampul:** ada alamat cadangan dan percobaan ulang saat kembali online. Pemutar memakai sampul 1080 px (`hq720` untuk video).
- **Lirik:** hiasan judul ("| Official Lyric Video", "- Remastered 2011") dibersihkan, artis dengan "and" diterima, lirik berwaktu didahulukan, dan `.lrc` UTF-16/BOM terbaca. Jawaban "tidak ada" dari aturan lama ditanyakan ulang.
- **Koleksi dan akun:** menyukai file lokal tidak lagi mengirim ID-nya ke akun. "Di perangkat" memindai setelah izin diberikan dari Pengaturan. Cadangan mencocokkan lagu lokal menurut judul, artis, dan durasi; yang tidak ada dilewati dan disebutkan. Login yang ditutup di tengah pemeriksaan dibatalkan. Rotasi tidak lagi memulai ulang layar.
- Tes `:core` 80, `:provider-youtube` 8 (4 uji jaringan dilewati), `:app` 64 lulus. **Belum diuji di HP.**

### 1.2 tahap A: gerakan (2026-12-25)

- Kunci fitur dibuka pengguna untuk 1.2. Tampilan diam tidak berubah; yang baru hanya gerakannya.
- `PlayerMotion` (0 = mini player, 1 = Pemutar) digerakkan jari atau pegas dan hanya dibaca saat menggambar. Kotak Pemutar tumbuh dari mini player, sampulnya dari lingkaran 40 dp.
- Sampul Pemutar bisa digeser ke lagu sebelum/sesudahnya menurut urutan putar (termasuk acak). Lagu yang dijeda tetap dijeda.
- Getaran singkat di suka, putar, ganti lagu, acak, dan ulang; mengikuti setelan getaran sentuh sistem.
- Tes: `PlayerMotionTest` dan `PlayerGestureTest` (sentuhan nyata di Robolectric, dengan gambar tiap posisi). **Kelancaran, getaran, dan kaca di HP belum diuji.**
- **HP uji (Android 16), 1.2.0-alpha1:** terpasang di atas 1.1.1 tanpa kehilangan data; 47 dari 4.094 frame terlambat (1,15%), tanpa crash. Getaran belum bisa dinilai.
- **Ditemukan di HP:** lagu lokal gagal dengan "Terjadi kesalahan" karena izin audio belum diberikan. Sejak alpha2 kartu errornya menyebutkan izin dan menawarkan tombolnya; lagu diputar lagi dan sampul dimuat setelah diizinkan. File yang hilang juga disebutkan.

### 1.2 tahap B: album, artis, playlist (2026-12-25)

- **Terbukti dari server asli tanpa login** (`CollectionsLiveTest`): album artis, foto artis, dan playlist 236 lagu terbuka. Pencarian album memberi sekitar 20 hasil tanpa halaman kedua, jadi daftar album artis menggabungkan pencarian "nama album" dan "nama". Daftarnya bisa tidak lengkap.
- **Tidak tersedia dari extractor:** tahun rilis, jenis album atau single, dan album dari sebuah lagu. Karena itu tidak ada tombol "Lihat album" di Pemutar.
- `BrowseViewModel` menyimpan tumpukan halaman (kembali satu per satu, tetap ada setelah proses dimatikan sistem). Halaman ini dan Recap sekarang di bawah dock, jadi mini player tetap terlihat.
- Lagu album memakai sampul album yang persegi. "Simpan" membuat playlist lokal.
- Layar album belum ada di desain final; disusun dari komponen yang ada.

### 1.2 tahap C: widget, pintasan, panel media, link (2026-12-25)

- **Widget** lagu saat ini (4×2, bisa diperkecil jadi satu baris): sampul, warna sampul, lagu sebelumnya, putar/jeda, berikutnya. Tanpa pustaka baru (`RemoteViews`).
- **Pintasan ikon:** Cari lagu, Lanjutkan, Lagu disukai, Auto-DJ. Muncul setelah Myōon dibuka sekali.
- **Panel media dan headset:** tombol putar melanjutkan antrean terakhir walaupun Myōon tertutup.
- **Link:** lagu, album, dan playlist publik dari music.youtube.com, atau lewat "Bagikan" dari aplikasi lain. Link artis belum bisa. Android 12+ hanya membuka link langsung di Myōon kalau pengguna mengizinkannya di setelan aplikasi, karena situsnya bukan milik proyek ini; "Bagikan" selalu bisa.
- Terbukti dari server asli: halaman album dari link mendapat nama, dan sampul perseginya ditemukan lewat pencarian album dengan ID yang sama.

### 1.2 tahap D: Pemutar baru (2026-12-25)

- Pengguna menyetujui penggantian desain final Pemutar. Ukuran dan susunannya di [desain](design.md).
- **Satu gerakan untuk kartu bawah:** ditarik ke atas jadi Lirik mengikuti jari, ditarik ke bawah menutup Pemutar. Header, baris paling atas, dan antrean bisa ditarik ke bawah untuk kembali.
- **Ditemukan dan diperbaiki saat pengujian:**
  - Sentuhan di tempat kosong Lirik tembus ke kartu Pemutar di bawahnya. Tesnya terbukti gagal kalau penahannya dilepas.
  - TalkBack masih membaca tombol Pemutar yang tertutup Lirik. Tesnya gagal sebelum diperbaiki.
  - Kontrol tertutup kartu di layar 320 × 568 dp dengan font 1,6×.
  - Batas gradasi terlihat patah di sampul putih.
- Tes baru `PlayerCardTest` memakai sentuhan nyata di Robolectric, dengan gambar tiap keadaan.
- Tes `:core` 86, `:provider-youtube` 13 (5 uji jaringan dilewati), dan `:app` 93 lulus. Lint 0 error. APK rilis 1.2.0-alpha6 jadi.
- **Belum diuji di HP:** kelancaran tarikan, kaca di atas sampul asli, dan TalkBack.

### 1.2 tahap E: bentuk suara dan cahaya bas (2026-12-26)

- **Seek bar** setebal keras-pelannya lagu, dan **cahaya Pemutar** (juga Lirik) mengikuti basnya. Keduanya dari suara lagu yang sebenarnya; cara kerjanya di [arsitektur](architecture.md).
- **Diuji dengan lagu sungguhan:** rumus pertama menggambar lagu modern sebagai balok rata, karena kerasnya hampir sama dari awal sampai akhir. Rumus sekarang dipilih dari gambar tujuh lagu berlisensi bebas (tidak disimpan di repo).
- **Data lama aman:** skema 5 hanya menambah tabel `sound_prints`. `MigrationTest` membuka database versi 4 berisi lagu disukai, playlist, dan riwayat; semuanya tetap ada.
- **Beban:** membaca satu detik suara butuh sekitar 0,3 ms di laptop. Lagu yang diputar ulang tidak ditulis ulang ke database.
- Tes baru: `SoundPrintsTest` (ExoPlayer asli dengan file suara; hanya speakernya tiruan), `SoundLooksTest` (tebal bar dan terang cahaya dari piksel), `SoundPrintTest`, `BeatTest`, dan `MigrationTest`.
- `AppRequestTest` kadang gagal karena tes dan aplikasi memasang pintasan bersamaan di tiruan sistem Robolectric. Tesnya sekarang menunggu pintasan dari aplikasi.
- Tes `:core` 106, `:provider-youtube` 13 (5 uji jaringan dilewati), dan `:app` 105 lulus. Lint 0 error. APK rilis 1.2.0-alpha7 jadi.
- **Belum diuji di HP:** kelancaran, baterai, dan ketepatan cahaya dengan suara, terutama lewat Bluetooth.

### 1.2 tahap F1: fondasi rombak UI (2026-12-26)

- **Yang berubah:** tiga warna permukaan, lima gaya teks, sampul daftar 56 dp, tanpa garis pemisah, tanpa pinggiran atau kilap pada kartu, chip, dan tombol di halaman. Garis gelombang latar dihapus. Kaca hanya untuk dock, mini player, menu, dan tombol di atas sampul. Aturannya di [desain](design.md).
- **Cahaya dari sampul:** lagu yang dimuat mewarnai bagian atas semua menu dan Profil. Lagu yang sedang diputar diberi tiga bar bergerak di atas sampulnya.
- **Diperbaiki saat pemeriksaan di HP uji:** kaca dock di Profil tetap memantulkan posisi awal animasi geser, bukan halamannya; chip lagu dasar di Auto-DJ terlalu lebar; bar 30 gambar per detik membuat scroll tersendat (23 frame terlambat), sekarang mengikuti setiap frame (7).
- **Kelancaran di HP uji** (`dumpsys gfxinfo`, gerakan yang sama untuk kedua versi):

| Keadaan | alpha7: frame terlambat | alpha8: frame terlambat |
|---|---|---|
| Beranda digeser, musik dijeda (3 kali) | 0,18–0,45% | 2,29–2,68% (12–14 dari sekitar 520) |
| Beranda digeser, musik berjalan | 0,55% (1 kali) | 0,66% dan 0,68% |
| Pemutar, musik berjalan | 0,00% (3 kali) | 0,00% dan 0,05% |

- **Beranda saat musik dijeda lebih buruk dari patokan.** Pada pengukuran terpisah yang memisahkan jenis frame, 36 dari 41 frame pertama setelah layar diam terlambat, sedangkan saat bergerak 4 dari 1.700. Dugaan: garis latar alpha7 menggambar terus sehingga GPU tidak pernah melambat. Alpha7 belum diukur dengan cara terpisah ini, jadi dugaan itu belum terbukti.
- **Penyebab frame pertama terlambat (dari rekaman yang sama):** frame pertama setelah diam hanya punya batas 16,7 ms, sedangkan saat bergerak 33 ms. Bagian GPU-nya 12–15 ms, saat bergerak sekitar 5 ms, karena GPU baru bangun. Pengguna menerima ini selama gerakannya mulus; tidak ada animasi latar yang ditambahkan untuk menutupinya.
- **CPU saat layar mati**, satu lagu, pencatatan bentuk suara menyala dan mati bergantian tiap 30 detik: 15,8% berbanding 15,0% dari satu inti (sekitar 70 detik). Pengukuran kedua 15,2% berbanding 13,7%, tetapi layar sempat menyala di tengahnya. Selisihnya kecil dan sampelnya pendek; dampak ke baterai belum diukur.
- Beban pengukuran memakai build sementara yang tidak disimpan di repo.
- Tes `:core` 106, `:provider-youtube` 13 (5 uji jaringan dilewati), dan `:app` 110 lulus. Lint 0 error. APK rilis 1.2.0-alpha8 jadi.
- **Belum diuji di HP:** TalkBack, font 1,3 dan 2,0, layar pendek, lagu tanpa sampul, sampul putih, layar mati 15 menit, serta Lirik dan antrean dengan warna baru.

### 1.2 tahap F2A: Pemutar "Busur" dan mini player (2026-12-26)

- **Yang berubah:** Pemutar bersampul busur dengan seek bar neon di tepinya, waktu besar saat digeser, tiga baris lirik, tombol putar putih, dan kapsul kaca. Data dan aksi dipisah dari susunannya untuk tampilan Orbit dan Polos nanti. Rinciannya di [desain](design.md) dan [arsitektur](architecture.md).
- **Ditemukan dan diperbaiki lewat tes di laptop:** huruf "g" dan "y" di lirik terpotong di font 2,0 karena Android membesarkan tinggi baris lebih sedikit dari hurufnya; waktu di bawah busur terpotong di font besar; area sentuh nama artis yang pendek kurang dari 48 dp.
- **Tes:** `:core` 106, `:provider-youtube` 13 (5 uji jaringan dilewati), dan `:app` 125 lulus. Lint 0 error. `AccessibilityTest` untuk perangkat sekarang bisa dikompilasi lagi, tetapi belum dijalankan.
- **Di HP uji (alpha9, data asli, 3 lagu selama tahap 1 dan 2A):** geser busur, tarik mini player, tarik lirik, dan antrean bekerja. Tidak ada crash.

| Kelancaran | alpha7 | alpha9: frame terlambat |
|---|---|---|
| Pemutar, musik berjalan | 0,00% (3 kali) | 0,00% dan 0,22% |
| Beranda digeser, musik berjalan | 0,55% | 0,50% |
| Beranda digeser, musik dijeda, hanya saat bergerak | tidak diukur | 0,35% (2 dari 569) |

- **Kontras teks paling redup di HP uji:** 6,25 di sampul gelap, 5,95 di sampul berwarna, 5,25 di sampul putih. Batasnya 4,5.
- **Belum beres:**
  - Penggelap latar sama untuk semua sampul, jadi sampul berwarna tampak kusam.
  - Sampul dengan pita hitam bawaan membuat dasar busur terpotong lurus.
  - Tombol jeda berubah sekejap jadi putar setelah lagu digeser, karena lagunya sedang memuat.
  - Baris lirik terpotong di tepi saat berpindah.
- **Belum diuji di HP:** TalkBack, font 1,3 dan 2,0, geser sampul untuk ganti lagu, Mode Ringan di Pemutar baru, dan layar mati 15 menit.

### 1.2 tahap F2A, perbaikan setelah uji pertama (alpha10, 2026-12-26)

- **Yang berubah:** latar memakai 2–3 warna sampul yang tetap terpisah, dengan terang dihitung per warna; sampul 50% di layar tinggi; pita hitam bawaan gambar dibuang; tombol tetap jeda selama memuat; baris lirik memudar di tepi.
- **Tes:** `:core` 119, `:provider-youtube` 13 (5 uji jaringan dilewati), `:app` 129, semuanya lulus. Lint 0 error.
- **Di HP uji (di atas data asli, 3 lagu):**
  - Geser sampul mengganti lagu, dan tetap dijeda kalau sebelumnya dijeda. Tiga geseran yang dibatalkan kembali ke tempatnya.
  - Pita hitam di sampul putih hilang. Tombol tetap jeda di setiap frame video setelah lagu digeser. Baris lirik tidak terpotong.
  - Mode Ringan: latar diam sepenuhnya dan busur tetap bisa digeser. Pengaturannya sudah dikembalikan.
  - Tidak ada crash.

| Kelancaran | alpha7 | alpha9 | alpha10: frame terlambat |
|---|---|---|---|
| Pemutar, musik berjalan | 0,00% (3 kali) | 0,00% dan 0,22% | 0,17% |
| Beranda digeser, dijeda, hanya saat bergerak | tidak diukur | 0,35% | 0,00% (0 dari 614) |

- **Mode Ringan di Pemutar:** 79 dari 457 frame terlambat. Layarnya hanya digambar beberapa kali per detik, dan yang terlambat hampir selalu frame pertama setelah istirahat (40 dari 43); yang berurutan 7 dari 137. Tidak ada patokan versi lama untuk ini.
- **Kontras teks paling redup di tepi latar:** 5,43 (sampul berwarna), 5,25 (gelap), 5,24 (putih). Batasnya 4,5.
- **Belum beres:**
  - Sampul berwarna pastel masih mendapat latar abu-abu, padahal neonnya berwarna.
  - Bayangan kapsul dan tombol atas tampak bertepi kotak sekejap saat layar terang kembali setelah digeser.
- **Belum diuji di HP:** tanda memuat setelah 500 ms (lagunya memuat terlalu cepat; baru dites di laptop), TalkBack, font 1,3 dan 2,0, dan layar mati 15 menit.

### 1.2 tahap F2A, perapian sebelum gelombang (2026-12-26)

- **Judul dan artis bersih** (`SongName`), hanya untuk tampilan. Data, riwayat, dan pencocokan lirik tidak berubah.
- **Lirik jadi yang utama** di Pemutar: baris aktif 30 sp sampai dua baris, yang lebih panjang dikecilkan. Judul 22 sp satu baris.
- **Tombol dan kapsul Pemutar** hanya lapisan gelap tembus. Dock tidak berubah.
- **Warna latar** lebih dekat ke kejenuhan sampul, dan ungu tidak lagi terbaca biru.
- **Sampul:** bayangan tepi busur 72 → 40 dp dan 62% → 42%; tulisan di gambar lebar tidak terpotong kalau bisa digeser atau dikecilkan sampai 88%.
- **Tes:** `:core` 133, `:provider-youtube` 13 (5 uji jaringan dilewati), `:app` 131, semuanya lulus. Lint 0 error.
- **Dicek di laptop** dengan tiga sampul yang sama seperti alpha10, layar pendek, dan huruf 1,3 dan 2,0. Belum dicek di HP uji.

### 1.2 tahap F2B: kode audio dan gelombang (alpha11, 2026-12-26)

- **Kode audio:** tidak ada lagi kunci atau alokasi memori per buffer di thread pemutaran. File float yang berisi nilai rusak (NaN) terdengar sebagai diam, tidak menghentikan pemutaran.
- **Gelombang** di garis neon mengikuti enam pita suara, dihitung hanya selama Pemutar terlihat. Dijeda, ia mereda dalam 600 ms dan animasinya berhenti. Mode Ringan tidak memintanya sama sekali.
- **Tes:** `:core` 147, `:provider-youtube` 13 (5 uji jaringan dilewati), `:app` 134, semuanya lulus. Lint 0 error. Tes crossfade, normalisasi, equalizer, dan bentuk suara tetap lulus.
- Hasil di HP uji ada di bagian alpha12 di bawah.

### 1.2 tahap F2B: hemat CPU dan uji di HP (alpha12, 2026-12-26)

CPU dihitung dari satu inti, lagu yang sama. "Lama" adalah alpha11 untuk Pemutar terbuka dan gerakan, alpha10 untuk dua baris lainnya.

| | Lama | alpha12 |
|---|---|---|
| CPU, Pemutar terbuka | 92–100% (alpha10 95%) | 59–70% |
| CPU, Pemutar terbuka dan dijeda | 0,1% | tidak diukur; 0 frame digambar |
| CPU, Pemutar tertutup | 18,7% | 20,5% |
| CPU, layar mati | 13,8% | 15,4% |
| Frame telat, geser busur | 0,6–0,9% | 0,7–0,9% |
| Frame telat, geser sampul | 0–0,2% | 0% |
| Frame telat, tarik lirik | 1,2–1,4% | 1,3% |
| Frame telat, buka dan tutup Pemutar | 3,1–3,6% | 2,0% |
| Mode Ringan, busur saat bergerak | 5,1% (alpha10) | 4,1% |

- **Sumbangan tiap bagian** (alpha11, bagian itu dimatikan): potongan lengkung sampul sekitar 15 poin, cahaya latar 10, gelombang 7, menu di belakang 4, dock 2; lirik, garis neon, dan pita suara tidak terasa. Gerak cahaya dan gelombang bersamaan: sekitar 60.
- **Ditolak:** semua cahaya di 30 kali per detik. CPU 59–67%, tetapi frame telat naik di semua gerakan (tarik lirik 4,4%).
- **Layar mati dan tertutup:** kode audio lama dan baru sama beratnya di laptop (0,224 dan 0,220 ms per detik lagu). Kecepatan prosesor saat diukur adalah dugaan penyebab selisihnya, belum terbukti.
- **Gelombang:** diam saat hening, naik di bagian ramai, ikut turun dan naik saat crossfade 4 detik. Setelah dijeda reda dalam 0,5–0,6 detik, lalu 0 frame. Di sampul terang berwarna tetap berupa cahaya; di sampul putih tanpa warna masih seperti bayangan abu-abu.
- **Sampul dan memori:** piksel sampul sama dengan alpha11 (beda paling besar 1 dari 255). 24 kali ganti lagu: 183 menjadi 184 MB.
- **Buka dan tutup:** diperiksa per frame dari rekaman, menu dan dock tampil sejak frame pertama tanpa kedip.
- **Gulir Lirik di Mode Ringan:** 7,8% frame telat; belum ada angka pembanding dari versi lama.
- **Error 403:** satu kali selama uji, tampil sebagai "Tidak tersedia".
- **Tes:** `:core` 147, `:provider-youtube` 13 (5 uji jaringan dilewati), `:app` 136, semuanya lulus. Lint 0 error.
- **Kesalahan saat uji:** satu ketukan tidak mengenai Myōon, karena ada jendela lain yang mengambang di atasnya. `tools/device-input.sh` sekarang memeriksa jendela di titik sentuh.
- **Usulan nanti:** gelombang dan cahaya latar diam otomatis saat Hemat Baterai Android aktif.
- **Belum diuji di HP:** TalkBack, font 1,3 dan 2,0, layar mati 15 menit.

## 2026-12-26: 1.2.0-alpha13, perbaikan kecil setelah 2B

- Gelombang di sampul terang: dulu yang bergerak hanya bayangan abu-abu, karena cahaya tidak terlihat di atas putih. Sekarang warnanya dilukis seperti tinta: warna sampul yang pekat, kuning menjadi oranye hangat, dan biru `#2F6BFF` untuk sampul tanpa warna. Tiga biru dibandingkan dalam gambar; `#1746D1` terlalu mirip bayangan di kartu gelap dan `#4B3FE0` terbaca ungu. Sampul gelap tidak berubah.
- Lirik satu baris yang panjang tidak lagi melewati tepi kanan saat berganti. Penyebabnya: tulisan kecilnya diperbesar sampai 1,5 kali sambil memudar. Tes barunya gagal di kode lama dan lulus di kode baru.
- Tes otomatis: `:core` 147, `:provider-youtube` 13 (5 butuh jaringan, dilewati), `:app` 140, semuanya lulus; lint 0 error; APK rilis ditandatangani kunci yang sama. Skema database tidak berubah.
- Tampilannya diperiksa di HP bersama alpha14, lihat di bawah. Kelancarannya belum diukur ulang.

## 2026-12-26: 1.2.0-alpha14, perbaikan audit keamanan

Satu commit per perbaikan, masing-masing dengan tes yang gagal di kode lama dan lulus di kode baru.

- **Mesin JavaScript:** Rhino 1.9.3, dipastikan sampai ke APK rilis. Bagian yang dipakai diperiksa terhadap API Android 8.
- **Data kiriman saat aplikasi dibuka:** hanya aksi, alamat, dan teks yang dibaca. Data "Bagikan" yang rusak diabaikan.
- **File cadangan:** ukuran, jumlah, angka, dan teks dibatasi; file yang ditolak tidak mengubah koleksi; database yang sudah berisi data rusak dibenahi saat dibuka. Cadangan yang sah tidak lagi ditolak karena satu lagu tanpa judul atau nama playlist yang panjang.
- **Pemutar:** hanya aplikasi yang dikenal yang bisa terhubung atau menekan tombol; timer tidur hanya milik Myōon.
- **Login:** daftar situs tetap, formulir diperiksa sebelum dikirim, dan pindah ke situs lain menghentikan login dengan pesan.
- **Data lagu:** judul, artis, album, dan durasi dibatasi saat disimpan, termasuk tag file audio di HP. Lirik yang membengkak saat diurai dianggap tidak ada.
- **Log rilis** tidak lagi memuat ID lagu, nama file, atau alamat stream.
- **Jawaban server** dibaca dengan batas ukuran.
- **Ikut diperbaiki:** panel media sekarang menemukan lagu terakhir setelah HP dinyalakan ulang. Sebelumnya bagian itu tidak pernah jalan.
- **Diperiksa ulang** oleh pemeriksa kedua yang hanya membaca kode. Temuannya (headset setelah HP dinyalakan ulang di Android 10 dan 11, lirik, nama playlist, login) sudah diperbaiki.
- **Batas yang diketahui:** Android sendiri meneruskan tombol media dari aplikasi yang mengaku sebagai sistem. Lihat `docs/architecture.md`.
- **Pembaruan:** koleksi contoh yang dibuat kode 1.1.0 dibuka dengan 1.1.1 lalu 1.2, dan langsung dengan 1.2. Semua baris tetap sama.
- **Hasil R8:** kode provider dan library-nya diperkecil dengan R8 dan aturan rilis yang sama, lalu dijalankan di laptop sebagai kode Java (bukan di Android). Mencari, membuka, dan menerima suara tiga lagu berhasil, dan Rhino menjalankan skrip. Tanpa aturan penjaga Rhino, uji yang sama gagal.
- Tes otomatis: `:core` 149, `:provider-youtube` 17, `:app` 231, semuanya lulus. Tes yang butuh jaringan dijalankan terpisah ke YouTube Music. Lint 0 error; APK rilis ditandatangani kunci yang sama. Skema database tidak berubah (5).
- **Belum diperiksa di HP saat bagian ini ditulis:** notifikasi, layar kunci, headset, Bluetooth, widget saat aplikasi tertutup, panel media setelah HP dinyalakan ulang, login sungguhan, dan pulihkan cadangan. Android 8, 11, dan 12 hanya diuji lewat Robolectric.

## 2026-12-26: 1.1.1, rilis keamanan

Dibuat dari `v1.1.0-beta`. Isinya hanya perbaikan keamanan dari audit 25 dan 26 Desember, tanpa fitur atau tampilan baru. Satu commit per perbaikan.

- **Mesin JavaScript:** Rhino 1.9.3, dipastikan sampai ke APK rilis.
- **Pemutar:** hanya aplikasi yang dikenal yang bisa terhubung atau menekan tombol; timer tidur hanya milik Myōon.
- **File cadangan:** ukuran, jumlah, angka, dan teks dibatasi; file yang ditolak tidak mengubah koleksi; database yang sudah berisi data rusak dibenahi saat dibuka. Cadangan yang sah tidak lagi ditolak karena satu lagu tanpa judul atau nama playlist yang panjang.
- **Login:** daftar situs tetap, formulir diperiksa sebelum dikirim, pindah ke situs lain menghentikan login dengan pesan, dan sisa data halaman login dihapus.
- **Data lagu:** judul, artis, album, dan durasi dibatasi saat disimpan, termasuk tag file audio di HP. Lirik yang membengkak saat diurai dianggap tidak ada.
- **Data dari aplikasi lain, jawaban server, dan log** dibatasi seperti di `docs/architecture.md`.
- **Pembaruan:** koleksi contoh yang dibuat kode 1.1.0 dibuka dengan 1.1.1 lalu 1.2, dan langsung dengan 1.2. Semua baris tetap sama. Skema database tidak berubah (4).
- Tes otomatis: `:core` 77, `:provider-youtube` 13, `:app` 135, semuanya lulus. Mencari dan membuka satu lagu diuji terpisah ke YouTube Music. Lint 0 error; APK rilis ditandatangani kunci yang sama.
- **Belum diperiksa di HP:** login sungguhan, notifikasi, layar kunci, headset, dan Bluetooth. Android 8, 11, dan 12 hanya diuji lewat Robolectric.
- **Batas yang diketahui:** Android sendiri meneruskan tombol media dari aplikasi yang mengaku sebagai sistem. Lihat `docs/architecture.md`.

## 2026-12-26: uji alpha14 dan 1.1.1 di HP uji (Android 16)

- **Pemasangan:** alpha14 dipasang di atas alpha12 dengan data asli. Profil, playlist, riwayat yang terlihat, antrean, dan posisi lagu sama seperti sebelumnya.
- **Pemutaran alpha14:** dua lagu dari file di HP dan satu lagu YouTube Music, yang jalan pada percobaan pertama. Putar, jeda, lewati, dan sebelumnya bekerja, juga tombol media yang dikirim lewat ADB.
- **Pemutar alpha14:** gelombang di sampul putih terlihat sebagai cahaya berwarna dan hilang setelah dijeda. Lirik panjang diperiksa di 1.648 gambar, saat digeser dan saat lagu berputar; tidak ada yang melewati tepi.
- **1.1.1:** diuji lewat aplikasi sementara dari kode dan aturan rilis yang sama, hanya ID aplikasinya berbeda. Yang berhasil: buka, satu pencarian, putar file dari HP, tombol media, notifikasi, putar di latar belakang, dan antrean setelah aplikasi dimatikan. Cadangan dari aplikasi itu dipulihkan ke aplikasi yang sudah dikosongkan, dan isinya kembali semua. Aplikasi sementara itu sudah dihapus.
- **Log** kedua aplikasi tidak memuat judul, ID lagu, alamat, nama file, atau cookie. Tidak ada crash.
- **Temuan kecil, belum diperbaiki:**
  - Setelah aplikasi dibuka ulang, menggeser posisi (atau mengetuk baris lirik) sebelum menekan putar hanya mengubah layar. Media3 menolak perintah itu selama lagunya belum dimuat. Sudah ada sejak 1.1.0.
  - Pesan hasil pemulihan terpotong setelah dua baris, jadi jumlah riwayatnya tidak terbaca.
  - 1.1.1 masih meminta lirik untuk file tanpa nama artis, lalu gagal. 1.2 sudah tidak memintanya.
- **Belum diperiksa:** widget di layar utama, layar kunci, headset dan Bluetooth sungguhan, panel media setelah HP dinyalakan ulang, login sungguhan, Android Auto, streaming lewat data seluler, streaming di 1.1.1, serta Android 8, 11, dan 12 di perangkat asli.
- **Uji jaringan otomatis** sekarang dibatasi (`Live.ask`, aturan di `AGENTS.md`): satu per satu, jeda 3 detik, berhenti pada penolakan pertama.

## 2026-12-26: 1.2.0-alpha15, tiga temuan dari uji alpha14

Satu commit per perbaikan, masing-masing dengan tes yang gagal kalau perbaikannya dicabut.

- **Posisi sebelum putar:** posisi yang digeser setelah aplikasi dibuka ulang sekarang dipakai saat lagu diputar, dan tersimpan juga kalau aplikasi ditutup lagi sebelum diputar. Mengetuk baris lirik ikut benar.
- **Pesan hasil pemulihan dan cadangan** tampil sebagai dialog yang menunggu dibaca, bukan pesan singkat yang terpotong setelah dua baris. Diperiksa di layar kecil dengan huruf dua kali lebih besar.
- **Penolakan YouTube (HTTP 403)** punya pesan sendiri dan tombol "Coba lagi" di Pemutar, Cari, halaman artis dan album, playlist akun, Auto-DJ, dan impor playlist. Sebelumnya tertulis "Tidak tersedia" atau "Terjadi kesalahan".
  - Setelah ditolak, aplikasi tidak bertanya sendiri sampai YouTube menjawab lagi. Dulu satu pencarian yang ditolak masih mengirim 3 sampai 5 permintaan.
  - Penolakan tidak lagi mengeluarkan pengguna dari akunnya.
  - Diuji dengan server tiruan di laptop. Penolakan sungguhan dari YouTube tidak dipancing.
- Tes otomatis: `:core` 149, `:provider-youtube` 21 (5 uji jaringan dilewati), `:app` 253, semuanya lulus. Lint 0 error; APK rilis ditandatangani kunci yang sama. Izin dan skema database (5) tidak berubah.
- **Belum dipasang atau diperiksa di HP.** Tiga perbaikan ini tidak masuk ke 1.1.1; di sana dicatat sebagai kekurangan yang diketahui.

## 2026-12-27: 1.2.0-alpha16, widget baru dan penolakan YouTube yang tidak membuat macet

**Penolakan YouTube (HTTP 403).** Cara alpha15 menanganinya diperiksa ulang, dan ada beberapa hal yang masih bisa membuat aplikasi terasa macet:

- "Coba lagi" atau lagu lain dalam 2 detik setelah penolakan tidak benar-benar dikirim. Sekarang setiap ketukan dikirim satu kali, saat itu juga.
- Status "ditolak" tidak punya batas waktu dan ikut terbawa ke jaringan lain. Sekarang paling lama 10 menit, dan hilang begitu jaringannya berganti.
- Pindah langsung dari Wi-Fi ke data seluler tidak terdeteksi. Sekarang lagu yang ditolak, halaman yang terbuka, Auto-DJ, dan Beranda masing-masing mencoba lagi satu kali. Tidak dilakukan kalau lagunya sudah dijeda, berhenti lebih dari 10 menit lalu, atau YouTube meminta login atau verifikasi bot.
- Lagu dari file di HP tetap bisa diputar selama YouTube menolak. Ini sudah benar sebelumnya, sekarang ada tesnya.

**Widget** digambar ulang sesuai sketsa yang disetujui: 2x2 (baru), 4x1, dan 4x2, dengan cahaya dari sampul dan lengkungan Pemutar. Aturannya ada di `docs/design.md`.

- Saat tidak ada lagu yang dimuat, widget menampilkan lagu dari antrean terakhir (atau lagu yang terakhir diputar), dan tombolnya langsung memutar. Cari hanya dibuka kalau memang belum pernah ada lagu.
- Digambar hanya saat lagu, status putar, atau ukurannya berubah. Jeda memakai gambar yang sudah ada.
- Pratinjau di pemilih widget sama dengan hasil aslinya, dan ada tes yang menjaganya.
- Tidak ada izin, komponen terbuka, atau pustaka baru. Tombolnya memakai `PendingIntent` yang tidak bisa diubah aplikasi lain, seperti sebelumnya.
- Diuji di laptop dengan Robolectric (Android 8, 11, 12, dan 16): 27 ukuran, 4 ukuran huruf, judul panjang, tanpa sampul, sampul putih dan gelap, launcher yang memberi ukuran aneh, dan sampul yang lambat dimuat. Kode sengaja dirusak di 15 tempat, dan semuanya ditemukan oleh tes (satu baru ketahuan setelah tesnya dipertajam).

**Hasil:** tes otomatis `:core` 153, `:provider-youtube` 29 (5 uji jaringan dilewati), dan `:app` 299, semuanya lulus. Lint 0 error. APK rilis ditandatangani kunci yang sama; izin, komponen, pustaka, dan skema database (5) tidak berubah.

**Belum diperiksa:** alpha15 dan alpha16 belum dipasang di HP. Widget belum dilihat di layar utama sungguhan, jadi ukuran sel dan sudut di launcher HP uji belum pasti. Setelah ukuran huruf HP diubah, widget baru mengikuti saat lagu, status putar, atau ukurannya berubah. Penolakan sungguhan dari YouTube dan perpindahan jaringan sungguhan juga belum diuji; keduanya hanya ditiru di laptop.

## 2026-12-27: 1.1.1 dicoba pengguna lewat data seluler

- Aplikasi sementara dari kode dan aturan rilis yang sama dengan 1.1.1 dipasang di HP uji (Android 16). Pengguna mencobanya sendiri lewat data seluler: cari, streaming, geser posisi, dan putar saat layar mati berjalan lancar.
- Library 1.1.1 dicocokkan lagi dengan basis data celah OSV. Yang tercatat hanya alat build di laptop, dan Guava 33.3.1 yang dibawa Media3. Bagian Guava yang bermasalah tidak ada di APK rilis, karena sudah dibuang saat aplikasi diperkecil.
- **Belum dicoba di HP untuk 1.1.1:** login, Bluetooth, Android Auto, Android versi lama, dan pembaruan langsung dari 1.1.0 (di laptop sudah diuji dengan koleksi contoh).

## 2026-12-27: paket 1.2 (menuju alpha17)

Dikerjakan di laptop sesuai urutan dari pengguna, satu commit per fitur. Belum ada yang dipasang di HP.

1. **Widget baru:** sudah selesai di alpha16, tidak ada sisa pekerjaan. Semua tesnya dijalankan ulang dan lulus.
2. **Efek diam saat Hemat Baterai:** dilewati atas permintaan pengguna. Tidak ada perubahan di aplikasi.
3. **Hemat data:** satu saklar di Profil, bawaannya mati. Kalau menyala, lagu di data seluler memakai versi suara yang lebih ringan. Di Wi-Fi tidak ada yang berubah.
   - Alamatnya diambil dari jawaban yang sama, jadi pertanyaan ke YouTube tidak bertambah.
   - Lagu yang sudah mulai dimuat tetap memakai berkasnya sampai habis. Pergantian jaringan atau saklar berlaku mulai lagu berikutnya.
   - Yang dihemat hanya suara. Sampul dan lirik kecil, jadi dibiarkan.
   - Tes: pilihan mutu, saklar dari layar sampai tersimpan, jaringan (juga VPN), lagu yang terputus di tengah saat jaringan berganti, dan alamat yang kedaluwarsa di tengah lagu. Tesnya gagal kalau aturannya dicabut.
   - Belum diuji: berkas ringan yang asli dari YouTube dan penghematannya di data seluler sungguhan.
   - Tes sekarang bisa menjalankan seluruh layar aplikasi (`RealApp`) dengan pemutar dan database asli, dan lagu dari laptop.
4. **Kabar versi baru:** aplikasi bertanya ke daftar rilis GitHub paling sering sekali sehari, saat dibuka. Kalau ada yang lebih baru, muncul titik di tombol akun dan satu baris di Profil yang membuka halaman rilis di browser. Saklarnya di Profil, bawaannya menyala.
   - Yang dikirim ke GitHub hanya permintaan daftar publik dengan nama "Myoon". Versi yang terpasang tidak dikirim.
   - Keputusan kecil: pertanyaan pertama sehari setelah aplikasi pertama dibuka; titiknya hilang setelah Profil dibuka, barisnya tetap ada sampai aplikasi diperbarui; versi jadi tidak dikabari versi uji.
   - Tautan yang dibuka dari aplikasi (rilis, kode sumber, Recap) tidak lagi membuat aplikasi tertutup di HP tanpa browser.
   - Tes: urutan versi, batas sehari (juga setelah aplikasi ditutup, saat gagal, dan saat jam HP mundur), tanpa internet, saklar, jawaban aneh, isi permintaannya, dan jalan dari titik sampai halaman rilis. Tesnya gagal kalau aturannya dicabut.
   - Dicek sekali dari laptop: daftar rilis proyek ini berisi satu rilis, `v1.1.0-beta`, sekitar 7 KB.
   - Belum diuji: kabar dari rilis sungguhan di HP. Itu baru bisa terjadi setelah ada rilis yang lebih baru dari versi yang terpasang.
5. **Halaman privasi:** Profil → Tentang Myōon → Privasi, dengan isi yang sama di `PRIVACY.md`. Isinya layanan yang dihubungi (apa yang dikirim, kapan, cara mematikannya), yang disimpan di HP, cara menghapusnya, dan izin beserta alasannya.
   - Setiap kalimat dicocokkan dengan kode. Tes menjaga supaya tetap cocok: alamat baru di kode, izin baru, atau data tambahan ke LRCLIB membuat tes gagal sampai halamannya diperbarui.
   - Ditulis apa adanya: lirik belum punya saklar, dan Myōon tidak bisa mengatur cara layanan lain memakai data yang mereka terima.
6. **Geser antrean dan "Urungkan":** baris di Antrean bisa ditahan lalu digeser ke tempat lain. Setelah lagu dihapus dari antrean atau playlist, "Urungkan" muncul 6 detik dan mengembalikannya ke tempat semula. Lagu yang sedang diputar kembali beserta detiknya.
   - Keputusan kecil: petunjuk satu baris hilang setelah pertama kali menggeser; saat Acak menyala antrean tidak bisa digeser, karena urutannya memang tidak dipakai; "Urungkan" hilang kalau antreannya sudah berubah.
   - Tes memakai seluruh aplikasi dengan pemutar asli: digeser naik dan turun, ditahan di tepi, ketuk, gulir, TalkBack, Acak, antrean yang berubah di tengah geseran, satu-satunya lagu di antrean, dan playlist. Tesnya gagal kalau aturannya dicabut.
   - Belum diuji: rasa getar dan kelancarannya di HP.
7. **"Jangan sarankan lagi":** ada di menu ⋮ setiap lagu dan di opsi Pemutar, untuk lagunya saja atau semua lagu artisnya. Yang dipilih tidak muncul lagi di Beranda dan Auto-DJ, tapi tetap bisa dicari, diputar, disukai, dan ada di playlist. "Urungkan" muncul sesudahnya, dan daftarnya ada di Profil → Tidak disarankan.
   - Sampul di Beranda tidak punya ⋮, jadi ditahan untuk membuka menu yang sama.
   - Lagu dikenali juga di unggahan lain (video resmi, kanal VEVO atau Topic). Artis berlaku untuk semua lagu yang mencantumkannya sebagai penyanyi. Tamu yang hanya disebut di judul tidak ikut.
   - Auto-DJ yang sedang berjalan langsung membuang lagu pilihannya sendiri. Lagu yang sedang diputar dan yang ditambah pengguna tetap ada.
   - Keputusan kecil: "Baru Diputar" dan Riwayat tetap menampilkan semuanya, karena itu catatan, bukan saran. Lagu yang dipilih sendiri sebagai dasar Auto-DJ tetap diputar. Baris Profil hanya muncul kalau daftarnya berisi.
   - Database naik ke versi 6: satu tabel baru, yang lama tidak disentuh. Migrasinya dites dari versi 1 sampai 5 dengan data berisi. File cadangan ikut memuat daftarnya; file lama tetap terbaca, dan lagu dari file HP tidak ikut.
   - Tes: aturan lagu dan artis, Beranda, Auto-DJ (saat dibuat, diisi ulang, dan dasar lagunya), baris rekomendasi dari akun, antrean yang sedang diputar, cadangan, dan file cadangan yang rusak. Tesnya gagal kalau aturannya dicabut.
   - Tes biasa sekarang tidak bisa keluar dari laptop. Sebelumnya beberapa tes layar diam-diam mencoba mengambil sampul dan lirik, dan bertanya ke YouTube Music, setiap kali dijalankan.
   - Belum diuji: menu, daftar, dan tahan sampul di HP, juga dengan TalkBack di sana.
8. **Geser waktu dan pilih lirik:** tombol baru di layar Lirik membuka panel kecil. −0,1 dan +0,1 menggeser lirik per sepersepuluh detik, dan ditahan untuk bergeser terus. "Bukan lirik ini?" membuka daftar lirik lain dari LRCLIB, dikenali dari dua baris pertamanya. Kalau liriknya kosong, ada "Cari lirik lain".
   - Geseran dan pilihan disimpan per lagu, dan berlaku juga di Pemutar dan saat baris lirik diketuk untuk melompat.
   - Sekalian diperbaiki: baris lirik di Pemutar dulu bisa terlambat sampai setengah detik. Sekarang bergantinya tepat saat barisnya mulai.
   - Keputusan kecil: geseran paling jauh 60 detik; memilih lirik lain mengembalikan geseran ke nol; "Jangan tampilkan lirik" ada di daftar yang sama; pilihan lirik tidak ikut file cadangan.
   - Database naik ke versi 7: satu tabel baru, yang lama tidak disentuh. Migrasinya dites dari versi 1 sampai 6 dengan data berisi.
   - Dicoba dengan jawaban LRCLIB yang asli untuk 20 lagu (sekali per lagu, jeda 4 detik, tidak ada yang ditolak). Satu lagu bisa punya 18 catatan yang nyaris sama, jadi yang mirip sekarang disatukan.
   - Tes: aturan pilihan dan geseran, file `.lrc`, urutan simpan, lirik yang rusak, baris yang mulai tepat waktu, tahan tombol, dan daftar pilihannya. Tesnya gagal kalau aturannya dicabut.
   - Belum diuji: daftar dan geserannya di HP, juga dengan TalkBack di sana.
9. **Lirik per kata (riset saja, belum ada kode):** LRCLIB ternyata sudah memuat waktu per kata di jawaban yang sama. Dari 20 lagu terkenal (Indonesia, Korea, Barat), 18 punya. Untuk 13 lagu datanya langsung cocok dengan waktu per baris; 5 lainnya butuh satu pencarian lagi. Ringkasannya di `docs/streaming-research.md`. Menunggu keputusan pengguna.
10. **Sorot (sketsa saja, belum ada kode):** sketsa empat keadaan, dua pilihan garis cahaya, layar pendek, huruf 2,0, menu pilihan tampilan, dan video gerakan pendek. Menunggu keputusan pengguna.
11. **APK:** 1.2.0-alpha17 (136), dibangun di laptop. Dipasang dan diuji di HP pada hari yang sama, lihat bagian berikutnya.

## 2026-12-27: rilis 1.1.1 dan menuju alpha18

**1.1.1 beta** (112, khusus keamanan) terbit di GitHub sebagai pre-release, dengan APK, arsip sumber, dan `SHA256SUMS`. Ketiganya diunduh ulang dan sama persis dengan yang dibuat di laptop. `SECURITY.md`, `PRIVACY.md`, dan pelaporan celah secara privat ikut dinyalakan. Belum diuji di HP: login di versi itu, dan memperbarui langsung dari 1.1.0.

Di laptop, satu commit per fitur:

1. **Lirik per kata di layar Lirik:** kata menyala dari kiri ke kanan saat dinyanyikan, dengan waktu yang memang tercatat di LRCLIB. Tanpa catatan itu, atau kalau catatannya meragukan, barisnya menyala utuh seperti sebelumnya. Geseran 0,1 detik berlaku untuk kata juga.
   - Dipakai hanya kalau minimal 85% barisnya mulai dalam 0,5 detik dari waktu per baris di catatan yang sama, dan teksnya memang sama. Per baris juga diperiksa: kata yang waktunya mundur, berdesakan, atau jauh dari awal barisnya membuat baris itu menyala utuh.
   - Kata yang akhirnya tercatat menyala selama dinyanyikan. Kalau hanya awalnya yang tercatat, kata menyala cepat (0,32 detik) dan tidak ditebak berapa lama ditahan.
   - Kalau catatan pertama tidak cocok, ada satu pencarian lagi ke LRCLIB. Itu hanya terjadi sekali per lagu, dan baru saat layar Lirik dibuka. Barisnya sudah tampil lebih dulu.
   - File `.lrc` milik sendiri yang memuat waktu per kata ikut didukung.
   - "Lirik dari LRCLIB" tertulis setelah baris terakhir. Nama aplikasi yang dikirim ke LRCLIB sekarang memuat alamat GitHub proyek ini, seperti yang mereka minta; halaman Privasi sudah menyebutnya.
   - Dicoba dengan jawaban LRCLIB asli dari riset, tanpa pertanyaan baru: 16 dari 20 lagu mendapat lirik per kata (13 langsung, 3 setelah pencarian). Dua lagu ditolak karena hanya sekitar 80% barisnya cocok.
   - Tanpa perubahan database: waktu kata disimpan di tabel lirik yang ada.
   - Tes: bentuk file (juga yang rusak), aturan cocok, urutan pilihan, simpan dan baca ulang, jumlah pertanyaan, cahaya di layar per kata, dua baris, geseran, dan Mode Ringan. Tesnya gagal kalau aturannya dicabut.
   - Belum diuji: ketepatannya dengan telinga, dan kelancarannya di HP.
2. **Sorot, tampilan Pemutar kedua:** sampul miring, garis sinar (pilihan A), dan satu baris lirik besar. Data, tombol, dan geserannya dipakai bersama dengan Busur.
   - Sinar yang sudah diputar menyala dengan warna sampul dan memudar di ujungnya. Panjangnya mengikuti suara yang sedang terdengar, dengan hitungan yang sama seperti gelombang Busur. Diam di Mode Ringan.
   - Lirik per kata dipakai di sini juga. Kata yang ditahan lebih lama lebih besar. Tanpa waktu per kata, barisnya menyala utuh; sapuan cahaya di sketsa untuk keadaan itu tidak dibuat, karena waktunya akan dikarang.
   - Ditemukan saat menggambar dari kode aslinya, lalu diperbaiki: baris berikutnya menabrak judul di layar 360 × 640 dengan huruf 2,0; kata terpotong di tablet; sinar terpanjang menyentuh angka waktu; dan judul kecil hanya 44 dp untuk disentuh.
   - Busur tidak berubah: 20 gambarnya sebelum dan sesudah berselisih paling banyak 3 dari 255, hanya di garis tepi.
   - Tes: geser di sinar, geser ganti lagu, tarik ke Lirik, TalkBack, semua fungsi Busur juga ada, ukuran sentuh, huruf 2,0, layar pendek, mendatar, tanpa lirik, pesan kesalahan, cahaya kata, gerak dan diam, dan jarak sinar dari angka waktu. Dirusak dengan sengaja di 14 tempat; semuanya ketahuan.
   - Belum diuji: kelancaran dan rasanya di HP.
3. **Pilihan "Tampilan" di ⋮ Pemutar:** dua gambar kecil, "Busur" dan "Sorot". Satu ketukan mengganti dan menutup panelnya. Pilihannya tetap setelah aplikasi ditutup, dan Mode Ringan tidak mengubahnya.
   - Tanpa perubahan database: satu baris di tabel pengaturan yang sudah ada.
   - Di Sorot, waktu per kata ditanyakan begitu Pemutar dibuka, karena katanya tampil di sana. Di Busur tetap menunggu layar Lirik.
   - Tes: tersimpan dan terbaca lagi, kata yang tidak dikenal, ganti dan kembali di aplikasi utuh, tanda pilihan untuk TalkBack, dan panel yang bisa digulir dengan huruf 2,0.
4. **APK:** 1.2.0-alpha18 (137), dibangun di laptop. Belum dipasang di HP. Kunci, izin, dan skema database (7) sama dengan alpha17; tidak ada library baru.
   - Hasil akhir: 603 tes, 0 gagal, ditambah 5 tes jaringan yang sengaja dilewati. Lint: 0 error, 38 peringatan.
   - Gambar dan videonya dibuat di laptop dari kode asli, dengan suara buatan. Itu bukan bukti kelancaran di HP.
5. **Alpha17 di HP uji (Android 16):** dipasang di atas alpha14 dengan data asli. Database naik dari 5 ke 7.
   - Sama sebelum dan sesudah: suka, playlist, riwayat, antrean beserta urutan dan posisinya, semua pengaturan, dan equalizer. Login yang tersimpan belum teruji di pembaruan ini.
   - Lulus: geser lagu di antrean, hapus dan "Urungkan", geser waktu lirik dengan ketuk dan tahan, pilih lirik lain dan kembali, "Jangan sarankan lagi" dan pembatalannya di Profil. Satu lagu diputar, tidak ada crash.
   - **Temuan:** saat menggeser lagu ke bawah, daftar sudah menggulir sekitar 120 dp dari tepi, bukan 56 dp, karena ruang untuk "Urungkan" ikut dihitung. Lagu yang ditahan di sana terbawa beberapa baris. Belum diperbaiki, juga ada di alpha18.
   - Belum diuji: widget (belum ada di layar utama), Hemat data lewat seluler, kabar versi baru, TalkBack, dan font 2,0.

## 2026-12-27: alpha19, pengganti alpha18

Fitur 1.2 dikunci: setelah ini hanya perbaikan bug dan kerapian.

1. **Gulir otomatis di antrean:** baru mulai kalau baris yang ditahan sampai 24 dp dari tepi yang terlihat (di alpha17: sekitar 120 dp). Pelan dulu, makin cepat selama 2,5 detik, dan berhenti begitu jari berbalik 6 dp.
   - Baris yang ditahan tidak keluar dari daftar dan tidak turun melewati lagu terakhir. Saat dilepas, lagu masuk ke celah yang terlihat.
   - Ditemukan saat menulis tesnya, lalu diperbaiki: daftar bisa meloncat satu baris waktu lagu dibawa ke atas melewati baris pertama yang terlihat.
   - Tes: ke atas dan ke bawah, antrean 3, 14, 30, 60, dan 100 lagu, huruf 1,0 dan 2,0. Kode lama gagal di 8 dari 12 tes ini. Lima aturan dirusak dengan sengaja; semuanya ketahuan.
2. **APK:** 1.2.0-alpha19 (138), dibangun di laptop. Kunci, izin, dan skema database (7) sama dengan alpha17; tidak ada library baru.
   - Hasil akhir: 615 tes, 0 gagal, termasuk 5 tes jaringan yang sengaja dilewati. Lint: 0 error, 38 peringatan.
3. **Alpha19 di HP uji (Android 16):** dipasang di atas alpha17 dengan data asli. Suka, playlist, riwayat, antrean, posisi, pengaturan, dan equalizer sama sebelum dan sesudah. Dua lagu diputar, tidak ada crash.
   - **Antrean:** dengan 15 lagu, ke bawah dan ke atas. Ditahan satu baris dari tepi: diam. Di tepi: bergulir. Jari berbalik: berhenti. Dilepas: lagu ada di celah yang terlihat.
   - **Busur dan Sorot:** pindah saat musik jalan tanpa putus, pilihan tetap setelah aplikasi ditutup paksa, geser posisi di garis Sorot, jeda, dan Mode Ringan (garis diam, kata menyala utuh).
   - **Lirik per kata** menyala di Sorot untuk satu lagu yang datanya memuat awal dan akhir kata.
   - **Kelancaran dan CPU**, 30 detik per putaran, dua putaran bergantian pada bagian lagu yang sama. Lirik per baris: Sorot 70,1% dan 70,8% dari satu inti, Busur 69,7% dan 67,7%. Lirik per kata: Sorot 77,1% dan 75,2%, Busur 72,1% dan 71,7%, karena Sorot menyalakan kata tiap frame. Frame tersendat paling banyak 2 dari sekitar 2.100 di keduanya. Sorot di Mode Ringan: 18,8%.
   - Belum diuji: ketepatan kata dengan telinga, TalkBack dan huruf 2,0 di HP, dan Sorot mendatar.
4. **Login:** menghapus Myōon juga menghapus login, dan cadangan memang tidak memuatnya. Jawaban 403 dulu dianggap "login habis"; itu sudah diperbaiki di 1.2. Belum diubah: jawaban pengalihan masih dianggap login habis, dan sesi yang gagal dibuka karena sebab apa pun dihapus.

## 2026-12-27: alpha20, satu putaran polesan

Fitur tetap dikunci. Sepuluh perbaikan, satu commit masing-masing.

1. **Satu aturan gerak** (`theme/Motion.kt`): 180 ms untuk perubahan kecil, 320 ms untuk perpindahan layar, melambat di akhir, tanpa pantulan. Dulu tiap layar punya angkanya sendiri.
2. **Ganti lagu:** sampul, judul, dan warna bergerak bersama, juga lewat tombol. Diketuk lagi di tengah jalan, gerakannya lanjut dari posisi itu.
3. **Pindah menu:** tidak lagi meredup ke hitam di tengah, dan tiap menu kembali ke posisi gulirnya.
4. **Busur dan Sorot:** satu sampul yang sama berubah bentuk, tanpa gambar kosong.
5. **Halaman di atas menu:** semuanya masuk dan keluar dengan cara yang sama, dan tidak tembus pandang.
6. **Playlist** jadi halaman sendiri, jadi daftar Koleksi di bawahnya tetap di tempatnya. Lirik dan Antrean bergantian tanpa jeda kosong.
7. **Ganti baris lirik:** mulai saat itu juga (di Busur dulu menunggu 220 ms). Baris berikutnya membesar dari tempatnya sendiri.
8. **Sampul di daftar** muncul halus dalam 180 ms, dan yang sudah di memori langsung tampil. Gambar not hanya untuk lagu tanpa sampul.
9. **Profil** muat satu layar. Yang jarang dipakai pindah ke "Lanjutan". Petunjuk di halaman Privasi dan `PRIVACY.md` ikut diperbarui, dan sebuah tes memastikan letak yang disebut memang ada.
10. **Ukuran:** ikon di baris dan tombol dari enam ukuran jadi dua, jarak dan radius dari tema, tombol kembali selalu di tempat yang sama, dan kerangka saat memuat seukuran baris lagunya.

**APK:** 1.2.0-alpha20 (139), dibangun di laptop. Tidak ada izin baru, library baru, atau perubahan database (skema 7).
- Hasil akhir: 652 tes, 0 gagal, termasuk 5 tes jaringan yang sengaja dilewati. Lint: 0 error, 38 peringatan.
- **Di HP uji (Android 16):** dipasang di atas alpha19 dengan data asli. Suka, playlist, riwayat, antrean, dan pengaturan sama sebelum dan sesudah. Tidak ada crash yang terlihat.
  - Direkam dengan langkah yang sama di kedua versi. Ganti lagu: sampul, judul, dan warna selesai bersama dalam sekitar 0,43 detik; di alpha19 judul baru menyusul sekitar 0,7 detik setelah gerakan mulai. Pindah menu tidak lagi meredup, dan Sorot ke Busur berubah bertahap.
  - Frame tersendat, alpha19 (dua putaran) lalu alpha20 (satu putaran): menu 2,6% dan 2,1%, lalu 3,0%; halaman 5,2% dan 4,7%, lalu 5,1%; gulir 2,6% dan 2,7%, lalu 2,6%.
  - Belum selesai: CPU saat lagu diputar, TalkBack, font 2x, dan Mode Ringan di HP.
  - Masih terlihat: satu frame nyaris kosong dari Antrean ke Lirik, dan panel ⋮ Pemutar hilang tiba-tiba saat tampilan dipilih. Keduanya diperbaiki di alpha21.

## 2026-12-27: alpha21, putaran polesan terakhir

1. **Antrean dan Lirik:** yang baru muncul selagi yang lama memudar. Frame kosong di antaranya hilang.
2. **Panel dari bawah** (⋮ Pemutar, timer, tambah ke playlist, jangan sarankan lagi, pilih lirik) selalu turun keluar, juga saat ditutup dari dalam. Selama turun tidak menerima ketukan.
3. **Chip di Koleksi dan Beranda:** isi baru muncul di atas foto isi lama yang memudar. Terang layar tidak lagi turun di antaranya.
4. **Pindah menu:** alpha20 memang lebih buruk dari alpha19 (10–16 frame tersendat per delapan perpindahan, dulu 8–10). Sebabnya: halaman baru disusun satu frame setelah ketukan, jadi ada dua frame berat berturut-turut. Sekarang disusun di frame yang sama, dan hasilnya 9, 9, dan 9.
5. **120 Hz selama ada yang mengikuti jari**, selain itu 60. Diukur dengan build yang sama, tiga putaran bergantian:

| | 60 Hz | 120 Hz |
| --- | --- | --- |
| Menu: frame tersendat | 8, 11, 8 dari sekitar 342 (2,3–3,2%) | 11, 12, 12 dari sekitar 636 (1,7–1,9%) |
| Menu: frame di atas 16,7 ms | 245, 291, 290 | 61, 46, 42 |
| Halaman: frame tersendat | 9, 12, 11 dari sekitar 174 (5,2–6,9%) | 12, 14, 11 dari sekitar 300 (3,7–4,7%) |
| Halaman: frame di atas 16,7 ms | 105, 157, 126 | 46, 56, 33 |
| Gulir: frame tersendat | 5, 5, 6 dari sekitar 231 (2,2–2,6%) | 6, 8, 7 dari sekitar 415 (1,4–1,9%) |
| Gulir: frame di atas 16,7 ms | 67, 84, 60 | 27, 22, 11 |
| Gambar yang sampai ke layar, delapan gerakan | 232, 234, 232 | 445, 448, 452 |
| Celah di layar di atas 16,7 ms | 1, 1, 0 | 2, 1, 0 |
| CPU selama menu / halaman / gulir | 5,2 / 3,2 / 3,0 detik | 5,7 / 3,2 / 3,4 detik |

   - Waktu per frame dihitung dari jadwalnya sampai selesai digambar, termasuk menunggu giliran.
   - Percobaan pertama kembali ke 60 setelah 450 ms, dan itu melewatkan satu gambar karena penanda di dock masih bergerak. Dengan 700 ms hilang.
   - Kalau lagu sedang jalan, berganti laju bisa melewatkan satu gambar gelombang (33 ms).
6. **CPU tanpa disentuh**, tiga putaran, lagu yang sama kecuali putaran pertama alpha20 (lagu lain, HP lebih hangat): Sorot alpha20 77,4, 72,0, dan 64,5%; alpha21 73,6, 66,5, dan 71,2%. Busur alpha20 71,0, 70,9, dan 70,6%; alpha21 71,1, 66,2, dan 70,5% dari satu inti. Setara dengan alpha19.
7. **Mode Ringan di HP:** tetap 60 Hz saat menggulir, CPU 22,2% di Sorot dan 26,0% di Busur, dan enam layar utama utuh.

**APK:** 1.2.0-alpha21 (142). Tidak ada izin baru, library baru, atau perubahan database (skema 7).
- Hasil akhir: 668 tes, 0 gagal, termasuk 5 tes jaringan yang sengaja dilewati. Lint: 0 error, 38 peringatan.
- **Di HP uji (Android 16):** dipasang di atas data asli. Suka, playlist, antrean, tampilan, dan saklar pengaturan sama sebelum dan sesudah; riwayat bertambah satu dari lagu yang diputar untuk mengukur. Laju dicek: 120 saat bergulir, 60 sesudahnya. Kelancaran diukur dengan build percobaan dari kode yang sama, yang hanya berbeda di saklar 60/120 dan layar yang ditahan menyala.
- Belum dicoba di HP: layar yang diatur ke 60 Hz, Hemat Baterai Android, TalkBack, dan huruf 2x. Dua yang pertama hanya diuji di laptop.

## 2026-12-28: kandidat 1.2.0-beta

Fitur dan polesan 1.2 dikunci di alpha21. Bagian ini hanya penggabungan, pemeriksaan, dan dokumen.

- **Penggabungan:** `main` (1.1.1) digabung ke branch `release-1.2` tanpa rebase. 30 file bentrok, karena perbaikan keamanan yang sama ada di dua sisi. Masing-masing dibandingkan baris per baris; semua perbaikan 1.1.1 ada di hasilnya.
- **Perbaikan keamanan 1.1.1 diuji lagi di hasil gabungan:** 29 perlindungan dicabut satu per satu di salinan kode. Dua di antaranya ternyata belum dijaga tes (batas ukuran file cadangan, dan larangan tangkapan layar di halaman login). Tesnya ditambah, dan sekarang ke-29-nya ketahuan kalau dicabut.
- **Tes 1.1.1 dalam bentuk aslinya:** 100 dari 102 lulus. Dua sisanya satu tes tombol headset di dua versi Android. Di 1.2 tombol itu lewat penerima milik Myōon sendiri, dan tes untuk jalur itu lulus.
- **Pembaruan dengan koleksi contoh** (620 lagu, 155 suka, 3 playlist, 500 riwayat, antrean 50 lagu, semua pengaturan, dan login tiruan): 1.1.0 ke 1.2, 1.1.1 ke 1.2, dan 1.1.0 ke 1.1.1 ke 1.2. Tidak ada baris yang hilang, akunnya tetap masuk, dan antrean kembali di lagu dan detik yang sama. Diuji di laptop, dengan penyimpanan kunci tiruan.
- **Library:** sama dengan 1.1.1. Dicocokkan lagi dengan basis data celah OSV dan halaman keamanan proyek aslinya. Yang tercatat hanya alat build di laptop, dan Guava 33.3.1 yang dibawa Media3; bagian Guava yang bermasalah tidak ada di APK rilis.
- **Dokumen:** README dengan gambar baru, `SECURITY.md`, dan roadmap. Gambar README dibuat dari kode aplikasi di laptop, dengan judul, artis, dan sampul buatan sendiri. Itu bukan tangkapan layar HP.
- **Catatan dan tes dirapikan:** judul lagu, jumlah koleksi, dan jam dari uji di HP dihapus. Tes dan komentar kode memakai nama karangan. Hanya dua tes jaringan yang masih mencari lagu sungguhan, karena katalognya memang harus ditanya.
- **Tentang:** bagian "Catatan" dan halaman Privasi dihapus dari aplikasi atas permintaan pengguna. Isinya tetap ada di README dan `PRIVACY.md`, dan peringatan sebelum login tidak berubah. Tes yang dulu membandingkan halaman itu dengan kode sekarang membandingkan `PRIVACY.md`.
- **APK:** 1.2.0-beta (143). Tidak ada izin baru, library baru, atau perubahan database (skema 7). Kode aplikasinya sama dengan alpha21 kecuali nomor versi dan halaman Tentang.
  - Hasil akhir, dijalankan dari nol: 670 tes (`:core` 175, `:provider-youtube` 33, `:app` 462), 0 gagal, termasuk 5 tes jaringan yang sengaja dilewati. Lint: 0 error, 37 peringatan.
- **Terbit** pada 28 Desember 2026 sebagai pre-release `v1.2.0-beta`. APK itu dipasang di HP uji di atas alpha21: koleksi, antrean, dan pengaturan sama sebelum dan sesudah, dan satu lagu diputar.
- **Belum diuji di HP:** login di 1.1.1 dan 1.2, pembaruan langsung dari 1.1.0, layar mati 15 menit di alpha21 dan beta, TalkBack, huruf 2x, layar 60 Hz, Hemat Baterai Android, Bluetooth, Android Auto, Android versi lama, pintasan ikon, link YouTube Music, dan kabar versi baru dari rilis sungguhan.

## 2026-12-29: README baru dan 1.2.1-beta

**README**

- **Bagian atasnya** di kedua bahasa: nama, satu kalimat pembuka, tombol Download, lalu animasi 7,2 detik dari dua tampilan Pemutar (`docs/gambar/pemutar.webp`, 3,7 MB, 25 gambar per detik). Tabel gambar tetap di bawahnya.
- **Cara membuatnya:** layar Pemutar yang asli digambar di laptop, dengan musik, lirik, dan sampul buatan sendiri. Gelombangnya dihitung oleh kode aplikasi dari musik itu, dan tingginya disamakan dengan rekaman satu lagu di HP uji. Di ujung putaran, latar dan gelombang dilebur selama 0,4 detik. Jeda 0,16 detik setelah posisi digeser adalah perkiraan, bukan hasil ukur.
- **WebP, bukan GIF:** GIF terbaik di bawah 5 MB (4,6 MB) hanya 560 piksel dan 12,5 gambar per detik, dan cahayanya belang. Kemiripan dengan rekaman (SSIM) 0,965, sedangkan WebP 0,989.

**1.2.1-beta (145)**

- **Menggeser posisi tidak lagi mengganti lagu.** Bugnya ditemukan saat membuat animasi. Kalau garis posisi digeser jauh lalu jari diam sebentar, sampul atau halaman di belakangnya bisa mengambil alih sentuhan: lagunya berganti, atau Pemutar tertarik turun.
  - Sebabnya: laporan sentuhan bisa terus datang walau jarinya diam, dan `drag()` milik Compose melewatkan laporan tanpa gerakan. Garis melengkung (`ArcSeekBar`) sekarang memegang jari itu sampai dilepas.
  - Yang terkena Busur dan Sorot. Garis lurus di Lirik tidak terkena, dan garis di mini player tidak bisa digeser.
  - `SeekDragTest` menjalankan aplikasi utuh: geser jauh, diam, balik arah, lepas, dan sekali lagi dengan jari ditarik jauh dari garis. Di kode lama keempat tes Busur dan Sorot gagal; yang di Lirik lulus di kode lama dan baru.
- **Lagu tidak lagi menunggu sambungan yang sudah mati.** Ditemukan saat build 144 dicoba di HP uji (144 tidak pernah terbit). Alamat satu lagu baru didapat setelah 94 detik, dan lagu berikutnya tertahan hampir 13 detik saat berganti.
  - Sebabnya: Wi-Fi di sana melupakan sambungan terenkripsi yang diam 60 sampai 75 detik, tanpa memberi tahu kedua ujungnya. Myōon menyimpan sambungan sampai 5 menit dan menunggu jawaban 30 detik. Percobaan yang langsung menyusul masih memakai sambungan mati yang sama, jadi waktunya berlipat.
  - Diukur di Wi-Fi itu ke server cek koneksi, bukan YouTube. Dari HP, setelah diam 75 dan 100 detik: tidak dijawab dalam 20 detik; dengan tanda setiap 60 detik: dijawab dalam 0,04 detik. Dari laptop dengan OkHttp yang sama, setelah diam 100 detik: dua kali 30 detik tanpa jawaban; dengan tanda setiap 45 detik: 28 milidetik. Setelah 200 detik hasilnya serupa.
  - Kecepatan unduhnya sendiri baik (1,8 MB per detik), dan jaringan HP tidak berganti selama kejadian.
  - Perbaikannya ada di [arsitektur](architecture.md): tanda setiap 45 detik, sambungan baru setiap kali kembali ke aplikasi, dan pindah ke sambungan baru setelah 5 detik tanpa jawaban. Sampul dan lirik ikut memakai tanda itu.
  - `SilentConnectionTest` memakai server HTTP/2 tiruan yang berhenti menjawab tanpa menutup sambungan. Tiga dari empat tesnya gagal di kode lama; yang keempat menjaga supaya server yang tidak tersambung tidak dicoba dua kali.
- **"Panggung" sekarang bernama "Sorot"**, di aplikasi, label TalkBack, dan semua dokumen, termasuk catatan lama di file ini. Yang tersimpan di HP tetap kata yang sama (`stage`), jadi pilihan pengguna tidak hilang. `LocalPrefsTest` gagal kalau kata itu ikut diganti.
- Tidak ada fitur, izin, atau library baru, dan skema database tetap 7.
- **Library:** dicocokkan lagi dengan basis data celah OSV dan halaman keamanan proyek aslinya. Hasilnya sama dengan 1.2.0-beta.
- **Semua tes dijalankan ulang:** 680 tes (`:core` 175, `:provider-youtube` 37, `:app` 468), 0 gagal, termasuk 5 tes jaringan yang sengaja dilewati. Lint: 0 error, 37 peringatan.
- **Di HP uji (Android 16), build 145:**
  - Diperbarui dari 1.2.0-beta lewat build 144. Koleksi, Profil, Lanjutan, saklar, antrean, dan pilihan tampilan sama sebelum dan sesudah, tanpa crash.
  - Garis posisi digeser 6 kali di Busur dan 6 kali di Sorot. Lagunya tidak pernah berganti, dan posisinya paling jauh 0,03 detik dari tempat jari dilepas. Di 1.2.0-beta, satu geseran di tiap tampilan mengganti lagunya.
  - Geser sampul, tarik lirik ke atas, dan tarik ke bawah tetap jalan di kedua tampilan.
  - Setelah 104 detik diam, lagu termuat dalam 2,6 detik (sekali ukur).
  - Diuji pengguna: layar mati 15 menit aman dan lagunya lanjut sendiri. Pindah dari Wi-Fi ke data seluler saat lagu berjalan juga aman.
- **Ketemu saat uji, belum diperbaiki:** kalau antrean sudah habis lalu Myōon dibuka ulang, ketukan putar pertama langsung berhenti lagi; ketukan kedua memutar dari awal. Ini sudah ada di 1.2.0-beta.
- **Batasnya:** sampul dan lirik hanya memakai tanda setiap 45 detik. Sesudah HP tidur, yang pertama diminta masih bisa menunggu sambungan lama di Wi-Fi seperti itu.
- **Belum diuji:** HP atau versi Android lain, dan kembali ke aplikasi sesudah HP tidur di Wi-Fi seperti itu.
- **Terbit** pada 29 Desember 2026 sebagai pre-release `v1.2.1-beta`, dengan tag di `e907aa7`. APK, arsip sumber, dan `SHA256SUMS` diunduh ulang tanpa login dan sama persis dengan yang dibuat di laptop. README di GitHub dibuka di browser: semua gambar tampil dan animasinya bergerak.

## 1.3 T3b — Equalizer dan percobaan buffer

- **Pemutar.** Equalizer 10 pita dan penguat bass sudah berjalan di jalur PCM. Percobaan ini meminta buffer 120 ms ketika Equalizer terlihat jika buffer awal lebih besar. Ukuran awal diminta kembali saat audio ditulis setelah Equalizer ditutup atau aplikasi masuk latar. Percobaan disimpan dalam satu commit lokal agar bisa dicabut bila uji HP menemukan masalah.
- **Tes laptop.** Dengan ExoPlayer dan sink Media3 asli serta keluaran PCM tiruan, EQ mati menghasilkan byte yang sama dengan sink standar untuk mono dan stereo pada 44,1 dan 48 kHz. EQ aktif mempertahankan jumlah frame dan menyambung dua lagu uji seperti satu berkas utuh. Bentuk suara tetap sama, seek ke bagian sunyi bersih sejak frame pertama, dan dua pemutar yang berjalan bersamaan pada laju berbeda menghasilkan PCM yang sama seperti saat dijalankan sendiri. Tes seek gagal saat pembersihan riwayat filter dilepas dan lulus setelah kode dipulihkan.
- **Toolchain dan build.** Gradle offline dengan JDK 21. APK debug berhasil dibangun. Dari 800 tes, 795 lulus dan 5 tes jaringan dilewati. Lint debug mencatat 0 error, 39 peringatan, dan 2 petunjuk.
- **HP uji (Android 17).** Dengan nada uji di speaker 48 kHz, buffer yang dilaporkan AudioFlinger turun dari 24.000 frame (500 ms) ke 5.760 frame (120 ms) saat Equalizer terlihat dan kembali ke ukuran awal setelah ditutup. Build pembanding `0d6e379` tetap 24.000 frame saat Equalizer terbuka. Satu crossfade selesai ketika Equalizer terbuka. Sampel speaker dan log pemutar utama mencatat 0 underrun selama pengamatan. Preset Bass dan keadaan sakelar tetap terbaca saat berganti build debug.
- **Uji tersisa.** Jeda respons saat perubahan EQ terdengar, earphone, serta playback, CPU, dan baterai selama 15 menit layar mati. Android 16 belum diuji untuk tahap ini. Keputusan memasukkan buffer pendek ke rilis masih menunggu hasilnya.

## 1.2.2-beta (146)

- Commit rilis `17351f1` berisi perbaikan Acak, antrean, Auto-DJ, dan tombol Kembali. Dari 757 tes laptop, 752 lulus dan 5 tes jaringan dilewati. Lint debug mencatat 0 error dan 39 peringatan. APK rilis berhasil dibangun dan tanda tangannya cocok dengan 1.2.1-beta yang terpasang di HP uji.
- **HP uji (Android 17), build debug.** Kelima tes instrumentasi `PlaybackServiceTest` lulus. Uji manual Pemutar dengan Ulangi mati dan Acak aktif mengunjungi ketiga nada uji tepat sekali dalam satu putaran.
- **HP uji (Android 17), APK rilis.** Pembaruan langsung dari 1.2.1-beta (145) ke 1.2.2-beta (146) berhasil. Jumlah suka, playlist, dan riwayat, pengaturan yang terlihat di Profil, lagu terpilih, posisi pemutaran, serta urutan baris antrean yang terlihat cocok sebelum dan sesudah. Posisi elemen Profil dan baris antrean yang diperiksa juga cocok. Tes pembaruan ini memakai navigasi aplikasi dan membiarkan pemutar dalam keadaan jeda.
- **Rilis.** `v1.2.2-beta` terbit sebagai pre-release pada 1 Januari 2027 dengan tag di `17351f1`. Seluruh isi arsip sumber cocok dengan commit itu. APK rilis, arsip sumber, dan `SHA256SUMS` diunduh ulang tanpa login dan diverifikasi. [Rilis 1.2.2-beta](https://github.com/lumierexx/myoon/releases/tag/v1.2.2-beta)

## 1.3.0-alpha1 (147) — Pratinjau Equalizer

- Layar Equalizer menampilkan kurva sepuluh pita dengan pratinjau saat digeser, simpan saat dilepas, tombol pembanding suara, dan Urungkan untuk Kustom lama.
- Build debug Equalizer lulus 17 tes terkait. Di Android 17, geser mendatar mempertahankan 0 dB. Geser tegak di 125 Hz tersimpan sebagai +11,0 dB dan nilainya kembali setelah Urungkan.
- Buffer speaker kembali dari 5.760 ke 24.000 frame saat layar mati. Pemutaran teramati aktif selama setidaknya 13 menit 41 detik dengan layar mati. Target 15 menit berturut-turut dan uji dengar dengan earphone masih terbuka. Selama sesi uji tercatat 11 crossfade selesai dan 0 underrun.
- APK bertanda tangan dari `7c8350b` berhasil dipasang di atas 1.2.2-beta di HP uji. Jumlah koleksi dan riwayat, pengaturan Profil, lagu terpilih, dan posisi pemutaran cocok. Layar Equalizer baru berhasil dibuka melalui Profil.
