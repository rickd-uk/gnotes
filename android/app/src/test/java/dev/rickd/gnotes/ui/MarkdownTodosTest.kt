package dev.rickd.gnotes.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class MarkdownTodosTest {
    @Test fun recognizesExistingTasksButSkipsCodeAndEscapes() {
        val markdown = "見出し\r\n\r\n- [ ] **first**\r\n  - [x] nested\r\n\r\n> 1. [X] quoted\r\n\r\n" +
            "~~~text\r\n- [ ] ignored\r\n~~~\r\n\r\n    - [ ] indented code\r\n\r\n- \\[ ] escaped"
        val tasks = markdownTodos(markdown)
        assertEquals(listOf(2, 3, 5), tasks.map { it.line })
        assertEquals(listOf("**first**", "nested", "quoted"), tasks.map { it.label })
        assertEquals(listOf(false, true, true), tasks.map { it.checked })
    }

    @Test fun changingPropertiesOrCompletionRetainsEveryOtherLineAndHardBreak() {
        val original = "Context\r\n\r\n- [ ] Ship **tea**  \r\n- [ ] Ship **tea**\r\n"
        val task = markdownTodos(original).last()
        val withDue = updateTodo(original, task, due = "2026-12-31T20:30Z", priority = TodoPriority.HIGH)
        assertEquals("Context\r\n\r\n- [ ] Ship **tea**  \r\n- [ ] Ship **tea** `todo:2026-12-31T20:30Z;high`\r\n", withDue)
        val dueTask = markdownTodos(withDue).last()
        assertEquals("Ship **tea**", dueTask.label)
        assertEquals("2026-12-31T20:30Z", dueTask.due)
        assertEquals(TodoPriority.HIGH, dueTask.priority)
        assertEquals(withDue.replace("- [ ] Ship **tea** `", "- [x] Ship **tea** `"), updateTodo(withDue, dueTask, checked = true))
        assertEquals(original, updateTodo(withDue, dueTask, due = "", priority = TodoPriority.NONE))
    }

    @Test fun editorEnterContinuesTasksAndKeepsCodeLiteral() {
        fun pressEnter(markdown: String): TextFieldValue {
            val previous = TextFieldValue(markdown, TextRange(markdown.length))
            val proposed = TextFieldValue("$markdown\n", TextRange(markdown.length + 1))
            return continueChecklist(previous, proposed)
        }
        assertEquals("- [ ] Pack\n- [ ] ", pressEnter("- [ ] Pack").text)
        assertEquals("- [ ] Pack\n", pressEnter("- [ ] Pack\n- [ ] ").text)
        assertEquals("~~~md\n- [ ] example\n", pressEnter("~~~md\n- [ ] example").text)
    }

    @Test fun datesStayOpenThroughTheDayAndTimesMarkOverdue() {
        val now = LocalDateTime.of(2026, 12, 15, 16, 0).atZone(ZoneId.systemDefault())
        val dateOnly = markdownTodos("- [ ] Task `todo:2026-12-15;medium`").single()
        assertEquals(TodoGroup.TODAY, todoGroup(dateOnly, now))
        assertEquals(TodoGroup.OVERDUE, todoGroup(dateOnly, now.plusDays(1)))
        val instant = encodeTodoDeadline(now.minusMinutes(1).toLocalDateTime())
        assertEquals(now.minusMinutes(1).toLocalDateTime(), localTodoDeadline(instant))
        assertEquals(TodoGroup.OVERDUE, todoGroup(dateOnly.copy(due = instant), now))
        assertEquals(TodoGroup.COMPLETED, todoGroup(dateOnly.copy(checked = true), now))
        assertFalse(validTodoDue("2026-02-29"))
        assertFalse(validTodoDue("2026-12-15T25:00Z"))
    }
}
