package dev.facet.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import dev.facet.keyboard.domain.*
import java.text.DateFormat
import java.util.Date

/** The only class that edits through InputConnection, which is fetched fresh and may be null. */
class EditorController(private val ime: InputMethodService, private val model: KeyboardViewModel) {
    /** Text the keyboard wrote and what Backspace should put back instead. */
    private var revert: Pair<String, String>? = null
    private var autoSpaced = false

    fun reset() { revert = null; autoSpaced = false }

    fun apply(effect: Effect) {
        val connection = ime.currentInputConnection ?: return
        connection.beginBatchEdit()
        try {
            val last = revert
            val spaced = autoSpaced
            reset()
            when (effect) {
                is Effect.Commit -> commit(connection, effect.text, spaced)
                is Effect.InsertSnippet -> model.snippets.value.firstOrNull { it.id == effect.id }
                    ?.let { connection.commitText(fill(it), 1) }
                is Effect.Pick -> {
                    val before = connection.before()
                    // A tapped alternative replaces the glided word; otherwise the word being typed.
                    val length = last?.first?.takeIf { spaced && before.endsWith(it) }?.length
                        ?: lastWords(before).first.length
                    connection.deleteSurroundingText(length, 0)
                    learn(connection, effect.word)
                    connection.commitText(effect.word + " ", 1)
                    autoSpaced = true
                }
                is Effect.Glide -> {
                    val before = connection.before()
                    if (before.isNotEmpty() && !before.last().isWhitespace()) connection.commitText(" ", 1)
                    val word = effect.words.first()
                    learn(connection, word)
                    connection.commitText("$word ", 1)
                    revert = "$word " to ""
                    autoSpaced = true
                }
                is Effect.Run -> run(connection, effect.command, last)
            }
        } finally {
            connection.endBatchEdit()
        }
    }

    private fun commit(connection: InputConnection, text: String, spaced: Boolean) {
        val boundary = text.length == 1 && text[0] in SNIPPET_BOUNDARIES
        if (spaced && boundary && text != " " && connection.before().endsWith(" ")) {
            connection.deleteSurroundingText(1, 0)
        }
        val replaced = if (boundary) finishWord(connection) else null
        connection.commitText(text, 1)
        if (replaced != null) revert = replaced.first + text to replaced.second + text
    }

    /** Snippet first, then autocorrect. Returns new and original text if something changed. */
    private fun finishWord(connection: InputConnection): Pair<String, String>? {
        val before = connection.before()
        if (!model.state.value.incognito) {
            findSnippet(before, model.snippets.value)?.let { (typed, snippet) ->
                val text = fill(snippet)
                connection.deleteSurroundingText(typed.length, 0)
                connection.commitText(text, 1)
                return text to typed
            }
        }
        val word = lastWords(before).first
        if (word.isEmpty() || !model.state.value.smart) return null
        val fixed = model.correct(word)
        if (fixed != null) {
            connection.deleteSurroundingText(word.length, 0)
            connection.commitText(fixed, 1)
        }
        model.learn(fixed ?: word, lastWords(before).second)
        return fixed?.let { it to word }
    }

    /** Call before the word is written, with the cursor where it will go. */
    private fun learn(connection: InputConnection, word: String) =
        model.learn(word, lastWords(connection.before().trimEnd()).first)

    private fun run(connection: InputConnection, command: EditCommand, last: Pair<String, String>?) {
        when (command) {
            EditCommand.BACKSPACE ->
                if (last != null && connection.before().endsWith(last.first)) {
                    connection.deleteSurroundingText(last.first.length, 0)
                    connection.commitText(last.second, 1)
                } else ime.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            EditCommand.DELETE_WORD -> {
                val before = connection.before()
                val length = before.length - (before.trimEnd().lastIndexOf(' ') + 1)
                connection.deleteSurroundingText(length, 0)
            }
            EditCommand.ENTER -> { finishWord(connection); ime.sendKeyChar('\n') }
            EditCommand.LEFT -> ime.sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            EditCommand.RIGHT -> ime.sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            EditCommand.SELECT_ALL -> connection.performContextMenuAction(android.R.id.selectAll)
            EditCommand.COPY -> connection.performContextMenuAction(android.R.id.copy)
            EditCommand.CUT -> connection.performContextMenuAction(android.R.id.cut)
            EditCommand.PASTE -> connection.performContextMenuAction(android.R.id.paste)
            EditCommand.UNDO -> connection.performContextMenuAction(android.R.id.undo)
            EditCommand.REDO -> connection.performContextMenuAction(android.R.id.redo)
            EditCommand.SHIFT -> Unit
        }
    }

    private fun InputConnection.before() = getTextBeforeCursor(64, 0)?.toString().orEmpty()

    private fun fill(snippet: Snippet) = Date().let { now ->
        fillTemplate(
            snippet.replacement,
            DateFormat.getDateInstance().format(now),
            DateFormat.getTimeInstance(DateFormat.SHORT).format(now),
        )
    }
}
