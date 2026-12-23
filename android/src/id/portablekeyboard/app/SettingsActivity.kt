package id.portablekeyboard.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Settings. The keyboard reads them each time it opens. */
class SettingsActivity : Activity() {
    private val ui by lazy { Ui(this) }
    private val prefs by lazy { Prefs(this) }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = ui.column()
        column.addView(ui.title(R.string.settings).also { it.setPadding(0, 0, 0, ui.dp(20)) })
        column.addView(ui.card().apply {
            addView(toggle(R.string.vibrate, R.string.vibrate_text, prefs.vibrate) { prefs.vibrate = it })
            addView(toggle(R.string.sound, null, prefs.sound) { prefs.sound = it })
            addView(toggle(R.string.previews, R.string.previews_text, prefs.previews) { prefs.previews = it })
        })
        column.addView(ui.card().apply {
            val themes = arrayOf(R.string.theme_gold, R.string.theme_dark, R.string.theme_light, R.string.language_system)
            addView(choice(R.string.theme, themes.map { getString(it) }, Palette.THEMES.indexOf(prefs.theme)) {
                prefs.theme = Palette.THEMES[it]
            })
            val heights = Size.HEIGHTS.split(' ')
            val sides = listOf(R.string.off, R.string.side_left, R.string.side_right).map { getString(it) }
            for ((landscape, title) in listOf(false to R.string.height_upright, true to R.string.height_sideways)) {
                addView(choice(title, heights.map { "$it%" }, heights.indexOf("${prefs.height(landscape)}")) {
                    prefs.setHeight(landscape, heights[it].toInt())
                })
            }
            for ((landscape, title) in listOf(false to R.string.one_handed_upright, true to R.string.one_handed_sideways)) {
                addView(choice(title, sides, prefs.side(landscape).ordinal) { prefs.setSide(landscape, Side.values()[it]) })
            }
            addView(ui.text(R.string.one_handed_text, 13f, R.color.muted))
        })
        column.addView(ui.card().apply {
            addView(toggle(R.string.suggestions, R.string.suggestions_text, prefs.suggestions) { prefs.suggestions = it })
            addView(toggle(R.string.correction, R.string.correction_text, prefs.correction) { prefs.correction = it })
            addView(toggle(R.string.learning, R.string.learning_text, prefs.learning) { prefs.learning = it })
            addView(row(getString(R.string.clear_learned), null, null) { askToClear() })
        })
        column.addView(ui.card().apply {
            addView(row(getString(R.string.plugins), getString(R.string.plugins_text), null) {
                startActivity(Intent(this@SettingsActivity, PluginsActivity::class.java))
            })
        })
        column.addView(ui.card().apply { addView(language()) })
        column.addView(TextView(this).apply {
            val info = packageManager.getPackageInfo(packageName, 0)
            @Suppress("DEPRECATION")
            text = getString(R.string.version, "${info.versionName}+${info.versionCode}")
            textSize = 13f
            setTextColor(getColorCompat(R.color.muted))
        })
        column.addView(ui.text(R.string.credits, 13f, R.color.muted).apply { setPadding(0, ui.dp(8), 0, 0) })
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun toggle(title: Int, detail: Int?, on: Boolean, change: (Boolean) -> Unit): View {
        val switch = Switch(this).apply {
            isChecked = on
            // The whole row is the switch; TalkBack reads it as one.
            isClickable = false
            isFocusable = false
        }
        return row(getString(title), detail?.let { getString(it) }, switch) {
            switch.toggle()
            change(switch.isChecked)
        }
    }

    private fun askToClear() {
        AlertDialog.Builder(this)
            .setTitle(R.string.clear_learned)
            .setMessage(R.string.clear_learned_text)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.clear) { _, _ ->
                WordStore(this).clear()
                prefs.cleared++
            }
            .show()
    }

    private fun language(): View {
        val values = arrayOf("", "en", "in")
        // Languages are named in themselves, so they can be found from any language.
        val names = arrayOf(getString(R.string.language_system), "English", "Bahasa Indonesia")
        return choice(R.string.language, names.toList(), values.indexOf(prefs.language)) {
            prefs.language = values[it]
            recreate()
        }
    }

    /** A row with the chosen name below its title, which opens the list of names. */
    private fun choice(title: Int, names: List<String>, chosen: Int, choose: (Int) -> Unit): View {
        var current = chosen.coerceAtLeast(0)
        val detail = TextView(this)
        return row(getString(title), names[current], null, detail) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(names.toTypedArray(), current) { dialog, which ->
                    dialog.dismiss()
                    current = which
                    detail.text = names[which]
                    choose(which)
                }
                .show()
        }
    }

    private fun row(title: String, detail: String?, end: View?, detailView: TextView = TextView(this), onClick: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ui.dp(56)
        setPadding(0, ui.dp(6), 0, ui.dp(6))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = title
                textSize = 16f
                setTextColor(getColorCompat(R.color.text))
            })
            if (detail != null) addView(detailView.apply {
                text = detail
                textSize = 13f
                setTextColor(getColorCompat(R.color.muted))
            })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (end != null) addView(end)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    }
}
