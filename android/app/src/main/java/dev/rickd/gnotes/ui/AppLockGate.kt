package dev.rickd.gnotes.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.rickd.gnotes.security.AppLock

@Composable
fun AppLockGate(lock: AppLock, onUnlock: () -> Unit, onSettings: () -> Unit, content: @Composable () -> Unit) {
    val state by lock.state.collectAsState()
    val holder = rememberSaveableStateHolder()
    if (state.allowed) holder.SaveableStateProvider("notes") { content() }
    else GNotesTheme {
        Surface(Modifier.fillMaxSize().testTag("app-locked")) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("GNotes locked", style = MaterialTheme.typography.headlineMedium)
                Text("Unlock with your phone's fingerprint, face recognition or screen-lock credential. Your notes stay encrypted on this phone.")
                state.message?.let { Text(it) }
                Button(enabled = state.foreground && !state.authenticating, onClick = onUnlock) { Text("Unlock GNotes") }
                TextButton(enabled = state.foreground && !state.authenticating, onClick = onSettings) { Text("Phone security settings") }
            }
        }
    }
}
