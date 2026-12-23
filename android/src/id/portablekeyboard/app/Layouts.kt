package id.portablekeyboard.app

/** What a key does. */
enum class KeyType { TEXT, SPACE, SHIFT, BACKSPACE, ENTER, SYMBOLS, MORE_SYMBOLS, NUMPAD, LETTERS, EMOJI }

/** One key. [x] and [width] are in units: a keyboard is [KeyboardLayout.COLUMNS] units wide. */
class Key(val type: KeyType, val text: String, val x: Float, val width: Float) {
    val right get() = x + width

    /** What a long press offers, the nearest first. */
    val alternatives: String get() = if (type == KeyType.TEXT) Layouts.alternatives[text].orEmpty() else ""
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
    val hasLetters = rows[firstRow][0].text == "q"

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

object Layouts {
    val letters = letters(",")

    /** The same while the Emoji plugin is on. */
    val lettersWithEmoji = KeyboardLayout(letters.rows.dropLast(1) + listOf(
        Row().add(KeyType.SYMBOLS, 1.5f).chars(",").add(KeyType.EMOJI, 1f)
            .add(KeyType.SPACE, 4f).chars(".").add(KeyType.ENTER, 1.5f).keys
    ))

    /** Under a plugin's panel. The way back is always the keyboard's own. */
    val panel = KeyboardLayout(listOf(
        emptyList(), emptyList(), emptyList(),
        Row().add(KeyType.LETTERS, 1.5f).add(KeyType.SPACE, 5.5f).add(KeyType.BACKSPACE, 1.5f).add(KeyType.ENTER, 1.5f).keys
    ))

    /** Letters with @ or / within reach, for e-mail and web address fields. */
    val email = letters("@")
    val url = letters("/")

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

    private fun letters(left: String) = KeyboardLayout(
        listOf(
            Row().chars("qwertyuiop").keys,
            Row(0.5f).chars("asdfghjkl").keys,
            Row().add(KeyType.SHIFT, 1.5f).chars("zxcvbnm").add(KeyType.BACKSPACE, 1.5f).keys,
            bottomRow(KeyType.SYMBOLS, left),
        )
    )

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
        val keys = ArrayList<Key>()

        fun add(type: KeyType, width: Float, text: String = ""): Row {
            keys.add(Key(type, text, x, width))
            x += width
            return this
        }

        fun keyOrSpace(text: String?, width: Float) =
            if (text == null) add(KeyType.SPACE, width) else add(KeyType.TEXT, width, text)

        fun chars(chars: String, width: Float = 1f): Row {
            for (c in chars) add(KeyType.TEXT, width, c.toString())
            return this
        }
    }
}
