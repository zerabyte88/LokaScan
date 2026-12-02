<div align="center">
  <img src="assets/app_icon_readme.png" alt="LokaScan" width="120" />

  # LokaScan

  **Offline Android document scanner for creating PDFs and copying text without internet access.**

  [![Version](https://img.shields.io/badge/Version-v1.3.0-2F5D50.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![Platform](https://img.shields.io/badge/Platform-Android%2010%2B-10b981.svg?style=flat-square&logo=android&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Architecture](https://img.shields.io/badge/Arch-arm64--v8a-8b5cf6.svg?style=flat-square&logo=arm&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Engine](https://img.shields.io/badge/Engine-Kotlin%20%7C%20Jetpack%20Compose-6366f1.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![License](https://img.shields.io/badge/License-MIT-f59e0b.svg?style=flat-square&logo=open-source-initiative&logoColor=white)](LICENSE)

  [Download APK](https://github.com/zerabyte88/LokaScan/releases) • [Features](#features) • [Privacy](#privacy) • [Tech Stack](#tech-stack) • [Permissions](#permissions) • [Build](#build-from-source) • [License](#license)
</div>

---

## Overview

LokaScan is a simple Android app for scanning paper documents completely offline. Scan multiple pages, adjust filters and page order, save them as a PDF, or copy text directly from your pages.

Everything runs on your phone, no internet connection, no account, and no cloud uploads.

---

## Features

### Scan & Edit Pages

- **Multi-Page Scanning**: Scan documents with automatic edge detection, manual corner adjustment, or import images from your gallery (up to 50 pages per scan).
- **Add More Pages**: Append new pages to an existing scan at any time without starting over.
- **Filters & Batch Apply**: Choose from 6 filters (*Original*, *Bright*, *Grayscale*, *Document*, *B & W*, *Warm*), with **Apply to all** to update every page at once.
- **Arrange & Rotate**: Rotate pages in 90° steps, reorder pages by dragging or using buttons, and delete individual pages.
- **Accidental-Exit Protection**: Confirmation dialogs ask before rescanning, clearing, or leaving unsaved pages.

### Save as PDF

- **Two File Size Options**: Choose **Standard** for sharp prints and archives, or **Compact** for smaller files that are easier to share.
- **Flexible Save Folder**: Saves to `Documents/LokaScan` by default, or to any folder you choose in Settings.
- **Quick Open & Share**: Open or share the PDF right after saving.

### Copy Text (OCR)

- **Offline Text Recognition**: Read text from a single page or the entire document without an internet connection.
- **Edit Before Copying**: Review or edit the detected text and copy it to your clipboard in one tap.

### Settings

- **Languages**: Switch between **Bahasa Indonesia** and **English** at any time without losing your current scan.
- **Themes**: Choose **Auto**, **Light**, **Dark**, or **Deep Dark** (pure black for AMOLED screens).
- **Save Location & App Info**: Pick your PDF save folder and view the app version and open-source licenses.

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
| **Image & PDF Engine** | Android `BitmapFactory`, `Matrix`, `ColorMatrix`, `PdfDocument` | Filtering, rotation, and A4 PDF rendering |
| **File Saving** | Android `MediaStore.Files` & Storage Access Framework | Saves to `Documents/LokaScan` or a user-chosen folder |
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

On `push` (`main`, `master`, `v*`) and `workflow_dispatch`, CI builds a signed release APK (`LokaScan-v1.3.0-arm64-v8a.apk` and `.sha256`), uploads it as `lokascan-release-apk`, and publishes it to **GitHub Releases** as a **pre-release** (not marked as Latest) when all 4 repository secrets are configured:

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
