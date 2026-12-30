package dev.facet.keyboard.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Turns one finger path (offsets from touch-down, y pointing down) into a key slot. Pure and testable. */
class KeyGesture(private val key: Key, private val threshold: Float) {
    private var peak = 0f
    private var peakX = 0f
    private var peakY = 0f

    fun resolve(dx: Float, dy: Float): KeySlot {
        val distance = hypot(dx, dy)
        if (distance > peak) { peak = distance; peakX = dx; peakY = dy }
        if (peak < threshold) return key.tap
        // Out and back again: the second layer, or a capital letter by default.
        if (distance < threshold * 0.7f && peak > threshold * 1.4f) {
            key.returnFlicks.nearest(peakX, peakY)?.let { return it }
            val text = (key.tap.action as? KeyAction.Text)?.value
            if (text != null && text.length == 1 && text[0].isLetter()) {
                return KeySlot(KeyAction.Text(text.uppercase()), text.uppercase())
            }
            return key.tap
        }
        if (distance < threshold) return key.tap
        return key.flicks.nearest(dx, dy) ?: key.tap
    }

    /** Closest assigned direction within 55 degrees, so slightly sloppy flicks still land. */
    private fun Map<Direction, KeySlot>.nearest(dx: Float, dy: Float): KeySlot? {
        val angle = Math.toDegrees(atan2(-dy, dx).toDouble())
        fun off(direction: Direction): Double {
            val difference = abs(angle - ANGLES.getValue(direction)) % 360
            return minOf(difference, 360 - difference)
        }
        return keys.minByOrNull(::off)?.takeIf { off(it) <= 55 }?.let(::get)
    }

    private companion object {
        val ANGLES = mapOf(
            Direction.RIGHT to 0, Direction.UP_RIGHT to 45, Direction.UP to 90, Direction.UP_LEFT to 135,
            Direction.LEFT to 180, Direction.DOWN_LEFT to -135, Direction.DOWN to -90, Direction.DOWN_RIGHT to -45,
        )
    }
}
