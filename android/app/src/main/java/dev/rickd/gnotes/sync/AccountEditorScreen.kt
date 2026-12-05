package dev.rickd.gnotes.sync

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import dev.rickd.gnotes.ui.GNotesTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditorScreen(viewModel: AccountEditorViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val close = { focus.clearFocus(); keyboard?.hide(); viewModel.close() }
    BackHandler(onBack = close)
    GNotesTheme {
        Scaffold(Modifier.fillMaxSize().imePadding(), topBar = {
            TopAppBar(title = { Text(if (state.draft == null) "Account drafts" else "Edit account note") },
                navigationIcon = { TextButton(onClick = close) { Text("Back") } },
                actions = { if (state.draft != null) TextButton(onClick = close) { Text("Done") } })
        }) { padding ->
            if (!state.visible) return@Scaffold
            if (state.draft == null && !state.blocked) LazyColumn(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
                contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(state.username, style = MaterialTheme.typography.titleMedium)
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.message?.let { Text(it) }
                    if (!state.loading && state.drafts.isEmpty()) Text("No unsynced account drafts on this phone.")
                }
                items(state.drafts, key = { it.id }) { draft ->
                    OutlinedButton(enabled = !state.loading, onClick = { viewModel.selectDraft(draft.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Draft ${draft.id.take(8)}" + if (draft.needsReview) " · Review needed" else "")
                    }
                }
            } else Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Account: ${state.username}", style = MaterialTheme.typography.labelLarge)
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(when {
                    state.blocked -> "Editing paused · Drafts kept"
                    state.failed -> "Not saved · Retry needed"
                    state.saving || state.revision != state.savedRevision -> "Saving on this phone…"
                    state.draft?.pending == false -> "No unsynced changes on this phone"
                    else -> "Saved on this phone · Not synced"
                }, modifier = Modifier.testTag("account-editor-save"), style = MaterialTheme.typography.labelLarge)
                state.message?.let { Text(it, modifier = Modifier.testTag("account-editor-message")) }
                if (state.failed) Button(onClick = viewModel::save) { Text("Retry saving") }
                if (!state.blocked && !state.loading) state.draft?.let { draft ->
                    OutlinedTextField(draft.text.title, viewModel::editTitle, label = { Text("Title") },
                        modifier = Modifier.fillMaxWidth().testTag("account-editor-title"), maxLines = 4,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                    if (draft.text.tags.isNotEmpty()) Text("Tags kept: " + draft.text.tags.joinToString(", ").take(1000), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(draft.text.markdown, viewModel::editMarkdown, label = { Text("Note · Markdown") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp).testTag("account-editor-body"),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                }
                Text("Draft changes stay in this account's encrypted storage on this phone. Uploads are not enabled in this preview. Use Recovery to save an encrypted account backup.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
