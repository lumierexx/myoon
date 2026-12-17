# Myōon

Myōon adalah klien streaming musik Android **tidak resmi** yang open source, untuk katalog YouTube Music. Myōon tanpa iklan, tidak mewajibkan Premium, tetap memutar musik saat layar mati, dan tidak memerlukan server sendiri.

> [!WARNING]
> **Disclaimer.** Myōon adalah aplikasi pihak ketiga yang **tidak resmi** dan **tidak berafiliasi, didukung, atau disponsori** oleh YouTube, Google, atau pemegang hak musik mana pun. Myōon mengambil katalog dan stream langsung dari perangkat tanpa API resmi. Penggunaannya **bisa melanggar Ketentuan Layanan YouTube**. Jika kamu login, akunmu bisa dibatasi oleh Google. Gunakan dengan risiko sendiri. YouTube dan YouTube Music adalah merek dagang Google LLC dan disebut di sini hanya untuk menjelaskan sumber katalog.

## Status

Versi 1.0.0: cari dan putar lagu, antrean, playlist dan lagu disukai di HP, riwayat, Auto-DJ, lirik dari LRCLIB, cadangkan/pulihkan data, dan impor playlist dari link. Login untuk sinkronisasi playlist direncanakan di 1.1. Lihat [roadmap](docs/roadmap.md) dan [progres](docs/progress.md).

## Prinsip

- Tanpa DRM bypass, pembuatan PoToken, atau fitur unduh.
- Jika YouTube meminta login atau verifikasi bot, Myōon menampilkan error dan tidak mencari jalan memutar.
- Login bersifat opsional dan hanya dipakai untuk sinkronisasi pustaka. Pencarian dan pemutaran tidak memakai akun.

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
