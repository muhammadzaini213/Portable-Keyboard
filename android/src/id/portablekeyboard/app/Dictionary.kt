package id.portablekeyboard.app

/**
 * A read-only word list, made by scripts/dictionary.py. The words stay in one byte array as a
 * prefix tree (spec/SUGGESTIONS.md, "Dictionary file"); looking something up makes no objects.
 */
class Dictionary(internal val data: ByteArray) {
    internal val letters: CharArray
    private val endings: List<String>
    private val beginnings: List<String>

    /** Where the first node starts. */
    internal val root: Int

    init {
        require(data.size > 6 && String(data, 0, 4, Charsets.US_ASCII) == "PKD1") { "not a dictionary" }
        var at = 4
        letters = CharArray(byte(at++)) { i -> ((byte(5 + 2 * i) shl 8) or byte(6 + 2 * i)).toChar() }
        at += 2 * letters.size
        val size = byte(at++)
        val affixes = String(data, at, size, Charsets.UTF_8).split('|')
        endings = affixes[0].split(' ').filter { it.isNotEmpty() }
        beginnings = affixes.getOrElse(1) { "" }.split(' ').filter { it.isNotEmpty() }
        root = at + size
    }

    internal fun byte(at: Int) = data[at].toInt() and 255

    /** True for a word in the list, or one made from it with a usual ending or beginning. */
    fun knows(word: String): Boolean {
        val lower = word.lowercase()
        if (has(lower)) return true
        for (ending in endings) {
            if (lower.length > ending.length + 2 && lower.endsWith(ending)) {
                val stem = lower.dropLast(ending.length)
                if (has(stem) || beginnings.any { stem.length > it.length + 2 && stem.startsWith(it) && has(stem.substring(it.length)) }) return true
            }
        }
        for (beginning in beginnings) {
            if (lower.length > beginning.length + 2 && lower.startsWith(beginning) && has(lower.substring(beginning.length))) return true
        }
        // anak-anak, mobil-mobilan
        val parts = lower.split('-')
        return parts.size > 1 && parts.all { it.length > 1 && knows(it) }
    }

    /** [word] is in lower case; the list may hold it with capitals. */
    private fun has(word: String): Boolean = has(word, 0, root, data.size)

    private fun has(word: String, from: Int, start: Int, end: Int): Boolean {
        var at = start
        while (at < end) {
            val head = byte(at++)
            val length = head and 63
            var matches = from + length <= word.length
            for (i in 0 until length) {
                if (matches && letters[byte(at + i)].lowercaseChar() != word[from + i]) matches = false
            }
            at += length
            if (head and TERMINAL != 0) {
                if (matches && from + length == word.length) return true
                at++
            }
            if (head and CHILDREN != 0) {
                at++
                var size = 0
                var shift = 0
                do {
                    val b = byte(at++)
                    size = size or ((b and 127) shl shift)
                    shift += 7
                } while (b and 128 != 0)
                // Two branches can match: "Mark" and "mark" differ only in the capital.
                if (matches && has(word, from + length, at, at + size)) return true
                at += size
            }
        }
        return false
    }

    internal companion object {
        const val TERMINAL = 128
        const val CHILDREN = 64
    }
}
