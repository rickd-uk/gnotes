package dev.rickd.gnotes.sync

import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.online.OnlineFixtures
import dev.rickd.gnotes.online.OnlineFailure
import dev.rickd.gnotes.ui.TodoEditRequest
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class AccountEditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private val access = EditorAccessFixture()
    private lateinit var model: AccountEditorViewModel
    @Before fun setup() { Dispatchers.setMain(dispatcher); model = AccountEditorViewModel(access, dispatcher); models.put("editor", model) }
    @After fun cleanup() { models.clear(); Dispatchers.resetMain() }
    private suspend fun TestScope.open() { model.show(OnlineFixtures.session, OnlineFixtures.NOTE_ID); advanceUntilIdle() }
    @Test fun taskFromAccountBoardStaysInTheDraftAndUndoPreservesTags() = runTest {
        val previous = access.current.text.markdown
        val change = TodoEditRequest(previous, "- [x] Send the draft", completed = true)
        model.showTodoNote(OnlineFixtures.session, OnlineFixtures.NOTE_ID, change)
        advanceUntilIdle()
        assertEquals(change.after, access.current.text.markdown)
        assertEquals(change, model.state.value.todoUndo)
        assertEquals(0, access.syncs)
        model.undoTodo()
        advanceUntilIdle()
        assertEquals(previous, access.current.text.markdown)
        assertEquals(listOf("keep-tag"), access.current.text.tags)
        assertEquals(0, access.syncs)
    }

    @Test fun staleAccountBoardDoesNotReplaceExistingDraftText() = runTest {
        val previous = access.current.text.markdown
        model.showTodoNote(OnlineFixtures.session, OnlineFixtures.NOTE_ID,
            TodoEditRequest("- [ ] Stale item", "- [x] Stale item", completed = true))
        advanceUntilIdle()
        assertEquals(previous, model.state.value.draft!!.text.markdown)
        assertTrue(model.state.value.message!!.contains("newer text"))
        assertTrue(access.saved.isEmpty())
    }

    @Test fun typingDuringDiskSaveKeepsNewestFullDraftAndPreservesTags() = runTest {
        open(); access.blocked = CompletableDeferred()
        model.editTitle("First title"); runCurrent()
        model.editMarkdown("Newest Markdown"); model.editTitle("Newest title")
        access.blocked!!.complete(Unit); advanceUntilIdle()
        assertEquals(2, access.saved.size)
        assertEquals("Newest title", access.current.text.title); assertEquals("Newest Markdown", access.current.text.markdown)
        assertEquals(listOf("keep-tag"), access.current.text.tags)
        assertEquals(model.state.value.revision, model.state.value.savedRevision)
    }
    @Test fun closeWaitsForLatestSaveAndNeverCancelsAnEnteredWrite() = runTest {
        open(); access.blocked = CompletableDeferred()
        model.editMarkdown("Keep typing"); runCurrent(); model.close()
        assertTrue(model.state.value.open)
        access.blocked!!.complete(Unit); advanceUntilIdle()
        assertFalse(model.state.value.open); assertEquals("Keep typing", access.current.text.markdown)
    }
    @Test fun fullStorageKeepsTextOpenAndRetryCanFinishClose() = runTest {
        open(); access.fail = true
        model.editMarkdown("Retain unsaved buffer"); advanceUntilIdle(); model.close(); advanceUntilIdle()
        assertTrue(model.state.value.failed); assertTrue(model.state.value.open)
        assertEquals("Retain unsaved buffer", model.state.value.draft!!.text.markdown)
        access.fail = false; model.save(); advanceUntilIdle(); model.close()
        assertFalse(model.state.value.open); assertEquals("Retain unsaved buffer", access.current.text.markdown)
    }
    @Test fun backgroundKeepsDiskWriterAndRechecksAccessBeforeShowingEditorAgain() = runTest {
        open(); access.blocked = CompletableDeferred()
        model.editTitle("Keep background save"); runCurrent(); model.setVisible(false)
        assertFalse(model.state.value.visible)
        access.blocked!!.complete(Unit); advanceUntilIdle()
        assertEquals("Keep background save", access.current.text.title)
        access.deny = true; model.setVisible(true); advanceUntilIdle()
        assertTrue(model.state.value.blocked); assertEquals(1, access.checks)
        model.editTitle("Forbidden edit"); advanceUntilIdle()
        assertEquals("Keep background save", access.current.text.title)
    }
    @Test fun changedAccountBlocksEditingWithoutAssigningWorkToNewAccount() = runTest {
        open(); model.accountChanged(OnlineFixtures.session.copy(accountId = "90000000-0000-4000-8000-000000000009"))
        model.editTitle("Wrong account"); advanceUntilIdle()
        assertTrue(model.state.value.blocked); assertTrue(access.saved.isEmpty())
    }
    @Test fun persistedDraftListCanReopenOnlyAnExplicitKnownId() = runTest {
        model.showDrafts(OnlineFixtures.session); advanceUntilIdle()
        model.selectDraft("90000000-0000-4000-8000-000000000009"); assertNull(model.state.value.draft)
        model.selectDraft(OnlineFixtures.NOTE_ID); advanceUntilIdle()
        assertNotNull(model.state.value.draft)
    }
    @Test fun syncRequiresKnownSavedListEntryAndExplicitConfirmation() = runTest {
        open(); model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); advanceUntilIdle()
        assertEquals(0, access.syncs)
        model.close(); model.showDrafts(OnlineFixtures.session); advanceUntilIdle()
        model.requestSync("90000000-0000-4000-8000-000000000009"); model.confirmSync(); advanceUntilIdle()
        assertEquals(0, access.syncs)
        model.requestSync(OnlineFixtures.NOTE_ID); assertEquals(0, access.syncs)
        model.cancelSyncPrompt(); model.confirmSync(); advanceUntilIdle(); assertEquals(0, access.syncs)
        model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); model.confirmSync(); advanceUntilIdle()
        assertEquals(1, access.syncs); assertTrue(model.state.value.drafts.isEmpty())
        assertTrue(model.state.value.message!!.contains("No unsynced changes remain"))
    }
    @Test fun syncBlocksNavigationAndOpeningUntilReceiptSettlementFinishes() = runTest {
        model.showDrafts(OnlineFixtures.session); advanceUntilIdle()
        access.syncBlocked = CompletableDeferred()
        model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); runCurrent()
        model.close(); model.selectDraft(OnlineFixtures.NOTE_ID)
        assertTrue(model.state.value.open); assertTrue(model.state.value.syncing); assertNull(model.state.value.draft)
        access.syncBlocked!!.complete(Unit); advanceUntilIdle()
        model.close(); assertFalse(model.state.value.open)
    }
    @Test fun backgroundCancelsSyncWithoutAutomaticReplayAndClearsConsent() = runTest {
        model.showDrafts(OnlineFixtures.session); advanceUntilIdle()
        model.requestSync(OnlineFixtures.NOTE_ID); model.setVisible(false)
        model.confirmSync(); advanceUntilIdle(); assertEquals(0, access.syncs)
        model.setVisible(true); access.syncBlocked = CompletableDeferred()
        model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); runCurrent()
        model.setVisible(false); advanceUntilIdle(); model.setVisible(true); advanceUntilIdle()
        assertEquals(1, access.syncs); assertFalse(model.state.value.syncing)
        assertTrue(model.state.value.message!!.contains("Sync interrupted"))
        assertEquals(1, model.state.value.drafts.size)
    }
    @Test fun failedSyncKeepsDraftListAndAccountChangeBlocksFurtherUploads() = runTest {
        model.showDrafts(OnlineFixtures.session); advanceUntilIdle(); access.syncFailure = true
        model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); advanceUntilIdle()
        assertEquals(1, model.state.value.drafts.size); assertTrue(model.state.value.message!!.contains("could not be verified"))
        model.accountChanged(null); model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); advanceUntilIdle()
        assertEquals(1, access.syncs); assertTrue(model.state.value.blocked)
    }
    @Test fun savedEditUpdatesPendingStatusWithoutRequiringReopen() = runTest {
        open(); assertFalse(model.state.value.draft!!.pending)
        model.editTitle("Changed"); advanceUntilIdle()
        assertTrue(model.state.value.draft!!.pending)
        assertEquals(access.current.generation, model.state.value.draft!!.generation)
    }
    @Test fun absenceFromBoundedListNeverProvesSelectedDraftIsSynced() = runTest {
        model.showDrafts(OnlineFixtures.session); advanceUntilIdle()
        access.syncPending = true
        model.requestSync(OnlineFixtures.NOTE_ID); model.confirmSync(); advanceUntilIdle()
        assertTrue(model.state.value.drafts.isEmpty())
        assertTrue(model.state.value.message!!.contains("still has unsynced changes"))
        assertFalse(model.state.value.message!!.contains("No unsynced changes remain"))
    }
    @Test fun foregroundCheckWaitsForEnteredAndQueuedSavesAndNeverCancelsThem() = runTest {
        open(); access.blocked = CompletableDeferred()
        model.editTitle("First"); runCurrent(); model.editMarkdown("Newest pending Markdown")
        model.checkAccess(); runCurrent()
        assertTrue(model.state.value.checking); assertEquals(0, access.checks)
        model.editTitle("Must wait"); model.checkAccess(); model.close()
        assertTrue(model.state.value.open)
        access.blocked!!.complete(Unit); advanceUntilIdle()
        assertEquals(2, access.saved.size); assertEquals(1, access.checks)
        assertEquals("First", access.checked!!.text.title)
        assertEquals("Newest pending Markdown", access.checked!!.text.markdown)
        assertEquals(access.current.generation, access.checked!!.generation)
        assertFalse(model.state.value.checking); assertFalse(model.state.value.blocked)
    }
    @Test fun periodicNetworkFailureKeepsLoadedDraftEditableButResumeRequiresFreshAccess() = runTest {
        open(); access.checkFailure = IOException("Offline")
        model.checkAccess(); advanceUntilIdle()
        assertTrue(model.state.value.accessUnavailable); assertFalse(model.state.value.blocked)
        model.editMarkdown("Offline typing continues"); advanceUntilIdle()
        assertEquals("Offline typing continues", access.current.text.markdown)
        model.setVisible(false); model.setVisible(true); advanceUntilIdle()
        assertTrue(model.state.value.blocked)
    }
    @Test fun definitiveRestrictionsBlockFurtherTypingWithoutLosingSavedDraft() = runTest {
        for (failure in listOf(OnlineFailure("Expired", 401), OnlineFailure("Denied", 403),
            OnlineFailure("Restored", 409, code = "epoch_mismatch"), IllegalStateException("Changed base"))) {
            model.close(); model.show(OnlineFixtures.session, OnlineFixtures.NOTE_ID); advanceUntilIdle()
            access.checkFailure = failure
            model.checkAccess(); advanceUntilIdle()
            assertTrue(model.state.value.blocked)
            val text = access.current.text
            model.editTitle("Forbidden"); advanceUntilIdle(); assertEquals(text, access.current.text)
            val checks = access.checks; model.checkAccess(); advanceUntilIdle(); assertEquals(checks, access.checks)
            access.checkFailure = null
        }
    }
    @Test fun backgroundOrAccountChangeDiscardsAnInFlightCheckWithoutUnblocking() = runTest {
        open(); access.checkBlocked = CompletableDeferred()
        model.checkAccess(); runCurrent(); model.setVisible(false); advanceUntilIdle()
        assertFalse(model.state.value.visible); assertFalse(model.state.value.checking)
        val checks = access.checks; model.checkAccess(); advanceUntilIdle(); assertEquals(checks, access.checks)
        access.checkBlocked!!.complete(Unit); model.setVisible(true); advanceUntilIdle()
        assertFalse(model.state.value.blocked)
        access.checkBlocked = CompletableDeferred()
        model.checkAccess(); runCurrent(); model.accountChanged(null); advanceUntilIdle()
        access.checkBlocked!!.complete(Unit); advanceUntilIdle()
        assertTrue(model.state.value.blocked); assertFalse(model.state.value.checking)
    }
    @Test fun checkDoesNotRetryFailedSaveOrReplaceNewestUnsavedBuffer() = runTest {
        open(); access.fail = true
        model.editMarkdown("Unsaved newest buffer"); advanceUntilIdle()
        model.checkAccess(); advanceUntilIdle()
        assertTrue(model.state.value.failed); assertTrue(access.saved.isEmpty())
        assertEquals("Unsaved newest buffer", model.state.value.draft!!.text.markdown)
        assertTrue(model.state.value.message!!.contains("Could not save"))
        access.fail = false; model.save(); advanceUntilIdle()
        assertEquals("Unsaved newest buffer", access.current.text.markdown)
    }
    @Test fun successfulCheckClearsOnlyAccessWarningAndNeverStartsSync() = runTest {
        open(); access.checkFailure = OnlineFailure("Overloaded", 503)
        model.checkAccess(); advanceUntilIdle(); assertTrue(model.state.value.accessUnavailable)
        access.checkFailure = null; model.checkAccess(); advanceUntilIdle()
        assertFalse(model.state.value.accessUnavailable); assertFalse(model.state.value.checking)
        assertEquals(0, access.syncs); assertTrue(access.saved.isEmpty())
    }
    @Test fun offlineReopenAndResumeKeepLocalSavingAndNeverRequestSync() = runTest {
        access.current = AccountEditDraft(access.current.scope, access.current.id, 0, access.current.text, 9, false, true)
        open(); assertTrue(model.state.value.offline); assertTrue(model.state.value.accessUnavailable)
        model.editTitle("Offline title"); advanceUntilIdle()
        assertTrue(access.current.offline)
        model.setVisible(false); model.setVisible(true); advanceUntilIdle()
        assertFalse(model.state.value.blocked); assertTrue(model.state.value.offline)
        assertEquals("Offline title", model.state.value.draft!!.text.title); assertEquals(0, access.syncs)
    }
    @Test fun failedEnteredSavePreservesNewestTypingAndReopensWithoutRetryingTheMainSave() = runTest {
        open(); access.enableBuffers = true; access.fail = true; access.blocked = CompletableDeferred()
        model.editTitle("Entered save"); runCurrent()
        model.editMarkdown("Newest complete Markdown"); model.editTitle("Newest title")
        access.blocked!!.complete(Unit); advanceUntilIdle()
        assertEquals(1, access.saveAttempts); assertTrue(access.saved.isEmpty())
        assertEquals(model.state.value.revision, model.state.value.preservedRevision)
        assertEquals("Newest title", access.buffer!!.text.title)
        assertEquals("Newest complete Markdown", access.buffer!!.text.markdown)
        assertEquals(listOf("keep-tag"), access.buffer!!.text.tags)
        model.close(); assertFalse(model.state.value.open)
        access.fail = false
        val reopened = AccountEditorViewModel(access, dispatcher); models.put("reopened", reopened)
        reopened.show(OnlineFixtures.session, OnlineFixtures.NOTE_ID); advanceUntilIdle()
        assertTrue(reopened.state.value.draft!!.restored)
        assertEquals("Newest title", reopened.state.value.draft!!.text.title)
        assertNull(access.buffer); assertEquals(0, access.syncs)
    }
    @Test fun typingDuringRecoveryBufferWritePreservesLatestRevisionBeforeClaimingDurability() = runTest {
        open(); access.enableBuffers = true; access.fail = true
        access.blocked = CompletableDeferred(); access.preserveBlocked = CompletableDeferred()
        model.editTitle("First"); runCurrent(); model.editTitle("Second")
        access.blocked!!.complete(Unit); runCurrent()
        model.editTitle("Latest during preservation")
        assertNotEquals(model.state.value.revision, model.state.value.preservedRevision)
        access.preserveBlocked!!.complete(Unit); advanceUntilIdle()
        assertEquals("Latest during preservation", access.buffer!!.text.title)
        assertEquals(model.state.value.revision, model.state.value.preservedRevision)
        assertEquals(1, access.saveAttempts)
    }
    @Test fun failedBufferWriteNeverAllowsClosingOrClaimsTheNewestTextIsPreserved() = runTest {
        open(); access.enableBuffers = true; access.fail = true; access.failPreserve = true
        model.editMarkdown("Still memory only"); advanceUntilIdle(); model.close(); advanceUntilIdle()
        assertTrue(model.state.value.open); assertTrue(model.state.value.failed)
        assertNotEquals(model.state.value.revision, model.state.value.preservedRevision)
        assertTrue(model.state.value.message!!.contains("newest text is only here"))
        assertEquals("Still memory only", model.state.value.draft!!.text.markdown)
    }
    @Test fun changedBaseBufferIsReadOnlyAndSeparateCopyRequiresExplicitConfirmation() = runTest {
        access.buffer = EditorBuffer.create(access.current.copy(baseVersion = 8), DraftText("Retained", "Keep full buffer", listOf("tag")))
        open(); assertNotNull(model.state.value.draft!!.retained)
        model.editTitle("Must not replace"); advanceUntilIdle(); assertTrue(access.saved.isEmpty())
        model.confirmBufferRecovery(); advanceUntilIdle(); assertTrue(access.recovered.isEmpty())
        model.requestBufferRecovery(); model.cancelBufferRecovery(); model.confirmBufferRecovery(); advanceUntilIdle()
        assertTrue(access.recovered.isEmpty())
        model.requestBufferRecovery(); model.confirmBufferRecovery(); advanceUntilIdle()
        assertEquals("Keep full buffer", access.recovered.single().markdown)
        assertEquals("Website title", model.state.value.draft!!.text.title)
        assertNull(model.state.value.draft!!.retained); assertEquals(0, access.syncs)
    }
    @Test fun changedAccountCancelsRecoveryConsentAndNeverExposesThePriorBuffer() = runTest {
        access.buffer = EditorBuffer.create(access.current.copy(baseVersion = 8), DraftText("Private", "Keep encrypted", emptyList()))
        open(); model.requestBufferRecovery(); model.accountChanged(null)
        assertFalse(model.state.value.recoveryPrompt)
        model.confirmBufferRecovery(); advanceUntilIdle()
        assertTrue(access.recovered.isEmpty()); assertNotNull(access.buffer); assertTrue(model.state.value.blocked)
    }
}
