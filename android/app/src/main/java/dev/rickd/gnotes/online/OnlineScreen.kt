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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.res.painterResource
import dev.rickd.gnotes.R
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
fun OnlineScreen(viewModel: OnlineViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.setVisible(true)
            if (event == Lifecycle.Event.ON_PAUSE) viewModel.setVisible(false)
        }
        lifecycle.addObserver(observer)
        viewModel.setVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { lifecycle.removeObserver(observer); viewModel.setVisible(false) }
    }
    val back = { if (state.selectedId != null) viewModel.closeNote() else onBack() }
    BackHandler(onBack = back)
    MaterialTheme(colorScheme = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Scaffold(modifier = Modifier.fillMaxSize().imePadding(), topBar = {
            TopAppBar(title = { Text("Online notes") }, navigationIcon = {
                TextButton(onClick = back) { Text("Back") }
            }, actions = {
                if (state.session != null) {
                    TextButton(enabled = !state.busy, onClick = viewModel::refresh) { Text("Refresh") }
                    TextButton(enabled = !state.busy, onClick = viewModel::logout) { Text("Sign out") }
                }
            })
        }) { padding ->
            Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("gnotes.rickd.dev · Read-only preview", style = MaterialTheme.typography.labelMedium)
                state.lastCheckedAt?.let { checked ->
                    Text("Last checked ${formatTime(Instant.ofEpochMilli(checked))}" +
                        if (state.updateFailed) " · Update unavailable" else " · Auto-updates while open",
                        style = MaterialTheme.typography.labelSmall)
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                when {
                    !state.storageReady -> if (!state.busy) Button(onClick = viewModel::open) { Text("Retry opening") }
                    state.session == null -> {
                        if (state.resumePending) Button(enabled = !state.busy, onClick = viewModel::retrySavedSession) {
                            Text("Retry saved sign-in")
                        }
                        SignInForm(state.busy, viewModel)
                    }
                    state.selectedId != null -> {
                        val note = state.notes.firstOrNull { it.id == state.selectedId && it.kind == "note" }
                        if (note != null) SelectionContainer {
                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                                            style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
private fun SignInForm(busy: Boolean, viewModel: OnlineViewModel) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Read your online notes", style = MaterialTheme.typography.headlineSmall)
        Text("Your on-device notebook stays separate. Online editing and two-way sync are coming later.")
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
            viewModel.login(username, secret, factor)
        }) { Text("Sign in") }
        Text("Sign-in is remembered securely until it expires or you sign out. Passwords and codes are not saved.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 24.dp))
    }
}
