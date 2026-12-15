package dev.rickd.gnotes.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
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
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    GNotesBrand("YOUR THOUGHTS, SAFELY KEPT")
                    Spacer(Modifier.height(12.dp))
                    Text("A private place\nfor your thoughts.", style = MaterialTheme.typography.displaySmall)
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            NoteBadge("GNotes locked")
                            Text("Unlock with your phone's fingerprint, face recognition or screen-lock credential. Your notes stay encrypted on this phone.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(enabled = state.foreground && !state.authenticating, onClick = onUnlock,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        NoteSymbol(NoteGlyph.SHIELD); Spacer(Modifier.width(10.dp)); Text("Unlock GNotes")
                    }
                    TextButton(enabled = state.foreground && !state.authenticating, onClick = onSettings,
                        modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Phone security settings") }
                }
            }
        }
    }
}
