# Native Android architecture and delivery plan

Status: proposed implementation baseline, November 29, 2026. These are design
decisions and acceptance criteria, not claims about implemented functionality.

## Existing server findings

| Area | Current behavior | Android implication |
| --- | --- | --- |
| Authentication | `cmd/server/auth.go` uses a seven-day `gnotes_session` cookie; `/api/auth/me` returns profile and CSRF token. | Reuse cookie authentication initially; persist credentials encrypted and send `X-CSRF-Token` on mutations. A native HTTP client does not need browser CORS changes. |
| MFA | Login can return `mfa_required` without issuing a session; TOTP and unused recovery codes are supported in `cmd/server/mfa.go`. | Treat MFA as a separate sign-in state, not successful authentication. Do not store passwords or MFA proofs. |
| Account identity | Login and `/api/auth/me` return username/role but not a stable account ID. | Add an immutable account identity before persisted multi-account synchronization; scope every record to server and account. |
| Note data | `internal/models/note.go` contains Markdown, revision, tags, color, pin/Favorites, archive/trash, read-only and privacy state. | Markdown is the canonical editable format. Keep transport models separate from local records and screen state. |
| Updates | `cmd/server/main.go` checks the supplied revision, atomically increments it, returns `X-Gnotes-Revision`, and rejects divergent stale edits with 409. Missing revisions get 428. Identical content retries can succeed. | Preserve revision checks; never overwrite a newer remote version silently. |
| Creation | `/api/notes/create` inserts a new server-assigned ID on each successful request. | An uncertain network response cannot be retried safely without an operation identity. Add durable idempotency before offline creation sync. |
| Listing | `cmd/server/note_pages.go` pages active/archive/trash views, with view-specific cursors. `/api/notes/get` only returns active, non-recycled notes. | These are display APIs, not a consistent incremental sync feed. Missing from a page does not mean deleted. |
| Offline | `cmd/server/offline.go` exports a bounded read-only snapshot and excludes privacy-locked notes. | Existing browser offline reading is not a writable sync protocol. |
| Privacy | `Note.MarshalJSON` redacts private body/HTML/tags and optionally title. Read-only and privacy locks are separate. | Never interpret redacted empty fields as a user's content deletion. Purge clean cached plaintext when a privacy transition is received. |
| Permanent deletion | Empty-trash can physically delete rows in `cmd/server/main.go`. | Persist deletion events/tombstones for disconnected clients; a row-only feed cannot convey permanent deletion. |

## Android foundation

### Product and UI direction

Owner direction, December 5, 2026: the main web app is the visual and workflow
reference for Android, with the Pixel 6a as the primary usability target. Preserve
familiar terminology, colors, note presentation and recognizable actions as those
features are implemented. Adapt navigation, spacing and controls to the phone,
including comfortable touch targets, system insets, Android Back behavior and an
editor whose actions stay accessible with the keyboard open. Check larger text
and portrait/landscape layouts on the device. Clear local-save, pending-sync and
recovery feedback belongs in the editing experience. Include this usability work
alongside account editing before daily-use readiness; broader feature parity
continues through the staged roadmap.

### Implementation foundation

- Kotlin, Jetpack Compose, Material 3, ViewModel, coroutines and Flow.
- Room for local records and an explicit persistent operation queue. Select and
  validate a maintained encrypted SQLite integration before real notes are stored;
  Room alone does not encrypt a database.
- WorkManager for deferred retries, alongside foreground synchronization. Android
  scheduling is best effort; background execution is not an instant-sync promise.
- One HTTP client and serialization layer, with centralized cookie/CSRF handling,
  bounded requests, cancellation, error classification, and credential redaction.
- DataStore only for non-sensitive preferences. Protect persisted session material
  and the randomly generated local database secret with Android Keystore.
- Begin with one Gradle app module and clear packages for UI, data, sync, and
  security. Extract modules when build or ownership needs justify them.
- Start with constructor injection and a small application composition root;
  introduce a DI framework only if it solves concrete complexity.
- Record compatible stable dependency versions, minimum Android version, target
  SDK, application ID, and signing arrangement when scaffolding. Verify toolchain
  availability first; `/opt/android-sdk` exists on this workstation.

Screens observe local database state through repositories. Network responses are
applied through database transactions rather than directly replacing screen text.
Remote DTOs, database entities, and editor models have distinct responsibilities.

## Durable editing and synchronization

### Local state

Each note has a local UUID, optional remote ID, account/server identity, current
local text and metadata, last acknowledged remote revision, and a local edit
generation. Keep the acknowledged base content for conflict comparison.

Store the edited content and its queued operation atomically. Serialize local
writes in edit order. Show "Saved on device" only after database commit and
"Synced" only after the server acknowledgement is durably recorded. Until commit,
show a saving state; an OS kill before commit cannot be promised lossless.
Do not depend on an activity-close callback for the only save. Keep a failed local
save visible with the text and an explicit retry/copy path.

Use separate states for saving locally, queued, syncing, synced, conflict,
sign-in required, and local-storage failure. Network failure must not be reported
as successful synchronization or prevent local editing.

### Uploads

Use a persistent operation UUID for each immutable upload payload. Retry that
same payload with the same identity after an uncertain result. New edits while
an upload is running get a later generation; acknowledging the older generation
must not mark those edits synchronized or replace their text.

Allow one uploader per account, serialize dependent operations per note, and map
local UUIDs to server IDs transactionally after create acknowledgements. Queue
records, not WorkManager job count, define outstanding work. Delay transient
retries with backoff; respect rate-limit retry hints. Pause on authentication,
authorization, validation, privacy locks, and conflicts instead of looping.

### Conflicts and deletions

On revision mismatch preserve base, local, and remote versions. Start with explicit
comparison and recovery choices; automatic text merging is deferred. "Use my
version" must be a new revision-checked write based on the newly fetched remote
version, not an unconditional overwrite. Let the user retain either version as a
separate note. Never treat clock timestamps as write authority.

A remote archive, recycle, permanent deletion, or read-only transition must not
erase unsynchronized local edits. Retain a clearly separate recovery draft, with
actions constrained by current server permissions. Never auto-recreate a remotely
deleted note. A privacy lock has stricter treatment described below.

### Downloads and initial sync

Add an account-scoped, monotonic change sequence independent of note ordering and
device clocks. Every server mutation path, including browser writes, bulk actions,
privacy changes, imports, and permanent deletion, must publish its event in the
same transaction as the mutation. Inventory every writer before implementation.

The contract must include a consistent initial snapshot and cursor boundary,
bounded pages, retained deletion/visibility events, and atomic application of each
page and cursor locally. A feed payload must enforce current privacy/ownership at
read time; historical events cannot retain or disclose previously visible text.
Changes during pagination cannot be skipped. Never infer deletion from an
incomplete download or an interrupted initial snapshot.

Specify cursor retention/expiry and restore recovery. A server database restored
from an older backup needs a new dataset epoch; an old cursor must trigger full
reconciliation while preserving local edits. Local server-ID mappings must not
attach recovered edits to different notes after an ID is reused.

On an epoch change retain the entire previous local database and outbox as a
quarantined recovery copy, including acknowledged notes that may be newer than
the restored backup. Build the new baseline separately; do not automatically
rewrite queued requests with the new epoch. Remove the old recovery copy only
after explicit user reconciliation. The server reset is implemented locally;
this Android recovery behavior remains an application release gate.

## Required server contract work

Write the exact request/response schemas and compatibility tests before Android
network implementation. Proposed additions are additive to the browser API:

1. Stable account identity, dataset epoch, and explicit protocol capabilities.
2. Durable, account-scoped operation receipts. Apply the note mutation and receipt
   atomically; retries return the original result without a second mutation.
   Reject the same operation ID with a different payload. Define retention so
   old offline retries never become duplicate creates after receipt expiry.
3. Snapshot/change-feed protocol with retained deletion and visibility events,
   consistent pagination, current-state redaction, and cursor-expiry handling.
4. Revision-checked mobile mutations for supported actions. Audit all existing
   writers for revision/event consistency rather than assuming content updates
   cover metadata, privacy, archive, and bulk actions.

An additive versioned mobile sync surface is preferable to silently changing
existing list endpoints. Choose exact endpoint names during contract design.
Existing cookie/CSRF authentication remains until a concrete requirement warrants
a separate token protocol; do not introduce JWT merely because this is Android.

## Privacy, credentials, and recovery

The Android app never receives Kagoya's whole-database key. Device storage uses
its own independent random secret. Server-side SQLCipher is not end-to-end
encryption and does not automatically protect downloaded phone data.

Exclude local notes, queue, credentials, and device key material from automatic
cloud backup and device transfer, using rules for supported Android versions.
Provide a separate deliberate encrypted recovery/export path before primary use;
local-only edits cannot be recovered by downloading the server database.
Test database files, WAL, temporary files, search indexes, logs, crash reports,
clipboard behavior, and notification previews for unintended content exposure.

Use one active account initially, but scope persisted data by normalized HTTPS
server origin and stable account identity. Reject cross-origin redirects carrying
credentials. Release builds use HTTPS and platform certificate validation.
401 pauses uploads and preserves local drafts; reauthentication must verify the
same identity before resuming. Explicit sign-out must disclose pending edits and
offer synchronization/export before an intentional local-data deletion. Cancel
workers, clear credentials and in-memory state, and define how failed remote
logout/revocation is retried without exposing cached data to another account.

Private notes remain unavailable offline in the first release. Receipt of a
privacy lock removes clean cached text, indexes, and previews. If a lock arrives
while unsynchronized edits exist, quarantine them in encrypted storage with no
normal preview; access/recovery requires fresh server authorization and the
appropriate privacy unlock. A redacted server response must never overwrite a
pending draft with empty text. Finalize this policy and tests before real accounts
are connected.

December 5 recovery-proof specification: the local optional `local_recovery`
endpoint requires fresh account password, enabled MFA and configured privacy code
for a request-bound local recovery action. It can confirm current registry
ownership of private notes or owned deletion tombstones without returning server
text, unlocking normal reads or granting write authority. Unknown or transferred
records remain denied, including history missing from a restored server. This is
implemented in local server/client source, not deployed or wired into the normal
recovery screens. See [RECOVERY-AUTHORIZATION.md](RECOVERY-AUTHORIZATION.md).

A disconnected device cannot discover a lock or revocation made elsewhere.
Document that limit honestly; local device/app locking protects already downloaded
notes while offline. Device unlock requirements, app-lock timeout, and Keystore
authentication policy must be settled together with background-sync behavior.
If the device key is lost or invalidated, do not silently delete pending local
data or create a replacement database; show a recovery state and explain limits.

## Release gates

Before using real notes daily, demonstrate against isolated data:

- Durable acknowledged local saves across activity recreation, process death,
  phone reboot, full storage, and failed database commits.
- Offline create/edit across restart, followed by exactly one server result when
  responses are lost and uploads are retried.
- Concurrent browser/phone edits, edits during an in-flight upload, and a newer
  server change after a lost response, preserving every recoverable version.
- Archive/recycle/permanent deletion, privacy/read-only changes, all relevant
  bulk/import writers, cursor expiry, and restored-server epoch changes.
- MFA sign-in, expired/revoked sessions, account changes, rate limiting, and a
  Kagoya-style outage without losing local drafts.
- Encryption, backup exclusions, device key failure, and encrypted export/restore,
  plus real schema migrations with pending edits and no destructive fallback.
- Phone tests for keyboard/insets, text selection, accessibility, dark mode,
  long notes, large collections, and search responsiveness.
- Existing server/browser regression checks before deploying sync support.

Use JVM tests for queue/conflict logic, Android instrumentation for persistence,
encryption, migrations and lifecycle, Go integration tests for protocol guarantees,
and a physical phone for editing and offline recovery. Mock-only tests are
insufficient for synchronization durability.

## Reference guidance

These platform documents inform the proposals above; they do not provide GNotes'
sync protocol or choose its product/security policies:

- [Android offline-first architecture](https://developer.android.com/topic/architecture/data-layer/offline-first)
- [Android data layer](https://developer.android.com/topic/architecture/data-layer)
- [Compose-first guidance](https://developer.android.com/develop/ui/compose/first)
- [Android backup configuration](https://developer.android.com/identity/data/autobackup)
