package dev.rickd.gnotes.online

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.res.painterResource
import dev.rickd.gnotes.R
import dev.rickd.gnotes.sync.*
import dev.rickd.gnotes.ui.GNotesTheme
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineScreen(viewModel: OnlineViewModel, workViewModel: AccountWorkViewModel? = null, editorViewModel: AccountEditorViewModel? = null, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val workState = workViewModel?.state?.collectAsStateWithLifecycle()?.value
    val editorState = editorViewModel?.state?.collectAsStateWithLifecycle()?.value
    val editing = editorState?.open == true
    val recovering = workState?.open == true
    LaunchedEffect(state.session?.accountId, state.session?.epoch, editorViewModel) { editorViewModel?.accountChanged(state.session) }
    DisposableEffect(lifecycle, editorViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) editorViewModel?.setVisible(true)
            if (event == Lifecycle.Event.ON_PAUSE) editorViewModel?.setVisible(false)
        }
        lifecycle.addObserver(observer)
        editorViewModel?.setVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { lifecycle.removeObserver(observer); editorViewModel?.setVisible(false) }
    }
    LaunchedEffect(state.session?.accountId, state.session?.epoch) { workViewModel?.accountChanged(state.session) }
    DisposableEffect(lifecycle, workViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) workViewModel?.setVisible(true)
            if (event == Lifecycle.Event.ON_PAUSE) workViewModel?.setVisible(false)
        }
        lifecycle.addObserver(observer)
        workViewModel?.setVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { lifecycle.removeObserver(observer); workViewModel?.close() }
    }
    DisposableEffect(lifecycle, viewModel, recovering, editing) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.setVisible(!recovering && !editing)
            if (event == Lifecycle.Event.ON_PAUSE) viewModel.setVisible(false)
        }
        lifecycle.addObserver(observer)
        viewModel.setVisible(!recovering && !editing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { lifecycle.removeObserver(observer); viewModel.setVisible(false) }
    }
    if (editing && editorViewModel != null) {
        AccountEditorScreen(editorViewModel)
        return
    }
    if (recovering && workViewModel != null) {
        AccountWorkScreen(workViewModel)
        return
    }
    val back = { if (state.selectedId != null) viewModel.closeNote() else onBack() }
    BackHandler(onBack = back)
    GNotesTheme {
        Scaffold(modifier = Modifier.fillMaxSize().imePadding(), topBar = {
            TopAppBar(title = { Text("GNotes", fontFamily = FontFamily.Serif) }, navigationIcon = {
                TextButton(onClick = back) { Text(if (state.selectedId != null) "Back" else "On device") }
            })
        }, bottomBar = {
            if (state.session != null) Surface(tonalElevation = 3.dp) {
                Row(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 8.dp)) {
                    val enabled = !state.busy && !state.signOutPrompt
                    TextButton(enabled = enabled, onClick = viewModel::refresh, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Refresh") }
                    if (workViewModel != null) TextButton(enabled = enabled && !state.offline, onClick = {
                        state.session?.let(workViewModel::show)
                    }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Recovery") }
                    TextButton(enabled = enabled, onClick = viewModel::logout, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Sign out") }
                }
            }
        }) { padding ->
            Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("gnotes.rickd.dev · " + if (editorViewModel == null) "Read-only preview" else "Account draft preview", style = MaterialTheme.typography.labelMedium)
                if (editorViewModel != null && state.session != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = !state.busy, onClick = { state.session?.let { editorViewModel.show(it, null) } }) { Text("New account draft") }
                    TextButton(enabled = !state.busy, onClick = { state.session?.let(editorViewModel::showDrafts) }) { Text("Account drafts") }
                }
                state.lastCheckedAt?.let { checked ->
                    Text("Last checked ${formatTime(Instant.ofEpochMilli(checked))}" +
                        if (state.updateFailed) " · Update unavailable" else " · Auto-updates while open",
                        style = MaterialTheme.typography.labelSmall)
                }
                if (state.workCheckFailed) Text("Account drafts could not be checked. They are kept on this phone; use Recovery to retry.",
                    style = MaterialTheme.typography.bodySmall)
                else if (state.accountWork.any { it.work.dirty > 0 || it.work.queued > 0 || it.work.retainedBuffers > 0 || it.work.quarantined }) {
                    Text("${state.accountWork.sumOf { it.work.dirty }} unsynced account drafts · ${state.accountWork.sumOf { it.work.retainedBuffers }} retained editor buffers · Recovery available", style = MaterialTheme.typography.labelMedium)
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                when {
                    !state.storageReady -> if (!state.busy) Button(onClick = viewModel::open) { Text("Retry opening") }
                    state.session == null -> {
                        if (state.resumePending) Button(enabled = !state.busy, onClick = viewModel::retrySavedSession) {
                            Text("Retry saved sign-in")
                        }
                        SignInForm(state.busy, viewModel, editorViewModel != null)
                    }
                    state.offline -> {
                        Text("Account: ${state.session?.username.orEmpty()}", style = MaterialTheme.typography.labelLarge)
                        Text("Open Account drafts for eligible saved notes, or create a New account draft. Changes stay on this phone until you reconnect and explicitly sync.")
                    }
                    state.selectedId != null -> {
                        val note = state.notes.firstOrNull { it.id == state.selectedId && it.kind == "note" }
                        if (note != null) SelectionContainer {
                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                if (editorViewModel != null && !note.readOnly && note.state in setOf("active", "archived"))
                                    Button(onClick = { state.session?.let { editorViewModel.show(it, note.id) } }, modifier = Modifier.testTag("edit-account-note")) { Text("Edit account draft") }
                                Text(note.title.orEmpty().ifBlank { "Untitled note" }, style = MaterialTheme.typography.headlineSmall)
                                Text(status(note), style = MaterialTheme.typography.labelLarge)
                                note.createdAt?.let { Text("Created ${formatTime(Instant.parse(it))}", style = MaterialTheme.typography.labelMedium) }
                                if (note.tags.isNotEmpty()) Text(note.tags.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
                                Text(note.markdown.orEmpty(), fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(bottom = 24.dp))
                            }
                        }
                    }
                    else -> {
                        Text("Signed in as ${state.session?.username.orEmpty()}", style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(value = state.query, onValueChange = viewModel::search,
                            label = { Text("Search online notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((value, label) in listOf("all" to "All", "active" to "Active", "archived" to "Archive", "trashed" to "Trash")) {
                                FilterChip(selected = state.filter == value, onClick = { viewModel.filter(value) }, label = { Text(label) })
                            }
                        }
                        val query = state.query.trim()
                        val notes = orderedOnlineNotes(state.notes.filter { note ->
                            (state.filter == "all" || note.state == state.filter) &&
                                (query.isEmpty() || note.title.orEmpty().contains(query, true) ||
                                    note.markdown.orEmpty().contains(query, true) || note.tags.any { it.contains(query, true) })
                        }, state.filter)
                        Text("${notes.size} notes · Newest first" +
                            if (state.filter in setOf("active", "all")) " · Pinned first" else "",
                            style = MaterialTheme.typography.labelSmall)
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(notes, key = OnlineNote::id) { note ->
                                OutlinedCard(onClick = { viewModel.select(note.id) }, enabled = !state.busy,
                                    modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(note.title?.ifBlank { "Untitled note" } ?: "Private note",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(status(note), style = MaterialTheme.typography.labelSmall)
                                        val date = when (state.filter) {
                                            "archived" -> note.archivedAt
                                            "trashed" -> note.deletedAt
                                            else -> note.createdAt
                                        }
                                        date?.let { Text(formatTime(Instant.parse(it)), style = MaterialTheme.typography.labelSmall) }
                                        if (note.kind == "note") Text(note.markdown.orEmpty().take(300), maxLines = 3,
                                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state.signOutPrompt) AlertDialog(onDismissRequest = viewModel::cancelSignOut,
            title = { Text("Keep your account drafts") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (state.workCheckFailed) "Pending drafts could not be checked. Signing out keeps account work encrypted on this phone."
                        else "${state.accountWork.sumOf { it.work.drafts }} account drafts · ${state.accountWork.sumOf { it.work.dirty }} unsynced · ${state.accountWork.sumOf { it.work.retainedBuffers }} retained editor buffers · ${state.retainedRecoveryFiles} retained recovery files. Signing out keeps them encrypted on this phone and pauses uploads.")
                    Text("Save an account recovery backup before changing devices or clearing app data.")
                    if (workViewModel != null) OutlinedButton(onClick = {
                        viewModel.cancelSignOut(); state.session?.let(workViewModel::show)
                    }) { Text("Account recovery") }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::confirmSignOut, modifier = Modifier.testTag("account-signout-confirm")) { Text("Sign out and keep drafts") } },
            dismissButton = { TextButton(onClick = viewModel::cancelSignOut) { Text("Stay signed in") } })
    }
}

private fun formatTime(value: Instant): String = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.US)
    .withZone(ZoneId.systemDefault()).format(value)

private fun status(note: OnlineNote) = buildList {
    add(when (note.state) { "archived" -> "Archived"; "trashed" -> "In trash"; else -> "Active" })
    if (note.kind == "private") add("Private · unlock on website")
    if (note.readOnly) add("Read-only")
    if (note.pinned) add("Pinned")
    if (note.favorited) add("Favorite")
}.joinToString(" · ")

@Composable
private fun SignInForm(busy: Boolean, viewModel: OnlineViewModel, editingAvailable: Boolean) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Read your online notes", style = MaterialTheme.typography.headlineSmall)
        Text(if (editingAvailable) "Your on-device notebook stays separate. Account drafts save on this phone; choose Sync draft in Account drafts to upload saved changes." else "Your on-device notebook stays separate. Online editing and two-way sync are coming later.")
        OutlinedTextField(value = username, onValueChange = { if (it.length <= 128) username = it },
            label = { Text("Username") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("online-username"),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
        OutlinedTextField(value = password, onValueChange = { if (it.length <= 1024) password = it },
            label = { Text("Password") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("online-password"),
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(enabled = !busy, onClick = { passwordVisible = !passwordVisible }) {
                    Icon(painterResource(if (passwordVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                        contentDescription = if (passwordVisible) "Hide password" else "Show password")
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        OutlinedTextField(value = code, onValueChange = { if (it.length <= 128) code = it },
            label = { Text("Authenticator or recovery code") }, supportingText = { Text("Leave blank if two-step verification is off.") },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("online-code"),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        Button(modifier = Modifier.testTag("online-submit"), enabled = !busy && username.isNotBlank() && password.isNotEmpty(), onClick = {
            val secret = password.toCharArray()
            val factor = code.toCharArray()
            password = ""; code = ""; passwordVisible = false
            focus.clearFocus(); keyboard?.hide()
            viewModel.login(username, secret, factor)
        }) { Text("Sign in") }
        Text("Sign-in is remembered securely until it expires or you sign out. Passwords and codes are not saved.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 24.dp))
    }
}
