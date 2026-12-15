package dev.rickd.gnotes.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class TodoScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun boardCanSetDetailsCompleteUndoAndOpenTheSource() {
        var text by mutableStateOf("- [ ] Pack bag")
        var opened: String? = null
        compose.setContent {
            GNotesTheme {
                TodoBoard(listOf(TodoSource("packing", "Packing", text)), Modifier.fillMaxSize(),
                    onOpen = { opened = it }, onChange = { _, request ->
                        check(request.before == text)
                        text = request.after
                        true
                    })
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Set due date or priority").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Set due date or priority").performClick()
        compose.onNodeWithText("Tomorrow").performClick()
        compose.onNodeWithText("↑ High").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Upcoming").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Pack bag").performClick()
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Upcoming").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Packing").performClick()
        compose.runOnIdle {
            assertEquals("packing", opened)
            val task = markdownTodos(text).single()
            assertEquals(false, task.checked)
            assertEquals(TodoPriority.HIGH, task.priority)
        }
    }

    @Test fun enterContinuesTheChecklistAndEmptyEnterEndsIt() {
        var text by mutableStateOf("- [ ] Pack")
        compose.setContent { GNotesTheme { MarkdownField(text, { text = it }) } }
        val editor = compose.onNodeWithTag("local-editor-body")
        editor.performClick().performTextInputSelection(TextRange(10))
        editor.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals("- [ ] Pack\n- [ ] ", text) }
        editor.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals("- [ ] Pack\n", text) }
    }
}
