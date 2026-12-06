package com.example.screenautomation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.slider.Slider
import com.google.android.material.switchmaterial.SwitchMaterial
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Layar utama. Semua kontrol (play/pause, slider) hanya bicara ke [ScrollController]
 * lewat [ScrollControllerRegistry]; tidak ada akses langsung ke AccessibilityService.
 *
 * ASUMSI: coroutine UI hidup antara onStart dan onStop, dan dibatalkan di onStop.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var statusDot: View
    private lateinit var tvServiceStatus: TextView
    private lateinit var tvServiceHint: TextView
    private lateinit var switchAutomation: SwitchMaterial
    private lateinit var switchFloating: SwitchMaterial
    private lateinit var btnPlayPause: FloatingActionButton
    private lateinit var tvState: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var sliderSpeed: Slider
    private lateinit var profilesContainer: LinearLayout
    private lateinit var tvProfilesEmpty: TextView
    private lateinit var themeGroup: MaterialButtonToggleGroup

    private var uiScope: CoroutineScope? = null
    private var controllerJob: Job? = null

    private var controller: ScrollController? = null
    private var lastState = ScrollState.IDLE
    private var lastSpeed = ScrollController.DEFAULT_SPEED
    private var updatingUi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferences.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        setUpListeners()
    }

    override fun onStart() {
        super.onStart()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        uiScope = scope
        scope.launch {
            ScrollControllerRegistry.controller.collect { current ->
                controllerJob?.cancel()
                controller = current
                render()
                controllerJob = scope.launch { observe(current) }
            }
        }
    }

    override fun onStop() {
        uiScope?.cancel()
        uiScope = null
        controllerJob = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshServiceStatus()
        refreshSwitches()
        renderProfiles()
        render()
    }

    private suspend fun observe(current: ScrollController?) {
        if (current == null) return
        coroutineScope {
            launch { current.state.collect { lastState = it; render() } }
            launch { current.speed.collect { lastSpeed = it; render() } }
        }
    }

    private fun bindViews() {
        statusDot = findViewById(R.id.status_dot)
        tvServiceStatus = findViewById(R.id.tv_service_status)
        tvServiceHint = findViewById(R.id.tv_service_hint)
        switchAutomation = findViewById(R.id.switch_automation)
        switchFloating = findViewById(R.id.switch_floating)
        btnPlayPause = findViewById(R.id.btn_play_pause)
        tvState = findViewById(R.id.tv_state)
        tvSpeed = findViewById(R.id.tv_speed)
        sliderSpeed = findViewById(R.id.slider_speed)
        profilesContainer = findViewById(R.id.profiles_container)
        tvProfilesEmpty = findViewById(R.id.tv_profiles_empty)
        themeGroup = findViewById(R.id.theme_group)
    }

    private fun setUpListeners() {
        findViewById<MaterialButton>(R.id.btn_open_settings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        switchAutomation.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            AutomationPreferences.setEnabled(this, checked)
            render()
        }
        switchFloating.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            AutomationPreferences.setFloatingEnabled(this, checked)
        }

        btnPlayPause.setOnClickListener { controller?.togglePlayPause() }

        sliderSpeed.addOnChangeListener { _, value, fromUser ->
            if (fromUser) controller?.setSpeed(value)
        }

        // Set pilihan awal SEBELUM memasang listener agar tidak memicu recreate().
        themeGroup.check(
            if (ThemePreferences.getTheme(this) == ThemePreferences.DARK) R.id.btn_theme_dark
            else R.id.btn_theme_light
        )
        themeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val theme = if (checkedId == R.id.btn_theme_dark) ThemePreferences.DARK else ThemePreferences.LIGHT
            if (theme != ThemePreferences.getTheme(this)) {
                ThemePreferences.setTheme(this, theme)
                recreate()
            }
        }
    }

    private fun refreshSwitches() {
        updatingUi = true
        switchAutomation.isChecked = AutomationPreferences.isEnabled(this)
        switchFloating.isChecked = AutomationPreferences.isFloatingEnabled(this)
        updatingUi = false
    }

    private fun refreshServiceStatus() {
        val active = isAccessibilityServiceEnabled()
        tvServiceStatus.setText(if (active) R.string.service_active else R.string.service_inactive)
        tvServiceHint.setText(if (active) R.string.service_hint_active else R.string.service_hint_inactive)
        statusDot.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (active) R.color.sa_ok else R.color.sa_bad)
        )
    }

    /** Menggambar ulang kontrol dari state terakhir. Satu-satunya tempat UI kontrol diubah. */
    private fun render() {
        val current = controller
        val enabled = AutomationPreferences.isEnabled(this)
        val usable = current != null && enabled

        btnPlayPause.isEnabled = usable
        btnPlayPause.alpha = if (usable) 1f else 0.4f
        sliderSpeed.isEnabled = current != null

        val playing = usable && (lastState == ScrollState.SCROLLING || lastState == ScrollState.COUNTDOWN)
        btnPlayPause.setImageResource(
            if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
        btnPlayPause.contentDescription = getString(if (playing) R.string.pause else R.string.play)

        tvState.setText(
            when {
                current == null -> R.string.service_required
                !enabled -> R.string.state_off
                else -> when (lastState) {
                    ScrollState.IDLE -> R.string.state_idle
                    ScrollState.COUNTDOWN -> R.string.state_countdown
                    ScrollState.SCROLLING -> R.string.state_scrolling
                    ScrollState.PAUSED -> R.string.state_paused
                    ScrollState.STOPPED -> R.string.state_stopped
                }
            }
        )

        tvSpeed.text = getString(R.string.speed_label, formatSpeed(lastSpeed))
        if (!sliderSpeed.isPressed) {
            // Slider hanya menerima nilai kelipatan 0.25 dalam 0.5..2.0.
            val snapped = ((lastSpeed * 4f).roundToInt() / 4f)
                .coerceIn(ScrollController.MIN_SPEED, ScrollController.MAX_SPEED)
            sliderSpeed.value = snapped
        }
    }

    private fun renderProfiles() {
        val store = AppProfileStore(this)
        val profiles = store.all().map { (pkg, speed) -> Triple(pkg, appLabel(pkg), speed) }
            .sortedBy { it.second.lowercase(Locale.ROOT) }

        profilesContainer.removeAllViews()
        tvProfilesEmpty.visibility = if (profiles.isEmpty()) View.VISIBLE else View.GONE

        for ((pkg, label, speed) in profiles) {
            val row = layoutInflater.inflate(R.layout.item_profile, profilesContainer, false)
            row.findViewById<TextView>(R.id.tv_profile_name).text = label
            row.findViewById<TextView>(R.id.tv_profile_speed).text = formatSpeed(speed)
            row.findViewById<ImageButton>(R.id.btn_profile_delete).setOnClickListener {
                store.remove(pkg)
                renderProfiles()
            }
            profilesContainer.addView(row)
        }
    }

    @Suppress("DEPRECATION")
    private fun appLabel(packageName: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (e: Exception) {
        // Android 11+ menyembunyikan paket lain tanpa izin khusus; tampilkan nama paket.
        packageName
    }

    private fun formatSpeed(speed: Float): String = String.format(Locale.US, "%.2fx", speed)

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo.serviceInfo
                serviceInfo.packageName == packageName &&
                    serviceInfo.name == MyAccessibilityService::class.java.name
            }
    }
}
