package dev.rickd.gnotes.security

import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.crypto.AEADBadTagException
import org.junit.Assert.*
import org.junit.Test

class RecoveryArchiveTest {
    private val password get() = RecoveryFixtures.PASSWORD.toCharArray()

    @Test fun decryptsIndependentPythonFixtureIncludingUnicodePassphrase() {
        assertEquals(listOf(RecoveryFixtures.note), RecoveryArchive.decrypt(RecoveryFixtures.archive(), password))
    }

    @Test fun roundTripPreservesExactTextAndMetadataWithFreshSaltAndNonce() {
        val notes = listOf(RecoveryFixtures.note.copy(title = "", markdown = "Line\r\n# 文\t😀\u0000"))
        val first = RecoveryArchive.encrypt(notes, password)
        val second = RecoveryArchive.encrypt(notes, password)
        assertFalse(first.contentEquals(second))
        assertEquals(notes, RecoveryArchive.decrypt(first, password))
        assertFalse(String(first, Charsets.ISO_8859_1).contains("Line"))
    }

    @Test fun emptyNotebookHasAValidAuthenticatedBackup() {
        assertEquals(emptyList<Any>(), RecoveryArchive.decrypt(RecoveryArchive.encrypt(emptyList(), password), password))
    }

    @Test fun wrongPasswordAndModifiedHeaderOrCiphertextCannotRecoverNotes() {
        assertThrows(AEADBadTagException::class.java) {
            RecoveryArchive.decrypt(RecoveryFixtures.archive(), "A different password".toCharArray())
        }
        for (index in listOf(16, 32, 65)) {
            val tampered = RecoveryFixtures.archive().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertThrows(AEADBadTagException::class.java) { RecoveryArchive.decrypt(tampered, password) }
        }
    }

    @Test fun malformedHeaderWorkFactorLengthsAndTrailingBytesAreRejectedBeforeDerivation() {
        val archive = RecoveryFixtures.archive()
        val inputs = listOf(archive.copyOf(40), archive + byteArrayOf(0),
            archive.copyOf().also { it[11] = 2 }, archive.copyOf().also { it[12] = 127 },
            archive.copyOf().also { it[44] = 127 })
        for (input in inputs) assertThrows(IllegalArgumentException::class.java) {
            RecoveryArchive.decrypt(input, password)
        }
    }

    @Test fun invalidLocalRecordsOrShortExportPassphraseFailRatherThanLosingData() {
        for (notes in listOf(listOf(RecoveryFixtures.note, RecoveryFixtures.note),
            listOf(RecoveryFixtures.note.copy(id = "invalid")),
            listOf(RecoveryFixtures.note.copy(generation = -1)),
            listOf(RecoveryFixtures.note.copy(markdown = "x".repeat(4 * 1024 * 1024 + 1))))) {
            assertThrows(IllegalArgumentException::class.java) { RecoveryArchive.encrypt(notes, password) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            RecoveryArchive.encrypt(listOf(RecoveryFixtures.note), "short".toCharArray())
        }
    }

    @Test fun boundedReaderAcceptsAnOrdinaryFileAndStopsAnOversizedStream() {
        val archive = RecoveryFixtures.archive()
        assertArrayEquals(archive, RecoveryArchive.readBounded(ByteArrayInputStream(archive)))
        val oversized = object : InputStream() {
            override fun read(): Int = 0
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                bytes.fill(0, offset, offset + length)
                return length
            }
        }
        assertThrows(IllegalArgumentException::class.java) { RecoveryArchive.readBounded(oversized) }
    }
}
