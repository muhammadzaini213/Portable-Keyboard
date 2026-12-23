package id.portablekeyboard.app.plugin.emoji

/** One category of assets/emoji.txt. */
class Category(val name: String, val emoji: List<String>)

/** The emoji this phone can draw. */
class EmojiList(val categories: List<Category>, private val tones: Map<String, List<String>>) {
    /** The skin tones of [emoji], or nothing. */
    fun tones(emoji: String): List<String> = tones[emoji].orEmpty()

    companion object {
        /** [shown] gives an emoji in the form the phone can draw, or null. */
        fun read(lines: Sequence<String>, shown: (String) -> String?): EmojiList {
            val categories = ArrayList<Category>()
            val tones = HashMap<String, List<String>>()
            var emoji = ArrayList<String>()
            for (line in lines) {
                if (line.startsWith("=")) {
                    emoji = ArrayList()
                    categories.add(Category(line.substring(1), emoji))
                } else if (line.isNotEmpty()) {
                    val forms = line.split('\t')
                    val base = shown(forms[0]) ?: continue
                    emoji.add(base)
                    if (forms.size > 1) tones[base] = forms.drop(1)
                }
            }
            return EmojiList(categories, tones)
        }
    }
}

/** The emoji used last, the newest first. */
class Recent(text: String = "") {
    private val emoji = ArrayList(text.split('\n').filter { it.isNotEmpty() }.take(MAX))
    val list: List<String> get() = emoji.toList()

    fun use(used: String) {
        emoji.remove(used)
        emoji.add(0, used)
        if (emoji.size > MAX) emoji.removeAt(MAX)
    }

    fun text() = emoji.joinToString("\n")

    private companion object {
        const val MAX = 48
    }
}
