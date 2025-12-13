package com.ghosttouch.blocker.utils

import android.content.Context
import com.ghosttouch.blocker.data.BlockingMode
import com.ghosttouch.blocker.service.TouchBlockerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Centralized application state manager using StateFlow for real-time updates
 */
class AppStateManager private constructor(private val context: Context) {
    
    companion object {
        @Volatile
        private var instance: AppStateManager? = null
        
        fun getInstance(context: Context): AppStateManager {
            return instance ?: synchronized(this) {
                instance ?: AppStateManager(context.applicationContext).also { instance = it }
            }
        }
    }
    
    private val prefsManager = PreferencesManager(context)
    
    data class AppState(
        val isServiceEnabled: Boolean = false,
        val isAccessibilityServiceConnected: Boolean = false, // Deprecated but kept for compatibility
        val isOverlayServiceRunning: Boolean = false,
        val blockingMode: BlockingMode = BlockingMode.DYNAMIC_ZONES,
        val deadZoneCount: Int = 0,
        val hasOverlayPermission: Boolean = false
    )
    
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()
    
    fun updateState() {
        val isOverlayRunning = TouchBlockerService.isRunning
        
        val hasOverlay = PermissionHelper.hasOverlayPermission(context)
        
        val mode = try {
            BlockingMode.valueOf(prefsManager.blockingMode)
        } catch (e: Exception) {
            BlockingMode.DYNAMIC_ZONES
        }
        
        val deadZones = prefsManager.loadDeadZones()
        
        _state.value = AppState(
            isServiceEnabled = prefsManager.serviceEnabled,
            isAccessibilityServiceConnected = false, // No longer used
            isOverlayServiceRunning = isOverlayRunning,
            blockingMode = mode,
            deadZoneCount = deadZones.size,
            hasOverlayPermission = hasOverlay
        )
        
        LogManager.d("AppStateManager", "State updated: ${_state.value}")
    }
    
    fun setServiceEnabled(enabled: Boolean) {
        prefsManager.serviceEnabled = enabled
        updateState()
    }
    
    fun setBlockingMode(mode: BlockingMode) {
        prefsManager.blockingMode = mode.name
        updateState()
    }
    
    fun getCurrentState(): AppState = _state.value
}

