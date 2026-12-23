package id.portablekeyboard.plugin

import android.content.Context
import android.view.View
import java.io.File

/**
 * What the keyboard and its plugins agree on (spec/PLUGINS.md). The keyboard holds these classes;
 * a plugin is compiled against them and does not bring its own.
 *
 * Only Java and Android types may appear here: a plugin has its own copy of Kotlin's library.
 * A plugin names the version it was made for. The keyboard takes [OLDEST] to [VERSION]: an addition
 * raises only [VERSION], a change that older plugins cannot live with raises both.
 *
 *   1  panels
 *   2  ClipboardListener, language plugins
 *   3  SwipeReader
 */
object Api {
    const val VERSION = 3
    const val OLDEST = 1

    /** The service that marks a package as a plugin. It is never started. */
    const val ACTION = "id.portablekeyboard.action.PLUGIN"
    const val PACKAGE_PREFIX = "id.portablekeyboard.app.plugin."

    const val META_API = "id.portablekeyboard.plugin.api"
    const val META_KIND = "id.portablekeyboard.plugin.kind"

    /** The full name of the class to start with: a [PanelFactory] or a [SwipeReader]. */
    const val META_ENTRY = "id.portablekeyboard.plugin.entry"

    const val KIND_PANEL = "panel"

    /** Only assets: layout.txt and words.dict. No code of it is ever loaded. */
    const val KIND_LANGUAGE = "language"

    /** A [SwipeReader]. Since 3. */
    const val KIND_SWIPE = "swipe"

    /**
     * A folder in PanelHost.storage() for what must not stay. The keyboard deletes each file an hour
     * after it was last written, also when the plugin is off. Keyboards before 0.9.0 do not.
     */
    const val HOUR_FOLDER = "hour"

    // For PanelHost.color.
    const val COLOR_BACKGROUND = 0
    const val COLOR_KEY = 1
    const val COLOR_PRESSED = 2
    const val COLOR_TEXT = 3
    const val COLOR_MUTED = 4
    const val COLOR_ACCENT = 5
}

/** Where a panel plugin starts. Needs a constructor without arguments. Kept as long as the keyboard runs. */
interface PanelFactory {
    /** [context] holds the plugin's own resources and assets. Called on the main thread, so be quick. */
    fun create(context: Context, host: PanelHost): Panel
}

/** For a [PanelFactory] that wants to know what is copied. The plugin is loaded at the first copy. Since 2. */
interface ClipboardListener {
    /**
     * [text] is on the clipboard since [time], in milliseconds since 1970, or 0 when the phone does
     * not say. Comes for every copy, and again when the panel opens, in case the keyboard was not
     * running at the time. Never comes for text marked as sensitive.
     */
    fun copied(context: Context, host: PanelHost, text: String, time: Long)
}

/**
 * Turns a swipe over the letters into words. Needs a constructor without arguments. Kept as long as
 * the keyboard runs. Since 3.
 *
 * Places are counted in keys: 1 is the width of a letter key in x, and the height of a row in y.
 */
interface SwipeReader {
    /**
     * The words that may be meant, the best first, or none. Called on the main thread when the
     * finger is lifted, and the word waits for it.
     *
     * [dictionaries] are the files in use (spec/SUGGESTIONS.md, "Dictionary file"); not to be
     * changed. [learned] are the user's own words. [letters] are in lower case, with the middles of
     * their keys in [keyX] and [keyY]. The finger went along [x] and [y].
     */
    fun read(
        dictionaries: Array<ByteArray>, learned: Array<String>,
        letters: CharArray, keyX: FloatArray, keyY: FloatArray, x: FloatArray, y: FloatArray,
    ): Array<String>
}

/** What stands in place of the keys. The keyboard keeps the row with ABC, Space, Backspace and Enter. */
interface Panel {
    fun view(): View

    /** The panel is gone from the screen. Save what should be kept. */
    fun closed()
}

/** What the keyboard does for a panel. For the main thread only. */
interface PanelHost {
    /** Types [text] where the cursor is. */
    fun type(text: String)

    /** True in fields that ask to remember nothing. */
    fun isPrivate(): Boolean

    /** A folder for this plugin alone: private, outside every backup, deleted some time after the plugin is. */
    fun storage(): File

    /** One of [Api]'s colours, so a panel follows the keyboard's look. */
    fun color(which: Int): Int
}
