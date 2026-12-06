// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Titik temu satu-satunya antara UI (Activity) dan [ScrollController] yang dibuat
 * service. UI tidak pernah menyentuh AccessibilityService; ia hanya mengambil
 * controller dari sini. Nilainya null saat service tidak berjalan.
 */
object ScrollControllerRegistry {
    private val _controller = MutableStateFlow<ScrollController?>(null)
    val controller: StateFlow<ScrollController?> = _controller.asStateFlow()

    fun publish(controller: ScrollController?) {
        _controller.value = controller
    }
}
