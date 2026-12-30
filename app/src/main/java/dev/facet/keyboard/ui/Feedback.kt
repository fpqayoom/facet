package dev.facet.keyboard.ui

import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.View
import dev.facet.keyboard.domain.EditCommand
import dev.facet.keyboard.domain.KeyAction

/** Haptics and click sounds; both follow the system's touch-feedback settings. */
class Feedback(private val view: View) {
    private val audio = view.context.getSystemService(AudioManager::class.java)

    fun press(action: KeyAction) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        audio.playSoundEffect(
            when {
                action == KeyAction.Text(" ") -> AudioManager.FX_KEYPRESS_SPACEBAR
                action == KeyAction.Edit(EditCommand.BACKSPACE) -> AudioManager.FX_KEYPRESS_DELETE
                action == KeyAction.Edit(EditCommand.ENTER) -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
        )
    }

    fun tick() { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
}
