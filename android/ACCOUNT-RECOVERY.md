# Account draft recovery archive

December 5, 2026. Implemented internally in Android `0.2.6-account-recovery`
(versionCode 9). Version 0.2.7-recovery-ui/versionCode 10 connects export and
file verification to a native account recovery screen. Installed 0.2.12-conflict-review
includes current-access checks, confirmed-conflict choices, retained files and fresh-proof recovery UI. All 40
selected Pixel checks pass, including migrations, copy retries and proof dialogs;
normal GNotes reopened with data preserved. Online notes remain read-only.

Production rc.26 includes the endpoint and recovery capability. Older servers
remain capability-gated. No real-account proof was used during deployment. See
[RECOVERY-AUTHORIZATION.md](RECOVERY-AUTHORIZATION.md).

## Conflict review: 0.2.12

Version 0.2.12-conflict-review adds **Review confirmed conflicts** to a
current-dataset partition that needs attention. It lists up to 100 draft IDs
without revealing local titles. Resolving them reveals any further conflicts.
Only a definitively rejected upload (`version_conflict`) permits a choice; a
conflict observed during reading may conceal an uncertain/lost write response
and cannot replace that original frozen request.

Selecting a draft rechecks identity/current access and compares **Phone draft**,
**Website version** and **Previously synced version**, including tags and selectable
Markdown. Previews stop at 8,000 characters; preservation keeps complete text.
Private, deleted, read-only and Trash notes cannot be compared/resolved normally.
Earlier datasets stay quarantined. Backgrounding, closing or changing accounts
removes comparison bodies and the confirmation dialog.

**Keep phone version** prepares a new revision-checked operation for later sync.
**Keep website version** replaces the account draft on this phone and removes the
definitively rejected request. Neither starts an upload. Each opens a separate
confirmation requiring a new recovery passphrase of at least 12 characters,
entered twice. Before either choice, a transactional single-draft snapshot retains
its full title/Markdown/tags, base, remote state, frozen operation and upload hold
in a passphrase-encrypted file under **Retained recovery files**. Other drafts are
excluded. Existing SQLCipher staging quotas apply; no files are evicted.
For an external copy, cancel and use **Save encrypted account backup** before
choosing a version. The automatically retained file is kept on this phone only.

Fresh identity/access and remote version/content are rechecked after archive
creation, followed by local generation/state checks in the resolution transaction.
Storage failure/full quota, changed versions, lifted/reapplied restrictions and
dataset changes cannot apply a stale choice. A failed/interrupted attempt may
leave a retained file; it never becomes permission to replay its old request.
Retries after a successful choice fail the old generation guard. Comparison and
confirmation never retain passphrases in saved activity state.

Version 0.2.12 is installed with app data preserved. All 12 screen cases passed
together in the final run (34.528s); all 28 device storage/recovery cases also pass,
covering all 40 selected checks across suites. This includes comparison/confirmation,
SQLCipher preservation, reader privacy and preserving sign-out. Account editing
and uploads remain gated separately. Exact status: PROGRESS.md.

## Using the recovery screen

Sign in through **View online notes →**, then tap **Recovery** in the bottom
controls. The screen checks the signed-in account's existing draft partitions,
including retained work from earlier server datasets. No account work database is
created when none exists. A verified new server epoch quarantines older work;
quarantined partitions cannot be silently reactivated. No uploader starts here.

Android 0.2.11 adds **Check current access** for the current dataset's drafts.
It checks up to 100 drafts per action, including drafts with no queued operation;
**Check next drafts** continues larger sets. Checks refresh conflict, privacy,
Trash/read-only and deletion status without uploading, replacing frozen requests,
clearing retry/sign-in holds or acknowledging unsynced text. Missing new drafts
without a server base remain unchanged. A missing previously known note becomes
unavailable, with its local text and original operation retained. A conflict read
alone cannot prove whether an uncertain write was rejected: the original request
stays frozen until its receipt or a definitive rejection settles it. Clean drafts
may refresh from current readable server text; dirty text is preserved.

Checks reverify identity before each read and before publishing its observation.
A changed dataset quarantines old work; earlier partitions are recovery-only.
Counts are observations over time, not an atomic server snapshot. A failed or
interrupted check may have committed some status observations; retry safely
rechecks them. Background/account changes cancel the screen operation and hide
late results. The screen does not show draft titles or bodies during access checks.
Android 0.2.11 is installed with app data preserved. All 35 selected Pixel checks
pass, including narrow/large-text paging and encrypted access-status reopen.

For a partition containing drafts, choose **Save encrypted account backup**,
select a destination in Android's file picker, enter and confirm a passphrase of
at least 12 characters, and choose **Save backup**. Wait for **Account backup saved
and verified**. The local notebook's Backup/Restore remains independent.

**Choose recovery file** checks an existing account archive with its passphrase
and current account/privacy authorization. It works on a fresh installation and
accepts an authenticated older epoch from the same account. The screen displays
only verified counts and an earlier-dataset notice, then releases the decoded
bundle. It does not import notes, expose archived body text, replay operations,
or replace existing drafts. Retaining and reviewing are separate explicit actions
in 0.2.8, described below.

File-picker selection survives its expected activity pause; a chosen document
still requires an explicit passphrase action. Secret dialogs and verification
results are cleared on backgrounding, and in-flight recovery is canceled without
publishing stale success. File output interrupted after writing begins can be
partial. Rotation never saves a passphrase into activity state. Returning to the
screen rechecks account counts. Account changes close recovery for the old account.

Before sign-out, the app rechecks pending work. Unsynced, queued, blocked or
quarantined drafts produce **Keep your account drafts**, with a route to Recovery,
**Stay signed in**, or **Sign out and keep drafts**. Unknown counts are disclosed
rather than assumed zero. Confirmed sign-out persists sign-in upload holds for
that account's partitions, then clears the credential and disposable reader cache.
It never deletes account drafts or operations. A failed pause is reported;
production upload jobs/account editing are still disabled. Reader polling stops
while the recovery screen is open.

The local and online screens now share the website's paper/ink/green theme; the
reader uses serif note headings and bottom Refresh/Recovery/Sign out controls.
This is the first UI pass, not the completed web-parity/editor redesign.

## Retained files and local copies (0.2.8 preview)

**Choose file to retain** accepts an existing account recovery archive, asks for
its passphrase, and rechecks original-account and current note access. Only the
exact bytes authenticated by that operation are committed; there is no second
provider read that could substitute a different file. The original file stays
in place. The encrypted bytes are also retained in SQLCipher storage so later
review does not depend on the provider URI. No passphrase is persisted.

**Review retained drafts** asks for the file's passphrase again and rechecks
access before showing any text. Choose a draft, then either **Keep retained file**
or **Save a local recovery copy**. Copying asks for a separate explicit confirmation
and passphrase, verifies access again, and saves the chosen draft's complete title
and Markdown in the on-device notebook. A shortened body preview is labeled;
the copied body is complete. **Account tags stay in the retained file; the local
notebook does not support tags.** These local notes have no account assignment or
upload operation. The original archive, account drafts, bases and frozen operations
are preserved; no old epoch is reactivated and no historical request is replayed.

The notebook commits a recovery-source record and the new note together. Retrying
that same retained-file/draft choice after a lost result returns the prior copy's
ID and preserves subsequent user edits. A failed provenance write rolls back the
new note too. Different retained files or different installations can deliberately
produce independent copies. Local notebook backups retain their existing format;
this internal retry provenance is not part of that portable archive.

Backgrounding clears decoded review text, selections, dialogs and verification
results. Account changes close recovery. Unavailable/deleted/private server-derived
notes still block review/copy until an authorized recovery path exists; retaining
a file does not grant content access. Retained-file counts are included in
sign-out disclosure even when there are no active account drafts.

Storage changes are explicit and preserving: account-work schema 2→3 adds immutable
archive metadata and 64 KiB ciphertext chunks; notebook schema 1→2 adds copy
provenance. Metadata and every chunk commit in one Room transaction. Chunk index,
count, length and archive digest checks reject incomplete/corrupt stages. Chunking
avoids Android's CursorWindow row-size limit while keeping the 16 MiB archive
payload bound. Retention allows at most 20 files/64 MiB per installation, refuses
new files at the limit, and never silently evicts evidence. Selecting the same
ciphertext again reuses its retained entry. Retained storage is excluded from
cloud/device backups alongside the existing databases.

No account-work database is created by ordinary empty-reader checks. Explicit
retention can create it after authorization. Keep the original encrypted archive
off the phone: staged storage still depends on the phone's device database key.
Operational account-work reconciliation, authorized unavailable-note recovery,
conflict choices and the account editor remain separate gates. These local-copy
choices do not enable daily-use uploads.

## Fresh-proof recovery (0.2.10 preview)

When a supported server identifies an owned private/deleted draft, the action
stops before previewing or copying it. A second explicit dialog asks again for
the backup passphrase, account password, fresh authenticator/unused recovery code
when enabled, and privacy code when configured. Unsupported servers do not ask
for proofs. A changed file/snapshot or server epoch requires a new review; entered
proofs never authorize a replacement file or action. Readable-note recovery keeps
its prior flow. Unknown/transferred note ownership remains blocked.

Current-draft export, retained-file retention, verification, review and selected
local copying all pass through this boundary. A copy binds its selected note and
generation and checks only that note; full-file review/retention checks all
restricted records. User credentials/review state clear on backgrounding or
account changes. Explicit retry requires fresh inputs; an interrupted response
may already have consumed MFA. No successful check is stored as future permission.
See [RECOVERY-AUTHORIZATION.md](RECOVERY-AUTHORIZATION.md) for exact binding and
rollout gates. The 0.2.10 host/controller and all 33 selected native checks pass.
Server release is still required; device cases use synthetic fixtures.

## Contents and authorization

`AccountWorkDao.recoverySnapshot` reads one complete account/epoch partition in a
Room transaction, including quarantined work. It preserves every draft's local,
acknowledged-base and observed-remote text, versions, generation, status and pause
reason, together with frozen operation UUIDs/payloads and persisted uploader
controls. Other accounts/epochs are excluded. SQLite checks encoded text size
before loading rows; record counts and the final encoded payload are bounded too.
Oversized work fails export without truncation. The portable format is unchanged;
0.2.8 adds the preserving local-storage migrations described above.

The source and codec are low-level internals, not authorized preview APIs.
`AccountRecoveryController` is the authorization boundary for recovery actions:

- It verifies the original account before reading local work or opening a file.
- It checks fresh server access for every note before export or returning recovered
  text, and rechecks after encryption before file output. The current server epoch
  must remain stable across each authorization pass. API identity checks and note
  reads share the credential monitor, preventing a concurrent sign-in from swapping
  the account between those requests.
- A private, deleted or unavailable server-derived note blocks the entire action.
  Nothing is silently skipped. Unlock privacy access first; unavailable/deleted
  recovery needs a separately designed authorization path. Existing encrypted work
  stays retained. Read-only or trashed notes may be exported when the server still
  authorizes reading their text; export grants no permission to edit them.
- A ready, originally local create with no acknowledged base or remote observation
  can be exported when the server returns structured 404 `note_unavailable`.
  This preserves its locally authored text and frozen identity even when a create's
  response was uncertain. Other failures block export.
- A fresh session for the same account can authorize an older epoch's archive
  against current note visibility. Neither export nor opening reactivates the old
  partition, changes its upload controls, acknowledges an operation or writes to
  the server. Exact-scope opening checks the selected account/epoch; account-file actions can
  derive the epoch from authenticated bytes while checking the original account.
  The scope is evidence, never authority to replay uploads.

These are online authorization gates. Offline recovery UI, unavailable-note
recovery and persistent restored-server reconciliation remain integration work.
A server permission can change after a successful check; no client export can
revoke a file already deliberately written while access was authorized.

## Portable format, version 1

Suggested extension: `.gnotes-account`, separate from local `.gnotes-android`
backups. No passwords, session cookies, CSRF tokens or device/server keys are stored.

The encryption envelope uses the existing local-recovery implementation with a
separate eight-byte signature, ASCII `GNOTESAW`. All other header fields match
[RECOVERY-FORMAT.md](RECOVERY-FORMAT.md): version 1, fixed 600000 PBKDF2-HMAC-SHA256
iterations, random 16-byte salt and 12-byte GCM nonce, 256-bit derived key, full
48-byte header as AAD and a 16-byte authentication tag. The two signatures prevent
cross-format import. Export accepts 12–1024 UTF-16 passphrase code units; opening
accepts 1–1024, without trimming or normalization. The original local format is
unchanged and its independent-fixture regressions still pass.

Authenticated plaintext uses signed big-endian integers and length-prefixed
strict UTF-8 strings, in this order:

1. Fixed HTTPS origin, account UUID, epoch UUID and partition state strings.
2. Upload control: one byte (0 absent/1 present) and optional reason string,
   eight-byte retry deadline and four-byte failure count.
3. Four-byte draft count; one `AccountDraft.json()` string per draft. JSON integer
   versions retain exact signed-64-bit values, including values above 2^53.
4. Four-byte operation count; for each: operation UUID string, note UUID string,
   eight-byte generation, eight-byte base version (0 for create), and a
   `DraftText.json()` string containing the frozen title/content/tags.

The whole plaintext is limited to 16 MiB and 10000 drafts/operations. Parsing
rejects invalid counts, UTF-8, identity/version/generation relationships, duplicate
note/operation IDs, operations without drafts, different scopes, invalid partition
states/controls and trailing bytes. A frozen operation can precede newer typing;
its generation/base remain tied to the corresponding draft. Authentication must
succeed before parsing. No compressed data or executable rendered HTML is used.

## File handling and integration gates

The controller runs on an IO dispatcher and consumes/clears its passphrase array,
including cancellation before dispatcher entry. Derived key and owned plaintext
byte arrays are cleared where practical; JVM strings and library copies cannot be
promised absent from memory. Only encrypted bytes go to the selected
`RecoveryDocument`. Success requires stream close and exact bounded read-back;
failed/full-storage/partial output is never reported verified. Android providers
use the existing Storage Access Framework document adapter. Provider read-back
does not prove hardware durability or off-device replication.

Export is a snapshot at the local transaction, not a promise to contain edits
made afterward. Future UI must coordinate editing, show the pending-work scope,
confirm the passphrase and deliberate action, map failures clearly, and handle
account changes/backgrounding before presenting recovered content. The controller returns only authorized in-memory evidence. Verification reduces
it to counts; explicit retained-file review can display drafts, clearing them on
backgrounding. Nothing inserts archived operations into the active outbox,
overwrites live drafts or offers automatic replay. Operational reconciliation and
the remaining recovery/editor gates still precede daily-use account editing.

## Verification

- Regular JVM suite: archive round-trip, independent Python-generated Unicode
  fixture, exact large versions, tampering/wrong passphrase/cross-format rejection,
  size/structural limits, newer typing with frozen requests, original-account and
  privacy gates, revalidation after encryption, old epochs, restricted recovery
  after unlocking, local creates, cancellation and failed writes/read-back.
- Isolated real Kotlin/Go/TLS integration: authorized export/reopen preserves
  pending text without changing the server note; a private note fails before
  replacing a previous archive. Existing MFA/download/uploader/conflict cases pass.
- Pixel: real SQLCipher close/reopen, atomic account-scoped snapshot of quarantined
  work, encrypted MediaStore provider export/read-back/reopen, unchanged drafts,
  queue/control/quarantine state and no other-account inclusion. Independent archive
  opens without the original database or device key. Existing local backup,
  encrypted notebook/session/cache and uploader regressions also pass.

Exact run totals and installed build hash are recorded in [PROGRESS.md](../PROGRESS.md).

### Installed 0.2.8 device verification, December 5

All 23 direct synthetic storage checks passed in 95.155s, including account-work
and notebook migrations, encrypted stage reopen, >2 MiB chunked files and partial
write rollback, missing-chunk rejection, quotas, access denial and copy retries
that preserve later edits. All seven distinct native screen checks passed across
the initial run and a targeted rerun after correcting one test's exact-versus-
substring assertion. The correct product success text was already displayed.
The screen run covers 320dp/1.3x text, review/copy consent, secret clearing and
existing reader/sign-out flows. Normal app reopened afterward. These results do
not close the broader lifecycle, landscape, full-picker, app-lock or daily-use
gates. Exact installed APK hash and run details are in PROGRESS.md.
# Portable editor buffers: 0.2.18

Account backups now include retained editor buffers alongside committed drafts
and immutable operations, under the same scoped snapshot/proof checks. Source
buffers remain on-device. Verification reports their count; retained-file review
offers **Save editor buffer as local copy**. This creates only an on-device title/
Markdown copy, preserves later edits on retry and keeps complete tags/metadata
in the original encrypted file. Private/owned-deleted and older-dataset contents
still require fresh authorization; unknown/transferred ownership fails closed.

The existing GNOTESAW envelope and 16-MiB payload limit remain. An optional
big-endian `0x45424631` (EBF1) extension follows operations: count (1–20), then
length-prefixed UTF-8 EditorBuffer JSON records. Scope, unique note/token and
presence of the referenced draft are validated. Snapshot/artifact digests cover
all buffer bytes. New readers accept legacy files without the extension; older
readers reject extended files instead of silently omitting buffers. Oversize or
corrupt backups fail without truncation or deleting originals. No SQL schema or
server protocol change is required. Exact validation is in PROGRESS.md.
