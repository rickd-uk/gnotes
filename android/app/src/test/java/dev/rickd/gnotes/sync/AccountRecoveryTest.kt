package dev.rickd.gnotes.sync

import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.RecoveryArchive
import java.io.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountRecoveryTest {
    private val scope = AccountScope.from(OnlineFixtures.session)
    private val local = DraftText("Phone title", "Unsynchronized phone text 日本語", listOf("tag"))
    private val base = DraftText.from(OnlineFixtures.note)
    private val operation = UploadOperation(scope, UUID.randomUUID().toString(), OnlineFixtures.NOTE_ID, 1, 9, local)
    private val newer = DraftText("Newer", "Typing after frozen operation", listOf("another"))
    private fun bundle(state: String = "active", draft: AccountDraft = AccountDraft(operation.noteId, 2, 0,
        newer, 9, base, "conflict", 10, base, "version_conflict")) = AccountRecoveryBundle(scope,
        state, listOf(draft), listOf(operation), UploadControl("retry", 123456789, 3))
    private fun password() = "synthetic recovery passphrase".toCharArray()
    private class Document : RecoveryDocument {
        var bytes = ByteArray(0)
        var writes = 0
        var corrupt = false
        override fun read() = ByteArrayInputStream(if (corrupt) bytes + byteArrayOf(1) else bytes)
        override fun write(archive: ByteArray) { writes++; bytes = archive.copyOf() }
    }
    private class Client : AccountUploadClient {
        var identity = OnlineFixtures.session
        var current = OnlineFixtures.note
        var failure: OnlineFailure? = null
        var reads = 0
        override suspend fun session() = identity
        override suspend fun read(session: OnlineSession, id: String): OnlineNote {
            reads++; failure?.let { throw it }; return current
        }
        override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("Recovery must never upload")
    }
    private fun controller(value: AccountRecoveryBundle, client: Client, dispatcher: CoroutineDispatcher) =
        AccountRecoveryController(AccountRecoverySource { value }, client, dispatcher)

    @Test fun independentlyEncryptedUnicodeFixturePreservesLargeVersions() {
        val value = AccountRecoveryArchive.decrypt(AccountRecoveryFixtures.archive(), AccountRecoveryFixtures.PASSWORD.toCharArray())
        assertEquals("Independent 日本語", value.drafts.single().text.title)
        assertEquals(9007199254740993L, value.operations.single().baseVersion)
        assertEquals(9007199254740994L, value.drafts.single().remoteVersion)
        assertEquals("Newer phone text", value.drafts.single().text.markdown)
        assertEquals("Frozen phone text", value.operations.single().text.markdown)
    }
    private fun withBuffer(text: DraftText = DraftText("Buffer", "Newest Markdown 東京".repeat(1000), listOf("buffer-tag"))): AccountRecoveryBundle {
        val original = bundle("quarantined"); val draft = original.drafts.single()
        val buffer = EditorBuffer(scope, draft.noteId, "83000000-0000-4000-8000-000000000003", draft.generation, draft.baseVersion, draft.text, text)
        return AccountRecoveryBundle(scope, original.partitionState, original.drafts, original.operations, original.control, listOf(buffer))
    }
    @Test fun portableBufferRoundTripKeepsIndependentAnchorLatestTextAndFrozenOperation() {
        val original = withBuffer()
        val restored = AccountRecoveryArchive.decrypt(AccountRecoveryArchive.encrypt(original, password()), password())
        assertEquals(original.editorBuffers.single().json(), restored.editorBuffers.single().json())
        assertEquals(original.drafts, restored.drafts); assertEquals(original.operations, restored.operations)
        assertEquals(original.control, restored.control); assertEquals("quarantined", restored.partitionState)
        assertTrue(AccountRecoveryArchive.decrypt(AccountRecoveryFixtures.archive(), AccountRecoveryFixtures.PASSWORD.toCharArray()).editorBuffers.isEmpty())
    }
    @Test fun portableBufferCannotClaimAnotherScopeOrMissingDraft() {
        val original = withBuffer(); val buffer = original.editorBuffers.single()
        assertTrue(runCatching { AccountRecoveryBundle(scope, "active", emptyList(), emptyList(), UploadControl(), listOf(buffer)) }.isFailure)
        assertTrue(runCatching { AccountRecoveryBundle(scope.copy(epoch = UUID.randomUUID().toString()), "active",
            original.drafts, emptyList(), UploadControl(), listOf(buffer)) }.isFailure)
        assertTrue(runCatching { AccountRecoveryBundle(scope, "active", original.drafts, original.operations, UploadControl(), listOf(buffer, buffer)) }.isFailure)
    }
    @Test fun malformedPortableExtensionIsRejectedWithoutIgnoringIt() {
        val magic = "GNOTESAW".toByteArray()
        val plain = RecoveryArchive.decryptPayload(AccountRecoveryFixtures.archive(), AccountRecoveryFixtures.PASSWORD.toCharArray(), magic)
        try {
            val bytes = ByteArrayOutputStream().apply { write(plain) }
            DataOutputStream(bytes).apply { writeInt(0x45424631); writeInt(-1) }
            val encrypted = RecoveryArchive.encryptPayload(bytes.toByteArray(), password(), magic)
            assertTrue(runCatching { AccountRecoveryArchive.decrypt(encrypted, password()) }.isFailure)
        } finally { plain.fill(0) }
    }
    @Test fun restrictedExportProofIsBoundToTheNewestBufferText() = runTest {
        val client = Client().apply {
            identity = identity.copy(capabilities = identity.capabilities + "local_recovery")
            current = current.copy(kind = "private", title = null, markdown = null, tags = emptyList())
        }
        val first = controller(withBuffer(), client, StandardTestDispatcher(testScheduler))
        val required = runCatching { first.export(scope, Document(), password()) }.exceptionOrNull() as LocalRecoveryProofRequired
        val changed = controller(withBuffer(DraftText("Changed", "New buffer after proof request", emptyList())), client, StandardTestDispatcher(testScheduler))
        val proof = LocalRecoveryProof("Synthetic password".toCharArray(), charArrayOf(), "1234".toCharArray())
        val document = Document()
        assertTrue(runCatching { changed.export(scope, document, password(), LocalRecoveryAuthorization(required.check, proof)) }.exceptionOrNull() is LocalRecoveryContextChanged)
        assertEquals(0, document.writes); assertTrue(proof.password.all { it == '\u0000' })
    }

    @Test fun payloadLimitAndTruncatedInputAreRejected() {
        val drafts = (1..17).map { AccountDraft(UUID.randomUUID().toString(), 1, 0,
            DraftText("Title", "x".repeat(1024 * 1024), emptyList()), null, null) }
        val huge = AccountRecoveryBundle(scope, "active", drafts, emptyList(), UploadControl())
        assertTrue(runCatching { AccountRecoveryArchive.encrypt(huge, password()) }.isFailure)
        assertTrue(runCatching { AccountRecoveryArchive.decrypt(AccountRecoveryFixtures.archive().copyOf(48), password()) }.isFailure)
    }

    @Test fun canceledCallBeforeDispatcherEntryStillClearsPassphrase() = runTest {
        val secret = password(); val controller = controller(bundle(), Client(), StandardTestDispatcher(testScheduler))
        val job = launch(start = CoroutineStart.UNDISPATCHED) { controller.export(scope, Document(), secret) }
        job.cancel(); job.join()
        assertTrue(secret.all { it == '\u0000' })
    }

    @Test fun unlockedRestrictedDraftExportsAsRecoveryEvidenceWithoutChangingItsState() = runTest {
        val value = bundle(draft = bundle().drafts.single().copy(status = "restricted", remote = null))
        val document = Document(); val client = Client()
        client.current = client.current.copy(readOnly = true, state = "trashed")
        val controller = controller(value, client, StandardTestDispatcher(testScheduler))
        controller.export(scope, document, password())
        assertEquals(value.drafts, controller.open(scope, document, password()).drafts)
        client.current = client.current.copy(kind = "private", title = null, markdown = null, tags = emptyList())
        assertTrue(runCatching { controller.open(scope, document, password()) }.isFailure)
    }

    @Test fun archivePreservesNewerDraftFrozenRequestVersionsEpochAndRetryControls() {
        val original = bundle("quarantined")
        val archive = AccountRecoveryArchive.encrypt(original, password())
        val restored = AccountRecoveryArchive.decrypt(archive, password())
        assertEquals(scope, restored.scope)
        assertEquals("quarantined", restored.partitionState)
        assertEquals(original.drafts, restored.drafts)
        assertEquals(listOf(operation), restored.operations)
        assertEquals(original.control, restored.control)
        assertFalse(archive.toString(Charsets.ISO_8859_1).contains(newer.markdown))
        assertNotEquals(archive.toList(), AccountRecoveryArchive.encrypt(original, password()).toList())
        assertEquals("AccountRecoveryBundle(redacted)", restored.toString())
    }

    @Test fun wrongPassphraseTamperingAndNotebookFormatAreRejected() {
        val archive = AccountRecoveryArchive.encrypt(bundle(), password())
        assertTrue(runCatching { AccountRecoveryArchive.decrypt(archive, "wrong".toCharArray()) }.isFailure)
        for (index in listOf(0, 11, 15, 18, 35, 47, archive.lastIndex)) {
            val changed = archive.copyOf(); changed[index] = (changed[index].toInt() xor 1).toByte()
            assertTrue(runCatching { AccountRecoveryArchive.decrypt(changed, password()) }.isFailure)
        }
        assertTrue(runCatching { RecoveryArchive.decrypt(archive, password()) }.isFailure)
        val notebook = RecoveryArchive.encrypt(emptyList(), password())
        assertTrue(runCatching { AccountRecoveryArchive.decrypt(notebook, password()) }.isFailure)
        assertTrue(runCatching { AccountRecoveryArchive.decrypt(archive + byteArrayOf(0), password()) }.isFailure)
    }

    @Test fun invalidFrozenRequestRelationshipsAndDuplicatesAreRejected() {
        val draft = bundle().drafts.single()
        fun rejected(drafts: List<AccountDraft> = listOf(draft), ops: List<UploadOperation>) =
            assertTrue(runCatching { AccountRecoveryBundle(scope, "active", drafts, ops, UploadControl()) }.isFailure)
        rejected(ops = listOf(operation.copy(generation = 3)))
        rejected(ops = listOf(operation.copy(baseVersion = 8)))
        rejected(ops = listOf(operation.copy(scope = scope.copy(epoch = UUID.randomUUID().toString()))))
        rejected(ops = listOf(operation.copy(generation = 2))) // Frozen text is not the latest generation's text.
        rejected(drafts = listOf(draft, draft), ops = listOf(operation))
        rejected(ops = listOf(operation, operation))
        rejected(drafts = emptyList(), ops = listOf(operation))
    }

    @Test fun authenticatedMalformedPayloadCannotBypassStructuralValidation() {
        // Authenticated data still has to obey the record format.
        val archive = RecoveryArchive.encryptPayload(byteArrayOf(0, 0, 0, -1), password(), "GNOTESAW".toByteArray())
        assertTrue(runCatching { AccountRecoveryArchive.decrypt(archive, password()) }.isFailure)
    }

    @Test fun exportVerifiesDocumentAndOpenDoesNotReadOrModifyLiveWork() = runTest {
        val client = Client(); val document = Document(); val value = bundle()
        var snapshots = 0
        val controller = AccountRecoveryController(AccountRecoverySource { snapshots++; value }, client, StandardTestDispatcher(testScheduler))
        val secret = password()
        controller.export(scope, document, secret)
        assertTrue(secret.all { it == '\u0000' }); assertEquals(1, document.writes)
        val reopened = controller.open(scope, document, password())
        assertEquals(value.drafts, reopened.drafts); assertEquals(value.operations, reopened.operations)
        assertEquals(1, snapshots)
        assertEquals(3, client.reads) // Before KDF, before file output, before recovery review.
    }

    @Test fun wrongAccountCannotReadLocalWorkOrDocument() = runTest {
        val client = Client().apply { identity = identity.copy(accountId = UUID.randomUUID().toString()) }
        var snapshots = 0
        val controller = AccountRecoveryController(AccountRecoverySource { snapshots++; bundle() }, client, StandardTestDispatcher(testScheduler))
        val document = Document(); val secret = password()
        assertTrue(runCatching { controller.export(scope, document, secret) }.isFailure)
        assertTrue(runCatching { controller.open(scope, document, password()) }.isFailure)
        assertEquals(0, snapshots); assertEquals(0, document.writes); assertEquals(0, client.reads)
        assertTrue(secret.all { it == '\u0000' })
    }

    @Test fun privateDeletedAndUnreadableNotesBlockWholeExportWithoutSkipping() = runTest {
        val client = Client(); val document = Document()
        val controller = controller(bundle(), client, StandardTestDispatcher(testScheduler))
        for (kind in listOf("private", "deleted")) {
            client.current = client.current.copy(kind = kind, title = null, markdown = null, tags = emptyList())
            assertTrue(runCatching { controller.export(scope, document, password()) }.isFailure)
        }
        client.failure = OnlineFailure("Unavailable", 404, code = "note_unavailable")
        assertTrue(runCatching { controller.export(scope, document, password()) }.isFailure)
        assertEquals(0, document.writes)
    }

    @Test fun privacyChangeDuringEncryptionBlocksFileOutput() = runTest {
        val document = Document(); var reads = 0
        val client = object : AccountUploadClient {
            override suspend fun session() = OnlineFixtures.session
            override suspend fun submit(session: OnlineSession, operation: UploadOperation): UploadReceipt = error("no upload")
            override suspend fun read(session: OnlineSession, id: String) = if (++reads == 1) OnlineFixtures.note
                else OnlineFixtures.note.copy(kind = "private", title = null, markdown = null, tags = emptyList())
        }
        val controller = AccountRecoveryController(AccountRecoverySource { bundle() }, client, StandardTestDispatcher(testScheduler))
        assertTrue(runCatching { controller.export(scope, document, password()) }.isFailure)
        assertEquals(0, document.writes)
    }

    @Test fun originallyLocalCreateCanExportWithoutAnExistingServerNote() = runTest {
        val client = Client().apply { failure = OnlineFailure("Missing", 404, code = "note_unavailable") }
        val draft = AccountDraft(operation.noteId, 1, 0, local, null, null)
        val value = AccountRecoveryBundle(scope, "active", listOf(draft), listOf(operation.copy(baseVersion = null)), UploadControl())
        val document = Document()
        controller(value, client, StandardTestDispatcher(testScheduler)).export(scope, document, password())
        assertEquals(listOf(draft), AccountRecoveryArchive.decrypt(document.bytes, password()).drafts)
    }

    @Test fun oldEpochStaysQuarantinedAndRecoveryRequiresExactArchiveScope() = runTest {
        val client = Client().apply { identity = identity.copy(epoch = UUID.randomUUID().toString()) }
        val document = Document(); val controller = controller(bundle("quarantined"), client, StandardTestDispatcher(testScheduler))
        controller.export(scope, document, password())
        assertEquals("quarantined", controller.open(scope, document, password()).partitionState)
        assertTrue(runCatching { controller.open(scope.copy(epoch = client.identity.epoch), document, password()) }.isFailure)
    }

    @Test fun readbackAndWriteFailuresNeverReportSuccessAndClearPassphrases() = runTest {
        val client = Client(); val controller = controller(bundle(), client, StandardTestDispatcher(testScheduler))
        val document = Document().apply { corrupt = true }; val secret = password()
        assertTrue(runCatching { controller.export(scope, document, secret) }.isFailure)
        assertTrue(secret.all { it == '\u0000' })
        val failed = object : RecoveryDocument {
            override fun read(): InputStream = error("No read after write failure")
            override fun write(archive: ByteArray) { throw IOException("Full storage") }
        }
        assertTrue(runCatching { controller.export(scope, failed, password()) }.isFailure)
    }
    @Test fun authorizedConsumerReceivesOnlyTheExactAuthenticatedFileAndBuffersClearOnFailure() = runTest {
        var reads = 0; var captured: ByteArray? = null
        val document = object : RecoveryDocument {
            override fun read(): InputStream { reads++; return ByteArrayInputStream(AccountRecoveryFixtures.archive()) }
            override fun write(archive: ByteArray) = error("No output")
        }
        val controller = controller(bundle(), Client(), StandardTestDispatcher(testScheduler))
        val secret = AccountRecoveryFixtures.PASSWORD.toCharArray()
        assertTrue(runCatching {
            controller.withOpenedArchive(scope.accountId, document, secret) { value, encrypted ->
                assertEquals(9007199254740993L, value.operations.single().baseVersion)
                assertArrayEquals(AccountRecoveryFixtures.archive(), encrypted)
                captured = encrypted
                throw IOException("Synthetic retained-file write failed")
            }
        }.isFailure)
        assertEquals(1, reads)
        assertTrue(secret.all { it == '\u0000' }); assertTrue(captured!!.all { it == 0.toByte() })
    }

}
