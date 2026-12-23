package id.portablekeyboard.app

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock

/**
 * Suggestions for the word being typed. The dictionaries are read and searched on their own
 * thread; [show] is called on the main thread, only when nothing newer was asked for.
 */
class Words(private val context: Context, private val show: (Suggestions) -> Unit) {
    private val thread = HandlerThread("words").apply { start() }
    private val background = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val store = WordStore(context)
    private var request = 0

    /** The phone is locked: whoever holds it must not see what the owner taught the keyboard. */
    @Volatile var locked = false

    /** Stays empty. */
    private val nothing = Learned()

    /** Only used under its own lock: Space may ask from the main thread. */
    @Volatile private var suggester: Suggester? = null

    /** The files that are searched, for the Swipe plugin. Null while they are read. */
    @Volatile var files: Array<ByteArray>? = null
        private set

    /** The user's own words, as far as they may be seen now. */
    fun learned(): Array<String> = (if (locked) nothing else store.learned).all()

    init {
        use(null)
    }

    /** Searches [language] from now on, or Indonesian and English. */
    fun use(language: Language?) {
        suggester = null
        files = null
        background.post {
            val next = try {
                if (language != null) listOf(Dictionary(language.words()))
                else listOf("id", "en").map { name -> Dictionary(context.assets.open("$name.dict").use { it.readBytes() }) }
            } catch (e: Exception) { // a language plugin that is broken or was just removed
                null
            }
            suggester = next?.let { Suggester(it) }
            files = next?.let { all -> Array(all.size) { all[it].data } }
        }
    }

    /** A new field opened: the phone may have been unlocked since. */
    fun prepare() {
        background.post { store.load() }
    }

    fun ask(word: String) {
        val mine = ++request
        background.removeCallbacksAndMessages(ASK)
        if (word.isEmpty()) {
            show(Suggestions.NONE)
            return
        }
        background.postAtTime({
            val result = find(word)
            main.post { if (mine == request) show(result) }
        }, ASK, SystemClock.uptimeMillis())
    }

    /** At once, for Space when the background is not done yet. A search takes a few milliseconds. */
    fun now(word: String): Suggestions = find(word)

    private fun find(word: String): Suggestions {
        val suggester = suggester ?: return Suggestions.NONE
        return synchronized(suggester) { suggester.suggest(word, if (locked) nothing else store.learned) }
    }

    /** A word was finished and left as it is. */
    fun finished(word: String) = learn(word, atOnce = false)

    /** The user insisted on this word. */
    fun chosen(word: String) = learn(word, atOnce = true)

    private fun learn(word: String, atOnce: Boolean) {
        background.post {
            val suggester = suggester ?: return@post
            if (synchronized(suggester) { suggester.knows(word, store.learned) }) return@post
            if (if (atOnce) store.learned.add(word) else store.learned.typed(word)) store.save()
        }
    }

    fun clearLearned() {
        background.post { store.clear() }
    }

    fun close() {
        thread.quitSafely()
    }

    private companion object {
        val ASK = Any()
    }
}
