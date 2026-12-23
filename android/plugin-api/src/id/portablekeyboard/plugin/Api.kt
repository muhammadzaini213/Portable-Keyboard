package id.portablekeyboard.plugin

import android.content.Context
import android.view.View
import java.io.File

/**
 * What the keyboard and its plugins agree on (spec/PLUGINS.md). The keyboard holds these classes;
 * a plugin is compiled against them and does not bring its own.
 *
 * Only Java and Android types may appear here: a plugin has its own copy of Kotlin's library.
 * Any change that an older plugin cannot live with raises [VERSION].
 */
object Api {
    const val VERSION = 1

    /** The service that marks a package as a plugin. It is never started. */
    const val ACTION = "id.portablekeyboard.action.PLUGIN"
    const val PACKAGE_PREFIX = "id.portablekeyboard.app.plugin."

    const val META_API = "id.portablekeyboard.plugin.api"
    const val META_KIND = "id.portablekeyboard.plugin.kind"

    /** The full name of the [PanelFactory] class. */
    const val META_ENTRY = "id.portablekeyboard.plugin.entry"

    const val KIND_PANEL = "panel"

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
