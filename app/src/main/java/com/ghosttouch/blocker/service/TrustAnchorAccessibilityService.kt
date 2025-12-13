package com.ghosttouch.blocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent
import com.ghosttouch.blocker.utils.LogManager
import com.ghosttouch.blocker.utils.PreferencesManager

/**
 * Minimal AccessibilityService that exists solely to make our app's windows "trusted"
 * for Android 12+ touch pass-through rules.
 * 
 * Also used to detect and close the notification shade when blocking is active.
 */
class TrustAnchorAccessibilityService : AccessibilityService() {
    
    companion object {
        private const val TAG = "TrustAnchor"
        
        var isRunning = false
            private set
    }

    private lateinit var prefsManager: PreferencesManager
    
    override fun onServiceConnected() {
        super.onServiceConnected()
        prefsManager = PreferencesManager(this)
        
        // Configuration to listen for window state changes from System UI
        val info = AccessibilityServiceInfo()
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.flags = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        info.notificationTimeout = 100
        serviceInfo = info
        
        isRunning = true
        LogManager.i(TAG, "TrustAnchorAccessibilityService connected - monitoring for notification shade")
    }
    
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val packageName = event.packageName?.toString()
            val className = event.className?.toString()
            
            // Check if System UI (notification shade) is opening
            if (packageName == "com.android.systemui") {
                // Check if our service is enabled and blocking
                if (prefsManager.serviceEnabled) {
                    LogManager.d(TAG, "System UI window changed: $className - Attempting to dismiss notification shade")
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                    
                    // Also try closing system dialogs just in case
                    val intent = android.content.Intent(android.content.Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
                    sendBroadcast(intent)
                }
            }
        }
    }
    
    override fun onInterrupt() {
        LogManager.w(TAG, "Service interrupted")
    }
    
    override fun onUnbind(intent: android.content.Intent?): Boolean {
        isRunning = false
        LogManager.i(TAG, "Service unbound")
        return super.onUnbind(intent)
    }
}
