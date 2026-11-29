package dev.rickd.gnotes.online

import kotlinx.serialization.json.*

object OnlineFixtures {
    val session = OnlineSession("10000000-0000-4000-8000-000000000001", "20000000-0000-4000-8000-000000000002", "synthetic", "synthetic_csrf_token_123456")
    const val NOTE_ID = "30000000-0000-4000-8000-000000000003"
    val note = OnlineNote(NOTE_ID, 9, "note", "active", "Synthetic title", "Synthetic body", listOf("tag"),
        "2026-11-29T01:00:00Z", null, null, true, true, "", false)
    val sessionJson get() = buildJsonObject {
        put("protocol", 1); put("account_id", session.accountId); put("epoch", session.epoch)
        put("username", session.username); put("csrf_token", session.csrf)
        put("capabilities", JsonArray(listOf("read", "snapshot", "changes").map(::JsonPrimitive)))
    }
    val noteJson get() = buildJsonObject {
        put("kind", "note"); put("note_id", NOTE_ID); put("version", "9"); put("state", "active")
        put("title", "Synthetic title"); put("content", "Synthetic body"); put("tags", JsonArray(listOf(JsonPrimitive("tag"))))
        put("created_at", "2026-11-29T01:00:00Z"); put("archived_at", JsonNull); put("deleted_at", JsonNull)
        put("pinned", true); put("favorited", true); put("background_color", ""); put("read_only", false)
    }
}
