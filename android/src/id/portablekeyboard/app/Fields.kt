package id.portablekeyboard.app

import android.text.InputType

/** What an app says about its text field. */
object Fields {
    /** The page a field starts with. */
    fun layout(inputType: Int): KeyboardLayout = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER -> Layouts.number
        InputType.TYPE_CLASS_PHONE -> Layouts.phone
        InputType.TYPE_CLASS_DATETIME -> Layouts.date
        InputType.TYPE_CLASS_TEXT -> when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> Layouts.email
            InputType.TYPE_TEXT_VARIATION_URI -> Layouts.url
            else -> Layouts.letters
        }
        else -> Layouts.letters
    }

    fun isPassword(inputType: Int): Boolean {
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
}
