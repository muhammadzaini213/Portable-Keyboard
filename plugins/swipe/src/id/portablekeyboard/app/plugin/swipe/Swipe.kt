package id.portablekeyboard.app.plugin.swipe

import id.portablekeyboard.plugin.SwipeReader
import java.text.Normalizer

/**
 * Finds the words whose letters lie along a swipe (spec/PLUGINS.md, "Swipe plugin"). Every word of the dictionaries
 * scores its weight (13 more is twice as frequent) minus how far the finger stayed from its way.
 * No Android classes, so it can be checked without a phone.
 */
class Swipe : SwipeReader {

    private class Found(val word: String, val score: Float)
    private val best = ArrayList<Found>()

    // --- The swipe that is being read ---
    private var count = 0
    private var step = 0f
    private val px = FloatArray(MAX_POINTS)
    private val py = FloatArray(MAX_POINTS)
    private var keys = 0
    private var keyX = FloatArray(0)
    private var keyY = FloatArray(0)

    /** For every key and point: what it costs that the letter was meant there. */
    private var near = emptyArray<FloatArray>()

    /** For every two keys, the points up to here: what it costs that the finger was on its way between them. Made when needed. */
    private var ways = arrayOfNulls<FloatArray>(0)

    // --- The place in the dictionary ---
    private var data = ByteArray(0)
    private var letters = CharArray(0)
    /** The key of each letter of the dictionary, or -1: a swipe passes over ' and -. */
    private var keyOf = IntArray(0)
    private val spelled = CharArray(MAX_DEPTH + 1)
    private val keyAt = IntArray(MAX_DEPTH + 1)
    /** The cheapest way to have reached the last letter at each point. Some depths share one. */
    private val rows = arrayOfNulls<FloatArray>(MAX_DEPTH + 1)
    private val buffers = Array(MAX_DEPTH + 1) { FloatArray(MAX_POINTS) }

    override fun read(
        dictionaries: Array<ByteArray>, learned: Array<String>,
        letters: CharArray, keyX: FloatArray, keyY: FloatArray, x: FloatArray, y: FloatArray,
    ): Array<String> {
        best.clear()
        if (letters.isEmpty() || !walk(x, y)) return emptyArray()
        keys = letters.size
        this.keyX = keyX
        this.keyY = keyY
        near = Array(keys) { k ->
            FloatArray(count) { i ->
                // People aim best where they start and stop.
                (if (i == 0 || i == count - 1) END else LETTER) * (square(px[i] - keyX[k]) + square(py[i] - keyY[k]))
            }
        }
        ways = arrayOfNulls(keys * keys)
        for (dictionary in dictionaries) search(dictionary, letters)
        for (word in learned) if (word.length <= MAX_DEPTH) one(word, letters)
        return Array(best.size) { best[it].word }
    }

    /** Points at equal distances along the swipe. False when it goes nowhere. */
    private fun walk(x: FloatArray, y: FloatArray): Boolean {
        var length = 0f
        for (i in 1 until x.size) length += distance(x[i] - x[i - 1], y[i] - y[i - 1])
        if (length < 0.1f) return false
        count = (length / STEP).toInt().coerceIn(7, MAX_POINTS - 1) + 1
        step = length / (count - 1)
        px[0] = x[0]
        py[0] = y[0]
        var n = 1
        var walked = 0f
        for (i in 1 until x.size) {
            val part = distance(x[i] - x[i - 1], y[i] - y[i - 1])
            while (n < count - 1 && walked + part >= n * step) {
                val at = (n * step - walked) / part
                px[n] = x[i - 1] + at * (x[i] - x[i - 1])
                py[n] = y[i - 1] + at * (y[i] - y[i - 1])
                n++
            }
            walked += part
        }
        while (n < count) {
            px[n] = x.last()
            py[n] = y.last()
            n++
        }
        return true
    }

    private fun way(from: Int, to: Int): FloatArray {
        ways[from * keys + to]?.let { return it }
        val dx = keyX[to] - keyX[from]
        val dy = keyY[to] - keyY[from]
        val whole = dx * dx + dy * dy
        val sum = FloatArray(count)
        for (i in 1 until count) {
            val x = px[i] - keyX[from]
            val y = py[i] - keyY[from]
            val at = ((x * dx + y * dy) / whole).coerceIn(0f, 1f)
            sum[i] = sum[i - 1] + WAY * step * (square(x - at * dx) + square(y - at * dy))
        }
        ways[from * keys + to] = sum
        return sum
    }

    /** Takes in the next letter. False when no word that goes on like this can be meant. */
    private fun step(depth: Int, letter: Char, key: Int): Boolean {
        spelled[depth] = letter
        val before = keyAt[depth - 1]
        // A double letter is one place; a mark is none.
        if (key < 0 || key == before) {
            rows[depth] = rows[depth - 1]
            keyAt[depth] = before
            return true
        }
        val here = near[key]
        val row = buffers[depth]
        rows[depth] = row
        keyAt[depth] = key
        if (before < 0) {
            java.util.Arrays.fill(row, 0, count, FAR)
            row[0] = here[0]
            return row[0] <= MOST
        }
        val last = rows[depth - 1]!!
        val way = way(before, key)
        var cheapest = FAR
        var least = FAR
        for (i in 0 until count) {
            val start = last[i] - way[i]
            if (start < cheapest) cheapest = start
            val cost = cheapest + way[i] + here[i]
            row[i] = cost
            if (cost < least) least = cost
        }
        return least <= MOST
    }

    /** The least a word that goes on from here costs. */
    private fun least(depth: Int): Float {
        val row = rows[depth]!!
        var least = FAR
        for (i in 0 until count) if (row[i] < least) least = row[i]
        return least
    }

    // --- Words --------------------------------------------------------------

    private fun search(dictionary: ByteArray, keyLetters: CharArray) {
        if (dictionary.size < 6 || String(dictionary, 0, 4, Charsets.US_ASCII) != "PKD1") return
        data = dictionary
        var at = 4
        letters = CharArray(byte(at++)) { i -> ((byte(5 + 2 * i) shl 8) or byte(6 + 2 * i)).toChar() }
        at += 2 * letters.size
        keyOf = IntArray(letters.size) { key(letters[it], keyLetters) }
        at += 1 + byte(at)
        keyAt[0] = -1
        search(at, data.size, 0)
    }

    private fun byte(at: Int) = data[at].toInt() and 255

    /** Reads the nodes from [start] to [end]; Dictionary.kt of the keyboard does the same. */
    private fun search(start: Int, end: Int, depth: Int) {
        var at = start
        while (at < end) {
            val head = byte(at++)
            val length = head and 63
            var alive = depth + length <= MAX_DEPTH
            for (i in 0 until length) {
                if (!alive) break
                val letter = byte(at + i)
                alive = step(depth + i + 1, letters[letter], keyOf[letter])
            }
            at += length
            val now = depth + length
            if (head and TERMINAL != 0) {
                val weight = byte(at++)
                // Weight 0 is known but never offered.
                if (alive && weight > 0) offer(now, weight)
            }
            if (head and CHILDREN != 0) {
                val highest = byte(at++)
                var size = 0
                var shift = 0
                do {
                    val b = byte(at++)
                    size = size or ((b and 127) shl shift)
                    shift += 7
                } while (b and 128 != 0)
                if (alive && (best.size < KEEP || highest - least(now) > best.last().score)) search(at, at + size, now)
                at += size
            }
        }
    }

    private fun one(word: String, keyLetters: CharArray) {
        keyAt[0] = -1
        for (i in word.indices) if (!step(i + 1, word[i], key(word[i], keyLetters))) return
        offer(word.length, LEARNED)
    }

    private fun offer(depth: Int, weight: Int) {
        if (keyAt[depth] < 0) return
        val cost = rows[depth]!![count - 1]
        if (cost > MOST) return
        val score = weight - cost
        if (best.size == KEEP && score <= best.last().score) return
        val word = String(spelled, 1, depth)
        val same = best.indexOfFirst { it.word.equals(word, ignoreCase = true) }
        if (same >= 0) {
            if (best[same].score >= score) return
            best.removeAt(same)
        }
        var i = best.size
        while (i > 0 && best[i - 1].score < score) i--
        best.add(i, Found(word, score))
        if (best.size > KEEP) best.removeAt(KEEP)
    }

    private fun key(letter: Char, keyLetters: CharArray): Int {
        val lower = letter.lowercaseChar()
        val own = keyLetters.indexOf(lower)
        // "é" has no key of its own; "ñ" may have one.
        return if (own >= 0) own else keyLetters.indexOf(Normalizer.normalize(lower.toString(), Normalizer.Form.NFD)[0])
    }

    private fun square(a: Float) = a * a
    private fun distance(x: Float, y: Float) = Math.sqrt((x * x + y * y).toDouble()).toFloat()

    companion object {
        private const val KEEP = 3
        private const val MAX_DEPTH = 40
        private const val MAX_POINTS = 120
        private const val STEP = 0.25f
        private const val FAR = 1e9f

        /** Nothing further off is a guess worth making. */
        private const val MOST = 260f

        // What a distance of one key costs, squared: at a letter in between, at the first and the last
        // one, and for each key of the way from one letter to the next.
        private const val LETTER = 30f
        private const val END = 80f
        private const val WAY = 80f

        private const val LEARNED = 150
        private const val TERMINAL = 128
        private const val CHILDREN = 64
    }
}
