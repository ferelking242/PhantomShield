package com.phantomshield.app.monitor

import android.content.res.Configuration
import com.phantomshield.app.data.DeadZone
import java.util.ArrayDeque

/**
 * Turns suspicious touches into dead zones.
 *
 * Every sample above the score floor is stamped into a coarse mask (a disc whose radius grows with
 * confidence), connected groups of cells are merged, and each group becomes one rectangle. That is
 * what "analyse, then block" means in practice: one zone per faulty strip instead of one per touch.
 */
object ZoneAnalyzer {

    private const val CELLS_X = 40
    private const val CELLS_Y = 40

    /** Below this fraction of the screen a cluster is considered noise. */
    private const val MIN_AREA = 0.0012f

    /** Above this fraction the cluster is the user's own usage, not a fault. */
    private const val MAX_AREA = 0.32f

    data class Cluster(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val hits: Int,
        val weight: Float,
        val touches: Int = 0,
        val maxScore: Float = 0f
    ) {
        val area: Float get() = (right - left) * (bottom - top)
        val averageScore: Float get() = if (hits == 0) 0f else weight / hits
    }

    fun clusters(samples: List<TouchMonitor.Sample>, minScore: Float): List<Cluster> {
        val mask = BooleanArray(CELLS_X * CELLS_Y)
        val hits = IntArray(CELLS_X * CELLS_Y)
        val weight = FloatArray(CELLS_X * CELLS_Y)

        for (sample in samples) {
            if (sample.score < minScore) continue
            val radius = when {
                sample.score >= 0.8f -> 2
                sample.score >= 0.65f -> 1
                else -> 1
            }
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

        val visited = BooleanArray(mask.size)
        val out = ArrayList<Cluster>()
        val cellW = 1f / CELLS_X
        val cellH = 1f / CELLS_Y

        for (i in mask.indices) {
            if (!mask[i] || visited[i]) continue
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
                val c = queue.poll()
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
                        if (mask[n] && !visited[n]) {
                            visited[n] = true
                            queue.add(n)
                        }
                    }
                }
            }

            out.add(
                Cluster(
                    left = minX * cellW,
                    top = minY * cellH,
                    right = (maxX + 1) * cellW,
                    bottom = (maxY + 1) * cellH,
                    hits = totalHits,
                    weight = totalWeight
                )
            )
        }
        return out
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
                val overlap = overlapX * overlapY
                val area = (candidate.rightPercent - candidate.leftPercent) *
                    (candidate.bottomPercent - candidate.topPercent)
                area > 0f && overlap >= area * 0.6f
            }
            if (!duplicate) merged.add(candidate)
        }
        return merged
    }

    private fun Cluster.withTouches(samples: List<TouchMonitor.Sample>): Cluster {
        var count = 0
        var max = 0f
        for (sample in samples) {
            if (sample.xPercent in left..right && sample.yPercent in top..bottom) {
                count++
                max = maxOf(max, sample.score)
            }
        }
        return copy(touches = count, maxScore = max)
    }

    fun zones(
        samples: List<TouchMonitor.Sample>,
        orientation: Int = Configuration.ORIENTATION_PORTRAIT,
        minScore: Float = 0.45f,
        maxZones: Int = 6
    ): List<DeadZone> {
        if (samples.isEmpty()) return emptyList()

        val suspicious = samples.filter { it.score >= minScore }
        val accepted = ArrayList<Cluster>()
        clusters(samples, minScore)
            .map { cluster -> cluster.withTouches(suspicious) }
            .filter { it.area in MIN_AREA..MAX_AREA }
            .filter { it.touches >= 2 || it.maxScore >= 0.9f }
            .sortedByDescending { it.weight }
            .forEach { candidate ->
                val covered = accepted.any { zone ->
                    val overlapX = maxOf(0f, minOf(zone.right, candidate.right) - maxOf(zone.left, candidate.left))
                    val overlapY = maxOf(0f, minOf(zone.bottom, candidate.bottom) - maxOf(zone.top, candidate.top))
                    val overlap = overlapX * overlapY
                    overlap > 0f && overlap >= candidate.area * 0.7f
                }
                if (!covered && accepted.size < maxZones) accepted.add(candidate)
            }

        return accepted.mapIndexed { index, cluster ->
            DeadZone(
                id = "ghost-${System.currentTimeMillis()}-$index",
                leftPercent = (cluster.left - 0.01f).coerceIn(0f, 1f),
                topPercent = (cluster.top - 0.01f).coerceIn(0f, 1f),
                rightPercent = (cluster.right + 0.01f).coerceIn(0f, 1f),
                bottomPercent = (cluster.bottom + 0.01f).coerceIn(0f, 1f),
                blockAll = false,
                orientation = orientation
            )
        }
    }
}
