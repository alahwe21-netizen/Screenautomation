package com.example.screenautomation

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Host untuk auto scroll. Service ini tidak menggulir sendiri: ia merakit
 * [AccessibilityScrollEngine] + [ScrollController] dan menyambungkannya ke
 * preferensi "Automation ON/OFF" dan status layar.
 *
 * ASUMSI 1: perilaku berubah dari "satu swipe besar tiap 15 detik" menjadi scroll
 *   kontinu berlangkah kecil (interval 40 / speed ms). Kecepatan default 1.0f dan
 *   belum disimpan; belum ada UI untuk mengubahnya.
 * ASUMSI 2: layar mati -> pause, layar menyala -> resume (hanya jika automation
 *   masih ON). Belum ada UI pause manual, jadi dua sumber pause tidak bertabrakan.
 * ASUMSI 3: Controller hanya dikontrol dari sini. Kontrol lain nanti harus lewat
 *   ScrollController, bukan lewat service.
 */
class MyAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "MyAccessibilityService"
    }

    private var scope: CoroutineScope? = null
    private var controller: ScrollController? = null
    private var prefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> controller?.pause()
                Intent.ACTION_SCREEN_ON -> if (AutomationPreferences.isEnabled(this@MyAccessibilityService)) {
                    controller?.resume()
                }
            }
        }
    }
    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        tearDown() // jaga-jaga jika terhubung ulang pada instance yang sama

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val newController = ScrollController(AccessibilityScrollEngine(this), newScope)
        scope = newScope
        controller = newController

        prefsListener = AutomationPreferences.registerListener(this) { enabled ->
            applyEnabled(enabled)
        }

        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true

        applyEnabled(AutomationPreferences.isEnabled(this))
        Log.i(TAG, "Service terhubung. Controller siap.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Tidak dipakai: service hanya mengirim gesture, tidak membaca event.
    }

    override fun onInterrupt() {
        Log.w(TAG, "AccessibilityService diinterupsi.")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    private fun applyEnabled(enabled: Boolean) {
        val current = controller ?: return
        if (enabled) current.start(0L) else current.stop()
    }

    // Aman dipanggil berulang.
    private fun tearDown() {
        prefsListener?.let { AutomationPreferences.unregisterListener(this, it) }
        prefsListener = null

        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }

        controller?.stop()
        controller = null
        scope?.cancel()
        scope = null
    }
}
