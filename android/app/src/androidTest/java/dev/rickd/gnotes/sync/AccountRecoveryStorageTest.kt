package dev.rickd.gnotes.sync

import android.content.ContentValues
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.AndroidRecoveryDocument
import dev.rickd.gnotes.online.*
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountRecoveryStorageTest {
    @Test fun quarantinedSqlCipherWorkExportsThroughFileProviderWithoutReactivationOrMutation() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val name = "test-account-recovery-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var database = AccountWorkDatabase.open(context, key, name)
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "gnotes-synthetic-${UUID.randomUUID()}.gnotes-account")
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
        }))
        try {
            val scope = AccountScope.from(OnlineFixtures.session)
            val nextScope = scope.copy(epoch = UUID.randomUUID().toString())
            val note = OnlineFixtures.note
            val local = DraftText("Phone", "SYNTHETIC_RECOVERY_PHONE_TEXT", listOf("tag"))
            database.work().activate(scope)
            database.work().beginEdit(scope, note)
            database.work().save(scope, note.id, 0, local)
            val frozen = checkNotNull(database.work().pending(scope, note.id))
            database.work().save(scope, note.id, 1, DraftText("Newer phone edit", "Keep newest", emptyList()))
            database.work().uploadControl(UploadControlRow(scope.key, "retry", 1234567, 2))
            val other = AccountScope(UUID.randomUUID().toString(), scope.epoch)
            database.work().activate(other)
            database.work().create(other, UUID.randomUUID().toString(), DraftText("Other account", "Exclude other account", emptyList()))
            database.work().activate(nextScope)
            val before = database.work().recoverySnapshot(scope)
            database.close()
            database = AccountWorkDatabase.open(context, key, name)
            val client = object : AccountUploadClient {
                override suspend fun session() = OnlineFixtures.session.copy(epoch = nextScope.epoch)
                override suspend fun read(session: OnlineSession, id: String) = note
                override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No recovery writes")
            }
            val document = AndroidRecoveryDocument(resolver, uri)
            val controller = AccountRecoveryController(RoomAccountRecoverySource(database), client)
            controller.export(scope, document, "Synthetic recovery password".toCharArray())
            val restored = controller.open(scope, document, "Synthetic recovery password".toCharArray())
            assertEquals("quarantined", restored.partitionState)
            assertEquals(before.drafts, restored.drafts)
            assertEquals(listOf(frozen), restored.operations)
            assertEquals(before.control, restored.control)
            assertEquals(1, restored.drafts.size)
            val after = database.work().recoverySnapshot(scope)
            assertEquals(before.drafts, after.drafts); assertEquals(before.operations, after.operations)
            assertEquals(before.control, after.control); assertEquals(before.partitionState, after.partitionState)
            assertTrue(runCatching { database.work().activate(scope) }.isFailure)
        } finally { database.close(); context.deleteDatabase(name); resolver.delete(uri, null, null); key.fill(0) }
    }

    @Test fun existingLifecycleQuarantinesOldEpochAndPausesOnlyOriginalAccountWithoutDiscard() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-lifecycle-${UUID.randomUUID()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            val scope = AccountScope.from(OnlineFixtures.session)
            val other = scope.copy(accountId = UUID.randomUUID().toString())
            val next = scope.copy(epoch = UUID.randomUUID().toString())
            val text = DraftText("Synthetic draft", "Preserve pending work", emptyList())
            database.work().activate(scope); database.work().create(scope, OnlineFixtures.NOTE_ID, text)
            database.work().activate(other); database.work().create(other, UUID.randomUUID().toString(), text)
            val before = database.work().recoverySnapshot(scope)
            val session = OnlineFixtures.session.copy(epoch = next.epoch)
            val client = object : AccountUploadClient {
                override suspend fun session() = session
                override suspend fun read(session: OnlineSession, id: String) = OnlineFixtures.note
                override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No lifecycle upload")
            }
            val access = ExistingAccountWorkAccess(client) { database }
            val summaries = access.inspect(session)
            assertEquals(2, summaries.size)
            assertTrue(summaries.single { it.scope == scope }.work.quarantined)
            assertFalse(summaries.any { it.scope == other })
            access.pause(session)
            assertEquals("sign_in", database.work().uploadControl(scope.key)!!.reason)
            assertEquals("sign_in", database.work().uploadControl(next.key)!!.reason)
            assertNull(database.work().uploadControl(other.key))
            assertEquals(before.drafts, database.work().recoverySnapshot(scope).drafts)
            assertEquals(before.operations, database.work().recoverySnapshot(scope).operations)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun freshInstallationCanVerifyOldEpochArchiveWithoutOpeningWorkDatabase() = runBlocking {
        val session = OnlineFixtures.session.copy(epoch = UUID.randomUUID().toString())
        val client = object : AccountUploadClient {
            override suspend fun session() = session
            override suspend fun read(session: OnlineSession, id: String) = OnlineFixtures.note
            override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No verification upload")
        }
        var opened = 0
        val access = ExistingAccountWorkAccess(client) { opened++; null }
        val document = object : dev.rickd.gnotes.data.RecoveryDocument {
            override fun read() = java.io.ByteArrayInputStream(AccountRecoveryFixtures.archive())
            override fun write(archive: ByteArray) = error("Verification must not write")
        }
        val summary = access.verify(session, document, AccountRecoveryFixtures.PASSWORD.toCharArray())
        assertEquals(1, summary.drafts); assertTrue(summary.olderDataset); assertEquals(0, opened)
        assertTrue(access.inspect(session).isEmpty()); assertEquals(1, opened)
    }

    @Test fun independentAccountArchiveOpensWithoutOriginalDeviceDatabaseOrKey() {
        val bundle = AccountRecoveryArchive.decrypt(AccountRecoveryFixtures.archive(), AccountRecoveryFixtures.PASSWORD.toCharArray())
        assertEquals("quarantined", bundle.partitionState)
        assertEquals("Independent 日本語", bundle.drafts.single().text.title)
        assertEquals(9007199254740993L, bundle.operations.single().baseVersion)
        assertEquals(1L, bundle.operations.single().generation)
        assertEquals(2L, bundle.drafts.single().generation)
        assertEquals("Frozen phone text", bundle.operations.single().text.markdown)
        assertEquals("Newer phone text", bundle.drafts.single().text.markdown)
    }
}
