package com.phantomshield.app.utils

import android.content.Context
import android.content.SharedPreferences
import com.phantomshield.app.data.DeadZone

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences = 
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    
    companion object {
        private const val PREFS_NAME = "phantom_shield_prefs"
        private const val KEY_DEAD_ZONES = "dead_zones"
        private const val KEY_SERVICE_ENABLED = "service_enabled"
        private const val KEY_GHOST_TOUCH_THRESHOLD = "ghost_touch_threshold"
        private const val KEY_DETECTION_DURATION = "detection_duration"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_BLOCKING_MODE = "blocking_mode"
        private const val KEY_SHOW_OVERLAY_VISUAL = "show_overlay_visual"
        private const val KEY_SAMPLING_INTERVAL = "sampling_interval_ms"
        private const val KEY_SAMPLING_WINDOW = "sampling_window_ms"
        private const val KEY_STYLUS_TIMEOUT = "stylus_timeout_ms"
        private const val KEY_ENABLE_PERIODIC_SAMPLING = "enable_periodic_sampling"
        private const val KEY_GHOST_SCORE_THRESHOLD = "ghost_score_threshold"
        private const val KEY_AUTO_BLOCK = "auto_block_after_analysis"
        
        // Default values
        const val DEFAULT_GHOST_TOUCH_THRESHOLD = 100L // milliseconds
        const val DEFAULT_DETECTION_DURATION = 60 // seconds
        const val DEFAULT_SENSITIVITY = 5 // 1-10 scale
        const val DEFAULT_SAMPLING_INTERVAL = 800L // milliseconds - balanced
        const val DEFAULT_SAMPLING_WINDOW = 250L // milliseconds - good detection window
        const val DEFAULT_STYLUS_TIMEOUT = 3000L // milliseconds - 3 seconds of no stylus activity
        const val DEFAULT_GHOST_SCORE_THRESHOLD = 0.6f
    }
    
    // Dead Zones
    fun saveDeadZones(zones: List<DeadZone>) {
        prefs.edit().putString(KEY_DEAD_ZONES, DeadZone.listToJson(zones)).apply()
    }
    
    fun loadDeadZones(): List<DeadZone> {
        val json = prefs.getString(KEY_DEAD_ZONES, null) ?: return emptyList()
        return DeadZone.listFromJson(json)
    }
    
    fun clearDeadZones() {
        prefs.edit().remove(KEY_DEAD_ZONES).apply()
    }
    
    // Service state
    var serviceEnabled: Boolean
        get() = prefs.getBoolean(KEY_SERVICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE_ENABLED, value).apply()
    
    // Detection settings
    var ghostTouchThreshold: Long
        get() = prefs.getLong(KEY_GHOST_TOUCH_THRESHOLD, DEFAULT_GHOST_TOUCH_THRESHOLD)
        set(value) = prefs.edit().putLong(KEY_GHOST_TOUCH_THRESHOLD, value).apply()
    
    var detectionDuration: Int
        get() = prefs.getInt(KEY_DETECTION_DURATION, DEFAULT_DETECTION_DURATION)
        set(value) = prefs.edit().putInt(KEY_DETECTION_DURATION, value).apply()
    
    var sensitivity: Int
        get() = prefs.getInt(KEY_SENSITIVITY, DEFAULT_SENSITIVITY)
        set(value) = prefs.edit().putInt(KEY_SENSITIVITY, value.coerceIn(1, 10)).apply()
    
    // Blocking mode
    var blockingMode: String
        get() {
            val stored = prefs.getString(KEY_BLOCKING_MODE, null)
            // Migrate old modes to new modes
            return when (stored) {
                "OVERLAY_ZONES" -> "DYNAMIC_ZONES"
                "OVERLAY_GLOBAL" -> "STATIC_GLOBAL"
                "ACCESSIBILITY_ZONES" -> "DYNAMIC_ZONES"
                "ACCESSIBILITY_GLOBAL" -> "DYNAMIC_GLOBAL"
                null -> "DYNAMIC_ZONES" // Default for new installs
                else -> stored // Already using new mode names
            }
        }
        set(value) = prefs.edit().putString(KEY_BLOCKING_MODE, value).apply()
    
    // Show overlay visual (red color)
    var showOverlayVisual: Boolean
        get() = prefs.getBoolean(KEY_SHOW_OVERLAY_VISUAL, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_OVERLAY_VISUAL, value).apply()
    
    // Dynamic mode timing settings
    var samplingIntervalMs: Long
        get() = prefs.getLong(KEY_SAMPLING_INTERVAL, DEFAULT_SAMPLING_INTERVAL)
        set(value) = prefs.edit().putLong(KEY_SAMPLING_INTERVAL, value.coerceIn(100L, 2000L)).apply()
    
    var samplingWindowMs: Long
        get() = prefs.getLong(KEY_SAMPLING_WINDOW, DEFAULT_SAMPLING_WINDOW)
        set(value) = prefs.edit().putLong(KEY_SAMPLING_WINDOW, value.coerceIn(50L, 500L)).apply()
    
    var stylusTimeoutMs: Long
        get() = prefs.getLong(KEY_STYLUS_TIMEOUT, DEFAULT_STYLUS_TIMEOUT)
        set(value) = prefs.edit().putLong(KEY_STYLUS_TIMEOUT, value.coerceIn(1000L, 10000L)).apply()
    
    var enablePeriodicSampling: Boolean
        get() = prefs.getBoolean(KEY_ENABLE_PERIODIC_SAMPLING, false) // Default to timeout-only
        set(value) = prefs.edit().putBoolean(KEY_ENABLE_PERIODIC_SAMPLING, value).apply()
    
    // Ghost touch scoring: touches above this score are reported as ghost touches
    var ghostScoreThreshold: Float
        get() = prefs.getFloat(KEY_GHOST_SCORE_THRESHOLD, DEFAULT_GHOST_SCORE_THRESHOLD)
        set(value) = prefs.edit().putFloat(KEY_GHOST_SCORE_THRESHOLD, value.coerceIn(0.2f, 0.95f)).apply()

    /** Analyse at the end of a session and start blocking the deduced zones straight away. */
    var autoBlockAfterAnalysis: Boolean
        get() = prefs.getBoolean(KEY_AUTO_BLOCK, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_BLOCK, value).apply()

    // Clear all data
    fun clearAll() {
        prefs.edit().clear().apply()
    }
}

