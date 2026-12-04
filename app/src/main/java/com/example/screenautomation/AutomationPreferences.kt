package com.example.screenautomation

import android.content.Context

object AutomationPreferences {
    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_AUTOMATION_ENABLED = "automation_enabled"
    private const val KEY_AUTO_SCROLL_ENABLED = "auto_scroll_enabled"
    private const val KEY_SKIP_DETECTION_ENABLED = "skip_detection_enabled"
    private const val KEY_SCROLL_INTERVAL_SECONDS = "scroll_interval_seconds"
    private const val KEY_DETECTION_MODE = "detection_mode"

    const val DETECTION_SAFE = "safe"
    const val DETECTION_NORMAL = "normal"
    const val DETECTION_SMART = "smart"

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

    fun getScrollIntervalSeconds(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SCROLL_INTERVAL_SECONDS, 15)
    }

    fun setScrollIntervalSeconds(context: Context, seconds: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SCROLL_INTERVAL_SECONDS, seconds.coerceIn(5, 60)).apply()
    }

    fun getDetectionMode(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DETECTION_MODE, DETECTION_SAFE) ?: DETECTION_SAFE
    }

    fun setDetectionMode(context: Context, mode: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_DETECTION_MODE, mode).apply()
    }
}
