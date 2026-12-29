<p align="right"><a href="README.md">English</a> · <b>Bahasa Indonesia</b></p>

<h1 align="center">Myōon</h1>

<p align="center">
  <b>Klien YouTube Music untuk Android dengan pemutar yang bergerak ikut musikmu.</b><br>
  Lirik per kata, tanpa iklan, tanpa pelacak.
</p>

<p align="center">
  <a href="https://github.com/lumierexx/myoon/releases"><img src="https://img.shields.io/badge/Download-APK-c0c0c0?style=for-the-badge&amp;logo=android&amp;logoColor=white" alt="Download APK"></a>
</p>

<p align="center">
  <img src="docs/gambar/pemutar.webp" width="640" alt="Pemutar Busur dan Sorot berdampingan: cahayanya naik mengikuti ketukan, lirik menyala per kata, dan titik posisi digeser sekali">
</p>

| Beranda | Pemutar "Busur" | Pemutar "Sorot" | Antrean |
| :---: | :---: | :---: | :---: |
| ![Beranda dengan rekomendasi dan lagu yang baru diputar](docs/gambar/beranda.webp) | ![Pemutar Busur: sampul melengkung dengan garis cahaya sebagai seek bar](docs/gambar/busur.webp) | ![Pemutar Sorot: sampul miring, garis sinar, dan satu baris lirik besar](docs/gambar/sorot.webp) | ![Antrean dengan lagu yang sedang diputar dan lagu berikutnya](docs/gambar/antrean.webp) |

<sub>Animasi dan gambarnya berasal dari tampilan asli aplikasi yang digambar di komputer, dengan lagu, lirik, dan sampul contoh buatan proyek ini.</sub>

Myōon bersifat open source, tidak mewajibkan Premium atau akun, tetap memutar musik saat layar mati, dan tidak memerlukan server sendiri.

## Pasang

1. Unduh file APK dari [Releases](https://github.com/lumierexx/myoon/releases). Rilis saat ini masih beta (pre-release).
2. Izinkan "Instal aplikasi tidak dikenal" untuk browser atau file manager yang kamu pakai.
3. Buka APK-nya lalu pasang. Kalau Play Protect memberi peringatan, itu karena aplikasinya tidak berasal dari Play Store.

**Lewat [Obtainium](https://github.com/ImranR98/Obtainium):** tambahkan `https://github.com/lumierexx/myoon`, lalu nyalakan "Include prereleases".

**Memperbarui:** pasang langsung di atas versi lama. Jangan hapus Myōon dulu, karena itu menghapus datamu. Supaya aman, buat cadangan sebelumnya: di 1.2, Profil → Lanjutan → Cadangkan data; di versi sebelumnya langsung di Profil.

**Cek keaslian:** bandingkan SHA256 file yang kamu unduh dengan isi `SHA256SUMS` di halaman Release.

```sh
sha256sum myoon-1.2.1-beta.apk
```

Di Windows: `certutil -hashfile myoon-1.2.1-beta.apk SHA256`.

## Fitur

**Mendengarkan**

- Cari lagu, album, artis, dan playlist, lalu buka halamannya.
- Dua tampilan Pemutar, "Busur" dan "Sorot". Cahayanya bergerak ikut musik, dan warna seluruh aplikasi mengikuti sampul lagu.
- Lirik tersinkron dari LRCLIB atau file `.lrc`, menyala per kata kalau datanya ada. Waktunya bisa digeser, dan lirik yang salah bisa diganti.
- Auto-DJ yang mengikuti artis dan gaya lagu dasar. "Jangan sarankan lagi" untuk lagu atau artis yang tidak cocok.
- Crossfade antarlagu, normalisasi volume, dan equalizer dengan preset.

**Koleksi**

- Playlist, lagu disukai, riwayat, dan antrean yang bisa digeser dan disimpan jadi playlist. Lagu yang terhapus bisa diurungkan.
- Musik di perangkat: putar file audio yang sudah ada di HP.
- Login YouTube Music opsional untuk playlist dan lagu disukai di akunmu, dan Recap.
- Cadangkan dan pulihkan data, dan impor playlist dari link.

**Di HP**

- Widget layar utama, pintasan ikon, dan buka link YouTube Music.
- Hemat data untuk data seluler, dan Mode ringan untuk HP yang lambat.
- Kabar kalau ada versi baru, tanpa mengunduh apa pun sendiri.

Butuh Android 8.0 atau lebih baru; diuji di Android 16. Lihat [roadmap](docs/roadmap.md) dan [progres](docs/progress.md).

## Prinsip

- Tanpa DRM bypass, pembuatan PoToken, atau fitur unduh.
- Jika YouTube meminta login atau verifikasi bot, Myōon menampilkan error dan tidak mencari jalan memutar.
- Login bersifat opsional dan hanya dipakai untuk sinkronisasi pustaka. Pencarian dan pemutaran tidak memakai akun.

## Terinspirasi dari

Banyak ide di Myōon bukan ide asli kami. Kami belajar dari proyek lain, lalu membuatnya ulang dengan cara sendiri:

| Dari | Yang menginspirasi |
| --- | --- |
| [Mochy Music](https://github.com/realidkroo/Mochy-Music) | Tampilan "Sorot" (sampul miring, garis sinar, dan lirik besar per kata), geser antrean dan "Urungkan", "Jangan sarankan lagi", Hemat data, memperbaiki lirik, dan kabar versi baru |
| [Axtra](https://axtramp.app/en) | Penjelasan privasi berbentuk tabel, lengkap dengan cara mematikannya |
| Liquid Glass dari Apple | Gaya kaca di dock dan mini player |
| Beberapa aplikasi musik lain | Fitur dan alur dasar sejak awal proyek |

Tidak ada kode, ikon, atau gambar dari aplikasi di atas yang dipakai di Myōon. Kalau ada ide yang belum disebut asalnya, beri tahu lewat Issues.

Myōon juga berdiri di atas kerja [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), [LRCLIB](https://lrclib.net), [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass), [Haze](https://github.com/chrisbanes/haze), dan pustaka lain yang tercatat di [NOTICE](NOTICE). Terima kasih.

## Privasi

Tanpa server, iklan, pelacak, atau pelapor crash. Apa saja yang dikirim, ke mana, dan cara mematikannya ada di [PRIVACY.md](PRIVACY.md). Untuk melaporkan celah keamanan, lihat [SECURITY.md](SECURITY.md).

## Build

Kebutuhan: JDK 21 dan Android SDK dengan platform 37.2.

```sh
./gradlew :core:test :provider-youtube:test :app:testDebugUnitTest
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

APK rilis ditandatangani memakai kunci di luar repositori. Salin `keystore.properties.example` menjadi `keystore.properties` (diabaikan Git), isi path kunci, alias, dan password, lalu jalankan:

```sh
./gradlew :app:assembleRelease
```

## Kode sumber (Corresponding Source)

Setiap APK Myōon yang dibagikan disertai kode sumber lengkap untuk versi yang sama: isi repositori ini pada tag rilisnya (misalnya `v1.0.0`), termasuk skrip build Gradle. Dependensi diambil dari Maven Central, Google Maven, dan JitPack dengan versi yang dikunci di `gradle/libs.versions.toml`.

## Lisensi

Copyright © 2026 kontributor Myōon.

Program ini adalah perangkat lunak bebas. Kamu boleh mendistribusikan ulang dan/atau memodifikasinya di bawah ketentuan GNU General Public License yang diterbitkan Free Software Foundation, versi 3 atau (sesuai pilihanmu) versi yang lebih baru. Lihat [LICENSE](LICENSE). Atribusi pihak ketiga ada di [NOTICE](NOTICE).

`SPDX-License-Identifier: GPL-3.0-or-later`

## Catatan

Myōon adalah proyek independen dan tidak berafiliasi dengan YouTube atau Google. Login bersifat opsional; akun yang dipakai untuk login bisa dibatasi oleh Google. YouTube Music adalah merek dagang Google LLC.
