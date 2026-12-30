package dev.facet.keyboard.domain

import kotlinx.coroutines.flow.Flow

interface LayoutRepository {
    /** Active layout for an app, falling back to the global choice (per-app memory). */
    fun active(packageName: String): Flow<KeyboardLayout>
    suspend fun save(layout: KeyboardLayout)
    /** Built-in first, then the user's own. */
    val all: Flow<List<KeyboardLayout>>
    suspend fun delete(layoutId: String)
    /** The layout id pinned to an app, or null when it follows the global choice. */
    fun override(packageName: String): Flow<String?>
    suspend fun clearOverride(packageName: String)
    suspend fun select(layoutId: String, packageName: String? = null)
}
interface ThemeRepository {
    val active: Flow<KeyboardTheme>
    suspend fun save(theme: KeyboardTheme)
    val saved: Flow<List<KeyboardTheme>>
    suspend fun addToLibrary(theme: KeyboardTheme)
    suspend fun remove(id: String)
}

// Feature ports; implementations arrive in later phases.
@kotlinx.serialization.Serializable
data class Clip(val id: Long, val text: String, val pinned: Boolean, val createdAt: Long)
interface ClipboardRepository {
    val clips: Flow<List<Clip>>
    suspend fun add(text: String)
    suspend fun togglePin(id: Long)
    suspend fun delete(id: Long)
    /** Removes everything that is not pinned. */
    suspend fun clear()
    /** Removes expired items from disk. */
    suspend fun prune()
    /** Removes everything, pinned items included. */
    suspend fun wipe()
}
