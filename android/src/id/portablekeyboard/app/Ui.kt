package id.portablekeyboard.app

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** The few views the app's own screens are made of. */
class Ui(private val context: Context) {
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    fun column() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(28), dp(20), dp(28))
        // Keeps a text field from taking the focus, and the scroll position, at the start.
        isFocusableInTouchMode = true
    }

    fun card() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(R.color.panel, 16)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    fun text(id: Int, size: Float, color: Int) = TextView(context).apply {
        setText(id)
        textSize = size
        setTextColor(context.getColorCompat(color))
    }

    fun title(id: Int) = text(id, 24f, R.color.accent).apply { typeface = medium }

    fun heading(id: Int) = text(id, 17f, R.color.text).apply { typeface = medium }

    fun button(id: Int, gold: Boolean, onClick: () -> Unit) = Button(context).apply {
        setText(id)
        isAllCaps = false
        textSize = 15f
        setTextColor(context.getColorCompat(if (gold) R.color.on_accent else R.color.accent))
        background = rounded(if (gold) R.color.accent else R.color.panel2, 10)
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(48))
        setOnClickListener { onClick() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(context.getColorCompat(color))
        cornerRadius = dp(radius).toFloat()
    }
}
