package dev.facet.keyboard.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.facet.keyboard.domain.*

private val grid = listOf(
    listOf(Direction.UP_LEFT, Direction.UP, Direction.UP_RIGHT),
    listOf(Direction.LEFT, null, Direction.RIGHT),
    listOf(Direction.DOWN_LEFT, Direction.DOWN, Direction.DOWN_RIGHT),
)

@Composable
fun Inspector(
    item: Key, layerIds: List<String>, onChange: (Key) -> Unit,
    canDelete: Boolean, onDelete: () -> Unit, onDone: () -> Unit,
) {
    var direction by remember { mutableStateOf<Direction?>(null) }
    var returning by remember { mutableStateOf(false) }
    val map = if (returning) item.returnFlicks else item.flicks
    val slot = direction?.let { map[it] } ?: item.tap.takeIf { direction == null }

    fun setSlot(next: KeySlot?) {
        val target = direction
        if (target == null) { if (next != null) onChange(item.copy(tap = next)); return }
        val updated = if (next == null) map - target else map + (target to next)
        onChange(if (returning) item.copy(returnFlicks = updated) else item.copy(flicks = updated))
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Width ${(item.width * 10).toInt() / 10f}")
            Slider(item.width, { onChange(item.copy(width = (it * 4).toInt() / 4f)) },
                Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = 0.5f..7f)
            TextButton(onDone) { Text("Done") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(returning, { returning = !returning; direction = null }, { Text("Swipe-and-back layer") })
        }
        grid.forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                line.forEach { spot ->
                    val label = if (spot == null) item.tap.label else map[spot]?.label ?: "·"
                    FilterChip(direction == spot, { direction = spot }, { Text(label, maxLines = 1) }, Modifier.weight(1f))
                }
            }
        }
        key(direction, returning) { SlotEditor(slot, layerIds, ::setSlot) }
        if (direction != null && slot != null) TextButton({ setSlot(null) }) { Text("Clear this direction") }

        var popups by remember { mutableStateOf(item.popups.joinToString(" ") { it.label }) }
        OutlinedTextField(popups, { text ->
            popups = text
            val old = item.popups.associateBy { it.label }
            onChange(item.copy(popups = text.split(' ').filter { it.isNotEmpty() }.take(8)
                .map { old[it] ?: KeySlot(KeyAction.Text(it), it) }))
        }, Modifier.fillMaxWidth(), label = { Text("Long-press choices, separated by spaces") })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Repeat while held", Modifier.weight(1f))
            Switch(item.repeatable, { onChange(item.copy(repeatable = it)) })
        }
        OutlinedButton(onDelete, enabled = canDelete) { Text("Delete key") }
    }
}

@Composable
private fun SlotEditor(slot: KeySlot?, layerIds: List<String>, onChange: (KeySlot) -> Unit) {
    var label by remember(slot?.action) { mutableStateOf(slot?.label.orEmpty()) }
    val action = slot?.action
    var text by remember(action) { mutableStateOf((action as? KeyAction.Text)?.value.orEmpty()) }
    OutlinedTextField(text, {
        text = it
        if (it.isNotEmpty()) onChange(KeySlot(KeyAction.Text(it), it.take(6)))
    },
        Modifier.fillMaxWidth(), label = { Text("Types this text") })
    if (slot != null) OutlinedTextField(label, {
        label = it.take(6)
        if (label.isNotBlank()) onChange(slot.copy(label = label))
    }, Modifier.fillMaxWidth(), label = { Text("Label") }, singleLine = true)
    Text("Or runs an action", style = MaterialTheme.typography.labelMedium)
    val choices: List<Pair<String, KeyAction>> =
        EditCommand.entries.map { it.name.lowercase().replace('_', ' ') to KeyAction.Edit(it) } +
            listOf(PanelId.EMOJI, PanelId.CLIPBOARD).map { it.name.lowercase() to KeyAction.Panel(it) } +
            layerIds.map { "go to $it" to KeyAction.Layer(it) }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        choices.forEach { (name, choice) ->
            FilterChip(action == choice, { onChange(KeySlot(choice, name)) }, { Text(name) })
        }
    }
}
