# BITS Vizag Student App

<img src="docs/app-logo.png" width="96" height="96" alt="BITS Vizag Student App logo">

**1.2.1 · Android 7.0+ · Independent student project**

Read your own college ECAP records on Android. The project is independently maintained and has no college endorsement. The college name identifies the portal served. Artwork is original to this distribution.

> **Unencrypted login.** ECAP uses HTTP. People on the network may read or change passwords, session traffic and records. The app cannot authenticate the server over HTTP. Skip sign-in if you cannot accept that risk.

## What you can do

- Switch between monthly, period and cumulative attendance. Send the “Exclude other subjects” selection to ECAP and compare subjects against your target.
- Review grades, calendar, timetable, assignments and profile information as available from ECAP. Use the portal menu for other authorized services.
- Turn on Attendance Guard to keep encrypted local snapshots, compare matching date ranges, review changes and export PDF or CSV reports. Reminders require notification permission. Refresh needs an active session.
- Adjust the theme and view reports as charts or tables. An empty response or a portal error can limit what appears.

<img src="docs/attendance-redesign.png" width="260" alt="Synthetic two-subject attendance chart"> <img src="docs/adaptive-411.png" width="310" alt="Synthetic test of Attendance Guard controls">

Both images show test fixtures with fictional data.

## Download and verify

Open the [latest published release](https://github.com/syantanb/bits-vizag-student-app/releases/latest) and download BITS-Vizag.apk and BITS-Vizag.apk.sha256. If no release is listed, no public build is available. Compare the checksum using `sha256sum -c BITS-Vizag.apk.sha256` or PowerShell `Get-FileHash .\BITS-Vizag.apk`. Verify the signing certificate with Android SDK `apksigner verify --print-certs BITS-Vizag.apk`.

Expected certificate SHA-256 is `50f053846c0c4e1b0e85a33cdb20b706526309329d47042387d475104009fbab`.

Open the verified file, permit installation from that source only if prompted, then disable the permission. A different signing certificate blocks in-place updates. Preserve a verified encrypted backup before removing an old test build. Encrypted export and restore need Android 8+. Use an updated Android System WebView and internet access.

## Build and test

Install JDK 17, Android SDK platform 36 and build tools 35.0.0 and 36.0.0. Set ANDROID_HOME or use a private local.properties. On Windows use gradlew.bat.

```sh
./gradlew testDebugUnitTest testReleaseUnitTest lintRelease assembleDebug
./gradlew assembleRelease bundleRelease :app:releaseInventory
python3 tools/check.py app/build/outputs/apk/release/app-release-unsigned.apk
```

Put aapt on PATH. The last check sends only public Maven coordinates to OSV. Debug uses a separate package. Release is unsigned by default. For local signing use all four environment variables named in .env.example. Keep the keystore outside the checkout. The project does not load a .env file.

For browser tests install Playwright 1.62.1 locally, set CHROMIUM to the browser executable and run `node app/src/test/ecap.spec.cjs`. The test intercepts network requests. Run `./gradlew connectedDebugAndroidTest` with an unlocked disposable Android test device. Tests never need an ECAP account.

## Architecture and support

Kotlin, Compose Material 3 and coroutines drive the interface. A restricted Android WebView runs the bundled ECAP adapter. Android Keystore, SQLite and WorkManager support optional history and reminders. No developer backend, analytics or shared API credentials are needed.

See [privacy](PRIVACY.md), [security](SECURITY.md), [release notes](CHANGELOG.md) and [contributions](CONTRIBUTING.md). Use [issues](https://github.com/syantanb/bits-vizag-student-app/issues) for non-sensitive bugs only. Include the Android version, app version and fictional reproduction steps.

No open-source license has been granted for this project's original code. Third-party terms remain in effect. See [notices](THIRD_PARTY.md).
