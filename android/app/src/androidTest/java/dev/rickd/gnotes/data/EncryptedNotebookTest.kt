package dev.rickd.gnotes.data

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.security.DeviceDatabaseKey
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedNotebookTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun encryptedNotesSurviveReopenRejectWrongKeysAndHaveNoPlaintextJournal() = runBlocking {
        val name = "test-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val marker = "GNOTES_SYNTHETIC_SECRET_${UUID.randomUUID()}"
        var database: NotebookDatabase? = null
        try {
            database = NotebookDatabase.open(context, key, name)
            val repository = RoomNotesRepository(database)
            val note = LocalNote(UUID.randomUUID().toString(), "Synthetic title", marker, 0, 1)
            repository.save(note)
            val opened = checkNotNull(database)
            opened.runInTransaction {
                opened.openHelper.writableDatabase.query("PRAGMA synchronous").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(2, it.getInt(0))
                }
            }
            assertEquals(note, repository.notes.first().single())
            val files = listOf(name, "$name-wal", "$name-shm").map(context::getDatabasePath).filter(File::exists)
            val expected = marker.toByteArray().toList()
            for (file in files) {
                assertFalse(file.readBytes().toList().windowed(expected.size).any { it == expected })
            }
            assertFalse(context.getDatabasePath(name).readBytes().take(16).toByteArray()
                .contentEquals("SQLite format 3\u0000".toByteArray()))
            database.close()
            database = null
            val wrong = NotebookDatabase.open(context, ByteArray(32) { 7 }, name)
            try {
                try { wrong.notes().find(note.id); fail("Wrong key was accepted") }
                catch (_: android.database.sqlite.SQLiteException) { /* Expected SQLCipher rejection. */ }
            } finally { wrong.close() }
            database = NotebookDatabase.open(context, key, name)
            assertEquals(note, database.notes().find(note.id)!!.toNote())
            val newer = note.copy(markdown = "$marker edited", generation = 1)
            RoomNotesRepository(database).save(newer)
            try { RoomNotesRepository(database).save(note); fail("Stale write replaced newer note") }
            catch (_: IllegalStateException) { /* Expected generation rejection. */ }
            assertEquals(newer, database.notes().find(note.id)!!.toNote())
        } finally {
            database?.close()
            context.deleteDatabase(name)
            key.fill(0)
        }
    }

    @Test fun deviceKeyRoundTripsAndMissingEnvelopeNeverResetsExistingDatabase() {
        // Isolated paths; never delete or alter an installed preview's notebook/key.
        val root = File(context.cacheDir, "key-test-${UUID.randomUUID()}").apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
            override fun getDatabasePath(name: String) = File(root, name)
        }
        try {
            val first = DeviceDatabaseKey(isolated).loadOrCreate()
            val second = DeviceDatabaseKey(isolated).loadOrCreate()
            assertArrayEquals(first, second)
            val envelope = File(isolated.noBackupFilesDir, "local-database-key.v1")
            val encoded = envelope.readBytes()
            assertFalse(encoded.toList().windowed(first.size).any { it == first.toList() })
            val db = isolated.getDatabasePath(NotebookDatabase.NAME)
            db.writeText("preserved synthetic database")
            envelope.delete()
            try { DeviceDatabaseKey(isolated).loadOrCreate(); fail("Missing key was silently replaced") }
            catch (_: IllegalStateException) { /* Fail closed. */ }
            assertEquals("preserved synthetic database", db.readText())
            assertFalse(envelope.exists())
            first.fill(0); second.fill(0)
        } finally { root.deleteRecursively() }
    }
}
