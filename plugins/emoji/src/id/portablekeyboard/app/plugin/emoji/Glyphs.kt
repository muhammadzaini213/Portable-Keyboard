package id.portablekeyboard.app.plugin.emoji

import android.graphics.Paint
import android.os.Build

/** Finds out which emoji the phone's own font has. */
class Glyphs {
    private val paint = Paint().apply { textSize = 100f }
    private val wide = paint.measureText("\uD83D\uDE00")

    /** [emoji] as this phone can draw it, or null. */
    fun shown(emoji: String): String? {
        if (has(emoji)) return emoji
        // Old fonts have the picture, but do not know the sign that asks for it.
        val plain = emoji.replace("\uFE0F", "")
        return plain.takeIf { it != emoji && has(it) }
    }

    private fun has(emoji: String): Boolean =
        if (Build.VERSION.SDK_INT >= 23) paint.hasGlyph(emoji)
        // Every picture is equally wide. A missing one is a narrow box, a missing combination is several pictures.
        else Math.abs(paint.measureText(emoji) - wide) < 1f
}
