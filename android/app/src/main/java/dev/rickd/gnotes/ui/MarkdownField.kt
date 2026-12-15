package dev.rickd.gnotes.ui

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

internal const val EDITOR_PREFERENCES = "gnotes-editor-preferences"
internal const val TAB_SPACES_KEY = "tab-spaces"

/** A selected block is indented without removing its text; a caret inserts spaces. */
internal fun indentWithSpaces(value: TextFieldValue, spaces: Int): TextFieldValue {
    require(spaces in 1..16)
    val padding = " ".repeat(spaces)
    val start = value.selection.min
    val end = value.selection.max
    if (start == end) return TextFieldValue(
        value.text.replaceRange(start, end, padding), TextRange(start + spaces))
    val lineStart = value.text.lastIndexOf('\n', start - 1) + 1
    val selected = value.text.substring(lineStart, end)
    // A selection ending just after a newline doesn't include the following line.
    val prefix = if (selected.endsWith('\n')) selected.dropLast(1) else selected
    val indented = padding + prefix.replace("\n", "\n$padding") + if (selected.endsWith('\n')) "\n" else ""
    val added = indented.length - selected.length
    return TextFieldValue(value.text.replaceRange(lineStart, end, indented),
        if (value.selection.reversed) TextRange(end + added, start + spaces)
        else TextRange(start + spaces, end + added))
}

internal fun continueChecklist(previous: TextFieldValue, proposed: TextFieldValue): TextFieldValue {
    val end = previous.selection.end
    if (!previous.selection.collapsed || proposed.selection.start != end + 1 ||
        (end < previous.text.length && previous.text[end] != '\n') ||
        proposed.text.length != previous.text.length + 1 ||
        proposed.text.getOrNull(end) != '\n' || proposed.text.removeRange(end, end + 1) != previous.text) return proposed

    val start = previous.text.lastIndexOf('\n', end - 1) + 1
    val line = previous.text.substring(start, end)
    val marker = Regex("""^([ \t]*(?:>\s*)*(?:[-+*]|\d+[.)])[ \t]+)\[[ xX]](?:[ \t]+|$)""").find(line)
        ?: return proposed
    val task = markdownTodos(previous.text).firstOrNull { it.line == previous.text.take(start).count { char -> char == '\n' } }
        ?: return proposed
    if (line.substring(marker.range.last + 1).isBlank() && task.due.isEmpty() && task.priority == TodoPriority.NONE)
        return TextFieldValue(previous.text.removeRange(start, end), TextRange(start))
    val prefix = marker.groupValues[1] + "[ ] "
    return TextFieldValue(proposed.text.replaceRange(end + 1, end + 1, prefix), TextRange(end + 1 + prefix.length))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarkdownField(text: String, onTextChange: (String) -> Unit, modifier: Modifier = Modifier,
    readOnly: Boolean = false, fillAvailable: Boolean = false, fieldTag: String = "local-editor-body",
    onShowTodos: (() -> Unit)? = null, focusChecklist: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) { context.getSharedPreferences(EDITOR_PREFERENCES, 0) }
    var spaces by remember(preferences) { mutableIntStateOf(preferences.getInt(TAB_SPACES_KEY, 4).coerceIn(1, 16)) }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
            if (key == TAB_SPACES_KEY) spaces = store.getInt(key, 4).coerceIn(1, 16)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var fieldState by remember { mutableStateOf(TextFieldValue(text, TextRange(if (focusChecklist) text.length else 0))) }
    // The retained model owns text. Keep selection/composition locally, but never
    // display an edit the model rejected (for example its size-limit guard).
    val value = fieldState.copy(text = text)
    SideEffect {
        if (value.selection != fieldState.selection || value.composition != fieldState.composition) fieldState = value
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (focusChecklist && !readOnly) { focus.requestFocus(); keyboard?.show() }
    }
    val indent = {
        if (!readOnly) {
            val next = indentWithSpaces(value, spaces)
            fieldState = next; onTextChange(next.text)
            focus.requestFocus(); keyboard?.show()
        }
    }
    var settings by remember { mutableStateOf(false) }
    var proposed by remember { mutableStateOf("") }
    Column(modifier) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = !readOnly, onClick = indent, modifier = Modifier.testTag("indent-note")) { Text("Indent") }
            TextButton(onClick = { proposed = spaces.toString(); settings = true }, modifier = Modifier.testTag("tab-spaces-settings")) {
                Text("Tab: $spaces ${if (spaces == 1) "space" else "spaces"}")
            }
            TextButton(enabled = !readOnly, onClick = {
                val separator = when {
                    text.isEmpty() || text.endsWith("\n\n") -> ""
                    text.endsWith('\n') -> "\n"
                    else -> "\n\n"
                }
                val next = text + separator + emptyTodoLine
                fieldState = TextFieldValue(next, TextRange(next.length))
                onTextChange(next)
                focus.requestFocus(); keyboard?.show()
            }) { Text("Add checkbox") }
            if (onShowTodos != null && (text.contains("[ ]") || text.contains("[x]", ignoreCase = true))) {
                TextButton(enabled = !readOnly, onClick = onShowTodos) { Text("To-dos") }
            }
        }
        OutlinedTextField(value = value, onValueChange = { proposed ->
            val next = continueChecklist(value, proposed)
            fieldState = next
            if (next.text != text) onTextChange(next.text)
        }, readOnly = readOnly, label = { Text("Note · Markdown") },
            modifier = Modifier.fillMaxWidth().then(if (fillAvailable) Modifier.weight(1f) else Modifier.heightIn(min = 260.dp))
                .testTag(fieldTag).focusRequester(focus).onPreviewKeyEvent { event ->
                    if (!readOnly && event.key == Key.Tab && !event.isShiftPressed && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
                        if (event.type == KeyEventType.KeyDown) indent()
                        true
                    } else false
                },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    }
    if (settings) AlertDialog(onDismissRequest = { settings = false },
        title = { Text("Spaces per tab") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose 1–16 spaces. Tab and Indent use this setting in both note editors. Existing text stays as written.")
                OutlinedTextField(value = proposed, onValueChange = { next ->
                    if (next.length <= 2 && next.all(Char::isDigit)) proposed = next
                }, label = { Text("Number of spaces") }, singleLine = true,
                    modifier = Modifier.testTag("tab-spaces-value"),
                    isError = proposed.isNotEmpty() && proposed.toIntOrNull() !in 1..16,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        }, confirmButton = {
            TextButton(enabled = proposed.toIntOrNull() in 1..16, onClick = {
                spaces = proposed.toInt(); preferences.edit { putInt(TAB_SPACES_KEY, spaces) }; settings = false
            }) { Text("Apply") }
        }, dismissButton = { TextButton(onClick = { settings = false }) { Text("Cancel") } })
}
