package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.util.UUID
import kotlinx.coroutines.CancellationException
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AccountEditDraft(val scope: AccountScope, val id: String, val generation: Long, val text: DraftText, val baseVersion: Long? = null, val pending: Boolean = true, val offline: Boolean = false,
    val retained: EditorBuffer? = null, val restored: Boolean = false) {
    override fun toString() = "AccountEditDraft(redacted)"
}
data class AccountEditSummary(val id: String, val needsReview: Boolean, val offline: Boolean = false)
data class AccountDraftSync(val run: UploadRun, val drafts: List<AccountEditSummary>, val pending: Boolean, val needsReview: Boolean)
interface AccountEditorAccess {
    suspend fun preserve(draft: AccountEditDraft, text: DraftText): Boolean = false
    suspend fun recoverRetained(session: OnlineSession, draft: AccountEditDraft): String = error("Buffer recovery unavailable")
    suspend fun open(session: OnlineSession, id: String?): AccountEditDraft
    suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft
    suspend fun check(session: OnlineSession, draft: AccountEditDraft): Boolean
    suspend fun drafts(session: OnlineSession): List<AccountEditSummary>
    suspend fun synchronize(session: OnlineSession, id: String): AccountDraftSync
}

/** Opening/saving never uploads. Only explicit synchronization settles frozen requests. */
class RoomAccountEditorAccess(private val client: AccountUploadClient,
    private val now: () -> Long = System::currentTimeMillis,
    private val buffers: EditorBufferStore = NoEditorBuffers,
    private val database: suspend () -> AccountWorkDatabase) : AccountEditorAccess {
    private suspend fun offlineIdentity(expected: OnlineSession): OnlineSession {
        val grant = client.offlineSession() ?: throw OnlineFailure("Reconnect to renew offline account access.", 401)
        require(AccountScope.from(grant) == AccountScope.from(expected)) { "Offline account/dataset changed" }
        require("read" in grant.capabilities)
        return grant
    }
    private suspend fun availableIdentity(expected: OnlineSession): Pair<OnlineSession, Boolean> {
        try { return identity(expected) to false }
        catch (failure: Exception) {
            if (failure !is IOException) throw failure // No fallback after an explicit denial or protocol response.
            return offlineIdentity(expected) to true
        }
    }
    private suspend fun identity(expected: OnlineSession): OnlineSession {
        val current = client.session()
        if (current.accountId != expected.accountId) throw OnlineFailure("Sign in to the original account.", 403, code = "access_denied")
        val db = database()
        if (db.work().partition(AccountScope.from(current).key)?.state != "quarantined") db.work().activate(AccountScope.from(current))
        if (current.epoch != expected.epoch) throw OnlineFailure("Server dataset changed. Review retained work.", 409, code = "epoch_mismatch")
        require("read" in current.capabilities)
        return current
    }
    private suspend fun <T> afterObservation(verifying: Boolean, action: suspend () -> T): T {
        try { return action() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            // Once a response is observed, a later outage must not conceal a
            // restriction/deletion/base change behind an ordinary offline warning.
            if (verifying || failure is IOException) throw IllegalStateException("Current access response could not be verified", failure)
            throw failure
        }
    }
    private suspend fun readable(expected: OnlineSession, id: String, verifying: Boolean = false): AccountDraft? {
        val session = identity(expected)
        val scope = AccountScope.from(session)
        val dao = database().work()
        val old = dao.draft(scope.key, id)?.draft()
        require((if (old != null && old.baseVersion == null) "create" else "edit") in session.capabilities)
        val note = try { client.read(session, id) }
        catch (failure: OnlineFailure) {
            if (old != null && failure.status in setOf(401, 403)) return afterObservation(verifying) {
                dao.offlinePermission(scope, id, 0); throw failure
            }
            if (failure.status == 404 && failure.code == "note_unavailable" && old != null && old.baseVersion == null &&
                old.remoteVersion == null && old.status == "ready" && old.pauseReason == null) {
                return afterObservation(verifying) {
                    identity(expected); dao.offlinePermission(scope, id, now()); old
                } // A never-uploaded local create has no server record yet.
            }
            if (failure.status == 404 && failure.code == "note_unavailable") return afterObservation(verifying) {
                if (old != null) dao.offlinePermission(scope, id, 0)
                identity(expected); dao.hold(scope, id, "note_unavailable"); throw failure
            }
            throw failure
        }
        return afterObservation(verifying) {
            if (old != null) dao.offlinePermission(scope, id, 0)
            require(note.id == id)
            identity(expected)
            dao.observeRemote(scope, note, enqueueMissing = false)
            require(note.kind == "note" && !note.readOnly && note.state in setOf("active", "archived")) { "Note requires recovery or is not editable" }
            val draft = dao.draft(scope.key, id)?.draft()
            if (draft != null) check(draft.status == "ready" && draft.pauseReason == null && draft.baseVersion == note.version) {
                "Draft needs conflict review or its original request must be settled"
            }
            (draft ?: dao.beginEdit(scope, note)).also { dao.offlinePermission(scope, id, now()) }
        }
    }
    override suspend fun open(session: OnlineSession, id: String?): AccountEditDraft {
        val (current, initiallyOffline) = availableIdentity(session)
        var offline = initiallyOffline
        val scope = AccountScope.from(current)
        val dao = database().work()
        if (offline) dao.prepareOffline(scope)
        val draft = if (id == null) {
            require("create" in current.capabilities)
            dao.create(scope, UUID.randomUUID().toString(), DraftText("", "", emptyList()), freeze = false).also {
                dao.offlinePermission(scope, it.noteId, now())
            }
        } else {
            val existing = dao.draft(scope.key, id)?.draft()
            require((if (existing != null && existing.baseVersion == null) "create" else "edit") in current.capabilities)
            if (offline) dao.offlineDraft(scope, id, now()) else try { checkNotNull(readable(session, id)) }
            catch (failure: IOException) {
                offlineIdentity(session); offline = true; dao.offlineDraft(scope, id, now())
            }
        }
        if (offline) offlineIdentity(session)
        val opened = AccountEditDraft(scope, draft.noteId, draft.generation, draft.text, draft.baseVersion, draft.dirty, offline)
        return WRITES.withLock {
            val retained = buffers.read(scope, opened.id) ?: return@withLock opened
            if (retained.appliedTo(opened)) {
                buffers.clear(scope, opened.id, retained.token)
                return@withLock opened.copy(restored = true)
            }
            if (retained.anchoredAt(opened)) {
                try {
                    val saved = dao.saveEditor(scope, opened.id, opened.generation, opened.baseVersion, retained.text)
                    try { buffers.clear(scope, opened.id, retained.token) } catch (_: Exception) { /* Exact committed text remains replay-safe. */ }
                    return@withLock AccountEditDraft(scope, saved.noteId, saved.generation, saved.text, saved.baseVersion, saved.dirty, offline, restored = true)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { /* Keep the buffer for an explicit retry or separate recovery copy. */ }
            }
            opened.copy(retained = retained)
        }
    }
    override suspend fun preserve(draft: AccountEditDraft, text: DraftText): Boolean = WRITES.withLock { buffers.stage(draft, text) != null }
    override suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft = WRITES.withLock {
        val retained = buffers.stage(draft, text)
        try {
            if (draft.offline) {
                val grant = client.offlineSession() ?: throw OnlineFailure("Offline access expired. Your buffer is kept; reconnect.", 401)
                require(AccountScope.from(grant) == draft.scope)
                require((if (draft.baseVersion == null) "create" else "edit") in grant.capabilities)
                database().work().offlineDraft(draft.scope, draft.id, now())
            }
            val saved = database().work().saveEditor(draft.scope, draft.id, draft.generation, draft.baseVersion, text)
            if (retained != null) try { buffers.clear(draft.scope, draft.id, retained.token) } catch (_: Exception) { /* Keep confirmed recovery evidence. */ }
            AccountEditDraft(draft.scope, saved.noteId, saved.generation, saved.text, saved.baseVersion, saved.dirty, draft.offline)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { throw EditorSaveFailure(retained != null, failure) }
    }
    override suspend fun recoverRetained(session: OnlineSession, draft: AccountEditDraft): String {
        val expected = checkNotNull(draft.retained)
        val verified = identity(session); require("create" in verified.capabilities)
        val current = checkNotNull(readable(session, draft.id, verifying = true))
        check(current.generation == draft.generation && current.baseVersion == draft.baseVersion) { "Access review changed" }
        identity(session).also { require("create" in it.capabilities) }
        return WRITES.withLock {
            val retained = checkNotNull(buffers.read(draft.scope, draft.id))
            require(retained.token == expected.token)
            val id = database().work().recoverEditorBuffer(retained, now())
            buffers.clear(draft.scope, draft.id, retained.token)
            id
        }
    }
    override suspend fun check(session: OnlineSession, draft: AccountEditDraft): Boolean {
        require(AccountScope.from(session) == draft.scope)
        val (verified, initiallyOffline) = availableIdentity(session)
        var offline = initiallyOffline
        val current = if (offline) {
            require((if (draft.baseVersion == null) "create" else "edit") in verified.capabilities)
            database().work().offlineDraft(draft.scope, draft.id, now()).also { offlineIdentity(session) }
        } else try { checkNotNull(readable(session, draft.id, verifying = true)) }
        catch (failure: IOException) {
            offlineIdentity(session); offline = true; database().work().offlineDraft(draft.scope, draft.id, now())
        }
        check(current.baseVersion == draft.baseVersion && current.generation == draft.generation) { "Draft changed; reopen after review" }
        return offline
    }
    override suspend fun drafts(session: OnlineSession): List<AccountEditSummary> {
        val (current, offline) = availableIdentity(session)
        val dao = database().work()
        val scope = AccountScope.from(current)
        if (offline) dao.prepareOffline(scope)
        val retainedIds = buffers.ids(scope).toSet()
        val ids = ((if (offline) dao.offlineDraftIds(scope.key, now() - OfflineAccount.WINDOW) else dao.editDraftIds(scope.key)) + retainedIds).distinct().sorted().take(100)
        val result = ids.mapNotNull { id ->
            val value = if (offline) try { dao.offlineDraft(scope, id, now()) } catch (failure: IllegalStateException) { null }
                else dao.draft(scope.key, id)?.draft()?.takeIf { it.dirty || id in retainedIds }
            value?.let { AccountEditSummary(id, it.status != "ready" || it.pauseReason != null || id in retainedIds, offline) }
        }
        if (offline) offlineIdentity(session) else identity(session)
        return result // IDs/status only; titles and bodies require opening with a fresh access check.
    }
    override suspend fun synchronize(session: OnlineSession, id: String): AccountDraftSync {
        MobileProtocol.uuid(id)
        val current = identity(session)
        val scope = AccountScope.from(current)
        val db = database()
        val initial = checkNotNull(db.work().draft(scope.key, id)).draft()
        if (buffers.read(scope, id) != null) return AccountDraftSync(UploadRun("buffer"), drafts(session), initial.dirty, true)
        if (initial.text.title.isBlank() && initial.text.markdown.isBlank())
            return AccountDraftSync(UploadRun("empty"), drafts(session), initial.dirty, false)
        db.work().replaceRejectedEmptyCreate(scope, id) // Also recover a persisted definitive rejection after restart.
        val uploader = AccountUploader(RoomAccountWorkStore(db), client)
        var committed = 0
        var paused = 0
        var result = UploadRun("idle")
        // A new create can retain an earlier frozen payload. Settle that receipt,
        // then send the newer saved revision. Never drain other drafts or loop indefinitely.
        for (attempt in 0 until 2) {
            result = uploader.synchronize(scope, limit = 1, noteId = id)
            committed += result.committed; paused += result.paused
            if (result.state == "complete" && result.paused == 1) {
                identity(session)
                if (db.work().replaceRejectedEmptyCreate(scope, id)) { paused--; continue }
            }
            if (result.state != "complete" || result.committed == 0 || result.paused != 0) break
        }
        val selected = checkNotNull(db.work().draft(scope.key, id)).draft()
        return AccountDraftSync(result.copy(committed = committed, paused = paused), drafts(session),
            selected.dirty, selected.status != "ready" || selected.pauseReason != null)
    }
    companion object {
        private val WRITES = Mutex()
        internal suspend fun <T> snapshotWithBuffers(action: suspend () -> T): T = WRITES.withLock { action() }
    }
}
