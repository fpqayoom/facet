package dev.facet.keyboard.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun PrivacySection(onErase: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
        Text("Privacy", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text("Facet has no internet permission. What you type stays on this device.")
        Text("Clipboard history is encrypted. Learned words, snippets, recent emoji, themes and layouts are " +
            "kept unencrypted in the app's private storage and are not backed up.")
        Text("Nothing is learned or saved to history from password or private fields.")
        OutlinedButton({ confirm = true }) { Text("Erase typing history") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Erase typing history?") },
        text = { Text("Removes learned words, all clipboard items including pinned ones, and recent emoji.") },
        confirmButton = { TextButton({ confirm = false; onErase() }) { Text("Erase") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
    )
}
