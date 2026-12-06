package com.phantomshield.app.monitor

import android.content.res.Configuration
import com.phantomshield.app.data.DeadZone
import java.util.ArrayDeque
import kotlin.math.min

/**
 * Turns a recorded session into blocking decisions.
 *
 * Pipeline: score every touch (see [TouchMonitor.score]) -> stamp the suspicious ones into a coarse
 * mask, a disc whose radius follows confidence -> dilate the mask by one cell so a broken strip
 * becomes one region instead of five -> label connected regions -> keep the ones that are neither
 * noise nor most of the screen -> describe each one with how much evidence backs it.
 *
 * The report is what the UI shows before anything is blocked: "left edge strip, 14 phantom touches,
 * 92% confidence" is a decision the user can check, a bare rectangle is not.
 */
object ZoneAnalyzer {

    private const val CELLS_X = 40
    private const val CELLS_Y = 40

    /** Below this fraction of the screen a region is noise. */
    private const val MIN_AREA = 0.0012f

    /** Above this fraction the region is the user's own usage, not a fault. */
    private const val MAX_AREA = 0.32f

    data class Cluster(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val hits: Int,
        val weight: Float,
        val touches: Int = 0,
        val ghosts: Int = 0,
        val maxScore: Float = 0f
    ) {
        val area: Float get() = (right - left) * (bottom - top)
        val averageScore: Float get() = if (touches == 0) 0f else weight / touches
    }

    data class ZoneInsight(
        val zone: DeadZone,
        val touches: Int,
        val ghosts: Int,
        val averageScore: Float,
        val confidence: Float,
        val label: String,
        val toolLabel: String,
        val burst: Int = 0
    ) {
        val widthPercent: Float get() = zone.rightPercent - zone.leftPercent
        val heightPercent: Float get() = zone.bottomPercent - zone.topPercent
        val coveragePercent: Float get() = widthPercent * heightPercent * 100f
    }

    data class AnalysisReport(
        val totalTouches: Int,
        val ghostTouches: Int,
        val suspectTouches: Int,
        val zones: List<ZoneInsight>,
        val deviceName: String?,
        val durationMs: Long
    ) {
        val coverage: Float get() = zones.sumOf { it.coveragePercent.toDouble() }.toFloat().coerceIn(0f, 100f)
        val isEmpty: Boolean get() = zones.isEmpty()
        val confidence: Float get() = if (zones.isEmpty()) 0f else zones.map { it.confidence }.average().toFloat()

        /** One line that says what was found and how sure the app is. */
        fun headline(): String = when {
            totalTouches == 0 -> "No touch recorded"
            zones.isEmpty() -> "$totalTouches touches, nothing stable enough to block"
            zones.size == 1 -> "1 dead zone - ${(confidence * 100).toInt()}% confidence"
            else -> "${zones.size} dead zones - ${(confidence * 100).toInt()}% confidence"
        }
    }

    // ---------------------------------------------------------------------------------------
    // Clustering
    // ---------------------------------------------------------------------------------------

    fun clusters(samples: List<TouchMonitor.Sample>, minScore: Float): List<Cluster> {
        val mask = BooleanArray(CELLS_X * CELLS_Y)
        val hits = IntArray(CELLS_X * CELLS_Y)
        val weight = FloatArray(CELLS_X * CELLS_Y)

        for (sample in samples) {
            if (sample.score < minScore) continue
            val radius = if (sample.score >= 0.8f) 2 else 1
            val cx = (sample.xPercent * CELLS_X).toInt().coerceIn(0, CELLS_X - 1)
            val cy = (sample.yPercent * CELLS_Y).toInt().coerceIn(0, CELLS_Y - 1)
            for (dy in -radius..radius) {
                for (dx in -radius..radius) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until CELLS_X || y !in 0 until CELLS_Y) continue
                    val i = y * CELLS_X + x
                    mask[i] = true
                    hits[i]++
                    weight[i] += sample.score
                }
            }
        }

        val dilated = dilate(mask)
        val visited = BooleanArray(dilated.size)
        val out = ArrayList<Cluster>()
        val cellW = 1f / CELLS_X
        val cellH = 1f / CELLS_Y

        for (i in dilated.indices) {
            if (!dilated[i] || visited[i]) continue
            visited[i] = true
            val queue = ArrayDeque<Int>()
            queue.add(i)
            var minX = i % CELLS_X
            var maxX = minX
            var minY = i / CELLS_X
            var maxY = minY
            var totalHits = 0
            var totalWeight = 0f

            while (queue.isNotEmpty()) {
                val c = queue.poll() ?: break
                val x = c % CELLS_X
                val y = c / CELLS_X
                minX = minOf(minX, x); maxX = maxOf(maxX, x)
                minY = minOf(minY, y); maxY = maxOf(maxY, y)
                totalHits += hits[c]
                totalWeight += weight[c]
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = x + dx
                        val ny = y + dy
                        if (nx !in 0 until CELLS_X || ny !in 0 until CELLS_Y) continue
                        val n = ny * CELLS_X + nx
                        if (dilated[n] && !visited[n]) {
                            visited[n] = true
                            queue.add(n)
                        }
                    }
                }
            }

            // Dilation added a one-cell ring; take it back so the zone hugs the evidence, but never
            // pull a zone away from a screen edge it actually touches.
            out.add(
                Cluster(
                    left = if (minX == 0) 0f else ((minX + 1) * cellW).coerceAtMost(1f),
                    top = if (minY == 0) 0f else ((minY + 1) * cellH).coerceAtMost(1f),
                    right = if (maxX == CELLS_X - 1) 1f else (maxX * cellW).coerceAtLeast(0f),
                    bottom = if (maxY == CELLS_Y - 1) 1f else (maxY * cellH).coerceAtLeast(0f),
                    hits = totalHits,
                    weight = totalWeight
                )
            )
        }
        return out
    }

    private fun dilate(mask: BooleanArray): BooleanArray {
        val out = mask.copyOf()
        for (y in 0 until CELLS_Y) {
            for (x in 0 until CELLS_X) {
                if (!mask[y * CELLS_X + x]) continue
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = x + dx
                        val ny = y + dy
                        if (nx in 0 until CELLS_X && ny in 0 until CELLS_Y) {
                            out[ny * CELLS_X + nx] = true
                        }
                    }
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------------------------------
    // Report
    // ---------------------------------------------------------------------------------------

    fun report(
        samples: List<TouchMonitor.Sample>,
        orientation: Int = Configuration.ORIENTATION_PORTRAIT,
        minScore: Float = 0.45f,
        maxZones: Int = 6
    ): AnalysisReport {
        val device = samples.lastOrNull()?.deviceName
        val duration = if (samples.isEmpty()) 0L
        else (samples.last().time - samples.first().time).coerceAtLeast(0L)
        if (samples.isEmpty()) {
            return AnalysisReport(0, 0, 0, emptyList(), device, 0L)
        }

        val suspicious = samples.filter { it.score >= minScore }
        val accepted = ArrayList<Cluster>()
        clusters(samples, minScore)
            .map { cluster -> cluster.withEvidence(suspicious) }
            .filter { it.area in MIN_AREA..MAX_AREA }
            .filter { it.touches >= 2 || it.maxScore >= 0.9f }
            .sortedByDescending { it.weight }
            .forEach { candidate ->
                val covered = accepted.any { zone ->
                    val overlapX = maxOf(0f, minOf(zone.right, candidate.right) - maxOf(zone.left, candidate.left))
                    val overlapY = maxOf(0f, minOf(zone.bottom, candidate.bottom) - maxOf(zone.top, candidate.top))
                    overlapX * overlapY >= candidate.area * 0.7f
                }
                if (!covered && accepted.size < maxZones) accepted.add(candidate)
            }

        val zones = accepted.mapIndexed { index, cluster -> cluster.toInsight(index, orientation, suspicious) }
        return AnalysisReport(
            totalTouches = samples.size,
            ghostTouches = samples.count { it.verdict == TouchMonitor.Verdict.GHOST },
            suspectTouches = samples.count { it.verdict == TouchMonitor.Verdict.SUSPECT },
            zones = zones,
            deviceName = device,
            durationMs = duration
        )
    }

    fun zones(
        samples: List<TouchMonitor.Sample>,
        orientation: Int = Configuration.ORIENTATION_PORTRAIT,
        minScore: Float = 0.45f,
        maxZones: Int = 6
    ): List<DeadZone> = report(samples, orientation, minScore, maxZones).zones.map { it.zone }

    private fun Cluster.withEvidence(samples: List<TouchMonitor.Sample>): Cluster {
        var touches = 0
        var ghosts = 0
        var max = 0f
        for (sample in samples) {
            if (sample.xPercent in left..right && sample.yPercent in top..bottom) {
                touches++
                if (sample.verdict == TouchMonitor.Verdict.GHOST) ghosts++
                max = maxOf(max, sample.score)
            }
        }
        return copy(touches = touches, ghosts = ghosts, maxScore = max)
    }

    private fun Cluster.toInsight(
        index: Int,
        orientation: Int,
        samples: List<TouchMonitor.Sample>
    ): ZoneInsight {
        val inside = samples.filter { it.xPercent in left..right && it.yPercent in top..bottom }
        val tool = inside.firstOrNull()?.toolLabel ?: "Unknown"
        val burst = maxTouchesInWindow(inside, 3000L)

        val width = right - left
        val height = bottom - top
        val edge = left < 0.04f || right > 0.96f || top < 0.04f || bottom > 0.96f
        val thin = width < 0.14f || height < 0.14f

        // Evidence, not just count: how strong the touches are, how many there are, how many the
        // scorer called ghosts outright, and whether they arrived in a burst. A fault fires several
        // phantom touches within a second; a user tapping over five minutes does not.
        val ghostShare = if (touches == 0) 0f else ghosts.toFloat() / touches
        val burstShare = min(1f, burst / 3f)
        val confidence = (
            0.35f * averageScore +
                0.25f * min(1f, touches / 3f) +
                0.15f * ghostShare +
                0.25f * burstShare
            ).coerceIn(0f, 1f)

        val label = when {
            edge && thin -> "Edge strip"
            thin -> "Narrow strip"
            edge -> "Edge area"
            confidence >= 0.8f -> "Strong cluster"
            else -> "Cluster"
        }

        return ZoneInsight(
            zone = DeadZone(
                id = "ghost-${System.currentTimeMillis()}-$index",
                leftPercent = (left - 0.01f).coerceIn(0f, 1f),
                topPercent = (top - 0.01f).coerceIn(0f, 1f),
                rightPercent = (right + 0.01f).coerceIn(0f, 1f),
                bottomPercent = (bottom + 0.01f).coerceIn(0f, 1f),
                blockAll = false,
                orientation = orientation
            ),
            touches = touches,
            ghosts = ghosts,
            averageScore = averageScore,
            confidence = confidence,
            label = label,
            toolLabel = tool,
            burst = burst
        )
    }

    /** Largest number of touches that fit inside any [windowMs] sliding window. */
    private fun maxTouchesInWindow(samples: List<TouchMonitor.Sample>, windowMs: Long): Int {
        if (samples.isEmpty()) return 0
        val times = samples.map { it.time }.sorted()
        var best = 0
        var start = 0
        for (end in times.indices) {
            while (times[end] - times[start] > windowMs) start++
            best = maxOf(best, end - start + 1)
        }
        return best
    }

    /** Adds [fresh] to [existing], skipping zones that mostly cover an area already blocked. */
    fun merge(existing: List<DeadZone>, fresh: List<DeadZone>): List<DeadZone> {
        if (fresh.isEmpty()) return existing
        val merged = existing.toMutableList()
        for (candidate in fresh) {
            val duplicate = merged.any { zone ->
                if (zone.orientation != candidate.orientation) return@any false
                val overlapX = maxOf(
                    0f,
                    minOf(zone.rightPercent, candidate.rightPercent) -
                        maxOf(zone.leftPercent, candidate.leftPercent)
                )
                val overlapY = maxOf(
                    0f,
                    minOf(zone.bottomPercent, candidate.bottomPercent) -
                        maxOf(zone.topPercent, candidate.topPercent)
                )
                val area = (candidate.rightPercent - candidate.leftPercent) *
                    (candidate.bottomPercent - candidate.topPercent)
                area > 0f && overlapX * overlapY >= area * 0.6f
            }
            if (!duplicate) merged.add(candidate)
        }
        return merged
    }
}
