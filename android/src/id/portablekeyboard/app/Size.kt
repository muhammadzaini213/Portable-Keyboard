package id.portablekeyboard.app

/** Where the keys are when they do not use the whole width. */
enum class Side { FULL, LEFT, RIGHT }

/** The place and size of the keys, in dp. Without Android classes, so it can be checked on a computer. */
class Size(val left: Float, val width: Float, val row: Float) {
    companion object {
        /** From this width of the shorter side on, Android calls it a tablet. */
        const val TABLET_DP = 600
        const val ROWS = 4
        const val HEIGHTS = "80 90 100 110 120 130"

        /** One-handed: as much as a thumb reaches, and room beside it for two buttons. */
        private const val HAND_PART = 0.8f
        private const val HAND_DP = 400f

        /** The app keeps at least this part of the screen. */
        private const val APP_PART = 0.4f
        private const val LOWEST_ROW = 28f

        /** [screen] is the height of the screen, [bar] that of the bar, [percent] what the user chose. */
        fun of(width: Float, screen: Int, landscape: Boolean, tablet: Boolean, bar: Int, percent: Int, side: Side): Size {
            val keys = if (side == Side.FULL) width else Math.min(width * HAND_PART, HAND_DP)
            val usual = when {
                tablet -> 60
                landscape -> 40
                else -> 54
            }
            val most = (screen * (1 - APP_PART) - bar) / ROWS
            val row = Math.max(LOWEST_ROW, Math.min(usual * percent / 100f, most))
            return Size(if (side == Side.RIGHT) width - keys else 0f, keys, row)
        }
    }
}
