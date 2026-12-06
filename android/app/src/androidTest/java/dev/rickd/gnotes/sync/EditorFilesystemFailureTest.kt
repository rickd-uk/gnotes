package dev.rickd.gnotes.sync

import android.system.ErrnoException
import android.system.OsConstants
import android.system.Os
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

/** Real EACCES from a fixture directory; never changes normal app paths or fills device storage. */
class EditorFilesystemFailureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-editor-filesystem-${UUID.randomUUID()}"
    private val directory = File(context.noBackupFilesDir, name)
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)
    private val models = ViewModelStore()
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val latest = DraftText("Latest synthetic title", "Complete synthetic text 東京", listOf("kept"))
    private lateinit var db: AccountWorkDatabase
    private lateinit var first: AccountEditDraft
    private val client = object : AccountUploadClient {
        override suspend fun session() = session
        override suspend fun read(session: OnlineSession, id: String) = OnlineFixtures.note.also { require(it.id == id) }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt =
            error("Filesystem recovery must never upload")
    }
    private fun buffers() = EncryptedEditorBuffers(context, { key.copyOf() }, name)
    private fun access() = RoomAccountEditorAccess(client, buffers = buffers()) { db }
    @Before fun setup() = runBlocking {
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        db = AccountWorkDatabase.open(context, key, "$name.db")
        first = access().open(session, OnlineFixtures.NOTE_ID)
        check(directory.mkdirs())
    }
    @After fun cleanup() {
        directory.setWritable(true, true)
        compose.runOnIdle { models.clear() }
        db.close(); context.deleteDatabase("$name.db"); directory.deleteRecursively(); key.fill(0)
    }
    private fun denyWrites() {
        check(directory.setWritable(false, false)); assertFalse(directory.canWrite())
        // AtomicFile can replace the original errno with a generic directory-creation error.
        // Establish the kernel denial directly before exercising its wrapped write path.
        assertPermissionFailure(runCatching {
            Os.close(Os.open(File(directory, "write-probe").path,
                OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_EXCL, 384))
        }.exceptionOrNull())
    }
    private fun allowWrites() { check(directory.setWritable(true, true)); assertTrue(directory.canWrite()) }
    private fun assertPermissionFailure(failure: Throwable?) {
        assertNotNull("A real filesystem failure was required", failure)
        assertTrue("Expected EACCES from the fixture directory", generateSequence(failure) { it.cause }.any {
            (it is ErrnoException && it.errno == OsConstants.EACCES) || it.message.orEmpty().contains("EACCES")
        })
    }

    @Test fun failedFirstBufferWriteCannotCommitDraftAndRetryPersistsCompleteText() = runBlocking {
        val before = db.work().draft(scope.key, first.id)
        denyWrites()
        assertTrue(runCatching { access().save(first, latest) }.exceptionOrNull() is IOException)
        assertEquals(before, db.work().draft(scope.key, first.id))
        assertNull(db.work().operation(scope.key, first.id)); assertNull(buffers().read(scope, first.id))
        allowWrites()
        val saved = access().save(first, latest)
        db.close(); db = AccountWorkDatabase.open(context, key, "$name.db")
        val reopened = access().open(session, first.id)
        assertEquals(latest, reopened.text); assertEquals(saved.generation, reopened.generation)
        assertEquals(latest, db.work().operation(scope.key, first.id)!!.operation(scope).text)
        assertNull(buffers().read(scope, first.id))
    }

    @Test fun failedAtomicReplacementKeepsPriorBufferAndFrozenOperationUntilRetry() = runBlocking {
        val saved = access().save(first, DraftText("Frozen synthetic request", first.text.markdown, first.text.tags))
        val operation = db.work().operation(scope.key, first.id)!!.operation(scope)
        val retained = buffers().stage(saved, DraftText(first.text.title, "Earlier retained text", first.text.tags))
        val file = directory.listFiles()!!.single(); val encoded = file.readBytes()
        val before = db.work().draft(scope.key, first.id)
        denyWrites()
        assertTrue(runCatching { access().save(saved, latest) }.exceptionOrNull() is IOException)
        assertEquals(before, db.work().draft(scope.key, first.id))
        assertArrayEquals(encoded, file.readBytes()); assertEquals(retained.token, buffers().read(scope, first.id)!!.token)
        assertEquals(operation, db.work().operation(scope.key, first.id)!!.operation(scope))
        allowWrites()
        val retried = access().save(saved, latest)
        assertEquals(saved.generation + 1, retried.generation); assertEquals(latest, retried.text)
        assertNull(buffers().read(scope, first.id))
        db.close(); db = AccountWorkDatabase.open(context, key, "$name.db")
        assertEquals(operation, db.work().operation(scope.key, first.id)!!.operation(scope))
        assertEquals(latest, access().open(session, first.id).text)
    }

    @Test fun realWriteFailureKeepsEditorOpenWithMemoryOnlyWarningThenRetrySaves() {
        lateinit var model: AccountEditorViewModel
        compose.runOnUiThread {
            model = AccountEditorViewModel(access()); models.put("editor", model)
            model.show(session, first.id)
        }
        compose.setContent { AccountEditorScreen(model, accessPollMillis = 60_000) }
        compose.waitUntil(5000) { !model.state.value.loading && model.state.value.draft != null }
        denyWrites()
        compose.onNodeWithTag("account-editor-body").performScrollTo().performTextReplacement("Newest memory-only synthetic text")
        compose.waitUntil(5000) { model.state.value.failed && !model.state.value.saving }
        compose.onNodeWithTag("account-editor-save").assertTextEquals("Not saved · Retry needed")
        compose.onNodeWithTag("account-editor-message").assertTextContains("newest text is only here", substring = true)
        compose.onNodeWithText("Done").performClick()
        compose.waitUntil(5000) { model.state.value.failed && !model.state.value.saving }
        compose.runOnIdle {
            assertTrue(model.state.value.open)
            assertEquals("Newest memory-only synthetic text", model.state.value.draft!!.text.markdown)
            assertNotEquals(model.state.value.revision, model.state.value.preservedRevision)
        }
        runBlocking {
            assertEquals(first.text, db.work().draft(scope.key, first.id)!!.draft().text)
            assertNull(db.work().operation(scope.key, first.id)); assertNull(buffers().read(scope, first.id))
        }
        allowWrites()
        compose.onNodeWithText("Retry saving").performScrollTo().performClick()
        compose.waitUntil(5000) { !model.state.value.saving && model.state.value.savedRevision == model.state.value.revision }
        compose.onNodeWithTag("account-editor-save").assertTextEquals("Saved on this phone · Not synced")
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertFalse(model.state.value.open) }
        runBlocking {
            db.close(); db = AccountWorkDatabase.open(context, key, "$name.db")
            assertEquals("Newest memory-only synthetic text", access().open(session, first.id).text.markdown)
        }
    }
}
