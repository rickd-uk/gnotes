package dev.rickd.gnotes.sync

import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.*
import java.io.ByteArrayInputStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AccountPartitionSummary(val scope: AccountScope, val work: WorkSummary)
data class AccountArchiveSummary(val drafts: Int, val pending: Int, val needsReview: Int, val olderDataset: Boolean, val editorBuffers: Int = 0)

/** Foreground account work. No method starts uploads; conflict decisions preserve recovery evidence. */
interface AccountWorkAccess {
    suspend fun observed(expected: OnlineSession, notes: List<OnlineNote>, complete: Boolean = false) {}
    suspend fun authenticated(expected: OnlineSession) {}
    suspend fun inspect(expected: OnlineSession): List<AccountPartitionSummary>
    suspend fun reconcile(expected: OnlineSession, scope: AccountScope, after: String = ""): ReconciliationRun
    suspend fun conflicts(expected: OnlineSession, scope: AccountScope): List<String>
    suspend fun reviewConflict(expected: OnlineSession, scope: AccountScope, noteId: String): ConflictReview?
    suspend fun resolveConflict(expected: OnlineSession, review: ConflictReview, choice: ConflictChoice, passphrase: CharArray): String
    suspend fun pause(expected: OnlineSession)
    suspend fun export(scope: AccountScope, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization? = null)
    suspend fun verify(expected: OnlineSession, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization? = null): AccountArchiveSummary
    suspend fun stages(expected: OnlineSession): List<RecoveryStageSummary> = emptyList()
    suspend fun stage(expected: OnlineSession, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization? = null): String = throw UnsupportedOperationException()
    suspend fun review(expected: OnlineSession, stageId: String, passphrase: CharArray, authorization: LocalRecoveryAuthorization? = null): RecoveryStageReview = throw UnsupportedOperationException()
    suspend fun copyToNotebook(expected: OnlineSession, stageId: String, noteId: String, generation: Long, passphrase: CharArray, authorization: LocalRecoveryAuthorization? = null): String = throw UnsupportedOperationException()
    suspend fun copyBufferToNotebook(expected: OnlineSession, stageId: String, noteId: String, token: String, generation: Long,
        passphrase: CharArray, authorization: LocalRecoveryAuthorization? = null): String = throw UnsupportedOperationException()
}

/** Opening existing work is lazy; an empty reader never creates an account-work database. */
class ExistingAccountWorkAccess(
    private val client: AccountUploadClient,
    private val createForRecovery: (suspend () -> AccountWorkDatabase)? = null,
    private val copyLocal: suspend (String, DraftText) -> String = { _, _ -> error("Local recovery copies are unavailable") },
    private val buffers: EditorBufferStore = NoEditorBuffers,
    private val openExisting: suspend () -> AccountWorkDatabase?,
) : AccountWorkAccess {
    private val gate = Mutex()
    private var database: AccountWorkDatabase? = null
    private suspend fun existing(): AccountWorkDatabase? = gate.withLock {
        database ?: openExisting()?.also { database = it }
    }
    private suspend fun forRecovery(): AccountWorkDatabase = gate.withLock {
        database ?: (openExisting() ?: checkNotNull(createForRecovery) { "Recovery storage is unavailable" }.invoke()).also { database = it }
    }
    fun editorAccess(): AccountEditorAccess = RoomAccountEditorAccess(client, buffers = buffers) { forRecovery() }
    override suspend fun observed(expected: OnlineSession, notes: List<OnlineNote>, complete: Boolean) {
        val db = existing() ?: return
        db.work().observeAccountPage(AccountScope.from(expected), notes, complete, System.currentTimeMillis())
    }
    override suspend fun authenticated(expected: OnlineSession) {
        val session = identity(expected)
        if (session.epoch != expected.epoch) return
        val db = existing() ?: return
        // Credential/MFA success only, never saved-session restoration or a sync tap.
        // Clears authentication holds without sending any operations or bypassing backoff.
        AccountUploader(RoomAccountWorkStore(db), client).resumeAfterSignIn(AccountScope.from(session))
    }
    private fun controller() = AccountRecoveryController(AccountRecoverySource { error("This action does not read live drafts") }, client)
    private suspend fun identity(expected: OnlineSession): OnlineSession {
        val session = client.session()
        if (session.accountId != expected.accountId) throw OnlineFailure("Sign in to the original account.", 403)
        require("read" in session.capabilities)
        return session
    }
    override suspend fun inspect(expected: OnlineSession): List<AccountPartitionSummary> {
        val session = identity(expected)
        val database = existing()
        if (database == null) {
            if (session.epoch != expected.epoch) throw OnlineFailure("Server dataset changed. Refresh your online notes.", 409, code = "epoch_mismatch")
            return emptyList()
        }
        val dao = database.work()
        val current = AccountScope.from(session)
        // Existing quarantined epochs cannot be silently reactivated.
        if (dao.partition(current.key)?.state != "quarantined") dao.activate(current)
        if (session.epoch != expected.epoch) throw OnlineFailure("Server dataset changed. Refresh your online notes.", 409, code = "epoch_mismatch")
        val store = RoomAccountWorkStore(database)
        return dao.partitions(session.accountId).map {
            val scope = AccountScope(it.accountId, it.epoch)
            require(it.scope == scope.key)
            AccountPartitionSummary(scope, store.summary(scope).copy(retainedBuffers = buffers.ids(scope).size))
        }.also {
            if (identity(session).epoch != session.epoch) throw OnlineFailure("Server dataset changed. Refresh your online notes.", 409, code = "epoch_mismatch")
        }
    }
    override suspend fun reconcile(expected: OnlineSession, scope: AccountScope, after: String): ReconciliationRun {
        val session = identity(expected)
        require(scope.accountId == expected.accountId)
        val database = existing()
        if (session.epoch != expected.epoch) {
            // Persist the same quarantine as lifecycle inspection, even before a note read.
            val current = AccountScope.from(session)
            if (database != null && database.work().partition(current.key)?.state != "quarantined") database.work().activate(current)
            throw OnlineFailure("Server dataset changed. Refresh your online notes.", 409, code = "epoch_mismatch")
        }
        if (AccountScope.from(session) != scope)
            throw OnlineFailure("Earlier dataset requires recovery.", 409, code = "epoch_mismatch")
        if (database == null) return ReconciliationRun(0)
        return AccountUploader(RoomAccountWorkStore(database), client).reconcile(scope, after)
    }
    private suspend fun conflictDatabase(expected: OnlineSession, scope: AccountScope): AccountWorkDatabase {
        val session = identity(expected)
        require(scope.accountId == expected.accountId)
        val database = checkNotNull(existing())
        if (session.epoch != expected.epoch) {
            val current = AccountScope.from(session)
            if (database.work().partition(current.key)?.state != "quarantined") database.work().activate(current)
            throw OnlineFailure("Server dataset changed. Review retained work.", 409, code = "epoch_mismatch")
        }
        require(AccountScope.from(session) == scope)
        check(database.work().partition(scope.key)?.state == "active")
        return database
    }
    override suspend fun conflicts(expected: OnlineSession, scope: AccountScope): List<String> {
        val database = conflictDatabase(expected, scope)
        val ids = database.work().conflictIds(scope.key)
        conflictDatabase(expected, scope)
        return ids
    }
    override suspend fun reviewConflict(expected: OnlineSession, scope: AccountScope, noteId: String): ConflictReview? {
        val database = conflictDatabase(expected, scope)
        return AccountUploader(RoomAccountWorkStore(database), client).reviewConflict(scope, noteId)
    }
    override suspend fun resolveConflict(expected: OnlineSession, review: ConflictReview, choice: ConflictChoice, passphrase: CharArray): String {
        try {
            require(passphrase.size >= 12)
            val database = conflictDatabase(expected, review.scope)
            return AccountUploader(RoomAccountWorkStore(database), client).resolveConflict(review, choice) {
                val bundle = database.work().conflictSnapshot(review)
                var bytes = ByteArray(0)
                val document = object : RecoveryDocument {
                    override fun read() = ByteArrayInputStream(bytes)
                    override fun write(archive: ByteArray) { bytes.fill(0); bytes = archive.copyOf() }
                }
                try {
                    AccountRecoveryController(AccountRecoverySource { bundle }, client).export(review.scope, document, passphrase)
                    conflictDatabase(expected, review.scope)
                    database.recoveryStages().retain(bundle, bytes, System.currentTimeMillis())
                } finally { bytes.fill(0) }
            }
        } finally { passphrase.fill('\u0000') }
    }
    override suspend fun pause(expected: OnlineSession) {
        // Called even when session verification is unavailable. Locally pause only the
        // previously verified account, retaining every partition and operation.
        val database = existing() ?: return
        database.work().pauseAccount(expected.accountId)
    }
    override suspend fun export(scope: AccountScope, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization?) {
        try {
            val database = checkNotNull(existing()) { "No account drafts on this phone" }
            val source = AccountRecoverySource { selected -> RoomAccountEditorAccess.snapshotWithBuffers {
                val snapshot = database.work().recoverySnapshot(selected)
                val retained = buffers.ids(selected).map { checkNotNull(buffers.read(selected, it)) }
                AccountRecoveryBundle(snapshot.scope, snapshot.partitionState, snapshot.drafts, snapshot.operations, snapshot.control, retained)
            } }
            AccountRecoveryController(source, client).export(scope, document, passphrase, authorization)
        } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }
    override suspend fun verify(expected: OnlineSession, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): AccountArchiveSummary {
        try {
            identity(expected)
            // Verifying an archive works on a fresh installation, without opening a work database.
            val bundle = AccountRecoveryController(AccountRecoverySource { error("Verification does not read live drafts") }, client)
                .openForAccount(expected.accountId, document, passphrase, authorization)
            val current = identity(expected)
            return AccountArchiveSummary(bundle.drafts.size, bundle.operations.size,
                bundle.drafts.count { it.status != "ready" }, bundle.scope.epoch != current.epoch, bundle.editorBuffers.size)
        } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }
    override suspend fun stages(expected: OnlineSession): List<RecoveryStageSummary> {
        val session = identity(expected)
        val rows = existing()?.recoveryStages()?.summaries(session.accountId) ?: emptyList()
        identity(expected)
        return rows
    }
    override suspend fun stage(expected: OnlineSession, document: RecoveryDocument, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): String {
        try {
            identity(expected)
            return controller().withOpenedArchive(expected.accountId, document, passphrase, action = "retain", authorization = authorization) { bundle, encrypted ->
                forRecovery().recoveryStages().retain(bundle, encrypted, System.currentTimeMillis())
            }
        } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }
    override suspend fun review(expected: OnlineSession, stageId: String, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): RecoveryStageReview {
        try {
            identity(expected)
            val row = checkNotNull(existing()?.recoveryStages()?.stage(expected.accountId, stageId))
            try {
                return controller().withOpenedArchive(expected.accountId, row.document(), passphrase, authorization = authorization) { bundle, _ ->
                    row.validate(bundle)
                    RecoveryStageReview(row.id, bundle)
                }
            } finally { row.archive.fill(0) }
        } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }
    override suspend fun copyToNotebook(expected: OnlineSession, stageId: String, noteId: String,
        generation: Long, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): String {
        try {
            identity(expected)
            val row = checkNotNull(existing()?.recoveryStages()?.stage(expected.accountId, stageId))
            try {
                return controller().withOpenedArchive(expected.accountId, row.document(), passphrase, action = "copy",
                    authorization = authorization, selectedNoteId = noteId, expectedGeneration = generation) { bundle, _ ->
                    row.validate(bundle)
                    val draft = bundle.drafts.single { it.noteId == noteId }
                    require(draft.generation == generation) { "Recovery review changed" }
                    // Source provenance is committed atomically with the local note. A lost
                    // acknowledgment/retry returns its prior ID and never replaces later edits.
                    copyLocal("account-recovery|${expected.accountId}|${row.id}|$noteId", draft.text)
                }
            } finally { row.archive.fill(0) }
        } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }
    override suspend fun copyBufferToNotebook(expected: OnlineSession, stageId: String, noteId: String, token: String,
        generation: Long, passphrase: CharArray, authorization: LocalRecoveryAuthorization?): String {
        try {
            identity(expected)
            val row = checkNotNull(existing()?.recoveryStages()?.stage(expected.accountId, stageId))
            try {
                return controller().withOpenedArchive(expected.accountId, row.document(), passphrase, action = "copy",
                    authorization = authorization, selectedNoteId = noteId, expectedGeneration = generation, selectedBuffer = token) { bundle, _ ->
                    row.validate(bundle)
                    val buffer = bundle.editorBuffers.single { it.noteId == noteId && it.token == token }
                    copyLocal("account-buffer-recovery|${expected.accountId}|${row.id}|$token", buffer.text)
                }
            } finally { row.archive.fill(0) }
        } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }

}
