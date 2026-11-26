package com.example.ui.components

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CandlePoint
import com.example.data.ChartDrawing
import com.example.data.ChartLineStyle
import com.example.data.ChartTimezone
import com.example.data.ChartViewportProjection
import com.example.data.DrawingExtendMode
import com.example.data.DrawingLineEnd
import com.example.data.DrawingStatsMode
import com.example.data.DrawingStatsPosition
import com.example.data.DrawingStyleDefaults
import com.example.data.DrawingTextHAlign
import com.example.data.DrawingTextVAlign
import com.example.data.DrawingTool
import com.example.data.HoveredCandleInfo
import com.example.data.MagnetMode
import com.example.data.PriceFormatter
import com.example.data.SnappedChartPoint
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hit-tests a tap in Canvas pixels against all visible chart-anchored drawings.
 * Returns the topmost matching drawing ID or null.
 */
fun findDrawingAtPoint(
    xPx: Float,
    yPx: Float,
    drawings: List<ChartDrawing>,
    projection: ChartViewportProjection,
    candles: List<CandlePoint>,
    barDurationSec: Int,
    hitSlopPx: Float,
): String? {
    if (!projection.valid || drawings.isEmpty()) return null
    val plotRight = projection.plotRightXPx.takeIf { it > 10f } ?: 2000f
    val plotBottom = projection.plotBottomYPx.takeIf { it > 10f } ?: 2000f

    for (d in drawings.asReversed()) {
        val sx = projection.timeToXPx(d.startTimeSec, candles, barDurationSec)
        val sy = projection.priceToYPx(d.startPrice)
        val ex = projection.timeToXPx(d.endTimeSec, candles, barDurationSec)
        val ey = projection.priceToYPx(d.endPrice)

        val hit = when (d.tool) {
            DrawingTool.TREND_LINE, DrawingTool.RAY -> {
                val (pA, pB) = computeExtendedLineEndpoints(
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    extendMode = if (d.tool == DrawingTool.RAY) DrawingExtendMode.RIGHT else d.extendMode,
                    plotRight = plotRight,
                    plotBottom = plotBottom,
                )
                distanceToSegment(xPx, yPx, pA.x, pA.y, pB.x, pB.y) <= hitSlopPx
            }

            DrawingTool.RECTANGLE -> {
                val rawLeft = min(sx, ex)
                val rawRight = max(sx, ex)
                val left = if (d.extendMode == DrawingExtendMode.LEFT || d.extendMode == DrawingExtendMode.BOTH) 0f else rawLeft
                val right = if (d.extendMode == DrawingExtendMode.RIGHT || d.extendMode == DrawingExtendMode.BOTH) plotRight else rawRight
                val top = min(sy, ey)
                val bottom = max(sy, ey)
                val nearBorder =
                    distanceToSegment(xPx, yPx, left, top, right, top) <= hitSlopPx ||
                        distanceToSegment(xPx, yPx, left, bottom, right, bottom) <= hitSlopPx ||
                        distanceToSegment(xPx, yPx, left, top, left, bottom) <= hitSlopPx ||
                        distanceToSegment(xPx, yPx, right, top, right, bottom) <= hitSlopPx
                val inside = xPx in left..right && yPx in top..bottom
                nearBorder || inside
            }

            DrawingTool.HORIZONTAL_LINE -> abs(yPx - sy) <= hitSlopPx

            DrawingTool.HORIZONTAL_RAY -> abs(yPx - sy) <= hitSlopPx && xPx >= sx - hitSlopPx

            DrawingTool.VERTICAL_LINE -> abs(xPx - sx) <= hitSlopPx

            DrawingTool.FIB_RETRACEMENT, DrawingTool.MEASURE, DrawingTool.LONG_POSITION, DrawingTool.SHORT_POSITION -> {
                val left = min(sx, ex) - hitSlopPx * 0.4f
                val right = max(sx, ex).coerceAtLeast(min(sx, ex) + 120f) + hitSlopPx * 0.4f
                val extraY = d.stopPrice?.let { projection.priceToYPx(it) } ?: ey
                val top = min(min(sy, ey), extraY) - hitSlopPx * 0.4f
                val bottom = max(max(sy, ey), extraY) + hitSlopPx * 0.4f
                xPx in left..right && yPx in top..bottom
            }

            DrawingTool.BRUSH -> {
                if (d.brushPoints.size < 2) {
                    hypot(xPx - sx, yPx - sy) <= hitSlopPx
                } else {
                    var found = false
                    for (i in 0 until d.brushPoints.lastIndex) {
                        val ax = projection.timeToXPx(d.brushPoints[i].first, candles, barDurationSec)
                        val ay = projection.priceToYPx(d.brushPoints[i].second)
                        val bx = projection.timeToXPx(d.brushPoints[i + 1].first, candles, barDurationSec)
                        val by = projection.priceToYPx(d.brushPoints[i + 1].second)
                        if (distanceToSegment(xPx, yPx, ax, ay, bx, by) <= hitSlopPx) {
                            found = true
                            break
                        }
                    }
                    found
                }
            }

            DrawingTool.TEXT_NOTE -> {
                abs(xPx - sx) <= hitSlopPx * 3.2f && abs(yPx - sy) <= hitSlopPx * 1.4f
            }

            DrawingTool.CURSOR, DrawingTool.CROSSHAIR -> false
        }

        if (hit) return d.id
    }
    return null
}

/**
 * Chart-Anchored TradingView Drawing & Crosshair Overlay.
 * Every drawing is stored in true (timeSec, price) coordinates and projected live via
 * ChartViewportProjection so drawings stay 1:1 fused with candles during pan, zoom,
 * vertical scaling, and timeframe switching.
 */
@Composable
fun DrawingCanvasOverlay(
    drawings: List<ChartDrawing>,
    selectedDrawingId: String?,
    activeTool: DrawingTool,
    magnetMode: MagnetMode,
    isAngleLockEnabled: Boolean,
    toolDefaults: Map<DrawingTool, DrawingStyleDefaults>,
    activeColorHex: Long,
    activeStrokeWidth: Float,
    areDrawingsVisible: Boolean,
    isLightCanvas: Boolean,
    candles: List<CandlePoint>,
    barDurationSec: Int,
    projection: ChartViewportProjection,
    hoveredCandle: HoveredCandleInfo?,
    decimals: Int,
    timezone: ChartTimezone,
    onAddDrawing: (ChartDrawing) -> Unit,
    onUpdateDrawingLive: (ChartDrawing) -> Unit,
    onCommitDrawingEdit: (ChartDrawing) -> Unit,
    onCrosshairScrub: (Long?, Float?, Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val weakMagnetRadiusPx = with(density) { 36.dp.toPx() }
    val densityPx = density.density

    var draftStart by remember { mutableStateOf<SnappedChartPoint?>(null) }
    var draftEnd by remember { mutableStateOf<SnappedChartPoint?>(null) }
    var draftBrushPoints by remember { mutableStateOf<List<Pair<Long, Double>>>(emptyList()) }
    var activeSnapIndicator by remember { mutableStateOf<SnappedChartPoint?>(null) }
    var canvasWidth by remember { mutableFloatStateOf(1f) }
    var canvasHeight by remember { mutableFloatStateOf(1f) }
    var pendingNotePoint by remember { mutableStateOf<SnappedChartPoint?>(null) }

    val latestProjection by rememberUpdatedState(projection)
    val latestCandles by rememberUpdatedState(candles)
    val latestBarDur by rememberUpdatedState(barDurationSec)
    val latestMagnet by rememberUpdatedState(magnetMode)
    val latestAngleLock by rememberUpdatedState(isAngleLockEnabled)
    val latestToolDefaults by rememberUpdatedState(toolDefaults)
    val latestColor by rememberUpdatedState(activeColorHex)
    val latestStroke by rememberUpdatedState(activeStrokeWidth)

    fun snapPoint(pos: Offset): SnappedChartPoint {
        val proj = latestProjection
        if (!proj.valid) {
            val fallbackTime = latestCandles.lastOrNull()?.timeSec ?: (System.currentTimeMillis() / 1000L)
            val fallbackPrice = latestCandles.lastOrNull()?.close?.toDouble() ?: 0.0
            return SnappedChartPoint(fallbackTime, fallbackPrice, pos.x, pos.y, null)
        }
        return proj.snapWithMagnet(
            xPx = pos.x,
            yPx = pos.y,
            candles = latestCandles,
            barDurationSec = latestBarDur,
            magnetMode = latestMagnet,
            weakRadiusPx = weakMagnetRadiusPx,
        )
    }

    /**
     * Snaps [targetPx] relative to [anchorPx] onto exact 45° increments (0°, ±45°, ±90°, ±135°, 180°)
     * matching TradingView's Shift / Angle-Lock trendline mode.
     */
    fun snapWithAngleLock(anchorPx: Offset, targetPx: Offset): SnappedChartPoint {
        val proj = latestProjection
        val dx = targetPx.x - anchorPx.x
        val dy = targetPx.y - anchorPx.y
        val dist = hypot(dx, dy)
        if (!proj.valid || dist < 4f) {
            return snapPoint(targetPx)
        }
        val rawRad = atan2(dy.toDouble(), dx.toDouble())
        val step = PI / 4.0
        val snappedRad = (rawRad / step).roundToInt() * step
        val sx = anchorPx.x + (dist * cos(snappedRad)).toFloat()
        val sy = anchorPx.y + (dist * sin(snappedRad)).toFloat()

        // Screen Y grows downward; invert for standard chart angle readout (-90°..+90° / 180°)
        val chartDeg = (-Math.toDegrees(snappedRad)).roundToInt()
        val normalizedDeg = when (chartDeg) {
            -180 -> 180
            -0 -> 0
            else -> chartDeg
        }
        val timeSec = proj.xPxToTime(sx, latestCandles, latestBarDur)
        val price = proj.yPxToPrice(sy)
        return SnappedChartPoint(
            timeSec = timeSec,
            price = price,
            xPx = sx,
            yPx = sy,
            snapTag = "${normalizedDeg}°",
        )
    }

    fun buildDrawingWithDefaults(
        id: String,
        tool: DrawingTool,
        startTimeSec: Long,
        startPrice: Double,
        endTimeSec: Long,
        endPrice: Double,
        stopPrice: Double? = null,
        brushPoints: List<Pair<Long, Double>> = emptyList(),
        text: String = "",
        defaultColorHex: Long = latestColor,
        defaultLineStyle: ChartLineStyle = ChartLineStyle.SOLID,
        defaultShowPriceLabels: Boolean = false,
        defaultExtendMode: DrawingExtendMode = DrawingExtendMode.NONE,
    ): ChartDrawing {
        val defaultTextColor = if (isLightCanvas) 0xFF131722L else 0xFFFFFFFFL
        val base = ChartDrawing(
            id = id,
            tool = tool,
            startTimeSec = startTimeSec,
            startPrice = startPrice,
            endTimeSec = endTimeSec,
            endPrice = endPrice,
            stopPrice = stopPrice,
            brushPoints = brushPoints,
            colorHex = defaultColorHex,
            fillColorHex = defaultColorHex,
            fillAlpha = 0.18f,
            strokeWidth = latestStroke,
            lineStyle = defaultLineStyle,
            extendMode = defaultExtendMode,
            showPriceLabels = defaultShowPriceLabels,
            text = text,
            textColorHex = defaultTextColor,
        )
        val saved = latestToolDefaults[tool] ?: return base
        val applied = saved.applyTo(base)
        // For neutral/non-semantic tools, honor active toolbar color/stroke if user toggled them
        return if (tool == DrawingTool.MEASURE || tool == DrawingTool.LONG_POSITION || tool == DrawingTool.SHORT_POSITION) {
            applied.copy(colorHex = defaultColorHex, fillColorHex = defaultColorHex)
        } else {
            applied.copy(
                colorHex = latestColor,
                fillColorHex = if (tool == DrawingTool.RECTANGLE) saved.fillColorHex else latestColor,
                strokeWidth = latestStroke,
            )
        }
    }

    val gestureModifier = when (activeTool) {
        DrawingTool.CURSOR -> Modifier

        DrawingTool.CROSSHAIR -> {
            Modifier
                .pointerInput(activeTool, canvasWidth, canvasHeight) {
                    detectTapGestures { pos ->
                        val proj = latestProjection
                        val timeSec = if (proj.valid && latestCandles.isNotEmpty()) {
                            proj.xPxToTime(pos.x, latestCandles, latestBarDur)
                        } else {
                            null
                        }
                        val xf = (pos.x / canvasWidth.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val yf = (pos.y / canvasHeight.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onCrosshairScrub(timeSec, xf, yf)
                    }
                }
                .pointerInput(activeTool, canvasWidth, canvasHeight) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val proj = latestProjection
                            val timeSec = if (proj.valid && latestCandles.isNotEmpty()) {
                                proj.xPxToTime(start.x, latestCandles, latestBarDur)
                            } else {
                                null
                            }
                            onCrosshairScrub(
                                timeSec,
                                (start.x / canvasWidth.coerceAtLeast(1f)).coerceIn(0f, 1f),
                                (start.y / canvasHeight.coerceAtLeast(1f)).coerceIn(0f, 1f),
                            )
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val proj = latestProjection
                            val timeSec = if (proj.valid && latestCandles.isNotEmpty()) {
                                proj.xPxToTime(change.position.x, latestCandles, latestBarDur)
                            } else {
                                null
                            }
                            onCrosshairScrub(
                                timeSec,
                                (change.position.x / canvasWidth.coerceAtLeast(1f)).coerceIn(0f, 1f),
                                (change.position.y / canvasHeight.coerceAtLeast(1f)).coerceIn(0f, 1f),
                            )
                        },
                    )
                }
        }

        DrawingTool.HORIZONTAL_LINE,
        DrawingTool.HORIZONTAL_RAY,
        DrawingTool.VERTICAL_LINE,
        DrawingTool.TEXT_NOTE -> {
            Modifier.pointerInput(activeTool) {
                detectTapGestures { pos ->
                    if (!latestProjection.valid) return@detectTapGestures
                    val snapped = snapPoint(pos)
                    when (activeTool) {
                        DrawingTool.HORIZONTAL_LINE -> {
                            onAddDrawing(
                                buildDrawingWithDefaults(
                                    id = UUID.randomUUID().toString(),
                                    tool = DrawingTool.HORIZONTAL_LINE,
                                    startTimeSec = snapped.timeSec,
                                    startPrice = snapped.price,
                                    endTimeSec = snapped.timeSec,
                                    endPrice = snapped.price,
                                    defaultLineStyle = ChartLineStyle.DASHED,
                                    defaultShowPriceLabels = true,
                                )
                            )
                        }

                        DrawingTool.HORIZONTAL_RAY -> {
                            onAddDrawing(
                                buildDrawingWithDefaults(
                                    id = UUID.randomUUID().toString(),
                                    tool = DrawingTool.HORIZONTAL_RAY,
                                    startTimeSec = snapped.timeSec,
                                    startPrice = snapped.price,
                                    endTimeSec = snapped.timeSec + latestBarDur.toLong() * 20L,
                                    endPrice = snapped.price,
                                    defaultShowPriceLabels = true,
                                )
                            )
                        }

                        DrawingTool.VERTICAL_LINE -> {
                            onAddDrawing(
                                buildDrawingWithDefaults(
                                    id = UUID.randomUUID().toString(),
                                    tool = DrawingTool.VERTICAL_LINE,
                                    startTimeSec = snapped.timeSec,
                                    startPrice = snapped.price,
                                    endTimeSec = snapped.timeSec,
                                    endPrice = snapped.price,
                                    defaultLineStyle = ChartLineStyle.DASHED,
                                )
                            )
                        }

                        DrawingTool.TEXT_NOTE -> {
                            pendingNotePoint = snapped
                        }

                        else -> Unit
                    }
                }
            }
        }

        DrawingTool.BRUSH -> {
            Modifier.pointerInput(activeTool) {
                detectDragGestures(
                    onDragStart = { start ->
                        if (!latestProjection.valid) return@detectDragGestures
                        val sp = snapPoint(start)
                        draftBrushPoints = listOf(sp.timeSec to sp.price)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        if (!latestProjection.valid) return@detectDragGestures
                        val sp = snapPoint(change.position)
                        draftBrushPoints = draftBrushPoints + (sp.timeSec to sp.price)
                    },
                    onDragEnd = {
                        if (draftBrushPoints.size >= 2) {
                            val first = draftBrushPoints.first()
                            val last = draftBrushPoints.last()
                            onAddDrawing(
                                buildDrawingWithDefaults(
                                    id = UUID.randomUUID().toString(),
                                    tool = DrawingTool.BRUSH,
                                    startTimeSec = first.first,
                                    startPrice = first.second,
                                    endTimeSec = last.first,
                                    endPrice = last.second,
                                    brushPoints = draftBrushPoints,
                                )
                            )
                        }
                        draftBrushPoints = emptyList()
                    },
                    onDragCancel = {
                        draftBrushPoints = emptyList()
                    },
                )
            }
        }

        else -> {
            Modifier.pointerInput(activeTool) {
                detectDragGestures(
                    onDragStart = { start ->
                        if (!latestProjection.valid) return@detectDragGestures
                        val sp = snapPoint(start)
                        draftStart = sp
                        draftEnd = sp
                        activeSnapIndicator = sp.takeIf { it.snapTag != null }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        if (!latestProjection.valid) return@detectDragGestures
                        val startPt = draftStart
                        val useAngleLock = latestAngleLock &&
                            startPt != null &&
                            (activeTool == DrawingTool.TREND_LINE || activeTool == DrawingTool.RAY)
                        val sp = if (useAngleLock && startPt != null) {
                            snapWithAngleLock(Offset(startPt.xPx, startPt.yPx), change.position)
                        } else {
                            snapPoint(change.position)
                        }
                        draftEnd = sp
                        activeSnapIndicator = sp.takeIf { it.snapTag != null }
                    },
                    onDragEnd = {
                        val s = draftStart
                        val e = draftEnd
                        if (s != null && e != null) {
                            val deltaPrice = abs(e.price - s.price)
                            val fallbackDelta = (abs(latestProjection.refPriceHigh - latestProjection.refPriceLow) * 0.08)
                                .coerceAtLeast(0.0001)
                            val effDelta = if (deltaPrice > 1e-8) deltaPrice else fallbackDelta
                            val stopPrice = when (activeTool) {
                                DrawingTool.LONG_POSITION -> s.price - effDelta * 0.5
                                DrawingTool.SHORT_POSITION -> s.price + effDelta * 0.5
                                else -> null
                            }
                            val color = when (activeTool) {
                                DrawingTool.MEASURE -> if (e.price >= s.price) 0xFF089981L else 0xFFF23645L
                                DrawingTool.LONG_POSITION -> 0xFF089981L
                                DrawingTool.SHORT_POSITION -> 0xFFF23645L
                                else -> latestColor
                            }
                            onAddDrawing(
                                buildDrawingWithDefaults(
                                    id = UUID.randomUUID().toString(),
                                    tool = activeTool,
                                    startTimeSec = s.timeSec,
                                    startPrice = s.price,
                                    endTimeSec = e.timeSec,
                                    endPrice = e.price,
                                    stopPrice = stopPrice,
                                    defaultColorHex = color,
                                    defaultExtendMode = if (activeTool == DrawingTool.RAY) DrawingExtendMode.RIGHT else DrawingExtendMode.NONE,
                                )
                            )
                        }
                        draftStart = null
                        draftEnd = null
                        activeSnapIndicator = null
                    },
                    onDragCancel = {
                        draftStart = null
                        draftEnd = null
                        activeSnapIndicator = null
                    },
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier),
        ) {
            canvasWidth = size.width
            canvasHeight = size.height

            val plotRight = projection.plotRightXPx.takeIf { it > 10f } ?: size.width
            val plotBottom = projection.plotBottomYPx.takeIf { it > 10f } ?: size.height

            if (projection.valid && areDrawingsVisible) {
                clipRect(left = 0f, top = 0f, right = plotRight, bottom = plotBottom) {
                    drawings.forEach { d ->
                        drawChartAnchoredShape(
                            drawing = d,
                            isSelected = d.id == selectedDrawingId,
                            projection = projection,
                            candles = candles,
                            barDurationSec = barDurationSec,
                            plotRight = plotRight,
                            plotBottom = plotBottom,
                            isLightCanvas = isLightCanvas,
                            decimals = decimals,
                            densityPx = densityPx,
                        )
                    }

                    // Live Brush Preview
                    if (draftBrushPoints.size >= 2) {
                        drawAnchoredBrushStroke(
                            points = draftBrushPoints,
                            projection = projection,
                            candles = candles,
                            barDurationSec = barDurationSec,
                            color = Color(activeColorHex),
                            strokeWidth = activeStrokeWidth * densityPx.coerceAtMost(2.5f),
                        )
                    }

                    // Live 2-point Drag Preview
                    val s = draftStart
                    val e = draftEnd
                    if (s != null && e != null && activeTool != DrawingTool.CURSOR && activeTool != DrawingTool.CROSSHAIR) {
                        val deltaPrice = abs(e.price - s.price)
                        val fallbackDelta = (abs(projection.refPriceHigh - projection.refPriceLow) * 0.08).coerceAtLeast(0.0001)
                        val effDelta = if (deltaPrice > 1e-8) deltaPrice else fallbackDelta
                        val stopPrice = when (activeTool) {
                            DrawingTool.LONG_POSITION -> s.price - effDelta * 0.5
                            DrawingTool.SHORT_POSITION -> s.price + effDelta * 0.5
                            else -> null
                        }
                        val color = when (activeTool) {
                            DrawingTool.MEASURE -> if (e.price >= s.price) 0xFF089981L else 0xFFF23645L
                            DrawingTool.LONG_POSITION -> 0xFF089981L
                            DrawingTool.SHORT_POSITION -> 0xFFF23645L
                            else -> activeColorHex
                        }
                        drawChartAnchoredShape(
                            drawing = buildDrawingWithDefaults(
                                id = "draft",
                                tool = activeTool,
                                startTimeSec = s.timeSec,
                                startPrice = s.price,
                                endTimeSec = e.timeSec,
                                endPrice = e.price,
                                stopPrice = stopPrice,
                                defaultColorHex = color,
                                defaultExtendMode = if (activeTool == DrawingTool.RAY) DrawingExtendMode.RIGHT else DrawingExtendMode.NONE,
                            ),
                            isSelected = true,
                            projection = projection,
                            candles = candles,
                            barDurationSec = barDurationSec,
                            plotRight = plotRight,
                            plotBottom = plotBottom,
                            isLightCanvas = isLightCanvas,
                            decimals = decimals,
                            densityPx = densityPx,
                        )
                    }
                }

                // Right-axis Price Labels for drawings with showPriceLabels enabled (rendered cleanly on axis edge!)
                drawings.forEach { d ->
                    if (d.showPriceLabels) {
                        drawAxisPriceLabelsForDrawing(
                            drawing = d,
                            projection = projection,
                            plotRight = plotRight,
                            plotBottom = plotBottom,
                            decimals = decimals,
                        )
                    }
                }
            }

            // Magnet Snap Indicator Ring + OHLC tag (H/L/O/C)
            activeSnapIndicator?.let { snap ->
                drawCircle(
                    color = TvAccentBlue.copy(alpha = 0.25f),
                    radius = 16f,
                    center = Offset(snap.xPx, snap.yPx),
                )
                drawCircle(
                    color = TvAccentBlue,
                    radius = 8f,
                    center = Offset(snap.xPx, snap.yPx),
                    style = Stroke(width = 3f),
                )
                snap.snapTag?.let { tag ->
                    drawNativeBadge(
                        text = "$tag ${PriceFormatter.formatPrice(snap.price, decimals)}",
                        x = snap.xPx + 14f,
                        y = snap.yPx - 14f,
                        bgColor = android.graphics.Color.parseColor("#2962FF"),
                        textColor = android.graphics.Color.WHITE,
                    )
                }
            }

            // Interactive Crosshair Inspect Overlay
            if (activeTool == DrawingTool.CROSSHAIR && hoveredCandle?.touchXFrac != null) {
                val cx = hoveredCandle.touchXFrac * size.width
                val cy = (hoveredCandle.touchYFrac ?: 0.5f) * size.height
                val crossColor = if (isLightCanvas) Color(0xFF787B86) else Color(0xFF9598A1)
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))

                drawLine(crossColor, Offset(cx, 0f), Offset(cx, plotBottom), strokeWidth = 2f, pathEffect = dash)
                drawLine(crossColor, Offset(0f, cy), Offset(plotRight, cy), strokeWidth = 2f, pathEffect = dash)
                drawCircle(color = TvAccentBlue, radius = 6f, center = Offset(cx, cy))

                val exactPrice = if (projection.valid) projection.yPxToPrice(cy) else hoveredCandle.close.toDouble()
                drawNativeBadge(
                    text = PriceFormatter.formatPrice(exactPrice, decimals),
                    x = (plotRight - 4f).coerceIn(8f, (size.width - 130f).coerceAtLeast(8f)),
                    y = cy + 14f,
                    bgColor = android.graphics.Color.parseColor("#2962FF"),
                    textColor = android.graphics.Color.WHITE,
                )
                drawNativeBadge(
                    text = PriceFormatter.formatTimestamp(hoveredCandle.timeSec, timezone),
                    x = cx,
                    y = (plotBottom + 24f).coerceAtMost(size.height - 6f),
                    bgColor = android.graphics.Color.parseColor("#1E222D"),
                    textColor = android.graphics.Color.WHITE,
                    centered = true,
                )
            }
        }

        // Draggable Anchor Handles ONLY on the Selected Drawing (zero conflict with chart pan/zoom!)
        val selected = remember(drawings, selectedDrawingId) {
            drawings.firstOrNull { it.id == selectedDrawingId }
        }
        if (activeTool == DrawingTool.CURSOR &&
            areDrawingsVisible &&
            selected != null &&
            !selected.isLocked &&
            projection.valid &&
            selected.tool != DrawingTool.BRUSH
        ) {
            val sx = projection.timeToXPx(selected.startTimeSec, candles, barDurationSec)
            val sy = projection.priceToYPx(selected.startPrice)
            val ex = projection.timeToXPx(selected.endTimeSec, candles, barDurationSec)
            val ey = projection.priceToYPx(selected.endPrice)
            val handleHalfPx = with(density) { 22.dp.toPx() }
            val plotRight = projection.plotRightXPx.takeIf { it > 10f } ?: canvasWidth
            val plotBottom = projection.plotBottomYPx.takeIf { it > 10f } ?: canvasHeight

            val isAngleLockTool = selected.tool == DrawingTool.TREND_LINE || selected.tool == DrawingTool.RAY

            // Anchor 1 handle
            if (sx in -20f..(plotRight + 20f) && sy in -20f..(plotBottom + 20f)) {
                AnchorDragHandle(
                    drawing = selected,
                    anchorX = sx,
                    anchorY = sy,
                    halfSizePx = handleHalfPx,
                    snapPoint = { pos ->
                        if (latestAngleLock && isAngleLockTool) {
                            snapWithAngleLock(Offset(ex, ey), pos)
                        } else {
                            snapPoint(pos)
                        }
                    },
                    onSnapIndicator = { activeSnapIndicator = it },
                    onUpdateAnchor = { current, snapped ->
                        val updated = when (current.tool) {
                            DrawingTool.HORIZONTAL_LINE, DrawingTool.HORIZONTAL_RAY ->
                                current.copy(startTimeSec = snapped.timeSec, startPrice = snapped.price, endPrice = snapped.price)
                            DrawingTool.VERTICAL_LINE ->
                                current.copy(startTimeSec = snapped.timeSec, endTimeSec = snapped.timeSec)
                            DrawingTool.TEXT_NOTE ->
                                current.copy(startTimeSec = snapped.timeSec, startPrice = snapped.price, endTimeSec = snapped.timeSec, endPrice = snapped.price)
                            else ->
                                current.copy(startTimeSec = snapped.timeSec, startPrice = snapped.price)
                        }
                        updated
                    },
                    onUpdateLive = onUpdateDrawingLive,
                    onCommit = onCommitDrawingEdit,
                )
            }

            // Anchor 2 handle (for 2-point shapes)
            val hasSecondAnchor = selected.tool in setOf(
                DrawingTool.TREND_LINE,
                DrawingTool.RAY,
                DrawingTool.RECTANGLE,
                DrawingTool.FIB_RETRACEMENT,
                DrawingTool.MEASURE,
                DrawingTool.LONG_POSITION,
                DrawingTool.SHORT_POSITION,
            )
            if (hasSecondAnchor && ex in -20f..(plotRight + 20f) && ey in -20f..(plotBottom + 20f)) {
                AnchorDragHandle(
                    drawing = selected,
                    anchorX = ex,
                    anchorY = ey,
                    halfSizePx = handleHalfPx,
                    snapPoint = { pos ->
                        if (latestAngleLock && isAngleLockTool) {
                            snapWithAngleLock(Offset(sx, sy), pos)
                        } else {
                            snapPoint(pos)
                        }
                    },
                    onSnapIndicator = { activeSnapIndicator = it },
                    onUpdateAnchor = { current, snapped ->
                        current.copy(endTimeSec = snapped.timeSec, endPrice = snapped.price)
                    },
                    onUpdateLive = onUpdateDrawingLive,
                    onCommit = onCommitDrawingEdit,
                )
            }

            // Center Translate Handle (drag midpoint to move entire Trendline/Rectangle cleanly!)
            if (hasSecondAnchor) {
                val mx = (sx + ex) * 0.5f
                val my = (sy + ey) * 0.5f
                if (mx in 0f..plotRight && my in 0f..plotBottom && hypot(ex - sx, ey - sy) > 70f) {
                    WholeDrawingMoveHandle(
                        drawing = selected,
                        centerX = mx,
                        centerY = my,
                        halfSizePx = handleHalfPx,
                        projection = projection,
                        candles = candles,
                        barDurationSec = barDurationSec,
                        onUpdateLive = onUpdateDrawingLive,
                        onCommit = onCommitDrawingEdit,
                    )
                }
            }
        }
    }

    // Dialog for placing Text Note on chart
    pendingNotePoint?.let { snapped ->
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingNotePoint = null },
            containerColor = TvSurfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.tool_add_note_title),
                    color = TvTextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.tool_add_note_hint),
                            color = TvTextSecondary,
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TvTextPrimary,
                        unfocusedBorderColor = TvBorderSubtle,
                        focusedTextColor = TvTextPrimary,
                        unfocusedTextColor = TvTextPrimary,
                        cursorColor = TvTextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = noteText.trim().isNotEmpty(),
                    onClick = {
                        onAddDrawing(
                            buildDrawingWithDefaults(
                                id = UUID.randomUUID().toString(),
                                tool = DrawingTool.TEXT_NOTE,
                                startTimeSec = snapped.timeSec,
                                startPrice = snapped.price,
                                endTimeSec = snapped.timeSec,
                                endPrice = snapped.price,
                                text = noteText.trim(),
                            )
                        )
                        pendingNotePoint = null
                    },
                ) {
                    Text(stringResource(R.string.settings_ok), color = TvTextPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingNotePoint = null }) {
                    Text(stringResource(R.string.watchlist_cancel), color = TvTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun AnchorDragHandle(
    drawing: ChartDrawing,
    anchorX: Float,
    anchorY: Float,
    halfSizePx: Float,
    snapPoint: (Offset) -> SnappedChartPoint,
    onSnapIndicator: (SnappedChartPoint?) -> Unit,
    onUpdateAnchor: (ChartDrawing, SnappedChartPoint) -> ChartDrawing,
    onUpdateLive: (ChartDrawing) -> Unit,
    onCommit: (ChartDrawing) -> Unit,
) {
    val latestDrawing by rememberUpdatedState(drawing)
    var dragPosX by remember { mutableFloatStateOf(anchorX) }
    var dragPosY by remember { mutableFloatStateOf(anchorY) }
    var activeLatest by remember { mutableStateOf(drawing) }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (anchorX - halfSizePx).roundToInt(),
                    (anchorY - halfSizePx).roundToInt(),
                )
            }
            .size(44.dp)
            .pointerInput(drawing.id) {
                detectDragGestures(
                    onDragStart = {
                        dragPosX = anchorX
                        dragPosY = anchorY
                        activeLatest = latestDrawing
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragPosX += dragAmount.x
                        dragPosY += dragAmount.y
                        val snapped = snapPoint(Offset(dragPosX, dragPosY))
                        onSnapIndicator(snapped.takeIf { it.snapTag != null })
                        val next = onUpdateAnchor(activeLatest, snapped)
                        activeLatest = next
                        onUpdateLive(next)
                    },
                    onDragEnd = {
                        onSnapIndicator(null)
                        onCommit(activeLatest)
                    },
                    onDragCancel = {
                        onSnapIndicator(null)
                    },
                )
            },
    )
}

@Composable
private fun WholeDrawingMoveHandle(
    drawing: ChartDrawing,
    centerX: Float,
    centerY: Float,
    halfSizePx: Float,
    projection: ChartViewportProjection,
    candles: List<CandlePoint>,
    barDurationSec: Int,
    onUpdateLive: (ChartDrawing) -> Unit,
    onCommit: (ChartDrawing) -> Unit,
) {
    val latestDrawing by rememberUpdatedState(drawing)
    val latestProj by rememberUpdatedState(projection)
    val latestCandles by rememberUpdatedState(candles)
    val latestDur by rememberUpdatedState(barDurationSec)

    var baseStartX by remember { mutableFloatStateOf(0f) }
    var baseStartY by remember { mutableFloatStateOf(0f) }
    var baseEndX by remember { mutableFloatStateOf(0f) }
    var baseEndY by remember { mutableFloatStateOf(0f) }
    var baseStopY by remember { mutableStateOf<Float?>(null) }
    var accumDx by remember { mutableFloatStateOf(0f) }
    var accumDy by remember { mutableFloatStateOf(0f) }
    var activeLatest by remember { mutableStateOf(drawing) }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (centerX - halfSizePx).roundToInt(),
                    (centerY - halfSizePx).roundToInt(),
                )
            }
            .size(44.dp)
            .pointerInput(drawing.id) {
                detectDragGestures(
                    onDragStart = {
                        val d = latestDrawing
                        val proj = latestProj
                        baseStartX = proj.timeToXPx(d.startTimeSec, latestCandles, latestDur)
                        baseStartY = proj.priceToYPx(d.startPrice)
                        baseEndX = proj.timeToXPx(d.endTimeSec, latestCandles, latestDur)
                        baseEndY = proj.priceToYPx(d.endPrice)
                        baseStopY = d.stopPrice?.let { proj.priceToYPx(it) }
                        accumDx = 0f
                        accumDy = 0f
                        activeLatest = d
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        val proj = latestProj
                        if (!proj.valid) return@detectDragGestures
                        val next = activeLatest.copy(
                            startTimeSec = proj.xPxToTime(baseStartX + accumDx, latestCandles, latestDur),
                            startPrice = proj.yPxToPrice(baseStartY + accumDy),
                            endTimeSec = proj.xPxToTime(baseEndX + accumDx, latestCandles, latestDur),
                            endPrice = proj.yPxToPrice(baseEndY + accumDy),
                            stopPrice = baseStopY?.let { proj.yPxToPrice(it + accumDy) },
                        )
                        activeLatest = next
                        onUpdateLive(next)
                    },
                    onDragEnd = {
                        onCommit(activeLatest)
                    },
                )
            },
    )
}

private fun DrawScope.drawAnchoredBrushStroke(
    points: List<Pair<Long, Double>>,
    projection: ChartViewportProjection,
    candles: List<CandlePoint>,
    barDurationSec: Int,
    color: Color,
    strokeWidth: Float,
) {
    if (points.size < 2) return
    val path = Path().apply {
        val x0 = projection.timeToXPx(points.first().first, candles, barDurationSec)
        val y0 = projection.priceToYPx(points.first().second)
        moveTo(x0, y0)
        for (i in 1 until points.size) {
            val xi = projection.timeToXPx(points[i].first, candles, barDurationSec)
            val yi = projection.priceToYPx(points[i].second)
            lineTo(xi, yi)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawChartAnchoredShape(
    drawing: ChartDrawing,
    isSelected: Boolean,
    projection: ChartViewportProjection,
    candles: List<CandlePoint>,
    barDurationSec: Int,
    plotRight: Float,
    plotBottom: Float,
    isLightCanvas: Boolean,
    decimals: Int,
    densityPx: Float,
) {
    val start = Offset(
        projection.timeToXPx(drawing.startTimeSec, candles, barDurationSec),
        projection.priceToYPx(drawing.startPrice),
    )
    val end = Offset(
        projection.timeToXPx(drawing.endTimeSec, candles, barDurationSec),
        projection.priceToYPx(drawing.endPrice),
    )
    val baseColor = Color(drawing.colorHex)
    val strokePx = (drawing.strokeWidth.coerceIn(1f, 6f) * densityPx.coerceIn(1f, 2.2f))
    val pathEffect = lineStyleToPathEffect(drawing.lineStyle, strokePx)
    val labelTextColor = if (isLightCanvas) android.graphics.Color.parseColor("#131722") else android.graphics.Color.WHITE

    when (drawing.tool) {
        DrawingTool.TREND_LINE, DrawingTool.RAY -> {
            val effectiveExtend = if (drawing.tool == DrawingTool.RAY && drawing.extendMode == DrawingExtendMode.NONE) {
                DrawingExtendMode.RIGHT
            } else {
                drawing.extendMode
            }
            val (lineStart, lineEnd) = computeExtendedLineEndpoints(
                start = start,
                end = end,
                extendMode = effectiveExtend,
                plotRight = plotRight,
                plotBottom = plotBottom,
            )
            drawLine(
                color = baseColor,
                start = lineStart,
                end = lineEnd,
                strokeWidth = strokePx,
                pathEffect = pathEffect,
                cap = StrokeCap.Round,
            )

            // Left & Right Arrow End Caps
            if (drawing.leftEnd == DrawingLineEnd.ARROW && effectiveExtend != DrawingExtendMode.LEFT && effectiveExtend != DrawingExtendMode.BOTH) {
                drawArrowHead(tip = start, from = end, color = baseColor, strokeWidth = strokePx)
            }
            if (drawing.rightEnd == DrawingLineEnd.ARROW && effectiveExtend != DrawingExtendMode.RIGHT && effectiveExtend != DrawingExtendMode.BOTH) {
                drawArrowHead(tip = end, from = start, color = baseColor, strokeWidth = strokePx)
            }

            // Optional Middle Point
            if (drawing.showMiddlePoint || isSelected) {
                val mid = Offset((start.x + end.x) * 0.5f, (start.y + end.y) * 0.5f)
                if (drawing.showMiddlePoint) {
                    drawAnchorDot(mid, baseColor, radius = 6.5f)
                } else if (isSelected && !drawing.isLocked) {
                    drawCircle(color = TvAccentBlue.copy(alpha = 0.25f), radius = 10f, center = mid)
                    drawAnchorDot(mid, TvAccentBlue, radius = 5.5f)
                }
            }

            // Trendline Styled Text (Alignment: Top/Middle/Bottom x Left/Center/Right)
            if (drawing.text.isNotBlank()) {
                drawAlignedDrawingText(
                    drawing = drawing,
                    anchorLeft = min(start.x, end.x),
                    anchorRight = max(start.x, end.x),
                    anchorTop = min(start.y, end.y),
                    anchorBottom = max(start.y, end.y),
                    isLine = true,
                    lineStart = start,
                    lineEnd = end,
                    densityPx = densityPx,
                )
            }

            // Trendline INFO Stats (Price range / Bars & Date / All stats)
            if (drawing.statsMode != DrawingStatsMode.HIDDEN && (drawing.alwaysShowStats || isSelected)) {
                val diff = drawing.endPrice - drawing.startPrice
                val pct = if (drawing.startPrice != 0.0) (diff / drawing.startPrice) * 100.0 else 0.0
                val log1 = projection.timeToLogical(drawing.startTimeSec, candles, barDurationSec)
                val log2 = projection.timeToLogical(drawing.endTimeSec, candles, barDurationSec)
                val barCount = abs(log2 - log1).roundToInt()
                val angleDeg = Math.toDegrees(atan2(-(end.y - start.y).toDouble(), (end.x - start.x).toDouble())).roundToInt()
                val statsStr = when (drawing.statsMode) {
                    DrawingStatsMode.PRICE_RANGE ->
                        "${PriceFormatter.formatSignedChange(diff, decimals)} (${PriceFormatter.formatSignedPercent(pct)})"
                    DrawingStatsMode.BARS_DATE ->
                        "$barCount bars · ${formatDurationShort(abs(drawing.endTimeSec - drawing.startTimeSec))}"
                    DrawingStatsMode.ALL ->
                        "${PriceFormatter.formatSignedChange(diff, decimals)} (${PriceFormatter.formatSignedPercent(pct)}) · ${barCount}b · ${angleDeg}°"
                    DrawingStatsMode.HIDDEN -> ""
                }
                if (statsStr.isNotEmpty()) {
                    val sxPos = when (drawing.statsPosition) {
                        DrawingStatsPosition.LEFT -> min(start.x, end.x)
                        DrawingStatsPosition.CENTER -> (start.x + end.x) * 0.5f
                        DrawingStatsPosition.RIGHT -> max(start.x, end.x)
                    }
                    val syPos = when (drawing.statsPosition) {
                        DrawingStatsPosition.LEFT -> if (start.x <= end.x) start.y else end.y
                        DrawingStatsPosition.CENTER -> (start.y + end.y) * 0.5f
                        DrawingStatsPosition.RIGHT -> if (end.x >= start.x) end.y else start.y
                    }
                    drawNativeBadge(
                        text = statsStr,
                        x = sxPos,
                        y = syPos + 32f,
                        bgColor = android.graphics.Color.parseColor("#E61E222D"),
                        textColor = android.graphics.Color.WHITE,
                        centered = drawing.statsPosition == DrawingStatsPosition.CENTER,
                    )
                }
            }

            if (isSelected) {
                drawAnchorDot(start, if (drawing.isLocked) Color(0xFF787B86) else TvAccentBlue, radius = 9f)
                drawAnchorDot(end, if (drawing.isLocked) Color(0xFF787B86) else TvAccentBlue, radius = 9f)
            }
        }

        DrawingTool.RECTANGLE -> {
            val rawLeft = min(start.x, end.x)
            val rawRight = max(start.x, end.x)
            val left = if (drawing.extendMode == DrawingExtendMode.LEFT || drawing.extendMode == DrawingExtendMode.BOTH) 0f else rawLeft
            val right = if (drawing.extendMode == DrawingExtendMode.RIGHT || drawing.extendMode == DrawingExtendMode.BOTH) plotRight else rawRight
            val top = min(start.y, end.y)
            val bottom = max(start.y, end.y)
            val rectW = (right - left).coerceAtLeast(2f)
            val rectH = (bottom - top).coerceAtLeast(2f)

            if (drawing.showFill) {
                drawRect(
                    color = Color(drawing.fillColorHex).copy(alpha = drawing.fillAlpha.coerceIn(0f, 0.85f)),
                    topLeft = Offset(left, top),
                    size = Size(rectW, rectH),
                )
            }
            if (drawing.showBorder) {
                drawRect(
                    color = baseColor,
                    topLeft = Offset(left, top),
                    size = Size(rectW, rectH),
                    style = Stroke(width = strokePx, pathEffect = pathEffect),
                )
            }
            if (drawing.showMiddleLine) {
                val midY = (top + bottom) * 0.5f
                drawLine(
                    color = baseColor.copy(alpha = 0.85f),
                    start = Offset(left, midY),
                    end = Offset(right, midY),
                    strokeWidth = (strokePx * 0.7f).coerceAtLeast(1.5f),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                )
            }
            if (drawing.text.isNotBlank()) {
                drawAlignedDrawingText(
                    drawing = drawing,
                    anchorLeft = left,
                    anchorRight = right,
                    anchorTop = top,
                    anchorBottom = bottom,
                    isLine = false,
                    lineStart = start,
                    lineEnd = end,
                    densityPx = densityPx,
                )
            }
            if (isSelected) {
                val hColor = if (drawing.isLocked) Color(0xFF787B86) else TvAccentBlue
                drawAnchorDot(start, hColor, radius = 9f)
                drawAnchorDot(end, hColor, radius = 9f)
                if (!drawing.isLocked) {
                    drawAnchorDot(Offset((start.x + end.x) * 0.5f, (start.y + end.y) * 0.5f), hColor, radius = 6f)
                }
            }
        }

        DrawingTool.HORIZONTAL_LINE -> {
            drawLine(
                color = baseColor,
                start = Offset(0f, start.y),
                end = Offset(plotRight, start.y),
                strokeWidth = strokePx,
                pathEffect = pathEffect,
            )
            if (drawing.text.isNotBlank()) {
                drawAlignedDrawingText(
                    drawing = drawing,
                    anchorLeft = 12f,
                    anchorRight = plotRight - 12f,
                    anchorTop = start.y,
                    anchorBottom = start.y,
                    isLine = true,
                    lineStart = Offset(12f, start.y),
                    lineEnd = Offset(plotRight - 12f, start.y),
                    densityPx = densityPx,
                )
            }
            if (isSelected) {
                drawAnchorDot(Offset(start.x.coerceIn(24f, plotRight - 24f), start.y), TvAccentBlue, radius = 9f)
            }
        }

        DrawingTool.HORIZONTAL_RAY -> {
            drawLine(
                color = baseColor,
                start = start,
                end = Offset(plotRight, start.y),
                strokeWidth = strokePx,
                pathEffect = pathEffect,
            )
            if (drawing.text.isNotBlank()) {
                drawAlignedDrawingText(
                    drawing = drawing,
                    anchorLeft = start.x,
                    anchorRight = plotRight - 12f,
                    anchorTop = start.y,
                    anchorBottom = start.y,
                    isLine = true,
                    lineStart = start,
                    lineEnd = Offset(plotRight - 12f, start.y),
                    densityPx = densityPx,
                )
            }
            if (isSelected) {
                drawAnchorDot(start, TvAccentBlue, radius = 9f)
            }
        }

        DrawingTool.VERTICAL_LINE -> {
            drawLine(
                color = baseColor,
                start = Offset(start.x, 0f),
                end = Offset(start.x, plotBottom),
                strokeWidth = strokePx,
                pathEffect = pathEffect,
            )
            if (isSelected) {
                drawAnchorDot(Offset(start.x, start.y.coerceIn(24f, plotBottom - 24f)), TvAccentBlue, radius = 9f)
            }
        }

        DrawingTool.LONG_POSITION, DrawingTool.SHORT_POSITION -> {
            val isLong = drawing.tool == DrawingTool.LONG_POSITION
            val left = min(start.x, end.x)
            val width = max(abs(end.x - start.x), 110f)
            val entryY = start.y
            val targetY = end.y
            val stopY = drawing.stopPrice?.let { projection.priceToYPx(it) }
                ?: if (isLong) entryY + abs(entryY - targetY) * 0.5f else entryY - abs(targetY - entryY) * 0.5f

            val profitTop = min(entryY, targetY)
            val profitH = abs(entryY - targetY)
            val lossTop = min(entryY, stopY)
            val lossH = abs(stopY - entryY)

            drawRect(TvBullGreen.copy(alpha = 0.22f), Offset(left, profitTop), Size(width, profitH))
            drawRect(TvBullGreen.copy(alpha = 0.85f), Offset(left, profitTop), Size(width, profitH), style = Stroke(2f))
            drawRect(TvBearRed.copy(alpha = 0.22f), Offset(left, lossTop), Size(width, lossH))
            drawRect(TvBearRed.copy(alpha = 0.85f), Offset(left, lossTop), Size(width, lossH), style = Stroke(2f))
            drawLine(
                color = if (isLightCanvas) Color(0xFF131722) else Color.White,
                start = Offset(left, entryY),
                end = Offset(left + width, entryY),
                strokeWidth = 3f,
            )

            val reward = abs(drawing.endPrice - drawing.startPrice)
            val risk = abs(drawing.startPrice - (drawing.stopPrice ?: (drawing.startPrice - reward * 0.5))).coerceAtLeast(1e-6)
            val rr = reward / risk
            val pct = if (drawing.startPrice != 0.0) (reward / drawing.startPrice) * 100.0 else 0.0
            val badgeText = String.format(Locale.US, "R:R %.2f · %.2f%%", rr, pct)
            drawNativeBadge(
                text = badgeText,
                x = left + width / 2f,
                y = entryY + 14f,
                bgColor = if (isLong) android.graphics.Color.parseColor("#089981") else android.graphics.Color.parseColor("#F23645"),
                textColor = android.graphics.Color.WHITE,
                centered = true,
            )
            if (isSelected) {
                drawAnchorDot(start, TvAccentBlue, radius = 9f)
                drawAnchorDot(end, TvBullGreen, radius = 9f)
            }
        }

        DrawingTool.FIB_RETRACEMENT -> {
            val fibLevels = listOf(
                0f to Color(0xFF787B86),
                0.236f to Color(0xFFF23645),
                0.382f to Color(0xFFFF9800),
                0.5f to Color(0xFF089981),
                0.618f to Color(0xFF2962FF),
                0.786f to Color(0xFF9C27B0),
                1f to Color(0xFF787B86),
            )
            val left = min(start.x, end.x)
            val right = max(start.x, end.x).coerceAtLeast(left + 140f)
            val deltaY = end.y - start.y

            drawLine(
                color = Color(0xFF787B86),
                start = start,
                end = end,
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )

            for (idx in fibLevels.indices) {
                val (lvl, col) = fibLevels[idx]
                val y = start.y + deltaY * lvl
                if (idx > 0) {
                    val prevY = start.y + deltaY * fibLevels[idx - 1].first
                    drawRect(
                        color = col.copy(alpha = 0.08f),
                        topLeft = Offset(left, min(prevY, y)),
                        size = Size(right - left, abs(y - prevY)),
                    )
                }
                drawLine(color = col, start = Offset(left, y), end = Offset(right, y), strokeWidth = 2.5f)
                val lvlPrice = drawing.startPrice + (drawing.endPrice - drawing.startPrice) * lvl
                drawNativeText(
                    text = String.format(Locale.US, "%.3f (%s)", lvl, PriceFormatter.formatPrice(lvlPrice, decimals)),
                    x = left + 8f,
                    y = y - 6f,
                    color = labelTextColor,
                )
            }
            if (isSelected) {
                drawAnchorDot(start, TvAccentBlue, radius = 9f)
                drawAnchorDot(end, TvAccentBlue, radius = 9f)
            }
        }

        DrawingTool.MEASURE -> {
            val left = min(start.x, end.x)
            val top = min(start.y, end.y)
            val rectW = abs(end.x - start.x)
            val rectH = abs(end.y - start.y)
            val diff = drawing.endPrice - drawing.startPrice
            val measureCol = if (diff >= 0.0) TvBullGreen else TvBearRed
            drawRect(measureCol.copy(alpha = 0.18f), Offset(left, top), Size(rectW, rectH))
            drawRect(measureCol, Offset(left, top), Size(rectW, rectH), style = Stroke(2.5f))
            val midX = left + rectW / 2f
            val midY = top + rectH / 2f
            drawLine(measureCol, Offset(left, midY), Offset(left + rectW, midY), strokeWidth = 2f)
            drawLine(measureCol, Offset(midX, top), Offset(midX, top + rectH), strokeWidth = 2f)

            val pct = if (drawing.startPrice != 0.0) (diff / drawing.startPrice) * 100.0 else 0.0
            val bars = abs(
                projection.timeToLogical(drawing.endTimeSec, candles, barDurationSec) -
                    projection.timeToLogical(drawing.startTimeSec, candles, barDurationSec)
            ).roundToInt()
            val badge = "${PriceFormatter.formatSignedChange(diff, decimals)} (${PriceFormatter.formatSignedPercent(pct)}) · ${bars}b"
            drawNativeBadge(
                text = badge,
                x = midX,
                y = top - 14f,
                bgColor = if (diff >= 0.0) android.graphics.Color.parseColor("#089981") else android.graphics.Color.parseColor("#F23645"),
                textColor = android.graphics.Color.WHITE,
                centered = true,
            )
            if (isSelected) {
                drawAnchorDot(start, TvAccentBlue, radius = 9f)
                drawAnchorDot(end, TvAccentBlue, radius = 9f)
            }
        }

        DrawingTool.BRUSH -> {
            drawAnchoredBrushStroke(
                points = drawing.brushPoints,
                projection = projection,
                candles = candles,
                barDurationSec = barDurationSec,
                color = baseColor,
                strokeWidth = strokePx,
            )
        }

        DrawingTool.TEXT_NOTE -> {
            if (drawing.text.isNotBlank()) {
                drawNativeBadge(
                    text = drawing.text,
                    x = start.x,
                    y = start.y,
                    bgColor = if (isSelected) android.graphics.Color.parseColor("#2962FF") else android.graphics.Color.parseColor("#1E222D"),
                    textColor = Color(drawing.textColorHex).toArgb(),
                )
            }
        }

        DrawingTool.CURSOR, DrawingTool.CROSSHAIR -> Unit
    }
}

private fun DrawScope.drawAxisPriceLabelsForDrawing(
    drawing: ChartDrawing,
    projection: ChartViewportProjection,
    plotRight: Float,
    plotBottom: Float,
    decimals: Int,
) {
    val bgInt = Color(drawing.colorHex).toArgb()
    val xPos = (plotRight - 4f).coerceIn(8f, (size.width - 130f).coerceAtLeast(8f))
    val y1 = projection.priceToYPx(drawing.startPrice)
    if (y1 in 0f..plotBottom) {
        drawNativeBadge(
            text = PriceFormatter.formatPrice(drawing.startPrice, decimals),
            x = xPos,
            y = y1 + 12f,
            bgColor = bgInt,
            textColor = android.graphics.Color.WHITE,
        )
    }
    if (drawing.tool != DrawingTool.HORIZONTAL_LINE &&
        drawing.tool != DrawingTool.HORIZONTAL_RAY &&
        drawing.tool != DrawingTool.VERTICAL_LINE &&
        drawing.tool != DrawingTool.TEXT_NOTE &&
        abs(drawing.endPrice - drawing.startPrice) > 1e-8
    ) {
        val y2 = projection.priceToYPx(drawing.endPrice)
        if (y2 in 0f..plotBottom) {
            drawNativeBadge(
                text = PriceFormatter.formatPrice(drawing.endPrice, decimals),
                x = xPos,
                y = y2 + 12f,
                bgColor = bgInt,
                textColor = android.graphics.Color.WHITE,
            )
        }
    }
}

private fun DrawScope.drawAlignedDrawingText(
    drawing: ChartDrawing,
    anchorLeft: Float,
    anchorRight: Float,
    anchorTop: Float,
    anchorBottom: Float,
    isLine: Boolean,
    lineStart: Offset,
    lineEnd: Offset,
    densityPx: Float,
) {
    val lines = drawing.text.split("\n").filter { it.isNotEmpty() }
    if (lines.isEmpty()) return

    val styleFlags = when {
        drawing.textBold && drawing.textItalic -> Typeface.BOLD_ITALIC
        drawing.textBold -> Typeface.BOLD
        drawing.textItalic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    val textSizePx = drawing.textSizeSp.coerceIn(8, 28) * densityPx.coerceAtLeast(1f) * 0.95f
    val paint = Paint().apply {
        color = Color(drawing.textColorHex).toArgb()
        textSize = textSizePx
        isAntiAlias = true
        typeface = Typeface.create(Typeface.DEFAULT, styleFlags)
        textAlign = when (drawing.textHAlign) {
            DrawingTextHAlign.LEFT -> Paint.Align.LEFT
            DrawingTextHAlign.CENTER -> Paint.Align.CENTER
            DrawingTextHAlign.RIGHT -> Paint.Align.RIGHT
        }
    }

    val pad = 10f
    val x = when (drawing.textHAlign) {
        DrawingTextHAlign.LEFT -> anchorLeft + pad
        DrawingTextHAlign.CENTER -> (anchorLeft + anchorRight) * 0.5f
        DrawingTextHAlign.RIGHT -> anchorRight - pad
    }
    val lineHeight = textSizePx * 1.25f
    val totalHeight = lineHeight * lines.size

    val baseY = if (isLine) {
        val refY = when (drawing.textHAlign) {
            DrawingTextHAlign.LEFT -> if (lineStart.x <= lineEnd.x) lineStart.y else lineEnd.y
            DrawingTextHAlign.CENTER -> (lineStart.y + lineEnd.y) * 0.5f
            DrawingTextHAlign.RIGHT -> if (lineEnd.x >= lineStart.x) lineEnd.y else lineStart.y
        }
        when (drawing.textVAlign) {
            DrawingTextVAlign.TOP -> refY - totalHeight - 4f
            DrawingTextVAlign.MIDDLE -> refY - totalHeight * 0.5f + textSizePx * 0.85f
            DrawingTextVAlign.BOTTOM -> refY + textSizePx + 8f
        }
    } else {
        when (drawing.textVAlign) {
            DrawingTextVAlign.TOP -> anchorTop + textSizePx + pad
            DrawingTextVAlign.MIDDLE -> (anchorTop + anchorBottom) * 0.5f - totalHeight * 0.5f + textSizePx * 0.85f
            DrawingTextVAlign.BOTTOM -> anchorBottom - totalHeight + textSizePx - pad
        }
    }

    lines.forEachIndexed { idx, line ->
        drawContext.canvas.nativeCanvas.drawText(line, x, baseY + idx * lineHeight, paint)
    }
}

private fun DrawScope.drawArrowHead(
    tip: Offset,
    from: Offset,
    color: Color,
    strokeWidth: Float,
) {
    val angle = atan2((tip.y - from.y).toDouble(), (tip.x - from.x).toDouble())
    val headLen = (strokeWidth * 4.5f).coerceIn(14f, 28f)
    val spread = Math.toRadians(28.0)
    val p1 = Offset(
        (tip.x - headLen * cos(angle - spread)).toFloat(),
        (tip.y - headLen * sin(angle - spread)).toFloat(),
    )
    val p2 = Offset(
        (tip.x - headLen * cos(angle + spread)).toFloat(),
        (tip.y - headLen * sin(angle + spread)).toFloat(),
    )
    drawLine(color = color, start = tip, end = p1, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    drawLine(color = color, start = tip, end = p2, strokeWidth = strokeWidth, cap = StrokeCap.Round)
}

private fun computeExtendedLineEndpoints(
    start: Offset,
    end: Offset,
    extendMode: DrawingExtendMode,
    plotRight: Float,
    plotBottom: Float,
): Pair<Offset, Offset> {
    if (extendMode == DrawingExtendMode.NONE) return start to end
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = hypot(dx, dy)
    if (len < 0.5f) return start to end
    val extendDist = hypot(plotRight, plotBottom) * 3f
    val ux = dx / len
    val uy = dy / len
    val pStart = if (extendMode == DrawingExtendMode.LEFT || extendMode == DrawingExtendMode.BOTH) {
        Offset(start.x - ux * extendDist, start.y - uy * extendDist)
    } else {
        start
    }
    val pEnd = if (extendMode == DrawingExtendMode.RIGHT || extendMode == DrawingExtendMode.BOTH) {
        Offset(end.x + ux * extendDist, end.y + uy * extendDist)
    } else {
        end
    }
    return pStart to pEnd
}

private fun lineStyleToPathEffect(style: ChartLineStyle, strokePx: Float): PathEffect? = when (style) {
    ChartLineStyle.SOLID -> null
    ChartLineStyle.DASHED -> PathEffect.dashPathEffect(floatArrayOf(strokePx * 4.5f, strokePx * 3f))
    ChartLineStyle.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(strokePx * 1.3f, strokePx * 2.5f))
}

private fun distanceToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
    val dx = x2 - x1
    val dy = y2 - y1
    val lenSq = dx * dx + dy * dy
    if (lenSq < 0.001f) return hypot(px - x1, py - y1)
    val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
    val projX = x1 + t * dx
    val projY = y1 + t * dy
    return hypot(px - projX, py - projY)
}

private fun formatDurationShort(sec: Long): String {
    val days = sec / 86400L
    val hrs = (sec % 86400L) / 3600L
    val mins = (sec % 3600L) / 60L
    return when {
        days > 0 -> "${days}d ${hrs}h"
        hrs > 0 -> "${hrs}h ${mins}m"
        else -> "${mins.coerceAtLeast(1)}m"
    }
}

private fun DrawScope.drawAnchorDot(center: Offset, color: Color, radius: Float = 7.5f) {
    drawCircle(color = Color.White, radius = radius, center = center)
    drawCircle(color = color, radius = radius, center = center, style = Stroke(width = 3f))
}

private fun DrawScope.drawNativeText(text: String, x: Float, y: Float, color: Int) {
    val paint = Paint().apply {
        this.color = color
        textSize = 25f
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}

private fun DrawScope.drawNativeBadge(
    text: String,
    x: Float,
    y: Float,
    bgColor: Int,
    textColor: Int,
    centered: Boolean = false,
) {
    val textPaint = Paint().apply {
        color = textColor
        textSize = 26f
        isAntiAlias = true
        typeface = Typeface.DEFAULT_BOLD
    }
    val textW = textPaint.measureText(text)
    val padH = 12f
    val padV = 8f
    val left = if (centered) {
        (x - textW / 2f - padH).coerceIn(8f, (size.width - textW - padH * 2f - 8f).coerceAtLeast(8f))
    } else {
        x.coerceIn(8f, (size.width - textW - padH * 2f - 8f).coerceAtLeast(8f))
    }
    val top = (y - 26f - padV).coerceIn(8f, (size.height - 44f).coerceAtLeast(8f))
    val rect = RectF(left, top, left + textW + padH * 2f, top + 26f + padV * 2f)
    val bgPaint = Paint().apply {
        color = bgColor
        isAntiAlias = true
    }
    drawContext.canvas.nativeCanvas.drawRoundRect(rect, 8f, 8f, bgPaint)
    drawContext.canvas.nativeCanvas.drawText(text, left + padH, top + 26f + padV * 0.35f, textPaint)
}
