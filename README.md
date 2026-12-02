<div align="center">
  <img src="assets/app_icon_readme.png" alt="LokaScan" width="120" />

  # LokaScan

  **Offline Android document scanner with local page editor, atomic MediaStore PDF export, and bundled on-device Latin OCR without internet permission.**

  [![Version](https://img.shields.io/badge/Version-v1.2.1-2F5D50.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![Platform](https://img.shields.io/badge/Platform-Android%2010%2B-10b981.svg?style=flat-square&logo=android&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Architecture](https://img.shields.io/badge/Arch-arm64--v8a-8b5cf6.svg?style=flat-square&logo=arm&logoColor=white)](https://github.com/zerabyte88/LokaScan/releases)
  [![Engine](https://img.shields.io/badge/Engine-Kotlin%20%7C%20Jetpack%20Compose-6366f1.svg?style=flat-square)](https://github.com/zerabyte88/LokaScan/releases)
  [![License](https://img.shields.io/badge/License-MIT-f59e0b.svg?style=flat-square&logo=open-source-initiative&logoColor=white)](LICENSE)

  [Download APK](https://github.com/zerabyte88/LokaScan/releases/latest) • [Features](#features) • [Privacy](#privacy) • [Tech Stack](#tech-stack) • [Permissions](#permissions) • [Build](#build-from-source) • [License](#license)
</div>

---

## Overview

LokaScan is a lightweight, offline-first Android document scanner built in Kotlin and Jetpack Compose. Capture multi-page paper documents, adjust rotation, filters, and page order locally, export clean A4 PDFs directly to `Downloads`, and copy extracted text with bundled on-device OCR.

Your documents stay strictly on your device with zero network permissions, zero telemetry, zero accounts, and zero cloud uploads.

---

## Features

### Hybrid Document Scanner & Local Page Editor

- **Capture, Crop & Built-In Scanner Filters**: Uses Google ML Kit Document Scanner in `SCANNER_MODE_BASE_WITH_FILTER` for automatic document detection, manual 4-corner perspective adjustment, scanner filters, and gallery import (up to 50 pages per capture).
- **Multi-Session Page Appending**: Add more scanned pages directly into the active document session at any time without losing existing pages.
- **On-Device Page Editor Sheet**: Tap any A4 page card to inspect a live preview, switch between **6 native document filters** (*Original*, *Color Enhance*, *Grayscale*, *Document Contrast*, *Black & White*, and *Warm Paper*), rotate in 90-degree steps, reorder pages left or right, or delete individual pages.
- **Warm Paper & Ink Compose UI**: Edge-to-edge Jetpack Compose workspace with full Light and Dark themes, tabular monospace page numbering, and accessible touch targets.

### Settings, Localization & About App

- **Live Indonesian & English Switcher**: Switch between **Bahasa Indonesia (ID)** and **English (EN)** in Settings with immediate UI updates and local persistence via `SharedPreferences` (without losing active scanned pages).
- **About App & License Viewer**: Displays dynamic app version and build number from `PackageManager`, an in-app MIT License viewer, and developer links.

### Local PDF Export

- **Zero-Permission `Downloads` Save**: Writes multi-page PDF files directly into the shared `Downloads` folder using Android's native `MediaStore.Downloads` API (`minSdk = 29`).
- **Atomic Writes**: Uses `IS_PENDING = 1` during export and removes incomplete rows on error or cancellation so corrupted PDFs are never left behind.
- **Smart Export Pipeline**: Stream-copies the original scanner PDF when no local edits were made, or renders transformed pages into crisp portrait/landscape A4 PDFs using native `android.graphics.pdf.PdfDocument` when rotated, filtered, reordered, deleted, or appended.

### On-Device OCR

- **Bundled Offline Latin Text Recognition**: Powered by `com.google.mlkit:text-recognition:16.0.1` bundled directly in the APK so text recognition works immediately offline.
- **Single-Page & Full-Document Extraction**: Extract text from an individual page or across every page (respecting current rotation, filter, and page order) into an editable bottom sheet with tabular character counts and one-tap clipboard copy.

---

## Privacy

- **Zero Network Access**: Both `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` are explicitly stripped from the merged manifest via `tools:node="remove"` and enforced in CI on every commit.
- **No Camera or Storage Permissions**: Scanning is delegated through the system/Play Services document scanner intent and PDF output uses scoped `MediaStore.Downloads`, requiring zero runtime permissions.
- **No Cloud Backup**: `android:allowBackup="false"` disables automatic cloud backup of local app data.
- **On-Device Processing Note**: Document scanning and OCR run locally on the device; the ML Kit Document Scanner module is supplied on-device via Google Play Services.

---

## Tech Stack

<div align="center">

| Layer | Package / Tool | Role |
| :---: | :---: | :---: |
| **Language & UI** | Kotlin, Jetpack Compose (BOM `2025.02.00`), Material 3 | Edge-to-edge adaptive Light/Dark interface |
| **State & Lifecycle** | `lifecycle-viewmodel-compose`, Kotlin Coroutines & `StateFlow` | Unidirectional UI state and cancellation-safe IO |
| **Document Scanner** | `play-services-mlkit-document-scanner:16.0.0-beta1` | Auto-crop, manual 4-corner adjustment, scanner filters, gallery import |
| **On-Device OCR** | `com.google.mlkit:text-recognition:16.0.1` | Bundled offline Latin OCR model |
| **Image & PDF Engine** | Android `BitmapFactory`, `Matrix`, `ColorMatrix`, `PdfDocument` | Native zero-bloat filtering, rotation, and A4 PDF rendering |
| **Storage Export** | Android `MediaStore.Downloads` (`IS_PENDING`) | Scoped, atomic local PDF saving |
| **Build System** | Gradle `9.9.3`, AGP `9.5.3`, R8 Full Mode | Compact 64-bit (`arm64-v8a`) builds |

</div>

---

## Permissions

LokaScan requests **zero runtime or network permissions**.

<div align="center">

| Permission | Status | Reason |
| :--- | :---: | :--- |
| `android.permission.INTERNET` | **Removed** (`tools:node="remove"`) | Strictly offline; verified in CI against merged manifest |
| `android.permission.ACCESS_NETWORK_STATE` | **Removed** (`tools:node="remove"`) | No network state probing; verified in CI |
| `android.permission.CAMERA` | **Not requested** | Delegated via ML Kit Document Scanner intent |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | **Not requested** | Scoped `MediaStore.Downloads` on Android 10+ (`minSdk = 29`) |

</div>

---

## Build from Source

### Prerequisites

- JDK 21 (or JDK 17+)
- Android SDK (API 35) configured via `ANDROID_HOME` or git-ignored `local.properties`

### Local Debug Build & Unit Tests

```bash
# Clone the repository
git clone https://github.com/zerabyte88/LokaScan.git
cd LokaScan

# Run unit tests and build the 64-bit debug APK
./gradlew testDebugUnitTest assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK (`arm64-v8a`, application ID `com.phantek.gemini.alhena`) is output to `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions CI/CD

Workflow [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml) runs automatically on `push` (`main`, `master`, `v*` tags), `pull_request`, and `workflow_dispatch`:

1. Runs `./gradlew testDebugUnitTest assembleDebug --no-daemon`.
2. Fails the build if the merged debug manifest contains `INTERNET` or `ACCESS_NETWORK_STATE`.
3. Fails the build if the APK `lib/` directory contains any ABI other than `arm64-v8a`.
4. Uploads `lokascan-debug-apk` as a workflow artifact.

#### Optional Signed Release APK & GitHub Releases

On `push` (`main`, `master`, `v*`) and `workflow_dispatch`, CI builds a minified signed release APK (`LokaScan-v1.2.1-arm64-v8a.apk` + `.sha256`, `com.phantek.gemini.alhena`), uploads it as `lokascan-release-apk`, and publishes the raw `.apk` and `.sha256` directly to **GitHub Releases** when all 4 GitHub Repository Secrets are configured (never store real credentials in the repository):

<div align="center">

| Secret Name | Purpose | Placeholder Example |
| :--- | :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` signing keystore | `YOUR_BASE64_ENCODED_KEYSTORE` |
| `KEYSTORE_PASSWORD` | Keystore password | `YOUR_KEYSTORE_PASSWORD` |
| `KEY_ALIAS` | Signing key alias | `YOUR_KEY_ALIAS` |
| `KEY_PASSWORD` | Signing key password | `YOUR_KEY_PASSWORD` |

</div>

If any secret is unset, the release signing step is skipped cleanly while unit tests and the debug APK continue normally.

---

## License

This project is open-source software licensed under the **[MIT License](LICENSE)**.
