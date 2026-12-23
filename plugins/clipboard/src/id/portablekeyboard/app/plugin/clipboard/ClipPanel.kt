package id.portablekeyboard.app.plugin.clipboard

import android.content.Context
import android.graphics.PorterDuff
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import id.portablekeyboard.plugin.Api
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelHost

/** The history as a list: tap to type, pin, or delete. */
class ClipPanel(private val context: Context, private val host: PanelHost, private val factory: ClipFactory) : Panel {
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).toInt()

    private var clips: List<Clip> = emptyList()
    private val adapter = Rows()
    private val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val pause = button(R.string.pause) {
        factory.history.paused = !factory.history.paused
        factory.changed()
    }
    private val clear = button(R.string.clear) {
        factory.history.clear()
        factory.changed()
    }
    private val empty = text(14, Api.COLOR_MUTED).apply {
        gravity = Gravity.CENTER
        setPadding(dp(24), 0, dp(24), 0)
    }

    init {
        root.addView(LinearLayout(context).apply {
            addView(text(14, Api.COLOR_MUTED).apply {
                setText(R.string.title)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            addView(pause, LinearLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
            addView(clear, LinearLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(40)))
        root.addView(empty, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(ListView(context).apply {
            adapter = this@ClipPanel.adapter
            divider = null
            emptyView = empty
        }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        show()
    }

    override fun view(): View = root

    override fun closed() = factory.closed(this)

    fun show() {
        val history = factory.history
        clips = history.clips
        pause.setText(if (history.paused) R.string.resume else R.string.pause)
        empty.setText(if (history.paused) R.string.paused else R.string.empty)
        clear.visibility = if (clips.any { !it.pinned }) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
    }

    private fun text(size: Int, color: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size.toFloat())
        setTextColor(host.color(color))
    }

    private fun button(label: Int, onClick: () -> Unit) = text(14, Api.COLOR_ACCENT).apply {
        setText(label)
        gravity = Gravity.CENTER
        setPadding(dp(16), 0, dp(16), 0)
        setOnClickListener { onClick() }
    }

    private inner class Row : LinearLayout(context) {
        val label = text(15, Api.COLOR_TEXT).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(44)
            setPadding(dp(16), dp(4), dp(4), dp(4))
        }
        val pin = icon(R.drawable.pin)
        val delete = icon(R.drawable.delete).apply { contentDescription = context.getString(R.string.delete) }

        init {
            gravity = Gravity.CENTER_VERTICAL
            addView(label, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(pin, LayoutParams(dp(44), dp(44)))
            addView(delete, LayoutParams(dp(44), dp(44)))
        }

        private fun icon(id: Int) = ImageView(context).apply {
            setImageDrawable(context.getDrawable(id))
            scaleType = ImageView.ScaleType.CENTER
            setColorFilter(host.color(Api.COLOR_MUTED), PorterDuff.Mode.SRC_IN)
        }
    }

    private inner class Rows : BaseAdapter() {
        override fun getCount() = clips.size
        override fun getItem(at: Int) = clips[at]
        override fun getItemId(at: Int) = at.toLong()

        override fun getView(at: Int, old: View?, parent: ViewGroup): View {
            val row = old as Row? ?: Row()
            val clip = clips[at]
            row.label.text = clip.text.take(300).trim() // two lines hold less
            row.label.setOnClickListener { host.type(clip.text) }
            row.pin.setColorFilter(host.color(if (clip.pinned) Api.COLOR_ACCENT else Api.COLOR_MUTED), PorterDuff.Mode.SRC_IN)
            row.pin.contentDescription = context.getString(if (clip.pinned) R.string.unpin else R.string.pin)
            row.pin.setOnClickListener {
                factory.history.pin(clip, System.currentTimeMillis())
                factory.changed()
            }
            row.delete.setOnClickListener {
                factory.history.delete(clip)
                factory.changed()
            }
            return row
        }
    }
}
