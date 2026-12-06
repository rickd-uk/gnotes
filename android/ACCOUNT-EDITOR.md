# Account draft editor and recovery preview: 0.2.19

The native editor uses the encrypted account work/outbox store. Version 0.2.14
adds explicit synchronization from the saved-draft list. Editing and saving alone
never upload. Installed/device validation status is recorded in PROGRESS.md.
Version 0.2.15 added foreground editor access polling.
Installed 0.2.16 adds bounded offline account draft creation and reopening.
Installed 0.2.17 adds encrypted editor buffers; installation/device validation is
tracked in PROGRESS.md.
Installed 0.2.18 includes retained buffers in portable account recovery files.

After sign-in, choose **New account draft** to create a draft for the displayed
account. Open a readable online note and choose **Edit account draft** to retain
and edit its title and Markdown. Existing tags are preserved, not edited here.
The on-device notebook stays separate; its notes are never assigned to an account.

Changes save on this phone through one disk writer. Typing during a transaction
keeps the newest full title/Markdown/tags and saves it next. Back/Done waits for
confirmed saves; a storage failure keeps the newest text in the editor and offers
Retry saving. In 0.2.17, an independent encrypted buffer is staged, synced and
read back before the main draft save. **Recovery buffer saved · Draft save needs
retry** means the matching newest buffer was confirmed on this phone; it does
not mean the main draft or website is updated. The editor can then close and
recover on reopening. If preservation also fails, it stays open and explicitly
says the newest text is only in memory. Text still marked Saving may be lost
before a buffer commit; physical full-storage and abrupt power-loss gates remain
open. Saved status explicitly says
**Saved on this phone · Not synced**. Saving does not start a network upload.

**Account drafts** lists up to 100 unsynced current-dataset draft IDs and review
status, including new notes absent from the server. Titles/bodies are withheld
until explicitly opened with fresh access checks. New drafts are retained even
when empty; explicit discard and richer draft-list presentation are later work.

Retained editor buffers also keep their draft ID in the list, even if its main
draft is clean. Opening rechecks account/dataset and current note access (or the
bounded offline permission) before recovery. The buffer binds full original
title/Markdown/tags, generation/base, latest text and a fresh token. An unchanged
anchor can be recovered; a buffer already committed before process death clears
without another generation or operation. Frozen upload requests remain unchanged.

If the base/generation changed, editing pauses for a retained-buffer preview and
**Recover as separate account draft** with confirmation. This requires connection
and fresh current access/create capability. The original draft remains intact;
the full retained title/Markdown/tags become a separate unsynced account draft.
Durable provenance makes an interrupted acknowledgment idempotent and preserves
later edits to that recovered copy. The preview is bounded to 32,000 characters
per text field; the complete text is recovered. Nothing uploads automatically.

Buffers use authenticated encrypted AtomicFiles in no-backup storage, with a
domain-separated key derived from the existing device secret and filename-bound
authentication. Missing keys/corrupt files fail closed and remain for recovery.
Limits are 20 files, 32 MiB per file and 64 MiB total; no oldest-buffer eviction
occurs. Failed main saves preserve newer pending typing without retrying the
main transaction; a failed buffer update never claims that newest revision durable.

Sync waits while a retained buffer exists. Sign-out counts/discloses and keeps
buffers. Version 0.2.18 snapshots committed drafts, frozen requests and retained
buffers together for encrypted portable backup; it never clears the originals.
Private/owned-deleted notes and earlier datasets use the existing fresh account/
privacy/MFA proof flow. Unknown or transferred ownership remains blocked.
Retain the file in Recovery, review the original note, then choose **Save editor
buffer as local copy** to copy its full title/Markdown into the on-device notebook.
Tags, anchor, token and original frozen requests remain in the encrypted file.
Copies are idempotent and preserve later local edits; no account work is activated
or uploaded. Keep the verified file off the phone with its passphrase separately.
Losing the phone/key or clearing data before external backup can still lose buffers.

After **Done**, open **Account drafts**, choose **Sync draft** beside the desired
ID, then confirm **Sync this draft**. Only this draft is submitted. The action
settles its immutable pending request and, if needed, submits its newer saved
revision, bounded to two uploader passes per confirmation (including the existing
guarded CSRF retry within a pass). This includes a new draft
whose initial frozen create payload predates typing. A lost response retains the
same operation UUID/payload for replay; it never creates a replacement request
merely because delivery is uncertain. Other drafts are not drained.

New empty drafts are saved without freezing an invalid request. The first
meaningful title/text save creates the request; empty/whitespace-only drafts stay
local and explain that text is required before syncing. For a legacy empty create
from 0.2.13, only a definitive 400 invalid_request rejection permits replacing that
blank operation with a fresh create containing the newer saved text. That
replacement is transactional, current-dataset scoped, requires a newer generation
and no known remote/base, and also works after reopening a persisted rejection.
A timeout, lost response or mismatched 503 invalid_request cannot retire it.

The list reports confirmed receipts and whether that selected draft still has
unsynced work or needs Recovery. A bounded list omitting a draft is not proof of
sync. Conflicts/restrictions keep local text and frozen requests; confirmed
conflicts use the existing Recovery comparison and preserved-choice flow.
Return to online notes for a fresh server view; a historical receipt does not
authorize displaying a note that has since become private or unavailable.

Retry delays and authentication holds persist. Repeated taps do not bypass them.
Successful explicit password/MFA sign-in clears sign-in/access-denied holds after
fresh account/epoch verification without sending anything; restoring a saved
session does not clear holds. Sync is unavailable while an editor buffer is open.
Background/account changes cancel the remaining sync work, retaining unconfirmed
requests for another explicit attempt. No background worker or automatic upload
on sign-in, save, reopen, resume or conflict choice is enabled.

Opening/creating first checks the current account online. On a connection failure,
0.2.16 can use an unexpired encrypted offline context for that exact account and
dataset. Eligible saved drafts can reopen and new account drafts can be created,
including after restarting offline. The screen explicitly marks unknown website
access. Returning from the background checks again before showing editable text.
Private/deleted/read-only/Trash notes, old epochs, unresolved conflicts and
uncertain operations cannot silently become ordinary editable drafts. Missing
never-uploaded creates remain local drafts; missing previously known notes are
held unavailable. Dataset changes quarantine earlier work. Use Recovery for
preserving/exporting work and confirmed conflict choices.

Disk saves bind the original account/epoch, generation and server base version.
A clean remote observation cannot advance the stored base and then accept an old
editor buffer as a new edit. The original frozen upload UUID/payload remains
unchanged when later typing is saved. Sign-in/retry upload holds are preserved.
Backgrounding hides text and lets an entered disk write finish. Account changes
block editing instead of showing the prior account's buffer under a new account.
No editor text uses Android saved instance state; MainActivity retains FLAG_SECURE.

While an editable draft is visible and the activity is resumed, 0.2.15 checks
current identity, capabilities and note access every 15 seconds. The check lets
entered/queued disk saves finish before observing the server. Fields stay composed
and become temporarily read-only during that check, avoiding a stale buffer save
against an advancing base. Checks do not retry failed saves or upload anything.
Definitive restrictions, conflicts, changed bases, expired sessions or dataset/
account changes hide the fields and keep the draft for reopening/Recovery.
Checks stop when hidden, below resumed, closed or blocked; results from canceled
checks cannot unblock a changed account or overwrite newer text.

A periodic connection failure before a current note response shows **Current
website access is unknown**. In 0.2.16, a valid offline context and per-note
permission also allow resume without a connection. A failure after a note response
cannot conceal a newly observed privacy, deletion or base change as an ordinary
outage: the per-note offline permission is revoked before processing that response.

This is a foreground access/sync checkpoint. Before
primary use, validate retained-buffer recovery during disk failure/process death,
complete broader reboot/storage-failure testing,
app-lock and process-death/reboot/migration/full-storage/daily-use checks. The
online reader's polling pauses while the editor performs its own checks.
Do not describe this as a daily-use release.

Offline access lasts at most 24 hours after verification and never beyond the
saved sign-in's expiry. The encrypted credential envelope stores the verified
account/dataset, username, read/create/edit capabilities and verification time;
no CSRF token is reused offline. Old credential files have no offline grant until
a successful online check. Clock rollback before verification blocks access.
Offline reads recheck the durable credential, so deletion or another account's
sign-in cannot leave a cached offline context usable. Activity instances share
the process's API identity; sign-out clears its memory and encrypted key.

Each encrypted draft separately records when its own access was verified. Offline
typing does not refresh this timestamp. Unrelated session checks cannot extend an
old note's permission. Reader snapshot/change/selection observations update known
drafts too; missing previously known notes in a complete snapshot lose permission,
while never-uploaded creates remain local. If those observations cannot persist,
credentials are invalidated instead of leaving an unsafe offline grant. No local
notebook notes or disposable website cache are assigned to the account.

Offline Account drafts lists up to 100 eligible saved draft IDs, including clean
drafts previously opened in the native account editor. It does not expose the
entire downloaded website library. Conflicted, restricted, paused, unverified or
expired drafts and quarantined datasets remain gated. Offline access cannot
activate a different known dataset. Sign-out preserves work while revoking access.
After reconnecting, use **Refresh**, then explicitly **Sync draft**; offline mode
disables Sync and Recovery. No automatic replay is introduced. Privacy, deletion
or server restore changes that happen while disconnected remain unknown until
reconnection; offline access is explicitly bounded, not a fresh server permission.

Validation includes JVM save ordering/failure/lifecycle checks and passing native
checks for offline disk saves, encrypted reopen, tag/frozen-operation retention,
privacy/epoch isolation, stale-base rejection, narrow/large-text fields and the
reader-to-editor entry. Version 0.2.13 passed all 18 selected Pixel cases in
45.104s. Version 0.2.14 adds native encrypted reopen/lost-response replay,
selected-draft isolation, conflict/authentication holds and confirmation/retry
screen checks. Final 0.2.14 passed all 37 selected Pixel cases together in 88.889s,
with app data preserved, plus 150 regular JVM tests, both APK builds, zero-error
lint and the isolated Kotlin/Go/TLS integration. Exact results are in PROGRESS.md.
Version 0.2.15 passes 156 regular JVM cases, builds both APKs and has zero-error
lint. Installed on the Pixel with app data preserved; all 43 selected native cases
passed together in 100.862s, including all six new access/storage/screen/lifecycle
cases. Exact execution results are in PROGRESS.md.
Version 0.2.16 passes 164 regular JVM checks, both APK builds and zero-error lint;
isolated Kotlin/Go/TLS integration passes. Seven new offline storage/restart cases,
one offline entry screen and updated credential encryption/revocation coverage
passed within the complete selected 52-case Pixel run (110.794s). Installation
preserved app data; normal GNotes reopened. Exact results are in PROGRESS.md.
Version 0.2.17 passes 170 regular JVM cases, builds both APKs and has zero-error
lint. Eight buffer storage/quota/crypto/recovery cases, two isolated-process death
cases and two retained-buffer screen cases passed within the complete selected
64-case Pixel run (127.257s), with data preserved. A quota-test setup PRAGMA was
corrected before the final clean run; all original assertions remain. The debug
probe service is nonexported, writes synthetic test-key fixtures only and kills
its own separate process. Normal GNotes and owner notes are not used by it.
Version 0.2.18 passes 175 regular JVM checks, builds/lint and real Kotlin/Go/TLS
private-buffer proof integration. All 67 selected native cases pass together in
179.419s, including private/older-dataset portable recovery, corrupted-buffer
refusal and explicit local-copy selection. Data was preserved; exact results
are in PROGRESS.md.

Version 0.2.19 adds a phone-authenticated UI gate before any normal note screen.
It hides note UI on pause and requires authentication after backgrounding or
activity recreation. Existing model saves may finish while locked; this does not
bind database keys to each authentication. All 183 regular JVM checks and 71
selected Pixel native cases pass together (181.972s), with data preserved.
The owner confirmed successful real Android fingerprint unlock on the Pixel.
Phone PIN fallback was not separately verified.

### Opt-in phone reboot recovery drill

`RebootRecoveryTest` uses isolated, named synthetic databases and its own
device-wrapped key envelope. It never opens normal notebook/account databases,
uploads data, or deletes the shared Android Keystore wrapping key. It checks a
committed local note and two account buffers: before the main draft commit and
after that commit but before buffer cleanup. The frozen upload operation must
remain identical, latest text must recover at generation 2, and a repeated open
must not increment generation again. This tests an orderly restart, not abrupt
power loss or a physically full filesystem.

Run the following from the repository root with the test APK installed:

```sh
adb shell am instrument -w -e class dev.rickd.gnotes.sync.RebootRecoveryTest -e rebootPhase seed dev.rickd.gnotes.preview.test/androidx.test.runner.AndroidJUnitRunner
# Restart the phone and unlock Android with the phone PIN, keeping USB connected.
adb shell am instrument -w -e class dev.rickd.gnotes.sync.RebootRecoveryTest -e rebootPhase verify dev.rickd.gnotes.preview.test/androidx.test.runner.AndroidJUnitRunner
```

Verification requires an increased Android boot counter, an existing key envelope,
and both existing databases. Successful verification removes only its synthetic
fixtures; a failure retains them for inspection. Seeding refuses to overwrite a
previous fixture. Without `rebootPhase` the test skips; `rebootPhase=rehearsal`
exercises a separate temporary fixture without claiming reboot coverage.

On December 6, 2026, the owner restarted and unlocked the Pixel after fixture
setup. Verification passed in 1.742s with an increased boot counter and removed
only its synthetic fixtures. Real MainActivity startup/recreation remained locked
in a separate passing check (1.313s). The normal app reopened afterward.

### Filesystem write failures

`EditorFilesystemFailureTest` removes write permission only from a randomly named
synthetic buffer directory and verifies kernel `EACCES` directly. It checks that
a failed first buffer write leaves the main draft untouched, a failed atomic
replacement preserves the previous encrypted bytes/token and frozen operation,
and restoring permission allows a complete save and reopen. Its real editor UI
case checks the memory-only warning, refusal to close unsaved work, explicit retry
and the final saved status. Cleanup restores directory permission first. These
cases complement SQLCipher page-quota coverage; physical full-storage and abrupt
power-loss checks remain separate.

All three cases passed on the Pixel within a clean 20-case run with the eight
buffer-storage and nine editor-screen regressions (49.006s). Build and lint passed.
The normal app APK/version remain unchanged at 0.2.19.

### Encrypted schema migration checks

`EncryptedMigrationTest` creates SQLCipher fixtures from the checked-in historical
Room schemas packaged in the test APK. It opens notebook schema 1 with the current
schema-2 database and account-work schemas 1/2 with the current schema-3 database.
Assertions cover complete note/draft data, legacy optional-field defaults,
generations, active/quarantined partitions, frozen operations, v2 upload holds,
retained encrypted buffers, and usable/idempotent new recovery tables after reopen.
Separate notebook cases check wrong-key preservation, refusal of a future schema,
and rollback after failed schema validation. Every database has a random synthetic
name; normal app files are never opened. Refusal of a future schema must retain
the exact note rows, schema and user version; opening with WAL can rewrite
encrypted page metadata, so this is not a byte-for-byte ciphertext comparison.
Wrong-key rejection also checks unchanged encrypted file bytes. These are storage
upgrades, separate from a complete signed-APK upgrade or abrupt-power-loss drill.

All six migration cases passed on the Pixel within the complete selected 19-case
run (106.161s), alongside encrypted-notebook, account-work and recovery-staging
regressions. Build and lint passed. Only the test APK changed; normal GNotes and
its data remain at 0.2.19.

### Signed APK upgrade rehearsal

The Pixel passed a real `adb install -r` upgrade from 0.2.5/versionCode 8 to
0.2.19/versionCode 22 under a separate debug-signed application identity. The
same UID, device-wrapped secret, preferences nonce, complete notes/drafts, retry
hold and frozen request survived. Notebook/account schemas migrated from 1/2 to
2/3; new recovery tables and editor buffers worked after reopen. The seed,
verification and real-activity lock checks passed (1.658s/6.696s/1.610s).
Only synthetic app packages were installed and later removed; the normal app and
owner data stayed unchanged. See [the repeatable drill](upgrade-drill/README.md).
Production signing/key custody and other historical upgrade paths remain separate.

### Integrated account workflow checks

`IntegratedAccountWorkflowTest` combines the real reader/editor screens, their
models, app-lock composition gate, SQLCipher stores and encrypted buffers. One
case joins an entered save, newer typing, background locking, database-quota
failure, buffer recovery through fresh models/reopened storage, sync confirmation
and identical-request replay after a lost receipt. An unrelated local draft must
remain unsent. A second joins offline editing, locking and a newly observed privacy
restriction: fields disappear while complete local work stays retained. Real
OnlineScreen visibility/disposal observers run; server responses and lock callbacks
are test doubles, and no normal app files or production endpoints are used.
Both cases passed within the complete selected 27-case Pixel run (50.053s),
alongside editor-screen, app-lock, explicit-sync and offline-storage regressions.
Build and zero-error lint pass. The fixture explicitly waits for asynchronous
draft-list loading before selecting a row. These joined scenarios do not replace
manual daily-use or full-storage validation. Normal app code/version remain 0.2.19.
