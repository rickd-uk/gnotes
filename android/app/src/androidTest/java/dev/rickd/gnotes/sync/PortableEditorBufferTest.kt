package dev.rickd.gnotes.sync

import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.*
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import java.io.ByteArrayInputStream
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

class PortableEditorBufferTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-portable-buffer-${UUID.randomUUID()}"
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)
    private lateinit var db: AccountWorkDatabase
    private lateinit var notebook: NotebookDatabase
    private val original = OnlineFixtures.session.copy(capabilities = setOf("read", "edit", "create", "local_recovery"))
    private val scope = AccountScope.from(original)
    private var identity = original
    private var remote = OnlineFixtures.note
    private var missing = false
    private var proofs = 0
    private val client = object : AccountUploadClient {
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String): OnlineNote {
            if (missing) throw OnlineFailure("Unknown ownership", 404, code = "note_unavailable")
            require(id == remote.id); return remote
        }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Portable recovery never uploads")
        override suspend fun authorizeLocalRecovery(session: OnlineSession, check: LocalRecoveryCheck, proof: LocalRecoveryProof) {
            require(check.scope == AccountScope.from(identity) && check.noteIds == listOf(remote.id))
            require(String(proof.password) == "Synthetic proof password"); proofs++
        }
    }
    private class Document : RecoveryDocument {
        var bytes = ByteArray(0); var writes = 0
        override fun read() = ByteArrayInputStream(bytes)
        override fun write(archive: ByteArray) { bytes = archive.copyOf(); writes++ }
    }
    private fun buffers() = EncryptedEditorBuffers(context, { key.copyOf() }, name)
    private fun access() = ExistingAccountWorkAccess(client, buffers = buffers(), copyLocal = { source, text ->
        RoomNotesRepository(notebook).recoverAccountCopy(source, text.title, text.markdown)
    }) { db }
    private fun password() = "Synthetic portable passphrase".toCharArray()
    private suspend fun <T> proven(action: suspend (LocalRecoveryAuthorization?) -> T): T {
        val required = runCatching { action(null) }.exceptionOrNull() as LocalRecoveryProofRequired
        val proof = LocalRecoveryProof("Synthetic proof password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        return action(LocalRecoveryAuthorization(required.check, proof)).also { assertTrue(proof.password.all { it == '\u0000' }) }
    }
    @Before fun setup() {
        db = AccountWorkDatabase.open(context, key, "$name.db")
        notebook = NotebookDatabase.open(context, key, "$name-local.db")
    }
    @After fun cleanup() {
        db.close(); notebook.close(); context.deleteDatabase("$name.db"); context.deleteDatabase("$name-local.db")
        File(context.noBackupFilesDir, name).deleteRecursively(); key.fill(0)
    }
    @Test fun privateEarlierDatasetBufferExportsAndReopensAsIdempotentLocalCopyWithoutReplacingWork() = runBlocking {
        val editor = RoomAccountEditorAccess(client, buffers = buffers()) { db }
        val opened = editor.open(original, remote.id)
        val saved = editor.save(opened, DraftText("Committed phone", "Frozen phone text", listOf("old-tag")))
        val text = DraftText("Portable newest buffer", "Newest retained Markdown 東京\n".repeat(800), listOf("complete-tag"))
        val retained = buffers().stage(saved, text)
        val frozen = db.work().operation(scope.key, saved.id)!!.operation(scope)
        db.work().saveEditor(scope, saved.id, saved.generation, saved.baseVersion,
            DraftText("Later committed", "Another committed snapshot", listOf("later-tag")))
        identity = original.copy(epoch = UUID.randomUUID().toString()); db.work().activate(AccountScope.from(identity))
        remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
        val document = Document()
        proven { access().export(scope, document, password(), it) }
        assertEquals(1, document.writes); assertEquals(1, proofs)
        val decoded = AccountRecoveryArchive.decrypt(document.bytes, password())
        assertEquals(retained.json(), decoded.editorBuffers.single().json()); assertEquals(frozen, decoded.operations.single())
        assertEquals(retained.token, buffers().read(scope, saved.id)!!.token)
        // Owned deletion uses the same server proof flow; unknown ownership remains forbidden.
        remote = remote.copy(kind = "deleted", state = "")
        val stage = proven { access().stage(identity, document, password(), it) }
        db.close(); notebook.close()
        db = AccountWorkDatabase.open(context, key, "$name.db"); notebook = NotebookDatabase.open(context, key, "$name-local.db")
        val review = proven { access().review(identity, stage, password(), it) }
        assertEquals(text, review.bundle.editorBuffers.single().text)
        val copied = proven { access().copyBufferToNotebook(identity, stage, saved.id, retained.token, retained.generation, password(), it) }
        assertEquals(text.markdown, notebook.notes().find(copied)!!.markdown)
        val copy = notebook.notes().find(copied)!!
        notebook.notes().save(copy.copy(generation = copy.generation + 1, markdown = "Later local edit"))
        assertEquals(copied, proven { access().copyBufferToNotebook(identity, stage, saved.id, retained.token, retained.generation, password(), it) })
        assertEquals("Later local edit", notebook.notes().find(copied)!!.markdown)
        assertEquals(frozen, db.work().operation(scope.key, saved.id)!!.operation(scope))
        assertEquals("Another committed snapshot", db.work().draft(scope.key, saved.id)!!.draft().text.markdown)
        assertEquals("quarantined", db.work().partition(scope.key)!!.state)
        assertEquals(retained.token, buffers().read(scope, saved.id)!!.token)
        missing = true; val denied = Document()
        assertTrue(runCatching { access().export(scope, denied, password()) }.isFailure); assertEquals(0, denied.writes)
    }
    @Test fun corruptBufferCannotBeOmittedFromAnOtherwiseValidAccountBackup() = runBlocking {
        val editor = RoomAccountEditorAccess(client, buffers = buffers()) { db }
        val opened = editor.open(original, remote.id)
        buffers().stage(opened, DraftText("Keep", "Complete encrypted buffer", emptyList()))
        val file = File(context.noBackupFilesDir, name).listFiles()!!.single()
        val damaged = file.readBytes().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        file.writeBytes(damaged)
        val document = Document()
        assertTrue(runCatching { access().export(scope, document, password()) }.isFailure)
        assertEquals(0, document.writes); assertArrayEquals(damaged, file.readBytes())
    }
}
