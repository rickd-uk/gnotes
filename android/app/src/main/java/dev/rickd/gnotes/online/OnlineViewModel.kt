package dev.rickd.gnotes.online

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.rickd.gnotes.sync.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class OnlineState(
    val storageReady: Boolean = false,
    val resumePending: Boolean = false,
    val offline: Boolean = false,
    val busy: Boolean = true,
    val session: OnlineSession? = null,
    val notes: List<OnlineNote> = emptyList(),
    val selectedId: String? = null,
    val message: String? = null,
    val query: String = "",
    val filter: String = "active",
    val lastCheckedAt: Long? = null,
    val updateFailed: Boolean = false,
    val accountWork: List<AccountPartitionSummary> = emptyList(),
    val retainedRecoveryFiles: Int = 0,
    val workCheckFailed: Boolean = false,
    val signOutPrompt: Boolean = false,

)

class OnlineViewModel(
    private val gateway: OnlineGateway = MobileApi(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
    private val pollIntervalMillis: Long = 15_000,
    private val accountWork: AccountWorkAccess? = null,
    private val openStore: suspend () -> OnlineStore,
) : ViewModel() {
    val accountWorkAccess: AccountWorkAccess? get() = accountWork
    private val mutableState = MutableStateFlow(OnlineState())
    val state = mutableState.asStateFlow()
    private var store: OnlineStore? = null
    private var polling: Job? = null
    private var cursor: String? = null
    private var versioned: Map<String, OnlineNote> = emptyMap()
    private var nextPollDelay = pollIntervalMillis
    private var nextAutomaticCheckAt = 0L

    init { require(pollIntervalMillis > 0); open() }

    /** No traffic while the reader is hidden/backgrounded. Existing in-flight work may finish. */
    fun setVisible(visible: Boolean) {
        if (!visible) { polling?.cancel(); polling = null; return }
        if (polling?.isActive == true) return
        if (state.value.session != null && !state.value.busy && now() >= nextAutomaticCheckAt) refresh()
        polling = viewModelScope.launch {
            while (isActive) {
                delay(nextPollDelay)
                if (state.value.session != null && !state.value.busy && now() >= nextAutomaticCheckAt) refresh()
            }
        }
    }

    fun open() {
        if (store != null || (state.value.busy && state.value.message != null)) return
        mutableState.update { it.copy(busy = true, message = "Opening online notes…") }
        viewModelScope.launch {
            try {
                val loaded = withContext(dispatcher) { openStore().also { it.clear() } }
                store = loaded
                mutableState.update { it.copy(storageReady = true, message = null) }
                try {
                    if (withContext(dispatcher) { gateway.restoreSession() }) {
                        mutableState.update { it.copy(resumePending = true) }
                        resumeSavedSession()
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { failed(failure) }
                finally { mutableState.update { it.copy(busy = false) } }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                mutableState.update { it.copy(busy = false, message = "Online storage could not open. Your local notebook is kept.") }
            }
        }
    }

    fun retrySavedSession() {
        if (!state.value.resumePending || state.value.busy) return
        mutableState.update { it.copy(busy = true, message = "Verifying saved sign-in…") }
        viewModelScope.launch {
            try { resumeSavedSession() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { failed(failure) }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    private suspend fun resumeSavedSession() {
        val session = withContext(dispatcher) { gateway.session() }
        mutableState.update { it.copy(session = session) }
        loadSnapshot(session)
        mutableState.update { it.copy(resumePending = false) }
    }

    fun login(username: String, password: CharArray, code: CharArray) {
        if (!state.value.storageReady || state.value.busy || state.value.session != null) {
            password.fill('\u0000'); code.fill('\u0000'); return
        }
        mutableState.update { it.copy(busy = true, resumePending = false, notes = emptyList(), selectedId = null, message = "Signing in…") }
        viewModelScope.launch {
            try {
                val authenticated = withContext(dispatcher) { gateway.login(username, password, code) }
                password.fill('\u0000'); code.fill('\u0000')
                if (!authenticated) {
                    mutableState.update { it.copy(message = "Two-step verification is required. Enter your password again and an authenticator or recovery code.") }
                    return@launch
                }
                val session = withContext(dispatcher) { gateway.session() }
                withContext(dispatcher) { accountWork?.authenticated(session) }
                mutableState.update { it.copy(session = session) }
                loadSnapshot(session)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { failed(failure) }
            finally {
                password.fill('\u0000'); code.fill('\u0000')
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    fun refresh() {
        val session = state.value.session ?: return
        if (state.value.busy || state.value.signOutPrompt) return
        mutableState.update { it.copy(busy = true, message = "Checking for changes…") }
        viewModelScope.launch {
            try {
                if (state.value.offline) resumeSavedSession()
                else if (cursor == null) loadSnapshot(session) else loadChanges(session)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { failed(failure) }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    private suspend fun loadSnapshot(expected: OnlineSession) {
        cursor = null; versioned = emptyMap()
        mutableState.update { it.copy(notes = emptyList(), selectedId = null, lastCheckedAt = null, message = "Loading online notes…") }
        val loaded = checkNotNull(store)
        val (session, snapshot, rows) = withContext(dispatcher) {
            loaded.clear()
            val session = gateway.session()
            if (session.accountId != expected.accountId) throw OnlineFailure("Account changed. Sign out and sign in again.", 401)
            val snapshot = gateway.snapshot(session)
            currentCoroutineContext().ensureActive()
            loaded.replace(session, snapshot.notes)
            Triple(session, snapshot, loaded.observe(session).first())
        }
        checkAccountWork(session, strict = true)
        observeAccountWork(session, snapshot.notes, complete = true)
        // This cursor is memory-only and becomes usable only AFTER the cache commit.
        // A process restart always clears the clean cache and takes a new snapshot.
        cursor = snapshot.cursor
        versioned = snapshot.notes.associateBy { it.id }
        nextPollDelay = pollIntervalMillis
        nextAutomaticCheckAt = 0L
        mutableState.update { it.copy(session = session, notes = rows, message = null, offline = false,
            lastCheckedAt = now(), updateFailed = false) }
    }

    private suspend fun loadChanges(session: OnlineSession) {
        val loaded = checkNotNull(store)
        val visited = HashSet<String>()
        var bytes = 0L
        var requests = 0
        do {
            val currentCursor = checkNotNull(cursor)
            require(visited.add(currentCursor) && ++requests <= 2000)
            val page = withContext(dispatcher) { gateway.changes(session, currentCursor) }
            bytes += page.encodedBytes
            require(bytes <= 64 * 1024 * 1024)
            val merged = mergeVersionedRecords(versioned, page.records)
            // Purge observed privacy/deletion transitions before any further IO or rendering.
            val restricted = page.records.filter { it.kind != "note" }
            if (restricted.isNotEmpty()) {
                // Drop old plaintext from the version guard too, even if cache IO later fails.
                versioned = mergeVersionedRecords(versioned, restricted)
                publish(mergeOnlineRecords(state.value.notes, restricted))
            }
            observeAccountWork(session, page.records)
            val notes = merged.values.filter { it.kind != "deleted" }
            val rows = withContext(dispatcher) {
                if (page.records.isNotEmpty()) loaded.replace(session, notes)
                loaded.observe(session).first()
            }
            versioned = merged
            cursor = page.cursor // Never advance over a failed database commit.
            publish(rows)
            if (!page.hasMore) break
        } while (true)
        nextPollDelay = pollIntervalMillis
        nextAutomaticCheckAt = 0L
        mutableState.update { it.copy(message = null, lastCheckedAt = now(), updateFailed = false) }
    }

    private fun publish(notes: List<OnlineNote>) {
        mutableState.update { state ->
            val selected = state.selectedId?.takeIf { id -> notes.any { it.id == id && it.kind == "note" } }
            state.copy(notes = notes, selectedId = selected)
        }
    }

    fun select(id: String) {
        val session = state.value.session ?: return
        if (state.value.busy || state.value.signOutPrompt) return
        mutableState.update { it.copy(busy = true, selectedId = null, message = "Checking note access…") }
        viewModelScope.launch {
            try {
                val note = withContext(dispatcher) { gateway.readNote(session, id) }
                require(note.id == id && note.version >= (versioned[id]?.version ?: 0))
                val merged = mergeVersionedRecords(versioned, listOf(note))
                val notes = merged.values.filter { it.kind != "deleted" }
                if (note.kind != "note") {
                    versioned = merged
                    publish(mergeOnlineRecords(state.value.notes, listOf(note)))
                }
                observeAccountWork(session, listOf(note))
                val rows = withContext(dispatcher) {
                    checkNotNull(store).replace(session, notes)
                    checkNotNull(store).observe(session).first()
                }
                versioned = merged
                mutableState.update { it.copy(notes = rows, selectedId = if (note.kind == "note") id else null,
                    message = if (note.kind == "private") "This note is private. Unlock it on the website." else null) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { failed(failure) }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    fun closeNote() { mutableState.update { it.copy(selectedId = null) } }
    fun search(query: String) { mutableState.update { it.copy(query = query) } }
    fun filter(value: String) { if (value in setOf("all", "active", "archived", "trashed")) mutableState.update { it.copy(filter = value) } }

    private suspend fun checkAccountWork(session: OnlineSession, strict: Boolean = false) {
        if (accountWork == null) return
        try {
            val (work, stages) = withContext(dispatcher) { accountWork.inspect(session) to accountWork.stages(session).size }
            mutableState.update { it.copy(accountWork = work, retainedRecoveryFiles = stages, workCheckFailed = false) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            if (strict && failure is OnlineFailure && (failure.status in setOf(401, 403) || failure.code == "epoch_mismatch")) throw failure
            mutableState.update { it.copy(accountWork = emptyList(), retainedRecoveryFiles = 0, workCheckFailed = true) }
        }
    }
    private suspend fun observeAccountWork(session: OnlineSession, notes: List<OnlineNote>, complete: Boolean = false) {
        try { withContext(NonCancellable + dispatcher) { accountWork?.observed(session, notes, complete) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            // A restriction seen by the reader cannot survive as an offline permission
            // if its durable draft update fails. Invalidate the credential key too.
            withContext(NonCancellable + dispatcher) { gateway.forgetSession() }
            throw OnlineFailure("Account draft access could not be saved. Sign in again; drafts are kept.", 401)
        }
    }

    fun logout() {
        val session = state.value.session ?: return
        if (state.value.busy || state.value.signOutPrompt) return
        if (accountWork == null) { finishLogout(); return }
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try { checkAccountWork(session) }
            catch (cancelled: CancellationException) { mutableState.update { it.copy(busy = false) }; throw cancelled }
            val value = state.value
            val pending = value.accountWork.any { it.work.dirty > 0 || it.work.queued > 0 || it.work.paused > 0 || it.work.retainedBuffers > 0 || (it.work.quarantined && it.work.drafts > 0) }
            mutableState.update { it.copy(busy = false) }
            if (pending || value.retainedRecoveryFiles > 0 || value.workCheckFailed) mutableState.update { it.copy(signOutPrompt = true) }
            else finishLogout()
        }
    }
    fun cancelSignOut() { mutableState.update { it.copy(signOutPrompt = false) } }
    fun confirmSignOut() {
        if (!state.value.signOutPrompt || state.value.busy) return
        mutableState.update { it.copy(signOutPrompt = false) }
        finishLogout()
    }

    private fun finishLogout() {
        val session = state.value.session ?: return
        if (state.value.busy || state.value.signOutPrompt) return
        mutableState.update { it.copy(busy = true, notes = emptyList(), selectedId = null) }
        cursor = null; versioned = emptyMap()
        viewModelScope.launch {
            var message = "Signed out. Your local notebook is unchanged."
            try {
                withContext(dispatcher) {
                    try { accountWork?.pause(session) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { message = "Signed out. Account drafts are kept; their upload pause could not be confirmed." }
                    gateway.logout(session)
                }
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = "Signed out on this phone. Server logout could not be confirmed; its session will expire." }
            finally {
                try { withContext(NonCancellable + dispatcher) { gateway.forgetSession() } }
                catch (_: Exception) { message = "Signed out for now. Session cleanup failed; retry sign-in and sign-out before closing the app." }
                try { withContext(NonCancellable + dispatcher) { store?.clear() } }
                catch (_: Exception) { message = "Signed out. Encrypted online cache cleanup failed; sign in again before viewing it." }
                mutableState.update { OnlineState(storageReady = true, busy = false, message = message) }
            }
        }
    }

    private suspend fun failed(failure: Exception) {
        val status = (failure as? OnlineFailure)?.status
        val authLost = status in listOf(401, 403)
        nextPollDelay = maxOf((nextPollDelay * 2).coerceAtMost(120_000),
            ((failure as? OnlineFailure)?.retryAfterSeconds ?: 0) * 1000)
        nextAutomaticCheckAt = now() + nextPollDelay
        val transient = failure is IOException || status == 429 || (status != null && status >= 500)
        if (failure is IOException) {
            val offline = try { withContext(dispatcher) { gateway.offlineSession() } } catch (_: Exception) { null }
            val expected = state.value.session
            if (offline != null && (expected == null || AccountScope.from(expected) == AccountScope.from(offline))) {
                cursor = null; versioned = emptyMap()
                mutableState.update { it.copy(session = offline, offline = true, resumePending = true,
                    notes = emptyList(), selectedId = null, lastCheckedAt = null, accountWork = emptyList(), retainedRecoveryFiles = 0,
                    message = "Offline account drafts available. Current website access is unknown. Reconnect within 24 hours to renew access; use Refresh to check now.") }
                return
            }
        }
        if (transient && state.value.resumePending) {
            mutableState.update { it.copy(notes = emptyList(), selectedId = null, session = null, offline = false,
                message = "Could not verify saved sign-in. Check your connection and retry, or sign in again.") }
            return
        }
        mutableState.update { it.copy(resumePending = false) }
        if (transient && state.value.lastCheckedAt != null && state.value.session != null) {
            mutableState.update { it.copy(updateFailed = true,
                message = "Could not check for changes. Showing the last checked copy; updates will retry while this screen is open.") }
            return
        }
        cursor = null; versioned = emptyMap()
        var cleanupFailed = false
        if (authLost || state.value.session == null) {
            try { withContext(NonCancellable + dispatcher) { gateway.forgetSession() } }
            catch (_: Exception) { cleanupFailed = true }
        }
        try { withContext(NonCancellable + dispatcher) { store?.clear() } } catch (_: Exception) { /* Hide it regardless. */ }
        mutableState.update { it.copy(notes = emptyList(), selectedId = null, lastCheckedAt = null, updateFailed = true,
            session = if (authLost) null else it.session, offline = false,
            accountWork = if (authLost) emptyList() else it.accountWork,
            retainedRecoveryFiles = if (authLost) 0 else it.retainedRecoveryFiles,
            signOutPrompt = false,
            message = if (cleanupFailed) "Session cleanup failed. Retry sign-in and sign-out before closing the app."
                else (failure as? OnlineFailure)?.reason ?: "Could not load online notes. Check your connection and try again.") }
    }
}
