package com.phantomshield.app.data

import android.view.MotionEvent

data class TouchEvent(
    val x: Float,
    val y: Float,
    val timestamp: Long,
    val toolType: Int,
    val deviceId: Int,
    val deviceName: String?,
    val action: Int
) {
    companion object {
        fun from(event: MotionEvent): TouchEvent {
            val pointerIndex = event.actionIndex
            return TouchEvent(
                x = event.getX(pointerIndex),
                y = event.getY(pointerIndex),
                timestamp = System.currentTimeMillis(),
                toolType = event.getToolType(pointerIndex),
                deviceId = event.deviceId,
                deviceName = try {
                    android.view.InputDevice.getDevice(event.deviceId)?.name
                } catch (e: Exception) {
                    null
                },
                action = event.action
            )
        }
    }
    
    fun isStylus(): Boolean {
        return toolType == MotionEvent.TOOL_TYPE_STYLUS
    }
    
    fun isFinger(): Boolean {
        return toolType == MotionEvent.TOOL_TYPE_FINGER
    }
    
    fun isVirtualDevice(): Boolean {
        // Check for scrcpy or virtual devices
        return deviceId == -1 || 
               deviceName?.contains("virtual", ignoreCase = true) == true ||
               deviceName?.contains("scrcpy", ignoreCase = true) == true
    }
    
    fun shouldBeBlocked(): Boolean {
        if (isVirtualDevice()) return false
        // Anything that is not a stylus/eraser is treated as a finger. Phantom touches are
        // frequently reported with TOOL_TYPE_UNKNOWN, and those used to slip through.
        return when (toolType) {
            MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> false
            else -> true
        }
    }
}

