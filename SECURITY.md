# Security

Use the latest signed release. Earlier test builds are unsupported.

## Report privately

Use [GitHub private vulnerability reporting](https://github.com/syantanb/bits-vizag-student-app/security/advisories/new) for this repository. If unavailable, request a private channel from the maintainer without posting details. Do not include real credentials, cookies, student information, portal HTML, unredacted logs or screenshots. Provide the affected version, Android version, impact and minimal synthetic reproduction. Allow time for investigation and a coordinated fix.

Do not test other accounts or college systems. Reproduce issues locally using synthetic fixtures. If you exposed a credential, contact the issuer immediately for rotation and session revocation. Deleting a commit cannot revoke a secret.

## Trust boundaries

The college authenticates users and controls access. The app checks profile identity and attendance identifiers. These client checks cannot establish server authorization. Never use the app for another person's account.

The portal currently requires HTTP on a single host. Network attackers can read or alter login, session and reports. WebView navigation restrictions and local encryption cannot secure transport. The college must provide a supported HTTPS endpoint. Do not rely on local evidence as independent proof of college records.

Report signing-key exposure immediately. Release keys belong outside Git and CI. Verify the certificate fingerprint and checksum before installing.
