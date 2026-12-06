package dev.rickd.gnotes.sync

import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.*
import kotlinx.coroutines.CompletableDeferred

/** Synthetic lifecycle fixture shared by JVM and native screen checks. */
class WorkAccessFixture : AccountWorkAccess {
    var partitions = listOf(AccountPartitionSummary(AccountScope.from(OnlineFixtures.session), WorkSummary(2, 1, 1, 0, 0, false)))
    var inspectFailure: Exception? = null
    var recoveryFailure: Exception? = null
    var blocked: CompletableDeferred<Unit>? = null
    var inspections = 0
    var pauses = 0
    var authentications = 0
    var observedNotes = emptyList<OnlineNote>()
    var observationFailure: Exception? = null
    override suspend fun observed(expected: OnlineSession, notes: List<OnlineNote>, complete: Boolean) {
        observationFailure?.let { throw it }; observedNotes = notes
    }
    override suspend fun authenticated(expected: OnlineSession) { authentications++ }
    var reconciliations = 0
    var reconcileAfter = ""
    var reconcileResult = ReconciliationRun(2)
    var exports = 0
    var verifications = 0
    var retained = emptyList<RecoveryStageSummary>()
    var stagesSaved = 0
    var reviews = 0
    var copies = 0
    var portableBuffers = emptyList<EditorBuffer>()
    var bufferCopies = 0
    val stageId = "50000000-0000-4000-8000-000000000005"
    val reviewBundle get() = AccountRecoveryBundle(AccountScope.from(OnlineFixtures.session), "quarantined",
        listOf(AccountDraft(OnlineFixtures.NOTE_ID, 1, 0, DraftText("Recovered synthetic draft", "Keep synthetic phone text", listOf("tag")),
            9, DraftText.from(OnlineFixtures.note))), emptyList(), UploadControl(), portableBuffers)
    var requireProof = false
    var proofSubmissions = 0
    var lastProof: LocalRecoveryProof? = null
    private fun authorize(action: String, authorization: LocalRecoveryAuthorization?) {
        if (!requireProof) return
        val check = LocalRecoveryCheck(AccountScope.from(OnlineFixtures.session), action, "a".repeat(64), listOf(OnlineFixtures.NOTE_ID))
        if (authorization == null) throw LocalRecoveryProofRequired(check)
        check(authorization.check.sameRequest(check))
        check(String(authorization.proof.password) == "Synthetic account password")
        check(String(authorization.proof.mfaCode) == "123456" && String(authorization.proof.privacyCode) == "1234")
        proofSubmissions++; lastProof = authorization.proof
    }
    override suspend fun stages(expected: OnlineSession) = retained
    override suspend fun stage(expected: OnlineSession, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): String {
        blocked?.await(); recoveryFailure?.let { throw it }; authorize("retain", authorization); stagesSaved++
        retained = listOf(RecoveryStageSummary(stageId, expected.accountId, expected.epoch, 1700000000000, 1, 0))
        return stageId
    }
    override suspend fun review(expected: OnlineSession, stageId: String, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): RecoveryStageReview {
        blocked?.await(); recoveryFailure?.let { throw it }; authorize("review", authorization); reviews++
        return RecoveryStageReview(stageId, reviewBundle)
    }
    override suspend fun copyToNotebook(expected: OnlineSession, stageId: String, noteId: String, generation: Long, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): String {
        blocked?.await(); recoveryFailure?.let { throw it }; authorize("copy", authorization); copies++
        check(noteId == OnlineFixtures.NOTE_ID && generation == 1L)
        return "60000000-0000-4000-8000-000000000006"
    }
    override suspend fun copyBufferToNotebook(expected: OnlineSession, stageId: String, noteId: String, token: String,
        generation: Long, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): String {
        blocked?.await(); recoveryFailure?.let { throw it }; authorize("copy", authorization)
        require(portableBuffers.any { it.token == token && it.noteId == noteId && it.generation == generation })
        bufferCopies++; return "60000000-0000-4000-8000-000000000006"
    }
    override suspend fun inspect(expected: OnlineSession): List<AccountPartitionSummary> {
        inspections++; inspectFailure?.let { throw it }; return partitions
    }
    override suspend fun reconcile(expected: OnlineSession, scope: AccountScope, after: String): ReconciliationRun {
        reconciliations++; reconcileAfter = after
        blocked?.await(); recoveryFailure?.let { throw it }
        return reconcileResult
    }
    var conflictIds = listOf(OnlineFixtures.NOTE_ID)
    var conflictResult = "resolved"
    var conflictResolutions = 0
    var conflictReads = 0
    override suspend fun conflicts(expected: OnlineSession, scope: AccountScope) = conflictIds
    override suspend fun reviewConflict(expected: OnlineSession, scope: AccountScope, noteId: String): ConflictReview {
        blocked?.await(); recoveryFailure?.let { throw it }; conflictReads++
        return ConflictReview(scope, noteId, 1, 10, DraftText.from(OnlineFixtures.note),
            DraftText("Phone title", "Unsynced phone text", listOf("phone")), DraftText("Website title", "Website text", listOf("web")))
    }
    override suspend fun resolveConflict(expected: OnlineSession, review: ConflictReview, choice: ConflictChoice, passphrase: CharArray): String {
        try {
            blocked?.await(); recoveryFailure?.let { throw it }; conflictResolutions++
            if (conflictResult == "resolved") conflictIds = emptyList()
            return conflictResult
        } finally { passphrase.fill('\u0000') }
    }
    override suspend fun pause(expected: OnlineSession) { pauses++ }
    override suspend fun export(scope: AccountScope, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization?) {
        blocked?.await(); recoveryFailure?.let { throw it }; authorize("export", authorization); exports++
    }
    override suspend fun verify(expected: OnlineSession, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): AccountArchiveSummary {
        blocked?.await(); recoveryFailure?.let { throw it }; authorize("review", authorization); verifications++
        return AccountArchiveSummary(2, 1, 1, true)
    }
}
