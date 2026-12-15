# gnotes operations

For workstation recovery commands and plain-language troubleshooting, start with
[RECOVERY.md](RECOVERY.md): `gnotes-check`, `gnotes-recover`, and `gnotes-backup-key`.

Production runs on the Kagoya VPS through rootless Podman. The SSH alias is `KG` and uses the `KG` key. The former `hz-sin` systemd installation is separate and does not serve the public domain.

Production is **v0.8.0-rc.27** as of 2026-12-15, release commit `8113a1c`.
This release adds the To-dos view and revision-checked edits to Markdown tasks.
The [official release workflow](https://github.com/rickd-uk/gnotes/actions/runs/49523420090)
passed. The installer verified the encrypted pre-update backup
`gnotes-pre-v0.8.0-rc.27-20261215T112646Z.db`, and the backup passed an independent
integrity and schema check. The running and host binaries match the package
(`d4c553fbb65e7b729cffdf5c540eb308c590103a8ea8184d6c3ef65e15bfbf71`), and all
running browser assets match the package. Public health and the To-dos route's
signed-out 401 passed. The application, backup control service, and local backup
timer are active. The previous image is available as
`localhost/gnotes:rollback-v0.8.0-rc.27`.

Previous deployment was **v0.8.0-rc.26** on 2026-12-05, release commit `1246209`. It adds guarded request-bound Android local recovery authorization (`local_recovery`) while retaining existing privacy/MFA behavior. Official release workflow [47491966328](https://github.com/rickd-uk/gnotes/actions/runs/47491966328) passed all checks and restore/encryption rehearsals. Binary SHA-256 is `87d267d874f1c534d9e8989748a49b4740b20cac9f288d30222df8c38ddfea88`; official archive SHA-256 is `86bf9a54b1fc1d83ec37ad42dcea2f989195ea240dba4a06c9b17a382e87a5cb`. Standard updater validated encrypted pre-update backup `gnotes-pre-v0.8.0-rc.26-20261205T074900Z.db`; live database and backup integrity/schema checks passed, and app/control/local-backup-timer services are active. Prior image is retained as `localhost/gnotes:rollback-v0.8.0-rc.26`. Final audit passed: running/storage binaries and all 31 running/public browser assets match the official package/source; public/internal health pass and the recovery route returns 405/Allow POST. Authenticated proof behavior was verified with synthetic fixtures in the matching source, without submitting real-account proofs. GitHub main/release tag are published; Forgejo synchronization awaits its dedicated SSH key. Retain mobile-aware restore tooling and privacy/MFA-capable rollback images. See PROGRESS.md for deployment evidence and BACKUP-GUIDE.md for recovery steps.

On 2026-11-04, an HTML-only patch fixed **Customize buttons…** immediately closing Controls when clicked from a reading note. At that checkpoint the image was `localhost/gnotes:customize-fix-20261104` and the application binary remained rc.14. That patch is included in rc.15. The original HTML and Quadlet are backed up in `~/apps/gnotes/.releases/customize-fix-20261104`. Browser checks passed at seven widths (320–2560 px), including customization from reading and editing modes and normal outside-click dismissal.

## Backup visibility and recovery controls (deployed v0.8.0-rc.4)

**Profile → Backup & recovery** opens the backup dashboard directly. Personal
backup/key downloads, export/import and a browser-only personal recovery test
remain available in Simple mode. Admins additionally see local daily archives,
local and Wasabi schedules, last job results, encryption policy/key availability,
and named, dated recovery-test evidence. Unknown/unconfigured/unavailable states
are explicit. A recent archive is not presented as proof of successful recovery.

Local controls operate only on `gnotes-podman-backup.service` and its timer;
Wasabi controls operate only on `gnotes-wasabi-backup.service` and its timer.
Actions retain current-password, admin-session and CSRF checks. Recovery tests
select the latest daily archive or restore the latest Wasabi snapshot into
private temporary storage, then invoke `gnotes-db db recovery-test`. They do
not stop the app or replace the live database. Off-server tests download a
snapshot; ordinary status polling does not access Wasabi. Success evidence is
stored in private `~/.config/gnotes-backup/recovery-checks.json`; failed tests do
not overwrite a previous success. The last action's failure is shown separately.
An offline database key copy still needs testing on another computer.

Deployment must update the browser assets, application binary, host
`bin/gnotes-db`, and `bin/gnotes-backup-control` together, then restart
`gnotes-backup-control.service` so its running process reports the new actions.
The existing updater installs the helper but does not restart that service.
An older helper leaves the new actions disabled rather than claiming support.
No scheduling or storage credentials are changed by installing this UI.

## Production inventory

| Item | Value |
|---|---|
| SSH host | `KG` (`133.18.148.95`) |
| Public URL | `https://gnotes.rickd.dev` |
| User service | `systemctl --user gnotes.service` |
| Container | `gnotes`, image `localhost/gnotes:latest` |
| Application files | `/home/rick/apps/gnotes` |
| Database | `/home/rick/apps/gnotes/data/gnotes.db` |
| Backups | `/home/rick/apps/gnotes/backups` |
| Private listener | `127.0.0.1:8081` on the host |
| Reverse proxy | Host Nginx |

Never commit or attach `.env`, databases, backups, private keys, passwords, or session data to a release.

## Database encryption activation

See [ENCRYPTION.md](ENCRYPTION.md) for the stage-one migration and replacement-host recovery procedure. Production was encrypted in v0.8.0-rc.3 on 2026-10-18 and now runs v0.8.0-rc.12, including all retained local database snapshots. The owner provisions `/run/gnotes/keys/database.key` after every host reboot; it remains in private noswap RAM storage and is mounted read only into the app. Host swap is disabled/masked; app and backup/control core dumps are disabled. The recovery key lives on the owner's workstation at `/home/rick/.config/gnotes/recovery/database-v1.key`, outside this checkout; retain an additional offline copy.

After a Kagoya reboot, run on the owner's workstation:

```sh
ssh -T KG '/home/rick/apps/gnotes/bin/unlock-gnotes-podman' < /home/rick/.config/gnotes/recovery/database-v1.key
```

The new release build requires OpenSSL 3 and compatible glibc; its Podman image uses Ubuntu 24.04. The updater also installs the matching binary as `~/apps/gnotes/bin/gnotes-db` for host-side `db encrypt`, `db snapshot` and `db verify` commands. Standard `sqlite3` and Python's sqlite3 cannot open SQLCipher databases. After activation, always supply `GNOTES_DATABASE_KEY_FILE` and `GNOTES_REQUIRE_ENCRYPTION=1` to operational commands as well as the application. Never put the key itself in environment variables or command arguments.

Rootless backup, Wasabi and backup-control units read optional `~/.config/gnotes/storage.env` (installed in production; keep that file mode 0600 in a private directory, and reload/restart services after changes). It contains only the host key-file path, `GNOTES_REQUIRE_ENCRYPTION=1`, `GNOTES_VOLATILE_KEY=1`, and `GNOTES_STORAGE_TOOL=/home/rick/apps/gnotes/bin/gnotes-db`. Container paths differ from host paths: configure the app's read-only key mount separately. Interactive SSH commands do not inherit systemd unit settings; use `set -a; . ~/.config/gnotes/storage.env; set +a` before invoking encrypted backup/update/restore commands. Database key loss is unrecoverable without another key copy; the Profile Wasabi recovery file is not a substitute.

Retain an encryption-capable rollback image and the matching key. Inventory and migrate old plaintext local backups before retiring them, and verify a restore with the owner's offline key copy before production cutover. Existing plaintext compatibility paths remain for installations that have not migrated. The isolated `make test-encryption` rehearsal exercises migration, server restart, encrypted daily backup and restoration without touching production.

## Historical local recovery release preparation — December 5, 2026

Owner authorized commit and production deployment. Official rc.26 publication
and deployment succeeded; the rehearsal evidence below predates that
authorization. The current SSH alias/key is KG; older references used KAG.

The recovery endpoint/capability is implemented and tested locally; production
is still last verified rc.25. Android 0.2.10 is installed and passes 33 selected
synthetic Pixel checks, plus 113 regular JVM tests and actual Kotlin/Go/TLS
integration. Server Go/race/vet checks and fresh operations/restore/encryption
rehearsals pass. No production recovery proofs or note writes were made.

A CI-layout packaging rehearsal is available in
`/tmp/gnotes-recovery-release-preview`, provisional label
`v0.8.0-recovery-local`. It includes 51 package files and all 31 public assets,
verified against local source and archive read-back. `SOURCE.json` records hashes
and dirty source state. `SMOKE.json` records packaged-server startup with a private
temporary SQLCipher database, health, recovery capability/request binding,
unchanged synthetic note and database integrity verification.

This is a workstation-built preview, not the deployment asset. The official tag
is not selected/published. Review/commit the accumulated changes and use the
standard clean-commit Ubuntu CI release below. Publication, mirror pushes and
server deployment have not occurred. Keep the standard encrypted pre-update
backup and post-deploy binary/assets/capability/health audit. Until deployed, the
new installed Android recovery path remains disabled by the production capability
gate. Protocol and limitations: [RECOVERY-AUTHORIZATION.md](android/RECOVERY-AUTHORIZATION.md).

## Release and deploy

Authenticator MFA is opt-in under Profile → Two-step verification. Do not configure an authenticator or discard recovery codes on a user's behalf. Existing account sign-in stays unchanged until the owner verifies setup. After any account enrolls, never roll back to an application version without MFA support: older binaries do not enforce the new factor tables. Retain an MFA-capable rollback image. Restoring a backup from before enrollment also restores its older security state. Password-reset email does not reset MFA; users need their authenticator or an unused recovery code.

Push a clean `main` commit and a new annotated version tag. The GitHub Release workflow runs Go tests, the race test, vet, ShellCheck, restore tests, and a real-server restore rehearsal. Wait for it to publish the Linux archive and `SHA256SUMS`.

Download both release files locally, verify `sha256sum -c SHA256SUMS`, then copy them to a private staging directory on Kagoya together with `update-gnotes-podman`. For example, for `v0.7.2`:

```bash
ssh KG 'mkdir -p ~/apps/gnotes/.releases/v0.7.2 && chmod 700 ~/apps/gnotes/.releases/v0.7.2'
scp gnotes_v0.7.2_linux_amd64.tar.gz SHA256SUMS deploy/scripts/update-gnotes-podman KG:~/apps/gnotes/.releases/v0.7.2/
ssh KG '~/apps/gnotes/.releases/v0.7.2/update-gnotes-podman v0.7.2 /home/rick/apps/gnotes/.releases/v0.7.2'
```

The updater verifies the archive, saves a consistent SQLite backup, builds the image from the release binary and assets, retains the prior image as `localhost/gnotes:rollback-VERSION`, restarts the user service, compares the running binary checksum, and checks local health. It restores the previous image if deployment verification fails. The release also installs the matching Podman update and restore commands under `~/apps/gnotes/bin`.

After deployment:

```bash
ssh KG 'systemctl --user is-active gnotes.service && podman ps --filter name=gnotes && curl -fsS http://127.0.0.1:8081/api/health'
curl -fsS https://gnotes.rickd.dev/api/health
```

Sign in and inspect notes, drafts, recycle-bin entries, and administrator settings in the browser. The health endpoint checks service and database connectivity, not note completeness.

## Brevo password recovery

Enable transactional email and verify the sender/domain in Brevo. Configure `BREVO_API_KEY`, `GNOTES_EMAIL_FROM`, and `GNOTES_PUBLIC_URL=https://gnotes.rickd.dev` in the private server environment, following `deploy/gnotes.env.example`. Use an API key, not an SMTP key. Never store it in browser assets or Git.

For systemd, use `/etc/gnotes/gnotes.env`. For rootless Podman, pass a private environment file through the container unit with `EnvironmentFile=` (Quadlet) or `--env-file` (podman run). Restart the service after configuration; the container image includes CA certificates for HTTPS to Brevo. A missing API key disables recovery; an invalid configured sender or origin prevents startup.

Sign in, open the account profile, enter a recovery email and current password, then confirm the emailed link. Existing registration emails are not automatically trusted. Test **Forgot password?** with the username and verified email, reset the password, and confirm old sessions and reused links fail. Provider acceptance is tested locally with mocked Brevo responses; real delivery needs a configured key and inbox test. Reset requests are queued in memory, so retry after a minute if a restart interrupted delivery.

## Restore

The Kagoya restore command accepts a raw `.db` or compressed `.db.gz` backup. Verification does not stop the service:

```bash
ssh KG '~/apps/gnotes/bin/restore-gnotes-podman --verify ~/apps/gnotes/backups/BACKUP.db'
```

A real restore replaces the live database with the selected point-in-time backup. It saves the current database first, stops and restarts the user service, and attempts rollback if the restored service is unhealthy:

```bash
ssh KG '~/apps/gnotes/bin/restore-gnotes-podman --restore ~/apps/gnotes/backups/BACKUP.db'
```

The command can run when the service is already down. A healthy current database is saved as a consistent SQLite backup; a damaged one is preserved with its WAL file. Keep the saved `gnotes-before-restore-*.db` copy until the restored notes and settings have been inspected.

For mobile-era backups, both restore scripts prepare a private staged copy before
stopping the current service. Preparation gives the restored dataset a new sync
epoch, removes old mobile snapshots/operation receipts and renews the receipt
digest key. Notes, account/note UUIDs and note versions are preserved. Old mobile
cursors and queued uploads fail with `epoch_mismatch`; clients must retain their
local copies for recovery instead of automatically replaying them into the older
dataset. `--verify`, normal restarts, RAM-key recovery and application updates do
not reset the epoch. A failed restore rolls back to the exact saved prior dataset.

Use the matching release's restore script and storage binary. Mobile-era plaintext
backups and all encrypted backups require the storage tool's `db prepare-restore`
command; a missing/older tool fails before service interruption. For an offline
replacement-host installation, run that command on a private staged copy before
installing it, as described in [ENCRYPTION.md](ENCRYPTION.md). Arbitrary manual
database-file replacement cannot be detected reliably by the restored file alone.

Rehearse restores with an isolated database and service. `deploy/tests/restore-gnotes-podman-test.sh` covers verification, replacement, and rollback; `deploy/tests/restore-gnotes-rehearsal.sh` exercises the real server on a temporary database and port.

## Daily backups

The personal dictionary's `saved_words` table is included in the same consistent SQLite snapshots as notes and accounts. The WordNet reference dataset is embedded in the application binary and its license ships in browser assets; it adds no reference data to database backups. Restoring a backup from before v0.7.27 restores the words available at that point (none); startup creates the missing table. See [DICTIONARY.md](DICTIONARY.md) for the pinned source, rebuild procedure, and separate word-list export.

Kagoya runs `gnotes-podman-backup.timer` as a user timer at 03:15 server time, with up to 30 minutes of random delay. The job makes an online SQLite snapshot, compresses it, checks integrity and schema with the restore verifier, and then publishes `gnotes-daily-YYYYMMDDTHHMMSSZ.db.gz` in `~/apps/gnotes/backups`. It removes daily archives older than roughly 30 days; release and pre-restore backups are kept separately.

To install or refresh the timer from this checkout:

```bash
scp -F ~/.ssh/config deploy/scripts/backup-gnotes-podman KG:~/apps/gnotes/bin/
scp -F ~/.ssh/config deploy/systemd/gnotes-podman-backup.service deploy/systemd/gnotes-podman-backup.timer KG:~/.config/systemd/user/
ssh KG 'systemctl --user daemon-reload && systemctl --user enable --now gnotes-podman-backup.timer && systemctl --user start gnotes-podman-backup.service'
ssh KG 'systemctl --user show -P Result gnotes-podman-backup.service && systemctl --user list-timers gnotes-podman-backup.timer --no-pager'
```

Check the newest archive with `restore-gnotes-podman --verify`. A successful timer only proves a local recovery point; copy it to encrypted storage outside Kagoya once the storage destination and credentials are chosen.

The timer was enabled on Kagoya on 2026-09-29. Its first manual run passed the restore verifier and produced a private `0600` archive; the next scheduled run was shown for 2026-09-30 at 03:18 JST.

## Encrypted Wasabi copy

The first all-account backup was uploaded and restore-verified on 2026-10-10 in a separate Restic repository at `s3:https://s3.ap-northeast-2.wasabisys.com/arcomain-backup/gnotes`. It uses its own encryption password, separate from workstation backups. The recovery file is stored locally at `backups/gnotes-wasabi/gnotes-backup-recovery.env` with mode `0600`; this directory is ignored by Git. Download and keep the file outside Kagoya. It contains the repository address, encryption password and restore instructions, but no Wasabi access credentials. Restoring also requires access to the Wasabi account or a valid access key for this prefix. It unlocks the complete database for **all accounts**, not an individual account export. Never publish the recovery file or include it in the backup repository.

On 2026-10-18 the owner requested retiring all snapshots from before the account cleanup. The original Wasabi snapshot was replaced with a restore-verified post-cleanup encrypted database snapshot (`5dc81437…`). This needs the separate database key after Restic decryption. Kagoya now retains four verified post-cleanup encrypted snapshots; 89 older local snapshots and three older workstation backup files were deleted. A current off-server archive is also retained in the Git-ignored workstation directory. The daily local timer remains active; automatic Wasabi scheduling remains disabled. See PROGRESS for the retirement record.

The first copy was made from the workstation using its existing Wasabi profile. Automatic Kagoya replication is **not enabled yet**: the credential choice and alert destination remain pending. The available Wasabi identities were denied IAM administration, so dedicated credentials have not been provisioned. Complete the admin Profile setup wizard with the chosen backup identity to test and activate replication. A dedicated user can be created through an administrator's Wasabi console with the policy in `deploy/gnotes-wasabi-policy.json`, granting access only to the `gnotes/` prefix. The alternative is installing the existing broader bucket credential on Kagoya, which requires an explicit user choice.

Profile downloads are separate from automatic replication. For the whole-site admin download, keep a mode `0600` copy of the recovery file in `~/apps/gnotes/backup-recovery` (directory mode `0700`), bind-mount that directory to `/run/gnotes-backup:ro`, and set `GNOTES_SITE_BACKUP_RECOVERY_FILE=/run/gnotes-backup/gnotes-backup-recovery.env`. The file contains the encryption password and restore instructions, not Wasabi access credentials. The app serves it only through the protected POST download endpoint after admin role, CSRF and current-password checks; it is never a static asset. Regular users can download independent personal recovery keys and encrypted note backups, and restore them through Export & import. Those personal snapshots are not uploaded to Wasabi individually. The `backup_keys` table is included in future full database snapshots.

Prepared automation: `deploy/scripts/replicate-gnotes-wasabi`, `deploy/systemd/gnotes-wasabi-backup.service` and its timer. The script selects a published daily archive no older than 36 hours, stages it privately, verifies its database schema/integrity, uploads it with host `kagoya-gnotes` and tag `gnotes`, checks repository metadata without downloading historical backup data. Daily jobs do not restore or read all repository data. Explicit setup tests set `GNOTES_VERIFY_RESTORE=1` to restore the latest snapshot to a temporary directory, compare SHA-256 hashes, and verify the restored database. Each such test incurs a latest-snapshot download; avoid repeated tests. Full `restic check --read-data` downloads the entire repository and must not be scheduled daily; budget any manual integrity audit against the account’s monthly egress allowance. Any failure exits unsuccessfully for systemd to record. No automatic snapshot deletion or pruning is configured. The proposed daily timer runs at 04:15 server time plus up to 15 minutes, after the existing daily local backup.

Restic 0.18.1, the replication script and both user units are installed on Kagoya as of 2026-10-10; systemd validation passed. The timer remains disabled pending the credential choice. Both available Wasabi profiles lack the IAM permission needed to create the dedicated identity. For activation on another host, install Restic at `~/.local/bin/restic`, the script under `~/apps/gnotes/bin`, and both units under `~/.config/systemd/user`. Create `~/.config/gnotes-backup/wasabi.env` mode `0600` in a mode `0700` directory, containing `RESTIC_REPOSITORY`, `AWS_DEFAULT_REGION=ap-northeast-2`, the chosen `AWS_ACCESS_KEY_ID`/`AWS_SECRET_ACCESS_KEY`, and `RESTIC_PASSWORD_FILE` pointing to a private file containing only the gnotes encryption password. Keep credentials out of unit files and logs. Manually run the service and verify its restore before enabling the timer. Configure alerts separately once their destination is chosen.

### Admin setup wizard and dashboard

Deployed in v0.7.50 on 2026-10-10. The control service is enabled and active; the Wasabi timer remains disabled until setup is completed. Restic 0.17 or newer is needed for automatic missing-repository detection (Kagoya has 0.18.1).

The admin Profile dashboard uses `deploy/scripts/gnotes-backup-control`, a Python standard-library Unix-socket service on the host. It exposes backup status and a fixed action allowlist: configure/enable/pause/stop/run/history for off-server storage, local-run/local-enable/local-pause for the local job, and recovery-test/offsite-test for isolated database recovery. No TCP port or host systemd socket is exposed to the app. Cloud credentials stay in `~/.config/gnotes-backup/wasabi.env` (0600, directory 0700); the app mounts only `~/apps/gnotes/backup-control` read only at `/run/gnotes-backup-control`. The socket itself is 0600. The helper runs as the deployment user, not root.

Install the helper in `~/apps/gnotes/bin`, install `deploy/systemd/gnotes-backup-control.service` in `~/.config/systemd/user`, create the socket directory with mode 0700, and enable the helper with `systemctl --user enable --now gnotes-backup-control.service`. In the Quadlet Container section add `Volume=%h/apps/gnotes/backup-control:/run/gnotes-backup-control:ro,Z` and `Environment=GNOTES_BACKUP_CONTROL_SOCKET=/run/gnotes-backup-control/control.sock`; reload systemd and restart gnotes after the usual validated backup. The existing site recovery key, Restic, local backup script and Wasabi units must already be installed. Restart the control service after upgrading its helper. It does not need Wasabi IAM administrator credentials.

The four-step wizard generates the permission policy for the chosen bucket/prefix and links to Wasabi console instructions for administrator-only bucket/user/key creation. It accepts only the documented Wasabi regions and restricted folder names. Testing checks the repository, initializes it only with explicit confirmation when Restic reports it missing, creates a fresh local backup, and performs the upload/metadata-check/download/hash/database verification of the latest snapshot. Wrong keys and inaccessible repositories are rejected without overwriting them. Failed tests leave the previously saved settings unchanged. Successful saves pause scheduling until the administrator downloads the updated recovery file and enables daily replication. The same site encryption key is retained; older repositories and snapshots are untouched. History is a cached list of up to 20 recent snapshots, refreshed by setup or the history action; the last systemd result indicates whether the scheduled upload and metadata check succeeded. Backup failures remain recorded by systemd; external alert delivery is still unconfigured.

To recover on a trusted machine, load the recovery file with `set -a; . ./gnotes-backup-recovery.env; set +a`, clear other password sources with `unset RESTIC_PASSWORD_FILE RESTIC_PASSWORD_COMMAND`, and supply Wasabi credentials securely. Then:

```bash
restic snapshots --host kagoya-gnotes --tag gnotes
restic restore latest --host kagoya-gnotes --tag gnotes --target ./gnotes-restored
deploy/scripts/restore-gnotes-podman --verify ./gnotes-restored/gnotes.db.gz
```

Use a new empty restore directory. This downloads a database archive without changing the running application. Replacing production remains a separate explicit operation through the existing restore procedure. Restic's [repository setup](https://restic.readthedocs.io/en/stable/030_preparing_a_new_repo.html) and [restore documentation](https://restic.readthedocs.io/en/stable/050_restore.html) describe password and Wasabi access requirements.

## Routine checks and rollback

```bash
ssh KG 'systemctl --user status gnotes.service --no-pager'
ssh KG 'podman ps --filter name=gnotes'
ssh KG 'journalctl --user -u gnotes.service -n 100 --no-pager'
ssh KG 'python3 -c '\''import sqlite3; print(sqlite3.connect("/home/rick/apps/gnotes/data/gnotes.db").execute("PRAGMA quick_check").fetchone()[0])'\'''
```

The update command retains the previous image. To roll back the application image while keeping the current database:

```bash
ssh KG 'podman tag localhost/gnotes:rollback-VERSION localhost/gnotes:latest && systemctl --user restart gnotes.service'
```

Application rollback does not reverse database migrations. Use the validated pre-update backup only when a database rollback is required. Before encryption activation, backup files contain plaintext private notes; keep them restricted and replicate them to encrypted off-server storage. After activation, new operational snapshots are SQLCipher-encrypted and need the matching database key, including after Restic restoration. Older files do not become encrypted automatically.
