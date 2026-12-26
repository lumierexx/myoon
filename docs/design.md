# Desain Myōon: "Obsidian & Silver Glass"

Desain final (8 layar HTML dan dokumen sistem desain) disimpan di `.myoon-internal/desain-final/`. Folder itu tidak masuk Git karena komentar HTML-nya menyebut aplikasi referensi. Screenshot acuan 393 × 852 ada di `.myoon-internal/desain-final/ref/`. Jika dokumen dan HTML berbeda, ikuti HTML.

Dari paket desain lama, yang dipertahankan hanya ikon aplikasi perak ([ikon/](myoon-desain/ikon/)) dan font Figtree ([font/](myoon-desain/font/)).

Implementasinya ada di `app/src/main/java/com/lumierexx/myoon/ui/`. Token di sini harus sama dengan `theme/Theme.kt` dan `theme/Type.kt`.

## Token

| Warna | Nilai |
| --- | --- |
| surface / surface-secondary / surface-elevated | #080809 / #121214 / #242427 |
| primary (perak) / on-primary | #BFC3C9 / #080809 |
| teks primer / sekunder / tersier | #F4F4F5 / #99999F / #68686E |
| outline / outline-glass | #1F1F23 / #2E2E33 |
| error / on-error | #FFB4AB / #690005 |

Tipografi memakai Figtree. Ukurannya dalam sp, ditulis ukuran/tinggi baris dan bobot.

| Token | Ukuran | Bobot |
| --- | --- | --- |
| page-heading | 30/36 | 600 |
| lyric-active | 28/36 | 600 |
| section-heading | 20/26 | 600 |
| title-lg | 18/24 | 600 |
| song-title | 15/20 | 500 |
| body-md | 14/20 | 400 |
| artist-name | 13/18 | 400 |
| label-md | 12/16 | 500 |
| meta-sm | 11/14 | 500 |

Jarak dalam dp:

| xs | sm | md | lg | page | xl | 2xl | 3xl |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 4 | 8 | 12 | 16 | 20 | 24 | 32 | 48 |

Radius dalam dp:

| xs | sm | default | md | lg | xl | 2xl |
| --- | --- | --- | --- | --- | --- | --- |
| 4 | 8 | 12 | 14 | 16 | 20 | 24 |

## Kaca perak (`silverGlass`)

- **Lapisan:** blur 28 dp di atas rgba(18,18,22,0.58), kilau gradien 135° (putih .11 → .03 → perak .06), border 1 dp putih .24.
- **Bayangan:** inner shadow atas putih .30 dan bawah putih .06, drop shadow 0/16/36 hitam .65.
- **Tanpa blur:** di bawah API 31 atau saat **Mode Ringan** aktif, permukaannya jadi #121214 solid.
- **Pemakaian:** mini player, menu, dan tombol mengambang di Pemutar. Daftar, sheet, dan menu konteks selalu solid.

## Pola layar

- **Dock:** dua kapsul terpisah, yaitu mini player di atas dan menu di bawah. Jaraknya 8 dp, 12 dp dari tepi layar, lebar maksimal 369 dp. Menu hanya memuat layar yang sudah berfungsi: Beranda, Cari, dan Koleksi (tahap 4). Auto-DJ masuk di tahap 6 di antara Cari dan Koleksi; setiap menu mendapat lebar yang sama, seperti `grid-cols-4` di desain.
- **Garis latar:** 2–3 garis gelombang diagonal (rotasi −14°, skala 1,15, opasitas .16–.20). Garis bergeser pelan dalam siklus 14 detik dan diam jika animasi sistem dimatikan.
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
- **Tentang:** kotak ikon 72 dp berisi ikon launcher perak, teks "Myōon", versi asli, Mode Ringan, daftar lisensi asli, dan bagian "Catatan" yang sama dengan README.
- **Semua layar sudah nyata:** Auto-DJ masuk dock, sedangkan Lirik dibuka dari kartu di bawah Pemutar. Tab status di HTML Lirik hanya untuk review desain, karena status dipilih menurut data. Tombol Terjemahan disembunyikan.
- **Koreksi pengguna yang lebih baru dari desain final (jangan dikembalikan):** dock mengikuti foto rujukan pengguna (kaca lebih transparan, kapsul lensa saat digeser, mengecil saat scroll), dan seluruh layar Pemutar. Kartu lirik di bawahnya selalu tampil, termasuk saat lirik tidak tersedia.
