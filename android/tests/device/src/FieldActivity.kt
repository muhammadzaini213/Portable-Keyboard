package id.portablekeyboard.test

import android.app.Activity
import android.app.KeyguardManager
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
import android.widget.TextView

/** One text field of the type the test asks for, for the user guide at the bottom of a made-up chat. */
class FieldActivity : Activity() {
    lateinit var field: EditText
    @Volatile var action = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION") // for the test on the lock screen
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        field = EditText(this).apply {
            inputType = intent.getIntExtra("type", 0)
            imeOptions = intent.getIntExtra("ime", EditorInfo.IME_ACTION_UNSPECIFIED)
            setOnEditorActionListener { _, id, _ -> if (id != 0) action = id; id != 0 }
        }
        val chat = intent.getStringArrayExtra("chat")
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (chat != null) {
                title = chat[0]
                field.hint = chat[1]
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.BOTTOM
                    chat.drop(2).forEachIndexed { i, text -> addView(bubble(text, mine = i % 2 == 1)) }
                }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            }
            addView(field, MATCH_PARENT, WRAP_CONTENT)
        })
        field.requestFocus()
    }

    /** Over the lock screen Android opens no keyboard by itself; somebody would tap the field. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !(getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked) return
        field.postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field, 0) }, 500)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun bubble(what: String, mine: Boolean): View = TextView(this).apply {
        text = what
        textSize = 16f
        setPadding(dp(14), dp(9), dp(14), dp(9))
        background = GradientDrawable().apply {
            setColor(if (mine) 0xFFDCE6F2.toInt() else 0xFFECECEC.toInt())
            cornerRadius = dp(16).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            gravity = if (mine) Gravity.END else Gravity.START
            setMargins(dp(12), dp(4), dp(12), dp(4))
        }
    }
}
