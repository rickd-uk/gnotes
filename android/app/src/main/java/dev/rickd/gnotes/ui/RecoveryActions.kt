package dev.rickd.gnotes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.rickd.gnotes.data.AndroidRecoveryDocument
import java.time.LocalDate

@Composable
fun RecoveryActions(state: NotebookState, viewModel: NotebookViewModel) {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.requestRecovery(RecoveryAction.BACKUP, AndroidRecoveryDocument(resolver, uri))
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.requestRecovery(RecoveryAction.RESTORE, AndroidRecoveryDocument(resolver, uri))
    }
    val enabled = !state.opening && !state.openFailed && !state.recoveryBusy && state.recoveryRequest == null
    var menuOpen by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        IconButton(enabled = enabled, onClick = { menuOpen = true }) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.material3.Icon(
                    painter = androidx.compose.ui.res.painterResource(dev.rickd.gnotes.R.drawable.ic_recovery),
                    contentDescription = "Backup and restore")
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text("Backup") }, onClick = {
                menuOpen = false; create.launch("gnotes-local-${LocalDate.now()}.gnotes-android")
            })
            DropdownMenuItem(text = { Text("Restore") }, onClick = {
                menuOpen = false; open.launch(arrayOf("*/*"))
            })
        }
    }
    val request = state.recoveryRequest
    if (request != null) key(request) {
        // Deliberately not rememberSaveable: never serialize passphrases to activity state.
        var passphrase by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        val exporting = request.action == RecoveryAction.BACKUP
        AlertDialog(
            onDismissRequest = viewModel::cancelRecovery,
            title = { Text(if (exporting) "Encrypt your backup" else "Restore recovered copies") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (exporting) "Choose a strong passphrase of at least 12 characters. " +
                        "You will need this passphrase on another device. GNotes cannot recover it."
                    else "Enter this backup's passphrase. Every restore adds new copies; existing notes are kept.")
                    OutlinedTextField(value = passphrase, onValueChange = { if (it.length <= 1024) passphrase = it },
                        label = { Text("Backup passphrase") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                    if (exporting) OutlinedTextField(value = confirmation,
                        onValueChange = { if (it.length <= 1024) confirmation = it },
                        label = { Text("Confirm passphrase") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
                }
            },
            confirmButton = {
                TextButton(enabled = if (exporting) passphrase.length >= 12 && passphrase == confirmation else passphrase.isNotEmpty(),
                    onClick = {
                        val secret = passphrase.toCharArray()
                        passphrase = ""; confirmation = ""
                        viewModel.runRecovery(secret)
                    }) { Text(if (exporting) "Save encrypted backup" else "Restore copies") }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelRecovery) { Text("Cancel") } },
        )
    }
}
