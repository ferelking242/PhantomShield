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

class AnalysisReportTest {

    private var id = 1L

    private fun sample(x: Float, y: Float, score: Float, time: Long) = TouchMonitor.Sample(
        id = id++,
        time = time,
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
    fun `burst of ghost touches on the left edge is described with high confidence`() {
        val base = 1_000_000L
        val samples = listOf(
            sample(0.03f, 0.30f, 0.92f, base),
            sample(0.04f, 0.32f, 0.88f, base + 400),
            sample(0.03f, 0.34f, 0.9f, base + 900),
            sample(0.05f, 0.35f, 0.85f, base + 1500)
        )
        val report = ZoneAnalyzer.report(samples, orientation = 1, minScore = 0.45f)

        assertEquals(1, report.zones.size)
        val zone = report.zones.first()
        assertEquals(4, zone.touches)
        assertEquals(4, zone.ghosts)
        assertEquals(4, zone.burst)
        assertTrue("confidence was ${zone.confidence}", zone.confidence >= 0.7f)
        assertEquals("Edge strip", zone.label)
        assertEquals(4, report.ghostTouches)
        assertTrue(report.headline().contains("1 dead zone"))
    }

    @Test
    fun `same spot over ten minutes is not a burst`() {
        val samples = (0..3).map { i ->
            sample(0.5f, 0.5f, 0.7f, 1_000_000L + i * 120_000L)
        }
        val report = ZoneAnalyzer.report(samples, orientation = 1, minScore = 0.45f)
        assertEquals(1, report.zones.size)
        assertEquals(1, report.zones.first().burst)
    }

    @Test
    fun `empty session reports nothing`() {
        val report = ZoneAnalyzer.report(emptyList(), orientation = 1)
        assertTrue(report.isEmpty)
        assertEquals(0, report.totalTouches)
        assertEquals("No touch recorded", report.headline())
    }
}
