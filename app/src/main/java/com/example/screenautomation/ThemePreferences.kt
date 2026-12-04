package com.example.screenautomation

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object ThemePreferences {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val AMOLED = "amoled"

    private const val PREFS_NAME = "screen_automation_preferences"
    private const val KEY_THEME = "theme"

    fun getTheme(context: Context): String = context
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_THEME, SYSTEM) ?: SYSTEM

    fun setTheme(context: Context, theme: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, theme).apply()
        AppCompatDelegate.setDefaultNightMode(
            when (theme) {
                LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    fun apply(context: Context) = setTheme(context, getTheme(context))
}
