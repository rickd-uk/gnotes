package dev.rickd.gnotes.sync

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.VisualTransformation
import dev.rickd.gnotes.R
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.rickd.gnotes.data.AndroidRecoveryDocument
import dev.rickd.gnotes.ui.GNotesTheme
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountWorkScreen(viewModel: AccountWorkViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.applicationContext.contentResolver
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        viewModel.selectedDocument(uri?.let { AndroidRecoveryDocument(resolver, it) })
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.selectedDocument(uri?.let { AndroidRecoveryDocument(resolver, it) })
    }
    val back = {
        when {
            !state.reviewNoteId.isNullOrEmpty() -> viewModel.selectRecoveryNote("")
            state.review != null -> viewModel.closeReview()
            else -> viewModel.close()
        }
    }
    BackHandler(onBack = back)
    GNotesTheme {
        Scaffold(Modifier.fillMaxSize().imePadding(), topBar = {
            TopAppBar(title = { Text("Account recovery") }, navigationIcon = {
                TextButton(onClick = back) { Text("Back") }
            })
        }) { padding ->
            val enabled = !state.busy && state.request == null && state.picker == null
            if (state.review != null) RecoveryReviewContent(state, viewModel, Modifier.padding(padding).consumeWindowInsets(padding))
            else LazyColumn(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
                contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Text(state.username, style = MaterialTheme.typography.titleLarge)
                    Text("Account drafts stay on this phone when you sign out. The local notebook has its own Backup and Restore.",
                        modifier = Modifier.padding(top = 8.dp))
                }
                if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.message?.let { message -> item { Text(message, modifier = Modifier.testTag("account-recovery-message")) } }
                item {
                    OutlinedButton(enabled = enabled, onClick = viewModel::reload, modifier = Modifier.fillMaxWidth()) { Text("Check account drafts") }
                }
                if (state.partitions.none { it.work.drafts > 0 } && !state.busy && state.message == null) item {
                    Text("No account drafts on this phone. Online editing is still being prepared.")
                }
                if (state.stages.isNotEmpty()) item {
                    Text("Retained recovery files", style = MaterialTheme.typography.titleMedium)
                    Text("Encrypted copies kept on this phone. Their passphrase is required for review.")
                }
                items(state.stages, key = { "retained-${it.id}" }) { stage ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${stage.drafts} drafts · ${stage.pending} pending operations", style = MaterialTheme.typography.titleMedium)
                            Text("Retained ${java.time.Instant.ofEpochMilli(stage.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}")
                            Button(enabled = enabled, onClick = { viewModel.requestReview(stage.id) }, modifier = Modifier.fillMaxWidth()) { Text("Review retained drafts") }
                        }
                    }
                }
                items(state.partitions.filter { it.work.drafts > 0 }, key = { it.scope.key }) { partition ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (partition.work.quarantined) "Earlier server dataset · Review needed" else "Account drafts",
                                style = MaterialTheme.typography.titleMedium)
                            Text("${partition.work.drafts} drafts · ${partition.work.dirty} unsynced · ${partition.work.queued} queued")
                            if (partition.work.paused > 0) Text("${partition.work.paused} need attention · ${partition.work.restricted} restricted")
                            Text("Dataset ${partition.scope.epoch.take(8)}", style = MaterialTheme.typography.labelSmall)
                            Button(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
                                if (viewModel.beginPicker(AccountRecoveryAction.EXPORT, partition.scope))
                                    create.launch("gnotes-account-${LocalDate.now()}.gnotes-account")
                            }) { Text("Save encrypted account backup") }
                        }
                    }
                }
                item {
                    HorizontalDivider()
                    Text("Retain a recovery file", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
                    Text("Keep an encrypted file on this phone for later review and explicit local recovery copies. Your original drafts and server notes stay in place.",
                        modifier = Modifier.padding(vertical = 8.dp))
                    OutlinedButton(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
                        if (viewModel.beginPicker(AccountRecoveryAction.STAGE)) open.launch(arrayOf("*/*"))
                    }) { Text("Choose file to retain") }
                }
                item {
                    HorizontalDivider()
                    Text("Verify a recovery file", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
                    Text("Check its passphrase, account and current note access. Verification does not import notes or resume uploads.",
                        modifier = Modifier.padding(vertical = 8.dp))
                    OutlinedButton(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
                        if (viewModel.beginPicker(AccountRecoveryAction.VERIFY)) open.launch(arrayOf("*/*"))
                    }) { Text("Choose recovery file") }
                }
                state.verified?.let { verified -> item {
                    OutlinedCard(Modifier.fillMaxWidth().testTag("account-archive-summary")) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Verified recovery file", style = MaterialTheme.typography.titleMedium)
                            Text("${verified.drafts} drafts · ${verified.pending} pending operations · ${verified.needsReview} need review")
                            if (verified.olderDataset) Text("This file belongs to an earlier server dataset. Keep it for explicit recovery.")
                            Text("Your existing notes and upload queue have been kept.")
                        }
                    }
                } }
                item { Text("Keep the encrypted file off this phone and its passphrase separately. Private or unavailable notes may require recovery access before export.",
                    style = MaterialTheme.typography.bodySmall) }
            }
        }
        state.request?.let { request -> key(request) {
            var passphrase by remember { mutableStateOf("") }
            var confirmation by remember { mutableStateOf("") }
            var accountPassword by remember { mutableStateOf("") }
            var factor by remember { mutableStateOf("") }
            var privacy by remember { mutableStateOf("") }
            var revealPassword by remember { mutableStateOf(false) }
            val needsProof = request.proofCheck != null
            val exporting = request.action == AccountRecoveryAction.EXPORT
            val title = when (request.action) {
                AccountRecoveryAction.EXPORT -> "Protect account drafts"
                AccountRecoveryAction.VERIFY -> "Verify recovery file"
                AccountRecoveryAction.STAGE -> "Retain recovery file"
                AccountRecoveryAction.REVIEW -> "Review retained drafts"
                AccountRecoveryAction.COPY -> "Save local recovery copy"
            }
            val confirm = when (request.action) {
                AccountRecoveryAction.EXPORT -> "Save backup"
                AccountRecoveryAction.VERIFY -> "Verify file"
                AccountRecoveryAction.STAGE -> "Retain file"
                AccountRecoveryAction.REVIEW -> "Review drafts"
                AccountRecoveryAction.COPY -> "Save local copy"
            }
            AlertDialog(onDismissRequest = viewModel::cancelRequest,
                title = { Text(title) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(when (request.action) {
                            AccountRecoveryAction.EXPORT -> "Choose a passphrase of at least 12 characters. GNotes cannot recover it. This backup contains committed drafts at the time of export."
                            AccountRecoveryAction.COPY -> "Save this draft's title and Markdown in the local notebook. It stays separate from your account and will not upload. Account tags remain in the recovery file. Enter its passphrase to recheck access and confirm. A previous copy and any later edits to it are kept."
                            else -> "Enter the file's passphrase. You must be signed in to its original account with current access to its notes. The file's pending operations will not be replayed."
                        })
                        if (needsProof) state.message?.let { Text(it, modifier = Modifier.testTag("account-proof-message")) }
                        if (needsProof) Text("Private or deleted drafts need fresh verification for ${state.username}. This will not unlock or restore server notes. Use a fresh authenticator code or unused recovery code; an interrupted response may already have consumed it.")
                        OutlinedTextField(value = passphrase, onValueChange = { if (it.length <= 1024) passphrase = it },
                            label = { Text("Backup passphrase") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("account-passphrase"),
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                        if (exporting) OutlinedTextField(value = confirmation, onValueChange = { if (it.length <= 1024) confirmation = it },
                            label = { Text("Confirm passphrase") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("account-passphrase-confirm"),
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                        if (needsProof) {
                            OutlinedTextField(value = accountPassword, onValueChange = { if (it.length <= 1024) accountPassword = it },
                                label = { Text("Account password") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("account-proof-password"),
                                visualTransformation = if (revealPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = { IconButton(onClick = { revealPassword = !revealPassword }) {
                                    Icon(painterResource(if (revealPassword) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                                        contentDescription = if (revealPassword) "Hide account password" else "Show account password")
                                } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                            OutlinedTextField(value = factor, onValueChange = { if (it.length <= 128) factor = it },
                                label = { Text("Authenticator or recovery code") }, supportingText = { Text("Leave blank if two-step verification is off.") },
                                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("account-proof-mfa"),
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                            OutlinedTextField(value = privacy, onValueChange = { value -> if (value.length <= 12 && value.all { it in '0'..'9' }) privacy = value },
                                label = { Text("Privacy code") }, supportingText = { Text("Required when configured on your account.") },
                                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("account-proof-privacy"),
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false))
                        }
                    }
                }, confirmButton = {
                    TextButton(modifier = Modifier.testTag("account-recovery-confirm"),
                        enabled = (if (exporting) passphrase.length >= 12 && passphrase == confirmation else passphrase.isNotEmpty()) &&
                            (!needsProof || accountPassword.isNotEmpty()), onClick = {
                        val secret = passphrase.toCharArray()
                        val proof = if (needsProof) LocalRecoveryProof(accountPassword.toCharArray(), factor.toCharArray(), privacy.toCharArray()) else null
                        passphrase = ""; confirmation = ""; accountPassword = ""; factor = ""; privacy = ""; revealPassword = false
                        viewModel.runRecovery(secret, proof)
                    }) { Text(if (needsProof) "Verify and continue" else confirm) }
                }, dismissButton = { TextButton(onClick = viewModel::cancelRequest) { Text("Cancel") } })
        } }
    }
}

@Composable
private fun RecoveryReviewContent(state: AccountWorkState, viewModel: AccountWorkViewModel, modifier: Modifier) {
    val review = state.review ?: return
    val selected = review.bundle.drafts.firstOrNull { it.noteId == state.reviewNoteId }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Review recovery drafts", style = MaterialTheme.typography.headlineSmall)
            Text("These are drafts from your retained file. Saving a local copy keeps the file and original account work intact.", modifier = Modifier.padding(top = 8.dp))
            OutlinedButton(onClick = viewModel::closeReview, modifier = Modifier.fillMaxWidth()) { Text("Keep retained file") }
        }
        if (selected == null) items(review.bundle.drafts, key = { it.noteId }) { draft ->
            OutlinedCard(onClick = { viewModel.selectRecoveryNote(draft.noteId) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(draft.text.title.ifBlank { "Untitled note" }, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(if (draft.dirty) "Contains unsynced edits" else "Previously acknowledged draft", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        else {
            item {
                OutlinedButton(onClick = { viewModel.selectRecoveryNote("") }) { Text("All recovered drafts") }
                Text(selected.text.title.ifBlank { "Untitled note" }, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(vertical = 12.dp))
                if (selected.text.tags.isNotEmpty()) Text("${selected.text.tags.size} account tags retained in the file", style = MaterialTheme.typography.labelMedium)
            }
            item {
                SelectionContainer { Text(selected.text.markdown.take(8000)) }
                if (selected.text.markdown.length > 8000) Text("Preview shortened. The complete Markdown will be copied.", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Button(onClick = viewModel::requestCopy, enabled = !state.busy && state.request == null,
                    modifier = Modifier.fillMaxWidth()) { Text("Save a local recovery copy") }
            }
        }
    }
}
