package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.MobileProtocol
import kotlinx.serialization.json.*
import java.util.UUID

class EditorBuffer(val scope: AccountScope, val noteId: String, val token: String,
    val generation: Long, val baseVersion: Long?, val anchor: DraftText, val text: DraftText) {
    init { MobileProtocol.uuid(noteId); MobileProtocol.uuid(token); require(generation in 0 until Long.MAX_VALUE); require(baseVersion == null || baseVersion > 0) }
    fun anchoredAt(draft: AccountEditDraft) = scope == draft.scope && noteId == draft.id && generation == draft.generation &&
        baseVersion == draft.baseVersion && anchor == draft.text
    fun appliedTo(draft: AccountEditDraft) = scope == draft.scope && noteId == draft.id && generation + 1 == draft.generation &&
        baseVersion == draft.baseVersion && text == draft.text
    fun json() = buildJsonObject {
        put("account", scope.accountId); put("epoch", scope.epoch); put("note", noteId); put("token", token)
        put("generation", generation); put("base", baseVersion?.let(::JsonPrimitive) ?: JsonNull)
        put("anchor", anchor.json()); put("text", text.json())
    }.toString()
    override fun toString() = "EditorBuffer(redacted)"
    companion object {
        fun create(draft: AccountEditDraft, text: DraftText) = EditorBuffer(draft.scope, draft.id, UUID.randomUUID().toString(),
            draft.generation, draft.baseVersion, draft.text, text)
        fun parse(value: String): EditorBuffer {
            val j = Json.parseToJsonElement(value).jsonObject
            fun string(key: String) = j.getValue(key).jsonPrimitive.content
            return EditorBuffer(AccountScope(string("account"), string("epoch")), string("note"), string("token"),
                j.getValue("generation").jsonPrimitive.long, j.getValue("base").takeUnless { it == JsonNull }?.jsonPrimitive?.long,
                DraftText.parse(j.getValue("anchor").jsonObject), DraftText.parse(j.getValue("text").jsonObject))
        }
    }
}
interface EditorBufferStore {
    suspend fun stage(draft: AccountEditDraft, text: DraftText): EditorBuffer?
    suspend fun read(scope: AccountScope, id: String): EditorBuffer?
    suspend fun clear(scope: AccountScope, id: String, token: String)
    suspend fun ids(scope: AccountScope): List<String>
}
object NoEditorBuffers : EditorBufferStore {
    override suspend fun stage(draft: AccountEditDraft, text: DraftText): EditorBuffer? = null
    override suspend fun read(scope: AccountScope, id: String): EditorBuffer? = null
    override suspend fun clear(scope: AccountScope, id: String, token: String) {}
    override suspend fun ids(scope: AccountScope) = emptyList<String>()
}
class EditorSaveFailure(val buffered: Boolean, cause: Exception) : Exception("Editor save failed; recovery status retained", cause)
