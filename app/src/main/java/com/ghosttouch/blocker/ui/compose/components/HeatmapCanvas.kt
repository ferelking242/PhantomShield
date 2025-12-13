package com.ghosttouch.blocker.ui.compose.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.ghosttouch.blocker.data.TouchEvent
import kotlin.math.max

class HeatmapData(
    val gridCellsX: Int = 20,
    val gridCellsY: Int = 30
) {
    private val data = Array(gridCellsX) { IntArray(gridCellsY) }
    private val _maxTouchCount = mutableIntStateOf(0)
    val maxTouchCount: Int by _maxTouchCount
    
    // Observable state to trigger recomposition
    private val _updateTrigger = mutableIntStateOf(0)
    val updateTrigger: Int by _updateTrigger
    
    fun addTouch(x: Float, y: Float, width: Float, height: Float) {
        if (width == 0f || height == 0f) return
        
        val cellX = (x / width * gridCellsX).toInt().coerceIn(0, gridCellsX - 1)
        val cellY = (y / height * gridCellsY).toInt().coerceIn(0, gridCellsY - 1)
        
        data[cellX][cellY]++
        _maxTouchCount.intValue = max(_maxTouchCount.intValue, data[cellX][cellY])
        _updateTrigger.intValue++ // Trigger recomposition
    }
    
    fun removeTouch(x: Float, y: Float, width: Float, height: Float) {
        if (width == 0f || height == 0f) return
        
        val cellX = (x / width * gridCellsX).toInt().coerceIn(0, gridCellsX - 1)
        val cellY = (y / height * gridCellsY).toInt().coerceIn(0, gridCellsY - 1)
        
        data[cellX][cellY] = 0  // Mark as touched (remove from untouched grid)
        _updateTrigger.intValue++ // Trigger recomposition
    }
    
    fun getCount(x: Int, y: Int): Int {
        return if (x in 0 until gridCellsX && y in 0 until gridCellsY) {
            data[x][y]
        } else {
            0
        }
    }
    
    fun clear() {
        for (i in data.indices) {
            for (j in data[i].indices) {
                data[i][j] = 0
            }
        }
        _maxTouchCount.intValue = 0
        _updateTrigger.intValue++
    }
    
    // Get all cells with touches above a threshold
    fun getHotspots(minTouchCount: Int = 1): List<HotspotCell> {
        val hotspots = mutableListOf<HotspotCell>()
        for (x in 0 until gridCellsX) {
            for (y in 0 until gridCellsY) {
                val count = data[x][y]
                if (count >= minTouchCount) {
                    hotspots.add(HotspotCell(x, y, count))
                }
            }
        }
        return hotspots
    }
}

data class HotspotCell(
    val x: Int,
    val y: Int,
    val touchCount: Int
)

@Composable
fun HeatmapCanvas(
    isDetecting: Boolean,
    heatmapData: HeatmapData,
    onTouchDetected: (TouchEvent) -> Unit,
    modifier: Modifier = Modifier,
    isTouchTestMode: Boolean = false
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(isDetecting, isTouchTestMode) {
                if (isDetecting) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val touchEvent = TouchEvent(
                            x = down.position.x,
                            y = down.position.y,
                            timestamp = System.currentTimeMillis(),
                            toolType = 0, // MotionEvent.TOOL_TYPE_FINGER
                            deviceId = -1,
                            deviceName = null,
                            action = 0 // MotionEvent.ACTION_DOWN
                        )
                        onTouchDetected(touchEvent)
                        
                        if (isTouchTestMode) {
                            // In touch test mode, remove touched cells from the grid
                            heatmapData.removeTouch(down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat())
                        } else {
                            // In ghost touch mode, add touches to the grid
                            heatmapData.addTouch(down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat())
                        }
                    }
                }
            }
    ) {
        // Observe updateTrigger to force recomposition
        val trigger = heatmapData.updateTrigger
        
        if (heatmapData.maxTouchCount == 0) return@Canvas
        
        val cellWidth = size.width / heatmapData.gridCellsX
        val cellHeight = size.height / heatmapData.gridCellsY
        
        // Define ghost touch threshold (3+ touches in same area = ghost)
        val ghostThreshold = 3
        
        for (x in 0 until heatmapData.gridCellsX) {
            for (y in 0 until heatmapData.gridCellsY) {
                val count = heatmapData.getCount(x, y)
                if (count > 0) {
                    // Simple binary coloring: normal vs ghost touch
                    val color = if (count >= ghostThreshold) {
                        // RED for ghost touch areas (high frequency = problem area)
                        Color(0xFFFF0000).copy(alpha = 0.6f)
                    } else {
                        // GREEN for normal touch areas
                        Color(0xFF00FF00).copy(alpha = 0.3f)
                    }
                    
                    drawRect(
                        color = color,
                        topLeft = Offset(x * cellWidth, y * cellHeight),
                        size = Size(cellWidth, cellHeight)
                    )
                }
            }
        }
    }
}

