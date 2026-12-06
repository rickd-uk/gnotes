# Online reader and account draft preview: 0.2.18

Installed 0.2.18 includes retained editor buffers in portable account recovery
files and supports proof-gated review and explicit on-device copies. All 67
selected native cases passed together in 179.419s with data preserved.

Installed 0.2.17 adds encrypted editor-buffer preservation and guarded recovery
before main draft saves. All 64 selected native cases passed together in 127.257s
with data preserved. Sync and account export wait while a retained buffer needs
recovery. See [ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md) for limits and status.

Installed 0.2.16 adds a bounded offline account-draft entry after saved-sign-in
restart: the website cache stays hidden, eligible saved drafts can reopen and
new drafts can be created for the verified account/dataset. Offline access is
explicitly marked unknown and expires within 24 hours and sign-in expiry.
Refresh reconnects through fresh identity/snapshot checks; uploads still require
explicit Sync draft. See [ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md) for restrictions.
All 52 selected Pixel native cases passed together in 110.794s with app data
preserved. Existing remembered sign-in must verify online once to establish the
new offline context; old credentials alone have no offline grant.

Version 0.2.14 adds explicit **Sync draft** with confirmation in **Account drafts**.
Editing and saving stay local until that action; no automatic upload runs. The
0.2.13 local-save checkpoint passed all 18 selected Pixel checks on December 6,
2026, with app data preserved. See
[ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md) for entry points, save behavior and gates.
Installed 0.2.15 also checks current account/note access every 15 seconds while
editing and resumed. Definitive changes hide fields and retain drafts; periodic
outages show unknown access while allowing loaded drafts to save locally. All
43 selected Pixel cases passed together in 100.862s with app data preserved.
The reader behavior below describes the 0.2.12 foundation retained in 0.2.15.

On the local note list, tap **View online notes →**. Enter your existing GNotes
username and password. The eye button shows or hides the password; it starts
hidden and returns to hidden after submission. If two-step verification is enabled, also enter your
authenticator code or an unused recovery code, then tap **Sign in**. Notes load
automatically; there is no separate download action after signing in.
If you first submit without a required code, no session is created; enter the
password again along with a code. The app uses `https://gnotes.rickd.dev`.

Search online notes and use **All**, **Active**, **Archive**, or **Trash**. The
default view is Active, newest first with pinned notes first, matching the website.
Dates are visible; Archive/Trash use archive/deletion dates. Private dates are
not invented where the server does not provide them.
Tap a readable note to view/select its Markdown text. Access is rechecked over
HTTPS before opening it. The reader checks incremental changes every 15 seconds
while resumed and immediately when you return to it. **Refresh** checks now;
leaving/backgrounding the reader stops scheduled requests. Private notes
are placeholders (with titles only where server policy allows); unlocking is
still done on the website. Read-only, pinned, Favorites, archive and trash state
are represented. This preview cannot change those states. Readable active/Archive
notes offer **Edit account draft**; finish editing and explicitly sync the saved
draft to upload title/Markdown changes with preserved tags.

**Back** returns from a note to the online list; **On device** returns to the local
notebook. Bottom controls provide **Refresh**, **Recovery** and **Sign out**.
Recovery offers encrypted account-draft export, retained-file review/local copies
and backup-file verification; 0.2.11 adds **Check current access**
for existing current-dataset account drafts (100 per group). Version 0.2.12 adds
confirmed-conflict comparison and explicit choices with encrypted recovery
preservation. It is installed with data preserved; all 40 selected Pixel cases
have passing results across suites. Sign-in explicitly hides the keyboard.
Sign-out discloses existing/unknown pending work and keeps drafts on the phone.
See [ACCOUNT-RECOVERY.md](ACCOUNT-RECOVERY.md).
The two notebooks are separate: local notes are never automatically assigned to
the signed-in account or uploaded. Backup/Restore on the local list covers only
those local notes; the online cache remains a disposable copy of server data.

## Authentication and connection behavior

- Native platform HTTPS certificate/hostname validation; a fixed production
  origin. Redirects are rejected, credentials/cookies never follow another origin,
  requests bypass caches, and response/request sizes and timeouts are bounded.
- Cookie authentication and CSRF reuse the existing server implementation.
  An MFA challenge is not successful authentication. Passwords/codes and native
  session cookies are kept out of preferences, database tables, saved activity
  state and logs. Credential arrays are cleared where practical; immutable JVM
  strings/library copies cannot be promised absent from process memory.
- Version 0.2.2 remembers the expiring native cookie and verified stable account ID
  in an atomic AES-256-GCM envelope under Android no-backup storage, protected by a
  separate Android Keystore key and authenticated for the fixed production origin.
  Passwords, MFA/recovery codes and CSRF tokens are never persisted. The expiry
  comes from the login cookie, capped at seven days, and is never extended by reads.
- After process restart, the reader hides/clears its old cache, verifies the saved
  cookie/account with the server, obtains fresh CSRF/session metadata and downloads
  a complete fresh snapshot before displaying notes. An offline restart offers
  **Retry saved sign-in**, retaining the encrypted credential without showing old
  notes. You can also sign in again. Ordinary rotation retains the ViewModel.
  Expired/revoked credentials, account mismatch, damaged ciphertext or a missing
  session key require sign-in again; local notebook keys/data are independent.
- Sign-out hides online text immediately and clears the clean encrypted cache.
  The saved credential key is invalidated and the envelope removed before server
  logout is attempted. A failed request is reported as unconfirmed while the phone
  discards its cookie. Session-cleanup failures are reported explicitly. An orphaned server session expires normally.
  Local editable notes and their recovery backups are kept.
- Login/MFA/recovery-code submissions are never automatically retried. Read-only
  update checks retry with bounded backoff and honor Retry-After automatically.
  Rate-limit/expired-auth errors remain explicit. A failed or lost
  login response may already have consumed a recovery code; use another unused
  code rather than assuming the first was retained.

The **Last checked** indicator records the last completed update. A temporary
connection failure keeps the committed copy with an explicit update-unavailable
message; authentication, epoch, and malformed-response failures hide the unsafe
baseline. An open note updates when its server text changes, and an observed
privacy/deletion transition immediately hides its visible content.

The downloaded view is current as of its last successful read, not a promise of
instant remote revocation. A lock/change elsewhere cannot be learned while the
phone is disconnected. Refresh and opening a note revalidate online access. This
milestone does not promise offline access to online notes after restart; durable
offline creation/editing remains available in the separate local notebook.

## Download and storage boundaries

`online-cache.db` is a separate Room/SQLCipher database, using the independently
generated device secret already protected by Keystore. Existing local database
schema/UUIDs/generations are unchanged. A process-wide key-creation lock prevents
concurrent first opens from creating different secrets. A missing envelope with
either database present fails closed. Both databases have backup/transfer
exclusions and the shared FULL-synchronous, preserving-corruption configuration.

Records are scoped by fixed origin, stable account UUID and dataset epoch. No
session cookie, CSRF token, password or code is stored in this cache. Only the
currently downloaded account's clean records are kept. Private records never
retain body, tags, previews or hidden titles. Deleted records remove staged
notes. Exact signed-64-bit string versions prevent floating-point loss; older
records cannot regress newer ones and conflicting equal-version records fail.

The initial snapshot hides/clears the previous clean cache first. Snapshot pages stage
in bounded memory, drain the changes cursor from the snapshot boundary, verify
identity/epoch again, and promote the complete result transactionally. Partial,
failed or expired snapshots are never shown as complete. Further updates apply
each change page transactionally and advance the memory-only cursor only after
the corresponding cache commit. Privacy/deletion transitions purge visible content
as soon as observed; tombstone versions prevent older duplicates from resurrecting
notes. Process restart discards the cursor and takes a fresh snapshot. Limits are
100 records/8 MiB per response, 10,000 distinct identities, 64 MiB cumulative
encoded download and 2,000 page requests. The app rejects rather than truncates
oversized datasets or nonconverging downloads.

An epoch change discards only this clean read-only cache and takes a new baseline.
There are no online edits/outbox in this build. Future writable synchronization
must implement the full quarantine/reconciliation contract; it must not reuse
this clean-cache reset policy for dirty local data.

## Verification and remaining work

41 JVM regression/protocol/ViewModel tests pass; the opt-in live integration test
is skipped in an ordinary Gradle run. Run the actual Kotlin client against a
temporary Go TLS server with synthetic accounts/notes/MFA:

```sh
GNOTES_ANDROID_INTEGRATION=1 CGO_CFLAGS='-O2 -g -ftls-model=initial-exec' \
  GOFLAGS=-tags=sqlite_fts5 go test ./cmd/server -run '^TestAndroidClientIntegration$' -count=1 -v
```

The integration test passes real password/MFA/recovery-code login/logout,
205-record pagination, changes between pages, private-note redaction, deletion,
new-note catch-up, subsequent incremental updates and other-account isolation.
Its fixture trusts only its own
temporary certificate in the test transport; it never weakens production TLS.

Six storage/HTTPS tests passed on Pixel 6a/Android 17 with 0.2.1: encryption/key checks,
recovery/file round-trip, encrypted online-cache scope/transaction/privacy checks,
and a credential-free platform-TLS request to the live API returning the expected
401. No production password, cookie, private note, or recovery code was used.

Three native Compose screen tests also passed on the unlocked Pixel with 0.2.1:
MFA form/secret clearing, privacy revalidation/sign-out, and lifecycle-driven
automatic edit/privacy updates. Nine phone checks passed across the direct runs.
The old transitive Espresso input injector failed on Android 17; explicitly
pinning test-only Espresso 3.7.0 fixed it before the successful native rerun.
They use fake gateways/synthetic notes and never touch the installed notebooks.
The online reader is installed using `adb install -r`, and the direct test runner
keeps app data. Do not use the default connected-test runner on an installation
holding notes, because it can uninstall the app afterward. The owner's real
sign-in/reading confirmation was subsequently received: the latest notes are
present. Enter credentials only on the phone.

Persistent native sessions are implemented and device-tested in 0.2.2; owner
account sign-in/restart confirmation is pending. Two-way uploads, conflicts, writable offline account partitions, full
lifecycle/storage failure checks and app locking remain future milestones. Existing local backup/restore has been confirmed by the owner.

## Ordering and freshness fix, November 29

The owner initially thought the newest visible note was from November 8, then
confirmed the latest notes were present. Inspection found alphabetical ordering
and refresh only at sign-in/manual request. Version 0.2.1 fixes those behaviors,
simplifies the sign-in label, and adds visible dates/freshness. New tests cover
date ordering versus alphabetical titles, Archive/Trash dates, foreground polling
and stopping, updating an open note, privacy closing it, rate-limit backoff,
stale-copy labeling and cursor handling after a failed commit. Version 0.2.1 is
installed with app data retained and all nine phone checks above completed. The
normal application was reopened after testing. That version kept sessions in
memory; 0.2.2 adds encrypted remembered sign-in as described below.

## Session persistence verification, December 1

0.2.2 (versionCode 5) builds successfully; all 41 regular JVM tests pass (the opt-in
integration test is skipped normally), both APKs compile and lint reports zero
errors. The separate real Kotlin/Go/TLS integration passes MFA login, saving a
verified cookie/account, creating a new client instance, restoring/revalidating
that session, paginated downloads/incremental changes and logout cleanup. JVM
regressions cover expiry/revocation, account mismatch, failed remote logout,
fresh-snapshot startup and offline explicit retry without cached-content exposure.

A new isolated device test checks real Keystore encryption/reopen, plaintext
absence, tamper rejection, missing-key recovery and old-ciphertext rejection after
logout. This test passed on the unlocked Pixel 6a/Android 17. Both 0.2.2 APKs were
installed with `adb install -r`, preserving app data. Direct instrumentation ran
nine checks successfully in 25.001s, with the opt-in live probe skipped. The
credential-free production HTTPS probe then passed explicitly in 0.617s, receiving
the expected structured 401. Ten checks passed across both runs, including local
storage/recovery/cache and all three native screen tests. Normal MainActivity was
reopened afterward.

Owner account verification remains: sign in, force-stop/reopen, verify automatic
sign-in/fresh notes, then sign out and reopen to verify the sign-in form. Enter
credentials only on the phone. Never uninstall or clear installed app data.


## Password visibility, December 1

0.2.3 (versionCode 6) adds a Show/Hide password eye button to the sign-in form.
It defaults hidden, preserves entered text, resets to hidden after submission,
and does not save visibility or credentials across process recreation. The form
now correctly explains remembered sign-in. Both APKs build, all 41 regular JVM
tests pass, and lint/alignment checks pass. Installed with app data preserved.
The updated native test inspects rendered password text. All three native screen
checks passed on the unlocked Pixel in 10.557s, including reveal/hide, remasking
and credential clearing after submission. Normal MainActivity was reopened after
testing. The owner's real sign-in succeeded; force-stop/reopen was performed,
with owner confirmation of restored online access still pending.


## Internal synchronization foundation, December 1

0.2.4-sync-foundation (versionCode 7) retains this read-only reader and adds
internal encrypted account-draft/outbox storage and create/edit protocol support.
The normal app has no account-write editor or worker yet; no real account notes
are uploaded by this build. Local notebook notes remain separate. See
[OUTBOX-FOUNDATION.md](OUTBOX-FOUNDATION.md) for invariants, verification and the
remaining integration/recovery gates before account editing is enabled.


0.2.5-uploader-foundation (versionCode 8) adds an internal serialized uploader,
persistent retry/auth holds, guarded conflict decisions and an encrypted 1-to-2
work-store migration. These are tested internals; this reader still has no account
editing/upload controls. Encrypted account-draft export and the editing/recovery
interface remain the next gates. No production account writes run automatically.
