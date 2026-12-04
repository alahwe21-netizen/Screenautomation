package com.example.screenautomation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.util.Locale

class MyAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "MyAccessibilityService"
        private const val AUTO_SCROLL_INTERVAL_MS = 15_000L
        private const val SWIPE_DURATION_MS = 450L
        private const val EVENT_THROTTLE_MS = 350L
        private const val AD_POLLING_INTERVAL_MS = 1_000L
        private const val MAX_AD_POLLING_DURATION_MS = 25_000L
        private const val TAP_TO_REVEAL_INTERVAL_MS = 5_000L
        private const val REVEAL_TAP_DURATION_MS = 50L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val smartSkipDetector = SmartSkipDetector()
    private lateinit var skipExecutor: SkipExecutor

    private var isServiceActive = false
    private var isGestureRunning = false
    private var lastEventScanTimestamp = 0L
    private var currentForegroundPackage: String? = null

    private var isAdSessionActive = false
    private var adSessionStartTimestamp = 0L
    private var lastRevealTapTimestamp = 0L
    private var adSessionPackageName: String? = null
    private var tapTopRightNext = true

    private val autoScrollRunnable = object : Runnable {
        override fun run() {
            if (!isServiceActive) return
            if (AutomationPreferences.isEnabled(this@MyAccessibilityService) &&
                AutomationPreferences.isAutoScrollEnabled(this@MyAccessibilityService) &&
                !isGestureRunning
            ) {
                performAutoScroll()
            }
            val intervalMs = AutomationPreferences.getScrollIntervalSeconds(this@MyAccessibilityService) * 1_000L
            mainHandler.postDelayed(this, intervalMs.coerceAtLeast(AUTO_SCROLL_INTERVAL_MS / 3))
        }
    }

    private val adPollingRunnable = object : Runnable {
        override fun run() {
            if (!isServiceActive || !isAdSessionActive) return
            if (!AutomationPreferences.isEnabled(this@MyAccessibilityService) ||
                !AutomationPreferences.isSkipDetectionEnabled(this@MyAccessibilityService)
            ) {
                endAdSession()
                return
            }

            val now = System.currentTimeMillis()
            if (now - adSessionStartTimestamp >= MAX_AD_POLLING_DURATION_MS) {
                Log.i(TAG, "Polling iklan mencapai batas waktu 25 detik. Mengakhiri sesi iklan.")
                endAdSession()
                return
            }

            runDetectionCycle(fromPolling = true)

            if (isAdSessionActive) {
                mainHandler.postDelayed(this, AD_POLLING_INTERVAL_MS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        skipExecutor = SkipExecutor(this)
        isServiceActive = true

        mainHandler.removeCallbacks(autoScrollRunnable)
        mainHandler.postDelayed(autoScrollRunnable, AUTO_SCROLL_INTERVAL_MS)
        Log.i(TAG, "Service terhubung. Auto-scroll aktif setiap 15 detik.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isServiceActive || event == null) return
        if (!AutomationPreferences.isEnabled(this) ||
            !AutomationPreferences.isSkipDetectionEnabled(this)
        ) return

        val eventPkg = event.packageName?.toString()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            currentForegroundPackage = eventPkg
        }
        if (!isTargetPackage(eventPkg)) return
        if (isKeyboardVisible()) return

        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastEventScanTimestamp < EVENT_THROTTLE_MS) return
        if (skipExecutor.isInCooldown(now)) return
        lastEventScanTimestamp = now

        runDetectionCycle(fromPolling = false)
    }

    override fun onInterrupt() {
        Log.w(TAG, "AccessibilityService diinterupsi.")
    }

    override fun onDestroy() {
        isServiceActive = false
        endAdSession()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun performAutoScroll() {
        if (!hasTargetWindowInForeground() || isKeyboardVisible()) return

        val (screenWidth, screenHeight) = getScreenSize()
        if (screenWidth <= 0 || screenHeight <= 0) return

        val startX = screenWidth * 0.5f
        val startY = screenHeight * 0.78f
        val endY = screenHeight * 0.22f

        val swipePath = Path().apply {
            moveTo(startX, startY)
            lineTo(startX, endY)
        }

        val stroke = GestureDescription.StrokeDescription(swipePath, 0L, SWIPE_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        isGestureRunning = true
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    isGestureRunning = false
                    Log.d(TAG, "Auto-scroll selesai.")
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    isGestureRunning = false
                    Log.w(TAG, "Auto-scroll dibatalkan.")
                }
            },
            null
        )

        if (!dispatched) {
            isGestureRunning = false
        }
    }

    private fun runDetectionCycle(fromPolling: Boolean) {
        val (screenWidth, screenHeight) = getScreenSize()
        if (screenWidth <= 0 || screenHeight <= 0) return

        val density = resources.displayMetrics.density
        val roots = collectRootNodes()
        if (roots.isEmpty()) return

        val visitedNodes = mutableListOf<AccessibilityNodeInfo>()
        try {
            visitedNodes.addAll(roots)
            val analysis = smartSkipDetector.analyzeScreen(
                roots = roots,
                visitedNodes = visitedNodes,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                density = density,
                detectionMode = AutomationPreferences.getDetectionMode(this)
            )

            if (isAdSessionActive &&
                adSessionPackageName != null &&
                analysis.activePackageName != null &&
                analysis.activePackageName != adSessionPackageName
            ) {
                Log.d(TAG, "Aplikasi aktif berubah. Menghentikan sesi pemantauan iklan.")
                endAdSession()
                return
            }

            val candidate = analysis.bestSkipCandidate
            val matchedLabel = candidate?.matchedLabel.orEmpty()
            val candidateNeedsAdContext = matchedLabel.equals("x", ignoreCase = true) ||
                matchedLabel in setOf("×", "✕", "✖")
            val hasAdContext = analysis.hasAdIndicator || analysis.hasCountdownSignal || analysis.isFullscreenVideoLike
            if (candidate != null && (!candidateNeedsAdContext || hasAdContext) && !skipExecutor.isInCooldown()) {
                Log.i(TAG, "Tombol Skip aktif ditemukan: '${candidate.matchedLabel}' (skor=${candidate.score})")
                skipExecutor.execute(candidate)
                endAdSession()
                return
            }

            val hasExplicitAdSignal = analysis.hasAdIndicator || analysis.hasCountdownSignal
            if (hasExplicitAdSignal) {
                if (!isAdSessionActive) {
                    startAdSession(analysis.activePackageName)
                }
            }

            if (isAdSessionActive && fromPolling) {
                val now = System.currentTimeMillis()
                val isVideoPlayingWithoutControls = analysis.isFullscreenVideoLike || (hasExplicitAdSignal && candidate == null)

                if (isVideoPlayingWithoutControls &&
                    !isGestureRunning &&
                    now - lastRevealTapTimestamp >= TAP_TO_REVEAL_INTERVAL_MS
                ) {
                    performTapToReveal(screenWidth, screenHeight)
                    lastRevealTapTimestamp = now
                }
            }
        } finally {
            recycleNodesIfNeeded(visitedNodes)
        }
    }

    private fun startAdSession(packageName: String?) {
        val now = System.currentTimeMillis()
        isAdSessionActive = true
        adSessionStartTimestamp = now
        lastRevealTapTimestamp = now
        adSessionPackageName = packageName
        tapTopRightNext = true

        mainHandler.removeCallbacks(adPollingRunnable)
        mainHandler.postDelayed(adPollingRunnable, AD_POLLING_INTERVAL_MS)
        Log.i(TAG, "Sesi iklan terdeteksi (pkg=$packageName). Memulai polling 1 detik (maks 25 detik).")
    }

    private fun endAdSession() {
        isAdSessionActive = false
        adSessionStartTimestamp = 0L
        lastRevealTapTimestamp = 0L
        adSessionPackageName = null
        mainHandler.removeCallbacks(adPollingRunnable)
    }

    private fun performTapToReveal(screenWidth: Int, screenHeight: Int) {
        val tapX = if (tapTopRightNext) screenWidth * 0.90f else screenWidth * 0.50f
        val tapY = if (tapTopRightNext) screenHeight * 0.08f else screenHeight * 0.50f
        tapTopRightNext = !tapTopRightNext

        val tapPath = Path().apply { moveTo(tapX, tapY) }
        val stroke = GestureDescription.StrokeDescription(tapPath, 0L, REVEAL_TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        isGestureRunning = true
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    isGestureRunning = false
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    isGestureRunning = false
                }
            },
            null
        )

        if (!dispatched) {
            isGestureRunning = false
        }
    }

    private fun isTargetPackage(packageName: String?): Boolean {
        return packageName != null &&
            packageName != this.packageName &&
            TargetAppPreferences.isSelected(this, packageName)
    }

    private fun hasTargetWindowInForeground(): Boolean {
        if (isTargetPackage(currentForegroundPackage)) return true
        val windowList = windows
        if (!windowList.isNullOrEmpty()) {
            return windowList.any { window ->
                isTargetPackage(window.root?.packageName?.toString())
            }
        }
        return isTargetPackage(rootInActiveWindow?.packageName?.toString())
    }

    private fun isKeyboardVisible(): Boolean {
        return windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
    }

    private fun collectRootNodes(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val windowList = windows
        if (!windowList.isNullOrEmpty()) {
            for (window in windowList) {
                val root = window.root ?: continue
                val pkg = root.packageName?.toString()
                if (isTargetPackage(pkg)) {
                    roots.add(root)
                } else {
                    recycleNodeIfNeeded(root)
                }
            }
        }
        if (roots.isEmpty()) {
            rootInActiveWindow?.let { root ->
                val pkg = root.packageName?.toString()
                if (isTargetPackage(pkg)) {
                    roots.add(root)
                } else {
                    recycleNodeIfNeeded(root)
                }
            }
        }
        return roots
    }

    private fun recycleNodeIfNeeded(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        } else {
            Unit
        }
    }

    private fun getScreenSize(): Pair<Int, Int> {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    private fun recycleNodesIfNeeded(nodes: List<AccessibilityNodeInfo>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        val seen = HashSet<Int>(nodes.size)
        for (node in nodes) {
            val identity = System.identityHashCode(node)
            if (seen.add(identity)) {
                @Suppress("DEPRECATION")
                runCatching { node.recycle() }
            }
        }
    }

    data class SkipCandidate(
        val clickableNode: AccessibilityNodeInfo,
        val bounds: Rect,
        val score: Int,
        val matchedLabel: String
    )

    data class ScreenAnalysis(
        val bestSkipCandidate: SkipCandidate?,
        val hasAdIndicator: Boolean,
        val hasCountdownSignal: Boolean,
        val isFullscreenVideoLike: Boolean,
        val activePackageName: String?
    )

    class SmartSkipDetector {
        companion object {
            const val HIGH_SCORE_THRESHOLD = 70
            private const val MAX_TRAVERSAL_DEPTH = 30
            private const val MAX_LABEL_LENGTH = 24
            private const val MAX_PARENT_CLIMB = 2

            private val PURE_SKIP_EXACT_REGEX = Regex("^(skip|lewati)$", RegexOption.IGNORE_CASE)
            private val PURE_SKIP_PHRASE_REGEX = Regex("^(skip\\s+ad|skip\\s+video|lewati\\s+iklan|tutup\\s+iklan|close\\s+ad)$", RegexOption.IGNORE_CASE)

            private val COUNTDOWN_PATTERNS = listOf(
                Regex("^\\d+\\s*(s|sec|secs|detik|d)?$", RegexOption.IGNORE_CASE),
                Regex("^\\d{1,2}:\\d{2}$"),
                Regex(".*\\b(in|dalam|after|setelah)\\s+\\d+.*", RegexOption.IGNORE_CASE),
                Regex(".*\\d+\\s*(s|sec|secs|detik)\\b.*", RegexOption.IGNORE_CASE),
                Regex(".*\\d+.*")
            )

            private val AD_INDICATOR_REGEX = Regex("\\b(ad|ads|iklan|sponsored|bersponsor|advertisement)\\b", RegexOption.IGNORE_CASE)
        }

        private class ScanAccumulator {
            var bestCandidate: SkipCandidate? = null
            var hasAdIndicator = false
            var hasCountdownSignal = false
            var hasFullscreenMediaContainer = false
            var visibleTextNodeCount = 0
            var activePackageName: String? = null
        }

        fun analyzeScreen(
            roots: List<AccessibilityNodeInfo>,
            visitedNodes: MutableList<AccessibilityNodeInfo>,
            screenWidth: Int,
            screenHeight: Int,
            density: Float,
            detectionMode: String
        ): ScreenAnalysis {
            val acc = ScanAccumulator()
            for (root in roots) {
                if (acc.activePackageName == null) {
                    acc.activePackageName = root.packageName?.toString()
                }
                traverseNode(root, 0, visitedNodes, screenWidth, screenHeight, density, detectionMode, acc)
            }

            val qualifiedCandidate = acc.bestCandidate?.takeIf { it.score >= HIGH_SCORE_THRESHOLD }
            val isFullscreenVideoLike = acc.hasFullscreenMediaContainer && acc.visibleTextNodeCount <= 2

            return ScreenAnalysis(
                bestSkipCandidate = qualifiedCandidate,
                hasAdIndicator = acc.hasAdIndicator,
                hasCountdownSignal = acc.hasCountdownSignal,
                isFullscreenVideoLike = isFullscreenVideoLike,
                activePackageName = acc.activePackageName
            )
        }

        private fun traverseNode(
            node: AccessibilityNodeInfo,
            depth: Int,
            visitedNodes: MutableList<AccessibilityNodeInfo>,
            screenWidth: Int,
            screenHeight: Int,
            density: Float,
            detectionMode: String,
            acc: ScanAccumulator
        ) {
            if (depth > MAX_TRAVERSAL_DEPTH) return
            inspectNode(node, visitedNodes, screenWidth, screenHeight, density, detectionMode, acc)

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i) ?: continue
                visitedNodes.add(child)
                traverseNode(child, depth + 1, visitedNodes, screenWidth, screenHeight, density, detectionMode, acc)
            }
        }

        private fun inspectNode(
            node: AccessibilityNodeInfo,
            visitedNodes: MutableList<AccessibilityNodeInfo>,
            screenWidth: Int,
            screenHeight: Int,
            density: Float,
            detectionMode: String,
            acc: ScanAccumulator
        ) {
            if (!node.isVisibleToUser) return
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.isEmpty || bounds.width() <= 0 || bounds.height() <= 0) return

            val textStr = node.text?.toString()?.trim().orEmpty()
            val descStr = node.contentDescription?.toString()?.trim().orEmpty()

            if (bounds.width() >= screenWidth * 0.85f && bounds.height() >= screenHeight * 0.65f) {
                val className = node.className?.toString().orEmpty()
                if (
                    className.contains("Video", true) ||
                    className.contains("Surface", true) ||
                    className.contains("Texture", true) ||
                    className.contains("WebView", true) ||
                    className.contains("FrameLayout", true) ||
                    className.contains("RelativeLayout", true)
                ) {
                    acc.hasFullscreenMediaContainer = true
                }
            }

            if (textStr.isNotEmpty()) acc.visibleTextNodeCount++
            if (containsAdIndicator(textStr) || containsAdIndicator(descStr)) acc.hasAdIndicator = true
            if (isCountdownText(textStr) || isCountdownText(descStr)) acc.hasCountdownSignal = true

            if (!node.isEnabled) return

            val candidate = evaluateSkipCandidate(
                node, textStr, descStr, bounds, visitedNodes, screenWidth, screenHeight, density, detectionMode
            )
            if (candidate != null) {
                val currentBest = acc.bestCandidate
                if (currentBest == null || candidate.score > currentBest.score) {
                    acc.bestCandidate = candidate
                }
            }
        }

        private fun containsAdIndicator(raw: String): Boolean {
            if (raw.isEmpty() || raw.length > 60) return false
            return AD_INDICATOR_REGEX.containsMatchIn(raw)
        }

        private fun isCountdownText(raw: String): Boolean {
            if (raw.isEmpty() || raw.length > 35) return false
            return COUNTDOWN_PATTERNS.any { it.matches(raw.trim().lowercase(Locale.ROOT)) }
        }

        private fun evaluateSkipCandidate(
            node: AccessibilityNodeInfo,
            textStr: String,
            descStr: String,
            bounds: Rect,
            visitedNodes: MutableList<AccessibilityNodeInfo>,
            screenWidth: Int,
            screenHeight: Int,
            density: Float,
            detectionMode: String
        ): SkipCandidate? {
            if (
                bounds.right <= 0 ||
                bounds.bottom <= 0 ||
                bounds.left >= screenWidth ||
                bounds.top >= screenHeight
            ) return null

            val labelResult = scorePureSkipLabel(textStr, descStr, detectionMode) ?: return null
            val safeDensity = if (density > 0f) density else 1f
            if (bounds.width() / safeDensity < 10f || bounds.height() / safeDensity < 10f) return null

            val clickableTarget = resolveClickableTarget(node, visitedNodes, screenWidth, screenHeight) ?: return null
            val targetBounds = Rect()
            clickableTarget.getBoundsInScreen(targetBounds)
            if (targetBounds.width() > screenWidth * 0.55f || targetBounds.height() > screenHeight * 0.25f ) return null

            var totalScore = labelResult.first
            val centerXRatio = targetBounds.centerX().toFloat() / screenWidth.toFloat()
            val centerYRatio = targetBounds.centerY().toFloat() / screenHeight.toFloat()
            if (centerXRatio >= 0.72f && centerYRatio <= 0.20f) totalScore += 40
            else if (centerXRatio >= 0.62f && centerYRatio <= 0.28f) totalScore += 30

            val targetWidthDp = targetBounds.width() / safeDensity
            val targetHeightDp = targetBounds.height() / safeDensity
            if (targetWidthDp <= 56f && targetHeightDp <= 56f) totalScore += 30
            else if (targetWidthDp <= 140f && targetHeightDp <= 72f) totalScore += 25

            totalScore += 15
            return if (totalScore >= HIGH_SCORE_THRESHOLD) {
                SkipCandidate(clickableTarget, targetBounds, totalScore, labelResult.second)
            } else {
                null
            }
        }

        private fun scorePureSkipLabel(textStr: String, descStr: String, detectionMode: String): Pair<Int, String>? {
            val labels = listOf(textStr, descStr).filter { it.isNotEmpty() }
            if (labels.isEmpty()) return null

            var bestScore = 0
            var bestLabel = ""
            for (raw in labels) {
                if (raw.length > MAX_LABEL_LENGTH || isCountdownText(raw)) continue
                val normalized = raw.trim()
                val score = when {
                    PURE_SKIP_EXACT_REGEX.matches(normalized) -> 45
                    PURE_SKIP_PHRASE_REGEX.matches(normalized) -> 35
                    detectionMode != AutomationPreferences.DETECTION_SAFE &&
                        Regex(".*\\b(skip|lewati|close|tutup)\\b.*", RegexOption.IGNORE_CASE).matches(normalized) -> 28
                    detectionMode == AutomationPreferences.DETECTION_SMART &&
                        Regex(".*\\b(dismiss|not now|nanti)\\b.*", RegexOption.IGNORE_CASE).matches(normalized) -> 24
                    else -> 0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestLabel = raw
                }
            }
            return if (bestScore > 0) bestScore to bestLabel else null
        }

        private fun resolveClickableTarget(
            node: AccessibilityNodeInfo,
            visitedNodes: MutableList<AccessibilityNodeInfo>,
            screenWidth: Int,
            screenHeight: Int
        ): AccessibilityNodeInfo? {
            if (isNodeClickable(node)) return node
            var current: AccessibilityNodeInfo? = node.parent
            var depth = 0
            while (current != null && depth < MAX_PARENT_CLIMB) {
                visitedNodes.add(current)
                if (current.isEnabled && isNodeClickable(current)) {
                    val parentBounds = Rect()
                    current.getBoundsInScreen(parentBounds)
                    if (
                        parentBounds.width() <= screenWidth * 0.55f &&
                        parentBounds.height() <= screenHeight * 0.25f
                    ) return current
                }
                current = current.parent
                depth++
            }
            return null
        }

        private fun isNodeClickable(node: AccessibilityNodeInfo): Boolean {
            return node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }
        }
    }

    class SkipExecutor(private val service: AccessibilityService) {
        companion object {
            private const val SKIP_COOLDOWN_MS = 2_500L
            private const val TAP_DURATION_MS = 50L
        }

        private var lastSkipTimestamp = 0L

        fun isInCooldown(now: Long = System.currentTimeMillis()): Boolean = now - lastSkipTimestamp < SKIP_COOLDOWN_MS

        fun execute(candidate: SkipCandidate) {
            lastSkipTimestamp = System.currentTimeMillis()
            if (candidate.clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Log.i(TAG, "Skip dieksekusi via ACTION_CLICK [${candidate.matchedLabel}].")
                return
            }
            dispatchTapAt(
                candidate.bounds.exactCenterX(),
                candidate.bounds.exactCenterY(),
                candidate.matchedLabel
            )
        }

        private fun dispatchTapAt(x: Float, y: Float, label: String) {
            val tapPath = Path().apply { moveTo(x, y) }
            val tapStroke = GestureDescription.StrokeDescription(tapPath, 0L, TAP_DURATION_MS)
            val gesture = GestureDescription.Builder().addStroke(tapStroke).build()

            val dispatched = service.dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        Log.i(TAG, "Skip dieksekusi via dispatchGesture tap di ($x, $y) [$label].")
                    }
                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        Log.w(TAG, "Tap skip dibatalkan di ($x, $y) [$label].")
                    }
                },
                null
            )

            if (!dispatched) {
                Log.w(TAG, "Gagal mengirim gesture tap skip di ($x, $y) [$label].")
            }
        }
    }
}
