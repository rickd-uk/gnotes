package dev.rickd.gnotes.ui

import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.data.LocalNote
import dev.rickd.gnotes.data.NotesRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotebookViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()

    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }

    private fun model(repository: NotesRepository): NotebookViewModel =
        NotebookViewModel { repository }.also { store.put("notebook", it) }

    @Test fun newerTypingDuringCommitIsSavedInOrderAndNeverAcknowledgedEarly() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.create()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        repository.beforeSave = { gate.await() }
        model.edit("First", "First body")
        runCurrent() // First is now inside a suspended commit.
        model.edit("Second", "Second body")
        model.edit("Latest", "Latest body")
        assertEquals(SaveStatus.SAVING, model.state.value.saveStatus)
        assertEquals("", repository.notes.value.single().markdown)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("", "First", "Latest"), repository.commits.map { it.title })
        assertEquals("Latest body", repository.notes.value.single().markdown)
        assertEquals(SaveStatus.SAVED, model.state.value.saveStatus)
        assertEquals(3L, model.state.value.editor!!.generation)
    }

    @Test fun failedWritePreservesLatestDraftAndRetryPersistsIt() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.create()
        runCurrent()
        repository.beforeSave = { throw IOException("Full disk") }
        model.edit("Keep me", "Unsaved text")
        advanceUntilIdle()
        assertEquals(SaveStatus.FAILED, model.state.value.saveStatus)
        model.closeEditor()
        assertEquals("Unsaved text", model.state.value.editor!!.markdown)
        assertEquals("", repository.notes.value.single().markdown)
        repository.beforeSave = {}
        model.retrySave()
        advanceUntilIdle()
        assertEquals(SaveStatus.SAVED, model.state.value.saveStatus)
        model.closeEditor()
        model.select(repository.notes.value.single().id)
        assertEquals("Unsaved text", model.state.value.editor!!.markdown)
    }

    @Test fun leavingEditorWaitsForNewestCommitAndCannotDropTheDraft() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.create()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        repository.beforeSave = { gate.await() }
        model.edit("Saved before leaving", "Body")
        runCurrent()
        model.closeEditor()
        assertNotNull(model.state.value.editor)
        model.create() // Cannot switch to another note with an outstanding save.
        gate.complete(Unit)
        advanceUntilIdle()
        assertNull(model.state.value.editor)
        assertEquals("Saved before leaving", repository.notes.value.single().title)
    }

    @Test fun olderFailedCommitCannotReplaceNewerTextOrPreventItsSave() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.create()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        repository.beforeSave = { draft ->
            if (draft.title == "Older") { gate.await(); throw IOException("Commit failure") }
        }
        model.edit("Older", "Old text")
        runCurrent()
        model.edit("Newer", "New text")
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("New text", repository.notes.value.single().markdown)
        assertEquals(SaveStatus.SAVED, model.state.value.saveStatus)
    }

    @Test fun inaccessibleStorageCanBeRetriedWithoutInventingAnEmptyNotebook() = runTest {
        val repository = MemoryRepository()
        var fail = true
        val model = NotebookViewModel {
            if (fail) throw IOException("Key unavailable") else repository
        }.also { store.put("notebook", it) }
        advanceUntilIdle()
        assertTrue(model.state.value.openFailed)
        model.create()
        assertNull(model.state.value.editor)
        fail = false
        model.open()
        advanceUntilIdle()
        assertFalse(model.state.value.openFailed)
        assertFalse(model.state.value.opening)
    }

    @Test fun rapidChangesToDifferentFieldsPreserveBothBeforeUiRecomposition() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.create()
        runCurrent()
        model.editMarkdown("Latest body")
        model.editTitle("Latest title")
        advanceUntilIdle()
        val saved = repository.notes.value.single()
        assertEquals("Latest body", saved.markdown)
        assertEquals("Latest title", saved.title)
    }

    @Test fun boardEditsUseTheDurableWriterAndCanUndoOnlyTheCurrentText() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.createChecklist()
        model.editMarkdown("- [ ] Pack")
        advanceUntilIdle()
        model.closeEditor()
        val note = repository.notes.value.single()
        val changed = TodoEditRequest(note.markdown, "- [x] Pack", completed = true)
        val gate = CompletableDeferred<Unit>()
        repository.beforeSave = { gate.await() }
        assertTrue(model.changeTodo(note.id, changed))
        runCurrent()
        assertTrue(model.state.value.updatingTodo)
        assertFalse(model.changeTodo(note.id, changed))
        gate.complete(Unit)
        advanceUntilIdle()
        assertNull(model.state.value.editor)
        assertEquals(changed.after, repository.notes.value.single().markdown)
        assertFalse(model.changeTodo(note.id, changed))
        assertTrue(model.changeTodo(note.id, TodoEditRequest(changed.after, changed.before)))
        advanceUntilIdle()
        assertEquals(changed.before, repository.notes.value.single().markdown)
    }

    @Test fun failedBoardWriteRetainsTheEditableDraftForRetry() = runTest {
        val repository = MemoryRepository()
        val model = model(repository)
        runCurrent()
        model.createChecklist()
        model.editMarkdown("- [ ] Pack")
        advanceUntilIdle()
        model.closeEditor()
        val note = repository.notes.value.single()
        repository.beforeSave = { throw IOException("Full disk") }
        assertTrue(model.changeTodo(note.id, TodoEditRequest(note.markdown, "- [x] Pack", completed = true)))
        advanceUntilIdle()
        assertFalse(model.state.value.updatingTodo)
        assertEquals(SaveStatus.FAILED, model.state.value.saveStatus)
        assertEquals("- [x] Pack", model.state.value.editor!!.markdown)
        assertEquals(note.markdown, repository.notes.value.single().markdown)
    }

    private class MemoryRepository : NotesRepository {
        override val notes = MutableStateFlow<List<LocalNote>>(emptyList())
        val commits = mutableListOf<LocalNote>()
        var beforeSave: suspend (LocalNote) -> Unit = {}
        override suspend fun save(note: LocalNote) {
            beforeSave(note)
            commits += note
            notes.value = (notes.value.filterNot { it.id == note.id } + note)
        }
        override suspend fun restoreCopies(notes: List<LocalNote>): Int = error("Not used in editor tests")
    }
}
