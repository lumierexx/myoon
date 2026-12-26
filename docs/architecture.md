# Arsitektur Myōon

## Modul Gradle

| Modul | Isi | Boleh bergantung pada |
| --- | --- | --- |
| `:core` | Kotlin murni: model (`Track`, `TrackId`, `ResolvedStream`), antarmuka provider, dan logika playback yang bisa dites, misalnya cache URL dan retry 403. | Hanya `kotlinx-coroutines-core`. Tanpa Android dan tanpa pustaka provider. |
| `:app` | Android: Compose UI, `PlaybackService`, integrasi Media3, dan provider audio uji. | `:core`, AndroidX, Media3. |
| `:provider-youtube` (tahap 3) | Implementasi `CatalogProvider` dan `StreamResolver` untuk YouTube Music. | `:core`, NewPipe Extractor v0.27.1. **Satu-satunya modul yang boleh mengimpor NewPipe Extractor.** |

Pemisahan modul membuat aturan "NewPipe hanya di provider YouTube" ditegakkan oleh compiler, bukan sekadar konvensi.

## Antarmuka provider (`:core`)

- `CatalogProvider`: mencari lagu, mengambil detail lagu, dan mengambil lagu terkait.
- `StreamResolver`: mengubah `TrackId` menjadi `ResolvedStream` (URL, waktu kedaluwarsa, header). Kegagalan dilaporkan dengan `StreamResolveException` beserta alasannya (`LOGIN_REQUIRED`, `BOT_CHECK`, dan lainnya), lalu ditampilkan apa adanya ke pengguna.
- `AccountProvider`: sesi login opsional. Aplikasi harus tetap bisa dipakai penuh dalam keadaan `SignedOut`. Sejak 1.1, `AccountCatalog` (`:core`) dan `YouTubeMusicAccount` (`:provider-youtube`) membaca playlist, lagu disukai, dan beranda akun. Satu-satunya tulisan adalah suka/batal suka. Sesi disimpan oleh `AccountRepository`/`SessionStore` (`:app`).

## Playback

```
UI (Compose) ──MediaController──▶ PlaybackService (MediaSessionService)
                                     │  MediaSession + ExoPlayer
                                     │  antrean = MediaItem{mediaId = TrackId, uri = myoon://track/<id>}
                                     ▼
                           TrackDataSource (DataSource Media3)
                                     │  myoon://track/<id> ─▶ StreamUrlCache.resolve(id)
                                     │  403 ─▶ invalidate + resolve ulang sekali
                                     ▼
                           DataSource upstream (HTTP / aset)
```

- **Antrean berisi ID, bukan URL.** `MediaItem` hanya membawa `mediaId` dan URI sintetis `myoon://track/<id>`. Saat controller mengirim item, `MediaSession.Callback.onAddMediaItems` membangun ulang item dari ID dan metadata katalog.
- **URL di-resolve saat diputar.** `TrackDataSource` membuka URI sintetis, meminta URL ke `StreamUrlCache`, lalu membuka upstream.
- **Cache URL sampai kedaluwarsa.** `StreamUrlCache` (`:core`) memakai ulang `ResolvedStream` selama `expiresAtMs` belum lewat, dengan margin keamanan, dan menggabungkan permintaan paralel untuk ID yang sama.
- **Retry 403 satu kali.** Jika upstream membalas HTTP 403, entri cache dibuang, URL di-resolve ulang, dan pembukaan dicoba sekali lagi. Jika 403 terulang, error diteruskan ke pemutar.
- **Layar mati dan aplikasi lain.** `PlaybackService` adalah foreground service bertipe `mediaPlayback`. Notifikasi media dibuat otomatis oleh Media3. ExoPlayer memakai `WAKE_MODE_NETWORK`, audio focus, dan berhenti saat headset dicabut.
- **Tanpa cache audio (1.0.1, keputusan pengguna).** `MediaCache`/`SimpleCache` dihapus. Setiap pemutaran langsung di-stream lewat `TrackDataSource`, dan lompat posisi memakai range request ke URL yang sudah di-resolve. Folder `cache/media` dan `exoplayer_internal.db` sisa versi lama dihapus saat aplikasi dibuka. Cache yang tersisa: sampul (Coil, 32 MB), lirik (300 lagu), daftar terkait (7 hari).
  - Kunci cache adalah ID lagu, bukan URL stream yang kedaluwarsa.
  - Rentang yang sudah ter-cache dibaca tanpa membuka `TrackDataSource`. Jadi tidak ada resolve dan tidak ada jaringan; lagu yang pernah diputar penuh bisa diputar lagi offline.
  - Rentang yang belum ter-cache diteruskan ke `TrackDataSource`.
- **Riwayat putar (tahap 4).** Saat sebuah lagu benar-benar mulai bersuara (`onIsPlayingChanged(true)`), service mencatatnya ke Room. Satu baris per lagu, maksimal 500 lagu. Jeda lalu lanjut tidak dihitung; ulangi lagu dihitung lagi.
- **Antrean terakhir (tahap 4).**
  - Saat daftar antrean berubah, service menyimpan ID dan metadata lagu (`QueueStore`).
  - Posisi disimpan saat jeda, saat pindah lagu, setiap 15 detik selama bermain, dan saat service dihancurkan.
  - Saat service dibuat lagi, antrean dipulihkan dalam keadaan jeda tanpa `prepare`, jadi belum ada resolve atau jaringan. Jika controller sudah mengirim antrean baru lebih dulu, antrean baru itu tidak ditimpa.
- **Lanjut otomatis setelah jaringan putus (tahap 4).**
  - Aturannya di `NetworkResume` (`:core`, dites di JVM). Yang berlaku hanya kegagalan jaringan, yaitu alasan provider `NETWORK` atau kode error IO jaringan/timeout ExoPlayer. Verifikasi bot, perlu login, dan lagu tidak tersedia tidak pernah dicoba ulang.
  - Hanya jika `playWhenReady` masih true. Jeda dari pengguna, audio focus, atau headset membatalkannya.
  - Hanya dalam 10 menit sejak kegagalan pertama; kegagalan berulang tidak memperpanjang batas itu.
  - Service mendengarkan `registerDefaultNetworkCallback`. Saat jaringan `VALIDATED`, service memanggil `prepare()`.
  - Selama menunggu, session extra `myoon.auto_resume` membuat kartu error menampilkan "Lagu akan dilanjutkan otomatis saat kembali online".
  - Batasan: jika proses dimatikan sistem selama menunggu, tidak ada yang dilanjutkan.
- **R8 (release).** Rhino dipertahankan utuh, dalam versi 1.9.3 yang dipaksa lewat `strictly` (NewPipe Extractor meminta 1.8.1). Pola `timeago` NewPipe dan field pesan protobuf-lite juga dipertahankan (`app/proguard-rules.pro`).
- **Tanda tangan rilis.** `app/build.gradle.kts` membaca `keystore.properties` di root proyek (diabaikan Git; contoh tanpa rahasia ada di `keystore.properties.example`). Bisa juga menunjuk file lain dengan `-Pmyoon.signingProperties=<path>`, misalnya untuk build uji dengan kunci debug SDK. Jika file tidak ada atau `storeFile`, `keyAlias`, atau `storePassword` kosong, task `checkReleaseSigning` menghentikan build release dengan pesan jelas. Build tidak pernah diam-diam memakai kunci debug. Nilai di file itu tidak pernah dicetak ke log. Keystore PKCS12 memakai satu password, jadi `keyPassword` boleh dikosongkan.

### Suara dan musik di perangkat (2026-12-20)

- `SoundFx` (app) mengatur setiap pemutar yang terpasang: pemutar utama dan pemutar ekor crossfade. Isinya normalisasi volume (`Loudness` di `:core`; pengurangan lewat volume pemutar, penguatan maksimal +4 dB lewat `LoudnessEnhancer`), `Equalizer`, dan `BassBoost`. Crossfade hanya mengatur level fade, yang dikalikan dengan gain lagu.
- Loudness lagu dibaca resolver dari `playerConfig.audioConfig.loudnessDb` pada respons pemutar yang sudah diambil NewPipe (field `playerResponse`, dijaga aturan R8). Lagu tanpa data tidak diubah.
- Lagu di perangkat memakai ID `local:<id MediaStore>` dan diputar langsung dari content URI. `RoutingProvider` tidak pernah meneruskan ID lokal ke katalog. `Mixer` dan `AutoPickFilter` tidak memakai lagu lokal untuk Auto-DJ, artis favorit, atau seed rekomendasi.

## UI (desain final, tahap 3B dan 4)

Acuan: [design.md](design.md).

- **`ui/theme`:** token `MyoonColors`, `Space`, `Radius`, dan `MyoonType`. Figtree, ukuran dalam sp, selalu gelap, tanpa dynamic color.
- **`ui/components`:**
  - `silverGlass`: Haze 2.3 dengan blur 28 dp, kilau, inner shadow, dan border. Solid di bawah API 31 atau saat Mode Ringan aktif.
  - `BackgroundWaves`: garis latar diagonal.
  - `FloatingDock`: `MiniPlayer` dan `NavPill` sebagai dua kapsul.
  - `WavySeekBar`: target 48 dp, aksi `SetProgress`.
  - Lainnya: `TrackRow` dengan sampul Coil, `StatePanel`, `SkeletonBlock`, `PlaybackErrorCard`, dan `Symbols` (54 Material Symbols sebagai `ImageVector`).
- **`ui/nav/MyoonAppUi`:**
  - Menu berisi Beranda, Cari, Auto-DJ, dan Koleksi.
  - Pemutar dan Tentang tampil di atas menu. Profil tampil di bawah dock tanpa menu aktif (seperti desain); mengetuk menu menutup Profil. Tombol akun membuka Profil, dan Profil membuka Tentang.
  - `LocalGlass` membawa `HazeState` dan Mode Ringan. `LocalLibrary` membawa ID lagu disukai dan aksi lagu (`TrackActions`), sehingga menu ⋮ di semua baris lagu sama.
  - Sheet "Tambahkan ke Playlist" hidup di shell, jadi bisa dibuka dari baris lagu maupun dari Pemutar.
- **`ui/library` (tahap 4):**
  - `LibraryViewModel` menggabungkan Flow Room untuk Beranda, Koleksi, dan Profil.
  - `CollectionScreen` punya chip Semua/Lagu Disukai/Playlist/Riwayat, cari di koleksi, urutan "Terbaru diputar"/"Nama A–Z", grid/daftar, dan detail playlist di tempat. Seperti desain, cari, chip, dan baris urutan tetap tampil di atas detail; memakainya menutup detail. Baris lagu di detail berisi "artis · durasi".
  - `ProfileScreen` hanya berisi data lokal: jumlah lagu disukai, playlist, dan riwayat; hapus riwayat (dengan konfirmasi); Mode Ringan; Tentang.
  - Menu ⋮ lagu berisi Putar berikutnya, Tambah ke antrean, Sukai/Hapus dari Lagu Disukai, dan Tambahkan ke playlist. Di playlist ditambah Pindah ke atas/bawah dan Hapus dari playlist.
- **Beranda (tahap 5):** urutan desain, yaitu akses cepat, "Mirip <artis>", "Baru Diputar", "Pilihan Cepat", "Artis Favorit", dan "Lanjutkan Mendengarkan". Bagian tanpa data disembunyikan. "Rekomendasi Untukmu" (album/playlist) tidak punya sumber tanpa login, jadi disembunyikan.
  - Lagu terkait diambil dari daftar "berikutnya" di halaman tonton lewat `CatalogProvider.related` (NewPipe, tanpa login, durasi 1–15 menit). Saat lagu di-resolve untuk diputar, daftar ini ikut tersimpan tanpa request tambahan.
  - `DiscoverRepository` menyimpan cache di Room (skema 2, migrasi otomatis: `related_tracks`, `related_fetches`). Tiap seed diambil paling banyak sekali per 12 jam, satu request dalam satu waktu. Cache yang lebih tua dari 30 hari dibuang. Setelah verifikasi bot atau permintaan login, request dihentikan sampai aplikasi dibuka ulang.
  - `Mixer` di `:core`: seed (lagu terakhir, paling sering diputar, terakhir disukai), artis favorit (putar = 1, suka = 3), pemilihan bergiliran tanpa lagu yang baru diputar atau disukai, dan maksimal 1 lagu per artis di Pilihan Cepat.
- **Warna dari sampul:** `CoverAccent` (`:core`) mengambil hue dominan sampul 32×32 dan menurunkannya ke rentang redup desain (saturasi 0,25–0,55, kecerahan 0,58). Sampul abu-abu tetap silver. Warna ini hanya dipakai untuk tint Pemutar, garis gelombang pertama, kilau mini player, dan ikon equalizer-nya, dengan transisi 400 ms. Tombol dan navigasi tetap silver.
- **`ui/search`:** `SearchViewModel` memilih keadaan layar dari kondisi:
  - riwayat (`LocalPrefs` di Room, maksimal 20);
  - saran (`CatalogProvider.suggestions`, debounce 250 ms);
  - memuat, hasil, kosong, atau gagal dengan alasan dari `CatalogException`.
- **Lirik (tahap 7):** `LyricsRepository` mengambil dari LRCLIB (`/api/get`, lalu `/api/search`) lewat OkHttp, tanpa akun atau key. Yang dikirim hanya judul, artis, dan durasi. `LyricsMatch` (`:core`) baru menerima hasil kalau durasinya berselisih ≤3 detik, judulnya sama setelah dibersihkan, dan artisnya cocok. Kalau salah satu durasi tidak ada, judul harus persis sama. Versi remix, live, akustik, atau cover harus sama-sama ada di kedua sisi. Selain itu dianggap meragukan dan ditampilkan kosong. Hasil disimpan di tabel Room `lyrics` (skema 3). "Tidak ada lirik" ditanya ulang setelah 7 hari, sedangkan kegagalan jaringan tidak di-cache. Lirik hanya diminta saat Pemutar atau Lirik terbuka. Tombol Terjemahan dari desain tidak dipasang.
- **Batas MediaSession:**
  - Penyebab exception tidak menyeberang session. Karena itu `PlaybackService` menaruh alasan gagal dari provider (`myoon.error_reason`) dan status timer tidur di session extras (`SessionContract`).
  - Timer diatur lewat custom command `SLEEP_TIMER`, yang hanya diterima dari paket Myōon sendiri.
  - Timer hidup di service dan memakai `elapsedRealtime`, jadi tetap jalan saat UI ditutup. Mode "akhir lagu ini" memakai `pauseAtEndOfMediaItems`.
- **Tombol Pemutar:** suka, ⋮ (Opsi Lagu: tambah ke playlist, suka, bagikan), output (API 34+), ulangi, tambah ke playlist, bagikan (tautan teks `music.youtube.com`), timer, dan antrean berfungsi. Pratinjau lirik belum ditampilkan (tahap 6).
- **Audio uji:** hanya di build debug. `DevFeatures` di `src/debug` dan `src/release`; asetnya di `src/debug/assets`.

## Data (tahap 4)

Room 2.8.5 (KSP) dalam satu database `myoon.db` (`MyoonDatabase`, versi 1). Skemanya diekspor ke `app/schemas/` sebagai dasar migrasi berikutnya. Semua data tinggal di perangkat (`allowBackup=false`).

| Tabel | Isi |
| --- | --- |
| `tracks` | Metadata lagu terakhir yang dilihat (judul, artis, album, durasi, sampul). Tabel lain merujuk lagu hanya lewat ID. |
| `liked_tracks` | ID lagu dan waktu disukai. |
| `playlists`, `playlist_tracks` | Playlist lokal. Satu lagu paling banyak sekali per playlist, dengan urutan `position`. Hapus playlist ikut menghapus isinya (`CASCADE`). |
| `play_history` | Satu baris per lagu: waktu terakhir diputar dan jumlah putar. Maksimal 500. |
| `search_history` | Pencarian terakhir. Kuncinya huruf kecil, jadi tanpa duplikat beda huruf besar. Maksimal 20. |
| `settings` | Mode Ringan, indeks, dan posisi antrean terakhir. |
| `saved_queue` | Urutan ID antrean terakhir. |

- **Repository:** `LibraryRepository` (suka, playlist, riwayat), `QueueStore` (antrean terakhir), dan `LocalPrefs` (riwayat pencarian dan Mode Ringan).
- **Migrasi data tahap 3.**
  - `LocalPrefs` menyalin isi SharedPreferences `myoon_prefs` (riwayat pencarian dan Mode Ringan) ke Room. File lama baru dikosongkan setelah salinan selesai.
  - Jika proses mati di tengah migrasi, salinan diulang dengan kunci yang sama: tidak ada entri yang hilang atau ganda, dan pencarian baru tetap paling atas.
  - Nilai awal Mode Ringan dibaca langsung dari file lama, supaya kaca tidak berkedip saat pertama kali dibuka.
- **Urutan tulis.** Penulisan `LocalPrefs` lewat satu antrean berurutan, supaya pencarian yang lebih baru tidak tertimpa yang lama. Penulisan dari service (riwayat, antrean, posisi) juga lewat satu antrean berurutan di `AppGraph.appScope` (IO), yang tetap jalan walaupun layar atau service sudah ditutup.
- **SQLite lama.** Android 8–10 belum mendukung `ON CONFLICT DO UPDATE`, jadi penambahan riwayat memakai update lalu insert dalam satu transaksi.
- **Tes.** Robolectric menjalankan Room di laptop (`app/src/test`). Tes instrumentasi di HP memeriksa riwayat dan antrean lewat service yang asli.

## Keamanan

- `android:allowBackup="false"` sampai aturan backup granular dibuat di tahap 7. Cookie login tidak boleh ikut backup.
- Signing key, keystore, dan cookie tidak pernah masuk Git (lihat `.gitignore`).
- **Kelancaran:** posisi lagu (`PlayerViewModel.position`) terpisah dari `state` dan hanya dibaca seek bar. `BackgroundWaves` dijeda saat scroll dan saat tab tertutup (`LocalBackdropVisible`). Penanda dock (`NavPill`) digambar di `drawBehind` dari `Animatable`, bisa digeser setelah tekan lama, dan item tetap `selectable` untuk TalkBack.
- **Auto-DJ (tahap 6):** stasiun dari satu lagu dasar.
  - `AutoDj` dan `MoodRanker` di `:core`:
    - Batch awal 8 lagu terkait.
    - Lagu yang pernah masuk stasiun tidak diulang, termasuk unggahan lain dari lagu yang sama (`Mixer.songKey`).
    - Satu artis paling banyak sekali dalam 6 lagu terakhir. Artis dibaca dari awalan "Artis - " di judul kanal label (`Mixer.artistOf`), dan batas dilonggarkan jadi 2 hanya kalau kandidat kurang.
    - Suasana meranking ulang lagu terkait berdasarkan kata di judul dan durasi. Ini cara paling sederhana yang bisa jalan tanpa login.
  - `AutoDjController` (satu untuk seluruh proses) menyimpan sesi.
  - `PlaybackService` menambah lagu saat sisa antrean kurang dari 3, sehingga tetap jalan saat layar mati. Lagu baru diambil dari lagu terkait 2 lagu terakhir stasiun ditambah lagu dasarnya.
  - "Mulai Stasiun" meminta konfirmasi bila ada antrean manual. "Ganti" membuat antrean baru tanpa lagu dari stasiun sebelumnya.
  - Pemutaran manual (`playTracks`, Lanjutkan) mengakhiri stasiun. Sesi tidak disimpan setelah proses mati; antreannya tetap kembali lewat `QueueStore`.
  - Saat stasiun aktif, tombol utama menjadi Jeda/Putar, supaya tidak ada tombol yang mengulang hal yang sama dengan "Ganti".

## Keamanan (audit 2026-12-25 dan 2026-12-26)

- **Halaman login:** data WebView dihapus sebelum halaman dibuka, saat ditutup, ditolak, atau selesai, dan saat aplikasi dibuka lagi kalau proses mati di tengah login (`WebLoginData`). Yang dibuka hanya situs yang dilewati login (`isGoogleHost`: daftar tetap, ditambah `accounts.google` di negara yang didaftar Google sendiri). Formulir diperiksa sebelum dikirim. Kalau halaman pindah ke situs lain, login berhenti dengan pesan yang menyebut situsnya, dan datanya dihapus. Akun kantor atau sekolah dengan halaman login sendiri karena itu tidak bisa dipakai. Alamat ditampilkan, dan layar ditandai `FLAG_SECURE`.
- **Keluar akun** menghapus sesi di HP. Sesi di Google dicabut pengguna sendiri dari akun Google; dialog keluar menjelaskannya.
- **File cadangan dianggap tidak tepercaya:** dibaca sepotong demi sepotong dengan batas ukuran, jumlah, dan kedalaman. ID lagu diperiksa, angka dan teks dibatasi (`Limits`), dan sampul hanya dari server gambar katalog atau MediaStore. Koleksi baru berubah setelah seluruh file diterima, dalam satu transaksi. Riwayat dari file hanya mengisi tempat yang kosong.
- **Database:** `Repair` membenahi satu kali, saat database dibuka, data tidak masuk akal yang tersimpan oleh versi lama. Total durasi dihitung dengan batas, jadi tidak bisa meluap.
- **Data lagu dari mana pun** (katalog, cadangan, tag file audio di HP) dipotong ke `Limits` saat disimpan (`Track.toEntity`), karena satu baris yang terlalu besar membuat seluruh daftarnya tidak terbaca.
- **Pemutar:** `KnownApps` menentukan siapa yang boleh terhubung: Myōon sendiri, sistem, aplikasi dengan izin kontrol media, aplikasi yang diberi akses notifikasi oleh pengguna, dan Android Auto. Mereka bisa menekan tombol tetapi tidak menambah lagu, dan timer tidur hanya milik Myōon. Yang lain ditolak; untuk Android 12 ke bawah dan untuk jalur aplikasi media lama, sebelum isi pesannya dibaca (`Door`). Tombol media dan perintah mulai hanya diterima dari alamat sesi ini (`SessionId`, acak per pemasangan) atau dari aplikasi yang dikenal.
  - Pengecualian: di Android 10 dan 11, setelah HP dinyalakan ulang dan sebelum ada lagu yang berputar, sistem hanya mengenal nama service. Tombol "putar" tanpa alamat diterima dalam keadaan itu saja.
  - Batas yang tidak bisa ditutup Myōon: Android tidak memeriksa aplikasi yang mengaku sebagai sistem saat mengirim tombol media, dan meneruskan tombol dari aplikasi apa pun selagi Myōon tertutup. Aplikasi seperti itu bisa menekan putar, jeda, atau lewati, tetapi tidak bisa membaca antrean, menambah lagu, atau memakai timer.
- **Data saat aplikasi dibuka:** `MainActivity` hanya membaca aksi dan alamat, dan hasil pencarian suara dibaca sebagai teks saja (`OutsideIntent`).
- **Jawaban server** dibaca dengan batas ukuran, dan jawaban yang tidak bisa dibaca menjadi kegagalan biasa. Lirik yang terlalu panjang dianggap tidak ada, juga yang baru menjadi panjang saat diurai.
- **Log** hanya memuat jenis error (`Throwable.kind()`, juga untuk Media3 lewat `QuietMediaLog`), tanpa judul, ID lagu, nama file, atau alamat. Laporan crash buatan Android sendiri tetap memuat pesan error-nya.
- **Jaringan:** cleartext dimatikan secara eksplisit, termasuk untuk Android 8.
- **Dependensi:** `gradle/verification-metadata.xml` memuat SHA-256 tiap artefak. Checksum dicatat dari unduhan pertama, jadi menjaga dari perubahan sesudahnya. Setelah mengubah versi, jalankan ulang tugas build dan tes dengan `--write-verification-metadata sha256`, tambahkan `aapt2` untuk Windows dan macOS, lalu periksa diff-nya.
