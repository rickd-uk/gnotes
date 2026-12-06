package dev.rickd.gnotes.sync

import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.RecoveryArchive
import java.io.*
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

/** Recovery evidence only. Decoding never activates a partition or queues an upload. */
class AccountRecoveryBundle(
    val scope: AccountScope, val partitionState: String, drafts: List<AccountDraft>,
    operations: List<UploadOperation>, val control: UploadControl, editorBuffers: List<EditorBuffer> = emptyList(),
) {
    val drafts = drafts.toList()
    val operations = operations.toList()
    val editorBuffers = editorBuffers.toList()
    init { validate() }
    internal fun validate() {
        require(partitionState in setOf("active", "quarantined"))
        require(drafts.size <= RecoveryArchive.MAX_NOTES && operations.size <= drafts.size)
        require(control.retryAt >= 0 && control.failures in 0..16)
        require(control.reason == null || control.reason in setOf("retry", "sign_in", "access_denied", "protocol", "storage", "recovery"))
        val byId = drafts.associateBy { it.noteId }
        require(byId.size == drafts.size)
        require(operations.map { it.operationId }.toSet().size == operations.size)
        require(operations.map { it.noteId }.toSet().size == operations.size)
        require(editorBuffers.size <= 20 && editorBuffers.map { it.token }.toSet().size == editorBuffers.size &&
            editorBuffers.map { it.noteId }.toSet().size == editorBuffers.size)
        require(editorBuffers.all { it.scope == scope && it.noteId in byId })
        for (draft in drafts) {
            require(draft.remoteVersion == null || draft.remoteVersion > 0)
            require(draft.remote == null || draft.remoteVersion != null)
            require(draft.pauseReason == null || draft.pauseReason.length in 1..128)
        }
        for (operation in operations) {
            require(operation.scope == scope)
            val draft = checkNotNull(byId[operation.noteId])
            require(operation.generation > draft.acknowledgedGeneration && operation.generation <= draft.generation)
            require(operation.baseVersion == draft.baseVersion)
            if (operation.generation == draft.generation) require(operation.text == draft.text)
        }
    }
    override fun toString() = "AccountRecoveryBundle(redacted)"
}

/** Account work has a distinct authenticated signature and never uses the local-notebook format. */
object AccountRecoveryArchive {
    private val magic = "GNOTESAW".toByteArray(Charsets.US_ASCII)
    private const val MAX = RecoveryArchive.MAX_PAYLOAD_BYTES
    private class WipingBuffer : ByteArrayOutputStream() {
        fun clear() { buf.fill(0); reset() }
    }
    private fun DataOutputStream.field(value: String) {
        require(value.length <= MAX)
        require(Charsets.UTF_8.newEncoder().canEncode(value))
        val bytes = value.toByteArray(Charsets.UTF_8)
        try { require(bytes.size.toLong() + size() + 4 <= MAX); writeInt(bytes.size); write(bytes) }
        finally { bytes.fill(0) }
    }
    private fun DataInputStream.field(): String {
        val size = readInt()
        require(size in 0..MAX && size <= available())
        val bytes = ByteArray(size).also(::readFully)
        return try { Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString() } finally { bytes.fill(0) }
    }
    private fun DataOutputStream.optional(value: String?) { writeBoolean(value != null); value?.let { field(it) } }
    private fun DataInputStream.optional(): String? = when (readUnsignedByte()) {
        0 -> null
        1 -> field()
        else -> throw IllegalArgumentException("Invalid optional field")
    }

    private fun encode(bundle: AccountRecoveryBundle): ByteArray {
        bundle.validate()
        val bytes = WipingBuffer()
        try {
        val output = DataOutputStream(bytes)
        output.field(GNOTES_ORIGIN); output.field(bundle.scope.accountId); output.field(bundle.scope.epoch)
        output.field(bundle.partitionState)
        output.optional(bundle.control.reason); output.writeLong(bundle.control.retryAt); output.writeInt(bundle.control.failures)
        output.writeInt(bundle.drafts.size)
        bundle.drafts.forEach { output.field(it.json()) }
        output.writeInt(bundle.operations.size)
        bundle.operations.forEach {
            output.field(it.operationId); output.field(it.noteId); output.writeLong(it.generation)
            output.writeLong(it.baseVersion ?: 0); output.field(it.text.json().toString())
        }
        if (bundle.editorBuffers.isNotEmpty()) {
            output.writeInt(0x45424631) // EBF1: optional, bounded editor-buffer extension. Old readers reject trailing data.
            output.writeInt(bundle.editorBuffers.size)
            bundle.editorBuffers.forEach { output.field(it.json()) }
        }
        require(bytes.size() <= MAX)
        return bytes.toByteArray()
        } finally { bytes.clear() }
    }

    fun encrypt(bundle: AccountRecoveryBundle, passphrase: CharArray): ByteArray {
        require(passphrase.size in 12..1024)
        return RecoveryArchive.encryptPayload(encode(bundle), passphrase, magic)
    }
    internal fun snapshotDigest(bundle: AccountRecoveryBundle): String {
        val ordered = AccountRecoveryBundle(bundle.scope, bundle.partitionState, bundle.drafts.sortedBy { it.noteId },
            bundle.operations.sortedBy { it.operationId }, bundle.control, bundle.editorBuffers.sortedBy { it.noteId })
        val plain = encode(ordered)
        return try {
            java.security.MessageDigest.getInstance("SHA-256").run {
                update("GNOTESAW-SNAPSHOT-V1\u0000".toByteArray())
                digest(plain).joinToString("") { "%02x".format(it) }
            }
        }
        finally { plain.fill(0) }
    }

    fun decrypt(archive: ByteArray, passphrase: CharArray): AccountRecoveryBundle {
        val plain = RecoveryArchive.decryptPayload(archive, passphrase, magic)
        try {
            val input = DataInputStream(ByteArrayInputStream(plain))
            require(input.field() == GNOTES_ORIGIN)
            val scope = AccountScope(input.field(), input.field())
            val state = input.field()
            val control = UploadControl(input.optional(), input.readLong(), input.readInt())
            val count = input.readInt().also { require(it in 0..RecoveryArchive.MAX_NOTES) }
            val drafts = List(count) { AccountDraft.parse(input.field()) }
            val operationCount = input.readInt().also { require(it in 0..count) }
            val operations = List(operationCount) {
                val id = input.field(); val note = input.field(); val generation = input.readLong()
                val base = input.readLong().also { require(it >= 0) }.takeUnless { it == 0L }
                UploadOperation(scope, id, note, generation, base,
                    DraftText.parse(Json.parseToJsonElement(input.field()).jsonObject))
            }
            val buffers = if (input.available() == 0) emptyList() else {
                require(input.readInt() == 0x45424631)
                val countBuffers = input.readInt().also { require(it in 1..20) }
                List(countBuffers) { EditorBuffer.parse(input.field()) }
            }
            require(input.available() == 0)
            return AccountRecoveryBundle(scope, state, drafts, operations, control, buffers)
        } finally { plain.fill(0) }
    }
}

fun interface AccountRecoverySource {
    /** Atomic local snapshot only. The controller separately authorizes access to its contents. */
    suspend fun snapshot(scope: AccountScope): AccountRecoveryBundle
}

/** Internal foreground actions; UI and persistent reconciliation are a separate integration step. */
class AccountRecoveryController(
    private val source: AccountRecoverySource, private val client: AccountUploadClient,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private suspend fun identity(scope: AccountScope): OnlineSession {
        val current = client.session()
        if (current.accountId != scope.accountId) throw OnlineFailure("Sign in to the original account.", 403)
        require("read" in current.capabilities)
        return current
    }

    private suspend fun authorize(bundle: AccountRecoveryBundle, digest: String, action: String,
        authorization: LocalRecoveryAuthorization?, selectedNoteId: String? = null, preflightOnly: Boolean = false) {
        bundle.validate()
        val session = identity(bundle.scope)
        val restricted = mutableListOf<String>()
        val drafts = if (selectedNoteId == null) bundle.drafts else listOf(bundle.drafts.single { it.noteId == selectedNoteId })
        for (draft in drafts) {
            currentCoroutineContext().ensureActive()
            val current = try { client.read(session, draft.noteId) }
            catch (failure: OnlineFailure) {
                if (failure.status == 404 && failure.code == "note_unavailable" &&
                    draft.base == null && draft.remoteVersion == null && draft.status == "ready" &&
                    bundle.editorBuffers.none { it.noteId == draft.noteId && it.baseVersion != null }) continue
                throw failure // Unknown/transferred ownership is never inferred from a file.
            }
            require(current.id == draft.noteId)
            if (current.kind in setOf("private", "deleted")) restricted += draft.noteId
            else require(current.kind == "note" && current.title != null && current.markdown != null)
        }
        val verified = identity(bundle.scope)
        if (verified.epoch != session.epoch) throw LocalRecoveryContextChanged()
        if (restricted.isEmpty()) {
            if (authorization != null) throw LocalRecoveryContextChanged()
            return
        }
        if ("local_recovery" !in verified.capabilities) throw OnlineFailure(
            "This server needs an update for private or deleted-draft recovery.", 404, code = "endpoint_unavailable")
        if (restricted.size > 100) throw LocalRecoveryBatchTooLarge()
        val target = LocalRecoveryCheck(AccountScope.from(verified), action, digest, restricted.sorted())
        if (authorization == null) throw LocalRecoveryProofRequired(target)
        if (!authorization.check.sameRequest(target)) throw LocalRecoveryContextChanged()
        if (preflightOnly) return // Recheck after encryption before consuming the single-use MFA proof.
        client.authorizeLocalRecovery(verified, target, authorization.proof)
        currentCoroutineContext().ensureActive()
    }

    /** Consumes passphrase. Returns only after close and exact bounded encrypted read-back. */
    suspend fun export(scope: AccountScope, document: RecoveryDocument, passphrase: CharArray,
        authorization: LocalRecoveryAuthorization? = null) {
        try { withContext(dispatcher) {
            identity(scope) // Do not read another account's local content before verification.
            val bundle = source.snapshot(scope)
            require(bundle.scope == scope)
            val digest = AccountRecoveryArchive.snapshotDigest(bundle)
            authorize(bundle, digest, "export", authorization, preflightOnly = true)
            val encrypted = AccountRecoveryArchive.encrypt(bundle, passphrase)
            try {
                // KDF can be slow; recheck access before handing bytes to a file provider.
                authorize(bundle, digest, "export", authorization)
                currentCoroutineContext().ensureActive()
                document.write(encrypted)
                val saved = document.read().use(RecoveryArchive::readBounded)
                try { check(saved.contentEquals(encrypted)) { "Recovery file verification failed" } }
                finally { saved.fill(0) }
            } finally { encrypted.fill(0) }
        } } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }

    /** Retains the exact authenticated bytes only inside an authorized, bounded operation. */
    internal suspend fun <T> withOpenedArchive(accountId: String, document: RecoveryDocument, passphrase: CharArray,
        action: String = "review", authorization: LocalRecoveryAuthorization? = null,
        selectedNoteId: String? = null, expectedGeneration: Long? = null, selectedBuffer: String? = null,
        consume: suspend (AccountRecoveryBundle, ByteArray) -> T): T {
        try { return withContext(dispatcher) {
            MobileProtocol.uuid(accountId)
            val current = client.session()
            if (current.accountId != accountId) throw OnlineFailure("Sign in to the original account.", 403)
            require("read" in current.capabilities)
            val encrypted = document.read().use(RecoveryArchive::readBounded)
            try {
                val bundle = AccountRecoveryArchive.decrypt(encrypted, passphrase)
                require(bundle.scope.accountId == accountId) { "Recovery file belongs to another account" }
                if (selectedNoteId != null) {
                    require(action == "copy" && expectedGeneration != null)
                    val generation = if (selectedBuffer == null) bundle.drafts.single { it.noteId == selectedNoteId }.generation
                        else bundle.editorBuffers.single { it.token == selectedBuffer && it.noteId == selectedNoteId }.generation
                    if (generation != expectedGeneration) throw LocalRecoveryContextChanged()
                } else require(expectedGeneration == null && selectedBuffer == null)
                authorize(bundle, recoveryArtifactDigest(encrypted), action, authorization, selectedNoteId)
                currentCoroutineContext().ensureActive()
                consume(bundle, encrypted)
            } finally { encrypted.fill(0) }
        } } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }

    /** The authenticated file supplies its epoch; it must still belong to the verified account. */
    suspend fun openForAccount(accountId: String, document: RecoveryDocument, passphrase: CharArray,
        authorization: LocalRecoveryAuthorization? = null): AccountRecoveryBundle =
        withOpenedArchive(accountId, document, passphrase, authorization = authorization) { bundle, _ -> bundle }

    /** Authorized in-memory evidence, never an instruction to replay operations or discard live work. */
    suspend fun open(scope: AccountScope, document: RecoveryDocument, passphrase: CharArray,
        authorization: LocalRecoveryAuthorization? = null): AccountRecoveryBundle {
        try { return withContext(dispatcher) {
            identity(scope)
            val encrypted = document.read().use(RecoveryArchive::readBounded)
            try {
                val bundle = AccountRecoveryArchive.decrypt(encrypted, passphrase)
                require(bundle.scope == scope) { "Recovery file belongs to a different account or dataset" }
                authorize(bundle, recoveryArtifactDigest(encrypted), "review", authorization)
                bundle
            } finally { encrypted.fill(0) }
        } } finally { passphrase.fill('\u0000'); authorization?.proof?.clear() }
    }
}
