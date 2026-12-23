@file:Suppress("DEPRECATION") // what replaces the obtain() calls needs Android 11 or 13

package id.portablekeyboard.app

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityNodeProvider

/** One thing on the keyboard that a screen reader can read out and press. */
class AccessItem(
    val id: Int,
    val label: String,
    /** In the view. */
    val bounds: Rect,
    /** What a long press does, or null. */
    val holdLabel: String? = null,
    val hold: () -> Unit = {},
    /** The long-press alternatives, offered as actions with their own name. */
    val alternatives: List<String> = emptyList(),
    val alternative: (String) -> Unit = {},
    val click: () -> Unit,
)

/**
 * Tells TalkBack about the keys, which are only drawn. TalkBack itself asks for the click when the
 * finger lifts, because the keys are marked as text entry keys; typing here too would double letters.
 */
class KeyAccess(private val view: View, private val items: () -> List<AccessItem>) : AccessibilityNodeProvider() {
    private val manager = view.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private var focused = View.NO_ID
    private var hovered = View.NO_ID

    override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
        if (id == HOST_VIEW_ID) {
            val info = AccessibilityNodeInfo.obtain(view)
            view.onInitializeAccessibilityNodeInfo(info)
            for (item in items()) info.addChild(view, item.id)
            return info
        }
        val item = find(id) ?: return null
        val info = AccessibilityNodeInfo.obtain(view, id)
        info.setParent(view)
        info.packageName = view.context.packageName
        info.className = "android.widget.Button"
        info.contentDescription = item.label
        info.isEnabled = true
        info.isClickable = true
        info.isVisibleToUser = view.isShown
        info.setBoundsInParent(item.bounds)
        val place = IntArray(2)
        view.getLocationOnScreen(place)
        info.setBoundsInScreen(Rect(item.bounds).apply { offset(place[0], place[1]) })
        if (Build.VERSION.SDK_INT >= 29) info.isTextEntryKey = true
        else info.extras.putInt(OLD_PROPERTIES, OLD_TEXT_ENTRY_KEY)
        info.addAction(AccessibilityAction.ACTION_CLICK)
        if (item.holdLabel != null) {
            info.isLongClickable = true
            info.addAction(AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, item.holdLabel))
        }
        item.alternatives.forEachIndexed { i, text -> info.addAction(AccessibilityAction(ALTERNATIVE + i, text)) }
        info.isAccessibilityFocused = focused == id
        info.addAction(if (focused == id) AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS else AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
        return info
    }

    override fun performAction(id: Int, action: Int, arguments: Bundle?): Boolean {
        if (id == HOST_VIEW_ID) return view.performAccessibilityAction(action, arguments)
        val item = find(id) ?: return false
        when (action) {
            AccessibilityNodeInfo.ACTION_CLICK -> {
                item.click()
                send(id, AccessibilityEvent.TYPE_VIEW_CLICKED)
            }
            AccessibilityNodeInfo.ACTION_LONG_CLICK -> if (item.holdLabel != null) item.hold() else return false
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                if (focused == id) return false
                focused = id
                view.invalidate()
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
            }
            AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                if (focused != id) return false
                focused = View.NO_ID
                view.invalidate()
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED)
            }
            else -> item.alternative(item.alternatives.getOrNull(action - ALTERNATIVE) ?: return false)
        }
        return true
    }

    /** While touch exploration is on, a finger on the screen arrives as hovering. */
    fun hover(event: MotionEvent): Boolean {
        if (!manager.isEnabled) return false
        val now = if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) View.NO_ID
        else items().find { it.bounds.contains(event.x.toInt(), event.y.toInt()) }?.id ?: View.NO_ID
        if (now != hovered) {
            val old = hovered
            hovered = now
            if (now != View.NO_ID) send(now, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
            if (old != View.NO_ID) send(old, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
        }
        return true
    }

    /** The keys are different ones now. */
    fun changed() {
        if (!manager.isEnabled) return
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        event.contentChangeTypes = AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE
        event.packageName = view.context.packageName
        event.setSource(view)
        view.parent?.requestSendAccessibilityEvent(view, event)
    }

    fun say(text: String) {
        if (manager.isTouchExplorationEnabled) view.announceForAccessibility(text)
    }

    private fun find(id: Int) = items().find { it.id == id }

    private fun send(id: Int, type: Int) {
        if (!manager.isEnabled) return
        val event = AccessibilityEvent.obtain(type)
        event.packageName = view.context.packageName
        event.className = "android.widget.Button"
        event.contentDescription = find(id)?.label
        event.setSource(view, id)
        view.parent?.requestSendAccessibilityEvent(view, event)
    }

    private companion object {
        /** Like the ids of resources; small numbers are Android's own actions. */
        const val ALTERNATIVE = 0x7F0A0000

        // How AndroidX, and so TalkBack, marks a text entry key before Android 10.
        const val OLD_PROPERTIES = "androidx.view.accessibility.AccessibilityNodeInfoCompat.BOOLEAN_PROPERTY_KEY"
        const val OLD_TEXT_ENTRY_KEY = 8
    }
}
