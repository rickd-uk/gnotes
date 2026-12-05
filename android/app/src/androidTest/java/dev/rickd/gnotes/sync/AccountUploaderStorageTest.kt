package dev.rickd.gnotes.sync

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.PreservingCipherFactory
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountUploaderStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "snapshot", "changes", "create", "edit"))
    private val scope = AccountScope.from(session)
    private fun id() = UUID.randomUUID().toString()

    @Test fun encryptedVersionOneMigrationPreservesFrozenPayloadAndRetryControlSurvivesReopen() = runBlocking {
        val name = "test-migrate-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val text = DraftText("Migration", "Keep v1 pending edits", listOf("tag"))
        val draft = AccountDraft(id(), 1, 0, text, null, null)
        val operation = draft.operation(scope, id())
        System.loadLibrary("sqlcipher")
        val helper = PreservingCipherFactory(key).create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE account_partitions (scope TEXT NOT NULL, accountId TEXT NOT NULL, epoch TEXT NOT NULL, state TEXT NOT NULL, PRIMARY KEY(scope))")
                    db.execSQL("CREATE TABLE account_drafts (scope TEXT NOT NULL, noteId TEXT NOT NULL, encoded TEXT NOT NULL, PRIMARY KEY(scope,noteId))")
                    db.execSQL("CREATE TABLE account_operations (scope TEXT NOT NULL, operationId TEXT NOT NULL, noteId TEXT NOT NULL, generation INTEGER NOT NULL, baseVersion INTEGER, encodedText TEXT NOT NULL, PRIMARY KEY(scope,operationId))")
                    db.execSQL("CREATE UNIQUE INDEX index_account_operations_scope_noteId ON account_operations(scope,noteId)")
                    db.execSQL("INSERT INTO account_partitions VALUES(?,?,?,'active')", arrayOf(scope.key, scope.accountId, scope.epoch))
                    val oldJson = JsonObject(Json.parseToJsonElement(draft.json()).jsonObject - "pause_reason").toString()
                    db.execSQL("INSERT INTO account_drafts VALUES(?,?,?)", arrayOf(scope.key, draft.noteId, oldJson))
                    db.execSQL("INSERT INTO account_operations VALUES(?,?,?,?,?,?)", arrayOf<Any?>(scope.key, operation.operationId,
                        operation.noteId, operation.generation, operation.baseVersion, operation.text.json().toString()))
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unexpected fixture upgrade")
            }).build())
        var database: AccountWorkDatabase? = null
        try {
            helper.writableDatabase; helper.close()
            database = AccountWorkDatabase.open(context, key, name)
            var store = RoomAccountWorkStore(database)
            assertEquals(operation, store.pending(scope, draft.noteId))
            assertEquals(draft, store.draft(scope, draft.noteId))
            store.control(scope, UploadControl("retry", 123456789, 3))
            database.close()
            database = AccountWorkDatabase.open(context, key, name)
            store = RoomAccountWorkStore(database)
            assertEquals(UploadControl("retry", 123456789, 3), store.control(scope))
            assertEquals(operation, store.pending(scope, draft.noteId))
            assertEquals(1, store.summary(scope).dirty)
        } finally { helper.close(); database?.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun conflictChoiceAndLostDiskAcknowledgmentSurviveEncryptedControllerRestart() = runBlocking {
        val name = "test-controller-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var database = AccountWorkDatabase.open(context, key, name)
        try {
            database.work().activate(scope)
            database.work().beginEdit(scope, OnlineFixtures.note)
            val local = DraftText("Phone", "Recover this phone edit", listOf("tag"))
            database.work().save(scope, OnlineFixtures.NOTE_ID, 0, local)
            var current = OnlineFixtures.note.copy(version = 10, markdown = "Concurrent website edit")
            val receipts = mutableMapOf<String, UploadReceipt>()
            val sent = mutableListOf<UploadOperation>()
            val client = object : AccountUploadClient {
                override suspend fun session() = this@AccountUploaderStorageTest.session
                override suspend fun read(session: OnlineSession, id: String) = current
                override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt {
                    sent += operation
                    receipts[operation.operationId]?.let { return it }
                    if (operation.baseVersion != current.version) throw OnlineFailure("Conflict", 409, code = "version_conflict")
                    current = current.copy(version = current.version + 1, title = operation.text.title, markdown = operation.text.markdown, tags = operation.text.tags)
                    return UploadReceipt(operation.operationId, operation.noteId, current.version).also { receipts[operation.operationId] = it }
                }
            }
            var failDisk = true
            val real = RoomAccountWorkStore(database)
            val failing = object : AccountWorkStore by real {
                override suspend fun acknowledge(scope: AccountScope, receipt: UploadReceipt) {
                    if (failDisk) throw java.io.IOException("Synthetic lost disk acknowledgment")
                    real.acknowledge(scope, receipt)
                }
            }
            val uploader = AccountUploader(failing, client)
            assertEquals(1, uploader.synchronize(scope).paused)
            val rejected = sent.single()
            val review = checkNotNull(uploader.reviewConflict(scope, OnlineFixtures.NOTE_ID))
            assertEquals("resolved", uploader.resolveConflict(review, ConflictChoice.USE_LOCAL))
            val pending = checkNotNull(real.pending(scope, OnlineFixtures.NOTE_ID))
            assertNotEquals(rejected.operationId, pending.operationId)
            assertEquals(10L, pending.baseVersion)
            assertEquals("storage", uploader.synchronize(scope).state)
            assertEquals(pending, real.pending(scope, OnlineFixtures.NOTE_ID))
            database.close()
            database = AccountWorkDatabase.open(context, key, name)
            failDisk = false
            val reopened = RoomAccountWorkStore(database)
            val restarted = AccountUploader(reopened, client)
            assertEquals(1, restarted.synchronize(scope).committed)
            assertEquals(sent[1], sent[2])
            assertEquals(11L, current.version)
            assertEquals(local.markdown, current.markdown)
            assertEquals(0, reopened.summary(scope).dirty)
            assertEquals(0, reopened.summary(scope).queued)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun pausedNotesDoNotConsumeRunLimitAndStaleChoiceCannotReplaceResolvedDraft() = runBlocking {
        val name = "test-holds-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            val dao = database.work(); dao.activate(scope)
            val store = RoomAccountWorkStore(database)
            val ids = (1..4).map { id() }
            ids.forEachIndexed { index, noteId ->
                dao.beginEdit(scope, OnlineFixtures.note.copy(id = noteId))
                dao.save(scope, noteId, 0, DraftText("Local", "Keep this", emptyList()),
                    operationId = "00000000-0000-4000-8000-${(index + 1).toString().padStart(12, '0')}")
                if (index < 3) dao.hold(scope, noteId, "version_conflict")
            }
            assertEquals(listOf(ids.last()), store.pendingIds(scope))
            val old = checkNotNull(store.draft(scope, ids.first()))
            val remote = OnlineFixtures.note.copy(id = ids.first(), version = 10)
            dao.resolve(scope, ids.first(), old.generation, remote, ConflictChoice.USE_LOCAL)
            assertTrue(runCatching { dao.resolve(scope, ids.first(), old.generation, remote, ConflictChoice.USE_REMOTE) }.isFailure)
            assertEquals("Keep this", store.draft(scope, ids.first())!!.text.markdown)
            assertNotNull(store.pending(scope, ids.first()))
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }
    @Test fun accessReconciliationPersistsRestrictionsAndFrozenRequestAcrossEncryptedReopen() = runBlocking {
        val name = "test-access-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var database = AccountWorkDatabase.open(context, key, name)
        try {
            val text = DraftText("Phone draft", "Keep phone typing", listOf("tag"))
            database.work().activate(scope)
            database.work().beginEdit(scope, OnlineFixtures.note)
            database.work().save(scope, OnlineFixtures.NOTE_ID, 0, text)
            val frozen = checkNotNull(database.work().pending(scope, OnlineFixtures.NOTE_ID))
            val cleanId = id()
            database.work().beginEdit(scope, OnlineFixtures.note.copy(id = cleanId))
            val client = object : AccountUploadClient {
                override suspend fun session() = this@AccountUploaderStorageTest.session
                override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No uploads")
                override suspend fun read(session: OnlineSession, id: String) = if (id == cleanId) OnlineFixtures.note.copy(id = id)
                    else OnlineFixtures.note.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
            }
            val store = RoomAccountWorkStore(database)
            val hold = UploadControl("sign_in"); store.control(scope, hold)
            assertEquals(2, AccountUploader(store, client).reconcile(scope).checked)
            database.close(); database = AccountWorkDatabase.open(context, key, name)
            val reopened = RoomAccountWorkStore(database)
            val draft = checkNotNull(reopened.draft(scope, OnlineFixtures.NOTE_ID))
            assertEquals("restricted", draft.status); assertEquals(text, draft.text)
            assertEquals(frozen, database.work().operation(scope.key, OnlineFixtures.NOTE_ID)!!.operation(scope))
            assertEquals(hold, reopened.control(scope)); assertNull(database.work().operation(scope.key, cleanId))
            assertEquals(2, reopened.draftIds(scope, "", 101).size)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

}
