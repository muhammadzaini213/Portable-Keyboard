package id.portablekeyboard.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** The launcher screen. The setup steps come with issue #3. */
class SetupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 16f
            setText(R.string.setup_intro)
        })
    }
}
