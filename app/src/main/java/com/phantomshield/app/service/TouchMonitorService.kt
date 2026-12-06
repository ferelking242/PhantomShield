package com.phantomshield.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.phantomshield.app.R
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.ui.MainActivityCompose
import com.phantomshield.app.utils.LogManager
import com.phantomshield.app.utils.PreferencesManager

/**
 * Records every touch that reaches the screen, including touches the user never made.
 *
 * An overlay window is the only supported way for a normal app to observe touches aimed at other
 * apps, so while monitoring the screen is fully consumed: nothing behind the overlay reacts. That
 * is what lets a ghost touch be captured at all - start the session, leave the phone alone, and
 * the phantom taps land on this overlay instead of on your launcher.
 */
class TouchMonitorService : Service() {

    companion object {
        private const val TAG = "TouchMonitorService"
        const val ACTION_START = "com.phantomshield.app.monitor.START"
        const val ACTION_STOP = "com.phantomshield.app.monitor.STOP"

        private const val CHANNEL_ID = "phantom_shield_monitor"
        private const val NOTIFICATION_ID = 42

        fun start(context: Context) {
            val intent = Intent(context, TouchMonitorService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, TouchMonitorService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: PreferencesManager
    private var overlay: FrameLayout? = null
    private var stopButton: TextView? = null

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
        LogManager.i(TAG, "Touch monitor started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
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
        stopButton = null
        LogManager.i(TAG, "Touch monitor stopped - ${TouchMonitor.state.value.total} touches recorded")
    }

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()

    private fun addOverlay() {
        val root = object : FrameLayout(this) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                handleTouch(event)
                return true
            }
        }
        root.setBackgroundColor(Color.argb(10, 124, 92, 255))

        // Top banner: explains that touches are captured, and does not consume touches itself.
        val banner = TextView(this).apply {
            text = "◉  Monitoring touches - open another app and leave the phone idle"
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.argb(230, 20, 15, 40))
                setStroke(dp(1), Color.argb(180, 124, 92, 255))
            }
        }
        root.addView(
            banner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(56) }
        )

        val stop = TextView(this).apply {
            text = "STOP"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(14), dp(28), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(Color.argb(240, 255, 77, 109))
            }
        }
        root.addView(
            stop,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = dp(48) }
        )
        stopButton = stop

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
        }

        try {
            windowManager.addView(root, params)
            overlay = root
        } catch (e: Exception) {
            LogManager.e(TAG, "Cannot add monitor overlay - overlay permission missing?", e)
            android.widget.Toast.makeText(
                this,
                "Overlay permission is required to record touches",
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

    private fun handleTouch(event: MotionEvent) {
        val index = event.actionIndex.coerceIn(0, event.pointerCount - 1)
        val x = event.getX(index)
        val y = event.getY(index)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downTime = event.eventTime
                moveCount = 0
                maxPointers = event.pointerCount
                val (w, h) = screenSize()
                if (w > 0 && h > 0) {
                    downXPercent = (x / w).coerceIn(0f, 1f)
                    downYPercent = (y / h).coerceIn(0f, 1f)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointers = maxOf(maxPointers, event.pointerCount)
            }
            MotionEvent.ACTION_MOVE -> {
                moveCount++
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (event.actionMasked == MotionEvent.ACTION_UP && isOnStopButton(x, y)) {
                    stopSelf()
                    return
                }
                val (w, h) = screenSize()
                if (w <= 0 || h <= 0) return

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
                LogManager.d(
                    TAG,
                    "touch ${sample.toolLabel} at ${(sample.xPercent * 100).toInt()}%,${(sample.yPercent * 100).toInt()} " +
                        "dur=${sample.durationMs}ms score=${"%.2f".format(sample.score)} -> ${sample.verdict}"
                )
                downTime = 0L
                moveCount = 0
                maxPointers = 0
            }
        }
    }

    private fun isOnStopButton(x: Float, y: Float): Boolean {
        val button = stopButton ?: return false
        val rect = Rect()
        if (!button.getGlobalVisibleRect(rect)) return false
        return rect.contains(x.toInt(), y.toInt())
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
}
