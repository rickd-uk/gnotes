# gnotes status

To-dos deployment (2026-12-15). Web release v0.8.0-rc.27 is live from
commit `8113a1c`. GitHub release workflow 49523420090 passed. The production
updater verified the archive and encrypted backup
`gnotes-pre-v0.8.0-rc.27-20261215T112646Z.db`. The running and packaged binaries
and all browser assets match. Public health and the signed-out 401 from the
To-dos route passed. Rollback image `localhost/gnotes:rollback-v0.8.0-rc.27`
is retained.

Android 0.2.21-todos (version code 24) was built and production-signed from that
commit. Release tests, lint and 16 KiB alignment passed. The signed artifact and
matching mappings are in `android/app/build/outputs/signed-release/8113a1c-huo5h1r1/`.
APK SHA-256 `b5996acca4a533458703c01b26d9857059ebb3249deb9d1c485d390d2b3b2c1b`.
The signing certificate matched the APK installed on the Pixel. The Pixel
disconnected before the upgrade could start. The last confirmed installed
version is 0.2.20-design (code 23).

The web launch button and
Android notebook and online library show Markdown checklist items grouped by
deadline and source note. New checklists, due dates with optional times, three
priority levels, completion, Undo and reopening are available. The web keeps
task changes revision-checked and excludes privacy-locked, archived and trashed
notes from the task list. Android saves local tasks offline and keeps account
edits in the existing draft and explicit sync flow. Metadata travels in
Markdown, including through backup and restore. No schema change.

The Go tests, race checks and vet passed, along with the editor and focused
Chromium tests. Android ran 195 passing unit tests, plus the separately run
Kotlin/Go TLS integration. Lint reported zero errors. Debug, optimized unsigned
release, and Android UI test APKs built successfully. The TLS test verified exact task
text, deadline, priority and completion after a real mobile upload and readback.

On the Pixel 6a, two To-dos screen tests and six editor, notebook, online library
and lock screen checks passed using the separate dev.rickd.gnotes.todostest app.
The USB transport reconnected during the first run. The on-device runner log
confirmed all five tests in that run finished with zero failures. The second
run returned OK for three tests. Both temporary test packages were removed.
There was no commit, deployment, signed update or change to the existing apps
from these checks.

Session saved at owner sign-off — 2026-12-08: owner finished for today and
asked whether working local GNotes is now available. Confirmed regular GNotes on
Pixel is the installed production-signed 0.2.20-design/code23, with encrypted
on-device notebook, local saving/search, restart persistence and verified local
encrypted backup/restore. Local notebook works without Internet after normal phone
authentication; website/account notes remain separate and uploads require explicit
confirmed sync. Do not equate the local notebook with all website notes offline.

Today completed production signing-key generation/private storage and encrypted
Wasabi restore-verified key backup, final optimized upgrade-harness rehearsal,
ordinary signed-release local/runtime/account sign-in/refresh and real owner sync
with website confirmation, visual polish and 1–16-space Tab/Indent setting,
production-signed design update with verified UID/data/session preservation, and
actual owner-password LOCAL backup/restore. Current signed APK/mappings/source/
verification artifacts: android/app/build/outputs/signed-release/bbd78fe-fvhscyk4/.
Exact APK SHA-256 46e3cdb0db750a18c7503fad7f808708698c376bba5ab32590ba60e8d367a046.
Both earlier preview identities remain unchanged. Two synthetic LOCAL sample
copies remain after successful restore; 91 online notes remain unchanged.

No commit, push, tag or server deployment at sign-off. All accumulated source,
scripts and documentation changes remain uncommitted; do not silently commit.
Phone stay-on-USB setting restored to its original0. No command remains active.
Regular GNotes left in Archive. Owner's local backup password remains owner-held;
no secret was requested in chat. Native signing key remains private/offsite-backed
with recovery instructions; independent owner retention of Wasabi repository access
and repository password is still unconfirmed.

Resume with owner feedback/daily use of the working signed app. Account recovery
round trips, broader offline/session and physical full-storage/abrupt-power-loss
acceptance remain separate open gates; do not claim those from local recovery or
UI tests. A future requested gc should include the accumulated reviewed work and
current docs. Do not start new work, tests or deployment at sign-off; wait for the
owner's next request. Earlier incomplete/pending handoffs below are historical.

Ordinary signed-release LOCAL encrypted backup/restore passed — 2026-12-08:
owner entered their backup password privately on the phone and reported restore
completion. UI independently confirmed Restored 1 notes as new copies. Existing
notes were kept; local count increased from 1 to 2 with exactly two sample rows.
Opened each row separately and asserted the exact known sample title, full body
and Saved on device status. Neither row was edited. This verifies the actual
optimized signed app's export/file-picker/password/decrypt/import-as-copy flow,
including reauthentication after leaving the app for Android's document picker.

The named sample archive remains in phone Downloads:
gnotes-release-recovery-20261208-check1.gnotes-android. Its 221-byte SHA-256 stays
a920761b7ffc74390e19efbc754c25af4b08a836a2d0c3b1d4ba7db2e0727fca before/after
restore. Format version1, fixed PBKDF2 count600000, ciphertext length and known
plaintext absence were checked. Owner password was never read/requested/printed;
no independent host decryption, wrong-password or tamper test of THIS file is
claimed. Earlier synthetic regression coverage remains separate. Prepared agent
fixture password was unused and removed. Both local sample notes and encrypted
export are retained; owner should retain their chosen password independently.

Returned to online reader: saved sign-in valid and All remains 91 notes, unchanged
by local restore. Left regular GNotes in Archive. No account draft/upload, owner
online-note modification, preview replacement or source-code change. Saved
content-free local-recovery-verification.json beside signed-release/bbd78fe-fvhscyk4
APK/mappings/source snapshot and updated existing Android docs. Whitespace checks
pass. Current app remains 0.2.20-design/code23, exact signed APK 46e3cdb0….
No commit/push/tag/server deployment; existing implementation changes remain
uncommitted. LOCAL ordinary-release round trip is now verified; account recovery,
broader offline/session/physical failure and owner daily-use gates remain distinct.
Earlier pending local backup/restore entries below are historical.

Local encrypted sample export verified; owner restoring with private password —
2026-12-08: owner entered the backup password twice directly on the phone and
completed export. UI independently reported Backup saved and verified: 1 notes.
The agent-generated synthetic passphrase was NOT used; deleted its unused private
/tmp file. Do not run the previously prepared independent-decryption script: the
actual password is owner-held and was not read/requested/printed.

Pulled only /sdcard/Download/gnotes-release-recovery-20261208-check1.gnotes-android
into /tmp. File 221 bytes, SHA-256
a920761b7ffc74390e19efbc754c25af4b08a836a2d0c3b1d4ba7db2e0727fca.
Checked GNOTESAR version1, fixed PBKDF2 count600000, exact ciphertext length and
absence of known sample title/body plaintext. This is format/fingerprint checking,
not independent successful decryption or wrong-password/tamper rejection of this
owner-password file. Those earlier planned checks have NOT been performed.

Opened local Restore and selected this exact file from Downloads. System UI then
covered the app (visible packages android/com.google.android.gms, candidate still
top-resumed); helper refused to operate on an unexpected package. Asked owner to
finish/dismiss system prompt, unlock GNotes if needed, enter same backup password
once and tap Restore copies, then reply ready. Agent did not accept/save any
Google/password-manager prompt. Restore result/count and both complete sample
copies remain to be checked. Online data untouched; no source change/upload.
Original one local sample preserved before restore; current restore is pending.

Signed-release local recovery round trip started; authentication pending —
2026-12-08: next-step request starts the remaining ordinary-R8 Backup/Restore
check. Switched from Archive to On device and confirmed exactly one local note,
the known synthetic Release check sample. No owner online note is in this export.
Opened Backup and restore → Backup. Android's system picker was already in
Downloads; entered unique gnotes-release-recovery-20261208-check1.gnotes-android
and tapped SAVE. Only this newly created test filename was selected; no existing
file overwritten. Returning from the external picker correctly relocked GNotes.

Opened normal Unlock GNotes prompt and requested owner authentication/ready.
Encryption/passphrase dialog is not yet verified; export is NOT completed or
verified, and the newly selected file may still be empty. Prepared a private
synthetic-only random passphrase in /tmp/gnotes-recovery-check.pass (mode600,
not printed or committed). Temporary UI helpers can fill it without tool-output
exposure after the correct recovery dialog is present. No owner credential or
recovery password requested. Do not confuse this fixture passphrase with actual
owner backup/key credentials.

Prepared /tmp/gnotes-verify-recovery-archive.py for independent verification of
this exact file after export: format/version, PBKDF2-SHA256/600000/AES-GCM without
any device key, full sample title/body/metadata, wrong-password and tamper rejection.
That verifier has NOT run. Next after authentication: verify Encrypt your backup,
fill/confirm the private fixture passphrase, Save encrypted backup and require
Backup saved and verified. Pull only the named test export, run independent
verifier, then Restore that exact file through the real picker/app and require
one new copy while original remains. A picker return will require normal app
authentication again; no bypass. No restore has run or local notes changed yet.
Both apps/previews and online notes remain intact. No source change/commit/push/
tag/server deployment. Previous local recovery gates remain open.

0.2.20-design signed update preservation checks passed — 2026-12-08: owner
unlocked/authenticated the updated regular GNotes app. Local notebook showed its
one retained synthetic sample. Reopened it and asserted the exact original title,
complete body and Saved on device status. Opened Tab: 4 spaces and confirmed the
Spaces per tab dialog appears under ordinary R8; canceled without changing the
setting or text. Closed the unchanged note.

Opened View online notes: saved session restored without requesting username,
password or MFA. Waited for the fresh snapshot to finish (the temporary 0 count
while loading was not treated as data loss). Active loaded 1 note. Switched All,
refreshed and confirmed 91 notes, matching the pre-update collection. Switched
Archive and confirmed explicit Archived Dec 5, 2026 · 13:47 labels. No username,
private title/body, cookie or credential was printed. Left regular GNotes in
Archive. Window retains SECURE and crash buffer has no signed GNotes process
crash entries. No note edits/uploads or preference changes were performed.

These post-update smoke checks verify existing encrypted local sample reopening,
retained session/online download and new tab/date UI for the exact production-
signed code23 APK 46e3cdb0db750a18c7503fad7f808708698c376bba5ab32590ba60e8d367a046.
Android UID10316/data path retention was separately verified before/after install.
Saved content-free device-verification.json beside APK/source snapshot/mappings
in android/app/build/outputs/signed-release/bbd78fe-fvhscyk4/. Updated existing
Android docs; whitespace checks pass. Both older preview apps remain installed
and unchanged. Design source/scripts/docs remain uncommitted; no push/tag/server
deployment. Encrypted backup/restore round-trip, physical failure and owner daily-
use release gates remain open. Prior pending signed-update checks below are historical.

0.2.20-design signed update installed; authenticated preservation check pending —
2026-12-08: next-step request promoted reviewed visual/tab work into regular GNotes.
Bumped source versionCode 22→23/versionName 0.2.20-design. Kept default preview
identity in source; release builder exports dev.rickd.gnotes as before. Updated
upgrade-drill fixtures to derive the exact expected current version from each
exported Gradle build, rather than permanently asserting 22.

Added explicit --working-tree mode to build-signed-release.py so the authorized
reviewed changes can be built without silently committing them. Default mode
still requires clean committed app/build sources. Working-tree mode snapshots
tracked/untracked nonignored Android files, records base commit/source mode/file
hashes, and retains exact build-input android-source.tar.gz. Metadata uses
source_commit=null for uncommitted sources. Verified every archived source hash
and archive SHA-256; no key/password was copied into the archive. Private signing
files remain outside Git. Script syntax and whitespace checks passed.

Release build/test/lint succeeded: 188 discovered JVM cases, 187 passed, 1 opt-in
live case skipped, no failures/errors; lint No issues found. Ordinary R8 rules
are unchanged; no test API-retention rules. Signed v2/v3 with expected production
certificate, package dev.rickd.gnotes/code23, 16-KiB alignment passed. Artifacts:
android/app/build/outputs/signed-release/bbd78fe-fvhscyk4/ with APK, source snapshot,
release.json, lint and matching mappings. APK SHA-256:
46e3cdb0db750a18c7503fad7f808708698c376bba5ab32590ba60e8d367a046.
Temporary build /tmp/gnotes-signed-release-01_2mdom. Source base bbd78fe; this APK
includes the recorded working tree, not just that commit.

Confirmed prior installed signed APK matched retained ac68fb89… artifact, then
adb install -r succeeded without clearing data/uninstalling. Exact installed APK
matches the new release. Android retained UID 10316 and private data directory
/data/user/0/dev.rickd.gnotes; version now 0.2.20-design/code23. Cold launch succeeded
(333ms). UID/path retention is NOT sufficient proof that notes/session reopen.
Phone locked/asleep; UI helper could not see candidate behind keyguard. Asked
owner to unlock phone, open regular GNotes (not GNotes Design), authenticate and
send ready for existing local sample and saved-sign-in checks. Those checks have
NOT run. No authentication bypass, note writes/uploads, preview replacement,
commit, push, tag or server deployment. Old signed APK retained; both separate
preview identities remain. Existing docs updated to reflect promotion and pending
runtime verification. Remaining release/recovery/physical/daily-use gates unchanged.

Visual refresh and configurable tab spacing ready for owner review —
2026-12-08: completed the accepted native visual pass in separate GNotes Design
(dev.rickd.gnotes.designpreview). Paper/green light and coordinated dark themes,
serif headers, rounded note cards/search/fields, branded lock screen, native
outline symbols, compact online action bar and clearer collection/date wording
are implemented. Local Backup/Restore are in an accessible toolbar menu. The
notebook header/search scroll with its list; compact local editing can scroll
with the keyboard. Long local editor titles now wrap. Updated stale recovery
copy and documented the review app. This is a review build, not a signed-app update.

Owner additionally requested adjustable spaces per Tab. Added shared MarkdownField
for local/account bodies: saved 1–16 spaces (default 4), physical Tab and phone
Indent action, caret insertion and selected-line indentation without deleting
text. Existing text/literal tabs aren't reformatted; Shift+Tab uses normal focus
navigation. Preference stores only an integer. Selection/composition remain local,
but the retained model controls displayed text: rejected size-limit/other edits
cannot appear as accepted/saved text. Read-only/checking/retained-buffer fields
cannot indent. Draft and database/sync/authentication code remain unchanged.

Host build/app/test APKs and lint passed: 188 discovered JVM cases, 187 passed,
1 opt-in live test skipped, 0 failures/errors; lint No issues found. Four new JVM
cases cover chosen widths, surrounding-text preservation, selected multiline/
reverse/Unicode ranges and invalid widths. Three native tab cases passed: saved
width across editor recreation, keyboard/button insertion, blocked read-only and
rejected-model edits. Existing 30 native screen/integrated cases passed with the
new editor (OnlineScreen 6, AppLockScreen 3, MainActivityLock 1, AccountEditorScreen
9, AccountWorkScreen 9, IntegratedAccountWorkflow 2).

DesignPreviewTest's 3 cases capture synthetic notebook/editor/online/archive/lock
light/dark/large-type screens and check editing/menu/date/content-hiding behavior.
Initial screenshot output used a nullable test-context external directory; fixed
to the target design app's private cache. A settings-dialog capture later matched
two roots; changed it to capture the dialog window. All three visual cases then
passed. Final wrap-only local title change was rebuilt/linted and all three
visual/editor cases rerun successfully in 9.133s. Across those bounded runs, all
36 unique native cases passed; do not describe them as one final all-pass invocation.
A separate locked-phone run was stopped and is not counted as a pass. No assertions
were waived. Actual PNGs were inspected, including final wrapped title/tab dialog.

Artifacts: android/app/build/outputs/design-preview/first-pass/ contains final
review APK, validation.json, source metadata, lint result and 10 synthetic PNGs.
APK SHA-256 43fb3c65a719308325ee7f1fb5a4909ce1dd19544668057ff9d046501ca684e6.
Working-tree build export /tmp/gnotes-design-caco_xps. Only the design app/test
packages were installed/updated. Existing signed GNotes APK hash remains
ac68fb89dc2d91cc98446a145dd7385a569093fa8071ab78a571469e024c4f25; older preview
hash remains 4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6.
No owner account/notes read into screenshot fixtures or changed by tests.

Temporarily enabled USB stay-awake only for device testing after phone sleep
invalidated one run. Restored original stay_on_while_plugged_in=0 and verified it.
Left normal GNotes Design MainActivity open/locked (654ms cold start), with no
MainActivity authentication bypass. Production notes and sessions remain in the
original signed identity; the design app has separate empty normal storage.
Updated existing Android docs and whitespace checks pass. No commit/push/tag or
server deployment. Source version still code22; review/promote through a deliberate
new signed version after feedback. Recovery round trips/physical failure/daily-use
release gates remain deferred, not completed by UI polish. Earlier pending design
screenshots/tab checks below are historical.

Native visual-polish first pass built; device previews pending unlock —
2026-12-08: owner accepted prioritizing visual design before remaining recovery
gates. Implemented warm paper/forest-green light palette and coordinated dark
palette, serif headings, readable body typography, shared rounded shapes and
code-drawn native outline symbols. Notebook now has a brand header, editorial
intro, rounded search, quieter dated cards and a filled New note action. Local
Backup/Restore use a labeled accessible toolbar menu. Lock screen has a centered
brand/intro, privacy panel and full-width authentication action. Authentication
logic and database/network/sync code are unchanged.

Online reader has compact icon/text bottom actions, distinct draft buttons,
rounded search/cards/status badges, explicit Created/Archived/Trashed dates and
Pinned first, then newest wording. Editing shares the new theme/fields/status
panel. Removed stale recovery copy saying online editing was still being prepared.
This is a working UI pass, not a claim that visual review is complete.

Added DesignPreviewTest with synthetic notebook/reader/lock fixtures only, PNG
capture for light/dark/large type/editor/archive, and real UI checks for save/menu
reachability/date semantics/content hiding. No production account/store involved.
Working-tree export /tmp/gnotes-design-caco_xps uses separate application ID
dev.rickd.gnotes.designpreview, label GNotes Design; source preview identity is
unchanged. App and test APKs built. JVM: 184 discovered, 183 passed, 1 opt-in live
case skipped, 0 failures/errors. Lint: No issues found. Whitespace checks pass.

Confirmed design identities were absent, installed only these two new packages.
Existing production-signed GNotes and debug GNotes Preview were not replaced.
Review APK copied to android/app/build/outputs/design-preview/first-pass/gnotes-design.apk.
Phone asleep/locked; asked owner to unlock/leave awake and reply ready. Device
execution/screenshots have NOT run. Next: DesignPreviewTest, inspect actual PNGs,
then affected native screen/workflow regressions. Do not mark visual/native checks
passed or use a MainActivity authentication bypass. Both existing apps/data remain
intact. Changes uncommitted; no push/tag/server deployment. Previous recovery
export/restore/physical failure/daily-use gates remain, deferred by visual priority.

Owner-reported date mismatch explained by collection/date semantics —
2026-12-08: owner saw Nov 3 in app versus last Saturday on website. Inspected
ordinary candidate UI without printing titles/bodies: All had 91 notes and its
first two visible rows were Archived · Read-only · Pinned, with creation dates
Nov 3/Nov 1. Source orderedOnlineNotes puts pinned rows first in All/Active and
uses createdAt there. It uses archivedAt in Archive and deletedAt in Trash.

Switched Active: 1 note, Dec 8 14:16 (owner's newly synced note). Switched Archive:
90 notes, newest visible dates Dec 5 2026 13:47, matching the owner's last-Saturday
date. Left app in Archive. This establishes that the expected Dec 5 archive dates
exist in the app; the Nov 3 top row was a pinned archived note displayed by its
creation date in All. Website collection was not independently inspected, so do
not claim a website sort preference was verified or that a download fix was made.
No notes edited/moved, no code change or upload. Original backup/restore check
remains pending; both apps/data intact. No commit/push/tag/deployment.

Real owner-selected signed-release sync passed — 2026-12-08: corrected the
prior misunderstanding (. had not meant an edit was made). Gave explicit app
steps: New account draft, enter a real note the owner wants, Done, Account drafts,
Sync draft/confirmation, and check website. Owner then reported completion and
explicitly confirmed: I see it on my website.

Independently inspected only content-free UI state in the ordinary production-
signed candidate. Account drafts displayed: 2 sync receipts saved on this phone.
No unsynced changes remain for this draft. Return to online notes to check the
current website version. It also showed No unsynced account drafts on this phone
and zero draft rows. Returned to reader and refreshed: signed-in All collection
increased from 90 to 91 notes, Last checked 14:17. No note title/body, username,
password or MFA was printed. Agent made no edit/upload; owner selected and
confirmed the actual production write through the app UI.

This confirms the real owner flow from native local account draft through
explicit confirmed sync and durable receipt settlement to website visibility,
for this ordinary-R8 production-signed APK. Candidate remains on reader; preview
package/data and its local notes remain untouched. Local candidate sample is
retained. Remaining bounded check: actual encrypted backup/restore round trip
under ordinary release optimization, using the synthetic LOCAL sample rather
than an account test upload. Broader offline/session restart, physical storage/
power-loss and owner daily-use gates remain. No commit, push, tag or deployment;
changes remain uncommitted. Earlier sync-unverified entries below are historical.

Owner sync follow-up: pending list empty; website confirmation requested —
2026-12-08: owner replied . after the real-edit/sync-or-skip instruction. Candidate
was on the signed-in All reader, 90 notes, Last checked 14:09. Opened Account drafts:
completed UI reports No unsynced account drafts on this phone and no draft rows.
Returned to reader, tapped Refresh, and observed All still 90 notes with Last
checked advanced to 14:10. No username/title/body contents printed; agent made
no edit or upload. These observations establish no currently listed pending work
and successful read refresh; they do NOT independently prove an upload occurred.

Asked whether owner synced a real edit and sees it on the website, only saw the
app's synced status, or has not made/synced an edit. Full end-to-end production
sync acceptance awaits that clarification; do not mark it passed from an empty
pending list alone. Candidate remains on reader, both apps/data intact. Recovery
export/restore under ordinary R8 remains unverified. No source change, commit,
push, tag or server deployment in this step. Whitespace checks pass.

Ordinary signed-release production reader/recovery entry checks passed —
2026-12-08: owner signed in directly on the phone (credentials/MFA never requested
in chat or printed). Candidate showed its signed-in reader and native account
draft controls. Refresh advanced Last checked from 14:03 to 14:04. Active had 0
notes; All showed 90 notes, so the empty Active view was not a failed download.
Read-only inspection omitted usernames/titles/bodies from tool outputs.

Opened Account Recovery, invoked Check account drafts and asserted its completed
empty state plus Check account drafts/Choose recovery file controls. This new
candidate has no local account drafts yet. Returned to online reader. No draft
creation, sync/upload or server-note change was performed. Recovery entry/check
is verified; encrypted export/restore round trips are NOT claimed by this check.
The empty recovery state still says online editing is being prepared, which is
stale UI copy despite editing being available; record for a later source update.

Asked whether the owner wants to make/sync a real edit on the phone, provide a
real title/text, or skip online writes. A production account must not become an
automated test-note fixture. Sync validation awaits this choice. Both packages,
preview data and synthetic LOCAL candidate note remain intact. Signed-release
session restart/offline, account/recovery round trips and broader release gates
remain open. No source change, commit, push, tag or deployment in this step.
Earlier pending reader/recovery-entry statements below are historical.

Signed-release account validation prepared; owner sign-in pending — 2026-12-08:
next-step request continues from completed ordinary-release local smoke checks.
Reviewed the actual fixed-production-origin reader and account recovery UI. Asked
owner to unlock GNotes, choose View online notes, sign in/MFA directly on the phone,
and reply ready once the online list appears. No password/code requested in chat,
no sign-in automated, no account fixture or upload created. A temporary UI helper
can report signed-in state, control labels, counts and check timestamps while
omitting username and note contents from output. Next: read-only list/Refresh and
Recovery entry checks after owner readiness. Real sync requires an owner-chosen
actual edit; do not manufacture a test upload in the owner's production account.
Full local/account recovery round trips under ordinary R8 remain pending. Both
installed apps and the candidate's one synthetic LOCAL note remain intact.
No code change, commit, push, tag or deployment in this step.

Ordinary production-signed local runtime smoke checks passed — 2026-12-08:
owner authenticated dev.rickd.gnotes after its real process restart. The notebook
showed exactly the one synthetic sample. Reopened it and asserted exact title
Release check 2026-12-08, complete body Synthetic local note for signed release
runtime check 2026-12-08., and Saved on device. Thus the real optimized app reopened
its device-wrapped key and encrypted store after process death without losing
that note. No instrumentation API/name retention rules or debug service used.

Closed the editor, sent HOME, and explicitly confirmed Android's resumed activity
was com.google.android.apps.nexuslauncher/.NexusLauncherActivity before reopening
GNotes. Candidate then showed GNotes locked/Unlock GNotes; assertions confirmed
sample text and all EditText fields were absent. This replaces the earlier
inconclusive immediate HOME/reopen attempt. Cold-start locking, real owner
fingerprint/credential unlock, local create/save/search/reopen, restart persistence
and completed-background relocking are now verified for this exact signed APK.

Candidate and preview installed APK hashes remain unchanged at
ac68fb89dc2d91cc98446a145dd7385a569093fa8071ab78a571469e024c4f25 and
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6 respectively.
Retained crash buffer has no candidate-process crash entries. Candidate left
foreground and locked, with its one clearly labeled synthetic local note retained.
Preview package/data were not edited or cleared. No account login, upload,
production note writes, data transfer, commit, push, tag or server deployment.

Updated Android README/local-preview status; whitespace checks pass. These are
bounded ordinary-release local smoke checks, not complete signed-release account/
recovery acceptance. Remaining: real signed-release account sign-in/reader/explicit
sync and recovery round trips, owner daily use, physical full-storage/abrupt power
loss, and any explicitly chosen preview-data transfer. Backup repository credential
custody still needs owner confirmation. Changes remain uncommitted. Earlier
pending restart/background smoke-check statements below are historical.

Ordinary signed-release local smoke checks in progress — 2026-12-08: owner
authenticated the separately installed GNotes candidate. Notebook initially
showed 0 notes, confirming no silent preview data transfer. Through the real
optimized app UI created exactly one synthetic note titled Release check
2026-12-08, body Synthetic local note for signed release runtime check 2026-12-08.
UI displayed the exact full title/body and Saved on device. Done closed the
editor; body-text search runtime returned 1 result with the matching note.
No account login/network upload or preview writes occurred.

An immediate HOME/reopen command pair still showed the notebook; no launcher/
completed background transition was verified, so background relocking is
INCONCLUSIVE, not passed. Must repeat with a confirmed launcher-resumed state
before returning to the app. Force-stopped only dev.rickd.gnotes and cold-started
it successfully (260ms); UI showed GNotes locked/Unlock GNotes without note text
or editor fields. Opened its Android authentication prompt and requested owner
authentication again. Pending: confirm sample persistence after this fresh
process, then proper background/relocking check. No authentication bypass.
Sample remains only in the candidate's separate encrypted local storage. Both
apps/data are retained. Earlier pending first-open statements below are historical.

Ordinary production-signed candidate installed alongside preview — 2026-12-08:
owner requested the next step. Confirmed dev.rickd.gnotes was absent, then installed
signed-release/bbd78fe-1wg39hkh/gnotes-release.apk as a new independent package.
Install succeeded; real activity cold start succeeded (733ms). Installed candidate
APK SHA-256 exactly matches ac68fb89dc2d91cc98446a145dd7385a569093fa8071ab78a571469e024c4f25.
Version 0.2.19-app-lock/code22, app UID 10316, private path
/data/user/0/dev.rickd.gnotes; no DEBUGGABLE flag. Its window has SECURE set.
Crash buffer contains no entries naming this candidate process at first launch.

Preview remains a separate installed identity (UID 10290); its APK hash remains
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6.
No preview replacement/data clearing, app data transfer or production uploads.
The phone was asleep/keyguard-locked, so first authenticated notebook opening,
ordinary-R8 local edit/persistence and foreground/background relocking have NOT
been verified. Asked owner to unlock the phone, open GNotes (not GNotes Preview),
tap Unlock GNotes and authenticate, then reply ready. Do not bypass authentication.

Owner asked total completion/time. Explained roughly 90% as an informal estimate,
not a measured metric, with coding/signing/backup and isolated upgrade rehearsal
done. Estimated immediate phone checks at 10–20 minutes with phone available;
no reliable overall completion time because real-use feedback and remaining
physical storage/power-failure gates are unresolved. Continue runtime work after
owner authentication; retain both packages and all preview data. No commit/push,
tag or server deployment. Changes remain uncommitted.

Repeatable owner-signed candidate build completed — 2026-12-08: added
android/build-signed-release.py. It exports committed Android app/build sources
into a temporary directory, changes only application ID to dev.rickd.gnotes and
launcher label to GNotes, then builds/lints the ordinary R8 release without the
upgrade harness's API retention. Preview source identity remains unchanged.
The script refuses dirty/untracked app/build sources and nonprivate signing
files, reads the external production keystore/password without printing them,
and verifies the pinned certificate, package identity and 16-KiB alignment.

Actual fresh build and release lint passed (No issues found). Signed APK v2/v3
verification passed with the expected production certificate. SDK 37 labels its
certificate output V3.0 Signer rather than Signer #1; fixed verification to compare
all certificate SHA-256 values plus signer count, then reran the complete workflow
successfully. A synthetic preflight confirmed readable-by-others signing files
are rejected before building. Syntax/whitespace checks and unchanged production
keep-rule byte comparison passed. No runtime source or Gradle configuration edits.

Candidate directory:
android/app/build/outputs/signed-release/bbd78fe-1wg39hkh/
Contains gnotes-release.apk, release.json, lint-results.txt and matching R8
mapping/configuration/usage/seeds. App source commit bbd78fe9f4e9a021147a7709cd9ecbe93e15ecb0;
version 0.2.19-app-lock / code 22. APK SHA-256:
ac68fb89dc2d91cc98446a145dd7385a569093fa8071ab78a571469e024c4f25.
Temporary build /tmp/gnotes-signed-release-4ph4v8wq. Earlier rejected incomplete
artifact bbd78fe-tjqqi93d is NOT the completed candidate. Existing Android docs
now describe signed builds and the completed harness checks.

No APK installation, preview replacement, data transfer, production traffic,
commit, push, tag or deployment. Key/password remain outside the repository;
artifacts are ignored build outputs. Next bounded gate is side-by-side runtime
validation of this ordinary release candidate. Its separate identity starts with
its own empty storage, so preserve the debug preview and explicitly verify any
future transfer of local notes/unsent work. Physical failure and owner daily-use
gates remain; independent owner retention of Wasabi repository credentials is
still unconfirmed. Changes remain uncommitted.

Production signing-key offsite backup verified — 2026-12-08: next-step request
continued key custody. Inspected existing Backrest configuration without exposing
credentials. Its arcomain-essential plan already includes /home/rick/.local and
uses encrypted repository wasabi-arcomain at
s3:https://s3.ap-northeast-2.wasabisys.com/arcomain-backup. Used that existing
repository and credentials for a narrow manual backup of only
/home/rick/.local/share/gnotes/android-signing, tag gnotes-android-signing.
No repository creation, policy/pruning/scheduling change or other backup job.

Snapshot d4088ee0815a12127cf9fa153098d9823c715675274ab6845e408697f88135c1
contains the PKCS12 keystore, its password file, public certificate and original
README. Restored that exact snapshot into a private temporary directory; all four
files matched their source SHA-256 values byte-for-byte, and keytool opened the
restored keystore using the restored password. Source files were unchanged during
backup/verification; temporary restored secrets were removed automatically.
No secret contents were printed or added to Git. Did not run a full repository
read-data check or change any other snapshots.

After verification, updated the private README (mode 600) with the snapshot ID,
restore location and recovery prerequisites. That updated status paragraph is
local metadata added after this snapshot; the original key/password bytes are
backed up and verified. Recovery needs Wasabi access AND the existing encrypted
repository password; independent owner retention of those credentials is not yet
confirmed. Signing-key offsite restore is verified, not a claim that all custody
requirements or production-release gates are complete. No app installation,
production data writes, commit, push, tag or deployment. Earlier missing-key-backup
statements below are historical. Whitespace checks pass.

Production Android signing key created — 2026-12-08: owner explicitly asked
to create it after the free/no-account explanation. Created a new RSA-4096
PKCS12 keystore at /home/rick/.local/share/gnotes/android-signing/gnotes-release.p12,
alias gnotes-release, with 10,000-day certificate validity and a random strong
password. Password is stored only in keystore-password.txt in that private
directory; no secrets were printed or put in the repository. Directory mode 700,
all files 600. Public certificate and README.txt custody/recovery instructions
are alongside it. Certificate SHA-256:
b16c8ba1cd00187cf1d6aade8c15ff748df48e9acf56f91e5c81eb8aa78c2a38.

Validated actual private-key use by signing the existing unsigned normal release
APK to /tmp/gnotes-signing-check.apk. apksigner verifies APK v2/v3 signatures and
the expected certificate. Initial validation specified the same one-line password
file twice; apksigner consumed it sequentially and hit EOF. Retried with only
--ks-pass (same store/key password); signing and full verification passed.
No APK was installed, no Gradle signing configuration or application ID changed,
and normal preview/data remain unchanged. Current debug-signed preview cannot
be replaced by an ordinary update using this different key; preserve it until
release identity and data-transfer behavior are settled.

Production key generation is complete. An independent secure backup of the
keystore AND its password still needs an owner-chosen external/encrypted
location; no independent backup is claimed. Production runtime acceptance,
physical failure/daily-use gates and release identity/distribution remain open.
No push, commit, tag or deployment. Earlier no-production-key statements below
are historical. Official signing reference:
https://developer.android.com/studio/publish/app-signing

Final optimized harness rehearsal passed end to end — 2026-12-08: fresh
exports from baseline 34e0c99591e95c4e0974f2ef54cfdf2cae744f4d and current
bbd78fe9f4e9a021147a7709cd9ecbe93e15ecb0 are in
/tmp/gnotes-apk-upgrade-9jmu0l8w. The working-tree harness scripts were copied
by prepare.py --minified. Both app/test pairs built from fresh directories;
current release lint reported No issues found. Package identities and all four
APK signatures were verified, with the same prior drill debug certificate.

Confirmed the old drill packages were absent, installed the 0.2.5 baseline,
and seeded its synthetic durable data: OK (1 test), 1.673s. Upgraded to the final
optimized version-22 app/test pair via install -r, without clearing data or
uninstalling between versions. Ran ApkUpgradeVerificationTest and
MainActivityLockTest together against that exact final pair: OK (2 tests),
5.247s. Full retained data/key/UID/preferences, schema migration, recovery/archive,
editor save, frozen operation and real startup/recreation lock assertions passed.
This closes the earlier different-harness-build validation gap.

Final isolated app APK SHA-256:
b74b273126cf716a78a7b1fa77b96e4753ee07583ed800e0020841683891840a;
test APK SHA-256:
9164432a0de4c6b3221d8b4d6d0fc0a3e20a47efc7a5958777c2a50f27b01fde.
Removed only the synthetic drill packages after success and brought normal GNotes
forward. No normal app replacement, production data writes/uploads, push, tag or
deployment. Changes remain uncommitted. Whitespace checks pass.

Coverage remains an optimized instrumentation-compatible rehearsal with generated
test API/name retention, not exact production R8 settings. Unmodified production
runtime, production signing/key custody, physical full-storage/power-loss and
owner daily-use gates remain. Asked whether an existing production keystore exists;
owner asked what that means. Explained the update identity/private-key role and
secure custody/backup need; no production key created and no signing change made.
Earlier pending final-rehearsal statements below are historical.

Optimized drill harness repaired; pending activity check passed — 2026-12-08:
reconnected Pixel retained the original synthetic upgrade installation. Crash
buffer identified AndroidJUnitRunner.onCreate failing on missing
androidx.tracing.Trace before any test ran. The original optimized drill app
independently cold-started successfully and UIAutomator showed GNotes locked
and Unlock GNotes. This is only startup evidence, not full runtime acceptance.

Added upgrade-drill/retain-test-api.gradle, applied only by prepare.py --minified
in temporary exports. R8 TraceReferences generates member-level rules retaining
the test-facing API before app shrinking. App sources, production keep rules and
normal signing remain unchanged. The build remains optimized but adds test API
retention; it is NOT the exact unmodified production shrinking configuration.
Documented that limitation and safe resumption without reseeding in drill README.

Export /tmp/gnotes-apk-upgrade-4zr5wiuc/current uses committed app source bbd78fe.
Replaced only isolated app/test APKs via install -r, preserving UID/data. With the
first generated rules (allowing obfuscation), ApkUpgradeVerificationTest passed
in 3.970s on the retained original baseline fixture: UID/key/preferences, schemas,
full data, frozen operation, recovery archive and complete editor-buffer save
survived. It advances the synthetic draft from generation 3 to 4, so do NOT rerun
the original seed or assume this mutating verification is repeatable unchanged.

Activity instrumentation exposed an additional Kotlin default-interface bridge
mapping error. Final generated rules also preserve exposed names to address it.
Final app/test APK build and lint passed (No issues found); fresh-export task
ordering dry-run and whitespace checks passed. TraceReferences warnings concern
hidden Instrumentation APIs, desktop JavaBeans and compile-time Error Prone
annotations; they remain visible. Final drill APK SHA-256:
15bafc015933a39ece56856bdb3199708f07c83f03d6979744cba129294dec1e.
The initial activity retry no longer crashed on the bridge but found no Compose
hierarchy while the Pixel was asleep/locked. After owner unlock, policy confirmed
showing=false/inputRestricted=false and screen on/awake. MainActivityLockTest
passed in 1.850s on the final installed pair: the real activity starts locked,
keeps FLAG_SECURE and remains locked after recreation.

Removed only the two synthetic drill packages after verification and reopened
normal GNotes successfully. Upgrade preservation passed on the preceding API-
retention variant, not rerun on the final name-retaining pair because its fixture
had advanced. Build/lint/whitespace checks passed. Production release optimization,
signing/key custody, physical full-storage/power-loss and daily-use gates remain.
Normal GNotes APK hash is still
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6;
no normal app/data changes, uploads, push, tag or deployment. Changes uncommitted.

Optimized release candidate prepared — 2026-12-06: normal app
:app:assembleRelease/:app:lintRelease passed with R8 enabled and zero lint errors.
Unsigned APK: android/app/build/outputs/apk/release/app-release-unsigned.apk;
SHA-256 cb58434560a62d51b3d78769efc01a45a1b02c395acdac666df507ef844eed67.
16-KiB alignment passed. R8 mapping/usage/configuration files are in the matching
build/outputs/mapping/release directory. No production key was generated or
signing configuration changed. Asked whether the owner already has a production
signing keystore; that input is pending.

Extended the isolated upgrade drill with --minified. Exported current source
7a69368df764f6fa7231e83921571fa2b6b633c6 to
/tmp/gnotes-apk-upgrade-rw9qgndj/current. Only this temporary export uses debug
signing for release and testBuildType=release. The debug-service-dependent process
fixture is excluded from instrumentation; no debug service enters the release app.
The optimized app and its mapped instrumentation built; release lint has zero
errors. An initial test-R8 build needed its generated missing rule for the
compile-time javax.lang.model.element.Modifier reference in Error Prone test
annotations. Added that narrow rule to instrumentation only; app keep rules stay
unchanged. Runner/fixture class names and target package are verified in outputs.

Reinstalled the previously verified 0.2.5 isolated baseline; fresh seed passed
(1.650s). Upgraded that synthetic package in place to the optimized version 22
and installed release instrumentation. Certificate matches the baseline debug
certificate. Isolated optimized APK SHA-256:
9951476c70709f20592e5e4ec7af10717262141a628ddf95fea40ffcd4f3dba9.
Verification invocation returned Process crashed before any test results; this
is NOT a pass. ADB then reported no devices, preventing crash-trace collection
and retry. The waiting logcat command was interrupted; no command remains active.

Requested USB reconnect/unlock. Resume by collecting the isolated package crash
trace and diagnosing/rerunning ApkUpgradeVerificationTest, then MainActivityLockTest.
The optimized isolated app and its test package are still installed with synthetic
fixtures; do NOT seed/downgrade them again. Remove only those drill packages after
all checks pass. Normal GNotes package/APK/data are unchanged at 0.2.19. Updated
stale Android README/local-preview headers to reflect current verified checkpoints.
Saving locally; no push, tag or deployment. Optimized runtime, production signing,
physical storage/power-loss and owner daily-use gates remain open.

Integrated account workflow checkpoint verified — 2026-12-06: unlocked Pixel
passed all 27 selected native cases together in 50.053s:
IntegratedAccountWorkflowTest (2), AccountEditorScreenTest (9), AppLockScreenTest
(3), AccountDraftSyncStorageTest (6), OfflineAccountStorageTest (7).
The joined flows use real reader/editor screens, models, SQLCipher stores,
encrypted buffers and OnlineScreen disposal/visibility observers. Synthetic
server replies and lock callbacks do not replace hardware/TLS or owner daily-use
validation; no MainActivity authentication bypass or production traffic exists.

A held editor save, newer typing, UI lock and real database-quota failure retain
the latest complete text/title/tags. Fresh models and reopened storage recover
the buffer before confirmed sync. Cancel starts no upload; a lost receipt replays
the identical request and settles it, leaving the other local draft unsent.
Offline edits persist across lock; a new server privacy restriction on unlock
hides editor fields, revokes offline permission and keeps full local work and
the frozen operation without uploading.

Initial 27-case run passed 26; the workflow fixture tried selecting a lazy-list
row before asynchronous loading finished. Added explicit loaded-list waiting
and lazy-list scrolling; the final complete run passed with no waived assertions.
Test APK build, zero-error lint and whitespace checks pass. Only the test APK
changed; normal GNotes app/data/version remain 0.2.19, APK SHA-256:
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6.
Normal GNotes reopened. Saving locally; no push, tag or deployment. Production
signing/key custody, physical full-storage/abrupt power loss and owner daily-use
acceptance remain separate release gates. Earlier pending-workflow statements
below are historical.

Integrated account workflow candidate — 2026-12-06: two new native cases join
the real OnlineScreen, AccountEditorScreen, AppLockGate, retained models,
SQLCipher reader/work stores and encrypted editor buffers. Server replies and
authentication callbacks are synthetic; no production traffic or main-activity
authentication bypass is introduced. Every storage path is a random test fixture.

The first case holds an editor save before storage, types newer text, locks
the UI, releases the write into a real synthetic-database page-quota failure and checks preservation of the latest complete
buffer. Fresh models and a reopened database must recover it before an explicitly
confirmed sync; a lost receipt must replay the identical request without uploading
another local draft. The second saves offline work, locks, then observes a server
privacy change on unlock: editor fields must disappear while local text and the
frozen request remain encrypted and unsent. Lock callbacks exercise composition
disposal through the real OnlineScreen visibility observers.

Test APK build, zero-error lint and whitespace checks pass; the test APK is
installed, with normal app version/APK/data unchanged at 0.2.19. Pixel is locked;
requested owner unlock/readiness. Native execution has NOT run. Next selected
run: IntegratedAccountWorkflowTest (2), AccountEditorScreenTest (9),
AppLockScreenTest (3), AccountDraftSyncStorageTest (6), OfflineAccountStorageTest
(7), 27 cases. Saving this prepared checkpoint locally; no push, tag or deployment.
This is synthetic workflow acceptance, separate from owner daily-use validation,
production signing and physical full-storage/abrupt-power-loss gates.

Signed APK upgrade rehearsal passed — 2026-12-06: built baseline
34e0c99591e95c4e0974f2ef54cfdf2cae744f4d (0.2.5 / versionCode 8) and current
947c5c0b6e6561ae868f1d81c5c2480917f52ce4 (0.2.19 / versionCode 22) under the
isolated application ID dev.rickd.gnotes.preview.upgradedrill. App sources differ
only in package identity/label; synthetic fixtures are instrumentation-only.
Verified both APK signatures and matching debug certificate SHA-256:
a96a2e2bfe783a2a4a44ac5ca008cad1fe568f0acca97a74fbb2a96dde44f39d.

Installed the baseline, seeded actual schema-1 notebook/schema-2 account-work
stores, then upgraded with adb install -r without clearing data or uninstalling
between versions. Baseline seed passed (1.658s); upgraded verification passed
(6.696s). UID, wrapped device secret, preferences nonce, marker file, complete
note/draft data, active/quarantined partitions, retry hold and frozen operation
survived. Migrated schemas are 2/3. Recovery copies/staged archives and a complete
editor-buffer save worked after reopen, preserving the earlier frozen request.
Real MainActivity startup/recreation lock check also passed (1.610s).

Both app/test APK pairs built; current lint has zero errors. Reproducible export
tool, fixture code and commands are in android/upgrade-drill/. Export artifacts:
/tmp/gnotes-apk-upgrade-bgou3o7_; baseline APK SHA-256:
de2f7244144ceec8dbf4f0c5b1c39e790fd22992c6b0e4d6a3bd3cd89c786672;
current isolated APK SHA-256:
0cfb7d721856cd8d5c29a8c68107e2093f9fc4fa9708d17a22ad64dccbe56a81.
Removed only the two synthetic drill packages after all checks passed and brought
normal GNotes forward. Its package/APK/data are unchanged at 0.2.19. No production
note writes, network uploads, push, tag or deployment. This verifies a real debug-
signed upgrade path; durable production signing/key custody, other historical
APK paths, abrupt power loss, physical full-storage and integrated daily-use
checks remain. Earlier pending-upgrade statements below are historical.

Encrypted historical-schema migrations verified — 2026-12-06: after the owner
reconnected the Pixel, installed only the test APK and ran all 19 selected native
cases together. Final clean run passed in 106.161s: EncryptedMigrationTest (6),
EncryptedNotebookTest (2), AccountWorkTest (4), RecoveryStagingTest (7).
Notebook 1→2 and account-work 1→3/2→3 preserve complete notes/drafts, generations,
active/quarantined partitions, frozen requests, v2 upload holds, legacy JSON
defaults and independently retained encrypted buffers. New recovery tables
support retention/copy idempotence and subsequent edits after reopen.

Wrong-key rejection preserves encrypted notebook bytes. Unsupported future
schema refusal preserves exact logical rows, schema and user_version. Failed
schema validation rolls back the migration while retaining the legacy rows.
The first 19-case run passed 18 cases but the future-schema fixture incorrectly
required identical ciphertext after opening with WAL policy. Corrected that
assertion to compare exact rows/schema/version; all cases then passed, with
no waivers or production-code changes. Build/lint/whitespace checks pass.

Only synthetic fixtures were opened, with no production writes or uploads.
Normal GNotes reopened. App version/APK remain unchanged at 0.2.19; SHA-256:
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6.
Saving locally; no push, tag or deployment. Known schema paths are now covered;
complete signed-APK upgrade, abrupt power loss, physical full-storage and
integrated daily-use release checks remain. Earlier pending-migration statements
below are historical.

Encrypted migration candidate prepared — 2026-12-06: six new native cases use
Room's checked-in historical schemas with SQLCipher. They exercise notebook 1→2
and account-work 1→3/2→3, including exact note/draft contents, generations,
active/quarantined partitions, frozen requests, v2 upload holds, legacy JSON
without newer optional fields, and independent retained editor buffers. The
upgraded stores must support idempotent recovery copies/staging and subsequent
edits without changing the earlier frozen request.

Failure cases check wrong-key preservation, refusal of unsupported future schema
versions, and rollback of a migration whose resulting schema fails validation.
Fixtures use random synthetic database names; no normal app files are opened.
Historical schemas are packaged only in the test APK. The production app source,
version and APK remain unchanged at 0.2.19.

Test APK build passed without Kotlin warnings; lint has zero errors and whitespace
checks pass. Pixel execution has NOT run: ADB reports no devices. Requested USB
reconnection/unlock. Next: install only the test APK and run EncryptedMigrationTest
(6), EncryptedNotebookTest (2), AccountWorkTest (4) and RecoveryStagingTest (7),
19 targeted cases, then record actual results. Saving this prepared checkpoint
locally; no push, tag or deployment. Earlier verified gates remain valid.

Filesystem failure checkpoint — 2026-12-06: three new native cases exercise
real write denial in isolated synthetic buffer directories, with kernel EACCES
verified directly. A failed initial buffer write cannot commit the main draft;
a failed atomic replacement preserves the previous encrypted bytes/token and
frozen request. Restoring write permission permits complete retry and reopen.
The real editor UI keeps memory-only text visible, refuses to close unsaved work,
and reports saved/not-synced after explicit retry. No production code changed.

Final targeted Pixel run passed all 20 cases together in 49.006s:
EditorFilesystemFailureTest (3), EditorBufferStorageTest (8), and
AccountEditorScreenTest (9). Test APK build and lint passed (zero errors);
whitespace check passed. The initial storage assertions expected errno through
AtomicFile's wrapped exception; they were corrected to verify kernel denial
directly while retaining every data-preservation assertion. No cases were waived.
Directory permissions and synthetic data are cleaned up by each fixture.

Only the test APK was replaced; app data and the installed 0.2.19 app/APK remain
unchanged. APK SHA-256 remains
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6.
Normal GNotes reopened. No production note writes, uploads, push, tag or deployment.
Physical full-storage, abrupt power loss, broader migration and integrated
daily-use release checks remain open. Next bounded gate: schema-migration
preservation checks against retained encrypted data.

Post-reboot recovery verified — 2026-12-06: owner restarted and unlocked the
Pixel. RebootRecoveryTest verification passed (1.742s), including the increased
Android boot counter, the existing device-wrapped key envelope, committed local
note, both encrypted editor-buffer states, unchanged frozen upload operations,
generation-2 recovery and idempotent reopen. Successful verification removed only
its isolated synthetic databases and fixture directory. No normal notes or
production data were written or uploaded.

Real MainActivity startup/recreation lock check also passed after reboot (1.313s).
Normal GNotes reopened locked. App/APK remain 0.2.19, unchanged; fingerprint
unlock was already owner-confirmed before reboot. The drill's test APK build,
lint, rehearsal and seed all passed. Orderly phone reboot recovery is now covered
for these fixtures; abrupt power loss, physical full-storage, broader migration
and integrated daily-use release checks remain. No push, tag or deployment.
Earlier pending-reboot statements below are historical.

Reboot recovery drill prepared — 2026-12-06: added an opt-in two-invocation
native fixture for a real phone restart. The isolated notebook and account
databases use a separate device-wrapped key envelope; tests never open normal
app databases or upload data. Verification checks the committed local note,
retained buffers before/after main-draft commit, frozen operation identity,
latest complete text, generation idempotence and successful buffer cleanup.
It refuses to claim reboot coverage unless Android's boot counter increases.
Only a fully passing verification removes the synthetic fixture.

Test APK build passed. On the Pixel, a no-reboot rehearsal passed (3.270s),
then the real fixture seed passed (1.656s). The owner has been asked to restart
and unlock the Pixel; post-reboot verification is pending. App version/APK
remain 0.2.19, unchanged. This drill covers orderly restart, not abrupt power
loss or physical full-storage. Commands are in android/ACCOUNT-EDITOR.md.

0.2.19 app-lock checkpoint — 2026-12-06: installed with adb install -r,
preserving app data. GNotes now starts locked, hides note content while paused,
and requires fresh phone authentication after backgrounding or activity recreation.
Android owns fingerprint/face/phone credentials; no app PIN or persisted unlock
grant is introduced. API 30+ uses strong biometric/device credential authentication;
older supported versions use the system credential screen. Stale callbacks and
background biometric results fail closed; a device credential result may bridge
its activity return for at most five seconds while the phone remains unlocked.

This is a UI/lifecycle gate, not per-operation Keystore authentication or key
eviction. Existing activity models/connections remain so in-flight saves can
finish. Note UI and lazy models are not created before the first unlock. Existing
saveable navigation survives hiding; no new plaintext editor state is persisted.
FLAG_SECURE remains enabled. A phone screen lock is required.

Validation: 183 regular JVM tests pass (184 total, one opt-in skipped), both APKs
build, lint has zero errors and 16-KiB alignment/whitespace checks pass. All 71
selected Pixel native cases passed together in 181.972s: the previous 67 recovery/
editor/sync cases plus three synthetic lock-screen cases and a real MainActivity
startup/recreation lock case. Synthetic authentication tests do not verify the
actual Android credential prompt. The normal app was reopened for the owner;
owner confirmed successful fingerprint unlock on the Pixel. Phone PIN fallback
was not separately verified. No production note writes or
recovery proofs were performed by the tests.

Installed version: 0.2.19-app-lock / versionCode 22. APK SHA-256:
4e51c3528ad5710b299f9db22acca2364d6ca157ca739790104d315fbe6cd8c6.
Saving locally; no push, tag or server deployment. Production stays rc.26;
SSH KG; Forgejo key pending. Broader reboot/physical-storage/migration and
integrated daily-use release gates remain. This is not yet a primary-use release.
Earlier checkpoint statements below are historical.

0.2.18 portable buffers installed and verified — 2026-12-06: owner confirmed
Pixel readiness (`.`). Installed both APKs with adb install -r, preserving data.
All 67 selected native cases passed together in 179.419s, with no waivers:
AccountEditorScreenTest (9), OnlineScreenTest (6), AccountWorkScreenTest (9),
PortableEditorBufferTest (2), EditorBufferProcessTest (2), EditorBufferStorageTest
(8), OfflineAccountStorageTest (7), EncryptedSessionTest (1),
AccountDraftSyncStorageTest (6), AccountEditorStorageTest (6),
AccountUploaderStorageTest (4), AccountWorkTest (4), AccountConflictStorageTest (3).
Verified private/owned-deleted earlier-dataset buffer export, retained-file reopen,
buffer generation distinct from main draft, full-copy/idempotence preserving later
edits, unknown-ownership rejection, corrupt-buffer refusal and narrow-screen
selection. Updated quota test confirms portable inclusion while keeping originals.
All fixtures were synthetic; no production note writes or recovery proofs.

Package manager confirms 0.2.18-portable-buffers/versionCode 21; normal GNotes
MainActivity reopened. App SHA-256 remains
572e71ee98cc86a5dd9347b14d070f3d07ddaf202a593faf4d5087c4dbeb560b.
Host evidence: 175 regular JVM passes (176 total, one opt-in skipped), both APKs,
zero-error lint, alignment/signature/whitespace checks and expanded actual
Kotlin/Go/TLS private-buffer proof/copy integration (13.45s). Saving verification
locally after feature commit cb8d14b; no push, tag or server deployment requested.

Owner reports 12% context remaining; this portable recovery checkpoint is complete.
Next development when requested: broader reboot/physical-storage/
app-lock and integrated daily-use release gates. Portable recovery is complete
within existing 16-MiB archive/ownership limits; sync stays explicit, originals
are retained and unknown/transferred ownership fails closed. This is not yet a
primary-use release. Production stays rc.26; SSH KG; Forgejo key pending.
Earlier locked-device/uninstalled-candidate statements below are historical.

0.2.18 portable-buffer candidate — 2026-12-06: owner requested next, then asked
to continue toward completion while conserving the remaining token budget.
Portable account export now snapshots committed drafts/frozen operations and
retained editor buffers under the editor-write gate. Authenticated EBF1 archive
extension preserves full anchor/text/tags/token metadata; legacy files still read,
older readers reject extended files and oversize/corrupt files fail without
truncation. Existing 16-MiB archive payload limit remains. Originals are never
cleared by export. No database migration or server API change is required.

Private/owned-deleted notes and earlier-dataset buffers use existing account/
privacy/MFA proof gates. Snapshot/artifact digests cover buffer bytes. Selected
buffer token/note/generation survive proof prompts and are revalidated before
copying. Retained-file review offers Save editor buffer as local copy; provenance
makes retries idempotent and preserves later notebook edits. Full title/Markdown
are copied; complete tags/metadata stay in the encrypted file. No account data is
activated or uploaded. Unknown/transferred ownership remains forbidden.

Validation: 175 regular JVM tests pass (176 total, one opt-in skipped), both APKs
build, lint has zero errors, 16-KiB alignment and whitespace checks pass. Expanded
actual Kotlin/Go/TLS private-buffer archive/proof/copy integration passed in 13.45s.
New native tests cover private older-epoch export, owned deletion, retained-file
reopen, selected buffer generation distinct from the main draft, idempotent local
copy, unknown ownership rejection, corrupt-buffer refusal and narrow-screen entry.
They compile but have NOT run. Existing quota test now asserts complete buffer
inclusion and original retention instead of the former export refusal.
Selected native suite is 67 cases. An initial test compilation namespace typo
was corrected before the passing builds; no host test failures remain.

Pixel preflight reports showing=true. Requested unlock/readiness; no 0.2.18
installation or device mutation has occurred. Installed remains verified 0.2.17.
Candidate app SHA-256:
572e71ee98cc86a5dd9347b14d070f3d07ddaf202a593faf4d5087c4dbeb560b.
Saving this bounded checkpoint locally before awaiting device validation. Next:
install -r, run all 67 native checks and fix any failures, then reopen GNotes.
Broader reboot/physical-storage/app-lock and integrated daily-use release gates
remain; this is not a primary-use release. Production stays rc.26; SSH KG; Forgejo
key pending. Earlier checkpoint statements below are historical.

Android 0.2.17 installed and verified — 2026-12-06: owner confirmed the unlocked
Pixel was ready (`.`). Installed app/test APKs with adb install -r, preserving
data. Initial 64-case run (127.383s) passed 63 cases; the database-quota case
failed during setup because max_page_count returns rows and cannot use execSQL.
Changed both quota PRAGMA calls to query(), keeping every original assertion.
The isolated case passed (2.108s), then the complete 64-case run passed together
in 127.257s. No cases were waived. App source/APK did not change for this fixture fix.

Final suites: AccountEditorScreenTest (9), OnlineScreenTest (6),
AccountWorkScreenTest (8), EditorBufferProcessTest (2), EditorBufferStorageTest (8),
OfflineAccountStorageTest (7), EncryptedSessionTest (1), AccountDraftSyncStorageTest
(6), AccountEditorStorageTest (6), AccountUploaderStorageTest (4), AccountWorkTest
(4), AccountConflictStorageTest (3). All 12 new native cases executed. Separate
debug processes were actually killed after buffer commit and after draft commit/
before cleanup; recovery preserved newest text/frozen requests without repeating
generation. The quota case enforced its synthetic database's page limit, retained
the independent encrypted buffer, then reopened and recovered complete text.
It does not fill the phone's physical filesystem. Wrong-key/tamper rejection,
quota/no-eviction, stale-base copy/idempotence, private/old-epoch gating, key guard,
backup refusal and screen confirmation passed. Synthetic fixtures only; no
production note writes or recovery proofs were used.

Package manager confirms 0.2.17-editor-buffers/versionCode 20. Normal GNotes
MainActivity reopened after checks. App SHA-256 remains
295c48e85830183461f55b22fe1953ac26d813a171200e36e4668cf6b3ac2066.
Host evidence remains 170 regular JVM passes (171 total, one opt-in skipped),
both APK builds, zero-error lint and signature checks. Test APK rebuilt/linted
after the fixture fix; 16-KiB alignment and whitespace checks pass. No persistent
lock/timeout settings changed. Saving the fixture fix and verification in a local
commit after 90fecd7/a7d860b; no push, tag or deployment requested.

Next: portable recovery for private/unavailable/older-dataset buffers, broader
reboot/physical-storage/app-lock and integrated daily-use checks. Recovery buffers
remain on-device; confirmed buffer preservation is distinct from a main-draft save
or synchronization. Saving text may still be lost before its buffer commit.
This is a verified recovery-buffer checkpoint, not a primary-use release.
Production stays rc.26; SSH KG; Forgejo key pending. Earlier locked-device/
uninstalled-candidate statements below are historical.

Recovery-buffer follow-up prepared — 2026-12-06: local checkpoint 90fecd7 saved
the verified sync/offline work plus explicitly marked 0.2.17 work in progress.
Added two retained-buffer screen cases and complete-copy assertion, explicit
file-descriptor sync before AtomicFile commit and a 32-byte source-key check.
170 regular JVM tests pass (171 total, one opt-in skipped); both APKs build,
lint has zero errors, 16-KiB alignment and whitespace checks pass. Expanded native
suite is 64 cases: the verified 52-case baseline, eight new EditorBufferStorageTest
cases, two EditorBufferProcessTest cases and two added AccountEditorScreenTest
cases. These new device cases compile but have NOT run; 0.2.17 is NOT installed.
Pixel preflight reports showing=true. Requested an unlocked/free device for the
update and synthetic checks; awaiting readiness. Normal installed GNotes remains
verified 0.2.16 with data preserved. Next: install -r, run all 64 cases and fix
failures, then reopen normal GNotes. No persistent lock/timeout changes are needed.
Further release gates and recovery-buffer limits are detailed below and in
android/ACCOUNT-EDITOR.md. Saving this follow-up in a local commit too; no push,
tag or deployment requested. Production remains rc.26; SSH KG; Forgejo key pending.
Current candidate app SHA-256:
295c48e85830183461f55b22fe1953ac26d813a171200e36e4668cf6b3ac2066.

Local checkpoint requested by commit-age discussion — 2026-12-06: owner asked
whether the last commit was 15 hours old. Confirmed 7da02a3 from December 5 at
21:00:39 JST. Saving the validated 0.2.14–0.2.16 work and current 0.2.17 candidate
in a local checkpoint; no push, tag or server deployment is included.

0.2.17-editor-buffers/versionCode 20 is built but NOT installed or device-verified.
It stages authenticated encrypted AtomicFile buffers before account draft commits,
using a domain-separated key derived from the existing device secret. Scope,
note ID, original generation/base/full text, latest text/tags and a fresh token
bind recovery. Matching anchors recover on authorized reopen; already committed
buffers clear without repeating a generation. Changed anchors require an explicit
separate account-draft copy, with durable provenance making interrupted copy
acknowledgments idempotent and preserving later edits. No upload starts.

Failed main saves preserve newer pending typing without retrying the main save.
Only confirmed newest-buffer preservation allows leaving a failed editor; failed
buffer writes retain memory and keep it open. Sync is held while a buffer remains.
Sign-out counts/discloses retained buffers and preserves them. Account export is
blocked until buffers are recovered, rather than omitting newer text. Buffers for
private/unavailable notes and earlier epochs remain gated and on-device; portable
restricted-buffer recovery remains a release gate. Limits: 20 files, 32 MiB each,
64 MiB total, no eviction. Missing device-key envelopes cannot be recreated over
retained buffers. Text still marked Saving may be lost before a buffer commit;
this is not a guarantee of persistence for every keystroke or physical full-disk.

Current validation: 170 regular JVM tests pass (171 total, one opt-in skipped),
both APKs build, lint has zero errors and whitespace checks pass. Six new JVM
cases cover newest-buffer ordering, failed buffer writes, reopening, confirmation,
account-change consent and retained-only sign-out disclosure. Eight new native
buffer/storage/quota/crypto/recovery tests and two debug-only isolated-process
death tests compile but have NOT run. The latter use a nonexported :bufferProbe
service, synthetic test-key databases/directories and no owner note data; they
kill only their own probe process. Selected suite currently totals 62 native
cases (52 previously verified plus 10 new). Dedicated retained-buffer screen
coverage and device execution remain next, followed by the broader reboot,
physical storage failure, app-lock, portable buffer recovery and daily-use gates.
Installed Pixel remains verified 0.2.16. Production remains rc.26; SSH KG; Forgejo
key pending. The 0.2.16 results below remain valid for that installed checkpoint.

Android 0.2.16 installed and verified — 2026-12-06: owner confirmed the Pixel was
ready (`.`), noting its automatic lock. Preflight found it unlocked with normal
GNotes foreground. Installed app/test APKs with adb install -r, preserving data.
Ran the screen suites first so their test-only keep-awake flags covered visible
UI checks; no persistent device timeout/lock settings changed. All 52 selected
native cases passed together in 110.794s: AccountEditorScreenTest (7),
OnlineScreenTest (6), AccountWorkScreenTest (8), OfflineAccountStorageTest (7),
EncryptedSessionTest (1), AccountDraftSyncStorageTest (6), AccountEditorStorageTest
(6), AccountUploaderStorageTest (4), AccountWorkTest (4), AccountConflictStorageTest
(3). New offline entry and all seven offline storage/restart checks executed;
credential encryption/tamper/key-loss/revocation coverage also passed.

Verified offline create/save and encrypted database reopen, first frozen-request
retention during newer typing, clean saved-note reopen, known-privacy blocking,
post-response outage denial, legacy/unverified and earlier-dataset gating,
independent global/per-note expiry, revocation stopping offline saving, complete-
snapshot absence and actual encrypted-credential plus database restart/logout.
Synthetic fixtures only; no production note writes or recovery proofs were used.
Package manager confirms 0.2.16-offline-drafts/versionCode 19. Normal GNotes
MainActivity reopened after checks. App SHA-256 remains
5565570d5bc7b2995237f47cf496b3b90732288e92fd56b826eb005e94fa2341.
Prior host evidence remains 164 regular JVM passes (165 total, one opt-in skipped),
both APK builds, zero-error lint, signature/alignment and whitespace checks, plus
actual isolated Kotlin/Go/TLS integration (14.79s). No app source changed in this
device-validation step. Existing owner credentials acquire an offline context
when online notes next verifies the remembered sign-in; an old credential alone
does not authorize offline startup. Eligible saved drafts, not the whole disposable
website cache, are available offline; access remains bounded to 24 hours/sign-in
expiry and known restrictions stay blocked. Automatic uploads remain off.

Current work is uncommitted. Next: integrated durability/recovery release gates,
including retained unsaved buffers, process death/reboot/full-storage/app-lock and
daily-use checks. This is a verified offline-draft checkpoint, not a primary-use
release. Production stays rc.26; SSH KG; Forgejo key pending. Earlier locked-device/
uninstalled-candidate statements below are historical.

Android 0.2.16 offline-drafts candidate — 2026-12-06: owner requested next (`>`).
Added offline account draft creation/reopen after restart using verified context
encrypted alongside the saved credential: exact account/dataset, bounded username,
read/create/edit capabilities and verification time. Offline grants expire within
24 hours and cookie expiry; clock rollback blocks them. Old credentials gain no
offline grant until online verification. Offline reads recheck the durable
credential; deletion/sign-out/different-account sign-in invalidate cached grants.
MainActivity instances share one process API identity, so local sign-out cannot
leave another activity's API holding the old credential/grant.

Each draft independently retains an access-verification time in its encrypted
JSON (older rows default to unverified; no SQL schema migration). Offline typing
does not renew it. Offline mode lists up to 100 eligible saved draft IDs, including
clean drafts previously opened in the native editor; it does not display the
disposable website cache. Known restrictions/conflicts/pauses, expired/unverified
drafts and earlier datasets remain gated. A grant cannot activate a different
known dataset. Reader snapshot/change/selection observations update draft access;
complete-snapshot absence revokes known server notes, preserving never-uploaded
creates. Failed observation persistence invalidates credentials. Post-response
failures cannot conceal observed restrictions as ordinary offline fallback.

Offline status explicitly says current website access is unknown. Resume can use
a valid scoped grant; expired/revoked access blocks editing while retaining text.
Refresh requires fresh identity and snapshot before returning to online mode.
Offline Sync/Recovery are disabled; reconnect and explicitly sync to submit.
Frozen operations, generation/base guards and existing recovery behavior remain.
No automatic upload, replay or local-notebook assignment is enabled. Offline
privacy/deletion/restore changes remain unknown until reconnecting; this is bounded
offline access, not fresh server authorization or a primary-use release.

Validation: 164 regular JVM tests pass (165 total, one opt-in skipped), both APKs
build, lint has zero errors, 16-KiB alignment and whitespace checks pass. Added
eight JVM cases for grant persistence/expiry/rollback/legacy credentials/denial,
durable deletion/account changes, offline startup/reconnect, failed observation
persistence and editor resume. Isolated actual Kotlin/Go/TLS integration passed
in 14.79s. Seven new SQLCipher/offline restart cases, one new offline entry screen
and updated encrypted-credential tamper/key-loss/revocation coverage compile but
have NOT run. Expanded selected native suite is 52 cases. Candidate app SHA-256:
5565570d5bc7b2995237f47cf496b3b90732288e92fd56b826eb005e94fa2341.

Pixel preflight reports showing=true. Requested an unlocked/free device for
install -r and native validation; no 0.2.16 install/device mutation was made.
Installed preview remains verified 0.2.15. Next: run the 52 native cases, resolve
failures and reopen normal GNotes with data preserved; then integrated process-
death/reboot/full-storage/app-lock and daily-use gates. Current work is uncommitted.
Production remains rc.26; SSH KG; Forgejo key pending. See android/ACCOUNT-EDITOR.md.
Earlier checkpoint statements below are historical.

Android 0.2.15 installed and verified — 2026-12-06: owner confirmed the Pixel was
ready (`.`). Preflight found the Pixel unlocked with normal GNotes foreground.
Installed saved app/test APKs with adb install -r, preserving app data. All 43
selected native cases passed together in 100.862s: AccountDraftSyncStorageTest
(6), AccountEditorStorageTest (6), AccountEditorScreenTest (7), OnlineScreenTest
(5), AccountWorkScreenTest (8), AccountUploaderStorageTest (4), AccountWorkTest
(4), AccountConflictStorageTest (3). All six new native cases executed, including
private-response/outage classification, encrypted dirty-text/frozen-request
preservation, capability loss, automatic privacy blocking, local saving during
an outage and stopping/restarting polling with the activity's resumed state.
Synthetic fixtures only; no production note writes or recovery proofs were used.
Package manager confirms 0.2.15-editor-access/versionCode 18; normal GNotes
MainActivity reopened after checks. App SHA-256 remains
81ab460c4b8c8710c819d9a6a6348af2e14d14eb2e64c72d9aefb8b5a5e34372.
Existing host evidence remains 156 regular JVM passes (157 total, one opt-in
skipped), both APK builds, zero-error lint and signature/alignment checks.
Whitespace and 16-KiB alignment rechecked; no app source changed this step.
Current work is uncommitted. Next: full offline create/reopen with a persisted
verified account/dataset context and explicit revocation/stale-access policy,
then broader process-death/full-storage/app-lock/daily-use gates. Automatic
uploads remain off. Production stays rc.26; SSH KG; Forgejo key pending.
Earlier locked-device/uninstalled-candidate statements below are historical.

Android 0.2.15 editor-access candidate — 2026-12-06: owner requested next (`>`).
Added resumed/visible editor access checks every 15 seconds. Entered/queued disk
saves finish before a check; fields stay composed but temporarily read-only.
Definitive identity/capability/note access changes hide fields and keep drafts.
Periodic pre-observation outages retain local editing with an explicit unknown-
access warning; later failures after observing a note response fail closed so
privacy/deletion/base changes cannot be disguised as an ordinary network outage.
Open/resume still requires a fresh check. Background, account changes, blocking
and closing stop checks; canceled responses cannot unblock a changed account.
Checks never upload, retry failed saves or replace the newest unsaved buffer.

156 regular JVM tests pass (157 total, one opt-in skipped), both APKs build,
lint has zero errors, 16-KiB alignment and whitespace checks pass. Six new JVM
cases cover save/check ordering, outages versus definitive errors, lifecycle/
account cancellation, failed-buffer preservation and warning recovery. Three
new real SQLCipher checks and three screen/lifecycle cases compile but have NOT
run. Candidate app SHA-256:
81ab460c4b8c8710c819d9a6a6348af2e14d14eb2e64c72d9aefb8b5a5e34372.
Pixel preflight reports showing=true. Requested an unlocked, free device before
install -r and instrumentation; no 0.2.15 device changes made yet. Installed
preview remains verified 0.2.14. Next: run the expanded 43 selected native cases
on the free unlocked Pixel, then reopen normal GNotes with data preserved.

Full offline create/reopen remains a separate next checkpoint: saved sign-in has
only an expiring cookie and account ID, not a verified dataset/capability context
for offline startup. Plan an encrypted scoped context with explicit expiry,
sign-out/account revocation and stale access/dataset handling before allowing
offline draft selection. Existing loaded-draft offline saves remain supported;
no new offline grant or automatic upload was added. Current work is uncommitted;
production remains rc.26; SSH KG; Forgejo key pending. Broader process-death/
full-storage/app-lock/daily-use gates remain open. See android/ACCOUNT-EDITOR.md.
Earlier checkpoint statements below are historical.

Android 0.2.14 explicit sync installed and verified — 2026-12-06: owner requested
next (`>`). Added confirmed Sync draft per ID in Account drafts. Finish editing
first; the action targets only that saved current-account/current-epoch draft.
It settles the immutable original request, then uploads a newer saved revision
if queued, bounded to two uploader passes. Other drafts are never drained.
Saved work, frozen request UUID/payload and persistent retry/authentication holds
are preserved. Successful explicit credential/MFA login verifies identity and can
clear sign-in/access-denied holds without uploading; saved-session restoration,
refresh and sync taps cannot clear them. Background/account changes cancel
remaining sync work and retain uncertain requests for explicit replay. Receipt
confirmation is reported separately from unsynced/review state; the selected
draft's actual state determines the result, independent of the 100-entry list.
Editor saving now also refreshes its generation/pending status after disk commit.
No worker or automatic upload on save/sign-in/resume/conflict choice is enabled.

Server compatibility review found that 0.2.13 froze an invalid empty create before
typing. New empty drafts now retain encrypted text without freezing an operation
until a meaningful title/body save; empty drafts cannot submit. A legacy empty
create can be replaced transactionally only after a definitive 400 invalid_request
rejection, with newer meaningful text, no known remote/base and a fresh verified
account/dataset. A persisted rejection also resumes after reopen; uncertain
responses, including 503 invalid_request, retain the original UUID/payload.
The synthetic native server now rejects empty payloads like the actual server.
Expanded real-server integration verifies the exact 400 rejection and a valid
fresh-operation create for the same note ID afterward. No server change was needed.

Validation: 150 regular JVM tests pass (151 total, one opt-in skipped), both APKs
build, lint has zero errors, 16-KiB alignment and whitespace checks pass. Actual
Kotlin/Go/TLS integration passed in 14.42s against an isolated synthetic server;
existing protocol source is unchanged. Installed final app/test APKs using
adb install -r, preserving data. All 37 selected native cases passed together in
88.889s: AccountDraftSyncStorageTest (6), AccountEditorStorageTest (3),
AccountEditorScreenTest (4), OnlineScreenTest (5), AccountWorkScreenTest (8),
AccountUploaderStorageTest (4), AccountWorkTest (4), AccountConflictStorageTest (3).
Earlier candidates passed 34 cases in 84.368s and 83.55s before the empty-create
compatibility correction. New native tests prove encrypted reopen after a committed/lost
create response, persisted backoff, identical replay then newer-text upload,
other-draft isolation, conflict preservation, authentication holds, epoch
quarantine, empty staging and definitive-versus-uncertain legacy rejection recovery.
Confirmation/cancel and retry status run at 320 dp/1.3 font scale.
Synthetic fixtures only; no production note writes or recovery proofs were used.

Package manager confirms 0.2.14-explicit-sync/versionCode 17; normal GNotes
MainActivity reopened after checks. Final app SHA-256:
a3569e7c5dc0284c2e574d9897a7eab467ab489b50c9b123b43c7368e362ce06.
Current work is uncommitted. Production stays rc.26; Forgejo key pending; SSH KG.
Next: foreground editor access polling and full offline create/reopen, then
process-death/reboot/full-storage/app-lock and integrated daily-use release gates.
Current access is checked on editor open/resume, not continuously while typing;
unconfirmed buffers remain vulnerable to process death. This is a manual sync
checkpoint, not a primary-use release. See android/ACCOUNT-EDITOR.md.
Earlier uploads-disabled/uninstalled-candidate statements below are historical.

Android 0.2.13 installed and verified — 2026-12-06: owner confirmed the Pixel
was ready (`.`). Preflight found the Pixel 6a unlocked on its launcher. Installed
the saved app and test APKs with adb install -r, preserving app data. All 18
selected native cases passed together in 45.104s: AccountEditorStorageTest (3),
AccountEditorScreenTest (2), OnlineScreenTest (5), AccountWorkScreenTest (8).
This executes all six new editor/storage/entry checks and the existing 12 screen
regressions. Synthetic fixtures only; no production note writes or uploads.
Package manager confirms 0.2.13-account-editor/versionCode 16. Normal GNotes
MainActivity reopened after checks. App SHA-256 remains
192a3592486cc310f8431849a715f6de43e4c864eb63c5d9653acd92d0314427.
Prior host evidence remains 142 regular JVM passes, both APK builds and zero-error
lint; APK signatures and 16-KiB alignment were rechecked during resume. No app
source changed in this validation step. Next: explicit synchronization/receipt
settlement, foreground access polling and full offline create/reopen, then broader
durability/daily-use gates. Uploads remain disabled; production stays rc.26.
Earlier disconnected-device and uninstalled-candidate statements are historical.

Resumed device-validation step — 2026-12-06: owner requested next (`>`).
Account editor is committed in 7da02a3. ADB preflight detects no connected
device/emulator; requested a connected, unlocked, free Pixel before installation
and instrumentation. No device update or tests ran this step. Saved app APK
still matches the recorded 0.2.13 SHA-256 below. App/test APK signatures and
16-KiB app zip alignment verify. Next: install both APKs with install -r,
run AccountEditorStorageTest, AccountEditorScreenTest, OnlineScreenTest and
AccountWorkScreenTest, investigate any failures, then reopen normal GNotes.
Uploads remain disabled; production remains rc.26.

Session saved and signed off — 2026-12-05: owner requested git commit (`gc`)
and save progress/bye (`;`). Saving the 0.2.13-account-editor candidate in a local
commit with its tests and documentation. No push, tag, deployment, device update
or future maintenance is authorized by this sign-off. Stop work after committing.

Resume point: installed Pixel app is still verified 0.2.12/versionCode 15. The
0.2.13/versionCode 16 candidate builds and passes 142 regular JVM tests, zero-error
lint, alignment and whitespace checks, but its six new native checks have only
compiled. Pixel was locked at last preflight; wait for an explicitly resumed task
and a free/unlocked shared device before install -r and instrumentation. Preserve
GNotes data; coordinate with the separate getOutMoreApp. Uploads stay disabled.
After native editor validation, explicit synchronization/receipt settlement,
foreground access polling, full offline create/reopen and daily-use release gates
remain. Production is verified rc.26; SSH alias is KG; Forgejo key remains pending.
Earlier uncommitted/waiting-action statements below describe historical checkpoints.


Committed recovery checkpoint; account editor candidate — 2026-12-05:
owner requested gc and next (`& >`). Created local commit 044df59,
Connect Android access checks and preserved conflict decisions (24 files).
No push/tag/deployment was requested or performed.

Implemented 0.2.13-account-editor/versionCode 16 as the next local-save checkpoint.
MainActivity shares the existing lazy encrypted account-work database between
recovery and the new account editor. The online screen exposes New account draft,
Account drafts and Edit account draft on readable active/archived notes. Plain
Markdown/title fields use the website-inspired theme, IME-aware scrolling and
Back/Done save completion. Existing tags are kept. Account drafts lists up to
100 unsynced IDs/statuses without exposing title/body before fresh access checks.
Creating/opening requires a current connected session; an already-open draft can
keep saving locally offline. New creates missing on the server reopen as retained
local drafts. Older datasets remain quarantined, restrictions/conflicts block
normal editing, and local notebook notes are never assigned to the account.

A single writer commits immutable full draft snapshots; newer typing waits and
saves next without canceling an entered transaction. Back/Done waits for confirmed
saving; errors retain the newest buffer and expose Retry saving. Foreground return
hides fields until identity/access is rechecked after entered saves finish.
Background/account changes hide or block text without canceling disk preservation.
Each disk save checks account/epoch, generation and expected server base in one
transaction. A refreshed clean base cannot accept an old editor buffer as a new
revision. Frozen upload requests and retry/sign-in holds are kept unchanged.
Status explicitly distinguishes local saving from synchronization. No upload call,
worker or implicit replay is connected. Tags are preserved, not editable here.

Validation: 142 regular JVM tests pass (143 total, one opt-in integration skipped),
including six editor save ordering/failure/lifecycle/list-selection regressions.
Both APKs build; lint has zero errors; 16-KiB native zip alignment and whitespace
checks pass. Three native SQLCipher tests and two narrow/large-text editor tests,
plus an integrated reader-to-editor test, compile but have NOT run yet. They
cover offline saves/reopen, frozen-request/tag retention, privacy/epoch isolation,
stale-base rejection and visible local-save flows. Existing client protocol source
is unchanged; no new real-account proofs or production note writes were used.
App candidate SHA-256:
192a3592486cc310f8431849a715f6de43e4c864eb63c5d9653acd92d0314427.

Pixel preflight reports mKeyguardShowing=true. Asked the owner to unlock it and
leave it free for update/device checks. Awaiting that action; no 0.2.13 install
or device mutation was made. Installed GNotes remains verified 0.2.12. New editor
changes are uncommitted; 0.2.11–0.2.12 recovery work is saved in 044df59. Production
remains rc.26; Forgejo key pending. Use ssh KG. Next: install -r and run the new
editor/storage/entry checks plus existing screen regression on a free unlocked
Pixel, then connect explicit synchronization/receipt settlement and complete
foreground access polling, offline create/reopen and daily-use release gates.
Current editor checks access on open/resume, not continuously while typing; the
reader poll pauses while editing. Unconfirmed buffers still need process-death/
full-storage recovery work. This is not a primary-use or complete sync release.
Details: android/ACCOUNT-EDITOR.md. Older checkpoint statements are historical.


Android 0.2.12 verification complete — 2026-12-05: owner requested next (`>`)
and unlocked the Pixel. Installed the test-only keep-awake APK with adb install -r.
All 12 screen cases passed together in the final confirmation run (34.528s):
AccountWorkScreenTest (8) and OnlineScreenTest (4). This resolves both previously
failing reader/navigation checks, including visible/tappable note selection,
privacy recheck and preserving recovery/sign-out navigation. An earlier proof
case transiently lost its Compose hierarchy; it passed alone (5.484s), and then
passed in the clean 12-case run. No screen cases were waived. The keep-awake flag
exists only in test activity windows; no persistent device settings were changed.

Together with the existing 28 passing SQLCipher/storage/recovery cases from the
40-case run, all 40 selected native cases now have passing results across suites.
This was NOT one clean 40-case run. Storage/recovery source has not changed since
those 28 checks. The sign-in UI now explicitly clears focus and hides the keyboard
on submission. Lazy-list checks scroll to offscreen content rather than assuming
it is already composed. Reader checks require the note title to be displayed,
not merely present in the semantics tree. These fixes retain all original
privacy/recovery/preservation assertions. Exact earlier failures are below.

Normal GNotes MainActivity reopened after verification. Package manager confirms
0.2.12-conflict-review/versionCode 15. App data was preserved throughout install -r;
installed app SHA-256 remains
c332206f581ec202f472b3892938a0cda437cb3afda71f120b69dc1de2e69659.
Host evidence remains 136 passing regular JVM cases (137 total, one opt-in skipped),
both APK builds, zero-error lint, 16-KiB alignment and whitespace checks. Existing
actual Kotlin/Go/TLS integration passed in 12.72s for unchanged protocol/storage
source. Synthetic fixtures only; no production note writes or recovery proofs.

The recovery/conflict checkpoint is verified; next is native account editor and
synchronization integration, preserving the existing epoch/frozen-operation/
generation/recovery safeguards. Broader process-kill/reboot/storage/app-lock and
daily-use release gates remain open. Current 0.2.11–0.2.12 changes are uncommitted;
production stays verified rc.26; Forgejo awaits its dedicated SSH key. SSH alias
is KG. Earlier pending/locked-device statements below are historical.


Android 0.2.12 installed; final reader checks pending — 2026-12-05:
owner requested next (`>`), authorizing the pending Pixel switch/install/checks.
Installed app and test APKs with adb install -r, preserving data. Initial app SHA
97c9e78a573fd7e2ffb927ecf4dd6888dc5814f3830eb124d4b5411878e96753.
The 40-case run completed in 191.886s with 7 screen failures; all 28 non-screen
checks passed, including three new real SQLCipher conflict-preservation tests.
Those verify both choices preserve full original draft/tags/remote/base/frozen
operation/upload hold across reopen; full staging quota blocks resolution; a
changed remote version is rejected before creating a recovery file.

Fixed screen-test assumptions about offscreen lazy items: use list scroll-to-node
for comparison, retained recovery text/actions/results and paging status. Reader
checks now require the title to be displayed/tappable and explicitly wait for a
privacy response. The updated 12-screen run passed all 8 AccountWorkScreenTest
cases, including both new conflict screens, plus 2 OnlineScreenTest cases.
Two OnlineScreenTest cases still fail: nativeReaderRechecksPrivacyAndSignOutReturnsToSignIn
and pendingWorkDisclosureRecoveryNavigationAndPreservingSignOut. They have not
been waived or declared passing. A sign-in keyboard/layout hypothesis led to a
small UI fix: clear focus and hide the IME on sign-in submission. That fix remains
installed, but did not by itself make those two checks pass.

An isolated diagnostic attempt subsequently lost all Compose hierarchies. Host
ADB then confirmed mKeyguardShowing=true. Asked the owner to unlock the Pixel and
leave it free for a short run. Awaiting that action; no attempt to bypass its lock.
Both screen fixtures now use an explicit ComponentActivity rule with the test-only
FLAG_KEEP_SCREEN_ON, avoiding persistent device-setting changes. This test APK
builds/lints successfully but is NOT installed/run yet. No production keep-awake
behavior was added. Next: unlock, install the final test APK, rerun the 12 screen
checks and diagnose any remaining reader layout/navigation failure. Existing
28 storage/recovery passes remain valid for unchanged storage code; do not claim
all 40 pass until the remaining reader checks actually pass.

Final installed app candidate 0.2.12-conflict-review/versionCode 15 SHA-256:
c332206f581ec202f472b3892938a0cda437cb3afda71f120b69dc1de2e69659.
Host checks remain 136 passing regular JVM cases (137 total, one opt-in skipped),
zero-error lint, both APK builds, 16-KiB zip alignment and whitespace checks.
Kotlin/Go/TLS integration passed earlier in 12.72s with unchanged protocol/storage
source. Current work is uncommitted; production remains rc.26; Forgejo key pending.
Owner confirmed SSH alias is KG, replacing KAG; use ssh KG. Earlier statements
about no installation/no native checks are historical.


Android conflict-review candidate — 2026-12-05: owner requested next (`>`).
Implemented 0.2.12-conflict-review/versionCode 15. Account recovery offers Review
confirmed conflicts for current-dataset partitions needing attention. The bounded
ID-only list (up to 100) excludes uncertain requests. Opening a comparison verifies
current account/epoch/access before showing selectable Phone draft, Website version
and Previously synced version, including tags and bounded Markdown previews.

Keep phone version / Keep website version require a separate confirmation and a
12-character recovery passphrase entered twice. The service snapshots only the
selected original draft, base/remote state, frozen operation and upload hold in
one SQLCipher transaction. It encrypts/verifies that archive using existing fresh
pre/post-encryption access checks and retains it under Retained recovery files
before either decision. Existing 20-file/64-MiB quotas fail without eviction or
resolution. The dialog explains that this retained file is on-device only and
that an external account backup can be saved before choosing.

The shared uploader mutex serializes review/preservation/resolution. After storage,
identity, visibility, remote version/content and local generation/state are checked
again before replacing the definitively rejected operation. Keeping phone text
creates a new revision-checked operation for later sync; keeping website text
removes the rejected request while preserving its encrypted recovery evidence.
Neither starts an upload. Stale/forged comparisons, newer local typing, changed
website/privacy/dataset state and failed preservation cannot apply a stale choice.
Background/account changes/close clear bodies, confirmation and owned passphrases;
partial failures may retain a file and require fresh review. Earlier datasets
remain quarantined. No account editor or worker was enabled.

Validation: 136 regular JVM tests pass (137 total, one opt-in integration skipped),
including six new preservation/race guards and four conflict ViewModel checks.
Expanded actual Kotlin/Go/TLS integration passed (12.72s), including preservation
of a conflicted draft, tags/remote base and original operation before Use local.
Both APKs compile; lint has zero errors; 16-KiB native zip alignment and whitespace
checks pass. Added two narrow/large-text native screen checks and three real
SQLCipher preservation/reopen/full-quota/stale-review checks. They compile but
have NOT run. A nullable Back callback compile error was corrected before the
passing builds; no host test failures remain.
Candidate app SHA-256:
97c9e78a573fd7e2ffb927ecf4dd6888dc5814f3830eb124d4b5411878e96753.

Pixel preflight shows getOutMoreApp active again. Asked the owner whether to switch
for installation/instrumentation; awaiting that answer. The owner's separate
"I closed a lot now" message was explicitly retracted ("ignore message"); do not
treat it as device permission. No 0.2.12 install or device mutations this step.
Installed GNotes remains verified 0.2.11. All current Android work is uncommitted;
production stays rc.26; Forgejo key remains pending. Next: install -r and run the
40 selected native checks when the shared Pixel is free, then connect account
editing/synchronization to this tested store/controller and lifecycle. Preserve
old epochs and keep local recovery copies separate from account work.
Earlier checkpoint statements below are historical.


Android 0.2.11 installed and verified — 2026-12-05: owner requested next (`>`),
authorizing the pending switch from the shared Pixel's getOutMoreApp session.
Installed GNotes app and synthetic-test APKs using adb install -r, keeping data.
Package manager confirms 0.2.11-access-check/versionCode 14. All 35 selected Pixel
checks passed in one direct instrumentation run (155.28s): AccountWorkScreenTest
(6), OnlineScreenTest (4), RecoveryStagingTest (7), AccountRecoveryStorageTest (4),
AccountWorkTest (4), AccountUploaderStorageTest (4), RecoveryRestoreTest (2),
EncryptedNotebookTest (2), EncryptedSessionTest (1) and OnlineCacheTest (1).
New checks cover narrow/large-text current-access paging without proof/picker
and encrypted reopen with restricted status, preserved local text/frozen request,
unchanged sign-in hold and no new operation for a clean draft. Fixtures are
synthetic; no production notes or recovery proofs were submitted. Normal GNotes
MainActivity reopened after checks. App SHA-256 remains
2361bc3e8374c90bb47a9d4b835ff24101646bfab00ac46311bb64a68c96caa6.
Existing host evidence: 126 passing regular JVM tests, actual Kotlin/Go/TLS
integration (15.55s), both APK builds, zero-error lint and 16 KiB zip alignment.
This completes the 0.2.11 device checkpoint, not the remaining daily-use gates.
Current changes remain uncommitted; production remains verified rc.26. Next:
explicit conflict review/choices with generation/current-access checks, frozen
uncertain-operation protection and preservation before replacing local work,
then account editor integration. Earlier waiting-device statements below are
historical. Separate getOutMoreApp source/data was not changed.


Android current-access candidate — 2026-12-05: owner requested next (`>`)
after verified rc.26 deployment. Implemented 0.2.11-access-check/versionCode 14.
Recovery now offers Check current access for current-dataset account drafts and
Check next drafts for continuation. It reads at most 100 drafts per action,
including clean/paused drafts with no queued operation, using ordered ID queries
and the uploader's process-wide mutex. Fresh account/epoch verification surrounds
each read. Restored epochs quarantine older work, including a mismatch between
session and note response. Private/deleted/unowned/Trash/read-only/conflict
observations persist without exposing draft text in the screen. Dirty text,
frozen operation UUID/payload, acknowledgment generations and upload retry/sign-in
holds remain intact. Missing new drafts without a server base remain unchanged;
a read cannot turn an uncertain write into a definitively rejected operation.
No uploads, conflict decisions, automatic replay or account editor were enabled.
Partial failed/interrupted status checks are safely repeatable; background/account
changes cancel and suppress late UI results. Clean readable drafts may refresh.

Validation: 126 regular JVM tests pass (127 total, one opt-in integration skipped),
including 10 reconciliation and three ViewModel regressions. Expanded actual
Kotlin/Go/TLS integration passed in 15.55s, covering an uncertain conflict read
before upload settlement and private/deleted/unowned access with original local
text/operations preserved. Both APKs compile; lint has zero errors; 16 KiB native
zip alignment and git diff --check pass. Added native narrow/large-text paging
and encrypted reopen/preservation tests; these compile but have NOT run yet.
Initial host commands needed the existing Java 17 and Makefile SQLite TLS build
flags. A new synthetic concurrency fixture initially lacked upload capability;
corrected the fixture and the complete final suite passes.
Candidate app SHA-256:
2361bc3e8374c90bb47a9d4b835ff24101646bfab00ac46311bb64a68c96caa6.

No Pixel install or instrumentation this step. Host ADB sees the connected Pixel,
but getOutMoreApp is currently active. Asked the owner whether it is free to
switch; awaiting that answer. Preserve its other testing session and installed
GNotes data. GNotes 0.2.10 remains installed until adb install -r is authorized
for this shared-device window. Initial sandbox ADB did not see the host device;
the host check corrected that observation. No getOutMoreApp changes were made.
Current changes are uncommitted; production remains verified rc.26 and Forgejo
still awaits its dedicated key. Next: install/check 0.2.11 when Pixel is free,
then connect explicit conflict review/choices with generation, current-access,
uncertain-delivery and recovery-preservation guards before account editing.
Earlier checkpoints below are historical.


rc.26 deployed — 2026-12-05: owner requested commit (`gc`) and deployment (`^`).
Commit 1246209 saves the tested Android 0.2.6–0.2.10 recovery flows and guarded
server recovery authorization. Published main and annotated v0.8.0-rc.26 to GitHub;
official Ubuntu release workflow 47491966328 passed all tests/race/vet and
operations/restore/encryption rehearsals. Downloaded official archive, verified
SHA256SUMS, package VERSION, archive paths and all 31 source browser assets.
Archive SHA-256: 86bf9a54b1fc1d83ec37ad42dcea2f989195ea240dba4a06c9b17a382e87a5cb.
Binary SHA-256: 87d267d874f1c534d9e8989748a49b4740b20cac9f288d30222df8c38ddfea88.
Deployed with the standard encrypted-backup Podman updater through current SSH
alias KG (formerly KAG). Validated encrypted pre-update backup:
gnotes-pre-v0.8.0-rc.26-20261205T074900Z.db. Live database and backup both pass
integrity/schema verification. App, backup-control service and local backup timer
are active; internal health passes. Runtime key remains mode 0600 in private
noswap tmpfs, host swap disabled. Previous image retained as
localhost/gnotes:rollback-v0.8.0-rc.26. Final audit passed: running and host storage binaries match the official release;
all 31 running/public assets match source, public health passes, and recovery
route returns the expected 405/Allow POST. Authenticated capability/proof behavior
is covered by the matching tested binary; no real-account proof was submitted.
Forgejo rejected its dedicated key; owner was asked to load FRG-GIT. Mirror push
is pending; GitHub release/deployment succeeded independently. No production
account credentials, recovery proofs or note writes were used for verification.
Earlier unpublished/undeployed statements below are historical checkpoints.

Android 0.2.10 installed/verified; server release rehearsed locally — 2026-12-05:
owner requested next (`>`), authorizing the pending Pixel switch/install/checks,
then requested next again during verification. Installed app/test APKs with
adb install -r, preserving data. Pixel was connected/unlocked; package manager
confirms 0.2.10-recovery-proof-ui/versionCode 13. Direct instrumentation passed
all 33 checks in one run, 151.308s: AccountWorkScreenTest (5), OnlineScreenTest (4),
RecoveryStagingTest (7), and prior encrypted recovery/work/uploader/notebook/
session/cache cases (17). New checks verify explicit proof submission, password
eye/background field clearing, fresh bound proof for retain/review/copy and
unchanged encrypted originals/provenance. These use only synthetic fixtures;
no production note writes or proof submissions were made. Normal MainActivity
reopened after tests. Installed app SHA-256 remains:
b82515e04544688cf3c2c4c5deaeb69efb5c426a64b44f26ba34e77290864a97.
Host validation remains 113 passing regular JVM tests, expanded real Kotlin/Go/TLS
integration (12.13s), both builds, zero-error lint, alignment and whitespace checks.
Broader daily-use/app-lock/lifecycle/landscape/full-picker gates remain open.

Continued with local server release preparation, without publishing or deploying.
make test-operations passed: 25 Python tests, ShellCheck, backup/replication/update/
restore integrations, real-server restore rehearsal and encrypted migration/login/
edit/backup/restore/wrong-key/restart rehearsal. Existing full Go/race/vet checks
remain valid for unchanged production Go source. Built a workstation-only release
preview using the CI package layout and build flags under
/tmp/gnotes-recovery-release-preview, provisional label v0.8.0-recovery-local.
All 31 packaged public files match current source; all 51 archive files match the
packaging directory. Archive SHA256SUMS verified by construction/read-back.
Archive: gnotes_v0.8.0-recovery-local_linux_amd64.tar.gz
SHA-256: 1f8f962ca05d5527cb44f14ff2636337c6a76d13f631e838baafb0750837939e
Binary SHA-256: a1c1aadc6ee80de730437d03c4f72b43787a533c1cd780656442e4f36293e524
SOURCE.json records package hashes/base commit/dirty state; SMOKE.json records
successful loopback health, SQLCipher startup/integrity, local_recovery capability,
request-bound authorization and unchanged synthetic note. Smoke fixtures use fresh
private temporary keys/databases, separate from the archive. Harness was adjusted
for the existing plain-text health response and required first username rick;
no product fix was needed. Local smoke server shut down after verification.

This workstation archive is a packaging rehearsal, not an official release or
production deployment asset. Official version is not selected/published; use a
clean commit, annotated tag and the standard Ubuntu CI build for production.
No commit/tag/push, remote staging or deployment was performed. Production remains
last verified rc.25; its server lacks the new endpoint/capability. The installed
app therefore keeps restricted recovery capability-gated despite the successful
synthetic device and real Go/TLS tests. Separate getOutMoreApp code is untouched.

Next: commit/review the accumulated tested changes, then publish/deploy server
support through the established release workflow when requested. Preserve the
validated encrypted pre-update backup and audit live capability/assets/binary/
health after rollout. Afterwards finish operational reconciliation/conflict
choices and account-editor integration without enabling unsafe replay or silently
assigning local notes. Older candidate/device-coordination handoffs below are
historical. Details: OPERATIONS.md, ROADMAP.md and android/RECOVERY-AUTHORIZATION.md.


Connected recovery-proof UI candidate — 2026-12-05: owner requested next (`>`).
Implemented/built 0.2.10-recovery-proof-ui/versionCode 13. Current-draft export and
retained-file retain/verify/review/copy now issue content-free proof challenges
only for owned private/deleted records and only when the server advertises
local_recovery. Unsupported servers show an upgrade message without collecting
credentials. The separate explicit dialog asks for backup passphrase, account
password, fresh MFA/recovery code and configured privacy code; account-password
eye defaults hidden. Inputs are not saved to activity state, are cleared before
submission, and owned arrays clear on every result/cancellation. Backgrounding or
account changes remove proof/review state. Rejected proofs require fresh explicit
input; no credential retry runs automatically.

Every retry reauthenticates and recomputes the exact context. Archive actions bind
ciphertext SHA-256; export binds a deterministic, UUID-sorted binary draft snapshot
with GNOTESAW-SNAPSHOT-V1/NUL domain prefix. Changed file/snapshot/epoch/action or
restricted-note set cannot reuse a challenge. Export retains pre/post-KDF checks,
consuming the single-use MFA proof only in the final check before output. Selected
copy binds its note ID and reviewed generation and requests authority only for
that draft. No bearer grant is cached, original queue/epochs remain untouched,
and unknown/transferred ownership or >100 restricted records remains denied.
Normal readable-note recovery remains available on older servers.

Validation passed: 113 regular JVM tests (114 total, one opt-in integration
skipped), both APKs, zero-error lint, 16 KiB alignment and whitespace checks.
Expanded actual Kotlin/Go/TLS integration passed in 12.13s: controller challenge,
proof-authorized private/deleted archive review, separately authorized selected
private-draft copy, and unchanged normal private/deleted reads, plus earlier
security/download/uploader cases. Production Go server logic is unchanged from
the prior fully passing make check; only its synthetic integration fixture adds
fresh proof codes. New native dialog and encrypted-storage proof cases COMPILE
but have NOT RUN. Initial host run exposed loss of the existing pre-KDF export
check while deferring MFA; restored both access checks with proof consumption only
at the final one, and all regressions then passed.
Candidate APK SHA-256:
b82515e04544688cf3c2c4c5deaeb69efb5c426a64b44f26ba34e77290864a97.

DEVICE COORDINATION PENDING: Pixel is connected/unlocked but foreground activity
is app.getoutmore/.ActivitiesActivity. Asked asynchronously whether switching to
GNotes and installing/testing 0.2.10 is okay; no answer yet. No install or phone
app switch was performed. Installed GNotes remains verified 0.2.8/versionCode 11,
with its prior 30 distinct device checks. Resume on confirmed availability:
install app/test APKs via adb install -r, then directly instrument
AccountWorkScreenTest (5), OnlineScreenTest (4), RecoveryStagingTest (7) and prior
account recovery/work/uploader/local backup/notebook/session/cache tests (17),
for 33 distinct selected device checks. Keep data; never uninstall/clear it or use
Gradle connected tests. Reopen normal MainActivity after verification and record
results/hash. The new proof dialog's 320dp/1.3x text/keyboard behavior is not yet
physically validated.

Server endpoint/capability is still local source only, absent from verified
production rc.25. The capability gate prevents real-account restricted recovery
until a separate server release. No deployment, production account writes, commit,
tag or push. Changes remain uncommitted. After device verification, release server
support when requested and finish operational reconciliation/conflict choices
before native account editing/upload workers. Specs and boundaries:
android/RECOVERY-AUTHORIZATION.md, android/ACCOUNT-RECOVERY.md and ROADMAP.md.


Local recovery authorization foundation — 2026-12-05: owner requested next (`>`).
Implemented local server POST /api/mobile/v1/recovery/check and optional
local_recovery capability, plus Android 0.2.9-recovery-auth-foundation/versionCode
12 internal API. The request binds current account/epoch, explicit local action,
artifact SHA-256 and 1–100 note UUIDs. Requires current authenticated session/CSRF,
fresh account password, enabled MFA and configured privacy code. Confirms current
registry ownership of readable/private notes or owned deletion tombstones;
transferred/unowned/unknown UUIDs remain uniformly denied. It returns only bound
context/authorized=true, no note text or bearer token. Normal privacy/read states,
notes/versions/events and operations are unchanged. Only security proof/limit
state can change. Parsing is strict/16 KiB bounded; proof budget is persistent
12 attempts/15 minutes. Bcrypt runs outside the transaction; final transaction
rechecks session/account/epoch/password/privacy revision/ownership and atomically
consumes MFA/reset budget. Failure rolls back MFA consumption.

Android LocalRecoveryCheck/Proof and MobileApi.authorizeLocalRecovery serialize
identity verification and POST under the credential monitor, gate on capability,
validate every echoed context field, clear owned arrays/body bytes and never retry
credentials, including CSRF or lost-response cases. Current recovery controller/UI
is deliberately unchanged; this is not a reusable permission object, account-write
capability, privacy unlock or automatic note recreation. Unknown ownership after
a server restore remains blocked rather than assumed from archive metadata.

Validation passed: 103 regular JVM tests (104 total, one opt-in integration skipped),
plaintext/SQLCipher Go endpoint cases, full make check (all Go tests, race checks
and vet), isolated actual Kotlin/Go/TLS integration in 10.01s, both APKs,
zero-error Android lint, native 16 KiB alignment and whitespace checks. Race
server suite passed in 294.603s. Initial sandboxed make check failed only because
the existing Unix-socket test could not bind; approved host-side rerun passed.
First expanded integration fixture inserted MFA recovery codes before their
foreign-key factor and failed setup; corrected fixture ordering, then integration
passed private+deleted recovery, privacy denial, one-time MFA, denied-batch proof
preservation, unchanged normal privacy/deletion reads and previous client cases.
Candidate app APK SHA-256:
8aa2c84e6f71ba1d9bb7a8b4eece6259bec36900d724f24ba810fbf7bd0c595a.

Candidate is built, NOT installed or device-tested. The Pixel remains on verified
0.2.8/versionCode 11 with its 30 distinct passing device checks and original APK
hash f6447fe55396d2186656bff45dbc8b152d711a7de42383e3ee0230a153d0a6f1.
No production endpoint/capability, account writes, deployment, tag, commit or push.
Web baseline remains last verified rc.25. Changes remain uncommitted.

Next: wire deliberate proof entry and immediate matching recovery action into
current/retained draft flows, retaining provenance and generation/content guards
and clearing proof/review state on backgrounding/account changes. Release the
server endpoint/capability before enabling this against production; it is absent
on rc.25. Complete operational reconciliation/conflict choices before native
account editing/upload workers, and continue the website-inspired Pixel UX.
Specification and rollout boundary: android/RECOVERY-AUTHORIZATION.md.


Android 0.2.8 screen verification complete — 2026-12-05: owner unlocked Pixel
and replied `.`. Confirmed showing=false/inputRestricted=false and installed
0.2.8-staged-recovery/versionCode 11. Direct AccountWorkScreenTest (3) and
OnlineScreenTest (4) initially ran in 20.926s: six passed; the recovery-copy flow
reached the correct success message but its test used assertTextContains with the
default exact-match behavior against shorter text. Corrected that test assertion
to substring=true, rebuilt the test APK and lint, installed the test APK only with
adb install -r, and reran that single case successfully in 3.226s. No product-code
change or app APK replacement was needed; all seven distinct screen checks now
pass. Coverage includes 320dp/1.3x text, passphrase confirmation/clearing,
background secret dismissal, verified file counts, explicit retained-draft review
and local-copy confirmation, native sign-in/MFA/privacy, foreground updates and
preserving sign-out/recovery navigation.

Together with the preceding 23 storage checks (95.155s), all 30 distinct selected
Pixel checks pass on the installed 0.2.8 source/build. Host validation remains
98 passing regular JVM tests plus separate Kotlin/Go/TLS integration, both APKs,
zero-error lint, native 16 KiB alignment and whitespace checks. App APK SHA-256 is
unchanged: f6447fe55396d2186656bff45dbc8b152d711a7de42383e3ee0230a153d0a6f1.
Normal dev.rickd.gnotes.MainActivity reopened after testing. App data was preserved;
all test notes/databases/accounts are synthetic and no production account writes
were made. Separate getOutMoreApp project is unchanged.

The selected 0.2.8 device-verification gate is complete. Broader landscape,
interactive system-picker, process-kill/reboot/full-storage, app-lock and full
accessibility/daily-use gates remain; synthetic screen tests do not claim owner
confirmation that remembered sign-in survives reopening. Online editing/upload
workers remain disabled. Next: operational account-work reconciliation and an
authorized unavailable/deleted-note recovery path, then native account-editor/
sync/conflict integration and continued website-inspired Pixel usability work.
Source/docs remain uncommitted; no tag, remote push or server deployment. Older
pending-unlock/candidate handoffs below are historical.


Android 0.2.8 installed; storage verified, screen checks pending — 2026-12-05:
owner requested next (`>`), authorizing the pending Pixel verification. Installed
0.2.8-staged-recovery/versionCode 11 and test APK via adb install -r, preserving
app data. Package manager confirms versionCode 11/versionName 0.2.8-staged-recovery.
App APK SHA-256 remains
f6447fe55396d2186656bff45dbc8b152d711a7de42383e3ee0230a153d0a6f1.

Direct instrumentation passed all 23 synthetic storage checks in 95.155s:
RecoveryStagingTest (6), AccountRecoveryStorageTest (4), AccountWorkTest (4),
AccountUploaderStorageTest (3), RecoveryRestoreTest (2), EncryptedNotebookTest (2),
EncryptedSessionTest (1) and OnlineCacheTest (1). This verifies preserving account
v2→v3 and notebook v1→v2 migrations, prior account v1 migration chain, encrypted
retention/reopen and original-file preservation, fresh privacy/account gates,
idempotent recovery copies preserving later edits, provenance/chunk write rollback,
quotas, >2 MiB multi-chunk file reopen and missing-chunk rejection, plus prior
notebook/backup/session/cache/uploader behavior. All databases/files are synthetic;
no production account writes. Existing host validation remains 98 passing regular
JVM tests, isolated Kotlin/Go/TLS integration, both APK builds, zero-error lint,
16 KiB alignment and whitespace checks. No source changes or new host reruns
were needed for this verification.

STILL REQUIRED: Pixel is locked (showing=true/inputRestricted=true). Asked owner
to unlock/leave it awake and reply `.`; awaiting that action. Do not run the seven
native screen tests until unlocked: directly instrument AccountWorkScreenTest
(3) and OnlineScreenTest (4), then reopen normal MainActivity and record results.
The normal app has not been reopened after this storage run. The new screen tests
compile but prior 0.2.7 screen results do not validate 0.2.8. Device-use coordination
from the older handoff was superseded by the owner's next-step request; the current
remaining input is unlocking the Pixel. Separate getOutMoreApp work is unchanged.

Changes remain uncommitted; no tag, push or server deployment. Complete the pending
screen checks before marking 0.2.8 device verification complete, then continue the
operational reconciliation/authorized unavailable-note recovery and account-editor
sequence in ROADMAP.md. Keep website-inspired Pixel usability work alongside it.


Android staged recovery candidate — 2026-12-05: owner requested next (`>`).
Implemented 0.2.8-staged-recovery/versionCode 11, built but NOT installed. Added
explicit file retention, passphrase-authorized retained draft review, Keep retained
file and separately confirmed Save local recovery copy. Original encrypted bytes,
account drafts, epochs and immutable operations are retained; no upload/replay,
reactivation, automatic merge or account editing is enabled. Local copies contain
title and complete Markdown; account tags remain in the retained file, disclosed
before confirmation. Review text/selections/dialogs clear on backgrounding/account
change. Each review/copy rechecks original-account/current privacy access; private,
unavailable/deleted server-derived notes still block recovery pending a separate
authorized path.

Account-work schema 2→3 adds immutable staged-file metadata and 64 KiB ciphertext
chunks, atomically committed to SQLCipher with count/length/digest checks and
20-file/64 MiB quotas without eviction. Chunking avoids Android CursorWindow's
large-row limit. Only explicit authorized retention can create the account-work
store when absent. Notebook schema 1→2 adds recovery-copy provenance committed
atomically with the local note. Retrying a committed copy returns its prior ID
without overwriting later edits. Notebook recovery uses its existing repository
so list observation remains connected. Original local backup format is unchanged.
Retained-file counts now participate in preserving sign-out disclosure.

Host validation passed: 98 regular JVM tests (99 total, opt-in integration skipped),
separate real Kotlin/Go/TLS integration (8.23s), both APK builds, zero-error lint,
16 KiB native alignment and whitespace checks. Candidate app APK SHA-256:
f6447fe55396d2186656bff45dbc8b152d711a7de42383e3ee0230a153d0a6f1.
New instrumentation tests COMPILE but have NOT RUN: encrypted stage/reopen,
copy/retry preserving later edits, wrong-account/privacy denial, v2→v3 account-work
and v1→v2 notebook migrations, copy-provenance rollback, quotas, multi-chunk archive
above 2 MiB with partial-insert rollback/missing-chunk rejection, and native
review/copy confirmation with narrow layout/larger text. Prior 0.2.7 device results
do not validate this candidate. Current installed GNotes remains 0.2.7/versionCode
10 with data preserved. No new install, push, commit, tag or server deployment;
no production account writes.

DEVICE COORDINATION PENDING: adb reports Pixel foreground activity
app.getoutmore/.MainActivity. Owner's other AI is developing getOutMoreApp, a
separate project. Asked asynchronously whether the Pixel can switch to GNotes for
tests; no answer yet. Do not interrupt the other app or assume elapsed time is
approval. Resume when the owner confirms device availability: install final app
and test APKs via adb install -r (never clear/uninstall), directly run
RecoveryStagingTest, AccountWorkScreenTest, OnlineScreenTest and the existing
recovery/account-work/uploader/notebook/session/cache regressions. Record exact
results/hash; do not use Gradle connected tests that may uninstall the preview.
After staging passes, continue operational reconciliation and authorized
unavailable/deleted-note recovery, then native account editing and integrated sync
release gates. Complete website-inspired Pixel usability alongside editing.
Details: android/ACCOUNT-RECOVERY.md and ROADMAP.md.


Android recovery UI and account lifecycle — 2026-12-05: owner requested next (`>`).
Implemented and installed 0.2.7-recovery-ui/versionCode 10 with adb install -r,
preserving app data. Online reader now has bottom Refresh/Recovery/Sign out
controls and shares the website's paper/ink/green theme with the local notebook.
Recovery screen lists original-account draft partitions, exports encrypted backups
with passphrase confirmation, and verifies account archives (including older
epochs on a fresh installation), displaying counts only. Verification does not
import notes, replay operations or replace live drafts. File selection survives
its expected activity pause; backgrounding clears secret dialogs/results and
cancels recovery without stale success. Retained account access is shared across
activity recreation, without retaining an Activity context.

Verified reader startup checks existing work only; it never creates account-work.db
when absent. A fresh server epoch quarantines older partitions. Sign-out rechecks
pending work, discloses unknown counts, offers Recovery/Stay signed in/Sign out and
keep drafts, and persists account-scoped sign-in upload holds before credential
and disposable-cache cleanup. All durable drafts/operations are preserved.
No production uploader or account editor is enabled. Account authorization loss
cannot publish downloaded notes after lifecycle verification fails.

Validation: 92 regular JVM tests passed (93 total, one opt-in integration skipped),
both APK builds, zero-error lint, native 16 KiB alignment and whitespace checks.
Separate real Kotlin/Go/TLS integration passed. Twenty-three distinct synthetic
Pixel checks passed across direct runs: the initial 23-test run had 22 passes and
one new UI-test scrolling assumption failure; corrected the test to scroll the
LazyColumn to its offscreen verification card. Final installed build then passed
all ten recovery UI/reader/lifecycle/storage checks in 36.204s, including the
corrected case. Earlier passing checks include local backup/key/session/cache and
uploader persistence. Narrow 320dp layout and 1.3x text checks pass. These do not
claim landscape, full interactive system-picker, process-kill/reboot/full-storage
or complete accessibility validation. Installed app APK SHA-256:
eac374073667c3c253a9e9b5c9aa6ee62b9fc452bd77466919c428f828930fb1.
Changes remain uncommitted; no new tag, push or server deployment. No production
account writes. Web baseline remains last verified v0.8.0-rc.25.

Next: persistent recovery staging and explicit reconciliation/copy choices,
including authorized unavailable/deleted-note recovery, then the native account
editor and integrated sync/conflict/lifecycle gates. Continue website-inspired
note-list/editor/navigation usability work on the Pixel 6a before daily use.
Remembered-sign-in owner confirmation is still pending. Details:
android/ACCOUNT-RECOVERY.md and ROADMAP.md.
Owner clarified the other AI is developing getOutMoreApp, not GNotes. Code work
is separate; coordinate Pixel installs/tests if the projects share that device.


Android account recovery foundation — 2026-12-05: owner requested continuation
(`>`) after confirming the website as the Android visual/workflow reference,
adapted to the Pixel 6a. Implemented and installed internal
0.2.6-account-recovery/versionCode 9 using adb install -r, preserving app data.
Added a transactional, bounded single-account/epoch SQLCipher recovery snapshot,
a separate passphrase-encrypted GNOTESAW archive preserving base/local/remote
versions and generations, frozen operation identities/payloads, partition state
and retry/auth controls, plus explicit export and authorized in-memory opening.
No active-outbox restore/replay is performed. Fresh original-account and per-note
privacy checks gate access; authorization runs again after encryption before
writing. API recovery/uploader identity+read now shares the credential monitor.
Private/deleted/unavailable server-derived notes block the entire action without
skipping or discarding work. Originally local creates have a narrow structured-404
exception. Same-account old-epoch recovery retains quarantine and never activates
or edits a partition. File success requires closed-stream exact bounded encrypted
read-back; cancellation/failure clears owned passphrase arrays.

Validation: 80 regular JVM tests passed (81 total, one opt-in integration skipped),
including 15 account-recovery cases and a new concurrent account/read regression.
Separate real Kotlin/Go/TLS integration passed authorized export/open and private
note rejection without recovery server writes, plus previous auth/MFA/download/
uploader/conflict cases. Both APKs build; lint zero errors; native 16 KiB alignment
and whitespace checks pass. Fifteen direct Pixel checks passed in 37.362s,
including two new independent-archive/SQLCipher/provider/quarantine recovery tests
and existing local backup, key/session/cache and uploader tests. Normal
MainActivity reopened afterward. Installed app APK SHA-256:
0189fc010efc348f0fc631b6f6def06a0141ff0101c47021c1f7569ed68bc597.
No production account writes or server deployment. Changes remain uncommitted;
no new tag or remote push. Web baseline remains last verified v0.8.0-rc.25.

Next: wire deliberate account recovery/export and pending-work/sign-out disclosure
UI, persistent recovery staging and explicit epoch/restricted/unavailable-note
reconciliation, then verified account lifecycle/editor integration. Follow the
website's terminology, colors, note presentation and workflows with Pixel 6a
navigation, touch, keyboard and Back behavior; usability work belongs before
primary daily use. Current UI has not changed and online notes remain read-only;
normal reader startup still does not open account-work.db. Broader lifecycle,
process-kill/reboot/full-storage and app-lock gates remain. Remembered-sign-in
owner confirmation is still pending. Details: android/ACCOUNT-RECOVERY.md,
android/OUTBOX-FOUNDATION.md and ROADMAP.md. Older sign-off below is historical.


Session saved at owner sign-off — 2026-12-01: owner requested “save progress &
future progress. bye!” Saving both Android foundation stages as a local Git
checkpoint and stopping. Installed Android 0.2.5-uploader-foundation/versionCode 8
APK SHA-256 c56b3c2054c66a9c7fd886d3c1500f06a1b1213ff3be5a48d781fb7c19160c10.
Local notebook/recovery and read-only online reader still work as their prior
previews; durable account drafts, serialized uploader, retry/auth controls and
conflict-decision methods are tested internals, not enabled account editing.
Validation: 64 regular JVM tests plus separate real Kotlin/Go/TLS integration,
eleven distinct Pixel storage checks and a final three-check device rerun, both
APKs, zero-error lint, native alignment and whitespace checks passed. App data
was preserved and normal MainActivity reopened. No production account writes
were made by the new internals. No new remote push, tag or server deployment is
requested at this sign-off. Web production remains verified v0.8.0-rc.25; GitHub
and Forgejo are synchronized through the earlier deployment-doc commit 4772213,
with this new Android checkpoint local until explicitly pushed.

Resume from ROADMAP.md's Android sequence and android/OUTBOX-FOUNDATION.md:
1. Add deliberate encrypted account-draft recovery/export, preserving account,
   epoch, base/local/remote versions and frozen operations. Local notebook Backup
   does not cover account-work.db. Gate restricted recovery by fresh same-account
   authorization and privacy access; retain quarantined epochs until reconciliation.
2. Wire verified account/session lifecycle, pending-work disclosure and sign-out
   preservation/export, then the native account editor and explicit conflict/
   restricted/epoch recovery interface. Keep local-only notes unassigned.
3. Exercise integrated offline create/edit/restart, interrupted/lost responses,
   concurrent website edits, private/read-only/trash/deletion transitions, auth and
   restored-server epochs before enabling daily-use account writes. Finish process
   kill/reboot/full-storage/migration and app-lock gates with synthetic data.
4. Expand note actions, tags/pin/Favorites/Archive/Trash, sharing and quick capture;
   rich editing/dictionary/Vim/attachments/reminders require later separate scope.
Owner confirmation that remembered sign-in survives reopening remains pending;
real sign-in itself was confirmed. Stop at sign-off and await the next request.


Android serialized uploader/recovery methods — 2026-12-01: owner requested next
(`>`). Built/installed internal 0.2.5-uploader-foundation (versionCode 8). Added
bounded serialized runs under a process-wide mutex, verified account/epoch and
capability gating, persisted network/408/429/5xx retry deadlines/backoff/Retry-After,
auth/access pause and explicit same-account resume, one identical-request CSRF
retry, disk-ack/cancellation replay safety, post-receipt visibility revalidation,
content-free recovery counts, sign-out pause without deleting drafts, fresh
base/local/remote conflict review and generation/version-guarded Use local/remote
methods. Definite conflicts replace rejected operations only through an explicit
choice; new local choices receive new UUIDs/current bases. Pending uncertain
receipts are settled before replacement. Paused notes do not starve eligible work.
MobileApi credential changes and write identity+POST now share a monitor to prevent
account-cookie races; JVM concurrency regression passed. Observation guards now
respect the maximum of acknowledged/observed versions. Schema 2 adds persisted
upload controls with an explicit encrypted 1-to-2 migration retaining v1 work.
64 regular JVM tests pass (one opt-in integration skipped), both APKs build, lint
zero errors and native alignment pass. Real Kotlin/Go/TLS integration passed
controller lost-response/backoff/recreation, idempotent ACK and explicit conflict
resolution plus previous API/MFA/download coverage, using only synthetic data.
All eleven direct Pixel storage checks passed in 12.254s; final three
migration/controller checks passed again on the final installed build in 4.941s.
Normal MainActivity reopened successfully. Status/code-pair regression confirms
an uncertain 503 cannot be treated as a definitive conflict or replace its UUID. Installed via adb install -r,
preserving notes and remembered sign-in. Final app SHA-256:
c56b3c2054c66a9c7fd886d3c1500f06a1b1213ff3be5a48d781fb7c19160c10.
Normal UI still reads online notes only: no account editor/worker invokes these
internals, and normal reader startup does not create/open account-work.db.
Next: encrypted account-draft recovery/export, lifecycle wiring and editing/
conflict/epoch/restricted-recovery UI before enabling account writes. Explicit
pending-work disclosure/export is required before any intentional discard.
Process-kill/reboot/full-storage and broader lifecycle gates remain open.
Details: android/OUTBOX-FOUNDATION.md. No production writes, server deployment,
commit, tag or remote push for this Android slice. Web remains verified rc.25.


Android account draft/outbox foundation — 2026-12-01: owner requested next (`>`)
after completed rc.25 deployment. Implemented internal 0.2.4-sync-foundation
(versionCode 7): independent account-work.db Room/SQLCipher v1 schema, existing
Keystore-wrapped device secret with account-work/WAL/SHM missing-envelope guard,
FULL synchronous/preserving-corruption/backup exclusions, origin/account/epoch
partitions, atomic draft+immutable operation writes, generation-aware receipts,
atomic next-generation queueing and retained conflict/privacy/deletion/lock drafts.
Epoch activation quarantines older partitions and rejects automatic reactivation.
Kotlin create/edit submission verifies fresh identity/epoch/capabilities/CSRF,
2 MiB bounded operation requests, matching exact-version receipts and structured
errors. Normal UI/worker does not invoke writes or open this work database;
existing reader remains read-only and local notebook notes remain unassigned.
50 regular JVM tests pass (one opt-in integration skipped), both APKs build,
lint zero errors and native alignment pass. Actual Kotlin/Go/TLS integration
passed synthetic create/edit, deliberately lost commit response/replay, no duplicate
create, stale-edit conflict, immutable-ID rejection, historical receipt replay
and reauthentication, plus existing login/MFA/download/privacy coverage.
Installed app/test APKs via adb install -r, preserving data. App SHA-256:
90b4016a3afdc1bcb68263c7c355ab3166e59a0cb691dfcb61f198cf020491f4.
All eight direct Pixel storage tests passed in 7.731s (four new account-work tests,
two existing local/key tests, encrypted session and online cache). Initial test
assertion type corrected before successful rerun. Normal MainActivity reopened.
Details/gates: android/OUTBOX-FOUNDATION.md.
Next implementation: verified account lifecycle and serialized uploader with
error/backoff/recovery, encrypted account-draft export/sign-out disclosure and
explicit conflict/epoch/restricted recovery before enabling account editing UI.
No production notes/writes, server deployment, tag, remote push or commit for this
slice. Live web remains verified rc.25; both mirrors synchronized through 4772213.


Web rc.25 deployed — 2026-12-01: release workflow 46625266050 passed all checks,
including Go/race/vet, operations tests and restore/encryption rehearsals. Release
archive SHA256SUMS verified; all 31 packaged browser files match tested source.
Standard updater created/validated encrypted pre-update backup
/home/rick/apps/gnotes/backups/gnotes-pre-v0.8.0-rc.25-20261201T103058Z.db,
then reported rc.25 running and healthy. Post-deploy audit verifies running and
installed storage binary SHA-256
6e27c62fccfaf92ae0da9a5c5b9ea992a82e600c0227f43788ce84391a7346b0,
all 31 running browser assets, live encrypted database and pre-update backup
integrity/schema; app/control/local-backup timer active and internal health passed.
All 31 public browser assets match tested source; public health passed.
GitHub/Forgejo main and rc.24/rc.25 tags synchronized at release commit 6328157;
saving/pushing final deployment documentation to both mirrors. Prior rc.24 production audit also completed:
all 29 assets and binary match its package, prior encrypted pre-update backup
verified, database healthy, RAM key present/swap inactive. Owner loaded KG-OSK
and FRG-GIT keys. Android 0.2.3 remains installed/tested; remembered-sign-in owner
confirmation remains pending. Web password-eye work is deployed and verified;
Android password-eye and session work is installed/device-tested.


Web rc.25 release started — 2026-12-01: owner loaded deployment SSH key (`.`).
KAG app/control/local-backup timer active, public-key authentication restored,
RAM key present, swap inactive, local health passed. Running binary/page match
staged rc.24 exactly (binary 1cd1a1146daf200f731a6d1f0ae02bbf61ea89614b33464f239800b60af3417e).
Preparing rc.25 from tested source checkpoint f28c74f; full make check and focused
password/recovery/MFA browser checks passed. rc.25 tag was absent on GitHub.
Forgejo authentication still rejects its separate key: mirror synchronization
remains pending and does not have evidence of completion. Release CI, encrypted
pre-update backup and post-deploy asset/health audit remain required gates.


Web password-eye release preparation — 2026-12-01: owner requested next (`>`)
after Android checks. Preparing the established web release/deployment workflow;
latest GitHub published release is v0.8.0-rc.24, candidate next is rc.25. Existing
web PasswordChangeBrowser (320/1024, MFA off/on), RecoveryBrowser and MFABrowser
passed; inline/new JavaScript syntax and diff checks pass. Full make check passed, including all Go tests, server/storage race checks and
go vet. Saving the tested Android/session and web/password-eye source as a local
Git checkpoint; release publication/deployment waits for production SSH access. Production SSH audit could NOT run:
KAG public-key authentication rejected both sandbox and host-side BatchMode
connections, and ssh-add -l confirms no identities loaded. Requested owner load
KG-OSK into SSH agent asynchronously. No server update, new tag/release or remote
push yet. Do not mark prior rc.24 production/mirror audit complete without access.


Android password-eye verification complete — 2026-12-01: owner unlocked Pixel
(`.`). Direct OnlineScreenTest rerun passed all three tests in 10.557s, including
rendered password reveal/hide, remasking/secret clearing after submission, native
privacy/sign-out behavior and foreground reader updates. Normal MainActivity
reopened successfully afterward. Installed 0.2.3 APK/data unchanged. Owner's real
sign-in was confirmed earlier; owner confirmation of restored online access after
force-stop/reopen is still pending. Web password-eye changes are browser-tested
locally but not deployed; no commit/push/tag or server deployment this turn.


Password visibility controls — 2026-12-01: owner confirmed real Android sign-in
(“im in”) and requested password eye controls on Android and the website.
Implemented/installed 0.2.3-online-preview (versionCode 6), preserving data and
saved sign-in. Password eye has accessible Show/Hide labels, defaults hidden,
resets after submit and uses nonpersistent Compose state. Fixed stale sign-in
helper text to describe remembered sessions. Web helper adds independent 44px
eye controls to account-password fields across sign-in/registration, recovery,
password changes, MFA and account-password prompts; preserves input/selection,
remasks on submit/reset/dialog close/auth-mode changes/backgrounding, without
storing credentials. New web assets are included in normal release packaging.
Web changes are local, NOT deployed. PasswordChangeBrowser passed 320/1024 widths
with/without MFA, including reveal/hide/default/mode/submit/selection/layout checks;
RecoveryBrowser and MFABrowser passed. JavaScript syntax/whitespace checks passed.
Android 41 regular JVM tests, both APK builds, zero-error lint and native alignment
passed. App APK SHA-256:
58582dd6470cc891980cd56b989168ce3ef1f42699c39971d9a91077d75d0d88.
First native rerun passed two existing screens but exposed a test assumption:
Compose retains Password semantics even when visual text is revealed. Corrected
test to inspect rendered layout text; test APK rebuilt/installed. Rerun could not
exercise UI because Pixel locked (keyguard showing/input restricted). Requested
unlock asynchronously; final corrected screen checks remain PENDING. Force-stopped
and reopened real app after owner sign-in; user confirmation that View online
notes opens without reauthentication remains pending (asked asynchronously).
Next: unlock Pixel, rerun direct OnlineScreenTest, reopen normal app, owner checks
remembered sign-in. No commit/push/tag or server deployment for this change.


Android 0.2.2 installed/device checks — 2026-12-01: owner requested next (`>`);
Pixel connected and unlocked. Verified final app APK SHA-256
39b4e0ba746d9cee73e6a781ed9da2a9a801ee94b3612642390c926eb9704fd6,
installed app/test APKs using adb install -r, preserving installed data. Direct
instrumentation completed in 25.001s: nine checks passed, one opt-in live HTTPS
probe skipped. Explicit credential-free production TLS probe then passed in
0.617s (expected structured 401); ten device checks passed across the two runs.
New real-Keystore test passed encryption/reopen, plaintext absence, tamper
rejection, missing-key handling and rejection of old ciphertext after logout/key
invalidation. Existing notebook/recovery/cache and three native screen checks
also passed. Reopened normal MainActivity successfully. No real credentials or
private notes were inspected. Next: owner signs in on the phone and replies `.`,
then force-stop/reopen to verify remembered sign-in and fresh notes, followed by
owner sign-out/reopen confirmation. Account editing/outbox/conflict recovery
remains the next implementation milestone after this usability check. No commit,
push, tag or server deployment. Prior rc.24 production/mirror handoff remains open.


Android encrypted session persistence — 2026-12-01 (built, NOT installed): owner
requested continuation (`>`). Implemented 0.2.2-online-preview/versionCode 5:
expiring cookie plus verified stable account UUID encrypted with a separate
Android Keystore AES-256-GCM key in atomic no-backup storage, fixed-origin AAD,
seven-day maximum lifetime and no password/MFA/CSRF persistence. Startup verifies
identity with the server and takes a fresh snapshot before showing notes; offline
restart keeps the encrypted credential for explicit Retry saved sign-in while
hiding cached content. Expired/revoked/mismatched sessions are discarded. Sign-out
invalidates the separate credential key/removes its envelope before network logout;
cleanup failures are explicit. Notebook keys/schema/backup format unchanged.
41 regular JVM tests pass (one opt-in integration skipped), both APK builds,
zero-error lint and native alignment checks pass. Final app APK SHA-256:
39b4e0ba746d9cee73e6a781ed9da2a9a801ee94b3612642390c926eb9704fd6. Real Kotlin/Go/TLS integration passes remembered-session
client recreation/revalidation plus existing MFA, downloads, incremental updates,
privacy and logout. Added compiled real-Keystore tamper/key-loss/logout regression;
NOT run because ADB reports no connected device. Requested Pixel reconnect/unlock
asynchronously. Installed phone remains 0.2.1; previous device checks do not prove
0.2.2. Next: connect/unlock, install app/test APKs with adb install -r, direct
instrumentation, then owner sign-in/force-stop/reopen/sign-out verification.
No production deployment, push, tag or commit. Prior rc.24 production/mirror
handoff remains unresolved below. Usage and checks: android/ONLINE-PREVIEW.md.


Session saved at owner sign-off (`;`) — 2026-11-29: Android preview 0.2.1 is installed and reopened on Pixel 6a/Android 17. Native local editing/search, encrypted storage, portable encrypted backup/restore, existing-account sign-in/MFA, read-only online notes and foreground incremental updates/newest-first dates are implemented. Owner confirmed backup/restore and real online/latest-note access. Validation: 35 regular JVM tests plus isolated real Kotlin/Go/TLS integration, nine passing phone checks across direct runs (six storage/recovery/cache/HTTPS + three native screens), APK/test builds, zero-error lint and alignment checks. Test-only Espresso pinned to 3.7.0 for Android 17. Current app APK SHA-256 `8b60cc198a64a741797d0de15cf8441521b43279804c161a20ea6f35eb36cea6`. Saving the Android source/docs and integration fixture as a local Git checkpoint; no remote push/tag or server deployment requested at sign-off. Resume with owner feedback on installed 0.2.1 ordering/automatic refresh, then encrypted persistent sessions and safe account writes/outbox/conflict recovery. Sessions remain memory-only; online editing/two-way sync, broader reboot/full-disk/recovery gates and app locking remain open. Prior rc.24 production audit/Forgejo mirror handoff is still documented below and must not be silently treated as complete. Stop at sign-off; wait for the owner's next request.

Android 0.2.1 installed/phone checks complete — 2026-11-29: owner reconnected/unlocked Pixel (`.`). Verified versionCode 4 APK hash `8b60cc198a64a741797d0de15cf8441521b43279804c161a20ea6f35eb36cea6`, installed app/test APK with `adb install -r`, preserving notebooks. Six storage/key/recovery/cache/platform-HTTPS checks passed. The two initially pending screen tests failed before app exercise because transitive Espresso 3.5.0 reflected removed `InputManager.getInstance`; official Android Test notes identify the fix in 3.7.0, now pinned as an androidTest-only dependency. Added a third native regression for actual resumed-screen automatic edit/privacy updates. Rebuilt test APK and lint (zero errors); all three screen tests passed in 9.587s. Nine device checks passed across the direct runs. App APK hash unchanged by test-only dependency adjustment. Reopened normal MainActivity successfully after testing. Ordering/dates, 15-second foreground incremental updates, resume refresh and last-check/stale indicators are installed; owner can sign in again (session remains memory-only). Local notes/backups and production data untouched. Updated `android/REFRESH-REVIEW.md` and `android/ONLINE-PREVIEW.md`. Next: owner confirms updated ordering/automatic refresh; then persistent encrypted session usability and remaining offline/account-write/conflict milestones. Previous production-release/mirror handoff remains below.

Android reader ordering/updates — 2026-11-29: owner initially thought the latest note was from November 8, then confirmed the latest notes were present and requested continuation (`>`). Used debug skill; confirmed alphabetical list ordering and sign-in/manual-only refresh in 0.2.0. Built `0.2.1-online-preview` (versionCode 4): Active default, newest creation date first with pinned notes first; Archive/Trash use their own dates; visible note dates and last-check/update-failure indicators; simplified Sign in label (loading is automatic). The resumed reader checks incremental changes every 15 seconds and immediately on return; hidden/backgrounded readers stop scheduling, without automatically retrying credentials. Keeps open notes updated, purges observed privacy/deletion content and version guards immediately even on disk-write failure, retains tombstones against older duplicates, and advances the memory-only cursor only after each successful cache commit. Transient failures keep an explicitly stale committed copy, with automatic backoff/Retry-After; unsafe auth/epoch/protocol baselines are hidden. Local editable notes, backup format and DB schemas unchanged. All 35 regular JVM tests passed (one opt-in integration skipped normally), debug/test APKs built, lint zero errors (dependency notices), alignment/whitespace checks passed. Actual Kotlin API separately passed isolated real Go/TLS integration extended to later edits, new notes, privacy and deletion via incremental changes. APK SHA-256 `8b60cc198a64a741797d0de15cf8441521b43279804c161a20ea6f35eb36cea6`. Review `android/REFRESH-REVIEW.md`; updated usage `android/ONLINE-PREVIEW.md`. NOT INSTALLED: ADB repeatedly shows no device; requested reconnect/unlock asynchronously and awaited while finishing checks. The phone still has 0.2.0; its six physical-device checks are earlier results, not 0.2.1 validation. Next: reconnect Pixel, install with `adb install -r` (keep data), run direct instrumentation including the two pending Compose screen tests on an unlocked device, and confirm newest-first/live updates. Owner's real login/latest-data confirmation is now established. No production note/key access or server deployment occurred; prior release/mirror handoff remains below.

Android online reader — 2026-11-29: owner confirmed interactive backup/restore worked, then requested the next step. Built/installed `0.2.0-online-preview` (versionCode 3): existing-account HTTPS login with TOTP/recovery codes, mobile identity verification, complete snapshot plus boundary change catch-up, separate encrypted account/epoch-scoped clean cache and native read-only online notes/search/Active/Archive/Trash views. Online access starts with “View online notes →” from the local list; opening a note rechecks current server access. Local editable notes/UUIDs/schema/recovery remain separate and are never uploaded. Private records purge body/tags/hidden titles; incomplete downloads are hidden and never promoted; logout clears online cache only. Fixed production origin/platform TLS, no redirects, bounded traffic, no automatic login retries. Credentials/cookie are in memory only; process restart requires sign-in again. Shared device-key first creation is process-wide synchronized, with missing-key guards for both databases. All 28 regular JVM tests passed; the actual Kotlin client separately passed isolated real Go/TLS/MFA/recovery-code/pagination/privacy/deletion/catch-up/account/logout integration. Six direct Pixel 6a/Android 17 tests passed, including encrypted cache scope/transaction rollback and a credential-free platform-TLS live API probe returning structured 401. Debug/test APK builds, lint (zero errors), Go vet, native alignment and whitespace checks passed. Updated via `adb install -r` and direct instrumentation, keeping installed app/data. APK SHA-256 `57253534e3020f320eb0c8c1a9bb2eda48f9a612b3f7499157e1bfeb89bd50b1`. Review: `android/ONLINE-REVIEW.md`; usage/limits: `android/ONLINE-PREVIEW.md`. Two Compose sign-in/reader tests are compiled but pending: phone was locked, unlock was requested asynchronously, then ADB showed no device connected. Owner real sign-in/reading confirmation is pending; enter credentials on the phone only. Next: reconnect/unlock for native UI tests and owner reader feedback, then persistent encrypted session usability and client outbox/uploads/conflict recovery. No production note/key access or server deployment occurred; only a Go opt-in integration test was added outside Android. Prior production-release handoff remains below.

Android portable recovery — 2026-11-29: owner confirmed the first preview works and requested the next step. Implemented/installed `0.1.1-local-preview` (versionCode 2) with Backup/Restore on the list. Backups use an independent passphrase (12+ characters), fixed PBKDF2-HMAC-SHA256/600000, AES-256-GCM with authenticated header and random salt/nonce; no device/server key dependency. Export snapshots committed notes, writes only ciphertext through the system-selected document, and acknowledges success only after matching read-back. Whole-file authentication/strict bounded parsing precede restore; fresh-UUID copies insert in one Room transaction, preserving existing notes. Repeating restore adds copies. No database migration or network permission added. Shared independently generated Python/Unicode fixtures pass on JVM and phone. All 17 JVM tests, debug/test APK builds, lint (zero errors), APK alignment, and four direct Pixel 6a/Android 17 instrumentation tests passed. Device tests also verify forced insert rollback and actual content-resolver file round-trip; temporary synthetic external document removed. Updated with `adb install -r`, preserving app data; direct instrumentation kept app installed. APK SHA-256: `5ea1fccfdd4ec1de3b4f25e9c2d99ec23a282d925b3606a2673b6e794ac8fbae`. Review recorded in `android/RECOVERY-REVIEW.md`; portable format in `android/RECOVERY-FORMAT.md`; user steps in `android/LOCAL-PREVIEW.md`. Interactive picker/passphrase flow, force-stop/reboot/full-disk/corruption scenarios, and recovery from an unopenable installation still need checks. Next: finish interactive recovery verification, then sign-in/MFA and initial downloads against an isolated development server, followed by client sync/conflict recovery. Existing production deployment handoff remains below; no production change for this slice.

Android installed/device verification — 2026-11-29: installed GNotes Preview on the owner's Pixel 6a (Android 17/API 37). Both physical-device instrumentation tests passed, covering encrypted persistence/reopen, FULL synchronous configuration, wrong-key rejection, stale-generation refusal, wrapped-key stability, and missing-envelope preservation. The Gradle connected-test runner removed its temporary installation afterward; reinstalled the preview and launched it successfully, confirming the empty local notebook through GNotes-only UI inspection. Updated testing instructions to use direct ADB instrumentation for future runs so installed preview data is preserved rather than removed by the connected runner. The phone subsequently entered Dozing with keyguard showing/input restricted, blocking the remaining sample editor/force-stop/reopen check. No sample note was created through UI. Next: owner unlocks phone; finish editor/keyboard and force-stop checks. Reboot, full-disk/corruption scenarios, recovery export, and client sign-in/sync remain pending. Production unchanged.

Android local notebook — 2026-11-29 (local preview, not installed): scaffolded `android/` as a native Kotlin/Compose Gradle app, application ID `dev.rickd.gnotes.preview`. It creates, searches, and edits local Markdown notes with an ordered/conflated save writer, generation checks, commit-based save status, navigation that waits for saves, and failure retry/copy without discarding the draft. Room/SQLCipher uses an independent random device key wrapped by Android Keystore, no-backup/transfer exclusions, in-memory temporary content, one WAL connection with an open-time FULL synchronous setting check, and a corruption callback that preserves files. Key/open failures never reset the database. Screenshots/recent-task previews are protected. Fixed the root binary ignore pattern so Android package directories named `gnotes` are tracked. Debug APK, six JVM save/failure/order tests, lint (zero errors; dependency update notices), and instrumentation APK compilation pass. Native APK alignment and debug signature checks pass. No phone/emulator was available: Android encryption/reopen/key-loss instrumentation, UI/keyboard, force-stop/reboot, full-disk, and recovery export remain unverified/unimplemented as described in `android/LOCAL-PREVIEW.md`. There is no sign-in, networking, server outbox, or account sync in this build. Use synthetic notes until device durability and independent encrypted recovery are validated. Next: connect a test device, run instrumentation and screen/lifecycle checks, then implement deliberate encrypted export before account integration. No production changes were made for this Android slice.

Release handoff carried forward: rc.24 updater previously reported running/healthy with an encrypted pre-update backup; its final post-deploy audit/documentation and Forgejo mirror synchronization were not completed in the saved progress entry below. Do not infer those checks from Android build results.

Release preparation — 2026-11-29: owner requested deployment (`^?`). Backend review completed with no blocker found; review recorded in `android/RELEASE-REVIEW.md`. KAG is healthy on rc.23 (installed/staged binary SHA-256 `9869c91367adfcad18827369e80b9526dd6b5554cec9e1d6481ab26eb66a333f`), RAM key is present, swap is inactive, app/backup-control/local-backup timer active. Preparing rc.24 from the locally tested backend milestone; release CI and verified encrypted pre-update backup must pass before switching the live image. Android app remains unbuilt. Deployment is not yet complete.

Local Android restore handling — 2026-11-29 (not deployed): added `db prepare-restore` for offline staged candidates and integrated it into both root/systemd and Podman restore scripts before service interruption. Preparation verifies/checkpoints the main file, renews the sync epoch and receipt key, and clears stale snapshots/receipts while preserving account/note IDs, text, versions, events and reservations. Old tokens/uploads fail with epoch_mismatch. Verification/reboots/updates preserve epoch; rollback retains the exact prior saved dataset. Manual replacement-host recovery must prepare its staged copy too. The isolated encrypted recovery-test now exercises metadata renewal on its disposable copy. Guides document that Android must retain its entire old local database/outbox for explicit recovery, including acknowledged edits newer than a backup. The initial backend milestone is implemented locally; next is backend review and Android project/local editor work. No production changes, deployment, commits or real-key access occurred.

Validation: `make check` and `make test-operations` passed, including full Go/race/vet, ShellCheck, backup/Wasabi/update/restore integration, and real-server plaintext/encrypted restore rehearsals. New SQLite/SQLCipher tests restore an older backup, publish only checkpointed main bytes, reject old cursors and both committed/pending operations, preserve source/identity/text/version data, rotate receipt keys, retain signing keys for explicit epoch errors, accept new writes and preserve epoch/receipts across restart. Failure/cancellation rollback, live aliases/symlinks, wrong/missing keys and legacy startup are covered. Script tests caught/fixed sqlite3 display-mode dependence in root restore detection; unexpected metadata output now fails closed. Missing/failing preparation tools leave current service/data untouched. The encrypted real-server rehearsal verifies old HTTP token/upload rejection plus a fresh upload after actual scripted restore. All fixtures/services/keys were temporary/generated; the owner's key was not read.

Local Android uploads — 2026-11-29 (not deployed): added create/edit operations with persistent keyed-digest receipts. New note/edit writes, material events and receipts commit atomically; retrying a lost response returns the original content-free acknowledgement without duplication or reapplying edits. Receipt lookup precedes current lock/trash/deletion checks. Authentication/CSRF precede costly rendering, and mutations revalidate session, epoch, ownership and full sync version in the commit transaction. Browser text revisions advance too. Strict decoding rejects duplicate/unknown/null fields, malformed versions/UUIDs, invalid UTF-8 and unpaired surrogate escapes; exact text and raw tag order determine immutable payload identity, while stored tags use existing normalization. Epoch-specific receipt keys are separate from download-token keys. Capabilities now include create/edit. Next: restore-epoch handling and isolated recovery checks; Android scaffolding remains pending. Production and the owner's real database key were untouched.

Validation: `make check` passed outside the sandbox after an existing Unix-socket test was denied inside it (full Go suite, server/storage race tests and vet). SQLite/SQLCipher operation tests cover dropped post-commit responses, canonical replay, changed-payload refusal, browser/metadata conflicts, Archive/no-op edits, locks/trash/ownership, deletion/restart/new-session replay, account cascades, injected before/after-receipt failures and rollback, SQL release before output, two-connection concurrent delivery/one winning edit, strict validation, large versions, content-free storage and upload-to-download integration. A separate passing golden digest test, calculated independently with Python hmac/struct, freezes v1 receipt compatibility. Deployment remains inappropriate until restore handling is complete.

Local Android downloads — 2026-11-29 (not deployed): added CSRF-protected snapshot creation, fixed-reference snapshot pages, and account-scoped incremental changes. HMAC-SHA-256 tokens bind account, epoch, kind, position and expiry using a persistent random signing key. Snapshots last 24 hours; cursors last 30 days and renew on polling. Pages resolve current ownership/privacy, retain removal records, and are bounded to 100 records/8 MiB encoded JSON. The earlier 4 MiB limit was raised because valid imported notes can expand sixfold during escaping. Snapshot manifests contain references only; one current manifest per account is atomically replaced. Request bodies are decoded before SQL acquisition, and metadata commits before response output. Capabilities now advertise read/snapshot/changes only. Next: durable upload operations and retry receipts, then restore-epoch handling. The backend remains incomplete; production is unchanged and the Android project is not scaffolded yet.

Validation: `make check` passed (full Go tests, server/storage race tests and vet). SQLite and SQLCipher download suites cover 205-note manifests/all collections, catch-up and privacy changes between pages, removed/moved members, replay redaction, 105-event pagination, tampered/scoped/expired tokens, strict POST/CSRF/body limits, replacement rollback, manifest gaps, restart/signing-key persistence, account cleanup and actual encoded-byte bounds. An additional targeted race test passed on both databases when privacy redaction changes page byte boundaries: old continuations and replay cover all members, with catch-up purging previously downloaded text. JSON examples, document links and whitespace checks passed. Upload and full disaster-recovery guarantees remain unimplemented, so deployment is not yet appropriate.

Local Android read API — 2026-11-29 (not deployed): added authenticated `GET /api/mobile/v1/session` and `GET /api/mobile/v1/notes/{UUID}?epoch=...`. Session reports stable identity, epoch, CSRF and only the implemented `read` capability. Note responses use separate readable/private/deleted types, preserve collection state and UTC dates, and carry versions as strings. Authentication, account status and current note access use one read snapshot; the connection is released before HTTP output. Unknown/unowned notes share identical 404 JSON; backend failures/cancellation do not clear cookies or report a false logout. Missing privacy state or inconsistent registry data fails closed. Unsupported mobile routes return structured errors instead of web assets. Next: snapshots/change downloads, including resolving the encoded-byte page limit for maximum-size escaped notes (contract acceptance D10). Receipts, restore handling and the Android app remain unfinished. Production is unchanged.

Validation: `make check` passed (full Go tests, server/storage race tests and vet). New registered-route tests run against plaintext SQLite and SQLCipher, covering auth expiry/revocation/deactivation/deletion, account separation, all collections, private title/body/tag redaction and unlock, tombstones, ownership changes, UTC dates, large version precision, routing/input/epoch validation, backend failures, cancellation, and database release before response output. Contract examples/links and whitespace checks passed. Snapshot/changes/operations are not yet implemented or advertised.

Local Android sync history — 2026-11-29 (not deployed): note writes now atomically append content-free, account-scoped events and update a persistent UUID/deletion registry. Bulk changes and privacy/read-only/metadata writes are covered by the same triggers; cache/no-op writes are excluded. Permanently deleted note UUIDs cannot be reused, including through replacement SQL or after account deletion. Ownership reassignment notifies both accounts; unowned legacy notes remain absent from account history until claimed. Account deletion removes its events and unlinks the remaining minimal UUID reservations. Migration from the earlier local foundation preserves IDs, versions and epoch. Next: session identity and single-note read endpoints, followed by snapshot/change downloads. Retry receipts, restore handling and the Android project remain unfinished; production remains unchanged.

Validation: `make test`, database race tests and database vet passed. SQLite and SQLCipher tests cover bulk/history/tombstone persistence, ownership/account cascades, identity reuse/replacement refusal, client UUID preservation, migration/restart, and rollback when either the transaction or event insertion fails. The concurrent-write test checks events/reservations through independent pools. This does not yet establish API authorization/redaction or mobile synchronization behavior; no mobile endpoints are exposed.

Local Android foundation — 2026-11-29 (not deployed): owner chose a native Kotlin/Compose Android app in `android/`, with durable offline editing and synchronization as primary requirements. Architecture, mobile sync contract and acceptance plan are recorded there. The first backend slice adds transactional migration of stable account/note UUIDs, a persistent dataset epoch and global sequence, and note sync versions managed by triggers. Material text/metadata/privacy changes advance versions; rendered-cache/bookkeeping/no-op writes do not. Existing browser revisions remain separate. Events, tombstones, endpoints, receipts, restore-epoch rotation and the Android Gradle project remain future work. Next: transactional content-free change events and deletion identities. No production changes or commits made.

Validation: `make test`, race-enabled `go test ./internal/db -count=1`, `go vet ./internal/db`, and whitespace checks passed with the repository CGO/FTS5 flags. New tests cover plaintext/SQLCipher legacy migration and repeated restart, source preservation, material/no-op changes, rollback, immutable/unique identities, counter overflow, an injected migration failure, and concurrent inserts through two independent pools. These checks establish the storage foundation, not the still-unimplemented mobile sync protocol.

Session saved — 2026-11-20: owner confirmed the rc.23 edit modal centering fix works in laptop Firefox, then requested save and bye (`;`). Requested fix and deployment are complete. ChromeDriver dependency is repaired, browser regression checks and release CI passed, and production health/assets were verified. GitHub has the release and handoff commits. Forgejo synchronization remains pending because SSH port 2222 timed out; no further implementation or deployment is pending. Older session entries below are historical.

Deployed — 2026-11-20: **v0.8.0-rc.23 is live and healthy** at https://gnotes.rickd.dev. Source `1f6b5ac` fixes the note editor shifting right when reduced motion is enabled by retaining both horizontal and vertical centering. Local Chromium editor-width/footer checks passed at 320/560/600/1023/1024/1920/2560 px with reduced motion enabled and disabled. Replaced the workstation's outdated simdutf-git package with repository simdutf 9.2.2-1 to repair ChromeDriver's missing libsimdutf.so.36 dependency; ChromeDriver starts successfully.

Release CI [44748265963](https://github.com/rickd-uk/gnotes/actions/runs/44748265963) passed all checks. Local/server archive checksums passed, and source/running/public index hashes match (`1099388a9d65c4125ed384c9c58ec92b9ad8d9dad15f92dfaea007a7bea2191d`). Updater verified encrypted pre-update snapshot `/home/rick/apps/gnotes/backups/gnotes-pre-v0.8.0-rc.23-20261120T140805Z.db`, running binary and health. App/control services and daily backup timer are active; public health passed. Existing RAM-only database key and security settings were preserved. GitHub main and annotated rc.23 tag are pushed. Forgejo synchronization was attempted but remains pending: SSH port 2222 timed out, including after VPN disconnection. Owner's laptop Firefox visual confirmation remains pending; the automated layout check used Chromium.

Session saved — 2026-11-10: owner requested save progress and bye (`;`). **v0.8.0-rc.22 is deployed, verified healthy, committed/tagged and synchronized to GitHub and Forgejo.** All requested implementation/deployment is complete; no release or code work is pending. This session delivered the Archive/Favorites opaque/scrollable modal fixes (rc.18/rc.20), Vim Normal-mode Escape save/close (rc.20), account-wide numeric privacy locks with individual/all unlock and password/MFA recovery (rc.21), and compact Profile/short icon buttons/Advanced inside More features/icon-only private-note unlock (rc.22). The owner confirmed the earlier modal and Vim fixes worked. Their final rc.22 visual confirmation remains optional; wait for the next request rather than starting unrelated follow-ups.

The owner indicated completing the KeePassXC TOTP setup instructions. No real account privacy code or MFA configuration was changed by the agent or inspected independently. Note privacy uses one shared 4–12 digit code per account; titles are visible by default unless Hide titles too is selected. Existing read-only protection is independent. Recovery uses the account password plus MFA if enabled. Never roll back below rc.21 while privacy locks are in use. Preserve the existing RAM-only database key/manual-unlock design. Verification evidence and the encrypted rc.22 pre-update snapshot are recorded below. Older local-only/pending entries are historical, not unfinished work.

Deployed — 2026-11-10: **v0.8.0-rc.22 is live and healthy** at https://gnotes.rickd.dev. Source `2aec87a8bbfef702d332f2d90aa213ca76249b77` compacts Profile into two-column security/backup sections, combines note counts, collapses Recovery email editing, shortens buttons with icons and full accessible labels/tooltips, embeds Advanced (source editing and Markdown guide) in More features, and simplifies locked notes to their title plus a styled circular padlock button. Removed redundant Privacy-locked text/plain Unlock note button. Local actual-app checks passed at 320/560/1024/1440 px in light/dark themes; existing privacy, Simple-mode, password, MFA and Profile backup browser workflows passed. Save unsaved text before reloading.

Release CI [42789941554](https://github.com/rickd-uk/gnotes/actions/runs/42789941554) passed all checks, including operational, restore and encryption rehearsals. Downloaded/server archive checksums passed. Build metadata confirms Go 1.26.10, CGO, FTS5 and clean tagged source. Running binary and all 29 browser assets match the package; public index/features.js/features.css/privacy.css/backup-dashboard.js/backup-dashboard.css match source. Public/internal health, database integrity/schema, app/control services and daily backup timer passed. GitHub and Forgejo main and annotated rc.22 tag are pushed.

Encrypted pre-update snapshot `gnotes-pre-v0.8.0-rc.22-20261110T093350Z.db` passed isolated recovery using the existing runtime key for **2 accounts and 158 notes**, including all stored rows, missing/wrong-key rejection, integrity, committed writes and reopening. Source backup and key were unchanged. Running/host database-tool SHA-256: `b1ba818f865efcc3ffc944fc68f562c1c8d4e69d68df3fdd8909ba9766ad225e`. Running image `e1022e85343fd6867dc68f70693b77a3b7543239bd4266a1c63001682547fb0d`; prior privacy-capable rc.21 retained as `localhost/gnotes:rollback-v0.8.0-rc.22`. No account codes, MFA, database-key provisioning or off-server backup schedules were changed by deployment verification. Deployment is complete; preparation/local-only entries below are historical.

Local UI refinements — 2026-11-10 (not deployed): Profile is narrower and shorter, with two-column security cards and backup sections, combined note counts, collapsed Recovery email editing, and short icon buttons with complete accessible labels/tooltips. Advanced and its Markdown source/guide controls now live inside More features, leaving the avatar menu simpler. Locked notes show their title and a styled circular padlock button; removed redundant Privacy-locked text and the plain Unlock note button. Existing code-lock behavior is unchanged. Validation passed: isolated actual-app UI review at 320/560/1024/1440 px in light/dark themes, including expanded recovery email, embedded source/guide interaction, backup dashboard separation, and icon-only unlock; existing Chrome Privacy, Simple-mode, password-change, MFA and Profile backup browser workflows; final backup flow after button wording changes; inline/external JavaScript syntax and diff checks. Profile measured about 508 px tall on desktop and 596 px at 320 px width in the synthetic review. Screenshots: `/tmp/gnotes-compact-profile-check/profile-1024-light.png` and corresponding mobile/dark images (temporary). No production changes; rc.21 remains live. Commit/release/deployment pending.

Deployed — 2026-11-10: **v0.8.0-rc.21 is live and healthy** at https://gnotes.rickd.dev. Source `d5c1319ba73ff219130b5435bac527e31a29eb1a` adds the shared 4–12 digit note privacy code: one-click locking after setup, individual/all-note unlocking, code changes, optional hidden titles and account-password/MFA recovery. Read-only protection remains separate. Setup is available in Profile → Note privacy; no real account code was configured by deployment checks. Save unsaved text before reloading.

Release CI [42752230004](https://github.com/rickd-uk/gnotes/actions/runs/42752230004) passed all checks, including operational, restore and encryption rehearsals. Downloaded/server archive checksums passed. Build metadata confirms Go 1.26.10, CGO, FTS5 and clean tagged source. Running binary and all 29 browser assets match the package; public index/privacy.js/privacy.css match source. Public/internal health, database integrity/schema, app/control services and daily backup timer passed. The live privacy endpoint rejects unauthenticated requests with 401. GitHub and Forgejo source/main and annotated rc.21 tag are pushed.

Encrypted pre-update snapshot `gnotes-pre-v0.8.0-rc.21-20261110T040323Z.db` passed isolated recovery using the existing runtime key for **2 accounts and 158 notes**, including all stored rows, missing/wrong-key rejection, integrity, committed writes and reopening. Source backup and key were unchanged. Running/host database-tool SHA-256: `3d988f6ca47cd267921bbf17d564832841d6f585373fdf0fa205c292e281eb70`. Running image `adcb2a34e8c48bf3cd0d6c06be6962af753bcf19168787091657c65884c71886`; previous rc.20 retained as `localhost/gnotes:rollback-v0.8.0-rc.21`. After privacy locks are used, application rollback must retain privacy enforcement: rc.20 and older do not redact private notes. No database-key provisioning, MFA setup or off-server backup schedule changes were made. Deployment is complete; preparation/local-only entries below are historical.

Local feature — 2026-11-10 (not deployed): Added an account-wide privacy padlock separate from read-only protection. Profile → Note privacy sets a shared 4–12 digit code with account-password verification (plus MFA when enabled). Once configured, any note, including untitled/read-only/archived/Favorites notes, can be privacy-locked in one click without reentering the code. Unlock one note or all notes with the code; changing the code preserves existing locks. Forgot code resets it with the account password plus MFA if enabled, preserving notes and letting the new code unlock them. Titles remain visible by default, with a Hide titles too option. The owner's optional title/recovery questions were unanswered; these defaults remain configurable or use the existing account recovery flow.

Privacy codes are bcrypt hashes in account-owned database settings; notes persist separate privacy flags. Note API serialization redacts locked text/HTML/tags and optional titles, searches omit locked notes, mutation SQL rejects stale edits, plain exports require unlocking selected private notes, and new offline snapshots omit them. Password-verified encrypted personal backups retain all note text. The browser removes cached note/save-state text after locking and clears form secrets on close/account changes. Existing read-only/archive/Favorites state survives unlocking. Validation passed: full Go tests, server/storage race checks, vet, five editor tests, syntax/diff checks; API lifecycle/validation/CSRF/account-isolation/redaction/lockout/recovery/MFA regressions; Firefox privacy and collection flows at 560/1024 px; Chrome 156 privacy flows at 320/560/1024 px with light/dark and Full/Compact/Titles layouts, plus existing collection, Favorites, Simple, incremental-render, editor-width/footer and untitled-note browser regressions. The untitled padlock placement was corrected and verified after the first browser runs. No production changes: rc.20 remains live. The tested privacy feature is prepared for commit; release tagging, publishing and deployment remain pending the owner’s deploy shortcut (`^`).

Deployed — 2026-11-10: **v0.8.0-rc.20 is live and healthy** at https://gnotes.rickd.dev. Source `99e57fc63bcf15f78bf6219fbbd0f4b48d6ead99` combines the Archive opaque-background fix and bounded, scrollable long-note editors/previews in Archive/Favorites with the requested Vim Escape behavior. Escape from Insert/Visual/Replace or a pending command returns to Normal; a fresh Escape from Normal saves and closes existing notes. Held Escape does not close, draft Escape does not finalize, and failed-save text remains recoverable. Non-Vim Escape retains its existing save/close behavior. rc.19 was published after successful CI but was not deployed; rc.20 supersedes it.

Local validation passed: Firefox real-keyboard Vim Escape checks and Archive/Favorites long-note rich/source/preview checks at 560/1024 px; Go tests, server/storage race checks, vet, all five editor tests, JavaScript syntax and diff checks. Release CI [42738008768](https://github.com/rickd-uk/gnotes/actions/runs/42738008768) passed all checks, operational tests, restore and encryption rehearsals. Downloaded/server archive checksums passed. Build metadata confirms Go 1.26.10, CGO, FTS5 and clean tagged source. Running binary and all 27 browser assets match the package; public index/features.css/vim-editor.js match source. Public/internal health, database integrity/schema, app/control services and daily local backup timer passed.

Encrypted pre-update snapshot `gnotes-pre-v0.8.0-rc.20-20261110T015434Z.db` passed isolated recovery with the existing runtime key for **2 accounts and 158 notes**, including all stored rows, missing/wrong-key rejection, integrity, committed writes and reopening. Source backup and key were unchanged. Running/host database-tool SHA-256: `4383ee24b2f84015ad61a611c69d009a2fbee2d873c29d3e7e57810860538b0d`. Running image `ca220cb5b96f0264e98bba29717b53e1ed98fe7192f1b7636ffa937f837eb0ea`; previous rc.18 retained as `localhost/gnotes:rollback-v0.8.0-rc.20`. No key provisioning, account security or off-server backup schedule changes were made. Forgejo synchronization restored after the owner loaded `~/.ssh/FRG-GIT`: main and all tags were pushed, including rc.18/rc.19/rc.20; remote main and rc.19/rc.20 annotated tag objects matched local refs. GitHub and Forgejo are synchronized. Save unsaved text before reloading. All preparation/local-only entries below are historical; deployment is complete.

Local modal fix — 2026-11-10 (not deployed): The user's Archive screenshot revealed that Archive's high-specificity translucent card background overrode the solid editor surface. Appearance-off preferences also removed the modal height limit, allowing long edit/preview content to escape its viewport. Scoped both list-only styles to nonediting cards, including the new card-spacing margin. Expanded the collection browser regression with long notes, light/dark and colored editor surfaces, bounded modal/title/footer positions and scrolling in rich editing, Markdown source and rendered previews in Archive and Favorites. The new background assertion reproduced the original failure at both Firefox widths before the fix; the corrected collection workflow passed at 560/1024 px, including the reported long Favorites editing case. `make check` passed (Go tests, server/storage race checks and vet), and diff checks passed. No new production changes made; rc.18 remains deployed.

Deployed — 2026-11-10: **v0.8.0-rc.18 is live and healthy** at https://gnotes.rickd.dev. Source `2a0fe070252c6d6393149e97692e58e3dfa2319a` adds Archive/archived Favorites editing with archive metadata preserved, Organization folding independent of Appearance, and 12 px same-day card spacing. Release CI [42731613224](https://github.com/rickd-uk/gnotes/actions/runs/42731613224) passed all checks, including operational, restore and encryption rehearsals. Downloaded and server archive checksums passed. Binary metadata confirms Go 1.26.10, CGO, FTS5 and clean tagged source. Running binary and all 27 browser assets match the package; public index/features.js/features.css match the committed source. Public/internal health, database integrity/schema, app/control services and local backup timer passed.

Encrypted pre-update snapshot `gnotes-pre-v0.8.0-rc.18-20261110T011144Z.db` passed isolated recovery with the existing runtime key for **2 accounts and 156 notes**, including all stored rows, missing/wrong-key rejection, integrity, committed writes and reopening. The expected SQLCipher error during wrong-key rejection is part of that successful test. Source backup and key were unchanged. Running/host database-tool SHA-256: `30830b0b093df1e63a57ed8ac4900a8e0ff019da7a0d1e0c8b05966248fd3872`. Running image `457f0e64de664fee0b4c753caf23a10a8bfee2dc8151f5e854e6af45091c2dc8`; previous rc.17 image retained as `localhost/gnotes:rollback-v0.8.0-rc.18`. Existing RAM-only key design and off-server backup scheduling remain unchanged. Deployment is complete. Forgejo push failed with `Permission denied (publickey)` for its separate Git identity; mirror synchronization remains pending until that key is available. Preserve unsaved text before reloading the new page. Older preparation/pending entries below are historical.

Latest shortcut definitions: `gc` commit; `~` model advice; `=` project check; `;` save progress and bye; `>` next step; `>>` what is next; `<` undo the most recent change; `^` deploy; `.` requested action completed and ready to continue; `+?` completed work; `:` current work; `c&t` reminder to commit and tag. Follow later user instructions if these change.


Project check — 2026-11-10: Reviewed the pending Archive/Favorites editing, Organization folding and card-spacing fixes for commit. `make check` passed (Go tests, server/storage race checks and vet), all five editor tests passed, and JavaScript syntax/diff checks passed. Browser validation remains the successful November 9 runs below; it was not rerun today. Deployment remains pending; recorded production version is v0.8.0-rc.17. Current shortcuts: `ckp` checks the project and `dpl` deploys.

Local fixes — 2026-11-09 (not deployed): Archive and archived Favorites now allow editing without changing archive dates/status; locks and revision checks remain in place. The earlier rc.17 fix applied only to search results, explaining the mixed Favorites behavior. Organization now enables note/day folding independently of Appearance, while Simple defaults still hide folding. Same-day cards have a 12 px gap. A new isolated collection browser regression covers organization-only preferences, Archive/Favorites folding, actual clicks to edit, saving/reopening/reloading, locks, metadata preservation and spacing. Validation passed: Firefox 159 collection checks at 560/1024 px; Chrome 156 collection and archived-search checks at 320/1024 px, Simple-mode and incremental-render regressions, existing Favorites layout checks; make check (Go tests, server/storage race checks and vet); all five editor tests; diff checks. Firefox uses a separate temporary headless profile and isolated synthetic data. The installed ChromeDriver lacks libsimdutf.so.36, so a matching temporary driver was downloaded without changing system packages. No production changes made.

Operational follow-up — 2026-11-09: KAG SSH access restored after the owner loaded its key. Public/internal GNotes health passed; RAM-only database key present; daily backup timer active and latest server snapshot dated November 9 at 03:23 JST. Forgejo synchronization restored with the existing dedicated ~/.ssh/FRG-GIT key through KAG, bypassing the direct port-2222 timeout; repository-local core.sshCommand saves that route. Forgejo main at 5a31f91 and all 106 local tags were verified identical. The owner confirmed a KeePassXC backup of recovery files, downloaded a personal key/notes backup, passed browser recovery testing (78 notes unlocked), and successfully imported into a separate “rick 2” account. Imported notes prompted the Archive/Favorites fixes above. Current shortcut is dpl = deploy, replacing dp. Independent password-manager storage location was not inspected.

Session saved — 2026-11-08: user requested “save progress & bye.” **v0.8.0-rc.17 is deployed and healthy**, and a subsequent `dp` check confirmed the running image matches rc.17 with no newer application changes pending. All requested work is complete: stable reading-width adjustment, signed-in password changes, dark-mode settings/ellipsis/Latest contrast, subdued dark Archive action, icon-only width presets, shorter help, a maximum of four quick actions with phone layouts, archived-search editing while keeping archive status/date and lock/revision protection, and favicon.ico compatibility. rc.15 and rc.17 were deployed; rc.16 was published but superseded before deployment. Source commits and annotated release tags are pushed to GitHub. No implementation or deployment remains pending. Wait for the next request.

Recovery handoff: the host reboot cleared the RAM-only key; the user successfully ran the documented unlock command. Workstation commands `gnotes-check`, `gnotes-recover` and `gnotes-backup-key` are installed in `~/.local/bin`; RECOVERY.md and BACKUP-GUIDE.md explain diagnosis, post-reboot unlock, personal backup download/test/import and disaster-recovery requirements. The user reports saving the recovery ZIP containing the original database key and standalone helpers in KeePassXC. The ZIP contains no notes and is not password-protected outside KeePassXC. A separate backup of the KeePassXC database and a current downloaded personal note backup have not been verified. Preserve the existing off-server key/manual-unlock design; do not generate a replacement key or enable unattended provisioning without a new request.

Remaining follow-ups are separate future work: confirm the owner sees the updates after saving text/reloading and retries favicon download in KeePassXC; optional real-phone review of four quick actions and archived editing; restore Forgejo mirror synchronization after the recorded SSH timeout; confirm independent key/password-manager and notes backups; and the previously recorded off-server backup automation/alerts and browser/CI improvements. Do not start these automatically at sign-off. Local daily backups remain active; Wasabi scheduling was not changed. The session's tests, checksums, encrypted backup/recovery evidence and rollback details are recorded below.

Communication preferences: call filesystem containers “directories”; use American spelling (center, color). The user's shell alias `n` opens nvim. Conversation shortcuts include `c` commit, `n`/`>>` next project step, `con` continue, `dp` deploy, `chk prj` check project, `mc` model advice, `spb` save progress and bye, `lgo` start, `.` done, `?` status and `[]` completed work. Follow the latest user-supplied AGENTS instructions; ordinary model advice does not require browsing OpenAI documentation.

Deployed — 2026-11-08: **v0.8.0-rc.17**, source `045a85557e2cedafa5fa73e8203e2fa244d50626`, is live at https://gnotes.rickd.dev. It includes the rc.16 dark Display/font/ellipsis/Latest contrast fixes, icon-only reading/editing width presets and short help, plus the user's added requests: archived search results edit in place without changing archive status/date; Archive has a subdued dark-mode surface; up to four quick actions with a hard four-item cap and phone Titles layout; and a standard favicon.ico for KeePassXC. Choosing a fifth quick action replaces the first. Phone Customize focus waits for its drawer transition. Preserve unsaved text before reloading. rc.16 was published but never deployed; rc.17 supersedes it.

Release CI [42455649278](https://github.com/rickd-uk/gnotes/actions/runs/42455649278) passed tests/race/vet and all operational, restore and encryption rehearsals. Downloaded/server archive checksums passed. Build metadata confirms Go 1.26.10, CGO, FTS5 and clean tagged source. All 27 packaged and running-container assets match the tested source; public index/features.css/favicon.ico match exactly. Public favicon now returns **200 image/vnd.microsoft.icon**; decoded ICO pixels match the original PNG. Running app/host database-tool SHA-256: `1d49848e4ed26c883a6d5d961bd531c9f52de63492bdd92b6b1e94208b172644`; backup-control helper also matches its package. App/control/local-backup-timer services, public/internal health and encrypted database integrity/schema checks passed.

Encrypted mode-0600 pre-update snapshot `gnotes-pre-v0.8.0-rc.17-20261108T064713Z.db` passed isolated recovery using the server's runtime key for **1 account and 76 notes**, including missing/wrong-key rejection, all rows, integrity, committed writes and reopening. The workstation recovery key was separately validated during rc.15 deployment. Runtime key remains mode 0600 in RAM. Running image matches rc.17; `localhost/gnotes:rollback-v0.8.0-rc.17` retains the previous rc.15 image. GitHub main and annotated rc.16/rc.17 tags are pushed. Forgejo mirror remains unsynchronized from the earlier SSH timeout. No real notes/account passwords/MFA, boot provisioning or Wasabi scheduling were changed by verification. Deployment is complete; preparation/local-only entries below are historical.

Final rc.17 local validation — 2026-11-08: `make check` completed successfully (all Go tests, server/storage race checks and vet). The final focused browser run and archive/contrast/icon checks recorded below passed. Preparing the clean commit and annotated rc.17 tag for the authorized deployment; no implementation check remains pending. Release CI, encrypted backup, deployment and live verification still remain.

Follow-up release preparation — 2026-11-08: while the authorized UI deployment was running, the user added archived-search editing (explicitly keep the note archived), a less prominent dark Archive action, favicon compatibility for KeePassXC, and a maximum of four quick actions, and requested commits/tags. **rc.16 was published after CI [42454037777](https://github.com/rickd-uk/gnotes/actions/runs/42454037777) passed, but was not deployed**; its UI fixes will ship together with these additions in **v0.8.0-rc.17**. Production remains rc.15 until rc.17 deployment is verified.

Archived search results now open and save with the original archive timestamp/status; ordinary archive reading outside search retains its existing behavior. The update endpoint supports archived text saves with ownership, lock, recycle-bin and revision checks unchanged. Backend regression failed before the fix and passes afterward, covering archive/metadata preservation, identical retries, stale writes, CSRF, account isolation and locked/deleted rejection. Phone/desktop browser checks cover locked-result rejection, selection versus opening, rich editing/preview/save/reopen and preserved archive date. Dark Archive uses a subdued green surface; the contrast regression includes it. KeePassXC's source checks `/favicon.ico`, which production currently returns 404; added a conventional ICO containing the unchanged 32px PNG and verified decoded pixels match. Quick actions cap at four, retain a four-item saved preference and replace the first when a fifth is chosen; phone Titles view puts four actions on a separate row without shrinking targets. Seven-width layout/editor checks cover the cap, selection/deselection, saved preference and visible usable buttons in Full/Compact/Titles and editing. Customize focus now waits for the phone drawer transition rather than two frames; dark action opacity changes immediately to avoid the previous transition-related contrast-check flake. Final focused browser run passed (16.25 s), including archived editing, contrast, Favorites, incremental rendering and seven-width editor/quick-action checks. Full Go tests passed; race/vet and release/deployment checks are pending. No live notes, passwords or key-provisioning settings have been changed.

Release preparation — 2026-11-08: user authorized deployment (`dp`) of the dark-mode contrast fixes, icon-only width presets and shorter note-action help as **v0.8.0-rc.16**. The focused contrast/Simple-mode/seven-width editor browser checks passed before release. Live preflight confirms healthy rc.15 app/control services, a present runtime database key, active local backup timer and sufficient disk space; GitHub main matches the expected checkpoint and rc.16 is unused. Release CI, archive verification, encrypted pre-update backup, deployment and live validation are pending. This is a UI-only update; account data, password/MFA behavior and key provisioning are unchanged.

Local UI follow-up — 2026-11-08 (not deployed): dark-mode selected Display controls (New note box, Favorites, Link underlines) and font choices use a dark selected surface with readable labels/status text. Note-action ellipsis buttons now have clear dark-mode foreground/background/border colors in both closed/open states and no faded action-container opacity; Latest badges use a dark surface with bright accent text. Quick-action hover also retains a dark surface. Reading/editing width presets are now icon-only, with narrow/medium/full-width symbols, tooltips and accessible labels; current width values and preset behavior remain intact. Note-action help is shortened to “Pick up to 3. More in ⋯.” The reported dark label regression failed before the fix (New note box contrast 1.05:1) and passes afterward. Browser checks enforce at least 4.5:1 text contrast for dark Display labels/statuses, selected fonts/width presets, ellipsis buttons and Latest badges at 320/1024 px, check expanded actions and accessible icons, and preserve light selected colors. Simple/Full mode and all seven editor/width layouts passed too (combined browser run 13.3 s). Diff checks passed. These follow-up changes are uncommitted and not live; production remains v0.8.0-rc.15 until a new deployment is authorized.

Deployed — 2026-11-08: **v0.8.0-rc.15**, source `a2de120ca8aeff632897d1012db395399651858b`, is live at https://gnotes.rickd.dev. Reading-width Controls now stays steady during resizing, and Profile offers signed-in Change password with current-password/MFA proof, atomic session rotation and other-device revocation. The earlier Customize buttons fix is included. Preserve unsaved text before reloading to use the new page. Recovery helpers/guides are in source and the workstation commands remain installed; the manual post-reboot key-provisioning setup and Wasabi scheduling are unchanged.

Release CI [42436215017](https://github.com/rickd-uk/gnotes/actions/runs/42436215017) passed all checks, including restore and encryption rehearsals. Local/server archive checksums passed. Build metadata confirms Go 1.26.10, CGO, FTS5 and clean release source. All 26 packaged and running-container browser assets match local tested source; public index/password.js/backup-dashboard.css match exactly. Running app/host database-tool binary SHA-256 is `ce4deac0d6860e1330c2246308a8b2b4ca10f3545cc1066cee2d8dfecf21d0f3`; the backup-control helper matches its package too. App/control services, public/internal health and encrypted database integrity/schema checks passed. The new password endpoint returns 401 without authentication. No real account password, MFA settings or notes were changed during verification.

Encrypted mode-0600 pre-update snapshot `gnotes-pre-v0.8.0-rc.15-20261108T021126Z.db` passed isolated recovery using the original workstation key for **1 account and 76 notes**, including missing/wrong-key rejection, all rows, integrity, committed writes and reopening. Runtime key remains mode 0600 in RAM. The running image matches rc.15; `localhost/gnotes:rollback-v0.8.0-rc.15` retains the previous Customize-fix image. GitHub main and the release tag are pushed; Forgejo mirror push failed because git.rickd.dev:2222 timed out. Do not treat the mirror as synchronized. Earlier local/preparation entries below are historical; deployment is complete.

Release preparation — 2026-11-08: user authorized deployment (`dp`) of the tested reading-width slider fix and signed-in Change password feature as **v0.8.0-rc.15**, including the earlier Customize buttons correction and recovery helpers/guides. Local tests and browser checks are recorded below. Production preflight confirms healthy app/control services, the existing Customize-fix image, readable volatile key, active local daily backup timer, inactive Wasabi timer and ample disk space. GitHub main still matches the expected remote checkpoint; rc.15 is unused. Release CI, checksum verification, encrypted pre-update backup, deployment and live verification are pending. Preserve unsaved text before reloading the new page. No boot/key-provisioning or off-server scheduling changes are part of this release.

Local password-change feature — 2026-11-08 (not deployed): Profile now has Change password with current/new/confirm fields and a fresh authenticator or unused recovery code when MFA is enabled. The protected POST endpoint applies persistent attempt limits, rechecks session/password inside the transaction, changes only the signed-in account, invalidates pending reset/verification links and unfinished MFA setup, and atomically rotates the current session while revoking other sessions. Enabled MFA, notes and backup/database keys are retained. The modal saves outstanding notes/drafts before rotation and blocks the change if saving fails; passwords/codes are cleared on success/cancel/sign-out and never stored in browser storage. Ambiguous network failures explain checking the new password in another tab. Go tests cover validation/authentication/CSRF/rate limits, account/session isolation, token invalidation, MFA proof/replay, rollback and simultaneous changes. `make check` passed (full Go tests, server/storage race checks, vet). Final password browser checks passed at 320/1024 px with MFA off/on, including draft preservation, failed-save blocking, connection loss, secret clearing, and sign-in using the new password. Related MFA, Profile backup, selection/orientation and seven-width editor/slider browser checks passed. JavaScript syntax, workstation helper tests and diff checks passed. No new live accounts, password changes or deployment were performed; the slider fix also remains local.

Backup instructions — 2026-11-08: added `BACKUP-GUIDE.md` and a downloadable plain-text copy for personal backup download/test/import, server reboot unlock, troubleshooting and server-loss requirements. It distinguishes account password, personal JSON recovery key, encrypted notes backup, and whole-database key; the key ZIP alone contains no notes. User reports extracting the ZIP and storing it in KeePassXC. A separate backup of the KeePassXC database/independent notes backup has not been verified. Recovery ZIP/workstation helper history below remains for context.

Recovery ZIP — 2026-11-08: at the user's request, prepared `gnotes-recovery-2026-11-08.zip` in a private temporary workstation folder for download. Includes the existing database key, READ-ME-FIRST, RECOVERY.md and standalone check/recover/backup helpers; no notes or database are included. ZIP CRC/read-back and byte equality of the packaged key against the original passed. The ZIP is not password-protected; private directory/file permissions are 0700/0600. The user still needs to save it to secure independent storage; a temporary ZIP on this workstation is not a completed external backup. No key material was written into this checkout or printed.

Local changes — 2026-11-08: reading-width slider movement reproduced in an isolated browser: resizing the centered reading area also moved its Controls panel and the slider beneath the pointer. Desktop/tablet Controls now stays at the position captured when opened, with viewport resize reanchoring and bounds checks; the phone drawer retains its existing CSS. Width previews stay live, and width preferences save on the completed change rather than every input event. The regression failed before the fix. Final editor/footer checks passed at 320, 560, 600, 1023, 1024, 1920 and 2560 px, including a native mouse drag and saved-preference verification. Earlier runs intermittently failed the existing phone Customize focus check; standalone baseline/fixed checks and the final seven-width run passed. Slider source changes are not deployed or committed.

Workstation recovery helpers are implemented in `deploy/scripts/gnotes-control` and installed in `~/.local/bin` as `gnotes-check`, `gnotes-recover` and `gnotes-backup-key`. `RECOVERY.md` explains the reboot/key/offline-reader sequence, SSH setup, read-only diagnosis, manual fallback and independent key backup. The check command verified public health, SSH, active service, runtime key and internal health on the live host. Recovery sends the existing private key through SSH stdin only when the site is unavailable and the runtime key is missing; it never generates a replacement. Backup copies use private permissions, read-back comparison, repository rejection and no overwrite of differing keys. Seven unit tests cover key validation, backup protection, recovery conditions and output secrecy; wired into operations tests and release CI. No new external database-key backup has been created: the user was asked for their USB/external-storage destination, and that path remains pending. The original workstation key remains private (0600). Do not mark the key-backup task complete until a separate copy is made and verified.

Live recovery — 2026-11-08: the host rebooted at 01:33:19 JST, clearing `/run/gnotes/keys/database.key`; `gnotes.service` was skipped by its missing-key condition and the public site returned 502. The user ran the existing workstation unlock command successfully. Public health and the subsequent installed diagnostic command confirmed the app and database healthy. Recent package upgrades were found, but the reboot cause was not established. No boot/security configuration or application deployment was changed.

Session saved — 2026-11-04: GNotes recovered after the Kagoya reboot using the original workstation recovery key and the existing `unlock-gnotes-podman` helper over SSH stdin. Database verification, local/public health and private runtime-key permissions passed; no key was generated or printed. The missing runtime key was expected under the documented manual-unlock profile, not a failed Podman restart. `/srv/hozora-secure` was unmounted and no GNotes dependency on it was found. No boot configuration, encrypted volume, database or unrelated service was changed. The user received the manual post-reboot command in OPERATIONS.md; unattended key provisioning was not implemented. Retain the existing off-server key and manual-unlock architecture unless the user requests otherwise.

Fixed and deployed **Customize buttons…** immediately closing Controls from a reading note: the opening click had bubbled to the document outside-click handler. The regression failed before the fix and passed afterward at 320, 560, 600, 1023, 1024, 1920 and 2560 px, including editor save/customization and ordinary outside-click dismissal. Only `public/index.html` changed in the production image; the rc.14 binary is unchanged. Live image `localhost/gnotes:customize-fix-20261104` is also tagged `latest`; rollback is `localhost/gnotes:rollback-customize-20261104`. Original HTML/Quadlet and before/after binary checksums are retained in `~/apps/gnotes/.releases/customize-fix-20261104`. Public HTML SHA-256 matched `a6305d1087e95fc625ca6f2a838eee384e04e099f0d64f15d17c0b78830c9ad3`; app and local/public health checks passed. No new version tag or release was published. Browser tests used a standalone ChromeDriver in `/tmp/gnotes-chromedriver` because the installed driver lacked `libsimdutf.so.36`. Preserve this source fix in the next release. Clipboard remains an unimplemented proposal awaiting the user's persistence choice. Wait for the next request.

Session saved — 2026-10-31: user requested “save progress & bye.” **v0.8.0-rc.14 is deployed and healthy**, with wide-screen editor actions visible directly at 1024 px and above, the existing More menu on smaller screens, and 2 px outer margins for Latest/tag pills. Release CI, exact live binary/assets/page checks, encrypted database verification and isolated pre-update backup recovery passed; deployment evidence is recorded below. rc.13 is retained for rollback. Implementation and deployment records are committed and pushed. No deployment remains pending; preserve unsaved text before reloading the page.

The proposed multi-entry Clipboard feature has not been implemented. Discussed scope: a searchable modal accessible throughout the app, entry previews, selection capture, insertion at the original editor cursor, system clipboard copy, pinned snippets, deletion/clear, configurable shortcuts and phone access. Account-saved entries in the existing encrypted database were suggested, but the user has not chosen between account persistence/cross-device access and temporary tab-only storage. Resume from this question when requested; do not begin implementation automatically. Browser/CI reliability and off-server backup automation/alerts remain future priorities. Local daily backups are enabled/active; Wasabi scheduling is disabled/inactive. Wait for the user's next request.

Deployed — 2026-10-31: **v0.8.0-rc.14**, source `6cf46db81b2c14ae23a8ce687f425becc59d957f`, is live at https://gnotes.rickd.dev. Editing at screen widths of 1024 px and above shows enabled note actions directly in the footer, with wrapping for narrow editor widths; smaller screens retain the More menu. Latest badges and tag pills have a subtle 2 px outer margin. Focused editor/footer (including 1023/1024 px and 480 px editor checks), Favorites/tag layout and selection/orientation browser checks passed before release.

Release CI [41182099684](https://github.com/rickd-uk/gnotes/actions/runs/41182099684) passed, including backup/restore and encryption rehearsals. Local/server archive checksums, clean source/build metadata (Go 1.26.10, CGO and FTS5), running binary, all 25 browser assets and both host tools match the release. Public HTTPS serves the exact released index. Public/local health, app/control services, encrypted database integrity/schema and unauthenticated API rejection passed. Binary SHA-256: `610aa0d09abcde7f66d62282b104f2289a597fa367f117299922a651f711eb72`.

Encrypted mode-0600 pre-update backup `gnotes-pre-v0.8.0-rc.14-20261031T081609Z.db` passed isolated recovery for **1 account and 60 notes**, including missing/wrong-key rejection, all stored rows, committed writes and reopening; temporary encrypted recovery files were removed. `localhost/gnotes:rollback-v0.8.0-rc.14` matches the previous rc.13 image, and the running image matches rc.14. Local daily backups remain enabled/active; Wasabi scheduling remains disabled/inactive. No live test accounts or notes were created. The authorized UI rollout is complete; earlier preparation/local checkpoints below are historical. Clipboard remains a proposal awaiting the persistence choice, with no implementation started.

Release preparation — 2026-10-31: user authorized deployment of the wide-editor controls and badge/tag spacing as **v0.8.0-rc.14**. Focused editor/footer, Favorites/tag layout and selection/orientation browser checks passed. Release CI, checksum verification, encrypted pre-update backup, deployment and live checks are pending.

Local UI changes — 2026-10-31 (not deployed): editing an existing note at viewport widths of 1024 px and above shows all enabled note actions directly in the footer, with wrapping when the chosen editor width is narrow. Smaller viewports keep the existing More menu; displayed-note menus are unchanged. Latest badges and tag pills have a subtle 2 px outer margin. The existing editor browser checks now cover the 1023/1024 px boundary and a 480 px editor on wide screens. Final editor/footer, Favorites/tag layout and selection/orientation browser checks passed (20.1 s), as did whitespace checks. Production remains v0.8.0-rc.13. These changes are uncommitted. The clipboard feature remains a proposal; its persistence choice has not been decided and implementation has not started.

Deployed — 2026-10-31: **v0.8.0-rc.13**, source `3c61a27bf607cf876fe71a0641b858fee5de1a1b`, is live at https://gnotes.rickd.dev. Priority 2 and the quiet failed-close recovery fix are deployed: lifecycle saves are serialized, keepalive bodies are bounded, reconnect retries retained edits, and failed closes retain text with a persistent **Not saved yet** / **Retry** notice. Page shutdown delivery remains best effort; unconfirmed text is retained only in the current tab's memory. Preserve unsaved text before reloading to use the new page.

Release CI [41174511232](https://github.com/rickd-uk/gnotes/actions/runs/41174511232) passed, including backup/restore and encryption rehearsals. Local/server archive checksums passed; build metadata confirms Go 1.26.10, CGO, FTS5 and clean release source. The running binary, all 25 browser assets and both host tools match the release. Public HTTPS serves the exact released index; public/local health, app/control services, encrypted database integrity/schema and unauthenticated API rejection passed. Binary SHA-256: `173d662777578d8a61169cb3b804ca94af95a8f34daa5d4f03a20d40a1bcdbe5`.

Encrypted mode-0600 pre-update backup `gnotes-pre-v0.8.0-rc.13-20261031T065356Z.db` passed isolated recovery for **1 account and 57 notes**, including missing/wrong-key rejection, all stored rows, committed writes and reopening. Temporary encrypted recovery files were removed. `localhost/gnotes:rollback-v0.8.0-rc.13` matches the previous rc.12 image; the running image matches rc.13. Local daily backups remain enabled/active; Wasabi scheduling remains disabled/inactive. No live test accounts or notes were created. This completes the authorized rollout; earlier preparation/local-only checkpoints below are historical. Browser/CI reliability and off-server backup automation/alerts remain future work.

Release preparation — 2026-10-31: user authorized deployment of priority 2 and the failed-close feedback fix as **v0.8.0-rc.13**. Production preflight confirms the expected v0.8.0-rc.12 binary/page, healthy app/control services, active daily local backup timer, readable volatile key and sufficient disk space. Local full browser, focused final regressions and Go/race/vet checks passed as recorded below. Release CI, archive verification, encrypted pre-update backup, deployment and live verification are pending. Preserve any unsaved text before reloading to use the new page.

Local implementation — 2026-10-31 (not deployed): priority 2 serializes visibility-hidden, page-exit and page-restoration saves with existing autosaves, consumes server revisions only after acknowledgement, and shares a 60 KiB keepalive body budget between note and draft requests. Oversized UTF-8 bodies use normal foreground requests. Reconnect retries retained closed edits and the current editor; unchanged confirmed text avoids redundant updates. Account/session changes invalidate queued writes and start fresh queues.

User-reported friction: a failed close reopened the editor and displayed “Your edits are still available here. Check your connection, then close the editor to retry saving.” A failed network/server save now leaves the editor closed and displays a persistent, nonmodal **Not saved yet** notice with **Retry**. Edits stay available in the note list and on reopening. New edits replace retained retry snapshots, and older acknowledgements cannot clear a newer close. Lock failures explain unlocking; genuine revision conflicts retain the explicit copy-recovery flow. Unconfirmed text is retained only in the current tab's memory: this adds no plaintext browser storage or offline editing, and cannot guarantee delivery after browser shutdown. Production remains v0.8.0-rc.12.

Validation passed: the full browser suite (104.4 s), `make check` (Go tests, server/storage race checks and vet), and final focused browser regressions after the acknowledgement guard correction (23.6 s). Coverage includes lifecycle ordering/reconnect, unchanged closes, failed-close retention, same-text/intervening-write acknowledgement ordering, conflict copies, draft retries, rich/Vim page-exit capture, note locking, editor footer actions, a 320 px Retry notice, aggregate/oversized UTF-8 keepalive bodies, and session boundaries. Whitespace checks passed. Tests used isolated databases and matching Chrome/ChromeDriver 156.0.8078.79; no production data was changed.

Deployed — 2026-10-31: **v0.8.0-rc.12**, source `5b1fc812d06287f01c666d31566fb812f1484c08`, is live at https://gnotes.rickd.dev with revision-protected note/draft saves and conflict-copy recovery. Release CI [41171211321](https://github.com/rickd-uk/gnotes/actions/runs/41171211321) passed all release checks, including backup/restore and encryption rehearsals. The archive checksum passed; metadata confirms Go 1.26.10, CGO, FTS5 and clean source. The running binary, all 25 public assets and both host tools match the release. Public HTTPS serves the exact released index; public/local health, app/control services, encrypted database integrity/schema and unauthenticated API rejection passed. Binary SHA-256: `f905ed03bc383f687c9ded36523dc76bb092714a0b01f2473375d91b99f88f2e`.

The updater retained `localhost/gnotes:rollback-v0.8.0-rc.12` and created encrypted mode-0600 backup `gnotes-pre-v0.8.0-rc.12-20261031T051759Z.db`. A recovery test of that backup passed for **1 account and 57 notes**, including missing/wrong-key rejection, all-row encrypted restoration, committed writes and reopening; temporary recovery files were removed. The running image matches the v0.8.0-rc.12 image. Local daily backups remain enabled/active and Wasabi scheduling remains disabled/inactive. Older open tabs must preserve unsaved text before reloading for revision-aware saves. Priority 1 is deployed; priority 2 (further page-exit save reliability) remains next. No new live accounts or test notes were created during deployment verification.

Release preparation — 2026-10-31: user authorized deployment of the revision-protected saves. Preparing **v0.8.0-rc.12** from the validated local implementation below. Production checks confirm the v0.8.0-rc.11 binary/page, healthy app/control services, active local daily backup timer and available volatile encryption key. Release CI, checksum verification, encrypted pre-update backup, deployment and live verification must complete before this release is marked deployed. Older open tabs must save/copy unsaved text and reload to use revision-aware requests. Automatic Wasabi scheduling is outside this deployment.

Local implementation — 2026-10-31: priority 1 from the project review adds server-controlled revisions for note text and account drafts. Stale writes return 409 without replacing saved text; missing revisions return 428 so older tabs must preserve unsaved text and reload. Identical save retries acknowledge the existing revision. Draft finalization leaves an empty revision record to reject delayed resurrection, and client timestamps no longer determine draft write order. Conflicts retain local text and offer **Save my text as a new note**. Successful draft copies restore the server's current draft without overwriting it. Note, checklist and page-exit writes carry revisions; leaving with unsaved text requests a browser warning. Page-exit delivery remains best effort and priority 2 is still separate work.

Validation passed: `make check` (Go tests, server/storage race checks and vet), new competing-write, equal-version draft, idempotent retry, restart/migration and encrypted stale-save coverage; the full real-Chrome browser suite; phone/desktop conflict-copy and delayed-acknowledgement typing checks; and the encrypted migration/edit/backup/restore/restart rehearsal. The browser helper now accepts `GNOTES_CHROME_BINARY`. Tests used `/opt/google/chrome/chrome` with matching temporary ChromeDriver 156.0.8078.79, without changing workstation packages. The temporary driver is stopped. README documents behavior, the API revision requirement and coordinated server/page rollout. This work is local and uncommitted; production remains the last recorded **v0.8.0-rc.11**. No production update or backup-schedule change was performed.

Session saved — 2026-10-26: user requested “save progress & bye.” Displayed-note spacing is deployed as **v0.8.0-rc.11**, with 10 px padding on both sides. Validation, backup and deployment evidence are recorded below. No implementation or deployment remains pending. Local browser verification remains unavailable until the ChromeDriver library mismatch is resolved; fixing the workstation is not part of this completed request. Resume from this release and wait for the user's next request.

Deployed — 2026-10-26: **v0.8.0-rc.11**, source `1be78aa`, adds 10 px horizontal padding to displayed note bodies. Public HTTPS serves the changed page byte for byte; running binary and index checksums match the release. Local `make check` and release CI [40327391723](https://github.com/rickd-uk/gnotes/actions/runs/40327391723) passed, including backup/restore checks. The local optional browser layout check could not run because ChromeDriver requires missing `libsimdutf.so.36`; no new visual-browser verification is claimed.

The updater created verified encrypted backup `gnotes-pre-v0.8.0-rc.11-20261026T131701Z.db` and retained `localhost/gnotes:rollback-v0.8.0-rc.11`. Public/local health, running app/control services, local backup timer and live encrypted database integrity/schema verification passed. Release metadata confirms Go 1.26.10, CGO, FTS5 and clean source. No further implementation or deployment is pending for the spacing change.

Session saved — 2026-10-23: user requested “save progress & bye.” The Dictionary keyboard-viewport fix is deployed as **v0.8.0-rc.10**; the subsequent focused Pixel browser/offline verification passed without further code changes. Release/deployment and device evidence are recorded below. No implementation or deployment is pending. The isolated test server is stopped, test sessions were revoked, and the temporary ADB forwards/reverse were removed. The production test note (105) remains in the recycle bin; the later synthetic offline copy was removed on sign-out and never contained production notes. Local daily backups remain active; Wasabi scheduling remains disabled. Broader native-device coverage, off-server backup activation/alert destination and real recovery-email verification remain future work, not authorization to start new changes. Resume from this release and wait for the user's next request.

Additional Pixel verification — 2026-10-23: tested the released v0.8.0-rc.10 package on a separate localhost server with a temporary sample account/database, connected to the Pixel 6a by ADB reverse. No production account credentials or notes were used in this round. Authenticated Brave, Epic and Firefox passed native long-press word selection with selected-word actions, native keyboard typing, editor action placement and saved text after reopening/reloading. Firefox screenshots show Android Copy and selection handles alongside Dictionary/Always ignore. Brave/Epic layout checks found no horizontal overflow. The released Dictionary stylesheet, without injected overrides, fits Chrome's real keyboard-shrunken viewport and keeps Save word reachable.

Chrome's isolated encrypted offline copy passed wrong-passphrase rejection, reload/decryption and local search with browser networking disabled through CDP, reconnect/manual refresh, automatic encrypted refresh after a note write, and copy removal on sign-out. The reader cache contained only its four static files. These checks used synthetic notes on the localhost test origin; they do not claim physical airplane-mode testing or offline coverage in every browser. Test sessions were revoked, and no synthetic encrypted copy remained after sign-out. The broader mobile checklist (including transfers, extended settings and orientation on each native browser) remains open. No application changes or new deployment were needed; production remains v0.8.0-rc.10.

Deployed — 2026-10-23: production is **v0.8.0-rc.10**, source `0c8e0b35512a9cdf8c72287841dc3057e72f3e2e`, at https://gnotes.rickd.dev. Release CI [39940011621](https://github.com/rickd-uk/gnotes/actions/runs/39940011621) passed, including encrypted backup/restore rehearsals. The archive checksum passed; metadata confirms Go 1.26.10, CGO, FTS5 and clean release source. All 25 running public assets, the app binary and host tools match the release; public HTTPS serves the corrected Dictionary stylesheet byte for byte. Binary SHA-256: `a99aa30de893216ee774647fba98a6d843a35a03346c1e1232d3eef8469d4d5f`.

The updater created verified encrypted backup `gnotes-pre-v0.8.0-rc.10-20261023T105612Z.db` and retained MFA/encryption-capable `localhost/gnotes:rollback-v0.8.0-rc.10`. Live encrypted database integrity/schema verification, public/local health and app/control services passed. Local daily backups remain enabled/active; Wasabi scheduling remains disabled/inactive. The Dictionary viewport fix below is deployed; its earlier local checkpoint is historical. Offline device verification and authenticated Brave/Epic/Firefox testing remain open.

Local fix and Pixel verification — 2026-10-23 (not deployed): authenticated Chrome on the Pixel 6a passed native long-press selection and handle dragging, Android Copy-menu visibility, the selected-text Dictionary/Always ignore bar, Dictionary lookup, native keyboard typing and saved text after reload, editor Copy/preview/formatting/Done and More-menu placement above the keyboard, note lock/unlock, archive/unarchive and recycle/recovery. Only temporary note 105 was changed; it is now in the recycle bin, and the empty pre-test draft remains empty. This is partial mobile verification, not completion of the entire device checklist. Brave and Epic load the sign-in page; their authenticated checks remain pending. Offline setup/disconnected reading was not performed: Chrome has no saved copy, and approval for creating/removing a temporary encrypted copy remains pending.

Dictionary lookup reproduced a keyboard layout issue: the modal retained its layout-viewport height/centering when Android shrank and panned the visible viewport, putting controls below the keyboard. `public/dictionary.css` now uses the existing visible-screen height/top variables to center and bound the dialog. A temporary application of the local stylesheet in the live Pixel tab verified the whole dialog fits above the keyboard and Save word can be scrolled into view; the temporary style was removed afterward. Production remains v0.8.0-rc.9. No release or deployment has been performed.

Validation: a new keyboard/pan regression in `TestDictionaryBrowser/320` failed before the CSS fix and passes afterward. Dictionary checks at 320/1024 px, selection/orientation, editor input/preview/footer/width, offline reading, Simple mode and MFA browser checks passed. `make check` (Go tests, race checks and vet) and whitespace checks passed. Before/after Pixel screenshots are in `/tmp/gnotes-pixel-dictionary-keyboard.png` and `/tmp/gnotes-pixel-dictionary-fixed.png` for this session.

Session saved — 2026-10-22: user requested “save progress & bye.” The requested supported-Go rebuild is complete and deployed as **v0.8.0-rc.9 with Go 1.26.10**. Verification and rollback evidence are recorded below and in OPERATIONS.md. No implementation or deployment remains pending; wait for the user's next request.

Deployed patched Go rebuild — 2026-10-22: production is **v0.8.0-rc.9**, source `f65d598`, rebuilt using **Go 1.26.10**. Release CI [39769322917](https://github.com/rickd-uk/gnotes/actions/runs/39769322917) passed all tests, race checks, vet and encrypted backup/restore rehearsals. Local `make check` also passed. `go.mod` pins the patched version used by release CI; Makefile and CI explicitly enable CGO while retaining `sqlite_fts5` and the SQLCipher native compiler flags. The [official Go release history](https://go.dev/doc/devel/release) confirms this supported patch includes the October 19 crypto/x509 security fix.

The downloaded archive checksum passed; binary metadata confirms `go1.26.10`, `CGO_ENABLED=1`, `-tags=sqlite_fts5` and clean source revision `f65d598c8a4d0aa5b09302751686d66f72d49c18`. Running app, host `gnotes-db` and downloaded release binary match SHA-256 `46fb815bc1665f401c3eeb6b771f54445df86564bc555958132a2042756b75f7`. The updater created encrypted backup `gnotes-pre-v0.8.0-rc.9-20261022T114817Z.db` and retained the MFA-capable prior image as `localhost/gnotes:rollback-v0.8.0-rc.9`. Live encrypted database integrity/schema verification, local/public health and app/control services passed. Backup-control was restarted and matches the release helper; the local daily backup timer remains active. Both SQLite implementations serve existing encrypted (SQLCipher) and plaintext compatibility paths; dependencies were unchanged.

Deployed — 2026-10-20: production is **v0.8.0-rc.8**, source `c1d2739`, at https://gnotes.rickd.dev. Release CI [39364200875](https://github.com/rickd-uk/gnotes/actions/runs/39364200875) passed. All 25 packaged/running public assets, the app binary and both host tools match the release; the three changed public files (index.html, mfa.js and backup-dashboard.css) also match byte for byte over public HTTPS. Public/local health and app/control services passed.

The encrypted updater created `gnotes-pre-v0.8.0-rc.8-20261020T034117Z.db` and retained `localhost/gnotes:rollback-v0.8.0-rc.8`. Encrypted pre/post snapshots match across eight existing data tables: 1 account and all 54 notes preserved. Both new MFA tables are empty: enrollment is opt-in and no account has been enrolled automatically. Local daily backups remain enabled/active; Wasabi scheduling remains disabled/inactive. Authenticator MFA and recovery codes are live under Profile → Two-step verification. After enrollment, retain an MFA-capable fallback; do not use the pre-MFA rollback image. The local implementation checkpoint below is superseded by this deployment.

Local implementation — 2026-10-20 (authenticator MFA, not deployed): optional Profile → Two-step verification with local QR/manual-key enrollment, password reauthentication, session/password-bound ten-minute setup, six-digit TOTP verification, ten one-time recovery codes, replacement and disable controls. MFA changes rotate the current cookie/CSRF token and revoke other sessions. Password-only sign-in stops at a factor prompt once enabled; TOTP/recovery consumption and session creation are atomic, with replay protection and existing login cooldowns. Password resets preserve MFA. Secrets/codes stay out of browser persistence, and UI closure clears transient setup/recovery material. Existing accounts are not automatically enrolled. Do not roll back to a pre-MFA binary after any account enables it.

Validation: full browser suite and `make check` (Go tests/race/vet) passed. Focused MFA phone/desktop checks cover enrollment, wrong password, QR bounds, session/CSRF rotation, in-flight dismissal prevention, one-time recovery sign-in, code replacement/disable and secret cleanup. Final focused checks also cover a shrunken/panned phone keyboard viewport. Backend tests cover RFC vectors, replay and concurrent consumption, rollback without spending codes, expired/superseded/cancelled/cross-account/session setup, password-change/sign-out races, management/login limits and email recovery preserving MFA. Encrypted MFA state survives snapshot/restart. Expiry comparisons use parsed timestamps; invalid old-session responses no longer clear a newly rotated cookie. Sign-in configuration refresh no longer cancels a same-mode login. Pinned OTP/QR dependencies include their notices.

Deployed — 2026-10-20: production is **v0.8.0-rc.7**, source `4a60ad3`, at https://gnotes.rickd.dev. Release CI [39355356019](https://github.com/rickd-uk/gnotes/actions/runs/39355356019) passed, including encrypted backup/recovery rehearsals. The archive passed local/server checksum verification; all 24 packaged/running public assets match the tested checkout. The three changed publicly served files (index.html, features.js and dictionary.js), app binary and both host tools match the release. Public/local health and both app/control services passed.

The encrypted updater created `gnotes-pre-v0.8.0-rc.7-20261020T020109Z.db`, retained `localhost/gnotes:rollback-v0.8.0-rc.7`, and installed the release plus matching host tools; the backup-control service was restarted. Verified encrypted pre/post snapshots compare identically across eight stored-data tables: 1 account and all 54 notes preserved, plus drafts/settings/personal lists/backup keys/feature preferences. Local daily backups remain enabled/active; Wasabi scheduling remains disabled/inactive. Editor footer actions, independent width presets/reset, live Favorites/tags, save status/Retry and quick-action customization are live. Earlier local checkpoints below are superseded by this deployment.

Local improvements — 2026-10-20 (not deployed): separate Reading width and Editing width controls now offer Compact (640 px), Comfortable (880/1040 px) and responsive Full width presets, plus Reset widths. Existing browser width preferences migrate to both controls; subsequent choices are independent and remain account-specific in this browser. Added More → Customize buttons and visible help for the three-action limit, with keyboard focus after the phone drawer opens.

Favorites and tag edits now keep the same editor and live text open; notes that would normally leave the current collection remain available until editing closes. Tag-dialog pointer interactions no longer trigger outside-click editor closure. Autosave now shows consistent Saving/Saved/Couldn’t save status and an accessible Retry button, handles network failures without unhandled rejections, and checks editor/account/revision ownership before showing save results. Copy feedback uses a toast without overwriting save status. Production remains v0.8.0-rc.6; these improvements and the footer/width work below are local.

Validation: full browser regression and `make check` (Go tests/race/vet) passed. Focused tests at 320/560/600/1024/1920/2560 px additionally cover independent width presets/reset, viewport limits and persistence, live Favorites/tags and dialog pointer interaction, older-save rejection, network failure/Retry and customization focus. Final focused editor sizing checks passed after matching the phone width display to the actual editor area. Phone/widescreen screenshots, JavaScript syntax and whitespace checks passed.

Local implementation — 2026-10-20 (not deployed): existing-note editors now retain quick note actions and the More menu in a bottom footer, with a 28 px gap from editor controls on wide screens and 16 px between rows on narrow screens. Original controls move into and out of the editor without duplication. Pin/color save current text while keeping editing open; moving, hiding, locking and tagging save before leaving editing. Failed saves prevent the action and retain text. Color/More menus open upward and stay within horizontal viewport bounds.

Controls → Display → Note area width adjusts the app writing/list area and desktop editor, with an account-specific browser preference. The range ends at the available viewport width, automatically updates on resize, and preserves a wider preference when temporarily using a smaller window. Note body text uses the chosen width and wraps long words. Production remains v0.8.0-rc.6.

Validation: full browser suite, Go tests/race/vet (`make check`), JavaScript syntax and whitespace checks passed. New browser coverage checks footer spacing, pin/color with live edits, preview, failed-save archive prevention, saved archive text, minimum/maximum widths, preference persistence and shrinking to 320 px at 320/600/1024/1920/2560 px. Phone and widescreen screenshots were inspected. Text-selection controls now sit above the entire footer; existing dictionary/selection regressions passed. The prior editor-width assertion now checks the user-selected width.

Session saved — 2026-10-19: user requested “save progress & bye.” All requested changes are deployed through **v0.8.0-rc.6**; no implementation or deployment is pending. Deployment evidence and recovery/backup state are recorded below. Existing device copies can enable automatic updates via Offline reading → Refresh saved copy with the existing passphrase. Optional next-session check: verify the new title layout, home reset, inclusive search and automatic offline updates on the Pixel 6a. No new work is authorized by this suggestion; wait for the user’s next request.

Deployed navigation, search and automatic offline reading — 2026-10-19: production is **v0.8.0-rc.6**, source `7e2c04c31896c4b7a0b6d196f142c432188f219a`. Release CI [39258251214](https://github.com/rickd-uk/gnotes/actions/runs/39258251214) passed in 5m39s, including encrypted backup/recovery rehearsals. The verified updater created `gnotes-pre-v0.8.0-rc.6-20261019T131954Z.db`, retained `localhost/gnotes:rollback-v0.8.0-rc.6`, and installed the release. All 24 running assets and both host storage/control tools match the release; all six changed publicly served HTML/JavaScript files match byte for byte. Public HTTPS/local health passed. Encrypted pre/post snapshots compare identically across seven stored-data tables: 1 account and all 52 notes preserved. Local daily backups remain active; Wasabi scheduling remains disabled/inactive.

Title layout was additionally checked at 320/375/560/561/600/768/1024/1440 px with pinned/favorite/locked metadata; no title overlap or horizontal page overflow occurred, and 375/768 px screenshots were visually inspected. Full browser regression, Go tests/race/vet and focused automatic-update checks passed. Automatic updates remain opt-in per device: new setups select the option by default, and existing saved copies can enable it through Offline reading → Refresh saved copy using the existing passphrase. The passphrase still protects reading; automatic background encryption does not persist an unlock key. Clicking the gnotes header clears search/filter state and returns to recent notes; general searches include Favorites and Archive, and Archive has its own search field. Earlier implementation/deployment entries below are historical checkpoints.

Implemented navigation, search and automatic offline reading — 2026-10-19 (implementation checkpoint): note titles flow below their metadata in normal/compact views and wrap long words; titles-only view retains ellipsis. General text/tag searches include favorites and archived notes independently of the Favorites display toggle; date browsing retains its existing scope. Added an Archive search box and a keyboard-accessible gnotes home link that saves an open editor before returning to recent notes and resetting all search/filter state.

New offline setups default to automatic encrypted updates, with a manual-only option. Existing v1 passphrase-encrypted copies remain supported and can enable automatic updates through Refresh saved copy. Automatic copies use RSA-OAEP/SHA-256 to wrap a fresh AES-256-GCM data key for each snapshot; the private key is protected with the existing PBKDF2-SHA-256 (600,000 iterations) and AES-GCM passphrase scheme. Only ciphertext, wrapped keys and public parameters persist; the passphrase/unlock key is never stored. Refresh runs after successful note writes/draft finalization, at startup/reconnect/visibility, and once a minute while visible. Account checks, an IndexedDB compare-before-write and device revision checks reject stale updates, account changes and removal/sign-out races. The reader cache remains restricted to four static reader assets, now cache version v2; the signed-in app and API snapshots are never cached. Main-page connection loss offers the saved reader without navigating away from unsaved text. Account menu shows last successful update/failure; manual and failed updates preserve the prior good copy.

Validation: full browser suite passed; Go tests, race checks and vet passed. Focused checks cover title bounds with long unbroken titles/pinned timestamps/lock/favorite indicators at 320/600/1024 px, archived favorites in global search, archived-only search, home reset, legacy offline compatibility, wrong-passphrase rejection, encrypted automatic refresh, disconnected locked fallback, cross-account rejection and removal during an in-flight update. Production remains v0.8.0-rc.5 until the release below completes.

Deployed interface follow-up — 2026-10-19: production is **v0.8.0-rc.5**, source `9984ed159daefa28434f1952b7612677e1247003`. Release CI [39235869916](https://github.com/rickd-uk/gnotes/actions/runs/39235869916) passed, including the native encryption and restore rehearsals. Downloaded and verified the release checksum; the encrypted updater created `gnotes-pre-v0.8.0-rc.5-20261019T102510Z.db` and retained `localhost/gnotes:rollback-v0.8.0-rc.5` before switching the app. All 23 running assets and both host tools match the release; the public HTML, backup JavaScript and CSS match too. Public/local health passed. Seven stored-data tables compare identically across encrypted pre/post snapshots: 1 account, 51 notes preserved. Local daily scheduling remains enabled; automatic Wasabi scheduling remains disabled. No note data, keys, storage configuration or recovery evidence changed.

The backup tabs, Copy command action, compact Export & import file icon, and balanced Markdown table layout are live. Actual clipboard copying, blocked-clipboard selection fallback, tab isolation and keyboard navigation, export icon sizing and table widths were checked at 320/1024 px against a representative note matching the owner's screenshots; the full local browser regression suite passed. Earlier entries below describe their respective implementation/deployment checkpoints.


Interface follow-up — 2026-10-19 (local, awaiting v0.8.0-rc.5 deployment): Backup & recovery now has Overview, Local backups, Off-server and My notes tabs, with keyboard navigation, a sticky header and isolated sections. Local actions retain their own password-confirmed form; switching tabs clears entered backup credentials. Added Copy command beside the database recovery example, with confirmed clipboard copying, selection fallback and readable copy feedback. Replaced the oversized unstyled Export & import arrows with a compact file-icon button. Markdown tables in notes and rendered previews now use balanced columns, padded top-aligned cells and contained horizontal scrolling on narrow screens; source note text is unchanged. A representative encryption-options table matching the owner's screenshots had equal columns of about 213 px on phones and 223 px on desktop, without page overflow. Actual clipboard, blocked-clipboard fallback, tab isolation/keyboard controls and compact icon checks passed at 320/1024 px, along with the focused backup/Simple mode browser checks and full browser regression suite. JavaScript syntax and whitespace checks passed.


Deployed — 2026-10-19: production is **v0.8.0-rc.4**, source `5c33b145188d8f6e70f947452ff0bc27c651cc03`, at https://gnotes.rickd.dev. Release CI [39228500867](https://github.com/rickd-uk/gnotes/actions/runs/39228500867) passed, then the downloaded archive/checksum and server copy were verified. The encrypted updater created `gnotes-pre-v0.8.0-rc.4-20261019T091920Z.db`, retained the previous encryption-capable image as `localhost/gnotes:rollback-v0.8.0-rc.4`, and installed the app plus matching host storage binary and backup-control helper. Restarted the backup-control service. All 23 running public assets and both host tools match the release; public HTTPS/local health passed. Simple mode and the Backup & recovery dashboard are live.

Created a fresh encrypted daily backup `gnotes-daily-20261019T091939Z.db.gz` through the production local service and exercised the new private helper's isolated recovery action. The dashboard records the successful server-key check at `2026-10-19T09:19:41.100217+00:00`, identifying the archive and its SHA-256. Downloaded the encrypted pre-update snapshot and fresh archive privately to this workstation: counts and row hashes matched across users, notes, drafts, settings, spelling_entries, saved_words and backup_keys. One account and all 51 notes were preserved. The fresh archive separately passed the new recovery command with the owner's workstation-held key, including wrong/missing-key rejection, all-row encrypted restore comparison, integrity, committed writes and reopening. No restore replaced production. An additional physical offline key copy should still be tested separately.

Schedules are unchanged: local daily timer enabled/active, automatic Wasabi timer disabled/inactive. The server still has no configured Wasabi credentials; the separately verified workstation-created Wasabi snapshot remains outside the server dashboard's inventory. No cloud download, account creation/deletion, key rotation or reboot was performed. Earlier “not deployed” paragraphs below describe the implementation checkpoint and are superseded by this deployment record.


Local implementation — 2026-10-19 (not deployed): Simple mode now defaults on for new regular registrations. Existing accounts retain Full mode. Profile → More features enables six groups separately, Full mode or Restore Simple defaults; choices/theme are stored per account in SQLite and refreshed across devices. Hidden controls/shortcuts keep note data intact; basic writing, text size, light/dark appearance, account security, backup/export and recycle recovery remain accessible.

Profile → Backup & recovery now opens a dedicated view with encrypted personal downloads/export/import and a browser-only recovery test. Admins see local archives/schedules, off-server configuration/schedules, encryption/key availability, and dated recovery evidence separately. Added password/CSRF/admin-protected local create/enable/pause and local/off-server isolated recovery tests through the private backup-control service. The offline database key is never offered in the browser; the Wasabi recovery file is labeled as storage recovery, not a substitute database key. No schedules, credentials or production data changed. Deployment must update the app, assets, host storage binary and helper, then restart the backup-control service (see OPERATIONS).

Added `gnotes db recovery-test --source BACKUP.db[.gz] --key-file OFFLINE_KEY`. Verified the retained workstation archive with the actual owner-held database key: 1 account, 51 notes; missing/wrong keys, all-row encrypted restore comparison, integrity, writes and reopening passed. Source backup/key and production service unchanged. An additional physical offline key copy should still be tested separately. Earlier handoff entries below describe the deployed v0.8.0-rc.3 state and are historical where they say Simple mode has not started.


Validation for the 2026-10-19 local implementation: `make check` (full Go suite, race checks, vet), full `make test-browser`, `make test-encryption` including the new recovery command and isolated binary migration/backup/restore/restart rehearsal, all 12 backup-control Python tests, JavaScript syntax and whitespace checks passed. Final focused phone/desktop checks also passed after preserving collapsed writing/density/fold preferences through Simple mode. Rebuilt the final binary and reran recovery against the retained owner archive/key: 1 account, 51 notes, success. No production deployment, schedule changes, credential installation, or cloud downloads were performed in this session.

Session saved at owner sign-off — 2026-10-18. Encryption activation, account cleanup, open signup and old-snapshot retirement are complete and verified. Production is v0.8.0-rc.3; deployment checkpoints `deploy-encryption-20261018` and `deploy-backup-retirement-20261018` are pushed. Retained recovery points: four encrypted Kagoya snapshots, one workstation archive and one restore-verified Wasabi snapshot. Daily local backups are active; automatic Wasabi scheduling remains disabled. Owner should keep an additional offline database-key copy and supply the key after host reboot. Next planned implementation is Simple mode (new regular accounts minimal; `rick` Full mode); optional per-account end-to-end encryption is later. Resume from this deployed state, without repeating migrations or deletions.

Snapshot retirement requested by owner — 2026-10-18: keep only verified encrypted backups made after the account cleanup. Re-verified all four post-cleanup Kagoya snapshots (three daily archives and `gnotes-encryption-rollback-v1.db`) before deleting the 88 converted historical snapshots plus the pre-cleanup migration snapshot: 89 old server files removed. Retained the running database, recovery keys, daily backup schedule and post-cleanup rollback image. Removed three older workstation backup files (pre-autosave, pre-auth and the original 2026-10-10 Wasabi staging archive), keeping the current encrypted archive at Git-ignored `backups/gnotes-wasabi/gnotes-daily-20261018T080236Z.db.gz`.

Created a fresh encrypted daily snapshot through the production systemd job, verified it using the owner's actual database key, uploaded it from this workstation with the existing `arcomain-backup-user` profile, restored it from Wasabi, compared SHA-256 bytes and verified the restored database. New Wasabi snapshot `5dc81437f1061952ba0fb375508d12e898ad386baf7639c6cb8b2fc911574075` replaces the pre-cleanup `2aecce09…` snapshot. The old snapshot reference was deleted, its unreferenced repository data pruned with zero unused-data allowance, and the repository check passed; only the new snapshot remains. Cleared the workstation's repository-specific cache to retire cached old backup data too. Automatic Wasabi scheduling remains disabled; no cloud credentials were installed on Kagoya. Retirement audit manifests are private on Kagoya in `.releases/v0.8.0-rc.3/snapshot-retirement-plan.json` and locally at `backups/gnotes-wasabi/snapshot-retirement.json`. App, control service and daily backup timer remained healthy. This deletes known snapshots, not provider-level historical storage or freed disk blocks. Earlier entries below describing retained historical account contents record the state before this owner-authorized cleanup.

Stage 1 encryption activated on Kagoya — 2026-10-18 (deployment checkpoint tag `deploy-encryption-20261018`): production now runs **v0.8.0-rc.3**, source `369550a`, at https://gnotes.rickd.dev. SQLCipher protects the live database and all retained local database backups. The owner completed the root setup: host swap is disabled/masked and boot-enabled `/run/gnotes/keys` is private noswap tmpfs (rick uid/gid 1001, mode 0700). The database key is mode 0600 in RAM only; it is mounted read only into the app. App/backup/control services use `GNOTES_REQUIRE_ENCRYPTION=1`, `GNOTES_VOLATILE_KEY=1`, core limit zero and MemorySwapMax zero. The running container's core soft/hard limits are both zero. No server startup job automatically retrieves the key after reboot.

Owner explicitly requested deleting every account except admin `rick`, while allowing future users to sign up. Deleted three accounts and their six notes with foreign-key enforcement and session/token cleanup; Rick's 51 notes were compared before/after deletion and preserved exactly. New-user signup is enabled without invitations; existing signup limits remain. Historical encrypted backups retain their historical account contents. A current recovery restore must use a post-cleanup backup if those old accounts must stay absent.

All 88 retained local snapshots (65 pre-update and 23 daily, previously about 26 MB compressed/on disk) were converted in place only after integrity and stored-row comparisons; gzip decompression used private RAM staging, original timestamps were preserved, and no plaintext recovery copies were left. Added verified encrypted pre-change and encryption-capable rollback snapshots. The final candidate matched all stored values across all 21 tables, including FTS, before activation. An encrypted candidate was downloaded and independently verified using the actual owner-held workstation key. A fresh daily backup was restored into an isolated server: integrity, 51 existing notes, open signup, normal new-user role, note save/search, logout/login passed. Wrong-key unlocking left the existing key unchanged; simulated missing-key startup was blocked; the owner key supplied through SSH stdin restored healthy service. The shared host was not rebooted.

The running binary and all 19 public assets match the tested release. Public/local health passed; the backup-control service and daily backup timer are active. The installed daily systemd backup job was also exercised after activation. Automatic Wasabi scheduling remains disabled, preserving the previous state; old off-server snapshots were not rewritten or deleted. Scanning the application directory found no remaining plaintext SQLite databases or `.db.gz` snapshots. This does not erase old freed disk blocks, the preserved old swap file, or provider snapshots.

Recovery key: `/home/rick/.config/gnotes/recovery/database-v1.key` on the owner's workstation (directory 0700, file 0600), outside Git and Kagoya. Keep an additional offline copy. To unlock after a Kagoya reboot, run on this workstation: `ssh -T KAG '/home/rick/apps/gnotes/bin/unlock-gnotes-podman' < /home/rick/.config/gnotes/recovery/database-v1.key`. App restarts reuse the RAM key until the host reboots. Simple mode is next; it has not been implemented. Optional per-account end-to-end encryption remains stage 2.

The entries below record earlier checkpoints; the activation status above supersedes their pending-deployment/key-generation statements.

Volatile-key activation preparation — 2026-10-18 (source `369550a`, pushed tag `v0.8.0-rc.3`, release workflow `39100230767`): owner selected keeping the database key off Kagoya's drive and authorized activation. Inspection found active `/swap.img`, unlimited app core dumps, no existing private noswap mount, and an SSH account requiring an interactive sudo password for general root operations (root SSH is denied). Production remains unchanged while host prerequisites are pending. Live inventory: 4 users, 57 notes (35 archived, 1 recycled), 0 drafts, 5 sessions; all 88 retained local database backups are readable and have the required application schema. No note contents or credentials were printed.

Added `GNOTES_VOLATILE_KEY=1`: startup/CLI rejects persistent key storage and active swap, and disables core dumps before reading keys. Added a keyless one-time root setup script that checks RAM headroom, disables/masks host swap and creates a private boot-enabled noswap mount at `/run/gnotes/keys`; added stdin-only reboot unlocking that verifies a candidate key before atomically installing it and starting the app. Initial `--stage-only` is limited to plaintext migration and refuses replacement keys. Rootless job templates add MemorySwapMax=0, and the Wasabi helper forwards the volatile policy. Full Go/race/vet and operational suites passed, including six new helper tests and the existing nine backup-control tests. Release CI packages both helpers and marks RC releases as prereleases. Workflow 39100230767 passed in 5m30s, including Go/race/vet, both helper suites, backup/Restic/update/restore integrations, both real-server restore rehearsals, native build/package and prerelease publication.

Owner recovery key generated locally at `/home/rick/.config/gnotes/recovery/database-v1.key` (directory 0700, key 0600), outside Git and Kagoya, and tested against an isolated encrypted fixture using the built binary. Private `RECOVERY.txt` accompanies it. This is an owner-held local copy; the owner should also copy it to genuinely offline storage. No real key has been sent to Kagoya.

The root setup script is staged at `/home/rick/apps/gnotes/.releases/v0.8.0-rc.3/prepare-gnotes-volatile-host` on Kagoya; SHA-256 `0e563db4bb5e54278af8500fbe0be52608d9751e2dca4742f6f3f8b0a863d8f8` matches the reviewed source. Requested owner action: run `ssh -t KAG 'sudo python3 /home/rick/apps/gnotes/.releases/v0.8.0-rc.3/prepare-gnotes-volatile-host --user rick --disable-swap'` in their own terminal, without sending the password through chat. This affects host swap globally and does not read keys or modify notes. Continue independent release/recovery preparation while awaiting that action; do not transmit any real database key to Kagoya until swap and volatile storage checks pass. Latest host check still has active swap and no key mount. The downloaded CI archive passed its published SHA-256 check; its version, all 19 public assets, both volatile-key helpers and encryption instructions match the reviewed source.

The verified release archive and checksums are also staged in that private Kagoya release directory, with its package extracted under `package/`. The staged native binary successfully verified the current database integrity/schema in read-only mode on Kagoya, confirming host compatibility. No service, backup schedule, production configuration or database contents were changed by staging.

Encryption implementation checkpoint — 2026-10-18 (final local tag v0.8.0-rc.2): added SQLCipher storage for all accounts when activated, using a separately supplied random 256-bit key file, per-connection key/security setup, encrypted WAL/journal pages, in-memory temporary database work, and explicit failure for wrong/missing keys. New `gnotes db keygen/encrypt/snapshot/verify` commands generate private keys, leave migration sources unchanged, publish new verified encrypted snapshots without overwriting existing files, and verify authenticated pages plus schema/integrity. SQLCipher exports preserve application/user versions, full schema/data and committed WAL transactions. Source integrity is checked inside the export's read snapshot. Key files and snapshots are synced before success.

Storage/CLI committed as `effc4a8`; operational integration committed as `1d26f38` and tagged locally `v0.8.0-rc.1`. New native OpenSSL/FTS5 build settings, Ubuntu 24.04 runtime image, host-side `gnotes-db` installation, encrypted daily/pre-update/pre-restore snapshots, both restore layouts, Wasabi helper storage-configuration forwarding, core-dump limits, third-party notices and [ENCRYPTION.md](ENCRYPTION.md) recovery/activation instructions are included. Existing plaintext installations remain compatible. Sign out is icon-only (`ff9dce9`), retaining its tooltip and accessible name. Earlier read-only icon and saved plan changes are committed/tagged `1005c8b` / `v0.7.64`.

Validation so far: full Go suite, server/storage race checks and vet passed; complete Chromium suite passed (86.0 s), plus the new encrypted-database login/edit/reload/read-only/sign-out check at 320/1024 px (2.5 s). The complete operational suite passed: nine backup-control checks, ShellCheck, backup/Restic/update/restore integrations, the original real-server restore rehearsal and the new encrypted migration/login/search/edit/daily-backup/restore/wrong-key/restart rehearsal. Core tests cover note/draft/date/FTS preservation, encrypted database/WAL bytes, wrong keys, ciphertext tampering, reconnects, key permissions/symlinks, no overwrite and partial-file cleanup. Final safeguards add source verification, directory syncing for key durability, encrypted query-cancellation coverage, real read-only plaintext verification, and clean refusal in builds without SQLCipher. Final full Go/race/vet checks and the non-CGO compatibility suite passed; the operational suite was rerun after these changes and passed. No real database key has been generated and no production data/configuration has changed. No commits/tags have been pushed. Production remains v0.7.63 and unencrypted until deliberate activation.

Next: verify the owner-completed root setup, provision the existing owner-held key into private RAM storage, then perform production cutover with a verified encrypted recovery path. Convert retained local plaintext backups deliberately and test recovery with the owner-held key; ask the owner to keep an offline copy. Installing a new binary alone must not be reported as encryption activation. Earlier implementation checkpoint statements below about no generated key or pushed commits are historical; the activation status at the top supersedes them. After stage 1 activation: implement saved Simple mode requirements; optional per-account end-to-end encryption remains later. The terminal/Neovim requests in this session were withdrawn and require no work.

Local UI change — 2026-10-18: replaced the note padlock with a crossed-out pencil in the persistent read-only indicator, note action and quick-action settings. The persistent indicator is icon-only; tooltips/accessibility labels, shortcut catalog, feedback and help describe read-only mode or enabling editing. Existing server-side edit protection is unchanged. Focused real-browser checks passed at 320/1024 px, along with note-lock backend tests and JavaScript syntax checks. Not deployed. Simple mode requirements are saved in ROADMAP for after stage-one encryption.

Encryption plan saved — 2026-10-18: stage 1 is **database encryption and encrypted backups for everyone**, retaining normal account workflows. Stage 2 is **optional end-to-end encryption for the owner's account**, with device-held decryption keys and standard accounts retained for other users. See [ROADMAP.md](ROADMAP.md#offline-access-and-encryption) for scope, migration/recovery requirements and security boundaries. The owner should keep a recovery key offline; automatic server unlocking versus owner-supplied unlocking after restart remains undecided. Stage 1 does not prevent a live server compromise from reading retained notes. No separate encrypted-archive feature is planned. At the initial plan-saving checkpoint no encryption implementation, key creation, data migration or deployment had occurred; see the newer implementation checkpoint above. Production remains v0.7.63.

Deployed **v0.7.63** at https://gnotes.rickd.dev on 2026-10-17. Literal tabs/four-space indentation now displays as ordinary literal paragraphs in older saved notes and Vim/source output, without the “Plain text” code enclosure. The normal editor loads these paragraphs consistently and preserves indentation, line breaks and literal symbols through saving and reopening. Explicit fenced code remains code; use the existing Normal text command inside an already-fenced block to convert it deliberately. No stored notes were rewritten during deployment.

Release source `d201b8e`, annotated tag v0.7.63 and main are pushed. Workflow `39028213203` passed in 3m38s, including Go/race/vet and backup/update/restore checks. The complete local Chromium/server suite passed (87.7 s); focused renderer/browser coverage includes old notes, source preview/save, Vim draft finalization, rich reopening, nested quote/list containers, escaping and explicit-code conversion at 320/1024 px. Standalone editor tests, builds, syntax and diff checks passed. The running binary, all 19 container files and all 19 HTTPS public assets match the release. Live 320/1024 px checks verified raw tabs/spaces load and reopen as literal paragraphs while fenced code and literal characters are retained, using temporary buffers with zero production writes. Public health/SQLite connectivity passed; app/backup-control services and the daily backup timer are active. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.63-20261017T112245Z.db` passed integrity/schema verification. Existing tabs need a reload. Automatic Wasabi scheduling and real Pixel review remain open follow-ups, not work started in this release.

Previously deployed **v0.7.62** at https://gnotes.rickd.dev on 2026-10-17. Actual right-clicks in editable titles, rich text and Markdown source use the browser’s native editing menu in every browser, avoiding the app’s async clipboard read and its possible second Paste confirmation. Displayed-note Dictionary/spelling menus and configurable text shortcuts remain available. Release source commit `1bd9865`; workflow `39025711006` passed the release tests and restore rehearsal.

The archive checksum, running binary, all 19 container files and all 19 HTTPS public assets match the release. The complete local Chromium/server suite passed (90.5 s), along with vet, syntax and diff checks. Live browser checks at 320/1024 px verified trusted right-clicks retain the native menu and selection, then trusted keyboard Paste inserts into isolated title/source/rich fields with zero async clipboard reads and zero production writes. Firefox 155 also passed isolated trusted keyboard Paste checks; its headless driver emitted no OS contextmenu events, so native Firefox menu items were not automated. Health and SQLite connectivity passed; application/backup-control services and the daily backup timer are active. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.62-20261017T104350Z.db` passed integrity/schema verification. Main and annotated v0.7.62 are pushed; reload existing tabs to load the correction.

Previously deployed **v0.7.61** at https://gnotes.rickd.dev on 2026-10-17. Includes the N toggle for browser Vim editing, normal-text indentation preservation, incremental rendering/spelling and deferred serialization, lazy editor controls, superseded-search cancellation, selection retention and Firefox native editing menus. Release source commit `3bd16a9`; workflow `39024517105` passed Go/race/vet, backup/update/restore integrations and the real-server restore rehearsal. The archive checksum and all 19 packaged public files matched the tested checkout before deployment. Running process binary, all 19 container public files and all 19 HTTPS public assets match the release; public health/SQLite connectivity passed. Signed-out live browser checks at 320/1024 px verified lazy Vim loading and real-key Insert/Escape/:w/:wq against a temporary text buffer with zero production writes.

Application and backup-control services and the daily local backup timer are active. The pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.61-20261017T102854Z.db` passed integrity/schema verification; the prior v0.7.56 image remains tagged `localhost/gnotes:rollback-v0.7.61`. Main and v0.7.61 were pushed. The reported repeat of the extra right-click Paste confirmation is addressed in v0.7.62. Real Pixel keyboard review remains open.

v0.7.63 local checkpoint — 2026-10-17: reproduced the remaining “Plain text” wrapper for literal tab/four-space Markdown indentation, including older stored notes and Vim/source output that bypasses rich paragraph serialization. Rendering now converts parsed indented-code nodes into literal paragraphs with nonbreaking leading indentation and explicit line breaks. This is a rendering change, with no database rewrite. Parsed fenced code, list/quote containers and escaping remain intact. The rich editor loads indented Markdown as literal paragraphs, and its content-preservation comparison follows the same rules so older notes can reopen normally instead of becoming fenced code or forcing source fallback. Explicit fenced blocks retain their code formatting; the existing Normal text command converts those deliberately.

Focused renderer/security and browser checks pass: tabs/spaces, deeper indentation, literal HTML/Markdown/entities/backslashes, list/quote containers, old-note display/opening, raw source preview/save/reopening, Vim draft finalization and normal-editor switching, intentional code blocks and Normal text conversion at 320/1024 px. Editor tests, vet, bundle build, syntax and diff checks pass. The complete local Chromium/server suite also passed (87.7 s). Committed as `d201b8e` and pushed with annotated tag v0.7.63. Release workflow 39028213203 and deployment subsequently passed; production is v0.7.63.

v0.7.62 local checkpoint — 2026-10-17: the earlier native-Paste bypass covered Firefox only; actual right-clicks in all editable titles, rich text and Markdown source now retain the browser’s native editing menu. This avoids the app’s async clipboard read, which can open a second browser-owned Paste confirmation. Displayed notes retain Dictionary/spelling actions, and programmatic text-action shortcuts retain their existing menu dispatch. No browser user-agent detection is required. Phone native-selection handling remains intact.

Validation: the complete Chromium/server suite passed (90.5 s), including actual secondary clicks in draft/existing titles, rich text and source at 320/1024 px; rich selection remains highlighted. Existing app text shortcuts, Cut/Copy/Paste insertion and selection-menu navigation checks pass. Go vet, JavaScript syntax and diff checks passed. Subsequently published and deployed as v0.7.62; see the current status above.

v0.7.61 local checkpoint — 2026-10-17: added the requested **N** toggle for browser Vim editing, using pinned CodeMirror 6/Markdown and Replit Vim bindings in a separate on-demand bundle. N sits beside draft/existing-note titles, preserves current source when switching, and remembers the mode per account in this browser. Vim edits Markdown text with Normal/Insert/Visual modes, motions, operators, search and undo/redo. `:w` saves the current note/draft; `:wq`, `:x`, `:q` and Ctrl/Command+Enter save and close/finalize. Autosave remains active, including on quit. Escape stays inside Vim. Existing-note preview and selected/full-source copying work; app formatting shortcuts yield to Vim's own bindings, while save/preview/toggle remain available.

Extracted the existing rich/source binding to shared `mountBoundEditor()` for deferred, cached source reads in both editors. Save, preview, source switching, draft clearing/finalization, failure recovery, page exit and sign-out include Vim. Explicit source-buffer changes retain priority until the next editor change. Vim registers, search/macro history and user mappings reset on sign-out, including when N was already turned off. Mode requests check account/request ownership after async loading; a failed download preserves the current editor/text and permits retry. Rapid/canceled loads and late completions after sign-out cannot enable the wrong mode/account. Rich-source fallback still preserves unsupported formatting when N is turned off. Long notes scroll within the focused editor; source/Normal-mode status remain visible.

Validation: complete `GNOTES_BROWSER_CHECK=1 go test ./... -count=1` passed (server suite 84.7 s). Final focused Vim checks cover the subsequent empty-note validation and sign-out register reset; standalone editor tests, `go vet ./...`, bundle builds, JavaScript syntax and diff checks passed. Focused Vim checks already cover actual key input at 320/1024 px, motions/delete/undo/redo/search, Ex saves, preview, selected copying, long-note scrolling, text-preserving mode changes, latest note/draft page-exit capture, reload preferences, failed-save recovery, empty-note validation and account/register isolation. Loader checks cover failed downloads, retry, cancellation, rapid toggles and sign-out during loading. The Vim build generates bundled dependency license notices beside the asset for release packaging. No server process or external runtime service was added. Local commit/tag workflow continues with v0.7.61; no push or deployment performed. Latest documented production remains v0.7.56; real Pixel keyboard review remains open.

v0.7.60 local checkpoint — 2026-10-17: reproduced manually indented normal-editor paragraphs serializing as four-space Markdown code blocks. Paragraph serialization now preserves leading spaces/tabs as nonbreaking indentation, including hard-break lines and text across formatting marks. Conversion occurs only at the cached serialization boundary; the live document, typing/undo path, inline-code text and explicit code-block serialization are retained. Source-mode Tab uses the same normal-text indentation outside explicit fences and list markers. The shared fence scanner retains backtick/tilde fence lengths; context checks use the full source line even with the caret at its beginning. No server rendering rules or existing stored notes were rewritten. The browser editor bundle was rebuilt.

New 320/1024 px browser regressions cover ordinary indentation through real server preview/save, rich/source reopening, draft finalization, formatting preservation and explicit code-block commands/labels. Source checks cover Tab/Shift+Tab selection, backtick/tilde fences, short nonclosing fences, text after closed fences, list nesting including a line-start caret, and trailing selected newlines. Validation: full `GNOTES_BROWSER_CHECK=1 go test ./... -count=1` passed (server suite 80.3 s). Final focused input, indentation, preview/size and deferred-read browser checks passed after the line-start caret adjustment (4.9 s). Standalone editor tests, `go vet ./...`, JavaScript syntax and diff checks passed. Local commit/tag workflow continues with v0.7.60; no push or deployment performed. Production remains at the latest documented v0.7.56.

Requested follow-up: an **N** button for Neovim. Clarification is pending on whether the user wants Vim-style browser editing or an actual Neovim connection; no implementation has begun for that feature.

v0.7.59 local checkpoint — 2026-10-17: note cards now contain only their display/actions markup until opened. Extracted `noteEditorHTML()` creates the title/source fields, rich-editor host, preview and editor buttons on demand using current note data and spelling/toolbar preferences. Closing removes the editor subtree after the existing save/capture and rich-editor teardown. Blocked, locked, archived and missing notes allocate no controls. Editor preferences no longer invalidate every closed card's render snapshot. Existing save delays, API behavior and rich/source bindings are unchanged.

Same-machine synthetic Chromium fixture with 500 notes: hidden title/source fields fell from 1,000 to zero and note-list element count from 46,014 to 37,014 (about 20% fewer). Initial rendering measured 184 ms before and 135–140 ms in focused runs after (roughly 25% less synchronous render work). These are local component samples, excluding network transfer and real-phone performance; warm timings vary and no additional warm-render speedup is claimed. Phone/desktop lifecycle checks at 320/1024 px cover current preferences, selected title/focus, repeated open/close without accumulating controls, rich/source modes, unsupported Markdown fallback, preview reset, and blocked editor entry. Existing incremental-render checks retain rich/source selection and unsaved content through unrelated refreshes.

Validation: complete `GNOTES_BROWSER_CHECK=1 go test ./... -count=1` passed (server suite 82.3 s), including saves, rollback/recovery, previews, menus, shortcuts, locks and request cancellation. The focused lifecycle/render check, `go vet ./...`, inline JavaScript syntax and diff checks passed. Local commit/tag workflow continues with v0.7.59; no push or deployment performed. Latest documented production remains v0.7.56. Next speed candidate: avoid redundant unchanged saves; real Pixel 6a review remains open.

v0.7.58 local checkpoint — 2026-10-17: superseded searches and first-page note loads now cancel immediately instead of waiting for earlier GETs in a 100 ms polling loop. The existing 250 ms typing debounce remains; pending note mutations retain their guards. Each load owns its controller, account/session snapshot, revision and completion generation. Only the current request can publish results, cursor, error/loading controls or post-load UI changes. Remembered/revealed-note requests share cancellation and stage into a request-local map before publication. Pagination rejects cursors from different filters and late old pages. Collection navigation can replace an outstanding search. Stale 401 responses cannot sign out a newer view/session; canceling a server-side authentication lookup does not clear the session cookie.

Cancellation propagates through authentication, single-note and paged recent/search/trash reads, aggregate counts and derived HTML cache writes via SQL contexts. SQLite's existing FULL synchronization, foreign keys and busy timeout are also configured per connection so connection-pool replacement after a canceled transaction retains them. No data migration or durability relaxation was introduced. Phone/desktop regressions at 320/1024 px deliberately ignore transport abort, hold old responses indefinitely, reorder results/errors, delay JSON/error-body parsing, and exercise abort rejection, retry, real debounce, clearing, stale pagination, auxiliary editor restoration, Archive navigation and sign-out. The latest debounced search starts while the old response remains held. Backend checks cover cancellation while the sole database connection is occupied, session-cookie preservation, interrupted cache writes and replacement-connection pragmas.

Validation: final full `GNOTES_BROWSER_CHECK=1 go test ./... -count=1` passed (server suite 78.5 s); `go test -race ./... -count=1`, `go vet ./...`, standalone spelling tests and JavaScript syntax/diff checks passed. Cancellation/reconnection checks also passed three consecutive runs. README documents the request-lifecycle contract and focused checks. Local commit/tag workflow continues with v0.7.58; no push or deployment performed. Latest documented production remains v0.7.56. Remaining speed candidates include lazy editor controls and avoiding redundant unchanged saves; real Pixel 6a review remains open.

v0.7.57 release checkpoint — 2026-10-17: includes incremental note-list rendering and spelling decorations, deferred/cached Markdown serialization, shared rich/source-buffer synchronization, Firefox native Paste handling, retained selection in custom text menus and the shorter browser-menu hint. Local desktop component benchmarks and validation commands are recorded below. The complete Go/Chromium suite, standalone spelling tests, Go vet and JavaScript syntax/diff checks passed. This checkpoint includes the previously saved project handoff/roadmap notes. Production remains at the latest documented v0.7.56; this release has not been pushed or deployed.

Local performance stage 2 — 2026-10-17 (not committed or deployed): rich draft/note editors now schedule existing autosave timers through `onDirty` without serializing Markdown on ordinary text edits. Serialized Markdown is cached by immutable document identity and read synchronously at autosave, immediate close/save, preview, source-mode switch and page-exit boundaries. The shared `mountRichInput()` binding preserves an explicit source-buffer edit made after the last rich edit; a later rich edit takes precedence again. Save availability uses cached content detection, with exact serialization for formatting-only cases where empty headings, code, lists or quotes have different output rules. Existing eager adapter callbacks remain supported. No autosave delays, API semantics or server durability settings changed. The checked-in browser bundle was rebuilt.

Synthetic desktop browser measurement: in a 500-paragraph document with hidden DOM and spelling disabled, median edit handling fell from roughly 1.0–1.2 ms with eager serialization to 0.1–0.2 ms with deferred reads. A 25-edit burst performed zero Markdown serializations while typing, then one on the first explicit read; repeated reads and selection changes reused it. This is an isolated adapter measurement, excluding visible layout, network saves and real-phone performance. New browser checks cover cache invalidation on reset, whitespace/formatting-only content, immediate Save, preview, source switching, explicit source priority, page-exit capture of both active note and draft, and immediate draft finalization. The complete Go/Chromium suite passed after correcting the edge cases exposed by the new checks (`GNOTES_BROWSER_CHECK=1 go test ./... -count=1`, server suite 74.8 s). Standalone spelling tests, Go vet, JavaScript syntax and diff checks also passed. README documents the source-binding/read contract and reproducible validation. All earlier local performance, clipboard/menu and saved roadmap edits remain uncommitted; no release or deployment performed.

Local performance stage 1 — 2026-10-17 (not deployed): extracted keyed note-list reconciliation into `public/note-list.js` and spelling decorations into `web/spelling.mjs`. Unchanged cards remain attached; changed cards alone are rebuilt and decorated. Paging, pinning/removal, selected text and active rich/source editors retain unrelated DOM state. Date formatters are reused with a single time-zone snapshot per list render. Tag aggregates refresh on first-page server loads instead of every local render or appended page. Spelling decorations persist through cursor/focus changes and map through edits, rebuilding affected textblocks; settings/built-in-name changes trigger a full refresh. Actual step ranges cover insertion/deletion of identical paragraphs as well as semantic content differences. The checked-in editor bundle was rebuilt.

Desktop synthetic measurements, same machine and fixture: 500-note unchanged renders fell from about 363–372 ms to 6–8 ms; one-title changes from 336–359 ms to 6–8 ms. First rendering of 500 notes measured 340 ms before and 180 ms after in the cold comparison. Repeated local renders made zero tag requests (previously one each). For a 500-paragraph/228,000-character document with bundled names, isolated spelling selection/decorations fell from 46.4 ms to 0.006 ms and single-character edit/decorations from 45.4 ms to 0.25–0.35 ms. These are local component timings, excluding network transfer and real-phone performance; the spelling benchmark also excludes Markdown serialization and DOM layout. Remaining performance candidates include Markdown serialization/autosave work, lazy editor controls and superseded-search cancellation.

Validation: full `GNOTES_BROWSER_CHECK=1 go test ./... -count=1` passed (server suite 76.6 s); final rebuilt-bundle focused checks for names, Dictionary/clipboard, optimistic saves/rollback, editor preview/size and incremental rendering also passed. Five standalone spelling tests cover selection reuse, splits/joins, inline/block code, undo/redo, randomized edits, identical-paragraph insertion and preference/index invalidation. `npm run test:editor`, `npm run bench:editor`, `go vet ./...`, inline/external JavaScript syntax and diff checks passed. README documents the new modules and reproducible checks. No release, commit or deployment performed; prior local clipboard/menu changes and saved roadmap edits are retained.

Local selection fix — 2026-10-17 (not deployed): mouse-opened custom text menus retain editor focus so selected text stays highlighted. Arrow keys can enter the menu; Escape closes it and restores editor focus without closing the note. Keyboard-opened menus retain immediate menu focus. Focused Dictionary browser regressions passed at 320/1024 px, including actual rich-editor secondary clicks on selected text, unchanged DOM/editor selections, arrow/Escape navigation, source selection/focus and existing clipboard actions. JavaScript syntax and diff checks passed. The context-menu hint is now “Browser menu: Shift + right-click”.

Local Paste fix — 2026-10-17 (not deployed): Firefox editing fields now retain the native right-click menu, allowing Paste in one click rather than invoking `navigator.clipboard.readText()` and Firefox's extra Paste confirmation. Rich text, Markdown source, draft fields and note titles are covered; displayed notes retain the custom Dictionary/spelling menu. Chromium's custom menu remains available. Focused Dictionary browser regressions passed at 320/1024 px, including simulated Firefox menu routing and existing Cut/Copy/Paste coverage; JavaScript syntax and diff checks passed. Actual Firefox UI was not exercised.

Updated: 2026-10-17

Session saved — 2026-10-16: reviewed the project structure, repository status, overview and saved priorities on `main`. Latest documented production release remains v0.7.56; production was not rechecked this session. No implementation, tests or deployment were performed. Existing progress/roadmap edits were preserved. The user requested saving progress and future steps and ending the session.

Suggested next session: test v0.7.56 on the Pixel 6a, focusing on text selection, keyboard/editor behavior, note locking and offline reading/manual refresh; reproduce and fix the biggest friction found. Then finish encrypted off-server backup activation and failure alerts, followed by extracting inline scripts/styles and tightening CSP. Editable tables remain a possible editor feature after reliability/security work. The fuller backlog below remains available. These are saved suggestions, not authorization to start work; wait for the user's next request.

Session saved — 2026-10-11: all requested implementation is deployed through v0.7.56; no code change or deployment is pending. The latest user question was how offline notes work. Explained Profile → Offline reading: while online and signed in, choose and confirm an offline passphrase of at least 12 characters, consent to encrypted device storage, then Save offline copy. Bookmark `/offline.html` and unlock with that passphrase when disconnected. The snapshot includes active/archived notes, Favorites and tags; excludes recycled notes and unfinished drafts. It is read only, stored separately per browser/device, and requires manual Refresh saved copy while online for new changes. Signing out removes it; hiding the page or five minutes of inactivity locks the reader. No offline setup was performed for the user and no offline feature changes were requested. Resume from the deployed release; do not infer permission to begin the proposed follow-ups below.

Deployed **v0.7.56** at https://gnotes.rickd.dev on 2026-10-11. Persistent note Lock/Unlock protects title, text, checklist items, tags and color on the server. The muted unlock indicator remains accessible in all densities with note tools hidden; Lock is available in Quick actions and Keyboard shortcuts. Locks survive archive/recycle/recovery and JSON/encrypted/ZIP transfers; format v4 accepts versions 1–3. Cross-window lock rejection retains pending edits and unlock reopens them for saving. Expanded note menus are clamped to the viewport and render above note bodies.

Full local Chromium/server regression passed (71.1 seconds), along with standard Go tests, race, vet, JavaScript syntax and diff checks. Release workflow **38113033260** passed all release checks and the restore rehearsal. Running binary and public assets match the release; application/helper services and public health are healthy. Production migration has the non-null locked column. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.56-20261011T045805Z.db` passed integrity/schema verification. Local preview restarted at http://127.0.0.1:8080 with the new backend/migration; existing local credentials were preserved. Main pushed; no pending deployment.

Watchtower follow-up — 2026-10-11: the running local checker already reloaded the plain-text Gnotes health expectation while restart was being checked. Fresh manual check `dc7ed0488eaeabfad4e11cf821a9397a` passed for the site and `/api/health` (HTTP 200). Historical results were retained; no Gnotes health endpoint change was made.

Deployed **v0.7.55** at https://gnotes.rickd.dev on 2026-10-11. Includes user-defined keyboard shortcuts under Profile, content-sized vertically centered wide note editing, Escape save/close, default-edit Markdown preview, Tab indentation, adjacent URL/link fixes, compact Controls/font rollup, Profile/context icons, Cut, larger spaced editor buttons and subtle scrollbars. Shortcuts have searchable groups, recording/conflict validation, clear/reset, account/browser persistence, focused-note/item targeting and direct selected-text Cut/Copy/Paste/Dictionary/Ignore actions. Existing confirmation and save-failure recovery flows remain in use.

Release workflow **38107152284** passed Go tests/race/vet, Python backup tests, ShellCheck, backup/update/restore integrations and the real-server restore rehearsal. The full local Chromium/server suite passed (65.6 seconds), followed by final direct-selection shortcut checks at phone/desktop sizes plus editor/shortcut regression checks. Running binary and public index/shortcut/rich-editor/dictionary files match release/local hashes. Application and backup-control services are active; public/private health passed. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.55-20261011T030726Z.db` passed integrity and schema verification. The existing Wasabi egress fix is now included in the release; helper hashes match and automatic Wasabi scheduling remains disabled. Local DB and credentials were excluded. Main is pushed; no pending deployment.

Additional requests — 2026-10-11: short-note modal stays wide, sizes to content and centers vertically; long notes fill the available height and scroll. Source mode resizes on switching. Escape saves/closes from source, rich and preview with nested-dialog priority and existing failed-save recovery. Added Profile → Keyboard shortcuts with a searchable grouped action catalog, key recording, conflict and reserved-key validation, clear/reset, browser/account persistence and focused-note targeting. Actions reuse existing controls and confirmations; display values receive focus for keyboard adjustment. v0.7.53 was not deployed: release workflow 38104689676 stopped at ShellCheck SC2155 in the Wasabi fixture; split assignment/export for v0.7.54. v0.7.55 adds direct selected-text shortcuts before deployment. Before deployment, production remained v0.7.52. Full Chromium/server suite passed, standard Go/race/vet checks passed outside the restricted socket sandbox, and ShellCheck plus the local Restic integration passed. Focused checks cover shortcut recording/conflicts/search/clear/reset, account isolation, browser reload persistence, code-language execution, and long/short rich and source sizing. Final full Chromium/server regression run also passed after source flex sizing and fallback corrections (65.6 seconds).

Context menu refinement — 2026-10-11: added Cut ahead of Copy/Paste, with softly colored SVG icons for all five text actions and simpler row styling. Cut requires a selected editable range and successful clipboard writing, preserves native/rich Undo, and rejects stale documents/values, hidden or disconnected fields and account changes before deletion. Clipboard failures leave text intact. Expanded Dictionary browser checks pass at 320/1024 px for rich/source/title Cut, clipboard content, Undo, denied writes, delayed writes with newer edits, icons/order and read-only restrictions. Preview/size/menu regression checks and standard Go tests pass. The complete browser suite also passed after the preceding preview/Profile-menu/button changes. Local assets are served immediately; hard refresh the local page to load the updated JavaScript and styles. No deployment performed.

Local review refinements — 2026-10-11: corrected the screenshot-reproduced preview offset caused by inheriting the saved-note centered column. Modal preview now matches the editor width and left edge, with independent scrolling and no Compact/Titles clipping or fading. Added softly colored SVG icons to Profile menu actions and expandable sections. Formatting now has a 48 × 44 px minimum button; Preview/Format/Save have 16 px spacing and at least 44 px control heights. Browser regressions verify preview alignment in all three note densities, button sizes/gaps through 1920 px and icon-menu overflow on phone/desktop. Local preview is running at http://127.0.0.1:8080; these changes remain undeployed.

Local changes prepared — 2026-10-11 (not released or deployed): Tab/Shift+Tab now indent/outdent lines in rich and source editors, with list nesting and rich-editor undo. Fixed reproduced link-boundary inheritance: typing a second URL after an existing link no longer extends the first link across both URLs. Saved links still open normally; Shift-click opens the note for editing. Rich-editor clicks place the cursor; Ctrl/Command-click opens the address, and the Link dialog includes Open link. The note editor now uses the available desktop/tablet viewport with 16 px margins; phone keyboard/navigation sizing is retained. An eye/pencil icon toggles the current unsaved text between editing and rendered preview; reopening defaults to editing. Preview uses the existing safe server Markdown renderer through an authenticated, CSRF-protected, bounded, no-store endpoint without writing notes; stale responses cannot replace a later preview or another account's UI. Preview requires a connection. Notes, code blocks and editor scrollbars are thin and muted. Controls now groups New note box, Favorites, Link underlines and Spellcheck in two compact rows, with font/size/height controls under a collapsed Fonts & text section. Existing preference IDs and persistence remain in use. README and Help describe the new controls.

Validation: complete Chromium/server suite, `go test ./...`, server race checks, `go vet ./...`, editor bundle build, inline JavaScript syntax and diff checks passed. New regressions cover the original merged-link failure, link navigation/editing, indentation/reopen/undo/list nesting, compact Controls at 320/1024 px, editor sizing through 1920 px, source preview/tables/unsafe markup, stale preview requests, saving from preview, and default edit mode on reopen. Endpoint tests cover authentication, CSRF, method/input/size rejection, safe rendering and no note writes. Production remains v0.7.52; include the previously installed Wasabi egress fix in the next release as noted below.

Session saved — 2026-10-10: production app remains v0.7.52. Installed an operational backup fix directly on Kagoya: routine replication now verifies the local database, uploads it, and runs a metadata-only `restic check`. It no longer downloads the entire repository or restores the latest snapshot on every run. Setup explicitly requests `GNOTES_VERIFY_RESTORE=1` and retains latest-snapshot download/hash/database verification. Updated helper messages, service description, operations documentation and regression coverage. Real Restic integration and all eight backup-control tests passed; diff checks passed. Installed replication/helper hashes match local source, remote syntax checks passed, systemd was reloaded and the backup-control service restarted successfully. The Wasabi timer remains disabled; no scheduled runs were recorded. These host changes are newer than the v0.7.52 release package and must be included in the next release so an updater does not reinstall the previous behavior.

Wasabi investigation: the email is an Egress Monitor anomaly notification (last 24 hours at least 50% above the largest daily egress in the prior month), not proof of a free-egress-policy breach. The supplied October 8 CSV reports storage only, totaling 58.4 GB active; the invoice contains storage/minimum-storage charges, not egress totals. Gnotes' disabled daily timer was not the source. Workstation Backrest logs show metadata-only checks and a Pictures restore on September 29; attribution requires the warning timestamp and actual egress statistics. User moved on from this investigation; do not resume it unless requested.

Next development work (proposed order; no new feature implementation started):

Future plans explicitly saved at the user's request on 2026-10-11 and synchronized with [ROADMAP.md](ROADMAP.md). Completed editor, shortcut and lock work stays complete; the priorities below are future work.

1. Verify the current release on the Pixel 6a: native selection, keyboard/editor controls, menus, shortcuts, note locking, imports/exports and recovery flows in the supported browsers. Check offline setup, disconnected reading and manual refresh on a real device. Reproduce problems before changing behavior.
2. Finish off-server backup activation through the existing wizard with the chosen credentials; add stale/failed-backup and service health alerts after selecting a destination. Plan occasional restore/integrity tests within an explicit egress budget.
3. Extract inline scripts/styles into versioned static assets and tighten CSP by removing `unsafe-inline`.
4. Review existing export/deletion coverage, then complete full account data export and self-service account deletion.
5. Add administrator MFA and recovery codes; retain audit logging and retention work from the roadmap.
6. Consider scoped editor improvements, especially editable tables, after reliability/security work.

Also pending: verify the recovery email and an actual password-reset email. No additional deployment or development is authorized by this handoff alone.

v0.7.52 deployed: backup feedback is shown beside wizard/action controls with persistent errors, visible progress and explicit success/failure colors. Status polling no longer clears rejected-request messages. Empty-password validation keeps unsubmitted credentials; Run/Enable/History require configured storage and duplicate submissions are guarded. Recovery/download/setup/scheduling controls now have colored SVG icon buttons. Profile expands to 1200 px on wider screens while retaining phone sizing. Chromium checks at 320/1024 px passed for missing/wrong passwords, error persistence after a completed status refresh, successful submission, secret clearing, disabled unconfigured controls, icon/color distinctions, width and existing recovery downloads. Python Restic/rollback/outcome tests passed; release workflow 38031974204 passed all checks and restore rehearsal. Source/release/public page and installed/packaged helper hashes match; updater verified the running binary, app/control services and public health passed, and pre-update archive `gnotes-pre-v0.7.52-20261010T064835Z.db` passed integrity/schema checks. Worker was idle before restart and now returns explicit outcome state. No credentials or successful setup have reached the worker yet; Wasabi remains unconfigured and daily scheduling disabled. Before this fix, the failed click produced no backup-control reauthentication counter or worker action, and a temporary in-container Go probe verified the private socket connection. The precise rejected browser request was not captured; the new UI keeps its error visible on retry.

Prepared v0.7.52: backup feedback now appears beside wizard/action buttons, with persistent client errors that status polling cannot erase, visible working/success/failure styling and a progress spinner. Empty-password validation retains unsubmitted storage credentials; repeat submissions are guarded and Run/Enable/History stay disabled until storage is configured. Backup controls and recovery downloads have distinct colors and inline SVG icons. Profile now expands to 1200 px on wider displays. The production control worker had received no setup request, and a temporary Go diagnostic inside the app container successfully called its private Unix socket; cloud access cannot be assessed until credentials reach the worker. Helper reports explicit operation outcomes for accurate feedback. Production remains v0.7.51 pending release.

v0.7.51 deployed: Profile now expands to 860 px on wider screens, centered with 16 px minimum margins above the 560 px phone breakpoint. Existing phone sizing remains in effect. Profile/wizard browser checks passed at 320/1024 px, and release workflow 38028418313 passed all checks and the restore rehearsal. Source, packaged and public page hashes match; updater verified the running binary. App and backup-control services are active, health passed, and pre-update archive `gnotes-pre-v0.7.51-20261010T054533Z.db` passed integrity/schema verification. Wasabi remains unconfigured on Kagoya with its daily schedule disabled: the first backup used workstation credentials, and the user still needs to supply the chosen backup key through Test backup & save settings. Run now requires successful setup but does not require the daily timer to be enabled.

Prepared v0.7.51: widen the Profile modal to a maximum 860 px above the phone breakpoint, centered with at least 16 px side margins. This gives profile information and the backup wizard more room on desktop/tablet displays. The existing phone layout remains in effect. Production stays v0.7.50 pending release.

v0.7.50 deployed at https://gnotes.rickd.dev: Account → Profile → Whole-site backup dashboard now includes the four-step Wasabi setup wizard, generated folder-scoped permission policy, private credential entry, verified upload/restore test, status/history and password-protected enable/resume/run/pause/stop controls. Release workflow 38027460741 passed Go tests/race/vet, Python real Restic/rollback tests, shell integrations and restore rehearsal. Focused Chromium wizard and recovery-download checks passed at 320/1024 px. Source, release and public page hashes match; updater verified the running binary. The non-root control service is enabled and active with a mode 0600 Unix socket in a mode 0700 directory; the socket directory and existing recovery directory are mounted read only in the app. Installed and packaged helper hashes match. Public health passed; both new endpoints return 401 without authentication. Pre-update archive `gnotes-pre-v0.7.50-20261010T053028Z.db` passed integrity/schema verification. Original Quadlet is retained in the v0.7.50 staging directory for rollback. No Wasabi credentials have been copied to Kagoya; the timer remains disabled and the wizard correctly reports setup needed. The user can now supply the chosen backup identity through the wizard, test it, download the current whole-site recovery file and enable daily replication. The first real Wasabi upload through this new wizard and external alerts remain pending.

Prepared v0.7.50: admin Profile now includes a whole-site backup dashboard and four-step Wasabi setup wizard. It generates a folder-scoped policy, accepts programmatic backup credentials, and saves a destination only after a fresh backup upload and full restore verification. A private non-root Unix-socket helper keeps credentials outside the app and exposes fixed scheduling/run/stop/history actions. Current-password, role, CSRF, persistent limits and post-password session checks protect mutations. Failed repository probes preserve existing credentials; publication failures restore old settings and schedule. Site encryption keys remain stable across location changes; repository creation requires explicit consent. Regular users retain personal downloads only. Backend authorization, real Restic setup/restore, credential handling and phone/desktop browser flows are tested. Wasabi administrator bucket/user creation stays in its console. Production remains v0.7.48 pending release; no broader storage credentials have been installed and daily Wasabi remains disabled pending the user completing the wizard.

Release v0.7.49 did not publish or deploy: workflow 38027255978 passed Go tests/race/vet, then the real Restic setup fixture failed because Ubuntu 24.04 ships an older Restic without the distinct missing-repository exit code. The fixture now explicitly initializes its local repository before exercising the real configure/upload/check/restore path; missing-repository consent remains covered separately. Kagoya has Restic 0.18.1 and the current wizard implementation is unchanged. The corrected package is v0.7.50.

Daily Wasabi activation preparation on 2026-10-10: installed Ubuntu-packaged Restic 0.18.1 rootlessly at `~/.local/bin/restic` on Kagoya; installed the current user service/timer and passed `systemd-analyze --user verify` plus daemon reload. Created and integrity/schema-verified fresh local archive `gnotes-daily-20261010T041839Z.db.gz`. Server timezone is Asia/Tokyo and user lingering is enabled; the existing `gnotes-podman-backup.timer` remains active. The Wasabi timer is installed but disabled, pending an explicit credential choice. The second local Wasabi profile also denied IAM user creation, so neither connected profile can provision a dedicated gnotes identity. Asked whether to install the existing broader backup key or wait for a dedicated key created in the Wasabi console. No storage credentials were copied and no off-server service was run during this preparation. Proposed replication remains 04:15–04:30 JST daily. Application health passed; production stays v0.7.48.

v0.7.48 deployed at https://gnotes.rickd.dev: Account → Profile → Backup & recovery now offers personal recovery keys and encrypted note backups to every account, plus the admin-only whole-site Wasabi recovery file. Current-password verification is required for each download. Personal backup restoration is available through Export & import with a separate key-file selection; independent keys, nonce uniqueness, account isolation, wrong-password/CSRF/role rejection, persistent attempt limits, tampering, metadata preservation and account switching during decryption are tested. Release workflow 38021895488 passed all checks, backup replication integration tests and the restore rehearsal. Release/running binary, local/packaged/public browser page, installed replication helper and local/server recovery-file hashes match. Service/public health passed, and the public download endpoint returns 401 without authentication. The whole-site recovery file is mode 0600 in a mode 0700 directory and mounted read only at `/run/gnotes-backup`; no Wasabi access credentials were copied to Kagoya. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.48-20261010T035714Z.db` passed integrity/schema verification. A rollback copy of the original Quadlet is retained in the v0.7.48 staging directory. The feature is committed, pushed and deployed. Automatic Wasabi replication is still disabled (no active Wasabi timer); the dedicated-versus-existing storage-key choice and alert channel remain open. Real-device Profile download review remains open; automated Chrome browser checks cover 320/1024 px.

Release v0.7.47 did not publish or deploy: workflow 38021680093 passed Go tests/race/vet but its older ShellCheck reported SC2015 on the backup-directory guard. The equivalent explicit `if` guard fixes compatibility. The same tested Profile feature is being packaged as v0.7.48; production remains v0.7.46 pending successful release and deployment.

Prepared v0.7.47: Account → Profile → Backup & recovery offers personal recovery-key and encrypted-note-backup downloads for every account, plus an admin-only whole-site Wasabi recovery-key download. Downloads require current-password verification, CSRF and a live session, with persistent attempt limits and no-store responses. Personal keys are independently random, stable across downloads and stored in a new account-owned `backup_keys` table; encrypted note snapshots preserve active/archive/recycled notes and transfer metadata. Export & import decrypts `.gnotes-backup` files with the selected personal key before importing through the existing transaction/duplicate controls. Wrong keys, tampering and account switches during decryption are rejected. Full Go tests, server race checks, vet and the complete Chromium/server suite passed; focused browser checks at 320/1024 px also passed after final session/tampering refinements. Wasabi replication local-repository round-trip/rejection tests, updater integration tests, JavaScript syntax, ShellCheck and diff checks passed. Site recovery-file mount and release deployment are next; production remains v0.7.46 until verified below. Wasabi automatic scheduling and alerts remain pending their existing credential/channel choices.

Wasabi selected and first all-account off-server backup completed on 2026-10-10. Today's Kagoya local backup job succeeded; the newest scheduled archive passed integrity/schema verification. A fresh backup `gnotes-daily-20261010T030405Z.db.gz` was then created and uploaded from this workstation to a new, independently encrypted Restic repository at `s3:https://s3.ap-northeast-2.wasabisys.com/arcomain-backup/gnotes`. Repository ID prefix `9b79849108`; snapshot `2aecce09`, host `kagoya-gnotes`, tag `gnotes`. Full `restic check --read-data`, downloaded-archive SHA-256 equality and restored database integrity/schema verification all passed. A random dedicated encryption password and restore details are in the private, Git-ignored `backups/gnotes-wasabi/gnotes-backup-recovery.env` (mode 0600). It unlocks all accounts; Wasabi access credentials are required separately and are not included. No credentials were copied to Kagoya. Replication script, user service/timer, restricted-prefix IAM policy, release packaging and local Restic integration tests are prepared; tests cover round-trip recovery, wrong passwords, stale and corrupt archive rejection. The nonsecret helper is installed on Kagoya, and staged service/timer files passed `systemd-analyze --user verify`; neither unit was activated. Automatic replication is not enabled: the current Wasabi identity was denied IAM policy inspection, and the user's choice between a dedicated gnotes key and installing the existing broader bucket key is pending. Alert destination also remains pending. Application release is unchanged at v0.7.46; operational edits have not been committed or pushed.

Pixel 6a verification on 2026-10-10: Chrome loaded the deployed signed-in application at a 411 px viewport. With the real Android keyboard open, the visual viewport shrank from 784 px to approximately 403 px; bottom navigation, Profile and Controls remained inside the visible area above the keyboard. New note collapse persisted after reload and was restored to its original expanded state. Manage notes opened with Delete all notes inside it and reset closed when Account closed; no deletion was invoked. Offline reader checks used the unchanged local reader assets on an isolated localhost origin with two synthetic notes, leaving production notes and device copies untouched. With airplane mode enabled and the test server disconnected, reload opened the locked reader; unlocking, local search, Archive and Favorites filtering, read-only rendering, and explicit locking passed. Wrong-passphrase rejection, encrypted record fields and the four-asset cache allowlist also passed. The initial synthetic fixture had an invalid string owner ID; correcting it to the server's integer schema resolved the fixture failure. Sample storage/cache/worker and temporary forwarding were removed afterward, airplane mode restored off, and Chrome returned to production. Other phone browsers, focused existing-note editing, populated-draft collapse, and a real-account offline snapshot remain unverified. No application changes or deployment were needed.

Session saved at user sign-off. All requested work is committed, pushed and deployed through **v0.7.46**, with no pending implementation or deployment. Resume from this release. This session delivered keyboard-aware phone navigation, draft retries and clearer failures, two-column note-action controls with icons, the direct New note collapse arrow and “Show new note box” label, matching opening-screen/header branding, opt-in encrypted offline reading, and Account → Manage notes → Delete all notes. The user explicitly restricted offline capability to **reading only for now**; do not add offline editing or synchronization without a new request.

Next follow-ups: real Pixel checks for keyboard/navigation, collapse persistence, the Manage notes submenu, and saving/unlocking/searching an offline copy with airplane mode enabled; watch for any repeat draft-save failures (the original live error was not independently reproduced); choose encrypted off-server backup storage and alerts; verify a real admin recovery-email/reset flow. These follow-ups remain open and have not been started as new implementation work. Offline setup is per browser/device, uses a separate passphrase and manual refresh, and explicit sign-out removes the device copy. Read README and SECURITY before changing its storage or revocation behavior.

v0.7.46 deployed at https://gnotes.rickd.dev: moved “Delete all notes” out of the main account Data actions into the closed-by-default Account → Manage notes submenu. Closing the account menu also closes this submenu. The submenu is hidden with no active notes or in Favorites; the existing recycle-bin confirmation workflow remains in place. Existing bulk-removal and Favorites/layout browser checks passed at phone/desktop widths, along with JavaScript syntax, submenu markup and diff checks. Release workflow 37931041588 passed all checks and restore rehearsal. Running binary, packaged page and public files match; service and public health passed. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.46-20261009T123840Z.db` passed integrity and schema verification.

v0.7.45 deployed at https://gnotes.rickd.dev: opt-in offline reading under Account → Offline reading. Active/archive notes, Favorites and tags are saved as an encrypted device snapshot, with a separate offline passphrase and manual online refresh. Reading uses text display, local search and collection filters; no offline editing or write synchronization. IndexedDB contains only ciphertext/crypto parameters, and the worker caches only four public reader assets. Network/5xx fallback opens the locked reader; wrong passphrases, failed refreshes, account isolation, recycled-note exclusion, sign-out cleanup, cross-tab locking and stale-save prevention are covered by browser/backend tests. The complete Chromium/server suite, standard Go tests, race checks, vet, JavaScript syntax and diff checks passed, followed by focused offline checks after final UI/fallback refinements. Release workflow 37927161230 passed all release checks and restore rehearsal. The running binary, packaged browser assets and all public reader files match local/release hashes. Service/public health passed; the snapshot endpoint returns 401 without authentication and no-store caching headers. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.45-20261009T120452Z.db` passed integrity and schema verification. User scope is offline reading only; no offline editing is authorized. Real phone testing remains open. See README and SECURITY for setup, storage/locking behavior and offline revocation limits.

v0.7.44 deployed at https://gnotes.rickd.dev: the “gnotes” logo beside “Opening notes…” now shares the main header’s styling, including font, color, shadow, and responsive size. Phone/desktop Chromium checks verify the computed styles match. Release workflow 37917574824 passed all checks and restore rehearsal. The running binary and public page match the package; service and public health checks passed. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.44-20261009T114924Z.db` passed integrity and schema verification.

v0.7.43 deployed at https://gnotes.rickd.dev: user confirmed the phone bottom menu is good but reported it being covered by the keyboard and an intermittent “Draft save failed” message. The phone navigation now follows the visual viewport above the keyboard; Controls/Profile panels and the focused editor fit the available space. Quick note actions use two columns with icons on phones and desktop. “New note area” is renamed “Show new note box.” A small arrow beside “New note” collapses/reopens the writing box directly, preserves its draft without finalizing it, and remembers the existing per-account browser preference. Draft writes retry transient network/408/429/5xx failures with bounded backoff and on reconnection; conflicts and validation failures remain explicit and do not automatically retry. Stale queued writes and results are guarded by session token and draft version. The original reported live failure has not been independently reproduced or attributed to a specific server response. Regression coverage is in `draft_browser_test.go` and `favorites_browser_test.go`; real phone keyboard review remains open. Validation passed: complete Chromium/server suite (including the new arrow/draft/keyboard checks), `go test ./...`, server race checks, `go vet ./...`, inline JavaScript syntax and diff checks. Release workflow 37913204505 passed all checks and the restore rehearsal. The running binary, packaged and public browser files match; service and public health checks passed. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.43-20261009T101309Z.db` passed integrity and schema verification. Production is v0.7.43.

Previous handoff (before the local work above):

Session saved at user sign-off. All requested work is deployed through v0.7.42, with no pending code or deployment. Resume from this release. Real-phone confirmation of the latest layout remains open. Recommended next priorities: test the phone navigation, persisted New note area toggle, Favorites/date actions and Paste on the Pixel; configure encrypted off-server backups and alerts; verify a real recovery-email/reset flow; define database/search-index/backup handling before promising secure deletion. These follow-ups have not been started or authorized as new implementation work. The user asked whether deletion was secure and accepted the explanation that ordinary app deletion is not secure erasure; no deletion changes were requested.

v0.7.42 deployed: https://gnotes.rickd.dev. Favorites appear only in their collection by default, with an optional Controls → Appearance setting to show them in main and Archive. The Favorites banner has compact search/category fields and no visible category label. Date headings offer a spaced diamond between Fold and Recycle, affecting the complete date across pages with timezone-aware boundaries. Phone navigation (up to 560 px) stays at the bottom, with Profile on the right; tablet/desktop retain the header. New note area visibility persists per account in the browser. Right-click Paste works in editable rich text, source, and titles; deletion behavior remains unchanged and does not promise secure erasure.

Validation for v0.7.41 and the v0.7.42 phone-panel refinement: the complete Chromium/Go suite, race checks, vet, JavaScript syntax checks and diff checks passed. Browser checks cover 320/600/1024 px layouts, default Favorites isolation, optional visibility and persisted writing-area controls, date actions in main and Archive, plain-text Paste and clipboard permission failure, and phone/tablet orientation with selection controls above navigation or editor actions. Backend tests cover full date sections beyond one page, account isolation, date boundaries, archive state, idempotence and CSRF.

Deployment: v0.7.42 release workflow 37763310099 passed all checks and the restore rehearsal. Release, running binary, local browser files and public page/script hashes match; service and public health checks passed. Pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.42-20261008T105243Z.db` passed integrity and schema verification. v0.7.41 was the tested feature package; v0.7.42 adds the verified phone panel-height adjustment. No implementation or deployment is pending for this session. Real Pixel testing and the operational follow-ups below remain open.

Previous session saved at user sign-off. All requested changes are deployed through `v0.7.40`; the current changes above are deployed through v0.7.42. Latest preferences: diamond Favorites with icy blue fill and glow strokes; subtle active header icons; Titles tools at 18 px inside 36 px circles; title/tag separation at all widths, with tag-name shortening only on small screens; concise “Height limit” setting. The supplied `tag_trouble.png` showed the overlap that was reproduced at 1024 px and fixed in v0.7.40. User confirmation of the refreshed live layout remains pending; real Pixel checks and the existing operational follow-ups below remain open. Resume from the current deployment rather than redoing releases.

`v0.7.40` deployed: https://gnotes.rickd.dev. Fixed the reproduced Titles-view title/tag overlap above 700 px by using separate flow rows and a 10 px gap at every viewport width. Tag-label shortening remains small-screen-only. The previous regression checked spacing only below 700 px; the expanded check failed at 1024 px before the fix and passes at 320, 600 and 1024 px afterward. Controls now labels the note-height setting “Height limit”; open-menu horizontal overflow checks pass at those same widths. Existing Recovery and untitled-note workflows also passed. Release workflow 37624695308 passed all release checks and the restore rehearsal. Local, packaged, running and public-page checksums match; service and public health checks passed. The pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.40-20261007T134104Z.db` passed integrity and schema verification.

`v0.7.39` deployed: https://gnotes.rickd.dev. Header icons now change with their active states. Archive fills sage and lifts its lid; Search gains an amber lens, reflection and slight tilt while open or filtering; the recycle bin fills muted rose with a small lid shift; Account/Profile fills soft blue when its menu is open. Transitions honor reduced-motion preferences. Titles-view inline icons are 18 px, between the prior ~15 px size and original 20 px, in 36 px circles. Title action spacing follows those smaller buttons. Small-screen tag layout was strengthened: screens up to 700 px use separate title/tag rows with a 10 px gap and explicit previews of at most 10 tag-name characters plus ellipsis. Full names remain in labels, tooltips, stored data and filter values; desktop labels remain complete. Browser checks passed at 320, 600 and 1024 px, plus the existing Dictionary, Recovery and Optimistic workflows. Release workflow 37612820415 passed all checks and the restore rehearsal. Release, running binary and public-page checksums match. Service and public health checks passed; pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.39-20261007T111851Z.db` passed integrity and schema verification.

`v0.7.38` deployed: https://gnotes.rickd.dev. Favorites uses a thin diamond with small glow strokes and icy blue selected color, independent of Pin and Archive. The header opens a collection including active and archived favorites, with search and tag categories. Favorites updates immediately, rolls back failed writes, and survives backup/export/import; older transfer files remain supported. Archived favorites keep tag editing available. Full note text is capped at 360 px by default, adjustable from 160–800 px in Controls → Appearance; long displayed notes scroll within the cap. Rich and Markdown source editors scroll within the editing viewport. Titles-view inline icons match the title size while preserving click targets. On small screens only, Titles-view tags have a 10 px gap below the title and long tag labels are shortened with an ellipsis; stored/filter names remain complete.

Validation: the complete Go and Chromium suite passed, along with vet and diff checks. New browser coverage at 320 px and 1024 px verifies favorite category/text filters, archived read-only behavior and category access, immediate actions with failed-write rollback, height preference persistence, mouse wheel scrolling in rich/source editors, touch scrolling, title-sized icons and mobile tag spacing/truncation. Backend checks cover account isolation, idempotent writes, archived favorites, pagination/search and transfer versions 1–3.

Deployment: release workflow 37604368405 passed all release checks and the restore rehearsal. Release, running binary, and public page/script hashes match; service and public health checks passed. Pre-update backup: `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.38-20261007T100319Z.db`. The post-update backup command also created and verified `/home/rick/apps/gnotes/backups/gnotes-daily-20261007T100335Z.db.gz`. Real Pixel testing remains open.

`v0.7.37` previously deployed: https://gnotes.rickd.dev. PC mouse/trackpad right-click takes priority over touch detection. The three-item Copy/Dictionary/Always ignore menu covers source editors and rich-editor whitespace, with unavailable actions disabled. The editor's bottom-left Copy uses the current highlighted body/source/title text; without a selection it copies the current title and body separated by a blank line. Pointer interactions preserve the selection until Copy reads it.

Done and outside-click close the editor and display edits immediately, with serialized background writes. Pending edits survive reopening and list refreshes; failed saves retain the attempted text, reopen the editor when available, and show a retry message. Single-note pin, color, archive/unarchive, and recycle changes appear immediately and roll back on failure. Bulk moves wait for outstanding edit saves. New delayed-request browser checks cover rapid re-editing, actual persistence, failure/retry, rollback, and blocking bulk archive after a failed edit save. All Go/browser tests, vet, syntax and diff checks passed, including focused checks after the final bulk-save guard. Narrow-screen fixes hide the closed Markdown guide and let the note action row wrap while keeping its menu aligned within the viewport. Release workflow 37592419493 passed all release checks and the restore rehearsal. Release archive, running binary, and public page/script checksums match; service and public health checks passed. The pre-update backup `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.37-20261007T081839Z.db` passed integrity and schema verification. New tests: `cmd/server/optimistic_browser_test.go`.

The v0.7.36 spellcheck additions remain included: search for personal Names and ignored words, lists displayed in batches of 50, JSON export, and JSON/text import. Imports merge without replacing existing entries or name types; validation and server failures preserve the chosen file for retry. Exports include the complete account lists regardless of search filters. Browser checks at 320px and 1024px covered search, pagination, imports, failure/retry, actual downloaded exports, and account isolation. All browser workflows, standard tests, release checks, restore rehearsal, validated backup, live page/style checksums, and health checks passed. Real Pixel 6a verification remains open.

Selected words on phones retain the bottom Dictionary and Always ignore bar above editor Copy/Done controls, with native selection and Copy available. The 15,981 shared names and timezone persistence fix remain included. The pre-update backup is `/home/rick/apps/gnotes/backups/gnotes-pre-v0.7.36-20261006T130004Z.db`.

Phone/tablet orientation checks also passed in Chromium touch emulation: 360×800, 800×360, 768×1024, and 1024×768. Read-view and editor actions stay within the visible viewport and clear of Copy/Done; rotating an existing selection preserves it. These checks require no production code change.

Session handoff: the connected Pixel 6a loaded the live site in Chrome, but native selection and bottom word actions were not verified; screen sleep and blank captures prevented a reliable result. Full device checks remain open. PDF/EPUB previews, the ascending/descending button height, and video thumbnail reports were for other apps; no gnotes changes were made for them.

Remaining:

- Verify the live admin recovery email in Profile and test a real reset email.
- Retest on Pixel 6a browsers.
- Configure encrypted off-server backups and alerts; improve CSP, auditing, and admin MFA.

Details: [ROADMAP.md](ROADMAP.md) · [OPERATIONS.md](OPERATIONS.md). Local: http://127.0.0.1:8080.
