package dev.rickd.gnotes.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class TodoSource(val id: String, val title: String, val markdown: String, val editable: Boolean = true)
private data class TodoRow(val note: TodoSource, val task: MarkdownTodo)

@Composable
internal fun TodoBoard(
    sources: List<TodoSource>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onOpen: ((String) -> Unit)? = null,
    showLocalUndo: Boolean = true,
    onChange: (TodoSource, TodoEditRequest) -> Boolean,
) {
    var rows by remember(sources) { mutableStateOf<List<TodoRow>?>(null) }
    LaunchedEffect(sources) {
        rows = withContext(Dispatchers.Default) {
            sources.flatMap { note -> markdownTodos(note.markdown).map { TodoRow(note, it) } }
        }
    }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = ZonedDateTime.now()
        }
    }
    val groups = remember(rows, now) {
        rows.orEmpty().groupBy { todoGroup(it.task, now) }.mapValues { (_, entries) ->
            entries.sortedWith(compareByDescending<TodoRow> { it.task.priority }.thenBy { it.task.due.ifEmpty { "z" } })
                .groupBy { it.note.id }
        }
    }
    var completedOpen by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<TodoRow?>(null) }
    var undo by remember { mutableStateOf<Pair<TodoSource, TodoEditRequest>?>(null) }

    fun change(row: TodoRow, updated: String, completed: Boolean = false) {
        if (!enabled || !row.note.editable || updated == row.note.markdown) return
        val request = TodoEditRequest(row.note.markdown, updated, completed)
        if (onChange(row.note, request) && showLocalUndo) undo = if (completed) row.note to request else null
    }

    LazyColumn(modifier, contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (undo != null) item {
            val (note, old) = checkNotNull(undo)
            val current = sources.firstOrNull { it.id == note.id }
            if (current?.markdown == old.after) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("To-do completed", style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = enabled && current.editable, onClick = {
                    if (onChange(current, TodoEditRequest(old.after, old.before))) undo = null
                }) { Text("Undo") }
            }
        }
        if (rows == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (groups.isEmpty()) item { Text("No checklist items to show.", Modifier.padding(vertical = 16.dp)) }
        for (group in TodoGroup.entries) {
            val notes = groups[group] ?: continue
            item(key = group.name) {
                if (group == TodoGroup.COMPLETED) {
                    TextButton(onClick = { completedOpen = !completedOpen }) {
                        Text("${if (completedOpen) "▾" else "▸"} Completed (${notes.values.sumOf { it.size }})")
                    }
                } else {
                    Text(group.label, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (group == TodoGroup.COMPLETED && !completedOpen) continue
            for ((id, entries) in notes) {
                if (onOpen != null) item(key = "${group.name}:$id") {
                    TextButton(enabled = enabled, onClick = { onOpen(id) }) {
                        Text(entries.first().note.title.ifBlank { "Untitled note" })
                    }
                }
                items(entries, key = { "${group.name}:$id:${it.task.line}" }) { row ->
                    val task = row.task
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Checkbox(checked = task.checked, enabled = enabled && row.note.editable,
                            modifier = Modifier.semantics { contentDescription = task.label },
                            onCheckedChange = { checked ->
                                change(row, updateTodo(row.note.markdown, task, checked = checked), checked)
                            })
                        Column(Modifier.weight(1f).padding(top = 10.dp)) {
                            Text(task.label, textDecoration = if (task.checked) TextDecoration.LineThrough else null)
                            val summary = listOf(todoDueLabel(task.due), task.priority.label.takeUnless { task.priority == TodoPriority.NONE }.orEmpty())
                                .filter(String::isNotEmpty).joinToString(" · ")
                            if (row.note.editable) TextButton(enabled = enabled, onClick = { details = row }) {
                                Text(summary.ifEmpty { "Set due date or priority" },
                                    color = if (enabled) todoPriorityColor(task.priority) else Color.Unspecified)
                            } else if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }

    details?.let { row ->
        val current = sources.firstOrNull { it.id == row.note.id }
        if (enabled && current?.editable == true && current.markdown == row.note.markdown) {
            TodoDetails(row.task, { details = null }) { due, priority ->
                details = null
                change(row, updateTodo(row.note.markdown, row.task, due = due, priority = priority))
            }
        } else SideEffect { details = null }
    }
}

@Composable
private fun todoPriorityColor(priority: TodoPriority): Color {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    return when (priority) {
        TodoPriority.HIGH -> if (dark) Color(0xffffa4a1) else Color(0xffa82a31)
        TodoPriority.MEDIUM -> if (dark) Color(0xffffcd83) else Color(0xff825109)
        TodoPriority.LOW -> if (dark) Color(0xff9bdda4) else Color(0xff28643a)
        TodoPriority.NONE -> MaterialTheme.colorScheme.primary
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodoDetails(task: MarkdownTodo, onClose: () -> Unit, onSave: (String, TodoPriority) -> Unit) {
    val deadline = remember(task.due) { task.due.takeIf { it.contains('T') }?.let(::localTodoDeadline) }
    var date by remember { mutableStateOf(deadline?.toLocalDate() ?: task.due.takeIf(String::isNotEmpty)?.let(LocalDate::parse)) }
    var time by remember { mutableStateOf(deadline?.toLocalTime()) }
    var priority by remember { mutableStateOf(task.priority) }
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onClose, title = { Text("To-do details") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(task.label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { date = LocalDate.now() }) { Text("Today") }
                TextButton(onClick = { date = LocalDate.now().plusDays(1) }) { Text("Tomorrow") }
                TextButton(onClick = { date = null; time = null }) { Text("Clear date") }
            }
            OutlinedButton(onClick = {
                val current = date ?: LocalDate.now()
                DatePickerDialog(context, { _, year, month, day -> date = LocalDate.of(year, month + 1, day) },
                    current.year, current.monthValue - 1, current.dayOfMonth).show()
            }) { Text(date?.let { todoDueLabel(it.toString()) } ?: "Pick due date") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = date != null, onClick = {
                    val current = time ?: LocalTime.of(9, 0)
                    TimePickerDialog(context, { _, hour, minute -> time = LocalTime.of(hour, minute) },
                        current.hour, current.minute, DateFormat.is24HourFormat(context)).show()
                }) { Text(time?.format(DateTimeFormatter.ofPattern("h:mm a")) ?: "Add time") }
                if (time != null) TextButton(onClick = { time = null }) { Text("Clear time") }
            }
            Text("Priority", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (level in listOf(TodoPriority.NONE, TodoPriority.HIGH, TodoPriority.MEDIUM, TodoPriority.LOW)) {
                    FilterChip(selected = priority == level, onClick = { priority = level },
                        label = { Text(level.label, color = todoPriorityColor(level)) })
                }
            }
        }
    }, confirmButton = { TextButton(onClick = {
        val due = date?.let { day ->
        time?.let {
            val local = day.atTime(it)
            if (local == deadline) task.due else encodeTodoDeadline(local)
        } ?: day.toString()
    }.orEmpty()
        onSave(due, priority)
    }) { Text("Save") } }, dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable
internal fun NoteTodoDialog(
    source: TodoSource,
    onClose: () -> Unit,
    showLocalUndo: Boolean = true,
    onUndo: (() -> Unit)? = null,
    onChange: (TodoEditRequest) -> Boolean,
) {
    Dialog(onDismissRequest = onClose) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.8f).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("To-dos in this note", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClose) { Text("Close") }
                }
                if (onUndo != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("To-do completed", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onUndo) { Text("Undo") }
                }
                TodoBoard(listOf(source), Modifier.weight(1f), showLocalUndo = showLocalUndo, onChange = { _, change -> onChange(change) })
            }
        }
    }
}
