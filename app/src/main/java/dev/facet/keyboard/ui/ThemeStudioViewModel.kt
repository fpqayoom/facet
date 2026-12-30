package dev.facet.keyboard.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.facet.keyboard.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val themeJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

class ThemeStudioViewModel(private val themes: ThemeRepository) : ViewModel() {
    private val _draft = MutableStateFlow(KeyboardTheme())
    val draft = _draft.asStateFlow()
    val saved = themes.saved.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    val message = MutableStateFlow("Changes preview live. Apply to use them.")

    init { viewModelScope.launch { _draft.value = themes.active.first() } }

    fun edit(change: (KeyboardTheme) -> KeyboardTheme) = _draft.update(change)

    fun applyTheme() = run("Applied") { themes.save(draft.value) }

    fun saveCopy() = run("Saved to your themes") {
        themes.addToLibrary(draft.value.copy(id = "user-${System.currentTimeMillis()}"))
    }

    fun delete(id: String) = run("Deleted") { themes.remove(id) }

    fun export(context: Context, uri: Uri) = run("Exported (background photos are not included)") {
        withContext(Dispatchers.IO) {
            val theme = draft.value.let {
                if (it.background is Background.Image) it.copy(background = Background.Solid(0xFF12141B)) else it
            }
            context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter()
                .use { it.write(themeJson.encodeToString(theme)) }
        }
    }

    fun import(context: Context, uri: Uri) = run("Imported. Apply to use it.") {
        _draft.value = withContext(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readLimited(64 * 1024) }
            val theme = themeJson.decodeFromString<KeyboardTheme>(text.decodeToString()).sanitized()
            // Never follow file paths supplied by an imported file.
            if (theme.background is Background.Image) theme.copy(background = Background.Solid(0xFF12141B)) else theme
        }
    }

    fun pickBackground(context: Context, uri: Uri) = run("Photo added") {
        val path = withContext(Dispatchers.IO) {
            val folder = File(context.filesDir, "backgrounds").apply { mkdirs() }
            val file = File(folder, "bg-${System.currentTimeMillis()}")
            context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use(input::copyTo) }
            file.absolutePath
        }
        edit { it.copy(background = Background.Image(path)) }
    }

    private fun java.io.InputStream.readLimited(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = read(buffer)
            if (count < 0) return out.toByteArray()
            require(out.size() + count <= limit) { "File too large" }
            out.write(buffer, 0, count)
        }
    }

    private fun run(success: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            message.value = runCatching { block() }.fold({ success }, { "That didn't work. Check the file and try again." })
        }
    }

    companion object {
        fun factory(themes: ThemeRepository) = viewModelFactory { initializer { ThemeStudioViewModel(themes) } }
    }
}
