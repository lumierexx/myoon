# Desain Myōon

Acuan tampilan. Gambar di `layar/` berukuran 390 x 844 dp pada skala 3x.
Bagi ukuran piksel dengan 3 untuk mendapat dp. Judul lagu, artis, sampul, dan
lirik di gambar hanya contoh dan tidak boleh masuk ke aplikasi.

## Prinsip

- Hitam, abu-abu, dan silver. Warna lain hanya datang dari sampul lagu.
- Tanpa gradasi dekoratif, cahaya blur, bayangan berwarna, atau ungu.
  Satu pengecualian: pudar hitam di belakang dock supaya daftar tidak tembus.
- Kontrol yang sering dipakai ada di bagian bawah layar, dekat jempol.

## Warna

| Token | Nilai | Dipakai untuk |
| --- | --- | --- |
| background | `#0B0B0C` | Latar semua layar |
| backgroundLyrics | `#161617` | Latar layar lirik |
| surface | `#1A1A1C` | Kartu Auto-DJ |
| surfaceHigh | `#1F1F21` | Ubin suasana, tombol sekunder pemutar |
| surfaceHighest | `#242427` | Tombol akun, label "Lirik" |
| onBackground | `#F4F4F3` | Teks utama, ikon aktif |
| onBackgroundMuted | `#A8A8AB` | Artis, waktu, ikon tidak aktif |
| accent | `#DCDDE0` | Tombol putar, progres, filter terpilih |
| onAccent | `#0B0B0C` | Ikon dan teks di atas accent |
| outline | putih 13% | Garis tepi panel kaca |
| track | putih 24% | Progres yang belum terputar |

Matikan dynamic color Material You. Tema selalu gelap.

## Tipografi

Figtree (`font/figtree.ttf`, variable, lisensi OFL). Semua teks memakai sp.

| Gaya | Ukuran | Tebal |
| --- | --- | --- |
| Judul layar, judul lagu di pemutar | 34 | 700, spasi huruf -0.02em |
| Lirik | 29, tinggi baris 33 | 700, spasi huruf -0.02em |
| Judul bagian | 21 | 700, spasi huruf -0.02em |
| Judul lagu di daftar | 16 | 600 |
| Judul lagu di dock | 15 | 600 |
| Artis di daftar | 14 | 400 |
| Waktu, artis di dock | 13 | 400 |
| Label menu | 12 | 500, aktif 600 |

## Bentuk dan jarak

- Jarak tepi layar 20 dp, dock 12 dp dari tepi. Di pemutar 24 dp.
- Sudut: sampul di daftar 6, sampul grid 8, tombol 10, kartu 12, dock 24.
- Tombol putar dan tombol ikon berbentuk lingkaran.
- Baris lagu setinggi 64 dp dengan sampul 52 dp.
- Area sentuh minimal 48 x 48 dp, walau gambarnya lebih kecil.

## Dock

Satu panel yang menyatukan mini player dan menu, dipakai di semua layar utama.

1. Baris atas: sampul 48 dp, judul dan artis, tombol putar 48 dp, tombol
   berikutnya. Ketuk sampul atau judul untuk membuka pemutar.
2. Tengah: garis gelombang progres, tebal 2.5 dp, lima gelombang, amplitudo
   sekitar 4 dp. Hanya penunjuk, tidak bisa digeser.
3. Baris bawah: Beranda, Cari, Auto-DJ, Koleksi. Menu aktif berwarna putih,
   tanpa latar pil.

- Panel kaca: `#262629` 74% dengan blur 24 dp di Android 12 ke atas. Di
  bawahnya pakai `#262629` solid tanpa blur.
- Tanpa lagu yang diputar: sembunyikan baris atas dan garis gelombang.
- Di layar Cari: kolom pencarian menggantikan baris atas dan gelombang.
  Dock naik mengikuti keyboard.
- Daftar diberi padding bawah setinggi dock ditambah jarak aman.

## Layar

- **Beranda** (`1-beranda*.png`): logo, tombol akun, kartu Auto-DJ, grid
  "Terakhir diputar" dua kolom, lalu "Mirip <judul lagu terakhir>".
- **Cari** (`2-cari*.png`): ubin suasana menjalankan pencarian dengan kata
  itu. Riwayat pencarian di bawahnya. Hasil muncul sambil mengetik dengan
  jeda 300 ms.
- **Auto-DJ** (`3-auto-dj.png`): `aset/autodj_disc.png` dengan tombol putar di
  lubangnya, dua slider, dan antrean beserta alasan tiap lagu dipilih.
- **Koleksi** (`4-koleksi.png`): filter Semua, Playlist, Lagu. Sampul playlist
  berupa kolase empat lagu pertama.
- **Pemutar** (`5-pemutar.png`): sampul persegi selebar layar dari tepi atas,
  tanpa efek pudar. Garis gelombang bisa digeser: tebal 5 dp, enam gelombang,
  amplitudo sekitar 9 dp, area sentuh 48 dp, dan ada nilainya untuk TalkBack.
  Satu baris lirik aktif tampil di atasnya jika lirik tersedia.
- **Lirik** (`6-lirik.png`): baris aktif putih, baris lain putih 60%. Ketuk
  baris untuk lompat ke bagian itu. Gulir otomatis berhenti 3 detik setelah
  pengguna menggulir sendiri.

## Warna dari sampul

Ambil warna dominan sampul, gelapkan sampai kontras teks putih minimal 7:1,
lalu pakai sebagai latar pemutar dan lirik. Jika gagal, pakai `#0B0B0C` dan
`#161617`. Warna accent tetap silver.

## Keadaan lain

- Memuat: kotak `#1F1F21` seukuran isinya, tanpa efek kilau.
- Kosong: satu kalimat dan satu tombol menuju layar Cari.
- Gagal: pesan singkat di atas dock dengan tombol "Coba lagi".
- Sampul tidak ada: kotak `#1F1F21` dengan ikon not musik.
- Animasi 150-250 ms. Ikuti setelan hapus animasi di sistem.

## Ikon

- `ikon/*.png` berukuran 432 px, taruh di `res/drawable-nodpi/`.
  `ikon/ic_launcher.xml` ke `res/mipmap-anydpi-v26/`.
- Ikon notifikasi: satu garis gelombang putih, vektor 24 dp, tanpa tulisan.
