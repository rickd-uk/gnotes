package dev.rickd.gnotes.sync

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.DeviceDatabaseKey
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountWorkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun id() = UUID.randomUUID().toString()
    private val scope = AccountScope.from(OnlineFixtures.session)
    private val original = DraftText("Synthetic", "DURABLE_ACCOUNT_SECRET", listOf("tag"))

    @Test fun encryptedQueueReopensAndOldAcknowledgementCannotReplaceNewTyping() = runBlocking {
        val name = "test-account-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var database = AccountWorkDatabase.open(context, key, name)
        try {
            var dao = database.work()
            dao.activate(scope)
            val noteId = id()
            dao.create(scope, noteId, original)
            val first = checkNotNull(dao.pending(scope, noteId))
            dao.save(scope, noteId, 1, DraftText("Later title", "Later edit", emptyList()))
            assertEquals(first, dao.pending(scope, noteId))
            for (file in listOf(name, "$name-wal", "$name-shm").map(context::getDatabasePath).filter(File::exists)) {
                assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(original.markdown))
            }
            database.close()
            val wrong = AccountWorkDatabase.open(context, ByteArray(32) { 7 }, name)
            try {
                assertTrue(runCatching { wrong.work().partition(scope.key) }.isFailure)
            } finally { wrong.close() }
            database = AccountWorkDatabase.open(context, key, name)
            dao = database.work()
            assertEquals(first, dao.pending(scope, noteId))
            assertEquals("Later edit", dao.draft(scope.key, noteId)!!.draft().text.markdown)
            dao.acknowledge(scope, UploadReceipt(first.operationId, noteId, 12))
            val next = checkNotNull(dao.pending(scope, noteId))
            assertEquals("edit", next.action)
            assertEquals(12L, next.baseVersion)
            assertEquals("Later edit", next.text.markdown)
            assertNotEquals(first.operationId, next.operationId)
            dao.acknowledge(scope, UploadReceipt(first.operationId, noteId, 12))
            assertEquals(next, dao.pending(scope, noteId))
            dao.acknowledge(scope, UploadReceipt(next.operationId, noteId, 13))
            assertNull(dao.pending(scope, noteId))
            assertFalse(dao.draft(scope.key, noteId)!!.draft().dirty)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun failedQueueInsertRollsBackDraftAndEpochChangesRetainQuarantinedWork() = runBlocking {
        val name = "test-account-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            val dao = database.work()
            dao.activate(scope)
            val note = dao.create(scope, id(), original)
            val operation = checkNotNull(dao.pending(scope, note.noteId))
            val duplicateNote = id()
            assertTrue(runCatching { dao.create(scope, duplicateNote, original, operation.operationId) }.isFailure)
            assertNull(dao.draft(scope.key, duplicateNote))
            assertEquals(operation, dao.pending(scope, note.noteId))
            dao.save(scope, note.noteId, 1, DraftText("Newer", "Keep newer typing", emptyList()))
            val second = dao.create(scope, id(), original)
            val secondOperation = checkNotNull(dao.pending(scope, second.noteId))
            assertTrue(runCatching { dao.acknowledge(scope, UploadReceipt(operation.operationId, note.noteId, 12),
                nextOperationId = secondOperation.operationId) }.isFailure)
            assertEquals(operation, dao.pending(scope, note.noteId))
            assertEquals(0L, dao.draft(scope.key, note.noteId)!!.draft().acknowledgedGeneration)
            val other = AccountScope(id(), scope.epoch)
            dao.activate(other)
            assertNull(dao.draft(other.key, note.noteId))
            val restored = AccountScope(scope.accountId, id())
            dao.activate(restored)
            assertEquals("quarantined", dao.partition(scope.key)!!.state)
            assertEquals("Keep newer typing", dao.draft(scope.key, note.noteId)!!.draft().text.markdown)
            assertEquals(operation, dao.operation(scope.key, note.noteId)!!.operation(scope))
            assertTrue(runCatching { dao.pending(scope, note.noteId) }.isFailure)
            assertTrue(runCatching { dao.activate(scope) }.isFailure)
            assertTrue(runCatching { dao.acknowledge(scope, UploadReceipt(operation.operationId, note.noteId, 12)) }.isFailure)
            assertNull(dao.draft(restored.key, note.noteId))
            assertEquals("active", dao.partition(other.key)!!.state)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun privacyAndConflictNeverDiscardDraftOrFrozenOperation() = runBlocking {
        val name = "test-account-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            val dao = database.work()
            dao.activate(scope)
            dao.beginEdit(scope, OnlineFixtures.note)
            dao.save(scope, OnlineFixtures.NOTE_ID, 0, original)
            val operation = checkNotNull(dao.pending(scope, OnlineFixtures.NOTE_ID))
            dao.observeRemote(scope, OnlineFixtures.note.copy(version = 10, markdown = "Website edit"))
            assertNull(dao.pending(scope, OnlineFixtures.NOTE_ID))
            assertEquals("Website edit", dao.draft(scope.key, OnlineFixtures.NOTE_ID)!!.draft().remote!!.markdown)
            dao.observeRemote(scope, OnlineFixtures.note.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList()))
            val restricted = dao.draft(scope.key, OnlineFixtures.NOTE_ID)!!.draft()
            assertEquals("restricted", restricted.status)
            assertNull(restricted.remote)
            assertEquals(original, restricted.text)
            assertEquals(operation, dao.operation(scope.key, OnlineFixtures.NOTE_ID)!!.operation(scope))
            dao.observeRemote(scope, OnlineFixtures.note)
            assertEquals(restricted, dao.draft(scope.key, OnlineFixtures.NOTE_ID)!!.draft())
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun missingDeviceEnvelopeNeverReplacesAccountWorkKey() {
        val root = File(context.cacheDir, "account-key-${id()}").apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
            override fun getDatabasePath(name: String) = File(root, name)
        }
        try {
            val file = isolated.getDatabasePath(AccountWorkDatabase.NAME).apply { writeText("preserve") }
            assertTrue(runCatching { DeviceDatabaseKey(isolated).loadOrCreate() }.isFailure)
            assertEquals("preserve", file.readText())
            assertFalse(File(isolated.noBackupFilesDir, "local-database-key.v1").exists())
        } finally { root.deleteRecursively() }
    }
}
