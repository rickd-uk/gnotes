package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.util.UUID

class AccountEditDraft(val scope: AccountScope, val id: String, val generation: Long, val text: DraftText, val baseVersion: Long? = null, val pending: Boolean = true) {
    override fun toString() = "AccountEditDraft(redacted)"
}
data class AccountEditSummary(val id: String, val needsReview: Boolean)
interface AccountEditorAccess {
    suspend fun open(session: OnlineSession, id: String?): AccountEditDraft
    suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft
    suspend fun check(session: OnlineSession, draft: AccountEditDraft)
    suspend fun drafts(session: OnlineSession): List<AccountEditSummary>
}

/** No upload calls. Opening/reopening requires current access; subsequent disk saves also work offline. */
class RoomAccountEditorAccess(private val client: AccountUploadClient,
    private val database: suspend () -> AccountWorkDatabase) : AccountEditorAccess {
    private suspend fun identity(expected: OnlineSession): OnlineSession {
        val current = client.session()
        if (current.accountId != expected.accountId) throw OnlineFailure("Sign in to the original account.", 403, code = "access_denied")
        val db = database()
        if (db.work().partition(AccountScope.from(current).key)?.state != "quarantined") db.work().activate(AccountScope.from(current))
        if (current.epoch != expected.epoch) throw OnlineFailure("Server dataset changed. Review retained work.", 409, code = "epoch_mismatch")
        require("read" in current.capabilities)
        return current
    }
    private suspend fun readable(expected: OnlineSession, id: String): AccountDraft? {
        val session = identity(expected)
        val scope = AccountScope.from(session)
        val dao = database().work()
        val old = dao.draft(scope.key, id)?.draft()
        val note = try { client.read(session, id) }
        catch (failure: OnlineFailure) {
            if (failure.status == 404 && failure.code == "note_unavailable" && old != null && old.baseVersion == null &&
                old.remoteVersion == null && old.status == "ready" && old.pauseReason == null) {
                identity(expected); return old // A never-uploaded local create has no server record yet.
            }
            if (failure.status == 404 && failure.code == "note_unavailable") { identity(expected); dao.hold(scope, id, "note_unavailable") }
            throw failure
        }
        require(note.id == id)
        identity(expected)
        dao.observeRemote(scope, note, enqueueMissing = false)
        require(note.kind == "note" && !note.readOnly && note.state in setOf("active", "archived")) { "Note requires recovery or is not editable" }
        val draft = dao.draft(scope.key, id)?.draft()
        if (draft != null) check(draft.status == "ready" && draft.pauseReason == null && draft.baseVersion == note.version) {
            "Draft needs conflict review or its original request must be settled"
        }
        return draft ?: dao.beginEdit(scope, note)
    }
    override suspend fun open(session: OnlineSession, id: String?): AccountEditDraft {
        val current = identity(session)
        val scope = AccountScope.from(current)
        val draft = if (id == null) {
            require("create" in current.capabilities)
            database().work().create(scope, UUID.randomUUID().toString(), DraftText("", "", emptyList()))
        } else {
            require("edit" in current.capabilities)
            checkNotNull(readable(session, id))
        }
        return AccountEditDraft(scope, draft.noteId, draft.generation, draft.text, draft.baseVersion, draft.dirty)
    }
    override suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft {
        val saved = database().work().saveEditor(draft.scope, draft.id, draft.generation, draft.baseVersion, text)
        return AccountEditDraft(draft.scope, saved.noteId, saved.generation, saved.text, saved.baseVersion, saved.dirty)
    }
    override suspend fun check(session: OnlineSession, draft: AccountEditDraft) {
        require(AccountScope.from(session) == draft.scope)
        val current = checkNotNull(readable(session, draft.id))
        check(current.baseVersion == draft.baseVersion && current.generation == draft.generation) { "Draft changed; reopen after review" }
    }
    override suspend fun drafts(session: OnlineSession): List<AccountEditSummary> {
        val current = identity(session)
        val dao = database().work()
        val scope = AccountScope.from(current)
        val result = dao.editDraftIds(scope.key).mapNotNull { id ->
            dao.draft(scope.key, id)?.draft()?.takeIf { it.dirty }?.let { AccountEditSummary(id, it.status != "ready" || it.pauseReason != null) }
        }
        identity(session)
        return result // IDs/status only; titles and bodies require opening with a fresh access check.
    }
}
