package id.portablekeyboard.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.SparseArray
import android.view.MotionEvent
import android.view.View

/** Draws the keys and turns touches into key presses (spec/KEYBOARD.md, "Touch"). */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val onKey: (Key) -> Unit) : View(context) {

    enum class EnterIcon { NEW_LINE, GO, SEARCH, SEND, DONE, PREVIOUS }

    /** One finger. [key] is null once its press is over or was typed early. */
    private class Finger(var key: Key?)

    var layout: KeyboardLayout = Layouts.letters
        set(value) {
            if (field === value) return
            field = value
            // Fingers that are still down belong to keys that are gone.
            releaseAll()
            invalidate()
        }

    var shift = Shift.State.OFF
        set(value) {
            if (field != value) { field = value; invalidate() }
        }

    var enterIcon = EnterIcon.NEW_LINE
        set(value) {
            if (field != value) { field = value; invalidate() }
        }

    private val density = resources.displayMetrics.density
    private val fingers = SparseArray<Finger>()
    private val repeat = object : Runnable {
        override fun run() {
            val key = repeating ?: return
            onKey(key)
            postDelayed(this, REPEAT_MS)
        }
    }
    private var repeating: Key? = null

    private val colorPanel = context.getColorCompat(R.color.panel)
    private val colorPanel2 = context.getColorCompat(R.color.panel2)
    private val colorPressed = context.getColorCompat(R.color.pressed)
    private val colorAccent = context.getColorCompat(R.color.accent)
    private val colorOnAccent = context.getColorCompat(R.color.on_accent)
    private val colorText = context.getColorCompat(R.color.text)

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
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    init {
        setBackgroundColor(context.getColorCompat(R.color.bg))
        contentDescription = context.getString(R.string.app_name)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    // --- Size ---------------------------------------------------------------

    private val rowHeight: Float
        get() = density * if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 40 else 54

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            (rowHeight * layout.rows.size).toInt(),
        )
    }

    // --- Touch --------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(event, event.actionIndex)
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) move(event, i)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(event, event.actionIndex)
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }

    private fun keyAt(event: MotionEvent, index: Int): Key = layout.keyAt(
        event.getX(index) / width * KeyboardLayout.COLUMNS,
        event.getY(index) / height * layout.rows.size,
    )

    private fun down(event: MotionEvent, index: Int) {
        // Fast typing: the finger that is still down types first, so no letter is lost.
        for (i in 0 until fingers.size()) {
            val finger = fingers.valueAt(i)
            val key = finger.key ?: continue
            finger.key = null
            if (key.typesOnLift) onKey(key)
        }
        stopRepeat()
        // Looked up after that: the first key may have changed the page.
        val key = keyAt(event, index)
        fingers.put(event.getPointerId(index), Finger(key))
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
        val old = finger.key ?: return
        val key = keyAt(event, index)
        if (key === old) return
        if (!old.typesOnLift) {
            // Shift and Backspace already did their work; sliding off only ends it.
            finger.key = null
            stopRepeat()
        } else if (key.typesOnLift) {
            finger.key = key
        }
        invalidate()
    }

    private fun up(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)
        move(event, index)
        val key = fingers.get(id)?.key
        fingers.remove(id)
        if (key != null) {
            if (key.typesOnLift) onKey(key) else stopRepeat()
        }
        invalidate()
    }

    private fun stopRepeat() {
        repeating = null
        removeCallbacks(repeat)
    }

    /** Forgets every finger without typing. */
    fun releaseAll() {
        for (i in 0 until fingers.size()) fingers.valueAt(i).key = null
        stopRepeat()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        releaseAll()
        fingers.clear()
        super.onDetachedFromWindow()
    }

    private val Key.typesOnLift get() = type != KeyType.SHIFT && type != KeyType.BACKSPACE

    // --- Drawing ------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val unit = width / KeyboardLayout.COLUMNS
        val rowHeight = height.toFloat() / layout.rows.size
        layout.rows.forEachIndexed { index, row ->
            for (key in row) {
                rect.set(key.x * unit, index * rowHeight, key.right * unit, (index + 1) * rowHeight)
                rect.inset(2.5f * density, 4 * density)
                drawKey(canvas, key)
            }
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
            gold -> colorAccent
            isPressed(key) -> colorPressed
            key.type == KeyType.TEXT || key.type == KeyType.SPACE -> colorPanel2
            else -> colorPanel
        }
        // The gold key turns slightly darker while pressed.
        fill.alpha = if (gold && isPressed(key)) 200 else 255
        canvas.drawRoundRect(rect, 6 * density, 6 * density, fill)

        val color = if (gold) colorOnAccent else colorText
        when (key.type) {
            KeyType.TEXT -> {
                val label = if (shift != Shift.State.OFF) key.text.uppercase() else key.text
                drawText(canvas, label, letterPaint, color)
            }
            KeyType.SYMBOLS -> drawText(canvas, "?123", labelPaint, color)
            KeyType.LETTERS -> drawText(canvas, "ABC", labelPaint, color)
            KeyType.SPACE -> Unit
            KeyType.SHIFT -> drawShift(canvas, if (shift == Shift.State.ONCE) colorAccent else color)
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

    private companion object {
        const val REPEAT_DELAY_MS = 400L
        const val REPEAT_MS = 50L
    }
}
