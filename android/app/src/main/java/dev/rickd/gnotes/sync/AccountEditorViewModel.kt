package dev.rickd.gnotes.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.rickd.gnotes.online.OnlineSession
import dev.rickd.gnotes.online.OnlineFailure
import dev.rickd.gnotes.ui.TodoEditRequest
import dev.rickd.gnotes.ui.emptyTodoLine
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class AccountEditorState(val open: Boolean = false, val visible: Boolean = true, val loading: Boolean = false,
    val checking: Boolean = false, val accessUnavailable: Boolean = false,
    val offline: Boolean = false,
    val preservedRevision: Long = 0, val recovering: Boolean = false, val recoveryPrompt: Boolean = false,
    val syncing: Boolean = false, val syncPromptId: String? = null,
    val saving: Boolean = false, val failed: Boolean = false, val blocked: Boolean = false,
    val username: String = "", val draft: AccountEditDraft? = null, val revision: Long = 0, val savedRevision: Long = 0,
    val drafts: List<AccountEditSummary> = emptyList(), val message: String? = null,
    val openTodos: Boolean = false, val focusChecklist: Boolean = false, val todoUndo: TodoEditRequest? = null)

/** One noncanceling disk writer. Uploads run only from the saved-draft list after confirmation. */
class AccountEditorViewModel(private val access: AccountEditorAccess,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : ViewModel() {
    private val mutable = MutableStateFlow(AccountEditorState())
    val state = mutable.asStateFlow()
    private var expected: OnlineSession? = null
    private var durable: AccountEditDraft? = null
    private var loading: Job? = null
    private var writer: Job? = null
    private var verification: Job? = null
    private var synchronization: Job? = null
    private var recovery: Job? = null
    private var accessGeneration = 0
    private var generation = 0
    private var closeAfterSave = false

    fun show(session: OnlineSession, id: String?) = openDraft(session, id)

    fun showChecklist(session: OnlineSession) = openDraft(session, null, newChecklist = true)

    fun showTodoNote(session: OnlineSession, id: String, change: TodoEditRequest? = null) =
        openDraft(session, id, showTodos = true, todoChange = change)

    private fun openDraft(session: OnlineSession, id: String?, newChecklist: Boolean = false,
        showTodos: Boolean = false, todoChange: TodoEditRequest? = null) {
        if (state.value.open && (state.value.draft != null || state.value.loading)) return
        expected = session; generation++; val token = generation
        mutable.value = AccountEditorState(open = true, loading = true, username = session.username,
            openTodos = showTodos, focusChecklist = newChecklist)
        loading = viewModelScope.launch {
            try {
                val draft = withContext(dispatcher) { access.open(session, id) }
                if (token == generation) {
                    durable = draft
                    mutable.update { it.copy(draft = draft, loading = false, offline = draft.offline, accessUnavailable = draft.offline,
                        message = if (draft.restored) "Recovered an editor buffer on this phone. It has not been synced." else if (draft.retained != null)
                            "An editor buffer is retained. It could not safely replace this draft. Review it and recover a separate account draft while connected." else null) }
                    if (todoChange != null) {
                        if (draft.text.markdown != todoChange.before) {
                            mutable.update { it.copy(message = "This draft has newer text. Review the to-do in the current draft.") }
                        } else changeTodo(todoChange)
                    } else if (newChecklist && draft.text.markdown.isEmpty()) {
                        editMarkdown(emptyTodoLine)
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (token == generation) mutable.update { it.copy(blocked = true,
                message = "This account draft could not open. Check your connection, sign-in and current note access. Existing work is kept; use Recovery for conflicts or earlier datasets.") } }
            finally { if (token == generation) mutable.update { it.copy(loading = false) } }
        }
    }
    fun showDrafts(session: OnlineSession) {
        if (state.value.open) return
        expected = session; generation++; val token = generation
        mutable.value = AccountEditorState(open = true, loading = true, username = session.username)
        loading = viewModelScope.launch {
            try {
                val drafts = withContext(dispatcher) { access.drafts(session) }
                if (token == generation) mutable.update {
                    val offline = session.csrf.isBlank() || drafts.any { row -> row.offline }
                    it.copy(drafts = drafts, offline = offline, message = if (offline)
                        "Offline account drafts · Website access is unknown. Up to 100 eligible saved drafts are shown. Reconnect before syncing."
                        else "Unsynced account drafts on this phone. Open a draft to recheck access. Up to 100 stored drafts are checked.")
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (token == generation) mutable.update { it.copy(blocked = true, message = "Drafts could not be checked. They are kept on this phone; check your sign-in and connection.") } }
            finally { if (token == generation) mutable.update { it.copy(loading = false) } }
        }
    }
    fun selectDraft(id: String) {
        val session = expected ?: return
        if (state.value.loading || state.value.draft != null || state.value.drafts.none { it.id == id }) return
        show(session, id)
    }
    fun requestSync(id: String) {
        val value = state.value
        if (!value.open || !value.visible || value.offline || value.blocked || value.loading || value.draft != null || value.drafts.none { it.id == id }) return
        mutable.update { it.copy(syncPromptId = id) }
    }
    fun cancelSyncPrompt() { mutable.update { it.copy(syncPromptId = null) } }
    fun confirmSync() {
        val id = state.value.syncPromptId ?: return
        val session = expected ?: return
        if (!state.value.visible || state.value.offline || state.value.blocked || state.value.loading || state.value.draft != null) return
        val token = generation
        mutable.update { it.copy(syncPromptId = null, loading = true, syncing = true, message = "Syncing this saved account draft…") }
        synchronization = viewModelScope.launch {
            try {
                val result = withContext(dispatcher) { access.synchronize(session, id) }
                if (token == generation && !state.value.blocked) mutable.update {
                    it.copy(drafts = result.drafts, message = syncMessage(result))
                }
            } catch (cancelled: CancellationException) {
                if (token == generation && !state.value.blocked) mutable.update {
                    it.copy(message = "Sync interrupted. Saved work and pending requests are kept. Tap Sync draft again to settle any unconfirmed result.")
                }
                throw cancelled
            } catch (_: Exception) {
                if (token == generation && !state.value.blocked) mutable.update {
                    it.copy(message = "Sync could not be verified. Saved work and pending requests are kept. Check your connection and sign-in, then retry; use Recovery if access changed.")
                }
            } finally { if (token == generation) mutable.update { it.copy(loading = false, syncing = false) } }
        }
    }
    private fun syncMessage(result: AccountDraftSync): String {
        val receipts = "${result.run.committed} sync receipts saved on this phone. "
        return receipts + when (result.run.state) {
            "buffer" -> "Open this draft to recover its retained editor buffer before syncing."
            "empty" -> "Add a title or note text before syncing. The empty draft is kept on this phone."
            "retry" -> "Connection or server retry hold. Try again after the wait; saved work is kept."
            "sign_in", "access_denied" -> "Sign out and sign in to the original account before syncing again. Drafts are kept."
            "recovery" -> "Server dataset changed. Use Recovery for retained work."
            "storage" -> "Receipt saving failed. Keep the app data and retry to settle the same request."
            "protocol" -> "Sync paused because the server response could not be verified. Saved work is kept."
            else -> when {
                result.run.paused > 0 || result.needsReview -> "Draft needs review. Use Recovery to check access or resolve a confirmed conflict."
                result.pending -> "This draft still has unsynced changes. Tap Sync draft again to continue."
                else -> "No unsynced changes remain for this draft. Return to online notes to check the current website version."
            }
        }
    }
    fun edit(title: String, markdown: String) {
        val old = state.value.draft ?: return
        if (!state.value.visible || state.value.blocked || state.value.loading || state.value.checking || state.value.recovering || old.retained != null) return
        if (old.text.title == title && old.text.markdown == markdown) return
        val text = try { DraftText(title, markdown, old.text.tags) }
        catch (_: IllegalArgumentException) { mutable.update { it.copy(message = "This note exceeds the title or text size limit. Your previous draft is kept.") }; return }
        closeAfterSave = false
        mutable.update { it.copy(draft = AccountEditDraft(old.scope, old.id, old.generation, text, old.baseVersion, offline = old.offline), revision = it.revision + 1, failed = false, message = null) }
        save()
    }
    fun editTitle(value: String) { state.value.draft?.let { edit(value, it.text.markdown) } }
    fun editMarkdown(value: String) { state.value.draft?.let { edit(it.text.title, value) } }
    fun changeTodo(change: TodoEditRequest): Boolean {
        if (state.value.draft?.text?.markdown != change.before || change.before == change.after) return false
        editMarkdown(change.after)
        if (state.value.draft?.text?.markdown != change.after) return false
        mutable.update { it.copy(todoUndo = change.takeIf(TodoEditRequest::completed)) }
        return true
    }

    fun undoTodo() {
        val change = state.value.todoUndo ?: return
        changeTodo(TodoEditRequest(change.after, change.before))
    }

    fun save() {
        if (state.value.checking || state.value.recovering || state.value.draft?.retained != null) return
        if (writer?.isActive == true || durable == null || state.value.revision == state.value.savedRevision) return
        val token = generation
        writer = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var attempted = state.value.savedRevision
            mutable.update { it.copy(saving = true, failed = false) }
            try {
                while (state.value.revision != state.value.savedRevision && token == generation) {
                    val target = state.value
                    attempted = target.revision
                    val text = checkNotNull(target.draft).text
                    val saved = withContext(dispatcher) { access.save(checkNotNull(durable), text) }
                    durable = saved
                    if (token == generation) mutable.update { it.copy(savedRevision = target.revision,
                        draft = it.draft?.let { shown -> saved.copy(text = shown.text) }) }
                }
                if (token == generation && closeAfterSave) finishClose()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                closeAfterSave = false
                if (token == generation) {
                    if ((failure as? EditorSaveFailure)?.buffered == true) mutable.update { it.copy(preservedRevision = attempted) }
                    // Preserve newer typing after the failed entered transaction without
                    // automatically retrying that main-database save.
                    while (token == generation && state.value.preservedRevision != state.value.revision) {
                        val target = state.value
                        val preserved = try { withContext(dispatcher) { access.preserve(checkNotNull(durable), checkNotNull(target.draft).text) } }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { false }
                        if (!preserved) break
                        if (token == generation) mutable.update { it.copy(preservedRevision = target.revision) }
                    }
                    mutable.update { it.copy(failed = true, message = if (it.preservedRevision == it.revision)
                        "Could not save this draft, but the newest editor buffer is preserved on this phone. Retry saving or close and reopen to recover it. It has not been synced."
                        else "Could not save or preserve the newest buffer. Keep the app open and retry; the newest text is only here. No upload was started.") }
                }
            } finally { if (token == generation) mutable.update { it.copy(saving = false) } }
        }
    }
    fun close() {
        if (state.value.syncing || state.value.checking || state.value.recovering) return
        if (state.value.failed && state.value.preservedRevision == state.value.revision && !state.value.saving) { finishClose(); return }
        if (state.value.revision != state.value.savedRevision || state.value.saving) {
            closeAfterSave = true; save(); return
        }
        finishClose()
    }
    fun requestBufferRecovery() {
        val value = state.value
        if (value.visible && !value.blocked && !value.loading && !value.checking && !value.offline && !value.recovering && value.draft?.retained != null)
            mutable.update { it.copy(recoveryPrompt = true) }
    }
    fun cancelBufferRecovery() { mutable.update { it.copy(recoveryPrompt = false) } }
    fun confirmBufferRecovery() {
        val value = state.value
        if (!value.recoveryPrompt || !value.visible || value.blocked || value.offline || value.checking || value.loading || value.recovering) return
        val draft = value.draft ?: return
        val session = expected ?: return
        val token = generation
        mutable.update { it.copy(recoveryPrompt = false, recovering = true) }
        recovery = viewModelScope.launch {
            try {
                withContext(dispatcher) { access.recoverRetained(session, draft) }
                if (token == generation && !state.value.blocked) {
                    durable = durable?.copy(retained = null)
                    mutable.update { it.copy(draft = it.draft?.copy(retained = null),
                        message = "Recovered as a separate account draft on this phone. Open Account drafts to edit or sync it. The original draft is kept.") }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (token == generation) mutable.update { it.copy(message = "Recovery could not complete. The retained buffer is kept; reconnect and reopen to review it again.") } }
            finally { if (token == generation) mutable.update { it.copy(recovering = false) } }
        }
    }
    private fun finishClose() {
        generation++; accessGeneration++; verification?.cancel(); recovery?.cancel(); loading?.cancel(); loading = null; durable = null; expected = null; closeAfterSave = false
        mutable.value = AccountEditorState()
    }
    fun accountChanged(session: OnlineSession?) {
        val owner = expected ?: return
        if (session?.accountId != owner.accountId || session.epoch != owner.epoch) {
            accessGeneration++; verification?.cancel()
            mutable.update { it.copy(blocked = true, loading = false, checking = false, syncPromptId = null, recoveryPrompt = false, message = "Sign in to the original account to reopen this draft. Saved account work is kept.") }
            synchronization?.cancel()
            recovery?.cancel()
        }
    }
    fun setVisible(visible: Boolean) {
        if (state.value.visible == visible) return
        mutable.update { it.copy(visible = visible) }
        if (!visible) { accessGeneration++; verification?.cancel(); recovery?.cancel(); mutable.update { it.copy(checking = false, recoveryPrompt = false) }; cancelSyncPrompt(); synchronization?.cancel(); return }
        if (!state.value.open || state.value.draft == null) return
        verifyAccess(requireFresh = true)
    }
    /** Called by the visible editor timer. Never uploads, retries a failed save or replaces its buffer. */
    fun checkAccess() {
        val value = state.value
        if (!value.open || !value.visible || value.blocked || value.loading || value.checking || value.recovering || value.draft == null) return
        verifyAccess(requireFresh = false)
    }
    private fun verifyAccess(requireFresh: Boolean) {
        val session = expected ?: return
        accessGeneration++; val accessToken = accessGeneration
        val token = generation
        mutable.update { it.copy(loading = requireFresh, checking = true) }
        verification?.cancel()
        verification = viewModelScope.launch {
            try {
                writer?.join() // Finish already-entered disk saves before checking/rebasing server observations.
                val offline = withContext(dispatcher) { access.check(session, checkNotNull(durable)) }
                if (token == generation && accessToken == accessGeneration) {
                    durable = durable?.copy(offline = offline)
                    mutable.update { value -> value.copy(blocked = false, offline = offline, accessUnavailable = offline,
                        draft = value.draft?.copy(offline = offline)) }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (token == generation && accessToken == accessGeneration) {
                    val transient = failure is IOException || (failure as? OnlineFailure)?.status.let { it == 408 || it == 429 || (it != null && it >= 500) }
                    if (!requireFresh && transient) mutable.update { it.copy(accessUnavailable = true) }
                    else mutable.update { it.copy(blocked = true, accessUnavailable = false,
                        message = "Current access could not be verified. Your draft is kept. Reconnect and reopen it; use Recovery if its access changed.") }
                }
            }
            finally { if (token == generation && accessToken == accessGeneration) mutable.update { it.copy(loading = false, checking = false) } }
        }
    }
}
