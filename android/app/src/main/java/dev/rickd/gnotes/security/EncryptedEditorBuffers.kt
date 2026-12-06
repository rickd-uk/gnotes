package dev.rickd.gnotes.security

import android.content.Context
import android.util.AtomicFile
import dev.rickd.gnotes.sync.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Independent atomic files survive a failed/rolled-back main database commit. No plaintext fallback. */
class EncryptedEditorBuffers(context: Context, private val secret: () -> ByteArray,
    name: String = DIRECTORY) : EditorBufferStore {
    private val directory = File(context.noBackupFilesDir, name)
    private fun digest(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun file(scope: AccountScope, id: String) = File(directory, digest(scope.key) + "-" + digest(id) + ".buffer")
    private fun key(): ByteArray {
        val source = secret()
        try { require(source.size == 32); return Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(source, "HmacSHA256")) }.doFinal(DOMAIN) }
        finally { source.fill(0) }
    }
    private fun entries(): List<File> = (directory.listFiles() ?: emptyArray()).filter { it.isFile }
        .map { File(directory, it.name.removeSuffix(".bak").removeSuffix(".new")) }.distinctBy { it.name }
        .filter { it.name.endsWith(".buffer") }.also { require(it.size <= MAX_FILES) }
    private fun readFile(file: File): EditorBuffer? {
        if (!file.exists() && !File(file.path + ".bak").exists() && !File(file.path + ".new").exists()) return null
        val encoded = AtomicFile(file).openRead().use { input ->
            val output = ByteArrayOutputStream(); val chunk = ByteArray(8192)
            while (true) { val count = input.read(chunk); if (count < 0) break; require(output.size() + count <= MAX_BYTES); output.write(chunk, 0, count) }
            output.toByteArray()
        }
        require(encoded.size >= 30 && encoded[0] == 1.toByte())
        val derived = key()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derived, "AES"), GCMParameterSpec(128, encoded.copyOfRange(1, 13)))
            cipher.updateAAD(DOMAIN + file.name.toByteArray())
            val plain = cipher.doFinal(encoded.copyOfRange(13, encoded.size))
            try { return EditorBuffer.parse(Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(plain)).toString()) }
            finally { plain.fill(0) }
        } finally { derived.fill(0) }
    }
    override suspend fun stage(draft: AccountEditDraft, text: DraftText): EditorBuffer = GATE.withLock {
        check(directory.isDirectory || directory.mkdirs())
        val target = file(draft.scope, draft.id)
        readFile(target)?.let { check(it.anchoredAt(draft) || it.appliedTo(draft)) { "Another retained buffer requires review" } }
        val entry = EditorBuffer.create(draft, text)
        val plain = entry.json().toByteArray(); val derived = key()
        try {
            require(plain.size + 29 <= MAX_BYTES)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derived, "AES")); require(cipher.iv.size == 12)
            cipher.updateAAD(DOMAIN + target.name.toByteArray())
            val encoded = byteArrayOf(1) + cipher.iv + cipher.doFinal(plain)
            val existing = entries()
            require(target in existing || existing.size < MAX_FILES) { "Recovery buffer storage is full" }
            val occupied = (directory.listFiles() ?: emptyArray()).filter { it.isFile }.sumOf { it.length() }
            require(occupied + encoded.size <= MAX_TOTAL) { "Recovery buffer storage is full" }
            val atomic = AtomicFile(target); val output = atomic.startWrite()
            try { output.write(encoded); output.fd.sync(); atomic.finishWrite(output) }
            catch (failure: Exception) { atomic.failWrite(output); throw failure }
            val verified = checkNotNull(readFile(target))
            check(verified.token == entry.token && verified.text == text && verified.anchoredAt(draft))
            entry
        } finally { plain.fill(0); derived.fill(0) }
    }
    override suspend fun read(scope: AccountScope, id: String): EditorBuffer? = GATE.withLock {
        readFile(file(scope, id))?.also { require(it.scope == scope && it.noteId == id) }
    }
    override suspend fun clear(scope: AccountScope, id: String, token: String) = GATE.withLock {
        val target = file(scope, id)
        if (readFile(target)?.token == token) {
            AtomicFile(target).delete()
            check(!target.exists() && !File(target.path + ".bak").exists() && !File(target.path + ".new").exists())
        }
    }
    override suspend fun ids(scope: AccountScope): List<String> = GATE.withLock {
        val prefix = digest(scope.key) + "-"
        entries().filter { it.name.startsWith(prefix) }.map { target ->
            val value = checkNotNull(readFile(target)); require(value.scope == scope && target == file(scope, value.noteId)); value.noteId
        }.sorted()
    }
    companion object {
        const val DIRECTORY = "account-editor-buffers"
        const val MAX_FILES = 20
        const val MAX_BYTES = 32 * 1024 * 1024
        const val MAX_TOTAL = 64L * 1024 * 1024
        private val DOMAIN = "gnotes/account-editor-buffers/v1".toByteArray()
        private val GATE = Mutex()
    }
}
