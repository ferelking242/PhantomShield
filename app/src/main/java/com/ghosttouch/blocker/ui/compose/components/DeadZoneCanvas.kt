package com.ghosttouch.blocker.ui.compose.components

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.ghosttouch.blocker.data.DeadZone
import com.ghosttouch.blocker.ui.theme.DeadZoneBorder
import com.ghosttouch.blocker.ui.theme.DeadZoneOverlay
import com.ghosttouch.blocker.ui.theme.DrawingBorder
import com.ghosttouch.blocker.ui.theme.DrawingZone
import com.ghosttouch.blocker.utils.LogManager
import kotlin.math.max
import kotlin.math.min

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun DeadZoneCanvas(
    deadZones: List<DeadZone>,
    isDrawingEnabled: Boolean,
    onZoneCreated: (DeadZone) -> Unit,
    activeZone: DeadZone? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    
    // Track screen dimensions and update when configuration changes (rotation)
    val screenSize = remember(configuration) {
        val windowManager = context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager
        val display = windowManager.defaultDisplay
        val point = android.graphics.Point()
        display.getRealSize(point)
        val size = Size(point.x.toFloat(), point.y.toFloat())
        LogManager.i("DeadZoneCanvas", "Screen size updated: ${point.x}x${point.y}, orientation=${configuration.orientation}")
        size
    }
    
    var drawStart by remember { mutableStateOf<Offset?>(null) }
    var drawEnd by remember { mutableStateOf<Offset?>(null) }
    var isDrawing by remember { mutableStateOf(false) }
    
    // Filter zones for current orientation and log
    val currentOrientationZones = remember(deadZones, configuration.orientation) {
        val filtered = deadZones.filter { it.matchesOrientation(configuration.orientation) }
        LogManager.i("DeadZoneCanvas", "Filtered zones for ${if (configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT) "Portrait" else "Landscape"}: ${filtered.size} of ${deadZones.size}")
        filtered
    }
    
    // Log when dead zones are rendered
    LaunchedEffect(currentOrientationZones.size, screenSize) {
        LogManager.d("DeadZoneCanvas", "Rendering ${currentOrientationZones.size} zones with screen size: ${screenSize.width.toInt()}x${screenSize.height.toInt()}")
        currentOrientationZones.forEachIndexed { index, zone ->
            val absZone = zone.toAbsoluteCoordinates(screenSize.width.toInt(), screenSize.height.toInt())
            LogManager.d("DeadZoneCanvas", "Zone $index (${zone.getOrientationName()}): relative[${zone.leftPercent}-${zone.rightPercent}, ${zone.topPercent}-${zone.bottomPercent}] -> absolute[${absZone.left.toInt()}-${absZone.right.toInt()}, ${absZone.top.toInt()}-${absZone.bottom.toInt()}]")
        }
    }
    
    val textMeasurer = rememberTextMeasurer()
    
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInteropFilter { event ->
                if (!isDrawingEnabled) return@pointerInteropFilter false
                
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        isDrawing = true
                        drawStart = Offset(event.x, event.y)
                        drawEnd = Offset(event.x, event.y)
                        LogManager.d("DeadZoneCanvas", "Drawing started at (${event.x}, ${event.y}), toolType=${event.getToolType(0)}")
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (isDrawing) {
                            drawEnd = Offset(event.x, event.y)
                            true
                        } else false
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isDrawing) {
                            isDrawing = false
                            val start = drawStart
                            val end = drawEnd
                            
                            if (start != null && end != null) {
                                val minSize = 30f // Smaller minimum for stylus precision
                                val width = kotlin.math.abs(end.x - start.x)
                                val height = kotlin.math.abs(end.y - start.y)
                                
                                LogManager.d("DeadZoneCanvas", "Drawing ended: width=$width, height=$height, minSize=$minSize")
                                
                                if (width > minSize && height > minSize) {
                                    // Use actual screen size and current orientation
                                    val zone = DeadZone.fromAbsoluteCoordinates(
                                        start.x, start.y,
                                        end.x, end.y,
                                        screenSize.width.toInt(),
                                        screenSize.height.toInt(),
                                        blockAll = false,
                                        orientation = configuration.orientation
                                    )
                                    LogManager.i("DeadZoneCanvas", "Zone created for ${zone.getOrientationName()}: ${zone.leftPercent}-${zone.rightPercent}, ${zone.topPercent}-${zone.bottomPercent}")
                                    onZoneCreated(zone)
                                } else {
                                    LogManager.d("DeadZoneCanvas", "Zone too small, not creating")
                                }
                            }
                            
                            drawStart = null
                            drawEnd = null
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        
        // Draw only zones for current orientation
        currentOrientationZones.forEach { zone ->
            val absZone = zone.toAbsoluteCoordinates(screenSize.width.toInt(), screenSize.height.toInt())
            val rect = Rect(
                offset = Offset(absZone.left, absZone.top),
                size = Size(absZone.getWidth(), absZone.getHeight())
            )
            
            // Fill
            drawRect(
                color = DeadZoneOverlay,
                topLeft = rect.topLeft,
                size = rect.size
            )
            
            // Border
            drawRect(
                color = DeadZoneBorder,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = 4f)
            )
            
            // Label
            val label = if (zone.blockAll) "Block All" else "Finger Only"
            val textLayoutResult = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 14.sp
                )
            )
            
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = Offset(
                    rect.center.x - textLayoutResult.size.width / 2,
                    rect.center.y - textLayoutResult.size.height / 2
                )
            )
        }
        
    
    // Draw active zone (being edited)
    if (activeZone != null && activeZone.matchesOrientation(configuration.orientation)) {
        val absZone = activeZone.toAbsoluteCoordinates(screenSize.width.toInt(), screenSize.height.toInt())
        val rect = Rect(
            offset = Offset(absZone.left, absZone.top),
            size = Size(absZone.getWidth(), absZone.getHeight())
        )
        
        // Fill - Green ish for active editing
        drawRect(
            color = Color(0x4000FF00),
            topLeft = rect.topLeft,
            size = rect.size
        )
        
        // Border - Dashed or just bright green
        drawRect(
            color = Color.Green,
            topLeft = rect.topLeft,
            size = rect.size,
            style = Stroke(width = 6f)
        )
        
        // Label
        val label = "Editing..."
        val textLayoutResult = textMeasurer.measure(
            text = label,
            style = TextStyle(
                color = Color.White,
                fontSize = 14.sp
            )
        )
        
        drawText(
            textLayoutResult = textLayoutResult,
            topLeft = Offset(
                rect.center.x - textLayoutResult.size.width / 2,
                rect.center.y - textLayoutResult.size.height / 2
            )
        )
    }
    
        // Draw current drawing
        val start = drawStart
        val end = drawEnd
        if (start != null && end != null) {
            val left = min(start.x, end.x)
            val top = min(start.y, end.y)
            val right = max(start.x, end.x)
            val bottom = max(start.y, end.y)
            
            val rect = Rect(
                offset = Offset(left, top),
                size = Size(right - left, bottom - top)
            )
            
            // Fill
            drawRect(
                color = DrawingZone,
                topLeft = rect.topLeft,
                size = rect.size
            )
            
            // Border
            drawRect(
                color = DrawingBorder,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = 4f)
            )
            
            // Show size while drawing
            val sizeText = "${rect.width.toInt()} x ${rect.height.toInt()} px"
            val textLayoutResult = textMeasurer.measure(
                text = sizeText,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 12.sp
                )
            )
            
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = Offset(
                    rect.center.x - textLayoutResult.size.width / 2,
                    rect.center.y - textLayoutResult.size.height / 2
                )
            )
        }
    }
}

