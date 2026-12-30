package dev.facet.keyboard.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.facet.keyboard.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class EditorState(
    val draft: KeyboardLayout = DefaultLayouts.qwerty,
    val history: List<KeyboardLayout> = emptyList(),
    val dirty: Boolean = false,
)

class LayoutStudioViewModel(private val repository: LayoutRepository) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state = _state.asStateFlow()
    val layouts = repository.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), listOf(DefaultLayouts.qwerty))

    init { viewModelScope.launch { open(repository.active("").first()) } }

    fun open(layout: KeyboardLayout) { _state.value = EditorState(layout) }

    fun edit(change: (KeyboardLayout) -> KeyboardLayout) = _state.update {
        val next = change(it.draft)
        if (next == it.draft) it else EditorState(next, (it.history + it.draft).takeLast(40), true)
    }

    fun undo() = _state.update {
        if (it.history.isEmpty()) it else EditorState(it.history.last(), it.history.dropLast(1), true)
    }

    /** The built-in layout is never overwritten: saving it makes a copy. */
    fun saveAndUse() {
        val draft = state.value.draft
        val layout = if (draft.id == DefaultLayouts.qwerty.id) draft.asCopy() else draft
        viewModelScope.launch {
            repository.save(layout)
            repository.select(layout.id)
            open(layout)
        }
    }

    fun duplicate() { _state.value = EditorState(state.value.draft.asCopy(), dirty = true) }

    fun delete() {
        val id = state.value.draft.id
        viewModelScope.launch {
            repository.delete(id)
            repository.select(DefaultLayouts.qwerty.id)
            open(DefaultLayouts.qwerty)
        }
    }

    private fun KeyboardLayout.asCopy() = copy(id = "user-${System.currentTimeMillis()}", name = "$name copy")

    companion object {
        fun factory(repository: LayoutRepository) =
            viewModelFactory { initializer { LayoutStudioViewModel(repository) } }
    }
}
