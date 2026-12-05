# Local recovery authorization foundation

December 5, 2026. Implemented in local server source and the Android
`0.2.9-recovery-auth-foundation` (versionCode 12). The 0.2.10-recovery-proof-ui
preview (versionCode 13) connects the dialog and immediate recovery actions.
Android 0.2.12 is installed; all 40 selected Pixel cases pass across suites. Server support is deployed in production rc.26; see OPERATIONS.md for verified
release evidence. Android 0.2.11 adds explicit current-access reconciliation;
its paging and encrypted-storage device checks pass.

## Purpose and boundary

A phone can retain unsynchronized local text after the server note becomes
private or is permanently deleted. Normal mobile reads correctly hide that text;
a separate deliberate recovery action needs current account and privacy proof.
The new check confirms permission to handle already-preserved local data. It
returns no server note text, unlocks no note, recreates no note, changes no outbox,
and supplies no permission to upload or overwrite anything.

Authorization requires the original account's valid session and fresh account
password, a fresh MFA proof when enabled, and the current privacy code when one
is configured. Account-wide privacy proof is required conservatively even for a
deleted note, whose tombstone does not retain its old privacy flags. A password
alone does not replace a configured privacy code. Ordinary login/session state
is never enough for this special recovery path.

The server must still have a current ownership registry record for every note.
An owned tombstone can authorize recovery of preserved local text. Other-account,
transferred, unowned and unknown UUIDs all fail without an existence distinction.
If a restored server no longer has the ownership record, this check cannot
establish ownership: retain the encrypted evidence for a separately authorized
recovery path. A private/deleted response never becomes an empty editable note.

## Request and response

A server advertising `local_recovery` accepts:

`POST /api/mobile/v1/recovery/check`

Session cookie, fresh `X-CSRF-Token` and `Content-Type: application/json` are
required. The body has exactly these fields:

```json
{
  "account_id": "10000000-0000-4000-8000-000000000001",
  "epoch": "20000000-0000-4000-8000-000000000002",
  "action": "copy",
  "artifact_sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "note_ids": ["30000000-0000-4000-8000-000000000003"],
  "password": "current account password",
  "mfa_code": "fresh code when enabled",
  "privacy_code": "123456"
}
```

The artifact digest must bind the exact locally validated immutable archive or
reviewed draft snapshot. It is an opaque context digest to the server, not proof
that the archive itself is valid. The client must independently authenticate the
archive, verify its account binding and match its note IDs before asking for this
check. Account/epoch refer to the freshly verified current server session; an
older archive keeps its original epoch as recovery evidence.

Actions are `review`, `copy`, `export` or `retain`. Accept 1–100 distinct canonical
v4 note UUIDs; maximum request is 16 KiB. All fields are required, including empty
MFA/privacy strings where not configured. Password length is 1–72 UTF-8 bytes,
MFA proof at most 128 bytes, and privacy code empty or 4–12 digits. Reject invalid
Unicode, duplicates/unknown fields, null/wrongly typed values, trailing JSON,
query parameters, malformed digests and oversized requests.

Success returns only the bound context and a boolean:

```json
{
  "account_id": "10000000-0000-4000-8000-000000000001",
  "epoch": "20000000-0000-4000-8000-000000000002",
  "action": "copy",
  "artifact_sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "note_ids": ["30000000-0000-4000-8000-000000000003"],
  "authorized": true
}
```

This is a request-specific check, not a bearer grant or reusable recovery token.
The client must consume success for the immediate matching action and never cache
or persist it as future permission. A later review/copy/export requires another
check. No client can revoke a deliberately saved local copy after permission was
subsequently changed on the server.

## Proof consumption and races

Decode the bounded body before opening a database transaction. Preflight verifies
active session, CSRF and account/epoch and snapshots password/privacy settings.
Charge a persistent per-account budget of 12 attempts per 15 minutes, then perform
bcrypt outside the database transaction. Invalid proof does not clear the session.

The final transaction reauthenticates session/CSRF/account/epoch, checks the same
password hash and privacy hash/revision, verifies every current ownership record,
then checks/consumes enabled MFA. An invalid batch cannot authorize a subset or
spend an MFA code. MFA consumption and successful budget reset commit together;
a failed transaction rolls back code consumption. Commit finishes before HTTP
output. Notes, privacy flags, sync events, operation receipts and versions are
unchanged. Only security rate limits and valid MFA anti-replay/recovery-code state
may change.

Errors use the existing structured mobile envelope and no-store headers:

- `invalid_request` (400), `payload_too_large` (413), `method_not_allowed` (405).
- `authentication_required` (401), `csrf_invalid` (403), `access_denied` (403).
- `recovery_proof_invalid` (403), `mfa_proof_required` (403).
- `epoch_mismatch` (409), `security_changed` (409), `note_unavailable` (404).
- `rate_limited` (429, Retry-After), `temporarily_unavailable` (503).

A committed check can consume a valid MFA proof even if its HTTP response is lost.
Never automatically retry credentials, including on CSRF failures. Use a fresh
authenticator code or another unused recovery code after an uncertain result.

## Android integration and remaining work

`LocalRecoveryCheck` validates/copies the immutable request context;
`LocalRecoveryProof` redacts diagnostics and owns mutable credential arrays.
`MobileApi.authorizeLocalRecovery` serializes fresh identity verification and POST
under its credential monitor, gates on capability, validates every returned
context field and the boolean, clears body/credential arrays, and never retries.
It returns Unit, not a reusable permission object. Immutable JVM/Go strings and
library copies cannot be promised absent from memory; no proofs are persisted.

### Connected 0.2.10 flow

Current-draft export and retained-file retain/verify/review/copy now detect owned
private/deleted records without exposing draft text. A capable server causes a
content-free challenge; an older server produces an upgrade message without
asking for account proofs. The user explicitly confirms again, reentering the
backup passphrase plus account password, fresh MFA and configured privacy code.
Account-password reveal defaults hidden. None of these fields use saved activity
state. Canceling, backgrounding or changing account clears the dialog and reviews;
owned arrays clear on success, rejection and cancellation.

The second action rereads/authenticates its source and recomputes its exact
context. Archive actions bind SHA-256 of the encrypted bytes; current-draft export
binds the canonical binary snapshot (drafts/operations sorted by UUID) with domain
prefix `GNOTESAW-SNAPSHOT-V1` plus a NUL byte. Changed data, epoch, action or set of
restricted notes cannot reuse the challenge. There is no cached authorization.
Readable notes retain their existing access checks; unknown/transferred records
remain blocked. More than 100 restricted notes fails explicitly without partial
proof consumption or automatic batching.

Export keeps pre- and post-encryption checks but consumes MFA only at the final
check, immediately before output. An archive copy checks the selected draft and
its reviewed generation; it does not request authority for other private drafts
in the same file. Whole-file review/retention still authorizes all relevant drafts.
After the bound check, the immediate consumer verifies/stages/returns the review
or commits an idempotent local copy. No original operation is uploaded or rewritten.
Cancellation or stale foreground generation prevents late results from publishing.

Rejected password/privacy/MFA/CSRF proofs require fresh explicit input; they are
never automatically retried. An uncertain response may already have consumed MFA.
The capability gate still blocks older servers; production rc.26 advertises support. The connected
controller is desktop-integration tested, and the native dialog/storage checks
pass on the Pixel with synthetic fixtures. Server support is now deployed.
Complete operational reconciliation/conflict/editor integration before enabling
account writes. No real-account recovery proof was submitted during deployment.

## Validation

Go endpoint tests cover plaintext and SQLCipher, private/deleted ownership without
text/lock mutation, password/privacy denial, one-time MFA and batch rollback,
validation/limits, uniform unavailable responses, transferred ownership, and
security/session/epoch changes before final consumption. Kotlin unit tests cover
exact response binding, old-server/identity gates, malformed responses, owned-secret
clearing and no automatic retry. Actual Kotlin/Go/TLS integration verifies private
and deleted owned notes, privacy proof, MFA replay and a denied batch that leaves
its proof usable, alongside the prior auth/download/uploader/recovery cases.
Exact command results and candidate artifact status are in PROGRESS.md.

The expanded 0.2.10 integration exercises the controller challenge, proof-authorized
private/deleted archive review and a separately confirmed selected private-draft
copy through the actual MobileApi and Go/TLS handlers. JVM controller/ViewModel
checks cover changed contexts, action replay, unsupported servers, cancellation,
secret clearing, explicit retry and the batch bound. Native dialog and encrypted
staging proof checks pass as part of the 33-check Pixel run (151.308s).
