package dev.rickd.gnotes.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import dev.rickd.gnotes.security.PreservingCipherFactory
import dev.rickd.gnotes.sync.*
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*

/** Historical Room schemas, real SQLCipher, randomly named synthetic databases only. */
class EncryptedMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)
    @get:Rule val notebookHelper = MigrationTestHelper(instrumentation, NotebookDatabase::class.java,
        emptyList(), PreservingCipherFactory(key))
    @get:Rule val workHelper = MigrationTestHelper(instrumentation, AccountWorkDatabase::class.java,
        emptyList(), PreservingCipherFactory(key))
    private val name = "test-migration-${UUID.randomUUID()}.db"
    private val bufferName = "test-migration-buffers-${UUID.randomUUID()}"
    private val marker = "GNOTES_SYNTHETIC_MIGRATION_SECRET_${UUID.randomUUID()}"
    private val note = LocalNote(UUID.randomUUID().toString(), "Synthetic migration 東京", marker, 42, 123456789)
    @Before fun setup() { System.loadLibrary("sqlcipher") }
    @After fun cleanup() {
        context.deleteDatabase(name)
        File(context.noBackupFilesDir, bufferName).deleteRecursively()
        key.fill(0)
    }
    private fun seedNotebook(): SupportSQLiteDatabase = notebookHelper.createDatabase(name, 1).also {
        it.execSQL("INSERT INTO local_notes (id,title,markdown,generation,updatedAt) VALUES (?,?,?,?,?)",
            arrayOf<Any?>(note.id, note.title, note.markdown, note.generation, note.updatedAt))
    }
    private fun assertEncrypted() {
        val file = context.getDatabasePath(name)
        assertTrue(file.isFile)
        assertFalse(file.readBytes().take(16).toByteArray().contentEquals("SQLite format 3\u0000".toByteArray()))
        for (path in listOf(file, File(file.path + "-wal"), File(file.path + "-shm")).filter { it.isFile })
            assertFalse(path.readBytes().toString(Charsets.ISO_8859_1).contains(marker))
    }
    private fun existing(version: Int): SupportSQLiteOpenHelper {
        check(context.getDatabasePath(name).isFile)
        return PreservingCipherFactory(key).create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) = error("An existing fixture must never be recreated")
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("No fixture upgrade")
            }).build())
    }
    private fun assertLegacyNote(db: SupportSQLiteDatabase, table: String = "local_notes") {
        require(table in setOf("local_notes", "retained_legacy_notes"))
        db.query("SELECT id,title,markdown,generation,updatedAt FROM $table").use {
            assertTrue(it.moveToFirst())
            assertEquals(note, LocalNote(it.getString(0), it.getString(1), it.getString(2), it.getLong(3), it.getLong(4)))
            assertFalse(it.moveToNext())
        }
    }
    private fun schema(db: SupportSQLiteDatabase): List<String> =
        db.query("SELECT type,name,COALESCE(sql,'') FROM sqlite_master ORDER BY type,name").use {
            buildList { while (it.moveToNext()) add("${it.getString(0)}|${it.getString(1)}|${it.getString(2)}") }
        }

    @Test fun notebookOneToTwoPreservesCompleteNoteAndSupportsIdempotentRecoveryCopies() = runBlocking {
        seedNotebook().close(); assertEncrypted()
        var db = NotebookDatabase.open(context, key, name)
        try {
            assertEquals(note, db.notes().find(note.id)!!.toNote()); assertEquals(2, db.openHelper.writableDatabase.version)
            val repository = RoomNotesRepository(db)
            val copy = repository.recoverAccountCopy("synthetic-migration-source", "Recovered title", marker)
            val edited = db.notes().find(copy)!!.toNote().copy(markdown = "$marker edited", generation = 1)
            repository.save(edited)
            db.close(); db = NotebookDatabase.open(context, key, name)
            assertEquals(copy, RoomNotesRepository(db).recoverAccountCopy("synthetic-migration-source", "Earlier", "Must not replace"))
            assertEquals(edited, db.notes().find(copy)!!.toNote()); assertEquals(note, db.notes().find(note.id)!!.toNote())
        } finally { db.close() }
        assertEncrypted()
    }

    @Test fun accountOneToThreePreservesLegacyDraftsPartitionsFrozenRequestsAndBuffers() = accountUpgrade(1)
    @Test fun accountTwoToThreeAlsoPreservesUploadHolds() = accountUpgrade(2)
    private fun accountUpgrade(version: Int) = runBlocking {
        val scope = AccountScope(UUID.randomUUID().toString(), UUID.randomUUID().toString())
        val earlier = AccountScope(scope.accountId, UUID.randomUUID().toString())
        val base = DraftText("Synthetic base", marker, listOf("kept", "東京"))
        val frozenText = DraftText("Frozen payload", "$marker frozen", base.tags)
        val draft = AccountDraft(UUID.randomUUID().toString(), 3, 1,
            DraftText("Newest draft", "$marker newest", base.tags), 9, base)
        val restricted = draft.copy(noteId = UUID.randomUUID().toString(), status = "restricted", pauseReason = "access_denied")
        val operation = UploadOperation(scope, UUID.randomUUID().toString(), draft.noteId, 2, 9, frozenText)
        // These optional fields were added after the historical schemas; old encodings must still read.
        fun legacy(value: AccountDraft) = JsonObject(Json.parseToJsonElement(value.json()).jsonObject
            .filterKeys { it !in setOf("offline_verified", "recovered_buffer") }).toString()
        val old = workHelper.createDatabase(name, version)
        try {
            for ((partition, state) in listOf(scope to "active", earlier to "quarantined"))
                old.execSQL("INSERT INTO account_partitions (scope,accountId,epoch,state) VALUES (?,?,?,?)",
                    arrayOf<Any?>(partition.key, partition.accountId, partition.epoch, state))
            for ((partition, value) in listOf(scope to draft, earlier to restricted))
                old.execSQL("INSERT INTO account_drafts (scope,noteId,encoded) VALUES (?,?,?)",
                    arrayOf<Any?>(partition.key, value.noteId, legacy(value)))
            old.execSQL("INSERT INTO account_operations (scope,operationId,noteId,generation,baseVersion,encodedText) VALUES (?,?,?,?,?,?)",
                arrayOf<Any?>(scope.key, operation.operationId, operation.noteId, operation.generation, operation.baseVersion, frozenText.json().toString()))
            if (version == 2) old.execSQL("INSERT INTO account_upload_control (scope,reason,retryAt,failures) VALUES (?,?,?,?)",
                arrayOf<Any?>(scope.key, "sign_in", 123456789L, 4))
        } finally { old.close() }
        val buffers = EncryptedEditorBuffers(context, { key.copyOf() }, bufferName)
        val editor = AccountEditDraft(scope, draft.noteId, draft.generation, draft.text, draft.baseVersion)
        val retained = buffers.stage(editor, DraftText("Retained editor", "$marker buffer", base.tags))
        val bufferFile = File(context.noBackupFilesDir, bufferName).listFiles()!!.single()
        val encoded = bufferFile.readBytes()
        var db = AccountWorkDatabase.open(context, key, name)
        try {
            assertEquals(draft, db.work().draft(scope.key, draft.noteId)!!.draft())
            assertEquals(restricted, db.work().draft(earlier.key, restricted.noteId)!!.draft())
            assertEquals("active", db.work().partition(scope.key)!!.state)
            assertEquals("quarantined", db.work().partition(earlier.key)!!.state)
            assertEquals(operation, db.work().operation(scope.key, draft.noteId)!!.operation(scope))
            if (version == 2) assertEquals(UploadControlRow(scope.key, "sign_in", 123456789L, 4), db.work().uploadControl(scope.key))
            else assertNull(db.work().uploadControl(scope.key))
            assertEquals(3, db.openHelper.writableDatabase.version)
            assertArrayEquals(encoded, bufferFile.readBytes()); assertEquals(retained.json(), buffers.read(scope, draft.noteId)!!.json())
            val snapshot = db.work().recoverySnapshot(scope)
            val archive = AccountRecoveryArchive.encrypt(snapshot, "Synthetic migration passphrase".toCharArray())
            try {
                val stage = db.recoveryStages().retain(snapshot, archive, 456)
                val saved = db.work().saveEditor(scope, draft.noteId, draft.generation, draft.baseVersion, retained.text)
                assertEquals(4L, saved.generation)
                assertTrue(retained.appliedTo(AccountEditDraft(scope, saved.noteId, saved.generation, saved.text, saved.baseVersion)))
                buffers.clear(scope, draft.noteId, retained.token)
                db.close(); db = AccountWorkDatabase.open(context, key, name)
                assertEquals(saved, db.work().draft(scope.key, draft.noteId)!!.draft())
                assertEquals(operation, db.work().operation(scope.key, draft.noteId)!!.operation(scope))
                assertArrayEquals(archive, db.recoveryStages().stage(scope.accountId, stage)!!.archive)
                assertEquals(stage, db.recoveryStages().retain(snapshot, archive, 789))
                assertNull(buffers.read(scope, draft.noteId))
            } finally { archive.fill(0) }
        } finally { db.close() }
        assertEncrypted()
    }

    @Test fun wrongKeyCannotMigrateOrReplaceLegacyNotebook() = runBlocking {
        seedNotebook().close()
        val before = context.getDatabasePath(name).readBytes()
        val wrong = NotebookDatabase.open(context, ByteArray(32) { 17 }, name)
        try { assertTrue(runCatching { wrong.openHelper.writableDatabase }.isFailure) }
        finally { wrong.close() }
        assertArrayEquals(before, context.getDatabasePath(name).readBytes())
        existing(1).use { assertLegacyNote(it.writableDatabase); assertEquals(1, it.writableDatabase.version) }
        val correct = NotebookDatabase.open(context, key, name)
        try { assertEquals(note, correct.notes().find(note.id)!!.toNote()) } finally { correct.close() }
        assertEncrypted()
    }

    @Test fun unsupportedFutureSchemaNeverDowngradesOrResetsNotebook() {
        seedNotebook().use { it.version = 99 }
        val before = existing(99).use { schema(it.writableDatabase) }
        val db = NotebookDatabase.open(context, key, name)
        try { assertTrue(runCatching { db.openHelper.writableDatabase }.isFailure) } finally { db.close() }
        // Applying the normal WAL policy may rewrite encrypted page metadata even when
        // Room refuses the downgrade. Preserve exact logical rows, schema and user_version.
        existing(99).use {
            assertLegacyNote(it.writableDatabase); assertEquals(99, it.writableDatabase.version)
            assertEquals(before, schema(it.writableDatabase))
        }
        assertEncrypted()
    }

    @Test fun failedSchemaValidationRollsBackMigrationAndPreservesLegacyRows() {
        seedNotebook().use { it.execSQL("ALTER TABLE local_notes RENAME TO retained_legacy_notes") }
        val db = NotebookDatabase.open(context, key, name)
        try { assertTrue(runCatching { db.openHelper.writableDatabase }.isFailure) } finally { db.close() }
        existing(1).use { helper ->
            val old = helper.writableDatabase
            assertEquals(1, old.version); assertLegacyNote(old, "retained_legacy_notes")
            old.query("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='recovery_copies'").use {
                assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0))
            }
        }
        assertEncrypted()
    }
}
