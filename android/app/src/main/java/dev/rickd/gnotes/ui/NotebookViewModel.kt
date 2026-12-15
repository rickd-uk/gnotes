package dev.rickd.gnotes.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.rickd.gnotes.data.LocalNote
import dev.rickd.gnotes.data.NotesRepository
import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.security.RecoveryArchive
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SaveStatus { SAVING, SAVED, FAILED }
enum class RecoveryAction { BACKUP, RESTORE }
data class RecoveryRequest(val action: RecoveryAction, val document: RecoveryDocument)

data class NotebookState(
    val opening: Boolean = true,
    val openFailed: Boolean = false,
    val notes: List<LocalNote> = emptyList(),
    val editor: LocalNote? = null,
    val saveStatus: SaveStatus = SaveStatus.SAVED,
    val updatingTodo: Boolean = false,
    val query: String = "",
    val recoveryRequest: RecoveryRequest? = null,
    val recoveryBusy: Boolean = false,
    val recoveryMessage: String? = null,
)

/** One writer; changing text never cancels an in-flight database transaction. */
class NotebookViewModel(
    private val recoveryDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val openRepository: suspend () -> NotesRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(NotebookState())
    val state = mutableState.asStateFlow()
    private var repository: NotesRepository? = null
    private var openInProgress = false
    // Only the newest pending full draft is needed; the in-flight draft is immutable.
    private val saves = Channel<LocalNote>(Channel.CONFLATED)
    private var closeAfterSave = false

    init {
        open()
        viewModelScope.launch {
            for (draft in saves) {
                try {
                    checkNotNull(repository).save(draft)
                    val current = mutableState.value.editor
                    if (current?.id == draft.id && current.generation == draft.generation) {
                        mutableState.update {
                            val notes = if (it.updatingTodo) it.notes.map { note ->
                                if (note.id == draft.id && note.generation < draft.generation) draft else note
                            } else it.notes
                            it.copy(editor = if (closeAfterSave) null else current, saveStatus = SaveStatus.SAVED,
                                notes = notes, updatingTodo = false)
                        }
                        closeAfterSave = false
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the latest editor text intact and allow an explicit retry/copy.
                    val current = mutableState.value.editor
                    if (current?.id == draft.id && current.generation == draft.generation) {
                        closeAfterSave = false
                        mutableState.update { it.copy(saveStatus = SaveStatus.FAILED, updatingTodo = false) }
                    }
                }
            }
        }
    }

    fun open() {
        if (repository != null || openInProgress) return
        openInProgress = true
        mutableState.update { it.copy(opening = true, openFailed = false) }
        viewModelScope.launch {
            try {
                val loaded = openRepository()
                repository = loaded
                loaded.notes.collect { notes ->
                    mutableState.update { it.copy(notes = notes, opening = false, openFailed = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                repository = null
                mutableState.update { it.copy(opening = false, openFailed = true,
                    saveStatus = if (it.editor != null) SaveStatus.FAILED else it.saveStatus) }
            } finally {
                openInProgress = false
            }
        }
    }

    /** Recovery runs through this notebook's existing repository so its list updates immediately. */
    suspend fun recoverAccountCopy(source: String, title: String, markdown: String): String = withContext(Dispatchers.Main.immediate) {
        state.first { !it.opening }
        check(!state.value.openFailed && state.value.editor == null && !recoveryUnavailable())
        val loaded = checkNotNull(repository)
        mutableState.update { it.copy(recoveryBusy = true) }
        try { withContext(recoveryDispatcher) { loaded.recoverAccountCopy(source, title, markdown) } }
        finally { mutableState.update { it.copy(recoveryBusy = false) } }
    }

    fun search(query: String) { mutableState.update { it.copy(query = query) } }

    fun create() = createWithMarkdown("")
    fun createChecklist() = createWithMarkdown(emptyTodoLine)

    private fun createWithMarkdown(markdown: String) {
        if (repository == null || mutableState.value.editor != null || recoveryUnavailable()) return
        val note = LocalNote(UUID.randomUUID().toString(), "", markdown, 0, System.currentTimeMillis())
        closeAfterSave = false
        mutableState.update { it.copy(editor = note, saveStatus = SaveStatus.SAVING) }
        saves.trySend(note)
    }

    fun select(id: String) {
        if (mutableState.value.editor != null || recoveryUnavailable()) return
        val note = mutableState.value.notes.firstOrNull { it.id == id } ?: return
        closeAfterSave = false
        mutableState.update { it.copy(editor = note, saveStatus = SaveStatus.SAVED) }
    }

    fun changeTodo(id: String, change: TodoEditRequest): Boolean {
        val current = state.value
        if (repository == null || current.openFailed || current.editor != null || recoveryUnavailable()) return false
        val note = current.notes.firstOrNull { it.id == id } ?: return false
        if (note.markdown != change.before || change.before == change.after) return false
        closeAfterSave = true
        val updated = note.copy(markdown = change.after, generation = Math.addExact(note.generation, 1),
            updatedAt = System.currentTimeMillis())
        mutableState.update { it.copy(editor = updated, saveStatus = SaveStatus.SAVING, updatingTodo = true) }
        saves.trySend(updated)
        return true
    }

    fun edit(title: String, markdown: String) {
        val previous = mutableState.value.editor ?: return
        if (previous.title == title && previous.markdown == markdown) return
        val next = previous.copy(title = title, markdown = markdown,
            generation = Math.addExact(previous.generation, 1), updatedAt = System.currentTimeMillis())
        closeAfterSave = false
        mutableState.update { it.copy(editor = next, saveStatus = SaveStatus.SAVING) }
        saves.trySend(next)
    }

    fun editTitle(title: String) {
        val current = mutableState.value.editor ?: return
        edit(title, current.markdown)
    }

    fun editMarkdown(markdown: String) {
        val current = mutableState.value.editor ?: return
        edit(current.title, markdown)
    }

    fun retrySave() {
        val note = mutableState.value.editor ?: return
        mutableState.update { it.copy(saveStatus = SaveStatus.SAVING) }
        saves.trySend(note)
    }

    fun closeEditor() {
        if (mutableState.value.saveStatus == SaveStatus.SAVED) {
            mutableState.update { it.copy(editor = null) }
        } else if (mutableState.value.saveStatus == SaveStatus.SAVING) {
            closeAfterSave = true
        }
        // A failed save stays visible with retry/copy; never silently discard text.
    }

    private fun recoveryUnavailable() = mutableState.value.recoveryBusy || mutableState.value.recoveryRequest != null

    fun requestRecovery(action: RecoveryAction, document: RecoveryDocument) {
        val state = mutableState.value
        if (repository == null || state.opening || state.openFailed || state.editor != null || recoveryUnavailable()) return
        mutableState.update { it.copy(recoveryRequest = RecoveryRequest(action, document), recoveryMessage = null) }
    }

    fun cancelRecovery() { mutableState.update { it.copy(recoveryRequest = null) } }
    fun dismissRecoveryMessage() { mutableState.update { it.copy(recoveryMessage = null) } }

    fun runRecovery(passphrase: CharArray) {
        val request = mutableState.value.recoveryRequest
        val loaded = repository
        if (request == null || loaded == null || mutableState.value.recoveryBusy) {
            passphrase.fill('\u0000')
            return
        }
        mutableState.update { it.copy(recoveryRequest = null, recoveryBusy = true, recoveryMessage = null) }
        viewModelScope.launch {
            try {
                val message = withContext(recoveryDispatcher) {
                    when (request.action) {
                        RecoveryAction.BACKUP -> {
                            val notes = loaded.notes.first()
                            val archive = RecoveryArchive.encrypt(notes, passphrase)
                            request.document.write(archive)
                            val readBack = request.document.read().use(RecoveryArchive::readBounded)
                            check(MessageDigest.isEqual(archive, readBack)) { "Backup verification failed" }
                            "Backup saved and verified: ${notes.size} notes. Keep its passphrase separately."
                        }
                        RecoveryAction.RESTORE -> {
                            val archive = request.document.read().use(RecoveryArchive::readBounded)
                            val notes = RecoveryArchive.decrypt(archive, passphrase)
                            val count = loaded.restoreCopies(notes)
                            "Restored $count notes as new copies. Existing notes were kept."
                        }
                    }
                }
                mutableState.update { it.copy(recoveryMessage = message) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val message = when (request.action) {
                    RecoveryAction.BACKUP -> "Backup could not be confirmed. The selected file may be incomplete. " +
                        "Keep your previous verified backup and try again."
                    RecoveryAction.RESTORE -> "Restore failed. Check the passphrase and backup file. " +
                        "No notes were imported."
                }
                mutableState.update { it.copy(recoveryMessage = message) }
            } finally {
                passphrase.fill('\u0000')
                mutableState.update { it.copy(recoveryBusy = false) }
            }
        }
    }
}
