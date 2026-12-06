// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

import android.content.Context

/**
 * Profil per aplikasi, disimpan per packageName.
 * ASUMSI: profil saat ini hanya berisi kecepatan scroll. Aplikasi tanpa profil
 * memakai kecepatan bawaan ([ScrollController.DEFAULT_SPEED]).
 */
class AppProfileStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("screen_automation_profiles", Context.MODE_PRIVATE)

    fun getSpeed(packageName: String): Float? =
        if (prefs.contains(packageName)) prefs.getFloat(packageName, ScrollController.DEFAULT_SPEED) else null

    fun setSpeed(packageName: String, speed: Float) {
        prefs.edit().putFloat(packageName, speed).apply()
    }

    fun remove(packageName: String) {
        prefs.edit().remove(packageName).apply()
    }

    fun all(): Map<String, Float> =
        prefs.all.mapNotNull { (key, value) -> (value as? Float)?.let { key to it } }.toMap()
}
