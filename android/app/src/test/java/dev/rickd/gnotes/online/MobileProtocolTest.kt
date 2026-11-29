package dev.rickd.gnotes.online

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class MobileProtocolTest {
    @Test fun readableRecordsPreserveExactLongVersionsAndAllCollections() {
        assertEquals(OnlineFixtures.note, MobileProtocol.note(OnlineFixtures.noteJson))
        val large = JsonObject(OnlineFixtures.noteJson + ("version" to JsonPrimitive("9007199254740993")))
        assertEquals(9007199254740993L, MobileProtocol.note(large).version)
        for (state in listOf("active", "archived", "trashed")) {
            assertEquals(state, MobileProtocol.note(JsonObject(OnlineFixtures.noteJson + ("state" to JsonPrimitive(state)))).state)
        }
    }

    @Test fun privateRecordsDiscardBodyTagsPreviewAndHiddenTitles() {
        val json = buildJsonObject {
            put("kind", "private"); put("note_id", OnlineFixtures.NOTE_ID); put("version", "10"); put("state", "active")
            put("title", "MUST NOT DISPLAY"); put("hide_title", true); put("read_only", true)
            put("content", "MUST NOT CACHE"); put("tags", JsonArray(listOf(JsonPrimitive("SECRET"))))
        }
        val note = MobileProtocol.note(json)
        assertNull(note.title); assertNull(note.markdown); assertTrue(note.tags.isEmpty())
        assertTrue(note.readOnly)
    }

    @Test fun malformedRecordsCannotBeMisreadAsReadableEmptyNotes() {
        for ((key, value) in listOf("version" to JsonPrimitive(9), "version" to JsonPrimitive("-1"),
            "version" to JsonPrimitive("9223372036854775808"), "kind" to JsonPrimitive("other"),
            "content" to JsonNull, "state" to JsonPrimitive("other"), "pinned" to JsonPrimitive("true"))) {
            assertThrows(Exception::class.java) { MobileProtocol.note(JsonObject(OnlineFixtures.noteJson + (key to value))) }
        }
    }

    @Test fun sessionRequiresStableIdentityCapabilitiesAndSafeCsrfHeader() {
        assertEquals(OnlineFixtures.session, MobileProtocol.session(OnlineFixtures.sessionJson))
        for ((key, value) in listOf("account_id" to JsonPrimitive("bad"), "protocol" to JsonPrimitive("1"),
            "csrf_token" to JsonPrimitive("bad\r\nheader"), "capabilities" to JsonArray(emptyList()))) {
            assertThrows(Exception::class.java) { MobileProtocol.session(JsonObject(OnlineFixtures.sessionJson + (key to value))) }
        }
    }

    @Test fun mfaResponseDoesNotAuthorizeOrRetainAnySessionCookie() {
        val cookies = mutableListOf<String?>()
        val api = MobileApi(MobileTransport { _, path, _, cookie, _ ->
            cookies += cookie
            if (path == "/api/auth/login") reply("""{"mfa_required":true}""",
                cookie = "gnotes_session=synthetic_session_123456789; Path=/; Secure")
            else reply(OnlineFixtures.sessionJson.toString())
        })
        assertFalse(api.login("synthetic", "password".toCharArray(), charArrayOf()))
        api.session()
        assertTrue(cookies.all { it == null })
    }

    @Test fun invalidCookiesAndServerTextNeverBecomeCredentialsOrUserMessages() {
        for (cookie in listOf("gnotes_session=synthetic_session_123456789; Path=/", 
            "gnotes_session=synthetic_session_123456789; Path=/; Secure; Domain=elsewhere.example",
            "gnotes_session=synthetic_session_123456789; Path=/; Secure; Max-Age=0")) {
            val api = MobileApi(MobileTransport { _, _, _, _, _ -> reply("{}", cookie = cookie) })
            assertThrows(IllegalArgumentException::class.java) { api.login("user", "password".toCharArray(), charArrayOf()) }
        }
        val api = MobileApi(MobileTransport { _, _, _, _, _ -> HttpReply(401, emptyMap(), "PRIVATE SERVER TEXT".toByteArray()) })
        val failure = assertThrows(OnlineFailure::class.java) { api.session() }
        assertFalse(failure.message!!.contains("PRIVATE SERVER TEXT"))
    }

    private fun reply(body: String, cookie: String? = null) = HttpReply(200,
        buildMap { put("Content-Type", listOf("application/json")); if (cookie != null) put("Set-Cookie", listOf(cookie)) }, body.toByteArray())
}
