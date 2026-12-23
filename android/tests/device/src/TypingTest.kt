package id.portablekeyboard.test

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.app.KeyguardManager
import android.app.UiAutomation
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.PersistableBundle
import android.os.SystemClock
import android.text.Editable
import android.text.InputType.*
import android.text.TextWatcher
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import id.portablekeyboard.app.Alphabet
import id.portablekeyboard.app.Dictionary
import id.portablekeyboard.app.Key
import id.portablekeyboard.app.KeyType
import id.portablekeyboard.app.KeyboardLayout
import id.portablekeyboard.app.Layouts
import id.portablekeyboard.app.Side
import id.portablekeyboard.app.Suggester
import java.io.File
import java.util.Locale

/** KeyboardView.OVERHANG_DP: the see-through space above the keys. */
private const val OVERHANG_DP = 56
private const val BAR_DP = 42

private const val GRIN = "\uD83D\uDE00"
private const val GRIN_EYES = "\uD83D\uDE03"
private const val HAND = "\uD83D\uDC4B"

/** Types with real touches on the real keyboard, and reads what arrives in an app. */
class TypingTest : Instrumentation() {
    private lateinit var activity: FieldActivity
    private var suite = ""
    private var arguments: Bundle? = null
    private val emojiPage = Layouts.letters(Layouts.latin, emoji = true)
    private val board = Rect()
    private var page = Layouts.letters
    private var failed = 0
    private var ran = 0
    private var chat: Array<String>? = null

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        this.arguments = arguments
        suite = arguments?.getString("suite") ?: "typing"
        start()
    }

    override fun onStart() {
        super.onStart()
        uiAutomation.serviceInfo = uiAutomation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        when (suite) {
            "typing" -> typing()
            "no-emoji" -> noEmoji()
            "crash" -> crash()
            "emoji" -> emoji()
            "language" -> language()
            "clipboard" -> clipboard()
            "access" -> access()
            "hand" -> hand()
            "locked" -> locked()
            "latency" -> latency()
            "swipe" -> swipe()
            "guide", "guide-plugins", "guide-look" -> guide(suite, arguments!!.getString("lang")!! == "id")
            "small", "tablet", "tablet-landscape" -> screen(suite)
            "theme" -> theme(arguments!!.getString("name")!!, arguments!!.getString("color")!!)
            else -> throw IllegalArgumentException(suite)
        }
        finish(if (failed == 0) Activity.RESULT_OK else 1, Bundle().apply {
            putString("summary", "${ran - failed} of $ran passed")
            putString("result", if (failed == 0) "PASSED" else "FAILED")
        })
    }

    // --- Plugins: run.sh installs a different one before each of these ----------

    /** No usable plugin: where its key would be, there is the space bar. */
    private fun noEmoji() = test("no emoji key") {
        type("a"); tapEmoji(); type("b"); expect("a b")
        screenshot("no-emoji")
    }

    private fun crash() {
        test("a crashing plugin ends the keyboard") {
            page = emojiPage
            waitForPlugin(); type("a"); tapEmoji(); page = Layouts.panel
            SystemClock.sleep(500)
            // Its error is thrown under this tap. Android then starts the keyboard again.
            touch(board.exactCenterX(), board.top + board.height() / 3f)
            SystemClock.sleep(3000)
            closeErrorDialog()
        }
        test("the keyboard is back without it") {
            type("a"); tapEmoji(); type("b"); expect("a b")
        }
    }

    private fun emoji() {
        val density = targetContext.resources.displayMetrics.density
        val columns = Math.max(6, targetContext.resources.displayMetrics.widthPixels / (44 * density).toInt())
        val top = { board.top - BAR_DP * density }
        // The panel: 40 dp of tabs, then cells of 44 dp.
        fun cell(index: Int, ms: Long = 20) = touch(board.left + (index + 0.5f) * board.width() / columns, top() + 62 * density, ms)
        fun tab(index: Int) = touch(board.left + (index + 0.5f) * board.width() / 10, top() + 20 * density)
        fun open() { tapEmoji(); page = Layouts.panel; SystemClock.sleep(700) }
        fun letters() { tap(key(KeyType.LETTERS)); page = emojiPage; SystemClock.sleep(200) }

        test("emoji", TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE) {
            page = emojiPage
            waitForPlugin(); screenshot("emoji-key")
            type("a"); open()
            SystemClock.sleep(3000) // the first time it checks every emoji
            screenshot("emoji")
            cell(0); expect("a$GRIN"); cell(1); expect("a$GRIN$GRIN_EYES")
            tap(key(KeyType.BACKSPACE)); expect("a$GRIN")
            tap(key(KeyType.SPACE)); expect("a$GRIN ")
            letters(); type("b"); expect("a$GRIN b")
            // The one used last comes first now.
            open(); screenshot("emoji-recent"); cell(0); expect("a$GRIN b$GRIN_EYES")
        }
        test("emoji categories and skin tones") {
            page = emojiPage
            waitForPlugin(); open(); tab(2); SystemClock.sleep(500)
            cell(0, ms = 900); SystemClock.sleep(300); screenshot("emoji-tones")
            if (Build.VERSION.SDK_INT >= 24) {
                // The second place in the row of tones that covers the tabs.
                touch(board.left + 1.5f * board.width() / 6, top() + 20 * density)
                expect("$HAND\uD83C\uDFFB")
            }
            tab(9); SystemClock.sleep(500); screenshot("emoji-flags")
        }
        test("emoji in a private field are not remembered", TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) {
            page = emojiPage
            waitForPlugin(); open(); tab(4); SystemClock.sleep(500)
            cell(0); until("an emoji") { text().isNotEmpty() }
        }
        test("no emoji key for a password", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD) {
            SystemClock.sleep(500); type("a"); tapEmoji(); type("b"); expect("a b")
        }
    }

    /** With the Emoji plugin installed too. */
    private fun language() {
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        val file = targetContext.createPackageContext("id.portablekeyboard.app.plugin.lang.es", 0).assets.open("layout.txt")
        val latin = Layouts.letters(Layouts.latin, emoji = true, language = true)
        val spanish = Layouts.letters(Alphabet.read(file.bufferedReader().readLines())!!, emoji = true, language = true)
        fun next(to: KeyboardLayout) { tap(key(KeyType.LANGUAGE)); page = to; SystemClock.sleep(700) }

        test("changing the language", message) {
            page = latin
            waitForPlugin(); screenshot("language-latin")
            type("becuase "); expect("because ")
            next(spanish); type("ñ"); expect("because ñ"); set("", 0, 0)
            type("tambie"); SystemClock.sleep(400); screenshot("language-spanish")
            type("n "); expect("también ")
            next(latin); type("becuase "); expect("también because ")
        }
        test("the language stays", message) {
            page = latin
            waitForPlugin(); next(spanish); type("manana "); expect("mañana ")
        }
        test("in another field too") {
            page = spanish
            waitForPlugin(); type("ñ"); expect("ñ")
        }
        test("and after symbols") {
            page = spanish
            waitForPlugin(); tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            tap(key(KeyType.LETTERS)); page = spanish
            type("ñ"); expect("ñ")
        }
    }

    private fun clipboard() {
        val density = targetContext.resources.displayMetrics.density
        val top = { board.top - BAR_DP * density }
        fun sign() = touch(board.left + 28 * density, top() + 21 * density)
        fun open() { page = Layouts.panel; sign(); SystemClock.sleep(700) }
        fun close() { tap(key(KeyType.LETTERS)); page = Layouts.letters; SystemClock.sleep(200) }
        // 40 dp of title, then rows of 44 dp. At the right end of each: pin, delete.
        fun row(index: Int, fromRight: Int = 200) = touch(board.right - fromRight * density, top() + (62 + 44 * index) * density)
        fun copy(text: String, sensitive: Boolean = false) {
            runOnMainSync {
                val clip = ClipData.newPlainText("test", text)
                if (sensitive && Build.VERSION.SDK_INT >= 24) {
                    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                }
                (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
            }
            SystemClock.sleep(500)
        }

        test("clipboard history") {
            waitForPlugin(); screenshot("clipboard-sign")
            copy("halo klip"); open(); screenshot("clipboard"); row(0); expect("halo klip")
            close(); type("x"); expect("halo klipx"); set("", 0, 0)
        }
        if (Build.VERSION.SDK_INT >= 24) test("a password that was copied is left out") {
            waitForPlugin(); copy("sandi123", sensitive = true)
            open(); row(0); expect("halo klip")
        }
        test("a deleted text stays away") {
            waitForPlugin(); copy("hapus aku"); open(); row(0, fromRight = 22); SystemClock.sleep(300)
            close(); open(); row(0); expect("halo klip")
        }
        test("pin and clear") {
            waitForPlugin(); copy("satu"); copy("dua"); open()
            row(1, fromRight = 66); SystemClock.sleep(300); screenshot("clipboard-pinned")
            row(0); expect("satu"); row(1); expect("satudua")
            touch(board.right - 30 * density, top() + 20 * density); SystemClock.sleep(300) // Clear
            row(1); row(0); expect("satuduasatu")
        }
        test("copied in a private field", TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) {
            waitForPlugin(); copy("privat"); open(); row(1); row(0); expect("satu")
        }
        test("nor taken in later") {
            waitForPlugin(); open(); row(1); row(0); expect("satu")
        }
        test("no clipboard sign for a password", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD) {
            waitForPlugin(); type("a"); screenshot("clipboard-password"); expect("a")
        }
    }

    /** With the Swipe plugin installed. */
    private fun swipe() {
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        val sentences = message or TYPE_TEXT_FLAG_CAP_SENTENCES
        fun shown() = nodes().take(3).map { it.contentDescription.toString() }

        test("swiping words", message) {
            waitForPlugin(); type("saya "); SystemClock.sleep(1500) // the dictionaries are there
            swipe("selamat", picture = "swipe"); expect("saya selamat")
            SystemClock.sleep(600); screenshot("swipe-word") // the bar stays when the text has settled
            if (shown()[1] != "selamat" && shown()[0] != "selamat") throw AssertionError("the bar shows ${shown()}")
            swipe("pagi"); expect("saya selamat pagi")
            type(" "); swipe("dunia"); expect("saya selamat pagi dunia")
        }
        test("taps and swipes together", message) {
            waitForPlugin(); swipe("terima"); type("ka"); expect("terima ka")
            swipe("kasih"); expect("terima ka kasih")
            type(","); swipe("dunia"); type("."); expect("terima ka kasih, dunia.")
        }
        test("Backspace takes back the whole word", message) {
            waitForPlugin(); swipe("selamat"); swipe("pagi"); tap(key(KeyType.BACKSPACE)); expect("selamat")
            // Only the last one: after that Backspace is what it always is.
            tap(key(KeyType.BACKSPACE)); expect("selama")
        }
        test("another word from the bar", message) {
            waitForPlugin(); swipe("makan"); expect("makan"); SystemClock.sleep(500)
            val bar = shown()
            if (bar[1] != "makan" || bar[0].length < 2) throw AssertionError("the bar shows $bar")
            suggestion(0); expect(bar[0]); suggestion(0); expect("makan")
            swipe("pagi"); expect("makan pagi")
        }
        test("swiping with capitals", sentences) {
            waitForPlugin(); SystemClock.sleep(300); swipe("selamat"); expect("Selamat"); swipe("pagi"); expect("Selamat pagi")
            type("."); swipe("dunia"); expect("Selamat pagi. Dunia")
        }
        test("a tap before the swiping finger is lifted", message) {
            waitForPlugin(); swipe("selamat", then = key("a")); expect("selamat a")
        }
        test("a learned word", message) {
            waitForPlugin(); type("qzpk"); SystemClock.sleep(600); suggestion(0); expect("qzpk ")
            SystemClock.sleep(300); swipe("qzpk"); expect("qzpk qzpk")
        }
        test("long presses still work", message) {
            waitForPlugin(); slide(key("e"), key("r"), wait = 600); until("an accent") { text().length == 1 && text()[0] !in 'a'..'z' }
        }
        test("no swipes in a password", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD) {
            waitForPlugin(); swipe("selamat"); expect("t"); swipe("pagi"); expect("ti")
        }
        test("a word arrives in time", message) {
            waitForPlugin(); swipe("saya"); expect("saya")
            val times = ArrayList<Double>()
            var arrived = 0L
            runOnMainSync {
                activity.field.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) { arrived = System.nanoTime() }
                })
            }
            for (word in "selamat pagi dunia hari ini kita belajar mengetik cepat dengan keyboard kecil yang ringan sekali".split(' ')) {
                var lifted = 0L
                arrived = 0
                swipe(word) { lifted = System.nanoTime() }
                until("a word") { arrived != 0L }
                times.add((arrived - lifted) / 1e6)
            }
            times.sort()
            report(String.format(Locale.ROOT, "measure swiped words: median %.1f ms, slowest %.1f ms (%d words): %s",
                times[times.size / 2], times.last(), times.size, text()))
            if (times[times.size / 2] > 150) throw AssertionError("too slow")
        }
    }

    /** Slides over the letters of [word] like a finger. [then] is tapped by another one before this is lifted. */
    private fun swipe(word: String, picture: String? = null, then: Key? = null, lift: () -> Unit = {}) {
        val keys = word.map { key("$it") }
        val start = SystemClock.uptimeMillis()
        val first = keys[0]
        send(start, MotionEvent.ACTION_DOWN, first)
        for ((from, to) in keys.zipWithNext()) for (i in 1..5) {
            SystemClock.sleep(8)
            send(start, MotionEvent.ACTION_MOVE, first,
                dx = x(from) + (x(to) - x(from)) * i / 5 - x(first), dy = y(from) + (y(to) - y(from)) * i / 5 - y(first))
        }
        picture?.let { screenshot(it) }
        if (then != null) {
            val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
            send(start, MotionEvent.ACTION_POINTER_DOWN or second, keys.last(), then)
            send(start, MotionEvent.ACTION_POINTER_UP or second, keys.last(), then)
        }
        lift()
        send(start, MotionEvent.ACTION_UP, keys.last())
        SystemClock.sleep(150)
    }

    /** Everything a screen reader sees on the keyboard. */
    private fun nodes(): List<AccessibilityNodeInfo> {
        for (window in uiAutomation.windows) {
            if (window.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue
            val view = find(window.root)?.takeIf { it.refresh() } ?: continue
            return (0 until view.childCount).mapNotNull { view.getChild(it) }
        }
        return emptyList()
    }

    /** After "typing", which taught the keyboard "tidqk". run.sh has locked the phone. */
    private fun locked() {
        fun offered() = nodes().any { it.contentDescription?.toString() == "tidqk" }
        fun isLocked() = (targetContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        test("no learned words on the lock screen", message) {
            if (!isLocked()) throw AssertionError("the phone is not locked")
            type("tidq"); SystemClock.sleep(1000); screenshot("locked")
            if (nodes().none { it.contentDescription?.toString() == "tidak" }) throw AssertionError("no suggestions at all")
            if (offered()) throw AssertionError("tidqk is offered")
        }
        shell("input keyevent 82"); shell("wm dismiss-keyguard"); SystemClock.sleep(2000)
        test("learned words after unlocking", message) {
            if (isLocked()) throw AssertionError("the phone is still locked")
            type("tidq"); until("tidqk on the bar") { offered() }
        }
    }

    /** How fast a letter arrives in the app, from lifting the finger. spec/REVIEW.md has the results. */
    private fun latency() {
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        var arrived = 0L
        fun watch() = runOnMainSync {
            activity.field.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { arrived = System.nanoTime() }
            })
        }
        /** Milliseconds from lifting the finger to the last change of the text. */
        fun time(key: Key): Double {
            val start = SystemClock.uptimeMillis()
            send(start, MotionEvent.ACTION_DOWN, key)
            SystemClock.sleep(60)
            arrived = 0
            val lift = System.nanoTime()
            send(start, MotionEvent.ACTION_UP, key)
            until("a letter") { arrived != 0L }
            SystemClock.sleep(90)
            return (arrived - lift) / 1e6
        }
        fun sum(name: String, times: List<Double>): Double {
            val sorted = times.sorted()
            val middle = sorted[sorted.size / 2]
            report(String.format(Locale.ROOT, "measure %s: median %.1f ms, 95%% within %.1f ms, slowest %.1f ms (%d keys)",
                name, middle, sorted[sorted.size * 95 / 100], sorted.last(), sorted.size))
            return middle
        }
        test("a letter arrives in time", message) {
            watch(); type("saya "); SystemClock.sleep(1000) // the dictionaries are there
            val letters = ArrayList<Double>(); val spaces = ArrayList<Double>()
            for (word in "selamat pagi dunia hari ini kita belajar mengetik cepat dengan keyboard kecil yagn ringan sekali".split(' ')) {
                for (c in word) letters.add(time(key("$c")))
                spaces.add(time(key(KeyType.SPACE)))
            }
            val plain = sum("letters", letters)
            sum("space, with the correction", spaces)
            if (plain > 100) throw AssertionError("too slow")
        }
        test("the keyboard opens in time", message) {
            val times = ArrayList<Double>()
            val manager = targetContext.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            fun shown() = uiAutomation.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
            repeat(10) {
                runOnMainSync { manager.hideSoftInputFromWindow(activity.field.windowToken, 0) }
                until("no keyboard") { !shown() }
                SystemClock.sleep(700)
                val start = System.nanoTime()
                runOnMainSync { manager.showSoftInput(activity.field, 0) }
                while (!shown()) { SystemClock.sleep(5); if (System.nanoTime() - start > 5e9) throw AssertionError("it did not open") }
                times.add((System.nanoTime() - start) / 1e6)
                SystemClock.sleep(700)
            }
            sum("opening again", times)
        }
        test("search speed") { speed() }
    }

    /** Pictures for the user guide (docs/user-guide/source). */
    private fun guide(part: String, id: Boolean) {
        fun t(en: String, indonesian: String) = if (id) indonesian else en
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE or TYPE_TEXT_FLAG_CAP_SENTENCES
        chat = if (id) arrayOf("Rani", "Tulis pesan", "Besok jadi ke pasar?", "Jadi, jam tujuh ya", "Oke. Mau titip apa?")
        else arrayOf("Rani", "Write a message", "Are we still going to the market?", "Yes, at seven", "Great. Do you need anything?")
        val sentence = t("some bread and cofee", "roti sama kopi, yagn")

        fun picture(name: String) { SystemClock.sleep(600); screenshot("guide-$name") }
        fun lower(text: String) { SystemClock.sleep(300); type(text.lowercase()) }
        when (part) {
            "guide-look" -> test("look", message) { lower(sentence); picture(arguments!!.getString("name")!!) }
            "guide" -> {
                test("typing", message) {
                    picture("empty"); lower(sentence); picture("suggestions"); type(" "); picture("corrected")
                }
                test("shift", message) {
                    tap(key(KeyType.SHIFT)); tap(key(KeyType.SHIFT), quick = true); tap(key(KeyType.SHIFT)); picture("caps")
                }
                test("symbols", message) {
                    tap(key(KeyType.SYMBOLS)); page = Layouts.symbols; picture("symbols")
                    tap(key(KeyType.MORE_SYMBOLS)); page = Layouts.moreSymbols; picture("more-symbols")
                    tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
                    tap(key(KeyType.NUMPAD)); page = Layouts.numpad; picture("numpad")
                }
                test("long press", message) { lower("a"); slide(key("e"), key("r"), wait = 600, picture = "guide-long-press") }
                test("number", TYPE_CLASS_NUMBER) { page = Layouts.number; picture("number") }
                test("email", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_EMAIL_ADDRESS) { page = Layouts.email; picture("email") }
                test("one hand", message) {
                    hold(key(KeyType.ENTER), 1000); SystemClock.sleep(500); picture("hand")
                    findKeyboard()
                    board.left = board.right - Math.min(board.width() * 0.8f, 400 * targetContext.resources.displayMetrics.density).toInt()
                    hold(key(KeyType.ENTER), 1000)
                }
            }
            "guide-plugins" -> {
                val more = Layouts.letters(Layouts.latin, emoji = true, language = true)
                val top = { board.top - BAR_DP * targetContext.resources.displayMetrics.density }
                val density = targetContext.resources.displayMetrics.density
                fun copy(text: String) {
                    runOnMainSync {
                        (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("", text))
                    }
                    SystemClock.sleep(500)
                }
                test("keys of the plugins", message) { page = more; waitForPlugin(); picture("plugin-keys") }
                test("emoji", message) {
                    page = more; waitForPlugin(); tap(key(KeyType.EMOJI)); page = Layouts.panel
                    SystemClock.sleep(4000); picture("emoji")
                    touch(board.left + 2.5f * board.width() / 10, top() + 20 * density); SystemClock.sleep(600)
                    val columns = Math.max(6, targetContext.resources.displayMetrics.widthPixels / (44 * density).toInt())
                    touch(board.left + 0.5f * board.width() / columns, top() + 62 * density, 900); picture("emoji-tones")
                }
                test("clipboard", message) {
                    page = more; waitForPlugin()
                    copy(t("12 Garden Street, Bandung", "Jalan Kebun 12, Bandung"))
                    copy(t("Two loaves of bread, coffee, a dozen eggs", "Roti dua, kopi, telur selusin"))
                    copy("https://example.org/market")
                    page = Layouts.panel; touch(board.left + 28 * density, top() + 21 * density); SystemClock.sleep(800)
                    touch(board.right - 66 * density, top() + (62 + 88) * density); picture("clipboard")
                }
                test("language", message) {
                    page = more; waitForPlugin(); tap(key(KeyType.LANGUAGE)); SystemClock.sleep(800)
                    page = Layouts.letters(Alphabet.read(targetContext.createPackageContext("id.portablekeyboard.app.plugin.lang.es", 0)
                        .assets.open("layout.txt").bufferedReader().readLines())!!, emoji = true, language = true)
                    lower("hasta manana"); picture("language"); tap(key(KeyType.LANGUAGE))
                }
            }
        }
    }

    /** What TalkBack does: it reads the nodes and asks for clicks. TalkBack itself is not on these emulators. */
    private fun access() {
        fun node(label: String): AccessibilityNodeInfo {
            var found: AccessibilityNodeInfo? = null
            until("the key '$label'") { found = nodes().find { it.contentDescription?.toString() == label }; found != null }
            return found!!
        }
        fun click(label: String) {
            if (!node(label).performAction(AccessibilityNodeInfo.ACTION_CLICK)) throw AssertionError("no click on $label")
        }

        if (Build.VERSION.SDK_INT >= 26) test("the icon takes the shape of the launcher") {
            val icon = targetContext.packageManager.getApplicationIcon("id.portablekeyboard.app")
            if (icon !is AdaptiveIconDrawable) throw AssertionError("$icon")
        }
        test("every key can be read and has its place", TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE) {
            node("q")
            val all = nodes()
            val labels = all.map { it.contentDescription.toString() }
            for (row in Layouts.letters.rows) for (key in row) {
                if (key.type != KeyType.TEXT) continue
                // The keyboard may still settle above the navigation bar; its nodes have to follow.
                until("${key.text} in its place") {
                    Rect().also { node(key.text).getBoundsInScreen(it) }.contains(x(key).toInt(), y(key).toInt())
                }
            }
            if (all.size != Layouts.letters.rows.sumOf { it.size } || labels.any { it.isEmpty() }) throw AssertionError("$labels")
            for (label in listOf("Shift", "Hapus", "Simbol", "Spasi", "Baris baru")) if (label !in labels) throw AssertionError("no $label in $labels")
            if (Build.VERSION.SDK_INT >= 29 && !all.all { it.isTextEntryKey }) throw AssertionError("not text entry keys")
        }
        test("typing with clicks", TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE) {
            click("h"); expect("h"); click("a"); expect("ha")
            click("Spasi"); expect("ha "); click("Shift"); click("B"); expect("ha B"); click("Hapus"); expect("ha ")
            click("Simbol"); click("@"); expect("ha @"); click("Huruf"); click("e"); expect("ha @e")
            click("Hapus"); click("Hapus")
            for (c in "selmat") click("$c")
            SystemClock.sleep(500) // the search; "selma" already offered the same word
            click("selamat"); expect("ha selamat ")
        }
        test("alternatives are actions") {
            val action = node("e").actionList.find { it.label == "é" } ?: throw AssertionError("no é: ${node("e").actionList}")
            node("e").performAction(action.id); expect("é")
        }
        test("a finger exploring the keys") {
            val key = key("k")
            val event = uiAutomation.executeAndWaitForEvent({
                val now = SystemClock.uptimeMillis()
                send(now, MotionEvent.ACTION_HOVER_ENTER, key)
                send(now, MotionEvent.ACTION_HOVER_MOVE, key)
            }, { it.eventType == AccessibilityEvent.TYPE_VIEW_HOVER_ENTER && it.contentDescription == "k" }, 5000)
            event.recycle()
            // Exploring types nothing by itself; the screen reader asks for that.
            send(SystemClock.uptimeMillis(), MotionEvent.ACTION_HOVER_EXIT, key)
            SystemClock.sleep(300); expect("")
        }
        val password = TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD
        test("a password, not to be spoken", password) {
            // Since Android 8 the screen reader decides that.
            val hidden = Build.VERSION.SDK_INT < 26
            if (hidden) node("Titik") else node("q")
            if (nodes().any { it.contentDescription.toString() == "q" } == hidden) throw AssertionError("the letters are ${if (hidden) "" else "not "}there")
        }
        shell("settings put secure speak_password 1")
        test("a password that may be spoken", password) { node("q"); click("q"); expect("q") }
        shell("settings put secure speak_password 0")
    }

    private fun hand() {
        val metrics = targetContext.resources.displayMetrics
        /** Moves [board] to where the keys should be now. */
        fun keys(side: Side) {
            SystemClock.sleep(500); findKeyboard()
            if (side == Side.FULL) return
            val width = Math.min(board.width() * 0.8f, 400 * metrics.density).toInt()
            if (side == Side.LEFT) board.right = board.left + width else board.left = board.right - width
        }
        /** A button beside the keys: 0 above, 1 below. */
        fun button(side: Side, index: Int) {
            val all = targetContext.resources.displayMetrics.widthPixels
            val x = if (side == Side.LEFT) (board.right + all) / 2f else board.left / 2f
            touch(x, board.top + board.height() * (0.2f + 0.6f * index))
        }
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        test("one-handed, and to the other side", message) {
            type("qp"); hold(key(KeyType.ENTER), 1000); keys(Side.RIGHT)
            type("qp "); expect("qpqp "); screenshot("hand-right")
            type("selmat"); SystemClock.sleep(400); suggestion(1); expect("qpqp selamat ")
            slide(key("e"), key("r"), wait = 600); expect("qpqp selamat é")
            set("", 0, 0); button(Side.RIGHT, 0); keys(Side.LEFT)
            type("qpm"); expect("qpm"); screenshot("hand-left")
        }
        uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_90)
        SystemClock.sleep(2000)
        test("sideways it is still full", message) {
            type("qpm"); expect("qpm"); screenshot("sideways")
            hold(key(KeyType.ENTER), 1000); keys(Side.RIGHT); type("qpm"); expect("qpmqpm"); screenshot("sideways-hand")
            button(Side.RIGHT, 1); keys(Side.FULL); type("qpm"); expect("qpmqpmqpm")
        }
        uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        SystemClock.sleep(2000)
        test("and upright still left", message) {
            keys(Side.LEFT); type("qpm"); expect("qpm")
            button(Side.LEFT, 1); keys(Side.FULL); type("qpm"); expect("qpmqpm")
        }
        uiAutomation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    /** run.sh has changed the size of the screen. */
    private fun screen(name: String) {
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        val home = if (name == "small") Layouts.letters else Layouts.tablet(Layouts.latin)
        test("letters on: $name", message) {
            page = home
            type("qpalzm,."); expect("qpalzm,."); screenshot("screen-$name")
            tap(key(KeyType.SHIFT)); type("a"); tap(key(KeyType.BACKSPACE)); type("b"); expect("qpalzm,.b")
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols; type("1"); tap(key(KeyType.LETTERS)); page = home
            type("a"); expect("qpalzm,.b1a")
            slide(key("e"), key("e"), wait = 600); expect("qpalzm,.b1a3")
        }
        test("room for the app: $name", message) {
            val all = targetContext.resources.displayMetrics.heightPixels
            val part = (board.height() + BAR_DP * targetContext.resources.displayMetrics.density) / all
            if (part > 0.65f) throw AssertionError("the keyboard takes $part of the screen")
        }
        test("numbers on: $name", TYPE_CLASS_NUMBER) { page = Layouts.number; type("2026"); expect("2026") }
    }

    private fun theme(name: String, color: String) = test("theme $name") {
        screenshot("theme-$name")
        val picture = uiAutomation.takeScreenshot()
        val seen = String.format("%06X", picture.getPixel(board.left + 1, board.bottom - 2) and 0xFFFFFF)
        if (seen != color) throw AssertionError("the background is $seen, not $color")
        type("a"); expect("a")
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command)).use { it.readBytes() }
        SystemClock.sleep(300)
    }

    /** The keyboard looks for plugins right after it opens. */
    private fun waitForPlugin() {
        SystemClock.sleep(1000)
        findKeyboard()
    }

    /** The place of the emoji key, also when it is not there. */
    private fun tapEmoji() {
        val key = emojiPage.find(KeyType.EMOJI)!!
        touch(board.left + (key.x + key.width / 2) / KeyboardLayout.COLUMNS * board.width(), board.bottom - board.height() / 8f)
    }

    private fun touch(x: Float, y: Float, ms: Long = 20) {
        val start = SystemClock.uptimeMillis()
        val key = page.find(KeyType.SPACE)!!
        send(start, MotionEvent.ACTION_DOWN, key, dx = x - x(key), dy = y - y(key))
        SystemClock.sleep(ms)
        send(start, MotionEvent.ACTION_UP, key, dx = x - x(key), dy = y - y(key))
        SystemClock.sleep(100)
    }

    /** "... has stopped" covers the screen on old Androids. */
    private fun closeErrorDialog() {
        fun click(node: AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            if (node.isClickable && node.text?.toString()?.lowercase() in listOf("ok", "close app")) {
                return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            return (0 until node.childCount).any { click(node.getChild(it)) }
        }
        screenshot("crash")
        if (uiAutomation.windows.any { click(it.root) } || click(uiAutomation.rootInActiveWindow)) SystemClock.sleep(1000)
    }

    private fun typing() {
        val sentences = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_CAP_SENTENCES or TYPE_TEXT_FLAG_MULTI_LINE

        test("sentences", sentences) {
            type("halo dunia. apa kabar")
            expect("Halo dunia. Apa kabar")
            screenshot("letters")
        }
        test("two fingers", TYPE_CLASS_TEXT) {
            // The second finger lands before the first one lifts, as in fast typing.
            for (pair in listOf("ab", "cd", "ef")) roll(key(pair.substring(0, 1)), key(pair.substring(1)))
            expect("abcdef")
        }
        test("shift", TYPE_CLASS_TEXT) {
            tap(key(KeyType.SHIFT)); type("a"); type("b")
            tap(key(KeyType.SHIFT), quick = true); tap(key(KeyType.SHIFT)); type("cd")
            screenshot("shift-locked")
            tap(key(KeyType.SHIFT)); type("e")
            expect("AbCDe")
        }
        test("backspace", TYPE_CLASS_TEXT) {
            type("abc"); expect("abc")
            tap(key(KeyType.BACKSPACE)); expect("ab")
            set("a\uD83D\uDE00", 3, 3)
            tap(key(KeyType.BACKSPACE)); expect("a")
            set("satu dua tiga", 5, 8)
            tap(key(KeyType.BACKSPACE)); expect("satu  tiga")
            set("a long line that goes away", 26, 26)
            hold(key(KeyType.BACKSPACE), 2500); expect("")
        }
        test("symbols", TYPE_CLASS_TEXT) {
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            type("10@/?"); screenshot("symbols")
            tap(key(KeyType.LETTERS)); page = Layouts.letters
            type("x"); expect("10@/?x")
        }
        test("more symbols", TYPE_CLASS_TEXT) {
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            tap(key(KeyType.MORE_SYMBOLS)); page = Layouts.moreSymbols
            type("€{<"); screenshot("more-symbols")
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            type("1"); expect("€{<1")
        }
        test("number pad", TYPE_CLASS_TEXT) {
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            tap(key(KeyType.NUMPAD)); page = Layouts.numpad
            type("12*3=36"); screenshot("numpad")
            tap(key(KeyType.LETTERS)); page = Layouts.letters
            type("x"); expect("12*3=36x")
        }
        test("long press", TYPE_CLASS_TEXT) {
            hold(key("q"), 600); expect("1")
            // Slide to the second alternative of e, "é". Its popup starts above e itself.
            slide(key("e"), key("r"), wait = 600, picture = "long-press"); expect("1é")
            // The popup of o opens to the left: 9, then ó above i.
            slide(key("o"), key("i"), wait = 600); expect("1éó")
            tap(key(KeyType.SHIFT)); slide(key("e"), key("r"), wait = 600); expect("1éóÉ")
            slide(key("a"), key("a"), wait = 600); expect("1éóÉá")
        }
        // g has no alternatives, so the pause for the picture opens nothing.
        test("preview", TYPE_CLASS_TEXT) {
            slide(key("g"), key("g"), wait = 100, picture = "preview"); expect("g")
        }
        test("no preview of a password", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD) {
            slide(key("g"), key("g"), wait = 100, picture = "preview-password"); expect("g")
        }
        test("numbers", TYPE_CLASS_NUMBER) {
            page = Layouts.number
            type("2026"); expect("2026"); screenshot("number")
        }
        test("phone", TYPE_CLASS_PHONE) {
            page = Layouts.phone
            type("+62*0#"); expect("+62*0#"); screenshot("phone")
        }
        test("e-mail", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_EMAIL_ADDRESS) {
            page = Layouts.email
            type("a@b.id"); expect("a@b.id"); screenshot("email")
            // ABC goes back to the page with @.
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            tap(key(KeyType.LETTERS)); page = Layouts.email
            type("@"); expect("a@b.id@")
        }
        test("cursor on the space bar", TYPE_CLASS_TEXT) {
            set("abc", 3, 3)
            slideSpace(-60); type("x")
            until("a cursor further left") { text().length == 4 && text().indexOf('x') in 0..2 && 'x' in text() }
            slideSpace(110); type("y"); until("a cursor at the end") { text().endsWith("y") && text().length == 5 }
            // Two emoji of two characters each: the cursor never stops inside one.
            set("\uD83D\uDE00\uD83D\uDE00", 4, 4)
            slideSpace(-110); type("x"); expect("x\uD83D\uDE00\uD83D\uDE00")
        }
        test("password", TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD) {
            type("rahasia"); expect("rahasia")
        }
        test("sliding", TYPE_CLASS_TEXT) {
            slide(key("q"), key("w")); expect("w")
            slide(key(KeyType.SHIFT), key("z")); type("a"); expect("wA")
        }
        val message = TYPE_CLASS_TEXT or TYPE_TEXT_FLAG_MULTI_LINE
        test("suggestions", message) {
            type("selmat"); SystemClock.sleep(500); screenshot("suggestions")
            suggestion(1); expect("selamat ")
            // Punctuation takes the place of the added space.
            type(","); expect("selamat,")
            type(" pagj"); SystemClock.sleep(500)
            suggestion(0); expect("selamat, pagj ")
        }
        test("correction", message) {
            type("yagn tidk"); expect("yang tidk")
            type("."); expect("yang tidak.")
            // Backspace brings back what was typed, and it stays that way.
            tap(key(KeyType.BACKSPACE)); expect("yang tidk")
            type(" "); expect("yang tidk ")
            tap(key(KeyType.BACKSPACE)); expect("yang tidk")
        }
        test("no correction in a name", TYPE_CLASS_TEXT) {
            type("yagn "); expect("yagn ")
        }
        test("no correction after a digit", message) {
            tap(key(KeyType.SYMBOLS)); page = Layouts.symbols
            type("1"); tap(key(KeyType.LETTERS)); page = Layouts.letters
            type("yagn "); expect("1yagn ")
        }
        test("correction in the middle of text", message) {
            set("satu  dua", 5, 5)
            type("selmat "); expect("satu selamat  dua")
            // The cursor inside a word: nothing to correct.
            set("yan", 2, 2); type("gn "); expect("yagn n")
        }
        test("learned words", message) {
            // The keyboard remembers from test to test. Close to "tidak", so without learning it would be corrected.
            type("tidqk "); expect("tidak ")
            tap(key(KeyType.BACKSPACE)); expect("tidqk")
            set("", 0, 0); type("tidq"); SystemClock.sleep(500); screenshot("learned")
            suggestion(1); expect("tidqk ")
        }
        test("nothing learned in private", message, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) {
            type("kubernetes kubernetes "); expect("kubernetes kubernetes ")
        }
        test("backspace before a letter in a busy app") {
            type("abc"); expect("abc")
            // In pieces: Backspace first reads the text, and must find the app busy again after that.
            var left = 6
            fun busy() { SystemClock.sleep(300); if (--left > 0) activity.field.post { busy() } }
            activity.field.post { busy() }
            tap(key(KeyType.BACKSPACE)); type("x"); expect("abx")
            SystemClock.sleep(300); expect("abx")
        }
        test("search speed") { speed() }
        test("new line", sentences) {
            type("a"); tap(key(KeyType.ENTER)); type("b"); expect("A\nB")
        }
        test("search", TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH) {
            type("a"); screenshot("search"); tap(key(KeyType.ENTER))
            until("the search action") { activity.action == EditorInfo.IME_ACTION_SEARCH }
            expect("a")
        }
    }

    // --- Running ------------------------------------------------------------

    private fun test(name: String, type: Int = TYPE_CLASS_TEXT, ime: Int = EditorInfo.IME_ACTION_UNSPECIFIED, steps: () -> Unit) {
        ran++
        try {
            page = Layouts.letters
            activity = startActivitySync(
                Intent(targetContext, FieldActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("type", type).putExtra("ime", ime).putExtra("chat", chat)
            ) as FieldActivity
            findKeyboard()
            steps()
            report("ok    $name")
        } catch (e: Throwable) {
            failed++
            report("FAIL  $name: $e")
            screenshot("failed-" + name.replace(' ', '-'))
        }
    }

    /** How long the keyboard's own search takes on this device. */
    private fun speed() {
        val assets = targetContext.createPackageContext("id.portablekeyboard.app", 0).assets
        val suggester = Suggester(listOf("id", "en").map { name ->
            Dictionary(assets.open("$name.dict").use { it.readBytes() })
        })
        val words = "selmat pagj yagn menggunkaan tidk becuase sekaarng komputr dimna t se kel".split(' ')
        repeat(5) { words.forEach { suggester.suggest(it) } }
        val times = words.map { word ->
            val start = System.nanoTime()
            suggester.suggest(word)
            (System.nanoTime() - start) / 1000
        }
        report("      search: ${times.average().toInt()} microseconds on average, ${times.maxOrNull()} at most")
        if (times.average() > 50_000) throw AssertionError("too slow")
    }

    private fun report(line: String) = sendStatus(0, Bundle().apply { putString("test", line) })

    private fun until(what: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 10_000
        while (!condition()) {
            if (SystemClock.uptimeMillis() > end) throw AssertionError("timed out waiting for $what")
            SystemClock.sleep(50)
        }
    }

    private fun text(): String {
        var text = ""
        runOnMainSync { text = activity.field.text.toString() }
        return text
    }

    private fun expect(want: String) {
        try {
            until("text") { text() == want }
        } catch (e: AssertionError) {
            throw AssertionError("expected '$want', got '${text()}'")
        }
    }

    private fun set(text: String, start: Int, end: Int) {
        runOnMainSync {
            activity.field.setText(text)
            activity.field.setSelection(start, end)
        }
        waitForIdleSync()
    }

    /** Waits until the keyboard is on the screen and has stopped moving. */
    private fun findKeyboard() {
        var last = Rect()
        var same = 0
        until("the keyboard") {
            val now = Rect()
            for (window in uiAutomation.windows) {
                if (window.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue
                // refresh: Android keeps nodes, and the first ones may be from before the keyboard
                // moved up above the navigation bar. Every touch would land one row too low.
                find(window.root)?.takeIf { it.refresh() }?.getBoundsInScreen(now)
            }
            same = if (!now.isEmpty && now == last) same + 1 else 0
            last = now
            same >= 8
        }
        board.set(last)
        board.top += (OVERHANG_DP * targetContext.resources.displayMetrics.density).toInt()
    }

    private fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.contentDescription == "Portable Keyboard") return node
        for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
        return null
    }

    // --- Touches ------------------------------------------------------------

    private fun key(type: KeyType): Key = page.find(type)!!
    private fun key(text: String): Key = page.find(text)!!

    private fun type(text: String) {
        for (c in text) tap(if (c == ' ') key(KeyType.SPACE) else key(c.toString()))
    }

    private fun x(key: Key) = board.left + (key.x + key.width / 2) / KeyboardLayout.COLUMNS * board.width()
    private fun y(key: Key) = board.top + (page.rowOf(key) + 0.5f) / page.rows.size * board.height()

    /** Taps one of the three places of the bar above the keys. */
    private fun suggestion(index: Int) {
        val dx = (index + 0.5f) / 3 * board.width() - (x(key("q")) - board.left)
        val dy = -(BAR_DP / 2 * targetContext.resources.displayMetrics.density + (y(key("q")) - board.top))
        val start = SystemClock.uptimeMillis()
        send(start, MotionEvent.ACTION_DOWN, key("q"), dx = dx, dy = dy)
        SystemClock.sleep(30)
        send(start, MotionEvent.ACTION_UP, key("q"), dx = dx, dy = dy)
        SystemClock.sleep(100)
    }

    /** [quick]: the next tap follows at once, for a double tap. */
    private fun tap(key: Key, quick: Boolean = false) = hold(key, 20, if (quick) 60 else 320)

    private fun hold(key: Key, ms: Long, after: Long = 60) {
        val start = SystemClock.uptimeMillis()
        send(start, MotionEvent.ACTION_DOWN, key)
        SystemClock.sleep(ms)
        send(start, MotionEvent.ACTION_UP, key)
        // Only Shift cares about the time to the next tap.
        SystemClock.sleep(if (key.type == KeyType.SHIFT) after else 30)
    }

    private fun slide(from: Key, to: Key, wait: Long = 30, picture: String? = null) {
        val start = SystemClock.uptimeMillis()
        send(start, MotionEvent.ACTION_DOWN, from)
        SystemClock.sleep(wait)
        send(start, MotionEvent.ACTION_MOVE, to)
        SystemClock.sleep(30)
        picture?.let { screenshot(it) }
        send(start, MotionEvent.ACTION_UP, to)
        SystemClock.sleep(320)
    }

    /** Slides [dp] along the space bar in small steps, like a finger. */
    private fun slideSpace(dp: Int) {
        val start = SystemClock.uptimeMillis()
        val space = key(KeyType.SPACE)
        val distance = dp * targetContext.resources.displayMetrics.density
        send(start, MotionEvent.ACTION_DOWN, space)
        for (i in 1..12) {
            SystemClock.sleep(15)
            send(start, MotionEvent.ACTION_MOVE, space, dx = distance * i / 12)
        }
        send(start, MotionEvent.ACTION_UP, space, dx = distance)
        waitForIdleSync()
        SystemClock.sleep(200)
    }

    private fun roll(first: Key, second: Key) {
        val start = SystemClock.uptimeMillis()
        val secondIndex = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(start, MotionEvent.ACTION_DOWN, first)
        send(start, MotionEvent.ACTION_POINTER_DOWN or secondIndex, first, second)
        SystemClock.sleep(20)
        send(start, MotionEvent.ACTION_POINTER_UP, first, second)
        // The finger that is left keeps its id.
        send(start, MotionEvent.ACTION_UP, second, firstId = 1)
        SystemClock.sleep(30)
    }

    private fun send(start: Long, action: Int, vararg keys: Key, firstId: Int = 0, dx: Float = 0f, dy: Float = 0f) {
        val properties = Array(keys.size) { i ->
            MotionEvent.PointerProperties().apply { id = firstId + i; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coordinates = Array(keys.size) { i ->
            MotionEvent.PointerCoords().apply { x = x(keys[i]) + dx; y = y(keys[i]) + dy; pressure = 1f; size = 1f }
        }
        val event = MotionEvent.obtain(
            start, SystemClock.uptimeMillis(), action, keys.size, properties, coordinates,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        if (!uiAutomation.injectInputEvent(event, true)) throw AssertionError("the touch was not delivered")
        event.recycle()
    }

    private fun screenshot(name: String) {
        SystemClock.sleep(300)
        val picture = uiAutomation.takeScreenshot() ?: return
        File(targetContext.filesDir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
