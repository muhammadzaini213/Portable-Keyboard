package id.portablekeyboard.test

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType.*
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import id.portablekeyboard.app.Dictionary
import id.portablekeyboard.app.Key
import id.portablekeyboard.app.KeyType
import id.portablekeyboard.app.KeyboardLayout
import id.portablekeyboard.app.Layouts
import id.portablekeyboard.app.Suggester
import java.io.File

/** KeyboardView.OVERHANG_DP: the see-through space above the keys. */
private const val OVERHANG_DP = 56
private const val BAR_DP = 42

/** Types with real touches on the real keyboard, and reads what arrives in an app. */
class TypingTest : Instrumentation() {
    private lateinit var activity: FieldActivity
    private val board = Rect()
    private var page = Layouts.letters
    private var failed = 0
    private var ran = 0

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        uiAutomation.serviceInfo = uiAutomation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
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
        test("search speed") { speed() }
        test("new line", sentences) {
            type("a"); tap(key(KeyType.ENTER)); type("b"); expect("A\nB")
        }
        test("search", TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH) {
            type("a"); screenshot("search"); tap(key(KeyType.ENTER))
            until("the search action") { activity.action == EditorInfo.IME_ACTION_SEARCH }
            expect("a")
        }

        finish(if (failed == 0) Activity.RESULT_OK else 1, Bundle().apply {
            putString("summary", "${ran - failed} of $ran passed")
            putString("result", if (failed == 0) "PASSED" else "FAILED")
        })
    }

    // --- Running ------------------------------------------------------------

    private fun test(name: String, type: Int = TYPE_CLASS_TEXT, ime: Int = EditorInfo.IME_ACTION_UNSPECIFIED, steps: () -> Unit) {
        ran++
        try {
            page = Layouts.letters
            activity = startActivitySync(
                Intent(targetContext, FieldActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("type", type).putExtra("ime", ime)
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
                find(window.root)?.getBoundsInScreen(now)
            }
            same = if (!now.isEmpty && now == last) same + 1 else 0
            last = now
            same >= 6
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
