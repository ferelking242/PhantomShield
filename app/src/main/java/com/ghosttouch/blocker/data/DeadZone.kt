package com.ghosttouch.blocker.data

import android.content.res.Configuration
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.math.max
import kotlin.math.min

/**
 * DeadZone with orientation-specific coordinates
 * Each zone can have different positions for portrait and landscape
 */
data class DeadZone(
    val id: String,
    val leftPercent: Float,      // 0.0 to 1.0
    val topPercent: Float,        // 0.0 to 1.0
    val rightPercent: Float,      // 0.0 to 1.0
    val bottomPercent: Float,     // 0.0 to 1.0
    val blockAll: Boolean = false, // true = block all touches, false = block finger only
    val orientation: Int = Configuration.ORIENTATION_PORTRAIT // Orientation this zone was created in
) {
    /**
     * Check if absolute coordinates are within this zone
     */
    fun containsAbsolute(x: Float, y: Float, screenWidth: Int, screenHeight: Int): Boolean {
        val absLeft = leftPercent * screenWidth
        val absTop = topPercent * screenHeight
        val absRight = rightPercent * screenWidth
        val absBottom = bottomPercent * screenHeight
        return x >= absLeft && x <= absRight && y >= absTop && y <= absBottom
    }
    
    /**
     * Check if relative coordinates (0-1) are within this zone
     */
    fun contains(xPercent: Float, yPercent: Float): Boolean {
        return xPercent >= leftPercent && xPercent <= rightPercent && 
               yPercent >= topPercent && yPercent <= bottomPercent
    }
    
    /**
     * Convert to absolute pixel coordinates for rendering
     */
    fun toAbsoluteCoordinates(screenWidth: Int, screenHeight: Int): AbsoluteZone {
        return AbsoluteZone(
            left = leftPercent * screenWidth,
            top = topPercent * screenHeight,
            right = rightPercent * screenWidth,
            bottom = bottomPercent * screenHeight
        )
    }
    
    data class AbsoluteZone(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        fun getWidth(): Float = right - left
        fun getHeight(): Float = bottom - top
    }
    
    fun toJson(): String {
        return Gson().toJson(this)
    }
    
    companion object {
        fun fromJson(json: String): DeadZone? {
            return try {
                Gson().fromJson(json, DeadZone::class.java)
            } catch (e: Exception) {
                null
            }
        }
        
        fun listToJson(zones: List<DeadZone>): String {
            return Gson().toJson(zones)
        }
        
        fun listFromJson(json: String): List<DeadZone> {
            return try {
                val type = object : TypeToken<List<DeadZone>>() {}.type
                Gson().fromJson(json, type) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
        
        /**
         * Create zone from absolute pixel coordinates
         */
        fun fromAbsoluteCoordinates(
            x1: Float, 
            y1: Float, 
            x2: Float, 
            y2: Float,
            screenWidth: Int,
            screenHeight: Int,
            blockAll: Boolean = false,
            orientation: Int = Configuration.ORIENTATION_PORTRAIT
        ): DeadZone {
            val left = min(x1, x2)
            val top = min(y1, y2)
            val right = max(x1, x2)
            val bottom = max(y1, y2)
            
            return DeadZone(
                id = System.currentTimeMillis().toString(),
                leftPercent = left / screenWidth,
                topPercent = top / screenHeight,
                rightPercent = right / screenWidth,
                bottomPercent = bottom / screenHeight,
                blockAll = blockAll,
                orientation = orientation
            )
        }
        
        /**
         * Create zone from relative coordinates (0-1)
         */
        fun fromRelativeCoordinates(
            leftPercent: Float,
            topPercent: Float,
            rightPercent: Float,
            bottomPercent: Float,
            blockAll: Boolean = false
        ): DeadZone {
            return DeadZone(
                id = System.currentTimeMillis().toString(),
                leftPercent = leftPercent,
                topPercent = topPercent,
                rightPercent = rightPercent,
                bottomPercent = bottomPercent,
                blockAll = blockAll
            )
        }
    }
    
    fun getWidthPercent(): Float = rightPercent - leftPercent
    fun getHeightPercent(): Float = bottomPercent - topPercent
    fun getAreaPercent(): Float = getWidthPercent() * getHeightPercent()
    
    /**
     * Check if this zone applies to the current orientation
     */
    fun matchesOrientation(currentOrientation: Int): Boolean {
        return orientation == currentOrientation
    }
    
    fun getOrientationName(): String {
        return when (orientation) {
            Configuration.ORIENTATION_PORTRAIT -> "Portrait"
            Configuration.ORIENTATION_LANDSCAPE -> "Landscape"
            else -> "Unknown"
        }
    }
}

