package dev.rickd.gnotes.online

import kotlinx.serialization.json.*

data class OfflineAccount(val epoch: String, val username: String, val capabilities: Set<String>, val verifiedAt: Long) {
    fun validate() {
        MobileProtocol.uuid(epoch)
        require(username.toByteArray().size in 1..512 && verifiedAt > 0)
        require(capabilities.size <= 3 && capabilities.all { it in setOf("read", "create", "edit") } && "read" in capabilities)
    }
    fun session(accountId: String, now: Long): OnlineSession {
        validate(); require(now >= verifiedAt && now - verifiedAt < WINDOW)
        return OnlineSession(accountId, epoch, username, "", capabilities)
    }
    fun json() = buildJsonObject {
        put("epoch", epoch); put("username", username); put("verified", verifiedAt)
        put("capabilities", JsonArray(capabilities.sorted().map(::JsonPrimitive)))
    }
    override fun toString() = "OfflineAccount(redacted)"
    companion object {
        const val WINDOW = 24L * 60 * 60 * 1000
        fun parse(j: JsonObject) = OfflineAccount(j.getValue("epoch").jsonPrimitive.content,
            j.getValue("username").jsonPrimitive.content,
            j.getValue("capabilities").jsonArray.map { it.jsonPrimitive.content }.toSet(),
            j.getValue("verified").jsonPrimitive.long).also { it.validate() }
    }
}

/** Expiring credentials and an optional bounded offline context, encrypted together. */
data class SavedSession(val cookie: String, val accountId: String, val expiresAt: Long, val offline: OfflineAccount? = null) {
    fun validate(now: Long) {
        require(cookie.matches(Regex("[A-Za-z0-9_-]{16,256}")))
        MobileProtocol.uuid(accountId)
        require(expiresAt > now && expiresAt - now <= MAX_LIFETIME)
        offline?.validate()
    }
    override fun toString() = "SavedSession(redacted)"
    companion object { const val MAX_LIFETIME = 7L * 24 * 60 * 60 * 1000 }
}

interface SessionStore {
    fun load(): SavedSession?
    fun save(session: SavedSession)
    fun clear()
}
