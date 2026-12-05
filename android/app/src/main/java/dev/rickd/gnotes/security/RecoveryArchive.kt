package dev.rickd.gnotes.security

import dev.rickd.gnotes.data.LocalNote
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Versioned device-independent archive. No Keystore or server key is included. */
object RecoveryArchive {
    const val MAX_PAYLOAD_BYTES = 16 * 1024 * 1024
    const val MAX_NOTES = 10_000
    private const val MAX_FIELD_BYTES = 4 * 1024 * 1024
    private const val ITERATIONS = 600_000
    private const val HEADER_BYTES = 48
    private const val TAG_BYTES = 16
    private val magic = "GNOTESAR".toByteArray(Charsets.US_ASCII)

    fun encrypt(notes: List<LocalNote>, passphrase: CharArray): ByteArray {
        return encryptPayload(encode(notes), passphrase, magic)
    }

    fun decrypt(archive: ByteArray, passphrase: CharArray): List<LocalNote> {
        val plain = decryptPayload(archive, passphrase, magic)
        return try { decode(plain) } finally { plain.fill(0) }
    }

    /** Owns and clears plain. Separate magic prevents cross-format interpretation. */
    internal fun encryptPayload(plain: ByteArray, passphrase: CharArray, signature: ByteArray): ByteArray {
        try {
            require(signature.size == 8)
            require(passphrase.size in 12..1024) { "Use a passphrase of 12 to 1024 characters" }
            require(plain.size in 4..MAX_PAYLOAD_BYTES) { "Invalid payload size" }
            val random = SecureRandom()
            val salt = ByteArray(16).also(random::nextBytes)
            val nonce = ByteArray(12).also(random::nextBytes)
            val header = ByteArrayOutputStream().also { bytes ->
                DataOutputStream(bytes).use {
                    it.write(signature); it.writeInt(1); it.writeInt(ITERATIONS)
                    it.write(salt); it.write(nonce); it.writeInt(plain.size + TAG_BYTES)
                }
            }.toByteArray()
            return header + crypt(Cipher.ENCRYPT_MODE, plain, passphrase, salt, nonce, header)
        } finally { plain.fill(0) }
    }

    internal fun decryptPayload(archive: ByteArray, passphrase: CharArray, signature: ByteArray): ByteArray {
        require(passphrase.size in 1..1024) { "Invalid passphrase length" }
        require(archive.size in (HEADER_BYTES + TAG_BYTES + 4)..(HEADER_BYTES + MAX_PAYLOAD_BYTES + TAG_BYTES)) {
            "Invalid archive size"
        }
        val input = DataInputStream(ByteArrayInputStream(archive))
        val found = ByteArray(8).also(input::readFully)
        require(found.contentEquals(signature) && input.readInt() == 1) { "Unsupported archive format" }
        // Fixed in v1. Never let an untrusted file choose an unbounded work factor.
        require(input.readInt() == ITERATIONS) { "Unsupported archive key derivation" }
        val salt = ByteArray(16).also(input::readFully)
        val nonce = ByteArray(12).also(input::readFully)
        val length = input.readInt()
        require(length in TAG_BYTES..(MAX_PAYLOAD_BYTES + TAG_BYTES) && length == archive.size - HEADER_BYTES) {
            "Invalid ciphertext length"
        }
        val plain = crypt(Cipher.DECRYPT_MODE, archive.copyOfRange(HEADER_BYTES, archive.size),
            passphrase, salt, nonce, archive.copyOfRange(0, HEADER_BYTES))
        return plain
    }

    fun readBounded(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        val maximum = HEADER_BYTES + MAX_PAYLOAD_BYTES + TAG_BYTES
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return output.toByteArray()
            require(output.size().toLong() + count <= maximum) { "Archive is too large" }
            output.write(buffer, 0, count)
        }
    }

    private fun crypt(mode: Int, input: ByteArray, passphrase: CharArray, salt: ByteArray,
        nonce: ByteArray, header: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                updateAAD(header)
                doFinal(input)
            }
        } finally { key.fill(0) }
    }

    private fun encode(notes: List<LocalNote>): ByteArray {
        require(notes.size <= MAX_NOTES) { "Too many notes for this archive version" }
        val ids = HashSet<String>()
        val buffer = ByteArrayOutputStream()
        val output = DataOutputStream(buffer)
        output.writeInt(notes.size)
        for (note in notes) {
            validate(note)
            require(ids.add(note.id)) { "Duplicate note identity" }
            for (field in listOf(note.id, note.title, note.markdown)) {
                require(field.length <= MAX_FIELD_BYTES) { "Note field is too large" }
                val encoded = Charsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(field))
                require(encoded.remaining() <= MAX_FIELD_BYTES &&
                    buffer.size().toLong() + 4 + encoded.remaining() <= MAX_PAYLOAD_BYTES - 16) {
                    "Notebook exceeds archive limits"
                }
                output.writeInt(encoded.remaining())
                val bytes = ByteArray(encoded.remaining()).also(encoded::get)
                try { output.write(bytes) } finally { bytes.fill(0) }
            }
            output.writeLong(note.generation); output.writeLong(note.updatedAt)
        }
        return buffer.toByteArray()
    }

    private fun decode(plain: ByteArray): List<LocalNote> {
        val input = DataInputStream(ByteArrayInputStream(plain))
        val count = input.readInt()
        require(count in 0..MAX_NOTES) { "Invalid note count" }
        val ids = HashSet<String>()
        val notes = ArrayList<LocalNote>(count)
        repeat(count) {
            val fields = (1..3).map {
                val length = input.readInt()
                require(length in 0..MAX_FIELD_BYTES && length <= input.available()) { "Invalid note field size" }
                val bytes = ByteArray(length).also(input::readFully)
                try {
                    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString()
                } finally { bytes.fill(0) }
            }
            val note = LocalNote(fields[0], fields[1], fields[2], input.readLong(), input.readLong())
            validate(note)
            require(ids.add(note.id)) { "Duplicate note identity" }
            notes += note
        }
        require(input.available() == 0) { "Unexpected trailing note data" }
        return notes
    }

    private fun validate(note: LocalNote) {
        require(UUID.fromString(note.id).toString() == note.id && note.generation >= 0 && note.updatedAt >= 0) {
            "Invalid note metadata"
        }
    }
}
