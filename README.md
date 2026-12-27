# PartFinder

An Android app built with **Kotlin**, **Jetpack Compose**, and **Material 3** for searching electronic components, comparing specs and distributor offers across **DigiKey** and **Mouser**, and managing Bills of Materials (BOMs).

## Download (Android APK)

[![Download APK](https://img.shields.io/badge/Download-PartFinder%20v0.1.0%20APK-0061A4?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Matthew-B549/partFinder/releases/download/v0.1.0/partFinder-v0.1.0.apk)

- **Direct APK Download:** [partFinder-v0.1.0.apk](https://github.com/Matthew-B549/partFinder/releases/download/v0.1.0/partFinder-v0.1.0.apk) (Android 8.0+ / API 26+)
- **All Releases:** [GitHub Releases](https://github.com/Matthew-B549/partFinder/releases/latest)

**Quick Install on Android:**
1. Tap the download button above on your Android phone or tablet.
2. Open the downloaded `.apk` file from your notifications or Files app.
3. Tap **Install** (if prompted, enable *Install unknown apps* for your browser or Files app).

## Features
- **Component Search:** Search electronic parts by MPN, keyword, or specs with unified results merged across DigiKey and Mouser.
- **Part Details & Replacements:** View normalized footprints, technical parameters, pricing/stock offers, datasheets, and in-stock replacement suggestions.
- **Side-by-Side Compare:** Select multiple components to compare key specs, pricing, and availability side by side.
- **BOM Projects:** Create and manage Bills of Materials locally in Room to organize parts for hardware projects.
- **Flexible Data Sources (`Settings`):**
  - **Direct API (On-Device):** Enter your DigiKey Client ID/Secret and/or Mouser API Key directly in the app (stored privately in on-device `SharedPreferences`, never hardcoded in the APK).
  - **Mock Catalog:** Test the full UI offline without API keys.
  - **Backend Proxy:** Optionally route requests through the included Node.js/Express proxy in [`backend/`](backend/README.md).

## Tech Stack
- **UI:** Jetpack Compose + Material 3 + Navigation Compose
- **Architecture:** MVVM + Repository pattern
- **Local Persistence:** Room (component cache, compare list, BOM projects)
- **Networking & Serialization:** Retrofit + OkHttp + Kotlinx Serialization
- **Images:** Coil

## Build from Source
```bash
./gradlew assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
