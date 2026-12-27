# Keamanan

Keamanan pengguna adalah syarat wajib di Myōon. Rilis ditahan selama ada celah serius yang diketahui. Tidak ada aplikasi yang bebas celah, jadi laporanmu sangat membantu.

## Melaporkan celah

Jangan buka issue publik. Pakai [**Security → Report a vulnerability**](https://github.com/lumierexx/myoon/security/advisories/new) di halaman GitHub proyek ini; hanya pengelola proyek yang bisa membacanya. Tulis versi aplikasi, versi Android, langkah untuk mengulanginya, dan dampaknya. Jangan sertakan cookie, password, atau data akun, milik siapa pun.

Proyek ini dikerjakan di waktu luang. Laporan dibaca secepatnya, tetapi tidak ada janji waktu perbaikan.

## Versi yang didukung

Hanya rilis terbaru yang mendapat perbaikan keamanan.

## Yang dilakukan aplikasi

- Izin: internet, status jaringan, pemutaran di latar belakang, dan notifikasi. Izin audio (di Android 12 ke bawah: penyimpanan) hanya diminta saat bagian "Di perangkat" dibuka.
- Semua koneksi memakai HTTPS.
- Login opsional terjadi di halaman asli Google. Myōon tidak membaca atau menyimpan password.
- Cookie login disimpan terenkripsi (AES-256-GCM, kunci di Android Keystore), tidak ikut cadangan, dan hanya dikirim ke `music.youtube.com`.
- Isi file cadangan dan link diperiksa sebelum dipakai.
- Versi library dikunci dan diperiksa dengan SHA-256.

## Batasnya

- HP yang di-root, sistem yang sudah disusupi, atau orang yang memegang HP dalam keadaan terbuka berada di luar perlindungan ini.
- Katalog dan streaming memakai akses tidak resmi ke YouTube Music.
- Keluar dari akun menghapus data login di HP. Sesi di sisi Google dicabut lewat Akun Google → Keamanan → Perangkat Anda.
