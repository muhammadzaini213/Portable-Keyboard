package id.portablekeyboard.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import id.portablekeyboard.plugin.Api

/** Settings → Plugins: what there is, what is on, and why something is off. */
class PluginsActivity : Activity() {
    private val ui by lazy { Ui(this) }
    private val prefs by lazy { Prefs(this) }
    private lateinit var list: LinearLayout

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = ui.column()
        setContentView(ScrollView(this).apply { addView(list) })
    }

    /** Back from the browser, from installing, or from Android's app page. */
    override fun onResume() {
        super.onResume()
        Plugins.tidy(this)
        show()
    }

    private fun show() {
        list.removeAllViews()
        list.addView(ui.title(R.string.plugins))
        list.addView(ui.text(R.string.plugins_intro, 14f, R.color.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(20)) })
        val installed = Plugins(this).scan()
        val known = listOf(
            Triple(Plugins.EMOJI, R.string.plugin_emoji, R.string.plugin_emoji_text),
            Triple(Plugins.CLIPBOARD, R.string.plugin_clipboard, R.string.plugin_clipboard_text),
            Triple(Plugins.SWIPE, R.string.plugin_swipe, R.string.plugin_swipe_text),
            Triple(Plugins.SPANISH, R.string.plugin_spanish, R.string.plugin_spanish_text),
        )
        for ((name, title, text) in known) {
            list.addView(card(getString(title), getString(text), installed.find { it.packageName == name }))
        }
        for (other in installed) if (known.none { it.first == other.packageName }) {
            // A stranger's label could claim anything, so it is left out; the package name cannot lie.
            list.addView(card(other.label.ifEmpty { other.packageName.removePrefix(Api.PACKAGE_PREFIX) }, other.description, other))
        }
    }

    private fun card(name: String, what: String, plugin: InstalledPlugin?) = ui.card().apply {
        addView(TextView(context).apply {
            text = name
            textSize = 17f
            typeface = ui.medium
            setTextColor(getColorCompat(R.color.text))
        })
        if (what.isNotEmpty()) addView(TextView(context).apply {
            text = what
            textSize = 14f
            setTextColor(getColorCompat(R.color.muted))
            setPadding(0, ui.dp(4), 0, 0)
        })
        addView(TextView(context).apply {
            text = status(plugin)
            textSize = 14f
            setTextColor(getColorCompat(if (plugin == null) R.color.muted else R.color.accent))
            setPadding(0, ui.dp(8), 0, ui.dp(12))
        })
        fun button(label: Int, gold: Boolean, onClick: () -> Unit) = addView(ui.button(label, gold, onClick).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = ui.dp(8)
        })
        when (plugin?.status) {
            null, PluginStatus.OLD_PLUGIN, PluginStatus.OLD_KEYBOARD -> button(R.string.plugin_get, true) { open(RELEASES) }
            PluginStatus.ON -> button(R.string.plugin_turn_off, false) { prefs.setOff(plugin.packageName, true); show() }
            PluginStatus.OFF -> button(R.string.plugin_turn_on, true) { prefs.setOff(plugin.packageName, false); show() }
            PluginStatus.CRASHED -> button(R.string.plugin_try_again, true) { prefs.setCrashed(plugin.packageName, null); show() }
            PluginStatus.OTHER_KEY -> {}
        }
        // An app may only ask Android to remove another one with a permission. Android's page needs none.
        if (plugin != null) button(R.string.plugin_remove, false) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${plugin.packageName}")))
        }
    }

    private fun status(plugin: InstalledPlugin?): String = when (plugin?.status) {
        null -> getString(R.string.plugin_missing)
        PluginStatus.ON -> getString(R.string.plugin_on, plugin.versionName)
        PluginStatus.OFF -> getString(R.string.plugin_off)
        PluginStatus.CRASHED -> getString(R.string.plugin_crashed)
        PluginStatus.OLD_PLUGIN -> getString(R.string.plugin_old)
        PluginStatus.OLD_KEYBOARD -> getString(R.string.plugin_keyboard_old)
        PluginStatus.OTHER_KEY -> getString(R.string.plugin_other_key)
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.plugin_no_browser, url), Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val RELEASES = "https://github.com/muhammadzaini213/Portable-Keyboard/releases/latest"
    }
}
