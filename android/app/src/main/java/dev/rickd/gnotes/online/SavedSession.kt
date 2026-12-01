package dev.rickd.gnotes.online

/** Contains only an expiring cookie and its verified stable account identity. */
data class SavedSession(val cookie: String, val accountId: String, val expiresAt: Long) {
    fun validate(now: Long) {
        require(cookie.matches(Regex("[A-Za-z0-9_-]{16,256}")))
        MobileProtocol.uuid(accountId)
        require(expiresAt > now && expiresAt - now <= MAX_LIFETIME)
    }
    companion object { const val MAX_LIFETIME = 7L * 24 * 60 * 60 * 1000 }
}

interface SessionStore {
    fun load(): SavedSession?
    fun save(session: SavedSession)
    fun clear()
}
