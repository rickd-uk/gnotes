package dev.rickd.gnotes.online

import org.junit.Assert.*
import org.junit.Test

class OnlineOrderingTest {
    @Test fun latestCreationDateWinsOverAlphabeticalTitle() {
        val old = OnlineFixtures.note.copy(id = "old", title = "A Nov 8 note", createdAt = "2026-11-08T10:00:00Z", pinned = false)
        val latest = old.copy(id = "latest", title = "Z Latest note", createdAt = "2026-11-29T10:00:00Z")
        assertEquals(listOf(latest, old), orderedOnlineNotes(listOf(old, latest), "active"))
        assertEquals(listOf(old.copy(pinned = true), latest), orderedOnlineNotes(listOf(latest, old.copy(pinned = true)), "active"))
    }

    @Test fun archiveAndTrashUseTheirRespectiveDatesAndPrivateDatesAreNotInvented() {
        val earlier = OnlineFixtures.note.copy(id = "earlier", archivedAt = "2026-11-08T10:00:00Z", deletedAt = "2026-11-29T10:00:00Z")
        val later = earlier.copy(id = "later", archivedAt = "2026-11-29T10:00:00Z", deletedAt = "2026-11-08T10:00:00Z")
        assertEquals(listOf(later, earlier), orderedOnlineNotes(listOf(earlier, later), "archived"))
        assertEquals(listOf(earlier, later), orderedOnlineNotes(listOf(later, earlier), "trashed"))
        val hidden = later.copy(kind = "private", createdAt = null, title = null, markdown = null, pinned = false)
        assertEquals(listOf(earlier, hidden), orderedOnlineNotes(listOf(hidden, earlier), "active"))
    }

    @Test fun tombstoneAndPrivacyVersionsCannotRegressAcrossDuplicateEvents() {
        val deleted = OnlineFixtures.note.copy(version = 10, kind = "deleted")
        val records = mergeVersionedRecords(emptyMap(), listOf(deleted, OnlineFixtures.note))
        assertEquals(deleted, records[deleted.id])
        assertTrue(mergeOnlineRecords(emptyList(), listOf(deleted, OnlineFixtures.note)).isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            mergeOnlineRecords(listOf(OnlineFixtures.note), listOf(OnlineFixtures.note.copy(markdown = "Different text, same version")))
        }
    }
}
