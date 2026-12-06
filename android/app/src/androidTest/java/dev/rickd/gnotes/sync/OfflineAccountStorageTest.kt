package dev.rickd.gnotes.sync

import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.EncryptedSessionStore
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

class OfflineAccountStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = OnlineFixtures.session.copy(capabilities = setOf("read", "create", "edit"))
    private val scope = AccountScope.from(session)
    private val name = "test-offline-${UUID.randomUUID()}.db"
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)
    private lateinit var db: AccountWorkDatabase
    private var clock = System.currentTimeMillis()
    private var grantAt = clock
    private var offline = false
    private var revoked = false
    private var afterRead = false
    private var identity = session
    private var remote = OnlineFixtures.note
    private val client = object : AccountUploadClient {
        override suspend fun session(): OnlineSession { if (offline) throw IOException("Offline"); return identity }
        override suspend fun offlineSession(): OnlineSession? = if (revoked) null else runCatching {
            OfflineAccount(session.epoch, session.username, session.capabilities, grantAt).session(session.accountId, clock)
        }.getOrNull()
        override suspend fun read(session: OnlineSession, id: String): OnlineNote {
            if (offline) throw IOException("Offline")
            if (id != remote.id) throw OnlineFailure("Missing", 404, code = "note_unavailable")
            if (afterRead) offline = true
            return remote
        }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Offline editing must never upload")
    }
    private fun access() = RoomAccountEditorAccess(client, now = { clock }) { db }
    @Before fun setup() { db = AccountWorkDatabase.open(context, key, name) }
    @After fun cleanup() { db.close(); context.deleteDatabase(name); key.fill(0) }

    @Test fun offlineCreateAndReopenPreserveTextTagsAndFirstFrozenRequestAcrossDatabaseRestart() = runBlocking {
        offline = true
        val draft = access().open(session, null)
        assertTrue(draft.offline); assertNull(db.work().operation(scope.key, draft.id))
        val first = access().save(draft, DraftText("First", "First saved offline", listOf("tag")))
        val frozen = db.work().operation(scope.key, draft.id)!!.operation(scope)
        val latest = access().save(first, DraftText("Latest", "Newest offline text", listOf("tag")))
        db.close(); db = AccountWorkDatabase.open(context, key, name)
        val reopened = access().open(session, draft.id)
        assertTrue(reopened.offline); assertEquals(latest.text, reopened.text)
        assertTrue(access().check(session, reopened))
        assertEquals(listOf(draft.id), access().drafts(session).map { it.id })
        assertEquals(frozen, db.work().operation(scope.key, draft.id)!!.operation(scope))
        assertTrue(runCatching { access().synchronize(session, draft.id) }.isFailure)
    }
    @Test fun cleanSavedNoteReopensOfflineButKnownPrivacyRetainsTextAndBlocksReopening() = runBlocking {
        val first = access().open(session, remote.id)
        offline = true
        assertEquals(listOf(first.id), access().drafts(session).map { it.id })
        val loaded = access().open(session, first.id)
        val saved = access().save(loaded, DraftText("Phone", "Private phone edits", listOf("tag")))
        val frozen = db.work().operation(scope.key, first.id)!!.operation(scope)
        offline = false; remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
        assertTrue(runCatching { access().check(session, saved) }.isFailure)
        offline = true
        assertTrue(runCatching { access().open(session, first.id) }.isFailure)
        assertTrue(access().drafts(session).isEmpty())
        assertEquals(saved.text, db.work().draft(scope.key, first.id)!!.draft().text)
        assertEquals(frozen, db.work().operation(scope.key, first.id)!!.operation(scope))
    }
    @Test fun failureAfterPrivateResponseRevokesPerNotePermissionBeforeAnyOfflineFallback() = runBlocking {
        val first = access().open(session, remote.id)
        remote = remote.copy(version = 10, kind = "private", title = null, markdown = null, tags = emptyList())
        afterRead = true
        assertTrue(runCatching { access().check(session, first) }.isFailure)
        assertEquals(0, db.work().draft(scope.key, first.id)!!.draft().offlineVerifiedAt)
        assertTrue(runCatching { access().open(session, first.id) }.isFailure)
    }
    @Test fun offlineCannotActivateAnotherDatasetOrOpenUnverifiedLegacyDrafts() = runBlocking {
        db.work().activate(scope); db.work().beginEdit(scope, remote)
        offline = true
        assertTrue(runCatching { access().open(session, remote.id) }.isFailure)
        val next = scope.copy(epoch = UUID.randomUUID().toString())
        db.work().activate(next)
        assertTrue(runCatching { access().open(session, null) }.isFailure)
        assertEquals("quarantined", db.work().partition(scope.key)!!.state)
        assertEquals("active", db.work().partition(next.key)!!.state)
    }
    @Test fun globalRenewalCannotExtendAnOldNotePermissionAndRevocationStopsOfflineSaving() = runBlocking {
        val first = access().open(session, remote.id)
        val started = clock
        offline = true; clock += OfflineAccount.WINDOW - 1000; grantAt = clock
        val saved = access().open(session, first.id)
        clock = started + OfflineAccount.WINDOW
        assertTrue(runCatching { access().open(session, first.id) }.isFailure)
        assertTrue(runCatching { access().save(saved, DraftText("Expired", "Must not save", emptyList())) }.isFailure)
        clock = started; grantAt = started; revoked = true
        assertTrue(runCatching { access().open(session, null) }.isFailure)
        assertTrue(runCatching { access().save(saved, DraftText("Revoked", "Must not save", emptyList())) }.isFailure)
        assertEquals(first.text, db.work().draft(scope.key, first.id)!!.draft().text)
    }
    @Test fun readerSnapshotAbsenceRevokesKnownNotesButKeepsNeverUploadedCreates() = runBlocking {
        val known = access().open(session, remote.id)
        val local = access().open(session, null)
        db.work().observeAccountPage(scope, emptyList(), complete = true, now = clock)
        offline = true
        assertTrue(runCatching { access().open(session, known.id) }.isFailure)
        assertTrue(access().open(session, local.id).offline)
    }
    @Test fun encryptedCredentialAndDatabaseReopenTogetherAllowOfflineStartupAndLogoutRevokesIt() = runBlocking {
        val credentialName = "test-offline-credential-${UUID.randomUUID()}"
        val store = EncryptedSessionStore(context, credentialName, credentialName)
        val transport = MobileTransport { _, _, _, _, _ -> throw IOException("Offline process restart") }
        try {
            store.save(SavedSession("synthetic_offline_cookie_123456", session.accountId, clock + 60000,
                OfflineAccount(session.epoch, session.username, session.capabilities, clock)))
            var api = MobileApi(transport, store) { clock }
            assertTrue(api.restoreSession())
            var editor = RoomAccountEditorAccess(MobileUploadClient(api), now = { clock }) { db }
            val first = editor.open(api.offlineSession()!!, null)
            val saved = editor.save(first, DraftText("Restart", "Persisted through offline restart", emptyList()))
            db.close(); db = AccountWorkDatabase.open(context, key, name)
            api = MobileApi(transport, EncryptedSessionStore(context, credentialName, credentialName)) { clock }
            assertTrue(api.restoreSession())
            editor = RoomAccountEditorAccess(MobileUploadClient(api), now = { clock }) { db }
            assertEquals(saved.text, editor.open(api.offlineSession()!!, first.id).text)
            api.forgetSession()
            assertTrue(runCatching { editor.open(session, first.id) }.isFailure)
            assertEquals(saved.text, db.work().draft(scope.key, first.id)!!.draft().text)
        } finally { store.clear() }
    }
}
