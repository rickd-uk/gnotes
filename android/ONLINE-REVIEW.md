# Online reader review: 0.2.0

Reviewed November 29, 2026 before handoff. This is a read-only online preview,
not the daily-use writable synchronization milestone.

## Issues

No API/storage blocker found after reviewing credential transport, MFA challenge
handling, account/epoch scoping, snapshot catch-up, privacy redaction, version
ordering, transactional cache promotion and failure cleanup. Two native Compose
screen tests remain unexecuted because the phone was locked and then disconnected.
Owner sign-in/reading confirmation is pending. Sessions are intentionally in
memory, so process restart requires sign-in; no online writes or durable outbox
are implemented. Full lifecycle, long-note performance, app-lock and dirty-data
restore recovery gates remain open for daily use.

## Improvements

The origin is fixed HTTPS with platform validation, no redirect following and no
shared cookie jar. MFA does not authorize until a session cookie is issued and
the mobile identity endpoint verifies it. Password/code arrays are cleared and
no credential/session material is persisted. Downloaded clean data has a separate
encrypted Room database, keyed partitions and atomic replacement. The editable
local notebook/backup format and schema are unchanged. Global first-key creation
is serialized across both database openers. Partial downloads are hidden; privacy
variants drop body/tags/hidden titles and every note open rechecks server access.
Read-only cache resets never stand in for future dirty-data reconciliation.

## Summary

- All 28 ordinary JVM tests passed; the opt-in live test is skipped in that run.
- The real Kotlin client separately passed integration against a temporary Go
  TLS server with synthetic accounts, MFA/TOTP and recovery codes, 205-record
  pagination, between-page privacy/deletion/new-note changes, account isolation,
  current note reads and logout. The fixture fetches a fresh TOTP at test time.
- Six direct tests passed on Pixel 6a/Android 17: encryption/key, local recovery,
  file round-trip, online-cache isolation/rollback/privacy, and credential-free
  platform HTTPS access to production returning the expected structured 401.
- Debug and instrumentation APK builds, lint (zero errors; dependency notices),
  native APK alignment, Go vet and whitespace checks passed.
- Installed with `adb install -r`; direct instrumentation retained the app/data.
  APK SHA-256: `57253534e3020f320eb0c8c1a9bb2eda48f9a612b3f7499157e1bfeb89bd50b1`.

Production note contents/credentials/keys were not accessed by testing. No server
deployment is required: the server change is an opt-in integration test only.
