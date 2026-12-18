<div align="center">
  <img src="assets/app_icon_readme.png" alt="LokaScan" width="120" />

  # LokaScan

  **Aplikasi pemindai dokumen dan pengolah PDF offline untuk Android tanpa akses internet.**

  [![Version](https://img.shields.io/badge/Version-v1.6.3-1D5FD6.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![Platform](https://img.shields.io/badge/Platform-Android%2010%2B-10b981.svg?style=flat-square&logo=android&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Architecture](https://img.shields.io/badge/Arch-arm64--v8a%20%7C%20armeabi--v7a-8b5cf6.svg?style=flat-square&logo=arm&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Engine](https://img.shields.io/badge/Engine-Kotlin%20%7C%20Jetpack%20Compose-6366f1.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![License](https://img.shields.io/badge/License-MIT-f59e0b.svg?style=flat-square&logo=open-source-initiative&logoColor=white)](LICENSE)

  [Unduh APK](https://github.com/zerabyte88/LokaScan/releases) • [Fitur](#fitur) • [Privasi](#privasi) • [Teknologi](#teknologi) • [Izin](#izin) • [Build](#build-dari-source) • [Lisensi](#lisensi)

  [English](README.md) | **Bahasa Indonesia**
</div>

---

## Ringkasan

LokaScan adalah aplikasi Android sederhana untuk memindai dokumen kertas dan mengolah file PDF sepenuhnya secara offline. Anda bisa memindai banyak halaman sekaligus, mengatur filter, kecerahan, kontras, dan crop manual, menambah watermark serta nomor halaman otomatis, menggabungkan kartu identitas di satu lembar A4, melihat pratinjau PDF dengan pinch-to-zoom, menyensor data sensitif secara permanen, menghapus metadata tersembunyi, menggabung, memisah, atau mengatur ulang halaman PDF, mengunci dan membuka kunci PDF, mengisi formulir serta menempelkan tanda tangan, mengompres ukuran file, menyalin teks dari dokumen, hingga mengubah PDF menjadi file Word dan gambar.

Semua proses berjalan langsung di HP Anda, tanpa koneksi internet, tanpa akun, dan tanpa unggahan ke cloud.

---

## Fitur

### Beranda & File Terbaru

- **Pintasan Fitur yang Bisa Diatur**: Buka alat favorit langsung dari bagian atas beranda, atau ketuk **Fitur** untuk melihat semua 15 alat dalam satu layar terpadu: ketuk untuk langsung membuka alat, tahan dan geser untuk menyusun hingga 8 pintasan beranda, geser ke bawah untuk menghapus, atau geser ke atas untuk memasang dan menukar.
- **File Terbaru, Pratinjau & Pencarian**: Ketuk file PDF terbaru mana pun untuk langsung melihatnya di **Pratinjau PDF Pinch-to-Zoom** (zoom 1x sampai 4x, ketuk ganda untuk zoom, pindah halaman, serta tombol Bagikan dan Buka di aplikasi lain), atau ketuk **Terbaru** untuk mencari hingga 50 riwayat file PDF dan Word berdasarkan nama atau folder, lengkap dengan konfirmasi sebelum membersihkan daftar.
- **Bagikan ke LokaScan**: Bagikan PDF atau foto langsung dari aplikasi lain (seperti WhatsApp, File, atau Galeri) ke LokaScan untuk langsung membuat PDF, membaca teks, menyensor, menghapus metadata, memberi nomor halaman, menggabung, memisah, membuka kunci, mengisi & menandatangani, atau mengedit.
- **Pindai Cepat & Pintasan Aplikasi**: Ketuk tombol `+` di bawah layar untuk langsung memindai, atau tahan ikon aplikasi LokaScan di layar utama HP untuk langsung masuk ke **Pindai dokumen**, **Mode ID Card**, atau **Ekstrak teks**.

### Pindai, Edit & Simpan PDF

- **Pemindaian Banyak Halaman**: Pindai dokumen dengan deteksi tepi otomatis, atur sudut secara manual, atau ambil foto dari galeri (hingga 50 halaman per sesi).
- **Tambah Halaman Kapan Saja**: Tambahkan halaman baru ke sesi pindai yang sedang dibuka tanpa harus mengulang dari awal.
- **Filter, Penyesuaian Manual & Crop Ulang**: Pilih dari 6 filter (*Asli*, *Cerah*, *Abu-abu*, *Dokumen*, *Hitam putih*, *Hangat*), atur kecerahan dan kontras secara manual dengan slider pratinjau langsung, potong ulang halaman dengan 4 titik sudut yang bisa digeser, serta gunakan **Terapkan ke semua** untuk memperbarui semua halaman sekaligus.
- **Atur Urutan & Putar**: Putar halaman per 90° (dengan area crop manual tetap mengikuti rotasi), tahan dan geser untuk mengubah urutan, serta hapus halaman tertentu dengan opsi urungkan.
- **Menu Simpan PDF yang Ringkas**: Atur kualitas (**Standar** atau **Kecil**), tata letak (**Normal** atau **ID Card**), ukuran kertas (**A4**, **F4 / Folio**, atau **Pas gambar**), **Nomor halaman otomatis** (**Mati**, **Tengah bawah**, atau **Kanan bawah** `1 / N`), watermark diagonal opsional (dengan preset tanggal cepat), dan **Aktifkan pencarian teks** (agar tulisan di dalam PDF bisa dicari dan disalin) dalam satu bottom sheet yang rapi.
- **Folder Simpan Fleksibel**: Secara bawaan menyimpan PDF ke `Documents/LokaScan` dan gambar ke `Pictures/LokaScan`, atau ke folder pilihan Anda sendiri di Pengaturan.

### Alat PDF & Konversi

- **Tambah Watermark ke PDF**: Pasang watermark diagonal berulang pada file PDF mana pun tanpa mengubah file aslinya.
- **Gabung PDF**: Gabungkan beberapa file PDF menjadi satu dan atur urutannya sebelum disimpan, dengan penggunaan memori rendah sambil menjaga ketajaman teks asli.
- **Atur Halaman PDF**: Buka file PDF yang sudah ada untuk mengurutkan ulang halaman, memutar 90°, atau menghapus halaman yang tidak perlu lalu simpan sebagai file baru.
- **Kompres PDF**: Perkecil ukuran PDF dengan pilihan **Ringan**, **Sedang (Disarankan)**, atau **Ekstrem** lengkap dengan info ukuran sebelum dan sesudah.
- **PDF ke Gambar**: Simpan setiap halaman PDF sebagai gambar JPEG ke `Pictures/LokaScan` atau folder gambar pilihan Anda.
- **PDF ke Word (`.docx`)**: Ubah file PDF (termasuk hasil scan) menjadi dokumen Word yang bisa diedit langsung di HP.
- **Kunci & Buka PDF**: Kunci PDF dengan kata sandi (enkripsi AES-128), atau simpan salinan tanpa kata sandi dari PDF yang terkunci jika Anda mengetahui sandinya.
- **Pisah PDF**: Ambil halaman tertentu atau rentang halaman (seperti `1-3, 5`) menjadi file PDF baru tanpa menurunkan ketajaman teks asli.
- **Isi Formulir & Tanda Tangan (Fill & Sign)**: Gambar dan simpan tanda tangan Anda secara lokal dengan tinta hitam atau biru, serta tambahkan cap teks yang bisa digeser (teks bebas, tanggal hari ini, centang vektor `✓`, dan preset cepat seperti `LUNAS` / `SALINAN`) dengan pilihan warna tinta dan ukuran teks di halaman PDF mana pun.
- **Sensor PDF (Privasi)**: Tarik kotak hitam solid di atas data sensitif (seperti NIK, nomor HP, atau alamat) lalu simpan sebagai salinan baru; halaman yang disensor diratakan (flatten) secara permanen agar teks di baliknya tidak bisa disalin atau dipulihkan, sementara halaman lain tetap lossless.
- **Hapus Metadata PDF (Sanitize)**: Periksa metadata tersembunyi di dalam PDF (penulis, pembuat, waktu buat/ubah, properti kustom, dan data XMP) lalu bersihkan secara lossless ke salinan baru sebelum dibagikan.
- **Nomor Halaman PDF**: Tambahkan nomor halaman otomatis (`1 / N` atau `1`) di bagian kiri, tengah, atau kanan bawah pada file PDF yang sudah ada, termasuk halaman yang diputar.
- **Pratinjau PDF Dalam Aplikasi**: Periksa hasil PDF tersimpan atau file terbaru langsung di dalam LokaScan dengan pinch-to-zoom (1x sampai 4x), ketuk ganda untuk zoom, navigasi halaman, dan tombol bagikan cepat.

### Ekstrak Teks

- **OCR Offline Hybrid (Kamera, Foto, atau PDF)**: Baca teks dari hasil pindai baru, foto tersimpan (dengan downsampling otomatis sesuai EXIF agar aman di HP RAM kecil), atau file PDF. Halaman PDF digital langsung diekstrak teks aslinya secara instan dengan akurasi 100%, dan hanya menjalankan ML Kit OCR pada halaman hasil scan/gambar.
- **Edit, Salin & Bagikan**: Periksa atau edit teks yang terbaca, salin ke clipboard, atau bagikan dalam satu ketukan.

### Pengaturan

- **Bahasa**: Ganti antara **Bahasa Indonesia** dan **English** kapan saja tanpa kehilangan hasil pindai yang sedang dibuka.
- **Tema**: Pilih **Ikuti sistem**, **Terang**, **Gelap**, atau **Hitam Pekat** (hitam murni untuk layar AMOLED) dalam palet warna Tinta Kobalt.
- **Penyimpanan & Cache**: Pilih folder simpan terpisah untuk PDF dan gambar, bersihkan cache sementara dalam satu ketukan tanpa mengganggu file tersimpan maupun sesi aktif, ditambah pembersihan cache lama otomatis saat aplikasi dibuka.
- **Tentang**: Lihat versi aplikasi, nomor build, dan lisensi open-source.

---

## Privasi

- **Tanpa Akses Internet**: Izin jaringan dihapus dari aplikasi dan diverifikasi otomatis di setiap build.
- **Tanpa Permintaan Izin Kamera atau Penyimpanan**: Pemindaian memakai pemindai dokumen bawaan Android dan penyimpanan memakai dukungan folder bawaan Android, sehingga tidak memerlukan izin tambahan.
- **Tanpa Akun atau Cadangan Cloud**: Semua dokumen tetap berada di perangkat Anda dan cadangan cloud otomatis dinonaktifkan.
- **Pemrosesan Lokal**: Pemindaian dan pembacaan teks berjalan langsung di HP Anda (modul pemindai dokumen disediakan secara lokal di perangkat oleh Google Play Services).

---

## Teknologi

<div align="center">

| Lapisan | Paket / Alat | Peran |
| :---: | :---: | :--- |
| **Bahasa & UI** | Kotlin, Jetpack Compose (BOM `2025.02.00`), Material 3 | Antarmuka dengan tema Ikuti sistem, Terang, Gelap, dan Hitam Pekat |
| **State & Lifecycle** | `lifecycle-viewmodel-compose`, Kotlin Coroutines, `StateFlow` | Pengelolaan state UI dan pemrosesan file di latar belakang |
| **Pemindai Dokumen** | `play-services-mlkit-document-scanner:16.0.0-beta1` | Deteksi tepi, penyesuaian sudut, dan impor galeri |
| **OCR Lokal** | `com.google.mlkit:text-recognition:16.0.1` + ekstraksi hybrid PdfBox | Ekstraksi teks PDF digital terlebih dahulu dengan fallback OCR Latin ML Kit offline dan downsampling gambar |
| **Pengolahan Gambar & PDF** | Android `BitmapFactory`, `Matrix`, `ColorMatrix`, `PdfDocument`, `PdfRenderer` | Filter, kecerahan/kontras manual, crop 4 sudut, rotasi, tata letak ID Card, watermark, nomor halaman scan, pratinjau pinch-to-zoom, dan konversi PDF ke JPEG |
| **Alat PDF Lossless** | `com.tom-roush:pdfbox-android:2.0.27.0` (Apache 2.0) | Gabung, pisah, atur/putar halaman, kompresi gambar, kunci & buka sandi AES-128, Fill & Sign (tanda tangan + teks/centang vektor), penomoran halaman, hapus metadata, sensor permanen (flatten), dan ekstraksi teks digital |
| **Pembuat Word (`.docx`)** | Bawaan JVM `java.util.zip.ZipOutputStream` | Pembuatan `.docx` OOXML ringan tanpa library tambahan |
| **Penyimpanan File** | Android `MediaStore` (`Files` & `Images`) & Storage Access Framework | Menyimpan ke `Documents/LokaScan`, `Pictures/LokaScan`, atau folder pilihan pengguna |
| **Sistem Build** | Gradle `9.9.3`, AGP `9.5.3`, R8 (Full Mode) | Build APK 64-bit (`arm64-v8a`) dan 32-bit (`armeabi-v7a`) dengan Gradle configuration/build cache, filter bahasa (`en`, `in`, `id`), dan aturan R8 yang diperketat |

</div>

---

## Izin

LokaScan **tidak meminta izin runtime maupun izin jaringan**.

<div align="center">

| Izin | Status | Alasan |
| :--- | :---: | :--- |
| `android.permission.INTERNET` | **Dihapus** (`tools:node="remove"`) | Sepenuhnya offline; diverifikasi di CI |
| `android.permission.ACCESS_NETWORK_STATE` | **Dihapus** (`tools:node="remove"`) | Tidak ada pengecekan jaringan; diverifikasi di CI |
| `android.permission.CAMERA` | **Tidak diminta** | Ditangani oleh intent pemindai dokumen sistem |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | **Tidak diminta** | Menggunakan `Documents/LokaScan`, `Pictures/LokaScan`, dan pemilih folder Android (Android 10+) |

</div>

---

## Build dari Source

### Prasyarat

- JDK 21 (atau JDK 17+)
- Android SDK (API 35) melalui `ANDROID_HOME` atau file `local.properties` yang diabaikan git

### Build Debug Lokal & Unit Test

```bash
git clone https://github.com/zerabyte88/LokaScan.git
cd LokaScan
./gradlew testDebugUnitTest assembleDebug
```

Di Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

APK debug (`arm64-v8a` + `armeabi-v7a`, application ID `com.phantek.gemini.alhena`) akan tersimpan di `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions CI/CD

Workflow [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml) berjalan pada `push` (`main`, `master`, tag `v*`), `pull_request`, dan `workflow_dispatch`:

1. Menjalankan `./gradlew testDebugUnitTest assembleDebug --no-daemon`.
2. Memeriksa agar manifest gabungan tidak mengandung izin `INTERNET` maupun `ACCESS_NETWORK_STATE`.
3. Memastikan APK berisi native library `arm64-v8a` dan `armeabi-v7a` tanpa ABI lain yang tidak diharapkan.
4. Mengunggah `lokascan-debug-apk` sebagai artefak workflow.

#### Signed Release APK (Pre-release)

Pada `push` (`main`, `master`, `v*`) dan `workflow_dispatch`, CI membuild release APK bertanda tangan (`LokaScan-v1.6.3.apk` dan `.sha256`), mengunggahnya sebagai `lokascan-release-apk`, dan mempublikasikannya ke **GitHub Releases** sebagai **pre-release** (tidak ditandai sebagai Latest) jika keempat secret repositori berikut terisi:

<div align="center">

| Nama Secret | Fungsi | Contoh Placeholder |
| :--- | :--- | :--- |
| `KEYSTORE_BASE64` | Keystore `.jks` dalam format Base64 | `YOUR_BASE64_ENCODED_KEYSTORE` |
| `KEYSTORE_PASSWORD` | Kata sandi keystore | `YOUR_KEYSTORE_PASSWORD` |
| `KEY_ALIAS` | Alias signing key | `YOUR_KEY_ALIAS` |
| `KEY_PASSWORD` | Kata sandi key | `YOUR_KEY_PASSWORD` |

</div>

Jika salah satu secret belum diisi, proses signing rilis dilewati sementara unit test dan build debug tetap berjalan normal.

---

## Lisensi

Proyek ini dirilis di bawah **[Lisensi MIT](LICENSE)**.
