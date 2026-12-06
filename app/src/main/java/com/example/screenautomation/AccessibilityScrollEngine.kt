// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Implementasi [ScrollEngine] berbasis gesture swipe + deteksi akhir daftar dasar.
 * Hanya kelas ini yang menyentuh AccessibilityService untuk menggulir.
 *
 * Perbaikan dari versi sebelumnya: swipe lama (2% layar, 30 ms) dibaca sistem
 * sebagai TAP sehingga menekan tombol di bawah jari (mis. ikon pencarian). Sekarang
 * satu langkah adalah DRAG sungguhan: jarak = 6% tinggi layar x speed (minimal 3%,
 * jauh di atas batas touch slop) selama 400 ms.
 *
 * ASUMSI 1: nilai STEP_FRACTION / STEP_DURATION_MS belum diuji di banyak perangkat.
 *   Setelah drag dilepas, sebagian aplikasi menambah sedikit momentum (fling).
 * ASUMSI 2 (deteksi akhir dasar): node scrollable terbesar di layar dianggap daftar
 *   utama. Jika node itu TIDAK lagi punya aksi SCROLL_FORWARD pada 2 pengecekan
 *   berurutan (tiap 4 langkah), dianggap sudah mentok. Daftar yang tidak
 *   mengekspos aksi scroll dengan benar bisa salah terdeteksi; feed tak terbatas yang
 *   sedang memuat bisa berhenti lebih awal.
 * ASUMSI 3: node tidak di-recycle manual (deprecated sejak API 33; di API lama hanya
 *   mengurangi reuse objek, bukan kebocoran).
 * ASUMSI 4: dispatchGesture() tidak bisa dibatalkan; jika Job dibatalkan saat drag,
 *   drag tetap selesai dan hasilnya diabaikan.
 *
 * @param isTargetAllowed false saat aplikasi di depan adalah aplikasi ini sendiri;
 *   engine tidak menggulir dan hanya menunggu.
 */
class AccessibilityScrollEngine(
    private val service: AccessibilityService,
    private val isTargetAllowed: () -> Boolean
) : ScrollEngine {

    companion object {
        private const val STEP_FRACTION = 0.06f
        private const val STEP_DURATION_MS = 400L
        private const val START_Y_RATIO = 0.70f
        private const val IDLE_POLL_MS = 250L
        private const val END_CHECK_EVERY_STEPS = 4
        private const val END_CONFIRMATIONS = 2
        private const val MAX_NODES = 600
    }

    private var stepCount = 0
    private var endStreak = 0

    /**
     * @throws IllegalStateException jika gesture ditolak sistem; ScrollController
     *   menangkapnya dan menghentikan sesi.
     */
    override suspend fun scrollStep(speed: Float): Boolean {
        if (!isTargetAllowed()) {
            stepCount = 0
            endStreak = 0
            delay(IDLE_POLL_MS)
            return false
        }

        stepCount++
        if (stepCount % END_CHECK_EVERY_STEPS == 0) {
            val atEnd = withContext(Dispatchers.Default) { isAtEnd() }
            endStreak = if (atEnd) endStreak + 1 else 0
            if (endStreak >= END_CONFIRMATIONS) {
                stepCount = 0
                endStreak = 0
                return true
            }
        }

        swipe(speed)
        return false
    }

    private suspend fun swipe(speed: Float) {
        val (width, height) = screenSize()
        if (width <= 0 || height <= 0) return

        val startX = width * 0.5f
        val startY = height * START_Y_RATIO
        val endY = startY - height * STEP_FRACTION * speed

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(startX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, STEP_DURATION_MS))
            .build()

        suspendCancellableCoroutine<Unit> { cont ->
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    // Dibatalkan sistem (mis. pengguna menyentuh layar): lanjut iterasi berikut.
                    if (cont.isActive) cont.resume(Unit)
                }
            }
            val dispatched = service.dispatchGesture(gesture, callback, null)
            if (!dispatched && cont.isActive) {
                cont.resumeWith(Result.failure(IllegalStateException("dispatchGesture ditolak")))
            }
        }
    }

    private fun isAtEnd(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val list = findLargestScrollable(root) ?: return false
        return list.actionList.none { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }
    }

    private fun findLargestScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        val rect = Rect()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (node.isScrollable && node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                val area = rect.width().toLong() * rect.height().toLong()
                if (area > bestArea) {
                    best = node
                    bestArea = area
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return best
    }

    private fun screenSize(): Pair<Int, Int> {
        val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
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
}
