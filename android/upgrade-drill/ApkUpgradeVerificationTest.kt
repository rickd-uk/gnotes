package dev.rickd.gnotes.testing

import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.NotebookDatabase
import dev.rickd.gnotes.data.RoomNotesRepository
import dev.rickd.gnotes.security.DeviceDatabaseKey
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import dev.rickd.gnotes.sync.*
import java.io.File
import java.util.Properties
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import dev.rickd.gnotes.testing.UpgradeFixtures as F

@Suppress("DEPRECATION")
class ApkUpgradeVerificationTest {
    @Test fun signedApkUpgradePreservesUidKeyPreferencesAndDurableStores() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(F.PACKAGE, context.packageName) // Never open the owner's normal databases.
        val marker = File(context.noBackupFilesDir, F.MARKER)
        val properties = Properties().apply { marker.inputStream().use { load(it) } }
        assertEquals("8", properties.getProperty("baseline"))
        assertEquals(F.CURRENT_VERSION_CODE, context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong())
        assertEquals(properties.getProperty("uid"), context.applicationInfo.uid.toString())
        assertEquals(properties.getProperty("nonce"), context.getSharedPreferences("upgrade-drill", 0).getString("nonce", null))
        assertTrue(File(context.noBackupFilesDir, "local-database-key.v1").isFile)
        assertTrue(context.getDatabasePath(NotebookDatabase.NAME).isFile)
        assertTrue(context.getDatabasePath(AccountWorkDatabase.NAME).isFile)
        val key = DeviceDatabaseKey(context).loadOrCreate()
        assertEquals(properties.getProperty("key"), F.digest(key))
        var notebook = NotebookDatabase.open(context, key)
        var work = AccountWorkDatabase.open(context, key)
        try {
            assertEquals(F.note, notebook.notes().find(F.note.id)!!.toNote())
            assertEquals(F.draft, work.work().draft(F.scope.key, F.draft.noteId)!!.draft())
            assertEquals(F.restricted, work.work().draft(F.earlier.key, F.restricted.noteId)!!.draft())
            assertEquals("active", work.work().partition(F.scope.key)!!.state)
            assertEquals("quarantined", work.work().partition(F.earlier.key)!!.state)
            assertEquals(F.operation, work.work().operation(F.scope.key, F.draft.noteId)!!.operation(F.scope))
            assertEquals(F.control, work.work().uploadControl(F.scope.key))
            assertEquals(2, notebook.openHelper.writableDatabase.version); assertEquals(3, work.openHelper.writableDatabase.version)
            val copy = RoomNotesRepository(notebook).recoverAccountCopy("synthetic-apk-upgrade", "Synthetic recovered copy", F.note.markdown)
            val snapshot = work.work().recoverySnapshot(F.scope)
            val archive = AccountRecoveryArchive.encrypt(snapshot, "Synthetic APK upgrade passphrase".toCharArray())
            try {
                val stage = work.recoveryStages().retain(snapshot, archive, 456)
                val buffers = EncryptedEditorBuffers(context, { key.copyOf() })
                val text = DraftText("Post-upgrade edit", "Complete synthetic text 東京", F.base.tags)
                val buffer = buffers.stage(AccountEditDraft(F.scope, F.draft.noteId, F.draft.generation, F.draft.text, F.draft.baseVersion), text)
                val saved = work.work().saveEditor(F.scope, F.draft.noteId, F.draft.generation, F.draft.baseVersion, text)
                assertEquals(4L, saved.generation); buffers.clear(F.scope, F.draft.noteId, buffer.token)
                notebook.close(); work.close()
                notebook = NotebookDatabase.open(context, key); work = AccountWorkDatabase.open(context, key)
                assertEquals(F.note, notebook.notes().find(F.note.id)!!.toNote())
                assertEquals(copy, RoomNotesRepository(notebook).recoverAccountCopy("synthetic-apk-upgrade", "Must not replace", "Earlier copy"))
                assertEquals(saved, work.work().draft(F.scope.key, F.draft.noteId)!!.draft())
                assertEquals(F.operation, work.work().operation(F.scope.key, F.draft.noteId)!!.operation(F.scope))
                assertEquals(F.control, work.work().uploadControl(F.scope.key))
                assertArrayEquals(archive, work.recoveryStages().stage(F.scope.accountId, stage)!!.archive)
                assertEquals(stage, work.recoveryStages().retain(snapshot, archive, 789))
                assertNull(buffers.read(F.scope, F.draft.noteId))
            } finally { archive.fill(0) }
        } finally { notebook.close(); work.close(); key.fill(0) }
    }
}
