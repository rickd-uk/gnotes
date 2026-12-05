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
    val saved = mutableListOf<DraftText>()
    override suspend fun open(session: OnlineSession, id: String?) = current
    override suspend fun drafts(session: OnlineSession) = listOf(AccountEditSummary(current.id, false))
    override suspend fun check(session: OnlineSession, draft: AccountEditDraft) {
        checks++; if (deny) throw OnlineFailure("Access changed", 403)
    }
    override suspend fun save(draft: AccountEditDraft, text: DraftText): AccountEditDraft {
        blocked?.await()
        if (fail) throw IOException("Synthetic disk full")
        check(draft.generation == current.generation && draft.baseVersion == current.baseVersion)
        saved += text
        current = AccountEditDraft(draft.scope, draft.id, draft.generation + 1, text, draft.baseVersion, true)
        return current
    }
}
