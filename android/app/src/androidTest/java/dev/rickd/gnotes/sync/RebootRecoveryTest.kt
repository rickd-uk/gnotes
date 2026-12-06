package dev.rickd.gnotes.sync

import android.content.ContextWrapper
import android.provider.Settings
import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.LocalNote
import dev.rickd.gnotes.data.NotebookDatabase
import dev.rickd.gnotes.data.RoomNotesRepository
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.DeviceDatabaseKey
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in, two invocations across an owner-performed reboot. Never opens normal app databases. */
class RebootRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineSession("83000000-0000-4000-8000-000000000001",
        "84000000-0000-4000-8000-000000000002", "Synthetic reboot", "synthetic_csrf_token", setOf("read", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val original = DraftText("Synthetic reboot anchor", "Original synthetic text", listOf("anchor"))
    private val latest = DraftText("Synthetic reboot buffer", "Complete synthetic Markdown 東京", listOf("kept", "tag"))
    private val client = object : AccountUploadClient {
        override suspend fun session() = session
        override suspend fun read(session: OnlineSession, id: String): OnlineNote =
            throw OnlineFailure("Unsent synthetic create", 404, code = "note_unavailable")
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt =
            error("Reboot recovery must never upload")
    }
    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
    private fun isolated(root: File) = object : ContextWrapper(context) {
        override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
        override fun getDatabasePath(name: String) = File(root, name)
    }
    private fun databaseName(id: String, kind: String) = "test-reboot-$id-$kind.db"
    private fun local(id: String) = LocalNote(id, "Synthetic reboot notebook", "Committed synthetic note 東京", 1, 1234)
    private fun fingerprint(operation: UploadOperation): String {
        val bytes = "${operation.scope.key}:${operation.generation}:${operation.json()}".toByteArray()
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    @Test fun encryptedNotebookAndEditorBuffersSurviveConfirmedReboot() = runBlocking {
        val phase = InstrumentationRegistry.getArguments().getString("rebootPhase")
        assumeTrue("Opt in with rebootPhase=seed, then rebootPhase=verify after a phone restart",
            phase in setOf("seed", "verify", "rehearsal"))
        val root = File(context.noBackupFilesDir,
            if (phase == "rehearsal") "test-reboot-rehearsal-${UUID.randomUUID()}" else "test-reboot-recovery-v1")
        when (phase) {
            "seed" -> seed(root)
            "verify" -> verify(root, requireReboot = true)
            "rehearsal" -> { seed(root); verify(root, requireReboot = false) }
        }
    }

    private suspend fun seed(root: File) {
        check(!root.exists()) { "An earlier fixture remains; verify it before preparing another" }
        check(root.mkdirs())
        val id = UUID.randomUUID().toString()
        val properties = Properties().apply { setProperty("id", id); setProperty("boot", bootCount().toString()) }
        val key = DeviceDatabaseKey(isolated(root)).loadOrCreate()
        val notebook = NotebookDatabase.open(context, key, databaseName(id, "notebook"))
        val work = AccountWorkDatabase.open(context, key, databaseName(id, "work"))
        try {
            RoomNotesRepository(notebook).save(local(id))
            val dao = work.work(); dao.activate(scope)
            val buffers = EncryptedEditorBuffers(isolated(root), { key.copyOf() })
            for (phase in listOf("staged", "committed")) {
                val noteId = UUID.randomUUID().toString(); properties.setProperty(phase, noteId)
                val draft = dao.create(scope, noteId, original)
                val editor = AccountEditDraft(scope, noteId, draft.generation, draft.text, draft.baseVersion)
                val buffer = buffers.stage(editor, latest)
                properties.setProperty("$phase-token", buffer.token)
                if (phase == "committed") dao.saveEditor(scope, noteId, editor.generation, editor.baseVersion, latest)
                properties.setProperty("$phase-operation", fingerprint(dao.operation(scope.key, noteId)!!.operation(scope)))
            }
        } finally { notebook.close(); work.close(); key.fill(0) }
        // The manifest holds only synthetic IDs, boot count and hashes; the database key is device-wrapped.
        val manifest = AtomicFile(File(root, "ready")); val output = manifest.startWrite()
        try { properties.store(output, "Synthetic reboot fixture"); output.fd.sync(); manifest.finishWrite(output) }
        catch (failure: Exception) { manifest.failWrite(output); throw failure }
    }

    private suspend fun verify(root: File, requireReboot: Boolean) {
        val properties = Properties().apply { AtomicFile(File(root, "ready")).openRead().use { load(it) } }
        val id = UUID.fromString(properties.getProperty("id")).toString()
        val before = properties.getProperty("boot").toInt()
        if (requireReboot) assertTrue("Phone must restart between seed and verification", bootCount() > before)
        // Refuse to create a replacement key/envelope or database if any fixture file is missing.
        assertTrue(File(isolated(root).noBackupFilesDir, "local-database-key.v1").isFile)
        for (kind in listOf("notebook", "work")) assertTrue(context.getDatabasePath(databaseName(id, kind)).isFile)
        val key = DeviceDatabaseKey(isolated(root)).loadOrCreate()
        val notebook = NotebookDatabase.open(context, key, databaseName(id, "notebook"))
        val work = AccountWorkDatabase.open(context, key, databaseName(id, "work"))
        try {
            assertEquals(local(id), notebook.notes().find(id)!!.toNote())
            val buffers = EncryptedEditorBuffers(isolated(root), { key.copyOf() })
            val access = RoomAccountEditorAccess(client, buffers = buffers) { work }
            for (phase in listOf("staged", "committed")) {
                val noteId = UUID.fromString(properties.getProperty(phase)).toString()
                assertEquals(properties.getProperty("$phase-token"), buffers.read(scope, noteId)!!.token)
                assertEquals(latest, buffers.read(scope, noteId)!!.text)
                val operation = work.work().operation(scope.key, noteId)!!.operation(scope)
                assertEquals(properties.getProperty("$phase-operation"), fingerprint(operation))
                val recovered = access.open(session, noteId)
                assertTrue(recovered.restored); assertEquals(latest, recovered.text); assertEquals(2L, recovered.generation)
                assertEquals(operation, work.work().operation(scope.key, noteId)!!.operation(scope))
                assertNull(buffers.read(scope, noteId))
                assertEquals(2L, access.open(session, noteId).generation)
            }
        } finally { notebook.close(); work.close(); key.fill(0) }
        // Preserve evidence on failure; remove only this fixture after all assertions pass.
        for (kind in listOf("notebook", "work")) check(context.deleteDatabase(databaseName(id, kind)))
        check(root.deleteRecursively())
    }
}
