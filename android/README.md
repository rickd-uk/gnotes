# GNotes for Android

Native Android client for the existing GNotes server. Work started November 29,
2026. This directory now contains a Kotlin/Compose application and the architecture
and protocol plans. The first app milestone is a device-only notebook: create,
edit, search, and save Markdown notes in an encrypted Room/SQLCipher database,
with passphrase-protected recovery export and restore-as-copies.
`0.2.12-conflict-review` includes HTTPS sign-in/MFA and a separate read-only online
reader with an encrypted clean cache. See [ONLINE-PREVIEW.md](ONLINE-PREVIEW.md).
It includes foreground incremental updates, newest-first ordering, visible dates
and encrypted remembered sign-in. Version 0.2.12 is installed with app data retained;
Storage/recovery and native screen checks cover encrypted migration, controller
restart, account recovery provider streams, larger text and preserving sign-out. Owner
remembered-sign-in/restart confirmation remains pending.
See [LOCAL-PREVIEW.md](LOCAL-PREVIEW.md) for build, installation, and test steps.

The previous fully verified preview is `0.2.11-access-check` (versionCode 14), adding an explicit
current-access check for retained account drafts. Production rc.26 now supports
restricted recovery authorization. All 35 selected Pixel tests pass, including
current-access paging and encrypted preservation across reopen. See [ACCOUNT-RECOVERY.md](ACCOUNT-RECOVERY.md).

The installed preview, `0.2.12-conflict-review` (versionCode 15), connects comparison
and explicit phone/website choices to the durable controller. A retained encrypted
recovery file preserves the complete original draft/request before either choice.
Host checks, all 28 device storage/recovery cases and the complete 12-case screen
suite pass. All 40 selected native cases have passing results across suites; the
final screen run took 34.528s. See PROGRESS.md.
The normal online reader remains read-only and no upload worker is enabled.

The next candidate, `0.2.13-account-editor` (versionCode 16), adds account draft
creation and title/Markdown editing with serialized local saving and preserved
tags. Uploads remain disabled. Host checks pass (142 regular JVM cases, builds,
lint); installation/native editor checks await an unlocked Pixel. Installed
preview remains 0.2.12. See [ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md).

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
