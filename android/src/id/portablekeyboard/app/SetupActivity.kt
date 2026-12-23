package id.portablekeyboard.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** The launcher screen: turn the keyboard on, choose it, try it. */
class SetupActivity : Activity() {

    private val manager by lazy { getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager }
    private val ui by lazy { Ui(this) }
    private lateinit var enable: Step
    private lateinit var choose: Step

    private var language = ""

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        language = Prefs(this).language
        val column = ui.column()
        column.addView(ui.title(R.string.app_name))
        column.addView(ui.text(R.string.setup_intro, 15f, R.color.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(20)) })

        enable = Step(R.string.setup_enable, R.string.setup_enable_text, R.string.setup_enable_button) {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.setup_no_settings, Toast.LENGTH_LONG).show()
            }
        }
        choose = Step(R.string.setup_choose, R.string.setup_choose_text, R.string.setup_choose_button) {
            manager.showInputMethodPicker()
        }
        column.addView(enable.card)
        column.addView(choose.card)

        column.addView(ui.card().apply {
            addView(ui.heading(R.string.setup_try))
            addView(EditText(this@SetupActivity).apply {
                setHint(R.string.setup_try_hint)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        column.addView(ui.button(R.string.settings, gold = false) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }.apply { (layoutParams as LinearLayout.LayoutParams).bottomMargin = ui.dp(20) })
        column.addView(ui.text(R.string.setup_privacy, 13f, R.color.muted))
        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onResume() {
        super.onResume()
        // The language was changed in Settings.
        if (language != Prefs(this).language) recreate() else refresh()
    }

    /** The keyboard picker is a dialog: closing it gives back the focus, not a resume. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refresh()
    }

    private fun refresh() {
        val enabled = manager.enabledInputMethodList.any { it.packageName == packageName }
        enable.show(done = enabled, available = true)
        choose.show(done = enabled && isCurrent(), available = enabled)
    }

    private fun isCurrent(): Boolean =
        if (Build.VERSION.SDK_INT >= 34) {
            manager.currentInputMethodInfo?.packageName == packageName
        } else {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.startsWith("$packageName/") == true
        }

    // --- Views --------------------------------------------------------------

    private inner class Step(title: Int, what: Int, action: Int, onClick: () -> Unit) {
        private val done = ui.text(R.string.setup_done, 14f, R.color.accent).apply { typeface = ui.medium }
        private val button = ui.button(action, gold = true, onClick)
        val card = ui.card().apply {
            addView(ui.heading(title))
            addView(ui.text(what, 14f, R.color.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(12)) })
            addView(done)
            addView(button)
        }

        fun show(done: Boolean, available: Boolean) {
            this.done.visibility = if (done) View.VISIBLE else View.GONE
            button.visibility = if (done) View.GONE else View.VISIBLE
            button.isEnabled = available
            button.alpha = if (available) 1f else 0.4f
        }
    }
}
