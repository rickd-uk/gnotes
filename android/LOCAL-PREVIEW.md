# Local Android preview

The first application milestone is a native Kotlin/Compose notebook, separate
from the website's notes. Application ID: `dev.rickd.gnotes.preview`; launcher
name: **GNotes Preview**. Current installed build: `0.2.19-app-lock` (versionCode
22), with app data preserved. Exact device/host validation for each checkpoint is
recorded in [PROGRESS.md](../PROGRESS.md). Android 8.0/API 26 or later is required;
compile/target SDK is 36. It uses the debug signing key for
development; a durable production signing arrangement remains a release gate.

The installed recovery-proof dialog/controller is capability-gated. Production
server rc.26 provides guarded authorization for owned private/deleted recovery.
Synthetic host/device tests exercise the proof gates without writing owner notes.

## What works

- Create a note, edit its title and Markdown, return to the list, and search.
- Autosave through a single serialized writer. The newest pending full draft
  replaces earlier pending drafts; an already running commit is never canceled
  by new typing. **Saved on device** means the matching generation committed.
- Back/Done waits for the newest save. A failed save retains the editor with
  retry and explicit copy controls. Copy marks the clipboard entry sensitive.
- Room/SQLCipher storage, a random independent 256-bit database secret wrapped
  with Android Keystore AES-GCM, and an atomic envelope in no-backup storage.
- WAL with one pooled connection per notebook and explicitly verified
  `synchronous=FULL`; temporary content stays in memory. This requests SQLite's
  stronger commit durability, subject to the phone's filesystem/hardware behavior.
- No destructive migration, plaintext fallback, silent key replacement over an
  existing database, or automatic reset after an open failure. The SQLite
  corruption callback preserves files for recovery rather than deleting them.
- Light/dark themes, keyboard insets, and screenshot/recent-task protection.
- Cloud backup and device-transfer exclusions. The app never reads the production
  database key. Version 0.2.0 requests normal Internet permission for its separate
  online reader; see [ONLINE-PREVIEW.md](ONLINE-PREVIEW.md).
- **Backup** and **Restore** on the note list. Backup encrypts the complete
  committed local notebook with a separately chosen passphrase and verifies the
  selected file by reading it back. Restore authenticates/validates the entire
  file before adding independent copies in one database transaction. Existing
  notes are never overwritten; restoring a file repeatedly adds duplicates.

The editor stays in its ViewModel across ordinary activity recreation. After
process death/reboot, committed notes reopen from the database; the app returns
to the list. Text still labeled **Saving** has not been acknowledged durable.
The generation counter protects local write ordering; it is not a server revision.
This notebook has no account association or server outbox. Future account sync
must explicitly handle these local notes instead of assigning them silently.

## Limits before daily use

Use sample local notes while the remaining lifecycle checks are open. Uploading,
two-way synchronization, conflict recovery, app locking, deletion, and metadata
actions are not implemented. Online notes are read-only in a separate reader.
Local-only notes are recoverable independently only
after you explicitly save a backup and retain its passphrase. Uninstalling/clearing
app data or losing the Keystore key can lose edits newer than that backup; server
backups do not contain phone-only notes. A damaged/unopenable local notebook is
preserved; recovery into a separate notebook on the same damaged installation
remains future work. A working fresh installation can restore the portable file.

## Save and test a recovery backup

1. Finish editing and tap **Done**, then choose **Backup** on the note list.
2. Choose a location with Android's file picker. Use a strong passphrase of at
   least 12 characters and enter it twice. Wait for **Backup saved and verified**.
3. Keep the `.gnotes-android` file off the phone as well as its passphrase stored
   separately. A file stored only on the phone does not protect against losing it.
4. Test with synthetic notes: choose **Restore**, select the file, enter its
   passphrase, and choose **Restore copies**. Existing notes remain in place.

Backup is unavailable while an editor is open, so a visible unsaved draft cannot
be mistaken for exported content. Canceling after file creation can leave an empty
file; a failed/partial export is never reported as verified. Keep older verified
backups until the replacement is tested. Cloud-provider read-back checks the
selected file's bytes; it does not prove the provider's off-device replication.
Passphrases are not saved in activity state, preferences, logs, or the archive.
The backup is for this local notebook, separate from website backup formats.
It does not export the online reader's disposable cache or native session.
Version 1 rejects notebooks over 10,000 notes/16 MiB encoded payload or a field
over 4 MiB; it never truncates or skips notes to fit those limits.

Version 0.2.19 requires phone authentication before showing notes, hides the UI
when paused and locks again after backgrounding or activity recreation. Tap
**Unlock GNotes** and use the Android fingerprint/face or screen-lock prompt.
A phone screen lock is required; **Phone security settings** opens Android settings.
The unlock grant is never persisted. The owner confirmed successful fingerprint unlock on the Pixel; phone PIN
fallback was not separately verified. Automated lock and regression checks pass.

This UI gate does not add per-operation authentication to device key wrapping
or evict existing keys/connections while locked. In-flight model saves can finish.
Screenshots are blocked, but installed keyboards can receive entered text and
clipboard handling belongs to Android. Broader daily-use and keyboard privacy
checks remain open.

## Build and install

Use JDK 17 and Android SDK 36. The checked-in Gradle 8.13 wrapper pins the
distribution SHA-256. AGP 8.13.2/Kotlin 2.2.10/Compose BOM 2025.08.01 are a pinned
compatible baseline, with Room 2.8.5 and SQLCipher for Android 4.20.0.

From the repository root on this workstation:

```sh
cd android
JAVA_HOME=/usr/lib/jvm/java-17-openjdk ANDROID_HOME=/opt/android-sdk \
  ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Keep the same debug signing key for updates with `adb install -r`. Never uninstall
to fix a signing mismatch if the preview holds notes you need. Release APKs are
unsigned until a production signing arrangement is configured.

The optimized 0.2.19 release candidate builds with `:app:assembleRelease` and
passes `:app:lintRelease` (zero errors). It is unsigned at
`app/build/outputs/apk/release/app-release-unsigned.apk`; its R8 mappings are in
`app/build/outputs/mapping/release/`. Preserve the matching mapping with any
distributed APK. A build does not establish runtime or production-signing readiness.
The [isolated upgrade drill](upgrade-drill/README.md#optimized-release-variant)
supports release instrumentation without adding debug services to the app.
Its optimized runtime verification is pending crash diagnosis after ADB lost
the Pixel. Existing preview app/data remain unchanged. Production key custody
and a compatible update/recovery path must be settled before installing an
owner-signed candidate over or alongside the preview; never uninstall retained
notes to work around a signature mismatch.

## Verification

JVM tests cover typing during a blocked commit, conflating pending drafts,
failed commits and retry, safe navigation, unavailable storage, and rapid edits
to different fields. They exercise ViewModel behavior with a controlled repository,
not Android encryption or filesystem durability.

The instrumentation suite uses isolated synthetic databases/paths. It checks
encrypted persistence and reopen, wrong-key rejection, plaintext absence in the
database/WAL/SHM, stale-generation rejection, stable wrapped keys, and missing-key
refusal without resetting an existing database. It does not delete the installed
preview's notebook or Keystore key. Run on a connected test device/emulator:

After building both APKs, install/run the instrumentation directly so the Gradle
connected-test runner does not remove the installed preview afterward:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w \
  dev.rickd.gnotes.preview.test/androidx.test.runner.AndroidJUnitRunner
```

The Gradle `connectedDebugAndroidTest` task is suitable for a dedicated empty test
device. Its runner can uninstall the app after testing, removing app-local data;
do not use that default workflow on a preview holding notes you need.

Compiling the instrumentation APK is not proof that these tests passed; the
physical-device run results are recorded below. Broader Compose screen/keyboard/
accessibility checks, process force-stop and reboot, full-disk/failed-commit checks
on Android, and key invalidation/corruption checks remain required.
The saved Room schema is in `app/schemas`; future schema
changes require explicit migrations with preservation tests.

### First physical-device run: November 29, 2026

Pixel 6a, Android 17/API 37: both instrumentation tests passed (2 tests, zero
failures), including FULL synchronous configuration, encrypted persistence/reopen,
wrong-key rejection, stale-generation rejection, and wrapped-key/missing-envelope
preservation. The connected-test runner removed its temporary app installation;
the preview was reinstalled and its empty notebook opened successfully afterward.
The run is recorded in `app/build/outputs/androidTest-results/connected/debug/`.
The phone subsequently locked, so sample editing, keyboard, and force-stop/reopen
UI checks are still pending; no sample note was created through the UI.

### Recovery milestone: November 29, 2026

`0.1.1-local-preview` was installed with `adb install -r`. The direct
instrumentation runner kept the installed app/data afterward. All four tests
passed on the Pixel 6a, including the original encryption/key tests plus recovery
of an independently generated Python fixture into another encrypted database,
preservation of existing notes, rollback on a forced batch-insert collision, and
encrypted file write/read-back/decrypt through Android's content resolver with a
temporary synthetic Downloads document (removed after testing). All 17 JVM tests
pass; Android lint reports zero errors and dependency-update notices.

This verifies storage/crypto/provider behavior, not the full interactive system
file-picker/password-dialog flow or a complete physical-device recovery drill.
Those UI checks and force-stop/reboot/full-disk/corruption scenarios remain open.
The owner subsequently confirmed the interactive backup/restore flow worked.

References: [AGP compatibility](https://developer.android.com/build/releases/agp-8-13-0-release-notes),
[SQLCipher integration](https://github.com/sqlcipher/sqlcipher-android),
[Room](https://developer.android.com/jetpack/androidx/releases/room),
[SQLite durability](https://www.sqlite.org/pragma.html#pragma_synchronous).
