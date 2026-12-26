# Desain Myōon: "Cahaya dari Sampul"

Arah tampilan sejak 2026-12-26: rapi, tebal, dan mengurangi. Lagu yang sedang diputar menerangi seluruh aplikasi; tombol dan teks tetap putih atau abu-abu. Desain lama "Obsidian & Silver Glass" tidak lagi menjadi acuan. Perombakannya bertahap: fondasi dan menu sudah selesai (tahap 1), lalu Pemutar, Beranda, dan Lirik menyusul.

Dari paket desain lama, yang dipertahankan hanya ikon aplikasi perak ([ikon/](myoon-desain/ikon/)) dan font Figtree ([font/](myoon-desain/font/)).

Implementasinya ada di `app/src/main/java/com/lumierexx/myoon/ui/`. Token di sini harus sama dengan `theme/Theme.kt` dan `theme/Type.kt`.

## Aturan

1. Kartu, chip, kolom cari, dan tombol di dalam halaman: warna permukaan saja, tanpa garis tepi, kilau, atau bayangan. Kaca hanya untuk yang mengambang: dock, mini player, menu, dan tombol di atas sampul.
2. Tiga tingkat permukaan: latar, kartu, elemen aktif. Di halaman, dua yang terakhir berupa putih tipis tembus cahaya (`Card` 5%, `Active` 11,5%). Di latar polos hasilnya sama dengan nilai solidnya, dan di bawah cahaya sampul kartu tidak pernah lebih gelap dari sekitarnya. Sheet dan dialog solid.
3. Dua radius: sampul 12 dp, kartu 24 dp. Tombol dan chip berbentuk kapsul.
4. Tiap layar punya satu judul besar dan satu tombol utama putih. Tombol lain abu-abu.
5. Baris daftar maksimal dua tingkat teks: judul terang, keterangan redup. Tanpa garis pemisah dan tanpa panah; jarak yang memisahkan.
6. Jarak antarbagian 32 dp, di dalam bagian 12 dp, tepi halaman 20 dp.
7. Gerakan 200–350 ms tanpa pantulan mencolok. Pergantian cahaya sampul 600 ms.
8. Kontras teks minimal 4,5:1 (dijaga `PagesLookTest`), target sentuh 48 dp, font sampai skala 2.0, dan Mode Ringan.

## Token

| Warna | Nilai |
| --- | --- |
| latar / kartu / aktif | #080809 / #141416 / #242427 |
| primary (putih) / on-primary | #EDEEF1 / #080809 |
| perak (cahaya cadangan untuk sampul abu-abu, semu kaca) | #BFC3C9 |
| teks primer / sekunder / tersier (hanya ikon pengganti sampul) | #F4F4F5 / #A6A6AD / #68686E |
| error / on-error | #FFB4AB / #690005 |

Tipografi memakai Figtree. Ukurannya dalam sp, ditulis ukuran/tinggi baris dan bobot.

| Token | Ukuran | Bobot |
| --- | --- | --- |
| page-heading | 34/38 | 700 |
| hero-title | 32/36 | 700 |
| lyric-active | 32/40 | 700 |
| section-heading | 22/28 | 700 |
| title-lg | 18/24 | 600 |
| song-title | 16/21 | 600 |
| body-md | 14/20 | 400 |
| artist-name | 13/18 | 400 |
| label-md | 12/16 | 500 |
| meta-sm | 11/14 | 500 |

Jarak dalam dp:

| xs | sm | md | lg | page | xl | 2xl | 3xl |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 4 | 8 | 12 | 16 | 20 | 24 | 32 | 48 |

## Kaca perak (`silverGlass`)

- **Lapisan:** blur 28 dp di atas rgba(18,18,22,0.58), kilau gradien 135° (putih .11 → .03 → perak .06), border 1 dp putih .24.
- **Bayangan:** inner shadow atas putih .30 dan bawah putih .06, drop shadow 0/16/36 hitam .65.
- **Tanpa blur:** di bawah API 31 atau saat **Mode Ringan** aktif, permukaannya jadi #141416 solid.
- **Pemakaian:** mini player, menu, dan tombol mengambang di Pemutar. Daftar, sheet, dan menu konteks selalu solid.

## Pola layar

- **Dock:** dua kapsul terpisah, yaitu mini player di atas dan menu di bawah. Jaraknya 8 dp, 12 dp dari tepi layar, lebar maksimal 369 dp. Menu hanya memuat layar yang sudah berfungsi: Beranda, Cari, dan Koleksi (tahap 4). Auto-DJ masuk di tahap 6 di antara Cari dan Koleksi; setiap menu mendapat lebar yang sama, seperti `grid-cols-4` di desain.
- **Cahaya di atas halaman:** warna sampul lagu yang sedang ada di pemutar, memudar dari tepi atas. Tanpa lagu, tiap menu memakai warnanya sendiri. Sampul abu-abu dan lagu tanpa sampul memakai perak.
- **Lagu yang sedang diputar:** tiga bar kecil bergerak di atas sampulnya (atau di tempat nomornya pada album), rendah dan diam saat dijeda. Diam juga di Mode Ringan, saat animasi sistem mati, dan saat halamannya tertutup.
- **Halaman yang dibuka dari halaman lain:** tombol kembali, lalu judul besar di bawahnya (Profil, Tentang, Equalizer, Recap).
- **Profil:** tiga kotak angka, akun, lalu tiga kartu: suara, data, dan aplikasi.
- **Cari:** keadaan layar dipilih otomatis menurut kondisi, tanpa tab demo:
  - kosong → riwayat;
  - mengetik → saran;
  - kirim → memuat → hasil, kosong, atau gagal.
- **Pemutar:**
  - Diganti pada 1.2 atas persetujuan pengguna (2026-12-25). `code.html` Pemutar tidak berlaku lagi untuk layar ini.
  - **Sampul:** setinggi 58% layar (240–640 dp, selalu menyisakan tempat untuk kontrol), memudar ke cahaya warnanya sendiri yang berputar pelan dan mengembang mengikuti bas lagu. Terangnya berubah kurang dari 10%, jadi tidak pernah berkedip; di Mode Ringan cahayanya diam.
  - **Judul:** 28 sp tebal di atas sampul, artis di bawahnya, tombol kaca suka dan ⋮ di kanan. Judul panjang berjalan dua kali lalu berhenti.
  - **Seek bar:** pita perak yang tebalnya mengikuti keras-pelannya lagu (5–30 dp), tanpa thumb. Bagian yang belum pernah diputar berupa garis 8 dp, jadi pada putaran pertama bentuknya muncul bersama posisi lagu, dan pada putaran berikutnya langsung utuh. Bagian yang tipis menebal saat digeser. Waktunya mengikuti jari. Ikon kecil di antara kedua waktu menandai acak, ulangi, atau timer yang aktif.
  - **Kontrol:** sebelumnya, putar, berikutnya; ikon besar bersudut bulat tanpa lingkaran.
  - **Panel ⋮:** acak, ulangi, timer, perangkat, tambah ke playlist, Equalizer, dan bagikan.
  - **Kartu bawah (104 dp):** baris lirik yang sedang dinyanyikan dan tombol antrean. Ditarik ke atas atau diketuk untuk membuka Lirik; ditarik ke bawah menutup Pemutar.
- **Lirik:** tumbuh dari kartu itu, dengan tab Lirik dan Antrean. Baris yang dinyanyikan 1,14 kali lebih besar. Ditarik ke bawah untuk kembali.
- **Tentang:** ikon launcher, versi asli, satu kartu informasi, "Lisensi sumber terbuka", dan bagian "Catatan" yang sama dengan README. Mode Ringan hanya ada di Profil.
- **Semua layar sudah nyata:** Auto-DJ masuk dock, sedangkan Lirik dibuka dari kartu di bawah Pemutar. Tab status di HTML Lirik hanya untuk review desain, karena status dipilih menurut data. Tombol Terjemahan disembunyikan.
- **Koreksi pengguna (jangan dikembalikan):** dock mengikuti foto rujukan pengguna (kaca lebih transparan, kapsul lensa saat digeser, mengecil saat scroll), dan seluruh layar Pemutar. Kartu lirik di bawahnya selalu tampil, termasuk saat lirik tidak tersedia.
