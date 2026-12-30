package dev.facet.keyboard.domain

import kotlinx.coroutines.flow.Flow

enum class OneHanded { OFF, LEFT, RIGHT }
data class UserPrefs(
    val oneHanded: OneHanded = OneHanded.OFF,
    val split: Boolean = false,
    val clipboardEnabled: Boolean = true,
    val glide: Boolean = true,
    val autocorrect: Boolean = true,
    val recentEmoji: List<String> = emptyList(),
)
interface PrefsRepository {
    val prefs: Flow<UserPrefs>
    suspend fun update(change: (UserPrefs) -> UserPrefs)
}

/** Halves a row by width. A key across the middle (usually space) appears on both sides. */
fun splitRow(keys: List<Key>): Pair<List<Key>, List<Key>> {
    val middle = keys.map { it.width }.sum() / 2
    val left = mutableListOf<Key>()
    val right = mutableListOf<Key>()
    var start = 0f
    for (key in keys) {
        val end = start + key.width
        when {
            end <= middle + 0.01f -> left += key
            start >= middle - 0.01f -> right += key
            key.id == "space" -> {
                left += key.copy(width = middle - start)
                right += key.copy(width = end - middle)
            }
            (start + end) / 2 <= middle -> left += key
            else -> right += key
        }
        start = end
    }
    return left to right
}
