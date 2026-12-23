package id.portablekeyboard.test

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout

/** One text field of the type the test asks for. */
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
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(field, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        field.requestFocus()
    }

    /** Over the lock screen Android opens no keyboard by itself; somebody would tap the field. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !(getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked) return
        field.postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field, 0) }, 500)
    }
}
