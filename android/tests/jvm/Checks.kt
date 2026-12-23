import android.text.InputType
import id.portablekeyboard.app.Fields
import id.portablekeyboard.app.KeyType
import id.portablekeyboard.app.KeyboardLayout
import id.portablekeyboard.app.Layouts
import id.portablekeyboard.app.Shift

private var failed = 0

private fun check(what: String, ok: Boolean) {
    println((if (ok) "ok    " else "FAIL  ") + what)
    if (!ok) failed++
}

private fun layouts() {
    for ((name, layout) in listOf("letters" to Layouts.letters, "symbols" to Layouts.symbols, "more symbols" to Layouts.moreSymbols,
        "e-mail" to Layouts.email, "url" to Layouts.url, "number" to Layouts.number, "numpad" to Layouts.numpad, "phone" to Layouts.phone, "date" to Layouts.date)) {
        check("$name: rows have no gaps inside and fit the width", layout.rows.all { row ->
            row.zipWithNext().all { (a, b) -> Math.abs(a.right - b.x) < 0.001f } &&
                row.first().x >= 0f && row.last().right <= KeyboardLayout.COLUMNS + 0.001f
        })
        check("$name: the middle of every key finds that key", layout.rows.withIndex().all { (y, row) ->
            row.all { layout.keyAt(it.x + it.width / 2, y + 0.5f) === it }
        })
        check("$name: has Backspace and Enter",
            listOf(KeyType.BACKSPACE, KeyType.ENTER).all { layout.find(it) != null })
    }
    check("the edge next to a belongs to a", Layouts.letters.keyAt(0f, 1.5f).text == "a")
    check("the edge next to l belongs to l", Layouts.letters.keyAt(9.99f, 1.5f).text == "l")
    check("touches outside find a key", Layouts.letters.keyAt(-3f, -1f).text == "q" &&
        Layouts.letters.keyAt(99f, 99f).type == KeyType.ENTER)
    check("alternatives fit on the keyboard and do not repeat", Layouts.alternatives.values.all {
        it.isNotEmpty() && it.length <= KeyboardLayout.COLUMNS && it.toSet().size == it.length
    })
    check("every key with alternatives exists", Layouts.alternatives.keys.all { text ->
        listOf(Layouts.letters, Layouts.symbols, Layouts.moreSymbols, Layouts.numpad).any { it.find(text) != null }
    })
    check("every letter is there", ('a'..'z').all { Layouts.letters.find(it.toString()) != null })
}

private fun shift() {
    fun after(what: String, want: Shift.State, steps: Shift.() -> Unit) =
        check("shift: $what", Shift().apply(steps).state == want)

    after("one tap is once", Shift.State.ONCE) { tap(0) }
    after("once ends after a letter", Shift.State.OFF) { tap(0); typed() }
    after("a double tap locks", Shift.State.LOCKED) { tap(0); tap(300) }
    after("two slow taps are off", Shift.State.OFF) { tap(0); tap(301) }
    after("a lock stays after letters", Shift.State.LOCKED) { tap(0); tap(100); typed(); typed() }
    after("a tap unlocks", Shift.State.OFF) { tap(0); tap(100); tap(5000) }
    after("a letter between two taps is no double tap", Shift.State.ONCE) { tap(0); typed(); tap(100) }
    after("automatic capital", Shift.State.ONCE) { auto(true) }
    after("automatic capital goes away again", Shift.State.OFF) { auto(true); auto(false) }
    after("switched off by hand stays off", Shift.State.OFF) { auto(true); tap(0); auto(true) }
    after("switched on by hand stays on", Shift.State.ONCE) { tap(0); auto(false) }
    after("a double tap locks from an automatic capital", Shift.State.LOCKED) { auto(true); tap(0); tap(100) }
    after("automatic capitals never unlock", Shift.State.LOCKED) { tap(0); tap(100); auto(false) }
}

private fun fields() {
    fun opens(what: String, type: Int, want: KeyboardLayout) = check("$what field", Fields.layout(type) === want)

    opens("plain", InputType.TYPE_CLASS_TEXT, Layouts.letters)
    opens("e-mail", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, Layouts.email)
    opens("web address", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI, Layouts.url)
    opens("decimal number", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, Layouts.number)
    opens("phone", InputType.TYPE_CLASS_PHONE, Layouts.phone)
    opens("date", InputType.TYPE_CLASS_DATETIME, Layouts.date)
    opens("untyped", InputType.TYPE_NULL, Layouts.letters)
    check("password fields are recognised", listOf(
        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
    ).all { Fields.isPassword(it) } && !Fields.isPassword(InputType.TYPE_CLASS_TEXT))
}

fun main() {
    layouts()
    fields()
    shift()
    if (failed > 0) {
        println("$failed failed")
        System.exit(1)
    }
}
