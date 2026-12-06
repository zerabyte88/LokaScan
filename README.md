<div align="center">
  <img src="assets/app_icon_readme.png" alt="LokaScan" width="120" />

  # LokaScan

  **Offline Android document scanner and PDF toolkit for scanning, editing, and converting files without internet access.**

  [![Version](https://img.shields.io/badge/Version-v1.6.1-1D5FD6.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![Platform](https://img.shields.io/badge/Platform-Android%2010%2B-10b981.svg?style=flat-square&logo=android&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Architecture](https://img.shields.io/badge/Arch-arm64--v8a-8b5cf6.svg?style=flat-square&logo=arm&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Engine](https://img.shields.io/badge/Engine-Kotlin%20%7C%20Jetpack%20Compose-6366f1.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![License](https://img.shields.io/badge/License-MIT-f59e0b.svg?style=flat-square&logo=open-source-initiative&logoColor=white)](LICENSE)

  [Download APK](https://github.com/zerabyte88/LokaScan/releases) • [Features](#features) • [Privacy](#privacy) • [Tech Stack](#tech-stack) • [Permissions](#permissions) • [Build](#build-from-source) • [License](#license)

  **English** | [Bahasa Indonesia](README.id.md)
</div>

---

## Overview

LokaScan is a simple Android app for scanning paper documents and working with PDFs completely offline. Scan multiple pages, adjust filters, add watermarks, combine ID cards on one A4 page, merge, split, or rearrange existing PDFs, lock or unlock PDFs with a password, add your signature, reduce file size, copy text from documents, or convert PDFs to Word and images.

Everything runs on your phone, with no internet connection, no account, and no cloud uploads.

---

## Features

### Home & Recent Files

- **Customizable Quick Tools**: Open your favorite tools right from the top of the home screen, or tap **Features** to view all 12 tools in one unified screen where you can tap to open any tool, hold and drag to reorder up to 8 home shortcuts, drag down to remove, or drag up to add or swap.
- **Recent Files & Search**: Reopen, share, or remove your recently saved PDF and Word files from the home screen, or tap **Recents** to search and filter up to 50 recent files by filename or folder, with a confirmation prompt before clearing history.
- **Share to LokaScan**: Share PDFs or photos directly to LokaScan from other apps (such as WhatsApp, Files, or Gallery) to create a PDF, extract text, merge, split, unlock, sign, or edit right away.
- **Quick Scan & App Shortcuts**: Tap the `+` button at the bottom of the screen to scan immediately, or long-press the LokaScan launcher icon to jump directly into **Scan document**, **ID Card Mode**, or **Extract text (OCR)**.

### Scan, Edit & Save PDF

- **Multi-Page Scanning**: Scan documents with automatic edge detection, manual corner adjustment, or import images from your gallery (up to 50 pages per scan).
- **Add More Pages**: Append new pages to an existing scan at any time without starting over.
- **Filters & Batch Apply**: Choose from 6 filters (*Original*, *Bright*, *Grayscale*, *Document*, *B & W*, *Warm*), with **Apply to all** to update every page at once.
- **Arrange & Rotate**: Rotate pages in 90° steps, reorder pages by dragging or using buttons, and delete individual pages with undo support.
- **Compact Save PDF Sheet**: Configure quality (**Standard** or **Small**), page layout (**Standard** or **ID Card**), paper size (**A4**, **F4 / Folio**, or **Fit image**), optional diagonal watermarks (with quick date presets), and **Enable text search** (embeds OCR text so you can search and copy text inside the PDF) from a single grouped bottom sheet.
- **Flexible Save Folders**: Saves PDFs to `Documents/LokaScan` and images to `Pictures/LokaScan` by default, or to any custom folders you choose in Settings.

### PDF Tools & Conversion

- **Add Watermark to Existing PDF**: Place a repeating diagonal watermark on any PDF saved on your phone without changing the original file.
- **Merge PDF**: Combine multiple PDF files into one and arrange the file order before saving, using low-memory scratch storage while keeping original text sharp.
- **Reorder PDF Pages**: Open an existing PDF to rearrange pages, rotate 90°, or remove unwanted pages and save as a new file.
- **Compress PDF**: Make large PDF files smaller with **Light**, **Medium (Recommended)**, or **Extreme** compression and see the size before and after saving.
- **PDF to Images**: Save every page of a PDF as a JPEG image in `Pictures/LokaScan` or your chosen custom image folder.
- **PDF to Word (`.docx`)**: Turn a PDF (including scanned pages) into an editable Word document saved directly on your phone.
- **Protect & Unlock PDF**: Lock any PDF with a password (AES-128 encryption), or save an unlocked copy of a password-protected PDF when you know its password.
- **Split PDF**: Extract specific pages or page ranges (such as `1-3, 5`) into a new PDF while keeping original text sharp.
- **Quick Signature**: Draw and save your handwritten signature locally in black or pen blue ink, then drag and resize it onto any PDF page to save a signed copy.

### Extract Text

- **From Camera, Photo, or PDF**: Read text from newly scanned pages, saved photos, or PDF files without opening the PDF editor.
- **Edit, Copy & Share**: Review or edit the detected text, copy it to your clipboard, or share it in one tap.

### Settings

- **Languages**: Switch between **Bahasa Indonesia** and **English** at any time without losing your current scan.
- **Themes**: Choose **Automatic**, **Light**, **Dark**, or **Deep Dark** (pure black for AMOLED screens) in the Cobalt Ink palette.
- **Storage & Cache**: Pick separate custom save folders for PDFs and exported images, clear temporary cache in one tap while keeping saved files and active sessions safe, and rely on automatic background cleanup of stale cache files on startup.
- **App Info**: View the app version, build number, and open-source licenses.

---

## Privacy

- **No Internet Access**: Network permissions are removed from the app and verified automatically on every build.
- **No Camera or Storage Prompts**: Scanning uses Android's built-in document scanner and PDF saving uses Android's built-in document folder support, so no extra permissions are needed.
- **No Accounts or Cloud Backup**: Documents stay on your device, and automatic cloud backup is turned off.
- **Local Processing**: Scanning and text recognition run on your phone (the document scanner module is supplied on-device by Google Play Services).

---

## Tech Stack

<div align="center">

| Layer | Package / Tool | Role |
| :---: | :---: | :--- |
| **Language & UI** | Kotlin, Jetpack Compose (BOM `2025.02.00`), Material 3 | UI with Auto, Light, Dark, and Deep Dark themes |
| **State & Lifecycle** | `lifecycle-viewmodel-compose`, Kotlin Coroutines, `StateFlow` | UI state and background file work |
| **Document Scanner** | `play-services-mlkit-document-scanner:16.0.0-beta1` | Edge detection, corner adjustment, and gallery import |
| **On-Device OCR** | `com.google.mlkit:text-recognition:16.0.1` | Offline Latin text recognition |
| **Image & PDF Rendering** | Android `BitmapFactory`, `Matrix`, `ColorMatrix`, `PdfDocument`, `PdfRenderer` | Filtering, rotation, ID Card layout, watermarks, and PDF-to-JPEG rendering |
| **Lossless PDF Tools** | `com.tom-roush:pdfbox-android:2.0.27.0` (Apache 2.0) | Offline lossless PDF merge, split, page reorder/rotate, image recompression, AES-128 password lock and unlock, signature stamping, and digital text extraction |
| **Word (`.docx`) Writer** | Built-in JVM `java.util.zip.ZipOutputStream` | Lightweight OOXML `.docx` generation with zero extra dependencies |
| **File Saving** | Android `MediaStore` (`Files` & `Images`) & Storage Access Framework | Saves to `Documents/LokaScan`, `Pictures/LokaScan`, or user-chosen folders |
| **Build System** | Gradle `9.9.3`, AGP `9.5.3`, R8 | 64-bit (`arm64-v8a`) APK builds |

</div>

---

## Permissions

LokaScan requests **no runtime or network permissions**.

<div align="center">

| Permission | Status | Reason |
| :--- | :---: | :--- |
| `android.permission.INTERNET` | **Removed** (`tools:node="remove"`) | Offline only; verified in CI |
| `android.permission.ACCESS_NETWORK_STATE` | **Removed** (`tools:node="remove"`) | No network checks; verified in CI |
| `android.permission.CAMERA` | **Not requested** | Handled by the document scanner intent |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | **Not requested** | Uses `Documents/LokaScan` and Android's folder picker (Android 10+) |

</div>

---

## Build from Source

### Prerequisites

- JDK 21 (or JDK 17+)
- Android SDK (API 35) via `ANDROID_HOME` or git-ignored `local.properties`

### Local Debug Build & Tests

```bash
git clone https://github.com/zerabyte88/LokaScan.git
cd LokaScan
./gradlew testDebugUnitTest assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK (`arm64-v8a`, application ID `com.phantek.gemini.alhena`) is written to `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions CI/CD

Workflow [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml) runs on `push` (`main`, `master`, `v*` tags), `pull_request`, and `workflow_dispatch`:

1. Runs `./gradlew testDebugUnitTest assembleDebug --no-daemon`.
2. Checks that the merged manifest has no `INTERNET` or `ACCESS_NETWORK_STATE` permissions.
3. Checks that the APK only contains `arm64-v8a` native libraries.
4. Uploads `lokascan-debug-apk` as a workflow artifact.

#### Signed Release APK (Pre-release)

On `push` (`main`, `master`, `v*`) and `workflow_dispatch`, CI builds a signed release APK (`LokaScan-v1.6.1-arm64-v8a.apk` and `.sha256`), uploads it as `lokascan-release-apk`, and publishes it to **GitHub Releases** as a **pre-release** (not marked as Latest) when all 4 repository secrets are configured:

<div align="center">

| Secret Name | Purpose | Placeholder Example |
| :--- | :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` signing keystore | `YOUR_BASE64_ENCODED_KEYSTORE` |
| `KEYSTORE_PASSWORD` | Keystore password | `YOUR_KEYSTORE_PASSWORD` |
| `KEY_ALIAS` | Signing key alias | `YOUR_KEY_ALIAS` |
| `KEY_PASSWORD` | Signing key password | `YOUR_KEY_PASSWORD` |

</div>

If any secret is unset, release signing is skipped and unit tests plus the debug APK build still run normally.

---

## License

This project is licensed under the **[MIT License](LICENSE)**.
