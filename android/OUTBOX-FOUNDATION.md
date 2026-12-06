# Android account draft and upload foundation

Current integration, December 6: 0.2.14 connects the uploader to confirmed
**Sync draft** in the account draft list, targeting one saved draft at a time.
It settles immutable requests before newer saved revisions, preserves persisted
holds and enables no worker. Successful explicit credential/MFA sign-in can clear
authentication holds without uploading. See [ACCOUNT-EDITOR.md](ACCOUNT-EDITOR.md)
and PROGRESS.md for current validation. The foundation descriptions below record
earlier checkpoints.

December 1, 2026. Version 0.2.4 added internal storage/protocol support; 0.2.5 adds
a serialized uploader and explicit conflict decision methods. The normal app still
offers local editing and a read-only online reader. No account editor, worker or
production UI invokes this foundation yet. It does not import local notebook
notes into an account or create the work database during normal reader startup.
The account editing/recovery interface still needs lifecycle and restriction
gates below; account-draft export internals were added in 0.2.6 as noted next.

December 5 follow-up: `0.2.6-account-recovery` adds the internal encrypted archive,
transactional account snapshot and fresh-authorization controller described in
[ACCOUNT-RECOVERY.md](ACCOUNT-RECOVERY.md). Account recovery UI, active-outbox
restoration/reconciliation and unavailable-note recovery remain open. Version 0.2.7
adds export/verification screens, lifecycle counts and preserving sign-out. The original
0.2.4–0.2.5 foundation history below is retained.

December 5 follow-up: `0.2.11-access-check` connects content-free foreground
reconciliation to **Check current access**, using the uploader's process-wide gate.
It pages known draft IDs (100 at a time), rechecks identity around reads and
persists access observations without touching frozen operations or upload holds.
It does not settle uncertain writes or enable conflict decisions/account editing.
Server recovery support is deployed in rc.26; older statements below are history.
Version 0.2.11 is installed with data preserved; all 35 selected Pixel checks
pass (155.28s), including new access-paging and encrypted reopen tests.

Installed 0.2.12 connects confirmed-conflict comparison/choices. UI decisions
first retain a passphrase-encrypted single-draft recovery snapshot, then recheck
current identity, visibility, remote version/content and local generation before
replacing the rejected request. Failed preservation leaves original work in place;
no upload starts. Uncertain requests are not replaceable. Native storage tests
cover both choices, full recovery quota and stale remote versions. All 12 screen
checks pass in one final run (34.528s), with all 28 storage/recovery cases also
passing: all 40 selected checks across suites. See PROGRESS.md and ACCOUNT-RECOVERY.md.

## Durable work

`account-work.db` is a separate Room/SQLCipher database. Schema version 2 adds
persistent retry/auth controls through an explicit 1-to-2 migration that preserves
version-1 drafts and frozen operations. It uses the existing independently generated device database secret,
Keystore envelope, FULL synchronous checks, memory-only temporary content,
preserving corruption callback and backup/transfer exclusions. Key-envelope
creation now refuses replacement when any account-work database/WAL/SHM exists.
The local notebook and disposable reader cache schemas remain unchanged.

Partitions use fixed HTTPS origin, stable account UUID and dataset epoch.
Activation requires freshly verified server identity. A different epoch for the
same account quarantines the old partition transactionally, retaining all drafts,
acknowledged bases and frozen operations. A quarantined partition cannot be
reactivated, uploaded or acknowledged automatically. Different accounts remain
separate. Raw DAO recovery reads are internal; they are not authorized previews.

A draft stores current title/Markdown/tags, local generation, acknowledged
generation, acknowledged base/version, restriction/conflict state and observed
remote recovery state. A save checks its expected generation. Saving the draft
and creating an outbox entry occur in one transaction. Each note has at most one
frozen operation. New typing updates the draft while preserving that operation's
UUID, payload and generation. An acknowledgment commits the submitted base and
acknowledged generation, removes only that operation and atomically enqueues any
newer generation with a fresh UUID and the acknowledged base version. Failed
inserts/acknowledgments roll back the entire transition. A delayed or repeated
receipt cannot replace newer typing or incorrectly mark it synchronized.

In 0.2.14, a new empty editor draft is retained without an operation until its first
meaningful title/body save. Empty saves do not freeze new invalid payloads. Legacy
empty creates from 0.2.13 remain immutable until a definitive server 400
invalid_request; only then can confirmed per-draft sync transactionally replace
that blank request with a newer meaningful generation, retaining all user text.
An uncertain result or mismatched error status cannot authorize replacement.

Remote conflict, privacy, deletion, read-only and trash observations pause
uploads and preserve local recovery data and frozen operations. Privacy removes
normal remote text from the recovery record; existing local/base text remains
only as encrypted restricted recovery material, with no preview UI. Older
observations cannot undo a restriction, and inconsistent equal-version states
fail closed. Lifting a restriction does not automatically resume uploads.
Explicit conflict methods require fresh server authorization, a definitively
rejected operation or settled receipt, the reviewed generation and a fresh remote
version. Use local queues a new immutable operation against that version; Use
remote intentionally adopts the current server text and removes the rejected
operation. The future UI must present/confirm these choices. Quarantined epoch
reconciliation and restricted/deleted-note recovery/export are not implemented.

## Protocol

The Kotlin client can submit a frozen create/edit operation to the existing
`POST /api/mobile/v1/operations` endpoint. It revalidates the session, exact
account/epoch and advertised write capability first, uses fresh CSRF metadata,
and checks receipt identity/outcome and exact signed-64-bit version strings.
Origin/TLS/redirect restrictions remain unchanged. The production transport permits
the protocol's 2 MiB request bound only for this exact POST; other requests retain
the existing 16 KiB bound. Request byte arrays are cleared after use.

The client retains structured error codes without trusting server message text.
A CSRF rejection does not discard the in-memory cookie at the transport layer;
the uploader refreshes session metadata and retries the same operation at most
once for `csrf_invalid`. Login/logout/session verification/operation submission
share the MobileApi monitor, preventing a credential change between write
identity verification and its POST. There is no automatic login retry.
Callers must reuse the same frozen operation after an uncertain response and must
never treat an upload receipt as a download cursor.

## Serialized upload and recovery controller

`AccountUploader.synchronize` performs one bounded foreground run (default 50,
maximum 100 eligible notes) under a process-wide mutex shared by all controller
instances. A fresh identity must match the requested account and epoch. Transient
network/408/429/5xx failures retain the frozen request and persist exponential
backoff (5 seconds to 5 minutes, with Retry-After honored). A new controller
respects the stored deadline before making requests. Auth/access failures pause
until explicit same-account reauthentication; malformed/unsupported responses
pause for protocol recovery. Nothing automatically retries credentials. Only matching HTTP-status/error-code
pairs establish definitive note rejection; mismatched responses retain the
original operation for retry or protocol recovery.

A receipt is durably acknowledged before further work. Failed/canceled local
acknowledgment keeps the original queue entry for replay. Current-state reads
then enforce privacy/deletion/lock observations; a receipt never authorizes
content previews. Restricted drafts have no normal preview or upload. A conflict
learned before an uncertain receipt is settled can replay only its original
conditional request, establishing whether it committed before any replacement.
Observed versions cannot regress an acknowledged base. Paused notes do not consume
the per-run limit or prevent other eligible notes from progressing.

Conflict review reads fresh server state before returning base/local/remote text.
Private/read-only/trashed/unavailable notes cannot produce an editable review.
Resolution revalidates account/epoch, access and the reviewed remote version, then
checks the local generation in the database transaction. A changed website version
requires a new review. A stale choice cannot discard a newer generation. Replacing
local text with remote text is an explicit intentional discard, not an automatic
conflict policy. The controller exposes content-free summary counts, including
quarantined work, only after verifying the original account. Sign-out pausing
retains all drafts/operations; a future UI must cancel active jobs, hide content
and disclose/export pending work before any intentional discard.

## Verification

JVM regressions cover generation/receipt ordering, stale writes, mismatched and
large-version receipts, privacy/deletion/lock preservation, equal-version guards,
Unicode/size validation, independent tag copies, identity/epoch/capability upload
preflight and structured errors.

The actual Kotlin API passed the isolated Go/TLS fixture with synthetic accounts:
MFA/recovery login, session recreation, pagination/privacy/deletion and incremental
updates, plus a >16 KiB create, deliberately lost committed response, exact retry,
edit/replay, stale-edit conflict, immutable-operation rejection, one resulting
note and receipt replay after reauthentication. The same fixture now runs the uploader
through a lost committed response, persisted backoff, controller recreation,
receipt acknowledgment and explicit Use local conflict resolution against fresh
server state. No production writes or real credentials/notes were used.

New Android tests exercise real SQLCipher reopen/wrong-key rejection/plaintext
absence, frozen queue durability, newer edits during acknowledgment, transactional
save/ack rollback, account isolation, epoch quarantine, privacy/conflict retention
and missing-key refusal. Eleven selected Pixel storage checks passed in 12.254s,
including encrypted 1-to-2 migration, persistent retry controls, controller restart
after failed disk acknowledgment, conflict choice and paused-queue fairness. The
final three migration/controller checks passed again in 4.941s on the final build.
All 64 regular JVM tests pass (one opt-in integration skipped normally), including
account-switch serialization, cancel/restart, one-CSRF-retry bounds, retry deadlines,
auth holds, concurrent controllers/typing, epoch quarantine, stale decisions and
receipt/privacy separation. Both APKs build, lint reports zero errors and native
alignment passes. The foundation build is installed with app data preserved, and normal
MainActivity was reopened after verification. Full execution results are recorded in PROGRESS.md.

## Remaining gates

Before enabling account editing: connect the controller through a verified
account lifecycle and editing/recovery UI; implement restricted recovery
authorization, epoch reconciliation, sign-out disclosure/export of pending work
and deliberate account-draft recovery UI around the 0.2.6 controller.
The existing local Backup/Restore does not export account-work drafts. Process
kill/reboot/full-storage/migration scenarios and end-to-end controller interruption
checks remain required. Do not copy the disposable reader's clear/resnapshot or
sign-out cache policy into this durable work store.
