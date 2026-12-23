package id.portablekeyboard.app

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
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
    private val words by lazy { Words(this) { result -> view?.suggestions = result } }
    private val main = Handler(Looper.getMainLooper())

    // What this field allows, together with the settings.
    private var suggests = false
    private var corrects = false
    private var learns = false
    private var cleared = 0

    /** The word being typed, as far as the keyboard knows. The app's text is the truth. */
    private var word = ""
    private var lastKey = 0L

    /** The last correction, while Backspace can still undo it. */
    private var undo: Correction? = null

    /** A tapped suggestion added this space, so punctuation may take its place. */
    private var spaceAdded = false

    /** Words whose correction was undone. They are not corrected again. */
    private val rejected = HashSet<String>()

    private class Correction(val typed: String, val word: String, val end: String)

    private val readWord = Runnable { readWord() }

    private var view: KeyboardView? = null

    /** Where the ABC key goes back to. */
    private var home = Layouts.letters

    override fun onCreate() {
        super.onCreate()
        // Settings deleted the file itself back then. Only a later clearing concerns this keyboard.
        cleared = prefs.cleared
    }

    override fun onCreateInputView(): View {
        window?.window?.navigationBarColor = getColorCompat(R.color.bg)
        return KeyboardView(this, ::onKey, ::onText, ::moveCursor, ::chooseKeyboard, { key ->
            view?.let { feedback.press(it, key) }
        }, ::onSuggestion).also { view = it }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val view = view ?: return
        view.enterIcon = enterIcon(info)
        feedback.vibrate = prefs.vibrate
        feedback.sound = prefs.sound
        view.previews = prefs.previews && !Fields.isPassword(info.inputType)
        startWords(info)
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

    private fun startWords(info: EditorInfo) {
        suggests = prefs.suggestions && Fields.wantsSuggestions(info.inputType)
        corrects = suggests && prefs.correction && Fields.wantsCorrection(info.inputType)
        learns = suggests && prefs.learning &&
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0
        if (cleared != prefs.cleared) {
            cleared = prefs.cleared
            rejected.clear()
            words.clearLearned()
        }
        view?.showBar = suggests
        undo = null
        spaceAdded = false
        setWord("")
        if (suggests) {
            words.prepare()
            main.post(readWord)
        }
    }

    override fun onDestroy() {
        main.removeCallbacks(readWord)
        words.close()
        super.onDestroy()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        main.removeCallbacks(readWord)
        setWord("")
        view?.releaseAll()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (suggests) {
            // Our own typing ends up here too. Look at the text only when it has settled.
            main.removeCallbacks(readWord)
            main.postDelayed(readWord, SETTLED_MS)
        }
        updateShift()
    }

    /** The space above the keys is see-through: the app reaches down to the keys and gets the touches. */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val view = view ?: return
        if (!view.isShown) return
        val place = IntArray(2)
        view.getLocationInWindow(place)
        outInsets.contentTopInsets = place[1] + view.seeThrough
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
                finishWord(" ")
                shift.typed()
                updateShift()
            }
            KeyType.SHIFT -> {
                shift.tap(SystemClock.uptimeMillis())
                view?.shift = shift.state
            }
            KeyType.BACKSPACE -> backspace()
            KeyType.ENTER -> {
                if (learns && word.isNotEmpty()) words.finished(word)
                forgetWord()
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
        if (suggests && Typing.endsWord(text)) {
            finishWord(text)
        } else {
            currentInputConnection?.commitText(text, 1)
            undo = null
            spaceAdded = false
            lastKey = SystemClock.uptimeMillis()
            // Words start with a letter; anything else ends them.
            val goesOn = text.all { Typing.isWordChar(it) } && (word.isNotEmpty() || text[0].isLetter())
            setWord(if (suggests && goesOn) word + text else "")
        }
        shift.typed()
        view?.shift = shift.state
    }

    // --- Words --------------------------------------------------------------

    private fun setWord(next: String) {
        word = next
        if (suggests) words.ask(next) else view?.suggestions = Suggestions.NONE
    }

    private fun forgetWord() {
        undo = null
        spaceAdded = false
        lastKey = SystemClock.uptimeMillis()
        setWord("")
    }

    /** Asks the app which word the cursor stands at: after a tap in the text, or its own changes. */
    private fun readWord() {
        if (!suggests) return
        val wait = lastKey + SETTLED_MS - SystemClock.uptimeMillis()
        if (wait > 0) {
            main.removeCallbacks(readWord)
            main.postDelayed(readWord, wait)
            return
        }
        val input = currentInputConnection ?: return
        val before = input.getTextBeforeCursor(Suggester.MAX_TYPED + 2, 0) ?: return
        val now = if (input.getSelectedText(0).isNullOrEmpty()) {
            Typing.wordAt(before, input.getTextAfterCursor(1, 0) ?: "")
        } else ""
        if (now != word) setWord(now)
    }

    /** [end] ends the word: corrects it if that is called for, and learns it if not. */
    private fun finishWord(end: String) {
        val input = currentInputConnection ?: return
        val typed = word
        val addedSpace = spaceAdded
        forgetWord()
        if (addedSpace && end != " " && input.getTextBeforeCursor(1, 0)?.toString() == " ") {
            // "word ," becomes "word,"
            input.beginBatchEdit()
            input.deleteSurroundingText(1, 0)
            input.commitText(end, 1)
            input.endBatchEdit()
            return
        }
        val fix = if (corrects && typed.isNotEmpty() && typed.lowercase() !in rejected) correctionFor(typed) else null
        // Only when the app's text really ends with the word: it may have changed meanwhile.
        if (fix != null && standsAt(typed)) {
            replace(typed.length, fix + end)
            undo = Correction(typed, fix, end)
            return
        }
        input.commitText(end, 1)
        if (learns && typed.isNotEmpty()) words.finished(typed)
    }

    private fun correctionFor(typed: String): String? {
        val shown = view?.suggestions
        return (if (shown?.typed == typed) shown else words.now(typed)).correction
    }

    /** True when the cursor is at the end of exactly this word in the app's text. */
    private fun standsAt(word: String): Boolean {
        val input = currentInputConnection ?: return false
        val before = input.getTextBeforeCursor(word.length + 1, 0) ?: return false
        return input.getSelectedText(0).isNullOrEmpty() &&
            Typing.wordAt(before, input.getTextAfterCursor(1, 0) ?: "") == word
    }

    private fun endsWith(text: String): Boolean {
        val before = currentInputConnection?.getTextBeforeCursor(text.length + 1, 0) ?: return false
        if (!before.endsWith(text)) return false
        return before.length == text.length || !Typing.isWordChar(before[0])
    }

    private fun replace(length: Int, text: String) {
        val input = currentInputConnection ?: return
        input.beginBatchEdit()
        input.deleteSurroundingText(length, 0)
        input.commitText(text, 1)
        input.endBatchEdit()
    }

    private fun backspace() {
        val last = undo
        undo = null
        spaceAdded = false
        lastKey = SystemClock.uptimeMillis()
        if (last != null && endsWith(last.word + last.end)) {
            replace(last.word.length + last.end.length, last.typed)
            rejected.add(last.typed.lowercase())
            if (learns) words.chosen(last.typed)
            setWord(last.typed)
            return
        }
        // The app deletes: it knows its selection, and what counts as one emoji.
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        if (word.isNotEmpty()) setWord(word.dropLast(1))
    }

    /** A word on the bar was tapped. */
    private fun onSuggestion(index: Int) {
        val result = view?.suggestions ?: return
        val chosen = result.shown.getOrNull(index)?.takeIf { it.isNotEmpty() } ?: return
        if (result.typed != word || !standsAt(word)) {
            readWord()
            return
        }
        if (chosen == word) {
            currentInputConnection?.commitText(" ", 1)
            if (learns) words.chosen(chosen)
            rejected.add(chosen.lowercase())
        } else {
            replace(word.length, "$chosen ")
        }
        forgetWord()
        spaceAdded = true
        shift.typed()
        updateShift()
    }

    /** Moves the cursor one place per step, to the right when [steps] is positive. */
    private fun moveCursor(steps: Int) {
        val right = steps > 0
        forgetWord()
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

    private companion object {
        /** How long after a key press the app's text is taken as settled. */
        const val SETTLED_MS = 120L
    }
}
