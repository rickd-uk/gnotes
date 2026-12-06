package dev.rickd.gnotes.sync

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.AppLock
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import dev.rickd.gnotes.ui.AppLockGate
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

/** Real screen/model/storage integration. Server and authentication callbacks are synthetic. */
class IntegratedAccountWorkflowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test-integrated-workflow-${UUID.randomUUID()}"
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val lock = AppLock()
    private var authToken: Long? = null
    private var models = ViewModelStore()
    private lateinit var db: AccountWorkDatabase
    private lateinit var cache: OnlineDatabase
    private lateinit var editor: AccountEditorViewModel
    private lateinit var online: OnlineViewModel
    private val backend = Backend()
    private var saveEntered: CompletableDeferred<Unit>? = null
    private var saveRelease: CompletableDeferred<Unit>? = null
    private val client = object : AccountUploadClient {
        override suspend fun session() = backend.session()
        override suspend fun offlineSession() = session.copy(csrf = "")
        override suspend fun read(session: OnlineSession, id: String) = backend.readNote(session, id)
        override suspend fun submit(session: OnlineSession, operation: UploadOperation) = backend.submit(operation)
    }
    private fun buffers() = EncryptedEditorBuffers(context, { key.copyOf() }, name)
    private fun access() = RoomAccountEditorAccess(client, buffers = buffers()) { db }

    @Before fun setup() {
        db = AccountWorkDatabase.open(context, key, "$name-work.db")
        cache = OnlineDatabase.open(context, key, "$name-cache.db")
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            createModels(); lock.resume(false)
        }
        compose.setContent { AppLockGate(lock, { authToken = lock.begin(true) }, {}) {
            OnlineScreen(online, editorViewModel = editor) {}
        } }
        compose.onNodeWithTag("account-editor-body").assertDoesNotExist()
        unlock()
        compose.waitUntil(10000) { !online.state.value.busy && online.state.value.session != null }
    }
    private fun createModels() {
        val real = access()
        val entered = saveEntered; val release = saveRelease
        val wrapped = object : AccountEditorAccess by real {
            private var first = true
            override suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft {
                if (first && entered != null && release != null) {
                    first = false; entered.complete(Unit); release.await()
                }
                return real.save(draft, text)
            }
        }
        editor = AccountEditorViewModel(wrapped).also { models.put("editor", it) }
        online = OnlineViewModel(backend, pollIntervalMillis = 60_000) { RoomOnlineStore(cache) }
            .also { models.put("online", it) }
    }
    @After fun cleanup() {
        saveRelease?.complete(Unit)
        compose.runOnIdle { models.clear() }
        db.close(); cache.close()
        context.deleteDatabase("$name-work.db"); context.deleteDatabase("$name-cache.db")
        File(context.noBackupFilesDir, name).deleteRecursively(); key.fill(0)
    }
    private fun unlock() {
        compose.onNodeWithText("Unlock GNotes").performClick()
        compose.runOnIdle { lock.succeeded(authToken!!, false) }
    }
    private fun lockApp() {
        compose.runOnIdle { lock.pause(); lock.stop(); lock.resume(false) }
        compose.onNodeWithText("GNotes locked").assertIsDisplayed()
        compose.onNodeWithTag("account-editor-body").assertDoesNotExist()
        compose.waitUntil(5000) { !editor.state.value.visible }
    }
    private fun openEditor() {
        compose.onNodeWithText(OnlineFixtures.note.title!!).performClick()
        compose.onNodeWithTag("edit-account-note").performScrollTo().performClick()
        waitEditor()
    }
    private fun waitEditor() = compose.waitUntil(10000) {
        val state = editor.state.value
        state.draft != null && !state.loading && !state.checking
    }
    private fun waitSaved() = compose.waitUntil(10000) {
        val state = editor.state.value
        !state.saving && !state.failed && state.revision == state.savedRevision
    }
    private fun openDraftList(id: String) {
        compose.onNodeWithText("Account drafts").performClick()
        compose.waitUntil(10000) {
            val state = editor.state.value
            state.open && !state.loading && state.draft == null && state.drafts.any { it.id == id }
        }
    }
    private fun sync(id: String, confirm: Boolean) {
        compose.onNodeWithTag("sync-draft-$id").performScrollTo().performClick()
        compose.onNodeWithText("Sync this account draft?").assertIsDisplayed()
        if (confirm) compose.onNodeWithTag("confirm-draft-sync").performClick()
        else compose.onNodeWithText("Cancel").performClick()
        compose.waitUntil(10000) { !editor.state.value.loading && !editor.state.value.syncing }
    }

    @Test fun failedSaveSurvivesLockAndReopenThenConfirmedSyncSettlesLostReceiptWithoutOtherUploads() = runBlocking {
        val other = access().open(session, null)
        access().save(other, DraftText("Other synthetic draft", "Keep this local", emptyList()))
        val otherOperation = db.work().operation(scope.key, other.id)!!.operation(scope)
        // Recreate only test models before entering the editor, to hold its first actual save.
        lockApp(); compose.runOnIdle { models.clear(); models = ViewModelStore()
            saveEntered = CompletableDeferred(); saveRelease = CompletableDeferred(); createModels() }
        unlock(); compose.waitUntil(10000) { !online.state.value.busy && online.state.value.session != null }
        openEditor()
        val id = editor.state.value.draft!!.id
        val sql = db.openHelper.writableDatabase
        val pages = sql.query("PRAGMA page_count").use { check(it.moveToFirst()); it.getLong(0) }
        sql.query("PRAGMA max_page_count=$pages").use { check(it.moveToFirst()); assertEquals(pages, it.getLong(0)) }
        val complete = "Synthetic retained Markdown. ".repeat(2400)
        compose.onNodeWithTag("account-editor-body").performScrollTo().performTextReplacement(complete)
        compose.waitUntil(5000) { saveEntered!!.isCompleted }
        compose.onNodeWithTag("account-editor-title").performScrollTo().performTextReplacement("Newest title during entered save")
        lockApp(); saveRelease!!.complete(Unit)
        compose.waitUntil(10000) { editor.state.value.failed && !editor.state.value.saving }
        val failed = editor.state.value
        assertEquals(failed.revision, failed.preservedRevision)
        assertEquals(complete, buffers().read(scope, id)!!.text.markdown)
        assertEquals("Newest title during entered save", buffers().read(scope, id)!!.text.title)
        assertEquals(OnlineFixtures.note.markdown, db.work().draft(scope.key, id)!!.draft().text.markdown)
        assertTrue(backend.sent.isEmpty())
        sql.query("PRAGMA max_page_count=1073741823").use { check(it.moveToFirst()); assertTrue(it.getLong(0) > pages) }
        unlock(); waitEditor()
        compose.onNodeWithTag("account-editor-save").assertTextEquals("Recovery buffer saved · Draft save needs retry")
        compose.onNodeWithText("Done").performClick()
        compose.waitUntil(5000) { !editor.state.value.open }
        // Reopen storage and fresh models: newest text must come from the encrypted buffer.
        lockApp(); compose.runOnIdle { models.clear(); models = ViewModelStore() }
        db.close(); db = AccountWorkDatabase.open(context, key, "$name-work.db")
        compose.runOnIdle { saveEntered = null; saveRelease = null; createModels() }
        unlock(); compose.waitUntil(10000) { !online.state.value.busy && online.state.value.session != null }
        openDraftList(id)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Draft ${id.take(8)}", substring = true))
        compose.onNodeWithText("Draft ${id.take(8)}", substring = true).performClick()
        waitEditor()
        assertTrue(editor.state.value.draft!!.restored)
        assertEquals(complete, editor.state.value.draft!!.text.markdown)
        assertEquals("Newest title during entered save", editor.state.value.draft!!.text.title)
        assertEquals(OnlineFixtures.note.tags, editor.state.value.draft!!.text.tags)
        assertNull(buffers().read(scope, id)); assertTrue(backend.sent.isEmpty())
        compose.onNodeWithText("Done").performClick()
        openDraftList(id)
        sync(id, confirm = false); assertTrue(backend.sent.isEmpty())
        backend.loseResponse = true
        sync(id, confirm = true)
        compose.onNodeWithText("Connection or server retry hold", substring = true).assertExists()
        assertEquals(1, backend.sent.size); val frozen = backend.sent.single()
        val hold = db.work().uploadControl(scope.key)!!
        db.work().uploadControl(hold.copy(retryAt = 0)) // Simulate elapsed backoff; never wait on a wall clock.
        sync(id, confirm = true)
        compose.onNodeWithTag("sync-draft-$id").assertDoesNotExist()
        assertEquals(listOf(frozen, frozen), backend.sent.toList()); assertEquals(1, backend.receipts.size)
        assertEquals(complete, backend.notes[id]!!.markdown)
        assertFalse(db.work().draft(scope.key, id)!!.draft().dirty)
        assertNull(db.work().operation(scope.key, id))
        assertEquals(otherOperation, db.work().operation(scope.key, other.id)!!.operation(scope))
        assertFalse(backend.notes.containsKey(other.id))
    }

    @Test fun offlineEditPersistsAcrossLockThenPrivacyChangeBlocksFieldsWithoutLosingLocalWork() = runBlocking {
        openEditor(); backend.offline = true
        compose.runOnIdle { editor.checkAccess() }
        compose.waitUntil(10000) { editor.state.value.offline && !editor.state.value.checking }
        compose.onNodeWithTag("account-editor-body").performScrollTo().performTextReplacement("Newest offline synthetic text")
        waitSaved()
        val id = editor.state.value.draft!!.id
        val saved = db.work().draft(scope.key, id)!!.draft()
        val frozen = db.work().operation(scope.key, id)!!.operation(scope)
        lockApp(); assertTrue(backend.sent.isEmpty())
        backend.notes[id] = backend.notes[id]!!.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
        backend.offline = false
        unlock()
        compose.waitUntil(10000) { editor.state.value.blocked && !editor.state.value.checking }
        compose.onNodeWithTag("account-editor-body").assertDoesNotExist()
        compose.onNodeWithTag("account-editor-title").assertDoesNotExist()
        compose.onNodeWithText("Newest offline synthetic text").assertDoesNotExist()
        compose.onNodeWithTag("account-editor-message").assertTextContains("Current access could not be verified", substring = true)
        val kept = db.work().draft(scope.key, id)!!.draft()
        assertEquals(saved.text, kept.text); assertEquals(saved.generation, kept.generation)
        assertEquals("restricted", kept.status); assertEquals(0L, kept.offlineVerifiedAt)
        assertEquals(frozen, db.work().operation(scope.key, id)!!.operation(scope))
        assertTrue(backend.sent.isEmpty())
    }

    private inner class Backend : OnlineGateway {
        @Volatile var offline = false
        @Volatile var loseResponse = false
        val notes = ConcurrentHashMap<String, OnlineNote>().apply { put(OnlineFixtures.NOTE_ID, OnlineFixtures.note) }
        val receipts = ConcurrentHashMap<String, UploadReceipt>()
        val sent = CopyOnWriteArrayList<UploadOperation>()
        override fun restoreSession() = true
        override fun forgetSession() = Unit
        override fun offlineSession() = session.copy(csrf = "")
        override fun login(username: String, password: CharArray, code: CharArray) = true
        override fun session(): OnlineSession { if (offline) throw IOException("Synthetic offline"); return session }
        override fun download(session: OnlineSession, progress: (Int) -> Unit): List<OnlineNote> { session(); return notes.values.toList() }
        override fun snapshot(session: OnlineSession) = OnlineSnapshot(download(session) {}, "synthetic-cursor")
        override fun changes(session: OnlineSession, cursor: String) = OnlineChanges(download(session) {}, cursor, false)
        override fun readNote(session: OnlineSession, id: String): OnlineNote {
            session(); return notes[id] ?: throw OnlineFailure("Synthetic unavailable", 404, code = "note_unavailable")
        }
        override fun logout(session: OnlineSession) = Unit
        fun submit(operation: UploadOperation): UploadReceipt = synchronized(this) {
            session(); sent += operation
            receipts[operation.operationId]?.let { return@synchronized it }
            val old = notes[operation.noteId]
            if (old?.version != operation.baseVersion) throw OnlineFailure("Synthetic conflict", 409, code = "version_conflict")
            val version = (old?.version ?: 0) + 1
            notes[operation.noteId] = OnlineFixtures.note.copy(id = operation.noteId, version = version,
                title = operation.text.title, markdown = operation.text.markdown, tags = operation.text.tags)
            val receipt = UploadReceipt(operation.operationId, operation.noteId, version)
            receipts[operation.operationId] = receipt
            if (loseResponse) { loseResponse = false; throw IOException("Synthetic committed response lost") }
            receipt
        }
    }
}
