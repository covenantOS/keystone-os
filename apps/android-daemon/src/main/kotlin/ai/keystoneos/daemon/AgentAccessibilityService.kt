package ai.keystoneos.daemon

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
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
 * Provides semantic UI tree snapshots (avoiding brittle coordinate guessing)
 * and "Show It Once" workflow recording directly from Android Accessibility events.
 */
class AgentAccessibilityService : AccessibilityService() {

    private val isRecording = AtomicBoolean(false)
    private val recordedSteps = CopyOnWriteArrayList<RecordedStep>()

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
        return out
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set
    }
}
