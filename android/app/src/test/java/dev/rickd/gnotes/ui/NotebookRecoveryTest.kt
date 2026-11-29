package dev.rickd.gnotes.ui

import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.data.*
import dev.rickd.gnotes.security.RecoveryFixtures
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotebookRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }

    private fun model(repo: Repository) = NotebookViewModel(dispatcher) { repo }.also { store.put("notes", it) }

    @Test fun exportIsAcknowledgedOnlyAfterMatchingReadBackAndPasswordIsCleared() = runTest {
        val model = model(Repository())
        runCurrent()
        val document = Document()
        model.requestRecovery(RecoveryAction.BACKUP, document)
        val secret = RecoveryFixtures.PASSWORD.toCharArray()
        model.runRecovery(secret)
        assertTrue(model.state.value.recoveryBusy)
        model.create()
        assertNull(model.state.value.editor)
        advanceUntilIdle()
        assertTrue(model.state.value.recoveryMessage!!.contains("saved and verified: 1 notes"))
        assertTrue(secret.all { it == '\u0000' })
        assertFalse(model.state.value.recoveryBusy)
    }

    @Test fun providerWriteOrReadBackFailureCannotReportSuccessfulBackup() = runTest {
        val model = model(Repository())
        runCurrent()
        for (document in listOf(Document(failWrite = true), Document(corruptReadBack = true))) {
            model.requestRecovery(RecoveryAction.BACKUP, document)
            model.runRecovery(RecoveryFixtures.PASSWORD.toCharArray())
            advanceUntilIdle()
            assertTrue(model.state.value.recoveryMessage!!.contains("could not be confirmed"))
            assertFalse(model.state.value.recoveryBusy)
        }
    }

    @Test fun failedAuthenticationNeverCallsImportAndValidRestoreKeepsExistingNotes() = runTest {
        val repository = Repository()
        val model = model(repository)
        runCurrent()
        val document = Document().apply { bytes = RecoveryFixtures.archive() }
        model.requestRecovery(RecoveryAction.RESTORE, document)
        model.runRecovery("Wrong password for archive".toCharArray())
        advanceUntilIdle()
        assertEquals(0, repository.imports)
        assertEquals(1, repository.notes.value.size)
        assertTrue(model.state.value.recoveryMessage!!.contains("Restore failed"))
        model.requestRecovery(RecoveryAction.RESTORE, document)
        model.runRecovery(RecoveryFixtures.PASSWORD.toCharArray())
        advanceUntilIdle()
        assertEquals(1, repository.imports)
        assertEquals(2, repository.notes.value.size)
        assertEquals(2, repository.notes.value.map { it.id }.toSet().size)
    }

    @Test fun backupIsUnavailableWhileAnEditorCouldHaveUnsavedText() = runTest {
        val model = model(Repository())
        runCurrent()
        model.create()
        model.requestRecovery(RecoveryAction.BACKUP, Document())
        assertNull(model.state.value.recoveryRequest)
    }

    private class Document(val failWrite: Boolean = false, val corruptReadBack: Boolean = false) : RecoveryDocument {
        var bytes = byteArrayOf()
        override fun read() = ByteArrayInputStream(if (corruptReadBack) byteArrayOf(1,2) else bytes)
        override fun write(archive: ByteArray) {
            if (failWrite) throw IOException("Provider failed")
            bytes = archive.copyOf()
        }
    }

    private class Repository : NotesRepository {
        override val notes = MutableStateFlow(listOf(RecoveryFixtures.note))
        var imports = 0
        override suspend fun save(note: LocalNote) { notes.value = notes.value + note }
        override suspend fun restoreCopies(notes: List<LocalNote>): Int {
            imports++
            this.notes.value += notes.map { it.copy(id = UUID.randomUUID().toString(), generation = 0) }
            return notes.size
        }
    }
}
