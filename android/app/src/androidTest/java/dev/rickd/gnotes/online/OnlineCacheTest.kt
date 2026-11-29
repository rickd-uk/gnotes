package dev.rickd.gnotes.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnlineCacheTest {
    @Test fun cacheIsEncryptedScopedAndReplacementRollsBackOnDuplicates() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-online-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = OnlineDatabase.open(context, key, name)
        try {
            val store = RoomOnlineStore(database)
            val session = OnlineFixtures.session
            store.replace(session, listOf(OnlineFixtures.note))
            assertEquals(listOf(OnlineFixtures.note), store.observe(session).first())
            assertTrue(store.observe(session.copy(accountId = UUID.randomUUID().toString())).first().isEmpty())
            assertTrue(store.observe(session.copy(epoch = UUID.randomUUID().toString())).first().isEmpty())
            val bytes = context.getDatabasePath(name).readBytes()
            assertFalse(bytes.take(16).toByteArray().contentEquals("SQLite format 3\u0000".toByteArray()))
            assertFalse(String(bytes, Charsets.ISO_8859_1).contains("Synthetic body"))
            assertTrue(runCatching { store.replace(session, listOf(OnlineFixtures.note, OnlineFixtures.note)) }.isFailure)
            assertEquals(listOf(OnlineFixtures.note), store.observe(session).first())
            val hidden = OnlineFixtures.note.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
            store.replace(session, listOf(hidden))
            assertNull(store.observe(session).first().single().markdown)
            assertTrue(runCatching { store.replace(session, listOf(hidden.copy(markdown = "Must not cache"))) }.isFailure)
            store.clear()
            assertTrue(store.observe(session).first().isEmpty())
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
}
