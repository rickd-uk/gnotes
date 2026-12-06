package dev.rickd.gnotes.online

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SavedSessionTest {
    private val clock = 1700000000000L
    private val cookie = "synthetic_cookie_123456789"
    private class Store : SessionStore {
        var saved: SavedSession? = null
        override fun load() = saved
        override fun save(session: SavedSession) { saved = session }
        override fun clear() { saved = null }
    }
    private fun reply(body: String, status: Int = 200, login: Boolean = false) = HttpReply(status,
        buildMap {
            put("Content-Type", listOf("application/json"))
            if (login) put("Set-Cookie", listOf("gnotes_session=$cookie; Path=/; Secure; Max-Age=604800"))
        }, body.toByteArray())

    @Test fun loginPersistsOnlyAfterIdentityVerificationAndRestartRevalidates() {
        val store = Store()
        val sent = mutableListOf<String?>()
        val transport = MobileTransport { _, path, _, token, _ ->
            sent += token
            reply(if (path == "/api/auth/login") "{}" else OnlineFixtures.sessionJson.toString(), login = path == "/api/auth/login")
        }
        val api = MobileApi(transport, store) { clock }
        assertTrue(api.login("user", "secret".toCharArray(), charArrayOf()))
        assertNull(store.saved)
        api.session()
        assertEquals(OnlineFixtures.session.accountId, store.saved!!.accountId)
        val restarted = MobileApi(transport, store) { clock + 1000 }
        assertTrue(restarted.restoreSession())
        assertEquals(OnlineFixtures.session, restarted.session())
        assertEquals(cookie, sent.last())
        restarted.forgetSession()
        assertFalse(MobileApi(transport, store) { clock }.restoreSession())
    }

    @Test fun expiredOrRevokedSessionIsDiscardedWithoutSendingExpiredCookie() {
        val store = Store().apply { saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock) }
        var requests = 0
        val transport = MobileTransport { _, _, _, _, _ -> requests++; reply("{}", 401) }
        val api = MobileApi(transport, store) { clock }
        assertFalse(api.restoreSession()); assertEquals(0, requests); assertNull(store.saved)
        store.saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock + 10000)
        assertTrue(api.restoreSession())
        assertThrows(OnlineFailure::class.java) { api.session() }
        assertNull(store.saved)
    }

    @Test fun changedAccountCannotReuseSavedIdentityAndFailedLogoutClearsCookie() {
        val store = Store().apply { saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock + 10000) }
        val changed = JsonObject(OnlineFixtures.sessionJson + ("account_id" to JsonPrimitive("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")))
        val api = MobileApi(MobileTransport { _, _, _, _, _ -> reply(changed.toString()) }, store) { clock }
        assertTrue(api.restoreSession())
        assertThrows(OnlineFailure::class.java) { api.session() }; assertNull(store.saved)
        store.saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock + 10000)
        val offline = MobileApi(MobileTransport { _, _, _, _, _ -> throw java.io.IOException() }, store) { clock }
        assertTrue(offline.restoreSession())
        assertThrows(java.io.IOException::class.java) { offline.logout(OnlineFixtures.session) }
        assertNull(store.saved)
    }
    @Test fun verifiedOfflineContextSurvivesRestartButCannotExtendItsWindowOrSurviveLogout() {
        val store = Store(); var time = clock
        var online = true
        val transport = MobileTransport { _, path, _, _, _ ->
            if (!online) throw java.io.IOException("Offline")
            reply(if (path == "/api/auth/login") "{}" else OnlineFixtures.sessionJson.toString(), login = path == "/api/auth/login")
        }
        val api = MobileApi(transport, store) { time }
        api.login("user", "secret".toCharArray(), charArrayOf()); assertNull(api.offlineSession())
        api.session(); assertEquals(clock, store.saved!!.offline!!.verifiedAt)
        online = false; time += 1000
        val restarted = MobileApi(transport, store) { time }
        assertTrue(restarted.restoreSession()); assertEquals(OnlineFixtures.session.accountId, restarted.offlineSession()!!.accountId)
        assertEquals("", restarted.offlineSession()!!.csrf)
        assertThrows(java.io.IOException::class.java) { restarted.session() }
        assertEquals(clock, store.saved!!.offline!!.verifiedAt)
        time = clock + OfflineAccount.WINDOW
        assertNull(restarted.offlineSession()); assertNotNull(store.saved) // Online sign-in is still valid.
        time = clock - 1; assertNull(restarted.offlineSession())
        time = clock + 1000; restarted.forgetSession(); assertNull(restarted.offlineSession()); assertNull(store.saved)
    }
    @Test fun legacyCredentialsHaveNoOfflineGrantUntilSuccessfulVerification() {
        val store = Store().apply { saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock + 60000) }
        val api = MobileApi(MobileTransport { _, _, _, _, _ -> reply(OnlineFixtures.sessionJson.toString()) }, store) { clock }
        assertTrue(api.restoreSession()); assertNull(api.offlineSession())
        api.session(); assertEquals(OnlineFixtures.session.epoch, api.offlineSession()!!.epoch)
    }
    @Test fun definitiveDenialRevokesOfflineContextWithoutCredentialRetry() {
        val grant = OfflineAccount(OnlineFixtures.session.epoch, "Synthetic", setOf("read", "edit"), clock)
        val store = Store().apply { saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock + 60000, grant) }
        var requests = 0
        val api = MobileApi(MobileTransport { _, _, _, _, _ -> requests++; reply("{}", 403) }, store) { clock }
        api.restoreSession(); assertNotNull(api.offlineSession())
        assertThrows(OnlineFailure::class.java) { api.session() }
        assertNull(api.offlineSession()); assertNull(store.saved!!.offline); assertEquals(1, requests)
    }
    @Test fun cachedOfflineContextCannotOutliveCredentialDeletionOrAnotherAccountSignIn() {
        val grant = OfflineAccount(OnlineFixtures.session.epoch, "Synthetic", setOf("read", "edit"), clock)
        val store = Store().apply { saved = SavedSession(cookie, OnlineFixtures.session.accountId, clock + 60000, grant) }
        val api = MobileApi(MobileTransport { _, _, _, _, _ -> throw java.io.IOException() }, store) { clock }
        api.restoreSession(); assertNotNull(api.offlineSession())
        store.clear(); assertNull(api.offlineSession())
        store.saved = SavedSession("different_cookie_123456789", "90000000-0000-4000-8000-000000000009", clock + 60000, grant)
        assertNull(api.offlineSession())
    }
}
