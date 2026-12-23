package id.portablekeyboard.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** The launcher screen: turn the keyboard on, choose it, try it. */
class SetupActivity : Activity() {

    private val manager by lazy { getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager }
    private lateinit var enable: Step
    private lateinit var choose: Step

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
            // Keeps the text field from taking the focus, and the scroll position, at the start.
            isFocusableInTouchMode = true
        }
        column.addView(text(R.string.app_name, 24f, R.color.accent).apply { typeface = MEDIUM })
        column.addView(text(R.string.setup_intro, 15f, R.color.muted).apply { setPadding(0, dp(4), 0, dp(20)) })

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

        column.addView(card().apply {
            addView(text(R.string.setup_try, 17f, R.color.text).apply { typeface = MEDIUM })
            addView(EditText(this@SetupActivity).apply {
                setHint(R.string.setup_try_hint)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        column.addView(text(R.string.setup_privacy, 13f, R.color.muted))
        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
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
        private val done = text(R.string.setup_done, 14f, R.color.accent).apply { typeface = MEDIUM }
        private val button = Button(this@SetupActivity).apply {
            setText(action)
            isAllCaps = false
            textSize = 15f
            setTextColor(getColorCompat(R.color.on_accent))
            background = rounded(R.color.accent, 10)
            stateListAnimator = null
            setOnClickListener { onClick() }
        }
        val card = card().apply {
            addView(text(title, 17f, R.color.text).apply { typeface = MEDIUM })
            addView(text(what, 14f, R.color.muted).apply { setPadding(0, dp(4), 0, dp(12)) })
            addView(done)
            addView(button, LinearLayout.LayoutParams(MATCH_PARENT, dp(48)))
        }

        fun show(done: Boolean, available: Boolean) {
            this.done.visibility = if (done) View.VISIBLE else View.GONE
            button.visibility = if (done) View.GONE else View.VISIBLE
            button.isEnabled = available
            button.alpha = if (available) 1f else 0.4f
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(R.color.panel, 16)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    private fun text(id: Int, size: Float, color: Int) = TextView(this).apply {
        setText(id)
        textSize = size
        gravity = Gravity.START
        setTextColor(getColorCompat(color))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(getColorCompat(color))
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
