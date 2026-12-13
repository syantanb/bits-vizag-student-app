# Release notes

## 1.2.1 · build 4

- Adds an explicit warning acknowledgment before ECAP login.
- Checks the student form destination and method before entering credentials. Rejects partial and conflicting attendance identifiers.
- Clears browser state after renderer loss and validates attendance notification identifiers.
- Uses independent book and coastal artwork. Keeps the adaptive charts, report tables, themes and Attendance Guard.
- Separates development installs from production. Existing debug-signed installations with the original package cannot be upgraded in place using the production key.

ECAP still uses HTTP. Encrypted file backup and restore require Android 8 or newer. Portal availability and empty reports depend on the college.
