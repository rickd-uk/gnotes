package dev.rickd.gnotes.data

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.rickd.gnotes.security.PreservingCipherFactory
import kotlinx.coroutines.flow.map
import net.zetetic.database.sqlcipher.SQLiteGlobal
import java.util.UUID

@Entity(tableName = "local_notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val markdown: String,
    val generation: Long,
    val updatedAt: Long,
) {
    fun toNote() = LocalNote(id, title, markdown, generation, updatedAt)
}

@Dao
abstract class NoteDao {
    @Query("SELECT * FROM local_notes ORDER BY updatedAt DESC, id ASC")
    abstract fun observe(): kotlinx.coroutines.flow.Flow<List<NoteEntity>>

    @Query("SELECT * FROM local_notes WHERE id = :id")
    abstract suspend fun find(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun put(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertRecovered(notes: List<NoteEntity>)

    @Transaction
    open suspend fun save(note: NoteEntity) {
        val previous = find(note.id)
        // An old writer must never replace a newer committed generation.
        check(previous == null || note.generation > previous.generation || note == previous) {
            "Stale local note generation"
        }
        put(note)
    }
}

@Database(entities = [NoteEntity::class], version = 1, exportSchema = true)
abstract class NotebookDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao

    companion object {
        const val NAME = "local-notebook.db"

        fun open(context: Context, secret: ByteArray, name: String = NAME): NotebookDatabase {
            System.loadLibrary("sqlcipher")
            // Keep one pooled connection per notebook in this local milestone. Connection
            // pragmas must apply to its writer, not accidentally to a spare read connection.
            SQLiteGlobal.setWALConnectionPoolSize(1)
            return Room.databaseBuilder(context, NotebookDatabase::class.java, name)
                .openHelperFactory(PreservingCipherFactory(secret))
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(durabilityCallback())
                // No destructive migration or plaintext fallback.
                .build()
        }

        fun durabilityCallback(): Callback = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                // SQLCipher Android defaults to NORMAL. Set the primary writer to FULL
                // after connection/WAL configuration and verify while pinned to it.
                db.execSQL("PRAGMA synchronous=FULL")
                db.beginTransaction()
                try {
                    db.query("PRAGMA synchronous").use {
                        check(it.moveToFirst() && it.getInt(0) == 2) { "Durable saves unavailable" }
                    }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
            }
        }
    }
}

class RoomNotesRepository(private val database: NotebookDatabase) : NotesRepository {
    override val notes = database.notes().observe().map { rows -> rows.map(NoteEntity::toNote) }

    override suspend fun save(note: LocalNote) {
        database.notes().save(NoteEntity(note.id, note.title, note.markdown, note.generation, note.updatedAt))
    }

    override suspend fun restoreCopies(notes: List<LocalNote>): Int {
        val copies = notes.map {
            NoteEntity(UUID.randomUUID().toString(), it.title, it.markdown, 0, it.updatedAt)
        }
        // Room's batch insert is a transaction; even an extremely unlikely ID collision
        // aborts the entire import rather than replacing a note or leaving half an import.
        database.notes().insertRecovered(copies)
        return copies.size
    }
}
