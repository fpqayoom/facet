package dev.facet.keyboard.domain

/** Pure, immutable editing operations. Every function returns a new layout. */
private fun KeyboardLayout.rows(layerId: String, change: (List<KeyRow>) -> List<KeyRow>) =
    copy(layers = layers.map { if (it.id == layerId) it.copy(rows = change(it.rows)) else it })

private fun List<KeyRow>.prune() = filter { it.keys.isNotEmpty() }

fun KeyboardLayout.updateKey(layerId: String, keyId: String, change: (Key) -> Key) =
    rows(layerId) { rows -> rows.map { row -> row.copy(keys = row.keys.map { if (it.id == keyId) change(it) else it }) } }

/** A layer's only way back to another layer cannot be removed. */
fun KeyboardLayout.canRemove(layerId: String, keyId: String): Boolean {
    val keys = layers.firstOrNull { it.id == layerId }?.rows?.flatMap { it.keys } ?: return false
    val switches = keys.filter { it.tap.action is KeyAction.Layer }
    return keys.size > 1 && !(layerId != "main" && switches.size == 1 && switches[0].id == keyId)
}

fun KeyboardLayout.removeKey(layerId: String, keyId: String) =
    if (!canRemove(layerId, keyId)) this
    else rows(layerId) { rows -> rows.map { row -> row.copy(keys = row.keys.filterNot { it.id == keyId }) }.prune() }

fun KeyboardLayout.addKey(layerId: String, rowIndex: Int, key: Key) =
    rows(layerId) { rows -> rows.mapIndexed { i, row -> if (i == rowIndex) row.copy(keys = row.keys + key) else row } }

/** [index] counts positions in the target row after the key has been lifted out. */
fun KeyboardLayout.moveKey(layerId: String, keyId: String, rowIndex: Int, index: Int) = rows(layerId) { rows ->
    val key = rows.flatMap { it.keys }.firstOrNull { it.id == keyId }
    if (key == null || rowIndex !in rows.indices) rows
    else rows.mapIndexed { i, row ->
        val keys = row.keys.filterNot { it.id == keyId }.toMutableList()
        if (i == rowIndex) keys.add(index.coerceIn(0, keys.size), key)
        row.copy(keys = keys)
    }.prune()
}

fun KeyboardLayout.addRow(layerId: String, first: Key) = rows(layerId) { it + KeyRow(listOf(first)) }

fun KeyboardLayout.resizeRow(layerId: String, rowIndex: Int, delta: Float) = rows(layerId) { rows ->
    rows.mapIndexed { i, row ->
        if (i == rowIndex) row.copy(heightWeight = (row.heightWeight + delta).coerceIn(0.6f, 1.6f)) else row
    }
}
