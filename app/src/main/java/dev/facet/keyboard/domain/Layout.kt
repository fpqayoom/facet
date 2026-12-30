package dev.facet.keyboard.domain

import kotlinx.serialization.Serializable

@Serializable
sealed interface KeyAction {
    @Serializable data class Text(val value: String) : KeyAction
    @Serializable data class Edit(val command: EditCommand) : KeyAction
    @Serializable data class Panel(val panel: PanelId) : KeyAction
    @Serializable data class Layer(val layerId: String) : KeyAction
    @Serializable data class Snippet(val snippetId: String) : KeyAction
    @Serializable data class Macro(val steps: List<KeyAction>) : KeyAction
}
@Serializable enum class EditCommand { BACKSPACE, DELETE_WORD, ENTER, SHIFT, SELECT_ALL, COPY, CUT, PASTE, UNDO, REDO, LEFT, RIGHT }
@Serializable enum class PanelId { LETTERS, SYMBOLS, EMOJI, CLIPBOARD, LAYOUTS }
@Serializable enum class Direction { UP_LEFT, UP, UP_RIGHT, LEFT, RIGHT, DOWN_LEFT, DOWN, DOWN_RIGHT }

@Serializable
data class KeySlot(val action: KeyAction, val label: String)

@Serializable
data class Key(
    val id: String,
    val tap: KeySlot,
    val width: Float = 1f,
    val flicks: Map<Direction, KeySlot> = emptyMap(),
    /** Swipe out and back to the start, a second layer on the same direction. */
    val returnFlicks: Map<Direction, KeySlot> = emptyMap(),
    val popups: List<KeySlot> = emptyList(),
    val repeatable: Boolean = false,
    val flickThresholdDp: Float = 18f,
)

@Serializable data class KeyRow(val keys: List<Key>, val heightWeight: Float = 1f)
@Serializable data class Layer(val id: String, val rows: List<KeyRow>)

@Serializable
data class KeyboardLayout(
    val id: String,
    val name: String,
    val layers: List<Layer>,
    val languageTag: String = "en",
    val schemaVersion: Int = 1,
)

object DefaultLayouts {
    private fun text(value: String) = KeySlot(KeyAction.Text(value), value)
    private fun edit(label: String, command: EditCommand) = KeySlot(KeyAction.Edit(command), label)

    private val accents = mapOf(
        "a" to "àáâäå", "c" to "ç", "e" to "èéêë", "i" to "ìíîï",
        "n" to "ñ", "o" to "òóôöø", "s" to "ß", "u" to "ùúûü",
    )

    private fun row(chars: String, upRight: String, downRight: String) = chars.mapIndexed { i, char ->
        val c = char.toString()
        Key(
            id = c, tap = text(c),
            flicks = buildMap {
                upRight.getOrNull(i)?.let { put(Direction.UP_RIGHT, text(it.toString())) }
                downRight.getOrNull(i)?.takeIf { it != ' ' }?.let { put(Direction.DOWN_RIGHT, text(it.toString())) }
            },
            popups = accents[c].orEmpty().map { text(it.toString()) },
        )
    }

    val qwerty = KeyboardLayout(
        "qwerty", "QWERTY",
        listOf(Layer("main", listOf(
            KeyRow(row("qwertyuiop", "1234567890", "%^~|[]<>{}")),
            KeyRow(row("asdfghjkl", "@#$&-+()/", "`€£_ =   ")),
            KeyRow(
                listOf(Key("shift", edit("⇧", EditCommand.SHIFT), 1.5f)) +
                    row("zxcvbnm", "*\"':;!?", "       ") +
                    Key(
                        "backspace", edit("⌫", EditCommand.BACKSPACE), 1.5f, repeatable = true,
                        flicks = mapOf(Direction.LEFT to edit("word", EditCommand.DELETE_WORD)),
                    )
            ),
            bottomRow(Key("sym", KeySlot(KeyAction.Layer("symbols"), "?123"), 1.5f)),
        )), symbols("symbols", "1234567890", "@#\$_&-+()/", "*\"':;!?", "=\\<", "symbols2"),
            symbols("symbols2", "~`|•√π÷×¶∆", "£¢€¥^°={}\\", "%©®™✓[]", "?123", "symbols")),
    )

    private fun bottomRow(first: Key) = KeyRow(listOf(
                first,
                Key(
                    "comma", text(","),
                    flicks = mapOf(
                        Direction.UP_LEFT to edit("all", EditCommand.SELECT_ALL),
                        Direction.UP_RIGHT to edit("copy", EditCommand.COPY),
                        Direction.DOWN_RIGHT to edit("paste", EditCommand.PASTE),
                        Direction.DOWN_LEFT to edit("cut", EditCommand.CUT),
                        Direction.LEFT to edit("↶", EditCommand.UNDO),
                        Direction.RIGHT to edit("↷", EditCommand.REDO),
                    ),
                ),
                Key("space", KeySlot(KeyAction.Text(" "), "space"), 5f),
                Key("period", text("."), flicks = mapOf(Direction.UP to text("?"), Direction.LEFT to text("!"))),
                Key("enter", edit("↵", EditCommand.ENTER), 1.5f),
            ))

    private fun symbols(id: String, top: String, middle: String, low: String, toggle: String, target: String): Layer {
        fun keys(chars: String) = chars.map { Key("$id$it", text(it.toString())) }
        return Layer(id, listOf(
            KeyRow(keys(top)),
            KeyRow(keys(middle)),
            KeyRow(
                listOf(Key("$id-more", KeySlot(KeyAction.Layer(target), toggle), 1.5f)) + keys(low) +
                    Key("backspace", edit("⌫", EditCommand.BACKSPACE), 1.5f, repeatable = true)
            ),
            bottomRow(Key("abc", KeySlot(KeyAction.Layer("main"), "ABC"), 1.5f)),
        ))
    }
}
