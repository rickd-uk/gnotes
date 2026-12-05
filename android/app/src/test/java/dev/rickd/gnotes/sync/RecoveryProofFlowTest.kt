package dev.rickd.gnotes.sync

import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.*
import java.io.ByteArrayInputStream
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryProofFlowTest {
    private val original = AccountRecoveryArchive.decrypt(AccountRecoveryFixtures.archive(), AccountRecoveryFixtures.PASSWORD.toCharArray())
    private val scope = original.scope
    private fun pass() = AccountRecoveryFixtures.PASSWORD.toCharArray()
    private fun proof() = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
    private fun cleared(value: LocalRecoveryProof) = assertTrue(listOf(value.password, value.mfaCode, value.privacyCode).all { it.all { char -> char == '\u0000' } })
    private class Document(var bytes: ByteArray = AccountRecoveryFixtures.archive()) : RecoveryDocument {
        var writes = 0
        override fun read() = ByteArrayInputStream(bytes)
        override fun write(archive: ByteArray) { writes++; bytes = archive.copyOf() }
    }
    private class Client : AccountUploadClient {
        var identity = OnlineFixtures.session.copy(capabilities = OnlineFixtures.session.capabilities + "local_recovery")
        var kind = "private"
        var readFailure: OnlineFailure? = null
        var proofFailure: Exception? = null
        var block: CompletableDeferred<Unit>? = null
        var reads = 0
        val calls = mutableListOf<LocalRecoveryCheck>()
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String): OnlineNote {
            reads++; readFailure?.let { throw it }
            return OnlineFixtures.note.copy(id = id, kind = kind, title = if (kind == "note") "Current" else null,
                markdown = if (kind == "note") "Current body" else null, tags = emptyList())
        }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Recovery must not upload")
        override suspend fun authorizeLocalRecovery(session: OnlineSession, check: LocalRecoveryCheck, proof: LocalRecoveryProof) {
            assertEquals("Synthetic account password", String(proof.password))
            calls += check; block?.await(); proofFailure?.let { throw it }
        }
    }
    private fun controller(client: Client, dispatcher: CoroutineDispatcher, source: () -> AccountRecoveryBundle = { original }) =
        AccountRecoveryController(AccountRecoverySource { source() }, client, dispatcher)
    private suspend fun challenge(controller: AccountRecoveryController, document: Document): LocalRecoveryCheck {
        val failure = runCatching { controller.openForAccount(scope.accountId, document, pass()) }.exceptionOrNull()
        assertTrue(failure is LocalRecoveryProofRequired)
        return (failure as LocalRecoveryProofRequired).check
    }
    @Test fun privateAndDeletedDraftsRequireExplicitBoundProofBeforeReturningAnyText() = runTest {
        for (kind in listOf("private", "deleted")) {
            val client = Client().apply { this.kind = kind }; val document = Document()
            val controller = controller(client, StandardTestDispatcher(testScheduler))
            val target = challenge(controller, document)
            assertEquals("review", target.action); assertEquals(recoveryArtifactDigest(document.bytes), target.artifactSha256)
            assertEquals(listOf(OnlineFixtures.NOTE_ID), target.noteIds); assertTrue(client.calls.isEmpty())
            val proof = proof()
            val opened = controller.openForAccount(scope.accountId, document, pass(), LocalRecoveryAuthorization(target, proof))
            assertEquals(original.drafts, opened.drafts); assertEquals(1, client.calls.size); cleared(proof)
        }
    }
    @Test fun differentFileEpochActionOrRestrictedSetCannotConsumePriorConfirmation() = runTest {
        val client = Client(); val document = Document(); val controller = controller(client, StandardTestDispatcher(testScheduler))
        val target = challenge(controller, document)
        document.bytes = AccountRecoveryArchive.encrypt(original, pass()) // Same text, different encrypted artifact.
        val secret = proof()
        assertTrue(runCatching { controller.openForAccount(scope.accountId, document, pass(), LocalRecoveryAuthorization(target, secret)) }.exceptionOrNull() is LocalRecoveryContextChanged)
        cleared(secret); assertTrue(client.calls.isEmpty())
        document.bytes = AccountRecoveryFixtures.archive()
        client.identity = client.identity.copy(epoch = UUID.randomUUID().toString())
        val changedEpoch = proof()
        assertTrue(runCatching { controller.openForAccount(scope.accountId, document, pass(), LocalRecoveryAuthorization(target, changedEpoch)) }.exceptionOrNull() is LocalRecoveryContextChanged)
        cleared(changedEpoch); assertTrue(client.calls.isEmpty())
        client.identity = client.identity.copy(epoch = scope.epoch); client.kind = "note"
        val becameReadable = proof()
        assertTrue(runCatching { controller.openForAccount(scope.accountId, document, pass(), LocalRecoveryAuthorization(target, becameReadable)) }.exceptionOrNull() is LocalRecoveryContextChanged)
        cleared(becameReadable); assertTrue(client.calls.isEmpty())
        client.kind = "private"
        val wrongAction = LocalRecoveryCheck(target.scope, "copy", target.artifactSha256, target.noteIds)
        assertTrue(runCatching { controller.openForAccount(scope.accountId, document, pass(), LocalRecoveryAuthorization(wrongAction, proof())) }.exceptionOrNull() is LocalRecoveryContextChanged)
        assertTrue(client.calls.isEmpty())
    }
    @Test fun unsupportedServerAndUnknownOrTransferredNoteNeverPromptOrReceiveProof() = runTest {
        val client = Client().apply { identity = identity.copy(capabilities = identity.capabilities - "local_recovery") }
        val controller = controller(client, StandardTestDispatcher(testScheduler))
        assertEquals("endpoint_unavailable", (runCatching { controller.openForAccount(scope.accountId, Document(), pass()) }.exceptionOrNull() as OnlineFailure).code)
        client.identity = client.identity.copy(capabilities = client.identity.capabilities + "local_recovery")
        client.readFailure = OnlineFailure("Unavailable", 404, code = "note_unavailable")
        assertEquals("note_unavailable", (runCatching { controller.openForAccount(scope.accountId, Document(), pass()) }.exceptionOrNull() as OnlineFailure).code)
        assertTrue(client.calls.isEmpty())
    }
    @Test fun exportConsumesProofOnceAfterEncryptionAndRechecksTheExactSnapshot() = runTest {
        val client = Client(); val output = Document(byteArrayOf()); var source = original
        val controller = controller(client, StandardTestDispatcher(testScheduler)) { source }
        val needed = runCatching { controller.export(scope, output, pass()) }.exceptionOrNull() as LocalRecoveryProofRequired
        assertEquals(0, output.writes); assertEquals("export", needed.check.action)
        val secret = proof(); val reads = client.reads
        controller.export(scope, output, pass(), LocalRecoveryAuthorization(needed.check, secret))
        assertEquals(1, output.writes); assertEquals(1, client.calls.size); cleared(secret)
        assertEquals(2, client.reads - reads) // Pre-KDF and final checks; MFA only in the final one.
        assertEquals(original.drafts, AccountRecoveryArchive.decrypt(output.bytes, pass()).drafts)
        source = AccountRecoveryBundle(scope, original.partitionState, original.drafts.map { it.copy(generation = it.generation + 1) }, original.operations, original.control)
        val changed = proof()
        assertTrue(runCatching { controller.export(scope, output, pass(), LocalRecoveryAuthorization(needed.check, changed)) }.exceptionOrNull() is LocalRecoveryContextChanged)
        assertEquals(1, output.writes); assertEquals(1, client.calls.size); cleared(changed)
    }
    @Test fun deniedOrCanceledProofNeverRunsTheRecoveryConsumerAndClearsSecrets() = runTest {
        val client = Client(); val document = Document(); val controller = controller(client, StandardTestDispatcher(testScheduler))
        val needed = challenge(controller, document); var consumed = false
        client.proofFailure = OnlineFailure("Wrong code", 403, code = "mfa_proof_required")
        val denied = proof()
        assertTrue(runCatching { controller.withOpenedArchive(scope.accountId, document, pass(), authorization = LocalRecoveryAuthorization(needed, denied)) { _, _ -> consumed = true } }.isFailure)
        assertFalse(consumed); cleared(denied)
        client.proofFailure = null; client.block = CompletableDeferred()
        val canceled = proof()
        val job = launch { controller.withOpenedArchive(scope.accountId, document, pass(), authorization = LocalRecoveryAuthorization(needed, canceled)) { _, _ -> consumed = true } }
        runCurrent(); job.cancel(); job.join()
        assertFalse(consumed); cleared(canceled)
    }
    @Test fun selectedCopyDoesNotAuthorizeOrExposeOtherRestrictedDrafts() = runTest {
        val extra = original.drafts.single().copy(noteId = UUID.randomUUID().toString())
        val bundle = AccountRecoveryBundle(scope, original.partitionState, original.drafts + extra, original.operations, original.control)
        val document = Document(AccountRecoveryArchive.encrypt(bundle, pass())); val client = Client()
        val controller = controller(client, StandardTestDispatcher(testScheduler))
        val note = original.drafts.single()
        val needed = runCatching { controller.withOpenedArchive(scope.accountId, document, pass(), action = "copy",
            selectedNoteId = note.noteId, expectedGeneration = note.generation) { _, _ -> error("No consumer before proof") } }.exceptionOrNull() as LocalRecoveryProofRequired
        assertEquals(listOf(note.noteId), needed.check.noteIds)
        var copied = false
        controller.withOpenedArchive(scope.accountId, document, pass(), action = "copy", authorization = LocalRecoveryAuthorization(needed.check, proof()),
            selectedNoteId = note.noteId, expectedGeneration = note.generation) { value, _ -> assertEquals(note.text, value.drafts.single { it.noteId == note.noteId }.text); copied = true }
        assertTrue(copied); assertEquals(listOf(note.noteId), client.calls.single().noteIds)
    }
    @Test fun moreThanOneHundredRestrictedNotesNeverPartiallyAuthorizeOrConsumeProofs() = runTest {
        val many = AccountRecoveryBundle(scope, "quarantined", List(101) { original.drafts.single().copy(noteId = UUID.randomUUID().toString()) },
            emptyList(), UploadControl())
        val document = Document(AccountRecoveryArchive.encrypt(many, pass())); val client = Client()
        val controller = controller(client, StandardTestDispatcher(testScheduler))
        assertTrue(runCatching { controller.openForAccount(scope.accountId, document, pass()) }.exceptionOrNull() is LocalRecoveryBatchTooLarge)
        assertTrue(client.calls.isEmpty())
    }

}
