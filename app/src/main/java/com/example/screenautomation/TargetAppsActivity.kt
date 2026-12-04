package com.example.screenautomation

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class TargetAppsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.target_apps)

        val density = resources.displayMetrics.density
        val padding = (20 * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        val description = TextView(this).apply {
            text = getString(R.string.target_apps_description)
            textSize = 15f
            setPadding(0, 0, 0, padding)
        }
        root.addView(description)

        val appsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(this).apply { addView(appsContainer) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

        if (apps.isEmpty()) {
            appsContainer.addView(TextView(this).apply {
                text = getString(R.string.no_target_apps)
                gravity = Gravity.CENTER
            })
        } else {
            apps.forEach { appInfo -> addAppRow(appsContainer, appInfo, density) }
        }
    }

    private fun addAppRow(container: LinearLayout, appInfo: ApplicationInfo, density: Float) {
        val packageName = appInfo.packageName
        val appName = appInfo.loadLabel(packageManager).toString()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (8 * density).toInt(), 0, (8 * density).toInt())
        }
        val toggle = Switch(this).apply {
            text = appName
            textSize = 16f
            isChecked = TargetAppPreferences.isSelected(this@TargetAppsActivity, packageName)
            setOnCheckedChangeListener { _, checked ->
                TargetAppPreferences.setSelected(this@TargetAppsActivity, packageName, checked)
            }
        }
        val packageLabel = TextView(this).apply {
            text = packageName
            textSize = 12f
            alpha = 0.65f
        }
        row.addView(toggle)
        row.addView(packageLabel)
        container.addView(row)
    }
}
