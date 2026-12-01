package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class UploadProtocolTest {
    private val session = OnlineFixtures.session
    private fun op() = UploadOperation(AccountScope.from(session), UUID.randomUUID().toString(), OnlineFixtures.NOTE_ID,
        1, 9, DraftText("Title", "Body", listOf("tag")))
    private fun reply(json: JsonObject, status: Int = 200) = HttpReply(status,
        mapOf("Content-Type" to listOf("application/json")), json.toString().toByteArray())
    private fun identity(epoch: String = session.epoch, capabilities: List<String> = listOf("read", "snapshot", "changes", "create", "edit")) =
        JsonObject(OnlineFixtures.sessionJson + mapOf("epoch" to JsonPrimitive(epoch),
            "capabilities" to JsonArray(capabilities.map(::JsonPrimitive))))

    @Test fun uploadRevalidatesIdentityUsesFreshCsrfAndParsesMatchingReceipt() {
        val operation = op()
        var writes = 0
        val api = MobileApi(MobileTransport { method, path, body, _, csrf ->
            if (method == "GET") reply(identity())
            else {
                writes++
                assertEquals("/api/mobile/v1/operations", path)
                assertEquals(session.csrf, csrf)
                assertEquals(operation.json(), MobileProtocol.objectFrom(checkNotNull(body)))
                reply(buildJsonObject {
                    put("operation_id", operation.operationId); put("note_id", operation.noteId)
                    put("outcome", "committed"); put("committed_version", "10")
                })
            }
        })
        assertEquals(UploadReceipt(operation.operationId, operation.noteId, 10), api.submit(session, operation))
        assertEquals(1, writes)
    }

    @Test fun wrongAccountEpochOrMissingCapabilityNeverPostsAnOperation() {
        for (remote in listOf(identity(epoch = UUID.randomUUID().toString()), identity(capabilities = listOf("read", "snapshot", "changes")),
            JsonObject(identity() + ("account_id" to JsonPrimitive(UUID.randomUUID().toString()))))) {
            var writes = 0
            val api = MobileApi(MobileTransport { method, _, _, _, _ -> if (method == "POST") writes++; reply(remote) })
            assertThrows(Exception::class.java) { api.submit(session, op()) }
            assertEquals(0, writes)
        }
        var calls = 0
        val api = MobileApi(MobileTransport { _, _, _, _, _ -> calls++; reply(identity()) })
        assertThrows(IllegalArgumentException::class.java) {
            api.submit(session.copy(accountId = UUID.randomUUID().toString()), op())
        }
        assertEquals(0, calls)
    }

    @Test fun structuredConflictIsPreservedWithoutTrustingServerMessage() {
        val api = MobileApi(MobileTransport { method, _, _, _, _ ->
            if (method == "GET") reply(identity())
            else reply(buildJsonObject { put("error", buildJsonObject {
                put("code", "version_conflict"); put("message", "PRIVATE SERVER DETAIL")
            }) }, 409)
        })
        val failure = assertThrows(OnlineFailure::class.java) { api.submit(session, op()) }
        assertEquals("version_conflict", failure.code)
        assertFalse(failure.message!!.contains("PRIVATE SERVER DETAIL"))
    }
}
