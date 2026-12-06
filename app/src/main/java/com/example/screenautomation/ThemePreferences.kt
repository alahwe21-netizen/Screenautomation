package com.example.screenautomation

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** Tema manual: putih (LIGHT) atau hitam (DARK). Tidak mengikuti sistem. */
object ThemePreferences {
    const val LIGHT = "light"
    const val DARK = "dark"

    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_THEME = "theme"
    private const val LEGACY_AMOLED = "amoled"

    /** Nilai lama ("system", "amoled") dipetakan: amoled -> DARK, sisanya -> LIGHT. */
    fun getTheme(context: Context): String {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME, LIGHT)
        return if (stored == DARK || stored == LEGACY_AMOLED) DARK else LIGHT
    }

    fun setTheme(context: Context, theme: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, theme).apply()
        applyMode(theme)
    }

    fun apply(context: Context) = applyMode(getTheme(context))

    private fun applyMode(theme: String) {
        AppCompatDelegate.setDefaultNightMode(
            if (theme == DARK) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }
}
