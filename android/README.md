# GNotes for Android

Native Android client for the existing GNotes server. Work started November 29,
2026. This directory currently contains the architecture and protocol plans,
not a runnable app. The first server storage foundation is implemented locally
in `internal/db/mobile_sync.go`.

The owner intends to use this as their primary notes app and expand it over time.
Reliable local saving, recovery, privacy, and compatibility with the website take
priority over early feature count.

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
gates. No production changes have been made.

The next design step is specified in [SYNC-CONTRACT.md](SYNC-CONTRACT.md), with
request/response examples and acceptance cases in
[SYNC-TEST-PLAN.md](SYNC-TEST-PLAN.md). Implementation status is tracked below.

## Local implementation status

Server startup now transactionally migrates existing accounts and notes to stable
UUIDs, seeds a persistent dataset epoch and ordered note sync versions, and installs
triggers for subsequent material changes. Existing browser revisions are separate.
Content-free events and deletion records now commit with those changes; used note
UUIDs stay reserved after deletion, including account deletion. Account history
is isolated by owner, and reassignment notifies the former owner as well.
The migration is covered on plaintext SQLite and SQLCipher. This code will migrate
a database when a build containing it is started; it has not been deployed.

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

The initial server synchronization milestone is implemented and has isolated
recovery coverage. It has not been deployed. Next: review the backend and build
the Android Gradle project/local editing prototype, then exercise a real client
against the development server. Android durability and conflict-recovery UI
remain unimplemented.
