# Online reader preview: 0.2.1

On the local note list, tap **View online notes →**. Enter your existing GNotes
username and password. If two-step verification is enabled, also enter your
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
are represented, but this preview cannot change those states or edit online text.

**Back** returns from a note to the online list, then to the local notebook.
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
- This first reader keeps the native cookie in memory. Ordinary rotation retains
  the ViewModel/session; restarting the app process requires sign-in again.
  Encrypted persistent session storage is a future usability milestone.
- Sign-out hides online text immediately and clears the clean encrypted cache.
  Server logout is attempted; a failed request is reported as unconfirmed while
  the phone discards its cookie. An orphaned server session expires normally.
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

35 JVM regression/protocol/ViewModel tests pass; the opt-in live integration test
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

Persistent native sessions, two-way uploads, conflicts, writable offline account
partitions, full lifecycle/storage failure checks and app locking remain future
milestones. Existing local backup/restore has been confirmed by the owner.

## Ordering and freshness fix, November 29

The owner initially thought the newest visible note was from November 8, then
confirmed the latest notes were present. Inspection found alphabetical ordering
and refresh only at sign-in/manual request. Version 0.2.1 fixes those behaviors,
simplifies the sign-in label, and adds visible dates/freshness. New tests cover
date ordering versus alphabetical titles, Archive/Trash dates, foreground polling
and stopping, updating an open note, privacy closing it, rate-limit backoff,
stale-copy labeling and cursor handling after a failed commit. Version 0.2.1 is
installed with app data retained and all nine phone checks above completed. The
normal application was reopened after testing. Sign in again after the update;
the session is still memory-only in this preview.
