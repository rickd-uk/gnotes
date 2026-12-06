package dev.rickd.gnotes.sync

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.online.OnlineFixtures
import kotlinx.coroutines.Dispatchers
import org.junit.*
import org.junit.Assert.*
import java.io.IOException
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay

class AccountEditorScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private val access = EditorAccessFixture()
    private lateinit var model: AccountEditorViewModel
    @After fun cleanup() { compose.runOnIdle { models.clear() } }
    private fun show(list: Boolean = false, pollMillis: Long = 15_000) {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            model = AccountEditorViewModel(access, Dispatchers.Main.immediate); models.put("editor", model)
            if (list) model.showDrafts(OnlineFixtures.session) else model.show(OnlineFixtures.session, OnlineFixtures.NOTE_ID)
        }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                Box(Modifier.width(320.dp).fillMaxHeight()) { AccountEditorScreen(model, accessPollMillis = pollMillis) }
            }
        }
    }
    @Test fun accountEditorSavesTitleMarkdownAndTagsWithExplicitLocalStatus() {
        show()
        compose.onNodeWithTag("account-editor-title").performScrollTo().performTextClearance()
        compose.onNodeWithTag("account-editor-title").performTextInput("Phone title")
        compose.onNodeWithTag("account-editor-body").performScrollTo().performTextClearance()
        compose.onNodeWithTag("account-editor-body").performTextInput("Phone Markdown")
        compose.runOnIdle {
            assertEquals("Phone title", access.current.text.title); assertEquals("Phone Markdown", access.current.text.markdown)
            assertEquals(listOf("keep-tag"), access.current.text.tags)
        }
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertFalse(model.state.value.open) }
    }
    @Test fun backgroundHidesTextAndDeniedReopenNeverShowsTheEditorFields() {
        show(); compose.runOnIdle { model.setVisible(false) }
        compose.onNodeWithTag("account-editor-title").assertDoesNotExist()
        compose.runOnIdle { access.deny = true; model.setVisible(true) }
        compose.onNodeWithTag("account-editor-title").assertDoesNotExist()
        compose.onNodeWithTag("account-editor-message").assertTextContains("Current access could not be verified", substring = true)
        assertEquals("Website Markdown", access.current.text.markdown)
    }
    @Test fun draftListRequiresConfirmationBeforeSyncAndShowsSettledResult() {
        show(list = true)
        compose.onNodeWithTag("sync-draft-${OnlineFixtures.NOTE_ID}").performScrollTo().performClick()
        compose.onNodeWithText("Sync this account draft?").assertIsDisplayed()
        assertEquals(0, access.syncs)
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, access.syncs)
        compose.onNodeWithTag("sync-draft-${OnlineFixtures.NOTE_ID}").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-draft-sync").performClick()
        compose.onNodeWithText("No unsynced changes remain", substring = true).assertExists()
        compose.onNodeWithTag("sync-draft-${OnlineFixtures.NOTE_ID}").assertDoesNotExist()
        assertEquals(1, access.syncs)
    }
    @Test fun retryHoldKeepsDraftAndNeverReportsItAsSynced() {
        access.syncRun = UploadRun("retry", retryAt = Long.MAX_VALUE)
        show(list = true)
        compose.onNodeWithTag("sync-draft-${OnlineFixtures.NOTE_ID}").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-draft-sync").performClick()
        compose.onNodeWithText("retry hold", substring = true).assertExists()
        compose.onNodeWithTag("sync-draft-${OnlineFixtures.NOTE_ID}").assertExists()
        compose.onNodeWithText("No unsynced changes remain", substring = true).assertDoesNotExist()
        assertEquals(1, access.syncs)
    }
    @Test fun visibleEditorAutomaticallyHidesFieldsWhenAccessIsDenied() {
        show(pollMillis = 1000)
        compose.onNodeWithTag("account-editor-body").assertExists()
        compose.runOnIdle { access.deny = true }
        compose.waitUntil(5000) { model.state.value.blocked }
        compose.onNodeWithTag("account-editor-body").assertDoesNotExist()
        compose.onNodeWithTag("account-editor-title").assertDoesNotExist()
        assertEquals("Website Markdown", access.current.text.markdown)
        assertEquals(0, access.syncs)
    }
    @Test fun periodicOutageShowsUnknownAccessWhileLocalEditingStillSaves() {
        show(pollMillis = 1000)
        compose.runOnIdle { access.checkFailure = IOException("Synthetic outage") }
        compose.waitUntil(5000) { model.state.value.accessUnavailable }
        compose.onNodeWithTag("account-editor-access").assertTextContains("Current website access is unknown", substring = true)
        compose.onNodeWithTag("account-editor-body").performScrollTo().performTextInput(" Offline addition")
        compose.runOnIdle { assertTrue(access.current.text.markdown.contains("Offline addition")); access.checkFailure = null }
        compose.waitUntil(5000) { !model.state.value.accessUnavailable }
        assertFalse(model.state.value.blocked); assertEquals(0, access.syncs)
    }
    @Test fun automaticChecksStopBelowResumedAndRestartWhenVisibleAgain() {
        show(pollMillis = 1000)
        compose.waitUntil(5000) { access.checks > 0 && !model.state.value.checking }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        val paused = access.checks
        runBlocking { delay(1500) }
        assertEquals(paused, access.checks)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(5000) { access.checks > paused }
        assertEquals(0, access.syncs)
    }
    @Test fun failedDraftSaveShowsConfirmedRecoveryBufferAndAllowsLeavingWithTextKept() {
        access.enableBuffers = true; access.fail = true
        show()
        compose.onNodeWithTag("account-editor-title").performScrollTo().performTextInput(" New retained title")
        compose.onNodeWithTag("account-editor-save").assertTextContains("Recovery buffer saved", substring = true)
        compose.runOnIdle {
            assertEquals(model.state.value.revision, model.state.value.preservedRevision)
            assertTrue(access.buffer!!.text.title.contains("New retained title"))
        }
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertFalse(model.state.value.open); assertNotNull(access.buffer); assertEquals(0, access.syncs) }
    }
    @Test fun changedBaseBufferPreviewRequiresConfirmationAndKeepsOriginalDraft() {
        val text = DraftText("Retained title", "Complete retained Markdown", listOf("retained-tag"))
        access.buffer = EditorBuffer.create(access.current.copy(baseVersion = 8), text)
        show()
        compose.onNodeWithTag("retained-buffer-title").assertTextContains("Retained title", substring = true)
        compose.onNodeWithTag("recover-editor-buffer").performScrollTo().performClick()
        compose.onNodeWithText("Recover a separate account draft?").assertIsDisplayed()
        assertTrue(access.recovered.isEmpty())
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag("recover-editor-buffer").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-buffer-recovery").performClick()
        compose.runOnIdle {
            assertEquals(text, access.recovered.single()); assertEquals("Website title", access.current.text.title)
            assertEquals(0, access.syncs)
        }
        compose.onNodeWithTag("retained-buffer-body").assertDoesNotExist()
    }
}
