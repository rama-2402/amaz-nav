package com.amazfitnav.companion

import android.os.Handler
import android.os.Looper

object NavigationUpdates {
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<(NavigationState?, String) -> Unit>()
    var latest: NavigationState? = null
        private set
    var status: String = "Choose a destination to begin"
        private set

    fun observe(listener: (NavigationState?, String) -> Unit) {
        listeners.add(listener)
        listener(latest, status)
    }

    fun remove(listener: (NavigationState?, String) -> Unit) {
        listeners.remove(listener)
    }

    fun update(state: NavigationState?, message: String) {
        main.post {
            latest = state
            status = message
            listeners.toList().forEach { it(state, message) }
        }
    }
}
