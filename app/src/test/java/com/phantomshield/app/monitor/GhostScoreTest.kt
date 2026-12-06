package com.phantomshield.app.monitor

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostScoreTest {

    private val threshold = 0.6f

    private fun score(
        toolType: Int = MotionEvent.TOOL_TYPE_FINGER,
        pressure: Float = 0.5f,
        size: Float = 0.2f,
        durationMs: Long = 300L,
        moveCount: Int = 20,
        xPercent: Float = 0.5f,
        yPercent: Float = 0.5f,
        deviceId: Int = 3,
        deviceName: String? = "sec_touchscreen",
        cellHits: Int = 0,
        startXPercent: Float = xPercent,
        startYPercent: Float = yPercent
    ) = TouchMonitor.score(
        toolType, pressure, size, durationMs, moveCount,
        xPercent, yPercent, deviceId, deviceName, cellHits,
        startXPercent, startYPercent
    )

    @Test
    fun `normal finger drag is not a ghost`() {
        assertEquals(TouchMonitor.Verdict.NORMAL, TouchMonitor.verdictFor(score(), threshold))
    }

    @Test
    fun `quick deliberate finger tap stays suspect at worst`() {
        val s = score(pressure = 0.4f, size = 0.12f, durationMs = 40L, moveCount = 0, cellHits = 5)
        assertEquals(TouchMonitor.Verdict.SUSPECT, TouchMonitor.verdictFor(s, threshold))
    }

    @Test
    fun `instant tap with no pressure and no size on the left edge is a ghost`() {
        val s = score(
            pressure = 0f, size = 0f, durationMs = 12L, moveCount = 0,
            xPercent = 0.04f, cellHits = 3
        )
        assertEquals(TouchMonitor.Verdict.GHOST, TouchMonitor.verdictFor(s, threshold))
    }

    @Test
    fun `unknown tool type is treated as suspicious`() {
        val s = score(
            toolType = MotionEvent.TOOL_TYPE_UNKNOWN, pressure = 0f, size = 0f,
            durationMs = 15L, moveCount = 0, xPercent = 0.05f, cellHits = 4
        )
        assertTrue(s >= threshold)
    }

    @Test
    fun `virtual device from scrcpy never scores as ghost`() {
        val s = score(
            pressure = 0f, size = 0f, durationMs = 10L, moveCount = 0,
            xPercent = 0.05f, cellHits = 8, deviceId = -1, deviceName = "scrcpy"
        )
        assertEquals(TouchMonitor.Verdict.NORMAL, TouchMonitor.verdictFor(s, threshold))
    }

    @Test
    fun `long fast streak down the panel is flagged`() {
        val s = score(
            pressure = 1f, size = 0f, durationMs = 120L, moveCount = 30,
            xPercent = 0.1f, yPercent = 0.9f, startXPercent = 0.1f, startYPercent = 0.1f
        )
        assertTrue("score was $s", s >= 0.36f)
    }

    @Test
    fun `repeated dead taps in the same cell escalate`() {
        val first = score(pressure = 0f, size = 0f, durationMs = 20L, moveCount = 0, cellHits = 0)
        val fourth = score(pressure = 0f, size = 0f, durationMs = 20L, moveCount = 0, cellHits = 4)
        assertTrue(fourth > first)
        assertEquals(TouchMonitor.Verdict.GHOST, TouchMonitor.verdictFor(fourth, threshold))
    }
}
