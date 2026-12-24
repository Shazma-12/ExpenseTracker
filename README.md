## What's New in v1.1 (Offline-First)
- **Offline SQLite v4 Migration:** Added `audit_logs` and `app_meta` tables while preserving existing transactions and Udhaar records.
- **Offline JSON Backup & Restore:** Export a full JSON backup to device storage and restore it safely (with an automatic pre-restore safety snapshot).
- **CSV Export & Share:** Export transactions to `.csv` and share via `FileProvider` without needing internet access.
- **Audit Logs Viewer:** Track recent offline actions (backup, export, PIN setup, and edits).
- **App PIN Lock:** Optional local 4+ digit PIN protected with a SHA-256 hash in `SharedPreferences` (independent of device/Google account passwords).

## Download
- Latest release: **Smart Khata v1.1 (Offline-First)** (`Smart-Khata-v1.1.apk`) under GitHub Releases.
