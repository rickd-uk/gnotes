package dev.rickd.gnotes.online

import java.io.ByteArrayInputStream
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.Base64
import javax.net.ssl.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LiveMobileIntegrationTest {
    @Test fun realGoServerSupportsMfaRecoveryCodesAndSafePaginatedDownloads() {
        val origin = System.getenv("GNOTES_ANDROID_TEST_URL")
        assumeTrue("Run through TestAndroidClientIntegration", origin != null)
        require(origin!!.startsWith("https://127.0.0.1:"))
        val certificate = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(
            Base64.getDecoder().decode(System.getenv("GNOTES_ANDROID_TEST_CERT"))))
        val trust = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null); setCertificateEntry("synthetic-fixture", certificate) }
        val managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trust) }
        val tls = SSLContext.getInstance("TLS").apply { init(null, managers.trustManagers, null) }
        val transport = MobileTransport { method, path, body, cookie, csrf ->
            // Test-only origin and trust context; never modifies global TLS validation.
            val connection = URL(origin + path).openConnection() as HttpsURLConnection
            connection.sslSocketFactory = tls.socketFactory
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.connectTimeout = 10000; connection.readTimeout = 10000
            if (cookie != null) connection.setRequestProperty("Cookie", "gnotes_session=$cookie")
            if (csrf != null) connection.setRequestProperty("X-CSRF-Token", csrf)
            try {
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body) }
                }
                val status = connection.responseCode
                val input = if (status in 200..299) connection.inputStream else connection.errorStream
                HttpReply(status, connection.headerFields.filterKeys { it != null }, input?.use { it.readBytes() } ?: byteArrayOf())
            } finally { connection.disconnect() }
        }
        val saved = object : SessionStore {
            var value: SavedSession? = null
            override fun load() = value
            override fun save(session: SavedSession) { value = session }
            override fun clear() { value = null }
        }
        var api = MobileApi(transport, saved)
        val password = "Synthetic Android password".toCharArray()
        assertFalse(api.login("rick", password, charArrayOf()))
        val code = MobileProtocol.objectFrom(transport.request("GET", "/__fixture/totp", null, null, null).body)
            .getValue("code").jsonPrimitive.content
        assertTrue(api.login("rick", password, code.toCharArray()))
        val session = api.session()
        assertNotNull(saved.value)
        api = MobileApi(transport, saved)
        assertTrue(api.restoreSession())
        assertEquals(session, api.session())
        val snapshot = api.snapshot(session)
        val notes = snapshot.notes
        assertEquals(205, notes.size)
        assertEquals(2, notes.count { it.kind == "private" })
        assertTrue(notes.filter { it.kind == "private" }.all { it.title == null && it.markdown == null && it.tags.isEmpty() })
        assertTrue(notes.any { it.title == "After snapshot boundary" && it.markdown == "Catch-up works" })
        assertTrue(notes.any { it.state == "archived" })
        assertTrue(notes.any { it.state == "trashed" })
        assertFalse(notes.any { it.title == "Synthetic 2" || it.markdown?.contains("OTHER ACCOUNT SECRET") == true })
        val readable = notes.first { it.kind == "note" }
        assertEquals(readable, api.readNote(session, readable.id))
        transport.request("POST", "/__fixture/change-after-load", "{}".toByteArray(), null, null)
        val page = api.changes(session, checkNotNull(snapshot.cursor))
        assertFalse(page.hasMore)
        val updated = mergeOnlineRecords(notes, page.records)
        assertEquals("Edited after initial load", updated.single { it.title == "Synthetic 3" }.markdown)
        assertFalse(updated.any { it.title == "Synthetic 4" || it.title == "Synthetic 5" })
        assertEquals(3, updated.count { it.kind == "private" })
        assertTrue(updated.any { it.title == "New after foreground poll" && it.markdown == "Incremental update works" })
        assertTrue(api.changes(session, page.cursor).records.isEmpty())
        api.logout(session)
        assertNull(saved.value)
        assertThrows(OnlineFailure::class.java) { api.session() }
        assertTrue(api.login("rick", password, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa".toCharArray()))
        api.logout(api.session())
    }
}
