package dev.rickd.gnotes.sync

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.*
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.PreservingCipherFactory
import java.io.ByteArrayInputStream
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RecoveryStagingTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun id() = UUID.randomUUID().toString()
    private fun password() = AccountRecoveryFixtures.PASSWORD.toCharArray()
    private fun document() = object : RecoveryDocument {
        override fun read() = ByteArrayInputStream(AccountRecoveryFixtures.archive())
        override fun write(archive: ByteArray) = error("No document output during staging or copying")
    }
    private class Client : AccountUploadClient {
        var identity = OnlineFixtures.session.copy(epoch = UUID.randomUUID().toString())
        var current = OnlineFixtures.note
        var proofCalls = 0
        override suspend fun authorizeLocalRecovery(session: OnlineSession, check: LocalRecoveryCheck, proof: LocalRecoveryProof) {
            require(check.scope == AccountScope.from(identity))
            require(String(proof.password) == "Synthetic account password")
            proofCalls++
        }
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String) = current
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("No recovery uploads")
    }

    @Test fun retainedArchiveSurvivesRestartAndRepeatedCopyPreservesLaterNotebookEdits() = runBlocking {
        val workName = "test-staging-${id()}.db"; val localName = "test-copy-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var work = AccountWorkDatabase.open(context, key, workName)
        var local = NotebookDatabase.open(context, key, localName)
        val client = Client(); val session = client.identity
        fun access() = ExistingAccountWorkAccess(client, copyLocal = { source, text ->
            RoomNotesRepository(local).recoverAccountCopy(source, text.title, text.markdown)
        }) { work }
        try {
            var recovery = access()
            val stage = recovery.stage(session, document(), password())
            assertEquals(stage, recovery.stage(session, document(), password()))
            assertEquals(1, recovery.stages(session).size)
            assertTrue(work.work().partitions(session.accountId).isEmpty()) // Retention does not activate any epoch.
            val originalArchive = work.recoveryStages().stage(session.accountId, stage)!!.archive
            assertArrayEquals(AccountRecoveryFixtures.archive(), originalArchive)
            work.close(); local.close()
            work = AccountWorkDatabase.open(context, key, workName); local = NotebookDatabase.open(context, key, localName)
            recovery = access()
            val reviewed = recovery.review(session, stage, password())
            assertEquals("quarantined", reviewed.bundle.partitionState)
            assertEquals(9007199254740993L, reviewed.bundle.operations.single().baseVersion)
            val draft = reviewed.bundle.drafts.single()
            val copiedId = recovery.copyToNotebook(session, stage, draft.noteId, draft.generation, password())
            assertEquals("Newer phone text", local.notes().find(copiedId)!!.markdown)
            local.notes().save(local.notes().find(copiedId)!!.copy(generation = 1, markdown = "Later user edits must survive"))
            work.close(); local.close()
            work = AccountWorkDatabase.open(context, key, workName); local = NotebookDatabase.open(context, key, localName)
            recovery = access()
            // Simulate a committed copy whose result was lost before acknowledgment.
            assertEquals(copiedId, recovery.copyToNotebook(session, stage, draft.noteId, draft.generation, password()))
            assertEquals("Later user edits must survive", local.notes().find(copiedId)!!.markdown)
            assertEquals(1, local.notes().observe().first().size)
            assertArrayEquals(originalArchive, work.recoveryStages().stage(session.accountId, stage)!!.archive)
            assertTrue(work.work().allDrafts(reviewed.bundle.scope.key).isEmpty())
            assertTrue(work.work().pendingNoteIds(reviewed.bundle.scope.key).isEmpty())
            for (name in listOf(workName, localName)) for (suffix in listOf("", "-wal", "-shm")) {
                val file = context.getDatabasePath(name + suffix)
                if (file.exists()) assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("Later user edits must survive"))
            }
            client.current = client.current.copy(kind = "private", title = null, markdown = null, tags = emptyList())
            assertTrue(runCatching { recovery.review(session, stage, password()) }.isFailure)
            assertTrue(runCatching { recovery.copyToNotebook(session, stage, draft.noteId, draft.generation, password()) }.isFailure)
            assertEquals(1, recovery.stages(session).size)
            assertEquals(1, local.notes().observe().first().size)
            client.identity = session.copy(accountId = id())
            assertTrue(runCatching { recovery.review(session, stage, password()) }.isFailure)
            assertTrue(recovery.stages(client.identity).isEmpty())
        } finally { work.close(); local.close(); context.deleteDatabase(workName); context.deleteDatabase(localName); key.fill(0) }
    }

    @Test fun privateStagedRecoveryRequiresASeparateBoundProofForRetentionReviewAndCopy() = runBlocking {
        val workName = "test-private-stage-${id()}.db"; val localName = "test-private-copy-${id()}.db"
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val work = AccountWorkDatabase.open(context, key, workName); val local = NotebookDatabase.open(context, key, localName)
        val client = Client().apply {
            identity = identity.copy(capabilities = identity.capabilities + "local_recovery")
            current = current.copy(kind = "private", title = null, markdown = null, tags = emptyList())
        }
        val session = client.identity
        fun proof() = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        val access = ExistingAccountWorkAccess(client, copyLocal = { source, text -> RoomNotesRepository(local).recoverAccountCopy(source, text.title, text.markdown) }) { work }
        try {
            val retain = runCatching { access.stage(session, document(), password()) }.exceptionOrNull() as LocalRecoveryProofRequired
            assertEquals(0, client.proofCalls); assertTrue(work.recoveryStages().summaries(session.accountId).isEmpty())
            val stage = access.stage(session, document(), password(), LocalRecoveryAuthorization(retain.check, proof()))
            val review = runCatching { access.review(session, stage, password()) }.exceptionOrNull() as LocalRecoveryProofRequired
            assertTrue(runCatching { access.review(session, stage, password(), LocalRecoveryAuthorization(retain.check, proof())) }.exceptionOrNull() is LocalRecoveryContextChanged)
            assertEquals(1, client.proofCalls)
            val opened = access.review(session, stage, password(), LocalRecoveryAuthorization(review.check, proof()))
            val draft = opened.bundle.drafts.single()
            val copy = runCatching { access.copyToNotebook(session, stage, draft.noteId, draft.generation, password()) }.exceptionOrNull() as LocalRecoveryProofRequired
            val localId = access.copyToNotebook(session, stage, draft.noteId, draft.generation, password(), LocalRecoveryAuthorization(copy.check, proof()))
            assertEquals("Newer phone text", local.notes().find(localId)!!.markdown)
            assertEquals(3, client.proofCalls); assertEquals("private", client.current.kind)
            assertArrayEquals(AccountRecoveryFixtures.archive(), work.recoveryStages().stage(session.accountId, stage)!!.archive)
            assertTrue(work.work().partitions(session.accountId).isEmpty())
        } finally { work.close(); local.close(); context.deleteDatabase(workName); context.deleteDatabase(localName); key.fill(0) }
    }

    @Test fun multiChunkArchiveSurvivesReopenAndFailedChunkInsertRollsBackEverything() = runBlocking {
        val name = "test-stage-chunks-${id()}.db"; val key = ByteArray(32).also(SecureRandom()::nextBytes)
        var database = AccountWorkDatabase.open(context, key, name)
        val scope = AccountScope.from(OnlineFixtures.session)
        val bundle = AccountRecoveryBundle(scope, "quarantined", List(3) { AccountDraft(id(), 1, 0,
            DraftText("Large recovery", "Synthetic chunk text. ".repeat(40000), emptyList()), null, null) }, emptyList(), UploadControl())
        val archive = AccountRecoveryArchive.encrypt(bundle, password())
        try {
            assertTrue(archive.size > 2 * 1024 * 1024)
            database.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_chunk BEFORE INSERT ON recovery_stage_chunks WHEN NEW.piece=1 BEGIN SELECT RAISE(ABORT,'synthetic chunk failure'); END")
            assertTrue(runCatching { database.recoveryStages().retain(bundle, archive, 1) }.isFailure)
            assertTrue(database.recoveryStages().summaries(scope.accountId).isEmpty())
            database.openHelper.writableDatabase.query("SELECT COUNT(*) FROM recovery_stage_chunks").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
            database.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_chunk")
            val stage = database.recoveryStages().retain(bundle, archive, 1)
            database.close(); database = AccountWorkDatabase.open(context, key, name)
            val stored = database.recoveryStages().stage(scope.accountId, stage)!!
            assertArrayEquals(archive, stored.archive)
            assertEquals(bundle.drafts, AccountRecoveryArchive.decrypt(stored.archive, password()).drafts)
            database.openHelper.writableDatabase.execSQL("DELETE FROM recovery_stage_chunks WHERE stageId=? AND piece=1", arrayOf(stage))
            assertTrue(runCatching { database.recoveryStages().stage(scope.accountId, stage) }.isFailure)
            assertEquals(1, database.recoveryStages().summaries(scope.accountId).size)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0); archive.fill(0) }
    }

    @Test fun retainedFileQuotaRefusesNewFilesWithoutEvictingEvidence() = runBlocking {
        val name = "test-stage-quota-${id()}.db"; val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val database = AccountWorkDatabase.open(context, key, name)
        try {
            val bundle = AccountRecoveryArchive.decrypt(AccountRecoveryFixtures.archive(), password())
            val stages = database.recoveryStages()
            // Storage-layer bound only; service authentication is exercised separately.
            repeat(20) { index -> stages.retain(bundle, ByteArray(128) { index.toByte() }, index.toLong()) }
            assertEquals(20, stages.summaries(bundle.scope.accountId).size)
            val failure = runCatching { stages.retain(bundle, ByteArray(128) { 99 }, 21) }.exceptionOrNull()
            assertTrue(failure is RecoveryStorageLimit)
            assertEquals(20, stages.summaries(bundle.scope.accountId).size)
        } finally { database.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun wrongPassphraseAndPrivateNotesCannotCreateRecoveryStorage() = runBlocking {
        val client = Client(); var opened = 0
        val recovery = ExistingAccountWorkAccess(client, createForRecovery = { opened++; error("Must not open") }) { null }
        val secret = "wrong password".toCharArray()
        assertTrue(runCatching { recovery.stage(client.identity, document(), secret) }.isFailure)
        assertTrue(secret.all { it == '\u0000' })
        client.current = client.current.copy(kind = "private", title = null, markdown = null, tags = emptyList())
        assertTrue(runCatching { recovery.stage(client.identity, document(), password()) }.isFailure)
        assertEquals(0, opened)
    }

    @Test fun notebookV1MigrationAndFailedProvenanceInsertPreserveOriginalNotesAtomically() = runBlocking {
        val name = "test-notebook-migration-${id()}.db"; val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val originalId = id()
        System.loadLibrary("sqlcipher")
        val helper = PreservingCipherFactory(key).create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE local_notes (id TEXT NOT NULL, title TEXT NOT NULL, markdown TEXT NOT NULL, generation INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))")
                    db.execSQL("INSERT INTO local_notes VALUES(?, 'Existing', 'Keep original notebook', 7, 123)", arrayOf(originalId))
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Fixture upgrade")
            }).build())
        var database: NotebookDatabase? = null
        try {
            helper.writableDatabase; helper.close()
            val local = NotebookDatabase.open(context, key, name).also { database = it }
            assertEquals(7L, local.notes().find(originalId)!!.generation)
            local.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_copy BEFORE INSERT ON recovery_copies BEGIN SELECT RAISE(ABORT,'synthetic failure'); END")
            val repository = RoomNotesRepository(local)
            assertTrue(runCatching { repository.recoverAccountCopy("synthetic-origin", "Recovered", "Must roll back") }.isFailure)
            assertEquals(1, local.notes().observe().first().size)
            local.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_copy")
            val recovered = repository.recoverAccountCopy("synthetic-origin", "Recovered", "Full recovered text")
            assertNotEquals(originalId, recovered)
            assertEquals(recovered, repository.recoverAccountCopy("synthetic-origin", "Should not replace", "Keep previous copy"))
            assertEquals("Full recovered text", local.notes().find(recovered)!!.markdown)
            assertEquals("Keep original notebook", local.notes().find(originalId)!!.markdown)
            assertEquals(2, local.notes().observe().first().size)
        } finally { helper.close(); database?.close(); context.deleteDatabase(name); key.fill(0) }
    }

    @Test fun accountWorkV2MigrationPreservesOldDraftOperationsAndRetryControls() = runBlocking {
        val name = "test-work-v2-${id()}.db"; val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val scope = AccountScope.from(OnlineFixtures.session)
        val draft = AccountDraft(id(), 1, 0, DraftText("V2 draft", "Keep older work", emptyList()), null, null)
        val operation = draft.operation(scope, id())
        System.loadLibrary("sqlcipher")
        val helper = PreservingCipherFactory(key).create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE account_partitions (scope TEXT NOT NULL, accountId TEXT NOT NULL, epoch TEXT NOT NULL, state TEXT NOT NULL, PRIMARY KEY(scope))")
                    db.execSQL("CREATE TABLE account_drafts (scope TEXT NOT NULL, noteId TEXT NOT NULL, encoded TEXT NOT NULL, PRIMARY KEY(scope,noteId))")
                    db.execSQL("CREATE TABLE account_operations (scope TEXT NOT NULL, operationId TEXT NOT NULL, noteId TEXT NOT NULL, generation INTEGER NOT NULL, baseVersion INTEGER, encodedText TEXT NOT NULL, PRIMARY KEY(scope,operationId))")
                    db.execSQL("CREATE UNIQUE INDEX index_account_operations_scope_noteId ON account_operations(scope,noteId)")
                    db.execSQL("CREATE TABLE account_upload_control (scope TEXT NOT NULL, reason TEXT, retryAt INTEGER NOT NULL, failures INTEGER NOT NULL, PRIMARY KEY(scope))")
                    db.execSQL("INSERT INTO account_partitions VALUES(?,?,?,'active')", arrayOf(scope.key, scope.accountId, scope.epoch))
                    db.execSQL("INSERT INTO account_drafts VALUES(?,?,?)", arrayOf(scope.key, draft.noteId, draft.json()))
                    db.execSQL("INSERT INTO account_operations VALUES(?,?,?,?,?,?)", arrayOf<Any?>(scope.key, operation.operationId, operation.noteId, operation.generation, null, operation.text.json().toString()))
                    db.execSQL("INSERT INTO account_upload_control VALUES(?,'retry',123456,4)", arrayOf(scope.key))
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Fixture upgrade")
            }).build())
        var database: AccountWorkDatabase? = null
        try {
            helper.writableDatabase; helper.close()
            val work = AccountWorkDatabase.open(context, key, name).also { database = it }
            val store = RoomAccountWorkStore(work)
            assertEquals(draft, store.draft(scope, draft.noteId)); assertEquals(operation, store.pending(scope, draft.noteId))
            assertEquals(UploadControl("retry", 123456, 4), store.control(scope))
            assertTrue(work.recoveryStages().summaries(scope.accountId).isEmpty())
        } finally { helper.close(); database?.close(); context.deleteDatabase(name); key.fill(0) }
    }
}
