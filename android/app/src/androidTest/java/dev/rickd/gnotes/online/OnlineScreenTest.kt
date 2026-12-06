package dev.rickd.gnotes.online

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelStore
import dev.rickd.gnotes.sync.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class OnlineScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    @After fun cleanup() { compose.runOnIdle { models.clear() } }

    @Test fun nativeMfaFormSendsProofAndClearsSecretFieldsWithoutAuthorizing() {
        val gateway = Gateway().apply { authenticated = false }
        show(gateway)
        compose.onNodeWithTag("online-username").performTextInput("synthetic")
        compose.onNodeWithTag("online-password").performTextInput("Synthetic password")
        compose.onNodeWithTag("online-password").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithTag("online-password").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(getLayout(layouts))
            assertEquals("Synthetic password", layouts.single().layoutInput.text.text)
        }
        compose.onNodeWithContentDescription("Hide password").performClick()
        compose.onNodeWithTag("online-password").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue(getLayout(layouts))
            assertNotEquals("Synthetic password", layouts.single().layoutInput.text.text)
        }
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithTag("online-code").performTextInput("123456")
        compose.onNodeWithTag("online-submit").performScrollTo().performClick()
        compose.waitUntil { gateway.calls == 1 }
        compose.onNodeWithContentDescription("Show password").assertExists()
        compose.onNodeWithTag("online-password").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithTag("online-code").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        compose.onNodeWithText("Two-step verification is required.", substring = true).assertExists()
        assertEquals("synthetic", gateway.username)
        assertEquals("Synthetic password", gateway.password)
        assertEquals("123456", gateway.code)
    }

    @Test fun nativeReaderRechecksPrivacyAndSignOutReturnsToSignIn() {
        val gateway = Gateway()
        show(gateway)
        signIn()
        compose.onNodeWithText("Synthetic title").assertIsDisplayed().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("This note is private.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("This note is private.", substring = true).assertExists()
        compose.onNodeWithText("Synthetic title").assertDoesNotExist()
        compose.onNodeWithText("Private note").assertExists()
        compose.onNodeWithText("Sign out").performClick()
        compose.onNodeWithTag("online-username").assertExists()
    }

    @Test fun visibleReaderReceivesAutomaticEditsAndPrivacyChanges() {
        val gateway = Gateway()
        show(gateway, pollMillis = 100)
        signIn()
        compose.onNodeWithText("Synthetic title").assertExists()
        compose.runOnIdle {
            gateway.nextRecords = listOf(OnlineFixtures.note.copy(version = 10, title = "Updated on server"))
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Updated on server").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Last checked ", substring = true).assertExists()
        compose.runOnIdle {
            gateway.nextRecords = listOf(OnlineFixtures.note.copy(version = 11, kind = "private", title = null, markdown = null, tags = emptyList()))
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Private note").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Updated on server").assertDoesNotExist()
    }

    @Test fun pendingWorkDisclosureRecoveryNavigationAndPreservingSignOut() {
        val work = WorkAccessFixture()
        show(Gateway(), work = work); signIn()
        compose.onNodeWithText("Sign out").performClick()
        compose.onNodeWithText("Keep your account drafts").assertExists()
        assertEquals(0, work.pauses)
        compose.onNodeWithText("Account recovery").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Save encrypted account backup"))
        compose.onNodeWithText("Save encrypted account backup").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Choose recovery file"))
        compose.onNodeWithText("Choose recovery file").assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Synthetic title").assertExists()
        compose.onNodeWithText("Sign out").performClick()
        compose.onNodeWithTag("account-signout-confirm").performClick()
        compose.onNodeWithTag("online-username").assertExists()
        assertEquals(1, work.pauses)
    }

    @Test fun newAccountDraftEntrySavesOnPhoneAndReturnsToReader() {
        val editing = EditorAccessFixture()
        show(Gateway(), editing = editing); signIn()
        compose.onNodeWithText("New account draft").performClick()
        compose.onNodeWithTag("account-editor-title").performTextClearance()
        compose.onNodeWithTag("account-editor-title").performTextInput("New account title")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Account drafts").assertExists()
        assertEquals("New account title", editing.current.text.title)
    }
    @Test fun offlineStartupExposesDraftEntryWithoutShowingServerCacheOrEnablingRecovery() {
        val editing = EditorAccessFixture().apply {
            current = AccountEditDraft(current.scope, current.id, 0, current.text, 9, false, true)
        }
        show(Gateway().apply { offline = true }, work = WorkAccessFixture(), editing = editing)
        compose.onNodeWithText("Offline account drafts available", substring = true).assertExists()
        compose.onNodeWithText("Recovery").assertIsNotEnabled()
        compose.onNodeWithText(OnlineFixtures.note.markdown!!).assertDoesNotExist()
        compose.onNodeWithText("New account draft").performClick()
        compose.onNodeWithTag("account-editor-offline").assertExists()
        compose.onNodeWithTag("account-editor-title").performTextInput(" Offline title")
        compose.onNodeWithText("Done").performClick()
        assertTrue(editing.current.text.title.contains("Offline title")); assertEquals(0, editing.syncs)
    }

    private fun show(gateway: Gateway, pollMillis: Long = 15000, work: WorkAccessFixture? = null, editing: EditorAccessFixture? = null) {
        lateinit var model: OnlineViewModel
        var workModel: AccountWorkViewModel? = null
        var editorModel: AccountEditorViewModel? = null
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            model = OnlineViewModel(gateway, Dispatchers.Main.immediate, pollIntervalMillis = pollMillis, accountWork = work) { Store() }
            models.put("online", model)
            if (editing != null) editorModel = AccountEditorViewModel(editing, Dispatchers.Main.immediate).also { models.put("editor", it) }
            if (work != null) workModel = AccountWorkViewModel(work, Dispatchers.Main.immediate).also { models.put("work", it) }
        }
        compose.setContent { OnlineScreen(model, workModel, editorModel) {} }
    }
    private fun signIn() {
        compose.onNodeWithTag("online-username").performTextInput("synthetic")
        compose.onNodeWithTag("online-password").performTextInput("Synthetic password")
        compose.onNodeWithTag("online-code").performTextInput("123456")
        compose.onNodeWithTag("online-submit").performScrollTo().performClick()
    }
    private class Store : OnlineStore {
        val rows = MutableStateFlow<List<OnlineNote>>(emptyList())
        override suspend fun clear() { rows.value = emptyList() }
        override suspend fun replace(session: OnlineSession, notes: List<OnlineNote>) { rows.value = notes }
        override fun observe(session: OnlineSession): Flow<List<OnlineNote>> = rows
    }
    private class Gateway : OnlineGateway {
        var offline = false
        override fun restoreSession() = offline
        override fun offlineSession() = if (offline) OnlineFixtures.session.copy(csrf = "") else null
        var authenticated = true
        var calls = 0
        var username = ""
        var password = ""
        var code = ""
        var changeCount = 0
        var nextRecords = emptyList<OnlineNote>()
        override fun forgetSession() {}
        override fun login(username: String, password: CharArray, code: CharArray): Boolean {
            this.username = username; this.password = String(password); this.code = String(code)
            calls++
            return authenticated
        }
        override fun session(): OnlineSession { if (offline) throw java.io.IOException("Offline fixture"); return OnlineFixtures.session }
        override fun download(session: OnlineSession, progress: (Int) -> Unit) = listOf(OnlineFixtures.note)
        override fun snapshot(session: OnlineSession) = OnlineSnapshot(listOf(OnlineFixtures.note), "cursor-start")
        override fun changes(session: OnlineSession, cursor: String) = OnlineChanges(nextRecords, "cursor-${++changeCount}", false)
        override fun readNote(session: OnlineSession, id: String) = OnlineFixtures.note.copy(version = 10,
            kind = "private", title = null, markdown = null, tags = emptyList())
        override fun logout(session: OnlineSession) {}
    }
}
