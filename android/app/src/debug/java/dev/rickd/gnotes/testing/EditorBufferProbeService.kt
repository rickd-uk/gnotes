package dev.rickd.gnotes.testing

import android.app.Service
import android.content.Intent
import android.os.IBinder
import dev.rickd.gnotes.security.EncryptedEditorBuffers
import dev.rickd.gnotes.sync.*
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking

/** Debug-only, nonexported, isolated process. Only writes named synthetic fixtures with a supplied test key. */
class EditorBufferProbeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val request = requireNotNull(intent)
        val id = UUID.fromString(request.getStringExtra("fixture")).toString()
        val key = requireNotNull(request.getByteArrayExtra("key")).also { require(it.size == 32) }
        val phase = request.getStringExtra("phase").also { require(it in setOf("staged", "committed")) }
        runBlocking {
            val db = AccountWorkDatabase.open(applicationContext, key, databaseName(id))
            val dao = db.work(); dao.activate(SCOPE)
            val initial = dao.create(SCOPE, id, DraftText("Synthetic anchor", "Synthetic original", listOf("anchor")))
            val draft = AccountEditDraft(SCOPE, id, initial.generation, initial.text, initial.baseVersion)
            val buffers = EncryptedEditorBuffers(applicationContext, { key.copyOf() }, directoryName(id))
            buffers.stage(draft, TEXT)
            if (phase == "committed") dao.saveEditor(SCOPE, id, draft.generation, draft.baseVersion, TEXT)
            FileOutputStream(File(noBackupFilesDir, markerName(id))).use { it.write(phase!!.toByteArray()); it.fd.sync() }
            // Deliberately leave SQLCipher open. The next process must reopen its committed WAL and buffer.
            stopSelf(startId)
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        return START_NOT_STICKY
    }
    companion object {
        val SCOPE = AccountScope("81000000-0000-4000-8000-000000000001", "82000000-0000-4000-8000-000000000002")
        val TEXT = DraftText("Synthetic interrupted editor", "Latest synthetic Markdown 東京", listOf("kept", "tag"))
        fun databaseName(id: String) = "test-buffer-probe-$id.db"
        fun directoryName(id: String) = "test-buffer-probe-$id"
        fun markerName(id: String) = "test-buffer-probe-$id.ready"
    }
}
