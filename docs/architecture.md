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
- `StreamResolver`: mengubah `TrackId` menjadi `ResolvedStream` (URL, waktu kedaluwarsa, header). Kegagalan dilaporkan dengan `StreamResolveException` beserta alasannya (`LOGIN_REQUIRED`, `BOT_CHECK`, `REFUSED`, dan lainnya), lalu ditampilkan apa adanya ke pengguna.
- `AccountProvider`: sesi login opsional. Aplikasi harus tetap bisa dipakai penuh dalam keadaan `SignedOut`. Sejak 1.1, `AccountCatalog` (`:core`) dan `YouTubeMusicAccount` (`:provider-youtube`) membaca playlist, lagu disukai, dan beranda akun. Satu-satunya tulisan adalah suka/batal suka. Sesi disimpan oleh `AccountRepository`/`SessionStore` (`:app`).

## Playback

```
UI (Compose) ──MediaController──▶ PlaybackService (MediaSessionService)
                                     │  MediaSession ─▶ QueuePlayer ─▶ ExoPlayer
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
- **Retry 403 satu kali.** Jika upstream membalas HTTP 403, entri cache dibuang, URL di-resolve ulang, dan pembukaan dicoba sekali lagi. Jika 403 terulang, error diteruskan ke pemutar sebagai `REFUSED` dan URL kedua ikut dibuang, jadi "Coba lagi" mulai dengan URL baru.
- **Penolakan ditampilkan, bukan diulang.** HTTP 403 dari halaman, pencarian, atau stream menjadi alasan `REFUSED` dengan pesan sendiri dan tombol "Coba lagi".
  - Satu pertanyaan (satu pencarian, satu lagu, atau satu halaman) berhenti di penolakan pertama, karena extractor sebenarnya masih akan membuka halaman lain di alamat yang sama (`OkHttpDownloader.oneQuestion`). Pertanyaan berikutnya selalu dikirim, jadi "Coba lagi" atau lagu lain langsung mencoba satu kali.
  - `CatalogProvider.refusing` bernilai true sampai YouTube menjawab lagi, paling lama 10 menit. Selama itu Beranda, pemeriksa musik, isi ulang Auto-DJ, dan saran pencarian tidak bertanya sendiri. Yang diminta pengguna tetap dikirim.
  - Saat HP memakai sambungan lain, misalnya Wi-Fi ke data seluler, penolakan lama dilupakan dan masing-masing mencoba satu kali: lagu yang berhenti karena ditolak, halaman yang sedang tampil (`AskAgainOnNewConnection`), stasiun Auto-DJ yang berjalan, dan Beranda. `OnlineSignal.connection` memberi nomor pada setiap sambungan, juga saat jaringan di bawah VPN berganti.
  - Verifikasi bot dan permintaan login tidak pernah dicoba sendiri.
  - Lagu dari file di HP tidak lewat katalog, jadi tetap bisa diputar selama YouTube menolak.
  - `NoRetryOnRefusalPolicy` dipakai oleh pemutar utama dan pemutar crossfade.
  - Untuk akun, 403 berarti `Refused`, bukan sesi berakhir, jadi pengguna tidak dikeluarkan.
- **Resolve hanya mengambil yang perlu.** Permintaan `next` milik extractor (video terkait dan komentar, sekitar 480 KB) dijawab lokal dengan JSON kosong lewat `OkHttpDownloader.withoutNext`, karena stream, durasi, dan kategori berasal dari respons `player`. Daftar terkait dan playlist tetap memakai jawaban asli.
- **Hemat data (1.2, bawaan mati).** Satu jawaban YouTube sudah berisi alamat beberapa mutu suara, jadi `ResolvedStream` membawa dua: yang terbaik, dan `light`, yaitu yang terbaik sampai 96 kbps (biasanya Opus 70 atau 50 kbps, bukan 160). Tidak ada pertanyaan tambahan ke YouTube.
  - `light` dipakai hanya kalau saklar di Profil menyala dan internetnya lewat data seluler (`OnlineSignal.mobileData`, juga di bawah VPN). Wi-Fi dari hotspot HP lain dihitung sebagai Wi-Fi.
  - Pilihan diambil sekali untuk tiap lagu yang dimuat (`TrackDataSource`). Media3 meneruskan lagu dari byte tertentu, jadi berkasnya tidak boleh tertukar di tengah lagu. Kalau jaringan berganti, yang berubah lagu berikutnya.
- **Laju layar (1.2):** `ui/ScreenRate.kt` meminta laju lewat `preferredRefreshRate` milik jendela Myōon, tanpa izin. `Movement` tahu kapan jari menyentuh (`dispatchTouchEvent`) dan kapan daftar masih bergulir (`nestedScroll` di akar), lalu menunggu 700 ms sebelum kembali ke 60, supaya laju tidak berganti selagi sesuatu masih bergerak. Laju cepat adalah yang tertinggi sampai 120 di ukuran layar sekarang. Batas dari pengaturan layar (`peak_refresh_rate`) dibaca kalau boleh; kalau tidak ada, Android sendiri yang menahannya. Panel bawah punya jendela sendiri, jadi sentuhan di dalamnya tidak mengubah laju.
- **Koneksi disiapkan saat aplikasi dibuka.** `MainActivity.onStart` memanggil `YouTubeMusicProvider.warmUp()`: dua permintaan `generate_204` tanpa data lagu, akun, atau perangkat, paling sering sekali per 45 detik. Sambungan lama dilepas lebih dulu, karena selama aplikasi tidur di latar tidak ada yang menjaganya.
- **Sambungan yang dilupakan jaringan tidak ditunggu.** Sebagian router melupakan sambungan terenkripsi yang diam sekitar semenit, tanpa memberi tahu kedua ujungnya. Permintaan berikutnya di sambungan itu tidak pernah dijawab.
  - Tiap sambungan memberi tanda setiap 45 detik (`signOfLife`, ping HTTP/2). Ini berlaku untuk permintaan lagu, sampul, lirik, dan akun, masing-masing dengan klien sendiri, jadi permintaan tanpa login tidak pernah satu sambungan dengan akun.
  - Kalau 5 detik tetap tidak ada jawaban, pertanyaannya dikirim sekali lagi di sambungan baru (`OkHttpDownloader`). Percobaan kedua ini memakai batas 30 detik yang biasa. Server yang tidak tersambung sama sekali tidak dicoba dua kali.
- **Layar mati dan aplikasi lain.** `PlaybackService` adalah foreground service bertipe `mediaPlayback`. Notifikasi media dibuat otomatis oleh Media3. ExoPlayer memakai `WAKE_MODE_NETWORK`, audio focus, dan berhenti saat headset dicabut.
- **Tanpa cache audio (1.0.1, keputusan pengguna).** `MediaCache`/`SimpleCache` dihapus. Setiap pemutaran langsung di-stream lewat `TrackDataSource`, dan lompat posisi memakai range request ke URL yang sudah di-resolve. Folder `cache/media` dan `exoplayer_internal.db` sisa versi lama dihapus saat aplikasi dibuka. Cache yang tersisa: sampul (Coil, 32 MB), lirik (300 lagu), daftar terkait (7 hari).
  - Kunci cache adalah ID lagu, bukan URL stream yang kedaluwarsa.
  - Rentang yang sudah ter-cache dibaca tanpa membuka `TrackDataSource`. Jadi tidak ada resolve dan tidak ada jaringan; lagu yang pernah diputar penuh bisa diputar lagi offline.
  - Rentang yang belum ter-cache diteruskan ke `TrackDataSource`.
- **Riwayat putar (tahap 4).** Saat sebuah lagu benar-benar mulai bersuara (`onIsPlayingChanged(true)`), service mencatatnya ke Room. Satu baris per lagu, maksimal 500 lagu. Jeda lalu lanjut tidak dihitung; ulangi lagu dihitung lagi.
- **Tombol Kembali (1.2.2).** `MyoonAppUi` menutup satu lapisan lewat urutan di `BackLayer`. Menu, dialog, dan halaman Lisensi menangani tombol Kembali selama berada di depan. Di Beranda tanpa lapisan terbuka, Android menangani Kembali.
- **Antrean terakhir (tahap 4).**
  - Saat daftar antrean berubah, service menyimpan ID dan metadata lagu (`QueueStore`).
  - Posisi disimpan saat jeda, saat pindah lagu, setiap 15 detik selama bermain, dan saat service dihancurkan.
  - Saat service dibuat lagi, antrean dipulihkan dalam keadaan jeda tanpa `prepare`, jadi belum ada resolve atau jaringan. Jika controller sudah mengirim antrean baru lebih dulu, antrean baru itu tidak ditimpa.
  - Acak dan ulangi disimpan begitu berubah (pengaturan `queue.shuffle` dan `queue.repeat`, 1.2.2) dan dipasang lagi, juga untuk antrean baru itu. Urutan acaknya tidak disimpan: antrean yang dipulihkan mendapat urutan baru dengan lagu sekarang di depan.
- **Antrean yang sudah habis (1.2.2).** Satu kali tekan putar melanjutkannya dari tombol mana pun, karena aturannya ada di `QueuePlayer` yang dipakai semua tombol.
  - Kalau tidak ada lagu baru, lagu yang tampil diputar dari awal. Kalau sesudah habis ada lagu yang ditambahkan, lagu itu yang diputar. Menambah lagu saja tidak membunyikan apa pun.
  - Isi ulang Auto-DJ yang datang terlambat berbunyi sendiri hanya kalau pemutarnya tidak dijeda, antreannya habis paling lama 10 menit sebelumnya (`NetworkResume.DEFAULT_WINDOW_MS`), dan pengguna belum menambahkan lagu sendiri sesudahnya. Selain itu lagunya tetap masuk dan menunggu satu ketukan. Aturan yang sama berlaku kalau stasiun berhenti di lagu terakhir yang sudah tidak ada: lagu itu dilewati begitu isi ulangnya datang.
  - Antrean yang habis disimpan dengan tanda `queue.ended` dan posisi 0. Versi sampai 1.2.1 menyimpan posisi akhir lagunya, jadi kalau tanda itu belum pernah disimpan, posisi di detik terakhir lagu terakhir dibaca sebagai habis. Kalau durasinya tidak diketahui dan posisi itu ternyata memang akhir lagu, lagunya diputar dari awal.
  - Tombol putar/jeda di headset: Media3 menjeda dulu setelah antrean habis, jadi baru berbunyi di tekanan kedua. `onMediaButtonEvent` melewati langkah itu.
- **Urutan acak (1.2.2).** `PlayOrder` (`:core`) menyimpan urutannya, `QueuePlayer` (`:app`) memasangnya sebagai `ShuffleOrder` milik ExoPlayer. Crossfade, isi ulang Auto-DJ, widget, notifikasi, dan layar semuanya bertanya ke Media3 soal lagu berikutnya, jadi jawabannya selalu sama.
  - Antrean baru dimulai dari lagu yang dipilih, dan menyalakan acak membuat urutan baru dengan lagu sekarang di depan. Jadi semua lagu lain masih akan diputar. Lagu yang diketuk di halaman antrean dipindah ke giliran berikutnya, dan yang terlewati tetap kebagian.
  - "Putar berikutnya" dikirim sebagai perintah sendiri (`SessionContract.PLAY_NEXT`), karena tempat di daftar saja tidak cukup: kalau yang diputar lagu terakhir di daftar, itu sama dengan "Tambah ke antrean". Yang ditambahkan di akhir daftar diputar paling akhir.
  - Menghapus atau menggeser lagu tidak mengubah giliran lagu lain. "Urungkan" mengembalikan giliran lagunya juga. Kalau gilirannya sudah lewat selama lagunya terhapus, lagu itu diputar sesudah yang sekarang. Lagu yang sudah kebagian sebelum dihapus tidak diputar lagi.
- **Lagu yang sudah tidak ada dilewati (1.2.2).** Berlaku untuk alasan `UNAVAILABLE` dan `NOT_FOUND`, dan untuk file di HP yang hilang selama izin musik diberikan. Pesannya toast singkat dengan judul lagunya.
  - Paling banyak 3 lagu berturut-turut (`MAX_PASSED_OVER`), karena tiap lagu bertanya ke YouTube. Hitungannya mulai lagi setelah ada lagu yang berbunyi atau pengguna pindah lagu. Lagu terakhir, dan lagu yang gagal saat dijeda, tetap menampilkan pesannya. Menambah lagu ke antrean tidak menanyakan ulang lagu yang gagal; itu menunggu ketukan.
  - Permintaan login, verifikasi bot, penolakan (403, 429), jaringan putus, dan alasan yang tidak diketahui tidak pernah dilewati. Yang tidak diketahui juga tidak dicoba ulang sendiri.
  - Sebuah lagu hanya dianggap sudah tidak ada kalau YouTube menyebut sebabnya: dihapus, pribadi, berbayar, tidak dibuka di negara ini, klaim hak cipta, atau akunnya hilang. Sebab itu dikenali extractor, atau dari satu kalimat utuh yang terdaftar di `FailureMapping.kt` dengan status `ERROR` atau `UNPLAYABLE`. Extractor hanya mengenali kalimat Inggris, sedangkan YouTube menjawab dalam bahasa aplikasi.
  - "Video tidak tersedia" saja tidak cukup. YouTube juga mengatakannya untuk lagu yang masih ada, kepada aplikasi atau sambungan yang tidak dipercayainya. Kalimat, status, dan jawaban lain yang tidak dikenali menghentikan antrean dengan pesan "Lagu tidak bisa diputar", begitu juga lagu tanpa alamat audio.
- **Lanjut otomatis setelah jaringan putus (tahap 4).**
  - Aturannya di `NetworkResume` (`:core`, dites di JVM). Yang berlaku hanya kegagalan jaringan, yaitu alasan provider `NETWORK` atau kode error IO jaringan/timeout ExoPlayer. Lagu yang ditolak (HTTP 403) dicoba satu kali di sambungan lain. Verifikasi bot, perlu login, dan lagu tidak tersedia tidak pernah dicoba ulang.
  - Hanya jika `playWhenReady` masih true. Jeda dari pengguna, audio focus, atau headset membatalkannya.
  - Hanya dalam 10 menit sejak kegagalan pertama; kegagalan berulang tidak memperpanjang batas itu.
  - `OnlineSignal` mendengarkan `registerDefaultNetworkCallback`. Saat ada sambungan baru yang `VALIDATED`, service memanggil `prepare()`. Setelah jaringan putus, service juga melihat lagi sendiri dengan jeda 4 sampai 60 detik.
  - Selama menunggu, session extra `myoon.auto_resume` membuat kartu error menampilkan "Lagu akan dilanjutkan otomatis saat kembali online".
  - Batasan: jika proses dimatikan sistem selama menunggu, tidak ada yang dilanjutkan.
- **R8 (release).** Rhino dipertahankan utuh, dalam versi 1.9.3 yang dipaksa lewat `strictly` (NewPipe Extractor meminta 1.8.1). Pola `timeago` NewPipe dan field pesan protobuf-lite juga dipertahankan (`app/proguard-rules.pro`).
- **Tanda tangan rilis.** `app/build.gradle.kts` membaca `keystore.properties` di root proyek (diabaikan Git; contoh tanpa rahasia ada di `keystore.properties.example`). Bisa juga menunjuk file lain dengan `-Pmyoon.signingProperties=<path>`, misalnya untuk build uji dengan kunci debug SDK. Jika file tidak ada atau `storeFile`, `keyAlias`, atau `storePassword` kosong, task `checkReleaseSigning` menghentikan build release dengan pesan jelas. Build tidak pernah diam-diam memakai kunci debug. Nilai di file itu tidak pernah dicetak ke log. Keystore PKCS12 memakai satu password, jadi `keyPassword` boleh dikosongkan.

### Suara dan musik di perangkat (2026-12-20)

- `SoundFx` mengatur normalisasi volume untuk pemutar utama dan ekor crossfade. Lagu dikecilkan lewat volume pemutar dan dikuatkan maksimal +6 dB lewat `LoudnessEnhancer`. Level fade dikalikan dengan gain lagu.
- Equalizer 10 pita dan penguat bass berjalan lewat `ToneProcessor` di jalur PCM 16-bit, satu processor per pemutar. `SoundChain` menangani preamp dan pembatas puncak. Saat efek mati dan transisinya selesai, byte audio disalin utuh. Jalur offload dan float tidak memakai efek ini. Equalizer sistem HP tetap bisa ikut memengaruhi suara. Setelan Kustom dari pita perangkat lama dipindahkan ke kurva baru di Room, dengan nilai lama tetap tersimpan untuk versi aplikasi sebelumnya.
- Percobaan buffer Equalizer (1.3). Saat halaman Equalizer terbuka dan aktivitasnya terlihat, `QuickOutput` meminta buffer PCM 120 ms jika ukuran awalnya lebih besar. Ukuran awal diminta kembali pada penulisan audio berikutnya setelah halaman ditutup atau aktivitas berhenti. `AudioTrack` menentukan ukuran yang diterapkan. Pemutar utama mencatat kejadian underrun ke `MyoonSound` dengan durasi buffer dari Media3.
- Loudness lagu dibaca resolver dari `playerConfig.audioConfig.loudnessDb` pada respons pemutar yang sudah diambil NewPipe (field `playerResponse`, dijaga aturan R8). Lagu tanpa data tidak diubah.
- **Bentuk suara dan bas (1.2 E).** `SoundPrints` membungkus `AudioSink` pemutar utama dan pemutar ekor crossfade, lalu membaca PCM yang lewat tanpa mengubahnya. Tidak perlu izin mikrofon, dan tidak ada yang dikirim ke mana pun.
  - `PcmEar` (`:core`) menghitung keras suara dan bas (di bawah 120 Hz) per 20 ms.
  - `SoundPrint` menyimpan satu angka per setengah detik, bukan suaranya. `SoundShape` mengubahnya jadi bentuk seek bar dengan skala tersendiri untuk tiap lagu.
  - `BeatTrack` mencocokkan bas dengan posisi yang sedang terdengar, karena suara ditulis ke buffer lebih dulu. Hanya pemutar utama yang menggerakkan cahaya.
  - Gelombang Pemutar: `Bands` membagi suara jadi 6 pita per 20 ms, hanya kalau layar memintanya dalam satu detik terakhir, jadi tidak ada hitungan tambahan saat Pemutar tertutup atau layar mati. `SoundWave` (`:core`) menghaluskannya, dan `WavePen` menggambarnya sebagai satu mesh berwarna tanpa blur.
  - Beban Pemutar terbuka (alpha12): hampir semuanya datang dari menggambar ulang layar 60 kali per detik. Karena itu sampul yang terpotong lengkung disimpan sebagai satu lapisan jadi, menu dan dock tidak digambar selama tertutup penuh (`notDrawnWhile`), dan cahaya latar bergerak di setiap frame kedua (`nextGlowFrame`). Gelombang tetap 60: dengan semuanya di 30, HP melambat dan gerakan jari jadi tersendat.
  - Semua itu berjalan di thread pemutaran, jadi tidak boleh menunggu atau mengalokasi memori per buffer. `BeatTrack` dibaca tanpa kunci, dan `StepQueue` menyerahkan hasil ukur ke coroutine yang menggambar serta menyimpannya. Tes mengukur alokasinya.
  - Hasilnya disimpan di tabel `sound_prints` (2.000 lagu terakhir, sekitar setengah kilobyte per lagu). Tabel ini ikut kosong saat riwayat putar dihapus, dan tidak masuk "Cadangkan data".
- Lagu di perangkat memakai ID `local:<id MediaStore>` dan diputar langsung dari content URI. `RoutingProvider` tidak pernah meneruskan ID lokal ke katalog. `Mixer` dan `AutoPickFilter` tidak memakai lagu lokal untuk Auto-DJ, artis favorit, atau seed rekomendasi.

## UI

Acuan: [design.md](design.md).

- **`ui/theme`:** token `MyoonColors`, `Space`, `Radius`, dan `MyoonType`. Figtree, ukuran dalam sp, selalu gelap, tanpa dynamic color.
- **`ui/components`:**
  - `silverGlass`: Haze 2.3 dengan blur 28 dp, kilau, inner shadow, dan border. Solid di bawah API 31 atau saat Mode Ringan aktif.
  - `NowPlaying`: bar kecil di atas sampul lagu yang sedang diputar, digambar ulang hanya saat musik berjalan dan halamannya terlihat.
  - `FloatingDock`: `MiniPlayer` dan `NavPill` sebagai dua kapsul.
  - Seek bar (`SeekBar` di Lirik, `ArcSeekBar` di Pemutar): target 48 dp, aksi `SetProgress`, dibaca "menit dari menit".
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
- **Warna dari sampul:** `CoverAccent` (`:core`) mengambil hue dominan sampul 32×32 dan menurunkannya ke rentang redup desain (saturasi 0,25–0,55, kecerahan 0,58). Sampul abu-abu tetap silver. Warna ini dipakai untuk cahaya di atas halaman, kilau mini player, dan (dicerahkan oleh `rememberNeon`) seek bar neon Pemutar. Tombol dan navigasi tetap putih.
  - `CoverLight` memilih 2–3 warna untuk latar Pemutar dan Lirik, lalu menurunkan terangnya sampai teks paling redup punya kontras 4,6 : 1. `CoverGlow` menggambarnya sebagai gradien radial tanpa blur.
  - `SongName` (`:core`) membuat judul dan artis untuk tampilan dari judul asli, dan `Track.shown`/`QueueEntry.shown` memakainya di semua layar, widget, dan teks bagikan. Yang disimpan, dicari, dan dicocokkan ke lirik tetap judul asli.
  - `CoverCrop` mencari tulisan (goresan tipis yang kontras) di contoh 256 px dan memilih geseran serta ukuran gambar yang paling sedikit memotongnya. `HeroArtwork` memakainya untuk sampul Pemutar.
  - `LyricsPeek` menggambar baris lirik Pemutar di fase gambar; Lirik memakai daftarnya sendiri (`SyncedLines`).
  - `CoverFrame` mencari pita hitam di berkas gambar (contoh 256 px, dua sisi berhadapan, tepi lurus) dan menghitung perbesarannya. Hasilnya disimpan per alamat gambar.
- **`ui/search`:** `SearchViewModel` memilih keadaan layar dari kondisi:
  - riwayat (`LocalPrefs` di Room, maksimal 20);
  - saran (`CatalogProvider.suggestions`, debounce 250 ms);
  - memuat, hasil, kosong, atau gagal dengan alasan dari `CatalogException`.
- **Geser antrean (1.2):** selama digeser, urutannya hanya berubah di layar (`QueueDrag`). Pemutar baru diberi tahu sekali saat jari dilepas, jadi crossfade, Auto-DJ, dan penyimpanan antrean tidak dihitung ulang di setiap baris. Kalau antreannya berubah dari tempat lain di tengah geseran, geseran itu dibatalkan; lagu yang ditambah di akhir (Auto-DJ) tidak mengganggu.
- **"Urungkan" (1.2):** hanya ditawarkan selama lagunya bisa kembali persis ke tempatnya. Begitu antrean berubah selain bertambah di akhir, tawarannya hilang. Kalau yang terhapus lagu yang sedang diputar, musiknya juga kembali ke detik semula, kecuali pengguna sudah memilih lagu lain.
- **"Jangan sarankan lagi" (1.2):** aturannya satu, `NotSuggested` (`:core`), dan ditanya oleh semua yang memilih lagu sendiri: Beranda (juga dasar rekomendasinya), Auto-DJ (lagu mirip, isi ulang, dan pilihan dasar lagu), dan baris rekomendasi dari akun. Pencarian, playlist, dan Riwayat tidak menanyakannya.
  - Lagu dikenali dari ID, atau dari judul bersih (`Mixer.songKey`) dengan artis yang sama. Artis dikenali dari nama kanal yang disamakan, jadi kanal VEVO dan Topic termasuk.
  - Setelah disimpan, `PlayerViewModel.leaveOut` membuang lagunya dari antrean, tapi hanya lagu yang dimasukkan stasiun Auto-DJ sendiri dan bukan yang sedang diputar. "Urungkan" mengembalikan semuanya ke tempatnya.
- **Privasi (1.2):** tertulis di `PRIVACY.md`. `PrivacyDocumentTest` mencocokkannya dengan kode: setiap alamat `https://` di kode dan setiap izin di manifest akhir harus tertulis di sana, dan permintaan ke LRCLIB tidak boleh berisi lebih dari yang ditulis. Jadi layanan atau izin baru membuat tes gagal sampai dokumennya diperbarui.
- **Kabar versi baru (1.2):** `VersionNews` bertanya ke daftar rilis publik GitHub (`GitHubReleases`) paling sering sekali per 24 jam, saat aplikasi dibuka, ada internet, dan saklarnya di Profil → Lanjutan menyala.
  - Waktunya dicatat sebelum bertanya, jadi kegagalan juga dihitung. Pertanyaan pertama baru sehari setelah aplikasi pertama dibuka, supaya ada waktu untuk mematikannya.
  - Yang dibaca hanya nomor versi (`AppVersion`, `:core`). Tulisan di layar disusun dari angka itu, bukan dari jawaban server. Versi jadi hanya dikabari versi jadi; versi uji dikabari keduanya.
  - Baris di Profil membuka halaman rilis yang alamatnya tetap di aplikasi. Tidak ada yang diunduh atau dipasang.
  - Jawaban JSON dari LRCLIB dan GitHub dibaca lewat satu tempat, `answer()`, dengan batas ukuran dan penanganan jawaban rusak yang sama.
- **Lirik (tahap 7):** `LyricsRepository` mengambil dari LRCLIB (`/api/get`, lalu `/api/search`) lewat OkHttp, tanpa akun atau key. Yang dikirim hanya judul, artis, dan durasi. `LyricsMatch` (`:core`) baru menerima hasil kalau durasinya berselisih ≤3 detik, judulnya sama setelah dibersihkan, dan artisnya cocok. Kalau salah satu durasi tidak ada, judul harus persis sama. Versi remix, live, akustik, atau cover harus sama-sama ada di kedua sisi. Selain itu dianggap meragukan dan ditampilkan kosong. Hasil disimpan di tabel Room `lyrics` (skema 3). "Tidak ada lirik" ditanya ulang setelah 7 hari, sedangkan kegagalan jaringan tidak di-cache. Lirik hanya diminta saat Pemutar atau Lirik terbuka. Tombol Terjemahan dari desain tidak dipasang.
  - **Per kata (1.2):** `WordFile` (`:core`) membaca bagian `lyricsfile` dari jawaban LRCLIB. Bentuknya YAML sederhana, dibaca baris demi baris tanpa library; bentuk lain dianggap tidak ada. `WordTimes.fit` memutuskan apakah waktunya bisa dipercaya. Disimpan di tabel `lyrics` sebagai LRC dengan waktu per kata (`LrcParser.write`), dengan jenis `words` yang berarti "sudah dicari". `LyricsRepository.words` adalah pertanyaan tambahan itu, dan `LyricsViewModel.showWords` menahannya sampai ada layar yang menampilkan kata.
  - **Cahaya di kata:** `wordTime` bertanya ke pemutar di setiap frame hanya selama lagu berjalan dan liriknya punya waktu kata. Selain itu ia mengikuti detak posisi biasa, yang juga tiba tepat di awal setiap kata (`SongLyrics.starts`).
  - **Pilihan pengguna (1.2):** geseran waktu dan lirik yang dipilih disimpan di `lyrics_choices`, dan selalu didahulukan dari hasil pencarian. Lirik dari file `.lrc` cukup disimpan geserannya, yang berlaku selama isi filenya sama. `LyricsRepository.options` mencari ulang ke LRCLIB hanya saat daftar "Pilih lirik" dibuka, dan sekali lagi dengan judul saja kalau hasilnya kurang dari dua. Di daftar itu hasil yang meragukan boleh muncul, karena judul dan artisnya terlihat dan penggunalah yang memilih.
  - `LyricsMatch.alike` menyatukan hasil yang kata-katanya sama dan tiap barisnya berselisih paling banyak 0,5 detik.
  - Posisi lagu dibaca tepat saat baris berikutnya mulai (`PlayerViewModel.lineStarts`), bukan menunggu detak 0,5 detik.
- **Batas MediaSession:**
  - Penyebab exception tidak menyeberang session. Karena itu `PlaybackService` menaruh alasan gagal dari provider (`myoon.error_reason`) dan status timer tidur di session extras (`SessionContract`).
  - Timer diatur lewat custom command `SLEEP_TIMER`, yang hanya diterima dari paket Myōon sendiri.
  - Timer hidup di service dan memakai `elapsedRealtime`, jadi tetap jalan saat UI ditutup. Mode "akhir lagu ini" memakai `pauseAtEndOfMediaItems`.
- **Pemutar (1.2):** data dan aksinya terpisah dari susunannya, supaya tampilan lain bisa ditambah tanpa menyalin logika.
  - `PlayerScreen` mengumpulkan `PlayerUi` (keadaan, aksi, geseran, progres), cahaya latar, dan sheet.
  - `PlayerParts.kt` berisi bagian bersama: sampul, judul, kontrol, kapsul, seek bar neon, waktu, dan error, lengkap dengan label TalkBack-nya.
  - `ArcPlayer` (Busur) dan `StagePlayer` (Sorot) hanya mengatur letak bagian-bagian itu. `CoverEdge` adalah bentuk tepi sampul keduanya.
  - `ArcTrack` adalah geometri murni (sudut ke posisi lagu dan sebaliknya) untuk busur maupun lingkaran penuh. `ArcSeekBar` menerima `ArcTrack` apa pun dan mengurus sentuhan serta TalkBack; gambarnya `neonLine` atau `rays`.
  - Pilihannya `PlayerLook`, disimpan sebagai satu baris di tabel pengaturan (`player_look`). Kata yang tidak dikenal berarti Busur.
  - `Beams` menghitung panjang dan terang tiap sinar (angka saja, dites di laptop), lalu digambar sebagai satu mesh per frame. Android 8–9 mendapat garis pendek biasa.
  - `StageLines` menggambar baris besar di satu tempat saat menggambar, dengan cahaya kata yang sama seperti layar Lirik (`WordLight`).
  - Posisi lagu hanya dibaca saat menggambar, jadi pemutaran tidak menyusun ulang layar.
- **Lirik dari Pemutar (1.2):** Lirik dan antrean satu layar, digerakkan `PlayerMotion` kedua (0 = tiga baris di Pemutar, 1 = penuh) yang hanya dibaca saat menggambar. `pullCard` membagi satu gerakan: ke atas membuka Lirik, ke bawah menarik Pemutar. Pemutar dan Lirik memakai `screenOver`: sentuhan tidak tembus ke layar di bawahnya, dan TalkBack hanya membaca layar teratas.
- **Audio uji:** hanya di build debug. `DevFeatures` di `src/debug` dan `src/release`; asetnya di `src/debug/assets`.

## Data (tahap 4)

Room 2.8.5 (KSP) dalam satu database `myoon.db` (`MyoonDatabase`, versi 7). Skemanya diekspor ke `app/schemas/` sebagai dasar migrasi berikutnya. Semua data tinggal di perangkat (`allowBackup=false`).

| Tabel | Isi |
| --- | --- |
| `tracks` | Metadata lagu terakhir yang dilihat (judul, artis, album, durasi, sampul). Tabel lain merujuk lagu hanya lewat ID. |
| `liked_tracks` | ID lagu dan waktu disukai. |
| `playlists`, `playlist_tracks` | Playlist lokal. Satu lagu paling banyak sekali per playlist, dengan urutan `position`. Hapus playlist ikut menghapus isinya (`CASCADE`). |
| `play_history` | Satu baris per lagu: waktu terakhir diputar dan jumlah putar. Maksimal 500. |
| `search_history` | Pencarian terakhir. Kuncinya huruf kecil, jadi tanpa duplikat beda huruf besar. Maksimal 20. |
| `settings` | Mode Ringan, indeks, dan posisi antrean terakhir. |
| `saved_queue` | Urutan ID antrean terakhir. |
| `not_suggested` | Lagu dan artis dari "Jangan sarankan lagi", dengan waktu ditambahkan (versi 6). |
| `lyrics_choices` | Lirik yang dipilih pengguna untuk satu lagu dan geseran waktunya (versi 7). |

- **Repository:** `LibraryRepository` (suka, playlist, riwayat), `QueueStore` (antrean terakhir), dan `LocalPrefs` (riwayat pencarian dan Mode Ringan).
- **Migrasi data tahap 3.**
  - `LocalPrefs` menyalin isi SharedPreferences `myoon_prefs` (riwayat pencarian dan Mode Ringan) ke Room. File lama baru dikosongkan setelah salinan selesai.
  - Jika proses mati di tengah migrasi, salinan diulang dengan kunci yang sama: tidak ada entri yang hilang atau ganda, dan pencarian baru tetap paling atas.
  - Nilai awal Mode Ringan dibaca langsung dari file lama, supaya kaca tidak berkedip saat pertama kali dibuka.
- **Urutan tulis.** Penulisan `LocalPrefs` lewat satu antrean berurutan, supaya pencarian yang lebih baru tidak tertimpa yang lama. Penulisan dari service (riwayat, antrean, posisi) juga lewat satu antrean berurutan di `AppGraph.appScope` (IO), yang tetap jalan walaupun layar atau service sudah ditutup.
- **SQLite lama.** Android 8–10 belum mendukung `ON CONFLICT DO UPDATE`, jadi penambahan riwayat memakai update lalu insert dalam satu transaksi.
- **Tes.** Robolectric menjalankan Room di laptop (`app/src/test`). Tes instrumentasi di HP memeriksa riwayat dan antrean lewat service yang asli.
- **Tes tidak keluar dari laptop.** `build.gradle.kts` mengarahkan semua alamat luar ke pintu tertutup, jadi tes biasa tidak bisa bertanya ke YouTube, LRCLIB, server sampul, atau GitHub. Hanya tes jaringan (`MYOON_NETWORK_TESTS=1`) yang boleh keluar.

## Keamanan

- `android:allowBackup="false"`: tidak ada data yang ikut backup Android. Cadangan dibuat pengguna sendiri dari Profil → Lanjutan: suka, playlist, riwayat, dan daftar "Tidak disarankan" tanpa lagu dari file HP. Sesi login tidak ikut.
- Signing key, keystore, dan cookie tidak pernah masuk Git (lihat `.gitignore`).
- **Kelancaran:** posisi lagu (`PlayerViewModel.position`) terpisah dari `state` dan hanya dibaca seek bar. Cahaya sampul (`animateAppLight`) dibaca hanya saat menggambar, dan bar lagu berhenti saat tab tertutup (`LocalPageVisible`). Penanda dock (`NavPill`) digambar di `drawBehind` dari `Animatable`, bisa digeser setelah tekan lama, dan item tetap `selectable` untuk TalkBack.
- **Auto-DJ (tahap 6):** stasiun dari satu lagu dasar.
  - `AutoDj` dan `MoodRanker` di `:core`:
    - Batch awal 8 lagu terkait.
    - Lagu yang pernah masuk stasiun tidak diulang, termasuk unggahan lain dari lagu yang sama (`Mixer.songKey`).
    - Urutan lagu: artis atau kanal yang sama dengan lagu dasar, lalu gaya judul yang sama (`TitleStyle`: slowed, DJ, remix, phonk, koplo, dll.), lalu lagu lain. Satu artis paling banyak 2 lagu berturut-turut. Kalau lagu yang cocok kurang, dicari sekali dengan nama artis dan kata gayanya (bukan untuk lagu di perangkat).
    - Suasana mengurutkan lagu yang sama cocoknya, berdasarkan kata di judul dan durasi.
  - `AutoDjController` (satu untuk seluruh proses) menyimpan sesi.
  - `PlaybackService` menambah lagu saat sisa antrean kurang dari 3, sehingga tetap jalan saat layar mati. Lagu baru diambil dari lagu terkait 2 lagu terakhir stasiun ditambah lagu dasarnya.
  - "Mulai Stasiun" meminta konfirmasi bila ada antrean manual. "Ganti" membuat antrean baru tanpa lagu dari stasiun sebelumnya.
  - Pemutaran manual (`playTracks`, Lanjutkan) mengakhiri stasiun. Sesi tidak disimpan setelah proses mati; antreannya tetap kembali lewat `QueueStore`.
  - Stasiun yang masih disiapkan dan lagu dari tautan yang masih dibaca mengalah pada apa pun yang dipilih sesudahnya: lagu, lagu di antrean, kartu atau pintasan "Lanjutkan", stasiun, atau tautan lain (1.2.2). Semua pilihan dihitung di satu tempat (`AutoDjController.letGo` dan `isLastChoice`). Jawaban yang datang terlambat dibuang, dan stasiun itu tidak bertanya lagi ke YouTube.
  - Saat stasiun aktif, tombol utama menjadi Jeda/Putar, supaya tidak ada tombol yang mengulang hal yang sama dengan "Ganti".

## Keamanan (audit 2026-12-25 dan 2026-12-26)

- **Halaman login:** data WebView dihapus sebelum halaman dibuka, saat ditutup, ditolak, atau selesai, dan saat aplikasi dibuka lagi kalau proses mati di tengah login (`WebLoginData`). Yang dibuka hanya situs yang dilewati login (`isGoogleHost`: daftar tetap, ditambah `accounts.google` di negara yang didaftar Google sendiri). Formulir diperiksa sebelum dikirim. Kalau halaman pindah ke situs lain, login berhenti dengan pesan yang menyebut situsnya, dan datanya dihapus. Akun kantor atau sekolah dengan halaman login sendiri karena itu tidak bisa dipakai. Alamat ditampilkan, dan layar ditandai `FLAG_SECURE`.
- **Keluar akun** menghapus sesi di HP. Sesi di Google dicabut pengguna sendiri dari akun Google; dialog keluar menjelaskannya.
- **File cadangan dianggap tidak tepercaya:** dibaca sepotong demi sepotong dengan batas ukuran, jumlah, dan kedalaman. ID lagu diperiksa, angka dan teks dibatasi (`Limits`), dan sampul hanya dari server gambar katalog atau MediaStore. Koleksi baru berubah setelah seluruh file diterima, dalam satu transaksi. Riwayat dari file hanya mengisi tempat yang kosong.
- **Database:** `Repair` membenahi satu kali, saat database dibuka, data tidak masuk akal yang tersimpan oleh versi lama. Total durasi dihitung dengan batas, jadi tidak bisa meluap.
- **Data lagu dari mana pun** (katalog, cadangan, tag file audio di HP) dipotong ke `Limits` saat disimpan (`Track.toEntity`), karena satu baris yang terlalu besar membuat seluruh daftarnya tidak terbaca.
- **Pemutar:** `KnownApps` menentukan siapa yang boleh terhubung: Myōon sendiri, sistem, aplikasi dengan izin kontrol media, aplikasi yang diberi akses notifikasi oleh pengguna, dan Android Auto. Mereka bisa menekan tombol tetapi tidak menambah lagu, dan timer tidur hanya milik Myōon. Yang lain ditolak. Di bawah Android 13 pemeriksaan yang sama dilakukan sebelum isi pesan dibaca (`Door`). Jalur aplikasi media lama juga melewati pemeriksaan ini, karena service-nya `MediaLibraryService`. Tombol media dan perintah mulai hanya diterima dari alamat sesi ini (`SessionId`, acak per pemasangan) atau dari aplikasi yang dikenal.
  - Pengecualian: di Android 10 dan 11, setelah HP dinyalakan ulang dan sebelum ada lagu yang berputar, sistem hanya mengenal nama service. Tombol "putar" tanpa alamat diterima dalam keadaan itu saja.
  - Batas yang tidak bisa ditutup Myōon: Android tidak memeriksa aplikasi yang mengaku sebagai sistem saat mengirim tombol media, dan meneruskan tombol dari aplikasi apa pun selagi Myōon tertutup. Aplikasi seperti itu bisa menekan putar, jeda, atau lewati, tetapi tidak bisa membaca antrean, menambah lagu, atau memakai timer.
- **Jawaban server** dibaca dengan batas ukuran, dan jawaban yang tidak bisa dibaca menjadi kegagalan biasa. Lirik yang terlalu panjang dianggap tidak ada, juga yang baru menjadi panjang saat diurai.
- **Log** hanya memuat jenis error (`Throwable.kind()`, juga untuk Media3 lewat `QuietMediaLog`), tanpa judul, ID lagu, nama file, atau alamat. Laporan crash buatan Android sendiri tetap memuat pesan error-nya.
- **Jaringan:** cleartext dimatikan secara eksplisit, termasuk untuk Android 8.
- **Dependensi:** `gradle/verification-metadata.xml` memuat SHA-256 tiap artefak. Checksum dicatat dari unduhan pertama, jadi menjaga dari perubahan sesudahnya. Setelah mengubah versi, jalankan ulang tugas build dan tes dengan `--write-verification-metadata sha256`, tambahkan `aapt2` untuk Windows dan macOS, lalu periksa diff-nya.

## Pintu masuk dari luar aplikasi (1.2 C)

- `MainActivity` hanya membaca aksi, alamat, dan teks dari intent (`OutsideIntent`), dan hasil pencarian suara dibaca sebagai teks saja; isi lain tidak dibuka. `AppRequest` menerjemahkannya (pintasan, widget, `VIEW`, `SEND`) menjadi satu permintaan; `MainActivity` (`singleTask`) meneruskannya ke `MyoonAppUi`. Isi link diperiksa `MusicLink` di `:core`: hanya host YouTube, ID video 11 karakter, dan ID daftar yang sah.
- `PlaybackService` adalah `MediaLibraryService` tanpa katalog yang bisa dijelajahi. Alasannya hanya supaya panel media sistem bisa menawarkan lagu terakhir setelah HP dinyalakan ulang (`onPlaybackResumption`, isinya dari `QueueStore`).
- `PlayButtonReceiver` (tidak diekspor; tombol sistem tetap sampai) memulai service dari tombol putar saat aplikasi tertutup, hanya kalau ada lagu untuk dilanjutkan; tanpa itu Android menghentikan aplikasi karena service tidak segera memutar.
- `NowPlaying` menyimpan lagu terakhir beserta ID-nya di SharedPreferences, supaya widget dan receiver bisa membacanya tanpa service maupun database. Lagu itu tetap ada setelah antrean dikosongkan. Kalau belum ada, diambil dari antrean tersimpan, lalu dari riwayat. Menghapus riwayat juga melupakannya, kecuali masih ada antrean.
- Tombol putar di widget selalu punya sesuatu untuk diputar: `onPlaybackResumption` memakai antrean tersimpan, atau lagu di widget kalau antreannya kosong.
- **Widget** digambar sebagai gambar jadi. `WidgetPlan` menghitung bentuk, posisi, dan ukuran huruf dari ukuran widget; `WidgetArt` menggambar sampul, cahaya, dan garisnya; `WidgetViews` menaruh teks dan tombol di atasnya (`RemoteViews`). Warna, pita hitam, dan potongan sampul dihitung oleh kode `:core` yang sama dengan Pemutar.
- `NowPlayingWidget.draw` hanya berjalan saat lagu, status putar, atau ukuran widget berubah, tanpa pembaruan berkala. Gambar lagu yang sama disimpan, jadi putar dan jeda tidak menggambar ulang. Kalau sampulnya lambat dimuat, judulnya tampil dulu. Ukuran gambar dibatasi di bawah batas Android (1,5 kali luas layar).
