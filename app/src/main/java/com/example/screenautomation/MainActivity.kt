package com.example.screenautomation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.navigation.NavigationView
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {

    private lateinit var drawer: DrawerLayout
    private lateinit var tvPageTitle: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvInstruction: TextView
    private lateinit var automationSwitch: SwitchMaterial

    private var currentDescriptionRes = R.string.dashboard_description
    private var showAutomationState = true

    private val onSwitchChanged = { _: android.widget.CompoundButton, checked: Boolean ->
        AutomationPreferences.setEnabled(this, checked)
        updateInstructionText()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferences.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(createContentView())
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun createContentView(): View {
        val padding = dp(24)
        val spacing = dp(16)

        drawer = DrawerLayout(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(themeColor(android.R.attr.colorBackground))
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(16), dp(8))
        }
        val menuButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_sort_by_size)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = getString(R.string.open_menu)
            setOnClickListener { drawer.openDrawer(GravityCompat.START) }
        }
        tvPageTitle = TextView(this).apply {
            text = getString(R.string.dashboard)
            textSize = 21f
            setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface))
            setPadding(dp(8), 0, 0, 0)
        }
        toolbar.addView(menuButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        toolbar.addView(
            tvPageTitle,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        content.addView(toolbar)

        val onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padding, padding, padding, padding)
        }
        tvStatus = TextView(this).apply {
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, spacing)
        }
        tvInstruction = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(onSurface)
            setPadding(0, 0, 0, spacing)
        }
        automationSwitch = SwitchMaterial(this).apply {
            text = getString(R.string.automation_toggle_label)
            textSize = 16f
            setTextColor(onSurface)
            setPadding(0, 0, 0, spacing)
        }
        val settingsButton = Button(this).apply {
            text = getString(R.string.open_accessibility_settings)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        body.addView(tvStatus, LinearLayout.LayoutParams(-1, -2))
        body.addView(tvInstruction, LinearLayout.LayoutParams(-1, -2))
        body.addView(automationSwitch, LinearLayout.LayoutParams(-2, -2))
        body.addView(settingsButton, LinearLayout.LayoutParams(-2, -2))
        content.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val navigation = NavigationView(this).apply {
            inflateMenu(R.menu.drawer_menu)
            setCheckedItem(R.id.nav_dashboard)
            setNavigationItemSelectedListener { item ->
                drawer.closeDrawer(GravityCompat.START)
                when (item.itemId) {
                    R.id.nav_dashboard -> {
                        showPage(R.string.dashboard, R.string.dashboard_description, true)
                        true
                    }
                    R.id.nav_automation -> {
                        showPage(R.string.automation, R.string.automation_description, true)
                        true
                    }
                    R.id.nav_help -> {
                        showPage(R.string.help_title, R.string.help_text, false)
                        true
                    }
                    R.id.nav_about -> {
                        showPage(R.string.about_title, R.string.about_text, false)
                        true
                    }
                    R.id.nav_theme -> {
                        // Dialog saja; jangan ubah item yang sedang terpilih.
                        showThemeDialog()
                        false
                    }
                    else -> false
                }
            }
        }
        drawer.addView(content, DrawerLayout.LayoutParams(-1, -1))
        drawer.addView(
            navigation,
            DrawerLayout.LayoutParams(dp(300), -1).apply { gravity = GravityCompat.START }
        )
        return drawer
    }

    private fun showPage(@StringRes titleRes: Int, @StringRes descriptionRes: Int, showState: Boolean) {
        tvPageTitle.text = getString(titleRes)
        currentDescriptionRes = descriptionRes
        showAutomationState = showState
        refreshUi()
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

    private fun refreshUi() {
        val serviceEnabled = isAccessibilityServiceEnabled()
        tvStatus.text = getString(if (serviceEnabled) R.string.service_active else R.string.service_inactive)
        tvStatus.setTextColor(if (serviceEnabled) Color.rgb(46, 125, 50) else Color.rgb(198, 40, 40))

        // Set tanpa memicu listener supaya tidak menulis ulang preferensi.
        automationSwitch.setOnCheckedChangeListener(null)
        automationSwitch.isChecked = AutomationPreferences.isEnabled(this)
        automationSwitch.setOnCheckedChangeListener(onSwitchChanged)
        automationSwitch.visibility = if (showAutomationState) View.VISIBLE else View.GONE

        updateInstructionText()
    }

    private fun updateInstructionText() {
        val description = getString(currentDescriptionRes)
        tvInstruction.text = if (showAutomationState) {
            val state = if (AutomationPreferences.isEnabled(this)) {
                R.string.automation_is_on
            } else {
                R.string.automation_is_off
            }
            description + "\n\n" + getString(state)
        } else {
            description
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo.serviceInfo
                serviceInfo.packageName == packageName &&
                    serviceInfo.name == MyAccessibilityService::class.java.name
            }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun themeColor(@AttrRes attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return if (typedValue.resourceId != 0) getColor(typedValue.resourceId) else typedValue.data
    }
}
