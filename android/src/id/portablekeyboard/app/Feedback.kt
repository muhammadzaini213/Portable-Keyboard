package id.portablekeyboard.app

import android.content.Context
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.View

/** Vibration and sound for a key press. */
class Feedback(context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    var vibrate = false
    var sound = false

    fun press(view: View, type: KeyType) {
        // The view's own feedback needs no permission and follows the phone's vibration settings.
        if (vibrate) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (sound) audio.playSoundEffect(
            when (type) {
                KeyType.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            },
            -1f, // the phone's default volume; plays even when Android's own touch sounds are off
        )
    }
}
