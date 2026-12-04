package com.example.screenautomation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.navigation.NavigationView

class MainActivity : AppCompatActivity() {

    private lateinit var drawer: DrawerLayout
    private lateinit var tvPageTitle: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvInstruction: TextView
    private lateinit var tvTargetSummary: TextView
    private lateinit var automationSwitch: Switch
    private lateinit var autoScrollSwitch: Switch
    private lateinit var skipDetectionSwitch: Switch
    private var currentDescriptionRes = R.string.dashboard_description

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferences.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(createContentView())
    }

    private fun createContentView(): View {
        val density = resources.displayMetrics.density
        val paddingPx = (24 * density).toInt()
        val spacingPx = (16 * density).toInt()

        drawer = DrawerLayout(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(resolveColor(android.R.color.background_dark, android.R.color.white))
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 8, 16, 8)
        }
        val menuButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_sort_by_size)
            contentDescription = getString(R.string.open_menu)
            setOnClickListener { drawer.openDrawer(GravityCompat.START) }
        }
        tvPageTitle = TextView(this).apply {
            text = getString(R.string.dashboard)
            textSize = 21f
            setTextColor(resolveColor(android.R.color.primary_text_light, android.R.color.primary_text_dark))
            setPadding(8, 0, 0, 0)
        }
        toolbar.addView(menuButton, LinearLayout.LayoutParams(52, 52))
        toolbar.addView(tvPageTitle, LinearLayout.LayoutParams(0, 64, 1f))
        content.addView(toolbar)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        }
        tvStatus = TextView(this).apply { textSize = 20f; gravity = Gravity.CENTER }
        tvInstruction = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, spacingPx)
        }
        tvTargetSummary = TextView(this).apply {
            textSize = 14f
            setPadding(0, spacingPx, 0, spacingPx)
        }
        automationSwitch = Switch(this).apply {
            text = getString(R.string.automation_toggle_label)
            textSize = 16f
            isChecked = AutomationPreferences.isEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                AutomationPreferences.setEnabled(this@MainActivity, checked)
                AutomationWidgetProvider.refresh(this@MainActivity)
                updateAutomationText()
            }
        }
        autoScrollSwitch = Switch(this).apply {
            text = getString(R.string.auto_scroll_toggle)
            isChecked = AutomationPreferences.isAutoScrollEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                AutomationPreferences.setAutoScrollEnabled(this@MainActivity, checked)
            }
        }
        skipDetectionSwitch = Switch(this).apply {
            text = getString(R.string.skip_detection_toggle)
            isChecked = AutomationPreferences.isSkipDetectionEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                AutomationPreferences.setSkipDetectionEnabled(this@MainActivity, checked)
            }
        }
        val settingsButton = Button(this).apply {
            text = getString(R.string.open_accessibility_settings)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        body.addView(tvStatus)
        body.addView(tvInstruction, LinearLayout.LayoutParams(-1, -2))
        body.addView(tvTargetSummary, LinearLayout.LayoutParams(-1, -2))
        body.addView(automationSwitch)
        body.addView(autoScrollSwitch)
        body.addView(skipDetectionSwitch)
        body.addView(settingsButton)
        content.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val navigation = NavigationView(this).apply {
            inflateMenu(R.menu.drawer_menu)
            setNavigationItemSelectedListener { item ->
                when (item.itemId) {
                    R.id.nav_dashboard -> showDashboard()
                    R.id.nav_automation -> showAutomation()
                    R.id.nav_target_apps -> startActivity(Intent(this@MainActivity, TargetAppsActivity::class.java))
                    R.id.nav_theme -> showThemeDialog()
                    R.id.nav_help -> showInfo(R.string.help_title, R.string.help_text)
                    R.id.nav_about -> showInfo(R.string.about_title, R.string.about_text)
                }
                drawer.closeDrawer(GravityCompat.START)
                true
            }
        }
        drawer.addView(content, DrawerLayout.LayoutParams(-1, -1))
        drawer.addView(navigation, DrawerLayout.LayoutParams((300 * density).toInt(), -1).apply {
            gravity = GravityCompat.START
        })
        return drawer.also { showDashboard() }
    }

    override fun onResume() {
        super.onResume()
        if (::tvStatus.isInitialized) updateServiceStatusUi()
    }

    private fun showDashboard() {
        tvPageTitle.text = getString(R.string.dashboard)
        currentDescriptionRes = R.string.dashboard_description
        updateServiceStatusUi()
    }

    private fun showAutomation() {
        tvPageTitle.text = getString(R.string.automation)
        currentDescriptionRes = R.string.automation_description
        updateServiceStatusUi()
    }

    private fun showInfo(titleRes: Int, textRes: Int) {
        tvPageTitle.text = getString(titleRes)
        currentDescriptionRes = textRes
        updateServiceStatusUi()
    }

    private fun showThemeDialog() {
        val options = arrayOf(
            getString(R.string.theme_system),
            getString(R.string.theme_light),
            getString(R.string.theme_amoled)
        )
        val current = when (ThemePreferences.getTheme(this)) {
            ThemePreferences.LIGHT -> 1
            ThemePreferences.AMOLED -> 2
            else -> 0
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.theme_title)
            .setSingleChoiceItems(options, current) { dialog, which ->
                val theme = when (which) {
                    1 -> ThemePreferences.LIGHT
                    2 -> ThemePreferences.AMOLED
                    else -> ThemePreferences.SYSTEM
                }
                ThemePreferences.setTheme(this, theme)
                dialog.dismiss()
                recreate()
            }
            .show()
    }

    private fun updateServiceStatusUi() {
        val serviceEnabled = isAccessibilityServiceEnabled()
        tvStatus.text = if (serviceEnabled) getString(R.string.service_active) else getString(R.string.service_inactive)
        tvStatus.setTextColor(if (serviceEnabled) Color.rgb(46, 125, 50) else Color.rgb(198, 40, 40))
        automationSwitch.isChecked = AutomationPreferences.isEnabled(this)
        autoScrollSwitch.isChecked = AutomationPreferences.isAutoScrollEnabled(this)
        skipDetectionSwitch.isChecked = AutomationPreferences.isSkipDetectionEnabled(this)
        updateTargetSummary()
        updateAutomationText()
    }

    private fun updateTargetSummary() {
        val selected = TargetAppPreferences.getSelectedPackages(this)
        if (selected.isEmpty()) {
            tvTargetSummary.text = getString(R.string.no_target_apps_dashboard)
            return
        }
        val names = selected.mapNotNull { packageName ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() }
                .getOrNull()
        }.sorted()
        tvTargetSummary.text = getString(R.string.target_apps_dashboard, names.size, names.joinToString(", "))
    }

    private fun updateAutomationText() {
        val statusText = if (AutomationPreferences.isEnabled(this)) {
            getString(R.string.automation_is_on)
        } else {
            getString(R.string.automation_is_off)
        }
        tvInstruction.text = getString(currentDescriptionRes) + "\n\n" + statusText
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { info ->
            val serviceInfo = info.resolveInfo.serviceInfo
            serviceInfo.packageName == packageName && serviceInfo.name == MyAccessibilityService::class.java.name
        }
    }

    private fun resolveColor(lightColor: Int, darkColor: Int): Int {
        return if (resources.configuration.uiMode and 0x30 == 0x20) {
            getColor(darkColor)
        } else {
            getColor(lightColor)
        }
    }
}
