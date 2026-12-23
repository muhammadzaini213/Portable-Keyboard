import android.text.InputType
import id.portablekeyboard.app.Dictionary
import id.portablekeyboard.app.Fields
import id.portablekeyboard.app.KeyType
import id.portablekeyboard.app.KeyboardLayout
import id.portablekeyboard.app.Layouts
import id.portablekeyboard.app.Learned
import id.portablekeyboard.app.Shift
import id.portablekeyboard.app.Suggester
import id.portablekeyboard.app.Typing
import java.io.File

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

private fun suggestions() {
    val dictionaries = listOf("id", "en").map { Dictionary(File("build/assets/$it.dict").readBytes()) }
    val suggester = Suggester(dictionaries)
    fun fixed(typed: String, want: String?) {
        val got = suggester.suggest(typed).correction
        check("correct $typed to ${want ?: "nothing"}" + if (got == want) "" else ", got $got", got == want)
    }
    fun offers(typed: String, want: String) {
        val got = suggester.suggest(typed).shown
        check("$typed offers $want" + if (want in got) "" else ", got $got", want in got)
    }

    for ((typed, want) in listOf(
        "yagn" to "yang", "tidk" to "tidak", "tdak" to "tidak", "selmat" to "selamat", "pagj" to "pagi", "dimna" to "dimana",
        "sekaarng" to "sekarang", "menggunkaan" to "menggunakan", "komputr" to "komputer", "indonesa" to "Indonesia",
        "recieve" to "receive", "becuase" to "because", "thsi" to "this", "dont" to "don't", "im" to "I'm",
        "Selmat" to "Selamat", "SELMAT" to "SELAMAT",
    )) fixed(typed, want)
    // Real words of either language, chat words, abbreviations and names stay as they are.
    for (typed in ("yang teh makan the colour banget gak yg bgt gw kmrn laptopnya anak-anak mobil-mobilan " +
        "ditelepon Jakarta Slafurry kubernetes keyboard hp b s wkwkwk").split(' ')) fixed(typed, null)

    offers("sela", "selamat"); offers("mak", "makan"); offers("bec", "because"); offers("Jak", "Jakarta")
    offers("sekar", "sekarang"); offers("th", "the")
    check("offensive words are known but not offered", suggester.knows("anjing") &&
        listOf("anjin", "bangsa", "fuc", "shi").all { t -> suggester.suggest(t).shown.drop(1).none { it in listOf("anjing", "bangsat", "fuck", "shit") } })
    check("nothing for nothing", suggester.suggest("").shown.isEmpty() && suggester.suggest("a".repeat(60)).shown.isEmpty())
    check("strange letters do no harm", listOf("é", "日本", "a'b--c''", "--", "''").all { suggester.suggest(it).correction == null })

    val learned = Learned()
    check("a word is learned the second time", !learned.typed("Slafurry") && learned.typed("Slafurry") && learned.knows("slafurry"))
    check("a learned word is offered", "Slafurry" in suggester.suggest("slaf", learned).shown.map { it.replaceFirstChar(Char::uppercase) })
    check("words with digits are not learned", !learned.add("abc123") && !learned.add("a@b"))
    val copy = Learned().apply { load(learned.text()) }
    check("learned words survive saving", copy.knows("Slafurry"))
    check("a word typed once is not saved", Learned().apply { typed("rahasia") }.text().isEmpty())
    learned.clear()
    check("clearing forgets", !learned.knows("Slafurry") && learned.text().isEmpty())

    val sizes = listOf("id", "en").map { File("build/assets/$it.dict").length() }
    check("dictionaries are within 1 MB each", sizes.all { it < 1_000_000 })
    val words = File("../dictionaries/id.txt").readLines().take(4000).map { it.substringBefore(' ') }
    repeat(2) { words.forEach { suggester.suggest(it) } }
    val start = System.nanoTime()
    words.forEach { suggester.suggest(it.dropLast(1) + "x") }
    val each = (System.nanoTime() - start) / 1000 / words.size
    println("      $each microseconds for a misspelled word on this computer")
    check("a suggestion takes under 10 ms here", each < 10_000)
}

private fun words() {
    fun at(before: String, want: String, after: String = "") =
        check("the word at '$before|$after' is '$want'", Typing.wordAt(before, after) == want)
    at("halo dun", "dun"); at("halo ", ""); at("", ""); at("don't", "don't"); at("anak-anak", "anak-anak")
    at("12abc", ""); at("@zaini", ""); at("situs/abc", ""); at("(halo", "halo"); at("ha", "", "lo"); at("halo", "halo", " dunia")

    val text = InputType.TYPE_CLASS_TEXT
    val message = text or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    check("suggestions in text", Fields.wantsSuggestions(text) && Fields.wantsSuggestions(message))
    check("no suggestions in private and special fields", listOf(
        text or InputType.TYPE_TEXT_VARIATION_PASSWORD, text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
        text or InputType.TYPE_TEXT_VARIATION_URI, message or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
        InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_NULL,
    ).none { Fields.wantsSuggestions(it) || Fields.wantsCorrection(it) })
    check("correction only where it is asked for, and in messages", Fields.wantsCorrection(message) &&
        Fields.wantsCorrection(text or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT) && !Fields.wantsCorrection(text))
}

fun main() {
    suggestions()
    words()
    layouts()
    fields()
    shift()
    if (failed > 0) {
        println("$failed failed")
        System.exit(1)
    }
}
