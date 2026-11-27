package ai.keystoneos.daemon

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

data class SemanticNode(
    val ref: String,
    val text: String,
    val contentDesc: String,
    val resourceId: String,
    val className: String,
    val packageName: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val enabled: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class RecordedStep(
    val index: Int,
    val action: String,
    val packageName: String,
    val text: String,
    val contentDesc: String,
    val resourceId: String
)

/**
 * Provides semantic UI tree snapshots (avoiding brittle coordinate guessing),
 * gesture/text fallback when Shizuku is inactive, and "Show It Once" workflow recording.
 */
class AgentAccessibilityService : AccessibilityService() {

    private val isRecording = AtomicBoolean(false)
    private val recordedSteps = CopyOnWriteArrayList<RecordedStep>()

    @Volatile
    private var lastNodes: Map<String, SemanticNode> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !isRecording.get()) return
        val source = event.source ?: return
        val action = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> "tap"
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "type_text"
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> "swipe"
            else -> return
        }

        recordedSteps.add(
            RecordedStep(
                index = recordedSteps.size + 1,
                action = action,
                packageName = event.packageName?.toString().orEmpty(),
                text = source.text?.toString().orEmpty(),
                contentDesc = source.contentDescription?.toString().orEmpty(),
                resourceId = source.viewIdResourceName.orEmpty()
            )
        )
    }

    override fun onInterrupt() = Unit

    fun startRecording() {
        recordedSteps.clear()
        isRecording.set(true)
    }

    fun stopRecording(): List<RecordedStep> {
        isRecording.set(false)
        return recordedSteps.toList()
    }

    fun findCachedNode(ref: String): SemanticNode? = lastNodes[ref]

    fun foregroundPackage(): String? = rootInActiveWindow?.packageName?.toString()

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 40L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun swipeCoordinates(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 300L
    ): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(50L))
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun typeIntoFocused(text: String): Boolean {
        val focused = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun sendGlobalKey(keycode: String): Boolean {
        return when (keycode.uppercase()) {
            "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "RECENTS" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            else -> false
        }
    }

    fun dumpSemanticTree(): List<SemanticNode> {
        val root = rootInActiveWindow ?: return emptyList()
        val out = mutableListOf<SemanticNode>()
        var counter = 1

        fun walk(node: AccessibilityNodeInfo) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isScrollable) {
                out.add(
                    SemanticNode(
                        ref = "e${counter++}",
                        text = text,
                        contentDesc = desc,
                        resourceId = node.viewIdResourceName.orEmpty(),
                        className = node.className?.toString().orEmpty(),
                        packageName = node.packageName?.toString().orEmpty(),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        enabled = node.isEnabled,
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom
                    )
                )
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { walk(it) }
            }
        }

        walk(root)
        lastNodes = out.associateBy { it.ref }
        return out
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set
    }
}
