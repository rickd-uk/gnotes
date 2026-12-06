package dev.rickd.gnotes.sync

import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.OnlineFixtures
import java.io.ByteArrayInputStream
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class AccountWorkViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private val access = WorkAccessFixture()
    private lateinit var model: AccountWorkViewModel
    private val scope = AccountScope.from(OnlineFixtures.session)
    private val document = object : RecoveryDocument {
        override fun read() = ByteArrayInputStream(byteArrayOf())
        override fun write(archive: ByteArray) = Unit
    }
    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
        model = AccountWorkViewModel(access, dispatcher); models.put("work", model)
    }
    @After fun cleanup() { models.clear(); Dispatchers.resetMain() }
    private suspend fun TestScope.show() { model.show(OnlineFixtures.session); advanceUntilIdle() }
    @Test fun portableBufferSelectionSurvivesProofPromptAndCopiesOnlyTheSelectedBuffer() = runTest {
        val draft = access.reviewBundle.drafts.single()
        val buffer = EditorBuffer(scope, draft.noteId, "83000000-0000-4000-8000-000000000003", draft.generation, draft.baseVersion,
            draft.text, DraftText("Newest buffer", "Keep all newer text", listOf("tag")))
        access.portableBuffers = listOf(buffer)
        access.retained = listOf(RecoveryStageSummary(access.stageId, scope.accountId, scope.epoch, 1, 1, 0))
        show(); model.requestReview(access.stageId); model.runRecovery("Synthetic archive passphrase".toCharArray()); advanceUntilIdle()
        model.selectRecoveryNote(draft.noteId)
        model.requestBufferCopy("90000000-0000-4000-8000-000000000009"); assertNull(model.state.value.request)
        access.requireProof = true
        model.requestBufferCopy(buffer.token); model.runRecovery("Synthetic archive passphrase".toCharArray()); advanceUntilIdle()
        assertEquals(buffer.token, model.state.value.request!!.bufferToken)
        val proof = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        model.runRecovery("Synthetic archive passphrase".toCharArray(), proof); advanceUntilIdle()
        assertEquals(1, access.bufferCopies); assertEquals(0, access.copies)
        assertTrue(proof.password.all { it == '\u0000' })
    }

    @Test fun pickerSurvivesSystemFileSelectionAndBackgroundNeverRetainsPassphraseDialog() = runTest {
        show()
        assertTrue(model.beginPicker(AccountRecoveryAction.EXPORT, scope))
        val checks = access.inspections
        model.setVisible(false); model.setVisible(true); advanceUntilIdle()
        assertEquals(checks, access.inspections)
        model.selectedDocument(document)
        assertNotNull(model.state.value.request)
        model.setVisible(false)
        assertNull(model.state.value.request)
        assertNull(model.state.value.verified)
    }
    @Test fun successfulExportClearsSecretAndNeverReportsUploaded() = runTest {
        show(); model.request(AccountRecoveryAction.EXPORT, scope, document)
        val secret = "Synthetic passphrase".toCharArray()
        model.runRecovery(secret); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' })
        assertEquals(1, access.exports)
        assertTrue(model.state.value.message!!.contains("saved and verified"))
        assertFalse(model.state.value.busy)
        assertNull(model.state.value.request)
    }
    @Test fun cancelInFlightVerificationClearsSecretAndDoesNotPublishStaleSuccess() = runTest {
        show(); access.blocked = CompletableDeferred()
        model.request(AccountRecoveryAction.VERIFY, null, document)
        val secret = "Synthetic passphrase".toCharArray()
        model.runRecovery(secret); runCurrent()
        assertTrue(model.state.value.busy)
        model.setVisible(false); advanceUntilIdle()
        assertNull(model.state.value.verified)
        assertTrue(secret.all { it == '\u0000' })
        assertFalse(model.state.value.busy)
    }
    @Test fun verifySummaryIsRemovedOnBackgroundAndClose() = runTest {
        show(); model.request(AccountRecoveryAction.VERIFY, null, document)
        model.runRecovery("Synthetic passphrase".toCharArray()); advanceUntilIdle()
        assertEquals(2, model.state.value.verified!!.drafts)
        model.setVisible(false); assertNull(model.state.value.verified)
        model.close(); assertFalse(model.state.value.open); assertTrue(model.state.value.partitions.isEmpty())
    }
    @Test fun failedWriteShowsNoVerifiedBackupAndRetainsPartitionsForRetry() = runTest {
        show(); access.recoveryFailure = IOException("Synthetic full storage")
        model.request(AccountRecoveryAction.EXPORT, scope, document)
        val secret = "Synthetic passphrase".toCharArray()
        model.runRecovery(secret); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' })
        assertTrue(model.state.value.message!!.contains("could not finish"))
        assertEquals(access.partitions, model.state.value.partitions)
        assertFalse(model.state.value.busy)
    }
    @Test fun stalePickerResultAfterCloseCannotOpenRecoveryOrReuseSecret() = runTest {
        show(); assertTrue(model.beginPicker(AccountRecoveryAction.VERIFY))
        model.close(); model.selectedDocument(document)
        assertNull(model.state.value.request)
        val secret = "Synthetic passphrase".toCharArray(); model.runRecovery(secret)
        assertTrue(secret.all { it == '\u0000' }); assertEquals(0, access.verifications)
    }
    @Test fun unknownAccountPartitionCannotBeExported() = runTest {
        show()
        val other = scope.copy(accountId = "90000000-0000-4000-8000-000000000009")
        assertFalse(model.beginPicker(AccountRecoveryAction.EXPORT, other))
        model.request(AccountRecoveryAction.EXPORT, other, document)
        assertNull(model.state.value.request)
    }
    @Test fun canceledPickerReturnsToCheckedRecoveryScreen() = runTest {
        show(); assertTrue(model.beginPicker(AccountRecoveryAction.VERIFY))
        model.selectedDocument(null); advanceUntilIdle()
        assertNull(model.state.value.picker); assertEquals(2, access.inspections)
    }
    @Test fun retainingAndReviewingRequireSeparatePassphraseActionsAndExplicitCopyChoice() = runTest {
        show(); model.request(AccountRecoveryAction.STAGE, null, document)
        val stageSecret = "Synthetic passphrase".toCharArray(); model.runRecovery(stageSecret); advanceUntilIdle()
        assertTrue(stageSecret.all { it == '\u0000' }); assertEquals(1, model.state.value.stages.size)
        assertNull(model.state.value.review); assertEquals(0, access.copies)
        model.requestReview(access.stageId)
        val reviewSecret = "Synthetic passphrase".toCharArray(); model.runRecovery(reviewSecret); advanceUntilIdle()
        assertTrue(reviewSecret.all { it == '\u0000' }); assertNotNull(model.state.value.review)
        model.selectRecoveryNote(OnlineFixtures.NOTE_ID); model.requestCopy()
        assertEquals(AccountRecoveryAction.COPY, model.state.value.request!!.action)
        assertEquals(0, access.copies)
        model.cancelRequest(); assertNotNull(model.state.value.review)
        model.requestCopy(); model.runRecovery("Synthetic passphrase".toCharArray()); advanceUntilIdle()
        assertEquals(1, access.copies); assertNull(model.state.value.review)
        assertTrue(model.state.value.message!!.contains("Local recovery copy saved"))
    }
    @Test fun backgroundRemovesRecoveredTextAndRejectsStaleCopyActions() = runTest {
        access.retained = listOf(RecoveryStageSummary(access.stageId, scope.accountId, scope.epoch, 1, 1, 0))
        show(); model.requestReview(access.stageId); model.runRecovery("Synthetic passphrase".toCharArray()); advanceUntilIdle()
        model.selectRecoveryNote(OnlineFixtures.NOTE_ID); model.requestCopy()
        model.setVisible(false)
        assertNull(model.state.value.review); assertNull(model.state.value.reviewNoteId); assertNull(model.state.value.request)
        val secret = "Synthetic passphrase".toCharArray(); model.runRecovery(secret); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' }); assertEquals(0, access.copies)
    }
    @Test fun keepingRetainedFileClearsReviewWithoutCopyingOrRemovingEvidence() = runTest {
        access.retained = listOf(RecoveryStageSummary(access.stageId, scope.accountId, scope.epoch, 1, 1, 0))
        show(); model.requestReview(access.stageId); model.runRecovery("Synthetic passphrase".toCharArray()); advanceUntilIdle()
        model.closeReview()
        assertNull(model.state.value.review); assertEquals(1, model.state.value.stages.size); assertEquals(0, access.copies)
    }

    @Test fun recoveryQuotaFailurePreservesExistingFilesAndExplainsTheLimit() = runTest {
        access.retained = listOf(RecoveryStageSummary(access.stageId, scope.accountId, scope.epoch, 1, 1, 0))
        show(); access.recoveryFailure = RecoveryStorageLimit()
        model.request(AccountRecoveryAction.STAGE, null, document)
        val secret = "Synthetic passphrase".toCharArray(); model.runRecovery(secret); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' }); assertEquals(1, model.state.value.stages.size)
        assertTrue(model.state.value.message!!.contains("20 files or 64 MiB")); assertFalse(model.state.value.busy)
    }

    @Test fun proofChallengeRequiresASeparateExplicitSubmitAndNeverStoresCredentials() = runTest {
        show(); access.requireProof = true; model.request(AccountRecoveryAction.VERIFY, null, document)
        val archivePass = "Synthetic archive passphrase".toCharArray(); model.runRecovery(archivePass); advanceUntilIdle()
        assertTrue(archivePass.all { it == '\u0000' }); assertNotNull(model.state.value.request!!.proofCheck)
        assertEquals(0, access.proofSubmissions); assertNull(model.state.value.verified)
        val proof = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        model.runRecovery("Synthetic archive passphrase".toCharArray(), proof); advanceUntilIdle()
        assertEquals(1, access.proofSubmissions); assertNotNull(model.state.value.verified)
        assertNull(model.state.value.request)
        assertTrue(listOf(proof.password, proof.mfaCode, proof.privacyCode).all { it.all { c -> c == '\u0000' } })
    }
    @Test fun proofDialogAndSubmittedSecretsClearOnBackgroundOrAccountChange() = runTest {
        show(); access.requireProof = true; model.request(AccountRecoveryAction.VERIFY, null, document)
        model.runRecovery("Synthetic archive passphrase".toCharArray()); advanceUntilIdle()
        assertNotNull(model.state.value.request!!.proofCheck)
        model.setVisible(false); assertNull(model.state.value.request)
        val abandoned = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        model.runRecovery("Synthetic archive passphrase".toCharArray(), abandoned)
        assertTrue(abandoned.password.all { it == '\u0000' }); assertEquals(0, access.proofSubmissions)
        model.setVisible(true); advanceUntilIdle(); model.request(AccountRecoveryAction.VERIFY, null, document)
        model.runRecovery("Synthetic archive passphrase".toCharArray()); advanceUntilIdle()
        access.blocked = CompletableDeferred()
        val submitted = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        model.runRecovery("Synthetic archive passphrase".toCharArray(), submitted); runCurrent()
        model.accountChanged(null); advanceUntilIdle()
        assertFalse(model.state.value.open); assertNull(model.state.value.verified)
        assertTrue(submitted.password.all { it == '\u0000' }); assertEquals(0, access.proofSubmissions)
    }

    @Test fun rejectedProofClearsSecretsAndRequiresExplicitFreshInputInsteadOfRetrying() = runTest {
        show(); access.requireProof = true; model.request(AccountRecoveryAction.VERIFY, null, document)
        model.runRecovery("Synthetic archive passphrase".toCharArray()); advanceUntilIdle()
        access.recoveryFailure = dev.rickd.gnotes.online.OnlineFailure("Used code", 403, code = "mfa_proof_required")
        val proof = LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray())
        model.runRecovery("Synthetic archive passphrase".toCharArray(), proof); advanceUntilIdle()
        assertTrue(proof.password.all { it == '\u0000' }); assertNotNull(model.state.value.request!!.proofCheck)
        assertEquals(0, access.proofSubmissions); assertNull(model.state.value.verified)
        assertTrue(model.state.value.message!!.contains("fresh authenticator"))
        access.recoveryFailure = null
        model.runRecovery("Synthetic archive passphrase".toCharArray(), LocalRecoveryProof("Synthetic account password".toCharArray(), "123456".toCharArray(), "1234".toCharArray()))
        advanceUntilIdle(); assertEquals(1, access.proofSubmissions); assertNotNull(model.state.value.verified)
    }

    @Test fun accessChecksContinueInBoundedGroupsAndNeverStartRecoveryUploads() = runTest {
        show()
        access.reconcileResult = ReconciliationRun(100, OnlineFixtures.NOTE_ID)
        model.reconcile(scope); advanceUntilIdle()
        assertEquals(OnlineFixtures.NOTE_ID, model.state.value.accessContinuation[scope])
        assertEquals("", access.reconcileAfter)
        assertTrue(model.state.value.message!!.contains("Nothing was uploaded"))
        access.reconcileResult = ReconciliationRun(2)
        model.reconcile(scope); advanceUntilIdle()
        assertEquals(OnlineFixtures.NOTE_ID, access.reconcileAfter)
        assertTrue(model.state.value.accessContinuation.isEmpty())
        assertEquals(2, access.reconciliations); assertEquals(0, access.exports); assertEquals(0, access.copies)
    }
    @Test fun backgroundCancellationRemovesAccessResultsAndBlocksLatePublication() = runTest {
        show(); access.blocked = CompletableDeferred()
        model.reconcile(scope); runCurrent(); assertTrue(model.state.value.busy)
        model.setVisible(false); access.blocked!!.complete(Unit); advanceUntilIdle()
        assertFalse(model.state.value.busy)
        assertFalse(model.state.value.message.orEmpty().contains("Checked current access"))
        assertTrue(model.state.value.accessContinuation.isEmpty())
        model.reconcile(scope); advanceUntilIdle(); assertEquals(1, access.reconciliations)
    }
    @Test fun failedAccessCheckResetsContinuationAndQuarantinedPartitionsCannotBeChecked() = runTest {
        show(); access.reconcileResult = ReconciliationRun(100, OnlineFixtures.NOTE_ID)
        model.reconcile(scope); advanceUntilIdle()
        access.recoveryFailure = IOException("Disconnected")
        model.reconcile(scope); advanceUntilIdle()
        assertTrue(model.state.value.accessContinuation.isEmpty())
        assertTrue(model.state.value.message!!.contains("Some statuses may have updated"))
        access.partitions = access.partitions.map { it.copy(work = it.work.copy(quarantined = true)) }
        model.reload(); advanceUntilIdle()
        val attempts = access.reconciliations
        model.reconcile(scope); advanceUntilIdle(); assertEquals(attempts, access.reconciliations)
    }

    private suspend fun TestScope.openConflict() {
        show(); model.openConflicts(scope); advanceUntilIdle()
        model.reviewConflict(OnlineFixtures.NOTE_ID); advanceUntilIdle()
    }
    @Test fun conflictNeedsFreshReviewExplicitChoiceAndRecoveryPassphrase() = runTest {
        openConflict(); assertNotNull(model.state.value.conflictReview)
        val unused = "Synthetic recovery password".toCharArray()
        model.resolveConflict(unused); advanceUntilIdle()
        assertTrue(unused.all { it == '\u0000' }); assertEquals(0, access.conflictResolutions)
        model.chooseConflict(ConflictChoice.USE_REMOTE)
        val secret = "Synthetic recovery password".toCharArray()
        model.resolveConflict(secret); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' }); assertEquals(1, access.conflictResolutions)
        assertNull(model.state.value.conflictReview); assertNull(model.state.value.conflictChoice)
        assertTrue(model.state.value.message!!.contains("Nothing was uploaded"))
    }
    @Test fun backgroundCancelsConflictConfirmationAndClearsBothBodies() = runTest {
        openConflict(); model.chooseConflict(ConflictChoice.USE_LOCAL)
        model.setVisible(false)
        assertNull(model.state.value.conflictReview); assertNull(model.state.value.conflictChoice)
        assertNull(model.state.value.conflictScope); assertEquals(0, access.conflictResolutions)
    }
    @Test fun fullRecoveryStorageAndStaleResultsCannotReportAConflictResolved() = runTest {
        openConflict(); model.chooseConflict(ConflictChoice.USE_REMOTE)
        access.recoveryFailure = RecoveryStorageLimit()
        val secret = "Synthetic recovery password".toCharArray()
        model.resolveConflict(secret); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' }); assertEquals(0, access.conflictResolutions)
        assertNull(model.state.value.conflictReview)
        assertTrue(model.state.value.message!!.contains("No conflict choice was applied"))
        access.recoveryFailure = null; model.reviewConflict(OnlineFixtures.NOTE_ID); advanceUntilIdle()
        access.conflictResult = "review_changed"; model.chooseConflict(ConflictChoice.USE_LOCAL)
        model.resolveConflict("Synthetic recovery password".toCharArray()); advanceUntilIdle()
        assertTrue(model.state.value.message!!.contains("Review both versions again"))
    }
    @Test fun interruptedConflictPreservationClearsSecretAndSuppressesLateSuccess() = runTest {
        openConflict(); model.chooseConflict(ConflictChoice.USE_LOCAL); access.blocked = CompletableDeferred()
        val secret = "Synthetic recovery password".toCharArray()
        model.resolveConflict(secret); runCurrent(); model.closeConflicts(); advanceUntilIdle()
        assertTrue(secret.all { it == '\u0000' }); assertEquals(0, access.conflictResolutions)
        assertNull(model.state.value.conflictReview); assertFalse(model.state.value.busy)
    }

}
