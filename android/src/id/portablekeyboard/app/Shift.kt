package id.portablekeyboard.app

/** The three Shift states and what moves between them (spec/KEYBOARD.md, "Shift"). */
class Shift {
    enum class State { OFF, ONCE, LOCKED }

    var state = State.OFF
        private set

    /** The user chose the state for the next letter, so automatic capitals keep out. */
    private var manual = false
    private var lastTap = NEVER

    val isOn get() = state != State.OFF

    fun tap(now: Long) {
        manual = true
        if (state == State.LOCKED) {
            state = State.OFF
            lastTap = NEVER
        } else if (lastTap != NEVER && now - lastTap <= DOUBLE_TAP_MS) {
            state = State.LOCKED
            lastTap = NEVER
        } else {
            state = if (state == State.OFF) State.ONCE else State.OFF
            lastTap = now
        }
    }

    /** A character was typed. */
    fun typed() {
        if (state == State.ONCE) state = State.OFF
        manual = false
        lastTap = NEVER
    }

    /** [capital]: the field wants a capital at the cursor. */
    fun auto(capital: Boolean) {
        if (state == State.LOCKED || manual) return
        state = if (capital) State.ONCE else State.OFF
    }

    fun reset() {
        state = State.OFF
        manual = false
        lastTap = NEVER
    }

    companion object {
        const val DOUBLE_TAP_MS = 300L
        private const val NEVER = -1L
    }
}
