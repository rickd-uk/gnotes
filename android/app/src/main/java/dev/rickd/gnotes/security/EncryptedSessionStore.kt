package dev.rickd.gnotes.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import dev.rickd.gnotes.online.*
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.json.*

/** Separate disposable credential key; clearing sessions never touches notebook keys. */
class EncryptedSessionStore(context: Context, private val alias: String = ALIAS, name: String = "online-session.v1") : SessionStore {
    private val file = AtomicFile(File(context.noBackupFilesDir, name))
    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    override fun load(): SavedSession? = synchronized(LOCK) {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return@synchronized null
        try {
            val key = keys().getKey(alias, null) as? SecretKey ?: error("Session key unavailable")
            val bytes = file.openRead().use { input ->
                val buffer = ByteArray(4097)
                var size = 0
                while (size < buffer.size) {
                    val count = input.read(buffer, size, buffer.size - size)
                    if (count < 0) break
                    size += count
                }
                buffer.copyOf(size)
            }
            require(bytes.size in 30..4096 && bytes[0] == 1.toByte())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
            cipher.updateAAD(AAD)
            val plain = cipher.doFinal(bytes.copyOfRange(13, bytes.size))
            try {
                val json = Json.parseToJsonElement(plain.toString(Charsets.UTF_8)).jsonObject
                SavedSession(json.getValue("cookie").jsonPrimitive.content,
                    json.getValue("account").jsonPrimitive.content,
                    json.getValue("expires").jsonPrimitive.long,
                    json["offline"]?.takeUnless { it == JsonNull }?.jsonObject?.let(OfflineAccount::parse)).also { it.validate(System.currentTimeMillis()) }
            } finally { plain.fill(0) }
        } catch (_: Exception) {
            clear()
            null
        }
    }
    override fun save(session: SavedSession) = synchronized(LOCK) {
        session.validate(System.currentTimeMillis())
        val store = keys()
        val key = (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            }.generateKey()
        val plain = buildJsonObject {
            put("cookie", session.cookie); put("account", session.accountId); put("expires", session.expiresAt)
            session.offline?.let { put("offline", it.json()) }
        }.toString().toByteArray()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            check(cipher.iv.size == 12)
            cipher.updateAAD(AAD)
            val encoded = byteArrayOf(1) + cipher.iv + cipher.doFinal(plain)
            val output = file.startWrite()
            try { output.write(encoded); file.finishWrite(output) }
            catch (failure: Exception) { file.failWrite(output); throw failure }
        } finally { plain.fill(0) }
    }
    override fun clear() = synchronized(LOCK) {
        // Invalidate any old ciphertext even if deletion is interrupted or fails.
        keys().deleteEntry(alias)
        file.delete()
        check(!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists())
    }
    companion object {
        private val LOCK = Any()
        private const val ALIAS = "dev.rickd.gnotes.online.session.v1"
        private val AAD = "gnotes/online-session/v1/https://gnotes.rickd.dev".toByteArray()
    }
}
