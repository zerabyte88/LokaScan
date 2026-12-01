# LokaScan

**LokaScan** (`com.local.lokascan`) adalah aplikasi Android offline untuk memindai dokumen multi-halaman ke file PDF lokal dan menyalin teks lewat OCR tanpa izin internet.

## Fitur Utama

- **Pemindaian dokumen multi-halaman**: mendukung pemotongan otomatis, penyesuaian sudut manual, rotasi, filter dokumen, dan impor galeri hingga 50 halaman menggunakan ML Kit Document Scanner.
- **Simpan PDF ke Downloads**: menyimpan hasil PDF langsung ke folder `Downloads` menggunakan `MediaStore` dengan penulisan atomik (`IS_PENDING`), tanpa memerlukan izin akses penyimpanan.
- **OCR teks Latin offline**: mengekstrak teks dari satu halaman atau seluruh dokumen menggunakan model ML Kit Text Recognition yang dibundel langsung di dalam aplikasi, lengkap dengan lembar hasil yang dapat disunting dan disalin.
- **Antarmuka Compose terang dan gelap**: dibangun dengan Jetpack Compose dan mendukung tema terang serta gelap mengikuti sistem.

## Privasi dan Spesifikasi Target

- **Tanpa izin jaringan dan penyimpanan**: izin `INTERNET` dan `ACCESS_NETWORK_STATE` dihapus secara eksplisit pada `AndroidManifest.xml` menggunakan `tools:node="remove"`. Aplikasi juga tidak meminta izin `CAMERA` atau penyimpanan, dan menonaktifkan pencadangan cloud (`android:allowBackup="false"`).
- **Target perangkat**: Android 10+ (`minSdk = 29`, `targetSdk = 35`, `compileSdk = 35`), khusus arsitektur 64-bit (`arm64-v8a`).
- **Catatan pemrosesan**: pemindaian dokumen dan OCR dijalankan secara lokal di perangkat (on-device). Modul ML Kit Document Scanner disediakan melalui Google Play Services pada perangkat.

## Build Lokal dan Pengujian

Prasyarat: JDK 21 (atau JDK 17+) dan Android SDK (API 35) yang terpasang melalui `ANDROID_HOME` atau `local.properties`.

Windows:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

Linux / macOS:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Hasil debug APK berada di `app/build/outputs/apk/debug/app-debug.apk`.

## CI/CD GitHub Actions

Workflow [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml) berjalan otomatis pada `push` ke branch `main`/`master`, `pull_request`, dan `workflow_dispatch`:

1. Menjalankan unit test (`testDebugUnitTest`) dan membuat debug APK (`assembleDebug`).
2. Memverifikasi manifest gabungan tidak mengandung `android.permission.INTERNET` maupun `android.permission.ACCESS_NETWORK_STATE`.
3. Memverifikasi folder `lib/` pada APK hanya berisi arsitektur `arm64-v8a`.
4. Mengunggah artifact `lokascan-debug-apk`.

### Release APK Bertanda Tangan (Opsional)

Pada event `push` dan `workflow_dispatch`, workflow akan otomatis membuat dan mengunggah `lokascan-release-apk` apabila seluruh 4 GitHub Repository Secrets berikut dikonfigurasi (jangan menyimpan nilai asli di dalam repositori):

| Nama Secret | Deskripsi | Contoh Nilai Placeholder |
| --- | --- | --- |
| `KEYSTORE_BASE64` | Isi file keystore `.jks` yang dikodekan ke Base64 | `YOUR_BASE64_ENCODED_KEYSTORE` |
| `KEYSTORE_PASSWORD` | Kata sandi keystore | `YOUR_KEYSTORE_PASSWORD` |
| `KEY_ALIAS` | Nama alias kunci penandatanganan | `YOUR_KEY_ALIAS` |
| `KEY_PASSWORD` | Kata sandi kunci alias | `YOUR_KEY_PASSWORD` |

Jika salah satu secret belum diisi, tahap release dilewati secara aman dan build debug tetap berjalan normal.

## Lisensi

Proyek ini menggunakan lisensi MIT. Lihat file [LICENSE](LICENSE) untuk detail lengkap.
