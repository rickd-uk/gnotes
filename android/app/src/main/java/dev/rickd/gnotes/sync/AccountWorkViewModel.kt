package dev.rickd.gnotes.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.OnlineSession
import dev.rickd.gnotes.online.OnlineFailure
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class AccountRecoveryAction { EXPORT, VERIFY, STAGE, REVIEW, COPY }
data class AccountRecoveryPicker(val action: AccountRecoveryAction, val scope: AccountScope?)
class AccountRecoveryRequest(val action: AccountRecoveryAction, val scope: AccountScope?, val document: RecoveryDocument?,
    val stageId: String? = null, val noteId: String? = null, val noteGeneration: Long? = null, val proofCheck: LocalRecoveryCheck? = null) {
    fun requiringProof(check: LocalRecoveryCheck) = AccountRecoveryRequest(action, scope, document, stageId, noteId, noteGeneration, check)
}
data class AccountWorkState(
    val open: Boolean = false, val busy: Boolean = false, val username: String = "",
    val partitions: List<AccountPartitionSummary> = emptyList(), val message: String? = null,
    val stages: List<RecoveryStageSummary> = emptyList(), val review: RecoveryStageReview? = null,
    val reviewNoteId: String? = null,
    val picker: AccountRecoveryPicker? = null,
    val request: AccountRecoveryRequest? = null, val verified: AccountArchiveSummary? = null,
)

class AccountWorkViewModel(
    private val access: AccountWorkAccess, private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountWorkState())
    val state = mutableState.asStateFlow()
    private var expected: OnlineSession? = null
    private var job: Job? = null
    private var generation = 0
    private var foreground = true

    fun accountChanged(session: OnlineSession?) {
        val owner = expected ?: return
        if (session?.accountId != owner.accountId || session.epoch != owner.epoch) close()
    }
    fun show(session: OnlineSession) {
        close()
        expected = session
        mutableState.value = AccountWorkState(open = true, username = session.username)
        reload()
    }
    fun reload() {
        val session = expected ?: return
        if (!foreground || state.value.busy || !state.value.open || state.value.picker != null || state.value.request != null) return
        val token = generation
        mutableState.update { it.copy(busy = true, message = null, verified = null, review = null, reviewNoteId = null) }
        job = viewModelScope.launch {
            try {
                val (partitions, stages) = withContext(dispatcher) { access.inspect(session) to access.stages(session) }
                if (generation == token) mutableState.update { it.copy(partitions = partitions, stages = stages) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (generation == token) mutableState.update { it.copy(partitions = emptyList(), stages = emptyList(),
                    message = "Could not check account drafts. They are kept on this phone. Check your connection and sign-in, then retry.") }
            } finally { if (generation == token) mutableState.update { it.copy(busy = false) } }
        }
    }
    fun beginPicker(action: AccountRecoveryAction, scope: AccountScope? = null): Boolean {
        if (action in setOf(AccountRecoveryAction.REVIEW, AccountRecoveryAction.COPY)) return false
        if (!foreground || !state.value.open || state.value.busy || state.value.request != null || state.value.picker != null) return false
        if (action == AccountRecoveryAction.EXPORT && state.value.partitions.none { it.scope == scope }) return false
        mutableState.update { it.copy(picker = AccountRecoveryPicker(action, scope), verified = null) }
        return true
    }
    fun selectedDocument(document: RecoveryDocument?) {
        val picker = state.value.picker ?: return
        mutableState.update { it.copy(picker = null) }
        if (document == null) { reload(); return }
        request(picker.action, picker.scope, document)
    }
    fun request(action: AccountRecoveryAction, scope: AccountScope?, document: RecoveryDocument) {
        val session = expected ?: return
        if (action in setOf(AccountRecoveryAction.REVIEW, AccountRecoveryAction.COPY)) return
        if (!state.value.open || state.value.busy || state.value.request != null) return
        if (action == AccountRecoveryAction.EXPORT &&
            (scope?.accountId != session.accountId || state.value.partitions.none { it.scope == scope })) return
        mutableState.update { it.copy(request = AccountRecoveryRequest(action, scope, document), message = null, verified = null) }
    }
    fun requestReview(stageId: String) {
        if (!foreground || state.value.busy || !state.value.open || state.value.stages.none { it.id == stageId }) return
        mutableState.update { it.copy(request = AccountRecoveryRequest(AccountRecoveryAction.REVIEW, null, null, stageId),
            review = null, reviewNoteId = null, verified = null) }
    }
    fun selectRecoveryNote(noteId: String) {
        if (!state.value.busy && (noteId.isEmpty() || state.value.review?.bundle?.drafts?.any { it.noteId == noteId } == true))
            mutableState.update { it.copy(reviewNoteId = noteId) }
    }
    fun closeReview() { mutableState.update { it.copy(review = null, reviewNoteId = null) } }
    fun requestCopy() {
        if (!foreground || state.value.busy || state.value.request != null) return
        val review = state.value.review ?: return
        val draft = review.bundle.drafts.singleOrNull { it.noteId == state.value.reviewNoteId } ?: return
        mutableState.update { it.copy(request = AccountRecoveryRequest(AccountRecoveryAction.COPY, null, null,
            review.stageId, draft.noteId, draft.generation)) }
    }
    private data class Outcome(val message: String, val verified: AccountArchiveSummary? = null,
        val review: RecoveryStageReview? = null, val stages: List<RecoveryStageSummary>? = null)
    fun cancelRequest() { mutableState.update { it.copy(request = null) } }
    fun runRecovery(passphrase: CharArray, proof: LocalRecoveryProof? = null) {
        val request = state.value.request
        val session = expected
        if (!foreground || !state.value.open || state.value.busy || request == null || session == null || ((request.proofCheck == null) != (proof == null))) {
            passphrase.fill('\u0000'); proof?.clear(); return
        }
        val authorization = request.proofCheck?.let { LocalRecoveryAuthorization(it, checkNotNull(proof)) }
        val token = generation
        mutableState.update { it.copy(request = null, busy = true, message = null, verified = null, review = null, reviewNoteId = null) }
        // Enter try before the first suspension so immediate cancellation clears the owned secret.
        job = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val result = withContext(dispatcher) {
                    when (request.action) {
                        AccountRecoveryAction.EXPORT -> {
                            access.export(checkNotNull(request.scope), checkNotNull(request.document), passphrase, authorization)
                            Outcome("Account backup saved and verified.")
                        }
                        AccountRecoveryAction.VERIFY -> Outcome("Recovery file verified. Your notes have not been changed.",
                            verified = access.verify(session, checkNotNull(request.document), passphrase, authorization))
                        AccountRecoveryAction.STAGE -> {
                            access.stage(session, checkNotNull(request.document), passphrase, authorization)
                            Outcome("Recovery file retained on this phone. Keep its original file and passphrase too.", stages = access.stages(session))
                        }
                        AccountRecoveryAction.REVIEW -> Outcome("Choose a draft to review. The retained file and original account work are kept.",
                            review = access.review(session, checkNotNull(request.stageId), passphrase, authorization))
                        AccountRecoveryAction.COPY -> {
                            access.copyToNotebook(session, checkNotNull(request.stageId), checkNotNull(request.noteId),
                                checkNotNull(request.noteGeneration), passphrase, authorization)
                            Outcome("Local recovery copy saved. Find it in On device. The retained file and original account work are kept.")
                        }
                    }
                }
                if (generation == token && foreground) mutableState.update { it.copy(verified = result.verified,
                    review = result.review, reviewNoteId = null, stages = result.stages ?: it.stages, message = result.message) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (required: LocalRecoveryProofRequired) {
                if (generation == token && foreground) {
                    val action = when (request.action) {
                        AccountRecoveryAction.EXPORT -> "export"
                        AccountRecoveryAction.STAGE -> "retain"
                        AccountRecoveryAction.COPY -> "copy"
                        else -> "review"
                    }
                    val valid = required.check.scope.accountId == session.accountId && required.check.action == action
                    mutableState.update { it.copy(request = if (valid) request.requiringProof(required.check) else null,
                        message = if (valid) "Private or deleted drafts require fresh account verification."
                            else "The recovery request changed. Start a fresh action; your originals are kept.") }
                }
            }
            catch (failure: Exception) {
                val retryProof = authorization != null && failure is OnlineFailure &&
                    failure.code in setOf("recovery_proof_invalid", "mfa_proof_required", "csrf_invalid")
                if (generation == token) mutableState.update { it.copy(request = if (retryProof) request.requiringProof(authorization!!.check) else null, message =
                    if (retryProof) "Verification failed. Check your account password and privacy code, and use a fresh authenticator or unused recovery code. Enter the details again to retry."
                    else if (authorization != null && failure !is LocalRecoveryContextChanged && failure !is LocalRecoveryBatchTooLarge && failure !is RecoveryStorageLimit)
                        "Recovery could not finish. A verification code may have been consumed; use a fresh code on retry. Your originals are kept."
                    else if (failure is LocalRecoveryContextChanged) "The file, drafts or server access changed. Start a fresh recovery action; your originals are kept."
                    else if (failure is LocalRecoveryBatchTooLarge) "More than 100 restricted notes need verification. Use a smaller recovery file or unlock access on the website."
                    else if (failure is OnlineFailure && failure.code == "endpoint_unavailable") "This server needs an update for private or deleted-draft recovery. Your files and drafts are kept."
                    else if (failure is RecoveryStorageLimit) "Recovery storage is full (20 files or 64 MiB). Keep the original file safely; existing retained files have been kept."
                    else "Recovery action could not finish. Check the passphrase, file access, connection and note privacy on the website. Drafts are kept; a new output file may be incomplete.") }
            } finally {
                passphrase.fill('\u0000'); proof?.clear()
                if (generation == token) mutableState.update { it.copy(busy = false) }
            }
        }
    }
    fun setVisible(visible: Boolean) {
        foreground = visible
        if (!visible) {
            generation++; job?.cancel(); job = null
            mutableState.update { it.copy(busy = false, request = null, verified = null, review = null, reviewNoteId = null,
                message = if (it.busy) "Recovery interrupted. Drafts are kept; check any new output file before using it." else null) }
        } else if (state.value.open) reload()
    }
    fun close() {
        generation++; job?.cancel(); job = null; expected = null
        mutableState.value = AccountWorkState()
    }
}
