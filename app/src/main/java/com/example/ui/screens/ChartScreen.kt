package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccessAlarm
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AreaChart
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import com.example.data.ChartDrawing
import com.example.data.ChartIndicators
import com.example.data.ChartStyleType
import com.example.data.ChartTimeframe
import com.example.data.ChartViewportProjection
import com.example.data.DrawingTool
import com.example.data.MagnetMode
import com.example.data.MarketSymbol
import com.example.data.PriceFormatter
import com.example.data.TimeframeUnit
import com.example.data.WatermarkMode
import com.example.data.WsConnectionState
import com.example.ui.MarketUiState
import com.example.ui.components.BrandMarkLogo
import com.example.ui.components.DrawingCanvasOverlay
import com.example.ui.components.FloatingDrawingToolbar
import com.example.ui.components.FloatingOhlcTooltip
import com.example.ui.components.MainLightweightChart
import com.example.ui.components.SelectedDrawingActionBar
import com.example.ui.components.SymbolBadge
import com.example.ui.components.TradingViewWheelPicker
import com.example.ui.components.findDrawingAtPoint
import com.example.ui.theme.ChartLightCanvas
import com.example.ui.theme.ChartLightPillBg
import com.example.ui.theme.ChartLightPillBorder
import com.example.ui.theme.ChartLightTextPrimary
import com.example.ui.theme.ChartLightTextSecondary
import com.example.ui.theme.ChartLiveDot
import com.example.ui.theme.ChartLiveDotBg
import com.example.ui.theme.PriceTextStyle
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvBullGreen
import com.example.ui.theme.TvDivider
import com.example.ui.theme.TvPillSurface
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextMuted
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(
    state: MarketUiState,
    onSelectSymbol: (String) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onAddCustomTimeframe: (Int, TimeframeUnit) -> Unit,
    onRemoveCustomTimeframe: (ChartTimeframe) -> Unit,
    onLoadOlderHistory: () -> Unit,
    onSelectChartStyle: (ChartStyleType) -> Unit,
    onUpdateIndicators: ((ChartIndicators) -> ChartIndicators) -> Unit,
    onCrosshairTimeChanged: (Long?) -> Unit,
    onCrosshairScrub: (Long?, Float?, Float?) -> Unit,
    onDismissTooltip: () -> Unit,
    onSelectDrawingTool: (DrawingTool) -> Unit,
    onCycleMagnetMode: () -> Unit,
    onToggleAngleLock: () -> Unit,
    onSelectDrawingColor: (Long) -> Unit,
    onCycleDrawingStrokeWidth: () -> Unit,
    onToggleDrawingToolbar: () -> Unit,
    onToggleDrawingsVisible: () -> Unit,
    onAddDrawing: (ChartDrawing) -> Unit,
    onSelectDrawing: (String?) -> Unit,
    onUpdateDrawingLive: (ChartDrawing) -> Unit,
    onCommitDrawingEdit: (ChartDrawing) -> Unit,
    onOpenDrawingSettings: (String, Int) -> Unit,
    onUpdateSelectedDrawingColor: (Long) -> Unit,
    onCycleSelectedDrawingWidth: () -> Unit,
    onCycleSelectedDrawingLineStyle: () -> Unit,
    onToggleLockSelectedDrawing: () -> Unit,
    onDeleteSelectedDrawing: () -> Unit,
    onUndoDrawing: () -> Unit,
    onRedoDrawing: () -> Unit,
    onClearAllDrawings: () -> Unit,
    onOpenAlerts: () -> Unit,
    onDismissAlertBanner: () -> Unit,
    onFitChart: () -> Unit,
    onRefreshChart: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val symbol = state.selectedSymbol
    val settings = state.chartSettings
    val isLight = settings.isLightCanvas
    val canvasBg = remember(settings.canvasBgHex, isLight) {
        try {
            Color(AndroidColor.parseColor(settings.canvasBgHex))
        } catch (_: Throwable) {
            if (isLight) ChartLightCanvas else TvBlack
        }
    }
    val primaryOverlayText = if (isLight) ChartLightTextPrimary else TvTextPrimary
    val secondaryOverlayText = if (isLight) ChartLightTextSecondary else TvTextSecondary
    val decimals = state.effectiveDecimals
    val density = LocalDensity.current
    val hitSlopPx = with(density) { 24.dp.toPx() }

    var viewportProjection by remember { mutableStateOf(ChartViewportProjection()) }
    LaunchedEffect(symbol.id) {
        viewportProjection = ChartViewportProjection()
    }

    var showSymbolSheet by remember { mutableStateOf(false) }
    var showTimeframeSheet by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showIndicatorsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TvBlack)
            .statusBarsPadding(),
    ) {
        // Triggered Alert Notification Banner
        state.triggeredAlertBanner?.let { fired ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFE65100))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Alert Triggered: ${fired.ticker} ${if (fired.triggerAbove) "≥" else "≤"} ${PriceFormatter.formatPrice(fired.targetPrice, decimals)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TvTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismissAlertBanner,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = TvTextPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Main Interactive Lightweight Charts Canvas + Drawing Overlay + Floating Tooltip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(canvasBg),
        ) {
            // Optional Canvas Watermark
            if (settings.watermarkMode != WatermarkMode.HIDDEN) {
                val wmText = if (settings.watermarkMode == WatermarkMode.SYMBOL_INTERVAL) {
                    "${symbol.displayTicker}  ${state.activeTimeframe.label}"
                } else {
                    symbol.displayTicker
                }
                Text(
                    text = wmText,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryOverlayText.copy(alpha = 0.06f),
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // Native TradingView Lightweight Charts View
            MainLightweightChart(
                candles = state.chartCandles,
                seriesUpdateEvent = state.seriesUpdateEvent,
                latestRealtimeBar = state.latestRealtimeBar,
                isSecondsTimeframe = state.activeTimeframe.isSecondsBased,
                settings = settings,
                indicators = state.chartIndicators,
                alerts = state.activeSymbolAlerts,
                bidPrice = symbol.bid,
                askPrice = symbol.ask,
                decimals = decimals,
                fitTrigger = state.chartFitTrigger,
                onNearLeftEdge = onLoadOlderHistory,
                onCrosshairTimeChanged = onCrosshairTimeChanged,
                onViewportProjectionChanged = { viewportProjection = it },
                onChartTapPx = { xPx, yPx ->
                    if (state.activeDrawingTool == DrawingTool.CURSOR && state.areDrawingsVisible) {
                        val hitId = findDrawingAtPoint(
                            xPx = xPx,
                            yPx = yPx,
                            drawings = state.activeDrawings,
                            projection = viewportProjection,
                            candles = state.chartCandles,
                            barDurationSec = state.activeTimeframe.barDurationSeconds,
                            hitSlopPx = hitSlopPx,
                        )
                        onSelectDrawing(hitId)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("main_lightweight_chart"),
            )

            // Chart-Anchored Drawing & Crosshair Overlay (sticks 1:1 with candles during pan/zoom!)
            DrawingCanvasOverlay(
                drawings = state.activeDrawings,
                selectedDrawingId = state.selectedDrawingId,
                activeTool = state.activeDrawingTool,
                magnetMode = state.magnetMode,
                isAngleLockEnabled = state.isTrendlineAngleLocked,
                toolDefaults = state.drawingDefaultsByTool,
                activeColorHex = state.activeDrawingColor,
                activeStrokeWidth = state.activeDrawingStrokeWidth,
                areDrawingsVisible = state.areDrawingsVisible,
                isLightCanvas = isLight,
                candles = state.chartCandles,
                barDurationSec = state.activeTimeframe.barDurationSeconds,
                projection = viewportProjection,
                hoveredCandle = state.hoveredCandle,
                decimals = decimals,
                timezone = settings.timezone,
                onAddDrawing = onAddDrawing,
                onUpdateDrawingLive = onUpdateDrawingLive,
                onCommitDrawingEdit = onCommitDrawingEdit,
                onCrosshairScrub = onCrosshairScrub,
                modifier = Modifier.fillMaxSize(),
            )

            // Top-left TradingView Status Line Header
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 8.dp, end = 90.dp),
            ) {
                if (settings.showSymbolTitle) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${symbol.name} · ${state.activeTimeframe.shortHeader} · ${symbol.exchange}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = primaryOverlayText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (settings.showMarketStatus) {
                            val liveColor = when (state.wsConnectionState) {
                                WsConnectionState.AUTHENTICATED -> ChartLiveDot
                                WsConnectionState.CONNECTING -> TvAccentBlue
                                WsConnectionState.ERROR -> TvBearRed
                                WsConnectionState.DISCONNECTED -> TvTextSecondary
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isLight) ChartLiveDotBg else liveColor.copy(alpha = 0.22f))
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(liveColor),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // OHLC + Change + Countdown Status Row
                val latestBar = state.chartCandles.lastOrNull()
                val priceStr = PriceFormatter.formatPrice(symbol.lastPrice ?: latestBar?.close?.toDouble(), decimals)
                val diffStr = PriceFormatter.formatSignedChange(symbol.change, decimals)
                val pctStr = PriceFormatter.formatSignedPercent(symbol.changePercent)
                val changeCol = if (symbol.isPositive) TvBullGreen else TvBearRed

                if (settings.showBarChangeValues) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = priceStr,
                            style = PriceTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = primaryOverlayText,
                        )
                        if (pctStr.isNotEmpty()) {
                            Text(
                                text = "$diffStr ($pctStr)",
                                style = PriceTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                color = changeCol,
                            )
                        }
                        if (settings.showBarCountdown && state.activeTimeframe.barDurationSeconds < 86400) {
                            Text(
                                text = "· ${state.barCountdownText}",
                                style = PriceTextStyle.copy(fontSize = 11.sp),
                                color = secondaryOverlayText,
                            )
                        }
                    }
                }

                if (settings.showOhlcValues && latestBar != null) {
                    val ohlcBar = state.hoveredCandle
                    val o = ohlcBar?.open ?: latestBar.open
                    val h = ohlcBar?.high ?: latestBar.high
                    val l = ohlcBar?.low ?: latestBar.low
                    val c = ohlcBar?.close ?: latestBar.close
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Text("O ${PriceFormatter.formatPrice(o.toDouble(), decimals)}", style = PriceTextStyle.copy(fontSize = 10.sp), color = secondaryOverlayText)
                        Text("H ${PriceFormatter.formatPrice(h.toDouble(), decimals)}", style = PriceTextStyle.copy(fontSize = 10.sp), color = secondaryOverlayText)
                        Text("L ${PriceFormatter.formatPrice(l.toDouble(), decimals)}", style = PriceTextStyle.copy(fontSize = 10.sp), color = secondaryOverlayText)
                        Text("C ${PriceFormatter.formatPrice(c.toDouble(), decimals)}", style = PriceTextStyle.copy(fontSize = 10.sp), color = primaryOverlayText)
                    }
                }

                // Active Indicators badges
                val indBadges = buildList {
                    if (state.chartIndicators.showEma20) add("EMA 20" to Color(0xFF2962FF))
                    if (state.chartIndicators.showEma50) add("EMA 50" to Color(0xFFFF9800))
                    if (state.chartIndicators.showSma200) add("SMA 200" to Color(0xFF9C27B0))
                    if (state.chartIndicators.showVolume) add("Vol" to TvBullGreen)
                }
                if (indBadges.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 3.dp),
                    ) {
                        indBadges.forEach { (label, col) ->
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = col,
                            )
                        }
                    }
                }
            }

            // Floating Crosshair OHLCV Tooltip (shows on Lightweight Charts long-press OR Crosshair inspect mode)
            val hovered = state.hoveredCandle
            if (settings.showFloatingTooltip && hovered != null) {
                FloatingOhlcTooltip(
                    info = hovered,
                    ticker = symbol.displayTicker,
                    timeframeLabel = state.activeTimeframe.label,
                    decimals = decimals,
                    timezone = settings.timezone,
                    isLightCanvas = isLight,
                    showVolume = state.chartIndicators.showVolume,
                    onDismiss = onDismissTooltip,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 36.dp, end = 64.dp),
                )
            }

            // Active drawing/crosshair mode hint pill
            if (state.activeDrawingTool != DrawingTool.CURSOR) {
                val magnetSuffix = when (state.magnetMode) {
                    MagnetMode.OFF -> ""
                    MagnetMode.WEAK -> " · Weak Magnet"
                    MagnetMode.STRONG -> " · Strong Magnet"
                }
                val angleSuffix = if (state.isTrendlineAngleLocked &&
                    (state.activeDrawingTool == DrawingTool.TREND_LINE || state.activeDrawingTool == DrawingTool.RAY)
                ) {
                    " · 45°/90° Lock"
                } else {
                    ""
                }
                val modeHint = if (state.activeDrawingTool == DrawingTool.CROSSHAIR) {
                    "Crosshair: Touch or drag to inspect OHLCV"
                } else {
                    "Draw: ${state.activeDrawingTool.name.replace('_', ' ')}$magnetSuffix$angleSuffix"
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(TvAccentBlue)
                        .clickable { onSelectDrawingTool(DrawingTool.CURSOR) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = modeHint,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTextPrimary,
                    )
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = TvTextPrimary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            } else {
                // Selected Drawing Floating Action Bar (matches TradingView screenshot!)
                state.selectedDrawing?.let { selDrawing ->
                    SelectedDrawingActionBar(
                        drawing = selDrawing,
                        isAngleLockEnabled = state.isTrendlineAngleLocked,
                        onChangeColor = onUpdateSelectedDrawingColor,
                        onCycleStrokeWidth = onCycleSelectedDrawingWidth,
                        onCycleLineStyle = onCycleSelectedDrawingLineStyle,
                        onOpenTextTab = { onOpenDrawingSettings(selDrawing.id, 1) },
                        onOpenSettings = { onOpenDrawingSettings(selDrawing.id, 0) },
                        onOpenAlerts = onOpenAlerts,
                        onToggleLock = onToggleLockSelectedDrawing,
                        onToggleAngleLock = onToggleAngleLock,
                        onDelete = onDeleteSelectedDrawing,
                        onDeselect = { onSelectDrawing(null) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 54.dp, start = 12.dp, end = 12.dp),
                    )
                }
            }

            // Subtle non-intrusive pill while loading older historical bars on left-scroll
            if (state.isLoadingOlderHistory) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(TvBlack.copy(alpha = 0.78f))
                        .border(0.75.dp, TvBorderSubtle, RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("chart_loading_older_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CircularProgressIndicator(
                        color = TvAccentBlue,
                        strokeWidth = 1.6.dp,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = stringResource(R.string.chart_loading_older_history),
                        style = MaterialTheme.typography.labelSmall,
                        color = TvTextPrimary,
                    )
                }
            }

            // Non-blocking Historical Data Banner (shows when live tick arrived but REST history failed or is loading!)
            if (state.chartCandles.isNotEmpty() && !state.hasHistoricalData) {
                if (state.chartError != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TvBlack.copy(alpha = 0.88f))
                            .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = state.chartError,
                            style = MaterialTheme.typography.labelSmall,
                            color = TvTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(TvTextPrimary)
                                .clickable(onClick = onRefreshChart)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("chart_history_retry_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.chart_history_retry),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TvBlack,
                            )
                        }
                    }
                } else if (state.isChartLoading) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(TvBlack.copy(alpha = 0.78f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            color = TvTextPrimary,
                            strokeWidth = 1.75.dp,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Loading historical bars…",
                            style = MaterialTheme.typography.labelSmall,
                            color = TvTextPrimary,
                        )
                    }
                }
            }

            // Top-right Currency Pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isLight) ChartLightPillBg else TvSurfaceElevated)
                    .border(
                        width = 0.75.dp,
                        color = if (isLight) ChartLightPillBorder else TvBorderSubtle,
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = symbol.currency,
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryOverlayText,
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = secondaryOverlayText,
                    modifier = Modifier.size(13.dp),
                )
            }

            // Draggable Floating Drawing Toolbar (with Magnet Tool, 45°/90° Angle Lock & TradingView dock!)
            if (state.isDrawingToolbarVisible) {
                FloatingDrawingToolbar(
                    activeTool = state.activeDrawingTool,
                    magnetMode = state.magnetMode,
                    isAngleLockEnabled = state.isTrendlineAngleLocked,
                    activeColorHex = state.activeDrawingColor,
                    activeStrokeWidth = state.activeDrawingStrokeWidth,
                    areDrawingsVisible = state.areDrawingsVisible,
                    hasDrawings = state.activeSymbolDrawings.isNotEmpty(),
                    onSelectTool = onSelectDrawingTool,
                    onCycleMagnetMode = onCycleMagnetMode,
                    onToggleAngleLock = onToggleAngleLock,
                    onSelectColor = onSelectDrawingColor,
                    onCycleStrokeWidth = onCycleDrawingStrokeWidth,
                    onToggleVisibility = onToggleDrawingsVisible,
                    onClearAll = onClearAllDrawings,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 36.dp),
                )
            }

            // Bottom-left Brand Logo
            BrandMarkLogo(
                tint = primaryOverlayText.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 32.dp),
            )

            // Loading / Error Overlays
            if (state.isChartLoading && state.chartCandles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvBlack.copy(alpha = 0.82f))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = TvTextPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.chart_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvTextPrimary,
                        )
                    }
                }
            } else if (state.chartError != null && state.chartCandles.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvBlack.copy(alpha = 0.90f))
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.chart_error_prefix),
                        style = MaterialTheme.typography.titleSmall,
                        color = TvTextPrimary,
                    )
                    Text(
                        text = state.chartError,
                        style = MaterialTheme.typography.bodySmall,
                        color = TvTextSecondary,
                    )
                    Button(
                        onClick = onRefreshChart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TvTextPrimary,
                            contentColor = TvBlack,
                        ),
                        modifier = Modifier.testTag("chart_retry_button"),
                    ) {
                        Text(text = stringResource(R.string.chart_retry))
                    }
                }
            }
        }

        // Complete TradingView Pitch-Black Bottom Chart Control Bar with Scrollable Wheels
        ChartBottomControlBar(
            symbols = state.activeWatchlist.symbols,
            selectedSymbol = symbol,
            allTimeframes = state.allAvailableTimeframes,
            activeTimeframe = state.activeTimeframe,
            activeStyle = settings.styleType,
            isCrosshairActive = state.activeDrawingTool == DrawingTool.CROSSHAIR,
            isDrawingToolbarVisible = state.isDrawingToolbarVisible,
            hasActiveAlerts = state.activeSymbolAlerts.isNotEmpty(),
            canUndo = state.canUndoDrawing,
            canRedo = state.canRedoDrawing,
            isFullscreen = state.isFullscreen,
            isLoading = state.isChartLoading,
            onCommitWheelSymbol = onSelectSymbol,
            onCommitWheelTimeframe = onSelectTimeframe,
            onOpenSymbolPicker = { showSymbolSheet = true },
            onOpenTimeframePicker = { showTimeframeSheet = true },
            onToggleCrosshair = {
                val next = if (state.activeDrawingTool == DrawingTool.CROSSHAIR) DrawingTool.CURSOR else DrawingTool.CROSSHAIR
                onSelectDrawingTool(next)
            },
            onToggleDrawingToolbar = onToggleDrawingToolbar,
            onOpenIndicators = { showIndicatorsSheet = true },
            onOpenAlerts = onOpenAlerts,
            onOpenStylePicker = { showStyleSheet = true },
            onUndo = onUndoDrawing,
            onRedo = onRedoDrawing,
            onFitChart = onFitChart,
            onRefreshChart = onRefreshChart,
            onOpenSettings = onOpenSettings,
            onToggleFullscreen = onToggleFullscreen,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (state.isFullscreen) Modifier.navigationBarsPadding() else Modifier),
        )
    }

    // Quick Symbol Picker Sheet
    if (showSymbolSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSymbolSheet = false },
            containerColor = TvSurfaceElevated,
        ) {
            Text(
                text = stringResource(R.string.chart_symbol_picker_title),
                style = MaterialTheme.typography.titleMedium,
                color = TvTextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                items(state.activeWatchlist.symbols, key = { it.id }) { item ->
                    val isSelected = item.id == symbol.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) TvPillSurface else Color.Transparent)
                            .clickable {
                                showSymbolSheet = false
                                onSelectSymbol(item.id)
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .testTag("symbol_picker_${item.displayTicker}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SymbolBadge(ticker = item.displayTicker, badgeStyle = item.badgeStyle, size = 32.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.displayTicker, style = MaterialTheme.typography.titleSmall, color = TvTextPrimary)
                            Text(
                                item.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = TvTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = PriceFormatter.formatPrice(item.lastPrice, item.decimals),
                            style = PriceTextStyle.copy(fontSize = 14.sp),
                            color = TvTextPrimary,
                        )
                    }
                    HorizontalDivider(color = TvDivider)
                }
            }
        }
    }

    // Timeframe Picker Sheet (Seconds, Minutes, Hours, Days & Custom Interval Creator)
    if (showTimeframeSheet) {
        var customValueText by remember { mutableStateOf("") }
        var customUnit by remember { mutableStateOf(TimeframeUnit.SECONDS) }

        ModalBottomSheet(
            onDismissRequest = { showTimeframeSheet = false },
            containerColor = TvSurfaceElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.chart_timeframe_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TvTextPrimary,
                )

                val allTfs = state.allAvailableTimeframes
                val groupedSections = listOf(
                    stringResource(R.string.timeframe_section_seconds) to allTfs.filter { it.unit == TimeframeUnit.SECONDS },
                    stringResource(R.string.timeframe_section_minutes) to allTfs.filter { it.unit == TimeframeUnit.MINUTES },
                    stringResource(R.string.timeframe_section_hours) to allTfs.filter { it.unit == TimeframeUnit.HOURS },
                    stringResource(R.string.timeframe_section_days_higher) to allTfs.filter {
                        it.unit == TimeframeUnit.DAYS || it.unit == TimeframeUnit.WEEKS || it.unit == TimeframeUnit.MONTHS
                    },
                )

                groupedSections.forEach { (header, items) ->
                    if (items.isNotEmpty()) {
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp,
                            color = TvTextSecondary,
                        )
                        items.chunked(4).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { tf ->
                                    val selected = tf.id == state.activeTimeframe.id
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) TvTextPrimary else TvPillSurface)
                                            .border(
                                                width = if (tf.isCustom && !selected) 1.dp else 0.dp,
                                                color = if (tf.isCustom && !selected) TvAccentBlue.copy(alpha = 0.55f) else Color.Transparent,
                                                shape = RoundedCornerShape(10.dp),
                                            )
                                            .clickable {
                                                showTimeframeSheet = false
                                                onSelectTimeframe(tf)
                                            }
                                            .padding(vertical = 10.dp, horizontal = 6.dp)
                                            .testTag("timeframe_option_${tf.label}"),
                                    ) {
                                        Text(
                                            text = tf.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) TvBlack else TvTextPrimary,
                                            modifier = Modifier.align(Alignment.Center),
                                        )
                                        if (tf.isCustom) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(if (selected) TvBlack.copy(alpha = 0.16f) else Color(0xFF2B3140))
                                                    .clickable { onRemoveCustomTimeframe(tf) }
                                                    .testTag("remove_custom_tf_${tf.label}"),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = stringResource(R.string.timeframe_remove_custom_cd),
                                                    tint = if (selected) TvBlack else TvTextSecondary,
                                                    modifier = Modifier.size(10.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                repeat(4 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = TvDivider, modifier = Modifier.padding(vertical = 4.dp))

                // Custom Interval Creator (e.g. 2s, 10s, 2m, 7m, 2h, 3D)
                Text(
                    text = stringResource(R.string.timeframe_add_custom_title),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    color = TvTextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customValueText,
                        onValueChange = { raw ->
                            customValueText = raw.filter { it.isDigit() }.take(3)
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.timeframe_custom_value_hint),
                                color = TvTextSecondary,
                                fontSize = 13.sp,
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TvAccentBlue,
                            unfocusedBorderColor = TvBorderSubtle,
                            focusedTextColor = TvTextPrimary,
                            unfocusedTextColor = TvTextPrimary,
                            cursorColor = TvTextPrimary,
                        ),
                        modifier = Modifier
                            .width(86.dp)
                            .testTag("custom_timeframe_input"),
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val selectableUnits = listOf(
                            TimeframeUnit.SECONDS,
                            TimeframeUnit.MINUTES,
                            TimeframeUnit.HOURS,
                            TimeframeUnit.DAYS,
                        )
                        selectableUnits.forEach { u ->
                            val isSel = customUnit == u
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) TvAccentBlue.copy(alpha = 0.25f) else TvPillSurface)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSel) TvAccentBlue else TvBorderSubtle,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable { customUnit = u }
                                    .testTag("custom_tf_unit_${u.suffix}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = u.suffix,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSel) TvAccentBlue else TvTextPrimary,
                                )
                            }
                        }
                    }

                    val parsedVal = customValueText.toIntOrNull()
                    val canAdd = parsedVal != null && parsedVal >= 1
                    Button(
                        onClick = {
                            if (parsedVal != null && parsedVal >= 1) {
                                onAddCustomTimeframe(parsedVal, customUnit)
                                customValueText = ""
                                showTimeframeSheet = false
                            }
                        },
                        enabled = canAdd,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TvTextPrimary,
                            contentColor = TvBlack,
                            disabledContainerColor = TvPillSurface,
                            disabledContentColor = TvTextMuted,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("custom_timeframe_add_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = stringResource(R.string.search_add),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // Chart Style Picker Sheet (Candles, Hollow, Bars, Line, Area)
    if (showStyleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showStyleSheet = false },
            containerColor = TvSurfaceElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.chart_style_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TvTextPrimary,
                )
                val styles = listOf(
                    Triple(ChartStyleType.CANDLES, R.string.chart_style_candles, Icons.Outlined.CandlestickChart),
                    Triple(ChartStyleType.HOLLOW, R.string.chart_style_hollow, Icons.Outlined.CandlestickChart),
                    Triple(ChartStyleType.BARS, R.string.chart_style_bars, Icons.Outlined.BarChart),
                    Triple(ChartStyleType.LINE, R.string.chart_style_line, Icons.Outlined.ShowChart),
                    Triple(ChartStyleType.AREA, R.string.chart_style_area, Icons.Outlined.AreaChart),
                )
                styles.forEach { (styleType, labelRes, icon) ->
                    val selected = styleType == settings.styleType
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) TvPillSurface else Color.Transparent)
                            .clickable {
                                showStyleSheet = false
                                onSelectChartStyle(styleType)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("chart_style_${styleType.name}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) TvTextPrimary else TvTextSecondary,
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) TvTextPrimary else TvTextSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // Indicators Picker Sheet (Volume, EMA 20, EMA 50, SMA 200)
    if (showIndicatorsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showIndicatorsSheet = false },
            containerColor = TvSurfaceElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.chart_indicators_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TvTextPrimary,
                )
                IndicatorToggleRow(
                    title = "Volume Histogram",
                    accent = TvBullGreen,
                    checked = state.chartIndicators.showVolume,
                    onToggle = { onUpdateIndicators { it.copy(showVolume = !it.showVolume) } },
                )
                IndicatorToggleRow(
                    title = "EMA 20 (Exponential Moving Average)",
                    accent = Color(0xFF2962FF),
                    checked = state.chartIndicators.showEma20,
                    onToggle = { onUpdateIndicators { it.copy(showEma20 = !it.showEma20) } },
                )
                IndicatorToggleRow(
                    title = "EMA 50 (Exponential Moving Average)",
                    accent = Color(0xFFFF9800),
                    checked = state.chartIndicators.showEma50,
                    onToggle = { onUpdateIndicators { it.copy(showEma50 = !it.showEma50) } },
                )
                IndicatorToggleRow(
                    title = "SMA 200 (Simple Moving Average)",
                    accent = Color(0xFF9C27B0),
                    checked = state.chartIndicators.showSma200,
                    onToggle = { onUpdateIndicators { it.copy(showSma200 = !it.showSma200) } },
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun IndicatorToggleRow(
    title: String,
    accent: Color,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = accent,
                checkmarkColor = TvTextPrimary,
                uncheckedColor = TvTextSecondary,
            ),
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = TvTextPrimary,
        )
    }
}

@Composable
private fun ChartBottomControlBar(
    symbols: List<MarketSymbol>,
    selectedSymbol: MarketSymbol,
    allTimeframes: List<ChartTimeframe>,
    activeTimeframe: ChartTimeframe,
    activeStyle: ChartStyleType,
    isCrosshairActive: Boolean,
    isDrawingToolbarVisible: Boolean,
    hasActiveAlerts: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    isFullscreen: Boolean,
    isLoading: Boolean,
    onCommitWheelSymbol: (String) -> Unit,
    onCommitWheelTimeframe: (ChartTimeframe) -> Unit,
    onOpenSymbolPicker: () -> Unit,
    onOpenTimeframePicker: () -> Unit,
    onToggleCrosshair: () -> Unit,
    onToggleDrawingToolbar: () -> Unit,
    onOpenIndicators: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFitChart: () -> Unit,
    onRefreshChart: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeSymbols = symbols.ifEmpty { listOf(selectedSymbol) }
    val symbolLabels = remember(safeSymbols) { safeSymbols.map { it.displayTicker } }
    val symIdx = safeSymbols.indexOfFirst { it.id == selectedSymbol.id }.coerceAtLeast(0)

    val tfEntries = allTimeframes.ifEmpty { ChartTimeframe.defaultTimeframes }
    val tfLabels = remember(tfEntries) { tfEntries.map { it.label } }
    val tfIdx = tfEntries.indexOfFirst { it.id == activeTimeframe.id }.coerceAtLeast(0)

    Column(modifier = modifier.background(TvBlack)) {
        HorizontalDivider(color = TvDivider, thickness = 0.75.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Scrollable Watchlist Symbol Drum Wheel (switches automatically after 1s hold)
            TradingViewWheelPicker(
                labels = symbolLabels,
                selectedIndex = symIdx,
                onCommitIndex = { newIdx ->
                    safeSymbols.getOrNull(newIdx)?.let { onCommitWheelSymbol(it.id) }
                },
                onTapCenter = onOpenSymbolPicker,
                testTagName = "chart_symbol_switcher",
                minWidth = 68.dp,
                maxWidth = 88.dp,
                holdDurationMs = 1000L,
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Scrollable Timeframe Drum Wheel (switches automatically after 1s hold)
            TradingViewWheelPicker(
                labels = tfLabels,
                selectedIndex = tfIdx,
                onCommitIndex = { newIdx ->
                    tfEntries.getOrNull(newIdx)?.let { onCommitWheelTimeframe(it) }
                },
                onTapCenter = onOpenTimeframePicker,
                testTagName = "chart_timeframe_switcher",
                minWidth = 46.dp,
                maxWidth = 56.dp,
                holdDurationMs = 1000L,
            )

            Spacer(modifier = Modifier.width(4.dp))

            // Horizontally scrollable TradingView-style action icons (every icon works!)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(
                    onClick = onToggleCrosshair,
                    modifier = Modifier.testTag("chart_crosshair_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = stringResource(R.string.chart_crosshair_cd),
                        tint = if (isCrosshairActive) TvAccentBlue else TvTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onToggleDrawingToolbar,
                    modifier = Modifier.testTag("chart_drawings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.chart_drawings_cd),
                        tint = if (isDrawingToolbarVisible) TvAccentBlue else TvTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }

                IconButton(
                    onClick = onOpenIndicators,
                    modifier = Modifier.testTag("chart_indicators_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Insights,
                        contentDescription = stringResource(R.string.chart_indicators_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }

                IconButton(
                    onClick = onOpenAlerts,
                    modifier = Modifier.testTag("chart_alerts_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessAlarm,
                        contentDescription = stringResource(R.string.chart_alerts_cd),
                        tint = if (hasActiveAlerts) Color(0xFFFF9800) else TvTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }

                val styleIcon = when (activeStyle) {
                    ChartStyleType.CANDLES, ChartStyleType.HOLLOW -> Icons.Outlined.CandlestickChart
                    ChartStyleType.BARS -> Icons.Outlined.BarChart
                    ChartStyleType.LINE -> Icons.Outlined.ShowChart
                    ChartStyleType.AREA -> Icons.Outlined.AreaChart
                }
                IconButton(
                    onClick = onOpenStylePicker,
                    modifier = Modifier.testTag("chart_style_button"),
                ) {
                    Icon(
                        imageVector = styleIcon,
                        contentDescription = stringResource(R.string.chart_style_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }

                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.testTag("chart_undo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = stringResource(R.string.chart_undo_cd),
                        tint = if (canUndo) TvTextPrimary else TvTextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.testTag("chart_redo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Redo,
                        contentDescription = stringResource(R.string.chart_redo_cd),
                        tint = if (canRedo) TvTextPrimary else TvTextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onFitChart,
                    modifier = Modifier.testTag("chart_fit_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FitScreen,
                        contentDescription = stringResource(R.string.chart_fit_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onRefreshChart,
                    modifier = Modifier.testTag("chart_refresh_button"),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = TvTextPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.watchlist_refresh_cd),
                            tint = TvTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("chart_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.chart_settings_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(TvDivider),
                )

                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.testTag("chart_fullscreen_button"),
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = stringResource(R.string.chart_fullscreen_cd),
                        tint = TvTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}
