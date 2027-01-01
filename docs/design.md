# Desain Myōon: "Cahaya dari Sampul"

Arah tampilan sejak 2026-12-26: rapi, tebal, dan mengurangi. Lagu yang sedang diputar menerangi seluruh aplikasi; tombol dan teks tetap putih atau abu-abu. Desain lama "Obsidian & Silver Glass" tidak lagi menjadi acuan. Perombakannya bertahap: fondasi dan menu sudah selesai (tahap 1), lalu Pemutar, Beranda, dan Lirik menyusul.

Dari paket desain lama, yang dipertahankan hanya ikon aplikasi perak ([ikon/](myoon-desain/ikon/)) dan font Figtree ([font/](myoon-desain/font/)).

Implementasinya ada di `app/src/main/java/com/lumierexx/myoon/ui/`. Token di sini harus sama dengan `theme/Theme.kt` dan `theme/Type.kt`.

## Aturan

1. Kartu, chip, kolom cari, dan tombol di dalam halaman: warna permukaan saja, tanpa garis tepi, kilau, atau bayangan. Kaca hanya untuk yang mengambang di atas halaman: dock, mini player, dan menu. Tombol di atas sampul dan kapsul Pemutar cukup lapisan gelap tembus (42% dan 30%), tanpa pinggiran dan bayangan.
2. Tiga tingkat permukaan: latar, kartu, elemen aktif. Di halaman, dua yang terakhir berupa putih tipis tembus cahaya (`Card` 5%, `Active` 11,5%). Di latar polos hasilnya sama dengan nilai solidnya, dan di bawah cahaya sampul kartu tidak pernah lebih gelap dari sekitarnya. Sheet dan dialog solid.
3. Dua radius: sampul 12 dp, kartu 24 dp. Tombol dan chip berbentuk kapsul.
4. Tiap layar punya satu judul besar dan satu tombol utama putih. Tombol lain abu-abu.
5. Baris daftar maksimal dua tingkat teks: judul terang, keterangan redup. Tanpa garis pemisah dan tanpa panah; jarak yang memisahkan.
6. Jarak antarbagian 32 dp, di dalam bagian 12 dp, tepi halaman 20 dp.
7. Satu aturan gerak (`theme/Motion.kt`): sentuhan langsung dijawab, perubahan kecil 180 ms, perpindahan layar 320 ms, melambat di akhir, tanpa pantulan. Gerakan yang dibalik di tengah jalan lanjut dari posisinya saat itu. Yang berganti bersama bergerak bersama: sampul, judul, dan warna satu lagu. Yang lama tetap terlihat sampai yang baru datang, jadi tidak ada frame kosong atau gelap di antaranya; panel dari bawah selalu keluar ke bawah.
   - **120 gambar per detik hanya saat ada yang mengikuti jari:** dari sentuhan sampai 0,7 detik setelah jari dilepas atau daftar berhenti. Gelombang, lirik, dan lagu yang jalan sendiri tetap 60. Selalu 60 di Mode Ringan dan saat Hemat Baterai Android aktif. Pengaturan layar HP yang menentukan batasnya.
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
| tab-label (dock) | 13/16 | 600 |
| meta-sm | 11/14 | 500 |

Ikon: 20 dp di samping teks atau di dalam baris, 24 dp untuk tombol. Kendali Pemutar lebih besar. `MeasuresTest` menjaga supaya tidak ada angka lepas di layar.

Jarak dalam dp:

| xs | sm | md | lg | page | xl | 2xl | 3xl |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 4 | 8 | 12 | 16 | 20 | 24 | 32 | 48 |

## Kaca (`silverGlass`: dock, mini player, menu)

- **Lapisan:** blur 28 dp di atas rgba(12,12,14,0.55), kilau gradien tipis, border 1 dp putih .17 → .10.
- **Bayangan:** drop shadow 0/16/36 hitam .65.
- **Tanpa blur:** di bawah API 31 atau saat **Mode Ringan** aktif, permukaannya jadi #141416 solid.
- **Pemakaian:** dock, mini player, dan menu. Tombol di Pemutar hanya memakai lapisan gelap tembus tanpa blur.

## Pola layar

- **Dock:** dua kapsul terpisah, yaitu mini player di atas dan menu di bawah. Jaraknya 8 dp, 12 dp dari tepi layar, lebar maksimal 369 dp. Menu hanya memuat layar yang sudah berfungsi: Beranda, Cari, dan Koleksi (tahap 4). Auto-DJ masuk di tahap 6 di antara Cari dan Koleksi; setiap menu mendapat lebar yang sama, seperti `grid-cols-4` di desain.
- **Cahaya di atas halaman:** warna sampul lagu yang sedang ada di pemutar, memudar dari tepi atas. Tanpa lagu, tiap menu memakai warnanya sendiri. Sampul abu-abu dan lagu tanpa sampul memakai perak.
- **Lagu yang sedang diputar:** tiga bar kecil bergerak di atas sampulnya (atau di tempat nomornya pada album), rendah dan diam saat dijeda. Diam juga di Mode Ringan, saat animasi sistem mati, dan saat halamannya tertutup.
- **Halaman yang dibuka dari halaman lain:** tombol kembali, lalu judul besar di bawahnya (Profil, Lanjutan, Tidak disarankan, Tentang, Lisensi, Equalizer, Recap). Tombol kembalinya selalu di tempat yang sama. Halaman masuk dari kanan dan keluar ke kanan, sedangkan halaman di bawahnya sedikit bergeser. Playlist juga halaman, jadi daftar Koleksi di bawahnya tetap di posisi gulirnya.
- **Memuat:** baris kerangka seukuran baris lagu yang sebenarnya, jadi tidak ada yang bergeser saat isinya datang. Sampul yang diambil dari internet muncul halus dalam 180 ms, yang sudah ada di memori langsung tampil. Gambar not hanya untuk lagu tanpa sampul.
- **Profil:** tiga kotak angka, akun, lalu tiga kartu: suara (Transisi halus, Normalisasi volume, Equalizer), data dan tampilan (Hemat data, Mode ringan), lalu Lanjutan dan Tentang. Yang jarang dipakai ada di "Lanjutan": cadangan, riwayat, transisi di playlist, daftar Tidak disarankan, dan kabar versi baru. Keterangan menjelaskan fungsinya; nyala atau mati cukup dari sakelarnya. Kalau ada versi baru, satu baris muncul paling atas, dan tombol akun di setiap menu diberi titik putih 8 dp sampai Profil dibuka.
- **Cari:** keadaan layar dipilih otomatis menurut kondisi, tanpa tab demo:
  - kosong → riwayat;
  - mengetik → saran;
  - kirim → memuat → hasil, kosong, atau gagal.
- **Pemutar, tampilan "Busur"** (2A, disetujui pengguna 2026-12-26). Tampilan keduanya "Sorot", di bawah.
  - **Latar:** 2–3 warna sampul, masing-masing di tempatnya sendiri dan tidak dicampur, supaya ungu dan oranye tetap ungu dan oranye. Dua warna yang kuat dan paling berbeda mendapat tempat terbesar. Terangnya dihitung per warna: hampir tidak digelapkan di sampul gelap, ditahan di sampul terang. Oranye dan kuning digeser ke merah-oranye menyala, karena versi gelapnya terbaca cokelat.
  - **Sampul:** 50% tinggi layar kalau teks di bawahnya masih muat, selain itu 46% (240–480 dp), tepi bawahnya busur simetris dengan jari-jari 0,85 kali lebar layar. Digeser ke kiri atau kanan untuk ganti lagu. Pita hitam bawaan gambar dibuang dengan memperbesar isinya; sampul yang memang berlatar hitam dibiarkan utuh.
  - **Tulisan di sampul** tidak dipotong di sisi: gambar lebar digeser atau dikecilkan (paling kecil 88%) kalau itu membuat tulisannya utuh, dan sisa di atasnya diisi salinan lembut gambar yang sama. Ragu berarti tetap di tengah. Bayangan di tepi busur 40 dp dan paling gelap 42%.
  - **Judul dan artis bersih** di semua layar: tanpa nama artis di depan dan tanpa "(Official Video)" dan sejenisnya. Remix, Live, Acoustic, Cover, Sped Up, Slowed, Instrumental, dan feat. tetap ada. Ragu berarti judul asli.
  - **Seek bar neon:** mengikuti tepi busur, berhenti 24 dp dari sisi layar. Bagian yang sudah diputar menyala dengan warna sampul, sisanya garis tipis redup, dan titik putih di antaranya. Area sentuhnya 48 dp di sepanjang garis, dan hanya gerakan yang searah garis yang menggeser lagu. Setelah mulai, jari itu hanya menggeser posisi sampai dilepas, juga kalau berhenti sebentar atau keluar dari garisnya. Tepi sampul digelapkan supaya garisnya terlihat di sampul putih.
  - **Gelombang di garis neon:** cahaya yang naik dari garis dan memudar halus, bukan batang grafik. Bas mengangkat bagian tengah, nada tinggi bagian sisi; naik cepat, turun pelan. Lagu pelan bergerak lembut, dan saat sunyi garisnya diam. Merendah di sekitar titik posisi dan selama garis digeser. Dijeda: mereda dalam 600 ms lalu berhenti. Di sampul terang cahaya tidak terlihat, jadi warnanya jadi tinta: warna sampul yang pekat, atau biru `#2F6BFF` kalau sampulnya tidak berwarna. Tidak ada di Mode Ringan, saat animasi sistem mati, dan di Android 8–9.
  - **Saat digeser:** waktu tujuan tampil 56 sp di bawah tengah sampul, yang lain meredup, lalu kembali dalam 180 ms.
  - **Judul:** 22 sp satu baris, rata kiri, artis bisa diketuk, tombol suka di kanannya.
  - **Lirik jadi yang utama:** baris yang dinyanyikan 30 sp (26 atau 22 sp di layar pendek dan huruf besar), boleh dua baris. Yang lebih panjang dikecilkan, tidak dipotong. Satu baris di atas dan di bawahnya dua pertiga ukurannya dan redup. Baris yang masuk dan keluar memudar, tidak terpotong. Diketuk atau ditarik ke atas membuka Lirik; ditarik ke bawah menutup Pemutar.
  - **Kontrol:** putar putih 72 dp, sebelumnya dan berikutnya ikon besar tanpa latar. Selama lagu memuat tombolnya tetap jeda; setelah 500 ms muncul busur tipis yang berputar di sekelilingnya (diam di Mode Ringan).
  - **Jarak:** sisa ruang dibagi rata di antara judul, lirik, kontrol, dan kapsul.
  - **Kapsul:** acak, ulangi, timer, perangkat, antrean. Yang aktif lebih terang dan diberi titik.
  - **Tombol ⋮** di kanan atas sampul: tampilan, tambah ke playlist, Equalizer, bagikan, jangan sarankan lagi.
  - **Tampilan:** dua gambar kecil dari lagu yang sedang diputar, "Busur" dan "Sorot", di paling atas ⋮. Yang dipakai bertanda centang. Satu ketukan mengganti dan menutup panelnya, jadi hasilnya langsung terlihat. Mode Ringan menghentikan gerakan tanpa mengubah pilihan.
  - Teks paling redup (68%) tetap minimal 4,5 : 1 di atas warna sampul apa pun, termasuk campuran dua warna dan saat bas paling keras (dites).
  - Layar pendek atau font besar: isinya digulir, tidak bertumpuk.
- **Pemutar, tampilan "Sorot"** (2C, garis A disetujui pengguna 2026-12-27). Fungsi, label TalkBack, dan pesan kesalahannya sama dengan Busur; yang berbeda hanya susunannya. Yang utama di sini adalah lirik.
  - **Sampul** menggantung miring seperti tirai: tepi bawahnya potongan lingkaran berjari-jari 1,2 kali lebar layar dengan titik terendah di 92% lebar. Titik itu di 49% tinggi layar (42% kalau tingginya di bawah 700 dp).
  - **Garis sinar** keluar dari bawah sampul, satu tiap 6,4 dp, mulai 5 dp dari tepinya. Tiap sinar terang di pangkal, melebar sedikit, lalu memudar habis di ujungnya, jadi terbaca sebagai cahaya dan bukan batang grafik. Bagian yang sudah diputar menyala dengan warna sampul, dan cahayanya juga membias di sepanjang tepi. Sisanya putih 28% dan separuh panjangnya. Posisi lagu: satu sinar putih 24 × 4,5 dp.
  - **Gerakan:** panjang sinar 6–46 dp, mengikuti suara dengan aturan yang sama seperti gelombang Busur (bas di tengah). Merendah di sekitar posisi dan selama digeser. Di Mode Ringan, saat dijeda, dan saat animasi sistem mati: pendek dan diam.
  - **Lirik:** baris yang dinyanyikan 42 dp tebal 800 (34 dp di layar pendek), boleh dua baris. Kalau tidak muat, baris berikutnya diringkas dulu jadi satu baris, lalu barisnya dikecilkan; kata tidak pernah dipatah. Baris berikutnya 20 dp (17 dp), 68%. Ukurannya sudah besar, jadi hanya ikut huruf sistem sampai 1,15 dan 1,4 kali.
  - **Kata:** menyala seperti di Lirik. Kata yang ditahan lebih lama lebih besar, sampai 1,32 kali, dihitung dari waktu yang tercatat. Tanpa waktu per kata semua kata sama besar dan barisnya menyala utuh.
  - **Ganti baris:** baris berikutnya membesar dari tempatnya sendiri menjadi baris aktif, sementara yang lama naik dan memudar, 320 ms. Langsung di Mode Ringan.
  - **Tanpa lirik:** judul besar menggantikan baris itu dan artisnya di bawahnya. Pesan kesalahan juga tampil di tempat itu.
  - **Bawah:** judul 15 sp dan artis 13 sp di kiri, tombol 48 / 64 / 48 dp di kanan. Mulai huruf 1,5 kali, judul naik ke barisnya sendiri.
  - **Tombol suka** ada di sampul, di samping ⋮. Acak, ulangi, timer, perangkat, dan antrean ada di ⋮ sebagai lima lingkaran bernama; yang menyala berlatar putih.
  - **Saat digeser:** waktu tujuan menggantikan lirik.
  - **Layar mendatar:** sampul di kiri, lirik dan tombol di kanan.
- **Mini player:** sampul persegi membulat 44 dp, judul dan artis dua baris, garis kemajuan tipis di tepi bawah. Saat memuat atau menunggu jaringan, statusnya menggantikan artis.
- **Lirik:** tumbuh dari tiga baris itu, dengan tab Lirik dan Antrean, dan seek bar berbentuk suara lagu (5–30 dp). Baris yang dinyanyikan 1,14 kali lebih besar. Ditarik ke bawah untuk kembali.
  - **Per kata:** kalau waktu tiap kata tercatat, cahaya berjalan dari kiri ke kanan di baris yang dinyanyikan, dengan tepi lembut. Kata yang belum dinyanyikan 50% putih, baris lain 40%. Tanpa waktu itu seluruh baris menyala bersamaan; waktunya tidak pernah dikira-kira. Di Mode Ringan tiap kata langsung menyala penuh.
  - **Perbaiki lirik:** satu tombol di kanan tab membuka panel kecil di atas seek bar: kapsul −0,1 / +0,1 detik dan "Bukan lirik ini?". Liriknya tetap terlihat, jadi geserannya langsung bisa dinilai. Saat HP mendatar, panel itu pindah ke baris tab.
  - **Pilih lirik:** daftar dari bawah layar. Yang ditonjolkan dua baris pertama liriknya, lalu panjang, judul, dan artis dalam satu baris redup.
- **Antrean:** baris ditahan lalu digeser. Baris yang diangkat mendapat latar `#242427` selebar baris ditambah 8 dp, yang lain memberi tempat. Daftarnya ikut bergulir hanya kalau baris itu dibawa sampai 24 dp dari tepi: pelan dulu, makin cepat selama 2,5 detik, dan berhenti begitu jari berbalik 6 dp. Baris yang ditahan tidak keluar dari daftar, dan jatuh di celah yang terlihat. Getar pendek saat diangkat dan tiap pindah tempat. Satu baris petunjuk tampil sampai pertama kali dipakai. Saat Acak menyala tidak ada yang bisa digeser, dan satu baris menjelaskan kenapa. TalkBack mendapat "Pindah ke atas" dan "Pindah ke bawah".
- **"Jangan sarankan lagi":** baris terakhir di menu ⋮ dan di opsi Pemutar. Membuka panel kecil dengan dua pilihan: lagunya, atau semua lagu artisnya. Sampul di Beranda (Baru Diputar, Dengarkan Lagi, dan kartu "Mirip …") tidak punya ⋮; ditahan untuk membuka menu yang sama. Daftarnya di Profil → Tidak disarankan, dan barisnya hanya ada kalau daftarnya berisi.
- **"Urungkan":** kapsul `#242427` 56 dp setelah menghapus lagu dari antrean (di bawah daftarnya) atau dari playlist (di atas dock), dan setelah "Jangan sarankan lagi" (di atas dock, atau di bawah Pemutar). Hanya satu tawaran dalam satu waktu. Hilang sendiri setelah 6 detik, 20 detik dengan TalkBack, atau selama yang diatur pengguna di Android.
- **Tentang:** ikon launcher, versi asli, satu kartu informasi, dan "Lisensi sumber terbuka". Tanpa "Catatan" dan "Privasi" (keputusan pengguna, 2026-12-28); keduanya ada di README dan `PRIVACY.md`. Mode Ringan hanya ada di Profil.
- **Semua layar sudah nyata:** Auto-DJ masuk dock, sedangkan Lirik dibuka dari tiga baris lirik di Pemutar. Tab status di HTML Lirik hanya untuk review desain, karena status dipilih menurut data. Tombol Terjemahan disembunyikan.
- **Koreksi pengguna (jangan dikembalikan):** dock mengikuti foto rujukan pengguna (kaca lebih transparan, kapsul lensa saat digeser, mengecil saat scroll), dan seluruh layar Pemutar. Tempat lirik di Pemutar selalu ada, termasuk saat lirik tidak tersedia.

### Equalizer

- Cahaya memakai sampul lagu. Kurva punya sepuluh pita berjarak satu oktaf. Chip preset menggeser kurva. Seret titik secara vertikal untuk mendengar perubahan dan lepas untuk menyimpan. Kendali −/+ mengubah pita terpilih sebesar 0,5 dB. Kustom lama yang tertimpa bisa diurungkan.
- Pada layar mendatar, grafik ada di kiri dan kendali di kanan. TalkBack membaca tiap pita sebagai slider. Saat Equalizer mati, garis rata dan kontrol memakai teks sekunder. Mode Ringan menampilkan kurva tanpa cahaya bergerak.

## Widget

Widget layar utama (disetujui pengguna 2026-12-27) memakai bahasa yang sama dengan Pemutar: cahaya dari sampul, lengkungan, dan satu tombol putih.

- **2x2:** sampul memenuhi widget sampai lengkungannya, tombol putar/jeda di titik terendah garis neon, judul satu baris di bawahnya.
- **4x1:** sampul kotak membulat, judul dan artis, putar/jeda, berikutnya.
- **4x2:** sampul di kiri dengan lengkungan di tepi kanannya. Di kanan ada judul (paling banyak dua baris), artis, sebelumnya, putar/jeda, dan berikutnya.
- **Ukuran lain** mendapat bentuk yang paling cocok dengan lebar dan tingginya. Yang besar seperti 4x3 memakai bentuk 2x2 ditambah artis dan tiga tombol; satu baris yang sempit cukup sampul dan tombol.
- **Garis neon hanya hiasan.** Posisi lagu tidak ditampilkan, karena sebentar saja sudah basi.
- **Tanpa** garis tepi, kilau, logo, atau tulisan "Myōon". Sudutnya mengikuti widget Android, dan 24 dp sebelum Android 12.
- **Judul** versi bersih. Yang panjang dikecilkan sedikit, lalu dipotong dengan titik tiga. Ukuran huruf mengikuti pengaturan HP sejauh ruangnya cukup. Widget tidak bisa memakai Figtree, jadi hurufnya huruf sistem.
- **Belum pernah ada lagu:** cahaya Myōon sendiri, "Mau dengar apa?", dan tombol yang membuka Cari. Selain itu selalu ada lagu yang bisa langsung diputar: antrean terakhir, atau lagu yang terakhir diputar.
- **Pratinjau di pemilih widget** adalah widget sungguhan dengan sampul contoh buatan sendiri. Tes gagal kalau keduanya berbeda.
- **Dites:** target sentuh 48 dp yang tidak bertumpuk di 27 ukuran dan 4 ukuran huruf, serta kontras teks minimal 4,5 : 1 di 11 sampul.
