package dev.rickd.gnotes.sync

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.rickd.gnotes.data.NotebookDatabase
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.PreservingCipherFactory
import java.util.UUID
import kotlinx.serialization.json.*

@Entity(tableName = "account_partitions")
data class PartitionRow(@PrimaryKey val scope: String, val accountId: String, val epoch: String, val state: String)
@Entity(tableName = "account_drafts", primaryKeys = ["scope", "noteId"])
data class DraftRow(val scope: String, val noteId: String, val encoded: String) {
    fun draft() = AccountDraft.parse(encoded)
    override fun toString() = "DraftRow(redacted)"
}
@Entity(tableName = "account_operations", primaryKeys = ["scope", "operationId"],
    indices = [Index(value = ["scope", "noteId"], unique = true)])
data class OperationRow(val scope: String, val operationId: String, val noteId: String,
    val generation: Long, val baseVersion: Long?, val encodedText: String) {
    fun operation(account: AccountScope): UploadOperation {
        require(scope == account.key)
        return UploadOperation(account, operationId, noteId, generation, baseVersion,
            DraftText.parse(Json.parseToJsonElement(encodedText).jsonObject))
    }
    override fun toString() = "OperationRow(redacted)"
}

@Entity(tableName = "account_upload_control")
data class UploadControlRow(@PrimaryKey val scope: String, val reason: String?, val retryAt: Long, val failures: Int)

@Dao
abstract class AccountWorkDao {
    @Query("SELECT * FROM account_partitions WHERE scope = :scope")
    abstract suspend fun partition(scope: String): PartitionRow?
    @Query("SELECT * FROM account_partitions WHERE accountId = :account ORDER BY epoch")
    abstract suspend fun partitions(account: String): List<PartitionRow>
    @Transaction
    open suspend fun pauseAccount(account: String) {
        for (partition in partitions(account)) uploadControl(UploadControlRow(partition.scope, "sign_in", 0, 0))
    }
    @Query("SELECT * FROM account_drafts WHERE scope = :scope AND noteId = :id")
    abstract suspend fun draft(scope: String, id: String): DraftRow?
    @Query("SELECT * FROM account_operations WHERE scope = :scope AND noteId = :id")
    abstract suspend fun operation(scope: String, id: String): OperationRow?
    @Query("SELECT * FROM account_operations WHERE scope = :scope AND operationId = :id")
    protected abstract suspend fun byOperation(scope: String, id: String): OperationRow?
    @Query("UPDATE account_partitions SET state = 'quarantined' WHERE accountId = :account AND epoch != :epoch")
    protected abstract suspend fun quarantine(account: String, epoch: String)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertPartition(row: PartitionRow)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun put(row: DraftRow)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(row: OperationRow)
    @Query("DELETE FROM account_operations WHERE scope = :scope AND operationId = :id")
    protected abstract suspend fun removeOperation(scope: String, id: String)

    @Query("SELECT * FROM account_upload_control WHERE scope = :scope")
    abstract suspend fun uploadControl(scope: String): UploadControlRow?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun uploadControl(row: UploadControlRow)
    @Query("SELECT noteId FROM account_operations WHERE scope = :scope ORDER BY operationId LIMIT 10001")
    abstract suspend fun pendingNoteIds(scope: String): List<String>
    @Query("SELECT noteId FROM account_drafts WHERE scope = :scope AND noteId > :after ORDER BY noteId LIMIT :limit")
    abstract suspend fun draftIds(scope: String, after: String, limit: Int): List<String>

    @Query("SELECT noteId FROM account_drafts WHERE scope = :scope AND json_extract(encoded, '$.generation') > json_extract(encoded, '$.ack') ORDER BY noteId LIMIT 100")
    abstract suspend fun editDraftIds(scope: String): List<String>

    @Query("SELECT noteId FROM account_drafts WHERE scope = :scope AND json_extract(encoded, '$.offline_verified') > :after ORDER BY noteId LIMIT 100")
    abstract suspend fun offlineDraftIds(scope: String, after: Long): List<String>

    @Transaction
    open suspend fun prepareOffline(scope: AccountScope) {
        if (partition(scope.key) == null) {
            check(partitions(scope.accountId).isEmpty()) { "A different dataset requires an online check" }
            insertPartition(PartitionRow(scope.key, scope.accountId, scope.epoch, "active"))
        }
        active(scope)
        check(uploadControl(scope.key)?.reason in setOf(null, "retry")) { "Account work requires sign-in or recovery" }
    }
    @Transaction
    open suspend fun offlineDraft(scope: AccountScope, id: String, now: Long): AccountDraft {
        prepareOffline(scope)
        val value = checkNotNull(draft(scope.key, id)).draft()
        check(value.status == "ready" && value.pauseReason == null && value.offlineVerifiedAt > 0 &&
            now >= value.offlineVerifiedAt && now - value.offlineVerifiedAt < OfflineAccount.WINDOW) { "Draft requires a fresh access check" }
        return value
    }
    @Transaction
    open suspend fun offlinePermission(scope: AccountScope, id: String, at: Long) {
        active(scope)
        val value = checkNotNull(draft(scope.key, id)).draft()
        if (at > 0) check(value.status == "ready" && value.pauseReason == null)
        keep(scope, value.copy(offlineVerifiedAt = at))
    }
    @Transaction
    open suspend fun observeAccountPage(scope: AccountScope, notes: List<OnlineNote>, complete: Boolean, now: Long) {
        if (partition(scope.key)?.state != "active") return
        if (complete) {
            val present = notes.map { it.id }.toSet()
            for (row in allDrafts(scope.key)) {
                val old = row.draft()
                if (old.noteId !in present && (old.baseVersion != null || old.remoteVersion != null))
                    offlinePermission(scope, old.noteId, 0)
            }
        }
        for (note in notes) {
            if (draft(scope.key, note.id) == null) continue
            observeRemote(scope, note, enqueueMissing = false)
            val value = checkNotNull(draft(scope.key, note.id)).draft()
            if (note.kind == "note" && !note.readOnly && note.state in setOf("active", "archived") &&
                value.status == "ready" && value.pauseReason == null && value.baseVersion == note.version)
                offlinePermission(scope, note.id, now)
        }
    }

    @Transaction
    open suspend fun saveEditor(scope: AccountScope, id: String, generation: Long, baseVersion: Long?, text: DraftText): AccountDraft {
        active(scope)
        val current = checkNotNull(draft(scope.key, id)).draft()
        check(current.baseVersion == baseVersion) { "Editor base changed; reopen after review" }
        return save(scope, id, generation, text)
    }
    @Transaction
    open suspend fun recoverEditorBuffer(buffer: EditorBuffer, now: Long): String {
        active(buffer.scope)
        val existing = draft(buffer.scope.key, buffer.token)?.draft()
        if (existing != null) {
            check(existing.recoveredBuffer == buffer.token) { "Recovery destination already exists" }
            return existing.noteId // An interrupted acknowledgment never replaces newer recovered edits.
        }
        create(buffer.scope, buffer.token, buffer.text,
            freeze = buffer.text.title.isNotBlank() || buffer.text.markdown.isNotBlank())
        val created = checkNotNull(draft(buffer.scope.key, buffer.token)).draft()
        keep(buffer.scope, created.copy(offlineVerifiedAt = now, recoveredBuffer = buffer.token))
        return buffer.token
    }

    @Query("SELECT noteId FROM account_drafts WHERE scope = :scope AND json_extract(encoded, '$.status') = 'conflict' AND json_extract(encoded, '$.pause_reason') = 'version_conflict' ORDER BY noteId LIMIT 100")
    abstract suspend fun conflictIds(scope: String): List<String>

    @Transaction
    open suspend fun conflictSnapshot(review: ConflictReview): AccountRecoveryBundle {
        active(review.scope)
        val row = checkNotNull(draft(review.scope.key, review.noteId)).draft()
        check(row.generation == review.generation && row.text == review.local && row.base == review.base &&
            row.status == "conflict" && row.pauseReason == "version_conflict")
        return AccountRecoveryBundle(review.scope, "active", listOf(row),
            listOfNotNull(operation(review.scope.key, review.noteId)?.operation(review.scope)),
            uploadControl(review.scope.key)?.let { UploadControl(it.reason, it.retryAt, it.failures) } ?: UploadControl())
    }

    @Query("SELECT * FROM account_drafts WHERE scope = :scope")
    abstract suspend fun allDrafts(scope: String): List<DraftRow>

    @Query("SELECT * FROM account_operations WHERE scope = :scope LIMIT 10001")
    protected abstract suspend fun allOperations(scope: String): List<OperationRow>

    @Query("SELECT * FROM account_drafts WHERE scope = :scope LIMIT 10001")
    protected abstract suspend fun recoveryDrafts(scope: String): List<DraftRow>
    @Query("SELECT COALESCE((SELECT SUM(length(CAST(encoded AS BLOB))) FROM account_drafts WHERE scope = :scope), 0) + COALESCE((SELECT SUM(length(CAST(encodedText AS BLOB))) FROM account_operations WHERE scope = :scope), 0)")
    protected abstract suspend fun recoveryTextBytes(scope: String): Long

    /** A consistent recovery snapshot, including quarantined work. Not an authorized preview. */
    @Transaction
    open suspend fun recoverySnapshot(scope: AccountScope): AccountRecoveryBundle {
        val partition = checkNotNull(partition(scope.key))
        require(partition.accountId == scope.accountId && partition.epoch == scope.epoch && partition.scope == scope.key)
        require(recoveryTextBytes(scope.key) <= dev.rickd.gnotes.security.RecoveryArchive.MAX_PAYLOAD_BYTES) {
            "Account work exceeds this recovery format's size limit"
        }
        val rows = recoveryDrafts(scope.key)
        require(rows.size <= 10000)
        return AccountRecoveryBundle(scope, partition.state, rows.map { row ->
            require(row.scope == scope.key)
            row.draft().also { require(it.noteId == row.noteId) }
        }, allOperations(scope.key).map { it.operation(scope) },
            uploadControl(scope.key)?.let { UploadControl(it.reason, it.retryAt, it.failures) } ?: UploadControl())
    }

    private suspend fun active(scope: AccountScope) {
        check(partition(scope.key)?.state == "active") { "Account partition requires reconciliation" }
    }
    private suspend fun enqueue(scope: AccountScope, draft: AccountDraft, operationId: String) {
        if (draft.dirty && draft.status == "ready" && operation(scope.key, draft.noteId) == null) {
            val op = draft.operation(scope, operationId)
            insert(OperationRow(scope.key, op.operationId, op.noteId, op.generation, op.baseVersion, op.text.json().toString()))
        }
    }
    private suspend fun keep(scope: AccountScope, value: AccountDraft) = put(DraftRow(scope.key, value.noteId, value.json()))

    /** Call only with freshly verified server identity. Old epochs never auto-reactivate. */
    @Transaction
    open suspend fun activate(scope: AccountScope) {
        check(partition(scope.key)?.state != "quarantined") { "Old dataset requires explicit recovery" }
        quarantine(scope.accountId, scope.epoch)
        if (partition(scope.key) == null) insertPartition(PartitionRow(scope.key, scope.accountId, scope.epoch, "active"))
    }
    @Transaction
    open suspend fun beginEdit(scope: AccountScope, note: OnlineNote): AccountDraft {
        active(scope)
        val text = DraftText.from(note)
        val existing = draft(scope.key, note.id)?.draft()
        if (existing != null) {
            check(existing.status == "ready" && note.version == existing.baseVersion) { "Draft requires reconciliation" }
            return existing
        }
        return AccountDraft(note.id, 0, 0, text, note.version, text).also { keep(scope, it) }
    }
    @Transaction
    open suspend fun create(scope: AccountScope, noteId: String, text: DraftText,
        operationId: String = UUID.randomUUID().toString(), freeze: Boolean = true): AccountDraft {
        active(scope)
        check(draft(scope.key, noteId) == null)
        return AccountDraft(noteId, 1, 0, text, null, null).also { keep(scope, it); if (freeze) enqueue(scope, it, operationId) }
    }
    @Transaction
    open suspend fun save(scope: AccountScope, noteId: String, expectedGeneration: Long, text: DraftText,
        operationId: String = UUID.randomUUID().toString()): AccountDraft {
        active(scope)
        val next = checkNotNull(draft(scope.key, noteId)).draft().edit(expectedGeneration, text)
        keep(scope, next)
        if (next.text.title.isNotBlank() || next.text.markdown.isNotBlank()) enqueue(scope, next, operationId)
        return next
    }
    /** Only a definitive server rejection can retire a legacy empty-create request. */
    @Transaction
    open suspend fun replaceRejectedEmptyCreate(scope: AccountScope, id: String): Boolean {
        active(scope)
        val draft = draft(scope.key, id)?.draft() ?: return false
        val frozen = operation(scope.key, id)?.operation(scope) ?: return false
        if (draft.pauseReason != "invalid_request" || draft.baseVersion != null || draft.remoteVersion != null ||
            frozen.baseVersion != null || frozen.text.title.isNotBlank() || frozen.text.markdown.isNotBlank() ||
            frozen.text.tags.isNotEmpty() || draft.generation <= frozen.generation ||
            (draft.text.title.isBlank() && draft.text.markdown.isBlank())) return false
        removeOperation(scope.key, frozen.operationId)
        val next = draft.copy(status = "ready", pauseReason = null)
        keep(scope, next)
        enqueue(scope, next, UUID.randomUUID().toString())
        return true
    }
    @Transaction
    open suspend fun acknowledge(scope: AccountScope, receipt: UploadReceipt,
        nextOperationId: String = UUID.randomUUID().toString()) {
        active(scope)
        val row = byOperation(scope.key, receipt.operationId) ?: return // Already durably acknowledged.
        val old = checkNotNull(draft(scope.key, row.noteId)).draft()
        val next = old.acknowledge(row.operation(scope), receipt)
        keep(scope, next)
        removeOperation(scope.key, receipt.operationId)
        enqueue(scope, next, nextOperationId)
    }
    @Transaction
    open suspend fun observeRemote(scope: AccountScope, note: OnlineNote, enqueueMissing: Boolean = true) {
        active(scope)
        val old = draft(scope.key, note.id)?.draft() ?: return
        var next = old.observe(note)
        if (next.dirty && next.status == "conflict" && next.pauseReason == null && operation(scope.key, note.id) == null) {
            next = next.copy(pauseReason = "version_conflict") // No uncertain operation remains after durable acknowledgment.
        }
        keep(scope, next)
        if (enqueueMissing) enqueue(scope, next, UUID.randomUUID().toString())
    }
    @Transaction
    open suspend fun pending(scope: AccountScope, noteId: String): UploadOperation? {
        active(scope)
        if (draft(scope.key, noteId)?.draft()?.status != "ready") return null
        return operation(scope.key, noteId)?.operation(scope)
    }
    @Transaction
    open suspend fun hold(scope: AccountScope, id: String, reason: String) {
        active(scope)
        val old = draft(scope.key, id)?.draft() ?: return
        val state = when {
            old.status in setOf("restricted", "unavailable") -> old.status
            reason == "note_locked" -> "restricted"
            reason == "note_unavailable" -> "unavailable"
            reason == "version_conflict" -> "conflict"
            else -> "blocked"
        }
        keep(scope, old.copy(status = state, pauseReason = reason))
    }
    @Transaction
    open suspend fun resolve(scope: AccountScope, id: String, generation: Long, remote: OnlineNote,
        choice: ConflictChoice, operationId: String = UUID.randomUUID().toString()) {
        active(scope)
        require(remote.id == id)
        val fresh = DraftText.from(remote)
        val old = checkNotNull(draft(scope.key, id)).draft()
        check(old.generation == generation && generation < Long.MAX_VALUE && old.status == "conflict" && old.pauseReason == "version_conflict")
        check(remote.version >= maxOf(old.baseVersion ?: 0, old.remoteVersion ?: 0))
        val next = if (choice == ConflictChoice.USE_LOCAL) {
            old.copy(generation = generation + 1, base = fresh, baseVersion = remote.version,
                remoteVersion = remote.version, remote = fresh, status = "ready", pauseReason = null)
        } else old.copy(generation = generation + 1, acknowledgedGeneration = generation + 1,
            text = fresh, base = fresh, baseVersion = remote.version, remoteVersion = remote.version,
            remote = fresh, status = "ready", pauseReason = null)
        operation(scope.key, id)?.let { removeOperation(scope.key, it.operationId) }
        keep(scope, next)
        enqueue(scope, next, operationId)
    }

}

/** Separate durable work store. Never run disposable reader-cache cleanup against this database. */
@Database(entities = [PartitionRow::class, DraftRow::class, OperationRow::class, UploadControlRow::class, RecoveryStageRow::class, RecoveryStageChunk::class], version = 3, exportSchema = true)
abstract class AccountWorkDatabase : RoomDatabase() {
    abstract fun work(): AccountWorkDao
    abstract fun recoveryStages(): RecoveryStageDao
    companion object {
        const val NAME = "account-work.db"
        fun open(context: Context, secret: ByteArray, name: String = NAME): AccountWorkDatabase {
            System.loadLibrary("sqlcipher")
            net.zetetic.database.sqlcipher.SQLiteGlobal.setWALConnectionPoolSize(1)
            return Room.databaseBuilder(context, AccountWorkDatabase::class.java, name)
                .openHelperFactory(PreservingCipherFactory(secret)).setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(NotebookDatabase.durabilityCallback())
                .addMigrations(object : Migration(1, 2) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS account_upload_control (scope TEXT NOT NULL, reason TEXT, retryAt INTEGER NOT NULL, failures INTEGER NOT NULL, PRIMARY KEY(scope))")
                    }
                }, object : Migration(2, 3) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS recovery_stages (id TEXT NOT NULL, accountId TEXT NOT NULL, epoch TEXT NOT NULL, digest TEXT NOT NULL, createdAt INTEGER NOT NULL, drafts INTEGER NOT NULL, pending INTEGER NOT NULL, archiveBytes INTEGER NOT NULL, PRIMARY KEY(id))")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_recovery_stages_accountId_digest ON recovery_stages(accountId,digest)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS recovery_stage_chunks (stageId TEXT NOT NULL, piece INTEGER NOT NULL, bytes BLOB NOT NULL, PRIMARY KEY(stageId,piece))")
                    }
                }).build()
        }
    }
}

class RoomAccountWorkStore(private val database: AccountWorkDatabase) : AccountWorkStore {
    private val dao get() = database.work()
    override suspend fun partitionState(scope: AccountScope) = dao.partition(scope.key)?.state
    override suspend fun activate(scope: AccountScope) = dao.activate(scope)
    override suspend fun control(scope: AccountScope) = dao.uploadControl(scope.key)?.let { UploadControl(it.reason, it.retryAt, it.failures) } ?: UploadControl()
    override suspend fun control(scope: AccountScope, value: UploadControl) = dao.uploadControl(UploadControlRow(scope.key, value.reason, value.retryAt, value.failures))
    override suspend fun pendingIds(scope: AccountScope): List<String> {
        val ids = dao.pendingNoteIds(scope.key).also { require(it.size <= 10000) }
        val eligible = dao.allDrafts(scope.key).map { it.draft() }
            .filter { it.pauseReason == null && it.status in setOf("ready", "conflict") }.map { it.noteId }.toSet()
        return ids.filter { it in eligible }
    }
    override suspend fun pending(scope: AccountScope, id: String): UploadOperation? {
        check(partitionState(scope) == "active")
        val draft = dao.draft(scope.key, id)?.draft() ?: return null
        // A conflict learned from a read can hide a lost receipt. Settle only its identical frozen request.
        if (draft.pauseReason != null || draft.status !in setOf("ready", "conflict")) return null
        return dao.operation(scope.key, id)?.operation(scope)
    }
    override suspend fun acknowledge(scope: AccountScope, receipt: UploadReceipt) = dao.acknowledge(scope, receipt)
    override suspend fun hold(scope: AccountScope, noteId: String, reason: String) = dao.hold(scope, noteId, reason)
    override suspend fun draftIds(scope: AccountScope, after: String, limit: Int) = dao.draftIds(scope.key, after, limit)
    override suspend fun reconcileRemote(scope: AccountScope, note: OnlineNote) = dao.observeRemote(scope, note, enqueueMissing = false)
    override suspend fun observe(scope: AccountScope, note: OnlineNote) = dao.observeRemote(scope, note)
    override suspend fun draft(scope: AccountScope, id: String) = dao.draft(scope.key, id)?.draft()
    override suspend fun resolve(scope: AccountScope, id: String, generation: Long, remote: OnlineNote, choice: ConflictChoice) = dao.resolve(scope, id, generation, remote, choice)
    override suspend fun summary(scope: AccountScope): WorkSummary {
        val drafts = dao.allDrafts(scope.key).map { it.draft() }
        return WorkSummary(drafts.size, drafts.count { it.dirty }, dao.pendingNoteIds(scope.key).size,
            drafts.count { it.status != "ready" }, drafts.count { it.status == "restricted" }, partitionState(scope) == "quarantined")
    }
}

/** Does not open the work database during normal reader startup. */
class RoomAccountRecoverySource(private val database: AccountWorkDatabase) : AccountRecoverySource {
    override suspend fun snapshot(scope: AccountScope) = database.work().recoverySnapshot(scope)
}
