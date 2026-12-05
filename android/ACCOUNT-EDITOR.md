# Account draft editor preview: 0.2.13

This candidate connects the native editor to the existing encrypted account
work/outbox store. It does not submit operations to the server. Installed/device
validation status is recorded in PROGRESS.md.

After sign-in, choose **New account draft** to create a draft for the displayed
account. Open a readable online note and choose **Edit account draft** to retain
and edit its title and Markdown. Existing tags are preserved, not edited here.
The on-device notebook stays separate; its notes are never assigned to an account.

Changes save on this phone through one disk writer. Typing during a transaction
keeps the newest full title/Markdown/tags and saves it next. Back/Done waits for
confirmed saves; a storage failure keeps the newest text in the editor and offers
Retry saving. Unconfirmed text can still be lost if the process/device dies;
full-storage/process-kill release gates remain open. Saved status explicitly says
**Saved on this phone · Not synced**. No network upload or worker starts.

**Account drafts** lists up to 100 unsynced current-dataset draft IDs and review
status, including new notes absent from the server. Titles/bodies are withheld
until explicitly opened with fresh access checks. New drafts are retained even
when empty; explicit discard and richer draft-list presentation are later work.

Opening/creating requires a verified current account/session and connection.
Already-open drafts can keep saving offline. Reopening or returning from the
background rechecks identity and note access before showing editable text.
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

This is the local-save editor checkpoint, not complete two-way editing. Before
primary use, connect explicit synchronization and receipt settlement, editor
feedback for conflicts/restrictions, foreground access-change polling, fully
supported offline creation/reopen, retained-buffer recovery during disk failure,
app-lock and process-death/reboot/migration/full-storage/daily-use checks. This
candidate verifies access on open/resume, not continuously while typing; the
online reader's polling is paused while the editor is open. Do not describe it
as a completed synchronization or daily-use release.

Validation includes JVM save ordering/failure/lifecycle checks and compiled native
checks for offline disk saves, encrypted reopen, tag/frozen-operation retention,
privacy/epoch isolation, stale-base rejection, narrow/large-text fields and the
reader-to-editor entry. Exact execution results are in PROGRESS.md.
