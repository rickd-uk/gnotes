package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.io.IOException
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LocalRecoveryCheckTest {
    private val scope = AccountScope.from(OnlineFixtures.session)
    private val target get() = LocalRecoveryCheck(scope, "copy", "a".repeat(64), listOf(OnlineFixtures.NOTE_ID))
    private fun proof() = LocalRecoveryProof("Synthetic password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
    private fun cleared(value: LocalRecoveryProof) = assertTrue(listOf(value.password, value.mfaCode, value.privacyCode).all { it.all { char -> char == '\u0000' } })
    private fun reply(value: JsonObject, status: Int = 200, cookie: Boolean = false) = HttpReply(status,
        buildMap { put("Content-Type", listOf("application/json")); if (cookie) put("Set-Cookie", listOf("gnotes_session=synthetic_recovery_cookie_123456; Path=/; Secure; Max-Age=604800")) },
        value.toString().toByteArray())
    private fun authorization() = buildJsonObject {
        put("account_id", scope.accountId); put("epoch", scope.epoch); put("action", "copy")
        put("artifact_sha256", "a".repeat(64)); put("note_ids", JsonArray(listOf(JsonPrimitive(OnlineFixtures.NOTE_ID)))); put("authorized", true)
    }
    private fun session(capability: Boolean = true, account: String = scope.accountId, epoch: String = scope.epoch) =
        JsonObject(OnlineFixtures.sessionJson + buildJsonObject {
            put("account_id", account); put("epoch", epoch)
            put("capabilities", JsonArray((listOf("read", "snapshot", "changes") + if (capability) listOf("local_recovery") else emptyList()).map(::JsonPrimitive)))
        })
    private fun api(identity: JsonObject = session(), post: (ByteArray, String?) -> HttpReply): MobileApi = MobileApi(MobileTransport { _, path, body, _, csrf ->
        when (path) {
            "/api/auth/login" -> reply(buildJsonObject {}, cookie = true)
            "/api/mobile/v1/session" -> reply(identity)
            "/api/mobile/v1/recovery/check" -> post(checkNotNull(body), csrf)
            else -> error("Unexpected request")
        }
    }).also { assertTrue(it.login("synthetic", "synthetic".toCharArray(), charArrayOf())) }

    @Test fun successfulRequestIsBoundToExactActionArtifactAccountEpochAndNotesAndClearsOwnedSecrets() {
        var sent: ByteArray? = null; var calls = 0
        val api = api { body, csrf ->
            calls++; sent = body
            val json = MobileProtocol.objectFrom(body)
            assertEquals(OnlineFixtures.session.csrf, csrf)
            assertEquals("Synthetic password", json.getValue("password").jsonPrimitive.content)
            assertEquals("123456", json.getValue("mfa_code").jsonPrimitive.content)
            assertEquals("1234", json.getValue("privacy_code").jsonPrimitive.content)
            assertEquals("a".repeat(64), json.getValue("artifact_sha256").jsonPrimitive.content)
            reply(authorization())
        }
        val proof = proof(); api.authorizeLocalRecovery(OnlineFixtures.session, target, proof)
        assertEquals(1, calls); cleared(proof); assertTrue(sent!!.all { it == 0.toByte() })
        assertEquals("LocalRecoveryProof(redacted)", proof.toString())
    }
    @Test fun oldServerDifferentAccountAndRestoredEpochNeverReceiveRecoveryProofs() {
        for (identity in listOf(session(false), session(account = UUID.randomUUID().toString()), session(epoch = UUID.randomUUID().toString()))) {
            val api = api(identity) { _, _ -> error("Proof must not be sent") }
            val proof = proof()
            assertThrows(OnlineFailure::class.java) { api.authorizeLocalRecovery(OnlineFixtures.session, target, proof) }
            cleared(proof)
        }
    }
    @Test fun uncertainResponseAndCsrfFailureAreNeverAutomaticallyRetried() {
        for (network in listOf(false, true)) {
            var calls = 0; var sent: ByteArray? = null
            val api = api { body, _ ->
                calls++; sent = body
                if (network) throw IOException("Response lost after MFA may have committed")
                reply(buildJsonObject { put("error", buildJsonObject { put("code", "csrf_invalid") }) }, 403)
            }
            val proof = proof()
            assertThrows(Exception::class.java) { api.authorizeLocalRecovery(OnlineFixtures.session, target, proof) }
            assertEquals(1, calls); cleared(proof); assertTrue(sent!!.all { it == 0.toByte() })
        }
    }
    @Test fun mismatchedOrMalformedConfirmationsCannotAuthorizeAnyAction() {
        val changes = listOf(
            "account_id" to JsonPrimitive(UUID.randomUUID().toString()), "epoch" to JsonPrimitive(UUID.randomUUID().toString()),
            "action" to JsonPrimitive("export"), "artifact_sha256" to JsonPrimitive("b".repeat(64)),
            "note_ids" to JsonArray(emptyList()), "authorized" to JsonPrimitive(false), "authorized" to JsonPrimitive("true"),
        )
        for ((key, value) in changes) {
            val api = api { _, _ -> reply(JsonObject(authorization() + (key to value))) }
            val proof = proof()
            assertThrows(IllegalArgumentException::class.java) { api.authorizeLocalRecovery(OnlineFixtures.session, target, proof) }
            cleared(proof)
        }
    }
    @Test fun invalidInputBoundsAndUnicodeAreRejectedBeforeSendingProofs() {
        for (password in listOf("", "a".repeat(73), "\uD800")) {
            val api = api { _, _ -> error("Invalid proof must not be sent") }
            val proof = LocalRecoveryProof(password.toCharArray(), charArrayOf(), charArrayOf())
            assertThrows(IllegalArgumentException::class.java) { api.authorizeLocalRecovery(OnlineFixtures.session, target, proof) }
            cleared(proof)
        }
        for (ids in listOf(emptyList(), List(101) { UUID.randomUUID().toString() }, listOf(OnlineFixtures.NOTE_ID, OnlineFixtures.NOTE_ID))) {
            assertThrows(IllegalArgumentException::class.java) { LocalRecoveryCheck(scope, "copy", "a".repeat(64), ids) }
        }
        assertThrows(IllegalArgumentException::class.java) { LocalRecoveryCheck(scope, "upload", "a".repeat(64), listOf(OnlineFixtures.NOTE_ID)) }
    }
}
