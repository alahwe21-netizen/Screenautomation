package com.example.screenautomation

import android.content.Context
import android.content.SharedPreferences

object AutomationPreferences {
    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_AUTOMATION_ENABLED = "automation_enabled"
    private const val KEY_FLOATING_ENABLED = "floating_enabled"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTOMATION_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTOMATION_ENABLED, enabled).apply()
    }

    fun isFloatingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FLOATING_ENABLED, true)

    fun setFloatingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FLOATING_ENABLED, enabled).apply()
    }

    /**
     * Memanggil [onChanged] saat status automation atau floating berubah.
     * ASUMSI: SharedPreferences hanya menyimpan referensi lemah ke listener, jadi
     * pemanggil WAJIB menyimpan objek yang dikembalikan sebagai field dan memanggil
     * [unregisterListener] saat selesai.
     */
    fun registerListener(
        context: Context,
        onChanged: () -> Unit
    ): SharedPreferences.OnSharedPreferenceChangeListener {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_AUTOMATION_ENABLED || key == KEY_FLOATING_ENABLED) onChanged()
        }
        prefs(context).registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun unregisterListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }
}
