package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Persisted between runs, including process restart. */
data class UploadControl(val reason: String? = null, val retryAt: Long = 0, val failures: Int = 0)
data class WorkSummary(val drafts: Int, val dirty: Int, val queued: Int, val paused: Int, val restricted: Int, val quarantined: Boolean, val retainedBuffers: Int = 0)
data class ReconciliationRun(val checked: Int, val nextAfter: String? = null)
data class UploadRun(val state: String, val committed: Int = 0, val paused: Int = 0, val retryAt: Long? = null)
data class ConflictReview(val scope: AccountScope, val noteId: String, val generation: Long,
    val remoteVersion: Long, val base: DraftText?, val local: DraftText, val remote: DraftText) {
    override fun toString() = "ConflictReview(redacted)"
}
enum class ConflictChoice { USE_LOCAL, USE_REMOTE }

interface AccountWorkStore {
    suspend fun partitionState(scope: AccountScope): String?
    suspend fun activate(scope: AccountScope)
    suspend fun control(scope: AccountScope): UploadControl
    suspend fun control(scope: AccountScope, value: UploadControl)
    suspend fun draftIds(scope: AccountScope, after: String, limit: Int): List<String>
    suspend fun reconcileRemote(scope: AccountScope, note: OnlineNote)
    suspend fun pendingIds(scope: AccountScope): List<String>
    suspend fun pending(scope: AccountScope, id: String): UploadOperation?
    suspend fun acknowledge(scope: AccountScope, receipt: UploadReceipt)
    suspend fun hold(scope: AccountScope, noteId: String, reason: String)
    suspend fun observe(scope: AccountScope, note: OnlineNote)
    suspend fun draft(scope: AccountScope, id: String): AccountDraft?
    suspend fun resolve(scope: AccountScope, id: String, generation: Long, remote: OnlineNote, choice: ConflictChoice)
    suspend fun summary(scope: AccountScope): WorkSummary
}
interface AccountUploadClient {
    suspend fun offlineSession(): OnlineSession? = null
    suspend fun session(): OnlineSession
    suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt
    suspend fun read(session: OnlineSession, id: String): OnlineNote
    suspend fun authorizeLocalRecovery(session: OnlineSession, check: LocalRecoveryCheck, proof: LocalRecoveryProof) {
        proof.clear()
        throw OnlineFailure("Server recovery verification is unavailable.", 404, code = "endpoint_unavailable")
    }
}
class MobileUploadClient(private val api: MobileApi, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) : AccountUploadClient {
    override suspend fun offlineSession() = withContext(dispatcher) { api.offlineSession() }
    override suspend fun session() = withContext(dispatcher) { api.session() }
    override suspend fun submit(session: OnlineSession, operation: UploadOperation) = withContext(dispatcher) { api.submit(session, operation) }
    override suspend fun read(session: OnlineSession, id: String) = withContext(dispatcher) { api.readAccountNote(session, id) }
    override suspend fun authorizeLocalRecovery(session: OnlineSession, check: LocalRecoveryCheck, proof: LocalRecoveryProof) {
        try { withContext(dispatcher) { api.authorizeLocalRecovery(session, check, proof) } }
        finally { proof.clear() }
    }

}

/** Serialized foreground operations; uploads require an explicit user action. */
class AccountUploader(
    private val store: AccountWorkStore, private val client: AccountUploadClient,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val gate get() = PROCESS_GATE
    private suspend fun identity(scope: AccountScope): OnlineSession {
        val session = client.session()
        if (session.accountId != scope.accountId) throw OnlineFailure("Sign in to the original account.", 403, code = "access_denied")
        if (session.epoch != scope.epoch) {
            store.activate(AccountScope.from(session))
            throw OnlineFailure("The server dataset changed. Review retained work.", 409, code = "epoch_mismatch")
        }
        store.activate(scope)
        return session
    }

    /** Reads current access only. Never submits, replaces a frozen request or clears upload holds. */
    suspend fun reconcile(scope: AccountScope, after: String = "", limit: Int = 100): ReconciliationRun = gate.withLock {
        require(limit in 1..100)
        if (after.isNotEmpty()) MobileProtocol.uuid(after)
        check(store.partitionState(scope) != "quarantined") { "Earlier dataset requires recovery" }
        identity(scope)
        val ids = store.draftIds(scope, after, limit + 1)
        var checked = 0
        for (id in ids.take(limit)) {
            currentCoroutineContext().ensureActive()
            val session = identity(scope)
            if ("read" !in session.capabilities) throw OnlineFailure("Server reading is unavailable.", 403, code = "access_denied")
            val note = try { client.read(session, id) }
            catch (failure: OnlineFailure) {
                if (failure.code == "epoch_mismatch") {
                    // The epoch may change between the session read and the note response.
                    try { identity(scope) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
                }
                if (failure.status != 404 || failure.code != "note_unavailable") throw failure
                identity(scope)
                // An unsent/uncertain create has no server base; absence is expected, not deletion.
                if (store.draft(scope, id)?.baseVersion != null) store.hold(scope, id, "note_unavailable")
                checked++
                continue
            }
            require(note.id == id)
            identity(scope) // A session/account/epoch change during the read cannot publish into old work.
            store.reconcileRemote(scope, note)
            checked++
        }
        identity(scope)
        ReconciliationRun(checked, ids.take(limit).lastOrNull()?.takeIf { ids.size > limit })
    }

    suspend fun synchronize(scope: AccountScope, limit: Int = 50, noteId: String? = null): UploadRun = gate.withLock {
        require(limit in 1..100)
        noteId?.let { MobileProtocol.uuid(it) }
        var committed = 0
        var paused = 0
        try {
            if (store.partitionState(scope) == "quarantined") return@withLock UploadRun("recovery")
            val control = store.control(scope)
            if (control.reason == "retry" && now() < control.retryAt) return@withLock UploadRun("retry", retryAt = control.retryAt)
            if (control.reason != null && control.reason != "retry") return@withLock UploadRun(control.reason)
            var session = identity(scope)
            val ids = if (noteId == null) store.pendingIds(scope) else listOf(noteId)
            for (id in ids.take(limit)) {
                currentCoroutineContext().ensureActive()
                val operation = store.pending(scope, id) ?: continue
                if (operation.action !in session.capabilities) {
                    store.hold(scope, operation.noteId, "capability_unavailable"); paused++; continue
                }
                val receipt = try {
                    try { client.submit(session, operation) }
                    catch (failure: OnlineFailure) {
                        if (failure.status != 403 || failure.code != "csrf_invalid") throw failure
                        session = identity(scope)
                        client.submit(session, operation) // Same immutable request, at most one CSRF retry.
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: OnlineFailure) {
                    if (failure.code != null && NOTE_FAILURES[failure.code] == failure.status) {
                        store.hold(scope, operation.noteId, checkNotNull(failure.code))
                        paused++
                        // Recheck restrictions; never publish the preserved local body here.
                        if (failure.code in setOf("version_conflict", "note_locked", "note_unavailable")) {
                            try { store.observe(scope, client.read(session, id)) }
                            catch (readFailure: OnlineFailure) {
                                if (readFailure.status != 404) throw readFailure
                            }
                        }
                        continue
                    }
                    throw failure
                }
                // A failed/canceled disk acknowledgment keeps the original durable UUID for replay.
                try { store.acknowledge(scope, receipt) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { return@withLock UploadRun("storage", committed, paused) }
                committed++
                store.control(scope, UploadControl())
                // Receipts are historical metadata, not current visibility or a download cursor.
                try { store.observe(scope, client.read(session, id)) }
                catch (failure: OnlineFailure) {
                    if (failure.status != 404) throw failure
                    // Missing/unowned state must not expose a just-acknowledged body.
                    store.hold(scope, receipt.noteId, "note_unavailable")
                    paused++
                }
            }
            store.control(scope, UploadControl())
            UploadRun(if (committed == 0 && paused == 0) "idle" else "complete", committed, paused)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { fail(scope, failure, committed, paused) }
    }

    private suspend fun fail(scope: AccountScope, failure: Exception, committed: Int, paused: Int): UploadRun {
        if ((failure as? OnlineFailure)?.code == "epoch_mismatch") {
            // A mismatch can arrive between session preflight and POST; refresh and quarantine.
            try { identity(scope) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
            try { store.control(scope, UploadControl("recovery")) }
            catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
            return UploadRun("recovery", committed, paused)
        }
        val error = failure as? OnlineFailure
        val transient = failure is IOException || error?.status in setOf(408, 429) || (error != null && error.status >= 500)
        try {
            if (transient) {
                val attempts = (store.control(scope).failures + 1).coerceIn(1, 16)
                val delay = maxOf((5_000L shl (attempts - 1)).coerceAtMost(300_000), (error?.retryAfterSeconds ?: 0) * 1000)
                val retryAt = if (Long.MAX_VALUE - delay < now()) Long.MAX_VALUE else now() + delay
                store.control(scope, UploadControl("retry", retryAt, attempts))
                return UploadRun("retry", committed, paused, retryAt)
            }
            val reason = when {
                error?.status == 401 -> "sign_in"
                error?.status == 403 -> "access_denied"
                error != null -> "protocol"
                failure is IllegalArgumentException -> "protocol"
                else -> "storage"
            }
            store.control(scope, UploadControl(reason))
            return UploadRun(reason, committed, paused)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { return UploadRun("storage", committed, paused) }
    }

    /** Call after intentional reauthentication. Never retries credentials. */
    suspend fun resumeAfterSignIn(scope: AccountScope): UploadRun = gate.withLock {
        try {
            if (store.partitionState(scope) == "quarantined") return@withLock UploadRun("recovery")
            identity(scope)
            val hold = store.control(scope)
            if (hold.reason in setOf("sign_in", "access_denied")) {
                store.control(scope, UploadControl())
                UploadRun("idle")
            } else if (hold.reason == "retry" && now() < hold.retryAt) UploadRun("retry", retryAt = hold.retryAt)
            else UploadRun(hold.reason?.takeUnless { it == "retry" } ?: "idle")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { fail(scope, failure, 0, 0) }
    }
    suspend fun pauseForSignOut(scope: AccountScope) = gate.withLock {
        // Preserve all work. A future UI must disclose/export pending edits before discard.
        store.control(scope, UploadControl("sign_in"))
    }
    suspend fun summary(scope: AccountScope): WorkSummary = gate.withLock {
        val session = client.session()
        if (session.accountId != scope.accountId) throw OnlineFailure("Sign in to the original account.", 403)
        if (session.epoch != scope.epoch) store.activate(AccountScope.from(session))
        store.summary(scope) // Counts only, including quarantined partitions; no note previews.
    }
    suspend fun reviewConflict(scope: AccountScope, id: String): ConflictReview? = gate.withLock {
        val session = identity(scope)
        val current = client.read(session, id)
        identity(scope)
        store.reconcileRemote(scope, current)
        if (!writable(current)) return@withLock null
        val draft = checkNotNull(store.draft(scope, id))
        check(draft.status == "conflict" && draft.pauseReason == "version_conflict") { "Original upload must be definitively rejected before resolution" }
        ConflictReview(scope, id, draft.generation, current.version, draft.base, draft.text, DraftText.from(current))
    }
    suspend fun resolveConflict(review: ConflictReview, choice: ConflictChoice,
        preserve: (suspend (AccountDraft) -> Unit)? = null): String = gate.withLock {
        suspend fun current(): OnlineNote {
            val session = identity(review.scope)
            val note = client.read(session, review.noteId)
            identity(review.scope)
            store.reconcileRemote(review.scope, note)
            return note
        }
        fun unchanged(draft: AccountDraft) = draft.status == "conflict" && draft.pauseReason == "version_conflict" &&
            draft.generation == review.generation && draft.text == review.local && draft.base == review.base
        val first = current()
        if (!writable(first)) return@withLock "restricted"
        if (first.version != review.remoteVersion || DraftText.from(first) != review.remote) return@withLock "review_changed"
        val draft = checkNotNull(store.draft(review.scope, review.noteId))
        check(unchanged(draft)) { "Conflict review changed" }
        preserve?.invoke(draft) // A failed/full archive store must leave the original decision untouched.
        currentCoroutineContext().ensureActive()
        // Encryption/storage can be slow; verify again before replacing local work.
        val latest = current()
        if (!writable(latest)) return@withLock "restricted"
        if (latest.version != review.remoteVersion || DraftText.from(latest) != review.remote ||
            !unchanged(checkNotNull(store.draft(review.scope, review.noteId)))) return@withLock "review_changed"
        store.resolve(review.scope, review.noteId, review.generation, latest, choice)
        "resolved"
    }
    companion object {
        private val PROCESS_GATE = Mutex()
        private val NOTE_FAILURES = mapOf("version_conflict" to 409, "note_locked" to 423, "note_unavailable" to 404,
            "operation_id_reused" to 409, "note_id_used" to 409, "invalid_request" to 400,
            "payload_too_large" to 413, "method_not_allowed" to 405, "endpoint_unavailable" to 404)
        private fun writable(note: OnlineNote) = note.kind == "note" && !note.readOnly && note.state in setOf("active", "archived")
    }
}
