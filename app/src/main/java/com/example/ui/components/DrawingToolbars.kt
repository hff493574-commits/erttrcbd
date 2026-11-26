package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowRightAlt
import androidx.compose.material.icons.outlined.AddAlert
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChartDrawing
import com.example.data.ChartLineStyle
import com.example.data.ChartTimezone
import com.example.data.DrawingTool
import com.example.data.HoveredCandleInfo
import com.example.data.MagnetMode
import com.example.data.PriceFormatter
import com.example.ui.theme.PriceTextStyle
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary
import kotlin.math.roundToInt

private val quickToolbarColors = listOf(
    0xFF2962FFL,
    0xFF787B86L,
    0xFF089981L,
    0xFFF23645L,
    0xFFFF9800L,
    0xFF9C27B0L,
    0xFFFFFFFFL,
)

/**
 * TradingView-style Selected Drawing Floating Action Bar (matches user screenshot):
 * Drag Handle | Color | Text (T) | Stroke px | Line Style | Settings | Alert | Lock | Delete | Close.
 */
@Composable
fun SelectedDrawingActionBar(
    drawing: ChartDrawing,
    isAngleLockEnabled: Boolean,
    onChangeColor: (Long) -> Unit,
    onCycleStrokeWidth: () -> Unit,
    onCycleLineStyle: () -> Unit,
    onOpenTextTab: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlerts: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleAngleLock: () -> Unit,
    onDelete: () -> Unit,
    onDeselect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var showColorStrip by remember(drawing.id) { mutableStateOf(false) }

    Column(
        modifier = modifier.offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showColorStrip) {
            Surface(
                modifier = Modifier
                    .shadow(10.dp, RoundedCornerShape(9.dp))
                    .border(1.dp, TvBorderSubtle, RoundedCornerShape(9.dp)),
                shape = RoundedCornerShape(9.dp),
                color = Color(0xF814171F),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    quickToolbarColors.forEach { hex ->
                        val isSelected = hex == drawing.colorHex
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) TvAccentBlue else TvBorderSubtle,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onChangeColor(hex)
                                    showColorStrip = false
                                },
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .shadow(14.dp, RoundedCornerShape(10.dp))
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
                .testTag("selected_drawing_action_bar"),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xF814171F),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 36.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offsetX += dragAmount.x
                                offsetY += dragAmount.y
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DragIndicator,
                        contentDescription = null,
                        tint = TvTextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Pencil + Line color bar
                Column(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (showColorStrip) TvAccentBlue.copy(alpha = 0.2f) else Color.Transparent)
                        .clickable { showColorStrip = !showColorStrip }
                        .testTag("selected_drawing_color"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.drawing_action_color_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .width(18.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(drawing.colorHex)),
                    )
                }

                // T Text shortcut (opens Settings directly on Text tab)
                Column(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenTextTab)
                        .testTag("selected_drawing_text"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "T",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = TvTextPrimary,
                    )
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(drawing.textColorHex)),
                    )
                }

                // Line width pill (— 1px / 2px / 3px / 4px)
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onCycleStrokeWidth)
                        .padding(horizontal = 8.dp)
                        .testTag("selected_drawing_width"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(drawing.strokeWidth.coerceIn(1f, 4f).dp)
                            .background(TvTextPrimary),
                    )
                    Text(
                        text = "${drawing.strokeWidth.roundToInt().coerceIn(1, 4)}px",
                        fontSize = 12.sp,
                        color = TvTextPrimary,
                    )
                }

                // Line style cycle (Solid / Dashed / Dotted)
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onCycleLineStyle)
                        .padding(horizontal = 7.dp)
                        .testTag("selected_drawing_line_style"),
                    contentAlignment = Alignment.Center,
                ) {
                    val styleGlyph = when (drawing.lineStyle) {
                        ChartLineStyle.SOLID -> "───"
                        ChartLineStyle.DASHED -> "- - -"
                        ChartLineStyle.DOTTED -> "····"
                    }
                    Text(styleGlyph, fontSize = 12.sp, color = TvTextPrimary)
                }

                // Settings gear (opens 4-tab Trendline/Rectangle Settings Dialog)
                DrawingToolButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.drawing_action_settings_cd),
                    selected = false,
                    testTag = "selected_drawing_settings",
                    onClick = onOpenSettings,
                )

                // Alert shortcut
                DrawingToolButton(
                    icon = Icons.Outlined.AddAlert,
                    contentDescription = stringResource(R.string.chart_alerts_cd),
                    selected = false,
                    testTag = "selected_drawing_alert",
                    onClick = onOpenAlerts,
                )

                // Lock / Unlock toggle
                DrawingToolButton(
                    icon = if (drawing.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    contentDescription = stringResource(R.string.drawing_action_lock_cd),
                    selected = drawing.isLocked,
                    testTag = "selected_drawing_lock",
                    onClick = onToggleLock,
                )

                // 45° / 90° Angle Lock toggle (for Trendline & Ray — matches TradingView bar!)
                if (drawing.tool == DrawingTool.TREND_LINE || drawing.tool == DrawingTool.RAY) {
                    AngleLockToolButton(
                        enabled = isAngleLockEnabled,
                        onClick = onToggleAngleLock,
                        testTag = "selected_drawing_angle_lock",
                    )
                }

                // Delete trash
                DrawingToolButton(
                    icon = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.drawing_action_delete_cd),
                    selected = false,
                    tintOverride = TvBearRed,
                    testTag = "selected_drawing_delete",
                    onClick = onDelete,
                )

                // Close / Deselect
                DrawingToolButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.settings_close_cd),
                    selected = false,
                    tintOverride = TvTextSecondary,
                    testTag = "selected_drawing_close",
                    onClick = onDeselect,
                )
            }
        }
    }
}

/**
 * TradingView-style Draggable Floating Drawing Toolbar with Magnet Mode, Color, & Stroke Controls.
 */
@Composable
fun FloatingDrawingToolbar(
    activeTool: DrawingTool,
    magnetMode: MagnetMode,
    isAngleLockEnabled: Boolean,
    activeColorHex: Long,
    activeStrokeWidth: Float,
    areDrawingsVisible: Boolean,
    hasDrawings: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onCycleMagnetMode: () -> Unit,
    onToggleAngleLock: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onCycleStrokeWidth: () -> Unit,
    onToggleVisibility: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val toolItems = listOf(
        Triple(DrawingTool.CURSOR, Icons.Outlined.NearMe, R.string.tool_cursor),
        Triple(DrawingTool.CROSSHAIR, Icons.Outlined.MyLocation, R.string.tool_crosshair),
        Triple(DrawingTool.TEXT_NOTE, Icons.Outlined.TextFields, R.string.tool_text),
        Triple(DrawingTool.LONG_POSITION, Icons.Outlined.NorthEast, R.string.tool_long_position),
        Triple(DrawingTool.SHORT_POSITION, Icons.Outlined.SouthEast, R.string.tool_short_position),
        Triple(DrawingTool.TREND_LINE, Icons.Outlined.ShowChart, R.string.tool_trend_line),
        Triple(DrawingTool.HORIZONTAL_RAY, Icons.AutoMirrored.Outlined.ArrowRightAlt, R.string.tool_horizontal_ray),
        Triple(DrawingTool.HORIZONTAL_LINE, Icons.Outlined.HorizontalRule, R.string.tool_horizontal_line),
        Triple(DrawingTool.VERTICAL_LINE, Icons.Outlined.MoreVert, R.string.tool_vertical_line),
        Triple(DrawingTool.RAY, Icons.Outlined.TrendingUp, R.string.tool_ray),
        Triple(DrawingTool.FIB_RETRACEMENT, Icons.Outlined.Timeline, R.string.tool_fib),
        Triple(DrawingTool.MEASURE, Icons.Outlined.Straighten, R.string.tool_measure),
        Triple(DrawingTool.RECTANGLE, Icons.Outlined.CropSquare, R.string.tool_rectangle),
        Triple(DrawingTool.BRUSH, Icons.Outlined.Gesture, R.string.tool_brush),
    )

    val colorPalette = listOf(
        0xFF2962FFL,
        0xFF089981L,
        0xFFF23645L,
        0xFFFF9800L,
        0xFF9C27B0L,
        0xFF787B86L,
    )

    val showStyleBar = activeTool != DrawingTool.CURSOR && activeTool != DrawingTool.CROSSHAIR

    Column(
        modifier = modifier.offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) },
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Compact Color & Stroke Width Style Strip (appears when a drawing tool is selected)
        if (showStyleBar) {
            Surface(
                modifier = Modifier
                    .shadow(10.dp, RoundedCornerShape(9.dp))
                    .border(1.dp, TvBorderSubtle, RoundedCornerShape(9.dp)),
                shape = RoundedCornerShape(9.dp),
                color = Color(0xF514171F),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    colorPalette.forEach { hex ->
                        val isSelected = hex == activeColorHex
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color.White else TvBorderSubtle,
                                    shape = CircleShape,
                                )
                                .clickable { onSelectColor(hex) }
                                .testTag("drawing_color_${hex.toString(16)}"),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(16.dp)
                            .background(TvBorderSubtle),
                    )
                    val widthLabel = "${activeStrokeWidth.roundToInt().coerceIn(1, 4)}px"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF222633))
                            .clickable(onClick = onCycleStrokeWidth)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("drawing_stroke_width"),
                    ) {
                        Text(
                            text = widthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TvTextPrimary,
                        )
                    }
                }
            }
        }

        // Main TradingView Floating Dock
        Surface(
            modifier = Modifier
                .shadow(12.dp, RoundedCornerShape(10.dp))
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
                .testTag("floating_drawing_toolbar"),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xF514171F),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 36.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offsetX += dragAmount.x
                                offsetY += dragAmount.y
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DragIndicator,
                        contentDescription = null,
                        tint = TvTextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Magnet Mode Button (OFF / Weak / Strong — sticks drawings to candle wicks & bodies!)
                MagnetModeToolButton(
                    magnetMode = magnetMode,
                    onClick = onCycleMagnetMode,
                )

                // 45° / 90° Angle Lock Button for Trendlines & Rays (matches TradingView ∠ icon)
                AngleLockToolButton(
                    enabled = isAngleLockEnabled,
                    onClick = onToggleAngleLock,
                    testTag = "drawing_tool_angle_lock",
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(TvBorderSubtle),
                )

                toolItems.forEach { (tool, icon, labelRes) ->
                    val selected = tool == activeTool
                    val customTint = when {
                        selected -> TvAccentBlue
                        tool == DrawingTool.LONG_POSITION -> TvBullGreen
                        tool == DrawingTool.SHORT_POSITION -> TvBearRed
                        else -> null
                    }
                    DrawingToolButton(
                        icon = icon,
                        contentDescription = stringResource(labelRes),
                        selected = selected,
                        tintOverride = customTint,
                        testTag = "drawing_tool_${tool.name}",
                        onClick = { onSelectTool(tool) },
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(TvBorderSubtle),
                )

                DrawingToolButton(
                    icon = if (areDrawingsVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.tool_toggle_visibility),
                    selected = !areDrawingsVisible,
                    testTag = "drawing_tool_visibility",
                    onClick = onToggleVisibility,
                )

                if (hasDrawings) {
                    DrawingToolButton(
                        icon = Icons.Outlined.DeleteSweep,
                        contentDescription = stringResource(R.string.tool_clear_all),
                        selected = false,
                        tintOverride = TvBearRed,
                        testTag = "drawing_tool_clear_all",
                        onClick = onClearAll,
                    )
                }
            }
        }
    }
}

/**
 * Custom Horseshoe Magnet Icon Button matching TradingView's Weak / Strong Magnet Tool.
 */
@Composable
fun MagnetModeToolButton(
    magnetMode: MagnetMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = magnetMode != MagnetMode.OFF
    val tint = when (magnetMode) {
        MagnetMode.OFF -> TvTextPrimary
        MagnetMode.WEAK -> TvAccentBlue
        MagnetMode.STRONG -> Color(0xFF4C8DFF)
    }

    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(
                when (magnetMode) {
                    MagnetMode.OFF -> Color.Transparent
                    MagnetMode.WEAK -> TvAccentBlue.copy(alpha = 0.22f)
                    MagnetMode.STRONG -> TvAccentBlue.copy(alpha = 0.36f)
                }
            )
            .border(
                width = if (magnetMode == MagnetMode.STRONG) 1.dp else 0.dp,
                color = if (magnetMode == MagnetMode.STRONG) TvAccentBlue else Color.Transparent,
                shape = RoundedCornerShape(7.dp),
            )
            .clickable(onClick = onClick)
            .testTag("drawing_tool_magnet"),
        contentAlignment = Alignment.Center,
    ) {
        // Crisp horseshoe U-magnet glyph
        Canvas(modifier = Modifier.size(18.dp)) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Butt)
            val pad = 3.dp.toPx()
            val w = size.width - pad * 2f
            val h = size.height - pad * 2f
            // U-arc bottom
            drawArc(
                color = tint,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(pad, pad + h * 0.2f),
                size = Size(w, h * 0.8f),
                style = stroke,
            )
            // Left & right legs
            drawLine(tint, Offset(pad, pad), Offset(pad, pad + h * 0.62f), strokeWidth = 2.dp.toPx())
            drawLine(tint, Offset(size.width - pad, pad), Offset(size.width - pad, pad + h * 0.62f), strokeWidth = 2.dp.toPx())
            // Pole caps
            val capCol = if (active) Color.White else TvTextSecondary
            drawLine(capCol, Offset(pad - 1.dp.toPx(), pad + 2.dp.toPx()), Offset(pad + 1.dp.toPx(), pad + 2.dp.toPx()), strokeWidth = 2.2.dp.toPx())
            drawLine(capCol, Offset(size.width - pad - 1.dp.toPx(), pad + 2.dp.toPx()), Offset(size.width - pad + 1.dp.toPx(), pad + 2.dp.toPx()), strokeWidth = 2.2.dp.toPx())
        }

        // Small W / S badge in bottom-right corner when active
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(1.dp)
                    .clip(CircleShape)
                    .background(TvAccentBlue)
                    .padding(horizontal = 3.dp),
            ) {
                Text(
                    text = if (magnetMode == MagnetMode.STRONG) "S" else "W",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    lineHeight = 9.sp,
                )
            }
        }
    }
}

/**
 * TradingView-style 45° / 90° Angle-Lock Button (∠ glyph) for snapping Trendlines & Rays.
 */
@Composable
fun AngleLockToolButton(
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val tint = if (enabled) TvAccentBlue else TvTextPrimary
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) TvAccentBlue.copy(alpha = 0.28f) else Color.Transparent)
            .border(
                width = if (enabled) 1.dp else 0.dp,
                color = if (enabled) TvAccentBlue else Color.Transparent,
                shape = RoundedCornerShape(7.dp),
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val strokePx = 1.8.dp.toPx()
            val pad = 2.5.dp.toPx()
            val left = pad
            val right = size.width - pad
            val bottom = size.height - pad
            val top = pad
            // Horizontal base ray
            drawLine(
                color = tint,
                start = Offset(left, bottom),
                end = Offset(right, bottom),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            // 45-degree diagonal ray
            drawLine(
                color = tint,
                start = Offset(left, bottom),
                end = Offset(right - 1.dp.toPx(), top + 1.dp.toPx()),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            // Angle arc inside vertex
            val arcRadius = (right - left) * 0.56f
            drawArc(
                color = tint,
                startAngle = -45f,
                sweepAngle = 45f,
                useCenter = false,
                topLeft = Offset(left - arcRadius, bottom - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        if (enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(1.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(TvAccentBlue)
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = "45°",
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    lineHeight = 8.sp,
                )
            }
        }
    }
}

@Composable
private fun DrawingToolButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    testTag: String,
    tintOverride: Color? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) TvAccentBlue.copy(alpha = 0.25f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tintOverride ?: if (selected) TvAccentBlue else TvTextPrimary,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * TradingView-style Floating OHLCV Crosshair Tooltip HUD Card.
 */
@Composable
fun FloatingOhlcTooltip(
    info: HoveredCandleInfo,
    ticker: String,
    timeframeLabel: String,
    decimals: Int,
    timezone: ChartTimezone,
    isLightCanvas: Boolean,
    showVolume: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (isLightCanvas) Color(0xF6FFFFFF) else Color(0xF2131722)
    val border = if (isLightCanvas) Color(0xFFD6DAE4) else TvBorderSubtle
    val primaryText = if (isLightCanvas) Color(0xFF131722) else TvTextPrimary
    val mutedText = if (isLightCanvas) Color(0xFF787B86) else TvTextSecondary
    val changeColor = if (info.change >= 0f) TvBullGreen else TvBearRed
    val barRange = (info.high - info.low).toDouble()

    Surface(
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(9.dp))
            .border(1.dp, border, RoundedCornerShape(9.dp))
            .testTag("floating_ohlc_tooltip"),
        shape = RoundedCornerShape(9.dp),
        color = bg,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "$ticker · $timeframeLabel",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                )
                Text(
                    text = PriceFormatter.formatTimestamp(info.timeSec, timezone),
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedText,
                )
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = mutedText,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OhlcMiniValue("O", PriceFormatter.formatPrice(info.open.toDouble(), decimals), mutedText, primaryText)
                OhlcMiniValue("H", PriceFormatter.formatPrice(info.high.toDouble(), decimals), mutedText, primaryText)
                OhlcMiniValue("L", PriceFormatter.formatPrice(info.low.toDouble(), decimals), mutedText, primaryText)
                OhlcMiniValue("C", PriceFormatter.formatPrice(info.close.toDouble(), decimals), mutedText, changeColor)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${PriceFormatter.formatSignedChange(info.change.toDouble(), decimals)} (${PriceFormatter.formatSignedPercent(info.changePercent.toDouble())})",
                    style = PriceTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = changeColor,
                )
                Text(
                    text = "Rng ${PriceFormatter.formatPrice(barRange, decimals)}",
                    style = PriceTextStyle.copy(fontSize = 10.sp),
                    color = mutedText,
                )
                if (showVolume && info.volume > 0f) {
                    Text(
                        text = "Vol ${PriceFormatter.formatVolume(info.volume)}",
                        style = PriceTextStyle.copy(fontSize = 10.sp),
                        color = mutedText,
                    )
                }
            }
        }
    }
}

@Composable
private fun OhlcMiniValue(label: String, value: String, labelColor: Color, valueColor: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, fontSize = 11.sp, color = labelColor)
        Text(
            text = value,
            style = PriceTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = valueColor,
        )
    }
}
