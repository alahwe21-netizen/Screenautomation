// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

/**
 * Pelaksana satu langkah scroll. Implementasi nyata (misalnya yang memakai
 * AccessibilityService) hidup di luar interface ini; ScrollController hanya
 * bicara lewat interface ini.
 */
interface ScrollEngine {

    /**
     * Menggulir satu langkah.
     *
     * Implementasi sebaiknya kooperatif terhadap pembatalan coroutine
     * (suspend yang bisa di-cancel) karena controller membatalkan Job saat pause/stop.
     *
     * @param speed kecepatan saat ini, sudah di-clamp controller ke 0.5f..2.0f.
     * @return `true` jika sudah mentok akhir konten (controller lalu berhenti),
     *         `false` jika masih ada konten untuk digulir.
     */
    suspend fun scrollStep(speed: Float): Boolean
}
