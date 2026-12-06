package com.phantomshield.app.monitor

import android.content.res.Configuration
import com.phantomshield.app.data.DeadZone
import java.util.ArrayDeque

/**
 * Turns detected ghost clusters into dead zones: each connected group of hot cells becomes one
 * rectangle, so a noisy strip of the digitiser is covered by a single zone instead of dozens.
 */
object HotspotZones {

    fun toZones(
        hotspots: List<TouchMonitor.Hotspot>,
        orientation: Int = Configuration.ORIENTATION_PORTRAIT,
        paddingPercent: Float = 0.02f
    ): List<DeadZone> {
        if (hotspots.isEmpty()) return emptyList()

        val remaining = hotspots.map { it.cellY to it.cellX }.toMutableSet()
        val zones = ArrayList<DeadZone>()
        val cellW = 1f / TouchMonitor.GRID_X
        val cellH = 1f / TouchMonitor.GRID_Y

        while (remaining.isNotEmpty()) {
            val start = remaining.first()
            remaining.remove(start)
            val queue = ArrayDeque<Pair<Int, Int>>()
            queue.add(start)
            var minX = start.second
            var maxX = start.second
            var minY = start.first
            var maxY = start.first

            while (queue.isNotEmpty()) {
                val (y, x) = queue.poll()
                minX = minOf(minX, x); maxX = maxOf(maxX, x)
                minY = minOf(minY, y); maxY = maxOf(maxY, y)
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val n = (y + dy) to (x + dx)
                        if (remaining.remove(n)) queue.add(n)
                    }
                }
            }

            zones.add(
                DeadZone(
                    id = "ghost-${System.currentTimeMillis()}-${zones.size}",
                    leftPercent = (minX * cellW - paddingPercent).coerceIn(0f, 1f),
                    topPercent = (minY * cellH - paddingPercent).coerceIn(0f, 1f),
                    rightPercent = ((maxX + 1) * cellW + paddingPercent).coerceIn(0f, 1f),
                    bottomPercent = ((maxY + 1) * cellH + paddingPercent).coerceIn(0f, 1f),
                    blockAll = false,
                    orientation = orientation
                )
            )
        }
        return zones
    }
}
