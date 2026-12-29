# BITS Vizag Student App

<img src="docs/bits-vizag-crest.png" width="96" height="96" alt="Official BITS Vizag crest">

Check attendance, grades and schedules from your own BITS Vizag ECAP account on Android or iPhone. This independent student project has no college endorsement.

## Downloads

| Android 7.0+ | iPhone · iOS 17+ |
|:---:|:---:|
| **Android 1.2.7** | **Ocean Edition 2.0 (5)** |
| [**Download APK ↓**](https://github.com/syantanb/bits-vizag-student-app/releases/download/v1.2.7/BITS-Vizag.apk) | [**Download IPA ↓**](https://github.com/syantanb/bits-vizag-student-app/releases/download/ios-v2.0/BITS-Vizag-iOS-Unsigned.ipa) |
| Signed APK · [SHA-256](https://github.com/syantanb/bits-vizag-student-app/releases/download/v1.2.7/BITS-Vizag.apk.sha256) | Unsigned IPA · [SHA-256](https://github.com/syantanb/bits-vizag-student-app/releases/download/ios-v2.0/BITS-Vizag-iOS-Unsigned.ipa.sha256) |
| [Android release notes](https://github.com/syantanb/bits-vizag-student-app/releases/tag/v1.2.7) | [iOS release notes](https://github.com/syantanb/bits-vizag-student-app/releases/tag/ios-v2.0) |

[![Add to AltStore](docs/add-to-altstore.svg)](https://syantanb.github.io/bits-vizag-student-app/#altstore)

On your iPhone, follow the button to the [download page](https://syantanb.github.io/bits-vizag-student-app/#altstore), then tap **Add to AltStore** to open AltStore Classic. Each user signs their own copy. Safari cannot install the unsigned IPA directly.

> **Unencrypted login.** ECAP uses HTTP. People on the network may read or change passwords, session traffic and records. The app cannot authenticate the server over HTTP. Skip sign-in if you cannot accept that risk.

## What you can do

- Switch between monthly, period and cumulative attendance. Send the “Exclude other subjects” selection to ECAP and compare subjects against your target.
- Review grades, calendar, timetable, assignments and profile information as available from ECAP. Use the portal menu for other authorized services.
- Turn on Attendance Guard to keep encrypted local snapshots, compare matching date ranges, review changes and export PDF or CSV reports. Reminders require notification permission. Refresh needs an active session.
- Adjust the theme and view reports as charts or tables. An empty response or a portal error can limit what appears.

<img src="docs/attendance-redesign.png" width="260" alt="Synthetic two-subject attendance chart"> <img src="docs/adaptive-411.png" width="310" alt="Synthetic test of Attendance Guard controls">

Both Android previews show test fixtures with fictional data.

## Install on Android

1. Download the [APK](https://github.com/syantanb/bits-vizag-student-app/releases/download/v1.2.7/BITS-Vizag.apk) and its [checksum](https://github.com/syantanb/bits-vizag-student-app/releases/download/v1.2.7/BITS-Vizag.apk.sha256). From the download folder, run `sha256sum -c BITS-Vizag.apk.sha256` or compare the output of PowerShell `Get-FileHash -Algorithm SHA256 .\BITS-Vizag.apk` with the checksum.
2. Review the [APK scan report](https://www.virustotal.com/gui/file/20800f52506dcc9d26a58066d29b5da499f0958e84c532b2dd09aa04440a73a8). If the checksum differs or Android flags the file, stop the installation.
3. Use an updated Android System WebView and an internet connection. Back up Attendance Guard before removing a test build. Different signing certificates block in-place updates. Encrypted export and restore require Android 8 or later.

To check the Android signing certificate, run `apksigner verify --print-certs BITS-Vizag.apk`. Expected certificate SHA-256 is `50f053846c0c4e1b0e85a33cdb20b706526309329d47042387d475104009fbab`.

## Install on iPhone

1. Install AltServer and AltStore Classic following the official [Windows](https://faq.altstore.io/altstore-classic/how-to-install-altstore-windows) or [Mac](https://faq.altstore.io/altstore-classic/how-to-install-altstore-macos) guide. Follow the trust and Developer Mode prompts. Keep AltServer running over USB or on the same Wi-Fi network with Wi-Fi sync enabled.
2. Use [Add to AltStore](https://syantanb.github.io/bits-vizag-student-app/#altstore) on the website or open **AltStore Classic → Sources → +**, paste this URL and confirm **Add Source**.

   ```text
   https://github.com/syantanb/bits-vizag-student-app/releases/download/ios-v2.0/altstore.json
   ```

3. Open **BITS Vizag Ocean Edition**, choose **BITS Vizag → Get** and follow the signing prompts. Keep Apple credentials and verification codes private. Use only your ECAP login inside BITS Vizag.
4. Free Apple Account profiles expire after seven days. Use **My Apps → Refresh All** before expiry while connected to AltServer. See [refresh help](https://faq.altstore.io/altstore-classic/altserver) and [Apple account limits](https://developer.apple.com/help/account/basics/about-your-developer-account).

**Manual alternative** — Save the [IPA](https://github.com/syantanb/bits-vizag-student-app/releases/download/ios-v2.0/BITS-Vizag-iOS-Unsigned.ipa) to Files, then select it under **AltStore Classic → My Apps → +**. The [IPA checksum](https://github.com/syantanb/bits-vizag-student-app/releases/download/ios-v2.0/BITS-Vizag-iOS-Unsigned.ipa.sha256) is available for verification.

## Android build and test

This repository contains the Android source and the downloads website. The iOS app is built separately from a private development branch. Use the IPA asset for iPhone.

Install JDK 17, Android SDK platform 36 and build tools 35.0.0 and 36.0.0. Set ANDROID_HOME or use a private local.properties. On Windows use gradlew.bat.

```sh
./gradlew testDebugUnitTest testReleaseUnitTest lintRelease assembleDebug
./gradlew assembleRelease bundleRelease :app:releaseInventory
python3 tools/check.py app/build/outputs/apk/release/app-release-unsigned.apk
```

Put aapt on PATH. The last check sends only public Maven coordinates to OSV. Debug uses a separate package. Release is unsigned by default. For local signing use all four environment variables named in .env.example. Keep the keystore outside the checkout. The project does not load a .env file.

For browser tests install Playwright 1.62.1 locally, set CHROMIUM to the browser executable and run `node app/src/test/ecap.spec.cjs`. The test intercepts network requests. Run `./gradlew connectedDebugAndroidTest` with an unlocked disposable Android test device. Tests never need an ECAP account.

## Android architecture and support

Kotlin, Compose Material 3 and coroutines drive the interface. A restricted Android WebView runs the bundled ECAP adapter. Android Keystore, SQLite and WorkManager support optional history and reminders. No developer backend, analytics or shared API credentials are needed.

See [privacy](PRIVACY.md), [security](SECURITY.md), [release notes](CHANGELOG.md) and [contributions](CONTRIBUTING.md). Use [issues](https://github.com/syantanb/bits-vizag-student-app/issues) for non-sensitive bugs only. Include the platform, OS version, app version and fictional reproduction steps.

No open-source license has been granted for this project's original code. Third-party terms remain in effect. See [notices](THIRD_PARTY.md).
