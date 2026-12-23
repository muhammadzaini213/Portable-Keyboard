package id.portablekeyboard.app

/** Words the user taught the keyboard. Kept in memory; [text] and [load] are for the file. */
class Learned {
    /** In lower case, to the word as it was typed. The oldest first. */
    private val words = LinkedHashMap<String, String>()
    /** Seen once. Never saved, so a word typed a single time leaves no trace. */
    private val once = LinkedHashSet<String>()

    @Synchronized fun knows(word: String) = word.lowercase() in words

    @Synchronized fun startingWith(prefix: String): List<String> =
        words.entries.filter { it.key.startsWith(prefix) }.map { it.value }.takeLast(3)

    @Synchronized fun all(): Array<String> = words.values.toTypedArray()

    /** A finished word that is in no dictionary. True when it is learned now. */
    @Synchronized fun typed(word: String): Boolean {
        val key = word.lowercase()
        if (!worthLearning(word) || key in words) return false
        if (once.add(key)) {
            if (once.size > MAX_ONCE) once.remove(once.first())
            return false
        }
        return add(word)
    }

    /** The user chose [word] over the suggestions. */
    @Synchronized fun add(word: String): Boolean {
        val key = word.lowercase()
        if (!worthLearning(word)) return false
        once.remove(key)
        words.remove(key)
        words[key] = word
        if (words.size > MAX_WORDS) words.remove(words.keys.first())
        return true
    }

    @Synchronized fun clear() {
        words.clear()
        once.clear()
    }

    @Synchronized fun text(): String = words.values.joinToString("\n")

    @Synchronized fun load(text: String) {
        words.clear()
        for (line in text.lineSequence()) if (worthLearning(line)) words[line.lowercase()] = line
    }

    private fun worthLearning(word: String) =
        word.length in 2..Suggester.MAX_TYPED && word.first().isLetter() && word.last().isLetter() &&
            word.all { it.isLetter() || it == '\'' || it == '-' }

    private companion object {
        const val MAX_WORDS = 5000
        const val MAX_ONCE = 500
    }
}
