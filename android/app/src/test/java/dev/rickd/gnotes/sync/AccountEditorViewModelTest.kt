package dev.rickd.gnotes.sync

import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.online.OnlineFixtures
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
}
