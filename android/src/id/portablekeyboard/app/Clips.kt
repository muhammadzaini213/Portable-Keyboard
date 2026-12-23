package id.portablekeyboard.app

import android.content.ClipDescription
import android.os.Build

/** What may go into the clipboard history. */
object Clips {
    /** Password managers mark what they copy. The name was used before Android 13 made it official. */
    private const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    private const val LONGEST = 10_000

    fun isSensitive(description: ClipDescription): Boolean =
        Build.VERSION.SDK_INT >= 24 && description.extras?.getBoolean(SENSITIVE) == true

    fun worthKeeping(text: String) = text.length <= LONGEST && text.isNotBlank()
}
