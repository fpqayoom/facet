package dev.facet.keyboard.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** Letter key positions and the live trail, shared by all keys of one keyboard. */
class GlideTracker(private val onGlide: (FloatArray, FloatArray, Map<Char, Pair<Float, Float>>, Float) -> Unit) {
    var enabled = true
    val keys = mutableMapOf<Char, Rect>()
    val trail = mutableStateListOf<Offset>()

    fun finish(path: List<Offset>) {
        val widths = keys.values.map { it.width }.sorted()
        if (widths.isNotEmpty()) onGlide(
            FloatArray(path.size) { path[it].x }, FloatArray(path.size) { path[it].y },
            keys.mapValues { it.value.center.x to it.value.center.y }, widths[widths.size / 2],
        )
    }
}
