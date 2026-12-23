import android.text.InputType
import id.portablekeyboard.app.Alphabet
import id.portablekeyboard.app.Kept
import id.portablekeyboard.app.Palette
import id.portablekeyboard.app.Side
import id.portablekeyboard.app.Size
import id.portablekeyboard.app.Dictionary
import id.portablekeyboard.app.Fields
import id.portablekeyboard.app.KeyType
import id.portablekeyboard.app.KeyboardLayout
import id.portablekeyboard.app.Layouts
import id.portablekeyboard.app.Learned
import id.portablekeyboard.app.PluginGuard
import id.portablekeyboard.app.PluginStatus
import id.portablekeyboard.app.Plugins
import id.portablekeyboard.app.plugin.clipboard.History
import id.portablekeyboard.app.plugin.emoji.EmojiList
import id.portablekeyboard.app.plugin.emoji.Recent
import id.portablekeyboard.app.plugin.swipe.Swipe
import id.portablekeyboard.plugin.Api
import id.portablekeyboard.app.Shift
import id.portablekeyboard.app.Suggester
import id.portablekeyboard.app.Typing
import java.io.File
import java.util.Random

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

private fun plugins() {
    fun status(sameKey: Boolean = true, api: Int = Api.VERSION, kind: String = "panel", crashed: Boolean = false, off: Boolean = false) =
        PluginStatus.of(sameKey, api, kind, crashed, off)
    check("a good plugin is on", status() == PluginStatus.ON)
    check("another key is refused, whatever else is true", status(sameKey = false) == PluginStatus.OTHER_KEY &&
        status(sameKey = false, api = 0, crashed = true, off = true) == PluginStatus.OTHER_KEY)
    check("another plugin API is not loaded", status(api = Api.OLDEST - 1) == PluginStatus.OLD_PLUGIN && status(api = Api.OLDEST) == PluginStatus.ON &&
        status(kind = "language") == PluginStatus.ON && status(kind = "swipe") == PluginStatus.ON &&
        status(api = Api.VERSION + 1) == PluginStatus.OLD_KEYBOARD && status(kind = "new") == PluginStatus.OLD_KEYBOARD)
    check("a crashed or switched off plugin is off", status(crashed = true) == PluginStatus.CRASHED && status(off = true) == PluginStatus.OFF)

    val emoji = Plugins.EMOJI
    fun error(vararg classes: String, cause: Throwable? = null) = RuntimeException("x", cause).apply {
        stackTrace = classes.map { StackTraceElement(it, "f", "F.kt", 1) }.toTypedArray()
    }
    val inPlugin = error("$emoji.EmojiPanel", "android.view.View")
    val inKeyboard = error("id.portablekeyboard.app.KeyboardView", "android.view.View")
    val inAndroid = error("android.view.View")
    fun blamed(error: Throwable, open: String?) = PluginGuard.blame(error, listOf(emoji), open)
    check("a plugin's error is the plugin's", blamed(inPlugin, null) == emoji && blamed(error("android.os.Handler", cause = inPlugin), null) == emoji)
    check("the keyboard's error is not", blamed(inKeyboard, null) == null && blamed(inKeyboard, emoji) == null)
    check("Android's error is the open panel's", blamed(inAndroid, emoji) == emoji && blamed(inAndroid, null) == null)

    val panel = Layouts.panel
    check("covered rows have no keys", (0..3).all { panel.keyAt(0.2f, it.toFloat()).type == KeyType.LETTERS } && !panel.hasLetters)
    val both = Layouts.letters(Layouts.latin, emoji = true, language = true)
    check("emoji and language keys take their place from the space bar", both.hasLetters &&
        both.find(KeyType.EMOJI)?.x == 2.5f && both.find(KeyType.LANGUAGE)?.x == 3.5f && both.find(KeyType.SPACE)?.width == 3f &&
        both.rows.last().last().right == KeyboardLayout.COLUMNS)

    val file = File("../plugins/emoji/assets/emoji.txt").readLines()
    val list = EmojiList.read(file.asSequence()) { it }
    check("every category has emoji", list.categories.size == 9 && list.categories.all { it.emoji.size > 50 })
    check("no emoji twice", list.categories.flatMap { it.emoji }.let { it.size == it.toSet().size })
    check("a hand has five skin tones, a face none", list.tones("\uD83D\uDC4B").size == 5 && list.tones("\uD83D\uDE00").isEmpty())
    val few = EmojiList.read(file.asSequence()) { if (it == "\uD83D\uDE00") it else null }
    check("emoji the phone cannot draw are hidden", few.categories.flatMap { it.emoji } == listOf("\uD83D\uDE00"))
    val recent = Recent()
    for (i in 1..60) recent.use("$i"); recent.use("50")
    check("recent emoji: newest first, once, and not too many", recent.list.take(3) == listOf("50", "60", "59") &&
        recent.list.size == 48 && Recent(recent.text()).list == recent.list)
}

private fun saved(history: History) = history.lasting() + "\n" + history.hourly()

private fun clipboard() {
    val hour = History.KEEP_MS
    var now = 1_000_000_000L
    val history = History()
    fun texts() = history.clips.map { it.text }
    history.copied("satu", now, now); history.copied("dua\n\ttiga\\n", now + 1, now + 1)
    check("clipboard: the newest first", texts() == listOf("dua\n\ttiga\\n", "satu"))
    check("clipboard: survives saving", History(saved(history)).let { h -> h.clips.map { it.text } == texts() && saved(h) == saved(history) })
    check("clipboard: the same report twice is one copy", !history.copied("dua\n\ttiga\\n", now + 1, now + 9) && !history.copied("dua\n\ttiga\\n", 0, now + 9))
    history.delete(history.clips[0])
    check("clipboard: a deleted text stays away", !history.copied("dua\n\ttiga\\n", now + 1, now + 9) && texts() == listOf("satu") &&
        !History(saved(history)).copied("dua\n\ttiga\\n", now + 1, now + 9))
    check("clipboard: until it is copied again", history.copied("dua\n\ttiga\\n", now + 10, now + 10) && texts().size == 2)
    history.pin(history.clips[1], now)
    check("clipboard: pinned first", texts()[0] == "satu" && history.clips[0].pinned)
    now += hour + 100
    check("clipboard: the rest expires after an hour", history.expire(now) && texts() == listOf("satu") && history.nextExpiry() == null)
    check("clipboard: an old copy is not taken in", history.copied("lama", now - 2 * hour, now) && texts() == listOf("satu"))
    history.copied("satu", now, now)
    check("clipboard: copied again, still pinned", history.clips.single().pinned)
    history.paused = true
    history.copied("diam", now + 1, now + 1)
    check("clipboard: nothing is kept while paused", texts() == listOf("satu") && History(saved(history)).paused)
    history.paused = false
    check("clipboard: nor afterwards", !history.copied("diam", now + 1, now + 2))
    for (i in 1..80) history.copied("$i", now + 10 + i, now + 10 + i)
    check("clipboard: at most 50, and the pinned", history.clips.size == 51 && texts()[1] == "80")
    check("clipboard: only pinned texts are in the file that stays", "satu" in history.lasting() && "80" !in history.lasting().substringAfter("seen").substringAfter('\n') && "satu" !in history.hourly())
    history.clear()
    check("clipboard: clearing leaves the pinned", texts() == listOf("satu"))
    check("clipboard: a broken file is no problem", History("clip\nclip\tx\tab\\\nseen\tq\n\u0000\n").clips.size == 1)
}

private fun spanish() {
    val alphabet = Alphabet.read(File("../plugins/spanish/assets/layout.txt").readLines())
    check("the Spanish layout can be read", alphabet?.name == "Español" && alphabet.rows[1].endsWith("ñ"))
    val page = Layouts.letters(alphabet!!, language = true)
    check("ñ has a key of full width, and its own long press", page.find("ñ")?.width == 1f && page.find("ñ")?.right == 10f &&
        page.find("o")?.alternatives?.take(3) == "9óº" && page.find("e")?.alternatives?.startsWith("3é") == true)
    check("broken layouts are refused", listOf("", "name X\nrow abc", "name X\nrow a\nrow b\nrow", "name X\nrow a1\nrow b\nrow c",
        "row a\nrow b\nrow c", "name X\nrow abcdefghijklmnop\nrow b\nrow c").all { Alphabet.read(it.lines()) == null })

    val suggester = Suggester(listOf(Dictionary(File("../plugins/spanish/build/assets/words.dict").readBytes())))
    fun fixed(typed: String, want: String?) {
        val got = suggester.suggest(typed).correction
        check("Spanish: correct $typed to ${want ?: "nothing"}" + if (got == want) "" else ", got $got", got == want)
    }
    for ((typed, want) in listOf("tambien" to "también", "espanol" to "español", "manana" to "mañana", "corazon" to "corazón",
        "Arbol" to "Árbol", "graicas" to "gracias", "mañna" to "mañana", "hloa" to "hola")) fixed(typed, want)
    for (typed in "esta está si sí solo nombré trabajó hola dámelo ordenador vosotros café Slafurry".split(' ')) fixed(typed, null)
    check("Spanish: the accented word is offered", "está" in suggester.suggest("esta").shown)
}

private fun sizes() {
    fun size(width: Float, screen: Int, landscape: Boolean = false, tablet: Boolean = false, percent: Int = 100, side: Side = Side.FULL) =
        Size.of(width, screen, landscape, tablet, 42, percent, side)
    check("size: the usual rows", size(411f, 860).row == 54f && size(860f, 380, landscape = true).row == 40f && size(800f, 1200, tablet = true).row == 60f)
    check("size: the chosen height", size(411f, 860, percent = 130).row in 70f..70.3f && size(411f, 860, percent = 80).row in 43f..43.3f)
    check("size: a small phone in landscape keeps 40% for the app", listOf(80, 100, 130).all { size(533f, 296, landscape = true, percent = it).row * 4 + 42 <= 296 * 0.6f + 0.1f })
    val right = size(360f, 640, side = Side.RIGHT)
    check("size: one-handed", right.width == 288f && right.left == 72f && size(360f, 640, side = Side.LEFT).left == 0f &&
        size(1280f, 800, true, true, side = Side.RIGHT).let { it.width == 400f && it.left == 880f })
    check("size: room for the buttons beside", listOf(320f, 360f, 411f, 1280f).all { it - size(it, 600, side = Side.LEFT).width >= 48f })
}

private fun tablets() {
    val spanish = Alphabet.read(File("../plugins/spanish/assets/layout.txt").readLines())!!
    val widest = Alphabet("X", listOf("abcdefghijkl", "abcdefghijkl", "abcdefghi"), emptyMap())
    for (alphabet in listOf(Layouts.latin, spanish, widest)) for (more in listOf(false, true)) {
        val page = Layouts.tablet(alphabet, "@", emoji = more, language = more)
        val fits = page.rows.all { row ->
            Math.abs(row.last().right - KeyboardLayout.COLUMNS) < 0.01f && row.all { it.width > 0.5f } &&
                row.zipWithNext().all { (a, b) -> Math.abs(a.right - b.x) < 0.01f }
        }
        check("tablet page of '${alphabet.name}' fits, extra keys: $more", fits && page.hasLetters &&
            page.rows.flatten().count { it.type == KeyType.SHIFT } == 2 && page.find("@") != null &&
            page.rows[1].last().type == KeyType.ENTER && page.rows[0].last().type == KeyType.BACKSPACE)
    }
}

/** WCAG: (lighter + 0.05) / (darker + 0.05). */
private fun contrast(a: Int, b: Int): Double {
    fun light(color: Int): Double {
        fun part(shift: Int): Double {
            val c = (color shr shift and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
    }
    val (low, high) = listOf(light(a), light(b)).sorted()
    return (high + 0.05) / (low + 0.05)
}

private fun themes() {
    for ((name, p) in listOf("gold" to Palette.GOLD, "dark" to Palette.DARK, "light" to Palette.LIGHT)) {
        // Every pair that is drawn as text on a key, on the bar or in a panel.
        val pairs = mapOf(
            "text on bg" to (p.text to p.bg), "text on panel" to (p.text to p.panel), "text on panel2" to (p.text to p.panel2),
            "text on pressed" to (p.text to p.pressed), "muted on bg" to (p.muted to p.bg), "muted on panel2" to (p.muted to p.panel2),
            "accent on bg" to (p.accent to p.bg), "on accent" to (p.onAccent to p.accent),
        )
        val low = pairs.filter { contrast(it.value.first, it.value.second) < 4.5 }.keys
        check("contrast of $name is at least 4.5:1" + if (low.isEmpty()) "" else ", but not $low", low.isEmpty())
        check("the Shift sign of $name can be seen (3:1)", contrast(p.accent, p.panel) >= 3)
    }
}

private fun kept() {
    val folder = java.nio.file.Files.createTempDirectory("kept").toFile()
    val now = System.currentTimeMillis()
    val hour = File(folder, "hour").apply { mkdirs() }
    fun file(name: String, age: Long) = File(hour, name).apply { writeText("x"); setLastModified(now - age) }
    val fresh = file("fresh", 50 * 60_000L); val old = file("old", 61 * 60_000L); val future = file("future", -120 * 60_000L)
    val outside = File(folder, "pinned.txt").apply { writeText("x"); setLastModified(now - 1_000_000_000L) }
    Kept.expire(hour, now)
    check("kept: files of an hour ago are deleted, others stay", fresh.exists() && !old.exists() && !future.exists() && outside.exists())
    Kept.expire(File(folder, "missing"), now)
    val words = File(folder, "words.txt"); val draft = File(folder, "words.txt.new")
    check("kept: written in one step", Kept.write(words, "satu") && words.readText() == "satu" && !draft.exists())
    val blocked = File(folder, "blocked").apply { mkdirs(); File(this, "a").writeText("x") } // cannot be replaced by a file
    check("kept: a failed write leaves no second file", !Kept.write(blocked, "dua") && !File(folder, "blocked.new").exists())
    draft.writeText("tiga"); Kept.delete(words)
    check("kept: deleting takes the second file too", !words.exists() && !draft.exists())
    folder.deleteRecursively()
}

/** A finger that slides over the letters of [word] on [page], and misses each by about [miss] keys. */
private class Finger(page: KeyboardLayout) {
    private val keys = page.rows.flatMapIndexed { row, keys ->
        keys.filter { it.type == KeyType.TEXT && it.text[0].isLetter() }.map { Triple(it.text[0], it.x + it.width / 2, row + 0.5f) }
    }
    private val letters = CharArray(keys.size) { keys[it].first }
    private val keyX = FloatArray(keys.size) { keys[it].second }
    private val keyY = FloatArray(keys.size) { keys[it].third }
    private val reader = Swipe()

    fun swipe(word: String, dictionaries: Array<ByteArray>, learned: Array<String> = emptyArray(), miss: Double = 0.0, random: Random = Random(1)): List<String> {
        val places = word.mapNotNull { c -> keys.find { it.first == c } }
            .map { floatArrayOf(it.second + (random.nextGaussian() * miss).toFloat(), it.third + (random.nextGaussian() * miss).toFloat()) }
        val way = places.zipWithNext().flatMap { (a, b) ->
            val steps = 1 + (Math.hypot((b[0] - a[0]).toDouble(), (b[1] - a[1]).toDouble()) * 8).toInt()
            (0 until steps).map { i -> FloatArray(2) { a[it] + (b[it] - a[it]) * i / steps } }
        } + places.takeLast(1)
        // A finger rounds its corners.
        val round = way.indices.map { i ->
            val near = minOf(2, i, way.size - 1 - i)
            FloatArray(2) { axis -> (way.subList(i - near, i + near + 1).sumOf { it[axis].toDouble() } / (2 * near + 1)).toFloat() }
        }
        return reader.read(dictionaries, learned, letters, keyX, keyY, FloatArray(round.size) { round[it][0] }, FloatArray(round.size) { round[it][1] }).toList()
    }
}

private fun swipes() {
    val files = listOf("id", "en").map { File("build/assets/$it.dict").readBytes() }.toTypedArray()
    val finger = Finger(Layouts.letters)
    for (word in "selamat pagi dunia keyboard terima kasih because yang tidak hello tomorrow".split(' ')) {
        val got = finger.swipe(word, files)
        check("swipe $word" + if (got.firstOrNull() == word) "" else ", got $got", got.firstOrNull() == word)
    }
    check("swipe: marks and capitals come from the dictionary", finger.swipe("dont", files).first() == "don't" && "Jakarta" in finger.swipe("jakarta", files))
    check("swipe: learned words", "qzpk" !in finger.swipe("qzpk", files) && finger.swipe("qzpk", files, arrayOf("lain", "qzpk")).first() == "qzpk")
    check("swipe: offensive words are not offered", "anjing" !in finger.swipe("anjing", files))
    check("swipe: a point is no word", finger.swipe("a", files).isEmpty() && finger.swipe("", files).isEmpty())
    check("swipe: a file that is no dictionary", finger.swipe("yang", arrayOf(ByteArray(3), ByteArray(100))).isEmpty())
    // Every fortieth of the usual words, with a finger that is rather careless.
    for ((miss, first, three) in listOf(Triple(0.0, 85, 97), Triple(0.2, 80, 95))) {
        val random = Random(7)
        val words = listOf("id", "en").flatMap { name ->
            File("../dictionaries/$name.txt").readLines().map { it.split(' ') }.filter { it[1].toInt() >= 90 && it[0].toSet().size > 2 }
                .map { it[0] }.filter { word -> word.all { it in 'a'..'z' } }.filterIndexed { i, _ -> i % 40 == 0 }
        }
        val got = words.map { it to finger.swipe(it, files, miss = miss, random = random) }
        val right = got.count { it.first == it.second.firstOrNull() } * 100 / words.size
        val offered = got.count { it.first in it.second } * 100 / words.size
        check("swipe: ${words.size} words, missed by $miss keys: $right% first, $offered% among three", right >= first && offered >= three)
    }
    val spanish = Finger(Layouts.letters(Alphabet.read(File("../plugins/spanish/assets/layout.txt").readLines())!!))
    val words = arrayOf(File("../plugins/spanish/build/assets/words.dict").readBytes())
    check("swipe: Spanish letters", spanish.swipe("mañana", words).first() == "mañana" && spanish.swipe("tambien", words).first() == "también")
    check("swipe: a space before the next word", listOf("a", "1", "a.", "a,", "(a)").all { Typing.needsSpace(it) } &&
        listOf("", "a ", "(", "\n", "\"", "@", "a-").none { Typing.needsSpace(it) })
}

fun main() {
    swipes()
    kept()
    sizes()
    tablets()
    themes()
    clipboard()
    spanish()
    plugins()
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
