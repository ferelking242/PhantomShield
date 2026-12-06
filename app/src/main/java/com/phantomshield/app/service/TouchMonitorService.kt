package com.phantomshield.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.Choreographer
import android.os.IBinder
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.phantomshield.app.R
import com.phantomshield.app.data.BlockingMode
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.ui.MainActivityCompose
import com.phantomshield.app.utils.AppStateManager
import com.phantomshield.app.utils.LogManager
import com.phantomshield.app.utils.PreferencesManager

/**
 * Full-screen detection session.
 *
 * The overlay covers the entire screen and draws what it sees: a coloured trail for every gesture
 * and a dot for every touch, so "is it detecting?" is answered by looking at the screen. Nothing is
 * reserved for a header or a footer - the only chrome is a HUD pill and a stop pill, both painted
 * on the same surface.
 *
 * On stop the session is analysed: suspicious touches are clustered into rectangles, saved as dead
 * zones and, when the user asked for it, the blocker is started immediately.
 */
class TouchMonitorService : Service() {

    companion object {
        private const val TAG = "TouchMonitorService"
        const val ACTION_START = "com.phantomshield.app.monitor.START"
        const val ACTION_STOP = "com.phantomshield.app.monitor.STOP"
        const val ACTION_SESSION_FINISHED = "com.phantomshield.app.monitor.SESSION_FINISHED"
        const val EXTRA_TOUCHES = "touches"
        const val EXTRA_GHOSTS = "ghosts"
        const val EXTRA_ZONES = "zones"
        const val EXTRA_BLOCKED = "blocked"

        private const val CHANNEL_ID = "phantom_shield_monitor"
        private const val NOTIFICATION_ID = 42
        private const val TRAIL_LIFE_MS = 4000L

        fun start(context: Context) {
            val intent = Intent(context, TouchMonitorService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TouchMonitorService::class.java).apply { action = ACTION_STOP }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: PreferencesManager
    private var overlay: OverlayView? = null

    private var downTime = 0L
    private var downXPercent = 0f
    private var downYPercent = 0f
    private var moveCount = 0
    private var maxPointers = 0

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = PreferencesManager(this)
        createChannel()

        TouchBlockerService.stop(this)
        TouchMonitor.start()
        addOverlay()
        LogManager.i(TAG, "Detection session started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        if (intent?.action == ACTION_STOP) {
            finishAndAnalyze()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        TouchMonitor.stop()
        overlay?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {
                LogManager.w(TAG, "Overlay already detached")
            }
        }
        overlay = null
        LogManager.i(TAG, "Detection stopped - ${TouchMonitor.state.value.total} touches")
    }

    private fun startForegroundCompat() {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
    }

    private fun addOverlay() {
        val view = OverlayView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "PhantomShieldMonitor"
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        try {
            windowManager.addView(view, params)
            overlay = view
        } catch (e: Exception) {
            LogManager.e(TAG, "Cannot add monitor overlay - overlay permission missing?", e)
            android.widget.Toast.makeText(
                this,
                getString(R.string.monitor_need_overlay),
                android.widget.Toast.LENGTH_LONG
            ).show()
            stopSelf()
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    /** Stops the session, deduces zones, saves them and optionally starts the blocker. */
    private fun finishAndAnalyze() {
        val state = TouchMonitor.state.value
        val zones = if (state.total > 0) {
            TouchMonitor.analyze(resources.configuration.orientation, prefs.ghostScoreThreshold * 0.75f)
        } else {
            emptyList()
        }

        var blocked = false
        if (zones.isNotEmpty()) {
            prefs.saveDeadZones(com.phantomshield.app.monitor.ZoneAnalyzer.merge(prefs.loadDeadZones(), zones))
            if (prefs.autoBlockAfterAnalysis) {
                val appState = AppStateManager.getInstance(this)
                appState.setBlockingMode(BlockingMode.DYNAMIC_ZONES)
                appState.setServiceEnabled(true)
                appState.updateState()
                // Still a foreground service here, so starting another one is allowed.
                TouchBlockerService.start(this)
                blocked = true
            }
        }

        sendBroadcast(
            Intent(ACTION_SESSION_FINISHED).apply {
                setPackage(packageName)
                putExtra(EXTRA_TOUCHES, state.total)
                putExtra(EXTRA_GHOSTS, state.ghosts)
                putExtra(EXTRA_ZONES, zones.size)
                putExtra(EXTRA_BLOCKED, blocked)
            }
        )
        LogManager.i(
            TAG,
            "Session analysed: ${state.total} touches, ${state.ghosts} ghosts, " +
                "${zones.size} zones, blocked=$blocked"
        )
        stopSelf()
    }

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = resources.displayMetrics
            metrics.widthPixels to metrics.heightPixels
        }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.monitor_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.monitor_channel_description)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(getString(R.string.monitor_notification_title))
        .setContentText(getString(R.string.monitor_notification_text))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0, Intent(this, MainActivityCompose::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        .addAction(
            0, getString(R.string.monitor_notification_stop),
            PendingIntent.getService(
                this, 1,
                Intent(this, TouchMonitorService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        .build()

    // -----------------------------------------------------------------------------------------
    // The overlay surface
    // -----------------------------------------------------------------------------------------

    private class TrailPoint(val x: Float, val y: Float)

    private class Trail {
        val points = ArrayList<TrailPoint>()
        var bornAt = SystemClock.uptimeMillis()
        var verdict: TouchMonitor.Verdict? = null
    }

    private inner class OverlayView(context: Context) : View(context) {

        private val trails = ArrayList<Trail>()
        private var current: Trail? = null
        private var attached = true
        private val startedAt = SystemClock.uptimeMillis()

        private val ghostColor = Color.parseColor("#FF4D6D")
        private val suspectColor = Color.parseColor("#FFC24B")
        private val normalColor = Color.parseColor("#38E8B0")
        private val accent = Color.parseColor("#7C5CFF")

        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1.2f)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sp(12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sp(13f)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        }
        private val rect = RectF()
        private val stopRect = RectF()

        // The HUD pulses, so a frame is always worth drawing - but 30 fps is plenty and keeps a
        // long session from heating the phone.
        private val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!attached) return
                invalidate()
                Choreographer.getInstance().postFrameCallbackDelayed(this, 33)
            }
        }

        init {
            setBackgroundColor(Color.argb(10, 8, 6, 20))
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }

        private fun dp(value: Float): Float = value * resources.displayMetrics.density
        private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity

        override fun onDetachedFromWindow() {
            attached = false
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            super.onDetachedFromWindow()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            TouchMonitor.noteRawEvent()
            val index = event.actionIndex.coerceIn(0, event.pointerCount - 1)
            val x = event.getX(index)
            val y = event.getY(index)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (stopRect.contains(x, y)) {
                        performClick()
                        finishAndAnalyze()
                        return true
                    }
                    downTime = event.eventTime
                    moveCount = 0
                    maxPointers = event.pointerCount
                    val (w, h) = screenSize()
                    if (w > 0 && h > 0) {
                        downXPercent = (x / w).coerceIn(0f, 1f)
                        downYPercent = (y / h).coerceIn(0f, 1f)
                    }
                    val trail = Trail()
                    trail.points.add(TrailPoint(x, y))
                    current = trail
                    trails.add(trail)
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    maxPointers = maxOf(maxPointers, event.pointerCount)
                }
                MotionEvent.ACTION_MOVE -> {
                    moveCount++
                    val trail = current ?: return true
                    if (trail.points.size < 400) trail.points.add(TrailPoint(x, y))
                    else trail.points[trail.points.size - 1] = TrailPoint(x, y)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val trail = current
                    current = null
                    val (w, h) = screenSize()
                    if (trail == null || w <= 0 || h <= 0) return true
                    trail.points.add(TrailPoint(x, y))

                    val deviceId = event.deviceId
                    val deviceName = try {
                        InputDevice.getDevice(deviceId)?.name
                    } catch (e: Exception) {
                        null
                    }
                    val sample = TouchMonitor.record(
                        xPercent = (x / w).coerceIn(0f, 1f),
                        yPercent = (y / h).coerceIn(0f, 1f),
                        toolType = event.getToolType(index),
                        deviceId = deviceId,
                        deviceName = deviceName,
                        pressure = event.getPressure(index),
                        size = event.getSize(index),
                        durationMs = (event.eventTime - downTime).coerceAtLeast(0L),
                        moveCount = moveCount,
                        pointerCount = maxPointers,
                        threshold = prefs.ghostScoreThreshold,
                        startXPercent = downXPercent,
                        startYPercent = downYPercent
                    )
                    trail.verdict = sample.verdict
                    trail.bornAt = SystemClock.uptimeMillis()
                    downTime = 0L
                    moveCount = 0
                    maxPointers = 0
                    LogManager.d(
                        TAG,
                        "touch ${sample.toolLabel} ${(sample.xPercent * 100).toInt()}%," +
                            "${(sample.yPercent * 100).toInt()} score=${"%.2f".format(sample.score)} " +
                            "-> ${sample.verdict}"
                    )
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now = SystemClock.uptimeMillis()
            trails.removeAll { it.verdict != null && now - it.bornAt > TRAIL_LIFE_MS }

            for (trail in trails) {
                val verdict = trail.verdict
                val alpha = if (verdict == null) {
                    255
                } else {
                    val age = now - trail.bornAt
                    ((1f - age / TRAIL_LIFE_MS.toFloat()).coerceIn(0f, 1f) * 255).toInt()
                }
                trailPaint.color = when (verdict) {
                    TouchMonitor.Verdict.GHOST -> ghostColor
                    TouchMonitor.Verdict.SUSPECT -> suspectColor
                    TouchMonitor.Verdict.NORMAL -> normalColor
                    null -> accent
                }
                trailPaint.alpha = alpha
                trailPaint.strokeWidth = dp(5f)

                if (trail.points.size == 1) {
                    val p = trail.points[0]
                    dotPaint.color = trailPaint.color
                    dotPaint.alpha = alpha
                    canvas.drawCircle(p.x, p.y, dp(9f), dotPaint)
                    dotPaint.color = Color.WHITE
                    canvas.drawCircle(p.x, p.y, dp(4f), dotPaint)
                } else {
                    var previous = trail.points[0]
                    for (i in 1 until trail.points.size) {
                        val point = trail.points[i]
                        canvas.drawLine(previous.x, previous.y, point.x, point.y, trailPaint)
                        previous = point
                    }
                    val head = trail.points[trail.points.size - 1]
                    dotPaint.color = trailPaint.color
                    dotPaint.alpha = alpha
                    canvas.drawCircle(head.x, head.y, dp(7f), dotPaint)
                }
            }

            drawHud(canvas, now)
        }

        private fun drawHud(canvas: Canvas, now: Long) {
            val state = TouchMonitor.state.value
            val elapsed = (now - startedAt) / 1000

            val left = dp(14f)
            val top = dp(52f)
            val hudWidth = dp(232f)
            val hudHeight = dp(78f)
            rect.set(left, top, left + hudWidth, top + hudHeight)

            pillPaint.color = Color.argb(225, 12, 9, 26)
            canvas.drawRoundRect(rect, dp(18f), dp(18f), pillPaint)
            borderPaint.color = Color.argb(140, 124, 92, 255)
            canvas.drawRoundRect(rect, dp(18f), dp(18f), borderPaint)

            val pulse = 0.55f + 0.45f * kotlin.math.sin(now / 320.0).toFloat()
            dotPaint.color = Color.argb((255 * pulse).toInt(), 255, 77, 109)
            canvas.drawCircle(left + dp(18f), top + dp(19f), dp(5f), dotPaint)

            canvas.drawText(
                "REC  %d:%02d".format(elapsed / 60, elapsed % 60),
                left + dp(32f), top + dp(24f), titlePaint
            )
            textPaint.color = Color.parseColor("#C9C2E8")
            canvas.drawText(
                "touches ${state.total}   ghosts ${state.ghosts}   suspect ${state.suspects}",
                left + dp(16f), top + dp(46f), textPaint
            )
            textPaint.color = if (TouchMonitor.rawEvents > 0) normalColor else suspectColor
            canvas.drawText(
                "events ${TouchMonitor.rawEvents}   " +
                    if (TouchMonitor.rawEvents > 0) "overlay receiving" else "waiting for touch",
                left + dp(16f), top + dp(64f), textPaint
            )

            val stopWidth = dp(214f)
            val stopHeight = dp(56f)
            val stopLeft = (width - stopWidth) / 2f
            val stopTop = height - stopHeight - dp(46f)
            stopRect.set(stopLeft, stopTop, stopLeft + stopWidth, stopTop + stopHeight)
            pillPaint.color = Color.argb(240, 255, 77, 109)
            canvas.drawRoundRect(stopRect, dp(28f), dp(28f), pillPaint)

            val label = "STOP  &  ANALYSE"
            val textWidth = titlePaint.measureText(label)
            canvas.drawText(
                label,
                stopRect.centerX() - textWidth / 2f,
                stopRect.centerY() + dp(5f),
                titlePaint
            )

            if (elapsed < 7) {
                val hintAlpha = ((1f - elapsed / 7f).coerceIn(0f, 1f) * 255).toInt()
                textPaint.color = Color.argb(hintAlpha, 255, 255, 255)
                textPaint.textSize = sp(11.5f)
                val hint = "Every touch is drawn here - leave the phone idle to catch ghosts"
                val hintWidth = textPaint.measureText(hint)
                canvas.drawText(hint, (width - hintWidth) / 2f, stopRect.top - dp(22f), textPaint)
                textPaint.textSize = sp(12f)
            }
        }
    }
}
