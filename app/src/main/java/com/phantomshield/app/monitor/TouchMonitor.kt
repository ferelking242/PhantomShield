package com.phantomshield.app.monitor

import android.content.res.Configuration
import android.view.MotionEvent
import com.phantomshield.app.data.DeadZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max

/**
 * Single source of truth for the global touch monitor.
 *
 * The monitor is fed by [com.phantomshield.app.service.TouchMonitorService], which owns a
 * full-screen overlay: that overlay is the only way an app can observe touches that were not
 * meant for it (ghost touches produced by the digitiser while another app is in front).
 */
object TouchMonitor {

    const val GRID_X = 24
    const val GRID_Y = 40

    enum class Verdict { NORMAL, SUSPECT, GHOST }

    data class Sample(
        val id: Long,
        val time: Long,
        val xPercent: Float,
        val yPercent: Float,
        val toolType: Int,
        val deviceId: Int,
        val deviceName: String?,
        val pressure: Float,
        val size: Float,
        val durationMs: Long,
        val moveCount: Int,
        val pointerCount: Int,
        val score: Float,
        val verdict: Verdict
    ) {
        val toolLabel: String
            get() = when (toolType) {
                MotionEvent.TOOL_TYPE_FINGER -> "Finger"
                MotionEvent.TOOL_TYPE_STYLUS -> "Stylus"
                MotionEvent.TOOL_TYPE_MOUSE -> "Mouse"
                MotionEvent.TOOL_TYPE_ERASER -> "Eraser"
                else -> "Unknown"
            }
    }

    data class Hotspot(val cellX: Int, val cellY: Int, val count: Int)

    data class State(
        val running: Boolean = false,
        val startedAt: Long = 0L,
        val samples: List<Sample> = emptyList(),
        val grid: List<Int> = List(GRID_X * GRID_Y) { 0 },
        val total: Int = 0,
        val ghosts: Int = 0,
        val suspects: Int = 0,
        val deviceName: String? = null,
        val lastTouchAt: Long = 0L
    ) {
        val maxCell: Int get() = grid.maxOrNull() ?: 0
        val ghostRate: Float get() = if (total == 0) 0f else ghosts.toFloat() / total
        fun cell(x: Int, y: Int): Int =
            if (x in 0 until GRID_X && y in 0 until GRID_Y) grid[y * GRID_X + x] else 0
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val isRunning: Boolean get() = _state.value.running

    /**
     * Every raw MotionEvent the overlay saw, including moves. Lives outside the StateFlow on
     * purpose: it is read by the overlay HUD and by the diagnostics card to tell "the overlay is
     * not receiving anything" apart from "the scoring found nothing".
     */
    @Volatile
    var rawEvents: Long = 0L
        private set

    fun noteRawEvent() {
        rawEvents++
    }

    private const val MAX_KEPT_SAMPLES = 500
    private var nextId = 1L

    /** How suspicious a single touch looks, 0 (clean) to 1 (almost certainly a ghost touch). */
    fun score(
        toolType: Int,
        pressure: Float,
        size: Float,
        durationMs: Long,
        moveCount: Int,
        xPercent: Float,
        yPercent: Float,
        deviceId: Int,
        deviceName: String?,
        cellHits: Int,
        startXPercent: Float = xPercent,
        startYPercent: Float = yPercent
    ): Float {
        var s = 0f

        // A tap with no travel that ends almost immediately is the classic phantom signature.
        if (durationMs <= 60L && moveCount == 0) s += 0.3f
        if (durationMs <= 20L) s += 0.05f

        // Real fingers report pressure and a contact size; a dead digitiser region usually does not.
        if (pressure == 0f) s += 0.2f
        if (size == 0f) s += 0.1f

        // toolType 0 is TOOL_TYPE_UNKNOWN.
        if (toolType == MotionEvent.TOOL_TYPE_UNKNOWN) s += 0.25f

        // Ghost touches cluster on panel edges, where the digitiser traces run.
        if (xPercent < 0.15f || xPercent > 0.85f) s += 0.1f
        if (yPercent < 0.08f || yPercent > 0.92f) s += 0.05f

        // Repeating in the same cell is the strongest signal over a session.
        if (cellHits >= 3) s += 0.25f
        if (cellHits >= 6) s += 0.15f

        // A long streak drawn in a few dozen milliseconds is a panel artefact, not a finger.
        val travel = kotlin.math.hypot((xPercent - startXPercent).toDouble(), (yPercent - startYPercent).toDouble()).toFloat()
        if (moveCount > 0 && travel > 0.35f && durationMs < 400L) s += 0.2f

        // Saturated pressure with zero contact area is not a human finger either.
        if (pressure >= 0.99f && size == 0f) s += 0.15f

        val virtual = deviceId == -1 ||
            deviceName?.contains("virtual", true) == true ||
            deviceName?.contains("scrcpy", true) == true
        if (virtual) s *= 0.2f

        // A touch that carries every sign of a real finger - a tool type, a pressure reading and a
        // contact area - is never allowed past SUSPECT. Without this cap, quick deliberate taps on
        // a healthy panel score like phantom taps and get blocked.
        val looksHuman = toolType != MotionEvent.TOOL_TYPE_UNKNOWN &&
            pressure > 0.05f && pressure < 0.98f && size > 0f
        if (looksHuman) s = minOf(s, 0.5f)

        return s.coerceIn(0f, 1f)
    }

    fun verdictFor(score: Float, threshold: Float): Verdict = when {
        score >= threshold -> Verdict.GHOST
        score >= threshold * 0.6f -> Verdict.SUSPECT
        else -> Verdict.NORMAL
    }

    fun start() {
        nextId = 1L
        rawEvents = 0L
        _state.value = State(running = true, startedAt = System.currentTimeMillis())
    }

    fun stop() {
        _state.value = _state.value.copy(running = false)
    }

    fun clear() {
        val current = _state.value
        _state.value = State(
            running = current.running,
            startedAt = if (current.running) System.currentTimeMillis() else 0L,
            deviceName = current.deviceName
        )
        nextId = 1L
    }

    fun record(
        xPercent: Float,
        yPercent: Float,
        toolType: Int,
        deviceId: Int,
        deviceName: String?,
        pressure: Float,
        size: Float,
        durationMs: Long,
        moveCount: Int,
        pointerCount: Int,
        threshold: Float,
        startXPercent: Float = xPercent,
        startYPercent: Float = yPercent
    ): Sample {
        val current = _state.value
        val cellX = (xPercent * GRID_X).toInt().coerceIn(0, GRID_X - 1)
        val cellY = (yPercent * GRID_Y).toInt().coerceIn(0, GRID_Y - 1)
        val cellHits = current.cell(cellX, cellY)

        val s = score(
            toolType, pressure, size, durationMs, moveCount,
            xPercent, yPercent, deviceId, deviceName, cellHits,
            startXPercent, startYPercent
        )
        val sample = Sample(
            id = nextId++,
            time = System.currentTimeMillis(),
            xPercent = xPercent,
            yPercent = yPercent,
            toolType = toolType,
            deviceId = deviceId,
            deviceName = deviceName,
            pressure = pressure,
            size = size,
            durationMs = durationMs,
            moveCount = moveCount,
            pointerCount = pointerCount,
            score = s,
            verdict = verdictFor(s, threshold)
        )

        val grid = current.grid.toMutableList()
        grid[cellY * GRID_X + cellX] = cellHits + 1

        val samples = (current.samples + sample).takeLast(MAX_KEPT_SAMPLES)

        _state.value = current.copy(
            samples = samples,
            grid = grid,
            total = current.total + 1,
            ghosts = current.ghosts + if (sample.verdict == Verdict.GHOST) 1 else 0,
            suspects = current.suspects + if (sample.verdict == Verdict.SUSPECT) 1 else 0,
            deviceName = deviceName ?: current.deviceName,
            lastTouchAt = sample.time
        )
        return sample
    }

    /** Cells touched at least [minCount] times, strongest first. */
    fun hotspots(minCount: Int = 3): List<Hotspot> {
        val grid = _state.value.grid
        val out = ArrayList<Hotspot>()
        for (y in 0 until GRID_Y) {
            for (x in 0 until GRID_X) {
                val count = grid[y * GRID_X + x]
                if (count >= minCount) out.add(Hotspot(x, y, count))
            }
        }
        return out.sortedByDescending { it.count }
    }

    fun ghostSamples(): List<Sample> = _state.value.samples.filter { it.verdict == Verdict.GHOST }

    /** Zones deduced from the suspicious touches of this session. */
    fun analyze(
        orientation: Int = Configuration.ORIENTATION_PORTRAIT,
        minScore: Float = 0.45f
    ): List<DeadZone> = ZoneAnalyzer.zones(_state.value.samples, orientation, minScore)

    fun sessionSummary(): String {
        val s = _state.value
        val elapsed = if (s.startedAt == 0L) 0L else System.currentTimeMillis() - s.startedAt
        return buildString {
            appendLine("Phantom Shield - touch session")
            appendLine("Device: ${s.deviceName ?: "unknown"}")
            appendLine("Duration: ${elapsed / 1000}s")
            appendLine("Touches: ${s.total} | ghost: ${s.ghosts} | suspect: ${s.suspects}")
            appendLine("=".repeat(72))
            s.samples.forEach { t ->
                appendLine(
                    "%s  %-7s  %5.1f%% , %5.1f%%  dur=%dms mv=%d  p=%.2f s=%.2f  score=%.2f %s".format(
                        java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
                            .format(java.util.Date(t.time)),
                        t.toolLabel,
                        t.xPercent * 100f,
                        t.yPercent * 100f,
                        t.durationMs,
                        t.moveCount,
                        t.pressure,
                        t.size,
                        t.score,
                        t.verdict
                    )
                )
            }
        }
    }

    fun formattedDuration(): String {
        val s = _state.value
        if (s.startedAt == 0L) return "0s"
        val secs = max(0L, (System.currentTimeMillis() - s.startedAt) / 1000L)
        return when {
            secs >= 3600 -> "%d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60)
            secs >= 60 -> "%d:%02d".format(secs / 60, secs % 60)
            else -> "${secs}s"
        }
    }
}
