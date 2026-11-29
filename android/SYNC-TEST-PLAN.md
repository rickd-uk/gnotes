# Mobile sync acceptance tests

Status: implementation test specification, November 29, 2026. The cases below
define release requirements for [SYNC-CONTRACT.md](SYNC-CONTRACT.md). The storage
foundation and server read/download/upload/restore routes are tested locally.
Android durability/recovery remain necessary to complete the matrix.

Use isolated databases and the real Go HTTP handler/database stack. Inject failures
at transaction/response boundaries rather than depending on sleeps or live Kagoya.
No production keys, accounts, or notes are test fixtures.

## Migration and writer coverage

| ID | Setup/action | Required result |
| --- | --- | --- |
| M1 | Migrate a populated legacy schema, reopen twice. | UUIDs/epoch persist, note contents and browser revisions unchanged. |
| M2 | Insert/update/delete note through every writer listed in the contract. | Every material committed change is observable for the correct account. |
| M3 | Fail transaction after note mutation but before commit. | No note, version, event or receipt from the rolled-back mutation remains. |
| M4 | Update rendered HTML cache only; perform a no-op metadata write. | Neither produces a semantic sync change. |
| M5 | Trigger a maintenance text update and recursive revision handling. | One material event with correct final state; no infinite recursion or duplicate semantic version. |
| M6 | Delete account with dependent notes/receipts. | Account data removed consistently; no readable events leak to other accounts. |

## Identity, authentication, and wire format

| ID | Setup/action | Required result |
| --- | --- | --- |
| A1 | No cookie, invalid CSRF, expired/revoked session. | Correct error; no mutation or snapshot allocated. |
| A2 | Account B supplies account A's UUID, snapshot token, cursor or operation ID. | No A data revealed or changed; unknown/unowned note errors indistinguishable. |
| A3 | MFA-required login without proof, then valid TOTP/recovery code. | No premature session; existing proof-consumption behavior preserved. |
| A4 | Invalid UUID/version, duplicate JSON keys, null required field, unknown request field, oversize body. | Reject before mutation; no payload in logs. |
| A5 | Unknown response field, a supplementary Unicode character near byte limit, large sequence. | Android can ignore additions and preserves exact values; limits count UTF-8 bytes. |

## Initial download and changes

| ID | Setup/action | Required result |
| --- | --- | --- |
| D1 | Snapshot empty and multi-page accounts with active/archive/trash/private notes. | Complete membership, bounded pages, correct collection and redaction. |
| D2 | Between pages create, edit, archive, lock and permanently delete notes. | Snapshot plus changes converges to current state without losing new notes or resurrecting deleted ones. |
| D3 | Replay a page token after its notes become private. | Current redaction applies; historical content is never returned. |
| D4 | Apply page then simulate process death before cursor commit. | Atomic local transaction prevents a skipped page; replay is safe. |
| D5 | Expire snapshot/start replacement; retry invalid/tampered/cross-account tokens. | Explicit error with no data disclosure; pending local edits preserved. |
| D6 | Large note changes page byte boundaries on a token retry. | Forward continuation covers remaining manifest members; duplicates safe, no omission. |
| D7 | Multiple events for same note, plus other-account events. | Current state returned, no version regression, cursor consumes exactly the covered account events. |
| D8 | Empty result/caught-up feed followed immediately by new commit. | Next poll receives commit; false has_more is not permanent completion. |
| D9 | Permanent deletion followed by replay of older content events. | Current tombstone returned, never resurrected body text. |
| D10 | Maximum-size imported note with characters that expand during JSON escaping. | 8 MiB encoded pages permit progress without omitting or truncating notes. |

## Operations and lost responses

| ID | Setup/action | Required result |
| --- | --- | --- |
| O1 | Commit create, drop HTTP response, retry after restart. | One note; identical content-free receipt. |
| O2 | Concurrent identical operation requests. | One mutation/event, one receipt, no duplicate create. |
| O3 | Same ID, altered payload/action/note/base version; reordered JSON object keys. | Changed meaning rejected; equivalent key order accepted. |
| O4 | Same create UUID with new operation ID after original commit/deletion. | Never creates another note; note_id_used. |
| O5 | Crash before commit/after commit/before response. | All-or-none storage; retry reaches same final committed result. |
| O6 | Browser changes text/metadata/privacy while mobile holds old base. | Stale edit rejected; newer server state preserved. |
| O7 | Successful edit response lost; another device edits/locks/deletes before retry. | Prior receipt acknowledged without reapplying edit or returning old content. |
| O8 | Edit a private/read-only/trashed/other-account note. | Appropriate rejection; no state change or receipt. |
| O9 | Edit archived note, then fetch all collections. | Text changes without unarchiving or losing metadata. |
| O10 | Invalid payload rejected; later corrected request has new ID. | No partial mutation or ID consumption from rejected request. |
| O11 | 429, proxy 502/HTML, dropped TCP response, expired login. | Same operation retained; proper retry/pause, no duplicate create. |
| O12 | Receipt acknowledged while newer local edit is pending. | Only submitted generation acknowledged; current editor/draft retained. |
| O13 | Upload receipt version jumps over another device's event. | Download cursor unchanged; intervening event still downloaded. |

## Privacy and disaster recovery

| ID | Setup/action | Required result |
| --- | --- | --- |
| P1 | Lock note after its snapshot manifest/events/receipt exist. | Every new response redacts it; events/receipts contain no historical plaintext. |
| P2 | Receive private record with clean cache or pending edit. | Clean cache/index purged; pending edit quarantined without normal preview. |
| P3 | Unlock/relock, including hidden-title setting changed in bulk. | Every affected note emits a current-state change; hidden titles stay hidden. |
| P4 | Delete a remote note with a local pending edit. | Recovery draft retained, remote deletion respected, no automatic recreate. |
| R1 | Normal server restart. | Epoch, receipts, identities and cursor continuity retained. |
| R2 | Restore older backup using each supported restore route. | New epoch before accepting traffic; all old tokens/operations fail closed. |
| R3 | Restore predating an account/note, potentially reusing integer IDs. | Old local work cannot attach to replacement identities. |
| R4 | Resnapshot with incomplete staging and pending local work. | Completed clean baseline replaces only clean state; pending work never dropped. |
| R5 | Copy SQL database and inspect event/receipt/manifest fields. | No duplicated plaintext history; digest verification needs epoch secret. |

## Existing baseline verification

The following existing tests cover the current building blocks. Run them before
and after implementing sync; they do not establish the new protocol guarantees:

```sh
env CGO_ENABLED=1 CGO_CFLAGS='-O2 -g -ftls-model=initial-exec' GOFLAGS=-tags=sqlite_fts5 \
  go test ./cmd/server -run 'Test(NoteRevisionPreventsLostEdits|ConcurrentNoteSavesHaveOneWinner|RevisionsSurviveRestartAndMaintenanceWrites|PrivacyLifecycleAndRedaction|MFAEnrollmentAndRecoveryLifecycle|AuthenticationOwnershipCSRFAndAdministration|PagedNotesTraversesLargeCollectionWithoutDuplicates|GetNoteSupportsEditRestoreWithoutCrossingUsers)$' -count=1
```

Full server/browser/encryption/restore checks follow implementation. Physical
Android process-death, offline, editing and security tests belong to subsequent
app milestones, not the Go protocol suite.

Verification on November 29, 2026: all eight selected existing baseline tests
passed with the command above. The 11 JSON examples in the contract parsed
successfully; local document links and whitespace checks passed. Later read-route
coverage is recorded below. Android runtime behavior is not implemented yet.

## Storage foundation verification

`internal/db/mobile_sync_test.go` now tests legacy migration/repeated reopen,
preservation of source text and browser revisions, new identities, metadata/text/
privacy version advancement, cache/no-op exclusion, rollback, UUID guards, and
integer-overflow refusal. The core lifecycle tests run on both plaintext SQLite
and SQLCipher. A concurrent-insert test uses two independent connection pools.
An injected migration failure verifies that new columns/state and backfills roll
back together.

Validation on November 29, 2026: `make test`, race-enabled `./internal/db` tests,
and `go vet ./internal/db` passed using the Makefile's CGO/FTS5 flags.

## Change history verification

`internal/db/mobile_sync_history_test.go` additionally covers content-free event
storage, bulk privacy/archive/recycle/permanent deletion, persistent tombstones,
unowned-note claiming, ownership reassignment, account cascades, UUID non-reuse,
explicit client-generated UUIDs, rejected replacement writes, event-insertion
failure, transaction rollback and upgrading the previous storage foundation.
The material-field tests also assert event/registry consistency. History tests
run on both plaintext SQLite and SQLCipher; independent-pool concurrent inserts
check that every committed note has its event and reservation.

Android durability/recovery tests remain unimplemented; the full acceptance
matrix is not yet complete.

## Read endpoint verification

`cmd/server/mobile_test.go` runs the registered ServeMux routes with real database
queries. `mobile_encrypted_test.go` repeats the suite against SQLCipher. Cases
cover session identities/CSRF/capabilities, rename stability, all collections,
UTC dates, source Markdown, versions beyond JavaScript's exact-integer range,
empty tag arrays, private title/body/tag redaction, unlocks, permanent deletion,
unknown/unowned UUID equivalence, ownership changes, malformed inputs, duplicate
epochs, method/route errors, missing/invalid/expired/revoked sessions, deactivated
and deleted accounts, and backend inconsistency/unavailability. Cancellation
preserves session validity. A response-writer check verifies that the one database
connection has been released before any response body is sent.

Validation on November 29, 2026: the plaintext and SQLCipher read suites passed,
then `make check` passed the full Go suite, server/storage race checks and vet.

## Download endpoint verification

`cmd/server/mobile_downloads_test.go` exercises snapshot creation, empty/replaced
manifests, 205-note pagination across all collections/privacy states, changes
between pages, removed/moved members, snapshot replay after privacy locking, and
snapshot-plus-changes catch-up. A 105-event same-note history checks bounded
incremental pagination and current redaction; deletion replay cannot return old
bodies. Both SQLite and SQLCipher run the suite.

Tests also cover token tampering/account/kind/epoch/expiry scopes, duplicate and
oversized query tokens, unknown/duplicate/invalid POST fields, invalid UTF-8 and
content type, CSRF, request byte limits, an injected replacement failure, manifest
gaps, signing-key/snapshot/session persistence across restart, and account cleanup.
Maximum-size escaped notes check the actual encoded response bound and forward
progress in both snapshot and change pages. A response-writer assertion verifies
that snapshot creation commits/releases the connection before output.

Validation on November 29, 2026: `make check` passed the full Go suite,
server/storage race checks and vet. A subsequent focused race test on plaintext
SQLite and SQLCipher also passed for replay after redaction changes byte
boundaries, confirming that both old continuations and new page responses retain
complete membership and catch-up applies the privacy change.

## Upload verification

`cmd/server/mobile_operations_test.go` runs the registered create/edit route
against plaintext SQLite and SQLCipher. Tests simulate a response dropped after
commit and verify one note/event/receipt on retry; reordered JSON and equivalent
Unicode escapes replay identically, while changed text/IDs/tag order do not.
They cover browser/mobile conflicts, archived edits and no-op edits, current
read-only/privacy/trash/ownership rejection, receipt replay after later state
changes/deletion/restart/session rotation, account scoping/cascades, failures before
and after receipt insertion, SQL release before output, two-connection concurrent
delivery and competing edits, strict decoding/CSRF/size/epoch validation, large
version precision, content-free receipt storage and upload-to-download integration.

Validation on November 29, 2026: `make check` passed outside the sandbox (full Go
suite, server/storage race tests and vet); the initial sandbox run was blocked by
an existing Unix-socket test. A subsequent passing digest compatibility test pins
the persisted v1 HMAC format to an independently calculated Python test vector.

## Restore verification

`cmd/server/mobile_restore_test.go` restores an older standalone backup into a
separate candidate on SQLite and SQLCipher. It verifies that account/note IDs,
source text and versions are preserved, while old tokens and committed/pending
operations are rejected with epoch_mismatch. Only the candidate's main file is
published to catch uncheckpointed metadata. The source backup and original
database remain unchanged; receipt keys renew, signing keys persist, old manifests
and receipts clear, new-epoch writes work, and normal restart preserves that state.

Injected key-insertion failure and cancellation verify atomic rollback. Correct
test keys exercise live-file/hard-link/symlink rejection; encrypted tests check
missing/wrong-key rejection without candidate changes. The legacy-schema test
confirms that the first mobile epoch appears only during normal app migration.
The existing encrypted recovery-test continues to assert source/key immutability.

Both restore-script integration suites test missing/failing preparation tools
before service interruption. The real-server plaintext rehearsal checks new epoch
and source-backup preservation. The encrypted rehearsal captures tokens before
backup, installs through the real Podman restore script, checks HTTP rejection of
old cursors/uploads, then proves a fresh-epoch upload works. These rehearsals use
temporary services/files and generated keys, never production or the owner's key.

Validation on November 29, 2026: `make check` and `make test-operations` passed,
including full Go/race/vet, ShellCheck, operational integration and real-server
plaintext/encrypted restore rehearsals. The root restore test exposed sqlite3
display-mode dependence; fixed-format detection and explicit unexpected-output
failure now prevent silently skipping mobile preparation.
