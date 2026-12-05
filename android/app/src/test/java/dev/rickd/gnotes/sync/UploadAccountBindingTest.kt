package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class UploadAccountBindingTest {
    @Test fun loginCannotSwapCookieBetweenUploadIdentityCheckAndPost() = checkAccountBinding(false)
    @Test fun loginCannotSwapCookieBetweenRecoveryIdentityCheckAndRead() = checkAccountBinding(true)

    private fun checkAccountBinding(reading: Boolean) {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val loginStarted = CountDownLatch(1)
        val events = CopyOnWriteArrayList<String>()
        val failure = AtomicReference<Throwable?>()
        val operation = UploadOperation(AccountScope.from(OnlineFixtures.session), UUID.randomUUID().toString(),
            OnlineFixtures.NOTE_ID, 1, 9, DraftText("Title", "Body", emptyList()))
        val oldCookie = "synthetic_old_cookie_123456789"
        val newCookie = "synthetic_new_cookie_123456789"
        fun reply(json: JsonObject, cookie: String? = null) = HttpReply(200, buildMap {
            put("Content-Type", listOf("application/json"))
            cookie?.let { put("Set-Cookie", listOf("gnotes_session=$it; Path=/; Secure; Max-Age=604800")) }
        }, json.toString().toByteArray())
        val api = MobileApi(MobileTransport { _, path, body, cookie, _ ->
            when (path) {
                "/api/auth/login" -> {
                    val name = MobileProtocol.objectFrom(checkNotNull(body)).getValue("username").jsonPrimitive.content
                    events += "login:$name"
                    reply(buildJsonObject {}, if (name == "old") oldCookie else newCookie)
                }
                "/api/mobile/v1/session" -> {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    reply(JsonObject(OnlineFixtures.sessionJson + ("capabilities" to JsonArray(
                        listOf("read", "snapshot", "changes", "edit").map(::JsonPrimitive)))))
                }
                else -> {
                    events += "${if (reading) "read" else "upload"}:$cookie"
                    if (reading) reply(OnlineFixtures.noteJson) else reply(buildJsonObject {
                        put("operation_id", operation.operationId); put("note_id", operation.noteId)
                        put("outcome", "committed"); put("committed_version", "10")
                    })
                }
            }
        })
        assertTrue(api.login("old", "synthetic".toCharArray(), charArrayOf()))
        events.clear()
        val upload = Thread { try { if (reading) api.readAccountNote(OnlineFixtures.session, operation.noteId) else api.submit(OnlineFixtures.session, operation) } catch (problem: Throwable) { failure.set(problem) } }
        val login = Thread {
            loginStarted.countDown()
            try { api.login("new", "synthetic".toCharArray(), charArrayOf()) } catch (problem: Throwable) { failure.set(problem) }
        }
        try {
            upload.start(); assertTrue(entered.await(5, TimeUnit.SECONDS))
            login.start(); assertTrue(loginStarted.await(5, TimeUnit.SECONDS))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (login.state != Thread.State.BLOCKED && login.isAlive && System.nanoTime() < deadline) Thread.yield()
            assertEquals(Thread.State.BLOCKED, login.state)
            release.countDown()
            upload.join(5000); login.join(5000)
            assertFalse(upload.isAlive); assertFalse(login.isAlive)
            failure.get()?.let { throw AssertionError("Concurrent account binding failed", it) }
            assertEquals(listOf("${if (reading) "read" else "upload"}:$oldCookie", "login:new"), events.toList())
        } finally { release.countDown(); upload.join(5000); if (login.state != Thread.State.NEW) login.join(5000) }
    }
}
