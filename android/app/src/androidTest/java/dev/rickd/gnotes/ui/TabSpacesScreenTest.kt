package dev.rickd.gnotes.ui

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalTestApi::class)
class TabSpacesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val preferences get() = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences(EDITOR_PREFERENCES, 0)
    private var original: Int? = null
    @Before fun prepare() {
        original = if (preferences.contains(TAB_SPACES_KEY)) preferences.getInt(TAB_SPACES_KEY, 4) else null
        check(preferences.edit().remove(TAB_SPACES_KEY).commit())
    }
    @After fun restore() {
        val editor = preferences.edit()
        original?.let { editor.putInt(TAB_SPACES_KEY, it) } ?: editor.remove(TAB_SPACES_KEY)
        check(editor.commit())
    }

    @Test fun chosenWidthPersistsAcrossEditorsAndKeyboardAndButtonInsertSpaces() {
        var text by mutableStateOf("Text")
        var instance by mutableIntStateOf(0)
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        compose.setContent { GNotesTheme { key(instance) { MarkdownField(text, { text = it }) } } }
        compose.onNodeWithTag("tab-spaces-settings").performClick()
        compose.onNodeWithTag("tab-spaces-value").performTextReplacement("0")
        compose.onNodeWithText("Apply").assertIsNotEnabled()
        compose.onNodeWithTag("tab-spaces-value").performTextReplacement("6")
        compose.onNodeWithText("Apply").performClick()
        compose.waitUntil(5000) { preferences.getInt(TAB_SPACES_KEY, 4) == 6 }
        compose.runOnIdle { instance++ }
        compose.onNodeWithText("Tab: 6 spaces").assertExists()
        compose.onNodeWithTag("local-editor-body").performClick().performTextInputSelection(androidx.compose.ui.text.TextRange(4))
        compose.onNodeWithTag("local-editor-body").performKeyInput { pressKey(Key.Tab) }
        compose.runOnIdle { assertEquals("Text      ", text) }
        compose.onNodeWithTag("indent-note").performClick()
        compose.runOnIdle { assertEquals("Text            ", text) }
    }

    @Test fun readOnlyBodyCannotBeIndented() {
        var changes = 0
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        compose.setContent { GNotesTheme { MarkdownField("Keep this text", { changes++ }, readOnly = true) } }
        compose.onNodeWithTag("indent-note").assertIsNotEnabled()
        compose.onNodeWithTag("local-editor-body").performClick().performKeyInput { pressKey(Key.Tab) }
        compose.runOnIdle { assertEquals(0, changes) }
    }

    @Test fun rejectedEditCannotAppearAsAcceptedModelText() {
        var rejected = 0
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        compose.setContent { GNotesTheme { MarkdownField("Keep original", { rejected++ }) } }
        compose.onNodeWithTag("local-editor-body").performClick()
            .performTextInputSelection(androidx.compose.ui.text.TextRange(13))
        compose.onNodeWithTag("indent-note").performClick()
        compose.onNodeWithTag("local-editor-body").assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("Keep original")))
        compose.runOnIdle { assertEquals(1, rejected) }
    }
}
