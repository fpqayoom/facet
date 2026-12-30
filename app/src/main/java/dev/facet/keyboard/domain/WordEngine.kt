package dev.facet.keyboard.domain

import kotlinx.coroutines.flow.Flow
import kotlin.math.abs
import kotlin.math.ln

data class Learned(val counts: Map<String, Int> = emptyMap(), val next: Map<String, Map<String, Int>> = emptyMap())

interface WordRepository {
    val learned: Flow<Learned>
    /** Most frequent first. */
    suspend fun words(): List<String>
    suspend fun learn(word: String, previous: String)
    suspend fun forget()
}

/** Offline completion, correction and glide decoding. Pure and thread-safe. */
class WordEngine(words: List<String>) {
    private val rank = HashMap<String, Int>(words.size * 2).apply { words.forEachIndexed { i, w -> put(w, i) } }
    private val sorted = words.sorted()
    private val byLength = words.take(20_000).groupBy { it.length }
    private val decoder = ShapeDecoder(words)

    fun correct(word: String, learned: Learned): String? {
        val lower = word.lowercase()
        if (lower == "i") return "I".takeIf { word != it }
        if (word.length < 3 || word.drop(1).any(Char::isUpperCase)) return null
        if (lower in rank || (learned.counts[lower] ?: 0) >= 2) return null
        val limit = if (lower.length > 7) 2 else 1
        val best = (lower.length - limit..lower.length + limit).asSequence()
            .flatMap { byLength[it].orEmpty().asSequence() }
            .map { it to distance(lower, it, limit) }
            .filter { it.second <= limit }
            .minWithOrNull(compareBy<Pair<String, Int>> { it.second }
                .thenBy { it.first[0] != lower[0] }
                .thenBy { rank.getValue(it.first) })
        return best?.first?.matching(word)
    }

    fun suggest(word: String, previous: String, learned: Learned): List<String> {
        if (word.isEmpty()) {
            return learned.next[previous.lowercase()].orEmpty().entries
                .sortedByDescending { it.value }.take(3).map { it.key }
        }
        val lower = word.lowercase()
        val found = linkedSetOf<String>()
        correct(word, learned)?.let { found += word; found += it }
        val start = sorted.binarySearch(lower).let { if (it < 0) -it - 1 else it }
        val completions = generateSequence(start) { it + 1 }
            .takeWhile { it < sorted.size && sorted[it].startsWith(lower) }
            .map { sorted[it] }
        (completions + learned.counts.keys.asSequence().filter { it.startsWith(lower) })
            .distinct()
            .sortedBy { (rank[it] ?: 5_000) / (1 + 4 * (learned.counts[it] ?: 0)) }
            .take(3).forEach { found += it.matching(word) }
        return found.take(3)
    }

    fun glide(x: FloatArray, y: FloatArray, centers: Map<Char, Pair<Float, Float>>, keyWidth: Float, learned: Learned) =
        decoder.decode(x, y, centers, keyWidth, learned.counts.mapValues { 0.5f * ln(1f + it.value) })

    private fun String.matching(typed: String) =
        if (typed.first().isUpperCase() || this == "i" || startsWith("i'")) replaceFirstChar(Char::uppercase) else this

    /** Damerau-Levenshtein with early exit. */
    private fun distance(a: String, b: String, limit: Int): Int {
        if (abs(a.length - b.length) > limit) return limit + 1
        var older = IntArray(b.length + 1)
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in a.indices) {
            current[0] = i + 1
            var low = i + 1
            for (j in b.indices) {
                var v = minOf(current[j] + 1, previous[j + 1] + 1, previous[j] + if (a[i] == b[j]) 0 else 1)
                if (i > 0 && j > 0 && a[i] == b[j - 1] && a[i - 1] == b[j]) v = minOf(v, older[j - 1] + 1)
                current[j + 1] = v
                low = minOf(low, v)
            }
            if (low > limit) return limit + 1
            val spare = older; older = previous; previous = current; current = spare
        }
        return previous[b.length]
    }
}

fun isWordChar(c: Char) = c.isLetter() || c == '\''

/** The word being typed and the one before it. */
fun lastWords(before: String): Pair<String, String> {
    val word = before.takeLastWhile(::isWordChar)
    val previous = before.dropLast(word.length).trimEnd(' ').takeLastWhile(::isWordChar)
    return word to previous
}
