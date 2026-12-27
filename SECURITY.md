# Keamanan

Keamanan pengguna adalah syarat wajib di Myōon. Rilis ditahan selama ada celah serius yang diketahui. Tidak ada aplikasi yang bebas celah, jadi laporanmu sangat membantu.

## Melaporkan celah

Jangan buka issue publik. Pakai [**Security → Report a vulnerability**](https://github.com/lumierexx/myoon/security/advisories/new) di halaman GitHub proyek ini; hanya pengelola proyek yang bisa membacanya. Tulis versi aplikasi, versi Android, langkah untuk mengulanginya, dan dampaknya. Jangan sertakan cookie, password, atau data akun, milik siapa pun.

Proyek ini dikerjakan di waktu luang. Laporan dibaca secepatnya, tetapi tidak ada janji waktu perbaikan.

## Versi yang didukung

Hanya rilis terbaru di halaman [Releases](https://github.com/lumierexx/myoon/releases) yang mendapat perbaikan keamanan, termasuk selama rilisnya masih beta. Mulai 1.2, aplikasi memberi kabar kalau ada versi baru.

## Yang dilakukan aplikasi

- Izin: internet, status jaringan, pemutaran di latar belakang, dan notifikasi. Izin audio (di Android 12 ke bawah: penyimpanan) hanya diminta saat bagian "Di perangkat" dibuka.
- Semua koneksi memakai HTTPS.
- Login opsional terjadi di halaman asli Google. Hanya situs yang dibutuhkan untuk masuk yang dibuka, dan data halamannya dihapus sesudahnya. Myōon tidak membaca atau menyimpan password.
- Cookie login disimpan terenkripsi (AES-256-GCM, kunci di Android Keystore), tidak ikut cadangan, dan hanya dikirim ke `music.youtube.com`.
- Isi file cadangan, link, teks yang dibagikan, dan jawaban server diperiksa dan dibatasi sebelum dipakai.
- Pemutar hanya bisa dikontrol oleh sistem, Bluetooth, Android Auto, dan aplikasi yang kamu beri akses notifikasi. Aplikasi itu tidak bisa mengubah antrean.
- Log tidak memuat judul, ID lagu, alamat, atau cookie.
- Kabar versi baru hanya membaca nomor versi dari GitHub, paling sering sekali sehari. Tidak ada yang diunduh atau dipasang.
- Yang keluar dari HP dan yang disimpan di dalamnya tertulis di [PRIVACY.md](PRIVACY.md).
- Versi library dikunci dan diperiksa dengan SHA-256.

## Batasnya

- HP yang di-root, sistem yang sudah disusupi, atau orang yang memegang HP dalam keadaan terbuka berada di luar perlindungan ini.
- Katalog dan streaming memakai akses tidak resmi ke YouTube Music.
- Tombol media (putar, jeda, lewati) diteruskan oleh Android, dan asalnya tidak selalu bisa diperiksa Myōon. Tombol itu tidak bisa membaca antrean atau menambah lagu.
- File dari "Cadangkan data" tidak dienkripsi. Simpan di tempat yang kamu percaya.
- Keluar dari akun menghapus data login di HP. Sesi di sisi Google dicabut lewat Akun Google → Keamanan → Perangkat Anda.
