package com.example.screenautomation

import android.content.Context

object AutomationPreferences {
    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_AUTOMATION_ENABLED = "automation_enabled"
    private const val KEY_AUTO_SCROLL_ENABLED = "auto_scroll_enabled"
    private const val KEY_SKIP_DETECTION_ENABLED = "skip_detection_enabled"

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTOMATION_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTOMATION_ENABLED, enabled)
            .apply()
    }

    fun isAutoScrollEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SCROLL_ENABLED, true)
    }

    fun setAutoScrollEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_SCROLL_ENABLED, enabled).apply()
    }

    fun isSkipDetectionEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SKIP_DETECTION_ENABLED, true)
    }

    fun setSkipDetectionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SKIP_DETECTION_ENABLED, enabled).apply()
    }
}
