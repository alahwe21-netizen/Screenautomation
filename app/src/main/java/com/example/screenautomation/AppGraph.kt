package com.example.screenautomation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Shared application dependencies. */
object AppGraph {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val accessibilityEngine = object : ScrollEngine {
        override suspend fun scrollStep(speed: Float): Boolean {
            return AutoScrollAccessibilityService.instance?.scrollStep(speed) ?: true
        }
    }

    /** The single shared controller used by UI and services. */
    val scrollController: ScrollController by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ScrollController(accessibilityEngine, scope)
    }
}
