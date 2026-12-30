package dev.facet.keyboard.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.facet.keyboard.domain.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SnippetViewModel(
    private val snippetStore: SnippetRepository,
    private val clipboard: ClipboardRepository,
    private val preferences: PrefsRepository,
    private val words: WordRepository,
) : ViewModel() {
    val snippets = snippetStore.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    val prefs = preferences.prefs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), UserPrefs())

    fun save(snippet: Snippet) { viewModelScope.launch { snippetStore.save(snippet) } }
    fun delete(id: String) { viewModelScope.launch { snippetStore.delete(id) } }
    fun eraseHistory() {
        viewModelScope.launch {
            words.forget()
            clipboard.wipe()
            preferences.update { it.copy(recentEmoji = emptyList()) }
        }
    }
    fun clearClipboard() { viewModelScope.launch { clipboard.clear() } }
    fun update(change: (UserPrefs) -> UserPrefs) { viewModelScope.launch { preferences.update(change) } }
    fun setClipboard(on: Boolean) {
        viewModelScope.launch { preferences.update { it.copy(clipboardEnabled = on) } }
    }

    companion object {
        fun factory(snippets: SnippetRepository, clipboard: ClipboardRepository, prefs: PrefsRepository, words: WordRepository) =
            viewModelFactory { initializer { SnippetViewModel(snippets, clipboard, prefs, words) } }
    }
}

@Composable
fun SnippetScreen(viewModel: SnippetViewModel, onBack: () -> Unit) {
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var trigger by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    fun clear() { editing = null; trigger = ""; replacement = "" }

    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            TextButton(onBack) { Text("Back") }
            listOf(
                Triple("Glide typing", prefs.glide) { on: Boolean -> viewModel.update { it.copy(glide = on) } },
                Triple("Autocorrect", prefs.autocorrect) { on: Boolean -> viewModel.update { it.copy(autocorrect = on) } },
            ).forEach { (name, on, set) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f))
                    Switch(on, set)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Save clipboard history", Modifier.weight(1f))
                Switch(prefs.clipboardEnabled, viewModel::setClipboard)
            }
            OutlinedButton(viewModel::clearClipboard) { Text("Clear unpinned history") }
            Spacer(Modifier.height(16.dp))
            Text("Snippets", style = MaterialTheme.typography.titleLarge)
            Text("Type the shortcut, then space or punctuation. {date} and {time} are filled in.")
            OutlinedTextField(trigger, { trigger = it.take(30) }, Modifier.fillMaxWidth(),
                label = { Text("Shortcut") }, singleLine = true,
                isError = trigger.isNotEmpty() && !validTrigger(trigger))
            OutlinedTextField(replacement, { replacement = it.take(2000) }, Modifier.fillMaxWidth(),
                label = { Text("Expands to") })
            Row {
                Button({
                    viewModel.save(Snippet(editing ?: "s-${System.currentTimeMillis()}", trigger, replacement))
                    clear()
                }, enabled = validTrigger(trigger) && replacement.isNotEmpty()) {
                    Text(if (editing == null) "Add snippet" else "Save changes")
                }
                if (editing != null) TextButton(::clear) { Text("Cancel") }
            }
        }
        items(snippets, key = { it.id }) { snippet ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable {
                    editing = snippet.id; trigger = snippet.trigger; replacement = snippet.replacement
                }) {
                    Text(snippet.trigger, style = MaterialTheme.typography.titleMedium)
                    Text(snippet.replacement, maxLines = 1)
                }
                TextButton({ viewModel.delete(snippet.id); if (editing == snippet.id) clear() }) { Text("Delete") }
            }
        }
        item { PrivacySection(viewModel::eraseHistory) }
    }
}
