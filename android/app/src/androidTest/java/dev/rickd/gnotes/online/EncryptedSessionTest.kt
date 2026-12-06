package dev.rickd.gnotes.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.security.EncryptedSessionStore
import java.io.File
import java.security.KeyStore
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedSessionTest {
    @Test fun encryptedCredentialReopensRejectsTamperingAndCannotSurviveLogoutOrKeyLoss() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-session-${UUID.randomUUID()}"
        val alias = "dev.rickd.gnotes.test.$name"
        val file = File(context.noBackupFilesDir, name)
        val store = EncryptedSessionStore(context, alias, name)
        val saved = SavedSession("synthetic_session_123456789", OnlineFixtures.session.accountId,
            System.currentTimeMillis() + 60000, OfflineAccount(OnlineFixtures.session.epoch,
                "Offline account fixture", setOf("read", "edit", "create"), System.currentTimeMillis()))
        try {
            assertNull(store.load())
            store.save(saved)
            val ciphertext = file.readBytes()
            assertFalse(ciphertext.toString(Charsets.ISO_8859_1).contains(saved.cookie))
            assertFalse(ciphertext.toString(Charsets.ISO_8859_1).contains(saved.offline!!.epoch))
            assertFalse(ciphertext.toString(Charsets.ISO_8859_1).contains(saved.offline!!.username))
            assertEquals(saved, EncryptedSessionStore(context, alias, name).load())
            file.writeBytes(ciphertext.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() })
            assertNull(store.load())
            store.save(saved)
            val old = file.readBytes()
            store.clear()
            file.writeBytes(old) // Interrupted cleanup cannot revive the old session key.
            assertNull(store.load())
            store.save(saved)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
            assertNull(store.load())
        } finally { store.clear() }
    }
}
