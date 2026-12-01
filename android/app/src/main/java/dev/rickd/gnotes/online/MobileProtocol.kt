package dev.rickd.gnotes.online

import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.*

const val GNOTES_ORIGIN = "https://gnotes.rickd.dev"

class OnlineFailure(val reason: String, val status: Int = 0, val retryAfterSeconds: Long? = null, val code: String? = null) : Exception(reason)

data class OnlineSnapshot(val notes: List<OnlineNote>, val cursor: String?)
data class OnlineChanges(val records: List<OnlineNote>, val cursor: String, val hasMore: Boolean, val encodedBytes: Int = 0)

fun mergeOnlineRecords(existing: List<OnlineNote>, records: List<OnlineNote>): List<OnlineNote> {
    return mergeVersionedRecords(existing.associateBy { it.id }, records).values.filter { it.kind != "deleted" }
}

fun mergeVersionedRecords(existing: Map<String, OnlineNote>, records: List<OnlineNote>): Map<String, OnlineNote> {
    val current = LinkedHashMap(existing)
    for (note in records) {
        val old = current[note.id]
        require(old == null || note.version != old.version || note == old) { "Conflicting states share one version" }
        if (old == null || note.version >= old.version) current[note.id] = note
    }
    require(current.size <= 10_000)
    // Keep tombstones until this page is fully merged, so an older duplicate cannot resurrect a note.
    return current
}

fun orderedOnlineNotes(notes: List<OnlineNote>, filter: String): List<OnlineNote> {
    fun date(note: OnlineNote): Instant? = (when (filter) {
        "archived" -> note.archivedAt
        "trashed" -> note.deletedAt
        else -> note.createdAt
    })?.let(Instant::parse)
    return notes.sortedWith(compareByDescending<OnlineNote> { (filter == "all" || filter == "active") && it.pinned }
        .thenByDescending { date(it) }.thenByDescending { it.id })
}

data class OnlineSession(val accountId: String, val epoch: String, val username: String, val csrf: String,
    val capabilities: Set<String> = setOf("read", "snapshot", "changes")) {
    // Do not include session material in diagnostic output.
    override fun toString() = "OnlineSession(redacted)"
}

data class OnlineNote(
    val id: String, val version: Long, val kind: String, val state: String,
    val title: String?, val markdown: String?, val tags: List<String>,
    val createdAt: String?, val archivedAt: String?, val deletedAt: String?,
    val pinned: Boolean, val favorited: Boolean, val color: String, val readOnly: Boolean,
)

object MobileProtocol {
    fun objectFrom(body: ByteArray): JsonObject = Json.parseToJsonElement(
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(body)).toString()).jsonObject

    fun session(json: JsonObject): OnlineSession {
        require(!json.getValue("protocol").jsonPrimitive.isString)
        require(json.getValue("protocol").jsonPrimitive.int == 1)
        val capabilities = json.getValue("capabilities").jsonArray.map { it.jsonPrimitive.content }.toSet()
        require(capabilities.containsAll(setOf("read", "snapshot", "changes")))
        return OnlineSession(uuid(json.string("account_id")), uuid(json.string("epoch")),
            json.string("username"), json.string("csrf_token").also { require(it.matches(Regex("[A-Za-z0-9_-]{16,512}"))) }, capabilities)
    }

    fun note(json: JsonObject): OnlineNote {
        val id = uuid(json.string("note_id"))
        val rawVersion = json.string("version")
        require(rawVersion.matches(Regex("[1-9][0-9]{0,18}")))
        val version = rawVersion.toLong().also { require(it > 0) }
        val kind = json.string("kind")
        if (kind == "deleted") return OnlineNote(id, version, kind, "", null, null, emptyList(),
            null, null, null, false, false, "", true)
        val state = json.string("state").also { require(it in setOf("active", "archived", "trashed")) }
        if (kind == "private") {
            val hide = json.boolean("hide_title")
            val title = if (hide) null else json.nullableString("title")
            require(title == null || title.toByteArray().size <= 4096)
            // Never retain body/tags/preview from a private record, even unknown future fields.
            return OnlineNote(id, version, kind, state, title, null, emptyList(), null, null, null,
                false, false, "", json.boolean("read_only"))
        }
        require(kind == "note")
        val title = json.string("title")
        val body = json.string("content")
        require(title.toByteArray().size <= 4096 && body.toByteArray().size <= 1024 * 1024)
        val tags = json.getValue("tags").jsonArray.map { it.jsonPrimitive.let { value -> require(value.isString); value.content } }
        require(tags.size <= 1000 && tags.sumOf { it.length } <= 1024 * 1024)
        fun date(name: String, nullable: Boolean): String? {
            val value = if (nullable) json.nullableString(name) else json.string(name)
            value?.let(Instant::parse)
            return value
        }
        return OnlineNote(id, version, kind, state, title, body, tags, date("created_at", false),
            date("archived_at", true), date("deleted_at", true), json.boolean("pinned"),
            json.boolean("favorited"), json.string("background_color"), json.boolean("read_only"))
    }

    fun uuid(value: String): String = value.also { require(UUID.fromString(it).toString() == it) }
    fun JsonObject.string(name: String): String = getValue(name).jsonPrimitive.let { require(it.isString); it.content }
    fun JsonObject.nullableString(name: String): String? = if (getValue(name) == JsonNull) null else string(name)
    fun JsonObject.boolean(name: String): Boolean = getValue(name).jsonPrimitive.let { require(!it.isString); it.boolean }
    fun token(value: String): String = value.also { require(it.length in 1..2048) }
}
