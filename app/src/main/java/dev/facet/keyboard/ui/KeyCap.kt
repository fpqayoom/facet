@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package dev.facet.keyboard.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.facet.keyboard.domain.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.abs
import kotlin.math.hypot

/** What the strip above the keys shows. Only the strip reads it. */
data class Preview(val labels: List<String>, val selected: Int = 0)

/** Commits a still-held key when the next finger lands, so fast typing keeps its order. */
class Rollover { var pending: (() -> Unit)? = null }

@Composable
fun KeyCap(
    item: Key, theme: KeyboardTheme, shift: () -> Shift, onAction: (KeyAction) -> Unit,
    feedback: Feedback, rollover: Rollover, preview: MutableState<Preview?>, modifier: Modifier, glide: GlideTracker? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val style = theme.key
    val shape = style.outline()
    val fill = style.brush(pressed)
    val letter = (item.tap.action as? KeyAction.Text)?.value?.singleOrNull()?.takeIf { it.isLetter() }
    val origin = remember { arrayOf(Offset.Zero) }
    Box(
        modifier.fillMaxHeight().padding((theme.keyGapDp / 2).dp)
            .background(fill, shape)
            .then(if (style.borderWidthDp > 0) Modifier.border(style.borderWidthDp.dp, Color(style.borderColor), shape) else Modifier)
            // One spoken name per key; flicks and long-press choices become TalkBack actions.
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = spokenName(item.tap)
                if (item.tap.action == KeyAction.Edit(EditCommand.SHIFT)) {
                    stateDescription = when (shift()) {
                        Shift.OFF -> "off"; Shift.ONCE -> "on"; Shift.LOCKED -> "caps lock"
                    }
                }
                onClick { onAction(item.tap.action); true }
                customActions = (item.flicks.values + item.returnFlicks.values + item.popups).distinct().map { slot ->
                    CustomAccessibilityAction(spokenName(slot)) { onAction(slot.action); true }
                }
            }
            .onGloballyPositioned {
                val bounds = it.boundsInRoot()
                origin[0] = bounds.topLeft
                if (letter != null) glide?.keys?.set(letter.lowercaseChar(), bounds)
            }
            .pointerInput(item) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    rollover.pending?.invoke()
                    pressed = true
                    feedback.press(item.tap.action)

                    val gesture = KeyGesture(item, item.flickThresholdDp.dp.toPx())
                    val isSpace = item.id == "space"
                    var slot = item.tap
                    var done = false
                    var cursorX: Float? = null
                    var popupIndex = -1
                    var repeats = 0
                    var deadline = SystemClock.uptimeMillis() + 350
                    var timed = item.repeatable || item.popups.isNotEmpty()
                    val commitEarly = {
                        if (!done && cursorX == null && popupIndex < 0) { done = true; onAction(slot.action) }
                    }
                    if (!item.repeatable) rollover.pending = commitEarly
                    val path = mutableListOf(origin[0] + down.position)
                    var gliding = false

                    try {
                        while (true) {
                            val event = if (timed) {
                                withTimeoutOrNull((deadline - SystemClock.uptimeMillis()).coerceAtLeast(1)) { awaitPointerEvent() }
                            } else awaitPointerEvent()

                            if (event == null) {
                                if (item.repeatable && slot == item.tap) {
                                    // Characters first, then whole words if still held.
                                    val words = repeats >= 24
                                    onAction(if (words) KeyAction.Edit(EditCommand.DELETE_WORD) else item.tap.action)
                                    feedback.tick()
                                    repeats++
                                    deadline = SystemClock.uptimeMillis() + if (words) 180 else 55
                                } else {
                                    timed = false
                                    if (slot == item.tap && item.popups.isNotEmpty()) {
                                        popupIndex = 0
                                        feedback.tick()
                                        preview.value = Preview(item.popups.map { it.label })
                                    }
                                }
                                continue
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y

                            if (popupIndex >= 0) {
                                popupIndex = (dx / 32.dp.toPx()).toInt().coerceIn(0, item.popups.lastIndex)
                                preview.value = Preview(item.popups.map { it.label }, popupIndex)
                            } else if (isSpace && !done) {
                                val anchor = cursorX
                                if (anchor == null) {
                                    if (abs(dx) > 16.dp.toPx()) cursorX = dx
                                } else {
                                    val step = 10.dp.toPx()
                                    val moves = ((dx - anchor) / step).toInt()
                                    if (moves != 0) {
                                        val command = if (moves > 0) EditCommand.RIGHT else EditCommand.LEFT
                                        repeat(abs(moves)) { onAction(KeyAction.Edit(command)) }
                                        cursorX = anchor + moves * step
                                        feedback.tick()
                                    }
                                }
                            } else if (!isSpace) {
                                // A flick is short; travelling well past the key means gliding.
                                if (glide != null && glide.enabled && letter != null) {
                                    change.historical.forEach { path += origin[0] + it.position }
                                    path += origin[0] + change.position
                                    if (!gliding && hypot(dx, dy) > size.width * 1.3f) {
                                        gliding = true
                                        done = true
                                        timed = false
                                        rollover.pending = null
                                        preview.value = null
                                        glide.trail.addAll(path)
                                    } else if (gliding) glide.trail.add(origin[0] + change.position)
                                }
                                if (gliding) {
                                    if (!change.pressed) { glide?.finish(path); break }
                                    continue
                                }
                                if (hypot(dx, dy) > item.flickThresholdDp.dp.toPx() && !item.repeatable) timed = false
                                val next = gesture.resolve(dx, dy)
                                if (next != slot) {
                                    slot = next
                                    feedback.tick()
                                    preview.value = if (next == item.tap) null else Preview(listOf(next.label))
                                }
                            }

                            if (!change.pressed) {
                                if (!done && cursorX == null && repeats == 0) {
                                    onAction(if (popupIndex >= 0) item.popups[popupIndex].action else slot.action)
                                }
                                break
                            }
                        }
                    } finally {
                        if (rollover.pending === commitEarly) rollover.pending = null
                        pressed = false
                        preview.value = null
                        if (gliding) glide?.trail?.clear()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val label = when {
            item.tap.action == KeyAction.Edit(EditCommand.SHIFT) -> when (shift()) {
                Shift.OFF -> "⇧"; Shift.ONCE -> "⬆"; Shift.LOCKED -> "⇪"
            }
            item.tap.label.length == 1 && shift() != Shift.OFF -> item.tap.label.uppercase()
            else -> item.tap.label
        }
        Text(label, color = Color(style.label), fontSize = theme.labelSizeSp.sp, fontFamily = theme.font())
        item.flicks.forEach { (direction, hint) ->
            Text(hint.label, Modifier.align(direction.alignment()).padding(horizontal = 3.dp),
                color = Color(style.hint), fontSize = 9.sp, lineHeight = 11.sp)
        }
    }
}

private fun Direction.alignment(): Alignment = when (this) {
    Direction.UP_LEFT -> Alignment.TopStart
    Direction.UP -> Alignment.TopCenter
    Direction.UP_RIGHT -> Alignment.TopEnd
    Direction.LEFT -> Alignment.CenterStart
    Direction.RIGHT -> Alignment.CenterEnd
    Direction.DOWN_LEFT -> Alignment.BottomStart
    Direction.DOWN -> Alignment.BottomCenter
    Direction.DOWN_RIGHT -> Alignment.BottomEnd
}

private fun spokenName(slot: KeySlot): String = when (val action = slot.action) {
    KeyAction.Text(" ") -> "Space"
    is KeyAction.Edit -> action.command.name.lowercase().replace('_', ' ')
    else -> slot.label
}
