package com.soundos.dave.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class DaveAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No event stream needed; service is used only for explicit user-triggered global actions.
    }

    override fun onInterrupt() {
        // Nothing to interrupt.
    }

    override fun onDestroy() {
        instanceRef.clear()
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<DaveAccessibilityService> = WeakReference(null)

        fun isRunning(): Boolean = instanceRef.get() != null

        fun performHomeAction(): Boolean =
            instanceRef.get()?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false

        fun performPowerDialogAction(): Boolean =
            instanceRef.get()?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) ?: false
    }
}
