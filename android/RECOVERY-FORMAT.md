# Portable Android recovery archive, version 1

Implemented in `security/RecoveryArchive.kt`. This format contains only the
device-only notebook. It does not contain login/session material, a server key,
the Android database key, or server/account/epoch/outbox bindings. The file
extension is `.gnotes-android`, distinct from website backups.

## Encryption envelope

All integers are signed big-endian Java DataOutput/DataInput integers. The
48-byte header contains, in order:

| Field | Bytes | Required value |
| --- | ---: | --- |
| Magic | 8 | ASCII `GNOTESAR` |
| Format | 4 | 1 |
| PBKDF2 work factor | 4 | 600000 |
| Salt | 16 | Cryptographically random for each export |
| GCM nonce | 12 | Cryptographically random for each export |
| Ciphertext length | 4 | Exact remaining file length, including the 16-byte tag |

PBKDF2-HMAC-SHA256 derives a 256-bit key from the exact passphrase and salt.
AES-256-GCM uses the entire header as associated authenticated data and a
128-bit authentication tag. Every export generates a fresh salt/nonce. This
version accepts only the fixed work factor, avoiding attacker-controlled CPU
cost. Export passphrases must be 12–1024 UTF-16 code units; import accepts
1–1024. No trimming or Unicode normalization is performed.

The complete archive is bounded to 48 + 16 MiB + 16 bytes. No compression is
used. Header length/format/work-factor checks precede derivation; authentication
of the entire ciphertext precedes parsing or importing note content.

## Authenticated plaintext

A four-byte note count is followed by that many note records. Each record has
three UTF-8 strings (original local UUID, title, Markdown), then an eight-byte
generation and an eight-byte updated-at timestamp in Unix milliseconds. A string
is a four-byte byte length followed by exactly that many UTF-8 bytes. Decoding is
strict; malformed UTF-8, noncanonical UUIDs, duplicate UUIDs, negative metadata,
invalid lengths/counts and trailing bytes are rejected. No rendered HTML executes.

Limits are 10,000 records, 4 MiB per string and 16 MiB for the entire plaintext.
Export checks these bounds too and fails instead of silently skipping/truncating
notes. Whole-file processing deliberately bounds memory for this first format;
larger notebooks need a separately versioned streaming design.

## Import and file handling

The repository inserts all recovered notes with fresh random local UUIDs and
generation zero in one Room transaction. Title, Markdown, and original timestamp
are preserved. Existing rows cannot be replaced; a collision/failed insertion
rolls back the whole import. Repeated imports deliberately create more copies.
Original archive UUIDs/generations are provenance, not write authority.

Android's Storage Access Framework selects each source/destination. Only encrypted
bytes are written through the content resolver. Export acknowledges success after
stream close and an exact bounded read-back comparison. Failure can leave an
empty/partial destination, never a successful-backup indicator. No plaintext
temporary file or persistent URI permission is needed. A provider's successful
read-back does not prove remote replication or hardware durability.

Key derivation/encryption/import run off the main thread. The editor must be
closed before recovery actions; editing is blocked during the operation. The
ViewModel survives ordinary activity recreation; passphrase UI state is deliberately
not saved into activity state. Derived key arrays and owned passphrase arrays are
cleared where practical; immutable Java/Kotlin strings and provider/JCA copies
cannot be promised absent from memory. Process termination during file output can
leave an incomplete archive. A restore interrupted after commit can already have
inserted its copies; check the notebook before retrying an uncertain restore.

## Validation

Shared synthetic fixtures were independently generated with Python
`hashlib.pbkdf2_hmac` and `cryptography` AESGCM, including a Unicode passphrase and
Unicode note text. JVM and physical Android tests consume the same fixture.
Other tests cover random exports, wrong passwords, header/ciphertext tampering,
format/work-factor/size limits, failed file writes/read-back, fresh-ID restoration,
transaction rollback, and content-resolver file streams.

References: [Android cryptography](https://developer.android.com/privacy-and-security/cryptography),
[Android document access](https://developer.android.com/training/data-storage/shared/documents-files),
[OWASP PBKDF2 guidance](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html).
