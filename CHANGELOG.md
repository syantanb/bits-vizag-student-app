# Release notes

## Android 1.2.6 · build 9

- Sign in, Retry and the keyboard Done key now start ECAP login directly with valid input. The HTTP notice is inline, with no pop-up or acknowledgment required.
- The college still uses unencrypted HTTP. Anyone on the same network may be able to read or change login details and records.

## Android 1.2.5 · build 8

- Home and Attendance automatically request **Till now** from ECAP. You can still choose Monthly, Period and Exclude other subjects.
- The sign-in page has a simpler layout. Tap Sign in to review the connection notice and choose Continue or Cancel. The HTTP checkbox is gone.
- You can take screenshots and record your screen. Check captures for private information before sharing.
- Attendance Guard continues to use dated Period reports for history and comparison.

Install over your existing signed app to keep your settings and Attendance Guard history. Android 7 or later is required.

The college portal uses unencrypted HTTP. Others on the network may read or change credentials, sessions and records.

## Android 1.2.4 · build 7

- Home and Attendance open with **Till now** and fetch the cumulative ECAP report without requiring a semester start date.
- Monthly, Period and Exclude other subjects remain available. Attendance Guard uses separate Period reports for dated comparisons.
- Android screenshots and screen recording are enabled. Check captures for personal information before sharing.

Install over an existing signed copy to keep your local settings and Attendance Guard history. Android 7 or later is required.

ECAP uses unencrypted HTTP. Credentials, sessions and reports can be read or changed in transit.

## 1.2.2 · build 5

- Uses the official BITS Vizag crest in the Android launcher and app header, matching the website and GitHub preview.
- Restores the campus photograph on the sign-in screen and dashboard.

## 1.2.1 · build 4

- Adds an explicit warning acknowledgment before ECAP login.
- Checks the student form destination and method before entering credentials. Rejects partial and conflicting attendance identifiers.
- Clears browser state after renderer loss and validates attendance notification identifiers.
- Uses independent book and coastal artwork. Keeps the adaptive charts, report tables, themes and Attendance Guard.
- Separates development installs from production. Existing debug-signed installations with the original package cannot be upgraded in place using the production key.

ECAP still uses HTTP. Encrypted file backup and restore require Android 8 or newer. Portal availability and empty reports depend on the college.
