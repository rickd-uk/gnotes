package dev.rickd.gnotes.online

import dev.rickd.gnotes.sync.*
import java.util.UUID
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
        val scope = AccountScope.from(session)
        val create = UploadOperation(scope, UUID.randomUUID().toString(), UUID.randomUUID().toString(), 1, null,
            DraftText("Android upload 東京", "Durable retry ".repeat(2000), listOf("android")))
        var loseResponse = true
        val lossy = MobileApi(MobileTransport { method, path, body, cookie, csrf ->
            val response = transport.request(method, path, body, cookie, csrf)
            if (path == "/api/mobile/v1/operations" && loseResponse) {
                loseResponse = false
                throw java.io.IOException("Synthetic lost committed response")
            }
            response
        }, saved)
        assertTrue(lossy.restoreSession())
        assertThrows(java.io.IOException::class.java) { lossy.submit(session, create) }
        val receipt = lossy.submit(session, create)
        assertEquals(receipt, lossy.submit(session, create))
        val created = lossy.readNote(session, create.noteId)
        assertEquals(create.text.markdown, created.markdown)
        val edit = UploadOperation(scope, UUID.randomUUID().toString(), create.noteId, 2, created.version,
            DraftText("Android edited", "Edited on phone", listOf("updated")))
        val editReceipt = lossy.submit(session, edit)
        assertEquals(editReceipt, lossy.submit(session, edit))
        assertEquals(receipt, lossy.submit(session, create)) // Receipt stays historical after a later edit.
        val stale = edit.copy(operationId = UUID.randomUUID().toString(), text = DraftText("Stale", "Must not overwrite", emptyList()))
        assertEquals("version_conflict", assertThrows(OnlineFailure::class.java) { lossy.submit(session, stale) }.code)
        assertEquals("Edited on phone", lossy.readNote(session, create.noteId).markdown)
        val reused = create.copy(text = DraftText("Changed payload", "Must not execute", emptyList()))
        assertEquals("operation_id_reused", assertThrows(OnlineFailure::class.java) { lossy.submit(session, reused) }.code)
        assertEquals(1, lossy.snapshot(session).notes.count { it.id == create.noteId })
        kotlinx.coroutines.runBlocking {
            var loseControllerResponse = true
            val controllerApi = MobileApi(MobileTransport { method, path, body, cookie, csrf ->
                val response = transport.request(method, path, body, cookie, csrf)
                if (path == "/api/mobile/v1/operations" && loseControllerResponse) {
                    loseControllerResponse = false
                    throw java.io.IOException("Controller lost committed response")
                }
                response
            }, saved)
            assertTrue(controllerApi.restoreSession())
            val work = MemoryWorkStore()
            val remoteBase = controllerApi.readNote(session, create.noteId)
            val controllerText = DraftText("Controller upload", "Recovered through uploader retry", emptyList())
            work.seed(scope, AccountDraft(create.noteId, 1, 0, controllerText, remoteBase.version, DraftText.from(remoteBase)))
            val frozen = work.pending(scope, create.noteId)
            var clock = 100000L
            assertEquals("retry", AccountUploader(work, MobileUploadClient(controllerApi), { clock }).synchronize(scope).state)
            assertEquals(frozen, work.pending(scope, create.noteId))
            clock += 5000
            val controller = AccountUploader(work, MobileUploadClient(controllerApi), { clock })
            assertEquals(1, controller.synchronize(scope).committed)
            assertEquals(controllerText.markdown, controllerApi.readNote(session, create.noteId).markdown)
            assertEquals(0, work.summary(scope).dirty)
            val beforeConflict = controllerApi.readNote(session, create.noteId)
            val mine = DraftText("My conflict choice", "Preserve the phone version", emptyList())
            work.seed(scope, AccountDraft(create.noteId, 1, 0, mine, beforeConflict.version, DraftText.from(beforeConflict)))
            controllerApi.submit(session, UploadOperation(scope, UUID.randomUUID().toString(), create.noteId, 1,
                beforeConflict.version, DraftText("Concurrent remote edit", "Website equivalent update", emptyList())))
            assertEquals(1, controller.synchronize(scope).paused)
            val review = checkNotNull(controller.reviewConflict(scope, create.noteId))
            assertEquals("Website equivalent update", review.remote.markdown)
            assertEquals(mine, review.local)
            assertEquals("resolved", controller.resolveConflict(review, ConflictChoice.USE_LOCAL))
            assertEquals(1, controller.synchronize(scope).committed)
            assertEquals(mine.markdown, controllerApi.readNote(session, create.noteId).markdown)
        }
        api.logout(session)
        assertNull(saved.value)
        assertThrows(OnlineFailure::class.java) { api.session() }
        assertTrue(api.login("rick", password, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa".toCharArray()))
        val reauthenticated = api.session()
        assertEquals(receipt, api.submit(reauthenticated, create))
        api.logout(reauthenticated)
    }
}
