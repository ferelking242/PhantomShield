package com.phantomshield.app.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneAnalyzerTest {

    private var id = 1L

    private fun sample(x: Float, y: Float, score: Float) = TouchMonitor.Sample(
        id = id++,
        time = System.currentTimeMillis(),
        xPercent = x,
        yPercent = y,
        toolType = 0,
        deviceId = 3,
        deviceName = "sec_touchscreen",
        pressure = 0f,
        size = 0f,
        durationMs = 12L,
        moveCount = 0,
        pointerCount = 1,
        score = score,
        verdict = if (score >= 0.6f) TouchMonitor.Verdict.GHOST else TouchMonitor.Verdict.SUSPECT
    )

    @Test
    fun `clustered ghosts on the left edge become one zone`() {
        val samples = listOf(
            sample(0.03f, 0.30f, 0.9f),
            sample(0.05f, 0.33f, 0.8f),
            sample(0.04f, 0.36f, 0.85f)
        )
        val zones = ZoneAnalyzer.zones(samples, orientation = 1, minScore = 0.45f)
        assertEquals(1, zones.size)
        val zone = zones.first()
        assertTrue(zone.leftPercent <= 0.03f)
        assertTrue(zone.rightPercent >= 0.05f)
        assertTrue(zone.topPercent <= 0.30f)
        assertTrue(zone.bottomPercent >= 0.36f)
    }

    @Test
    fun `a single isolated suspicious touch does not create a zone`() {
        val zones = ZoneAnalyzer.zones(
            listOf(sample(0.5f, 0.5f, 0.7f)),
            orientation = 1,
            minScore = 0.45f
        )
        assertTrue(zones.isEmpty())
    }

    @Test
    fun `samples below the score floor are ignored`() {
        val samples = listOf(
            sample(0.03f, 0.30f, 0.2f),
            sample(0.05f, 0.33f, 0.2f),
            sample(0.04f, 0.36f, 0.2f)
        )
        assertTrue(ZoneAnalyzer.zones(samples, orientation = 1, minScore = 0.45f).isEmpty())
    }
}
