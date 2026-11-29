package dev.rickd.gnotes.data

import kotlinx.coroutines.flow.Flow

/** A device-only notebook. No account, remote revision, or sync status is implied. */
data class LocalNote(
    val id: String,
    val title: String,
    val markdown: String,
    val generation: Long,
    val updatedAt: Long,
)

interface NotesRepository {
    val notes: Flow<List<LocalNote>>
    suspend fun save(note: LocalNote)
    /** Inserts independent copies atomically. Must never replace existing notes. */
    suspend fun restoreCopies(notes: List<LocalNote>): Int
}
