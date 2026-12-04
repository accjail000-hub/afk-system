package com.afksystem.agent

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Accessibility endpoint for user-authorized remote gestures.
 *
 * Remote commands are intentionally not accepted in this foundation build.
 * The authenticated control channel and gesture validation will be added
 * in a later implementation phase.
 */
class RemoteAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No event polling or screen-content inspection in the foundation build.
    }

    override fun onInterrupt() {
        // Nothing to interrupt until remote gesture handling is enabled.
    }
}
