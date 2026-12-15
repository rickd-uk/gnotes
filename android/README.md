# GNotes for Android

Native Android client for the existing GNotes server. Work started November 29,
2026. This directory now contains a Kotlin/Compose application and the architecture
and protocol plans. The first app milestone is a device-only notebook: create,
edit, search, and save Markdown notes in an encrypted Room/SQLCipher database,
with passphrase-protected recovery export and restore-as-copies.
Production-signed `0.2.20-design` (versionCode 23) is installed as an update;
the older `0.2.19-app-lock` preview remains separate. These include HTTPS sign-in/MFA, an online
reader with an encrypted clean cache, native account drafts and explicit sync.
See [ONLINE-PREVIEW.md](ONLINE-PREVIEW.md).
It includes foreground incremental updates, newest-first ordering, visible dates
and encrypted remembered sign-in. App updates preserve existing data.
Storage/recovery and native screen checks cover encrypted migration, controller
restart, account recovery provider streams, larger text and preserving sign-out.
Phone authentication guards note screens; the owner confirmed fingerprint unlock.
An owner-performed reboot, historical-schema migrations and an isolated signed
APK upgrade passed. Joined screen/storage workflows cover interrupted-save
recovery, confirmed sync/lost receipts and offline edits followed by privacy
changes. Exact evidence is in [PROGRESS.md](../PROGRESS.md). A production signing
key has been created and its encrypted offsite backup restore-verified. See the
[signed candidate build](LOCAL-PREVIEW.md#owner-signed-release-candidate).
The separate owner-signed candidate passed local saving/search, exact note
persistence after restart and background/cold-start locking on the Pixel.
The owner also created and explicitly synced a real account note, with saved
receipts and website visibility confirmed. The signed app's local encrypted
backup/restore round trip also passed with an owner-entered password, adding a
complete sample copy while keeping the original. Account recovery round trips,
broader offline/session workflows, physical full-storage/abrupt power loss and
owner daily-use acceptance remain open.
See [LOCAL-PREVIEW.md](LOCAL-PREVIEW.md) for build, installation, and test steps.

The visual refresh and configurable 1–16-space Tab/Indent controls are now in the
signed app, with **GNotes Design** also retained for separate review. Light/dark native
screenshots and validation artifacts are under
`app/build/outputs/design-preview/first-pass/`. See
[design review and tab spacing](LOCAL-PREVIEW.md#design-review-and-tab-spacing).
The signed update retained its UID/data path, reopened the exact local sample,
and restored saved sign-in with all 91 online notes. The older preview was not replaced.

## To-dos

Choose **To-dos** in the on-device notebook or online library. The view groups
Markdown checkboxes by deadline and note. Add an optional due date and time,
choose a priority, check items off, or expand **Completed** to reopen an item.
Use the arrow beside **New note** for **New checklist**, or use **Add checkbox**
in an existing note. The note editor’s **To-dos** button opens that note’s checklist.

On-device changes save offline. The online view lists tasks from your active
website notes. Editing a task opens the account draft and saves on the phone.
Use **Account drafts → Sync draft** to publish changes. Due dates and priorities
travel with the Markdown through sync and backup.

## Earlier checkpoints

Earlier checkpoint: `0.2.11-access-check` (versionCode 14) added an explicit
current-access check for retained account drafts. Production rc.26 now supports
restricted recovery authorization. All 35 selected Pixel tests pass, including
current-access paging and encrypted preservation across reopen. See [ACCOUNT-RECOVERY.md](ACCOUNT-RECOVERY.md).

Earlier checkpoint: `0.2.12-conflict-review` (versionCode 15) connected comparison
and explicit phone/website choices to the durable controller. A retained encrypted
recovery file preserves the complete original draft/request before either choice.
Host checks, all 28 device storage/recovery cases and the complete 12-case screen
suite pass. All 40 selected native cases have passing results across suites; the
final screen run took 34.528s. See PROGRESS.md.
No upload worker is enabled.

Earlier checkpoint: `0.2.13-account-editor` (versionCode 16) added account draft
creation and title/Markdown editing with serialized local saving and preserved
tags. Uploads were disabled in that version. Host checks passed (142 regular JVM cases, builds,
lint). All 18 selected Pixel editor/storage/reader/recovery screen checks passed
together in 45.104s on December 6, with app data preserved. This supersedes the
0.2.12 checkpoint. See [ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md).

Earlier checkpoint: `0.2.14-explicit-sync` (versionCode 17). Finish editing, open
**Account drafts**, choose **Sync draft** beside one draft ID, then confirm.
Only that saved draft is submitted; pending receipts are settled before newer
saved text is uploaded. Retry/authentication holds, conflicts and earlier datasets
retain their safeguards. Saves, sign-in and backgrounding never start uploads.
Host validation passes: 150 regular JVM checks, both APK builds and zero-error
lint. Installed on the Pixel with app data preserved; all 37 selected native cases
passed together in 88.889s. Isolated Kotlin/Go/TLS integration also passed,
including rejection/recovery of legacy empty-create requests.
Exact results are in PROGRESS.md.
Earlier checkpoint `0.2.15-editor-access` (versionCode 18) adds 15-second foreground
identity/capability/note-access checks while editing. Entered saves finish before
the check; definitive changes hide fields and retain drafts. Periodic outages
show unknown access while allowing loaded drafts to save locally. Open/resume
still requires fresh access. All 156 regular JVM cases, builds and zero-error
lint pass. All 43 selected Pixel native cases passed together in 100.862s,
including the six new access/storage/screen/lifecycle checks; app data was
preserved. Broader durability/daily-use gates remain open.

Earlier checkpoint `0.2.16-offline-drafts` (versionCode 19) adds offline creation and
reopening of eligible saved account drafts after restart. A verified encrypted
account/dataset context expires within 24 hours and sign-in expiry; each draft's
own permission also expires. Offline access is explicitly marked unknown, known
restrictions stay blocked, sign-out revokes access and no upload starts. The
website cache stays hidden offline. Reconnect with Refresh before explicit sync.
All 164 regular JVM checks, APK builds and zero-error lint pass; the isolated
Kotlin/Go/TLS integration passed. All 52 selected native cases passed together
in 110.794s with app data preserved. Open online notes while connected once to
verify remembered sign-in and establish offline access. See PROGRESS.md and
[ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md) for policy and release gates.

Earlier checkpoint `0.2.17-editor-buffers` (versionCode 20) adds encrypted on-device editor
buffers before main draft commits, guarded reopen recovery and explicit separate
draft copies for changed bases. Sync and account export wait for retained buffers;
failed preservation keeps the editor open. Host checks pass (170 regular JVM
cases, both APKs, zero-error lint). The expanded 64-case native suite includes
eight new buffer storage/quota/crypto/recovery tests, two isolated-process death
tests and two retained-buffer screen cases. All 64 selected native cases passed
together in 127.257s with app data preserved. A quota-test PRAGMA setup error was
corrected before the isolated pass and final complete run. Normal GNotes reopened.
Earlier checkpoint `0.2.18-portable-buffers` (versionCode 21) adds portable buffer export,
fresh proof-gated review and explicit on-device copies for owned private/deleted
notes and earlier datasets. Legacy files remain readable; extended files fail
closed on older readers. Host checks pass (175 regular JVM cases, builds, lint),
including actual Kotlin/Go/TLS private-buffer proof integration. All 67 selected
native cases passed together in 179.419s; installation preserved app data and
normal GNotes reopened afterward.
The later 0.2.19 verification supersedes this checkpoint's remaining reboot and
app-lock checks. Exact current status is in [PROGRESS.md](../PROGRESS.md).

The owner intends to use this as their primary notes app and expand it over time.
Reliable local saving, recovery, privacy, and compatibility with the website take
priority over early feature count.


Versions 0.2.4–0.2.5 add encrypted account draft/outbox storage, a serialized
uploader and guarded conflict-decision methods. It is not connected to the normal editing UI or a worker yet; online
notes remain read-only. See [OUTBOX-FOUNDATION.md](OUTBOX-FOUNDATION.md) for storage
invariants, verification and the remaining integration gates.

Version 0.2.6 adds internal encrypted account-draft export and authorized archive
opening, preserving frozen operations and quarantined work. It is not wired to a
screen or active-outbox restore. See [ACCOUNT-RECOVERY.md](ACCOUNT-RECOVERY.md).
Version 0.2.7 adds the account recovery screen, file verification and pending-work
sign-out disclosure. It also begins the website-inspired theme and phone bottom
controls. Operational reconciliation and the account editor are still
required before daily use; the Pixel 6a remains the primary usability target.

Version 0.2.8 adds persistent retained archives and explicit review/keep/local-copy
choices. It is installed; all 23 Pixel storage checks and seven distinct native
screen checks pass, alongside host checks. Normal app reopened with data preserved.
Broader daily-use gates remain open. See [ACCOUNT-RECOVERY.md](ACCOUNT-RECOVERY.md).

Installed 0.2.10 connects fresh account verification to current export and
retained-file recovery actions. All 33 selected Pixel checks and host/controller
integration checks pass; the normal app reopened with data preserved. The server
endpoint is not deployed, so the new private/deleted recovery path remains gated
on production rc.25 until server support is released. See
[RECOVERY-AUTHORIZATION.md](RECOVERY-AUTHORIZATION.md).

## Implementation sequence

1. Specify and test the synchronization contract in Go, including retries,
   deletions, privacy changes, and existing browser compatibility.
2. Create the Kotlin/Compose Gradle project here. Build an installable local-only
   notes prototype with durable editing and encrypted storage.
3. Add sign-in, MFA, account isolation, initial download, and synchronization
   against an isolated development server.
4. Test interrupted synchronization and conflicting website edits on a physical
   phone. Complete recovery/export and migration checks before daily use.
5. Add search, tags, pinning, Favorites, Archive, recycle bin, colors, and read-only
   protection incrementally, with server behavior preserved.
6. Add Android sharing/quick capture, then widgets and other requested features.
   Rich editing, dictionary, Vim, attachments, and reminders need separate scope.

The first daily-use milestone is sign-in including MFA, note list, native Markdown
editing, local search, offline creation/editing, synchronization, and conflict
recovery. It must safely represent archived, recycled, read-only, and private notes
even before all corresponding actions are available. Keep the website available
for features not yet implemented.

See [ARCHITECTURE.md](ARCHITECTURE.md) for findings, design decisions, and release
gates. Server synchronization support was released as `v0.8.0-rc.24`.
The Android preview can sign in and download/read online notes; uploading and
two-way synchronization are not enabled in the normal app.

The next design step is specified in [SYNC-CONTRACT.md](SYNC-CONTRACT.md), with
request/response examples and acceptance cases in
[SYNC-TEST-PLAN.md](SYNC-TEST-PLAN.md). Implementation status is tracked below.

## Server implementation status

Server startup now transactionally migrates existing accounts and notes to stable
UUIDs, seeds a persistent dataset epoch and ordered note sync versions, and installs
triggers for subsequent material changes. Existing browser revisions are separate.
Content-free events and deletion records now commit with those changes; used note
UUIDs stay reserved after deletion, including account deletion. Account history
is isolated by owner, and reassignment notifies the former owner as well.
The migration is covered on plaintext SQLite and SQLCipher. This code will migrate
a database when a build containing it is started; it is included in rc.24.

Authenticated `GET /api/mobile/v1/session` and
`GET /api/mobile/v1/notes/{note_id}?epoch=...` are now implemented locally. They
return stable identity and current readable/private/deleted records with structured
JSON errors. Account authorization and
note state are read in one transaction, released before HTTP output. The endpoint
tests run on both plaintext SQLite and SQLCipher.

Snapshots and incremental downloads are also implemented locally:

- `POST /api/mobile/v1/snapshots` requires the session CSRF token and epoch.
- `GET /api/mobile/v1/snapshots/page?token=...` reads a fixed manifest with current
  privacy and ownership, including removal records for deleted/transferred notes.
- `GET /api/mobile/v1/changes?cursor=...` returns account-scoped current states.

Capabilities are `read`, `snapshot`, `changes`, `create`, and `edit`. Pages are limited to 100 records
and 8 MiB of encoded JSON. Tokens are signed, account/epoch scoped and persistent
across ordinary restarts. Snapshots expire after 24 hours; change cursors expire
after 30 days and renew on successful polling. One current snapshot is retained
per account, so starting another invalidates the previous manifest.

`POST /api/mobile/v1/operations` now accepts create and revision-checked edit
operations with immutable client UUIDs. Notes, events and content-free retry
receipts commit together; a lost response can be retried without duplicate notes
or reapplying an old edit. Existing receipts remain acknowledgeable after locks,
deletion, restart or a new authenticated session. Edited browser revisions are
updated too, so stale website editors cannot overwrite a phone edit silently.

Restore handling is implemented locally. Both restore scripts call
`db prepare-restore` on a private candidate before installation; manual
replacement-host recovery must use it too. It renews the dataset epoch and receipt
key and clears old snapshots/receipts, while preserving notes/accounts and their
identities/versions. Old tokens and queued uploads are rejected; normal restarts
preserve the new epoch. Read-only verification does not perform a reset.

The initial server synchronization milestone is implemented, reviewed, and has
isolated recovery coverage. The Android local editing prototype is now implemented.
Save ordering/failure checks run on the JVM; database encryption/reopen and key-loss
checks require the Android instrumentation suite on a device or emulator.
Encrypted recovery export/restore is implemented in `0.1.1-local-preview`; all
17 JVM tests and four physical Pixel 6a instrumentation tests pass, including an
independently produced archive, actual file-provider streams, and atomic import
rollback. See [RECOVERY-FORMAT.md](RECOVERY-FORMAT.md) for the portable format.
The owner confirmed interactive backup/restore works on the phone. Sign-in/MFA,
account/epoch-scoped encrypted online storage, snapshot plus catch-up downloads,
and native read-only viewing are implemented in 0.2.0. The real Kotlin client has
passed isolated Go/TLS/MFA/download integration; current device results and reader
limits are recorded in [ONLINE-PREVIEW.md](ONLINE-PREVIEW.md).
Client upload protocol and durable draft/outbox storage are implemented internally
in 0.2.4. The serialized uploader and explicit conflict-decision methods are implemented
internally in 0.2.5. Encrypted account-draft export and authorized in-memory opening are implemented
internally in 0.2.6. The editing/recovery UI, persistent recovery staging and
dirty-data restored-server reconciliation remain unimplemented.
