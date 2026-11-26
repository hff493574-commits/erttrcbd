package com.example.ui.components

import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.CandleColorPreset
import com.example.data.ChartLineStyle
import com.example.data.ChartScaleMode
import com.example.data.ChartSettings
import com.example.data.ChartTimezone
import com.example.data.CrosshairMagnetMode
import com.example.data.WatermarkMode
import com.example.data.WsConnectionState
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvPillSurface
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

private enum class SettingsTab { SYMBOL, STATUS, SCALES, CANVAS, TRADING }

private val SwatchPalette = listOf(
    "#FFFFFF",
    "#D1D4DC",
    "#B2B5BE",
    "#5D606B",
    "#131722",
    "#000000",
    "#089981",
    "#26A69A",
    "#F23645",
    "#2962FF",
    "#FF9800",
    "#9C27B0",
)

@Composable
fun ChartSettingsDialog(
    initialSettings: ChartSettings,
    wsConnectionState: WsConnectionState,
    onDismiss: () -> Unit,
    onApply: (ChartSettings) -> Unit,
    onOpenApiKeySettings: () -> Unit,
) {
    var draft by remember(initialSettings) { mutableStateOf(initialSettings) }
    var activeTab by remember { mutableStateOf(SettingsTab.SYMBOL) }
    var templateMenuExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 680.dp)
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = TvBlack,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TvTextPrimary,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.settings_close_cd),
                            tint = TvTextPrimary,
                        )
                    }
                }

                // TradingView 5-section split body (matching screenshots 4, 7, 9)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .padding(horizontal = 10.dp),
                ) {
                    // Left sidebar navigation
                    Column(
                        modifier = Modifier
                            .width(134.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        SettingsNavTab(
                            label = stringResource(R.string.settings_tab_symbol),
                            icon = Icons.Outlined.CandlestickChart,
                            selected = activeTab == SettingsTab.SYMBOL,
                            testTag = "settings_tab_symbol",
                            onClick = { activeTab = SettingsTab.SYMBOL },
                        )
                        SettingsNavTab(
                            label = stringResource(R.string.settings_tab_status),
                            icon = Icons.Outlined.FormatListBulleted,
                            selected = activeTab == SettingsTab.STATUS,
                            testTag = "settings_tab_status",
                            onClick = { activeTab = SettingsTab.STATUS },
                        )
                        SettingsNavTab(
                            label = stringResource(R.string.settings_tab_scales),
                            icon = Icons.Outlined.Straighten,
                            selected = activeTab == SettingsTab.SCALES,
                            testTag = "settings_tab_scales",
                            onClick = { activeTab = SettingsTab.SCALES },
                        )
                        SettingsNavTab(
                            label = stringResource(R.string.settings_tab_canvas),
                            icon = Icons.Outlined.Edit,
                            selected = activeTab == SettingsTab.CANVAS,
                            testTag = "settings_tab_canvas",
                            onClick = { activeTab = SettingsTab.CANVAS },
                        )
                        SettingsNavTab(
                            label = stringResource(R.string.settings_tab_trading),
                            icon = Icons.Outlined.ShowChart,
                            selected = activeTab == SettingsTab.TRADING,
                            testTag = "settings_tab_trading",
                            onClick = { activeTab = SettingsTab.TRADING },
                        )
                    }

                    // Right configuration content
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (activeTab) {
                            SettingsTab.SYMBOL -> SymbolSettingsSection(
                                draft = draft,
                                onChange = { draft = it },
                            )

                            SettingsTab.STATUS -> StatusLineSettingsSection(
                                draft = draft,
                                onChange = { draft = it },
                            )

                            SettingsTab.SCALES -> ScalesSettingsSection(
                                draft = draft,
                                onChange = { draft = it },
                            )

                            SettingsTab.CANVAS -> CanvasSettingsSection(
                                draft = draft,
                                onChange = { draft = it },
                            )

                            SettingsTab.TRADING -> TradingSettingsSection(
                                draft = draft,
                                wsConnectionState = wsConnectionState,
                                onChange = { draft = it },
                                onOpenApiKeySettings = {
                                    onDismiss()
                                    onOpenApiKeySettings()
                                },
                            )
                        }
                    }
                }

                HorizontalDivider(color = TvDivider)

                // Footer: Template dropdown on left, Cancel + White Ok on right (exact TradingView layout)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { templateMenuExpanded = true }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("settings_template_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_template),
                                style = MaterialTheme.typography.labelMedium,
                                color = TvTextPrimary,
                            )
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                tint = TvTextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = templateMenuExpanded,
                            onDismissRequest = { templateMenuExpanded = false },
                            containerColor = TvSurfaceElevated,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Monochrome Light (Default)", color = TvTextPrimary) },
                                onClick = {
                                    templateMenuExpanded = false
                                    draft = ChartSettings.monochromeLight()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Classic Green/Red Light", color = TvTextPrimary) },
                                onClick = {
                                    templateMenuExpanded = false
                                    draft = ChartSettings.classicLight()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("TradingView Dark", color = TvTextPrimary) },
                                onClick = {
                                    templateMenuExpanded = false
                                    draft = ChartSettings.tradingViewDark()
                                },
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("settings_cancel_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.watchlist_cancel),
                                style = MaterialTheme.typography.labelLarge,
                                color = TvTextPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvTextPrimary)
                                .clickable { onApply(draft) }
                                .padding(horizontal = 22.dp, vertical = 10.dp)
                                .testTag("settings_ok_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_ok),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = TvBlack,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SymbolSettingsSection(
    draft: ChartSettings,
    onChange: (ChartSettings) -> Unit,
) {
    SectionHeading(stringResource(R.string.settings_section_candles))

    SettingsCheckRow(
        label = stringResource(R.string.settings_color_by_prev),
        checked = draft.colorBarsByPrevClose,
        onCheckedChange = { onChange(draft.copy(colorBarsByPrevClose = it)) },
    )

    SettingsDualColorCheckRow(
        label = stringResource(R.string.settings_body),
        checked = draft.showBody,
        colorUpHex = draft.upBodyHex,
        colorDownHex = draft.downBodyHex,
        onCheckedChange = { onChange(draft.copy(showBody = it)) },
        onUpColorSelected = { onChange(draft.copy(upBodyHex = it, colorPreset = CandleColorPreset.CUSTOM)) },
        onDownColorSelected = { onChange(draft.copy(downBodyHex = it, colorPreset = CandleColorPreset.CUSTOM)) },
    )

    SettingsDualColorCheckRow(
        label = stringResource(R.string.settings_borders),
        checked = draft.showBorders,
        colorUpHex = draft.borderUpHex,
        colorDownHex = draft.borderDownHex,
        onCheckedChange = { onChange(draft.copy(showBorders = it)) },
        onUpColorSelected = { onChange(draft.copy(borderUpHex = it, colorPreset = CandleColorPreset.CUSTOM)) },
        onDownColorSelected = { onChange(draft.copy(borderDownHex = it, colorPreset = CandleColorPreset.CUSTOM)) },
    )

    SettingsDualColorCheckRow(
        label = stringResource(R.string.settings_wick),
        checked = draft.showWicks,
        colorUpHex = draft.wickUpHex,
        colorDownHex = draft.wickDownHex,
        onCheckedChange = { onChange(draft.copy(showWicks = it)) },
        onUpColorSelected = { onChange(draft.copy(wickUpHex = it, colorPreset = CandleColorPreset.CUSTOM)) },
        onDownColorSelected = { onChange(draft.copy(wickDownHex = it, colorPreset = CandleColorPreset.CUSTOM)) },
    )

    SettingsCheckRow(
        label = stringResource(R.string.settings_last_price_line),
        checked = draft.showLastPriceLine,
        onCheckedChange = { onChange(draft.copy(showLastPriceLine = it)) },
    )

    Spacer(modifier = Modifier.height(4.dp))
    SectionHeading(stringResource(R.string.settings_section_data_mod))

    val precisionOptions = listOf(null to "Default", 0 to "1", 1 to "1/10", 2 to "1/100", 3 to "1/1000", 5 to "1/100000")
    val currentPrecLabel = precisionOptions.firstOrNull { it.first == draft.precisionOverride }?.second ?: "Default"
    SettingsDropdownRow(
        label = stringResource(R.string.settings_precision),
        selectedLabel = currentPrecLabel,
        options = precisionOptions.map { it.second },
        onSelectedIndex = { idx -> onChange(draft.copy(precisionOverride = precisionOptions[idx].first)) },
    )

    val tzList = ChartTimezone.entries
    SettingsDropdownRow(
        label = stringResource(R.string.settings_timezone),
        selectedLabel = draft.timezone.label,
        options = tzList.map { it.label },
        onSelectedIndex = { idx -> onChange(draft.copy(timezone = tzList[idx])) },
    )
}

@Composable
private fun StatusLineSettingsSection(
    draft: ChartSettings,
    onChange: (ChartSettings) -> Unit,
) {
    SectionHeading(stringResource(R.string.settings_section_status))

    SettingsCheckRow(
        label = stringResource(R.string.settings_symbol_title),
        checked = draft.showSymbolTitle,
        onCheckedChange = { onChange(draft.copy(showSymbolTitle = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_market_status),
        checked = draft.showMarketStatus,
        onCheckedChange = { onChange(draft.copy(showMarketStatus = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_ohlc_values),
        checked = draft.showOhlcValues,
        onCheckedChange = { onChange(draft.copy(showOhlcValues = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_bar_change),
        checked = draft.showBarChangeValues,
        onCheckedChange = { onChange(draft.copy(showBarChangeValues = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_floating_tooltip),
        checked = draft.showFloatingTooltip,
        onCheckedChange = { onChange(draft.copy(showFloatingTooltip = it)) },
    )
}

@Composable
private fun ScalesSettingsSection(
    draft: ChartSettings,
    onChange: (ChartSettings) -> Unit,
) {
    SectionHeading(stringResource(R.string.settings_section_scales))

    SettingsCheckRow(
        label = stringResource(R.string.settings_last_price_label),
        checked = draft.showLastPriceLabel,
        onCheckedChange = { onChange(draft.copy(showLastPriceLabel = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_countdown),
        checked = draft.showBarCountdown,
        onCheckedChange = { onChange(draft.copy(showBarCountdown = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_high_low_labels),
        checked = draft.showHighLowLabels,
        onCheckedChange = { onChange(draft.copy(showHighLowLabels = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_invert_scale),
        checked = draft.invertScale,
        onCheckedChange = { onChange(draft.copy(invertScale = it)) },
    )

    val modes = ChartScaleMode.entries
    SettingsDropdownRow(
        label = stringResource(R.string.settings_scale_mode),
        selectedLabel = draft.scaleMode.label,
        options = modes.map { it.label },
        onSelectedIndex = { idx -> onChange(draft.copy(scaleMode = modes[idx])) },
    )

    val magnets = CrosshairMagnetMode.entries
    SettingsDropdownRow(
        label = stringResource(R.string.settings_crosshair_magnet),
        selectedLabel = draft.crosshairMagnet.label,
        options = magnets.map { it.label },
        onSelectedIndex = { idx -> onChange(draft.copy(crosshairMagnet = magnets[idx])) },
    )
}

@Composable
private fun CanvasSettingsSection(
    draft: ChartSettings,
    onChange: (ChartSettings) -> Unit,
) {
    SectionHeading(stringResource(R.string.settings_section_appearance))

    val bgOptions = listOf(
        Triple("White (Light)", "#FFFFFF", true),
        Triple("Soft Light", "#F8F9FD", true),
        Triple("TradingView Dark", "#131722", false),
        Triple("Pure Black", "#000000", false),
    )
    val currentBg = bgOptions.firstOrNull { it.second.equals(draft.canvasBgHex, ignoreCase = true) }?.first
        ?: if (draft.isLightCanvas) "White (Light)" else "Pure Black"

    SettingsDropdownRow(
        label = stringResource(R.string.settings_background),
        selectedLabel = currentBg,
        options = bgOptions.map { it.first },
        onSelectedIndex = { idx ->
            val (_, hex, light) = bgOptions[idx]
            onChange(
                draft.copy(
                    isLightCanvas = light,
                    canvasBgHex = hex,
                    gridColorHex = if (light) "#F0F3FA" else "#1E222D",
                )
            )
        },
    )

    SettingsCheckRow(
        label = stringResource(R.string.settings_vertical_grid),
        checked = draft.showVerticalGrid,
        onCheckedChange = { onChange(draft.copy(showVerticalGrid = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_horizontal_grid),
        checked = draft.showHorizontalGrid,
        onCheckedChange = { onChange(draft.copy(showHorizontalGrid = it)) },
    )
    SettingsCheckRow(
        label = stringResource(R.string.settings_crosshair),
        checked = draft.showCrosshair,
        onCheckedChange = { onChange(draft.copy(showCrosshair = it)) },
    )

    val styles = ChartLineStyle.entries
    SettingsDropdownRow(
        label = stringResource(R.string.settings_crosshair_style),
        selectedLabel = draft.crosshairStyle.label,
        options = styles.map { it.label },
        onSelectedIndex = { idx -> onChange(draft.copy(crosshairStyle = styles[idx])) },
    )

    val watermarks = WatermarkMode.entries
    SettingsDropdownRow(
        label = stringResource(R.string.settings_watermark),
        selectedLabel = draft.watermarkMode.label,
        options = watermarks.map { it.label },
        onSelectedIndex = { idx -> onChange(draft.copy(watermarkMode = watermarks[idx])) },
    )

    Spacer(modifier = Modifier.height(4.dp))
    SectionHeading(stringResource(R.string.settings_section_canvas_scales))

    val fontSizes = listOf(10, 11, 12, 13, 14)
    SettingsDropdownRow(
        label = stringResource(R.string.settings_scale_text_size),
        selectedLabel = "${draft.scaleFontSize}px",
        options = fontSizes.map { "${it}px" },
        onSelectedIndex = { idx -> onChange(draft.copy(scaleFontSize = fontSizes[idx])) },
    )
}

@Composable
private fun TradingSettingsSection(
    draft: ChartSettings,
    wsConnectionState: WsConnectionState,
    onChange: (ChartSettings) -> Unit,
    onOpenApiKeySettings: () -> Unit,
) {
    SectionHeading(stringResource(R.string.settings_section_trading))

    SettingsCheckRow(
        label = stringResource(R.string.settings_smooth_candles),
        checked = draft.smoothContinuousCandles,
        onCheckedChange = { onChange(draft.copy(smoothContinuousCandles = it)) },
    )

    SettingsCheckRow(
        label = stringResource(R.string.settings_bid_ask_lines),
        checked = draft.showBidAskLines,
        onCheckedChange = { onChange(draft.copy(showBidAskLines = it)) },
    )

    Spacer(modifier = Modifier.height(6.dp))

    val statusText = when (wsConnectionState) {
        WsConnectionState.AUTHENTICATED -> stringResource(R.string.api_key_connected)
        WsConnectionState.CONNECTING -> stringResource(R.string.api_key_connecting)
        WsConnectionState.ERROR -> "Auth Error — Check LSE API Key"
        WsConnectionState.DISCONNECTED -> stringResource(R.string.api_key_disconnected)
    }
    val statusColor = when (wsConnectionState) {
        WsConnectionState.AUTHENTICATED -> TvBullGreen
        WsConnectionState.CONNECTING -> TvAccentBlue
        WsConnectionState.ERROR -> TvBearRed
        WsConnectionState.DISCONNECTED -> TvTextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TvSurfaceElevated)
            .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "London Strategic Edge (LSE Data 3.0)",
            style = MaterialTheme.typography.labelLarge,
            color = TvTextPrimary,
        )
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(TvPillSurface)
                .clickable(onClick = onOpenApiKeySettings)
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .testTag("settings_change_api_key_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = null,
                tint = TvTextPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.api_key_change),
                style = MaterialTheme.typography.labelMedium,
                color = TvTextPrimary,
            )
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = TvTextSecondary,
        letterSpacing = 0.8.sp,
    )
}

@Composable
private fun SettingsNavTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) TvPillSurface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) TvTextPrimary else TvTextSecondary,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) TvTextPrimary else TvTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsDualColorCheckRow(
    label: String,
    checked: Boolean,
    colorUpHex: String,
    colorDownHex: String,
    onCheckedChange: (Boolean) -> Unit,
    onUpColorSelected: (String) -> Unit,
    onDownColorSelected: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = TvTextPrimary,
                checkmarkColor = TvBlack,
                uncheckedColor = TvTextSecondary,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TvTextPrimary,
            modifier = Modifier.weight(1f),
        )
        ColorSwatchPicker(hex = colorUpHex, onSelectHex = onUpColorSelected)
        Spacer(modifier = Modifier.width(6.dp))
        ColorSwatchPicker(hex = colorDownHex, onSelectHex = onDownColorSelected)
    }
}

@Composable
private fun ColorSwatchPicker(
    hex: String,
    onSelectHex: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val colorInt = remember(hex) {
        try {
            AndroidColor.parseColor(hex)
        } catch (_: Throwable) {
            AndroidColor.WHITE
        }
    }

    Box {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(6.dp))
                .clickable { expanded = true }
                .padding(3.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(colorInt)),
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = TvSurfaceElevated,
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SwatchPalette.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { swatchHex ->
                            val swatchCol = Color(AndroidColor.parseColor(swatchHex))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(swatchCol)
                                    .border(
                                        width = if (swatchHex.equals(hex, true)) 2.dp else 1.dp,
                                        color = if (swatchHex.equals(hex, true)) TvAccentBlue else TvBorderSubtle,
                                        shape = RoundedCornerShape(5.dp),
                                    )
                                    .clickable {
                                        expanded = false
                                        onSelectHex(swatchHex)
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDropdownRow(
    label: String,
    selectedLabel: String,
    options: List<String>,
    onSelectedIndex: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TvTextPrimary,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box {
            Row(
                modifier = Modifier
                    .widthIn(min = 128.dp, max = 165.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = TvTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TvTextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = TvSurfaceElevated,
            ) {
                options.forEachIndexed { idx, option ->
                    DropdownMenuItem(
                        text = { Text(option, color = TvTextPrimary) },
                        onClick = {
                            expanded = false
                            onSelectedIndex(idx)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = TvTextPrimary,
                checkmarkColor = TvBlack,
                uncheckedColor = TvTextSecondary,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TvTextPrimary,
        )
    }
}
