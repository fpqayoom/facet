package dev.facet.keyboard.domain

enum class Shift { OFF, ONCE, LOCKED }

data class KeyboardState(
    val shift: Shift = Shift.OFF,
    val panel: PanelId = PanelId.LETTERS,
    val layerId: String = "main",
    val incognito: Boolean = false,
    /** False in password, URL and e-mail fields. */
    val smart: Boolean = false,
)

sealed interface Effect {
    data class Commit(val text: String) : Effect
    data class Pick(val word: String) : Effect
    data class Glide(val words: List<String>) : Effect
    data class Run(val command: EditCommand) : Effect
    data class InsertSnippet(val id: String) : Effect
}

/** Pure MVI reducer: no Android types, fully unit-testable. */
fun reduce(state: KeyboardState, action: KeyAction, now: Long, lastShiftAt: Long): Pair<KeyboardState, List<Effect>> =
    when (action) {
        is KeyAction.Text -> {
            val text = if (state.shift == Shift.OFF) action.value else action.value.uppercase()
            val shift = if (state.shift == Shift.ONCE && action.value.any(Char::isLetter)) Shift.OFF else state.shift
            state.copy(shift = shift) to listOf(Effect.Commit(text))
        }
        is KeyAction.Edit -> if (action.command == EditCommand.SHIFT) {
            val next = when {
                state.shift == Shift.ONCE && now - lastShiftAt < 300 -> Shift.LOCKED
                state.shift == Shift.OFF -> Shift.ONCE
                else -> Shift.OFF
            }
            state.copy(shift = next) to emptyList()
        } else state to listOf(Effect.Run(action.command))
        is KeyAction.Panel -> state.copy(panel = action.panel, layerId = "main") to emptyList()
        is KeyAction.Layer -> state.copy(layerId = action.layerId) to emptyList()
        is KeyAction.Macro -> action.steps.fold(state to emptyList<Effect>()) { (s, effects), step ->
            val (next, more) = reduce(s, step, now, lastShiftAt)
            next to effects + more
        }
        is KeyAction.Snippet -> state to listOf(Effect.InsertSnippet(action.snippetId))
    }
