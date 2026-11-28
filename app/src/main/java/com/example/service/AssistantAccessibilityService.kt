package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.ScreenUiElement
import kotlinx.coroutines.delay

class AssistantAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Events handled on demand when reading screen or executing actions.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun extractScreenElements(): List<ScreenUiElement> {
        val root = rootInActiveWindow ?: return emptyList()
        val elements = mutableListOf<ScreenUiElement>()
        traverseNode(root, elements)
        return elements
    }

    fun extractScreenTextSummary(): String {
        val elements = extractScreenElements()
        if (elements.isEmpty()) return ""
        return elements.mapNotNull { el ->
            val label = el.text.ifBlank { el.contentDescription }.trim()
            if (label.isBlank()) null
            else if (el.clickable) "[Button: $label]" else label
        }.distinct().joinToString("\n")
    }

    private fun traverseNode(node: AccessibilityNodeInfo?, out: MutableList<ScreenUiElement>) {
        if (node == null) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val viewId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()

        if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) {
            out.add(
                ScreenUiElement(
                    text = text,
                    contentDescription = desc,
                    viewId = viewId,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    centerX = rect.exactCenterX(),
                    centerY = rect.exactCenterY()
                )
            )
        }

        for (i in 0 until node.childCount) {
            traverseNode(node.getChild(i), out)
        }
    }

    fun tapAt(x: Float, y: Float): Boolean {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 320L
    ): Boolean {
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(1f), startY.coerceAtLeast(1f))
            lineTo(endX.coerceAtLeast(1f), endY.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val normalizedTarget = targetText.trim().lowercase()
        val match = findNodeMatching(root) { node ->
            val t = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val d = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            t == normalizedTarget || d == normalizedTarget ||
                t.contains(normalizedTarget) || d.contains(normalizedTarget)
        } ?: return false

        var clickableNode: AccessibilityNodeInfo? = match
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }
        if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        match.getBoundsInScreen(rect)
        return if (!rect.isEmpty) {
            tapAt(rect.exactCenterX(), rect.exactCenterY())
        } else {
            false
        }
    }

    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val target = if (focused != null && focused.isEditable) {
            focused
        } else {
            findNodeMatching(root) { it.isEditable }
        } ?: return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    suspend fun closeAppViaRecents(targetAppName: String?): Boolean {
        val openedRecents = performGlobalAction(GLOBAL_ACTION_RECENTS)
        if (!openedRecents) return false
        delay(550)

        if (!targetAppName.isNullOrBlank()) {
            val elements = extractScreenElements()
            val targetEl = elements.firstOrNull {
                it.text.contains(targetAppName, ignoreCase = true) ||
                    it.contentDescription.contains(targetAppName, ignoreCase = true)
            }
            if (targetEl != null) {
                return performSwipe(
                    startX = targetEl.centerX,
                    startY = targetEl.centerY.coerceAtLeast(500f),
                    endX = targetEl.centerX,
                    endY = 120f,
                    durationMs = 260L
                )
            }
        }

        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY = dm.heightPixels * 0.60f
        val endY = dm.heightPixels * 0.14f
        val swiped = performSwipe(cx, startY, cx, endY, durationMs = 280L)
        delay(350)
        performGlobalAction(GLOBAL_ACTION_HOME)
        return swiped
    }

    private fun findNodeMatching(
        node: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        if (predicate(node)) return node
        for (i in 0 until node.childCount) {
            val found = findNodeMatching(node.getChild(i), predicate)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: AssistantAccessibilityService? = null
            private set

        val isConnected: Boolean
            get() = instance != null
    }
}
