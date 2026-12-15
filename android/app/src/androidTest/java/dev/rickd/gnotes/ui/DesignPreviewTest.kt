package dev.rickd.gnotes.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import dev.rickd.gnotes.data.*
import dev.rickd.gnotes.online.*
import dev.rickd.gnotes.security.AppLock
import dev.rickd.gnotes.sync.*
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import org.junit.*
import org.junit.Assert.*

/** Synthetic visual artifacts and UI workflows. Never uses the owner's stores or server. */
class DesignPreviewTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private var dark by mutableStateOf(false)
    private var textScale by mutableStateOf(1f)
    @After fun cleanup() { compose.runOnIdle { models.clear() } }

    private fun show(content: @Composable () -> Unit) {
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalConfiguration provides configuration,
                LocalDensity provides Density(density.density, textScale), content = content)
        }
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "design-previews")
        check(directory.isDirectory || directory.mkdirs())
        File(directory, "$name.png").outputStream().use {
            val node = if (name == "tab-settings-light") compose.onNode(isDialog()) else compose.onRoot()
            check(node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun notebookThemesEditingAndRecoveryMenu() {
        val repository = Notebook()
        lateinit var model: NotebookViewModel
        compose.runOnUiThread { model = NotebookViewModel { repository }; models.put("notebook", model) }
        show { GNotesApp(model) {} }
        compose.waitUntil(5000) { !model.state.value.opening }
        compose.onNodeWithText("Small things worth keeping").assertIsDisplayed()
        capture("notebook-light")
        compose.runOnIdle { dark = true }; capture("notebook-dark")
        compose.runOnIdle { textScale = 1.5f }; capture("notebook-large-text")
        compose.onNodeWithContentDescription("Backup and restore").performClick()
        compose.onNodeWithText("Backup").assertIsDisplayed()
        compose.onNodeWithText("Restore").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        compose.runOnIdle { textScale = 1f; dark = false }
        compose.onNodeWithText("Small things worth keeping").performClick()
        compose.onNodeWithText("Saved on device").assertIsDisplayed()
        capture("editor-light")
        compose.onNodeWithTag("tab-spaces-settings").performClick()
        capture("tab-settings-light")
        compose.onNodeWithText("Cancel").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("A revised thought")
        compose.waitUntil(5000) { repository.rows.value.any { it.title == "A revised thought" } }
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("A revised thought").assertIsDisplayed()
    }

    @Test fun lockThemesNeverExposeNotebook() {
        val lock = AppLock().apply { resume(false) }
        show { AppLockGate(lock, {}, {}) { androidx.compose.material3.Text("Synthetic protected text") } }
        compose.onNodeWithText("GNotes locked").assertIsDisplayed()
        compose.onNodeWithText("Synthetic protected text").assertDoesNotExist()
        capture("lock-light")
        compose.runOnIdle { dark = true }; capture("lock-dark")
    }

    @Test fun onlineThemesAndExplicitArchiveDates() {
        val store = Store()
        lateinit var model: OnlineViewModel
        lateinit var work: AccountWorkViewModel
        lateinit var editor: AccountEditorViewModel
        compose.runOnUiThread {
            model = OnlineViewModel(Gateway(), Dispatchers.Main.immediate,
                now = { Instant.parse("2026-12-08T10:24:00Z").toEpochMilli() }) { store }
            work = AccountWorkViewModel(WorkAccessFixture(), Dispatchers.Main.immediate)
            editor = AccountEditorViewModel(EditorAccessFixture(), Dispatchers.Main.immediate)
            models.put("online", model); models.put("work", work); models.put("editor", editor)
        }
        show { OnlineScreen(model, work, editor) {} }
        compose.waitUntil(5000) { model.state.value.session != null && !model.state.value.busy }
        compose.onNodeWithText("Small things worth keeping").assertIsDisplayed()
        capture("online-light")
        compose.runOnIdle { dark = true }; capture("online-dark")
        compose.runOnIdle { dark = false }
        compose.onNodeWithText("Archive", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Archived Dec 5, 2026", substring = true).assertExists()
        capture("archive-light")
    }

    private class Notebook : NotesRepository {
        val rows = MutableStateFlow(listOf(
            LocalNote("visual-1", "Small things worth keeping", "A walk without a destination.\nThe book a friend mentioned.\nAn idea to come back to.", 1, Instant.parse("2026-12-05T07:40:00Z").toEpochMilli()),
            LocalNote("visual-2", "A slower kind of Saturday", "Coffee, the neighborhood bookstore, and a little room for doing nothing.", 1, Instant.parse("2026-12-04T02:10:00Z").toEpochMilli()),
            LocalNote("visual-3", "For the next chapter", "Make space for the things that matter.", 1, Instant.parse("2026-12-03T02:10:00Z").toEpochMilli())))
        override val notes: Flow<List<LocalNote>> = rows
        override suspend fun save(note: LocalNote) { rows.value = rows.value.filter { it.id != note.id } + note }
        override suspend fun restoreCopies(notes: List<LocalNote>): Int = error("Not used by visual fixture")
    }
    private class Store : OnlineStore {
        val rows = MutableStateFlow<List<OnlineNote>>(emptyList())
        override suspend fun clear() { rows.value = emptyList() }
        override suspend fun replace(session: OnlineSession, notes: List<OnlineNote>) { rows.value = notes }
        override fun observe(session: OnlineSession): Flow<List<OnlineNote>> = rows
    }
    private class Gateway : OnlineGateway {
        private val notes = listOf(
            OnlineFixtures.note.copy(title = "Small things worth keeping", markdown = "The book a friend mentioned. An idea to come back to.", createdAt = "2026-12-05T07:40:00Z", pinned = true),
            OnlineFixtures.note.copy(id = "47000000-0000-4000-8000-000000000002", title = "A slower kind of Saturday", markdown = "Coffee, the neighborhood bookstore, and a little room for doing nothing.", createdAt = "2026-12-04T02:10:00Z", pinned = false),
            OnlineFixtures.note.copy(id = "47000000-0000-4000-8000-000000000003", title = "Collected along the way", markdown = "A few things to revisit another day.", state = "archived", archivedAt = "2026-12-05T02:10:00Z", pinned = false))
        override fun restoreSession() = true
        override fun forgetSession() {}
        override fun login(username: String, password: CharArray, code: CharArray) = true
        override fun session() = OnlineFixtures.session.copy(username = "your notebook")
        override fun download(session: OnlineSession, progress: (Int) -> Unit) = notes
        override fun snapshot(session: OnlineSession) = OnlineSnapshot(notes, "visual-cursor")
        override fun changes(session: OnlineSession, cursor: String) = OnlineChanges(emptyList(), cursor, false)
        override fun readNote(session: OnlineSession, id: String) = notes.single { it.id == id }
        override fun logout(session: OnlineSession) {}
    }
}
