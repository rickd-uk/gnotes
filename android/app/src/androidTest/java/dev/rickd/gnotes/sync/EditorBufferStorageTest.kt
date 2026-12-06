package dev.rickd.gnotes.sync

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.DeviceDatabaseKey
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

class EditorBufferStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val name = "test-editor-buffer-${UUID.randomUUID()}"
    private val directory get() = File(context.noBackupFilesDir, name)
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)
    private lateinit var db: AccountWorkDatabase
    private var remote = OnlineFixtures.note
    private var identity = session
    private val text = DraftText("Retained marker title", "Complete retained Markdown 東京", listOf("full-tag"))
    private val client = object : AccountUploadClient {
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String) = remote.also { require(it.id == id) }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Buffer recovery must never upload")
    }
    private fun buffers() = EncryptedEditorBuffers(context, { key.copyOf() }, name)
    private fun access() = RoomAccountEditorAccess(client, buffers = buffers()) { db }
    @Before fun setup() { db = AccountWorkDatabase.open(context, key, "$name.db") }
    @After fun cleanup() { db.close(); context.deleteDatabase("$name.db"); directory.deleteRecursively(); key.fill(0) }
    private fun reopen() { db.close(); db = AccountWorkDatabase.open(context, key, "$name.db") }

    @Test fun encryptedBufferRecoversAfterReopenAndCleanDraftIsListedBeforeAnyMainCommit() = runBlocking {
        val first = access().open(session, remote.id)
        val entry = buffers().stage(first, text)
        val bytes = directory.listFiles()!!.single().readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(bytes.contains(text.title)); assertFalse(bytes.contains(text.markdown))
        assertEquals("buffer", access().synchronize(session, first.id).run.state)
        assertEquals(listOf(first.id), access().drafts(session).map { it.id })
        reopen()
        val recovered = access().open(session, first.id)
        assertTrue(recovered.restored); assertEquals(text, recovered.text); assertEquals(first.generation + 1, recovered.generation)
        assertNull(buffers().read(scope, first.id))
        assertEquals(entry.text, db.work().operation(scope.key, first.id)!!.operation(scope).text)
    }
    @Test fun alreadyCommittedBufferDoesNotRepeatGenerationOrReplaceFrozenOperation() = runBlocking {
        val first = access().open(session, remote.id)
        buffers().stage(first, text)
        val saved = db.work().saveEditor(scope, first.id, first.generation, first.baseVersion, text)
        val frozen = db.work().operation(scope.key, first.id)!!.operation(scope)
        reopen()
        val recovered = access().open(session, first.id)
        assertEquals(saved.generation, recovered.generation); assertEquals(text, recovered.text)
        assertEquals(frozen, db.work().operation(scope.key, first.id)!!.operation(scope))
        assertNull(buffers().read(scope, first.id))
    }
    @Test fun databaseQuotaFailureKeepsIndependentBufferThenReopenRecoversCompleteText() = runBlocking {
        val first = access().open(session, remote.id)
        val sql = db.openHelper.writableDatabase
        val pages = sql.query("PRAGMA page_count").use { check(it.moveToFirst()); it.getLong(0) }
        sql.query("PRAGMA max_page_count=$pages").use { check(it.moveToFirst()); assertEquals(pages, it.getLong(0)) }
        val large = DraftText("Quota retained", "Full database buffer ".repeat(24000), listOf("tag"))
        val failure = runCatching { access().save(first, large) }.exceptionOrNull()
        assertTrue(failure is EditorSaveFailure && failure.buffered)
        assertTrue(failure!!.cause!!.message.orEmpty().contains("full", ignoreCase = true))
        assertEquals(first.text, db.work().draft(scope.key, first.id)!!.draft().text)
        assertEquals(large, buffers().read(scope, first.id)!!.text)
        sql.query("PRAGMA max_page_count=1073741823").use { check(it.moveToFirst()); assertTrue(it.getLong(0) > pages) }
        reopen(); assertEquals(large, access().open(session, first.id).text)
    }
    @Test fun changedBaseRequiresSeparateCopyAndInterruptedCopyNeverReplacesLaterRecoveredEdits() = runBlocking {
        val first = access().open(session, remote.id)
        val entry = buffers().stage(first, text)
        remote = remote.copy(version = 10, title = "Website newer", markdown = "Keep website text", tags = listOf("website-tag"))
        val reviewed = access().open(session, first.id)
        assertNotNull(reviewed.retained); assertEquals("Keep website text", reviewed.text.markdown)
        // Simulate process death after the copy transaction and before file cleanup.
        val recoveredId = db.work().recoverEditorBuffer(entry, System.currentTimeMillis())
        val copy = db.work().draft(scope.key, recoveredId)!!.draft()
        assertEquals(text, copy.text)
        val newer = DraftText("Later recovered edit", "Do not replace newer copy", listOf("kept"))
        db.work().save(scope, recoveredId, copy.generation, newer)
        reopen()
        assertEquals(recoveredId, access().recoverRetained(session, reviewed))
        assertEquals(newer, db.work().draft(scope.key, recoveredId)!!.draft().text)
        assertEquals("Keep website text", db.work().draft(scope.key, first.id)!!.draft().text.markdown)
        assertNull(buffers().read(scope, first.id))
    }
    @Test fun privateNotesAndNewDatasetKeepBuffersEncryptedAndCannotRecoverThemAsOrdinaryDrafts() = runBlocking {
        val first = access().open(session, remote.id)
        val entry = buffers().stage(first, text)
        remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
        assertTrue(runCatching { access().open(session, first.id) }.isFailure)
        assertEquals(entry.token, buffers().read(scope, first.id)!!.token)
        identity = session.copy(epoch = UUID.randomUUID().toString())
        assertTrue(runCatching { access().open(session, first.id) }.isFailure)
        assertEquals("quarantined", db.work().partition(scope.key)!!.state)
        assertEquals(text, buffers().read(scope, first.id)!!.text)
    }
    @Test fun corruptWrongKeyAndOldCleanupTokenNeverResetOrDeleteRetainedText() = runBlocking {
        val first = access().open(session, remote.id)
        val old = buffers().stage(first, text)
        val latest = buffers().stage(first, DraftText("Latest", "Keep latest buffer", emptyList()))
        buffers().clear(scope, first.id, old.token)
        assertEquals(latest.token, buffers().read(scope, first.id)!!.token)
        val wrong = EncryptedEditorBuffers(context, { ByteArray(32) { 17 } }, name)
        assertTrue(runCatching { wrong.read(scope, first.id) }.isFailure)
        assertEquals(latest.text, buffers().read(scope, first.id)!!.text)
        val file = directory.listFiles()!!.single()
        val corrupt = file.readBytes().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        file.writeBytes(corrupt)
        assertTrue(runCatching { buffers().read(scope, first.id) }.isFailure)
        assertTrue(runCatching { buffers().stage(first, text) }.isFailure)
        assertArrayEquals(corrupt, file.readBytes())
    }
    @Test fun fullBufferQuotaAndPortableBackupPreserveEvidenceWithoutEviction() = runBlocking {
        val first = access().open(session, remote.id)
        val retained = buffers().stage(first, text)
        val work = ExistingAccountWorkAccess(client, buffers = buffers()) { db }
        assertEquals(1, work.inspect(session).single().work.retainedBuffers)
        var archive = ByteArray(0)
        val document = object : RecoveryDocument {
            override fun read() = ByteArrayInputStream(archive)
            override fun write(bytes: ByteArray) { archive = bytes.copyOf() }
        }
        work.export(scope, document, "Synthetic long passphrase".toCharArray())
        val exported = AccountRecoveryArchive.decrypt(archive, "Synthetic long passphrase".toCharArray())
        assertEquals(retained.json(), exported.editorBuffers.single().json())
        assertEquals(retained.token, buffers().read(scope, first.id)!!.token)
        for (i in 1 until EncryptedEditorBuffers.MAX_FILES) buffers().stage(first.copy(id = UUID.randomUUID().toString()), text)
        assertTrue(runCatching { buffers().stage(first.copy(id = UUID.randomUUID().toString()), text) }.isFailure)
        assertEquals(EncryptedEditorBuffers.MAX_FILES, buffers().ids(scope).size)
        val filler = File(directory, "synthetic-quota-marker")
        try {
            RandomAccessFile(filler, "rw").use { it.setLength(EncryptedEditorBuffers.MAX_TOTAL) }
            assertTrue(runCatching { buffers().stage(first, text) }.isFailure)
            assertEquals(retained.token, buffers().read(scope, first.id)!!.token)
        } finally { filler.delete() }
    }
    @Test fun missingDatabaseKeyEnvelopeCannotBeRecreatedOverRetainedBuffers() {
        val isolated = File(context.noBackupFilesDir, "$name-key-check").apply { mkdirs() }
        val wrapper = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = isolated
            override fun getDatabasePath(name: String) = File(isolated, "databases/$name")
        }
        val retained = File(File(isolated, EncryptedEditorBuffers.DIRECTORY).apply { mkdirs() }, "retained.buffer").apply { writeText("Synthetic opaque fixture") }
        try {
            assertTrue(runCatching { DeviceDatabaseKey(wrapper).loadOrCreate() }.isFailure)
            assertTrue(retained.exists()); assertFalse(File(isolated, "local-database-key.v1").exists())
        } finally { isolated.deleteRecursively() }
    }
}
