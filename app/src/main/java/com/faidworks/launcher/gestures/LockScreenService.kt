package com.faidworks.launcher.gestures

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Locks the screen. Android offers this to normal apps only through an accessibility service; the
 * older device admin way would disable fingerprint unlock. It reads nothing from the screen.
 */
class LockScreenService : AccessibilityService() {
    override fun onServiceConnected() {
        connected = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        connected = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        private var connected: LockScreenService? = null

        val isEnabled: Boolean get() = connected != null

        /** Returns false if the user has not turned the service on. */
        fun lock(): Boolean = connected?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
    }
}
