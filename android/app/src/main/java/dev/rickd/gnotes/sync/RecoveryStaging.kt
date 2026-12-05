package dev.rickd.gnotes.sync

import androidx.room.*
import dev.rickd.gnotes.online.MobileProtocol
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.UUID

class RecoveryStorageLimit : Exception("Recovery storage limit reached")

@Entity(tableName = "recovery_stages", indices = [Index(value = ["accountId", "digest"], unique = true)])
data class RecoveryStageRow(
    @PrimaryKey val id: String, val accountId: String, val epoch: String, val digest: String,
    val createdAt: Long, val drafts: Int, val pending: Int, val archiveBytes: Int,
)
@Entity(tableName = "recovery_stage_chunks", primaryKeys = ["stageId", "piece"])
data class RecoveryStageChunk(val stageId: String, val piece: Int, val bytes: ByteArray) {
    override fun toString() = "RecoveryStageChunk(redacted)"
}

data class RecoveryStageSummary(val id: String, val accountId: String, val epoch: String,
    val createdAt: Long, val drafts: Int, val pending: Int)
class RecoveryStageReview(val stageId: String, val bundle: AccountRecoveryBundle) {
    override fun toString() = "RecoveryStageReview(redacted)"
}
class StoredRecoveryArchive(val metadata: RecoveryStageRow, val archive: ByteArray) {
    val id get() = metadata.id
    override fun toString() = "StoredRecoveryArchive(redacted)"
}

/** Lower-level encrypted store; retain is invoked only inside authorized archive consumption. */
@Dao
abstract class RecoveryStageDao {
    @Query("SELECT id, accountId, epoch, createdAt, drafts, pending FROM recovery_stages WHERE accountId = :account ORDER BY createdAt DESC, id")
    abstract suspend fun summaries(account: String): List<RecoveryStageSummary>
    @Query("SELECT * FROM recovery_stages WHERE accountId = :account AND id = :id")
    protected abstract suspend fun metadata(account: String, id: String): RecoveryStageRow?
    @Query("SELECT * FROM recovery_stage_chunks WHERE stageId = :id AND length(bytes) <= 65536 ORDER BY piece LIMIT 258")
    protected abstract suspend fun chunks(id: String): List<RecoveryStageChunk>
    @Query("SELECT id FROM recovery_stages WHERE accountId = :account AND digest = :digest")
    protected abstract suspend fun matching(account: String, digest: String): String?
    @Query("SELECT COUNT(*) FROM recovery_stages")
    protected abstract suspend fun count(): Int
    @Query("SELECT COALESCE(SUM(archiveBytes),0) FROM recovery_stages")
    protected abstract suspend fun bytes(): Long
    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(row: RecoveryStageRow)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(chunk: RecoveryStageChunk)

    /** Small rows avoid Android CursorWindow's per-row limit for multi-megabyte backups. */
    @Transaction
    open suspend fun stage(account: String, id: String): StoredRecoveryArchive? {
        val row = metadata(account, id) ?: return null
        require(row.archiveBytes in 1..MAX_ARCHIVE)
        val parts = chunks(id)
        val archive = ByteArray(row.archiveBytes)
        try {
            require(parts.size == (row.archiveBytes + CHUNK - 1) / CHUNK)
            var offset = 0
            parts.forEachIndexed { index, part ->
                require(part.stageId == id && part.piece == index && part.bytes.size == minOf(CHUNK, archive.size - offset))
                part.bytes.copyInto(archive, offset); offset += part.bytes.size
            }
            return StoredRecoveryArchive(row, archive)
        } catch (failure: Throwable) { archive.fill(0); throw failure }
        finally { parts.forEach { it.bytes.fill(0) } }
    }
    @Transaction
    open suspend fun retain(bundle: AccountRecoveryBundle, archive: ByteArray, createdAt: Long): String {
        bundle.validate()
        require(createdAt >= 0 && archive.size in 1..MAX_ARCHIVE)
        val digest = digest(archive)
        matching(bundle.scope.accountId, digest)?.let { return it }
        if (count() >= 20 || bytes() + archive.size > 64L * 1024 * 1024) throw RecoveryStorageLimit()
        val id = UUID.randomUUID().toString()
        insert(RecoveryStageRow(id, bundle.scope.accountId, bundle.scope.epoch, digest, createdAt,
            bundle.drafts.size, bundle.operations.size, archive.size))
        var offset = 0; var piece = 0
        while (offset < archive.size) {
            val part = archive.copyOfRange(offset, minOf(offset + CHUNK, archive.size))
            try { insert(RecoveryStageChunk(id, piece++, part)); offset += part.size }
            finally { part.fill(0) }
        }
        return id
    }
    companion object {
        private const val CHUNK = 65536
        private const val MAX_ARCHIVE = 16 * 1024 * 1024 + 64
    }
}
private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
internal fun StoredRecoveryArchive.document() = object : dev.rickd.gnotes.data.RecoveryDocument {
    override fun read() = ByteArrayInputStream(archive)
    override fun write(archive: ByteArray) = error("Retained recovery files are immutable")
}
internal fun StoredRecoveryArchive.validate(bundle: AccountRecoveryBundle) {
    MobileProtocol.uuid(id)
    require(metadata.accountId == bundle.scope.accountId && metadata.epoch == bundle.scope.epoch)
    require(metadata.drafts == bundle.drafts.size && metadata.pending == bundle.operations.size)
    require(metadata.archiveBytes == archive.size && digest(archive) == metadata.digest)
}
