package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.online.MobileProtocol.string
import kotlinx.serialization.json.*

data class AccountScope(val accountId: String, val epoch: String) {
    init { MobileProtocol.uuid(accountId); MobileProtocol.uuid(epoch) }
    val key get() = "$GNOTES_ORIGIN|$accountId|$epoch"
    companion object { fun from(session: OnlineSession) = AccountScope(session.accountId, session.epoch) }
}

class DraftText(val title: String, val markdown: String, tags: List<String>) {
    val tags = tags.toList()
    override fun equals(other: Any?) = other is DraftText && title == other.title && markdown == other.markdown && tags == other.tags
    override fun hashCode() = 31 * (31 * title.hashCode() + markdown.hashCode()) + tags.hashCode()
    init {
        fun bytes(value: String): Int {
            require(Charsets.UTF_8.newEncoder().canEncode(value))
            return value.toByteArray().size
        }
        require(bytes(title) <= 4096 && bytes(markdown) <= 1024 * 1024)
        require(tags.size <= 1000 && tags.sumOf { bytes(it).toLong() } <= 1024 * 1024)
    }
    override fun toString() = "DraftText(redacted)"
    fun json() = buildJsonObject {
        put("title", title); put("content", markdown); put("tags", JsonArray(tags.map(::JsonPrimitive)))
    }
    companion object {
        fun parse(json: JsonObject) = DraftText(json.string("title"), json.string("content"),
            json.getValue("tags").jsonArray.map { it.jsonPrimitive.let { tag -> require(tag.isString); tag.content } })
        fun from(note: OnlineNote): DraftText {
            require(note.kind == "note" && !note.readOnly && note.state in setOf("active", "archived"))
            return DraftText(checkNotNull(note.title), checkNotNull(note.markdown), note.tags.toList())
        }
    }
}

data class UploadOperation(
    val scope: AccountScope, val operationId: String, val noteId: String,
    val generation: Long, val baseVersion: Long?, val text: DraftText,
) {
    init {
        MobileProtocol.uuid(operationId); MobileProtocol.uuid(noteId)
        require(generation > 0 && (baseVersion == null || baseVersion > 0))
    }
    val action get() = if (baseVersion == null) "create" else "edit"
    fun json() = JsonObject(text.json() + buildJsonObject {
        put("epoch", scope.epoch); put("operation_id", operationId); put("note_id", noteId); put("action", action)
        baseVersion?.let { put("base_version", it.toString()) }
    })
    override fun toString() = "UploadOperation(redacted)"
}

data class UploadReceipt(val operationId: String, val noteId: String, val version: Long) {
    init { MobileProtocol.uuid(operationId); MobileProtocol.uuid(noteId); require(version > 0) }
    companion object {
        fun parse(json: JsonObject, operation: UploadOperation): UploadReceipt {
            require(json.string("outcome") == "committed")
            val raw = json.string("committed_version")
            require(raw.matches(Regex("[1-9][0-9]{0,18}")))
            return UploadReceipt(json.string("operation_id"), json.string("note_id"), raw.toLong()).also {
                require(it.operationId == operation.operationId && it.noteId == operation.noteId)
                require(it.version >= (operation.baseVersion ?: 1L))
            }
        }
    }
}

/** Values are retained while blocked; restricted drafts must never get normal previews. */
data class AccountDraft(
    val noteId: String, val generation: Long, val acknowledgedGeneration: Long,
    val text: DraftText, val baseVersion: Long?, val base: DraftText?,
    val status: String = "ready", val remoteVersion: Long? = null, val remote: DraftText? = null,
    val pauseReason: String? = null,
    val offlineVerifiedAt: Long = 0,
    val recoveredBuffer: String? = null,
) {
    init {
        MobileProtocol.uuid(noteId)
        require(generation >= 0 && acknowledgedGeneration in 0..generation)
        require((baseVersion == null) == (base == null) && (baseVersion == null || baseVersion > 0))
        require(status in setOf("ready", "conflict", "restricted", "unavailable", "blocked"))
        require(offlineVerifiedAt >= 0)
        recoveredBuffer?.let { MobileProtocol.uuid(it) }
    }
    val dirty get() = generation > acknowledgedGeneration
    fun edit(expectedGeneration: Long, next: DraftText): AccountDraft {
        check(status == "ready" && generation == expectedGeneration && generation < Long.MAX_VALUE)
        return copy(generation = generation + 1, text = next)
    }
    fun operation(scope: AccountScope, operationId: String): UploadOperation {
        check(status == "ready" && dirty)
        return UploadOperation(scope, operationId, noteId, generation, baseVersion, text)
    }
    fun acknowledge(operation: UploadOperation, receipt: UploadReceipt): AccountDraft {
        check(operation.noteId == noteId && receipt.noteId == noteId && receipt.operationId == operation.operationId)
        check(operation.baseVersion == baseVersion)
        check(acknowledgedGeneration < generation && operation.generation in (acknowledgedGeneration + 1)..generation)
        check(receipt.version >= (operation.baseVersion ?: 1L))
        // A delayed response acknowledges only its frozen generation, never newer typing.
        return copy(acknowledgedGeneration = operation.generation, baseVersion = receipt.version, base = operation.text)
    }
    fun observe(note: OnlineNote): AccountDraft {
        require(note.id == noteId)
        if (note.version < maxOf(remoteVersion ?: 0, baseVersion ?: 0)) return this
        val nextStatus = when {
            note.kind == "private" -> "restricted"
            note.kind == "deleted" -> "unavailable"
            note.readOnly || note.state == "trashed" -> "blocked"
            !dirty -> "ready"
            note.version != baseVersion -> "conflict"
            status == "conflict" && pauseReason == null -> "ready" // A settled receipt caught up to this observed version.
            else -> status
        }
        // Do not automatically unlock drafts or authorize resubmission when restrictions lift.
        val readable = note.kind == "note" && !note.readOnly && note.state != "trashed"
        val observed = if (readable) DraftText.from(note) else null
        val next = if (!dirty && readable && pauseReason == null) {
            copy(text = checkNotNull(observed), base = observed, baseVersion = note.version,
                status = "ready", remoteVersion = note.version, remote = observed)
        } else copy(status = nextStatus, remoteVersion = note.version, remote = observed)
        val sameVisibility = next.status == status || (next.status in setOf("ready", "conflict") && status in setOf("ready", "conflict"))
        require(note.version != remoteVersion || (sameVisibility && next.remote == remote)) {
            "Conflicting remote states share one version"
        }
        return next.copy(offlineVerifiedAt = 0)
    }
    fun json() = buildJsonObject {
        put("id", noteId); put("generation", generation); put("ack", acknowledgedGeneration)
        put("text", text.json()); put("base_version", baseVersion?.let(::JsonPrimitive) ?: JsonNull)
        put("base", base?.json() ?: JsonNull); put("status", status)
        put("remote_version", remoteVersion?.let(::JsonPrimitive) ?: JsonNull); put("remote", remote?.json() ?: JsonNull)
        put("pause_reason", pauseReason?.let(::JsonPrimitive) ?: JsonNull)
        put("offline_verified", offlineVerifiedAt)
        recoveredBuffer?.let { put("recovered_buffer", it) }
    }.toString()
    override fun toString() = "AccountDraft(redacted)"
    companion object {
        fun parse(value: String): AccountDraft {
            val j = Json.parseToJsonElement(value).jsonObject
            fun text(name: String) = j.getValue(name).takeUnless { it == JsonNull }?.jsonObject?.let(DraftText::parse)
            fun version(name: String) = j.getValue(name).takeUnless { it == JsonNull }?.jsonPrimitive?.long
            return AccountDraft(j.string("id"), j.getValue("generation").jsonPrimitive.long,
                j.getValue("ack").jsonPrimitive.long, checkNotNull(text("text")), version("base_version"), text("base"),
                j.string("status"), version("remote_version"), text("remote"),
                j["pause_reason"]?.takeUnless { it == JsonNull }?.jsonPrimitive?.content,
                j["offline_verified"]?.jsonPrimitive?.long ?: 0,
                j["recovered_buffer"]?.jsonPrimitive?.content)
        }
    }
}
