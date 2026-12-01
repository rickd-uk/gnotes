# GNotes for Android

Native Android client for the existing GNotes server. Work started November 29,
2026. This directory now contains a Kotlin/Compose application and the architecture
and protocol plans. The first app milestone is a device-only notebook: create,
edit, search, and save Markdown notes in an encrypted Room/SQLCipher database,
with passphrase-protected recovery export and restore-as-copies.
`0.2.5-uploader-foundation` includes HTTPS sign-in/MFA and a separate read-only online
reader with an encrypted clean cache. See [ONLINE-PREVIEW.md](ONLINE-PREVIEW.md).
It includes foreground incremental updates, newest-first ordering, visible dates
and encrypted remembered sign-in. Version 0.2.5 is installed with app data retained;
Eleven storage checks passed, including encrypted migration and controller restart. Owner
remembered-sign-in/restart confirmation remains pending.
See [LOCAL-PREVIEW.md](LOCAL-PREVIEW.md) for build, installation, and test steps.

The owner intends to use this as their primary notes app and expand it over time.
Reliable local saving, recovery, privacy, and compatibility with the website take
priority over early feature count.


Versions 0.2.4–0.2.5 add encrypted account draft/outbox storage, a serialized
uploader and guarded conflict-decision methods. It is not connected to the normal editing UI or a worker yet; online
notes remain read-only. See [OUTBOX-FOUNDATION.md](OUTBOX-FOUNDATION.md) for storage
invariants, verification and the remaining integration gates.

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
two-way synchronization remain unimplemented.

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
internally in 0.2.5. The editing/recovery UI, encrypted account-draft export and
dirty-data restored-server reconciliation remain unimplemented.
