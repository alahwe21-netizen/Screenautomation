package com.example.screenautomation

import android.content.Context

object TargetAppPreferences {
    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_TARGET_PACKAGES = "target_packages"

    fun getSelectedPackages(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_TARGET_PACKAGES, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    fun isSelected(context: Context, packageName: String): Boolean {
        return packageName in getSelectedPackages(context)
    }

    fun setSelected(context: Context, packageName: String, selected: Boolean) {
        val packages = getSelectedPackages(context).toMutableSet()
        if (selected) packages.add(packageName) else packages.remove(packageName)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_TARGET_PACKAGES, packages)
            .apply()
    }
}
