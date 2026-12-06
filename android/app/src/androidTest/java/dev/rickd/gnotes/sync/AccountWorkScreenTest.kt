package dev.rickd.gnotes.sync

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.data.RecoveryDocument
import dev.rickd.gnotes.online.OnlineFixtures
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import org.junit.*
import org.junit.Assert.*

class AccountWorkScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private val access = WorkAccessFixture()
    private lateinit var model: AccountWorkViewModel
    private val scope = AccountScope.from(OnlineFixtures.session)
    private val document = object : RecoveryDocument {
        override fun read() = ByteArrayInputStream(byteArrayOf())
        override fun write(archive: ByteArray) = Unit
    }
    @After fun cleanup() { compose.runOnIdle { models.clear() } }
    @Test fun retainedPortableBufferHasItsOwnPreviewAndExplicitLocalCopyAction() {
        val original = access.reviewBundle.drafts.single()
        val buffer = EditorBuffer(scope, original.noteId, "83000000-0000-4000-8000-000000000003", original.generation,
            original.baseVersion, original.text, DraftText("Portable buffer title", "Newest portable body", listOf("tag")))
        access.portableBuffers = listOf(buffer)
        access.retained = listOf(RecoveryStageSummary(access.stageId, scope.accountId, scope.epoch, 1, 1, 0))
        show()
        compose.runOnIdle {
            model.requestReview(access.stageId); model.runRecovery("Synthetic archive passphrase".toCharArray())
        }
        compose.runOnIdle { model.selectRecoveryNote(original.noteId) }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("portable-buffer-title"))
        compose.onNodeWithTag("portable-buffer-title").assertTextContains("Portable buffer title", substring = true)
        compose.onNodeWithTag("copy-portable-buffer").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(buffer.token, model.state.value.request!!.bufferToken) }
        compose.runOnIdle { model.runRecovery("Synthetic archive passphrase".toCharArray()) }
        compose.runOnIdle { assertEquals(1, access.bufferCopies); assertEquals(0, access.copies) }
    }
    private fun show() {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            model = AccountWorkViewModel(access, Dispatchers.Main.immediate)
            models.put("work", model); model.show(OnlineFixtures.session)
        }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                Box(Modifier.width(320.dp).fillMaxHeight()) { AccountWorkScreen(model) }
            }
        }
    }
    private fun scrollToText(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }
    @Test fun narrowLargeTextRecoveryConfirmsPassphraseAndClearsDialogAfterExport() {
        show()
        compose.onNodeWithText("Save encrypted account backup").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { model.request(AccountRecoveryAction.EXPORT, scope, document) }
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic backup password")
        compose.onNodeWithText("Save backup").assertIsNotEnabled()
        compose.onNodeWithTag("account-passphrase-confirm").performScrollTo().performTextInput("Synthetic backup password")
        compose.onNodeWithText("Save backup").performClick()
        compose.onNodeWithTag("account-passphrase").assertDoesNotExist()
        scrollToText("Account backup saved and verified.")
        compose.onNodeWithTag("account-recovery-message").assertTextEquals("Account backup saved and verified.")
        assertEquals(1, access.exports)
    }
    @Test fun backgroundDismissesSecretDialogAndVerificationOnlyShowsCounts() {
        show()
        compose.runOnIdle { model.request(AccountRecoveryAction.VERIFY, null, document) }
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic backup password")
        compose.runOnIdle { model.setVisible(false) }
        compose.onNodeWithTag("account-passphrase").assertDoesNotExist()
        compose.runOnIdle { model.setVisible(true); model.request(AccountRecoveryAction.VERIFY, null, document) }
        compose.onNodeWithTag("account-passphrase").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic backup password")
        compose.onNodeWithText("Verify file").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Verified recovery file"))
        compose.onNodeWithText("Verified recovery file").assertIsDisplayed()
        compose.onNodeWithText("Your existing notes and upload queue have been kept.").assertExists()
        assertEquals(1, access.verifications)
    }
    @Test fun retainedDraftReviewRequiresExplicitLocalCopyConfirmation() {
        access.retained = listOf(RecoveryStageSummary(access.stageId, scope.accountId, scope.epoch, 1700000000000, 1, 0))
        show()
        scrollToText("Review retained drafts")
        compose.onNodeWithText("Review retained drafts").performClick()
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic backup password")
        compose.onNodeWithText("Review drafts").performClick()
        compose.onNodeWithText("Recovered synthetic draft").performClick()
        scrollToText("Keep synthetic phone text")
        compose.onNodeWithText("Keep synthetic phone text").assertIsDisplayed()
        scrollToText("Save a local recovery copy")
        compose.onNodeWithText("Save a local recovery copy").performClick()
        assertEquals(0, access.copies)
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic backup password")
        compose.onNodeWithText("Save local copy").performClick()
        assertEquals(1, access.copies)
        compose.onNodeWithText("Keep synthetic phone text").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("account-recovery-message"))
        compose.onNodeWithTag("account-recovery-message").assertTextContains("Local recovery copy saved", substring = true)
        assertEquals(1, access.retained.size)
    }

    @Test fun proofDialogSubmitsAllCredentialsOnlyAfterSeparateConfirmation() {
        access.requireProof = true; show()
        compose.runOnIdle { model.request(AccountRecoveryAction.VERIFY, null, document) }
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic archive passphrase")
        compose.onNodeWithText("Verify file").performClick()
        compose.onNodeWithTag("account-proof-password").assertExists()
        compose.onNodeWithTag("account-recovery-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("account-passphrase").performScrollTo().performTextInput("Synthetic archive passphrase")
        compose.onNodeWithTag("account-proof-password").performScrollTo().performTextInput("Synthetic account password")
        compose.onNodeWithTag("account-proof-mfa").performScrollTo().performTextInput("123456")
        compose.onNodeWithTag("account-proof-privacy").performScrollTo().performTextInput("1234")
        assertEquals(0, access.proofSubmissions)
        compose.onNodeWithTag("account-recovery-confirm").performClick()
        assertEquals(1, access.proofSubmissions)
        compose.onNodeWithTag("account-proof-password").assertDoesNotExist()
        assertTrue(access.lastProof!!.password.all { it == '\u0000' })
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Verified recovery file"))
        compose.onNodeWithText("Verified recovery file").assertIsDisplayed()
    }
    @Test fun backgroundRemovesEveryProofFieldAndItsPasswordRevealState() {
        access.requireProof = true; show()
        compose.runOnIdle { model.request(AccountRecoveryAction.VERIFY, null, document) }
        compose.onNodeWithTag("account-passphrase").performTextInput("Synthetic archive passphrase")
        compose.onNodeWithText("Verify file").performClick()
        compose.onNodeWithTag("account-proof-password").performScrollTo().performTextInput("Synthetic account password")
        compose.onNodeWithContentDescription("Show account password").performClick()
        compose.onNodeWithContentDescription("Hide account password").assertExists()
        compose.runOnIdle { model.setVisible(false) }
        compose.onNodeWithTag("account-proof-password").assertDoesNotExist()
        compose.onNodeWithTag("account-proof-mfa").assertDoesNotExist()
        compose.onNodeWithTag("account-proof-privacy").assertDoesNotExist()
        assertEquals(0, access.proofSubmissions)
    }

    @Test fun currentAccessActionShowsProgressAndOffersNextGroupWithoutProofOrPicker() {
        access.reconcileResult = ReconciliationRun(100, OnlineFixtures.NOTE_ID)
        show()
        compose.onNodeWithTag("account-check-access").performScrollTo().performClick()
        compose.waitForIdle()
        scrollToText("Check next drafts")
        compose.onNodeWithText("Check next drafts").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, access.reconciliations)
            assertNull(model.state.value.request); assertNull(model.state.value.picker)
            assertTrue(model.state.value.message!!.contains("Nothing was uploaded"))
        }
        access.reconcileResult = ReconciliationRun(2)
        compose.onNodeWithText("Check next drafts").performClick()
        compose.waitForIdle()
        scrollToText("Check current access")
        compose.onNodeWithText("Check current access").assertIsDisplayed()
        compose.runOnIdle { assertEquals(OnlineFixtures.NOTE_ID, access.reconcileAfter) }
    }

    @Test fun conflictCompareShowsBothVersionsAndRequiresSeparateRecoveryConfirmation() {
        show()
        compose.runOnIdle { model.openConflicts(scope) }
        scrollToText("Compare draft ${OnlineFixtures.NOTE_ID.take(8)}")
        compose.onNodeWithText("Compare draft ${OnlineFixtures.NOTE_ID.take(8)}").performClick()
        compose.onNodeWithText("Phone draft").assertExists()
        compose.onNodeWithText("Unsynced phone text").assertExists()
        scrollToText("Website version")
        compose.onNodeWithText("Website version").assertIsDisplayed()
        scrollToText("Keep website version")
        compose.onNodeWithTag("conflict-keep-website").performClick()
        compose.onNodeWithTag("conflict-confirm").assertIsNotEnabled()
        assertEquals(0, access.conflictResolutions)
        compose.onNodeWithTag("conflict-passphrase").performScrollTo().performTextInput("Synthetic recovery password")
        compose.onNodeWithTag("conflict-passphrase-confirm").performScrollTo().performTextInput("Synthetic recovery password")
        compose.onNodeWithTag("conflict-confirm").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("conflict-message"))
        compose.onNodeWithTag("conflict-message").assertTextContains("Website version kept", substring = true)
        assertEquals(1, access.conflictResolutions)
        compose.onNodeWithText("Unsynced phone text").assertDoesNotExist()
    }
    @Test fun backgroundRemovesConflictBodiesAndPassphraseDialog() {
        show(); compose.runOnIdle { model.openConflicts(scope) }
        scrollToText("Compare draft ${OnlineFixtures.NOTE_ID.take(8)}")
        compose.onNodeWithText("Compare draft ${OnlineFixtures.NOTE_ID.take(8)}").performClick()
        scrollToText("Keep phone version")
        compose.onNodeWithTag("conflict-keep-phone").performClick()
        compose.onNodeWithTag("conflict-passphrase").performScrollTo().performTextInput("Synthetic recovery password")
        compose.runOnIdle { model.setVisible(false) }
        compose.onNodeWithTag("conflict-passphrase").assertDoesNotExist()
        compose.onNodeWithText("Unsynced phone text").assertDoesNotExist()
        assertEquals(0, access.conflictResolutions)
    }

}
