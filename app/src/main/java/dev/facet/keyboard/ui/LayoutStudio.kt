package dev.facet.keyboard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.facet.keyboard.domain.*

private fun newKey() = Key("custom-${System.nanoTime()}", KeySlot(KeyAction.Text("a"), "a"))

@Composable
fun LayoutStudio(viewModel: LayoutStudioViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val layouts by viewModel.layouts.collectAsStateWithLifecycle()
    var layerChoice by remember { mutableStateOf("main") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    val layout = state.draft
    val layer = layout.layers.firstOrNull { it.id == layerChoice } ?: layout.layers.first()
    val selected = layer.rows.flatMap { it.keys }.firstOrNull { it.id == selectedId }
    val leave: () -> Unit = { if (state.dirty) { confirmLeave = true } else { onBack() } }
    BackHandler(onBack = leave)

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(leave) { Text("Back") }
            Text("Layout Studio", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(viewModel::undo, enabled = state.history.isNotEmpty()) { Text("Undo") }
            Button(viewModel::saveAndUse) { Text("Save & use") }
        }
        Scrolling {
            val shown = if (layouts.any { it.id == layout.id }) layouts else layouts + layout
            shown.forEach { item ->
                FilterChip(item.id == layout.id, {
                    // Switching away would lose unsaved edits, so it is blocked until saved.
                    if (!state.dirty) viewModel.open(item)
                }, { Text(item.name) }, enabled = !state.dirty || item.id == layout.id)
            }
            AssistChip(viewModel::duplicate, { Text("+ Copy") })
            if (layout.id != DefaultLayouts.qwerty.id) AssistChip(viewModel::delete, { Text("Delete layout") })
        }
        Scrolling {
            layout.layers.forEach { item ->
                FilterChip(item.id == layer.id, { layerChoice = item.id; selectedId = null }, { Text(item.id) })
            }
        }
        key(layer.id) {
            Canvas(layer, selectedId, { selectedId = it }) { id, row, index ->
                viewModel.edit { it.moveKey(layer.id, id, row, index) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            if (selected == null) {
                Text("Tap a key to edit it. Long-press and drag to move it.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(layout.name, { name -> viewModel.edit { it.copy(name = name.take(30)) } },
                    label = { Text("Layout name") }, singleLine = true)
                layer.rows.forEachIndexed { i, _ ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Row ${i + 1}", Modifier.weight(1f))
                        TextButton({ viewModel.edit { it.resizeRow(layer.id, i, -0.1f) } }) { Text("Shorter") }
                        TextButton({ viewModel.edit { it.resizeRow(layer.id, i, 0.1f) } }) { Text("Taller") }
                        TextButton({ viewModel.edit { it.addKey(layer.id, i, newKey()) } }) { Text("+ Key") }
                    }
                }
                OutlinedButton({ viewModel.edit { it.addRow(layer.id, newKey()) } }) { Text("+ Row") }
            } else key(selected.id) {
                Inspector(
                    selected, layout.layers.map { it.id },
                    onChange = { next -> viewModel.edit { it.updateKey(layer.id, selected.id) { next } } },
                    canDelete = layout.canRemove(layer.id, selected.id),
                    onDelete = { viewModel.edit { it.removeKey(layer.id, selected.id) }; selectedId = null },
                    onDone = { selectedId = null },
                )
            }
        }
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Discard changes?") },
        confirmButton = {
            TextButton({ confirmLeave = false; viewModel.open(layouts.firstOrNull { it.id == layout.id } ?: DefaultLayouts.qwerty); onBack() }) {
                Text("Discard")
            }
        },
        dismissButton = { TextButton({ confirmLeave = false }) { Text("Keep editing") } },
    )
}

@Composable
private fun Scrolling(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp), content = content)

@Composable
private fun Canvas(layer: Layer, selectedId: String?, onSelect: (String) -> Unit, onMove: (String, Int, Int) -> Unit) {
    val keyBounds = remember { mutableMapOf<String, Rect>() }
    val rowBounds = remember { mutableMapOf<Int, Rect>() }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val rows by rememberUpdatedState(layer.rows)
    val move by rememberUpdatedState(onMove)

    fun drop(id: String) {
        val row = rows.indices.minByOrNull { kotlin.math.abs((rowBounds[it]?.center?.y ?: 0f) - finger.y) } ?: return
        val index = rows[row].keys.count { it.id != id && (keyBounds[it.id]?.center?.x ?: 0f) < finger.x }
        move(id, row, index)
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        rows.forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().height((46 * row.heightWeight).dp)
                    .zIndex(if (row.keys.any { it.id == dragged }) 1f else 0f)
                    .onGloballyPositioned { rowBounds[rowIndex] = it.boundsInRoot() }
            ) {
                row.keys.forEach { item ->
                    key(item.id) {
                        val active = dragged == item.id
                        Box(
                            Modifier.weight(item.width).fillMaxHeight().zIndex(if (active) 1f else 0f)
                                .graphicsLayer { if (active) { translationX = offset.x; translationY = offset.y } }
                                .padding(2.dp)
                                .background(
                                    if (active || selectedId == item.id) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(8.dp),
                                )
                                // Positions are read before the drag translation is applied to the content.
                                .onGloballyPositioned { if (dragged != item.id) keyBounds[item.id] = it.boundsInRoot() }
                                .clickable { onSelect(item.id) }
                                .pointerInput(item.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { start ->
                                            dragged = item.id
                                            offset = Offset.Zero
                                            finger = (keyBounds[item.id]?.topLeft ?: Offset.Zero) + start
                                        },
                                        onDragEnd = { drop(item.id); dragged = null },
                                        onDragCancel = { dragged = null },
                                    ) { change, amount -> change.consume(); offset += amount; finger += amount }
                                },
                            Alignment.Center,
                        ) { Text(item.tap.label, maxLines = 1) }
                    }
                }
            }
        }
    }
}
