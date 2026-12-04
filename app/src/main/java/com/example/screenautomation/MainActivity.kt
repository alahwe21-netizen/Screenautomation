package com.example.screenautomation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvInstruction: TextView
    private lateinit var btnOpenSettings: Button
    private lateinit var automationSwitch: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        val paddingPx = (24 * density).toInt()
        val spacingPx = (16 * density).toInt()

        tvStatus = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, spacingPx)
        }

        tvInstruction = TextView(this).apply {
            text = "Accessibility Service harus tetap aktif. Gunakan toggle di bawah untuk menyalakan atau mematikan automasi."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, spacingPx * 2)
        }

        automationSwitch = Switch(this).apply {
            textSize = 16f
            text = getString(R.string.automation_toggle_label)
            isChecked = AutomationPreferences.isEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, isChecked ->
                AutomationPreferences.setEnabled(this@MainActivity, isChecked)
                AutomationWidgetProvider.refresh(this@MainActivity)
            }
        }

        btnOpenSettings = Button(this).apply {
            text = "Buka Pengaturan Aksesibilitas"
            setOnClickListener {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                startActivity(intent)
            }
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
            addView(tvStatus)
            addView(tvInstruction)
            addView(automationSwitch)
            addView(btnOpenSettings)
        }

        setContentView(rootLayout)
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatusUi()
    }

    private fun updateServiceStatusUi() {
        val enabled = isAccessibilityServiceEnabled()
        if (enabled) {
            tvStatus.text = "Status Layanan: AKTIF"
            tvStatus.setTextColor(Color.parseColor("#2E7D32"))
        } else {
            tvStatus.text = "Status Layanan: NONAKTIF"
            tvStatus.setTextColor(Color.parseColor("#C62828"))
        }
        if (::automationSwitch.isInitialized) {
            automationSwitch.isChecked = AutomationPreferences.isEnabled(this)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val accessibilityManager =
            getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = accessibilityManager.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )
        return enabledServices.any { info ->
            val serviceInfo = info.resolveInfo.serviceInfo
            serviceInfo.packageName == packageName &&
                serviceInfo.name == MyAccessibilityService::class.java.name
        }
    }
}
