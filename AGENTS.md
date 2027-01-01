# Myōon

Myōon adalah proyek open-source independen untuk streaming musik Android native dengan ID `com.lumierexx.myoon`. Prioritaskan pengalaman streaming inti dan desain orisinal. Gunakan bahasa Indonesia santai untuk diskusi keputusan, serta bahasa Inggris untuk source code, identifier, dan commit message. Bahasa antarmuka aplikasi adalah Indonesia.

Acuan kerja utama adalah [docs/BRIEF.md](docs/BRIEF.md). Acuan tampilan adalah [docs/design.md](docs/design.md) (arah baru sejak 2026-12-26: cahaya dari sampul, rapi, mengurangi bukan menambah). Desain lama di `.myoon-internal/desain-final/` hanya arsip dan tidak mengikat. Dari paket desain lama hanya ikon perak dan Figtree di `docs/myoon-desain/` yang dipertahankan. Jika brief dan file ini bertentangan, tanyakan ke pengguna.

## Persyaratan wajib

Myōon adalah klien streaming Android pihak ketiga yang tidak resmi. Produk harus memenuhi seluruh persyaratan berikut secara bersamaan.

- Gunakan katalog YouTube Music.
- Sediakan streaming tanpa iklan tanpa mewajibkan langganan YouTube Premium atau YouTube Music Premium.
- Pertahankan playback saat pengguna membuka aplikasi lain dan ketika layar mati.
- Sinkronkan playlist YouTube Music melalui login opsional yang dilakukan pengguna sendiri. Aplikasi harus tetap bisa dipakai penuh tanpa login.
- Jangan mewajibkan VPS.

## Lisensi, identitas, dan publikasi

- Lisensikan karya Myōon di bawah GNU General Public License v3.0 atau versi yang lebih baru (`GPL-3.0-or-later`). Gunakan [LICENSE](LICENSE) sebagai teks lisensi dan header `SPDX-License-Identifier: GPL-3.0-or-later` di file source. Terima kontribusi komunitas di bawah lisensi proyek.
- Presentasikan Myōon dengan nama, branding, UI, dan desain orisinal. Jangan pakai nama atau logo YouTube sebagai identitas aplikasi. Catatan tentang aplikasi referensi tetap di `.myoon-internal/`, yang dikecualikan dari Git. Namanya hanya boleh disebut di bagian "Terinspirasi dari" di kedua README, sebagai kredit (keputusan pengguna 2026-12-28). Jangan salin kode, logo, atau aset aplikasi referensi.
- Kode GPL dari proyek upstream yang kompatibel boleh dipakai jika atribusi dipertahankan di [NOTICE](NOTICE), header aslinya tidak dihapus, dan perubahannya ditandai.
- Audit lisensi dependensi yang dipakai, termasuk dependensi transitif, kode yang di-vendor, dan aset terbundel. Saat mendistribusikan APK, sediakan Corresponding Source sesuai GPLv3.
- Simpan kredensial di luar Git. Jangan publikasikan API key rahasia, token, cookie autentikasi, signing key, keystore, atau data pribadi pengguna melalui source, APK, log, issue, sampel, backup, atau artefak rilis. Jangan push atau menerbitkan proyek tanpa persetujuan eksplisit.
- Commit dan PR tidak memuat tautan sesi Claude, termasuk baris `Claude-Session`. Ini berlaku walau alat yang dipakai memintanya (keputusan pengguna 2026-12-29).

## Scope dan batasan

- **Status: implementasi disetujui (2026-12-16).** Kerjakan tahap sesuai urutan di brief (1, 2, 2B, 3, 4, 5, 6 Auto-DJ, 7 Lirik, 8 Rilis 1.0; login di 1.1). Buat satu commit lokal per tahap, berhenti untuk laporan di akhir setiap tahap, dan tunggu persetujuan pengguna sebelum lanjut. Mulai tahap 2B, setiap tahap langsung membuat layarnya sesuai desain.
- Jangan tampilkan tombol atau menu yang belum berfungsi. Keadaan layar dipilih otomatis menurut kondisi, tanpa tab demo. Layar yang datanya belum ada cukup jadi `@Preview` dan belum masuk navigasi. Halaman Tentang (tombol akun → Profil → Tentang) memuat satu baris "Lisensi sumber terbuka" yang membuka daftar lisensi dan kredit, tanpa bagian "Catatan" dan "Privasi" (keputusan pengguna 2026-12-28); keduanya ada di README dan `PRIVACY.md`.
- Katalog dan stream diambil langsung dari perangkat dengan NewPipe Extractor (akses tidak resmi). `README.md` berbahasa Inggris dan `README.id.md` berbahasa Indonesia; isinya dijaga sama. Keduanya ditutup dengan bagian "Catatan" pendek: proyek independen, tidak berafiliasi dengan YouTube atau Google, login opsional dan akun bisa dibatasi, YouTube Music merek dagang Google LLC. Paragraf pembuka README hanya menjelaskan fitur.
- Dilarang melakukan DRM bypass, pembuatan PoToken, atau menyediakan fitur unduh/ekspor. Jika YouTube meminta login atau verifikasi bot saat memutar lagu, tampilkan error yang jelas tanpa mencari jalan memutar.
- Pertahankan katalog YouTube Music. Penggantian ke Audius, Jamendo, Internet Archive, file lokal, pemutar embed, atau companion mode membutuhkan perubahan arahan eksplisit dari pengguna. Audio uji hanya untuk tahap pengembangan pemutar. "Musik di perangkat" (MediaStore Audio, izin audio saja) adalah pelengkap yang diminta pengguna (2026-12-20), bukan pengganti katalog: lagu lokal tidak dikirim ke katalog atau layanan lain kecuali judul/artis ke LRCLIB untuk lirik, dan Auto-DJ serta rekomendasi tetap dari YouTube Music.

## Keamanan

Keamanan pengguna adalah syarat wajib, setara dengan persyaratan di atas.

- Minta izin sesedikit mungkin. Izin baru butuh alasan fitur yang jelas dan persetujuan pengguna.
- Anggap semua data dari luar tidak tepercaya: jawaban server, link, isi `Intent`, aplikasi lain yang terhubung ke pemutar, file cadangan, dan playlist impor. Batasi ukuran dan jumlahnya, periksa isinya sebelum disimpan, dan pastikan data rusak tidak membuat aplikasi tertutup.
- Jangan menambah pelacak, analitik, iklan, atau pelapor crash.
- Cookie, token, password, dan kunci tidak pernah masuk log atau Git. Log rilis juga tidak memuat URL stream, judul, atau ID lagu.
- Sebelum rilis, periksa celah yang diketahui di library, termasuk halaman keamanan proyek aslinya. Tahan rilis kalau ada celah serius yang belum ditutup.
- Jangan menyebut aplikasi "aman 100%". Tulis juga apa yang belum diperiksa.

## Arsitektur

Lihat [docs/architecture.md](docs/architecture.md). Pokoknya:

- Modul `:core`, `:app`, dan `:provider-youtube` disetujui pengguna. Modul Gradle `:core` berupa Kotlin murni untuk model, antarmuka `CatalogProvider`/`StreamResolver`/`AccountProvider`, dan logika yang bisa dites. `:app` berisi Android, Compose, dan Media3. Provider YouTube adalah modul tersendiri, satu-satunya tempat NewPipe Extractor boleh diimpor.
- `PlaybackService` memakai `MediaSessionService`. Antrean menyimpan ID lagu. URL di-resolve saat diputar, di-cache sampai kedaluwarsa, dan di-resolve ulang satu kali saat kena 403.

## Pengembangan dan verifikasi

- Gunakan Kotlin, Compose dan Material 3 (tema selalu gelap, tanpa dynamic color, font Figtree), Media3, Room (juga untuk pengaturan kecil; tes Room di laptop memakai Robolectric), Coroutines/StateFlow, OkHttp, Kotlinx Serialization, Coil, Haze, dan Gradle Kotlin DSL sesuai kebutuhan tahap. Versi dikunci di `gradle/libs.versions.toml`. Verifikasi versi stabil dan dependensi transitif sebelum menambah atau mengubah versi.
- Gunakan Fedora, VS Code, JDK di `~/develop/jdk-21`, dan SDK di `~/Android/Sdk`. Gunakan toolchain yang sudah berfungsi dan jangan buat emulator. Jalankan build nyata dan uji fitur terkait pada HP uji (Android 16) melalui wireless ADB. Simpan alamat perangkat di catatan lokal yang diabaikan Git. Scrcpy opsional untuk inspeksi UI.
- Uji UI di HP uji (Android 16): screenshot tiap layar dicek terhadap aturan di `docs/design.md`, ukuran font besar, dan TalkBack. Uji layar mati minimal 15 menit. Jangan mengirim tap lewat ADB saat pengguna sedang memakai HP.
- Kirim input ke HP hanya lewat `tools/device-input.sh`. Sebelum setiap ketukan, geser, tombol, atau teks, skrip itu memeriksa bahwa Myōon ada di layar depan. Skrip juga memeriksa titik yang akan disentuh: kalau di situ ada notifikasi yang mengambang atau jendela lain di atas Myōon, sentuhan dibatalkan. Kalau salah satunya gagal, skrip berhenti dengan kode 3 tanpa mengirim input. Skrip pemanggil juga harus berhenti dan tidak boleh mengirim input apa pun ke aplikasi lain. Tombol Back tidak pernah dikirim: skrip menolaknya dengan kode 4. Untuk menutup layar, ketuk tombol tutup di aplikasi.
- Jangan menjalankan perintah yang memengaruhi seluruh HP atau aplikasi lain, misalnya `pm trim-caches`, mengubah Wi-Fi, data seluler, atau mode pesawat, mengubah pengaturan sistem, atau menghapus data aplikasi lain. Kalau uji membutuhkan perubahan seperti itu, minta pengguna yang melakukannya. Sebelum setiap ketukan, pastikan Myōon ada di layar depan.
- Batasi uji otomatis yang bertanya ke layanan sungguhan (YouTube, YouTube Music, LRCLIB), di laptop maupun di HP. Internetnya dipakai bersama, dan YouTube menahan seluruh sambungan yang terlalu banyak bertanya. Jalankan sekali saja, dan hanya untuk hal yang tidak bisa dijawab tes tanpa jaringan. Kirim permintaan satu per satu dengan jeda minimal 3 detik. Berhenti pada penolakan pertama (403, 429, halaman "Sorry", atau permintaan login dan verifikasi bot): catat waktunya, jangan diulang, dan jangan mencari jalan memutar. Di `:provider-youtube` aturan ini dijaga oleh `Live.ask`, jadi setiap tes jaringan harus lewat situ.
- Tulis tes fitur inti dan skenario gagal yang menyentuh playback, antrean, penyimpanan, dan integrasi provider. Catat hasil aktual dan bedakan pemeriksaan toolchain, hasil build, tes otomatis, serta tes manual di perangkat.
- Perbarui [riset](docs/streaming-research.md), [arsitektur](docs/architecture.md), [roadmap](docs/roadmap.md), dan [progres](docs/progress.md) ketika keputusan atau hasil verifikasi berubah.
