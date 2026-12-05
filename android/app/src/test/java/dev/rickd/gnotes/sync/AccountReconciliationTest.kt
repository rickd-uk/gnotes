package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountReconciliationTest {
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "snapshot", "changes", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val text = DraftText("Phone title", "Unsynced phone text", listOf("phone"))
    private val base = DraftText.from(OnlineFixtures.note)
    private fun store() = MemoryWorkStore().apply {
        seed(scope, AccountDraft(OnlineFixtures.NOTE_ID, 1, 0, text, 9, base))
    }
    private class Client(var identity: OnlineSession) : AccountUploadClient {
        val reads = mutableListOf<String>()
        var readBlock: suspend (String) -> OnlineNote = { OnlineFixtures.note.copy(id = it) }
        override suspend fun session() = identity
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Access checks must never submit")
        override suspend fun read(session: OnlineSession, id: String): OnlineNote { reads += id; return readBlock(id) }
    }
    @Test fun conflictKeepsTypingFrozenRequestAndRetryHoldWithoutAuthorizingResolution() = runTest {
        val store = store(); val client = Client(session)
        val frozen = store.operations.toMap()
        val hold = UploadControl("retry", 99999, 3); store.control(scope, hold)
        client.readBlock = { OnlineFixtures.note.copy(version = 10, markdown = "Website edit") }
        assertEquals(ReconciliationRun(1), AccountUploader(store, client).reconcile(scope))
        val draft = store.draft(scope, OnlineFixtures.NOTE_ID)!!
        assertEquals(text, draft.text); assertEquals(1L, draft.generation); assertEquals(0L, draft.acknowledgedGeneration)
        assertEquals("conflict", draft.status); assertNull(draft.pauseReason)
        assertEquals(frozen, store.operations); assertEquals(hold, store.control(scope))
    }
    @Test fun privateDeletedAndMissingNotesKeepOriginalTextAndOperations() = runTest {
        for (kind in listOf("private", "deleted", "missing")) {
            val store = store(); val client = Client(session); val frozen = store.operations.toMap()
            client.readBlock = {
                if (kind == "missing") throw OnlineFailure("Unavailable", 404, code = "note_unavailable")
                OnlineFixtures.note.copy(version = 10, kind = kind, title = null, markdown = null, tags = emptyList())
            }
            AccountUploader(store, client).reconcile(scope)
            val draft = store.draft(scope, OnlineFixtures.NOTE_ID)!!
            assertEquals(if (kind == "private") "restricted" else "unavailable", draft.status)
            assertEquals(text, draft.text); assertEquals(frozen, store.operations)
        }
    }
    @Test fun missingUnsentCreateRemainsQueuedForItsOriginalRequest() = runTest {
        val store = MemoryWorkStore().apply { seed(scope, AccountDraft(OnlineFixtures.NOTE_ID, 1, 0, text, null, null)) }
        val client = Client(session).apply { readBlock = { throw OnlineFailure("Unavailable", 404, code = "note_unavailable") } }
        val before = store.draft(scope, OnlineFixtures.NOTE_ID); val frozen = store.operations.toMap()
        AccountUploader(store, client).reconcile(scope)
        assertEquals(before, store.draft(scope, OnlineFixtures.NOTE_ID)); assertEquals(frozen, store.operations)
    }
    @Test fun epochChangeDuringReadQuarantinesWithoutApplyingResponseOrReplacingRequests() = runTest {
        val store = store(); val client = Client(session); val original = store.draft(scope, OnlineFixtures.NOTE_ID)
        val frozen = store.operations.toMap()
        client.readBlock = { client.identity = session.copy(epoch = UUID.randomUUID().toString()); OnlineFixtures.note.copy(version = 10) }
        val failure = runCatching { AccountUploader(store, client).reconcile(scope) }.exceptionOrNull() as OnlineFailure
        assertEquals("epoch_mismatch", failure.code); assertEquals("quarantined", store.partitionState(scope))
        assertEquals(original, store.draft(scope, OnlineFixtures.NOTE_ID)); assertEquals(frozen, store.operations)
        client.reads.clear()
        assertTrue(runCatching { AccountUploader(store, client).reconcile(scope) }.isFailure)
        assertTrue(client.reads.isEmpty())
    }
    @Test fun changedAccountAndMissingReadCapabilityCannotReadOrApplyStatus() = runTest {
        for (changeDuringRead in listOf(false, true)) {
            val store = store(); val client = Client(session); val original = store.draft(scope, OnlineFixtures.NOTE_ID)
            val other = session.copy(accountId = UUID.randomUUID().toString())
            if (changeDuringRead) client.readBlock = { client.identity = other; OnlineFixtures.note.copy(version = 10) }
            else client.identity = other
            assertTrue(runCatching { AccountUploader(store, client).reconcile(scope) }.isFailure)
            assertEquals(original, store.draft(scope, OnlineFixtures.NOTE_ID))
            if (!changeDuringRead) assertTrue(client.reads.isEmpty())
        }
        val client = Client(session.copy(capabilities = emptySet()))
        assertTrue(runCatching { AccountUploader(store(), client).reconcile(scope) }.isFailure)
        assertTrue(client.reads.isEmpty())
    }
    @Test fun paginationIncludesDraftsWithoutQueuedOperationsAndMakesProgress() = runTest {
        val store = store(); val client = Client(session)
        repeat(4) { store.seed(scope, AccountDraft(UUID.randomUUID().toString(), 0, 0, base, 9, base)) }
        val uploader = AccountUploader(store, client)
        val first = uploader.reconcile(scope, limit = 2)
        val second = uploader.reconcile(scope, first.nextAfter!!, limit = 2)
        val third = uploader.reconcile(scope, second.nextAfter!!, limit = 2)
        assertEquals(listOf(2, 2, 1), listOf(first.checked, second.checked, third.checked))
        assertNull(third.nextAfter); assertEquals(5, client.reads.distinct().size)
        assertEquals(client.reads.sorted(), client.reads)
    }
    @Test fun uncertainErrorsAndCancellationNeverBecomeDefinitiveRejections() = runTest {
        for (failure in listOf(IOException("Disconnected"), OnlineFailure("Missing route", 404, code = "endpoint_unavailable"))) {
            val store = store(); val client = Client(session); val original = store.draft(scope, OnlineFixtures.NOTE_ID)
            client.readBlock = { throw failure }
            assertTrue(runCatching { AccountUploader(store, client).reconcile(scope) }.isFailure)
            assertEquals(original, store.draft(scope, OnlineFixtures.NOTE_ID))
        }
        val store = store(); val client = Client(session); val original = store.draft(scope, OnlineFixtures.NOTE_ID)
        client.readBlock = { awaitCancellation() }
        val job = launch { AccountUploader(store, client).reconcile(scope) }
        runCurrent(); job.cancelAndJoin()
        assertEquals(original, store.draft(scope, OnlineFixtures.NOTE_ID))
    }
    @Test fun checkingReadyDirtyDraftNeverInventsANewOperation() = runTest {
        val store = store(); store.operations.clear()
        AccountUploader(store, Client(session)).reconcile(scope)
        assertTrue(store.operations.isEmpty()); assertEquals(text, store.draft(scope, OnlineFixtures.NOTE_ID)!!.text)
    }
    @Test fun epochMismatchResponseRefreshesIdentityAndQuarantinesFrozenWork() = runTest {
        val store = store(); val client = Client(session); val frozen = store.operations.toMap()
        client.readBlock = {
            client.identity = session.copy(epoch = UUID.randomUUID().toString())
            throw OnlineFailure("Dataset restored", 409, code = "epoch_mismatch")
        }
        assertTrue(runCatching { AccountUploader(store, client).reconcile(scope) }.isFailure)
        assertEquals("quarantined", store.partitionState(scope)); assertEquals(frozen, store.operations)
    }
    @Test fun reconciliationWaitsForAnInFlightUploaderBeforeObservingItsReceipt() = runTest {
        val store = store(); val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        var note = OnlineFixtures.note
        val reads = mutableListOf<String>()
        val client = object : AccountUploadClient {
            override suspend fun session() = this@AccountReconciliationTest.session
            override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt {
                entered.complete(Unit); release.await()
                note = note.copy(version = 10, title = text.title, markdown = text.markdown, tags = text.tags)
                return UploadReceipt(operation.operationId, operation.noteId, 10)
            }
            override suspend fun read(session: OnlineSession, id: String): OnlineNote { reads += id; return note }
        }
        val upload = async { AccountUploader(store, client).synchronize(scope) }
        entered.await()
        val checking = async { AccountUploader(store, client).reconcile(scope) }
        runCurrent(); assertTrue(reads.isEmpty()); assertFalse(checking.isCompleted)
        release.complete(Unit)
        assertEquals(1, upload.await().committed); assertEquals(1, checking.await().checked)
        assertFalse(store.draft(scope, OnlineFixtures.NOTE_ID)!!.dirty)
        assertTrue(store.operations.isEmpty())
    }

}
