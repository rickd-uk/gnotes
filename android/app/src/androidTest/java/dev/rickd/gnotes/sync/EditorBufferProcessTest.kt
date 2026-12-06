package dev.rickd.gnotes.sync

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import dev.rickd.gnotes.testing.EditorBufferProbeService as Probe
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

class EditorBufferProcessTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun killedAfterBufferCommitRecoversNewestTextWithoutLosingFrozenRequest() = exercise("staged")
    @Test fun killedAfterDraftCommitConsumesBufferWithoutRepeatingGeneration() = exercise("committed")
    private fun exercise(phase: String) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString(); val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val directory = File(context.noBackupFilesDir, Probe.directoryName(id)); val marker = File(context.noBackupFilesDir, Probe.markerName(id))
        var db: AccountWorkDatabase? = null
        try {
            compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            context.startService(Intent(context, Probe::class.java).putExtra("fixture", id).putExtra("key", key).putExtra("phase", phase))
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            compose.waitUntil(15000) { marker.exists() && manager.runningAppProcesses.orEmpty().none { it.processName == context.packageName + ":bufferProbe" } }
            assertEquals(phase, marker.readText())
            val database = AccountWorkDatabase.open(context, key, Probe.databaseName(id)); db = database
            val session = OnlineSession(Probe.SCOPE.accountId, Probe.SCOPE.epoch, "Synthetic probe", "synthetic_csrf_token", setOf("read", "create", "edit"))
            val client = object : AccountUploadClient {
                override suspend fun session() = session
                override suspend fun read(session: OnlineSession, id: String): OnlineNote = throw OnlineFailure("Unsent create", 404, code = "note_unavailable")
                override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Probe recovery must not upload")
            }
            val frozen = database.work().operation(Probe.SCOPE.key, id)!!.operation(Probe.SCOPE)
            val buffers = EncryptedEditorBuffers(context, { key.copyOf() }, Probe.directoryName(id))
            val access = RoomAccountEditorAccess(client, buffers = buffers) { database }
            val recovered = access.open(session, id)
            assertTrue(recovered.restored); assertEquals(Probe.TEXT, recovered.text); assertEquals(2L, recovered.generation)
            assertEquals(frozen, database.work().operation(Probe.SCOPE.key, id)!!.operation(Probe.SCOPE))
            assertNull(buffers.read(Probe.SCOPE, id))
            assertEquals(2L, access.open(session, id).generation)
        } finally {
            db?.close(); context.deleteDatabase(Probe.databaseName(id)); directory.deleteRecursively(); marker.delete(); key.fill(0)
        }
    }
}
