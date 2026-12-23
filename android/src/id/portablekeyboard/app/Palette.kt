package id.portablekeyboard.app

import android.content.Context
import android.content.res.Configuration

/** The colours of the keyboard and its panels (spec/KEYBOARD.md, "Theme"). */
class Palette(
    val bg: Int, val panel: Int, val panel2: Int, val pressed: Int,
    val accent: Int, val onAccent: Int, val text: Int, val muted: Int,
    val isLight: Boolean = false,
) {
    companion object {
        val GOLD = of(0x1B1B1B, 0x2D2D2D, 0x3A3A3A, 0x4A4A4A, 0xFED001, 0x1A1A00, 0xF2F2F2, 0xA8A8A8)
        val DARK = of(0x1F1F1F, 0x303030, 0x414141, 0x555555, 0x8AB4F8, 0x10243E, 0xF0F0F0, 0xB4B4B4)
        val LIGHT = of(0xE4E6E9, 0xCCD0D5, 0xFFFFFF, 0xB5BAC1, 0x1A5FB4, 0xFFFFFF, 0x1F1F1F, 0x5A5F66, light = true)

        /** What Prefs.theme can be. */
        const val SYSTEM = "system"
        val THEMES = listOf("gold", "dark", "light", SYSTEM)

        fun of(context: Context): Palette = when (Prefs(context).theme) {
            "dark" -> DARK
            "light" -> LIGHT
            SYSTEM -> {
                val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                if (night == Configuration.UI_MODE_NIGHT_YES) DARK else LIGHT
            }
            else -> GOLD
        }

        private fun of(vararg rgb: Int, light: Boolean = false): Palette {
            val c = IntArray(rgb.size) { rgb[it] or (0xFF shl 24) }
            return Palette(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], light)
        }
    }
}
