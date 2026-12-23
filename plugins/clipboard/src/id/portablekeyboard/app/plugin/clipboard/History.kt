package id.portablekeyboard.app.plugin.clipboard

class Clip(val text: String, val time: Long, val pinned: Boolean)

/** What was copied. Without Android classes, so it can be checked on a computer. */
class History(saved: String = "") {
    private val all = ArrayList<Clip>()

    /** Nothing new is kept. */
    var paused = false

    /** What the keyboard reported last, so a deleted text does not come back when the panel opens. */
    private var seenText = 0
    private var seenTime = 0L

    /** The pinned ones first, then the newest first. */
    val clips: List<Clip> get() = all.filter { it.pinned } + all.filter { !it.pinned }

    init {
        for (line in saved.split('\n')) {
            val parts = line.split('\t')
            when (parts[0]) {
                "paused" -> paused = true
                "seen" -> {
                    seenText = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    seenTime = parts.getOrNull(2)?.toLongOrNull() ?: 0
                }
                "clip", "pinned" -> if (parts.size == 3) {
                    all.add(Clip(unescape(parts[2]), parts[1].toLongOrNull() ?: 0, parts[0] == "pinned"))
                }
            }
        }
    }

    /** What stays: one line each, without any text that is not pinned. */
    fun lasting() = buildString {
        if (paused) append("paused\n")
        append("seen\t").append(seenText).append('\t').append(seenTime).append('\n')
        append(lines(pinned = true))
    }

    /** What is gone in an hour. "" when there is nothing. */
    fun hourly() = lines(pinned = false)

    private fun lines(pinned: Boolean) = buildString {
        for (clip in all) if (clip.pinned == pinned) {
            append(if (clip.pinned) "pinned" else "clip").append('\t').append(clip.time).append('\t')
            append(escape(clip.text)).append('\n')
        }
    }

    /** [time] is 0 when it is not known. True when something changed. */
    fun copied(text: String, time: Long, now: Long): Boolean {
        if (text.hashCode() == seenText && (time == 0L || time == seenTime)) return false
        seenText = text.hashCode()
        seenTime = time
        if (paused || (time != 0L && now - time > KEEP_MS)) return true
        val old = all.find { it.text == text }
        all.remove(old)
        all.add(0, Clip(text, now, old?.pinned == true))
        all.filter { !it.pinned }.drop(MOST).forEach { all.remove(it) }
        return true
    }

    fun pin(clip: Clip, now: Long) {
        val at = all.indexOf(clip)
        // An unpinned one starts its hour again.
        if (at >= 0) all[at] = Clip(clip.text, now, !clip.pinned)
    }

    fun delete(clip: Clip) {
        all.remove(clip)
    }

    /** Pinned ones stay. */
    fun clear() {
        all.removeAll { !it.pinned }
    }

    /** Drops what is too old. True when there was something. */
    fun expire(now: Long): Boolean = all.removeAll { !it.pinned && (now - it.time >= KEEP_MS || it.time > now) }

    /** When [expire] has something to do again, or null. */
    fun nextExpiry(): Long? = all.filter { !it.pinned }.minOfOrNull { it.time }?.plus(KEEP_MS)

    companion object {
        const val KEEP_MS = 60 * 60_000L
        const val MOST = 50

        private fun escape(text: String) =
            text.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r")

        private fun unescape(text: String) = buildString {
            var i = 0
            while (i < text.length) {
                val c = text[i++]
                if (c != '\\' || i == text.length) append(c)
                else append(when (val next = text[i++]) { 'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; else -> next })
            }
        }
    }
}
