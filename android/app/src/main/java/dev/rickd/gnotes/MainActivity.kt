package dev.rickd.gnotes

import android.os.Bundle
import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.rickd.gnotes.data.NotebookDatabase
import dev.rickd.gnotes.data.RoomNotesRepository
import dev.rickd.gnotes.security.DeviceDatabaseKey
import dev.rickd.gnotes.ui.GNotesApp
import dev.rickd.gnotes.ui.NotebookViewModel
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.sync.*
import java.io.File
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val mobileApi get() = api(applicationContext)
    companion object {
        private var processApi: MobileApi? = null
        @Synchronized private fun api(context: Context): MobileApi = processApi ?: MobileApi(
            sessions = dev.rickd.gnotes.security.EncryptedSessionStore(context.applicationContext)
        ).also { processApi = it }
    }
    private val accountAccess by lazy {
        val context = applicationContext
        val notebookModel = notebook
        suspend fun openWork(): AccountWorkDatabase {
            val secret = DeviceDatabaseKey(context).loadOrCreate()
            try {
                val database = AccountWorkDatabase.open(context, secret)
                try { database.openHelper.writableDatabase; return database }
                catch (failure: Exception) { database.close(); throw failure }
            } finally { secret.fill(0) }
        }
        ExistingAccountWorkAccess(MobileUploadClient(mobileApi), createForRecovery = { openWork() },
            copyLocal = { source, text -> notebookModel.recoverAccountCopy(source, text.title, text.markdown) },
            buffers = dev.rickd.gnotes.security.EncryptedEditorBuffers(context, { DeviceDatabaseKey(context).loadOrCreate() })) {
            val file = context.getDatabasePath(AccountWorkDatabase.NAME)
            if (!file.exists()) {
                check(!File(file.path + "-wal").exists() && !File(file.path + "-shm").exists()) { "Account recovery files require attention" }
                null
            } else openWork()
        }
    }
    private val accountRecovery by viewModels<AccountWorkViewModel> {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountWorkViewModel(checkNotNull(online.accountWorkAccess)) as T
        }
    }
    private val accountEditor by viewModels<AccountEditorViewModel> {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountEditorViewModel(accountAccess.editorAccess()) as T
        }
    }
    private val online by viewModels<OnlineViewModel> {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val context = applicationContext
                return OnlineViewModel(gateway = mobileApi, accountWork = accountAccess) {
                    withContext(Dispatchers.IO) {
                        val secret = DeviceDatabaseKey(context).loadOrCreate()
                        try {
                            val database = OnlineDatabase.open(context, secret)
                            try {
                                database.openHelper.writableDatabase
                                RoomOnlineStore(database)
                            } catch (failure: Exception) { database.close(); throw failure }
                        } finally { secret.fill(0) }
                    }
                } as T
            }
        }
    }
    private val notebook by viewModels<NotebookViewModel> {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val context = applicationContext
                return NotebookViewModel {
                    withContext(Dispatchers.IO) {
                        val secret = DeviceDatabaseKey(context).loadOrCreate()
                        try {
                            val database = NotebookDatabase.open(context, secret)
                            try {
                                // Verify key/schema before presenting an editable notebook.
                                database.openHelper.writableDatabase
                                RoomNotesRepository(database)
                            } catch (failure: Exception) {
                                database.close()
                                throw failure
                            }
                        } finally {
                            secret.fill(0)
                        }
                    }
                } as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            var showOnline by rememberSaveable { mutableStateOf(false) }
            if (showOnline) OnlineScreen(online, accountRecovery, accountEditor) { showOnline = false }
            else GNotesApp(notebook) { showOnline = true }
        }
    }
}
