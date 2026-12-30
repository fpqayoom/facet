package dev.facet.keyboard.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable data class Snippet(val id: String, val trigger: String, val replacement: String)

interface SnippetRepository {
    val all: Flow<List<Snippet>>
    suspend fun save(snippet: Snippet)
    suspend fun delete(id: String)
}

const val SNIPPET_BOUNDARIES = " .,!?"

fun validTrigger(trigger: String) =
    trigger.length in 2..30 && trigger.none { it.isWhitespace() || it in SNIPPET_BOUNDARIES }

/** Matches the whole word before the cursor, so "omw" does not fire inside a longer word. */
fun findSnippet(before: String, snippets: List<Snippet>): Pair<String, Snippet>? {
    val word = before.takeLastWhile { !it.isWhitespace() }
    return snippets.firstOrNull { it.trigger.equals(word, ignoreCase = true) }?.let { word to it }
}

fun fillTemplate(template: String, date: String, time: String) =
    template.replace("{date}", date).replace("{time}", time)
