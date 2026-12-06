package dev.rickd.gnotes.online

import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.sync.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private var clock = 1700000000000L
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { models.clear(); Dispatchers.resetMain() }
    private fun model(gateway: Gateway, store: Store, work: AccountWorkAccess? = null) = OnlineViewModel(gateway, dispatcher, now = { clock }, accountWork = work) { store }
        .also { models.put("online", it) }

    @Test fun verifiedLoginPromotesOnlyCompleteDownloadAndClearsCredentialArrays() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        val password = "synthetic password".toCharArray()
        val code = "123456".toCharArray()
        model.login("synthetic", password, code)
        assertTrue(model.state.value.busy)
        assertTrue(model.state.value.notes.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf(OnlineFixtures.note), model.state.value.notes)
        assertEquals(OnlineFixtures.session, model.state.value.session)
        assertTrue(password.all { it == '\u0000' } && code.all { it == '\u0000' })
    }
    @Test fun onlyCredentialSuccessNotSessionRestoreOrFailedMfaResumesSyncHolds() = runTest {
        val work = WorkAccessFixture()
        val restored = model(Gateway().apply { restore = true }, Store(), work)
        advanceUntilIdle(); restored.refresh(); advanceUntilIdle()
        assertEquals(0, work.authentications)
        val gateway = Gateway().apply { authenticated = false }
        val fresh = model(gateway, Store(), work); advanceUntilIdle()
        fresh.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        assertEquals(0, work.authentications)
        gateway.authenticated = true
        fresh.login("synthetic", "password".toCharArray(), "123456".toCharArray()); advanceUntilIdle()
        assertEquals(1, work.authentications)
    }

    @Test fun restoredSessionRevalidatesAndLoadsFreshSnapshotBeforeDisplayingNotes() = runTest {
        val gateway = Gateway().apply { restore = true }
        val store = Store().apply { rows.value = listOf(OnlineFixtures.note.copy(markdown = "Old cache")) }
        val model = model(gateway, store)
        assertTrue(model.state.value.notes.isEmpty())
        advanceUntilIdle()
        assertEquals(OnlineFixtures.session, model.state.value.session)
        assertEquals("Synthetic body", model.state.value.notes.single().markdown)
        assertEquals(1, gateway.downloads)
    }

    @Test fun offlineRestartKeepsSavedSignInForExplicitRetryAndShowsNoOldNotes() = runTest {
        val gateway = Gateway().apply { restore = true; sessionFailure = IOException("Offline") }
        val model = model(gateway, Store())
        advanceUntilIdle()
        assertTrue(model.state.value.resumePending)
        assertNull(model.state.value.session)
        assertTrue(model.state.value.notes.isEmpty())
        assertEquals(0, gateway.forgotten)
        gateway.sessionFailure = null
        model.retrySavedSession(); advanceUntilIdle()
        assertFalse(model.state.value.resumePending)
        assertEquals(OnlineFixtures.session, model.state.value.session)
        assertEquals(1, gateway.downloads)
    }

    @Test fun expiredRestoredSessionNeverPublishesCachedNotes() = runTest {
        val gateway = Gateway().apply { restore = true; sessionFailure = OnlineFailure("Expired", 401) }
        val store = Store().apply { rows.value = listOf(OnlineFixtures.note) }
        val model = model(gateway, store)
        advanceUntilIdle()
        assertNull(model.state.value.session)
        assertTrue(model.state.value.notes.isEmpty())
        assertTrue(store.rows.value.isEmpty())
        assertTrue(gateway.forgotten > 0)
    }

    @Test fun mfaRequiredDoesNotCreateSessionOrDownloadNotes() = runTest {
        val gateway = Gateway().apply { authenticated = false }
        val model = model(gateway, Store())
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf())
        advanceUntilIdle()
        assertNull(model.state.value.session)
        assertEquals(0, gateway.downloads)
        assertTrue(model.state.value.message!!.contains("Two-step"))
    }

    @Test fun interruptedUpdateRetainsOnlyLastCommittedCopyAndMarksItStale() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf())
        advanceUntilIdle()
        gateway.downloadFailure = IOException("Connection interrupted")
        val checked = model.state.value.lastCheckedAt
        clock += 1000
        model.refresh()
        advanceUntilIdle()
        assertEquals(listOf(OnlineFixtures.note), model.state.value.notes)
        assertEquals(listOf(OnlineFixtures.note), store.rows.value)
        assertEquals(checked, model.state.value.lastCheckedAt)
        assertTrue(model.state.value.updateFailed)
        assertNotNull(model.state.value.session)
    }

    @Test fun openingNowPrivateNotePurgesOldBodyAndNeverOpensAReadableEditor() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf())
        advanceUntilIdle()
        gateway.currentNote = OnlineFixtures.note.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
        model.select(OnlineFixtures.NOTE_ID)
        advanceUntilIdle()
        assertNull(model.state.value.selectedId)
        assertNull(store.rows.value.single().markdown)
        assertTrue(model.state.value.message!!.contains("private"))
    }

    @Test fun expiredSessionAndFailedRemoteLogoutStillHideAndClearOnlineNotes() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf())
        advanceUntilIdle()
        gateway.downloadFailure = OnlineFailure("Expired", 401)
        model.refresh(); advanceUntilIdle()
        assertNull(model.state.value.session)
        assertTrue(model.state.value.notes.isEmpty())
        assertTrue(gateway.forgotten > 0)
        gateway.downloadFailure = null
        model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        gateway.logoutFailure = IOException("Offline")
        model.logout(); advanceUntilIdle()
        assertNull(model.state.value.session)
        assertTrue(store.rows.value.isEmpty())
        assertTrue(model.state.value.message!!.contains("could not be confirmed"))
    }

    @Test fun foregroundPollingUpdatesOpenNoteAndPrivacyClosesItWithoutLosingItsGuard() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf())
        advanceUntilIdle()
        model.setVisible(true); runCurrent()
        model.select(OnlineFixtures.NOTE_ID); runCurrent()
        assertEquals(OnlineFixtures.NOTE_ID, model.state.value.selectedId)
        val edited = OnlineFixtures.note.copy(version = 10, markdown = "Latest website edit")
        gateway.nextRecords = listOf(edited)
        clock += 15000; advanceTimeBy(15000); runCurrent()
        assertEquals("Latest website edit", model.state.value.notes.single().markdown)
        assertEquals(OnlineFixtures.NOTE_ID, model.state.value.selectedId)
        gateway.nextRecords = listOf(edited.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList()))
        clock += 15000; advanceTimeBy(15000); runCurrent()
        assertNull(model.state.value.selectedId)
        assertNull(model.state.value.notes.single().markdown)
        model.setVisible(false)
        val requests = gateway.changesCalls
        advanceTimeBy(60000); runCurrent()
        assertEquals(requests, gateway.changesCalls)
        gateway.nextRecords = emptyList()
        model.setVisible(true); runCurrent()
        assertEquals(requests + 1, gateway.changesCalls)
        model.setVisible(false)
    }

    @Test fun failedCacheCommitNeverAdvancesCursorPastTheUncommittedPage() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        gateway.nextRecords = listOf(OnlineFixtures.note.copy(version = 10, markdown = "Uncommitted"))
        store.failReplace = true
        model.refresh(); advanceUntilIdle()
        assertEquals("Synthetic body", model.state.value.notes.single().markdown)
        store.failReplace = false
        model.refresh(); advanceUntilIdle()
        assertEquals(listOf("cursor-start", "cursor-start"), gateway.seenCursors)
        assertEquals("Uncommitted", model.state.value.notes.single().markdown)
        assertFalse(model.state.value.updateFailed)
    }

    @Test fun serverRateLimitPausesAutomaticChecksEvenWhenReaderIsReopened() = runTest {
        val gateway = Gateway()
        val model = model(gateway, Store())
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        gateway.downloadFailure = OnlineFailure("Wait", 429, 60)
        model.setVisible(true); runCurrent()
        assertEquals(1, gateway.changesCalls)
        model.setVisible(false)
        model.setVisible(true); runCurrent()
        assertEquals(1, gateway.changesCalls)
        clock += 60000; advanceTimeBy(60000); runCurrent()
        assertEquals(2, gateway.changesCalls)
        model.setVisible(false)
    }

    @Test fun privacyGuardSurvivesFailedDiskWriteAndRejectsOlderReadableContent() = runTest {
        val gateway = Gateway()
        val store = Store()
        val model = model(gateway, store)
        runCurrent()
        model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        gateway.nextRecords = listOf(OnlineFixtures.note.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList()))
        store.failReplace = true
        model.refresh(); advanceUntilIdle()
        assertNull(model.state.value.notes.single().markdown)
        store.failReplace = false
        gateway.currentNote = OnlineFixtures.note // Simulate an older readable response after the lock.
        model.select(OnlineFixtures.NOTE_ID); advanceUntilIdle()
        assertNull(model.state.value.selectedId)
        assertTrue(model.state.value.notes.isEmpty())
    }

    @Test fun pendingWorkRequiresExplicitSignOutAndIsPausedBeforeCredentialsAreCleared() = runTest {
        val gateway = Gateway(); val work = WorkAccessFixture(); val model = model(gateway, Store(), work)
        runCurrent(); model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        assertEquals(work.partitions, model.state.value.accountWork)
        model.logout(); advanceUntilIdle()
        assertTrue(model.state.value.signOutPrompt); assertNotNull(model.state.value.session)
        assertEquals(0, work.pauses); assertEquals(0, gateway.forgotten)
        model.cancelSignOut(); assertNotNull(model.state.value.session)
        model.logout(); advanceUntilIdle(); model.confirmSignOut(); advanceUntilIdle()
        assertEquals(1, work.pauses); assertNull(model.state.value.session)
        assertTrue(model.state.value.accountWork.isEmpty()); assertTrue(gateway.forgotten > 0)
    }
    @Test fun unknownPendingWorkRequiresDisclosureButStillAllowsPreservingSignOut() = runTest {
        val gateway = Gateway(); val work = WorkAccessFixture().apply { inspectFailure = IOException("Offline") }
        val model = model(gateway, Store(), work)
        runCurrent(); model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        assertTrue(model.state.value.workCheckFailed); assertFalse(model.state.value.notes.isEmpty())
        model.logout(); advanceUntilIdle(); assertTrue(model.state.value.signOutPrompt)
        model.confirmSignOut(); advanceUntilIdle(); assertNull(model.state.value.session); assertEquals(1, work.pauses)
    }
    @Test fun emptyWorkSignsOutWithoutAnExtraPromptAndRefreshCannotRaceConfirmation() = runTest {
        val gateway = Gateway(); val work = WorkAccessFixture(); val model = model(gateway, Store(), work)
        runCurrent(); model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        model.logout(); advanceUntilIdle(); val calls = gateway.changesCalls
        model.refresh(); advanceUntilIdle(); assertEquals(calls, gateway.changesCalls)
        model.cancelSignOut(); work.partitions = emptyList()
        model.logout(); advanceUntilIdle(); assertFalse(model.state.value.signOutPrompt); assertNull(model.state.value.session)
    }
    @Test fun accountLifecycleAuthFailureCannotPublishDownloadedNotes() = runTest {
        val work = WorkAccessFixture().apply { inspectFailure = OnlineFailure("Expired", 401) }
        val gateway = Gateway(); val model = model(gateway, Store(), work)
        runCurrent(); model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        assertNull(model.state.value.session); assertTrue(model.state.value.notes.isEmpty()); assertTrue(gateway.forgotten > 0)
    }

    @Test fun retainedRecoveryFilesAreDisclosedEvenWithoutActiveAccountDrafts() = runTest {
        val work = WorkAccessFixture().apply {
            partitions = emptyList()
            retained = listOf(RecoveryStageSummary(stageId, OnlineFixtures.session.accountId, OnlineFixtures.session.epoch, 1, 1, 0))
        }
        val gateway = Gateway(); val model = model(gateway, Store(), work)
        runCurrent(); model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        assertEquals(1, model.state.value.retainedRecoveryFiles)
        model.logout(); advanceUntilIdle(); assertTrue(model.state.value.signOutPrompt)
        model.confirmSignOut(); advanceUntilIdle(); assertEquals(1, work.retained.size)
    }

    @Test fun offlineRestartShowsOnlyScopedDraftEntryAndRefreshRequiresFreshSnapshot() = runTest {
        val gateway = Gateway().apply {
            restore = true; sessionFailure = IOException("Offline restart")
            offlineIdentity = OnlineFixtures.session.copy(csrf = "")
        }
        val store = Store().apply { rows.value = listOf(OnlineFixtures.note) }
        val model = model(gateway, store); advanceUntilIdle()
        assertTrue(model.state.value.offline); assertTrue(model.state.value.notes.isEmpty())
        assertEquals(OnlineFixtures.session.accountId, model.state.value.session!!.accountId)
        assertEquals(0, gateway.downloads)
        gateway.sessionFailure = null; model.refresh(); advanceUntilIdle()
        assertFalse(model.state.value.offline); assertFalse(model.state.value.resumePending)
        assertEquals(listOf(OnlineFixtures.note), model.state.value.notes)
        assertEquals(1, gateway.downloads)
    }
    @Test fun expiredOfflineContextAndExplicitDenialCannotFallBackToOldCache() = runTest {
        val gateway = Gateway().apply {
            restore = true; sessionFailure = IOException("Offline")
            offlineIdentity = OnlineFixtures.session.copy(csrf = "")
        }
        val model = model(gateway, Store()); advanceUntilIdle(); assertTrue(model.state.value.offline)
        gateway.offlineIdentity = null; model.refresh(); advanceUntilIdle()
        assertNull(model.state.value.session); assertTrue(model.state.value.notes.isEmpty())
        gateway.offlineIdentity = OnlineFixtures.session.copy(csrf = "")
        gateway.sessionFailure = OnlineFailure("Revoked", 401)
        model.retrySavedSession(); advanceUntilIdle()
        assertNull(model.state.value.session); assertFalse(model.state.value.offline)
        assertNull(gateway.offlineIdentity)
    }
    @Test fun failedRestrictionPersistenceRevokesOfflineCredentialsAndHidesOldContent() = runTest {
        val gateway = Gateway()
        val work = WorkAccessFixture()
        val model = model(gateway, Store(), work); advanceUntilIdle()
        model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        gateway.offlineIdentity = OnlineFixtures.session.copy(csrf = "")
        work.observationFailure = IOException("Disk unavailable")
        gateway.nextRecords = listOf(OnlineFixtures.note.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList()))
        model.refresh(); advanceUntilIdle()
        assertNull(model.state.value.session); assertTrue(model.state.value.notes.isEmpty())
        assertNull(gateway.offlineIdentity); assertTrue(gateway.forgotten > 0)
    }
    @Test fun retainedBufferAloneRequiresPreservingSignOutDisclosure() = runTest {
        val gateway = Gateway(); val work = WorkAccessFixture().apply {
            partitions = listOf(AccountPartitionSummary(AccountScope.from(OnlineFixtures.session), WorkSummary(1, 0, 0, 0, 0, false, 1)))
        }
        val model = model(gateway, Store(), work); advanceUntilIdle()
        model.login("synthetic", "password".toCharArray(), charArrayOf()); advanceUntilIdle()
        model.logout(); advanceUntilIdle()
        assertTrue(model.state.value.signOutPrompt); assertEquals(0, gateway.forgotten)
        model.confirmSignOut(); advanceUntilIdle(); assertEquals(1, work.pauses)
    }

    private class Store : OnlineStore {
        val rows = MutableStateFlow<List<OnlineNote>>(emptyList())
        var failReplace = false
        override suspend fun clear() { rows.value = emptyList() }
        override suspend fun replace(session: OnlineSession, notes: List<OnlineNote>) {
            if (failReplace) throw IOException("Failed commit")
            rows.value = notes
        }
        override fun observe(session: OnlineSession): Flow<List<OnlineNote>> = rows
    }
    private class Gateway : OnlineGateway {
        var offlineIdentity: OnlineSession? = null
        override fun offlineSession() = offlineIdentity
        var restore = false
        override fun restoreSession() = restore
        var authenticated = true
        var downloads = 0
        var forgotten = 0
        var downloadFailure: Exception? = null
        var logoutFailure: Exception? = null
        var currentNote = OnlineFixtures.note
        var changesCalls = 0
        val seenCursors = mutableListOf<String>()
        var nextRecords = emptyList<OnlineNote>()
        override fun forgetSession() { forgotten++; offlineIdentity = null }
        override fun login(username: String, password: CharArray, code: CharArray) = authenticated
        var sessionFailure: Exception? = null
        override fun session(): OnlineSession { sessionFailure?.let { throw it }; return OnlineFixtures.session }
        override fun download(session: OnlineSession, progress: (Int) -> Unit): List<OnlineNote> {
            downloads++
            downloadFailure?.let { throw it }
            return listOf(OnlineFixtures.note)
        }
        override fun readNote(session: OnlineSession, id: String) = currentNote
        override fun snapshot(session: OnlineSession) = OnlineSnapshot(download(session) {}, "cursor-start")
        override fun changes(session: OnlineSession, cursor: String): OnlineChanges {
            changesCalls++
            seenCursors += cursor
            downloadFailure?.let { throw it }
            return OnlineChanges(nextRecords, "cursor-$changesCalls", false)
        }
        override fun logout(session: OnlineSession) { logoutFailure?.let { throw it } }
    }
}
