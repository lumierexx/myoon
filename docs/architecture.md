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
- `AccountProvider`: sesi login opsional. Aplikasi harus tetap bisa dipakai penuh dalam keadaan `SignedOut`.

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
- **Cache media (tahap 3C).** `CacheDataSource` di lapisan terluar (`MediaCache`): `SimpleCache` 512 MB dengan `LeastRecentlyUsedCacheEvictor` di `cacheDir/media`, satu instance per proses (`AppGraph`), tanpa ekspor dan tanpa tampilan file.
  - Kunci cache adalah ID lagu, bukan URL stream yang kedaluwarsa.
  - Rentang yang sudah ter-cache dibaca tanpa membuka `TrackDataSource`. Jadi tidak ada resolve dan tidak ada jaringan; lagu yang pernah diputar penuh bisa diputar lagi offline.
  - Rentang yang belum ter-cache diteruskan ke `TrackDataSource`.
- **R8 (release).** Rhino dipertahankan utuh. Pola `timeago` NewPipe dan field pesan protobuf-lite juga dipertahankan (`app/proguard-rules.pro`).

## UI (desain final, tahap 3B)

Acuan: [design.md](design.md).

- **`ui/theme`:** token `MyoonColors`, `Space`, `Radius`, dan `MyoonType`. Figtree, ukuran dalam sp, selalu gelap, tanpa dynamic color.
- **`ui/components`:**
  - `silverGlass`: Haze 2.3 dengan blur 28 dp, kilau, inner shadow, dan border. Solid di bawah API 31 atau saat Mode Ringan aktif.
  - `BackgroundWaves`: garis latar diagonal.
  - `FloatingDock`: `MiniPlayer` dan `NavPill` sebagai dua kapsul.
  - `WavySeekBar`: target 48 dp, aksi `SetProgress`.
  - Lainnya: `TrackRow` dengan sampul Coil, `StatePanel`, `SkeletonBlock`, `PlaybackErrorCard`, dan `Symbols` (49 Material Symbols sebagai `ImageVector`).
- **`ui/nav/MyoonAppUi`:**
  - Menu berisi Beranda dan Cari. Koleksi masuk di tahap 4, Auto-DJ di tahap 8.
  - Pemutar dan Tentang tampil di atas menu.
  - `LocalGlass` membawa `HazeState` dan Mode Ringan.
- **`ui/search`:** `SearchViewModel` memilih keadaan layar dari kondisi:
  - riwayat (`LocalPrefs`, SharedPreferences, maksimal 20, pindah ke Room di tahap 4);
  - saran (`CatalogProvider.suggestions`, debounce 250 ms);
  - memuat, hasil, kosong, atau gagal dengan alasan dari `CatalogException`.
- **`ui/pending`:** Koleksi, Lirik, Auto-DJ, dan Profil hanya sebagai `@Preview`. Build debug punya `DesignGalleryActivity` (tanpa ikon launcher) untuk screenshot.
- **Batas MediaSession:**
  - Penyebab exception tidak menyeberang session. Karena itu `PlaybackService` menaruh alasan gagal dari provider (`myoon.error_reason`) dan status timer tidur di session extras (`SessionContract`).
  - Timer diatur lewat custom command `SLEEP_TIMER`, yang hanya diterima dari paket Myōon sendiri.
  - Timer hidup di service dan memakai `elapsedRealtime`, jadi tetap jalan saat UI ditutup. Mode "akhir lagu ini" memakai `pauseAtEndOfMediaItems`.
- **Tombol yang disembunyikan:** like, tambah ke playlist, ⋮, dan lirik di Pemutar belum ditampilkan karena belum berfungsi. Output (API 34+), bagikan (tautan teks `music.youtube.com`), timer, dan antrean berfungsi.
- **Audio uji:** hanya di build debug. `DevFeatures` di `src/debug` dan `src/release`; asetnya di `src/debug/assets`.

## Data (tahap 4)

Room untuk lagu disukai, playlist lokal, dan riwayat. Antrean hanya berisi daftar `TrackId`.

## Keamanan

- `android:allowBackup="false"` sampai aturan backup granular dibuat di tahap 7. Cookie login tidak boleh ikut backup.
- Signing key, keystore, dan cookie tidak pernah masuk Git (lihat `.gitignore`).
