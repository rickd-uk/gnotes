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

class AccountEditorScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private val access = EditorAccessFixture()
    private lateinit var model: AccountEditorViewModel
    @After fun cleanup() { compose.runOnIdle { models.clear() } }
    private fun show() {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            model = AccountEditorViewModel(access, Dispatchers.Main.immediate); models.put("editor", model)
            model.show(OnlineFixtures.session, OnlineFixtures.NOTE_ID)
        }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                Box(Modifier.width(320.dp).fillMaxHeight()) { AccountEditorScreen(model) }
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
}
