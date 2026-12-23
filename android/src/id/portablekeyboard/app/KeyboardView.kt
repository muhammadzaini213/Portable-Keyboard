package id.portablekeyboard.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver

/** Draws the keys and turns touches into key presses (spec/KEYBOARD.md, "Touch"). */
@SuppressLint("ViewConstructor")
class KeyboardView(
    context: Context,
    private val onKey: (Key) -> Unit,
    private val onAlternative: (String) -> Unit,
    private val onCursor: (Int) -> Unit,
    private val onLongSpace: () -> Unit,
    private val onPress: (KeyType) -> Unit,
    private val onSuggestion: (Int) -> Unit,
    private val onSide: (Side) -> Unit,
    private val onSwipe: (Swipe) -> Boolean,
    val palette: Palette = Palette.GOLD,
) : View(context) {

    enum class EnterIcon { NEW_LINE, GO, SEARCH, SEND, DONE, PREVIOUS }

    /** One finger. [key] is null once its press is over or was typed early. */
    private class Finger(var key: Key?, var x: Float) {
        /** Where the last cursor step was made, while sliding on the space bar. */
        var cursorX = x
        var movesCursor = false

        /** Where it went since it touched a letter, or null when it cannot become a swipe. */
        var trail: Trail? = null
        var swipes = false
    }

    /** Places in units and rows. */
    private class Trail {
        var x = FloatArray(64)
        var y = FloatArray(64)
        var size = 0

        fun add(atX: Float, atY: Float) {
            if (size == x.size) {
                x = x.copyOf(2 * size)
                y = y.copyOf(2 * size)
            }
            x[size] = atX
            y[size++] = atY
        }
    }

    /** A finished swipe and the letters it went over, as SwipeReader wants them. */
    class Swipe(val letters: CharArray, val keyX: FloatArray, val keyY: FloatArray, val x: FloatArray, val y: FloatArray)

    /** The open row of alternatives: [items] side by side from [left], in units. */
    private class Popup(val finger: Finger, val items: List<String>, val left: Float, val row: Int) {
        var selected = 0
    }

    var layout: KeyboardLayout = Layouts.letters
        set(value) {
            if (field === value) return
            field = value
            // Fingers that are still down belong to keys that are gone.
            releaseAll()
            invalidate()
            access.changed()
        }

    var shift = Shift.State.OFF
        set(value) {
            if (field != value) { field = value; invalidate(); access.changed() }
        }

    var enterIcon = EnterIcon.NEW_LINE
        set(value) {
            if (field != value) { field = value; invalidate() }
        }

    /** The bar above the keys. It keeps its place while it is empty, so the keys never jump. */
    var showBar = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout() // makes Android ask for the insets again
            invalidate()
        }

    /** Shows the clipboard sign on the bar while there is no word to suggest. */
    var showClipboard = false
        set(value) {
            if (field != value) { field = value; invalidate() }
        }

    /** The language on the space bar, or "" when there is only one. */
    var spaceLabel = ""
        set(value) {
            if (field != value) { field = value; invalidate() }
        }

    /** Sliding over the letters types a word: the Swipe plugin is on and may be used here. */
    var swiping = false

    var suggestions = Suggestions.NONE
        set(value) {
            if (field !== value) { field = value; invalidate(); access.changed() }
        }

    /** Full width, or on one side for one hand. */
    var side = Side.FULL
        set(value) {
            if (field != value) { field = value; requestLayout(); invalidate(); access.changed() }
        }

    /** The height of the keys, in percent of the usual. */
    var heightPercent = 100
        set(value) {
            if (field != value) { field = value; requestLayout(); invalidate() }
        }

    /** Old Androids: a screen reader must not say the letters of a password out loud. */
    var hideLetters = false

    /** Where the keys start and how wide they are, in pixels. */
    var keysLeft = 0
        private set
    var keysWidth = 0
        private set
    private var rowHeight = 0f

    /** Above and below each key. */
    private var gap = 0f

    /** The button beside the keys under the finger, or null. */
    private var pressedSide: Side? = null

    /** The suggestion under the finger, or -1. */
    private var pressedSuggestion = -1

    /** How much of the top is see-through and belongs to the app behind. */
    val seeThrough get() = overhang - if (showBar) (BAR_DP * density).toInt() else 0

    /** The space from the top of the bar to the last row, for a plugin's panel. */
    val panelHeight get() = overhang - seeThrough + (rowHeight * (layout.rows.size - 1)).toInt()

    /** Off in password fields, so nobody can read along. */
    var previews = true

    private val density = resources.displayMetrics.density
    private val words = context.localized()
    private val access = KeyAccess(this) { accessItems() }
    private val fingers = SparseArray<Finger>()
    private val repeat = object : Runnable {
        override fun run() {
            val key = repeating ?: return
            onKey(key)
            postDelayed(this, REPEAT_MS)
        }
    }
    private var repeating: Key? = null
    private var popup: Popup? = null
    private var held: Finger? = null
    private val longPress = Runnable { openPopup() }

    /** Empty, see-through space above the keys, where previews of the top row are drawn. */
    val overhang = (OVERHANG_DP * density).toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 23 * density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 15 * density
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 17 * density
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11 * density
    }
    private val previewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 28 * density
    }
    private val smallPaint = Paint(labelPaint).apply { textSize = 12 * density }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    init {
        contentDescription = context.getString(R.string.app_name)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    // --- Size ---------------------------------------------------------------

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val screen = resources.configuration
        val size = Size.of(
            width / density, screen.screenHeightDp, screen.orientation == Configuration.ORIENTATION_LANDSCAPE,
            isTablet, if (showBar) BAR_DP else 0, heightPercent, side,
        )
        keysLeft = (size.left * density).toInt()
        keysWidth = (size.width * density).toInt()
        rowHeight = size.row * density
        gap = Math.min(4 * density, rowHeight * 0.075f)
        // On very low keys the usual letters would stick out.
        letterPaint.textSize = Math.min((if (isTablet) 26 else 23) * density, (rowHeight - 2 * gap) * 0.75f)
        setMeasuredDimension(
            width,
            overhang + (rowHeight * layout.rows.size).toInt(),
        )
    }

    val isTablet get() = resources.configuration.smallestScreenWidthDp >= Size.TABLET_DP

    // --- Touch --------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (onSideButton(event) || onBar(event)) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(event, event.actionIndex)
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) move(event, i)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(event, event.actionIndex)
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }

    /** The two buttons beside the keys: to the other side, and back to full width. */
    private fun sideButton(which: Side): RectF {
        val from = if (side == Side.LEFT) keysWidth.toFloat() else 0f
        val middle = (seeThrough + height) / 2f
        val to = from + width - keysWidth
        return if (which == Side.FULL) RectF(from, middle, to, height.toFloat()) else RectF(from, seeThrough.toFloat(), to, middle)
    }

    private val otherSide get() = if (side == Side.LEFT) Side.RIGHT else Side.LEFT

    private fun isBeside(x: Float) = x < keysLeft || x >= keysLeft + keysWidth

    private fun onSideButton(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!isBeside(event.x) || event.y < seeThrough) return false
            pressedSide = if (sideButton(Side.FULL).contains(event.x, event.y)) Side.FULL else otherSide
            onPress(KeyType.SHIFT)
        }
        val button = pressedSide ?: return false
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            pressedSide = null
            if (event.actionMasked == MotionEvent.ACTION_UP && sideButton(button).contains(event.x, event.y)) onSide(button)
        }
        invalidate()
        return true
    }

    /** Touches that start on the bar stay with it. */
    private fun onBar(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pressedSuggestion = if (showBar && event.y < overhang) cell(event.x) else -1
            if (pressedSuggestion < 0) return showBar && event.y < overhang
            onPress(KeyType.TEXT)
        } else if (pressedSuggestion < 0) {
            return false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                val index = pressedSuggestion
                pressedSuggestion = -1
                if (event.y < overhang + BAR_DP * density / 2 && cell(event.x) == index) onSuggestion(index)
            }
            MotionEvent.ACTION_CANCEL -> pressedSuggestion = -1
            MotionEvent.ACTION_POINTER_DOWN -> {
                // The next key already: take the suggestion first, then that key.
                val index = pressedSuggestion
                pressedSuggestion = -1
                onSuggestion(index)
                return false
            }
        }
        invalidate()
        return true
    }

    /** The filled place of the bar at [x], or -1. */
    private fun cell(x: Float): Int {
        if (suggestions.shown.isEmpty()) return if (showClipboard && x - keysLeft < CLIPBOARD_DP * density) CLIPBOARD else -1
        val index = ((x - keysLeft) / keysWidth * CELLS).toInt().coerceIn(0, CELLS - 1)
        return if (suggestions.shown.getOrNull(index).isNullOrEmpty()) -1 else index
    }

    private fun keyAt(event: MotionEvent, index: Int): Key = layout.keyAt(
        units(event.getX(index) - keysLeft),
        (event.getY(index) - overhang) / (height - overhang) * layout.rows.size,
    )

    /** A distance in units of the layout. */
    private fun units(x: Float) = x / keysWidth * KeyboardLayout.COLUMNS

    private fun down(event: MotionEvent, index: Int) {
        // Fast typing: the finger that is still down types first, so no letter is lost.
        for (i in 0 until fingers.size()) {
            val finger = fingers.valueAt(i)
            if (finger.swipes) endSwipe(finger)
            val key = finger.key ?: continue
            finger.key = null
            if (key.typesOnLift) type(finger, key)
        }
        stopRepeat()
        // The bar is not a key. A finger that comes while another was typing has no word to pick yet.
        if (isBeside(event.getX(index)) || showBar && event.getY(index) < overhang) return invalidate()
        // Looked up after that: the first key may have changed the page.
        val key = keyAt(event, index)
        val finger = Finger(key, units(event.getX(index) - keysLeft))
        fingers.put(event.getPointerId(index), finger)
        if (swiping && layout.hasLetters && key.isLetter) {
            finger.trail = Trail().apply { add(finger.x, rowAt(event.getY(index))) }
        }
        hold(finger)
        onPress(key.type)
        if (!key.typesOnLift) {
            onKey(key)
            if (key.type == KeyType.BACKSPACE) {
                repeating = key
                postDelayed(repeat, REPEAT_DELAY_MS)
            }
        }
        invalidate()
    }

    private fun move(event: MotionEvent, index: Int) {
        val finger = fingers.get(event.getPointerId(index)) ?: return
        if (swipe(finger, event, index)) return
        val old = finger.key ?: return
        finger.x = units(event.getX(index) - keysLeft)
        popup?.let {
            if (it.finger === finger) {
                select(it)
                return
            }
        }
        if (old.type == KeyType.SPACE && slideOnSpace(finger)) return
        val key = keyAt(event, index)
        if (key === old) return
        if (!old.typesOnLift) {
            // Shift and Backspace already did their work; sliding off only ends it.
            finger.key = null
            stopRepeat()
        } else if (key.typesOnLift) {
            finger.key = key
            hold(finger)
        }
        invalidate()
    }

    private fun up(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)
        move(event, index)
        val finger = fingers.get(id)
        val key = finger?.key
        fingers.remove(id)
        if (finger?.swipes == true) endSwipe(finger)
        if (key != null) {
            if (key.typesOnLift) type(finger, key) else stopRepeat()
        }
        if (held === finger) hold(null)
        invalidate()
    }

    private val Key.isLetter get() = type == KeyType.TEXT && text[0].isLetter()

    private fun rowAt(y: Float) = (y - overhang) / (height - overhang) * layout.rows.size

    /** Follows [finger] over the letters. True once it is a swipe and no longer a key press. */
    private fun swipe(finger: Finger, event: MotionEvent, index: Int): Boolean {
        val trail = finger.trail ?: return false
        // Pressed for its alternatives, or typed early because the next finger came.
        if (!finger.swipes && (finger.key == null || popup?.finger === finger)) return false
        for (i in 0 until event.historySize) {
            trail.add(units(event.getHistoricalX(index, i) - keysLeft), rowAt(event.getHistoricalY(index, i)))
        }
        val x = units(event.getX(index) - keysLeft)
        val y = rowAt(event.getY(index))
        trail.add(x, y)
        if (!finger.swipes) {
            val across = (x - trail.x[0]) / letterWidth
            val down = y - trail.y[0]
            if (across * across + down * down < SWIPE_FROM * SWIPE_FROM) return false
            finger.swipes = true
            finger.key = null
            hold(null)
        }
        invalidate()
        return true
    }

    private val letterWidth get() = layout.rows[layout.firstRow][0].width

    private fun endSwipe(finger: Finger) {
        val trail = finger.trail ?: return
        finger.swipes = false
        finger.trail = null
        val keys = layout.rows.flatten().filter { it.isLetter }
        val width = letterWidth
        val swipe = Swipe(
            CharArray(keys.size) { keys[it].text[0] },
            FloatArray(keys.size) { (keys[it].x + keys[it].width / 2) / width },
            FloatArray(keys.size) { layout.rowOf(keys[it]) + 0.5f },
            FloatArray(trail.size) { trail.x[it] / width }, trail.y.copyOf(trail.size),
        )
        if (onSwipe(swipe)) return
        // No word: as without the plugin, the key where the finger was lifted.
        val key = layout.keyAt(trail.x[trail.size - 1], trail.y[trail.size - 1])
        if (key.typesOnLift) onKey(key)
    }

    /** True while [finger] moves the cursor instead of pressing the space bar. */
    private fun slideOnSpace(finger: Finger): Boolean {
        val step = units(CURSOR_STEP_DP * density)
        if (!finger.movesCursor) {
            if (Math.abs(finger.x - finger.cursorX) < 2 * step) return false
            finger.movesCursor = true
            finger.cursorX = finger.x
            hold(null)
            invalidate()
            return true
        }
        val steps = ((finger.x - finger.cursorX) / step).toInt()
        if (steps != 0) {
            finger.cursorX += steps * step
            onCursor(steps)
        }
        return true
    }

    /** Types what a lifted finger was on: a key, or an alternative from its popup. */
    private fun type(finger: Finger, key: Key) {
        val popup = popup
        if (popup != null && popup.finger === finger) {
            this.popup = null
            onAlternative(cased(popup.items[popup.selected]))
        } else if (!finger.movesCursor) {
            onKey(key)
        }
    }

    // --- Long press ---------------------------------------------------------

    /** Starts waiting for a long press of [finger], and forgets the one before. */
    private fun hold(finger: Finger?) {
        removeCallbacks(longPress)
        popup = null
        held = finger
        val key = finger?.key ?: return
        if (key.alternatives.isNotEmpty() || key.type == KeyType.SPACE || key.type == KeyType.ENTER) postDelayed(longPress, if (key.type == KeyType.ENTER) LONG_ENTER_MS else LONG_PRESS_MS)
    }

    private fun openPopup() {
        val finger = held ?: return
        val key = finger.key ?: return
        if (key.type == KeyType.SPACE) {
            finger.key = null
            invalidate()
            onLongSpace()
            return
        }
        if (key.type == KeyType.ENTER) {
            finger.key = null
            invalidate()
            onSide(if (side == Side.FULL) Side.RIGHT else Side.FULL)
            return
        }
        // The first one sits right above the key; the rest go to where there is room.
        val toLeft = key.x + key.width / 2 > KeyboardLayout.COLUMNS / 2
        val items = key.alternatives.map { it.toString() }.let { if (toLeft) it.reversed() else it }
        val middle = key.x + key.width / 2
        val left = if (toLeft) middle + 0.5f - items.size else middle - 0.5f
        popup = Popup(finger, items, left.coerceIn(0f, KeyboardLayout.COLUMNS - items.size), layout.rowOf(key))
            .also { select(it) }
        invalidate()
    }

    private fun select(popup: Popup) {
        val index = (popup.finger.x - popup.left).toInt().coerceIn(0, popup.items.size - 1)
        if (index != popup.selected) {
            popup.selected = index
            invalidate()
        }
    }

    private fun cased(text: String): String {
        // "ß" has no single capital letter.
        val upper = text.uppercase()
        return if (shift != Shift.State.OFF && upper.length == text.length) upper else text
    }

    private fun stopRepeat() {
        repeating = null
        removeCallbacks(repeat)
    }

    /** Forgets every finger without typing. */
    fun releaseAll() {
        for (i in 0 until fingers.size()) fingers.valueAt(i).run {
            key = null
            swipes = false
            trail = null
        }
        hold(null)
        stopRepeat()
        invalidate()
    }

    /** Screen readers remember where the keys are, so they are told when the keyboard has moved or changed its size. */
    private val onPlaced = ViewTreeObserver.OnGlobalLayoutListener {
        val now = IntArray(2).also { getLocationOnScreen(it) } + intArrayOf(seeThrough, height, keysLeft, keysWidth)
        if (!now.contentEquals(placed)) {
            placed = now
            access.changed()
        }
    }
    private var placed = IntArray(0)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(onPlaced)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalLayoutListener(onPlaced)
        releaseAll()
        fingers.clear()
        super.onDetachedFromWindow()
    }

    private val Key.typesOnLift get() = type != KeyType.SHIFT && type != KeyType.BACKSPACE

    // --- Screen readers -----------------------------------------------------

    override fun getAccessibilityNodeProvider() = access

    override fun onHoverEvent(event: MotionEvent) = access.hover(event) || super.onHoverEvent(event)

    /** The bar, the keys and the buttons beside them, as they are now. */
    private fun accessItems(): List<AccessItem> {
        val items = ArrayList<AccessItem>()
        val unit = keysWidth / KeyboardLayout.COLUMNS
        fun bounds(from: Float, top: Float, to: Float, bottom: Float) =
            Rect(keysLeft + from.toInt(), top.toInt(), keysLeft + to.toInt(), bottom.toInt())
        val top = seeThrough.toFloat()
        if (showBar && suggestions.shown.isEmpty() && showClipboard) {
            items.add(AccessItem(CLIPBOARD, words.getString(R.string.plugin_clipboard), bounds(0f, top, CLIPBOARD_DP * density, overhang.toFloat())) {
                onSuggestion(CLIPBOARD)
            })
        }
        if (showBar) suggestions.shown.forEachIndexed { i, word ->
            val cell = keysWidth.toFloat() / CELLS
            if (word.isNotEmpty()) items.add(AccessItem(i, word, bounds(i * cell, top, (i + 1) * cell, overhang.toFloat())) { onSuggestion(i) })
        }
        layout.rows.forEachIndexed { row, keys ->
            keys.forEachIndexed { i, key ->
                val hidden = hideLetters && key.type == KeyType.TEXT
                items.add(AccessItem(
                    KEYS + row * 100 + i, if (hidden) words.getString(R.string.key_hidden) else label(key),
                    bounds(key.x * unit, overhang + row * rowHeight, key.right * unit, overhang + (row + 1) * rowHeight),
                    holdLabel = when (key.type) {
                        KeyType.SPACE -> words.getString(R.string.setup_choose_button)
                        KeyType.ENTER -> words.getString(if (side == Side.FULL) R.string.one_handed else R.string.key_full_width)
                        else -> null
                    },
                    hold = { if (key.type == KeyType.SPACE) onLongSpace() else onSide(if (side == Side.FULL) Side.RIGHT else Side.FULL) },
                    alternatives = if (hidden) emptyList() else key.alternatives.map { cased(it.toString()) },
                    alternative = onAlternative,
                ) {
                    onPress(key.type)
                    onKey(key)
                    // These change the keys, not the text, so nothing else would tell.
                    when (key.type) {
                        KeyType.SHIFT -> access.say(label(key))
                        KeyType.LANGUAGE -> access.say(spaceLabel)
                        KeyType.LETTERS, KeyType.SYMBOLS, KeyType.MORE_SYMBOLS, KeyType.NUMPAD -> access.say(label(key))
                        else -> {}
                    }
                })
            }
        }
        if (side != Side.FULL) for (button in listOf(otherSide, Side.FULL)) {
            val label = words.getString(when (button) {
                Side.LEFT -> R.string.key_to_left
                Side.RIGHT -> R.string.key_to_right
                Side.FULL -> R.string.key_full_width
            })
            items.add(AccessItem(SIDES + button.ordinal, label, Rect().also { sideButton(button).round(it) }) { onSide(button) })
        }
        return items
    }

    private fun label(key: Key): String = when (key.type) {
        KeyType.TEXT -> cased(key.text)
        KeyType.SPACE -> words.getString(R.string.key_space) + if (spaceLabel.isEmpty() || !layout.hasLetters) "" else ", $spaceLabel"
        else -> words.getString(when (key.type) {
            KeyType.SHIFT -> when (shift) {
                Shift.State.OFF -> R.string.key_shift
                Shift.State.ONCE -> R.string.key_shift_on
                Shift.State.LOCKED -> R.string.key_caps_lock
            }
            KeyType.BACKSPACE -> R.string.key_delete
            KeyType.SYMBOLS -> R.string.key_symbols
            KeyType.MORE_SYMBOLS -> R.string.key_more_symbols
            KeyType.NUMPAD -> R.string.key_numpad
            KeyType.LETTERS -> R.string.key_letters
            KeyType.EMOJI -> R.string.plugin_emoji
            KeyType.LANGUAGE -> R.string.key_language
            else -> when (enterIcon) {
                EnterIcon.NEW_LINE -> R.string.key_new_line
                EnterIcon.GO -> R.string.key_go
                EnterIcon.SEARCH -> R.string.key_search
                EnterIcon.SEND -> R.string.key_send
                EnterIcon.DONE -> R.string.key_done
                EnterIcon.PREVIOUS -> R.string.key_previous
            }
        })
    }

    // --- Drawing ------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val unit = keysWidth / KeyboardLayout.COLUMNS
        val rowHeight = (height - overhang).toFloat() / layout.rows.size
        fill.color = palette.bg
        canvas.drawRect(0f, seeThrough.toFloat(), width.toFloat(), height.toFloat(), fill)
        if (side != Side.FULL) drawSideButtons(canvas)
        canvas.save()
        canvas.translate(keysLeft.toFloat(), 0f)
        if (showBar) drawBar(canvas)
        layout.rows.forEachIndexed { index, row ->
            for (key in row) {
                rect.set(key.x * unit, index * rowHeight, key.right * unit, (index + 1) * rowHeight)
                rect.offset(0f, overhang.toFloat())
                rect.inset(2.5f * density, gap)
                drawKey(canvas, key)
            }
        }
        val popup = popup
        if (popup != null) {
            drawPopup(canvas, popup, unit, rowHeight)
        } else if (previews) {
            for (i in 0 until fingers.size()) {
                val key = fingers.valueAt(i).key ?: continue
                if (key.type == KeyType.TEXT) drawPreview(canvas, key, unit, rowHeight)
            }
        }
        for (i in 0 until fingers.size()) fingers.valueAt(i).run { if (swipes) trail?.let { drawTrail(canvas, it, unit, rowHeight) } }
        canvas.restore()
    }

    /** The end of the way the finger went, thinner towards its beginning. */
    private fun drawTrail(canvas: Canvas, trail: Trail, unit: Float, rowHeight: Float) {
        val from = Math.max(1, trail.size - TRAIL_POINTS)
        iconPaint.color = palette.accent
        iconPaint.style = Paint.Style.STROKE
        for (i in from until trail.size) {
            iconPaint.strokeWidth = (1 + 4f * (i - from + 1) / (trail.size - from)) * density
            canvas.drawLine(
                trail.x[i - 1] * unit, overhang + trail.y[i - 1] * rowHeight,
                trail.x[i] * unit, overhang + trail.y[i] * rowHeight, iconPaint,
            )
        }
        iconPaint.strokeWidth = 2 * density
    }

    private fun drawSideButtons(canvas: Canvas) {
        for (button in listOf(otherSide, Side.FULL)) {
            rect.set(sideButton(button))
            if (pressedSide == button) {
                fill.color = palette.pressed
                canvas.drawRect(rect, fill)
            }
            when (button) {
                Side.LEFT -> line(4f, -7f, -4f, 0f, 4f, 7f)
                Side.RIGHT -> line(-4f, -7f, 4f, 0f, -4f, 7f)
                Side.FULL -> {
                    line(2f, -9f, 9f, -9f, 9f, -2f)
                    line(9f, -9f, 2f, -2f)
                    line(-2f, 9f, -9f, 9f, -9f, 2f)
                    line(-9f, 9f, -2f, 2f)
                }
            }
            drawPath(canvas, palette.muted)
        }
    }

    private fun drawBar(canvas: Canvas) {
        val cell = keysWidth.toFloat() / CELLS
        val top = seeThrough.toFloat()
        if (suggestions.shown.isEmpty() && showClipboard) {
            rect.set(0f, top, CLIPBOARD_DP * density, overhang.toFloat())
            if (pressedSuggestion == CLIPBOARD) {
                fill.color = palette.pressed
                canvas.drawRect(rect, fill)
            }
            drawClipboard(canvas, palette.muted)
        }
        suggestions.shown.forEachIndexed { i, word ->
            if (word.isEmpty()) return@forEachIndexed
            rect.set(i * cell, top, (i + 1) * cell, overhang.toFloat())
            if (i == pressedSuggestion) {
                fill.color = palette.pressed
                canvas.drawRect(rect, fill)
            }
            // Gold: Space will put this word in.
            val corrects = i == 1 && suggestions.correction != null
            barPaint.typeface = if (corrects) labelPaint.typeface else Typeface.DEFAULT
            // Long words lose their beginning; the end tells the forms of a word apart.
            var text = word
            val room = cell - 16 * density
            while (text.length > 2 && barPaint.measureText(text) > room) text = "…" + text.substring(2)
            drawText(canvas, text, barPaint, if (corrects) palette.accent else palette.text)
        }
        // Lines between the places, only where there is something to divide.
        if (suggestions.shown.size > 1) {
            fill.color = palette.pressed
            for (i in 1 until CELLS) {
                canvas.drawRect(i * cell, top + 12 * density, i * cell + density, overhang - 10 * density, fill)
            }
        }
    }

    /** A box above a row of keys, [from] and [to] in units. */
    private fun box(canvas: Canvas, from: Float, to: Float, row: Int, unit: Float, rowHeight: Float) {
        val bottom = overhang + row * rowHeight + 2 * density
        rect.set(from * unit, bottom - (OVERHANG_DP - 2) * density, to * unit, bottom)
        fill.color = palette.pressed
        canvas.drawRoundRect(rect, 8 * density, 8 * density, fill)
    }

    private fun drawPreview(canvas: Canvas, key: Key, unit: Float, rowHeight: Float) {
        box(canvas, key.x, key.right, layout.rowOf(key), unit, rowHeight)
        drawText(canvas, cased(key.text), previewPaint, palette.text)
    }

    private fun drawPopup(canvas: Canvas, popup: Popup, unit: Float, rowHeight: Float) {
        box(canvas, popup.left, popup.left + popup.items.size, popup.row, unit, rowHeight)
        val top = rect.top
        val bottom = rect.bottom
        popup.items.forEachIndexed { i, item ->
            rect.set((popup.left + i) * unit, top, (popup.left + i + 1) * unit, bottom)
            if (i == popup.selected) {
                rect.inset(3 * density, 3 * density)
                fill.color = palette.accent
                canvas.drawRoundRect(rect, 6 * density, 6 * density, fill)
            }
            drawText(canvas, cased(item), letterPaint, if (i == popup.selected) palette.onAccent else palette.text)
        }
    }

    private fun isPressed(key: Key): Boolean {
        for (i in 0 until fingers.size()) if (fingers.valueAt(i).key === key) return true
        return false
    }

    private fun drawKey(canvas: Canvas, key: Key) {
        val locked = key.type == KeyType.SHIFT && shift == Shift.State.LOCKED
        val gold = key.type == KeyType.ENTER || locked
        fill.color = when {
            gold -> palette.accent
            isPressed(key) -> palette.pressed
            key.type == KeyType.TEXT || key.type == KeyType.SPACE -> palette.panel2
            else -> palette.panel
        }
        // The gold key turns slightly darker while pressed.
        fill.alpha = if (gold && isPressed(key)) 200 else 255
        canvas.drawRoundRect(rect, 6 * density, 6 * density, fill)

        val color = if (gold) palette.onAccent else palette.text
        when (key.type) {
            KeyType.TEXT -> {
                val label = if (shift != Shift.State.OFF) key.text.uppercase() else key.text
                drawText(canvas, label, letterPaint, color)
                // Only digits: hints for everything would clutter the keys.
                key.alternatives.firstOrNull()?.takeIf { it.isDigit() }?.let {
                    hintPaint.color = palette.muted
                    canvas.drawText(it.toString(), rect.right - 7 * density, rect.top + 12 * density, hintPaint)
                }
            }
            KeyType.SYMBOLS -> drawText(canvas, "?123", labelPaint, color)
            KeyType.MORE_SYMBOLS -> drawText(canvas, "=\\<", labelPaint, color)
            KeyType.NUMPAD -> drawText(canvas, "1234", smallPaint, color)
            KeyType.LETTERS -> drawText(canvas, "ABC", labelPaint, color)
            KeyType.EMOJI -> drawSmile(canvas, color)
            KeyType.LANGUAGE -> drawGlobe(canvas, color)
            KeyType.SPACE -> drawSpace(canvas, palette.muted)
            KeyType.SHIFT -> drawShift(canvas, if (shift == Shift.State.ONCE) palette.accent else color)
            KeyType.BACKSPACE -> drawBackspace(canvas, color)
            KeyType.ENTER -> drawEnter(canvas, color)
        }
    }

    private fun drawText(canvas: Canvas, text: String, paint: Paint, color: Int) {
        paint.color = color
        canvas.drawText(text, rect.centerX(), rect.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
    }

    /** Points are in dp from the middle of the key. */
    private fun line(vararg points: Float, close: Boolean = false) {
        path.moveTo(px(points[0]), py(points[1]))
        for (i in 2 until points.size step 2) path.lineTo(px(points[i]), py(points[i + 1]))
        if (close) path.close()
    }

    private fun px(x: Float) = rect.centerX() + x * density
    private fun py(y: Float) = rect.centerY() + y * density

    private fun drawPath(canvas: Canvas, color: Int, filled: Boolean = false) {
        iconPaint.color = color
        iconPaint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        canvas.drawPath(path, iconPaint)
        path.reset()
    }

    private fun drawClipboard(canvas: Canvas, color: Int) {
        path.addRoundRect(RectF(px(-7f), py(-8f), px(7f), py(9f)), 2 * density, 2 * density, Path.Direction.CW)
        line(-3f, -10f, 3f, -10f, 3f, -6f, -3f, -6f, close = true)
        line(-3f, 0f, 3f, 0f)
        line(-3f, 4f, 3f, 4f)
        drawPath(canvas, color)
    }

    private fun drawGlobe(canvas: Canvas, color: Int) {
        path.addCircle(px(0f), py(0f), 9 * density, Path.Direction.CW)
        path.addOval(RectF(px(-4f), py(-9f), px(4f), py(9f)), Path.Direction.CW)
        line(-9f, 0f, 9f, 0f)
        drawPath(canvas, color)
    }

    private fun drawSmile(canvas: Canvas, color: Int) {
        path.addCircle(px(0f), py(0f), 9 * density, Path.Direction.CW)
        path.addArc(RectF(px(-4.5f), py(-4f), px(4.5f), py(5f)), 20f, 140f)
        line(-3f, -3f, -3f, -2.5f)
        line(3f, -3f, 3f, -2.5f)
        drawPath(canvas, color)
    }

    /** Small arrows: slide here to move the cursor. */
    private fun drawSpace(canvas: Canvas, color: Int) {
        if (spaceLabel.isNotEmpty() && layout.hasLetters) {
            drawText(canvas, spaceLabel, smallPaint, color)
            return
        }
        if (rect.width() < 120 * density) {
            // Too narrow for that, as on the number pads: the usual sign for a space.
            line(-8f, 0f, -8f, 5f, 8f, 5f, 8f, 0f)
            drawPath(canvas, color)
            return
        }
        line(-14f, -4f, -18f, 0f, -14f, 4f)
        line(14f, -4f, 18f, 0f, 14f, 4f)
        drawPath(canvas, color)
    }

    private fun drawShift(canvas: Canvas, color: Int) {
        line(0f, -8f, 8f, 0f, 4f, 0f, 4f, 7f, -4f, 7f, -4f, 0f, -8f, 0f, close = true)
        drawPath(canvas, color, filled = shift != Shift.State.OFF)
    }

    private fun drawBackspace(canvas: Canvas, color: Int) {
        line(-10f, 0f, -4f, -7f, 10f, -7f, 10f, 7f, -4f, 7f, close = true)
        line(0f, -3f, 6f, 3f)
        line(6f, -3f, 0f, 3f)
        drawPath(canvas, color)
    }

    private fun drawEnter(canvas: Canvas, color: Int) {
        when (enterIcon) {
            EnterIcon.NEW_LINE -> {
                line(8f, -6f, 8f, 2f, -8f, 2f)
                line(-3f, -3f, -8f, 2f, -3f, 7f)
            }
            EnterIcon.GO -> {
                line(-8f, 0f, 8f, 0f)
                line(2f, -6f, 8f, 0f, 2f, 6f)
            }
            EnterIcon.PREVIOUS -> {
                line(8f, 0f, -8f, 0f)
                line(-2f, -6f, -8f, 0f, -2f, 6f)
            }
            EnterIcon.DONE -> line(-7f, 0f, -2f, 5f, 8f, -5f)
            EnterIcon.SEND -> {
                line(-8f, -7f, 9f, 0f, -8f, 7f, -5f, 0f, close = true)
                line(-5f, 0f, 1f, 0f)
            }
            EnterIcon.SEARCH -> {
                path.addCircle(px(-2f), py(-2f), 6 * density, Path.Direction.CW)
                line(2.5f, 2.5f, 8f, 8f)
            }
        }
        drawPath(canvas, color)
    }

    companion object {
        const val OVERHANG_DP = 56
        const val BAR_DP = 42

        /** For onSuggestion: the clipboard sign instead of a word. */
        const val CLIPBOARD = 100
        private const val CLIPBOARD_DP = 56
        private const val CELLS = 3

        // Numbers for a screen reader. The places of the bar come first, from 0.
        private const val KEYS = 1000
        private const val SIDES = 9000
        private const val CURSOR_STEP_DP = 9f

        /** How far a finger slides before it is a swipe, in keys. A sloppy tap stays below. */
        private const val SWIPE_FROM = 0.8f
        private const val TRAIL_POINTS = 60
        private const val LONG_PRESS_MS = 350L
        private const val LONG_ENTER_MS = 700L // a slow press must still send the message
        private const val REPEAT_DELAY_MS = 400L
        private const val REPEAT_MS = 50L
    }
}
