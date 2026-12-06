package dev.rickd.gnotes.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppLockState(val foreground: Boolean = false, val unlocked: Boolean = false,
    val authenticating: Boolean = false, val message: String? = null) {
    val allowed get() = foreground && unlocked
}

/** No saved-instance-state grant. Android owns credentials; stale/background callbacks fail closed. */
class AppLock(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val mutable = MutableStateFlow(AppLockState())
    val state = mutable.asStateFlow()
    private var generation = 0L
    private var credentialResultAt: Long? = null
    fun resume(deviceLocked: Boolean) {
        if (deviceLocked) { lock(); mutable.value = mutable.value.copy(foreground = true); return }
        val result = credentialResultAt
        credentialResultAt = null
        val fresh = result != null && now() >= result && now() - result <= 5000
        mutable.value = mutable.value.copy(foreground = true, unlocked = mutable.value.unlocked || fresh)
    }
    fun pause() { mutable.value = mutable.value.copy(foreground = false) }
    fun stop() {
        if (!mutable.value.authenticating && credentialResultAt == null) lock()
        mutable.value = mutable.value.copy(foreground = false, unlocked = false)
    }
    fun begin(secure: Boolean): Long? {
        if (!mutable.value.foreground || mutable.value.authenticating || mutable.value.unlocked) return null
        if (!secure) {
            mutable.value = mutable.value.copy(message = "Set a phone screen lock in Android settings, then return to unlock GNotes.")
            return null
        }
        generation++; credentialResultAt = null
        mutable.value = mutable.value.copy(authenticating = true, message = null)
        return generation
    }
    fun succeeded(token: Long, credential: Boolean) {
        if (token != generation || !mutable.value.authenticating) return
        val foreground = mutable.value.foreground
        if (!foreground && credential) credentialResultAt = now()
        mutable.value = mutable.value.copy(authenticating = false, unlocked = foreground,
            message = if (!foreground && !credential) "Unlock again when GNotes is visible." else null)
    }
    fun failed(token: Long) {
        if (token != generation) return
        credentialResultAt = null
        mutable.value = mutable.value.copy(authenticating = false, unlocked = false, message = "GNotes stays locked. Tap Unlock to try again.")
    }
    fun lock() { generation++; credentialResultAt = null; mutable.value = AppLockState(foreground = mutable.value.foreground) }
}
