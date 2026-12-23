package id.portablekeyboard.app

/** What a key does. */
enum class KeyType { TEXT, SPACE, SHIFT, BACKSPACE, ENTER, SYMBOLS, MORE_SYMBOLS, NUMPAD, LETTERS, EMOJI, LANGUAGE }

/** One key. [x] and [width] are in units: a keyboard is [KeyboardLayout.COLUMNS] units wide. */
class Key(val type: KeyType, val text: String, val x: Float, val width: Float, private val own: String? = null) {
    val right get() = x + width

    /** What a long press offers, the nearest first. */
    val alternatives: String get() = if (type == KeyType.TEXT) own ?: Layouts.alternatives[text].orEmpty() else ""
}

/** Rows of keys, placed as on Gboard (spec/KEYBOARD.md). No Android classes here, so it can be checked without a phone. */
class KeyboardLayout(val rows: List<List<Key>>) {

    /** The key at a place: [x] in units, [y] in rows. Never null: gaps belong to the nearest key. */
    fun keyAt(x: Float, y: Float): Key {
        val row = rows[y.toInt().coerceIn(firstRow, rows.size - 1)]
        for (key in row) if (x < key.right) return key
        return row.last()
    }

    /** Rows above this one are empty: a plugin's panel covers them. */
    val firstRow = rows.indexOfFirst { it.isNotEmpty() }

    /** Letter pages have capitals and take part in Shift. */
    val hasLetters = rows[firstRow][0].text.firstOrNull()?.isLetter() == true

    fun find(type: KeyType): Key? {
        for (row in rows) for (key in row) if (key.type == type) return key
        return null
    }

    fun find(text: String): Key? {
        for (row in rows) for (key in row) if (key.type == KeyType.TEXT && key.text == text) return key
        return null
    }

    fun rowOf(key: Key): Int = rows.indexOfFirst { key in it }

    companion object {
        const val COLUMNS = 10f
    }
}

/** The letters of a language: three rows, and what a long press offers where it differs from the usual. */
class Alphabet(val name: String, val rows: List<String>, val alternatives: Map<String, String>) {
    companion object {
        /**
         * Reads layout.txt of a language plugin (spec/PLUGINS.md):
         *
         *   name Español
         *   row qwertyuiop        three of them
         *   long a áàâ            as many as needed
         *
         * Null when it cannot be a keyboard.
         */
        fun read(lines: List<String>): Alphabet? {
            var name = ""
            val rows = ArrayList<String>()
            val alternatives = HashMap<String, String>()
            for (line in lines) {
                val words = line.trim().split(' ').filter { it.isNotEmpty() }
                when (words.firstOrNull()) {
                    "name" -> name = words.drop(1).joinToString(" ")
                    "row" -> rows.add(words.getOrNull(1) ?: return null)
                    "long" -> alternatives[words.getOrNull(1) ?: return null] = words.getOrNull(2).orEmpty()
                }
            }
            val fits = rows.size == 3 && rows[0].length <= 12 && rows[1].length <= 12 && rows[2].length <= 9
            return if (name.isNotEmpty() && fits && rows.all { row -> row.all { it.isLetter() } }) Alphabet(name, rows, alternatives) else null
        }
    }
}

object Layouts {
    /** The built-in language. */
    val latin = Alphabet("", listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), emptyMap())

    val letters = letters(latin)

    /** Letters with @ or / within reach, for e-mail and web address fields. */
    val email = letters(latin, "@")
    val url = letters(latin, "/")

    /** The letter page. The [emoji] key and the [language] key each take one unit from the space bar. */
    fun letters(alphabet: Alphabet, left: String = ",", emoji: Boolean = false, language: Boolean = false): KeyboardLayout {
        fun wide(letters: String): List<Key> {
            val width = Math.min(1f, KeyboardLayout.COLUMNS / letters.length)
            return Row((KeyboardLayout.COLUMNS - width * letters.length) / 2).letters(letters, width, alphabet).keys
        }
        val bottom = Row().add(KeyType.SYMBOLS, 1.5f).chars(left)
        if (emoji) bottom.add(KeyType.EMOJI, 1f)
        if (language) bottom.add(KeyType.LANGUAGE, 1f)
        bottom.add(KeyType.SPACE, 5f - (if (emoji) 1 else 0) - (if (language) 1 else 0)).chars(".").add(KeyType.ENTER, 1.5f)
        return KeyboardLayout(listOf(
            wide(alphabet.rows[0]), wide(alphabet.rows[1]),
            Row().add(KeyType.SHIFT, 1.5f).letters(alphabet.rows[2], 7f / alphabet.rows[2].length, alphabet)
                .add(KeyType.BACKSPACE, 1.5f).keys,
            bottom.keys,
        ))
    }

    /**
     * The letter page of a tablet, as Gboard has it: Backspace and Enter end the upper rows, there
     * is a Shift on each side, and comma and full stop stand next to the letters.
     */
    fun tablet(alphabet: Alphabet, left: String = ",", emoji: Boolean = false, language: Boolean = false): KeyboardLayout {
        val (first, second, third) = alphabet.rows
        val columns = maxOf(first.length + 1, second.length + 1, third.length + 4)
        val unit = KeyboardLayout.COLUMNS / columns
        val room = columns - second.length
        val indent = if (room >= 2) 0.5f else 0f
        val shift = (columns - third.length - 2) / 2f * unit
        val bottom = Row().add(KeyType.SYMBOLS, 1.5f * unit)
        if (emoji) bottom.add(KeyType.EMOJI, unit)
        if (language) bottom.add(KeyType.LANGUAGE, unit)
        // The comma has its place above.
        bottom.chars(if (left == ",") "/" else left, unit)
        bottom.add(KeyType.SPACE, KeyboardLayout.COLUMNS - bottom.end - 2.5f * unit).chars("-", unit).add(KeyType.SYMBOLS, 1.5f * unit)
        return KeyboardLayout(listOf(
            Row().letters(first, unit, alphabet).add(KeyType.BACKSPACE, (columns - first.length) * unit).keys,
            Row(indent * unit).letters(second, unit, alphabet).add(KeyType.ENTER, (room - indent) * unit).keys,
            Row().add(KeyType.SHIFT, shift).letters(third, unit, alphabet).chars(",.", unit).add(KeyType.SHIFT, shift).keys,
            bottom.keys,
        ))
    }

    /** Under a plugin's panel. The way back is always the keyboard's own. */
    val panel = KeyboardLayout(listOf(
        emptyList(), emptyList(), emptyList(),
        Row().add(KeyType.LETTERS, 1.5f).add(KeyType.SPACE, 5.5f).add(KeyType.BACKSPACE, 1.5f).add(KeyType.ENTER, 1.5f).keys
    ))

    val number = pad("-", null, ",", ".")
    val phone = pad("-", "+", "*", "#")
    val date = pad("/", ":", "-", null)

    /** Big digits. A null is a space bar in that place. */
    private fun pad(first: String, second: String?, left: String, right: String?) = KeyboardLayout(
        listOf(
            Row().chars("123", PAD).keyOrSpace(first, SIDE).keys,
            Row().chars("456", PAD).keyOrSpace(second, SIDE).keys,
            Row().chars("789", PAD).add(KeyType.BACKSPACE, SIDE).keys,
            Row().chars(left, PAD).chars("0", PAD).keyOrSpace(right, PAD).add(KeyType.ENTER, SIDE).keys,
        )
    )

    private const val PAD = 2.7f
    private const val SIDE = 1.9f

    val symbols = KeyboardLayout(
        listOf(
            Row().chars("1234567890").keys,
            Row().chars("@#$" + "_&-+()/").keys,
            Row().add(KeyType.MORE_SYMBOLS, 1.5f).chars("*\"':;!?").add(KeyType.BACKSPACE, 1.5f).keys,
            Row().add(KeyType.LETTERS, 1.5f).chars(",").add(KeyType.NUMPAD, 1f)
                .add(KeyType.SPACE, 4f).chars(".").add(KeyType.ENTER, 1.5f).keys,
        )
    )

    val moreSymbols = KeyboardLayout(
        listOf(
            Row().chars("~`|•√π÷×§∆").keys,
            Row().chars("£¢€¥^°={}\\").keys,
            Row().add(KeyType.SYMBOLS, 1.5f).chars("%©®™✓[]").add(KeyType.BACKSPACE, 1.5f).keys,
            bottomRow(KeyType.LETTERS, "<", ">"),
        )
    )

    /** The number pad behind the 1234 key. */
    val numpad = KeyboardLayout(
        listOf(
            Row().chars("+", 1.5f).chars("123", 7f / 3).chars("%", 1.5f).keys,
            Row().chars("-", 1.5f).chars("456", 7f / 3).add(KeyType.SPACE, 1.5f).keys,
            Row().chars("*", 1.5f).chars("789", 7f / 3).add(KeyType.BACKSPACE, 1.5f).keys,
            Row().add(KeyType.LETTERS, 1.5f).chars(",").add(KeyType.SYMBOLS, 4f / 3)
                .chars("0", 7f / 3).chars("=.", 3.5f / 3).add(KeyType.ENTER, 1.5f).keys,
        )
    )

    /** Long-press alternatives (spec/KEYBOARD.md). A digit in front is also shown on the key. */
    val alternatives: Map<String, String> = mapOf(
        "q" to "1", "w" to "2", "e" to "3éèêëē", "r" to "4", "t" to "5",
        "y" to "6ýÿ", "u" to "7úùûüū", "i" to "8íìîïī", "o" to "9óòôöõø", "p" to "0",
        "a" to "áàâäãåæ", "s" to "śšß", "c" to "çćč", "n" to "ñń", "z" to "žź",
        "1" to "¹½⅓¼⅛", "2" to "²⅔", "3" to "³¾⅜", "4" to "⁴", "5" to "⅝", "7" to "⅞", "0" to "ⁿ∅",
        "." to ",?!:;'\"@", "," to ";:'\"",
        "-" to "_–—·", "'" to "’‘‚‹›", "\"" to "”“„«»", "?" to "¿‽", "!" to "¡",
        "(" to "[{<", ")" to "]}>", "/" to "\\|", "+" to "±", "*" to "×★†‡", "$" to "€£¥¢₱",
        "#" to "№", "%" to "‰℅", "=" to "≠≈∞", "<" to "≤‹«", ">" to "≥›»",
        "•" to "♪♥♠♦♣", "π" to "ΠΩμ", "°" to "′″", "§" to "¶",
    )

    private fun bottomRow(page: KeyType, left: String = ",", right: String = ".") = Row()
        .add(page, 1.5f).chars(left).add(KeyType.SPACE, 5f).chars(right).add(KeyType.ENTER, 1.5f).keys

    private class Row(private var x: Float = 0f) {
        val end get() = x
        val keys = ArrayList<Key>()

        fun add(type: KeyType, width: Float, text: String = ""): Row {
            keys.add(Key(type, text, x, width))
            x += width
            return this
        }

        fun keyOrSpace(text: String?, width: Float) =
            if (text == null) add(KeyType.SPACE, width) else add(KeyType.TEXT, width, text)

        fun letters(letters: String, width: Float, alphabet: Alphabet): Row {
            for (c in letters) {
                keys.add(Key(KeyType.TEXT, c.toString(), x, width, alphabet.alternatives[c.toString()]))
                x += width
            }
            return this
        }

        fun chars(chars: String, width: Float = 1f): Row {
            for (c in chars) add(KeyType.TEXT, width, c.toString())
            return this
        }
    }
}
