# Local recovery milestone review

Reviewed November 29, 2026, `0.1.1-local-preview`.

## Issues

No blocking issue found for the local preview after reviewing authenticated
archive parsing, bounded allocations/work factor, key handling, provider failures,
editor/save gating, fresh-ID import and atomic failure behavior. This is not a
daily-use synchronization release. Interactive system picker/password-dialog
testing, broader lifecycle/full-disk/corruption checks, and recovery from an
unopenable local notebook without another working installation remain open.

## Improvements

Backups use an independent passphrase and random salt/nonce; file metadata is
authenticated. Whole-file authentication and validation precede any note insert.
Import uses fresh IDs and one transaction, never replacement writes. Export
requires exact read-back before acknowledging success. Recovery work runs off the
UI thread; the active editor must be closed and editing stays blocked during it.
Passphrases are not saved into activity state. File/record bounds reject rather
than truncate. No new dependency, database schema change, network permission,
website change, or production deployment is involved.

## Summary

Debug APK, instrumentation APK, 17 JVM tests, and Android lint passed (zero errors;
dependency-update notices remain). Direct instrumentation passed all four tests
on Pixel 6a / Android 17, preserving the installed application afterward. These
include the original encryption/key checks, independent Python/Unicode archive
recovery into a fresh encrypted test database, existing-note preservation, forced
batch-insert rollback, and real content-resolver encrypted file round-trip.
The temporary synthetic external document was removed by its test. `adb install
-r` updated the app and it launched successfully. Native APK alignment passed.
