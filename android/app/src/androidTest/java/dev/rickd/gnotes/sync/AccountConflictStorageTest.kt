package dev.rickd.gnotes.sync

import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AccountConflictStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineFixtures.session
    private val scope = AccountScope.from(session)
    private val local = DraftText("Phone title", "Keep original phone Markdown", listOf("phone", "keep-tags"))
    private var remote = OnlineFixtures.note.copy(version = 10, title = "Website title", markdown = "Website Markdown")
    private val client = object : AccountUploadClient {
        override suspend fun session() = this@AccountConflictStorageTest.session
        override suspend fun read(session: OnlineSession, id: String) = remote
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No uploads")
    }
    private suspend fun seed(database: AccountWorkDatabase) {
        val dao = database.work()
        dao.activate(scope); dao.beginEdit(scope, OnlineFixtures.note)
        dao.save(scope, OnlineFixtures.NOTE_ID, 0, local)
        dao.hold(scope, OnlineFixtures.NOTE_ID, "version_conflict")
        dao.observeRemote(scope, remote)
        dao.uploadControl(UploadControlRow(scope.key, "sign_in", 0, 0))
    }
    @Test fun eitherChoiceRetainsFullOriginalDraftAndRequestAcrossEncryptedReopen() = runBlocking {
        for (choice in ConflictChoice.entries) {
            val name = "test-conflict-${UUID.randomUUID()}.db"
            val key = ByteArray(32).also(SecureRandom()::nextBytes)
            var database = AccountWorkDatabase.open(context, key, name)
            try {
                seed(database)
                val access = ExistingAccountWorkAccess(client, openExisting = { database })
                assertEquals(listOf(OnlineFixtures.NOTE_ID), access.conflicts(session, scope))
                val review = checkNotNull(access.reviewConflict(session, scope, OnlineFixtures.NOTE_ID))
                val before = database.work().recoverySnapshot(scope)
                val secret = "Synthetic recovery password".toCharArray()
                assertEquals("resolved", access.resolveConflict(session, review, choice, secret))
                assertTrue(secret.all { it == '\u0000' })
                database.close(); database = AccountWorkDatabase.open(context, key, name)
                val stages = database.recoveryStages().summaries(session.accountId)
                assertEquals(1, stages.size)
                val stored = checkNotNull(database.recoveryStages().stage(session.accountId, stages.single().id))
                try {
                    val preserved = AccountRecoveryArchive.decrypt(stored.archive, "Synthetic recovery password".toCharArray())
                    assertEquals(before.drafts, preserved.drafts); assertEquals(before.operations, preserved.operations)
                    assertEquals(before.control, preserved.control)
                } finally { stored.archive.fill(0) }
                val draft = database.work().draft(scope.key, OnlineFixtures.NOTE_ID)!!.draft()
                assertEquals(if (choice == ConflictChoice.USE_LOCAL) local else DraftText.from(remote), draft.text)
                assertEquals(choice == ConflictChoice.USE_LOCAL, draft.dirty)
                val pending = database.work().operation(scope.key, OnlineFixtures.NOTE_ID)?.operation(scope)
                if (choice == ConflictChoice.USE_LOCAL) {
                    assertNotNull(pending); assertNotEquals(before.operations.single().operationId, pending!!.operationId)
                    assertEquals(remote.version, pending.baseVersion)
                } else assertNull(pending)
                assertEquals("sign_in", database.work().uploadControl(scope.key)!!.reason)
                assertTrue(database.work().conflictIds(scope.key).isEmpty())
            } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
        }
    }
    @Test fun fullRecoveryStorageCannotApplyChoiceOrDeleteFrozenRequest() = runBlocking {
        val name = "test-conflict-full-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            seed(database)
            val access = ExistingAccountWorkAccess(client, openExisting = { database })
            val review = checkNotNull(access.reviewConflict(session, scope, OnlineFixtures.NOTE_ID))
            val before = database.work().recoverySnapshot(scope)
            // Lower-level synthetic quota filler; these byte arrays are never opened as recovery files.
            repeat(20) { database.recoveryStages().retain(before, byteArrayOf(it.toByte()), it.toLong()) }
            val secret = "Synthetic recovery password".toCharArray()
            assertTrue(runCatching { access.resolveConflict(session, review, ConflictChoice.USE_REMOTE, secret) }.exceptionOrNull() is RecoveryStorageLimit)
            assertTrue(secret.all { it == '\u0000' })
            val after = database.work().recoverySnapshot(scope)
            assertEquals(before.drafts, after.drafts); assertEquals(before.operations, after.operations)
            assertEquals(20, database.recoveryStages().summaries(session.accountId).size)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun changedWebsiteRejectsChoiceBeforeCreatingRecoveryFile() = runBlocking {
        val name = "test-conflict-stale-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            seed(database)
            val access = ExistingAccountWorkAccess(client, openExisting = { database })
            val review = checkNotNull(access.reviewConflict(session, scope, OnlineFixtures.NOTE_ID))
            val operation = database.work().operation(scope.key, OnlineFixtures.NOTE_ID)
            remote = remote.copy(version = 11, markdown = "New website change")
            assertEquals("review_changed", access.resolveConflict(session, review, ConflictChoice.USE_REMOTE, "Synthetic recovery password".toCharArray()))
            assertEquals(local, database.work().draft(scope.key, OnlineFixtures.NOTE_ID)!!.draft().text)
            assertEquals(operation, database.work().operation(scope.key, OnlineFixtures.NOTE_ID))
            assertTrue(database.recoveryStages().summaries(session.accountId).isEmpty())
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
}
