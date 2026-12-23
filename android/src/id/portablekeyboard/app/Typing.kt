package id.portablekeyboard.app

/** What counts as a word in the text before the cursor. No Android classes. */
object Typing {
    fun isWordChar(c: Char) = c.isLetter() || c == '\'' || c == '-'

    /** The word that ends at the end of [before], or "" when the cursor stands inside one. */
    fun wordAt(before: CharSequence, after: CharSequence): String {
        if (after.isNotEmpty() && (after[0].isLetterOrDigit())) return ""
        var start = before.length
        while (start > 0 && isWordChar(before[start - 1])) start--
        // "abc123def" and "@name" are no words.
        if (start > 0 && (before[start - 1].isDigit() || before[start - 1] in "@#/_")) return ""
        val word = before.substring(start)
        return if (word.firstOrNull()?.isLetter() == true) word else ""
    }

    /** Whether a new word needs a space after [before]. */
    fun needsSpace(before: CharSequence): Boolean {
        val last = before.lastOrNull() ?: return false
        return last.isLetterOrDigit() || last in ".,!?:;)]}%"
    }

    /** Signs that end a word and may correct it. */
    fun endsWord(text: String) = text.length == 1 && text[0] in ".,!?:;)"
}
