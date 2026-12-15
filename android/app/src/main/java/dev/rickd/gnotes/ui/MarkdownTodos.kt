package dev.rickd.gnotes.ui

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.ListItem
import org.commonmark.node.Paragraph
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

internal const val emptyTodoLine = "- [ ] "

enum class TodoPriority(val label: String) {
    NONE("No priority"), LOW("↓ Low"), MEDIUM("→ Medium"), HIGH("↑ High"),
}

internal enum class TodoGroup(val label: String) {
    OVERDUE("Overdue"), TODAY("Today"), UPCOMING("Upcoming"), NO_DATE("No date"), COMPLETED("Completed"),
}

data class MarkdownTodo(
    val line: Int,
    val markerOffset: Int,
    val label: String,
    val checked: Boolean,
    val due: String,
    val priority: TodoPriority,
)

data class TodoEditRequest(val before: String, val after: String, val completed: Boolean = false)

private val parser = Parser.builder().includeSourceSpans(IncludeSourceSpans.BLOCKS).build()
private val taskMarker = Regex("""^\[([ xX])](?:[ \t]+|$)""")
private val metadata = Regex("""[ \t]+`todo:(\d{4}-\d{2}-\d{2}(?:T\d{2}:\d{2}Z)?|);(high|medium|low|none)`(?=[ \t]*$)""")
private val duePattern = Regex("""\d{4}-\d{2}-\d{2}(?:T(?:[01]\d|2[0-3]):[0-5]\dZ)?""")
private val lineBreak = Regex("\\r\\n|\\n|\\r")

internal fun markdownTodos(markdown: String): List<MarkdownTodo> {
    if (!markdown.contains("[ ]") && !markdown.contains("[x]", ignoreCase = true)) return emptyList()
    val lines = markdown.split(lineBreak)
    val tasks = mutableListOf<MarkdownTodo>()
    parser.parse(markdown).accept(object : AbstractVisitor() {
        override fun visit(listItem: ListItem) {
            val paragraph = listItem.firstChild as? Paragraph
            val span = paragraph?.sourceSpans?.firstOrNull()
            if (span != null) {
                val line = lines[span.lineIndex]
                val source = line.substring(span.columnIndex)
                val check = taskMarker.find(source)
                if (check != null) {
                    val suffix = metadata.find(source)
                    val due = suffix?.groupValues?.get(1).orEmpty().takeIf(::validTodoDue).orEmpty()
                    val priority = TodoPriority.entries.firstOrNull {
                        it.name.lowercase(Locale.ROOT) == suffix?.groupValues?.get(2)
                    } ?: TodoPriority.NONE
                    val labelEnd = suffix?.range?.first ?: source.length
                    val label = source.substring((check.range.last + 1).coerceAtMost(labelEnd), labelEnd)
                        .trim().ifBlank { "Untitled item" }
                    tasks += MarkdownTodo(span.lineIndex, span.columnIndex + 1, label, check.value[1] != ' ', due, priority)
                }
            }
            visitChildren(listItem)
        }
    })
    return tasks
}

internal fun validTodoDue(value: String): Boolean {
    if (!duePattern.matches(value) || value.startsWith("0000")) return false
    return try {
        LocalDate.parse(value.substring(0, 10))
        true
    } catch (_: DateTimeParseException) {
        false
    }
}

internal fun updateTodo(
    markdown: String, task: MarkdownTodo,
    checked: Boolean? = null, due: String = task.due, priority: TodoPriority = task.priority,
): String {
    val lineStart = if (task.line == 0) 0 else
        lineBreak.findAll(markdown).elementAtOrNull(task.line - 1)?.range?.last?.plus(1) ?: return markdown
    val lineEnd = lineBreak.find(markdown, lineStart)?.range?.first ?: markdown.length
    val line = markdown.substring(lineStart, lineEnd)
    val offset = task.markerOffset
    if (offset < 1 || offset + 1 >= line.length || line[offset - 1] != '[' ||
        line[offset + 1] != ']' || line[offset] !in " xX") return markdown
    if (checked != null) {
        val next = if (checked) 'x' else ' '
        return markdown.replaceRange(lineStart + offset, lineStart + offset + 1, next.toString())
    }
    if (due.isNotEmpty() && !validTodoDue(due)) return markdown
    val body = line.replace(metadata, "")
    val end = body.trimEnd(' ', '\t').length
    val detail = if (due.isEmpty() && priority == TodoPriority.NONE) "" else
        " `todo:$due;${priority.name.lowercase(Locale.ROOT)}`"
    return markdown.replaceRange(lineStart, lineEnd, body.substring(0, end) + detail + body.substring(end))
}

internal fun todoGroup(todo: MarkdownTodo, now: ZonedDateTime): TodoGroup {
    if (todo.checked) return TodoGroup.COMPLETED
    if (todo.due.isEmpty()) return TodoGroup.NO_DATE
    val deadline = todo.due.takeIf { it.contains('T') }?.let { OffsetDateTime.parse(it).toInstant() }
    val date = deadline?.atZone(now.zone)?.toLocalDate() ?: LocalDate.parse(todo.due)
    return when {
        date < now.toLocalDate() || (deadline != null && deadline < now.toInstant()) -> TodoGroup.OVERDUE
        date == now.toLocalDate() -> TodoGroup.TODAY
        else -> TodoGroup.UPCOMING
    }
}

internal fun localTodoDeadline(due: String): LocalDateTime =
    OffsetDateTime.parse(due).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()

internal fun encodeTodoDeadline(value: LocalDateTime): String =
    value.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC)
        .format(DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm'Z'", Locale.ROOT))

internal fun todoDueLabel(due: String): String = when {
    due.isEmpty() -> ""
    due.length == 10 -> LocalDate.parse(due).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
    else -> localTodoDeadline(due).format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.US))
}
