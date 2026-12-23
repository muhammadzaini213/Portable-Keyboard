package id.portablekeyboard.app.plugin.emoji

import android.content.Context
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelFactory
import id.portablekeyboard.plugin.PanelHost

/** The entry named in the manifest. It keeps the list, so the panel opens at once the next time. */
class EmojiFactory : PanelFactory {
    @Volatile var list: EmojiList? = null
        private set

    override fun create(context: Context, host: PanelHost): Panel = EmojiPanel(context, host, this)

    /** Checking every emoji against the font takes a moment, so not on the main thread. */
    fun load(context: Context, done: () -> Unit) {
        Thread {
            val glyphs = Glyphs()
            list = context.assets.open("emoji.txt").bufferedReader().useLines { EmojiList.read(it, glyphs::shown) }
            done()
        }.start()
    }
}
