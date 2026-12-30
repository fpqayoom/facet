package dev.facet.keyboard.ime

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.facet.keyboard.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class KeyboardViewModel(
    private val layouts: LayoutRepository, themes: ThemeRepository, snippetStore: SnippetRepository,
    private val clipboard: ClipboardRepository, private val preferences: PrefsRepository,
    private val words: WordRepository,
) : ViewModel() {
    val clips = clipboard.clips.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    val prefs = preferences.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, UserPrefs())
    private val app = MutableStateFlow("")
    val snippets = snippetStore.all.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allLayouts = layouts.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    val appOverride = app.flatMapLatest(layouts::override)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    private val _state = MutableStateFlow(KeyboardState())
    val state = _state.asStateFlow()
    private val _effects = Channel<Effect>(Channel.UNLIMITED)
    val effects = _effects.receiveAsFlow()
    val layout = app.flatMapLatest(layouts::active)
        .stateIn(viewModelScope, SharingStarted.Eagerly, DefaultLayouts.qwerty)
    val theme = themes.active.stateIn(viewModelScope, SharingStarted.Eagerly, KeyboardTheme())
    private var lastShiftAt = 0L

    private val engine = viewModelScope.async(Dispatchers.Default) { WordEngine(words.words()) }
    private val learned = words.learned.stateIn(viewModelScope, SharingStarted.Eagerly, Learned())
    private val before = MutableStateFlow("")
    private val glided = MutableStateFlow(emptyList<String>())

    private val typed = combine(before, _state.map { it.smart }.distinctUntilChanged(), ::Pair)
        .mapLatest { (text, smart) ->
            if (!smart) emptyList() else lastWords(text).let { (word, previous) ->
                val ready = engine.await()
                withContext(Dispatchers.Default) { ready.suggest(word, previous, learned.value) }
            }
        }
    val suggestions = combine(typed, glided) { suggested, alternatives -> alternatives.ifEmpty { suggested } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    init { viewModelScope.launch { clipboard.prune() } }

    fun onText(text: String) {
        // Alternatives stay until the glided word is no longer right before the cursor.
        val first = glided.value.firstOrNull()
        if (first != null && !text.endsWith("$first ")) glided.value = emptyList()
        before.value = text
    }

    /** Null when nothing should change, or while the word list is still loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun correct(word: String): String? =
        if (prefs.value.autocorrect && engine.isCompleted) engine.getCompleted().correct(word, learned.value) else null

    fun learn(word: String, previous: String) {
        if (_state.value.incognito || !_state.value.smart || word.length < 2 || !word.all(::isWordChar)) return
        viewModelScope.launch { words.learn(word.lowercase(), previous.lowercase()) }
    }

    fun pick(word: String) {
        glided.value = emptyList()
        _effects.trySend(Effect.Pick(word))
    }

    fun glide(x: FloatArray, y: FloatArray, centers: Map<Char, Pair<Float, Float>>, keyWidth: Float) {
        val shift = _state.value.shift
        viewModelScope.launch {
            val ready = engine.await()
            var found = withContext(Dispatchers.Default) { ready.glide(x, y, centers, keyWidth, learned.value) }
            if (found.isEmpty()) return@launch
            if (shift != Shift.OFF) found = found.map { it.replaceFirstChar(Char::uppercase) }
            if (shift == Shift.ONCE) _state.update { it.copy(shift = Shift.OFF) }
            glided.value = found.take(3)
            _effects.send(Effect.Glide(found))
        }
    }

    fun startInput(packageName: String, incognito: Boolean, smart: Boolean) {
        glided.value = emptyList()
        before.value = ""
        app.value = packageName
        _state.value = KeyboardState(incognito = incognito, smart = smart)
    }

    /** Verbatim insert: panel content must not be affected by shift. */
    fun insert(text: String) { _effects.trySend(Effect.Commit(text)) }

    fun insertEmoji(emoji: String) {
        insert(emoji)
        if (!_state.value.incognito) update { it.copy(recentEmoji = (listOf(emoji) + (it.recentEmoji - emoji)).take(32)) }
    }

    fun capture(text: String) {
        if (!_state.value.incognito && prefs.value.clipboardEnabled) viewModelScope.launch { clipboard.add(text) }
    }
    fun useEverywhere(layoutId: String) {
        val current = app.value
        viewModelScope.launch {
            layouts.clearOverride(current)
            layouts.select(layoutId)
        }
    }
    fun useForApp(layoutId: String?) {
        val current = app.value.ifEmpty { return }
        viewModelScope.launch {
            if (layoutId == null) layouts.clearOverride(current) else layouts.select(layoutId, current)
        }
    }
    fun togglePin(id: Long) { viewModelScope.launch { clipboard.togglePin(id) } }
    fun deleteClip(id: Long) { viewModelScope.launch { clipboard.delete(id) } }
    fun update(change: (UserPrefs) -> UserPrefs) { viewModelScope.launch { preferences.update(change) } }

    fun onAction(action: KeyAction) {
        val now = SystemClock.uptimeMillis()
        val (next, effects) = reduce(_state.value, action, now, lastShiftAt)
        if (action == KeyAction.Edit(EditCommand.SHIFT)) lastShiftAt = now
        _state.value = next
        effects.forEach { _effects.trySend(it) }
    }
}
