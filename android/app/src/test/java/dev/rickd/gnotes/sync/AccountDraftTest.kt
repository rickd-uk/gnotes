package dev.rickd.gnotes.sync

import dev.rickd.gnotes.online.*
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AccountDraftTest {
    private val scope = AccountScope.from(OnlineFixtures.session)
    private val original = DraftText("Title", "Original", listOf("tag"))
    private fun draft() = AccountDraft(OnlineFixtures.NOTE_ID, 0, 0, original, 9, original)
    private fun id() = UUID.randomUUID().toString()

    @Test fun delayedReceiptAcknowledgesFrozenGenerationAndPreservesNewTyping() {
        val first = draft().edit(0, DraftText("Title", "First edit", listOf("tag")))
        val operation = first.operation(scope, id())
        val second = first.edit(1, DraftText("Title", "Later edit", listOf("tag")))
        val acknowledged = second.acknowledge(operation, UploadReceipt(operation.operationId, operation.noteId, 10))
        assertEquals("Later edit", acknowledged.text.markdown)
        assertEquals("First edit", acknowledged.base!!.markdown)
        assertEquals(1L, acknowledged.acknowledgedGeneration)
        assertTrue(acknowledged.dirty)
        val next = acknowledged.operation(scope, id())
        assertEquals(10L, next.baseVersion)
        assertNotEquals(operation.operationId, next.operationId)
        assertEquals(acknowledged, AccountDraft.parse(acknowledged.json()))
    }

    @Test fun staleWritesAndMisaddressedReceiptsCannotModifyDraft() {
        val changed = draft().edit(0, original)
        assertThrows(IllegalStateException::class.java) { changed.edit(0, original) }
        val op = changed.operation(scope, id())
        assertThrows(IllegalStateException::class.java) { changed.acknowledge(op, UploadReceipt(id(), op.noteId, 10)) }
        assertThrows(IllegalStateException::class.java) { changed.acknowledge(op, UploadReceipt(op.operationId, op.noteId, 8)) }
    }

    @Test fun conflictPrivacyDeletionAndLocksPreserveLocalRecoveryWhileBlockingUploads() {
        val changed = draft().edit(0, DraftText("Local", "Keep this edit", emptyList()))
        val conflict = changed.observe(OnlineFixtures.note.copy(version = 10, markdown = "Remote edit"))
        assertEquals("conflict", conflict.status)
        assertEquals("Keep this edit", conflict.text.markdown)
        assertEquals("Remote edit", conflict.remote!!.markdown)
        for (remote in listOf(OnlineFixtures.note.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList()),
            OnlineFixtures.note.copy(version = 11, kind = "deleted"), OnlineFixtures.note.copy(version = 11, readOnly = true),
            OnlineFixtures.note.copy(version = 11, state = "trashed"))) {
            val paused = conflict.observe(remote)
            assertNotEquals("ready", paused.status)
            assertNull(paused.remote)
            assertEquals(changed.text, paused.text)
            assertThrows(IllegalStateException::class.java) { paused.operation(scope, id()) }
            assertEquals(paused, paused.observe(OnlineFixtures.note))
        }
    }

    @Test fun equalVersionCannotReplaceARestrictedRemoteStateWithReadableText() {
        val restricted = draft().edit(0, original).observe(OnlineFixtures.note.copy(version = 10,
            kind = "private", title = null, markdown = null, tags = emptyList()))
        assertThrows(IllegalArgumentException::class.java) { restricted.observe(OnlineFixtures.note.copy(version = 10)) }
    }

    @Test fun delayedReceiptCannotLetAnOlderReadRegressTheNewAcknowledgedBase() {
        val first = draft().edit(0, original).observe(OnlineFixtures.note)
        val operation = first.operation(scope, id())
        val acknowledged = first.acknowledge(operation, UploadReceipt(operation.operationId, operation.noteId, 12))
        assertEquals(acknowledged, acknowledged.observe(OnlineFixtures.note.copy(version = 11)))
    }

    @Test fun exactVersionsAndOperationIdentitiesAreValidatedInReceipts() {
        val op = draft().edit(0, original).operation(scope, id())
        fun json(version: JsonPrimitive, operationId: String = op.operationId) = buildJsonObject {
            put("operation_id", operationId); put("note_id", op.noteId); put("outcome", "committed"); put("committed_version", version)
        }
        assertEquals(9007199254740993L, UploadReceipt.parse(json(JsonPrimitive("9007199254740993")), op).version)
        for (value in listOf(JsonPrimitive(10), JsonPrimitive("0"), JsonPrimitive("01"), JsonPrimitive("9223372036854775808"))) {
            assertThrows(Exception::class.java) { UploadReceipt.parse(json(value), op) }
        }
        assertThrows(Exception::class.java) { UploadReceipt.parse(json(JsonPrimitive("10"), id()), op) }
        assertFalse(op.toString().contains(original.markdown))
    }

    @Test fun textBoundsRejectMalformedUnicodeAndQueueDoesNotAliasCallerTags() {
        val tags = mutableListOf("one")
        val text = DraftText("", "", tags)
        tags += "two"
        assertEquals(listOf("one"), text.tags)
        assertThrows(IllegalArgumentException::class.java) { DraftText("\uD800", "", emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { DraftText("日".repeat(1366), "", emptyList()) }
    }
}
