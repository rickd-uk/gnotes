# Mobile synchronization contract v1

Status: implementation specification, November 29, 2026. Session and single-note
read, snapshot, change and create/edit operation endpoints and restore handling
are implemented in server rc.24. The Android 0.2.0 preview uses session, reads,
snapshots and catch-up for a read-only online reader. Android 0.2.4–0.2.5 add internal upload-protocol, encrypted draft/outbox storage,
a serialized uploader and explicit conflict decisions. The account editing/recovery
UI, two-way orchestration and dirty-data recovery remain future work. See [OUTBOX-FOUNDATION.md](OUTBOX-FOUNDATION.md).
Existing browser endpoints remain supported. See
[SYNC-TEST-PLAN.md](SYNC-TEST-PLAN.md) for implementation acceptance cases.

December 5 follow-up: local source adds the optional `local_recovery` capability
and a request-specific fresh-proof endpoint for already-preserved phone data.
It is not deployed on rc.25 and does not grant write access or unlock normal
reads. Protocol, bounds and rollout gates: [RECOVERY-AUTHORIZATION.md](RECOVERY-AUTHORIZATION.md).

## Scope and invariants

The first mobile release uploads creates and text/tag edits. It downloads all
note states, including Archive, recycle bin, read-only and privacy restrictions.
Additional mobile actions require explicit capabilities and revision-checked
contracts; they must not fall back to unsafe browser mutation endpoints.

The following invariants are mandatory:

1. An acknowledged local edit remains recoverable until the user intentionally
   discards it, even when authentication or network access fails.
2. One operation identity can commit at most one mutation within a dataset epoch.
3. A stale edit cannot replace any changed note state without explicit resolution.
4. Every committed note change, regardless of writer, is discoverable through sync.
5. A response never discloses content currently hidden from the authenticated user.
6. A reset or incomplete snapshot cannot erase pending local edits.

## Transport, authentication, identity

Use HTTPS and the existing login/MFA/session/CSRF implementation. Every new sync
response has `Cache-Control: no-store` and JSON content type. Mutating requests
require `X-CSRF-Token`. No credentials, bodies, or CSRF tokens belong in logs.
GET requests never mutate notes. A snapshot-creation POST allocates only sync
metadata and still requires CSRF.

New endpoint prefix: `/api/mobile/v1`. Unknown request fields are rejected;
clients ignore unknown response fields. Requests contain one UTF-8 JSON object.
Maximum request size is 2 MiB, title 4 KiB, body 1 MiB, measured in UTF-8 bytes,
matching current server limits. Existing note/tag validation remains authoritative.

Use canonical lowercase random UUIDs for `account_id`, `epoch`, `note_id`,
`operation_id`, and `snapshot_id`. Existing integer note IDs remain an internal
browser compatibility detail; mobile writes never address an integer ID. Add
stable, immutable UUIDs to existing accounts and notes during migration.

`version` is a nonnegative decimal string representing a monotonic sync sequence
within SQLite's signed 64-bit range (maximum 9223372036854775807). Note records
always have a positive version. It is distinct from the existing browser text
revision. Each material
note change gets a strictly newer version, including metadata and privacy changes.
Do not compare versions across epochs. Cursor tokens are opaque, bounded to 2 KiB,
authenticated, and scoped to account, epoch, token kind, and expiry.

### Session description

`GET /api/mobile/v1/session` returns:

```json
{
  "protocol": 1,
  "account_id": "d6ec6681-1c0f-4676-9263-85cd960c8dab",
  "epoch": "52a708d7-8760-44df-9669-1f47485b694d",
  "username": "rick",
  "csrf_token": "opaque-session-csrf-token",
  "capabilities": ["read", "snapshot", "changes", "create", "edit"],
  "limits": {
    "request_bytes": 2097152,
    "title_bytes": 4096,
    "content_bytes": 1048576,
    "page_items": 100,
    "page_bytes": 8388608
  }
}
```

The example shows the complete planned capability set. The current local build
advertises `read`, `snapshot`, `changes`, `create`, `edit`, and `local_recovery`.
The last capability is local source only until the next server release.
Unsupported mobile endpoints return structured 404
`endpoint_unavailable` rather than falling through to the website. The method
error is structured 405 `method_not_allowed` with `Allow: GET` for the current
read endpoints. Session takes no query parameters. Single-note reads require
exactly one valid `epoch` and reject extra/duplicate/malformed query parameters.

Revalidate identity after login and before resuming queued work. One local account
partition is `(HTTPS origin, account_id)`, with remote mappings further scoped to
epoch. A missing mobile capability means upgrade required; no write fallback.

## Downloaded records

Every response record is one of three explicit variants. Timestamps are RFC 3339
UTC strings. Boolean and array fields are always present when applicable.

Readable record:

```json
{
  "kind": "note",
  "note_id": "ad296740-2e5d-4352-b338-dbe3bd656e7b",
  "version": "42",
  "state": "active",
  "title": "Shopping",
  "content": "Milk\nCoffee",
  "tags": [],
  "created_at": "2026-11-29T01:00:00Z",
  "archived_at": null,
  "deleted_at": null,
  "pinned": false,
  "favorited": false,
  "background_color": "",
  "read_only": false
}
```

`state` is `active`, `archived`, or `trashed`. A trashed record may retain
`archived_at` to preserve restoration behavior. Source Markdown is transported;
rendered HTML is excluded. A note is editable only when state and server policy
allow it; the server checks this at commit, not only in the client.

Private record:

```json
{
  "kind": "private",
  "note_id": "ad296740-2e5d-4352-b338-dbe3bd656e7b",
  "version": "43",
  "state": "active",
  "title": null,
  "hide_title": true,
  "read_only": false
}
```

The private variant NEVER contains body, tags, HTML, or preview. `title` is a
string only when server privacy settings allow it. Apply private state before
rendering; clear clean cached text/search entries and quarantine pending local
text as specified in ARCHITECTURE. A private record is not an empty readable note.

Permanently removed record:

```json
{
  "kind": "deleted",
  "note_id": "ad296740-2e5d-4352-b338-dbe3bd656e7b",
  "version": "44"
}
```

Deletion records contain no content. Deleting local clean cache is allowed;
pending text becomes a recovery draft and is never automatically recreated.

## Initial snapshot

`POST /api/mobile/v1/snapshots`, body `{"epoch":"<epoch>"}`, returns HTTP 201:

```json
{
  "snapshot_id": "44534b74-2884-4462-b07d-89e07cd4e00d",
  "page_token": "opaque-snapshot-page-token",
  "changes_cursor": "opaque-cursor-at-snapshot-boundary",
  "expires_at": "2026-11-30T01:00:00Z"
}
```

In one database transaction capture sequence B and a fixed ordered manifest of
this account's note UUIDs, including Archive, recycle bin and private records.
Store only references in the manifest, not copied content. The snapshot expires
24 hours after creation. Permit one active snapshot per account; creating another
invalidates the older one. Never hold a SQL transaction open between HTTP requests.

`GET /api/mobile/v1/snapshots/page?token=<token>` returns:

```json
{
  "snapshot_id": "44534b74-2884-4462-b07d-89e07cd4e00d",
  "records": [],
  "next_page_token": null,
  "complete": true
}
```

Return manifest entries in fixed order, at most 100 records and 8 MiB serialized
JSON per page. Choose byte boundaries incrementally and allow at least one valid
maximum-size note. `next_page_token` is null exactly when `complete` is true.
A valid 1 MiB imported note can expand sixfold during JSON escaping, so the initial
4 MiB proposal has been increased to 8 MiB. Pages account for encoded records plus
a reserved envelope/token allowance; maximum-size notes still make progress.
An empty account completes with an empty page. Repeated tokens address the same
manifest range, but records are re-read with CURRENT authorization/privacy and
may change; byte boundaries may move while the continuation remains forward-only.

Render records in a short read transaction. Deleted manifest members become
tombstones; new notes after B enter via changes. The local client stages the
snapshot separately and never erases dirty rows. It must not let staging postpone
an observed privacy purge. After the final page it drains changes from B and
promotes the reconciled clean baseline transactionally. An interrupted/expired
snapshot is abandoned and restarted, retaining all pending local work.

This is a consistent membership boundary plus live state and catch-up, not a
historical content backup. Note changes after B may appear early in page results.

## Incremental changes

`GET /api/mobile/v1/changes?cursor=<cursor>` returns:

```json
{
  "records": [],
  "next_cursor": "opaque-next-change-cursor",
  "has_more": false
}
```

In a short read transaction, scan account events after the cursor, in sequence
order, under the same record/byte limits as snapshot pages. Return each event's
note as CURRENT state in that transaction, not historical content. A tombstone
represents a removed note. Duplicate note references are allowed; clients must
apply records idempotently and never regress a stored version. An event's sequence
can be older than the returned record's current version.

Advance `next_cursor` only past consumed events. `has_more` is determined in that
read transaction; false means caught up at that instant, not permanently synced.
Commit received records and cursor together locally. Never advance the download
cursor to an upload receipt's version: that could skip other devices' changes.

Initially retain event metadata and deletion tombstones for the lifetime of the
epoch. Store no note text in events. Introduce bounded retention only with a
tested cursor-expiry/resnapshot migration. Avoids silent gaps for long-offline
devices while the initial deployment is small.

Tokens are opaque HMAC-SHA-256 signed envelopes with a v1 domain separator, using
a persistent independently generated 32-byte server signing key. They bind the
account UUID, dataset epoch, token kind, position, expiry, and snapshot UUID where
applicable. The maximum token size is 2048 bytes. A snapshot token lasts 24 hours.
Change cursors last 30 days and receive a fresh expiry on successful polling,
including empty polls. Expired cursors require a new snapshot even though history
is retained. Tokens for another account receive 403; token epoch mismatch receives
409; malformed/tampered/wrong-kind tokens receive 400. A cursor ahead of the
server's current sequence also fails closed with epoch_mismatch.

## Upload operations

`POST /api/mobile/v1/operations` accepts exactly one operation. All requests contain
`epoch`, `operation_id`, and `action`. The first supported actions are:

Create:

```json
{
  "epoch": "52a708d7-8760-44df-9669-1f47485b694d",
  "operation_id": "7fc22af4-3f6d-4fb0-b7e2-2ccfbd390ccb",
  "action": "create",
  "note_id": "ad296740-2e5d-4352-b338-dbe3bd656e7b",
  "title": "Shopping",
  "content": "Milk\nCoffee",
  "tags": []
}
```

Use the local note UUID as `note_id`. Default metadata matches browser create.
A note UUID is never reused, even after permanent deletion. A new operation ID
cannot recreate a used UUID; return `note_id_used` and reconcile explicitly.

Edit uses the same fields with `action: "edit"` and mandatory `base_version`:

```json
{
  "epoch": "52a708d7-8760-44df-9669-1f47485b694d",
  "operation_id": "dd0afad0-1d25-47f3-abdd-23c8077d1585",
  "action": "edit",
  "note_id": "ad296740-2e5d-4352-b338-dbe3bd656e7b",
  "base_version": "42",
  "title": "Shopping",
  "content": "Milk\nCoffee\nBread",
  "tags": []
}
```

All text/tag fields are required; an omitted field cannot mean accidental erasure.
`base_version` must equal the note's current sync version at commit. Edit supports
active and archived notes without changing their collection, and rejects trashed,
read-only or private notes. A metadata change also makes an old edit stale.

### Commit and receipt semantics

For success, return HTTP 200 for both first delivery and replay:

```json
{
  "operation_id": "dd0afad0-1d25-47f3-abdd-23c8077d1585",
  "note_id": "ad296740-2e5d-4352-b338-dbe3bd656e7b",
  "outcome": "committed",
  "committed_version": "45"
}
```

Receipts never return note content, titles, or tags. A replay after a privacy
lock/deletion still reports historical commit metadata without revealing text.
HTTP 200 is an acknowledgement, not permission to display cached private data.
Normal authenticated changes determine the current remote state.

For each new mutation, within one write transaction, revalidate session/account,
check epoch, look up receipt, validate note ownership/state/version, perform the mutation, append its
event, and store the receipt. A crash commits all or none. Concurrent identical
operations resolve to one mutation and the same receipt. Duplicate checking is
BEFORE current-state/version checks: a successful edit remains acknowledged even
if another device has since edited, locked or deleted its note.

An authenticated read preflight checks CSRF, epoch and an existing receipt before
costly Markdown rendering. A matching committed receipt can be acknowledged from
that read snapshot without writing or rendering anything. Otherwise normalization
and rendering occur outside SQL, followed by the full write-transaction checks
above, including another receipt lookup to handle concurrent delivery. Temporary
SQLite write contention can return 503; retrying the identical operation resolves
to the same receipt. Nothing is acknowledged before commit.

Receipt primary identity is `(account_id, epoch, operation_id)`. Compare a keyed
SHA-256 digest of a deterministic encoding of the typed request: fixed field order,
length-prefixed UTF-8 values, exact text, explicit action and base version. JSON
whitespace/key order is irrelevant; array order remains significant. Reject
duplicate JSON object keys and nulls for required fields. Use an epoch-scoped
server secret for the digest so receipts are not a dictionary oracle for short
notes. Never retain payload text in the receipt table or debug output.

The canonical digest order is account UUID, epoch, operation UUID, action, note
UUID, base-version string (empty for create), title, content, then tag count and
each original tag. Strings use an unsigned 64-bit big-endian UTF-8 byte length
followed by their bytes; tag count is also unsigned 64-bit big-endian. The HMAC
domain prefix is `gnotes-mobile-operation-v1` followed by a zero byte. Original
tag order/case participates in the digest; normal server tag normalization affects
stored note tags only. This v1 encoding must remain stable for persisted receipts.

Retain committed receipts and used note UUIDs for the lifetime of the epoch.
The same operation ID with a different payload returns `operation_id_reused`;
do not silently re-execute after cleanup. Requests rejected before commit do not
consume operation IDs. Once a user changes a rejected payload, the client still
uses a new operation ID to preserve immutable queue semantics.

The client durably records acknowledgement for the submitted generation only;
later local edits remain pending. Do not replace the editor with older submitted
text when acknowledging a delayed response.

## Errors and recovery

All errors from the new endpoints use:

```json
{"error":{"code":"version_conflict","message":"This note changed. Review both versions.","retryable":false}}
```

| HTTP | Code | Client action |
| --- | --- | --- |
| 400 | `invalid_request` | Keep draft; surface validation failure. |
| 401 | `authentication_required` | Pause queue; reauthenticate same account. |
| 403 | `csrf_invalid` | Refresh session description once; do not loop. |
| 403 | `access_denied` | Pause affected work; never change account identity automatically. |
| 404 | `note_unavailable` | Preserve pending draft; reconcile. Do not expose other accounts' note existence. |
| 404 | `endpoint_unavailable` | Check capabilities; do not fall back to browser writes. |
| 405 | `method_not_allowed` | Use the advertised method; do not retry unchanged. |
| 409 | `version_conflict` | Fetch current state; preserve base/local/remote for resolution. |
| 409 | `operation_id_reused` | Stop affected work; immutable operation contract violated. |
| 409 | `note_id_used` | Reconcile original UUID; never allocate a replacement automatically. |
| 409 | `epoch_mismatch` | Suspend old operations/mappings and resnapshot; require explicit recovery of local edits. |
| 410 | `cursor_expired` | Resnapshot without discarding pending drafts. |
| 410 | `snapshot_expired` | Restart snapshot without discarding pending drafts. |
| 413 | `payload_too_large` | Keep draft; explain limits. |
| 423 | `note_locked` | Pause affected work; apply current privacy/read-only state. |
| 429 | `rate_limited` | Respect `Retry-After` in seconds; retain operation identity. |
| 503 | `temporarily_unavailable` | Back off; retain operation identity and local work. |

Old endpoints retain their existing response formats. A proxy/network may return
HTML, 502/504, or no response: treat that as an uncertain transient outcome,
never a successful commit or a reason to allocate a fresh operation identity.

Add `GET /api/mobile/v1/notes/{note_id}?epoch=<epoch>` for conflict reconciliation
across all collections. Return one current record (including private or deletion)
under current authorization. Unknown/unowned UUIDs get the same 404 response.

## Storage and writer integration

Proposed additive data: account/note UUIDs; singleton dataset epoch and digest
secret; note sync versions; content-free account change log; durable deletion
identities; operation receipts; temporary snapshot manifests. Exact SQL and
migration ordering belong to the implementation change.

Use database triggers or an equally comprehensive transaction layer to capture
ALL material note writes. Rendered-HTML cache refresh alone is not a material
change. Existing text revision handling remains separate; do not broaden it to
all metadata without checking browser save behavior. Trigger ordering and
recursive text-revision updates must not create duplicate semantic events.

Writer inventory requiring integration and regression coverage:

| Source | Mutations |
| --- | --- |
| `main.go` | Create, text update, color, recycle one/all, restore one/all, empty trash, pin/unpin. |
| `draft.go` | Finalize draft into a note, including lost-response retry handling. Draft text itself stays outside mobile sync. |
| `archive.go`, `bulk_remove.go` | Archive/unarchive, date/all archive and recycle operations. |
| `favorites.go`, `tags.go`, `note_lock.go` | Favorites one/date, tags, read-only state. |
| `privacy.go` | Lock/unlock one/all and title visibility changes. |
| `transfer.go` | Import insertions, including skip/copy duplicate modes. |
| `admin.go`, `auth.go` | Account deletion/cascades, account deactivation and session revocation. No cross-account event disclosure. |
| `note_pages.go` | Rendered-content cache writes: explicitly exclude when source state is unchanged. |
| Direct SQL/maintenance | Source-note writes must be captured; cache-only writes excluded. |

Migration seeds versions for all existing notes without rewriting content or
altering browser text revisions. Startup/restart retains epoch. Restoring a
database backup MUST rotate epoch and receipt-digest secret before accepting
traffic; old cursors and pending operations then fail closed. Both supported
restore scripts now enforce candidate preparation before installation. Offline
file replacement cannot be detected reliably from the restored database alone;
manual replacement-host recovery must use the same preparation command.

## Implementation order

1. Add identities, epoch/version storage and migration tests on isolated databases.
2. Capture all writers and verify atomic content-free event/tombstone production.
3. Add session, single-note, snapshot and changes routes with auth/privacy tests.
4. Add operation transaction/receipt handling and failure-injection tests.
5. Update restore tooling and test old-client/epoch recovery.
6. Run existing browser/server regressions, then begin Android networking against
   the development server. Production activation requires a separate deployment.

## Storage foundation implemented locally

`internal/db/mobile_sync.go` now adds `users.sync_id`, `notes.sync_id`,
`notes.sync_version`, and the singleton `mobile_sync_state` with epoch and global
sequence. One transaction backfills identities/versions and installs triggers.
Identities are validated, unique and immutable. Inserts, material updates and
permanent deletes advance the sequence. `mobile_sync_notes` reserves every used
note UUID and records its current owner, last version and deletion state.
`mobile_sync_events` stores only account IDs, sequence numbers and note UUIDs.
These records commit or roll back with the note write. Old events must be resolved
against current ownership/privacy, never treated as saved note payloads.

Ownership reassignment creates one event for each affected account at the same
global sequence. An event for a former owner must resolve to a removal record
when the note now belongs elsewhere; it must not disclose the new owner's text.
Legacy unowned notes produce no account-visible events until claimed. Account
deletion removes that account's event history and unlinks its UUID reservations
from the removed account; the random note UUID and deletion version remain to
prevent reuse. No note text or account name is retained in those reservations.

The migration backfills current note references at their existing versions and
replaces the previous counter-only triggers transactionally. Repeated startup
does not duplicate events. It cannot reconstruct deletions that predate history
installation; mobile sync is not enabled until the complete backend milestone.
`INSERT OR REPLACE` of existing notes and integer row-ID changes are rejected so
maintenance cannot bypass identity/deletion tracking. Supported changes use
INSERT, UPDATE and DELETE with immutable identities.

The existing browser revision/cache triggers remain separate. SQLite `RETURNING`
observes rows before AFTER triggers: future mobile handlers must query the final
UUID/version within their write transaction rather than relying on an INSERT or
UPDATE RETURNING value for these trigger-managed columns. Raw sync-version and
state columns are internal bookkeeping, not fields accepted by existing APIs.

Epoch survives ordinary restarts. Operation receipts and a separate epoch-scoped
receipt key are stored as described below. Restore-epoch rotation is now
implemented through the offline candidate preparation described below.

## Read endpoints implemented locally

`cmd/server/mobile.go` registers the session and single-note GET routes. Each
request validates the existing session cookie, expiry, active account and epoch
within the same read transaction used for note ownership/state. Requests already
in flight use that consistent snapshot; a subsequent request sees a committed
privacy lock, revocation or ownership change. The transaction ends before JSON
output so slow HTTP clients cannot retain the only database connection.

Readable, private and deleted responses have separate wire types. Private types
cannot serialize a body or tags; deleted types carry only kind/UUID/version.
Archived and trashed notes retain their state and UTC dates. Empty tags are always
an array; large versions remain decimal strings. Unknown/unowned UUIDs return
identical 404 errors, including tombstones owned by another account. Missing
creation time or inconsistent registry/privacy data fails closed with 503 rather
than fabricating data. Backend failures and canceled requests never clear cookies
or misreport valid sessions as expired. All endpoint responses are no-store JSON.

## Snapshot and change endpoints implemented locally

`cmd/server/mobile_downloads.go` implements signed pagination, current-state
resolution and metadata-only snapshot creation. `mobile_sync_security` retains
the token signing key, and `mobile_sync_snapshots` plus
`mobile_sync_snapshot_items` retain account-scoped fixed reference manifests.
They contain no copied titles, bodies or tags. Account deletion cascades snapshot
metadata; replacement commits atomically, preserving the prior snapshot if the
replacement transaction fails. Manifest gaps fail closed rather than falsely
completing a partial download.

POST bodies are bounded and decoded before acquiring a database connection, with
duplicate/unknown fields, invalid UTF-8 and non-JSON content types rejected. CSRF,
current account/session and epoch are checked within the write transaction;
responses are sent only after commit and connection release. Download pages use
the same read-snapshot and connection-release rules as single-note reads.

Events and manifest references are resolved under current authorization/privacy.
A known reference whose note now belongs elsewhere returns a minimal removal
record; the public single-note endpoint continues to return an indistinguishable
404 for unowned/unknown UUIDs. Replaying an old token never returns historical
private text. Replacing a snapshot invalidates its old page tokens but leaves the
independent change cursor valid. Neither GET pagination nor snapshot creation
advances note versions or modifies note content.

## Upload endpoints implemented locally

`cmd/server/mobile_operations.go` implements strict create/edit decoding, receipt
lookup and transactional note writes. Requests require exactly the documented
fields, explicit non-null text/tag values, canonical positive decimal edit bases,
valid UUIDs and JSON/UTF-8. Unpaired surrogate escapes are rejected rather than
silently converted to replacement characters. Equivalent valid Unicode escapes,
JSON whitespace and field order leave the typed digest unchanged.

`mobile_sync_receipt_keys` stores an independent random 32-byte digest key per
epoch; `mobile_sync_receipts` stores only internal account ID, epoch, operation
UUID, keyed digest, note UUID and committed version. The internal account ID
resolves to the immutable account UUID included in the digest. Account deletion
cascades receipts; note UUID reservations survive. No expiry cleanup re-enables
old committed operations.

Creates use the client note UUID and normal server defaults. Reusing any reserved
note UUID with a new operation ID returns note_id_used without identifying its
owner. Edits preserve collection/metadata, permit Archive, reject trash/locks,
and check the complete sync version. They also advance the browser text revision.
Unchanged normalized note state creates a receipt without a new material sync
event/version. Replays consult the receipt before current note state and never
return note text. A different payload under a committed operation ID returns
operation_id_reused. Rejected operations do not consume IDs or alter note data.

## Restore handling implemented locally

`internal/db/mobile_sync_restore.go` atomically renews only restore metadata on an
offline candidate: a fresh epoch, empty mobile snapshots/receipts and a new receipt
digest key. Account/note UUIDs, source text, browser revisions, sync versions,
current sequence, events and deletion reservations are preserved at the backup's
point in time. Retaining the download signing key allows old authenticated tokens
to receive an explicit epoch_mismatch. Pre-mobile databases are not migrated by
this operation; normal startup creates their first epoch.

`gnotes db prepare-restore --source STAGED.db [--key-file KEY_FILE]` verifies the
candidate before and after preparation, checkpoints WAL into its main file,
closes/syncs it and rejects known live-file aliases/symlinks. It neither starts
HTTP nor migrates application schema. Both restore scripts prepare their private
candidate before stopping the current service, and require the matching tool for
mobile-era/encrypted backups. Read-only verification never renews metadata. A
failed replacement rolls back to the exact saved prior dataset/epoch.

The isolated encrypted `db recovery-test` also exercises this reset on its
disposable recovered copy, leaving the backup and supplied key unchanged. Normal
application startup, encryption conversion and snapshot creation preserve epoch.

Clients observing an epoch change must quarantine their previous local database
and outbox for recovery, including already-acknowledged notes that may be newer
than the restored backup. Begin a separate clean resnapshot; never automatically
rewrite old queued operations with the new epoch or attach them through reused
integer IDs. Preserve recoverable copies until explicit user reconciliation.
