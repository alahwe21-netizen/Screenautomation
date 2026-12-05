package com.example.screenautomation

import android.content.Context
import android.content.SharedPreferences

object AutomationPreferences {
    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_AUTOMATION_ENABLED = "automation_enabled"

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

    /**
     * Memanggil [onChanged] setiap status enabled berubah.
     * ASUMSI: SharedPreferences hanya menyimpan referensi lemah ke listener, jadi
     * pemanggil WAJIB menyimpan objek yang dikembalikan sebagai field, dan
     * memanggil [unregisterListener] saat selesai.
     */
    fun registerListener(
        context: Context,
        onChanged: (enabled: Boolean) -> Unit
    ): SharedPreferences.OnSharedPreferenceChangeListener {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_AUTOMATION_ENABLED) onChanged(isEnabled(context))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun unregisterListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(listener)
    }
}
