package dev.rickd.gnotes.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.rickd.gnotes.data.LocalNote

private val LightColors = lightColorScheme(
    primary = Color(0xFF236B5B), secondary = Color(0xFF52645D),
    background = Color(0xFFF6F8F3), surface = Color(0xFFF6F8F3),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFA1D4BC), secondary = Color(0xFFB5CCC0),
    background = Color(0xFF111917), surface = Color(0xFF111917),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GNotesApp(viewModel: NotebookViewModel, onOpenOnline: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        BackHandler(enabled = state.editor != null) { viewModel.closeEditor() }
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            topBar = {
                TopAppBar(
                    title = { Text(if (state.editor == null) "GNotes" else "Edit note", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        if (state.editor != null) TextButton(onClick = viewModel::closeEditor) { Text("Back") }
                    },
                    actions = {
                        if (state.editor != null) TextButton(onClick = viewModel::closeEditor) { Text("Done") }
                        else RecoveryActions(state, viewModel)
                    },
                )
            },
            floatingActionButton = {
                if (!state.opening && !state.openFailed && !state.recoveryBusy && state.editor == null) {
                    ExtendedFloatingActionButton(onClick = viewModel::create) { Text("+  New note") }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) {
                Text("LOCAL PREVIEW · This notebook stays on this device",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                if (state.editor == null) TextButton(onClick = onOpenOnline,
                    enabled = !state.recoveryBusy && state.recoveryRequest == null) { Text("View online notes →") }
                if (state.recoveryBusy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Preparing recovery…", modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                state.recoveryMessage?.let { message ->
                    Text(message, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    TextButton(onClick = viewModel::dismissRecoveryMessage) { Text("Dismiss") }
                }
                when {
                    state.editor != null -> NoteEditor(state, viewModel)
                    state.opening -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.openFailed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Your notebook could not be opened", style = MaterialTheme.typography.titleLarge)
                        Text("The database and device key have been kept. Retry after unlocking your phone. " +
                            "If this continues, keep the app installed and seek recovery help.")
                        Button(onClick = viewModel::open) { Text("Retry opening") }
                    }
                    else -> NoteList(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun NoteList(state: NotebookState, viewModel: NotebookViewModel) {
    OutlinedTextField(
        value = state.query, onValueChange = viewModel::search,
        label = { Text("Search this notebook") }, singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
    )
    val query = state.query.trim()
    val notes = state.notes.filter { query.isEmpty() || it.title.contains(query, true) || it.markdown.contains(query, true) }
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(if (query.isEmpty()) "${notes.size} notes on this device" else "${notes.size} results",
                style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
        }
        if (notes.isEmpty()) item {
            Text(if (query.isEmpty()) "A quiet place for your thoughts." else "No matching notes.",
                style = MaterialTheme.typography.headlineSmall)
            if (query.isEmpty()) Text("Create a note to begin. Use sample notes while this preview is being tested.",
                modifier = Modifier.padding(top = 12.dp))
        }
        items(notes, key = LocalNote::id) { note ->
            Card(Modifier.fillMaxWidth().clickable(enabled = !state.recoveryBusy) { viewModel.select(note.id) }) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(note.title.ifBlank { "Untitled note" }, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (note.markdown.isNotBlank()) Text(note.markdown.take(400), maxLines = 3,
                        style = MaterialTheme.typography.bodyMedium, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(state: NotebookState, viewModel: NotebookViewModel) {
    val note = state.editor ?: return
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.openFailed) {
            Text("Notebook connection failed. Your current draft is still here.", color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = viewModel::open) { Text("Retry opening notebook") }
        }
        Text(when (state.saveStatus) {
            SaveStatus.SAVING -> "Saving on device…"
            SaveStatus.SAVED -> "Saved on device"
            SaveStatus.FAILED -> "Save failed. Your latest text is still here."
        }, color = if (state.saveStatus == SaveStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge)
        if (state.saveStatus == SaveStatus.FAILED) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = viewModel::retrySave) { Text("Retry save") }
            OutlinedButton(onClick = {
                val clip = ClipData.newPlainText("GNotes recovery draft", note.title + "\n\n" + note.markdown)
                clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
            }) { Text("Copy draft") }
        }
        OutlinedTextField(value = note.title, onValueChange = viewModel::editTitle,
            label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        OutlinedTextField(value = note.markdown, onValueChange = viewModel::editMarkdown,
            label = { Text("Note · Markdown") }, modifier = Modifier.fillMaxWidth().weight(1f),
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Text("Encrypted on this device · Use Backup from the note list to save a recovery copy",
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 12.dp))
    }
}
