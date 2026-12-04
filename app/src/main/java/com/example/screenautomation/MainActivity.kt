package com.example.screenautomation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.navigation.NavigationView
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.appbar.MaterialToolbar

class MainActivity : AppCompatActivity() {

    private lateinit var drawer: DrawerLayout
    private lateinit var contentArea: LinearLayout
    private lateinit var toolbar: MaterialToolbar

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePreferences.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(createContentView())
    }

    private fun createContentView(): View {
        val density = resources.displayMetrics.density
        val drawerWidth = (304 * density).toInt()
        drawer = DrawerLayout(this)

        val contentRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.color.screen_background)
        }
        toolbar = MaterialToolbar(this).apply {
            title = getString(R.string.dashboard)
            setNavigationIcon(android.R.drawable.ic_menu_sort_by_size)
            setNavigationOnClickListener { drawer.openDrawer(GravityCompat.START) }
            elevation = 0f
        }
        contentRoot.addView(toolbar, LinearLayout.LayoutParams(-1, (64 * density).toInt()))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        contentArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (20 * density).toInt(), (20 * density).toInt(), (28 * density).toInt())
        }
        scroll.addView(contentArea)
        contentRoot.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val navigation = NavigationView(this).apply {
            inflateMenu(R.menu.drawer_menu)
            setBackgroundResource(R.color.screen_surface)
            setNavigationItemSelectedListener { item ->
                when (item.itemId) {
                    R.id.nav_dashboard -> showDashboard()
                    R.id.nav_automation -> showAutomation()
                    R.id.nav_target_apps -> startActivity(Intent(this@MainActivity, TargetAppsActivity::class.java))
                    R.id.nav_settings -> showSettings()
                    R.id.nav_help -> showInfo(R.string.help_title, R.string.help_text)
                    R.id.nav_about -> showInfo(R.string.about_title, R.string.about_text)
                }
                drawer.closeDrawer(GravityCompat.START)
                true
            }
        }

        drawer.addView(contentRoot, DrawerLayout.LayoutParams(-1, -1))
        drawer.addView(navigation, DrawerLayout.LayoutParams(drawerWidth, -1).apply { gravity = GravityCompat.START })
        showDashboard()
        return drawer
    }

    override fun onResume() {
        super.onResume()
        if (::contentArea.isInitialized && toolbar.title == getString(R.string.dashboard)) showDashboard()
    }

    private fun showDashboard() {
        toolbar.title = getString(R.string.dashboard)
        contentArea.removeAllViews()
        addHeading(getString(R.string.dashboard_greeting), getString(R.string.dashboard_description))
        addStatusCard()
        addTargetCard()
        addPrimaryAction(getString(R.string.open_accessibility_settings)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun showAutomation() {
        toolbar.title = getString(R.string.automation)
        contentArea.removeAllViews()
        addHeading(getString(R.string.automation_title), getString(R.string.automation_description))

        val master = addSwitchCard(
            getString(R.string.automation_toggle_label),
            getString(R.string.automation_master_hint),
            AutomationPreferences.isEnabled(this)
        ) { checked ->
            AutomationPreferences.setEnabled(this, checked)
            showMessage(if (checked) getString(R.string.automation_is_on) else getString(R.string.automation_is_off))
        }
        addSwitchCard(
            getString(R.string.auto_scroll_toggle),
            getString(R.string.auto_scroll_hint),
            AutomationPreferences.isAutoScrollEnabled(this)
        ) { checked ->
            AutomationPreferences.setAutoScrollEnabled(this, checked)
            showMessage(getString(if (checked) R.string.feature_enabled else R.string.feature_disabled))
        }
        addSwitchCard(
            getString(R.string.skip_detection_toggle),
            getString(R.string.skip_detection_hint),
            AutomationPreferences.isSkipDetectionEnabled(this)
        ) { checked ->
            AutomationPreferences.setSkipDetectionEnabled(this, checked)
            showMessage(getString(if (checked) R.string.feature_enabled else R.string.feature_disabled))
        }
        addPrimaryAction(getString(R.string.choose_target_apps)) {
            startActivity(Intent(this, TargetAppsActivity::class.java))
        }
        master.isEnabled = true
    }

    private fun showSettings() {
        toolbar.title = getString(R.string.settings_title)
        contentArea.removeAllViews()
        addHeading(getString(R.string.settings_title), getString(R.string.settings_description))
        addPrimaryAction(getString(R.string.theme_title)) { showThemeDialog() }
        addPrimaryAction(
            getString(R.string.scroll_interval_setting, AutomationPreferences.getScrollIntervalSeconds(this))
        ) { showScrollIntervalDialog() }
        addPrimaryAction(
            getString(R.string.detection_mode_setting, getDetectionModeLabel())
        ) { showDetectionModeDialog() }
        addPrimaryAction(getString(R.string.choose_target_apps)) {
            startActivity(Intent(this, TargetAppsActivity::class.java))
        }
        addPrimaryAction(getString(R.string.open_accessibility_settings)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        showMessage(getString(R.string.settings_ready))
    }

    private fun getDetectionModeLabel(): String {
        return when (AutomationPreferences.getDetectionMode(this)) {
            AutomationPreferences.DETECTION_NORMAL -> getString(R.string.detection_mode_normal)
            AutomationPreferences.DETECTION_SMART -> getString(R.string.detection_mode_smart)
            else -> getString(R.string.detection_mode_safe)
        }
    }

    private fun showScrollIntervalDialog() {
        val values = intArrayOf(5, 10, 15, 30, 60)
        val labels = values.map { getString(R.string.seconds_label, it) }.toTypedArray()
        val current = values.indexOf(AutomationPreferences.getScrollIntervalSeconds(this)).coerceAtLeast(0)
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.scroll_interval_title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                AutomationPreferences.setScrollIntervalSeconds(this, values[which])
                dialog.dismiss()
                showSettings()
            }.show()
    }

    private fun showDetectionModeDialog() {
        val labels = arrayOf(
            getString(R.string.detection_mode_safe),
            getString(R.string.detection_mode_normal),
            getString(R.string.detection_mode_smart)
        )
        val modes = arrayOf(
            AutomationPreferences.DETECTION_SAFE,
            AutomationPreferences.DETECTION_NORMAL,
            AutomationPreferences.DETECTION_SMART
        )
        val current = modes.indexOf(AutomationPreferences.getDetectionMode(this)).coerceAtLeast(0)
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.detection_mode_title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                AutomationPreferences.setDetectionMode(this, modes[which])
                dialog.dismiss()
                showSettings()
            }.show()
    }

    private fun showInfo(titleRes: Int, textRes: Int) {
        toolbar.title = getString(titleRes)
        contentArea.removeAllViews()
        addHeading(getString(titleRes), getString(textRes))
        showMessage(getString(R.string.page_opened))
    }

    private fun addHeading(title: String, description: String) {
        val titleView = TextView(this).apply {
            text = title
            textSize = 26f
            setTextColor(getColor(R.color.screen_text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val descriptionView = TextView(this).apply {
            text = description
            textSize = 15f
            setTextColor(getColor(R.color.screen_text_secondary))
            setPadding(0, 8, 0, 20)
        }
        contentArea.addView(titleView)
        contentArea.addView(descriptionView)
    }

    private fun addStatusCard() {
        val active = isAccessibilityServiceEnabled()
        val title = if (active) getString(R.string.service_active) else getString(R.string.service_inactive)
        val subtitle = if (active) getString(R.string.service_ready_hint) else getString(R.string.service_setup_hint)
        addCard(title, subtitle, if (active) R.color.screen_secondary else android.R.color.holo_red_dark)
    }

    private fun addTargetCard() {
        val selected = TargetAppPreferences.getSelectedPackages(this)
        val names = selected.mapNotNull { pkg ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
        }.sorted()
        val subtitle = if (names.isEmpty()) getString(R.string.no_target_apps_dashboard)
        else getString(R.string.target_apps_dashboard, names.size, names.joinToString(", "))
        addCard(getString(R.string.target_apps), subtitle, R.color.screen_primary)
    }

    private fun addCard(title: String, subtitle: String, accentColor: Int) {
        val card = MaterialCardView(this).apply {
            radius = 20f
            strokeWidth = 1
            strokeColor = getColor(R.color.screen_secondary)
            setCardBackgroundColor(getColor(R.color.screen_surface))
            setContentPadding(20, 18, 20, 18)
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val titleView = TextView(this).apply {
            text = title
            textSize = 17f
            setTextColor(getColor(R.color.screen_text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitleView = TextView(this).apply {
            text = subtitle
            textSize = 14f
            setTextColor(getColor(R.color.screen_text_secondary))
            setPadding(0, 8, 0, 0)
        }
        box.addView(titleView)
        box.addView(subtitleView)
        card.addView(box)
        contentArea.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 })
    }

    private fun addSwitchCard(title: String, subtitle: String, checked: Boolean, onChanged: (Boolean) -> Unit): SwitchMaterial {
        val card = MaterialCardView(this).apply {
            radius = 20f
            strokeWidth = 1
            strokeColor = getColor(R.color.screen_secondary)
            setCardBackgroundColor(getColor(R.color.screen_surface))
            setContentPadding(16, 10, 16, 10)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(getColor(R.color.screen_text_primary))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitleView = TextView(this).apply {
            text = subtitle
            textSize = 13f
            setTextColor(getColor(R.color.screen_text_secondary))
        }
        texts.addView(titleView)
        texts.addView(subtitleView)
        val toggle = SwitchMaterial(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChanged(value) }
        }
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(toggle, LinearLayout.LayoutParams(-2, -2))
        card.addView(row)
        contentArea.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 })
        return toggle
    }

    private fun addPrimaryAction(label: String, action: () -> Unit) {
        val button = MaterialButton(this).apply {
            text = label
            setOnClickListener { action() }
        }
        contentArea.addView(button, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })
    }

    private fun showMessage(message: String) {
        if (::contentArea.isInitialized) Snackbar.make(contentArea, message, Snackbar.LENGTH_SHORT).show()
    }

    private fun showThemeDialog() {
        val options = arrayOf(getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_amoled))
        val current = when (ThemePreferences.getTheme(this)) {
            ThemePreferences.LIGHT -> 1
            ThemePreferences.AMOLED -> 2
            else -> 0
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(R.string.theme_title)
            .setSingleChoiceItems(options, current) { dialog, which ->
                ThemePreferences.setTheme(this, when (which) {
                    1 -> ThemePreferences.LIGHT
                    2 -> ThemePreferences.AMOLED
                    else -> ThemePreferences.SYSTEM
                })
                dialog.dismiss()
                recreate()
            }.show()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { info ->
            val serviceInfo = info.resolveInfo.serviceInfo
            serviceInfo.packageName == packageName && serviceInfo.name == MyAccessibilityService::class.java.name
        }
    }
}
