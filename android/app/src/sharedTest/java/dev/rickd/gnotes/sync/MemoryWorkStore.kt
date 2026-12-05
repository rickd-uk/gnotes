package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.util.UUID

/** Synthetic test double; the real SQLCipher transactions are tested on Android. */
class MemoryWorkStore : AccountWorkStore {
    val partitions = linkedMapOf<AccountScope, String>()
    val drafts = linkedMapOf<Pair<AccountScope, String>, AccountDraft>()
    val operations = linkedMapOf<Pair<AccountScope, String>, UploadOperation>()
    val controls = mutableMapOf<AccountScope, UploadControl>()
    var failAcknowledgment = false
    fun seed(scope: AccountScope, draft: AccountDraft) {
        partitions[scope] = "active"; drafts[scope to draft.noteId] = draft
        if (draft.dirty) operations[scope to draft.noteId] = draft.operation(scope, UUID.randomUUID().toString())
    }
    fun edit(scope: AccountScope, id: String, text: DraftText) {
        val old = drafts.getValue(scope to id)
        drafts[scope to id] = old.edit(old.generation, text)
    }
    override suspend fun partitionState(scope: AccountScope) = partitions[scope]
    override suspend fun activate(scope: AccountScope) {
        check(partitions[scope] != "quarantined")
        partitions.keys.filter { it.accountId == scope.accountId && it.epoch != scope.epoch }.toList().forEach { partitions[it] = "quarantined" }
        partitions[scope] = "active"
    }
    override suspend fun control(scope: AccountScope) = controls[scope] ?: UploadControl()
    override suspend fun control(scope: AccountScope, value: UploadControl) { controls[scope] = value }
    override suspend fun draftIds(scope: AccountScope, after: String, limit: Int) = drafts.keys
        .filter { it.first == scope && it.second > after }.map { it.second }.sorted().take(limit)
    override suspend fun reconcileRemote(scope: AccountScope, note: OnlineNote) {
        val key = scope to note.id
        val old = drafts[key] ?: return
        var next = old.observe(note)
        if (next.dirty && next.status == "conflict" && next.pauseReason == null && operations[key] == null)
            next = next.copy(pauseReason = "version_conflict")
        drafts[key] = next
    }
    override suspend fun pendingIds(scope: AccountScope) = operations.keys.filter { it.first == scope }.map { it.second }
    override suspend fun pending(scope: AccountScope, id: String): UploadOperation? {
        check(partitions[scope] == "active")
        val draft = drafts[scope to id] ?: return null
        if (draft.pauseReason != null || draft.status !in setOf("ready", "conflict")) return null
        return operations[scope to id]
    }
    override suspend fun acknowledge(scope: AccountScope, receipt: UploadReceipt) {
        if (failAcknowledgment) throw java.io.IOException("Synthetic disk failure")
        val key = scope to receipt.noteId
        val operation = operations[key] ?: return
        val next = drafts.getValue(key).acknowledge(operation, receipt)
        drafts[key] = next; operations.remove(key)
        if (next.dirty && next.status == "ready") operations[key] = next.operation(scope, UUID.randomUUID().toString())
    }
    override suspend fun hold(scope: AccountScope, noteId: String, reason: String) {
        val key = scope to noteId
        val old = drafts[key] ?: return
        val status = when {
            old.status in setOf("restricted", "unavailable") -> old.status
            reason == "version_conflict" -> "conflict"
            reason == "note_locked" -> "restricted"
            reason == "note_unavailable" -> "unavailable"
            else -> "blocked"
        }
        drafts[key] = old.copy(status = status, pauseReason = reason)
    }
    override suspend fun observe(scope: AccountScope, note: OnlineNote) {
        val key = scope to note.id
        val old = drafts[key] ?: return
        var next = old.observe(note)
        if (next.dirty && next.status == "conflict" && next.pauseReason == null && operations[key] == null) next = next.copy(pauseReason = "version_conflict")
        drafts[key] = next
        if (next.dirty && next.status == "ready" && operations[key] == null) operations[key] = next.operation(scope, UUID.randomUUID().toString())
    }
    override suspend fun draft(scope: AccountScope, id: String) = drafts[scope to id]
    override suspend fun resolve(scope: AccountScope, id: String, generation: Long, remote: OnlineNote, choice: ConflictChoice) {
        val key = scope to id
        val old = drafts.getValue(key)
        check(old.generation == generation && old.pauseReason == "version_conflict")
        val text = DraftText.from(remote)
        val next = old.copy(generation = generation + 1, base = text, baseVersion = remote.version,
            text = if (choice == ConflictChoice.USE_LOCAL) old.text else text,
            acknowledgedGeneration = if (choice == ConflictChoice.USE_LOCAL) old.acknowledgedGeneration else generation + 1,
            status = "ready", pauseReason = null, remoteVersion = remote.version, remote = text)
        drafts[key] = next; operations.remove(key)
        if (next.dirty) operations[key] = next.operation(scope, UUID.randomUUID().toString())
    }
    override suspend fun summary(scope: AccountScope): WorkSummary {
        val values = drafts.filterKeys { it.first == scope }.values
        return WorkSummary(values.size, values.count { it.dirty }, operations.keys.count { it.first == scope },
            values.count { it.status != "ready" }, values.count { it.status == "restricted" }, partitions[scope] == "quarantined")
    }
}
