package dev.rickd.gnotes.online

import android.content.Context
import androidx.room.*
import dev.rickd.gnotes.data.NotebookDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "online_notes", primaryKeys = ["scope", "id"])
data class OnlineEntity(
    val scope: String, val id: String, val version: Long, val kind: String, val state: String,
    val title: String?, val markdown: String?, val tags: String,
    val createdAt: String?, val archivedAt: String?, val deletedAt: String?,
    val pinned: Boolean, val favorited: Boolean, val color: String, val readOnly: Boolean,
) {
    fun note(): OnlineNote = OnlineNote(id, version, kind, state, title, markdown,
        kotlinx.serialization.json.Json.parseToJsonElement(tags).let { value ->
            (value as kotlinx.serialization.json.JsonArray).map { (it as kotlinx.serialization.json.JsonPrimitive).content }
        }, createdAt, archivedAt, deletedAt, pinned, favorited, color, readOnly)
}

@Dao
abstract class OnlineDao {
    @Query("SELECT * FROM online_notes WHERE scope = :scope ORDER BY pinned DESC, title COLLATE NOCASE, id")
    abstract fun observe(scope: String): Flow<List<OnlineEntity>>
    @Query("DELETE FROM online_notes")
    abstract suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(notes: List<OnlineEntity>)
    @Transaction
    open suspend fun replace(notes: List<OnlineEntity>) { clear(); insert(notes) }
}

@Database(entities = [OnlineEntity::class], version = 1, exportSchema = true)
abstract class OnlineDatabase : RoomDatabase() {
    abstract fun notes(): OnlineDao
    companion object {
        const val NAME = "online-cache.db"
        fun open(context: Context, secret: ByteArray, name: String = NAME): OnlineDatabase {
            System.loadLibrary("sqlcipher")
            net.zetetic.database.sqlcipher.SQLiteGlobal.setWALConnectionPoolSize(1)
            return Room.databaseBuilder(context, OnlineDatabase::class.java, name)
                .openHelperFactory(dev.rickd.gnotes.security.PreservingCipherFactory(secret))
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(NotebookDatabase.durabilityCallback())
                .build()
        }
    }
}

interface OnlineStore {
    suspend fun clear()
    suspend fun replace(session: OnlineSession, notes: List<OnlineNote>)
    fun observe(session: OnlineSession): Flow<List<OnlineNote>>
}

class RoomOnlineStore(private val database: OnlineDatabase) : OnlineStore {
    private fun scope(session: OnlineSession) = "$GNOTES_ORIGIN|${session.accountId}|${session.epoch}"
    override suspend fun clear() = database.notes().clear()
    override fun observe(session: OnlineSession) = database.notes().observe(scope(session)).map { it.map(OnlineEntity::note) }
    override suspend fun replace(session: OnlineSession, notes: List<OnlineNote>) {
        val scope = scope(session)
        require(notes.all { it.kind in setOf("note", "private") &&
            (it.kind != "private" || (it.markdown == null && it.tags.isEmpty())) })
        database.notes().replace(notes.map {
            OnlineEntity(scope, it.id, it.version, it.kind, it.state, it.title, it.markdown,
                kotlinx.serialization.json.JsonArray(it.tags.map { tag -> kotlinx.serialization.json.JsonPrimitive(tag) }).toString(),
                it.createdAt, it.archivedAt, it.deletedAt, it.pinned, it.favorited, it.color, it.readOnly)
        })
    }
}
