// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Satu-satunya pintu kontrol auto scroll. Kontrol lain (floating, tap, slider)
 * hanya boleh memanggil kelas ini, tidak langsung ke AccessibilityService.
 *
 * ASUMSI: fungsi publik boleh dipanggil dari thread mana pun; perubahan state
 * diserialkan dengan [lock]. Lifecycle [scope] dimiliki pemanggil. Membatalkan
 * [scope] ikut membatalkan loop; panggil [stop] dulu agar state menjadi STOPPED.
 */
class ScrollController(
    private val engine: ScrollEngine,
    private val scope: CoroutineScope
) {

    companion object {
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 2.0f
        const val DEFAULT_SPEED = 1.0f
        private const val BASE_INTERVAL_MS = 40f
    }

    private val lock = Any()

    private val _state = MutableStateFlow(ScrollState.IDLE)
    val state: StateFlow<ScrollState> = _state.asStateFlow()

    private val _speed = MutableStateFlow(DEFAULT_SPEED)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private var job: Job? = null

    /**
     * Mulai dari awal. Job lama (jika ada) dibatalkan.
     * @param countdownMs jeda sebelum scroll pertama; <= 0 berarti langsung menggulir.
     */
    fun start(countdownMs: Long) {
        synchronized(lock) {
            cancelJobLocked()
            // State diset SEBELUM launch: dispatcher seperti Main.immediate bisa
            // langsung menjalankan coroutine, dan state-nya tidak boleh tertimpa.
            _state.value = if (countdownMs > 0L) ScrollState.COUNTDOWN else ScrollState.SCROLLING
            job = scope.launch {
                if (countdownMs > 0L) {
                    delay(countdownMs)
                    // Jika sudah di-pause/stop saat hitung mundur, Job ini sudah dibatalkan
                    // dan delay() melempar CancellationException sebelum baris ini.
                    _state.compareAndSet(ScrollState.COUNTDOWN, ScrollState.SCROLLING)
                }
                runScrollLoop()
            }
        }
    }

    /**
     * Jeda: membatalkan Job. Hanya berlaku dari COUNTDOWN atau SCROLLING.
     * ASUMSI: jika dijeda saat COUNTDOWN, sisa hitung mundur hangus; [resume]
     * langsung menggulir tanpa hitung mundur.
     */
    fun pause() {
        synchronized(lock) {
            val current = _state.value
            if (current != ScrollState.COUNTDOWN && current != ScrollState.SCROLLING) return
            cancelJobLocked()
            _state.value = ScrollState.PAUSED
        }
    }

    /** Lanjut dari PAUSED dengan Job baru. Diabaikan jika state bukan PAUSED. */
    fun resume() {
        synchronized(lock) {
            if (_state.value != ScrollState.PAUSED) return
            cancelJobLocked()
            _state.value = ScrollState.SCROLLING
            job = scope.launch { runScrollLoop() }
        }
    }

    /** Berhenti total dan membatalkan Job. */
    fun stop() {
        synchronized(lock) {
            cancelJobLocked()
            _state.value = ScrollState.STOPPED
        }
    }

    /** Mengatur kecepatan; di-clamp ke [MIN_SPEED]..[MAX_SPEED]. Berlaku di iterasi berikutnya. */
    fun setSpeed(value: Float) {
        _speed.value = value.coerceIn(MIN_SPEED, MAX_SPEED)
    }

    /**
     * Toggle play/pause.
     * ASUMSI: dari IDLE atau STOPPED, toggle memulai ulang tanpa hitung mundur.
     */
    fun togglePlayPause() {
        when (_state.value) {
            ScrollState.COUNTDOWN, ScrollState.SCROLLING -> pause()
            ScrollState.PAUSED -> resume()
            ScrollState.IDLE, ScrollState.STOPPED -> start(0L)
        }
    }

    // Wajib dipanggil di dalam synchronized(lock).
    private fun cancelJobLocked() {
        job?.cancel()
        job = null
    }

    private suspend fun runScrollLoop() {
        try {
            while (true) {
                val reachedEnd = engine.scrollStep(_speed.value)
                // Jika Job dibatalkan (pause/stop) selama langkah berjalan, keluar
                // tanpa menyentuh state, supaya tidak menimpa PAUSED/STOPPED.
                currentCoroutineContext().ensureActive()
                if (reachedEnd) {
                    _state.compareAndSet(ScrollState.SCROLLING, ScrollState.STOPPED)
                    return
                }
                delay(intervalMs(_speed.value))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // ASUMSI: error dari engine dianggap fatal untuk sesi ini, sehingga berhenti
            // alih-alih menggantung di SCROLLING. Belum ada mekanisme pelaporan error.
            _state.compareAndSet(ScrollState.SCROLLING, ScrollState.STOPPED)
        }
    }

    private fun intervalMs(speed: Float): Long =
        (BASE_INTERVAL_MS / speed).toLong().coerceAtLeast(1L)
}
