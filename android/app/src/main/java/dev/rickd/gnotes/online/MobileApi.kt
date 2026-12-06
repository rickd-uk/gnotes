package dev.rickd.gnotes.online

import dev.rickd.gnotes.sync.*
import java.net.HttpCookie
import java.net.URLEncoder
import kotlinx.serialization.json.*
import dev.rickd.gnotes.online.MobileProtocol.boolean
import dev.rickd.gnotes.online.MobileProtocol.string
import dev.rickd.gnotes.online.MobileProtocol.nullableString

interface OnlineGateway {
    fun offlineSession(): OnlineSession? = null
    fun restoreSession(): Boolean = false
    fun forgetSession()
    fun login(username: String, password: CharArray, code: CharArray): Boolean
    fun session(): OnlineSession
    fun download(session: OnlineSession, progress: (Int) -> Unit): List<OnlineNote>
    fun snapshot(session: OnlineSession): OnlineSnapshot = OnlineSnapshot(download(session) {}, null)
    fun changes(session: OnlineSession, cursor: String): OnlineChanges = throw UnsupportedOperationException()
    fun readNote(session: OnlineSession, id: String): OnlineNote
    fun logout(session: OnlineSession)
}

class MobileApi(
    private val transport: MobileTransport = HttpsTransport(),
    private val sessions: SessionStore? = null,
    private val now: () -> Long = System::currentTimeMillis,
) : OnlineGateway {
    private var cookie: String? = null
    private var expiresAt = 0L
    private var expectedAccount: String? = null
    private var offline: OfflineAccount? = null

    @Synchronized
    override fun restoreSession(): Boolean {
        val saved = sessions?.load() ?: return false
        try { saved.validate(now()) }
        catch (_: Exception) { forgetSession(); return false }
        cookie = saved.cookie; expiresAt = saved.expiresAt; expectedAccount = saved.accountId
        offline = saved.offline
        return true
    }

    @Synchronized
    override fun forgetSession() {
        cookie = null; expectedAccount = null; expiresAt = 0; offline = null
        sessions?.clear()
    }

    @Synchronized
    override fun offlineSession(): OnlineSession? {
        if (cookie == null || now() >= expiresAt) return null
        val account = expectedAccount ?: return null
        if (sessions != null) {
            val saved = sessions.load()
            if (saved == null || saved.cookie != cookie || saved.accountId != account || saved.expiresAt != expiresAt) {
                offline = null; return null
            }
            offline = saved.offline
        }
        return runCatching { offline?.session(account, now()) }.getOrNull()
    }

    /** false means MFA is required; no session exists at that point. */
    @Synchronized
    override fun login(username: String, password: CharArray, code: CharArray): Boolean {
        forgetSession()
        val body = buildJsonObject {
            put("username", username.trim()); put("password", String(password)); put("mfa_code", String(code))
        }.toString().toByteArray()
        try {
            val response = call("POST", "/api/auth/login", body)
            val json = checked(response)
            if (json["mfa_required"]?.jsonPrimitive?.booleanOrNull == true) return false
            val cookies = response.header("Set-Cookie").flatMap(HttpCookie::parse)
                .filter { it.name == "gnotes_session" }
            require(cookies.size == 1)
            val session = cookies.single()
            require(session.secure && session.path == "/" && session.maxAge != 0L &&
                (session.domain == null || session.domain.trimStart('.').equals("gnotes.rickd.dev", true)) &&
                session.value.matches(Regex("[A-Za-z0-9_-]{16,256}")))
            require(session.maxAge > 0)
            expiresAt = now() + minOf(session.maxAge, SavedSession.MAX_LIFETIME / 1000) * 1000
            cookie = session.value
            return true
        } finally { body.fill(0) }
    }

    @Synchronized
    override fun session(): OnlineSession {
        val verified = MobileProtocol.session(checked(call("GET", "/api/mobile/v1/session")))
        if (expectedAccount != null && verified.accountId != expectedAccount) {
            forgetSession()
            throw OnlineFailure("Account changed. Sign in again.", 401)
        }
        if (cookie != null) {
            offline = OfflineAccount(verified.epoch, verified.username,
                verified.capabilities.intersect(setOf("read", "create", "edit")), now())
            try { sessions?.save(SavedSession(checkNotNull(cookie), verified.accountId, expiresAt, offline)) }
            catch (failure: Exception) { forgetSession(); throw failure }
            expectedAccount = verified.accountId
        }
        return verified
    }

    override fun download(session: OnlineSession, progress: (Int) -> Unit): List<OnlineNote> {
        return loadSnapshot(session, progress).notes
    }

    override fun snapshot(session: OnlineSession): OnlineSnapshot = loadSnapshot(session) {}

    private fun loadSnapshot(session: OnlineSession, progress: (Int) -> Unit): OnlineSnapshot {
        val start = checked(call("POST", "/api/mobile/v1/snapshots",
            buildJsonObject { put("epoch", session.epoch) }.toString().toByteArray(), session.csrf))
        val snapshot = MobileProtocol.uuid(start.string("snapshot_id"))
        var pageToken: String? = MobileProtocol.token(start.string("page_token"))
        var cursor = MobileProtocol.token(start.string("changes_cursor"))
        val notes = LinkedHashMap<String, OnlineNote>()
        var totalBytes = 0L
        var requests = 0
        val visited = HashSet<String>()
        fun receive(path: String): JsonObject {
            require(++requests <= 2000) { "Download did not converge" }
            val reply = call("GET", path)
            totalBytes += reply.body.size
            require(totalBytes <= 64 * 1024 * 1024) { "Notebook exceeds preview download limit" }
            val json = checked(reply)
            val records = json.getValue("records").jsonArray
            require(records.size <= 100)
            for (raw in records) {
                val note = MobileProtocol.note(raw.jsonObject)
                val old = notes[note.id]
                require(old == null || note.version != old.version || note == old) { "Conflicting states share one version" }
                if (old == null || note.version >= old.version) notes[note.id] = note
            }
            require(notes.size <= 10_000) { "Notebook exceeds preview note limit" }
            progress(notes.values.count { it.kind != "deleted" })
            return json
        }
        while (pageToken != null) {
            require(visited.add("s:$pageToken"))
            val page = receive("/api/mobile/v1/snapshots/page?token=${encode(pageToken)}")
            require(page.string("snapshot_id") == snapshot)
            val next = page.nullableString("next_page_token")?.let(MobileProtocol::token)
            require(page.boolean("complete") == (next == null))
            pageToken = next
        }
        do {
            require(visited.add("c:$cursor"))
            val page = receive("/api/mobile/v1/changes?cursor=${encode(cursor)}")
            cursor = MobileProtocol.token(page.string("next_cursor"))
        } while (page.boolean("has_more"))
        val current = session()
        if (current.accountId != session.accountId || current.epoch != session.epoch) {
            throw OnlineFailure("The server dataset changed. Download your notes again.")
        }
        return OnlineSnapshot(notes.values.filter { it.kind != "deleted" }, cursor)
    }

    override fun changes(session: OnlineSession, cursor: String): OnlineChanges {
        MobileProtocol.token(cursor)
        val reply = call("GET", "/api/mobile/v1/changes?cursor=${encode(cursor)}")
        val json = checked(reply)
        val records = json.getValue("records").jsonArray
        require(records.size <= 100)
        return OnlineChanges(records.map { MobileProtocol.note(it.jsonObject) },
            MobileProtocol.token(json.string("next_cursor")), json.boolean("has_more"), reply.body.size)
    }

    override fun readNote(session: OnlineSession, id: String): OnlineNote {
        MobileProtocol.uuid(id)
        return MobileProtocol.note(checked(call("GET", "/api/mobile/v1/notes/$id?epoch=${encode(session.epoch)}")))
            .also { require(it.id == id) }
    }

    /** Bind a recovery/uploader read to its verified identity under the credential monitor. */
    @Synchronized
    fun readAccountNote(expected: OnlineSession, id: String): OnlineNote {
        val current = session()
        if (current.accountId != expected.accountId) {
            throw OnlineFailure("Account changed. Sign in to the original account.", 403, code = "access_denied")
        }
        if (current.epoch != expected.epoch) {
            throw OnlineFailure("Server dataset changed. Preserve retained work.", 409, code = "epoch_mismatch")
        }
        return readNote(current, id)
    }

    /** Foundation only. Confirms one recovery action; no bearer grant is returned or stored. */
    @Synchronized
    fun authorizeLocalRecovery(expected: OnlineSession, check: LocalRecoveryCheck, proof: LocalRecoveryProof) {
        try {
            require(check.scope == AccountScope.from(expected))
            val verified = session()
            if (verified.accountId != check.scope.accountId) throw OnlineFailure("Sign in to the original account.", 403, code = "access_denied")
            if (verified.epoch != check.scope.epoch) throw OnlineFailure("Server dataset changed. Refresh before recovery.", 409, code = "epoch_mismatch")
            if ("local_recovery" !in verified.capabilities) throw OnlineFailure("The server needs an update for restricted recovery.", 404, code = "endpoint_unavailable")
            fun text(secret: CharArray, maximum: Int, required: Boolean = false): String {
                val value = String(secret)
                require(Charsets.UTF_8.newEncoder().canEncode(value))
                require(value.toByteArray().size in (if (required) 1 else 0)..maximum)
                return value
            }
            val password = text(proof.password, 72, true)
            val factor = text(proof.mfaCode, 128)
            val privacy = text(proof.privacyCode, 12).also { require(it.isEmpty() || it.matches(Regex("[0-9]{4,12}"))) }
            val body = buildJsonObject {
                put("account_id", check.scope.accountId); put("epoch", check.scope.epoch)
                put("action", check.action); put("artifact_sha256", check.artifactSha256)
                put("note_ids", JsonArray(check.noteIds.map(::JsonPrimitive)))
                put("password", password); put("mfa_code", factor); put("privacy_code", privacy)
            }.toString().toByteArray()
            try {
                require(body.size <= 16 * 1024)
                // Never retry, including CSRF failures: MFA proofs may already be consumed
                // when the result is interrupted or cannot be parsed.
                val result = checked(call("POST", "/api/mobile/v1/recovery/check", body, verified.csrf))
                require(result.boolean("authorized"))
                require(result.string("account_id") == check.scope.accountId && result.string("epoch") == check.scope.epoch)
                require(result.string("action") == check.action && result.string("artifact_sha256") == check.artifactSha256)
                val ids = result.getValue("note_ids").jsonArray.map {
                    require(it.jsonPrimitive.isString); it.jsonPrimitive.content
                }
                require(ids == check.noteIds)
            } finally { body.fill(0) }
        } finally { proof.clear() }
    }

    /** Foundation only: no production UI or worker invokes account writes yet. */
    @Synchronized
    fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt {
        require(operation.scope == AccountScope.from(session))
        val verified = session()
        if (verified.accountId != operation.scope.accountId) {
            throw OnlineFailure("Account changed. Sign in to the original account.", 403, code = "access_denied")
        }
        if (verified.epoch != operation.scope.epoch) {
            throw OnlineFailure("Server dataset changed. Preserve this draft for recovery.", 409, code = "epoch_mismatch")
        }
        require(operation.action in verified.capabilities) { "Server does not support this operation" }
        val body = operation.json().toString().toByteArray()
        try {
            require(body.size <= 2 * 1024 * 1024)
            return UploadReceipt.parse(checked(call("POST", "/api/mobile/v1/operations", body, verified.csrf)), operation)
        } finally { body.fill(0) }
    }

    @Synchronized
    override fun logout(session: OnlineSession) {
        val logoutCookie = cookie
        // Remove durable credentials before a network request that can stall or be interrupted.
        forgetSession()
        val reply = transport.request("POST", "/api/auth/logout", "{}".toByteArray(), logoutCookie, session.csrf)
        if (reply.status != 204) checked(reply)
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    @Synchronized
    private fun call(method: String, path: String, body: ByteArray? = null, csrf: String? = null): HttpReply {
        if (cookie != null && now() >= expiresAt) {
            forgetSession()
            throw OnlineFailure("Session expired. Sign in again.", 401)
        }
        val reply = transport.request(method, path, body, cookie, csrf)
        if (cookie != null && reply.status == 401) forgetSession()
        return reply
    }

    @Synchronized
    private fun checked(reply: HttpReply): JsonObject {
        if (reply.status !in 200..299) {
            val message = when (reply.status) {
                401 -> "Sign-in failed or expired. Check your password and authenticator/recovery code."
                403 -> "Access was denied. Sign in again."
                409 -> "The server dataset changed. Download your notes again."
                410 -> "The download expired. Start it again."
                429 -> "Too many attempts. Wait before trying again."
                404 -> "The server does not provide the required mobile API."
                else -> "The server is unavailable. Try again later."
            }
            val retry = reply.header("Retry-After").firstOrNull()?.toLongOrNull()?.coerceIn(1, 3600)
            val code = runCatching { MobileProtocol.objectFrom(reply.body).getValue("error").jsonObject.string("code") }
                .getOrNull()?.takeIf { it.matches(Regex("[a-z_]{1,64}")) }
            if ((reply.status == 403 && code != "csrf_invalid") || code == "epoch_mismatch") {
                offline = null
                if (cookie != null && expectedAccount != null)
                    sessions?.save(SavedSession(checkNotNull(cookie), checkNotNull(expectedAccount), expiresAt))
            }
            throw OnlineFailure(message, reply.status, retry, code)
        }
        require(reply.header("Content-Type").any { it.substringBefore(';').trim().equals("application/json", true) })
        return MobileProtocol.objectFrom(reply.body)
    }
}
