package com.example.screenautomation

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Accessibility-backed scroll engine.
 *
 * This service only exposes one scroll step to [ScrollEngine]. Scheduling and
 * lifecycle control belong to the caller.
 */
class AutoScrollAccessibilityService : AccessibilityService(), ScrollEngine {

    companion object {
        var instance: AutoScrollAccessibilityService? = null
        var foregroundPackage: String? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val eventPackage = event.packageName?.toString()
            if (eventPackage != null && eventPackage != packageName) {
                foregroundPackage = eventPackage
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    override suspend fun scrollStep(speed: Float): Boolean {
        val scrollableNode = findScrollable(rootInActiveWindow) ?: return true
        return !scrollableNode.performAction(
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        )
    }

    private fun findScrollable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node

        for (index in 0 until node.childCount) {
            findScrollable(node.getChild(index))?.let { return it }
        }

        return null
    }

    override fun onInterrupt() {
        instance = null
    }
}
