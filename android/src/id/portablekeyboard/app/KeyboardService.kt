package id.portablekeyboard.app

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

/** The keyboard as Android sees it. It never logs keys or text. */
class KeyboardService : InputMethodService() {

    private val shift = Shift()
    private val prefs by lazy { Prefs(this) }
    private val feedback by lazy { Feedback(this) }
    private var view: KeyboardView? = null

    /** Where the ABC key goes back to. */
    private var home = Layouts.letters

    override fun onCreateInputView(): View {
        window?.window?.navigationBarColor = getColorCompat(R.color.bg)
        return KeyboardView(this, ::onKey, ::onText, ::moveCursor, ::chooseKeyboard) { key ->
            view?.let { feedback.press(it, key) }
        }.also { view = it }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val view = view ?: return
        view.enterIcon = enterIcon(info)
        feedback.vibrate = prefs.vibrate
        feedback.sound = prefs.sound
        view.previews = prefs.previews && !Fields.isPassword(info.inputType)
        // The same field restarting (an app changed its text) must not close the symbol page.
        if (restarting) {
            updateShift()
            return
        }
        view.releaseAll()
        shift.reset()
        home = Fields.layout(info.inputType)
        view.layout = home
        updateShift()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        view?.releaseAll()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateShift()
    }

    /** The space above the keys is see-through: the app reaches down to the keys and gets the touches. */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val view = view ?: return
        if (!view.isShown) return
        val place = IntArray(2)
        view.getLocationInWindow(place)
        outInsets.contentTopInsets = place[1] + view.overhang
        outInsets.visibleTopInsets = outInsets.contentTopInsets
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_VISIBLE
    }

    /** Landscape too: the app stays visible. */
    override fun onEvaluateFullscreenMode() = false

    // --- Keys ---------------------------------------------------------------

    private fun onKey(key: Key) {
        when (key.type) {
            KeyType.TEXT -> onText(if (shift.isOn) key.text.uppercase() else key.text)
            KeyType.SPACE -> {
                currentInputConnection?.commitText(" ", 1)
                shift.typed()
                updateShift()
            }
            KeyType.SHIFT -> {
                shift.tap(SystemClock.uptimeMillis())
                view?.shift = shift.state
            }
            // The app deletes: it knows its selection, and what counts as one emoji.
            KeyType.BACKSPACE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            KeyType.ENTER -> {
                enter()
                shift.typed()
                updateShift()
            }
            KeyType.SYMBOLS -> showPage(Layouts.symbols)
            KeyType.MORE_SYMBOLS -> showPage(Layouts.moreSymbols)
            KeyType.NUMPAD -> showPage(Layouts.numpad)
            KeyType.LETTERS -> showPage(home)
        }
    }

    private fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
        shift.typed()
        view?.shift = shift.state
    }

    /** Moves the cursor one place per step, to the right when [steps] is positive. */
    private fun moveCursor(steps: Int) {
        val right = steps > 0
        repeat(Math.abs(steps)) {
            // At the end of the text an arrow key would jump to another field.
            if (!canMove(right)) return
            // Arrow keys, because the app knows its emoji and its right-to-left text.
            sendDownUpKeyEvents(if (right) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
        }
    }

    private fun canMove(right: Boolean): Boolean {
        val input = currentInputConnection ?: return false
        val before = input.getTextBeforeCursor(1, 0) ?: return false
        val after = input.getTextAfterCursor(1, 0) ?: return false
        val near = before.lastOrNull() ?: after.firstOrNull() ?: return false
        val rtl = when (Character.getDirectionality(near)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
            else -> false
        }
        return if (right != rtl) after.isNotEmpty() else before.isNotEmpty()
    }

    private fun chooseKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    private fun showPage(page: KeyboardLayout) {
        view?.layout = page
        updateShift()
    }

    private fun enter() {
        val info = currentInputEditorInfo
        val input = currentInputConnection ?: return
        when {
            info?.actionLabel != null && info.actionId != 0 -> input.performEditorAction(info.actionId)
            info != null && action(info) != null -> input.performEditorAction(action(info)!!)
            else -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    /** What the Enter key does in this field, or null for a new line. */
    private fun action(info: EditorInfo): Int? {
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return null
        return when (val action = info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEARCH, EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_DONE, EditorInfo.IME_ACTION_PREVIOUS -> action
            else -> null
        }
    }

    private fun enterIcon(info: EditorInfo): KeyboardView.EnterIcon = when (action(info)) {
        EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> KeyboardView.EnterIcon.GO
        EditorInfo.IME_ACTION_SEARCH -> KeyboardView.EnterIcon.SEARCH
        EditorInfo.IME_ACTION_SEND -> KeyboardView.EnterIcon.SEND
        EditorInfo.IME_ACTION_DONE -> KeyboardView.EnterIcon.DONE
        EditorInfo.IME_ACTION_PREVIOUS -> KeyboardView.EnterIcon.PREVIOUS
        else -> KeyboardView.EnterIcon.NEW_LINE
    }

    /** Capitals at the start of a sentence, when the field asks for them. */
    private fun updateShift() {
        val type = currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL
        // Symbols have no capitals, and shifted labels would only confuse there.
        val capital = view?.layout?.hasLetters == true && type != InputType.TYPE_NULL &&
            (currentInputConnection?.getCursorCapsMode(type) ?: 0) != 0
        shift.auto(capital)
        view?.shift = shift.state
    }
}
