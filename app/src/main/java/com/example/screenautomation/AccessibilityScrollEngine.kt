// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Implementasi [ScrollEngine] yang menggulir lewat gesture swipe pada [service].
 * Hanya kelas ini yang menyentuh AccessibilityService; kontrol lain cukup memakai
 * ScrollController.
 *
 * ASUMSI 1: satu langkah = swipe pendek ke atas (konten bergerak ke bawah). Jarak
 *   swipe = STEP_FRACTION * tinggi layar * speed. Nilai STEP_FRACTION dan
 *   STEP_DURATION_MS BELUM diuji di perangkat; swipe yang sangat pendek dan cepat
 *   bisa dibaca sebagai tap atau tidak menggulir di sebagian aplikasi. Perlu tuning.
 * ASUMSI 2: deteksi akhir konten BELUM ada. canRetrieveWindowContent sekarang false,
 *   jadi engine tidak bisa membaca layar. scrollStep selalu mengembalikan false
 *   sampai fitur itu dibuat (butuh izin dan keputusan terpisah).
 * ASUMSI 3: dispatchGesture() tidak punya API pembatalan. Jika Job dibatalkan saat
 *   gesture berjalan, gesture tetap selesai, tetapi hasilnya diabaikan.
 */
class AccessibilityScrollEngine(
    private val service: AccessibilityService
) : ScrollEngine {

    companion object {
        private const val STEP_FRACTION = 0.02f
        private const val STEP_DURATION_MS = 30L
        private const val START_Y_RATIO = 0.60f
    }

    /**
     * @throws IllegalStateException jika gesture ditolak sistem. ScrollController
     *   menangkapnya dan menghentikan sesi (STOPPED).
     */
    override suspend fun scrollStep(speed: Float): Boolean {
        val (width, height) = screenSize()
        if (width <= 0 || height <= 0) return false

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

        suspendCancellableCoroutine { cont ->
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    // Gesture dibatalkan sistem: anggap langkah selesai, lanjut iterasi berikut.
                    if (cont.isActive) cont.resume(Unit)
                }
            }
            val dispatched = service.dispatchGesture(gesture, callback, null)
            if (!dispatched && cont.isActive) {
                cont.resumeWith(Result.failure(IllegalStateException("dispatchGesture ditolak")))
            }
        }
        return false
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
