package com.phantomshield.app.service

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.phantomshield.app.R
import com.phantomshield.app.data.BlockingMode
import com.phantomshield.app.data.DeadZone
import com.phantomshield.app.data.TouchEvent
import com.phantomshield.app.ui.MainActivityCompose
import com.phantomshield.app.utils.LogManager
import com.phantomshield.app.utils.PreferencesManager

class TouchBlockerService : Service() {
    
    private lateinit var windowManager: WindowManager
    private val overlayViews = mutableListOf<View>()
    private val overlayParams = mutableListOf<WindowManager.LayoutParams>()
    private lateinit var prefsManager: PreferencesManager
    private var isBlocking = true
    private var deadZones = mutableListOf<DeadZone>()
    private var screenWidth = 0
    private var screenHeight = 0
    private var isDynamicMode = false
    private val handler = Handler(Looper.getMainLooper())
    private var samplingRunnable: Runnable? = null
    private var isInPassThroughMode = false
    private var lastSampleTime = 0L
    private var lastDetectedTouchType: TouchType = TouchType.UNKNOWN
    private var lastTouchWasStylus = false
    private var lastStylusActivityTime = 0L
    private var stylusTimeoutRunnable: Runnable? = null
    
    enum class TouchType {
        FINGER,
        STYLUS,
        UNKNOWN
    }
    
    companion object {
        private const val TAG = "TouchBlockerService"
        const val ACTION_START = "com.phantomshield.app.START"
        const val ACTION_STOP = "com.phantomshield.app.STOP"
        const val ACTION_ENABLE = "com.phantomshield.app.ENABLE"
        const val ACTION_DISABLE = "com.phantomshield.app.DISABLE"
        const val ACTION_TOGGLE = "com.phantomshield.app.TOGGLE"
        const val ACTION_RELOAD_ZONES = "com.phantomshield.app.RELOAD_ZONES"
        const val ACTION_RELOAD_SETTINGS = "com.phantomshield.app.RELOAD_SETTINGS"
        const val BROADCAST_STATE_CHANGED = "com.phantomshield.app.SERVICE_STATE_CHANGED"
        
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "touch_blocker_channel"
        
        var isRunning = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, TouchBlockerService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TouchBlockerService::class.java))
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        LogManager.i(TAG, "TouchBlockerService onCreate")
        prefsManager = PreferencesManager(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        updateScreenDimensions()
        createNotificationChannel()
        loadDeadZones()
        // A running monitor owns the screen with its own overlay; drop it before blocking.
        if (com.phantomshield.app.monitor.TouchMonitor.isRunning) {
            stopService(Intent(this, TouchMonitorService::class.java))
        }
        recreateOverlays()
        
        isRunning = true
        com.phantomshield.app.utils.AppStateManager.getInstance(this).updateState()
        broadcastStateChanged()
    }
    
    
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        LogManager.i(TAG, "Configuration changed - orientation: ${newConfig.orientation}")
        updateScreenDimensions()
        recreateOverlays()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                isBlocking = true
                prefsManager.serviceEnabled = true
                recreateOverlays()
                updateNotification()
                broadcastStateChanged()
                LogManager.i(TAG, "Service STARTED")
            }
            ACTION_STOP -> {
                LogManager.i(TAG, "Service STOPPING")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ENABLE -> {
                isBlocking = true
                prefsManager.serviceEnabled = true
                recreateOverlays()
                updateNotification()
                broadcastStateChanged()
                LogManager.i(TAG, "Service ENABLED")
            }
            ACTION_DISABLE -> {
                isBlocking = false
                prefsManager.serviceEnabled = false
                recreateOverlays()
                updateNotification()
                broadcastStateChanged()
                LogManager.i(TAG, "Service DISABLED")
            }
            ACTION_TOGGLE -> {
                isBlocking = !isBlocking
                prefsManager.serviceEnabled = isBlocking
                recreateOverlays()
                updateNotification()
                broadcastStateChanged()
                LogManager.i(TAG, "Service TOGGLED to: $isBlocking")
            }
            ACTION_RELOAD_ZONES -> {
                loadDeadZones()
                recreateOverlays()
                LogManager.i(TAG, "Zones RELOADED")
            }
            ACTION_RELOAD_SETTINGS -> {
                loadDeadZones()
                recreateOverlays()
                LogManager.i(TAG, "Settings RELOADED - overlays recreated")
            }
        }
        
        startForeground(NOTIFICATION_ID, createNotification())
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        stopPeriodicSampling()
        stopStylusTimeout()
        try {
            for (view in overlayViews) {
                windowManager.removeView(view)
            }
            overlayViews.clear()
            overlayParams.clear()
        } catch (e: Exception) {
            LogManager.e(TAG, "Error removing overlays", e)
        }
        isRunning = false
        prefsManager.serviceEnabled = false
        com.phantomshield.app.utils.AppStateManager.getInstance(this).updateState()
        broadcastStateChanged()
        LogManager.i(TAG, "Service destroyed")
    }
    
    private fun updateScreenDimensions() {
        val display: Display = windowManager.defaultDisplay
        val size = Point()
        display.getRealSize(size)
        val oldWidth = screenWidth
        val oldHeight = screenHeight
        screenWidth = size.x
        screenHeight = size.y
        
        if (oldWidth != screenWidth || oldHeight != screenHeight) {
            LogManager.i(TAG, "Screen dimensions changed: ${oldWidth}x${oldHeight} -> ${screenWidth}x${screenHeight}")
        } else {
            LogManager.d(TAG, "Screen dimensions: ${screenWidth}x${screenHeight}")
        }
    }
    
    private fun recreateOverlays() {
        // Remove existing overlays
        for (view in overlayViews) {
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                LogManager.e(TAG, "Error removing overlay", e)
            }
        }
        overlayViews.clear()
        overlayParams.clear()
        
        if (!isBlocking) {
            LogManager.d(TAG, "Blocking disabled - no overlays created")
            return
        }
        
        // Get current blocking mode
        val mode = try {
            BlockingMode.valueOf(prefsManager.blockingMode)
        } catch (e: Exception) {
            BlockingMode.DYNAMIC_ZONES
        }
        
        // Track if we're in dynamic mode
        isDynamicMode = (mode == BlockingMode.DYNAMIC_GLOBAL || mode == BlockingMode.DYNAMIC_ZONES)
        
        // Reset state for dynamic mode - default to BLOCKING (secure mode)
        if (isDynamicMode) {
            lastDetectedTouchType = TouchType.UNKNOWN
            lastTouchWasStylus = false
            isInPassThroughMode = false
            lastStylusActivityTime = 0L
            stopPeriodicSampling()
            stopStylusTimeout()
            LogManager.i(TAG, "Dynamic mode initialized - default to BLOCKING mode")
        }
        
        // Get current orientation
        val currentOrientation = resources.configuration.orientation
        LogManager.d(TAG, "Creating overlays for orientation: ${if (currentOrientation == android.content.res.Configuration.ORIENTATION_PORTRAIT) "Portrait" else "Landscape"}, mode: $mode, isDynamic: $isDynamicMode")
        
        // Create overlays based on mode
        when (mode) {
            BlockingMode.STATIC_GLOBAL -> {
                createGlobalOverlay(isStatic = true)
                LogManager.d(TAG, "Created static global overlay")
            }
            BlockingMode.DYNAMIC_GLOBAL -> {
                createGlobalOverlay(isStatic = false)
                LogManager.d(TAG, "Created dynamic global overlay")
            }
            BlockingMode.STATIC_ZONES -> {
                // Filter zones for current orientation
                val orientationZones = deadZones.filter { it.matchesOrientation(currentOrientation) }
                if (orientationZones.isEmpty()) {
                    LogManager.w(TAG, "No dead zones defined for current orientation (total zones: ${deadZones.size})")
                } else {
                    for ((index, zone) in orientationZones.withIndex()) {
                        createZoneOverlay(zone, index, isStatic = true)
                    }
                    LogManager.i(TAG, "Created ${overlayViews.size} static zone overlays for current orientation")
                }
            }
            BlockingMode.DYNAMIC_ZONES -> {
                // Filter zones for current orientation
                val orientationZones = deadZones.filter { it.matchesOrientation(currentOrientation) }
                if (orientationZones.isEmpty()) {
                    LogManager.w(TAG, "No dead zones defined for current orientation (total zones: ${deadZones.size})")
                } else {
                    for ((index, zone) in orientationZones.withIndex()) {
                        createZoneOverlay(zone, index, isStatic = false)
                    }
                    LogManager.i(TAG, "Created ${overlayViews.size} dynamic zone overlays for current orientation")
                }
            }
        }
    }
    
    private fun createGlobalOverlay(isStatic: Boolean) {
        val overlayView = object : View(this) {
            private var shouldBlockCurrentGesture = false
            
            override fun onTouchEvent(event: MotionEvent): Boolean {
                val touchEvent = TouchEvent.from(event)
                
                if (event.action == MotionEvent.ACTION_DOWN) {
                    LogManager.d(TAG, "Global overlay touch: toolType=${touchEvent.toolType}, " +
                            "isStylus=${touchEvent.isStylus()}, " +
                            "isFinger=${touchEvent.isFinger()}, " +
                            "isVirtual=${touchEvent.isVirtualDevice()}")
                }
                
                if (isStatic) {
                    // Static mode: Block ALL touches and gestures
                    LogManager.d(TAG, "Global Static: Blocking all touches and gestures")
                    return true
                } else {
                    // Dynamic mode with FLAG_NOT_TOUCHABLE switching
                    when (event.action and MotionEvent.ACTION_MASK) {
                        MotionEvent.ACTION_DOWN -> {
                            // Update last sample time to prevent periodic restore during active touch
                            lastSampleTime = System.currentTimeMillis()
                            
                            if (touchEvent.shouldBeBlocked()) {
                                // Finger touch - ensure ALL overlays are touchable and block it
                                LogManager.d(TAG, "Global Dynamic: Finger detected, blocking entire gesture")
                                lastDetectedTouchType = TouchType.FINGER
                                shouldBlockCurrentGesture = true
                                if (lastTouchWasStylus) {
                                    LogManager.i(TAG, "Global Dynamic: Switching from stylus to finger - making all overlays touchable")
                                    setAllOverlaysTouchable(true)
                                    lastTouchWasStylus = false
                                    stopPeriodicSampling()
                                }
                                return true
                            } else {
                                // Stylus/virtual - set FLAG_NOT_TOUCHABLE on ALL overlays for pass-through
                                LogManager.d(TAG, "Global Dynamic: ${if (touchEvent.isStylus()) "Stylus" else "Virtual"} detected")
                                LogManager.d(TAG, "Global Dynamic: Setting pass-through for stylus session")
                                lastDetectedTouchType = TouchType.STYLUS
                                shouldBlockCurrentGesture = false
                                lastStylusActivityTime = System.currentTimeMillis()
                                setAllOverlaysTouchable(false)
                                lastTouchWasStylus = true
                                // Start monitoring based on user preference
                                if (prefsManager.enablePeriodicSampling) {
                                    // Advanced: Periodic sampling + timeout
                                    startPeriodicSampling()
                                    scheduleStylusTimeout()
                                } else {
                                    // Simple: Timeout only (no periodic checks)
                                    scheduleStylusTimeout()
                                }
                                // This touch is still intercepted, but next one will pass through
                                return false
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            // Block all move events if we're blocking the gesture
                            if (shouldBlockCurrentGesture) {
                                LogManager.d(TAG, "Global Dynamic: Blocking gesture move event")
                                return true
                            }
                            return false
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            val shouldBlock = shouldBlockCurrentGesture
                            shouldBlockCurrentGesture = false  // Reset for next gesture
                            
                            if (!touchEvent.shouldBeBlocked() && !lastTouchWasStylus) {
                                // First stylus touch ended, subsequent ones will pass through
                                LogManager.d(TAG, "Global Dynamic: Stylus gesture ended, next will pass through")
                            }
                            return shouldBlock
                        }
                        else -> {
                            // Block any other gesture events if we're blocking this gesture
                            return shouldBlockCurrentGesture
                        }
                    }
                }
            }
        }
        
        // Set background color based on visibility setting
        if (prefsManager.showOverlayVisual) {
            overlayView.setBackgroundColor(0x30FF0000) // Semi-transparent red
        } else {
            overlayView.setBackgroundColor(0x00000000) // Fully transparent
        }
        
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
            },
            baseFlags, // Both static and dynamic start touchable to detect touches
            PixelFormat.TRANSLUCENT
        )
        
        params.gravity = Gravity.TOP or Gravity.START
        
        try {
            windowManager.addView(overlayView, params)
            overlayViews.add(overlayView)
            overlayParams.add(params)
            LogManager.i(TAG, "Created global full-screen overlay")
        } catch (e: Exception) {
            LogManager.e(TAG, "Error creating global overlay", e)
        }
    }
    
    private fun createZoneOverlay(zone: DeadZone, index: Int, isStatic: Boolean) {
        // Convert relative coordinates to absolute
        val absZone = zone.toAbsoluteCoordinates(screenWidth, screenHeight)
        LogManager.d(TAG, "Creating zone $index overlay (${zone.getOrientationName()}): relative[${zone.leftPercent}, ${zone.topPercent}, ${zone.rightPercent}, ${zone.bottomPercent}] -> absolute[${absZone.left.toInt()}, ${absZone.top.toInt()}, ${absZone.right.toInt()}, ${absZone.bottom.toInt()}] screen[${screenWidth}x${screenHeight}]")
        
        val overlayView = object : View(this) {
            private var lastTouchWasStylus = false
            private var shouldBlockCurrentGesture = false
            
            override fun onTouchEvent(event: MotionEvent): Boolean {
                val touchEvent = TouchEvent.from(event)
                
                if (event.action == MotionEvent.ACTION_DOWN) {
                    LogManager.d(TAG, "Zone $index touch: toolType=${touchEvent.toolType}, " +
                            "isStylus=${touchEvent.isStylus()}, " +
                            "isFinger=${touchEvent.isFinger()}, " +
                            "isVirtual=${touchEvent.isVirtualDevice()}, " +
                            "blockAll=${zone.blockAll}, " +
                            "isStatic=$isStatic")
                }
                
                if (isStatic) {
                    // Static mode: block based on zone configuration - block ALL gestures
                    if (zone.blockAll) {
                        LogManager.d(TAG, "Zone $index Static: Blocking all touches and gestures")
                        return true
                    } else {
                        // Even in "finger only" zone config, static mode blocks everything
                        LogManager.d(TAG, "Zone $index Static: Blocking touch and gestures (finger-only config)")
                        return true
                    }
                } else {
                    // Dynamic mode with FLAG_NOT_TOUCHABLE switching
                    when (event.action and MotionEvent.ACTION_MASK) {
                        MotionEvent.ACTION_DOWN -> {
                            // Update last sample time to prevent periodic restore during active touch
                            lastSampleTime = System.currentTimeMillis()
                            
                            if (touchEvent.shouldBeBlocked()) {
                                // Finger touch - ensure ALL overlays are touchable and block it
                                LogManager.d(TAG, "Zone $index Dynamic: Finger detected, blocking entire gesture")
                                lastDetectedTouchType = TouchType.FINGER
                                shouldBlockCurrentGesture = true
                                if (lastTouchWasStylus) {
                                    LogManager.i(TAG, "Zone $index Dynamic: Switching from stylus to finger - making all overlays touchable")
                                    setAllOverlaysTouchable(true)
                                    lastTouchWasStylus = false
                                    stopPeriodicSampling()
                                }
                                return true
                            } else {
                                // Stylus/virtual - set FLAG_NOT_TOUCHABLE on ALL overlays for pass-through
                                LogManager.d(TAG, "Zone $index Dynamic: ${if (touchEvent.isStylus()) "Stylus" else "Virtual"} detected")
                                LogManager.d(TAG, "Zone $index Dynamic: Setting pass-through for stylus session")
                                lastDetectedTouchType = TouchType.STYLUS
                                shouldBlockCurrentGesture = false
                                lastStylusActivityTime = System.currentTimeMillis()
                                setAllOverlaysTouchable(false)
                                lastTouchWasStylus = true
                                // Start monitoring based on user preference
                                if (prefsManager.enablePeriodicSampling) {
                                    // Advanced: Periodic sampling + timeout
                                    startPeriodicSampling()
                                    scheduleStylusTimeout()
                                } else {
                                    // Simple: Timeout only (no periodic checks)
                                    scheduleStylusTimeout()
                                }
                                // This touch is still intercepted, but next one will pass through
                                return false
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            // Block all move events if we're blocking the gesture
                            if (shouldBlockCurrentGesture) {
                                LogManager.d(TAG, "Zone $index Dynamic: Blocking gesture move event")
                                return true
                            }
                            return false
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            val shouldBlock = shouldBlockCurrentGesture
                            shouldBlockCurrentGesture = false  // Reset for next gesture
                            
                            if (!touchEvent.shouldBeBlocked() && !lastTouchWasStylus) {
                                LogManager.d(TAG, "Zone $index Dynamic: Stylus gesture ended, next will pass through")
                            }
                            return shouldBlock
                        }
                        else -> {
                            // Block any other gesture events if we're blocking this gesture
                            return shouldBlockCurrentGesture
                        }
                    }
                }
            }
        }
        
        // Set background color based on visibility setting
        if (prefsManager.showOverlayVisual) {
            overlayView.setBackgroundColor(0x30FF0000) // Semi-transparent red
        } else {
            overlayView.setBackgroundColor(0x00000000) // Fully transparent
        }
        
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        
        val params = WindowManager.LayoutParams(
            absZone.getWidth().toInt(),
            absZone.getHeight().toInt(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
            },
            baseFlags, // Both static and dynamic start touchable to detect touches
            PixelFormat.TRANSLUCENT
        )
        
        params.gravity = Gravity.TOP or Gravity.START
        params.x = absZone.left.toInt()
        params.y = absZone.top.toInt()
        
        try {
            windowManager.addView(overlayView, params)
            overlayViews.add(overlayView)
            overlayParams.add(params)
            LogManager.d(TAG, "Created zone $index overlay at (${absZone.left}, ${absZone.top}) " +
                    "size ${absZone.getWidth()}x${absZone.getHeight()}")
        } catch (e: Exception) {
            LogManager.e(TAG, "Error creating zone overlay", e)
        }
    }
    
    private fun loadDeadZones() {
        deadZones.clear()
        deadZones.addAll(prefsManager.loadDeadZones())
        LogManager.d(TAG, "Loaded ${deadZones.size} dead zones")
        deadZones.forEachIndexed { index, zone ->
            LogManager.d(TAG, "Zone $index: relative coords [${zone.leftPercent}, ${zone.topPercent}, ${zone.rightPercent}, ${zone.bottomPercent}]")
        }
    }
    
    private fun setOverlayTouchable(view: View, touchable: Boolean) {
        try {
            val index = overlayViews.indexOf(view)
            if (index != -1 && index < overlayParams.size) {
                val params = overlayParams[index]
                if (touchable) {
                    // Remove FLAG_NOT_TOUCHABLE to make overlay intercept touches
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                } else {
                    // Add FLAG_NOT_TOUCHABLE to allow touches to pass through
                    params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                }
                windowManager.updateViewLayout(view, params)
                LogManager.d(TAG, "Updated overlay touchability: touchable=$touchable")
            }
        } catch (e: Exception) {
            LogManager.e(TAG, "Error updating overlay touchability", e)
        }
    }
    
    private fun setAllOverlaysTouchable(touchable: Boolean) {
        try {
            for (i in overlayViews.indices) {
                if (i < overlayParams.size) {
                    val params = overlayParams[i]
                    if (touchable) {
                        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                    } else {
                        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    }
                    windowManager.updateViewLayout(overlayViews[i], params)
                }
            }
            isInPassThroughMode = !touchable
            LogManager.d(TAG, "Updated all overlays touchability: touchable=$touchable (${overlayViews.size} overlays)")
        } catch (e: Exception) {
            LogManager.e(TAG, "Error updating all overlays touchability", e)
        }
    }
    
    private fun startPeriodicSampling() {
        if (!isDynamicMode) return
        if (!prefsManager.enablePeriodicSampling) {
            LogManager.d(TAG, "Periodic sampling disabled by user preference")
            return
        }
        
        stopPeriodicSampling()
        
        // Get timing settings from preferences
        val samplingIntervalMs = prefsManager.samplingIntervalMs
        val samplingWindowMs = prefsManager.samplingWindowMs
        
                val samplingTask = object : Runnable {
            override fun run() {
                // Briefly make touchable to sample for touch type
                LogManager.d(TAG, "Periodic sampling: Checking touch type (last: $lastDetectedTouchType)")
                val beforeSampleTime = lastStylusActivityTime
                lastSampleTime = System.currentTimeMillis()
                setAllOverlaysTouchable(true)
                
                // After sampling window, restore the mode based on last detected type
                handler.postDelayed({
                    val timeSinceLastSample = System.currentTimeMillis() - lastSampleTime
                    if (timeSinceLastSample >= samplingWindowMs) {
                        // Check if actual stylus activity occurred during this sampling window
                        val stylusActivityDetected = (lastStylusActivityTime > beforeSampleTime)
                        
                        // Restore mode based on last detected touch type
                        when (lastDetectedTouchType) {
                            TouchType.STYLUS -> {
                                LogManager.d(TAG, "Periodic sampling: Maintaining stylus pass-through mode")
                                setAllOverlaysTouchable(false)
                                // Only reset timeout if actual stylus touch was detected during sampling
                                if (stylusActivityDetected) {
                                    LogManager.d(TAG, "Periodic sampling: Stylus activity detected, resetting timeout")
                                    scheduleStylusTimeout()
                                }
                            }
                            TouchType.FINGER -> {
                                LogManager.d(TAG, "Periodic sampling: Maintaining finger blocking mode")
                                setAllOverlaysTouchable(true)
                                stopPeriodicSampling() // Stop sampling when in finger mode
                                stopStylusTimeout() // No need for timeout in finger mode
                            }
                            TouchType.UNKNOWN -> {
                                // Default to blocking (secure mode) if unknown
                                LogManager.d(TAG, "Periodic sampling: No touch detected, maintaining blocking mode")
                                setAllOverlaysTouchable(true)
                            }
                        }
                    }
                }, samplingWindowMs)
                
                // Schedule next check (only continues if not stopped)
                handler.postDelayed(this, samplingIntervalMs)
            }
        }
        
        samplingRunnable = samplingTask
        
        // Start immediately, don't wait for first interval
        handler.post(samplingTask)
        LogManager.i(TAG, "Started periodic sampling for dynamic mode (interval: ${samplingIntervalMs}ms, window: ${samplingWindowMs}ms)")
    }
    
    private fun stopPeriodicSampling() {
        samplingRunnable?.let {
            handler.removeCallbacks(it)
            samplingRunnable = null
            LogManager.i(TAG, "Stopped periodic sampling")
        }
    }
    
    private fun scheduleStylusTimeout() {
        stopStylusTimeout()
        
        val stylusTimeoutMs = prefsManager.stylusTimeoutMs
        
        stylusTimeoutRunnable = Runnable {
            val timeSinceLastStylus = System.currentTimeMillis() - lastStylusActivityTime
            if (timeSinceLastStylus >= stylusTimeoutMs && lastDetectedTouchType == TouchType.STYLUS) {
                LogManager.i(TAG, "Stylus timeout: No stylus activity for ${timeSinceLastStylus}ms, reverting to blocking mode")
                // Revert to blocking mode
                lastDetectedTouchType = TouchType.UNKNOWN
                lastTouchWasStylus = false
                setAllOverlaysTouchable(true)
                stopPeriodicSampling()
            }
        }
        
        handler.postDelayed(stylusTimeoutRunnable!!, stylusTimeoutMs)
        LogManager.d(TAG, "Scheduled stylus timeout check in ${stylusTimeoutMs}ms")
    }
    
    private fun stopStylusTimeout() {
        stylusTimeoutRunnable?.let {
            handler.removeCallbacks(it)
            stylusTimeoutRunnable = null
            LogManager.d(TAG, "Stopped stylus timeout monitoring")
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(): Notification {
        val mainIntent = Intent(this, MainActivityCompose::class.java)
        val mainPendingIntent = PendingIntent.getActivity(
            this, 0, mainIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        val toggleIntent = Intent(this, TouchBlockerService::class.java).apply {
            action = ACTION_TOGGLE
        }
        val togglePendingIntent = PendingIntent.getService(
            this, 1, toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        val stopIntent = Intent(this, TouchBlockerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        val statusText = if (isBlocking) {
            getString(R.string.notification_active)
        } else {
            getString(R.string.notification_paused)
        }
        
        val actionText = if (isBlocking) {
            getString(R.string.notification_action_disable)
        } else {
            getString(R.string.notification_action_enable)
        }
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(mainPendingIntent)
            .addAction(R.drawable.ic_toggle, actionText, togglePendingIntent)
            .addAction(R.drawable.ic_stop, getString(R.string.notification_action_stop), stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
    
    private fun updateNotification() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, createNotification())
    }
    
    private fun broadcastStateChanged() {
        val intent = Intent(BROADCAST_STATE_CHANGED)
        intent.putExtra("isRunning", isRunning)
        intent.putExtra("isBlocking", isBlocking)
        sendBroadcast(intent)
        LogManager.d(TAG, "Broadcast state changed: isRunning=$isRunning, isBlocking=$isBlocking")
    }
}

