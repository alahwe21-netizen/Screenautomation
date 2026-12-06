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
import kotlinx.coroutines.launch

/**
 * Host untuk auto scroll. Service tidak menggulir sendiri: ia merakit
 * [AccessibilityScrollEngine] + [ScrollController] + [FloatingControl], lalu
 * menyambungkannya ke preferensi, status layar, dan aplikasi yang sedang di depan.
 *
 * ASUMSI 1: aplikasi di depan dideteksi dari TYPE_WINDOW_STATE_CHANGED. Event dari
 *   aplikasi ini sendiri, System UI, dan keyboard (nama paket memuat "inputmethod")
 *   diabaikan; kecuali MainActivity, yang menandai "aplikasi sendiri di depan".
 * ASUMSI 2: di aplikasi sendiri, scroll tidak dijalankan dan kontrol melayang
 *   disembunyikan.
 * ASUMSI 3: kecepatan disimpan per aplikasi hanya jika berbeda dari nilai tersimpan
 *   atau bawaan; kecepatan bawaan (1.0x) menghapus profil.
 * ASUMSI 4: layar mati -> pause, layar menyala -> resume, hanya jika pause itu
 *   berasal dari layar mati (bukan pause manual pengguna).
 */
class MyAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "MyAccessibilityService"
        private const val SYSTEM_UI = "com.android.systemui"
    }

    private var scope: CoroutineScope? = null
    private var controller: ScrollController? = null
    private var floating: FloatingControl? = null
    private var profileStore: AppProfileStore? = null
    private var prefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var receiverRegistered = false

    private var foregroundPackage: String? = null
    private var foregroundAllowed = false
    private var lastEnabled: Boolean? = null
    private var pausedByScreen = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val current = controller ?: return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    val state = current.state.value
                    if (state == ScrollState.SCROLLING || state == ScrollState.COUNTDOWN) {
                        current.pause()
                        pausedByScreen = true
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (pausedByScreen) {
                        pausedByScreen = false
                        current.resume()
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        tearDown() // jaga-jaga jika terhubung ulang pada instance yang sama

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val newController = ScrollController(
            AccessibilityScrollEngine(this) { foregroundAllowed },
            newScope
        )
        scope = newScope
        controller = newController
        profileStore = AppProfileStore(this)
        floating = FloatingControl(this, newController, newScope)

        // Simpan kecepatan per aplikasi saat pengguna mengubahnya (slider / kontrol melayang).
        newScope.launch {
            newController.speed.collect { speed -> saveProfileIfChanged(speed) }
        }

        prefsListener = AutomationPreferences.registerListener(this) { applyPreferences() }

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

        ScrollControllerRegistry.publish(newController)
        applyPreferences()
        Log.i(TAG, "Service terhubung. Controller siap.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        when {
            pkg == packageName -> {
                if (event.className?.toString() == MainActivity::class.java.name) {
                    setForeground(null)
                }
            }
            pkg == SYSTEM_UI || pkg.contains("inputmethod", ignoreCase = true) -> Unit
            else -> setForeground(pkg)
        }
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

    /** [pkg] null berarti aplikasi ini sendiri yang di depan. */
    private fun setForeground(pkg: String?) {
        foregroundPackage = pkg
        foregroundAllowed = pkg != null
        if (pkg != null) {
            // Urutan penting: paket diset dulu agar kecepatan yang diterapkan tidak
            // tersimpan ke aplikasi sebelumnya.
            val speed = profileStore?.getSpeed(pkg) ?: ScrollController.DEFAULT_SPEED
            controller?.setSpeed(speed)
        }
        refreshFloating()
    }

    private fun saveProfileIfChanged(speed: Float) {
        val pkg = foregroundPackage ?: return
        val store = profileStore ?: return
        val known = store.getSpeed(pkg) ?: ScrollController.DEFAULT_SPEED
        if (speed == known) return
        if (speed == ScrollController.DEFAULT_SPEED) store.remove(pkg) else store.setSpeed(pkg, speed)
    }

    private fun applyPreferences() {
        val current = controller ?: return
        val enabled = AutomationPreferences.isEnabled(this)
        if (enabled != lastEnabled) {
            lastEnabled = enabled
            if (enabled) {
                val state = current.state.value
                if (state == ScrollState.IDLE || state == ScrollState.STOPPED) current.start(0L)
            } else {
                current.stop()
            }
        }
        refreshFloating()
    }

    private fun refreshFloating() {
        val show = AutomationPreferences.isEnabled(this) &&
            AutomationPreferences.isFloatingEnabled(this) &&
            foregroundAllowed
        if (show) floating?.show() else floating?.hide()
    }

    // Aman dipanggil berulang.
    private fun tearDown() {
        ScrollControllerRegistry.publish(null)

        prefsListener?.let { AutomationPreferences.unregisterListener(this, it) }
        prefsListener = null

        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }

        floating?.hide()
        floating = null
        controller?.stop()
        controller = null
        scope?.cancel()
        scope = null
        profileStore = null

        foregroundPackage = null
        foregroundAllowed = false
        lastEnabled = null
        pausedByScreen = false
    }
}
