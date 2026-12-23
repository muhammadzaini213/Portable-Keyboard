package id.portablekeyboard.app

import android.app.KeyguardManager
import android.content.ClipboardManager
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.Toast
import id.portablekeyboard.plugin.Api
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelHost
import java.util.concurrent.Executors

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

    /** The word that was just swiped, while the bar shows what else it may have been. */
    private var swiped: Swiped? = null

    /** [space]: one was put before it. [words]: what it may have been, this one included. */
    private class Swiped(val word: String, val space: Boolean, val words: List<String>)

    private class Correction(val typed: String, val word: String, val end: String)

    private val readWord = Runnable { readWord() }

    private var view: KeyboardView? = null

    /** The view has not shown a page yet: a turned phone makes a new one. */
    private var isNew = false

    private val background = Executors.newSingleThreadExecutor()
    private val loader by lazy { PluginLoader(this) }
    private var plugins = Found()

    /** The language plugin in use, or null for Indonesian and English. */
    private var language: Language? = null

    /** The plugins that are on. [Language] objects are kept while their package stays the same. */
    private data class Found(
        val emoji: Boolean = false,
        val clipboard: Boolean = false,
        val swipe: Boolean = false,
        val languages: List<Language> = emptyList(),
    )

    /** Only for the background thread: package and version to language. */
    private val readLanguages = HashMap<String, Language?>()

    private val clipboard by lazy { getSystemService(CLIPBOARD_SERVICE) as ClipboardManager }
    private var skippedCopy: Int? = null
    private val onCopy = ClipboardManager.OnPrimaryClipChangedListener { copied(now = true) }
    private val letterPages = HashMap<List<Any?>, KeyboardLayout>()

    /** Holds an open plugin panel, above every row but the last. */
    private var panelFrame: FrameLayout? = null
    private var panel: Panel? = null

    /** Where the ABC key goes back to. */
    private var home = Layouts.letters

    override fun onCreate() {
        super.onCreate()
        // Settings deleted the file itself back then. Only a later clearing concerns this keyboard.
        cleared = prefs.cleared
        PluginGuard.watch(this)
        findPlugins()
    }

    override fun onCreateInputView(): View {
        closePanel() // a turned phone asks for new views
        val palette = Palette.of(this)
        navigationBar(palette)
        val view = KeyboardView(this, ::onKey, ::onText, ::moveCursor, ::chooseKeyboard, { key ->
            view?.let { feedback.press(it, key) }
        }, ::onSuggestion, ::useSide, ::onSwipe, palette)
        this.view = view
        isNew = true
        val frame = FrameLayout(this).apply {
            setBackgroundColor(palette.bg)
            isClickable = true // no touch falls through to the keys
            visibility = View.GONE
        }
        panelFrame = frame
        return FrameLayout(this).apply {
            addView(view, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(frame, FrameLayout.LayoutParams(MATCH_PARENT, 0))
        }
    }

    @Suppress("DEPRECATION") // the new way needs Android 11
    private fun navigationBar(palette: Palette) {
        val window = window?.window ?: return
        // Before Android 8 its buttons are always white.
        window.navigationBarColor = if (palette.isLight && Build.VERSION.SDK_INT < 26) Palette.DARK.bg else palette.bg
        if (Build.VERSION.SDK_INT < 26) return
        val old = window.decorView.systemUiVisibility
        val light = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.decorView.systemUiVisibility = if (palette.isLight) old or light else old and light.inv()
    }

    private val isLandscape get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /** One-handed on this side from now on, or full width again. Kept for this way of holding the phone. */
    private fun useSide(side: Side) {
        prefs.setSide(isLandscape, side)
        closePanel()
        view?.side = side
        showHome()
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Another theme was chosen, or the phone went dark.
        if (view != null && view?.palette !== Palette.of(this)) setInputView(onCreateInputView())
        val view = view ?: return
        view.side = prefs.side(isLandscape)
        view.heightPercent = prefs.height(isLandscape)
        view.hideLetters = Fields.isPassword(info.inputType) && !speaksPasswords()
        view.enterIcon = enterIcon(info)
        feedback.vibrate = prefs.vibrate
        feedback.sound = prefs.sound
        view.previews = prefs.previews && !Fields.isPassword(info.inputType)
        startWords(info)
        // The same field restarting (an app changed its text) must not close the symbol page.
        if (restarting && !isNew) {
            updateShift()
            return
        }
        isNew = false
        closePanel()
        view.releaseAll()
        shift.reset()
        home = homeOf(info)
        view.layout = home
        showSpace()
        updateShift()
        loader.recheck()
        findPlugins()
    }

    /**
     * Until Android 7 one setting for the whole phone said whether passwords may be spoken without
     * headphones. Since then the screen reader decides, and has to be told everything.
     */
    @Suppress("DEPRECATION")
    private fun speaksPasswords(): Boolean {
        if (Build.VERSION.SDK_INT >= 26) return true
        if (Settings.Secure.getInt(contentResolver, Settings.Secure.ACCESSIBILITY_SPEAK_PASSWORD, 0) != 0) return true
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        return audio.isWiredHeadsetOn || audio.isBluetoothA2dpOn
    }

    private fun homeOf(info: EditorInfo): KeyboardLayout {
        val layout = Fields.layout(info.inputType)
        if (!layout.hasLetters) return layout
        val alphabet = language?.alphabet ?: Layouts.latin
        val left = if (layout === Layouts.email) "@" else if (layout === Layouts.url) "/" else ","
        val emoji = plugins.emoji && layout === Layouts.letters && !Fields.isPassword(info.inputType)
        val more = plugins.languages.isNotEmpty()
        val wide = view?.let { it.isTablet && it.side == Side.FULL } == true
        return letterPages.getOrPut(listOf(alphabet, left, emoji, more, wide)) {
            if (wide) Layouts.tablet(alphabet, left, emoji, more) else Layouts.letters(alphabet, left, emoji, more)
        }
    }

    private val isLocked get() = (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

    /** The bar is there for suggestions, and for the clipboard sign. */
    private fun showBar(info: EditorInfo) {
        val view = view ?: return
        view.showClipboard = plugins.clipboard && !Fields.isPassword(info.inputType) && !isLocked
        view.swiping = plugins.swipe && Fields.wantsSuggestions(info.inputType)
        view.showBar = suggests || view.showClipboard || view.swiping
    }

    /** Plugins come and go while the keyboard runs. Looked up aside, so opening never waits. */
    private fun findPlugins() {
        background.execute {
            val on = Plugins(this).scan().filter { it.status == PluginStatus.ON }
            val found = Found(
                emoji = on.any { it.packageName == Plugins.EMOJI && it.kind == Api.KIND_PANEL },
                clipboard = on.any { it.packageName == Plugins.CLIPBOARD && it.kind == Api.KIND_PANEL },
                swipe = on.any { it.packageName == Plugins.SWIPE && it.kind == Api.KIND_SWIPE },
                languages = on.filter { it.packageName.startsWith(Plugins.LANGUAGE) && it.kind == Api.KIND_LANGUAGE }
                    .mapNotNull { readLanguages.getOrPut("${it.packageName}:${it.versionCode}") { Language.read(this, it) } },
            )
            main.post { usePlugins(found) }
            // Before the first unlock every plugin seems to be missing.
            if (WordStore.unlocked(this)) Plugins.tidy(this)
        }
    }

    private fun usePlugins(found: Found) {
        if (plugins == found) return
        if (plugins.clipboard != found.clipboard) {
            if (found.clipboard) clipboard.addPrimaryClipChangedListener(onCopy)
            else clipboard.removePrimaryClipChangedListener(onCopy)
        }
        plugins = found
        val now = found.languages.find { it.packageName == prefs.typing }
        if (now !== language) {
            language = now
            words.use(now)
        }
        showHome()
    }

    /** Brings the letter page and the bar in line with the plugins and the language. */
    private fun showHome() {
        showSpace()
        val info = currentInputEditorInfo ?: return
        val old = home
        home = homeOf(info)
        if (view?.layout === old) showPage(home)
        showBar(info)
    }

    private fun showSpace() {
        view?.spaceLabel = if (plugins.languages.isEmpty()) "" else language?.alphabet?.name ?: "ID · EN"
    }

    private fun nextLanguage() {
        val all = listOf(null) + plugins.languages
        language = all[(all.indexOf(language) + 1) % all.size]
        prefs.typing = language?.packageName.orEmpty()
        words.use(language)
        showHome()
        setWord(word) // the word so far may mean something else now
    }

    /** Hands what is on the clipboard to the Clipboard plugin. [now]: it was copied this moment. */
    private fun copied(now: Boolean) {
        val host = Host(Plugins.CLIPBOARD)
        val clip = try {
            clipboard.primaryClip
        } catch (e: RuntimeException) {
            null // too large, or not allowed right now
        } ?: return
        if (clip.itemCount == 0 || Clips.isSensitive(clip.description)) return
        val text = clip.getItemAt(0).text?.toString() ?: return // a picture or a file
        if (!Clips.worthKeeping(text)) return
        // Copied while a private field was open. It stays on the clipboard, so it is remembered as skipped.
        if (now) skippedCopy = if (isInputViewShown && host.isPrivate()) text.hashCode() else null
        if (skippedCopy == text.hashCode()) return
        val time = if (Build.VERSION.SDK_INT >= 26) clip.description.timestamp else 0
        val known = if (time == 0L && now) System.currentTimeMillis() else time
        if (!loader.copied(Plugins.CLIPBOARD, host, text, known)) usePlugins(plugins.copy(clipboard = false))
    }

    private fun startWords(info: EditorInfo) {
        suggests = prefs.suggestions && Fields.wantsSuggestions(info.inputType)
        corrects = suggests && prefs.correction && Fields.wantsCorrection(info.inputType)
        words.locked = isLocked
        learns = suggests && prefs.learning && !words.locked &&
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0
        if (cleared != prefs.cleared) {
            cleared = prefs.cleared
            rejected.clear()
            words.clearLearned()
        }
        showBar(info)
        undo = null
        spaceAdded = false
        setWord("")
        words.prepare()
        if (suggests) main.post(readWord)
    }

    override fun onDestroy() {
        closePanel()
        main.removeCallbacks(readWord)
        background.shutdown()
        clipboard.removePrimaryClipChangedListener(onCopy)
        words.close()
        loader.close()
        super.onDestroy()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        main.removeCallbacks(readWord)
        setWord("")
        closePanel()
        view?.releaseAll()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (suggests || swiped != null) {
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
            KeyType.LETTERS -> {
                closePanel()
                showPage(home)
            }
            KeyType.EMOJI -> openPanel(Plugins.EMOJI)
            KeyType.LANGUAGE -> nextLanguage()
        }
    }

    private fun onText(text: String) {
        if (suggests && Typing.endsWord(text)) {
            finishWord(text)
        } else {
            // A swiped word is complete, so a letter begins the next one.
            val space = text[0].isLetterOrDigit() && swiped?.let { endsWith(it.word) } == true
            currentInputConnection?.commitText(if (space) " $text" else text, 1)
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

    /** A key event is still on its way through the app. */
    private var keySent = false

    private fun sendKey(code: Int) {
        sendDownUpKeyEvents(code)
        keySent = true
    }

    /**
     * The app puts a key event at the end of its queue once more, so text sent right after it would
     * overtake it. The first answer comes when the event is in that queue, the second when it is done.
     */
    override fun getCurrentInputConnection(): InputConnection? {
        val input = super.getCurrentInputConnection()
        if (keySent) {
            keySent = false
            repeat(2) { input?.getTextBeforeCursor(1, 0) }
        }
        return input
    }

    // --- Words --------------------------------------------------------------

    private fun setWord(next: String) {
        word = next
        swiped = null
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
        if (!suggests && swiped == null) return
        val wait = lastKey + SETTLED_MS - SystemClock.uptimeMillis()
        if (wait > 0) {
            main.removeCallbacks(readWord)
            main.postDelayed(readWord, wait)
            return
        }
        val now = wordInText() ?: return
        if (now == swiped?.word) return
        if (now != word || swiped != null) setWord(now)
    }

    /** The word that ends at the cursor in the app's text, or null when the app does not say. */
    private fun wordInText(): String? {
        val input = currentInputConnection ?: return null
        val before = input.getTextBeforeCursor(Suggester.MAX_TYPED + 2, 0) ?: return null
        if (!input.getSelectedText(0).isNullOrEmpty()) return ""
        return Typing.wordAt(before, input.getTextAfterCursor(1, 0) ?: "")
    }

    /** [end] ends the word: corrects it if that is called for, and learns it if not. */
    private fun finishWord(end: String) {
        val input = currentInputConnection ?: return
        // From the app itself: it may have restarted the field in the middle of the word.
        val typed = if (suggests) wordInText() ?: "" else ""
        val addedSpace = spaceAdded
        val asIs = swiped != null // picked from the dictionaries
        forgetWord()
        if (addedSpace && end != " " && input.getTextBeforeCursor(1, 0)?.toString() == " ") {
            // "word ," becomes "word,"
            input.beginBatchEdit()
            input.deleteSurroundingText(1, 0)
            input.commitText(end, 1)
            input.endBatchEdit()
            return
        }
        val fix = if (corrects && !asIs && typed.isNotEmpty() && typed.lowercase() !in rejected) correctionFor(typed) else null
        if (fix != null) {
            replace(typed.length, fix + end)
            undo = Correction(typed, fix, end)
            return
        }
        input.commitText(end, 1)
        if (learns && typed.isNotEmpty()) words.finished(typed)
    }

    private fun reject(word: String) {
        if (rejected.size >= MOST_REJECTED) rejected.clear()
        rejected.add(word.lowercase())
    }

    private fun correctionFor(typed: String): String? {
        val shown = view?.suggestions
        return (if (shown?.typed == typed) shown else words.now(typed)).correction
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
        val wrong = swiped
        if (wrong != null && endsWith(wrong.word)) {
            currentInputConnection?.deleteSurroundingText(wrong.word.length + if (wrong.space) 1 else 0, 0)
            forgetWord()
            return
        }
        val last = undo
        undo = null
        spaceAdded = false
        lastKey = SystemClock.uptimeMillis()
        if (last != null && endsWith(last.word + last.end)) {
            replace(last.word.length + last.end.length, last.typed)
            reject(last.typed)
            if (learns) words.chosen(last.typed)
            setWord(last.typed)
            return
        }
        // The app deletes: it knows its selection, and what counts as one emoji.
        sendKey(KeyEvent.KEYCODE_DEL)
        if (word.isNotEmpty()) setWord(word.dropLast(1))
    }

    /** A word on the bar was tapped. */
    private fun onSuggestion(index: Int) {
        if (index == KeyboardView.CLIPBOARD) {
            copied(now = false)
            if (plugins.clipboard) openPanel(Plugins.CLIPBOARD)
            return
        }
        val result = view?.suggestions ?: return
        val chosen = result.shown.getOrNull(index)?.takeIf { it.isNotEmpty() } ?: return
        swiped?.let { old ->
            if (chosen != old.word && endsWith(old.word)) {
                replace(old.word.length, chosen)
                showSwiped(Swiped(chosen, old.space, old.words))
            }
            return
        }
        if (result.typed != word || wordInText() != word) {
            readWord()
            return
        }
        if (chosen == word) {
            currentInputConnection?.commitText(" ", 1)
            if (learns) words.chosen(chosen)
            reject(chosen)
        } else {
            replace(word.length, "$chosen ")
        }
        forgetWord()
        spaceAdded = true
        shift.typed()
        updateShift()
    }

    // --- Swipes -------------------------------------------------------------

    /** Types the word of a swipe. False when there is none. */
    private fun onSwipe(swipe: KeyboardView.Swipe): Boolean {
        val input = currentInputConnection ?: return false
        val files = words.files ?: return false
        var found = emptyArray<String>()
        val worked = loader.swipe(Plugins.SWIPE) {
            found = it.read(files, words.learned(), swipe.letters, swipe.keyX, swipe.keyY, swipe.x, swipe.y)
        }
        if (!worked) {
            usePlugins(plugins.copy(swipe = false))
            Toast.makeText(this, R.string.plugin_failed, Toast.LENGTH_LONG).show()
        }
        if (found.isEmpty()) return false
        // Letters typed before belong to another word.
        if (word.isNotEmpty()) finishWord(" ")
        input.beginBatchEdit()
        val space = Typing.needsSpace(input.getTextBeforeCursor(1, 0) ?: "")
        if (space) {
            input.commitText(" ", 1)
            updateShift() // after "." the space makes it a new sentence
        }
        val shown = found.map {
            when (shift.state) {
                Shift.State.OFF -> it
                Shift.State.ONCE -> it.replaceFirstChar { c -> c.uppercaseChar() }
                Shift.State.LOCKED -> it.uppercase()
            }
        }.distinct()
        input.commitText(shown[0], 1)
        input.endBatchEdit()
        forgetWord()
        showSwiped(Swiped(shown[0], space, shown))
        shift.typed()
        updateShift()
        return true
    }

    /** The word in the middle of the bar, what else it may have been beside it. */
    private fun showSwiped(now: Swiped) {
        swiped = now
        lastKey = SystemClock.uptimeMillis()
        val others = now.words - now.word
        view?.suggestions = Suggestions(now.word, listOf(others.getOrElse(0) { "" }, now.word, others.getOrElse(1) { "" }), null)
    }

    // --- Plugin panels ------------------------------------------------------

    private fun openPanel(plugin: String) {
        val view = view ?: return
        val frame = panelFrame ?: return
        closePanel()
        forgetWord()
        PluginGuard.open = plugin
        val opened = loader.open(plugin, Host(plugin)) { panel ->
            frame.addView(panel.view(), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            this.panel = panel
        }
        if (!opened) {
            panel = null
            closePanel()
            usePlugins(if (plugin == Plugins.EMOJI) plugins.copy(emoji = false) else plugins.copy(clipboard = false))
            Toast.makeText(this, R.string.plugin_failed, Toast.LENGTH_LONG).show()
            return
        }
        showPage(Layouts.panel)
        frame.layoutParams = FrameLayout.LayoutParams(view.keysWidth, view.panelHeight, Gravity.TOP or Gravity.LEFT).apply {
            topMargin = view.seeThrough
            leftMargin = view.keysLeft
        }
        frame.visibility = View.VISIBLE
    }

    private fun closePanel() {
        val old = panel
        panel = null
        val plugin = PluginGuard.open
        if (old != null && plugin != null) loader.close(plugin, old)
        panelFrame?.removeAllViews()
        panelFrame?.visibility = View.GONE
        PluginGuard.open = null
        if (view?.layout === Layouts.panel) showPage(home)
    }

    private inner class Host(private val plugin: String) : PanelHost {
        override fun type(text: String) {
            if (panel == null) return // closed already
            currentInputConnection?.commitText(text, 1)
            forgetWord()
            view?.let { feedback.press(it, KeyType.TEXT) }
        }

        override fun isPrivate(): Boolean {
            val info = currentInputEditorInfo ?: return true
            return Fields.isPassword(info.inputType) ||
                info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        }

        override fun storage() = Plugins.storage(this@KeyboardService, plugin)

        override fun color(which: Int): Int = (view?.palette ?: Palette.GOLD).run { when (which) {
            Api.COLOR_BACKGROUND -> bg
            Api.COLOR_KEY -> panel2
            Api.COLOR_PRESSED -> pressed
            Api.COLOR_MUTED -> muted
            Api.COLOR_ACCENT -> accent
            else -> text
        } }
    }

    /** Moves the cursor one place per step, to the right when [steps] is positive. */
    private fun moveCursor(steps: Int) {
        val right = steps > 0
        forgetWord()
        repeat(Math.abs(steps)) {
            // At the end of the text an arrow key would jump to another field.
            if (!canMove(right)) return
            // Arrow keys, because the app knows its emoji and its right-to-left text.
            sendKey(if (right) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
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
            else -> sendKey(KeyEvent.KEYCODE_ENTER)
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
        const val MOST_REJECTED = 200
    }
}
