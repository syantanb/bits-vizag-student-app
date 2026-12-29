# Privacy and deletion

This independent Android app connects directly to the college ECAP portal. It sends your roll number, password, normal session traffic and requested filters to that portal. ECAP controls its own access, retention and server logs. HTTP permits interception and alteration. A trusted network cannot guarantee confidentiality.

The app reads your authorized profile, attendance, academic reports and portal pages. Profiles can contain sensitive contact and identity information. Live results are held in memory. The embedded browser uses cookies and may create local browser state. Signing out attempts portal logout and clears local session data and remembered credentials. Server logout can fail during an outage.

Remember login is optional. It encrypts the saved roll number and password using Android Keystore. Anyone able to use your unlocked device may use that login. Avoid it on shared devices. Use **Forget this account** on the login screen or sign out.

Attendance Guard is optional. Its SQLite history uses encrypted payloads and separate hashed account identifiers. Identifiers, settings, reminder times and some index metadata stay on the device. Notifications may contain report information. Disable alerts or revoke notification permission in Android settings. Scheduled reminders do not sign in on your behalf.

History survives logout. Delete the history in Attendance Guard settings for your account. Android's clear storage control erases all local app data, including local keys, preferences and cached reports. It cannot delete college records or external copies. Android backup is disabled.

PDF and CSV exports can contain identifying details and grades or attendance. Share only with trusted recipients. Shared PDFs are temporarily staged in a private cache. Old copies are cleaned during later shares or by clearing app storage. Encrypted backup files require your passphrase. Delete exported copies separately wherever saved, including cloud storage or messaging apps.

No advertising, analytics SDK or developer-run backend receives your data. Opening GitHub or using another app to share a file is subject to that service's policies. Report privacy concerns through [private reporting](SECURITY.md).

## Developer contact

For privacy questions or complaints about BITS Vizag Student App, email the developer, Baipalli Shyantan, at [syantan2005@gmail.com](mailto:syantan2005@gmail.com). Please do not include passwords or student records in your email.

Android allows screenshots and screen recording. Captures can include your profile, login details or academic records. Review them before sharing and delete them separately from the app.
