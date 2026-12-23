package id.portablekeyboard.app

/** What a key does. */
enum class KeyType { TEXT, SPACE, SHIFT, BACKSPACE, ENTER, SYMBOLS, LETTERS }

/** One key. [x] and [width] are in units: a keyboard is [KeyboardLayout.COLUMNS] units wide. */
class Key(val type: KeyType, val text: String, val x: Float, val width: Float) {
    val right get() = x + width
}

/** Rows of keys (spec/KEYBOARD.md). No Android classes here, so it can be checked without a phone. */
class KeyboardLayout(val rows: List<List<Key>>) {

    /** The key at a place: [x] in units, [y] in rows. Never null: gaps belong to the nearest key. */
    fun keyAt(x: Float, y: Float): Key {
        val row = rows[y.toInt().coerceIn(0, rows.size - 1)]
        for (key in row) if (x < key.right) return key
        return row.last()
    }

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
    val letters = KeyboardLayout(
        listOf(
            Row().chars("qwertyuiop").keys,
            Row(0.5f).chars("asdfghjkl").keys,
            Row().add(KeyType.SHIFT, 1.5f).chars("zxcvbnm").add(KeyType.BACKSPACE, 1.5f).keys,
            bottomRow(KeyType.SYMBOLS),
        )
    )

    val symbols = KeyboardLayout(
        listOf(
            Row().chars("1234567890").keys,
            Row().chars("@#$" + "_&-+()/").keys,
            Row().chars("*\"':;!?", 8.5f / 7).add(KeyType.BACKSPACE, 1.5f).keys,
            bottomRow(KeyType.LETTERS),
        )
    )

    private fun bottomRow(page: KeyType) = Row()
        .add(page, 1.5f).chars(",").add(KeyType.SPACE, 5f).chars(".").add(KeyType.ENTER, 1.5f).keys

    private class Row(private var x: Float = 0f) {
        val keys = ArrayList<Key>()

        fun add(type: KeyType, width: Float, text: String = ""): Row {
            keys.add(Key(type, text, x, width))
            x += width
            return this
        }

        fun chars(chars: String, width: Float = 1f): Row {
            for (c in chars) add(KeyType.TEXT, width, c.toString())
            return this
        }
    }
}
