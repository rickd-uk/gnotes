package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.MobileProtocol

/** A single explicit action on already-preserved local data, not write authority. */
class LocalRecoveryCheck(val scope: AccountScope, val action: String, val artifactSha256: String, noteIds: List<String>) {
    val noteIds = noteIds.toList()
    init {
        require(action in setOf("review", "copy", "export", "retain"))
        require(artifactSha256.matches(Regex("[0-9a-f]{64}")))
        require(this.noteIds.size in 1..100 && this.noteIds.distinct().size == this.noteIds.size)
        this.noteIds.forEach(MobileProtocol::uuid)
    }
    fun sameRequest(other: LocalRecoveryCheck) = scope == other.scope && action == other.action &&
        artifactSha256 == other.artifactSha256 && noteIds == other.noteIds
    override fun toString() = "LocalRecoveryCheck(redacted)"
}

/** Consumed and cleared by the API even on preflight failure; never saved or retried. */
class LocalRecoveryProof(val password: CharArray, val mfaCode: CharArray, val privacyCode: CharArray) {
    fun clear() { password.fill('\u0000'); mfaCode.fill('\u0000'); privacyCode.fill('\u0000') }
    override fun toString() = "LocalRecoveryProof(redacted)"
}

class LocalRecoveryAuthorization(val check: LocalRecoveryCheck, val proof: LocalRecoveryProof) {
    override fun toString() = "LocalRecoveryAuthorization(redacted)"
}
class LocalRecoveryProofRequired(val check: LocalRecoveryCheck) : Exception("Fresh recovery verification is required")
class LocalRecoveryContextChanged : Exception("Recovery context changed; start a fresh review")
class LocalRecoveryBatchTooLarge : Exception("Too many restricted notes for one recovery action")
internal fun recoveryArtifactDigest(bytes: ByteArray): String = java.security.MessageDigest.getInstance("SHA-256")
    .digest(bytes).joinToString("") { "%02x".format(it) }
