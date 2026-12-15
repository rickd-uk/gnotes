package dev.rickd.gnotes.sync

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.rickd.gnotes.ui.GNotesTheme
import dev.rickd.gnotes.ui.MarkdownField
import dev.rickd.gnotes.ui.NoteTodoDialog
import dev.rickd.gnotes.ui.TodoSource
import dev.rickd.gnotes.ui.emptyTodoLine
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditorScreen(viewModel: AccountEditorViewModel, accessPollMillis: Long = 15_000) {
    require(accessPollMillis > 0)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, state.open, state.visible, state.draft?.id, state.blocked) {
        if (state.open && state.visible && state.draft != null && !state.blocked) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) { delay(accessPollMillis); viewModel.checkAccess() }
            }
        }
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showTodos by remember(state.draft?.id, state.openTodos) { mutableStateOf(state.openTodos) }
    val canUndoTodo = state.todoUndo?.after == state.draft?.text?.markdown && state.todoUndo != null
    if (showTodos && state.visible && !state.blocked && !state.loading && !state.checking && !state.recovering) {
        state.draft?.takeIf { it.retained == null }?.let { draft ->
            NoteTodoDialog(TodoSource(draft.id, draft.text.title, draft.text.markdown), { showTodos = false },
                showLocalUndo = false, onUndo = if (canUndoTodo) viewModel::undoTodo else null, onChange = viewModel::changeTodo)
        }
    }
    val close = { focus.clearFocus(); keyboard?.hide(); viewModel.close() }
    BackHandler(onBack = close)
    GNotesTheme {
        Scaffold(Modifier.fillMaxSize().imePadding(), topBar = {
            TopAppBar(title = { Text(if (state.draft == null) "Account drafts" else "Edit account note") },
                navigationIcon = { TextButton(enabled = !state.syncing && !state.checking && !state.recovering, onClick = close) { Text("Back") } },
                actions = { if (state.draft != null) TextButton(enabled = !state.checking && !state.recovering, onClick = close) { Text("Done") } })
        }) { padding ->
            if (!state.visible) return@Scaffold
            if (state.draft == null && !state.blocked) LazyColumn(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
                contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(state.username, style = MaterialTheme.typography.titleMedium)
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.message?.let { Text(it) }
                    if (!state.loading && state.drafts.isEmpty()) Text(if (state.offline) "No eligible offline drafts on this phone." else "No unsynced account drafts on this phone.")
                }
                items(state.drafts, key = { it.id }) { draft ->
                    OutlinedButton(enabled = !state.loading, onClick = { viewModel.selectDraft(draft.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Draft ${draft.id.take(8)}" + if (draft.needsReview) " · Review needed" else "")
                    }
                    OutlinedButton(enabled = !state.loading && !state.offline, onClick = { viewModel.requestSync(draft.id) },
                        modifier = Modifier.testTag("sync-draft-${draft.id}")) { Text("Sync draft") }
                }
            } else Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Account: ${state.username}", style = MaterialTheme.typography.labelLarge)
                if (state.offline) Text("Offline account draft · Website access is unknown. Offline access expires within 24 hours of verification.",
                    modifier = Modifier.testTag("account-editor-offline"), style = MaterialTheme.typography.labelSmall)
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Surface(color = if (state.failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium) {
                Text(when {
                    state.blocked -> "Editing paused · Drafts kept"
                    state.failed && state.preservedRevision == state.revision -> "Recovery buffer saved · Draft save needs retry"
                    state.failed -> "Not saved · Retry needed"
                    state.saving || state.revision != state.savedRevision -> "Saving on this phone…"
                    state.draft?.pending == false -> "No unsynced changes on this phone"
                    else -> "Saved on this phone · Not synced"
                }, modifier = Modifier.testTag("account-editor-save").padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelMedium)
                }
                state.message?.let { Text(it, modifier = Modifier.testTag("account-editor-message")) }
                if (state.checking) Text("Checking current note access…", modifier = Modifier.testTag("account-editor-access"), style = MaterialTheme.typography.labelSmall)
                else if (state.accessUnavailable) Text("Access check unavailable · Changes still save on this phone. Current website access is unknown.",
                    modifier = Modifier.testTag("account-editor-access"), style = MaterialTheme.typography.labelSmall)
                if (canUndoTodo && !showTodos) {
                    Row {
                        Text("To-do completed", Modifier.align(androidx.compose.ui.Alignment.CenterVertically))
                        TextButton(enabled = !state.checking && !state.recovering, onClick = viewModel::undoTodo) { Text("Undo") }
                    }
                }
                if (state.failed) Button(enabled = !state.checking && !state.recovering, onClick = viewModel::save) { Text("Retry saving") }
                if (!state.blocked && !state.loading) state.draft?.let { draft ->
                    draft.retained?.let { retained ->
                        Text("Retained editor buffer", style = MaterialTheme.typography.titleMedium)
                        Text("This preview shows up to 32,000 characters per field; recovery keeps the complete title, Markdown and tags.", style = MaterialTheme.typography.bodySmall)
                        SelectionContainer { Column {
                            Text(retained.text.title.take(32_000), modifier = Modifier.testTag("retained-buffer-title"))
                            Text(retained.text.markdown.take(32_000), modifier = Modifier.testTag("retained-buffer-body"))
                        } }
                        Button(enabled = !state.offline && !state.checking && !state.recovering, onClick = viewModel::requestBufferRecovery,
                            modifier = Modifier.testTag("recover-editor-buffer")) { Text("Recover as separate account draft") }
                    }
                    OutlinedTextField(draft.text.title, viewModel::editTitle, label = { Text("Title") },
                        readOnly = state.checking || state.recovering || draft.retained != null,
                        shape = MaterialTheme.shapes.medium, textStyle = MaterialTheme.typography.headlineSmall,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("account-editor-title"), maxLines = 4,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                    if (draft.text.tags.isNotEmpty()) Text("Tags kept: " + draft.text.tags.joinToString(", ").take(1000), style = MaterialTheme.typography.bodySmall)
                    key(draft.scope.key, draft.id) {
                        MarkdownField(text = draft.text.markdown, onTextChange = viewModel::editMarkdown,
                            readOnly = state.checking || state.recovering || draft.retained != null,
                            modifier = Modifier.fillMaxWidth(), fieldTag = "account-editor-body",
                            onShowTodos = { showTodos = true }, focusChecklist = state.focusChecklist && draft.text.markdown == emptyTodoLine)
                    }
                }
                Text("Draft changes save in this account's encrypted storage on this phone. To upload, finish editing, open Account drafts and choose Sync draft. Use Recovery to save an encrypted account backup.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.recoveryPrompt) AlertDialog(onDismissRequest = viewModel::cancelBufferRecovery,
            title = { Text("Recover a separate account draft?") },
            text = { Text("Keep the complete retained editor text and tags in a new account draft on this phone. The original draft is kept. Nothing uploads until you explicitly sync.") },
            confirmButton = { TextButton(onClick = viewModel::confirmBufferRecovery, modifier = Modifier.testTag("confirm-buffer-recovery")) { Text("Recover draft") } },
            dismissButton = { TextButton(onClick = viewModel::cancelBufferRecovery) { Text("Cancel") } })
        state.syncPromptId?.let { id ->
            AlertDialog(onDismissRequest = viewModel::cancelSyncPrompt,
                title = { Text("Sync this account draft?") },
                text = { Text("Upload saved changes for draft ${id.take(8)} to this account on the website. Any pending request for this draft is settled first. Other drafts stay on this phone. Conflicts or access changes require review.") },
                confirmButton = { TextButton(onClick = viewModel::confirmSync, modifier = Modifier.testTag("confirm-draft-sync")) { Text("Sync this draft") } },
                dismissButton = { TextButton(onClick = viewModel::cancelSyncPrompt) { Text("Cancel") } })
        }
    }
}
