package dev.rickd.gnotes.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.*
import org.junit.Test

class IndentationTest {
    @Test fun caretInsertsChosenWidthWithoutChangingSurroundingText() {
        for (spaces in 1..16) {
            val result = indentWithSpaces(TextFieldValue("beforeafter", TextRange(6)), spaces)
            assertEquals("before" + " ".repeat(spaces) + "after", result.text)
            assertEquals(TextRange(6 + spaces), result.selection)
        }
    }
    @Test fun selectedLinesKeepAllContentAndExcludeFollowingUnselectedLine() {
        val result = indentWithSpaces(TextFieldValue("first\nsecond\nthird", TextRange(2, 13)), 2)
        assertEquals("  first\n  second\nthird", result.text)
        assertEquals(TextRange(4, 17), result.selection)
    }
    @Test fun reversedSelectionAndUnicodeContentArePreserved() {
        val result = indentWithSpaces(TextFieldValue("東京\nthought", TextRange(10, 0)), 4)
        assertEquals("    東京\n    thought", result.text)
        assertEquals(TextRange(18, 4), result.selection)
    }
    @Test fun invalidWidthsAreRejected() {
        for (spaces in listOf(0, -1, 17)) {
            try { indentWithSpaces(TextFieldValue("Keep"), spaces); fail("Invalid width accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }
}
