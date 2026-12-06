package dev.rickd.gnotes.security

import org.junit.Test
import org.junit.Assert.*

class AppLockTest {
    @Test fun startupAndRecreationNeverRestoreAnUnlockGrant() {
        val lock = AppLock(); assertFalse(lock.state.value.allowed); assertNull(lock.begin(true))
        lock.resume(false); assertFalse(lock.state.value.allowed)
        lock.succeeded(lock.begin(true)!!, false); assertTrue(lock.state.value.allowed)
        AppLock().also { it.resume(false); assertFalse(it.state.value.allowed) }
    }
    @Test fun pauseHidesContentAndStopRequiresAnotherAuthentication() {
        val lock = AppLock(); lock.resume(false); val token = lock.begin(true)!!; lock.succeeded(token, false)
        lock.pause(); assertFalse(lock.state.value.allowed)
        lock.resume(false); assertTrue(lock.state.value.allowed)
        lock.pause(); lock.stop(); lock.resume(false); lock.succeeded(token, false)
        assertFalse(lock.state.value.allowed)
    }
    @Test fun canceledAndStaleCallbacksCannotUnlock() {
        val lock = AppLock(); lock.resume(false); val old = lock.begin(true)!!
        lock.failed(old); val current = lock.begin(true)!!
        lock.succeeded(old, true); assertFalse(lock.state.value.allowed)
        lock.succeeded(current, false); assertTrue(lock.state.value.allowed)
    }
    @Test fun backgroundBiometricSuccessIsDiscarded() {
        val lock = AppLock(); lock.resume(false); val token = lock.begin(true)!!
        lock.pause(); lock.stop(); lock.succeeded(token, false); lock.resume(false)
        assertFalse(lock.state.value.allowed)
    }
    @Test fun credentialActivityResultCanUnlockOnlyOnFreshForegroundReturn() {
        var time = 100L; val lock = AppLock { time }; lock.resume(false); val token = lock.begin(true)!!
        lock.pause(); lock.stop(); lock.succeeded(token, true); assertFalse(lock.state.value.allowed)
        time += 100; lock.resume(false); assertTrue(lock.state.value.allowed)
    }
    @Test fun expiredOrClockReversedCredentialResultCannotUnlock() {
        for (next in listOf(99L, 5101L)) {
            var time = 100L; val lock = AppLock { time }; lock.resume(false); val token = lock.begin(true)!!
            lock.pause(); lock.stop(); lock.succeeded(token, true); time = next; lock.resume(false)
            assertFalse(lock.state.value.allowed)
        }
    }
    @Test fun deviceLockRevokesEvenAFreshCredentialResult() {
        val lock = AppLock(); lock.resume(false); val token = lock.begin(true)!!
        lock.pause(); lock.stop(); lock.succeeded(token, true); lock.resume(true); lock.resume(false)
        assertFalse(lock.state.value.allowed)
    }
    @Test fun missingPhoneScreenLockCannotBeBypassed() {
        val lock = AppLock(); lock.resume(false); assertNull(lock.begin(false))
        assertFalse(lock.state.value.allowed); assertFalse(lock.state.value.authenticating)
        assertNotNull(lock.state.value.message)
    }
}
