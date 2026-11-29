package dev.rickd.gnotes.data

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.security.RecoveryArchive
import dev.rickd.gnotes.security.RecoveryFixtures
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecoveryRestoreTest {
    @Test fun selectedDocumentStreamsSupportEncryptedReadBackAndIndependentRecovery() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "gnotes-synthetic-test-${UUID.randomUUID()}.gnotes-android")
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        try {
            val document = AndroidRecoveryDocument(resolver, uri)
            val archive = RecoveryArchive.encrypt(listOf(RecoveryFixtures.note), RecoveryFixtures.PASSWORD.toCharArray())
            document.write(archive)
            val readBack = document.read().use(RecoveryArchive::readBounded)
            assertArrayEquals(archive, readBack)
            assertEquals(listOf(RecoveryFixtures.note), RecoveryArchive.decrypt(readBack, RecoveryFixtures.PASSWORD.toCharArray()))
        } finally { resolver.delete(uri, null, null) }
    }

    @Test fun independentArchiveRestoresWithoutDeviceKeyAndCannotReplaceExistingNotes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-recovery-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = NotebookDatabase.open(context, key, name)
        try {
            val repository = RoomNotesRepository(database)
            val existing = RecoveryFixtures.note.copy(markdown = "Keep existing synthetic text")
            repository.save(existing)
            val recovered = RecoveryArchive.decrypt(RecoveryFixtures.archive(), RecoveryFixtures.PASSWORD.toCharArray())
            assertEquals(listOf(RecoveryFixtures.note), recovered)
            assertEquals(1, repository.restoreCopies(recovered))
            val rows = repository.notes.first()
            assertEquals(2, rows.size)
            assertEquals(existing, rows.single { it.id == existing.id })
            val imported = rows.single { it.id != existing.id }
            assertEquals(RecoveryFixtures.note.markdown, imported.markdown)
            assertEquals(0L, imported.generation)
            // Force a collision halfway through a batch: the first insertion must roll back.
            val firstId = UUID.randomUUID().toString()
            val batch = listOf(NoteEntity(firstId, "Must roll back", "Synthetic text", 0, 1),
                NoteEntity(existing.id, "Must not replace", "Synthetic text", 0, 1))
            val failed = runCatching { database.notes().insertRecovered(batch) }
            assertTrue(failed.isFailure)
            assertNull(database.notes().find(firstId))
            assertEquals(existing, database.notes().find(existing.id)!!.toNote())
            assertEquals(2, repository.notes.first().size)
        } finally {
            database.close()
            context.deleteDatabase(name)
            key.fill(0)
        }
    }
}
