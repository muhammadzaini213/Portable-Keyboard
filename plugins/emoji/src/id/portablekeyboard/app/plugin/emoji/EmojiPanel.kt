package id.portablekeyboard.app.plugin.emoji

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import id.portablekeyboard.plugin.Api
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelHost
import java.io.File
import java.io.IOException

/** Categories on top, and below them one long grid with every emoji. */
class EmojiPanel(private val context: Context, private val host: PanelHost, private val factory: EmojiFactory) : Panel {
    private val metrics = context.resources.displayMetrics
    private fun dp(value: Int) = (value * metrics.density).toInt()

    private val file = File(host.storage(), "recent.txt")
    private val recent = Recent(try { if (file.exists()) file.readText() else "" } catch (e: IOException) { "" })
    private var changed = false

    private var columns = columns(metrics.widthPixels)
    private fun columns(width: Int) = Math.max(6, width / dp(CELL_DP))

    /** What the grid shows. "" fills up the last row of a category. */
    private var cells: List<String> = emptyList()
    /** The first cell of each tab. */
    private val starts = IntArray(ICONS.size)

    private val tabs = row()
    private val tones = row().apply {
        setBackgroundColor(host.color(Api.COLOR_KEY))
        visibility = View.GONE
    }
    private val grid = GridView(context)
    private val adapter = Cells()
    private val root = object : FrameLayout(context) {
        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
            // A one-handed keyboard is narrower than the screen.
            if (columns(width) != columns) post {
                columns = columns(width)
                grid.numColumns = columns
                fill()
            }
        }
    }

    init {
        ICONS.forEachIndexed { index, (name, icon) ->
            tabs.addView(cell(icon, 20).apply {
                contentDescription = context.getString(NAMES[index])
                tag = name
                setOnClickListener {
                    hideTones()
                    grid.setSelection(starts[index])
                    mark(index)
                }
            }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        grid.numColumns = columns
        grid.selector = ColorDrawable(host.color(Api.COLOR_PRESSED))
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, at, _ -> cells.getOrNull(at)?.let { use(it) } }
        grid.setOnItemLongClickListener { _, _, at, _ -> cells.getOrNull(at)?.let { showTones(it) } ?: false }
        grid.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, state: Int) {
                if (state != AbsListView.OnScrollListener.SCROLL_STATE_IDLE) hideTones()
            }

            override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) {
                if (factory.list != null) mark(starts.indexOfLast { it <= first })
            }
        })
        root.addView(grid, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = dp(TABS_DP) })
        root.addView(tabs, FrameLayout.LayoutParams(MATCH_PARENT, dp(TABS_DP)))
        root.addView(tones, FrameLayout.LayoutParams(MATCH_PARENT, dp(TABS_DP)))
        fill()
        if (factory.list == null) factory.load(context) { root.post { fill() } }
    }

    override fun view(): View = root

    override fun closed() {
        if (!changed) return
        try {
            file.writeText(recent.text())
        } catch (e: IOException) {
            // A full disk: the list of last time stays.
        }
    }

    private fun fill() {
        val list = factory.list
        val all = ArrayList<String>()
        fun add(emoji: List<String>) {
            all.addAll(emoji)
            while (all.size % columns != 0) all.add("")
        }
        add(recent.list)
        ICONS.forEachIndexed { index, (name, _) ->
            if (index > 0) {
                starts[index] = all.size
                add(list?.categories?.find { it.name == name }?.emoji.orEmpty())
            }
        }
        cells = all
        adapter.notifyDataSetChanged()
        mark(if (recent.list.isEmpty()) 1 else 0)
    }

    private fun mark(tab: Int) {
        for (i in 0 until tabs.childCount) {
            tabs.getChildAt(i).alpha = if (i == tab) 1f else 0.45f
            tabs.getChildAt(i).setBackgroundColor(host.color(if (i == tab) Api.COLOR_KEY else Api.COLOR_BACKGROUND))
        }
    }

    private fun use(emoji: String) {
        hideTones()
        if (emoji.isEmpty()) return
        host.type(emoji)
        if (host.isPrivate()) return
        recent.use(emoji) // shown the next time the panel opens, so nothing moves under the finger
        changed = true
    }

    private fun showTones(emoji: String): Boolean {
        val glyphs = Glyphs()
        val forms = factory.list?.tones(emoji).orEmpty().mapNotNull { glyphs.shown(it) }
        if (forms.isEmpty()) return false
        tones.removeAllViews()
        for (form in listOf(emoji) + forms) {
            tones.addView(cell(form, 26).apply { setOnClickListener { use(form) } }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        tones.visibility = View.VISIBLE
        return true
    }

    private fun hideTones() {
        tones.visibility = View.GONE
    }

    private fun row() = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

    private fun cell(text: String, size: Int) = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        // Not sp: the cells do not grow with the font size.
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * metrics.density)
        setTextColor(host.color(Api.COLOR_TEXT))
    }

    private inner class Cells : BaseAdapter() {
        override fun getCount() = cells.size
        override fun getItem(at: Int) = cells[at]
        override fun getItemId(at: Int) = at.toLong()
        override fun areAllItemsEnabled() = false
        override fun isEnabled(at: Int) = cells.getOrNull(at).orEmpty().isNotEmpty()

        override fun getView(at: Int, old: View?, parent: ViewGroup): View {
            val view = old as TextView? ?: cell("", 27).apply { layoutParams = AbsListView.LayoutParams(MATCH_PARENT, dp(CELL_DP)) }
            view.text = cells[at]
            return view
        }
    }

    private companion object {
        const val TABS_DP = 40
        const val CELL_DP = 44

        /** The names in assets/emoji.txt, and a picture for each that Android 5.0 has too. */
        val ICONS = listOf(
            "recent" to "\uD83D\uDD52", "smileys" to "\uD83D\uDE00", "people" to "\uD83D\uDC4B",
            "nature" to "\uD83D\uDC3B", "food" to "\uD83C\uDF54", "travel" to "\uD83D\uDE97",
            "activities" to "\u26BD", "objects" to "\uD83D\uDCA1", "symbols" to "\uD83D\uDCAF", "flags" to "\uD83C\uDFC1",
        )
        val NAMES = intArrayOf(
            R.string.recent, R.string.smileys, R.string.people, R.string.nature, R.string.food,
            R.string.travel, R.string.activities, R.string.objects, R.string.symbols, R.string.flags,
        )
    }
}
