package dev.rickd.gnotes.testing

import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.NotebookDatabase
import dev.rickd.gnotes.data.RoomNotesRepository
import dev.rickd.gnotes.security.DeviceDatabaseKey
import dev.rickd.gnotes.sync.AccountWorkDatabase
import java.io.File
import java.util.Properties
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import dev.rickd.gnotes.testing.UpgradeFixtures as F

@Suppress("DEPRECATION")
class BaselineSeedTest {
    @Test fun seedHistoricalApkWithSyntheticDurableData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(F.PACKAGE, context.packageName) // Hard stop before touching any paths.
        assertEquals(8L, context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong())
        check(!context.getDatabasePath(NotebookDatabase.NAME).exists())
        check(!context.getDatabasePath(AccountWorkDatabase.NAME).exists())
        val marker = File(context.noBackupFilesDir, F.MARKER); check(!marker.exists())
        val key = DeviceDatabaseKey(context).loadOrCreate()
        val notebook = NotebookDatabase.open(context, key)
        val work = AccountWorkDatabase.open(context, key)
        val properties = Properties()
        try {
            RoomNotesRepository(notebook).save(F.note)
            val sql = work.openHelper.writableDatabase
            assertEquals(1, notebook.openHelper.writableDatabase.version); assertEquals(2, sql.version)
            sql.beginTransaction()
            try {
                for ((scope, state) in listOf(F.scope to "active", F.earlier to "quarantined"))
                    sql.execSQL("INSERT INTO account_partitions (scope,accountId,epoch,state) VALUES (?,?,?,?)",
                        arrayOf<Any?>(scope.key, scope.accountId, scope.epoch, state))
                for ((scope, draft) in listOf(F.scope to F.draft, F.earlier to F.restricted))
                    sql.execSQL("INSERT INTO account_drafts (scope,noteId,encoded) VALUES (?,?,?)",
                        arrayOf<Any?>(scope.key, draft.noteId, draft.json()))
                sql.execSQL("INSERT INTO account_operations (scope,operationId,noteId,generation,baseVersion,encodedText) VALUES (?,?,?,?,?,?)",
                    arrayOf<Any?>(F.scope.key, F.operation.operationId, F.draft.noteId, F.operation.generation, F.operation.baseVersion, F.operation.text.json().toString()))
                sql.execSQL("INSERT INTO account_upload_control (scope,reason,retryAt,failures) VALUES (?,?,?,?)",
                    arrayOf<Any?>(F.scope.key, F.control.reason, F.control.retryAt, F.control.failures))
                sql.setTransactionSuccessful()
            } finally { sql.endTransaction() }
            assertEquals(F.draft, work.work().draft(F.scope.key, F.draft.noteId)!!.draft())
            assertEquals(F.operation, work.work().operation(F.scope.key, F.draft.noteId)!!.operation(F.scope))
            val nonce = UUID.randomUUID().toString()
            check(context.getSharedPreferences("upgrade-drill", 0).edit().putString("nonce", nonce).commit())
            properties.setProperty("nonce", nonce)
            properties.setProperty("uid", context.applicationInfo.uid.toString())
            properties.setProperty("key", F.digest(key))
            properties.setProperty("baseline", "8")
        } finally { notebook.close(); work.close(); key.fill(0) }
        val atomic = AtomicFile(marker); val output = atomic.startWrite()
        try { properties.store(output, "Synthetic signed APK upgrade"); output.fd.sync(); atomic.finishWrite(output) }
        catch (failure: Exception) { atomic.failWrite(output); throw failure }
    }
}
