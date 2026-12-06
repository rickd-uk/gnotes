package dev.rickd.gnotes.sync

import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AccountEditorStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "create", "edit"))
    private var identity = session
    private var offline = false
    private var remote = OnlineFixtures.note
    private var offlineAfterRead = false
    private val client = object : AccountUploadClient {
        override suspend fun session(): OnlineSession { if (offline) throw IOException("Offline"); return identity }
        override suspend fun read(session: OnlineSession, id: String): OnlineNote {
            if (offline) throw IOException("Offline")
            if (id != remote.id) throw OnlineFailure("Unavailable", 404, code = "note_unavailable")
            if (offlineAfterRead) offline = true
            return remote
        }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Editor must never upload")
    }
    @Test fun newAccountDraftSavesOfflineAndReopensWithoutReplacingFrozenCreate() = runBlocking {
        val name = "test-editor-create-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var database = AccountWorkDatabase.open(context, key, name)
        try {
            var access = RoomAccountEditorAccess(client) { database }
            val draft = access.open(session, null)
            assertNull(database.work().operation(draft.scope.key, draft.id))
            offline = true
            val text = DraftText("Phone title", "Offline account Markdown", emptyList())
            val saved = access.save(draft, text)
            val frozen = database.work().operation(draft.scope.key, draft.id)!!.operation(draft.scope)
            database.close(); database = AccountWorkDatabase.open(context, key, name)
            access = RoomAccountEditorAccess(client) { database }; offline = false
            val reopened = access.open(session, draft.id)
            assertEquals(text, reopened.text); assertEquals(saved.generation, reopened.generation)
            assertEquals(frozen, database.work().operation(draft.scope.key, draft.id)!!.operation(draft.scope))
            assertEquals(listOf(draft.id), access.drafts(session).map { it.id })
            assertTrue(runCatching { access.save(draft, DraftText("Stale", "Must not replace", emptyList())) }.isFailure)
            assertEquals(text, database.work().draft(draft.scope.key, draft.id)!!.draft().text)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun editsKeepTagsAndFrozenRequestWhilePrivacyAndEpochChangesBlockReopening() = runBlocking {
        val name = "test-editor-existing-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            remote = remote.copy(tags = listOf("keep-tag"))
            val access = RoomAccountEditorAccess(client) { database }
            val first = access.open(session, remote.id)
            val updated = access.save(first, DraftText("Phone", "Keep account edits", first.text.tags))
            val frozen = database.work().operation(first.scope.key, first.id)!!.operation(first.scope)
            access.save(updated, DraftText("Newest", "Newer account edits", updated.text.tags))
            assertEquals(frozen, database.work().operation(first.scope.key, first.id)!!.operation(first.scope))
            remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
            assertTrue(runCatching { access.open(session, first.id) }.isFailure)
            val kept = database.work().draft(first.scope.key, first.id)!!.draft()
            assertEquals("restricted", kept.status); assertEquals("Newer account edits", kept.text.markdown)
            assertEquals(listOf("keep-tag"), kept.text.tags)
            identity = session.copy(epoch = UUID.randomUUID().toString())
            assertTrue(runCatching { access.open(session, first.id) }.isFailure)
            assertEquals("quarantined", database.work().partition(first.scope.key)!!.state)
            assertTrue(runCatching { access.save(updated, updated.text) }.isFailure)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun cleanRemoteBaseCannotAdvanceThenAcceptAnOldEditorBuffer() = runBlocking {
        val name = "test-editor-base-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            val access = RoomAccountEditorAccess(client) { database }
            val first = access.open(session, remote.id)
            remote = remote.copy(version = 10, markdown = "New website version")
            assertTrue(runCatching { access.check(session, first) }.isFailure)
            assertTrue(runCatching { access.save(first, DraftText("Old buffer", "Cannot overwrite", emptyList())) }.isFailure)
            val current = database.work().draft(first.scope.key, first.id)!!.draft()
            assertEquals(10L, current.baseVersion); assertEquals("New website version", current.text.markdown)
            assertNull(database.work().operation(first.scope.key, first.id))
            identity = session.copy(accountId = UUID.randomUUID().toString())
            assertTrue(runCatching { access.open(session, first.id) }.isFailure)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun accessChecksPreserveDirtyTextAndFrozenRequestWhenNoteBecomesPrivate() = runBlocking {
        val name = "test-editor-poll-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var db = AccountWorkDatabase.open(context, key, name)
        try {
            val access = RoomAccountEditorAccess(client) { db }
            val first = access.open(session, remote.id)
            val saved = access.save(first, DraftText("Keep phone", "Keep all Markdown", listOf("tag")))
            val frozen = db.work().operation(saved.scope.key, saved.id)!!.operation(saved.scope)
            remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
            assertTrue(runCatching { access.check(session, saved) }.isFailure)
            db.close(); db = AccountWorkDatabase.open(context, key, name)
            val kept = db.work().draft(saved.scope.key, saved.id)!!.draft()
            assertEquals("restricted", kept.status); assertEquals(saved.text, kept.text)
            assertNull(kept.remote); assertEquals(frozen, db.work().operation(saved.scope.key, saved.id)!!.operation(saved.scope))
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun outageAfterPrivateResponseCannotBecomeAnOrdinaryOfflineWarning() = runBlocking {
        val name = "test-editor-response-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val db = AccountWorkDatabase.open(context, key, name)
        try {
            val access = RoomAccountEditorAccess(client) { db }
            val first = access.open(session, remote.id)
            remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
            offlineAfterRead = true
            val failure = runCatching { access.check(session, first) }.exceptionOrNull()
            assertTrue(failure is IllegalStateException); assertTrue(failure!!.cause is IOException)
            assertNull(db.work().operation(first.scope.key, first.id))
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun capabilityLossBlocksAccessCheckWithoutCreatingAnOperation() = runBlocking {
        val name = "test-editor-capability-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val db = AccountWorkDatabase.open(context, key, name)
        try {
            val access = RoomAccountEditorAccess(client) { db }
            val first = access.open(session, remote.id)
            identity = session.copy(capabilities = setOf("read"))
            assertTrue(runCatching { access.check(session, first) }.isFailure)
            assertNull(db.work().operation(first.scope.key, first.id))
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
}
