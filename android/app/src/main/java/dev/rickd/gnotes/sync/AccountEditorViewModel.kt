package dev.rickd.gnotes.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.rickd.gnotes.online.OnlineSession
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class AccountEditorState(val open: Boolean = false, val visible: Boolean = true, val loading: Boolean = false,
    val saving: Boolean = false, val failed: Boolean = false, val blocked: Boolean = false,
    val username: String = "", val draft: AccountEditDraft? = null, val revision: Long = 0, val savedRevision: Long = 0,
    val drafts: List<AccountEditSummary> = emptyList(), val message: String? = null)

/** One noncanceling disk writer. No network upload, debounce loss or saved-instance-state text. */
class AccountEditorViewModel(private val access: AccountEditorAccess,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : ViewModel() {
    private val mutable = MutableStateFlow(AccountEditorState())
    val state = mutable.asStateFlow()
    private var expected: OnlineSession? = null
    private var durable: AccountEditDraft? = null
    private var loading: Job? = null
    private var writer: Job? = null
    private var verification: Job? = null
    private var accessGeneration = 0
    private var generation = 0
    private var closeAfterSave = false

    fun show(session: OnlineSession, id: String?) {
        if (state.value.open && (state.value.draft != null || state.value.loading)) return
        expected = session; generation++; val token = generation
        mutable.value = AccountEditorState(open = true, loading = true, username = session.username)
        loading = viewModelScope.launch {
            try {
                val draft = withContext(dispatcher) { access.open(session, id) }
                if (token == generation) { durable = draft; mutable.update { it.copy(draft = draft) } }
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
                if (token == generation) mutable.update { it.copy(drafts = drafts, message = "Unsynced account drafts on this phone. Open a draft to recheck access. Up to 100 stored drafts are checked.") }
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
    fun edit(title: String, markdown: String) {
        val old = state.value.draft ?: return
        if (!state.value.visible || state.value.blocked || state.value.loading) return
        if (old.text.title == title && old.text.markdown == markdown) return
        val text = try { DraftText(title, markdown, old.text.tags) }
        catch (_: IllegalArgumentException) { mutable.update { it.copy(message = "This note exceeds the title or text size limit. Your previous draft is kept.") }; return }
        closeAfterSave = false
        mutable.update { it.copy(draft = AccountEditDraft(old.scope, old.id, old.generation, text, old.baseVersion), revision = it.revision + 1, failed = false, message = null) }
        save()
    }
    fun editTitle(value: String) { state.value.draft?.let { edit(value, it.text.markdown) } }
    fun editMarkdown(value: String) { state.value.draft?.let { edit(it.text.title, value) } }
    fun save() {
        if (writer?.isActive == true || durable == null || state.value.revision == state.value.savedRevision) return
        val token = generation
        writer = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            mutable.update { it.copy(saving = true, failed = false) }
            try {
                while (state.value.revision != state.value.savedRevision && token == generation) {
                    val target = state.value
                    val text = checkNotNull(target.draft).text
                    val saved = withContext(dispatcher) { access.save(checkNotNull(durable), text) }
                    durable = saved
                    if (token == generation) mutable.update { it.copy(savedRevision = target.revision) }
                }
                if (token == generation && closeAfterSave) finishClose()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                closeAfterSave = false
                if (token == generation) mutable.update { it.copy(failed = true,
                    message = "Could not save this draft. Keep the app open and retry. The text is still here; no upload was started.") }
            } finally { if (token == generation) mutable.update { it.copy(saving = false) } }
        }
    }
    fun close() {
        if (state.value.revision != state.value.savedRevision || state.value.saving) {
            closeAfterSave = true; save(); return
        }
        finishClose()
    }
    private fun finishClose() {
        generation++; accessGeneration++; verification?.cancel(); loading?.cancel(); loading = null; durable = null; expected = null; closeAfterSave = false
        mutable.value = AccountEditorState()
    }
    fun accountChanged(session: OnlineSession?) {
        val owner = expected ?: return
        if (session?.accountId != owner.accountId || session.epoch != owner.epoch) {
            accessGeneration++; verification?.cancel()
            mutable.update { it.copy(blocked = true, loading = false, message = "Sign in to the original account to reopen this draft. Saved account work is kept.") }
        }
    }
    fun setVisible(visible: Boolean) {
        if (state.value.visible == visible) return
        mutable.update { it.copy(visible = visible) }
        if (!visible) { accessGeneration++; verification?.cancel(); return }
        if (!state.value.open || state.value.draft == null) return
        val session = expected ?: return
        accessGeneration++; val accessToken = accessGeneration
        val token = generation
        mutable.update { it.copy(loading = true) }
        verification?.cancel()
        verification = viewModelScope.launch {
            try {
                writer?.join() // Finish already-entered disk saves before checking/rebasing server observations.
                withContext(dispatcher) { access.check(session, checkNotNull(durable)) }
                if (token == generation && accessToken == accessGeneration) mutable.update { it.copy(blocked = false, message = if (it.failed) it.message else null) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (token == generation && accessToken == accessGeneration) mutable.update { it.copy(blocked = true,
                message = "Current access could not be verified. Your draft is kept. Reconnect and reopen it; use Recovery if its access changed.") } }
            finally { if (token == generation && accessToken == accessGeneration) mutable.update { it.copy(loading = false) } }
        }
    }
}
