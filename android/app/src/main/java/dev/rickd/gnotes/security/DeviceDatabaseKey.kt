package dev.rickd.gnotes.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import dev.rickd.gnotes.data.NotebookDatabase
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Wraps an independent random database secret. Never uses the server database key. */
class DeviceDatabaseKey(private val context: Context) {
    private val envelope = AtomicFile(File(context.noBackupFilesDir, "local-database-key.v1"))

    fun loadOrCreate(): ByteArray = synchronized(LOCK) { loadLocked() }

    private fun loadLocked(): ByteArray {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (envelope.baseFile.exists() || File(envelope.baseFile.path + ".bak").exists()) {
            val key = store.getKey(ALIAS, null) as? SecretKey
                ?: error("Device database key is unavailable")
            val encoded = envelope.openRead().use { it.readBytes() }
            check(encoded.size == 1 + IV_BYTES + KEY_BYTES + TAG_BYTES && encoded[0] == 1.toByte()) {
                "Invalid device key envelope"
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, encoded.copyOfRange(1, 13)))
            cipher.updateAAD(AAD)
            return cipher.doFinal(encoded.copyOfRange(13, encoded.size)).also { check(it.size == KEY_BYTES) }
        }
        val paths = listOf(NotebookDatabase.NAME, "online-cache.db", "account-work.db").flatMap {
            val db = context.getDatabasePath(it)
            listOf(db, File(db.path + "-wal"), File(db.path + "-shm"))
        }
        check(paths.none(File::exists) && File(context.noBackupFilesDir, EncryptedEditorBuffers.DIRECTORY).listFiles().isNullOrEmpty()) {
            "Database exists without its device key; recovery required"
        }
        val wrappingKey = (store.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build())
            }.generateKey()
        val secret = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
            check(cipher.iv.size == IV_BYTES)
            cipher.updateAAD(AAD)
            val encoded = byteArrayOf(1) + cipher.iv + cipher.doFinal(secret)
            val output = envelope.startWrite()
            try {
                output.write(encoded)
                envelope.finishWrite(output)
            } catch (failure: Exception) {
                envelope.failWrite(output)
                throw failure
            }
            return secret
        } catch (failure: Exception) {
            secret.fill(0)
            throw failure
        }
    }

    companion object {
        private val LOCK = Any()
        private const val ALIAS = "dev.rickd.gnotes.local.database.v1"
        private const val IV_BYTES = 12
        private const val KEY_BYTES = 32
        private const val TAG_BYTES = 16
        private val AAD = "gnotes/local-notebook/key/v1".toByteArray(Charsets.UTF_8)
    }
}
