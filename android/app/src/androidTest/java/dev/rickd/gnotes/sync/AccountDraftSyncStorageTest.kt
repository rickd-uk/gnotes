package dev.rickd.gnotes.sync

import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AccountDraftSyncStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "create", "edit"))
    private class Client(var identity: OnlineSession) : AccountUploadClient {
        val notes = mutableMapOf<String, OnlineNote>()
        val receipts = mutableMapOf<String, UploadReceipt>()
        val sent = mutableListOf<UploadOperation>()
        var loseResponse = false
        var rejectConflict = false
        var emptyStatus = 400
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String) = notes[id]
            ?: throw OnlineFailure("Unavailable", 404, code = "note_unavailable")
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt {
            sent += operation
            receipts[operation.operationId]?.let { return it }
            if (operation.text.title.isBlank() && operation.text.markdown.isBlank())
                throw OnlineFailure("Empty note", emptyStatus, code = "invalid_request")
            if (rejectConflict) throw OnlineFailure("Conflict", 409, code = "version_conflict")
            val version = (notes[operation.noteId]?.version ?: 0) + 1
            notes[operation.noteId] = OnlineFixtures.note.copy(id = operation.noteId, version = version,
                title = operation.text.title, markdown = operation.text.markdown, tags = operation.text.tags)
            val receipt = UploadReceipt(operation.operationId, operation.noteId, version)
            receipts[operation.operationId] = receipt
            if (loseResponse) { loseResponse = false; throw IOException("Synthetic committed response lost") }
            return receipt
        }
    }
    @Test fun lostCreateReceiptReopensAndSettlesBeforeNewerTextWithoutUploadingOtherDrafts() = runBlocking {
        val name = "test-explicit-sync-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var db = AccountWorkDatabase.open(context, key, name)
        val client = Client(session)
        try {
            var access = RoomAccountEditorAccess(client) { db }
            val original = access.open(session, null)
            val text = DraftText("Newest phone title", "Keep all saved Markdown", listOf("tag"))
            val earlier = access.save(original, DraftText("Earlier", "Frozen create", emptyList()))
            access.save(earlier, text)
            val other = access.open(session, null)
            access.save(other, DraftText("Other", "Do not upload", emptyList()))
            val frozenOther = db.work().operation(other.scope.key, other.id)!!.operation(other.scope)
            client.loseResponse = true
            assertEquals("retry", access.synchronize(session, original.id).run.state)
            val first = client.sent.single()
            db.close(); db = AccountWorkDatabase.open(context, key, name)
            access = RoomAccountEditorAccess(client) { db }
            // Seeing the committed create before its receipt cannot replace its frozen request.
            assertTrue(runCatching { access.open(session, original.id) }.isFailure)
            assertEquals("retry", access.synchronize(session, original.id).run.state)
            assertEquals(1, client.sent.size)
            val hold = db.work().uploadControl(original.scope.key)!!
            db.work().uploadControl(hold.copy(retryAt = 0)) // Simulate elapsed backoff without sleeping.
            val result = access.synchronize(session, original.id)
            assertEquals(2, result.run.committed)
            assertEquals(first, client.sent[1])
            assertNotEquals(first.operationId, client.sent[2].operationId)
            assertEquals(text, DraftText.from(client.notes[original.id]!!))
            assertFalse(db.work().draft(original.scope.key, original.id)!!.draft().dirty)
            assertNull(db.work().operation(original.scope.key, original.id))
            assertEquals(listOf(other.id), result.drafts.map { it.id })
            assertEquals(frozenOther, db.work().operation(other.scope.key, other.id)!!.operation(other.scope))
            assertTrue(client.sent.all { it.noteId == original.id })
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun conflictKeepsFrozenOperationAndLocalTextForExplicitRecovery() = runBlocking {
        val name = "test-explicit-conflict-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val db = AccountWorkDatabase.open(context, key, name)
        val client = Client(session).apply { notes[OnlineFixtures.NOTE_ID] = OnlineFixtures.note }
        try {
            val access = RoomAccountEditorAccess(client) { db }
            val draft = access.open(session, OnlineFixtures.NOTE_ID)
            val text = DraftText("Phone", "Preserve conflict text", draft.text.tags)
            access.save(draft, text)
            val frozen = db.work().operation(draft.scope.key, draft.id)!!.operation(draft.scope)
            client.notes[draft.id] = OnlineFixtures.note.copy(version = 10, markdown = "Website changed")
            client.rejectConflict = true
            val result = access.synchronize(session, draft.id)
            assertEquals(1, result.run.paused); assertTrue(result.drafts.single().needsReview)
            val kept = db.work().draft(draft.scope.key, draft.id)!!.draft()
            assertEquals(text, kept.text); assertEquals("version_conflict", kept.pauseReason)
            assertEquals(frozen, db.work().operation(draft.scope.key, draft.id)!!.operation(draft.scope))
            access.synchronize(session, draft.id); assertEquals(1, client.sent.size)
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun onlyVerifiedReauthenticationClearsSignInHoldAndNeverStartsUpload() = runBlocking {
        val name = "test-explicit-auth-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val db = AccountWorkDatabase.open(context, key, name)
        val client = Client(session)
        try {
            val access = RoomAccountEditorAccess(client) { db }
            val draft = access.open(session, null)
            access.save(draft, DraftText("Phone", "Auth hold", emptyList()))
            val recovery = ExistingAccountWorkAccess(client) { db }
            recovery.pause(session)
            assertEquals("sign_in", access.synchronize(session, draft.id).run.state)
            assertTrue(client.sent.isEmpty())
            client.identity = session.copy(accountId = UUID.randomUUID().toString())
            assertTrue(runCatching { recovery.authenticated(session) }.isFailure)
            assertEquals("sign_in", db.work().uploadControl(draft.scope.key)?.reason)
            client.identity = session
            recovery.authenticated(session)
            assertNull(db.work().uploadControl(draft.scope.key)?.reason)
            assertTrue(client.sent.isEmpty())
            db.work().uploadControl(UploadControlRow(draft.scope.key, "retry", Long.MAX_VALUE, 2))
            recovery.authenticated(session)
            assertEquals("retry", db.work().uploadControl(draft.scope.key)?.reason)
            client.identity = session.copy(epoch = UUID.randomUUID().toString())
            assertTrue(runCatching { access.synchronize(session, draft.id) }.isFailure)
            assertEquals("quarantined", db.work().partition(draft.scope.key)?.state)
            assertTrue(client.sent.isEmpty())
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun emptyDraftNeverFreezesOrSubmitsAnInvalidRequest() = runBlocking {
        val name = "test-sync-empty-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val db = AccountWorkDatabase.open(context, key, name)
        val client = Client(session)
        try {
            val access = RoomAccountEditorAccess(client) { db }
            val draft = access.open(session, null)
            access.save(draft, DraftText("  ", "\n", emptyList()))
            assertNull(db.work().operation(draft.scope.key, draft.id))
            assertEquals("empty", access.synchronize(session, draft.id).run.state)
            assertTrue(client.sent.isEmpty())
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun legacyEmptyCreateIsReplacedOnlyAfterDefinitiveRejectionNotUncertainFailure() = runBlocking {
        val name = "test-sync-legacy-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val db = AccountWorkDatabase.open(context, key, name)
        val client = Client(session)
        try {
            val scope = AccountScope.from(session); db.work().activate(scope)
            val legacy = db.work().create(scope, UUID.randomUUID().toString(), DraftText("", "", emptyList()))
            val frozen = db.work().operation(scope.key, legacy.noteId)!!.operation(scope)
            val text = DraftText("Meaningful title", "Keep all newer text", listOf("tag"))
            db.work().save(scope, legacy.noteId, legacy.generation, text)
            val access = RoomAccountEditorAccess(client) { db }
            client.emptyStatus = 503
            assertEquals("retry", access.synchronize(session, legacy.noteId).run.state)
            assertFalse(db.work().replaceRejectedEmptyCreate(scope, legacy.noteId))
            assertEquals(frozen, db.work().operation(scope.key, legacy.noteId)!!.operation(scope))
            db.work().uploadControl(db.work().uploadControl(scope.key)!!.copy(retryAt = 0))
            client.emptyStatus = 400
            val result = access.synchronize(session, legacy.noteId)
            assertEquals(1, result.run.committed); assertEquals(0, result.run.paused)
            assertFalse(result.pending); assertFalse(result.needsReview)
            assertEquals(listOf(frozen, frozen), client.sent.take(2))
            assertNotEquals(frozen.operationId, client.sent.last().operationId)
            assertEquals(text, DraftText.from(client.notes[legacy.noteId]!!))
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun persistedDefinitiveEmptyCreateRejectionCanResumeAfterReopen() = runBlocking {
        val name = "test-sync-rejected-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var db = AccountWorkDatabase.open(context, key, name)
        val client = Client(session)
        try {
            val scope = AccountScope.from(session); db.work().activate(scope)
            val legacy = db.work().create(scope, UUID.randomUUID().toString(), DraftText("", "", emptyList()))
            db.work().save(scope, legacy.noteId, legacy.generation, DraftText("Recovered", "Saved text", emptyList()))
            assertEquals(1, AccountUploader(RoomAccountWorkStore(db), client).synchronize(scope, noteId = legacy.noteId).paused)
            db.close(); db = AccountWorkDatabase.open(context, key, name)
            val result = RoomAccountEditorAccess(client) { db }.synchronize(session, legacy.noteId)
            assertEquals(1, result.run.committed); assertFalse(result.pending)
            assertEquals("Saved text", client.notes[legacy.noteId]!!.markdown)
        } finally { db.close(); context.deleteDatabase(name); key.fill(0) }
    }
}
