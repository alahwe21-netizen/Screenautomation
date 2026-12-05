// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini),
// bukan com.kamu.autoscroll. Ganti baris package jika memang dimigrasi.
package com.example.screenautomation

/** Status siklus hidup auto scroll. */
enum class ScrollState {
    /** Belum pernah dijalankan. */
    IDLE,

    /** Menunggu hitung mundur sebelum scroll pertama. */
    COUNTDOWN,

    /** Sedang menggulir. */
    SCROLLING,

    /** Dijeda oleh pengguna; bisa dilanjutkan. */
    PAUSED,

    /** Berhenti (manual, atau karena mentok akhir konten). */
    STOPPED
}
