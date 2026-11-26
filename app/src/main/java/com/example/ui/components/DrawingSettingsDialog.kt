package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ChartDrawing
import com.example.data.ChartLineStyle
import com.example.data.ChartTimezone
import com.example.data.DrawingExtendMode
import com.example.data.DrawingLineEnd
import com.example.data.DrawingStatsMode
import com.example.data.DrawingStatsPosition
import com.example.data.DrawingTextHAlign
import com.example.data.DrawingTextVAlign
import com.example.data.DrawingTool
import com.example.data.PriceFormatter
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextMuted
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

private val drawingColorSwatches = listOf(
    0xFF2962FFL, // TradingView Blue
    0xFF787B86L, // Neutral Gray
    0xFFFFFFFFL, // White
    0xFF131722L, // Ink Black
    0xFF089981L, // Bull Green
    0xFFF23645L, // Bear Red
    0xFFFF9800L, // Amber Orange
    0xFFF7931AL, // Gold
    0xFF9C27B0L, // Purple
    0xFF00BCD4L, // Cyan
)

/**
 * TradingView-faithful Drawing Settings Dialog for Trendline, Rectangle, and all other
 * chart-anchored drawings with 4 tabs: Style | Text | Coordinates | Visibility.
 */
@Composable
fun DrawingSettingsDialog(
    initialDrawing: ChartDrawing,
    initialTab: Int = 0,
    decimals: Int,
    timezone: ChartTimezone,
    onDismiss: () -> Unit,
    onApply: (ChartDrawing) -> Unit,
) {
    var draft by remember(initialDrawing.id) { mutableStateOf(initialDrawing) }
    var activeTab by remember(initialDrawing.id, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var showTemplateMenu by remember { mutableStateOf(false) }

    val toolTitle = when (draft.tool) {
        DrawingTool.TREND_LINE -> stringResource(R.string.drawing_settings_trendline)
        DrawingTool.RECTANGLE -> stringResource(R.string.drawing_settings_rectangle)
        DrawingTool.HORIZONTAL_LINE -> stringResource(R.string.tool_horizontal_line)
        DrawingTool.HORIZONTAL_RAY -> stringResource(R.string.tool_horizontal_ray)
        DrawingTool.VERTICAL_LINE -> stringResource(R.string.tool_vertical_line)
        DrawingTool.RAY -> stringResource(R.string.tool_ray)
        DrawingTool.FIB_RETRACEMENT -> stringResource(R.string.tool_fib)
        DrawingTool.LONG_POSITION -> stringResource(R.string.tool_long_position)
        DrawingTool.SHORT_POSITION -> stringResource(R.string.tool_short_position)
        DrawingTool.MEASURE -> stringResource(R.string.tool_measure)
        DrawingTool.BRUSH -> stringResource(R.string.tool_brush)
        DrawingTool.TEXT_NOTE -> stringResource(R.string.tool_text)
        DrawingTool.CURSOR, DrawingTool.CROSSHAIR -> stringResource(R.string.drawing_settings_trendline)
    }

    val tabs = listOf(
        stringResource(R.string.drawing_tab_style),
        stringResource(R.string.drawing_tab_text),
        stringResource(R.string.drawing_tab_coordinates),
        stringResource(R.string.drawing_tab_visibility),
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0A0B0E))
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(16.dp))
                .testTag("drawing_settings_dialog"),
        ) {
            // Header: Tool Name + Edit Icon + Close X
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = toolTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    color = TvTextPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = TvTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("drawing_settings_close"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.settings_close_cd),
                        tint = TvTextPrimary,
                    )
                }
            }

            // 4-Tab Bar with TradingView White Indicator Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                tabs.forEachIndexed { index, label ->
                    val selected = activeTab == index
                    Column(
                        modifier = Modifier
                            .clickable { activeTab = index }
                            .padding(top = 6.dp)
                            .testTag("drawing_settings_tab_$index"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = label,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = if (selected) TvTextPrimary else TvTextSecondary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .width(if (selected) 44.dp else 0.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (selected) TvTextPrimary else Color.Transparent),
                        )
                    }
                }
            }
            HorizontalDivider(color = TvDivider, thickness = 1.dp)

            // Tab Content Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        if (draft.tool == DrawingTool.RECTANGLE) {
                            RectangleStyleTab(draft = draft, onUpdate = { draft = it })
                        } else {
                            TrendlineStyleTab(draft = draft, onUpdate = { draft = it })
                        }
                    }

                    1 -> DrawingTextTab(draft = draft, onUpdate = { draft = it })

                    2 -> DrawingCoordinatesTab(
                        draft = draft,
                        decimals = decimals,
                        timezone = timezone,
                        onUpdate = { draft = it },
                    )

                    3 -> DrawingVisibilityTab(draft = draft, onUpdate = { draft = it })
                }
            }

            HorizontalDivider(color = TvDivider, thickness = 0.75.dp)

            // Footer: Template dropdown | Cancel | Ok
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { showTemplateMenu = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("drawing_template_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_template),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvTextSecondary,
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = TvTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showTemplateMenu,
                        onDismissRequest = { showTemplateMenu = false },
                        containerColor = TvSurfaceElevated,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Default Blue", color = TvTextPrimary) },
                            onClick = {
                                draft = draft.copy(
                                    colorHex = 0xFF2962FFL,
                                    fillColorHex = 0xFF2962FFL,
                                    fillAlpha = 0.18f,
                                    strokeWidth = 2f,
                                    lineStyle = ChartLineStyle.SOLID,
                                )
                                showTemplateMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Bullish Green", color = TvTextPrimary) },
                            onClick = {
                                draft = draft.copy(
                                    colorHex = 0xFF089981L,
                                    fillColorHex = 0xFF089981L,
                                    fillAlpha = 0.20f,
                                    strokeWidth = 2f,
                                    lineStyle = ChartLineStyle.SOLID,
                                )
                                showTemplateMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Bearish Red", color = TvTextPrimary) },
                            onClick = {
                                draft = draft.copy(
                                    colorHex = 0xFFF23645L,
                                    fillColorHex = 0xFFF23645L,
                                    fillAlpha = 0.20f,
                                    strokeWidth = 2f,
                                    lineStyle = ChartLineStyle.SOLID,
                                )
                                showTemplateMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Neutral Gray", color = TvTextPrimary) },
                            onClick = {
                                draft = draft.copy(
                                    colorHex = 0xFF787B86L,
                                    fillColorHex = 0xFF787B86L,
                                    fillAlpha = 0.15f,
                                    strokeWidth = 1.5f,
                                    lineStyle = ChartLineStyle.DASHED,
                                )
                                showTemplateMenu = false
                            },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, TvTextPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("drawing_settings_cancel"),
                    ) {
                        Text(
                            text = stringResource(R.string.watchlist_cancel),
                            color = TvTextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Button(
                        onClick = { onApply(draft) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TvTextPrimary,
                            contentColor = TvBlack,
                        ),
                        modifier = Modifier.testTag("drawing_settings_ok"),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_ok),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendlineStyleTab(
    draft: ChartDrawing,
    onUpdate: (ChartDrawing) -> Unit,
) {
    var expandLinePicker by remember { mutableStateOf(false) }

    // Line row: Swatch + Stroke Preview + Left End + Right End
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.drawing_line_label),
            style = MaterialTheme.typography.bodyLarge,
            color = TvTextPrimary,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Combined Color Swatch + Stroke preview button
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(
                        1.dp,
                        if (expandLinePicker) TvAccentBlue else TvBorderSubtle,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable { expandLinePicker = !expandLinePicker }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(draft.colorHex))
                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp)),
                )
                LineStylePreviewBar(
                    lineStyle = draft.lineStyle,
                    strokeWidth = draft.strokeWidth,
                    color = TvTextPrimary,
                )
            }

            // Left end toggle (Normal vs Arrow)
            EndCapToggleButton(
                isArrow = draft.leftEnd == DrawingLineEnd.ARROW,
                isRight = false,
                onClick = {
                    val next = if (draft.leftEnd == DrawingLineEnd.NORMAL) DrawingLineEnd.ARROW else DrawingLineEnd.NORMAL
                    onUpdate(draft.copy(leftEnd = next))
                },
            )

            // Right end toggle (Normal vs Arrow)
            EndCapToggleButton(
                isArrow = draft.rightEnd == DrawingLineEnd.ARROW,
                isRight = true,
                onClick = {
                    val next = if (draft.rightEnd == DrawingLineEnd.NORMAL) DrawingLineEnd.ARROW else DrawingLineEnd.NORMAL
                    onUpdate(draft.copy(rightEnd = next))
                },
            )
        }
    }

    if (expandLinePicker) {
        InlineStrokeStylePicker(
            selectedColorHex = draft.colorHex,
            strokeWidth = draft.strokeWidth,
            lineStyle = draft.lineStyle,
            onSelectColor = { onUpdate(draft.copy(colorHex = it)) },
            onSelectWidth = { onUpdate(draft.copy(strokeWidth = it)) },
            onSelectLineStyle = { onUpdate(draft.copy(lineStyle = it)) },
        )
    }

    // Extend dropdown
    DrawingDropdownRow(
        label = stringResource(R.string.drawing_extend_label),
        selectedText = draft.extendMode.label,
        options = DrawingExtendMode.entries.map { it.label to it },
        onSelect = { onUpdate(draft.copy(extendMode = it)) },
    )

    // Middle point & Price labels checkboxes
    DrawingCheckboxRow(
        label = stringResource(R.string.drawing_middle_point),
        checked = draft.showMiddlePoint,
        onToggle = { onUpdate(draft.copy(showMiddlePoint = !draft.showMiddlePoint)) },
    )
    DrawingCheckboxRow(
        label = stringResource(R.string.drawing_price_labels),
        checked = draft.showPriceLabels,
        onToggle = { onUpdate(draft.copy(showPriceLabels = !draft.showPriceLabels)) },
    )

    // INFO section header
    Text(
        text = stringResource(R.string.drawing_section_info),
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
        color = TvTextMuted,
        modifier = Modifier.padding(top = 4.dp),
    )

    DrawingDropdownRow(
        label = stringResource(R.string.drawing_stats_label),
        selectedText = draft.statsMode.label,
        options = DrawingStatsMode.entries.map { it.label to it },
        onSelect = { onUpdate(draft.copy(statsMode = it)) },
    )

    DrawingDropdownRow(
        label = stringResource(R.string.drawing_stats_position),
        selectedText = draft.statsPosition.label,
        options = DrawingStatsPosition.entries.map { it.label to it },
        onSelect = { onUpdate(draft.copy(statsPosition = it)) },
    )

    DrawingCheckboxRow(
        label = stringResource(R.string.drawing_always_show_stats),
        checked = draft.alwaysShowStats,
        onToggle = { onUpdate(draft.copy(alwaysShowStats = !draft.alwaysShowStats)) },
    )
}

@Composable
private fun RectangleStyleTab(
    draft: ChartDrawing,
    onUpdate: (ChartDrawing) -> Unit,
) {
    var expandBorderPicker by remember { mutableStateOf(false) }
    var expandFillPicker by remember { mutableStateOf(false) }

    // Border row: Checkbox + Color/Stroke/Style button
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DrawingCheckboxRow(
            label = stringResource(R.string.drawing_rect_border),
            checked = draft.showBorder,
            onToggle = { onUpdate(draft.copy(showBorder = !draft.showBorder)) },
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    1.dp,
                    if (expandBorderPicker) TvAccentBlue else TvBorderSubtle,
                    RoundedCornerShape(8.dp),
                )
                .clickable {
                    expandBorderPicker = !expandBorderPicker
                    if (expandBorderPicker) expandFillPicker = false
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(draft.colorHex))
                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp)),
            )
            LineStylePreviewBar(
                lineStyle = draft.lineStyle,
                strokeWidth = draft.strokeWidth,
                color = TvTextPrimary,
            )
        }
    }

    if (expandBorderPicker) {
        InlineStrokeStylePicker(
            selectedColorHex = draft.colorHex,
            strokeWidth = draft.strokeWidth,
            lineStyle = draft.lineStyle,
            onSelectColor = { onUpdate(draft.copy(colorHex = it)) },
            onSelectWidth = { onUpdate(draft.copy(strokeWidth = it)) },
            onSelectLineStyle = { onUpdate(draft.copy(lineStyle = it)) },
        )
    }

    // Background Fill row: Checkbox + Swatch + Opacity %
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DrawingCheckboxRow(
            label = stringResource(R.string.drawing_rect_background),
            checked = draft.showFill,
            onToggle = { onUpdate(draft.copy(showFill = !draft.showFill)) },
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    1.dp,
                    if (expandFillPicker) TvAccentBlue else TvBorderSubtle,
                    RoundedCornerShape(8.dp),
                )
                .clickable {
                    expandFillPicker = !expandFillPicker
                    if (expandFillPicker) expandBorderPicker = false
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(draft.fillColorHex).copy(alpha = draft.fillAlpha.coerceIn(0.15f, 1f)))
                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(5.dp)),
            )
            Text(
                text = "${(draft.fillAlpha * 100).toInt()}%",
                fontSize = 12.sp,
                color = TvTextPrimary,
            )
        }
    }

    if (expandFillPicker) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF14171F))
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ColorSwatchPaletteRow(
                selectedHex = draft.fillColorHex,
                onSelect = { onUpdate(draft.copy(fillColorHex = it)) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0.10f to "10%", 0.18f to "18%", 0.25f to "25%", 0.40f to "40%", 0.60f to "60%").forEach { (alpha, lbl) ->
                    val sel = kotlin.math.abs(draft.fillAlpha - alpha) < 0.04f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) TvAccentBlue.copy(alpha = 0.25f) else Color.Transparent)
                            .border(1.dp, if (sel) TvAccentBlue else TvBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable { onUpdate(draft.copy(fillAlpha = alpha)) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(lbl, fontSize = 11.sp, color = TvTextPrimary)
                    }
                }
            }
        }
    }

    // Extend left / right / both
    DrawingDropdownRow(
        label = stringResource(R.string.drawing_extend_label),
        selectedText = draft.extendMode.label,
        options = DrawingExtendMode.entries.map { it.label to it },
        onSelect = { onUpdate(draft.copy(extendMode = it)) },
    )

    // Middle line & Price labels
    DrawingCheckboxRow(
        label = stringResource(R.string.drawing_rect_middle_line),
        checked = draft.showMiddleLine,
        onToggle = { onUpdate(draft.copy(showMiddleLine = !draft.showMiddleLine)) },
    )

    DrawingCheckboxRow(
        label = stringResource(R.string.drawing_price_labels),
        checked = draft.showPriceLabels,
        onToggle = { onUpdate(draft.copy(showPriceLabels = !draft.showPriceLabels)) },
    )
}

@Composable
private fun DrawingTextTab(
    draft: ChartDrawing,
    onUpdate: (ChartDrawing) -> Unit,
) {
    var expandTextColors by remember { mutableStateOf(false) }
    var showFontSizeMenu by remember { mutableStateOf(false) }
    var showVAlignMenu by remember { mutableStateOf(false) }
    var showHAlignMenu by remember { mutableStateOf(false) }

    // Top formatting bar: Color swatch | Size dropdown | B | I
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Color square
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    1.dp,
                    if (expandTextColors) TvAccentBlue else TvBorderSubtle,
                    RoundedCornerShape(8.dp),
                )
                .clickable { expandTextColors = !expandTextColors },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(draft.textColorHex))
                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp)),
            )
        }

        // Font size dropdown
        Box {
            Row(
                modifier = Modifier
                    .width(96.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { showFontSizeMenu = true }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = draft.textSizeSp.toString(),
                    fontSize = 14.sp,
                    color = TvTextPrimary,
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TvTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = showFontSizeMenu,
                onDismissRequest = { showFontSizeMenu = false },
                containerColor = TvSurfaceElevated,
            ) {
                listOf(8, 10, 11, 12, 14, 16, 18, 20, 24).forEach { sz ->
                    DropdownMenuItem(
                        text = { Text("$sz", color = TvTextPrimary) },
                        onClick = {
                            onUpdate(draft.copy(textSizeSp = sz))
                            showFontSizeMenu = false
                        },
                    )
                }
            }
        }

        // Bold toggle
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (draft.textBold) TvAccentBlue.copy(alpha = 0.28f) else Color.Transparent)
                .border(1.dp, if (draft.textBold) TvAccentBlue else TvBorderSubtle, RoundedCornerShape(8.dp))
                .clickable { onUpdate(draft.copy(textBold = !draft.textBold)) }
                .testTag("drawing_text_bold"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "B",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TvTextPrimary,
            )
        }

        // Italic toggle
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (draft.textItalic) TvAccentBlue.copy(alpha = 0.28f) else Color.Transparent)
                .border(1.dp, if (draft.textItalic) TvAccentBlue else TvBorderSubtle, RoundedCornerShape(8.dp))
                .clickable { onUpdate(draft.copy(textItalic = !draft.textItalic)) }
                .testTag("drawing_text_italic"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "I",
                fontSize = 16.sp,
                fontStyle = FontStyle.Italic,
                color = TvTextPrimary,
            )
        }
    }

    if (expandTextColors) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF14171F))
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
                .padding(10.dp),
        ) {
            ColorSwatchPaletteRow(
                selectedHex = draft.textColorHex,
                onSelect = { onUpdate(draft.copy(textColorHex = it)) },
            )
        }
    }

    // Multiline "Add text" box matching TradingView Screenshot #3
    OutlinedTextField(
        value = draft.text,
        onValueChange = { onUpdate(draft.copy(text = it)) },
        placeholder = {
            Text(
                text = stringResource(R.string.drawing_add_text_hint),
                color = TvTextSecondary,
            )
        },
        minLines = 4,
        maxLines = 6,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TvTextPrimary.copy(alpha = 0.7f),
            unfocusedBorderColor = TvBorderSubtle,
            focusedTextColor = TvTextPrimary,
            unfocusedTextColor = TvTextPrimary,
            cursorColor = TvTextPrimary,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("drawing_text_input"),
    )

    // Text alignment row: Top/Middle/Bottom + Left/Center/Right
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.drawing_text_alignment),
            style = MaterialTheme.typography.bodyMedium,
            color = TvTextPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                Row(
                    modifier = Modifier
                        .width(102.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { showVAlignMenu = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(draft.textVAlign.label, fontSize = 13.sp, color = TvTextPrimary)
                    Icon(Icons.Outlined.KeyboardArrowDown, null, tint = TvTextSecondary, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = showVAlignMenu,
                    onDismissRequest = { showVAlignMenu = false },
                    containerColor = TvSurfaceElevated,
                ) {
                    DrawingTextVAlign.entries.forEach { v ->
                        DropdownMenuItem(
                            text = { Text(v.label, color = TvTextPrimary) },
                            onClick = {
                                onUpdate(draft.copy(textVAlign = v))
                                showVAlignMenu = false
                            },
                        )
                    }
                }
            }

            Box {
                Row(
                    modifier = Modifier
                        .width(102.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { showHAlignMenu = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(draft.textHAlign.label, fontSize = 13.sp, color = TvTextPrimary)
                    Icon(Icons.Outlined.KeyboardArrowDown, null, tint = TvTextSecondary, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = showHAlignMenu,
                    onDismissRequest = { showHAlignMenu = false },
                    containerColor = TvSurfaceElevated,
                ) {
                    DrawingTextHAlign.entries.forEach { h ->
                        DropdownMenuItem(
                            text = { Text(h.label, color = TvTextPrimary) },
                            onClick = {
                                onUpdate(draft.copy(textHAlign = h))
                                showHAlignMenu = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawingCoordinatesTab(
    draft: ChartDrawing,
    decimals: Int,
    timezone: ChartTimezone,
    onUpdate: (ChartDrawing) -> Unit,
) {
    var price1Text by remember(draft.id) {
        mutableStateOf(String.format(java.util.Locale.US, "%.${decimals.coerceIn(0, 6)}f", draft.startPrice))
    }
    var price2Text by remember(draft.id) {
        mutableStateOf(String.format(java.util.Locale.US, "%.${decimals.coerceIn(0, 6)}f", draft.endPrice))
    }

    CoordinateFieldRow(
        label = "#1 (Price)",
        value = price1Text,
        timeLabel = PriceFormatter.formatTimestamp(draft.startTimeSec, timezone),
        onValueChange = { raw ->
            price1Text = raw
            raw.toDoubleOrNull()?.let { p ->
                val updated = if (draft.tool == DrawingTool.HORIZONTAL_LINE || draft.tool == DrawingTool.HORIZONTAL_RAY) {
                    draft.copy(startPrice = p, endPrice = p)
                } else {
                    draft.copy(startPrice = p)
                }
                onUpdate(updated)
            }
        },
    )

    if (draft.tool != DrawingTool.HORIZONTAL_LINE &&
        draft.tool != DrawingTool.HORIZONTAL_RAY &&
        draft.tool != DrawingTool.VERTICAL_LINE &&
        draft.tool != DrawingTool.TEXT_NOTE
    ) {
        CoordinateFieldRow(
            label = "#2 (Price)",
            value = price2Text,
            timeLabel = PriceFormatter.formatTimestamp(draft.endTimeSec, timezone),
            onValueChange = { raw ->
                price2Text = raw
                raw.toDoubleOrNull()?.let { p ->
                    onUpdate(draft.copy(endPrice = p))
                }
            },
        )
    }

    DrawingCheckboxRow(
        label = stringResource(R.string.drawing_lock_position),
        checked = draft.isLocked,
        onToggle = { onUpdate(draft.copy(isLocked = !draft.isLocked)) },
    )
}

@Composable
private fun CoordinateFieldRow(
    label: String,
    value: String,
    timeLabel: String,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TvTextPrimary)
            Text(timeLabel, style = MaterialTheme.typography.labelMedium, color = TvTextSecondary)
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TvAccentBlue,
                unfocusedBorderColor = TvBorderSubtle,
                focusedTextColor = TvTextPrimary,
                unfocusedTextColor = TvTextPrimary,
                cursorColor = TvTextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DrawingVisibilityTab(
    draft: ChartDrawing,
    onUpdate: (ChartDrawing) -> Unit,
) {
    Text(
        text = stringResource(R.string.drawing_visibility_desc),
        style = MaterialTheme.typography.bodySmall,
        color = TvTextSecondary,
    )
    DrawingCheckboxRow(
        label = "Seconds (1s–59s)",
        checked = draft.showOnSeconds,
        onToggle = { onUpdate(draft.copy(showOnSeconds = !draft.showOnSeconds)) },
    )
    DrawingCheckboxRow(
        label = "Minutes (1m, 3m, 5m, 15m, 30m)",
        checked = draft.showOnMinutes,
        onToggle = { onUpdate(draft.copy(showOnMinutes = !draft.showOnMinutes)) },
    )
    DrawingCheckboxRow(
        label = "Hours (1h, 4h)",
        checked = draft.showOnHours,
        onToggle = { onUpdate(draft.copy(showOnHours = !draft.showOnHours)) },
    )
    DrawingCheckboxRow(
        label = "Days (1D)",
        checked = draft.showOnDays,
        onToggle = { onUpdate(draft.copy(showOnDays = !draft.showOnDays)) },
    )
    DrawingCheckboxRow(
        label = "Weeks (1W)",
        checked = draft.showOnWeeks,
        onToggle = { onUpdate(draft.copy(showOnWeeks = !draft.showOnWeeks)) },
    )
    DrawingCheckboxRow(
        label = "Months (1M)",
        checked = draft.showOnMonths,
        onToggle = { onUpdate(draft.copy(showOnMonths = !draft.showOnMonths)) },
    )
}

@Composable
private fun InlineStrokeStylePicker(
    selectedColorHex: Long,
    strokeWidth: Float,
    lineStyle: ChartLineStyle,
    onSelectColor: (Long) -> Unit,
    onSelectWidth: (Float) -> Unit,
    onSelectLineStyle: (ChartLineStyle) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF14171F))
            .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ColorSwatchPaletteRow(selectedHex = selectedColorHex, onSelect = onSelectColor)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(1f to "1px", 2f to "2px", 3f to "3px", 4f to "4px").forEach { (w, lbl) ->
                val sel = kotlin.math.abs(strokeWidth - w) < 0.5f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) TvAccentBlue.copy(alpha = 0.25f) else Color.Transparent)
                        .border(1.dp, if (sel) TvAccentBlue else TvBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { onSelectWidth(w) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(lbl, fontSize = 11.sp, color = TvTextPrimary)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChartLineStyle.entries.forEach { st ->
                val sel = st == lineStyle
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) TvAccentBlue.copy(alpha = 0.25f) else Color.Transparent)
                        .border(1.dp, if (sel) TvAccentBlue else TvBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { onSelectLineStyle(st) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(st.label, fontSize = 11.sp, color = TvTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchPaletteRow(
    selectedHex: Long,
    onSelect: (Long) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        drawingColorSwatches.forEach { hex ->
            val sel = hex == selectedHex
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                        width = if (sel) 2.dp else 1.dp,
                        color = if (sel) TvAccentBlue else TvBorderSubtle,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(hex) },
            )
        }
    }
}

@Composable
private fun EndCapToggleButton(
    isArrow: Boolean,
    isRight: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isArrow) TvAccentBlue.copy(alpha = 0.22f) else Color.Transparent)
            .border(1.dp, if (isArrow) TvAccentBlue else TvBorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val glyph = when {
            isArrow && !isRight -> "←─"
            isArrow && isRight -> "─→"
            !isRight -> "o─"
            else -> "─o"
        }
        Text(
            text = glyph,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TvTextPrimary,
        )
    }
}

@Composable
private fun LineStylePreviewBar(
    lineStyle: ChartLineStyle,
    strokeWidth: Float,
    color: Color,
) {
    val label = when (lineStyle) {
        ChartLineStyle.SOLID -> "───"
        ChartLineStyle.DASHED -> "- - -"
        ChartLineStyle.DOTTED -> "····"
    }
    Text(
        text = "$label ${strokeWidth.toInt()}px",
        fontSize = 11.sp,
        color = color,
    )
}

@Composable
private fun DrawingCheckboxRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(21.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) TvTextPrimary else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    brush = SolidColor(if (checked) TvTextPrimary else TvTextSecondary),
                    shape = RoundedCornerShape(5.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = TvBlack,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = TvTextPrimary,
        )
    }
}

@Composable
private fun <T> DrawingDropdownRow(
    label: String,
    selectedText: String,
    options: List<Pair<String, T>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = TvTextPrimary,
            modifier = Modifier.weight(0.42f),
        )
        Box(modifier = Modifier.weight(0.58f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = selectedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvTextPrimary,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TvTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = TvSurfaceElevated,
            ) {
                options.forEach { (optLabel, optValue) ->
                    DropdownMenuItem(
                        text = { Text(optLabel, color = TvTextPrimary) },
                        onClick = {
                            onSelect(optValue)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
