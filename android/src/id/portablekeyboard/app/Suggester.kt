package id.portablekeyboard.app

import java.text.Normalizer

/** What to show for a typed word. */
class Suggestions(
    /** The word as it was typed. */
    val typed: String,
    /** Up to three words from left to right. Empty when there is nothing to offer. */
    val shown: List<String>,
    /** What Space puts in place of [typed], or null to leave it alone. */
    val correction: String?,
) {
    companion object {
        val NONE = Suggestions("", emptyList(), null)
    }
}

/**
 * Finds words for what was typed: beginnings, near misses and learned words (spec/SUGGESTIONS.md).
 * Every candidate scores its weight (13 more is twice as frequent) minus what the difference costs.
 * No Android classes, so it can be checked without a phone. Not safe for two threads at once.
 */
class Suggester(private val dictionaries: List<Dictionary>) {

    private class Candidate(val word: String, val score: Int, val cost: Int, val weight: Int)

    private var typed = ""
    private var maxCost = 0
    /** The same for words that go on: with few letters typed, a mistake in them says nothing. */
    private var maxBegun = 0
    /** The best few candidates, the best first, each word once. */
    private val best = ArrayList<Candidate>()
    /** The best two that are whole words rather than longer ones. */
    private val whole = ArrayList<Candidate>()

    private val rows = Array(MAX_DEPTH + 1) { IntArray(MAX_TYPED + 1) }
    private val spelled = CharArray(MAX_DEPTH + 1)
    private val lower = CharArray(MAX_DEPTH + 1)
    /** The cheapest way to see the first letters of a word as all that was typed, so far. */
    private val begun = IntArray(MAX_DEPTH + 1)

    fun knows(word: String, learned: Learned? = null) =
        learned?.knows(word) == true || dictionaries.any { it.knows(word) }

    fun suggest(word: String, learned: Learned? = null): Suggestions {
        if (word.isEmpty() || word.length > MAX_TYPED) return Suggestions.NONE
        typed = word.lowercase()
        maxCost = when (typed.length) {
            1, 2 -> MARK
            3, 4 -> 110
            else -> 170
        }
        maxBegun = if (typed.length <= 3) MARK else maxCost
        best.clear()
        whole.clear()
        val first = rows[0]
        first[0] = 0
        for (j in 1..typed.length) first[j] = first[j - 1] + extra(j)
        begun[0] = FAR
        for (dictionary in dictionaries) search(dictionary, dictionary.root, dictionary.data.size, 0)
        learned?.startingWith(typed)?.forEach {
            val rest = it.length - typed.length
            offer(Candidate(it, LEARNED - rest * LONGER, if (rest == 0) 0 else FAR, LEARNED), wholeWord = false)
        }

        val known = knows(word, learned)
        val fix = if (known) null else correction()
        val others = best.map { cased(it.word, word) }.filter { it != word }.distinct()
        val shown = when {
            // The word is fine: it stays in the middle.
            known -> listOfNotNull(others.getOrNull(0), word, others.getOrNull(1)).let {
                if (others.isEmpty()) listOf("", word) else it
            }
            fix != null -> cased(fix.word, word).let { listOf(word, it) + (others - it).take(1) }
            else -> listOf(word) + others.take(2)
        }
        return Suggestions(word, shown, fix?.let { cased(it.word, word) })
    }

    // --- Correction ---------------------------------------------------------

    /** The word that was surely meant, if there is one. */
    private fun correction(): Candidate? {
        val first = whole.firstOrNull() ?: return null
        // "dont" and "im" need only their mark.
        if (first.cost <= MARK) return if (typed.length > 1) first else null
        // Abbreviations, codes and names in capitals are left alone.
        if (typed.length < 3 || typed.none { Keys.plain(it) in "aeiou" }) return null
        if (!typed.all { c -> c in 'a'..'z' || dictionaries.any { it.letters.contains(c) } }) return null
        if (first.weight < 60 || first.cost > (if (typed.length >= 7) 150 else 110)) return null
        if (first.score < 0) return null
        val second = whole.getOrNull(1)
        return if (second != null && first.score - second.score < CLEAR_LEAD) null else first
    }

    // --- Search -------------------------------------------------------------

    private fun search(dictionary: Dictionary, start: Int, end: Int, depth: Int) {
        val n = typed.length
        var at = start
        while (at < end) {
            val head = dictionary.byte(at++)
            val length = head and 63
            var alive = depth + length <= MAX_DEPTH
            for (i in 0 until length) {
                if (!alive) break
                alive = step(depth + i + 1, dictionary.letters[dictionary.byte(at + i)])
            }
            at += length
            val now = depth + length
            if (head and Dictionary.TERMINAL != 0) {
                val weight = dictionary.byte(at++)
                // Weight 0 is known but never offered.
                if (alive && weight > 0) {
                    val exact = rows[now][n]
                    val longer = begun[now]
                    if (exact <= maxCost) offer(Candidate(word(now), weight - exact, exact, weight), wholeWord = true)
                    else if (longer <= maxBegun + UNFINISHED + now * LONGER) offer(Candidate(word(now), weight - longer, longer, weight), wholeWord = false)
                }
            }
            if (head and Dictionary.CHILDREN != 0) {
                val highest = dictionary.byte(at++)
                var size = 0
                var shift = 0
                do {
                    val b = dictionary.byte(at++)
                    size = size or ((b and 127) shl shift)
                    shift += 7
                } while (b and 128 != 0)
                if (alive && worth(highest, now)) search(dictionary, at, at + size, now)
                at += size
            }
        }
    }

    /** Adds the letter at [depth] to the table of differences. False when nothing below can match. */
    private fun step(depth: Int, letter: Char): Boolean {
        val c = letter.lowercaseChar()
        spelled[depth] = letter
        lower[depth] = c
        val n = typed.length
        val before = rows[depth - 1]
        val row = rows[depth]
        val missing = when {
            c == '\'' || c == '-' -> MARK
            depth > 1 && lower[depth - 1] == c -> DOUBLE
            else -> MISSING
        }
        row[0] = before[0] + missing
        var least = row[0]
        for (j in 1..n) {
            val t = typed[j - 1]
            var cost = before[j - 1] + if (t == c) 0 else Keys.swapCost(t, c) + if (depth == 1 && j == 1 && Keys.plain(t) != Keys.plain(c)) FIRST else 0
            cost = minOf(cost, before[j] + missing, row[j - 1] + extra(j))
            if (depth > 1 && j > 1 && t == lower[depth - 1] && typed[j - 2] == c && t != c) {
                cost = minOf(cost, rows[depth - 2][j - 2] + SWAPPED)
            }
            row[j] = cost
            if (cost < least) least = cost
        }
        begun[depth] = minOf(begun[depth - 1], before[n] + UNFINISHED) + LONGER
        return least <= maxCost || begun[depth] <= maxBegun + UNFINISHED + depth * LONGER
    }

    private fun extra(j: Int) = if (j > 1 && typed[j - 1] == typed[j - 2]) DOUBLE else EXTRA

    /** Whether words below can still beat what was found. */
    private fun worth(highest: Int, depth: Int): Boolean {
        val row = rows[depth]
        var least = begun[depth]
        for (j in 0..typed.length) if (row[j] < least) least = row[j]
        val score = highest - least
        return best.size < KEEP || score > best.last().score || whole.size < 2 || score > whole.last().score
    }

    private fun word(length: Int) = String(spelled, 1, length)

    private fun offer(candidate: Candidate, wholeWord: Boolean) {
        insert(best, candidate, KEEP)
        if (wholeWord) insert(whole, candidate, 2)
    }

    private fun insert(list: ArrayList<Candidate>, candidate: Candidate, keep: Int) {
        val same = list.indexOfFirst { it.word.equals(candidate.word, ignoreCase = true) }
        if (same >= 0) {
            if (list[same].score >= candidate.score) return
            list.removeAt(same)
        }
        var i = list.size
        while (i > 0 && list[i - 1].score < candidate.score) i--
        if (i < keep) list.add(i, candidate)
        if (list.size > keep) list.removeAt(list.size - 1)
    }

    companion object {
        const val MAX_TYPED = 32
        private const val MAX_DEPTH = 40
        private const val KEEP = 5
        private const val FAR = 10_000

        // What a difference costs. 13 is a factor of two in frequency.
        private const val MARK = 8 // a missing ' or -
        private const val DOUBLE = 35 // letter for leter, or the other way round
        private const val MISSING = 75
        private const val EXTRA = 75
        private const val SWAPPED = 55 // yagn for yang
        private const val FIRST = 30 // the first letter is rarely wrong
        private const val UNFINISHED = 10
        private const val LONGER = 3 // for each letter still to come
        private const val LEARNED = 200
        private const val CLEAR_LEAD = 15

        /** [word] with the capitals of what was [typed]. */
        fun cased(word: String, typed: String): String = when {
            typed.length > 1 && typed.any { it.isLetter() } && typed == typed.uppercase() -> word.uppercase()
            typed.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}

/** Which letters sit next to each other. */
object Keys {
    private const val NEIGHBOUR = 60
    private const val OTHER = 110
    private const val VOWEL = 85
    private const val ACCENT = 8 // "tambien" for "también"
    private const val WRONG_ACCENT = 120 // nobody types an accent by mistake

    /** Letters without their accents, up to the end of the Latin letters. */
    private val plain = CharArray(0x250) { i ->
        Normalizer.normalize(i.toChar().toString(), Normalizer.Form.NFD)[0]
    }

    fun plain(c: Char): Char = if (c.code < plain.size) plain[c.code] else c
    private val near = Array(26) { BooleanArray(26) }

    init {
        val rows = Layouts.letters.rows.take(3).map { row -> row.filter { it.type == KeyType.TEXT } }
        for ((y, row) in rows.withIndex()) for (a in row) for (other in y - 1..y + 1) {
            for (b in rows.getOrNull(other).orEmpty()) {
                val apart = Math.abs((a.x + a.width / 2) - (b.x + b.width / 2))
                if (a !== b && apart <= 1.01f) near[a.text[0] - 'a'][b.text[0] - 'a'] = true
            }
        }
    }

    /** What it costs to read the typed letter [typed] as [meant]. */
    fun swapCost(typed: Char, meant: Char): Int {
        val a = plain(typed)
        val b = plain(meant)
        return if (a == b) (if (a == typed) ACCENT else WRONG_ACCENT) else plainCost(a, b)
    }

    private fun plainCost(a: Char, b: Char): Int = when {
        a !in 'a'..'z' || b !in 'a'..'z' -> OTHER
        near[a - 'a'][b - 'a'] -> NEIGHBOUR
        a in "aeiou" && b in "aeiou" -> VOWEL
        else -> OTHER
    }
}
