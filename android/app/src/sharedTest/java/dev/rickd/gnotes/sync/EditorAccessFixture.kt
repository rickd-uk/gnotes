package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred

class EditorAccessFixture : AccountEditorAccess {
    var current = AccountEditDraft(AccountScope.from(OnlineFixtures.session), OnlineFixtures.NOTE_ID, 0,
        DraftText("Website title", "Website Markdown", listOf("keep-tag")), 9, false)
    var blocked: CompletableDeferred<Unit>? = null
    var fail = false
    var deny = false
    var checks = 0
    var checkBlocked: CompletableDeferred<Unit>? = null
    var checkFailure: Exception? = null
    var checked: AccountEditDraft? = null
    var syncs = 0
    var syncBlocked: CompletableDeferred<Unit>? = null
    var syncFailure = false
    var syncRun = UploadRun("complete", 1)
    var syncPending: Boolean? = null
    var enableBuffers = false
    var failPreserve = false
    var preserveBlocked: CompletableDeferred<Unit>? = null
    var buffer: EditorBuffer? = null
    var saveAttempts = 0
    val recovered = mutableListOf<DraftText>()
    val saved = mutableListOf<DraftText>()
    override suspend fun open(session: OnlineSession, id: String?): AccountEditDraft {
        buffer?.let {
            if (!fail && it.anchoredAt(current)) {
                current = current.copy(generation = current.generation + 1, text = it.text, pending = true, restored = true)
                buffer = null
            } else return current.copy(retained = it)
        }
        return current
    }
    override suspend fun preserve(draft: AccountEditDraft, text: DraftText): Boolean {
        preserveBlocked?.await()
        if (!enableBuffers || failPreserve) return false
        buffer = EditorBuffer.create(draft, text); return true
    }
    override suspend fun recoverRetained(session: OnlineSession, draft: AccountEditDraft): String {
        if (deny) throw OnlineFailure("Access changed", 403)
        val retained = checkNotNull(buffer)
        recovered += retained.text; buffer = null
        return retained.token
    }
    override suspend fun drafts(session: OnlineSession) = listOf(AccountEditSummary(current.id, false))
    override suspend fun synchronize(session: OnlineSession, id: String): AccountDraftSync {
        syncs++; syncBlocked?.await()
        if (syncFailure) throw IOException("Synthetic lost response")
        return AccountDraftSync(syncRun, if (syncRun.state == "complete") emptyList() else drafts(session),
            syncPending ?: (syncRun.state != "complete"), syncRun.paused > 0)
    }
    override suspend fun check(session: OnlineSession, draft: AccountEditDraft): Boolean {
        checks++; checked = draft; checkBlocked?.await(); checkFailure?.let { throw it }
        if (deny) throw OnlineFailure("Access changed", 403)
        return current.offline
    }
    override suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft {
        saveAttempts++
        if (enableBuffers && !failPreserve) buffer = EditorBuffer.create(draft, text)
        blocked?.await()
        if (fail) throw EditorSaveFailure(enableBuffers && !failPreserve, IOException("Synthetic disk full"))
        check(draft.generation == current.generation && draft.baseVersion == current.baseVersion)
        saved += text
        current = AccountEditDraft(draft.scope, draft.id, draft.generation + 1, text, draft.baseVersion, true, draft.offline)
        buffer = null
        return current
    }
}
