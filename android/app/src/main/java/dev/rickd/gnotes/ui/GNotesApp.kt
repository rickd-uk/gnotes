package dev.rickd.gnotes.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.rickd.gnotes.data.LocalNote
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GNotesApp(viewModel: NotebookViewModel, onOpenOnline: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showTodos by remember { mutableStateOf(false) }
    var newMenu by remember { mutableStateOf(false) }
    val editing = state.editor != null && !state.updatingTodo
    GNotesTheme {
        BackHandler(enabled = editing || showTodos || state.updatingTodo) {
            if (editing) viewModel.closeEditor() else if (!state.updatingTodo) showTodos = false
        }
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            topBar = {
                TopAppBar(
                    title = { if (!editing) GNotesBrand("YOUR PRIVATE NOTEBOOK") else Text("Edit note") },
                    navigationIcon = {
                        if (editing) TextButton(onClick = viewModel::closeEditor) { Text("Back") }
                    },
                    actions = {
                        if (editing) TextButton(onClick = viewModel::closeEditor) { Text("Done") }
                        else if (!state.updatingTodo) RecoveryActions(state, viewModel)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
            floatingActionButton = {
                if (!state.opening && !state.openFailed && !state.recoveryBusy && state.editor == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExtendedFloatingActionButton(onClick = viewModel::create,
                            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = { NoteSymbol(NoteGlyph.ADD) }, text = { Text("New note") })
                        Box {
                            FilledTonalIconButton(onClick = { newMenu = true }) {
                                Text("▾", modifier = Modifier.semantics { contentDescription = "More new note options" })
                            }
                            DropdownMenu(expanded = newMenu, onDismissRequest = { newMenu = false }) {
                                DropdownMenuItem(text = { Text("New checklist") }, onClick = { newMenu = false; viewModel.createChecklist() })
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) {
                if (state.recoveryBusy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Preparing recovery…", modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                state.recoveryMessage?.let { message ->
                    Text(message, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    TextButton(onClick = viewModel::dismissRecoveryMessage) { Text("Dismiss") }
                }
                when {
                    editing -> NoteEditor(state, viewModel)
                    state.opening -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.openFailed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Your notebook could not be opened", style = MaterialTheme.typography.titleLarge)
                        Text("The database and device key have been kept. Retry after unlocking your phone. " +
                            "If this continues, keep the app installed and seek recovery help.")
                        Button(onClick = viewModel::open) { Text("Retry opening") }
                    }
                    else -> {
                        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !showTodos, enabled = !state.updatingTodo, onClick = { showTodos = false },
                                label = { Text("Notes") })
                            FilterChip(selected = showTodos, enabled = !state.updatingTodo, onClick = { showTodos = true },
                                label = { Text("To-dos") })
                        }
                        if (state.updatingTodo) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (showTodos) {
                            val sources = remember(state.notes) {
                                state.notes.map { TodoSource(it.id, it.title, it.markdown) }
                            }
                            TodoBoard(sources, Modifier.weight(1f).padding(horizontal = 24.dp),
                                enabled = !state.updatingTodo && !state.recoveryBusy && state.recoveryRequest == null,
                                onOpen = viewModel::select, onChange = { note, change -> viewModel.changeTodo(note.id, change) })
                        } else NoteList(state, viewModel, onOpenOnline)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteList(state: NotebookState, viewModel: NotebookViewModel, onOpenOnline: () -> Unit) {
    val query = state.query.trim()
    val notes = state.notes.filter { query.isEmpty() || it.title.contains(query, true) || it.markdown.contains(query, true) }
    LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("A little space\nfor your thoughts.", style = MaterialTheme.typography.displaySmall)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NoteBadge("Only on this device")
                    TextButton(onClick = onOpenOnline, enabled = !state.recoveryBusy && state.recoveryRequest == null) {
                        Text("View online notes →")
                    }
                }
            }
        }
        item {
            OutlinedTextField(value = state.query, onValueChange = viewModel::search,
                label = { Text("Search this notebook") }, singleLine = true,
                leadingIcon = { NoteSymbol(NoteGlyph.SEARCH) }, shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        item {
            Text(if (query.isEmpty()) "${notes.size} ${if (notes.size == 1) "note" else "notes"} on this device" else "${notes.size} ${if (notes.size == 1) "result" else "results"}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp))
        }
        if (notes.isEmpty()) item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NoteSymbol(if (query.isEmpty()) NoteGlyph.NOTE else NoteGlyph.SEARCH, Modifier.size(32.dp))
                    Text(if (query.isEmpty()) "Your next idea starts here." else "No matching notes.", style = MaterialTheme.typography.headlineSmall)
                    Text(if (query.isEmpty()) "Start a note. Keep it close. Come back whenever you need it." else "Try another word from the title or text.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(notes, key = LocalNote::id) { note ->
            Card(Modifier.fillMaxWidth().clickable(enabled = !state.recoveryBusy) { viewModel.select(note.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(note.title.ifBlank { "Untitled note" }, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (note.markdown.isNotBlank()) Text(note.markdown.take(400), maxLines = 3,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        overflow = TextOverflow.Ellipsis)
                    Text(DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.US).withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(note.updatedAt)), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(state: NotebookState, viewModel: NotebookViewModel) {
    val note = state.editor ?: return
    val context = LocalContext.current
    var showTodos by remember(note.id) { mutableStateOf(false) }
    if (showTodos) NoteTodoDialog(TodoSource(note.id, note.title, note.markdown), { showTodos = false }) { change ->
        if (viewModel.state.value.editor?.markdown != change.before) false
        else { viewModel.editMarkdown(change.after); true }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxHeight < 420.dp
    Column(Modifier.fillMaxSize().then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
        .padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.openFailed) {
            Text("Notebook connection failed. Your current draft is still here.", color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = viewModel::open) { Text("Retry opening notebook") }
        }
        Text(when (state.saveStatus) {
            SaveStatus.SAVING -> "Saving on device…"
            SaveStatus.SAVED -> "Saved on device"
            SaveStatus.FAILED -> "Save failed. Your latest text is still here."
        }, color = if (state.saveStatus == SaveStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 8.dp))
        if (state.saveStatus == SaveStatus.FAILED) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = viewModel::retrySave) { Text("Retry save") }
            OutlinedButton(onClick = {
                val clip = ClipData.newPlainText("GNotes recovery draft", note.title + "\n\n" + note.markdown)
                clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
            }) { Text("Copy draft") }
        }
        OutlinedTextField(value = note.title, onValueChange = viewModel::editTitle,
            label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), maxLines = 3,
            shape = MaterialTheme.shapes.medium, textStyle = MaterialTheme.typography.headlineMedium,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        key(note.id) {
            MarkdownField(text = note.markdown, onTextChange = viewModel::editMarkdown,
                modifier = Modifier.fillMaxWidth().then(if (compact) Modifier else Modifier.weight(1f)), fillAvailable = !compact,
                onShowTodos = { showTodos = true }, focusChecklist = note.generation == 0L && note.markdown == emptyTodoLine)
        }
        Text("Encrypted on this device · Use Backup from the note list to save a recovery copy",
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 12.dp))
    }
    }
}
