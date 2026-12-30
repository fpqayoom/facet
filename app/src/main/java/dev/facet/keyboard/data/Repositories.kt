package dev.facet.keyboard.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.facet.keyboard.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.store by preferencesDataStore("facet")
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private inline fun <reified T> String?.decodeOr(fallback: T): T =
    this?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() } ?: fallback

class DataStoreLayoutRepository(private val context: Context) : LayoutRepository {
    private val layouts = stringPreferencesKey("layouts")
    private val selected = stringPreferencesKey("layout_selected")
    private fun appKey(pkg: String) = stringPreferencesKey("layout_app_$pkg")

    override fun active(packageName: String) = context.store.data.map { prefs ->
        val all = listOf(DefaultLayouts.qwerty) + prefs[layouts].decodeOr(emptyList<KeyboardLayout>())
        // A deleted per-app layout falls back to the global choice, then the built-in.
        all.lastOrNull { it.id == prefs[appKey(packageName)] }
            ?: all.lastOrNull { it.id == prefs[selected] } ?: all.first()
    }.distinctUntilChanged()

    override val all = context.store.data
        .map { listOf(DefaultLayouts.qwerty) + it[layouts].decodeOr(emptyList<KeyboardLayout>()) }
        .distinctUntilChanged()

    override suspend fun delete(layoutId: String) {
        context.store.edit { prefs ->
            val kept = prefs[layouts].decodeOr(emptyList<KeyboardLayout>()).filterNot { it.id == layoutId }
            prefs[layouts] = json.encodeToString(kept)
        }
    }

    override suspend fun save(layout: KeyboardLayout) {
        context.store.edit { prefs ->
            val others = prefs[layouts].decodeOr(emptyList<KeyboardLayout>()).filterNot { it.id == layout.id }
            prefs[layouts] = json.encodeToString(others + layout)
        }
    }

    override fun override(packageName: String) =
        context.store.data.map { it[appKey(packageName)] }.distinctUntilChanged()

    override suspend fun clearOverride(packageName: String) {
        context.store.edit { it.remove(appKey(packageName)) }
    }

    override suspend fun select(layoutId: String, packageName: String?) {
        context.store.edit { it[packageName?.let(::appKey) ?: selected] = layoutId }
    }
}

class DataStoreThemeRepository(private val context: Context) : ThemeRepository {
    private val theme = stringPreferencesKey("theme")
    override val active = context.store.data.map { it[theme].decodeOr(KeyboardTheme()) }.distinctUntilChanged()
    override suspend fun save(theme: KeyboardTheme) {
        context.store.edit { it[this.theme] = json.encodeToString(theme) }
    }

    private val library = stringPreferencesKey("themes")
    override val saved = context.store.data.map { it[library].decodeOr(emptyList<KeyboardTheme>()) }

    override suspend fun addToLibrary(theme: KeyboardTheme) = change { list ->
        list.filterNot { it.id == theme.id } + theme
    }
    override suspend fun remove(id: String) = change { list -> list.filterNot { it.id == id } }

    private suspend fun change(edit: (List<KeyboardTheme>) -> List<KeyboardTheme>) {
        context.store.edit { it[library] = json.encodeToString(edit(it[library].decodeOr(emptyList()))) }
    }
}

private const val CLIP_TTL_MS = 60 * 60 * 1000L

class DataStoreClipboardRepository(private val context: Context) : ClipboardRepository {
    private val history = stringPreferencesKey("clips")

    // Values starting with "[" were written before encryption and are re-sealed on the next write.
    private fun live(raw: String?): List<Clip> = raw
        ?.let { if (it.startsWith("[")) it else runCatching { Vault.open(it) }.getOrNull() }
        .decodeOr(emptyList<Clip>())
        .filter { it.pinned || System.currentTimeMillis() - it.createdAt < CLIP_TTL_MS }

    override val clips = context.store.data
        .map { prefs -> live(prefs[history]).sortedByDescending { it.pinned } }
        .flowOn(Dispatchers.Default) // Keystore work stays off the UI thread.

    private suspend fun change(edit: (List<Clip>) -> List<Clip>) {
        context.store.edit { it[history] = Vault.seal(json.encodeToString(edit(live(it[history])))) }
    }

    override suspend fun add(text: String) = change { old ->
        val existing = old.firstOrNull { it.text == text }
        val now = System.currentTimeMillis()
        val fresh = Clip(now, text, existing?.pinned == true, now)
        val (pinned, loose) = (listOf(fresh) + old.filterNot { it.text == text }).partition { it.pinned }
        pinned + loose.take(20)
    }
    override suspend fun togglePin(id: Long) = change { list ->
        list.map { if (it.id == id) it.copy(pinned = !it.pinned, createdAt = System.currentTimeMillis()) else it }
    }
    override suspend fun delete(id: Long) = change { list -> list.filterNot { it.id == id } }
    override suspend fun prune() = change { it }
    override suspend fun wipe() = change { emptyList() }
    override suspend fun clear() = change { list -> list.filter { it.pinned } }
}

class DataStorePrefsRepository(private val context: Context) : PrefsRepository {
    private val hand = stringPreferencesKey("one_handed")
    private val split = stringPreferencesKey("split")
    private val recent = stringPreferencesKey("recent_emoji")
    private val clipboard = stringPreferencesKey("clipboard_enabled")
    private val glide = stringPreferencesKey("glide")
    private val autocorrect = stringPreferencesKey("autocorrect")

    private fun read(p: Preferences) = UserPrefs(
        OneHanded.entries.firstOrNull { it.name == p[hand] } ?: OneHanded.OFF,
        p[split] == "true",
        p[clipboard] != "false",
        p[glide] != "false",
        p[autocorrect] != "false",
        p[recent].decodeOr(emptyList<String>()),
    )

    override val prefs = context.store.data.map(::read).distinctUntilChanged()

    override suspend fun update(change: (UserPrefs) -> UserPrefs) {
        context.store.edit {
            val next = change(read(it))
            it[hand] = next.oneHanded.name
            it[split] = next.split.toString()
            it[clipboard] = next.clipboardEnabled.toString()
            it[glide] = next.glide.toString()
            it[autocorrect] = next.autocorrect.toString()
            it[recent] = json.encodeToString(next.recentEmoji)
        }
    }
}

class DataStoreSnippetRepository(private val context: Context) : SnippetRepository {
    private val key = stringPreferencesKey("snippets")
    override val all = context.store.data.map { it[key].decodeOr(emptyList<Snippet>()) }.distinctUntilChanged()

    override suspend fun save(snippet: Snippet) = change { list ->
        list.filterNot { it.id == snippet.id || it.trigger.equals(snippet.trigger, true) } + snippet
    }
    override suspend fun delete(id: String) = change { list -> list.filterNot { it.id == id } }

    private suspend fun change(edit: (List<Snippet>) -> List<Snippet>) {
        context.store.edit { it[key] = json.encodeToString(edit(it[key].decodeOr(emptyList()))) }
    }
}

/** A separate file, so learning a word never rewrites settings or clipboard data. */
private val Context.wordStore by preferencesDataStore("facet_words")

class DataStoreWordRepository(private val context: Context) : WordRepository {
    private val counts = stringPreferencesKey("counts")
    private val next = stringPreferencesKey("next")

    override val learned = context.wordStore.data.map {
        Learned(it[counts].decodeOr(emptyMap()), it[next].decodeOr(emptyMap()))
    }

    override suspend fun words(): List<String> =
        context.assets.open("glide_words.txt").bufferedReader().useLines { it.toList() }

    override suspend fun forget() {
        context.wordStore.edit { it.clear() }
    }

    override suspend fun learn(word: String, previous: String) {
        context.wordStore.edit { prefs ->
            val seen = prefs[counts].decodeOr(emptyMap<String, Int>()).toMutableMap()
            seen[word] = ((seen[word] ?: 0) + 1).coerceAtMost(500)
            prefs[counts] = json.encodeToString(seen.entries.sortedByDescending { it.value }
                .take(2000).associate { it.key to it.value })
            if (previous.isNotEmpty()) {
                val pairs = prefs[next].decodeOr(emptyMap<String, Map<String, Int>>()).toMutableMap()
                val after = pairs.remove(previous).orEmpty().toMutableMap()
                after[word] = (after[word] ?: 0) + 1
                pairs[previous] = after.entries.sortedByDescending { it.value }.take(8).associate { it.key to it.value }
                prefs[next] = json.encodeToString(pairs.entries.toList().takeLast(1500).associate { it.key to it.value })
            }
        }
    }
}
