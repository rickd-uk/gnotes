package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ConflictResolutionGuardTest {
    private val session = OnlineFixtures.session
    private val scope = AccountScope.from(session)
    private val local = DraftText("Phone", "Original phone text", listOf("phone"))
    private val store = MemoryWorkStore().apply {
        seed(scope, AccountDraft(OnlineFixtures.NOTE_ID, 1, 0, local, 9, DraftText.from(OnlineFixtures.note)))
    }
    private var identity = session
    private var remote = OnlineFixtures.note.copy(version = 10, markdown = "Website version")
    private val client = object : AccountUploadClient {
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String) = remote
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No uploads")
    }
    private val uploader = AccountUploader(store, client)
    private suspend fun review(): ConflictReview {
        store.hold(scope, OnlineFixtures.NOTE_ID, "version_conflict")
        return checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
    }
    @Test fun failedPreservationCannotReplaceLocalTextOrFrozenRequest() = runTest {
        val review = review(); val original = store.draft(scope, review.noteId); val operations = store.operations.toMap()
        assertTrue(runCatching {
            uploader.resolveConflict(review, ConflictChoice.USE_REMOTE) { throw IOException("Full storage") }
        }.isFailure)
        assertEquals(original, store.draft(scope, review.noteId)); assertEquals(operations, store.operations)
    }
    @Test fun changedWebsiteDuringPreservationRequiresAnotherReview() = runTest {
        val review = review(); val operations = store.operations.toMap(); var saved: DraftText? = null
        assertEquals("review_changed", uploader.resolveConflict(review, ConflictChoice.USE_REMOTE) {
            saved = it.text; remote = remote.copy(version = 11, markdown = "New website change")
        })
        assertEquals(local, saved); assertEquals(local, store.draft(scope, review.noteId)!!.text)
        assertEquals(operations, store.operations)
    }
    @Test fun privacyChangeDuringPreservationCannotApplyEitherChoice() = runTest {
        val review = review(); val operations = store.operations.toMap()
        assertEquals("restricted", uploader.resolveConflict(review, ConflictChoice.USE_LOCAL) {
            remote = remote.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList())
        })
        assertEquals("restricted", store.draft(scope, review.noteId)!!.status)
        assertEquals(local, store.draft(scope, review.noteId)!!.text); assertEquals(operations, store.operations)
    }
    @Test fun datasetChangeDuringPreservationQuarantinesWithoutResolving() = runTest {
        val review = review(); val operations = store.operations.toMap()
        assertTrue(runCatching {
            uploader.resolveConflict(review, ConflictChoice.USE_REMOTE) { identity = session.copy(epoch = UUID.randomUUID().toString()) }
        }.isFailure)
        assertEquals("quarantined", store.partitionState(scope)); assertEquals(local, store.draft(scope, review.noteId)!!.text)
        assertEquals(operations, store.operations)
    }
    @Test fun newerLocalGenerationAndForgedReviewCannotReplacePhoneWork() = runTest {
        val review = review(); var preserved = false
        assertTrue(runCatching {
            uploader.resolveConflict(review.copy(local = DraftText("Other", "Not reviewed", emptyList())), ConflictChoice.USE_REMOTE) { preserved = true }
        }.isFailure)
        assertFalse(preserved)
        val newer = DraftText("Newer", "Keep this newer generation", emptyList())
        assertEquals("review_changed", uploader.resolveConflict(review, ConflictChoice.USE_REMOTE) {
            store.drafts[scope to review.noteId] = it.copy(generation = 2, text = newer)
        })
        assertEquals(newer, store.draft(scope, review.noteId)!!.text)
    }
    @Test fun bothChoicesPreserveBeforeResolutionAndNeverSubmit() = runTest {
        val review = review(); var preserved: AccountDraft? = null
        assertEquals("resolved", uploader.resolveConflict(review, ConflictChoice.USE_REMOTE) { preserved = it })
        assertEquals(local, preserved!!.text); assertEquals(remote.markdown, store.draft(scope, review.noteId)!!.text.markdown)
        assertFalse(store.draft(scope, review.noteId)!!.dirty); assertTrue(store.operations.isEmpty())
    }
}
