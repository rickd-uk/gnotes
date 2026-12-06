package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountUploaderTest {
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "snapshot", "changes", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val base = DraftText.from(OnlineFixtures.note)
    private val local = DraftText("Local title", "Keep phone edit", listOf("tag"))
    private fun store() = MemoryWorkStore().apply { seed(scope, AccountDraft(OnlineFixtures.NOTE_ID, 1, 0, local, 9, base)) }
    private class Client(var identity: OnlineSession, var current: OnlineNote = OnlineFixtures.note) : AccountUploadClient {
        var readFailure: OnlineFailure? = null
        var sessions = 0
        val sent = mutableListOf<UploadOperation>()
        var submitBlock: suspend (UploadOperation) -> UploadReceipt = { op ->
            current = current.copy(version = current.version + 1, title = op.text.title, markdown = op.text.markdown, tags = op.text.tags)
            UploadReceipt(op.operationId, op.noteId, current.version)
        }
        override suspend fun session() = identity.also { sessions++ }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt { sent += operation; return submitBlock(operation) }
        override suspend fun read(session: OnlineSession, id: String): OnlineNote { readFailure?.let { throw it }; return current }
    }

    @Test fun lostResponseAndRestartRespectPersistedBackoffAndReuseFrozenRequest() = runTest {
        val store = store(); val client = Client(session)
        var clock = 100000L
        val uploader = AccountUploader(store, client, { clock })
        val success = client.submitBlock
        var lost = true
        client.submitBlock = { op -> if (lost) { lost = false; throw IOException("Lost response") } else success(op) }
        assertEquals("retry", uploader.synchronize(scope).state)
        val first = client.sent.single()
        val restarted = AccountUploader(store, client, { clock })
        val sessions = client.sessions
        assertEquals("retry", restarted.synchronize(scope).state)
        assertEquals(sessions, client.sessions)
        clock += 5000
        assertEquals(1, restarted.synchronize(scope).committed)
        assertEquals(listOf(first, first), client.sent)
        assertFalse(store.draft(scope, first.noteId)!!.dirty)
    }
    @Test fun selectedDraftSyncNeverSubmitsOtherQueuedDrafts() = runTest {
        val store = store(); val client = Client(session)
        val other = "90000000-0000-4000-8000-000000000009"
        store.seed(scope, AccountDraft(other, 1, 0, local, 9, base))
        val otherRequest = store.pending(scope, other)
        assertEquals(1, AccountUploader(store, client).synchronize(scope, noteId = OnlineFixtures.NOTE_ID).committed)
        assertEquals(listOf(OnlineFixtures.NOTE_ID), client.sent.map { it.noteId })
        assertEquals(otherRequest, store.pending(scope, other))
        assertTrue(store.draft(scope, other)!!.dirty)
    }

    @Test fun rateLimitAndAuthHoldsSurviveRunsAndDifferentAccountCannotResume() = runTest {
        val store = store(); val client = Client(session); var clock = 100000L
        val uploader = AccountUploader(store, client, { clock })
        client.submitBlock = { throw OnlineFailure("Wait", 429, 60) }
        assertEquals(160000L, uploader.synchronize(scope).retryAt)
        clock += 5000
        uploader.synchronize(scope)
        assertEquals(1, client.sent.size)
        clock += 60000
        client.submitBlock = { throw OnlineFailure("Expired", 401) }
        assertEquals("sign_in", uploader.synchronize(scope).state)
        assertEquals("sign_in", uploader.synchronize(scope).state)
        assertEquals(2, client.sent.size)
        client.identity = session.copy(accountId = UUID.randomUUID().toString())
        assertEquals("access_denied", uploader.resumeAfterSignIn(scope).state)
        assertEquals("access_denied", uploader.synchronize(scope).state)
        client.identity = session
        assertEquals("idle", uploader.resumeAfterSignIn(scope).state)
        assertNotNull(store.pending(scope, OnlineFixtures.NOTE_ID))
    }

    @Test fun csrfRetriesExactlyOnceWithSameOperationAndThenPauses() = runTest {
        val store = store(); val client = Client(session)
        client.submitBlock = { throw OnlineFailure("CSRF", 403, code = "csrf_invalid") }
        val uploader = AccountUploader(store, client)
        assertEquals("access_denied", uploader.synchronize(scope).state)
        assertEquals(2, client.sent.size)
        assertEquals(client.sent[0], client.sent[1])
        uploader.synchronize(scope)
        assertEquals(2, client.sent.size)
    }

    @Test fun twoControllersSerializeAndTypingDuringUploadRemainsQueued() = runTest {
        val store = store(); val client = Client(session)
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val success = client.submitBlock
        client.submitBlock = { op -> entered.complete(Unit); release.await(); success(op) }
        val first = async { AccountUploader(store, client).synchronize(scope, 1) }
        entered.await()
        store.edit(scope, OnlineFixtures.NOTE_ID, DraftText("Newer", "Typing while request runs", emptyList()))
        val second = async { AccountUploader(store, client).synchronize(scope, 1) }
        runCurrent()
        assertEquals(1, client.sent.size)
        release.complete(Unit)
        assertEquals(1, first.await().committed)
        assertEquals(1, second.await().committed)
        assertEquals(2, client.sent.size)
        assertEquals("Typing while request runs", client.sent.last().text.markdown)
        assertNotEquals(client.sent.first().operationId, client.sent.last().operationId)
        assertFalse(store.draft(scope, OnlineFixtures.NOTE_ID)!!.dirty)
    }

    @Test fun diskAcknowledgmentFailureKeepsOriginalQueueForIdempotentReplay() = runTest {
        val store = store(); val client = Client(session)
        val receipt = CompletableDeferred<UploadReceipt>()
        client.submitBlock = { op -> if (!receipt.isCompleted) receipt.complete(UploadReceipt(op.operationId, op.noteId, 10)); receipt.await() }
        store.failAcknowledgment = true
        assertEquals("storage", AccountUploader(store, client).synchronize(scope).state)
        assertTrue(store.draft(scope, OnlineFixtures.NOTE_ID)!!.dirty)
        store.failAcknowledgment = false
        client.current = OnlineFixtures.note.copy(version = 10, title = local.title, markdown = local.markdown, tags = local.tags)
        assertEquals(1, AccountUploader(store, client).synchronize(scope).committed)
        assertEquals(client.sent[0], client.sent[1])
    }

    @Test fun cancellationPreservesFrozenOperationWithoutAutomaticCredentialOrWriteRetry() = runTest {
        val store = store(); val client = Client(session)
        val entered = CompletableDeferred<Unit>()
        client.submitBlock = { entered.complete(Unit); awaitCancellation() }
        val job = launch { AccountUploader(store, client).synchronize(scope) }
        entered.await(); job.cancelAndJoin()
        assertEquals(client.sent.single(), store.pending(scope, OnlineFixtures.NOTE_ID))
        assertNull(store.control(scope).reason)
    }

    @Test fun historicalReceiptDoesNotAuthorizeDisplayingNewlyPrivateOrUnavailableContent() = runTest {
        val store = store(); val client = Client(session)
        client.submitBlock = { operation ->
            client.current = OnlineFixtures.note.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList())
            UploadReceipt(operation.operationId, operation.noteId, 10)
        }
        val uploader = AccountUploader(store, client)
        assertEquals(1, uploader.synchronize(scope).committed)
        assertEquals("restricted", store.draft(scope, OnlineFixtures.NOTE_ID)!!.status)
        assertNull(store.draft(scope, OnlineFixtures.NOTE_ID)!!.remote)
        assertEquals(1, uploader.summary(scope).restricted)
        val missingStore = store(); val missingClient = Client(session).apply { readFailure = OnlineFailure("Unavailable", 404) }
        val missing = AccountUploader(missingStore, missingClient).synchronize(scope)
        assertEquals(1, missing.committed); assertEquals(1, missing.paused)
        assertEquals("unavailable", missingStore.draft(scope, OnlineFixtures.NOTE_ID)!!.status)
    }

    @Test fun anOldConflictChoiceCannotDiscardANewerResolvedGeneration() = runTest {
        val store = store(); val client = Client(session, OnlineFixtures.note.copy(version = 10))
        client.submitBlock = { throw OnlineFailure("Conflict", 409, code = "version_conflict") }
        val uploader = AccountUploader(store, client)
        uploader.synchronize(scope)
        val review = checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
        uploader.resolveConflict(review, ConflictChoice.USE_LOCAL)
        try { uploader.resolveConflict(review, ConflictChoice.USE_REMOTE); fail("Stale choice discarded a newer generation") }
        catch (_: IllegalStateException) { }
        assertEquals(local, store.draft(scope, OnlineFixtures.NOTE_ID)!!.text)
        assertNotNull(store.pending(scope, OnlineFixtures.NOTE_ID))
    }

    @Test fun mismatchedErrorStatusCannotTurnUncertainDeliveryIntoAReplaceableConflict() = runTest {
        val store = store(); val client = Client(session)
        client.submitBlock = { throw OnlineFailure("Uncertain upstream result", 503, code = "version_conflict") }
        val original = store.pending(scope, OnlineFixtures.NOTE_ID)
        assertEquals("retry", AccountUploader(store, client).synchronize(scope).state)
        assertEquals(original, store.pending(scope, OnlineFixtures.NOTE_ID))
        assertNull(store.draft(scope, OnlineFixtures.NOTE_ID)!!.pauseReason)
    }

    @Test fun epochChangeQuarantinesOldDraftsAndAccountMismatchCannotReadRecoverySummary() = runTest {
        val store = store(); val client = Client(session.copy(epoch = UUID.randomUUID().toString()))
        val uploader = AccountUploader(store, client)
        assertEquals("recovery", uploader.synchronize(scope).state)
        assertEquals("quarantined", store.partitionState(scope))
        assertTrue(client.sent.isEmpty())
        assertEquals(local, store.draft(scope, OnlineFixtures.NOTE_ID)!!.text)
        assertTrue(uploader.summary(scope).quarantined)
        client.identity = session.copy(accountId = UUID.randomUUID().toString())
        try { uploader.summary(scope); fail("Other account viewed recovery") } catch (_: OnlineFailure) { }
        assertEquals("recovery", uploader.synchronize(scope).state)
    }

    @Test fun conflictReviewRequiresFreshRemoteAndLocalChoiceUsesNewIdAndCurrentBase() = runTest {
        val store = store(); val client = Client(session, OnlineFixtures.note.copy(version = 10, markdown = "Website edit"))
        client.submitBlock = { throw OnlineFailure("Conflict", 409, code = "version_conflict") }
        val uploader = AccountUploader(store, client)
        assertEquals(1, uploader.synchronize(scope).paused)
        val originalId = client.sent.single().operationId
        val review = checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
        assertEquals(base, review.base); assertEquals(local, review.local)
        assertEquals("Website edit", review.remote.markdown)
        client.current = client.current.copy(version = 11, markdown = "Even newer website edit")
        assertEquals("review_changed", uploader.resolveConflict(review, ConflictChoice.USE_LOCAL))
        assertEquals(local, store.draft(scope, OnlineFixtures.NOTE_ID)!!.text)
        val refreshed = checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
        assertEquals("resolved", uploader.resolveConflict(refreshed, ConflictChoice.USE_LOCAL))
        val queued = checkNotNull(store.pending(scope, OnlineFixtures.NOTE_ID))
        assertNotEquals(originalId, queued.operationId)
        assertEquals(11L, queued.baseVersion)
        assertEquals(local, queued.text)
    }

    @Test fun remoteChoiceIsExplicitAndPrivacyOrNewTypingInvalidatesAReviewedDecision() = runTest {
        val store = store(); val client = Client(session, OnlineFixtures.note.copy(version = 10, markdown = "Website"))
        client.submitBlock = { throw OnlineFailure("Conflict", 409, code = "version_conflict") }
        val uploader = AccountUploader(store, client)
        uploader.synchronize(scope)
        val review = checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
        client.current = client.current.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList())
        assertEquals("restricted", uploader.resolveConflict(review, ConflictChoice.USE_REMOTE))
        assertNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
        assertEquals(local, store.draft(scope, OnlineFixtures.NOTE_ID)!!.text)
        client.current = OnlineFixtures.note.copy(version = 12, markdown = "Unlocked website")
        val unlocked = checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
        assertEquals("resolved", uploader.resolveConflict(unlocked, ConflictChoice.USE_REMOTE))
        assertNull(store.pending(scope, OnlineFixtures.NOTE_ID))
        assertEquals("Unlocked website", store.draft(scope, OnlineFixtures.NOTE_ID)!!.text.markdown)
        assertFalse(store.draft(scope, OnlineFixtures.NOTE_ID)!!.dirty)
    }
}
