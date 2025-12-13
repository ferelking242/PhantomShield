package com.ghosttouch.blocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import com.ghosttouch.blocker.data.TouchEvent
import com.ghosttouch.blocker.utils.LogManager

/**
 * Minimal AccessibilityService for touch detection only.
 * Does NOT block touches - only observes and broadcasts type changes.
 * Used to detect when user switches from stylus to finger so overlay can flip back to blocking.
 */
class TouchDetectorAccessibilityService : AccessibilityService() {
    
    companion object {
        private const val TAG = "TouchDetector"
        const val ACTION_FINGER_DETECTED = "com.ghosttouch.blocker.FINGER_DETECTED"
        const val ACTION_STYLUS_DETECTED = "com.ghosttouch.blocker.STYLUS_DETECTED"
        
        var isRunning = false
            private set
    }
    
    override fun onServiceConnected() {
        super.onServiceConnected()
        
        LogManager.i(TAG, "TouchDetectorAccessibilityService connecting...")
        
        // Configure service to receive touch events
        val info = AccessibilityServiceInfo()
        info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.flags = AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE or
                    AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        info.notificationTimeout = 0
        serviceInfo = info
        
        isRunning = true
        LogManager.i(TAG, "TouchDetectorAccessibilityService connected - observing touch types")
        LogManager.i(TAG, "Service info configured with flags: ${info.flags}")
    }
    
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        
        LogManager.d(TAG, "onAccessibilityEvent: eventType=${event.eventType}, " +
                "type=${AccessibilityEvent.eventTypeToString(event.eventType)}")
        
        // Try to detect touches through accessibility events
        when (event.eventType) {
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> {
                LogManager.i(TAG, "Touch interaction started")
            }
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_END -> {
                LogManager.i(TAG, "Touch interaction ended")
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                LogManager.d(TAG, "View clicked event")
            }
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> {
                LogManager.d(TAG, "View long clicked event")
            }
        }
    }
    
    override fun onInterrupt() {
        LogManager.w(TAG, "Service interrupted")
    }
    
    override fun onUnbind(intent: Intent?): Boolean {
        isRunning = false
        LogManager.i(TAG, "Service unbound")
        return super.onUnbind(intent)
    }
    
    override fun onMotionEvent(event: MotionEvent) {
        super.onMotionEvent(event)
        
        LogManager.d(TAG, "onMotionEvent called: action=${event.action}, actionMasked=${event.actionMasked}")
        
        // Only process ACTION_DOWN to detect tool type changes
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            val touchEvent = TouchEvent.from(event)
            
            LogManager.i(TAG, "ACTION_DOWN detected: toolType=${touchEvent.toolType}, " +
                    "isStylus=${touchEvent.isStylus()}, " +
                    "isFinger=${touchEvent.isFinger()}, " +
                    "isVirtual=${touchEvent.isVirtualDevice()}")
            
            // Broadcast touch type to overlay service
            if (touchEvent.shouldBeBlocked()) {
                // Finger detected - tell overlay to become touchable (blocking mode)
                val intent = Intent(ACTION_FINGER_DETECTED)
                intent.putExtra("x", touchEvent.x)
                intent.putExtra("y", touchEvent.y)
                sendBroadcast(intent)
                LogManager.i(TAG, "Broadcasted: Finger detected at (${touchEvent.x}, ${touchEvent.y})")
            } else {
                // Stylus/virtual detected - overlay can stay in pass-through
                val intent = Intent(ACTION_STYLUS_DETECTED)
                intent.putExtra("x", touchEvent.x)
                intent.putExtra("y", touchEvent.y)
                intent.putExtra("isStylus", touchEvent.isStylus())
                sendBroadcast(intent)
                LogManager.i(TAG, "Broadcasted: ${if (touchEvent.isStylus()) "Stylus" else "Virtual"} detected at (${touchEvent.x}, ${touchEvent.y})")
            }
        }
    }
}

