package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.CandlePoint
import com.example.data.CandleSanitizer
import com.example.data.ChartIndicators
import com.example.data.ChartLineStyle
import com.example.data.ChartScaleMode
import com.example.data.ChartSettings
import com.example.data.ChartStyleType
import com.example.data.ChartViewportProjection
import com.example.data.CrosshairMagnetMode
import com.example.data.PriceAlert
import com.example.data.SeriesUpdateEvent
import com.tradingview.lightweightcharts.api.chart.models.color.IntColor
import com.tradingview.lightweightcharts.api.chart.models.color.surface.SolidColor
import com.tradingview.lightweightcharts.api.chart.models.color.toIntColor
import com.tradingview.lightweightcharts.api.interfaces.SeriesApi
import com.tradingview.lightweightcharts.api.series.models.LogicalRange
import com.tradingview.lightweightcharts.api.series.common.PriceLine
import com.tradingview.lightweightcharts.api.options.models.AreaSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.BarSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.CandlestickSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.ChartOptions
import com.tradingview.lightweightcharts.api.options.models.CrosshairLineOptions
import com.tradingview.lightweightcharts.api.options.models.CrosshairOptions
import com.tradingview.lightweightcharts.api.options.models.GridLineOptions
import com.tradingview.lightweightcharts.api.options.models.GridOptions
import com.tradingview.lightweightcharts.api.options.models.HistogramSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.LayoutOptions
import com.tradingview.lightweightcharts.api.options.models.LineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.PriceLineOptions
import com.tradingview.lightweightcharts.api.options.models.PriceScaleMargins
import com.tradingview.lightweightcharts.api.options.models.PriceScaleOptions
import com.tradingview.lightweightcharts.api.options.models.TimeScaleOptions
import com.tradingview.lightweightcharts.api.series.enums.CrosshairMode
import com.tradingview.lightweightcharts.api.series.enums.LineStyle
import com.tradingview.lightweightcharts.api.series.enums.LineWidth
import com.tradingview.lightweightcharts.api.series.enums.PriceScaleMode
import com.tradingview.lightweightcharts.api.series.models.BarData
import com.tradingview.lightweightcharts.api.series.models.CandlestickData
import com.tradingview.lightweightcharts.api.series.models.HistogramData
import com.tradingview.lightweightcharts.api.series.models.LineData
import com.tradingview.lightweightcharts.api.series.models.PriceFormat
import com.tradingview.lightweightcharts.api.series.models.PriceScaleId
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.view.ChartsView
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

@SuppressLint("ClickableViewAccessibility")
@Composable
fun MainLightweightChart(
    candles: List<CandlePoint>,
    seriesUpdateEvent: SeriesUpdateEvent,
    latestRealtimeBar: Pair<Int, CandlePoint>?,
    settings: ChartSettings,
    indicators: ChartIndicators,
    alerts: List<PriceAlert>,
    bidPrice: Double?,
    askPrice: Double?,
    decimals: Int,
    isSecondsTimeframe: Boolean,
    fitTrigger: Int,
    onNearLeftEdge: () -> Unit,
    onCrosshairTimeChanged: (Long?) -> Unit,
    onViewportProjectionChanged: (ChartViewportProjection) -> Unit,
    onChartTapPx: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seriesVersion = seriesUpdateEvent.version
    var chartsViewRef by remember { mutableStateOf<ChartsView?>(null) }
    var activeSeries by remember { mutableStateOf<SeriesApi?>(null) }
    var activeSeriesStyle by remember { mutableStateOf<ChartStyleType?>(null) }
    var isCreatingSeries by remember { mutableStateOf(false) }
    var lastFittedVersion by remember { mutableStateOf(-1) }
    var lastVisibleLogicalRange by remember { mutableStateOf<LogicalRange?>(null) }
    var lastResetTimestampMs by remember { mutableLongStateOf(0L) }
    var lastLeftEdgeTriggerMs by remember { mutableLongStateOf(0L) }
    var volumeSeries by remember { mutableStateOf<SeriesApi?>(null) }
    var ema20Series by remember { mutableStateOf<SeriesApi?>(null) }
    var ema50Series by remember { mutableStateOf<SeriesApi?>(null) }
    var sma200Series by remember { mutableStateOf<SeriesApi?>(null) }
    var activePriceLines by remember { mutableStateOf<List<PriceLine>>(emptyList()) }
    var isChartReady by remember { mutableStateOf(false) }
    var lastLoadedMaxTimeSec by remember { mutableStateOf(0L) }
    var isUserTouchingChart by remember { mutableStateOf(false) }
    var lastTouchEndMs by remember { mutableLongStateOf(0L) }
    var cssToPxScale by remember { mutableStateOf(1f) }
    var cachedTsWidthCss by remember { mutableStateOf(0f) }
    var cachedPsWidthCss by remember { mutableStateOf(0f) }
    var cachedTsHeightCss by remember { mutableStateOf(0f) }
    val sampleInFlight = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val lastSampleStartMs = remember { java.util.concurrent.atomic.AtomicLong(0L) }

    val latestSettings by rememberUpdatedState(settings)
    val latestActiveSeries by rememberUpdatedState(activeSeries)
    val latestCandlesCount by rememberUpdatedState(candles.size)
    val latestIsSeconds by rememberUpdatedState(isSecondsTimeframe)
    val latestOnNearLeftEdge by rememberUpdatedState(onNearLeftEdge)
    val latestOnProjection by rememberUpdatedState(onViewportProjectionChanged)
    val latestOnTapPx by rememberUpdatedState(onChartTapPx)
    val latestOnCrosshair by rememberUpdatedState(onCrosshairTimeChanged)

    fun refreshLayoutMetrics(view: ChartsView?, thenSample: Boolean = false) {
        val v = view ?: return
        if (v.width <= 0 || v.height <= 0) return
        val fallbackDensity = v.resources.displayMetrics.density.coerceAtLeast(1f)
        var tsW: Float? = null
        var psW: Float? = null
        var tsH: Float? = null
        var rem = 3

        fun finishMetrics() {
            rem -= 1
            if (rem != 0) return
            val safeTsW = tsW?.takeIf { it > 10f } ?: return
            val safePsW = psW?.coerceAtLeast(0f) ?: 0f
            val safeTsH = tsH?.coerceAtLeast(0f) ?: 26f
            cachedTsWidthCss = safeTsW
            cachedPsWidthCss = safePsW
            cachedTsHeightCss = safeTsH
            val totalCss = safeTsW + safePsW
            cssToPxScale = if (totalCss > 10f) v.width.toFloat() / totalCss else fallbackDensity
            if (thenSample) {
                sampleInFlight.set(false)
            }
        }

        v.api.timeScale.width { w ->
            tsW = w
            finishMetrics()
        }
        v.api.priceScale(PriceScaleId.RIGHT).width { w ->
            psW = w
            finishMetrics()
        }
        v.api.timeScale.height { h ->
            tsH = h
            finishMetrics()
        }
    }

    fun requestViewportSample(view: ChartsView?, force: Boolean = false) {
        val v = view ?: return
        val series = latestActiveSeries ?: return
        if (v.width <= 0 || v.height <= 0) return
        val nowMs = System.currentTimeMillis()
        if (!force && sampleInFlight.get() && (nowMs - lastSampleStartMs.get()) < 120L) {
            return
        }
        if (cachedTsWidthCss <= 10f) {
            refreshLayoutMetrics(v, thenSample = false)
            val fallbackDensity = v.resources.displayMetrics.density.coerceAtLeast(1f)
            cachedTsWidthCss = (v.width / fallbackDensity - 64f).coerceAtLeast(40f)
            cachedTsHeightCss = 26f
            cssToPxScale = fallbackDensity
        }
        sampleInFlight.set(true)
        lastSampleStartMs.set(nowMs)

        val scale = cssToPxScale.takeIf { it > 0.5f } ?: v.resources.displayMetrics.density.coerceAtLeast(1f)
        val safeTsW = cachedTsWidthCss
        val plotHeightCss = ((v.height.toFloat() / scale) - cachedTsHeightCss).coerceAtLeast(20f)
        val x1Css = safeTsW * 0.20f
        val x2Css = safeTsW * 0.80f
        val y1Css = plotHeightCss * 0.20f
        val y2Css = plotHeightCss * 0.80f

        var l1: Float? = null
        var l2: Float? = null
        var p1: Float? = null
        var p2: Float? = null
        var remaining = 4

        fun tryCommit() {
            remaining -= 1
            if (remaining != 0) return
            sampleInFlight.set(false)
            val logA = l1 ?: return
            val logB = l2 ?: return
            val priceA = p1 ?: return
            val priceB = p2 ?: return
            val dLog = logB - logA
            if (abs(dLog) < 0.0001f || abs(priceA - priceB) < 1e-9f) return

            val pxPerBar = ((x2Css - x1Css) * scale) / dLog
            val proj = ChartViewportProjection(
                valid = true,
                refLogical = logA,
                originXPx = x1Css * scale,
                pxPerBar = pxPerBar,
                plotRightXPx = safeTsW * scale,
                plotBottomYPx = plotHeightCss * scale,
                refPriceHigh = priceA.toDouble(),
                refPriceLow = priceB.toDouble(),
                refYHighPx = y1Css * scale,
                refYLowPx = y2Css * scale,
                isLogScale = latestSettings.scaleMode == ChartScaleMode.LOGARITHMIC,
            )
            latestOnProjection(proj)
        }

        // Single parallel batch across WebView bridge (zero nested round-trips!)
        v.api.timeScale.coordinateToLogicalFloat(x1Css) { res ->
            l1 = res
            tryCommit()
        }
        v.api.timeScale.coordinateToLogicalFloat(x2Css) { res ->
            l2 = res
            tryCommit()
        }
        series.coordinateToPrice(y1Css) { res ->
            p1 = res
            tryCommit()
        }
        series.coordinateToPrice(y2Css) { res ->
            p2 = res
            tryCommit()
        }
    }

    val bgInt = remember(settings.canvasBgHex, settings.isLightCanvas) {
        parseHexSafe(settings.canvasBgHex, if (settings.isLightCanvas) AndroidColor.WHITE else AndroidColor.BLACK)
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            ChartsView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(bgInt)
                setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                            isUserTouchingChart = true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            isUserTouchingChart = false
                            lastTouchEndMs = System.currentTimeMillis()
                        }
                    }
                    false // Never consume: let Lightweight Charts handle pan/pinch natively
                }
                addOnLayoutChangeListener { _, left, top, right, bottom, oldL, oldT, oldR, oldB ->
                    if ((right - left) != (oldR - oldL) || (bottom - top) != (oldB - oldT)) {
                        refreshLayoutMetrics(this)
                        requestViewportSample(this, force = true)
                    }
                }
                subscribeOnChartStateChange { state ->
                    if (state is ChartsView.State.Ready) {
                        isChartReady = true
                        refreshLayoutMetrics(this)
                        api.subscribeCrosshairMove { params ->
                            val time = params.time
                            val sec = when (time) {
                                is Time.Utc -> time.timestamp
                                else -> null
                            }
                            latestOnCrosshair(sec)
                        }
                        api.subscribeClick { params ->
                            val pt = params.point ?: return@subscribeClick
                            val scale = cssToPxScale.takeIf { it > 0.5f }
                                ?: context.resources.displayMetrics.density
                            latestOnTapPx(pt.x * scale, pt.y * scale)
                        }
                        api.timeScale.subscribeVisibleLogicalRangeChange { range ->
                            if (range != null) {
                                lastVisibleLogicalRange = range
                                val now = System.currentTimeMillis()
                                val settledAfterReset = (now - lastResetTimestampMs) > 650L
                                val cooledDown = (now - lastLeftEdgeTriggerMs) > 650L
                                if (!latestIsSeconds &&
                                    settledAfterReset &&
                                    cooledDown &&
                                    latestCandlesCount >= 5 &&
                                    range.from < 28f
                                ) {
                                    lastLeftEdgeTriggerMs = now
                                    latestOnNearLeftEdge()
                                }
                            }
                            requestViewportSample(this)
                        }
                        api.timeScale.subscribeSizeChange { _ ->
                            refreshLayoutMetrics(this)
                            requestViewportSample(this, force = true)
                        }
                    }
                }
                chartsViewRef = this
            }
        },
        update = { view ->
            view.setBackgroundColor(bgInt)
        },
    )

    // Smooth 60fps projection sync while touching/panning/dragging price-scale + 480ms fling inertia tail
    LaunchedEffect(chartsViewRef, isChartReady, activeSeries, isUserTouchingChart, lastTouchEndMs) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isChartReady || activeSeries == null) return@LaunchedEffect
        if (isUserTouchingChart) {
            while (isUserTouchingChart) {
                requestViewportSample(view)
                delay(16L)
            }
        } else if (lastTouchEndMs > 0L) {
            val endUntil = lastTouchEndMs + 480L
            while (System.currentTimeMillis() < endUntil) {
                requestViewportSample(view)
                delay(20L)
            }
            requestViewportSample(view, force = true)
        }
    }

    // Re-sample projection whenever data, series, settings, or fitContent settles
    LaunchedEffect(chartsViewRef, isChartReady, activeSeries, seriesVersion, latestRealtimeBar?.first, settings, fitTrigger) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isChartReady || activeSeries == null) return@LaunchedEffect
        refreshLayoutMetrics(view)
        delay(60L)
        requestViewportSample(view, force = true)
        delay(220L)
        refreshLayoutMetrics(view)
        requestViewportSample(view, force = true)
    }

    // 1. Apply full TradingView ChartOptions whenever settings or seconds-mode change
    LaunchedEffect(chartsViewRef, isChartReady, settings, isSecondsTimeframe) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isChartReady) return@LaunchedEffect

        val textColor = if (settings.isLightCanvas) {
            AndroidColor.parseColor("#787B86").toIntColor()
        } else {
            AndroidColor.parseColor("#8C909B").toIntColor()
        }
        val gridColor = parseHexSafe(
            settings.gridColorHex,
            if (settings.isLightCanvas) AndroidColor.parseColor("#F0F3FA") else AndroidColor.parseColor("#1E222D"),
        ).toIntColor()
        val borderColor = if (settings.isLightCanvas) {
            AndroidColor.parseColor("#E0E3EB").toIntColor()
        } else {
            AndroidColor.parseColor("#2A2E39").toIntColor()
        }
        val crosshairColor = if (settings.isLightCanvas) {
            AndroidColor.parseColor("#787B86").toIntColor()
        } else {
            AndroidColor.parseColor("#9598A1").toIntColor()
        }

        val scaleMode = when (settings.scaleMode) {
            ChartScaleMode.NORMAL -> PriceScaleMode.NORMAL
            ChartScaleMode.LOGARITHMIC -> PriceScaleMode.LOGARITHMIC
            ChartScaleMode.PERCENTAGE -> PriceScaleMode.PERCENTAGE
            ChartScaleMode.INDEXED_TO_100 -> PriceScaleMode.INDEXED_TO_100
        }

        val crosshairLineStyle = when (settings.crosshairStyle) {
            ChartLineStyle.SOLID -> LineStyle.SOLID
            ChartLineStyle.DASHED -> LineStyle.DASHED
            ChartLineStyle.DOTTED -> LineStyle.DOTTED
        }

        val crosshairMode = when {
            !settings.showCrosshair -> CrosshairMode.HIDDEN
            settings.crosshairMagnet == CrosshairMagnetMode.MAGNET -> CrosshairMode.MAGNET
            else -> CrosshairMode.NORMAL
        }

        view.api.applyOptions(
            ChartOptions(
                layout = LayoutOptions(
                    background = SolidColor(bgInt.toIntColor()),
                    textColor = textColor,
                    fontSize = settings.scaleFontSize,
                ),
                grid = GridOptions(
                    vertLines = GridLineOptions(
                        color = gridColor,
                        visible = settings.showVerticalGrid,
                    ),
                    horzLines = GridLineOptions(
                        color = gridColor,
                        visible = settings.showHorizontalGrid,
                    ),
                ),
                rightPriceScale = PriceScaleOptions(
                    borderVisible = true,
                    borderColor = borderColor,
                    mode = scaleMode,
                    invertScale = settings.invertScale,
                    autoScale = true,
                ),
                timeScale = TimeScaleOptions(
                    borderVisible = true,
                    borderColor = borderColor,
                    timeVisible = true,
                    secondsVisible = isSecondsTimeframe,
                    rightOffset = settings.rightOffset.toFloat(),
                    barSpacing = settings.barSpacing.toFloat(),
                ),
                crosshair = CrosshairOptions(
                    mode = crosshairMode,
                    vertLine = CrosshairLineOptions(
                        visible = settings.showCrosshair,
                        color = crosshairColor,
                        style = crosshairLineStyle,
                    ),
                    horzLine = CrosshairLineOptions(
                        visible = settings.showCrosshair,
                        color = crosshairColor,
                        style = crosshairLineStyle,
                    ),
                ),
            )
        )
    }

    // 2. Set full historical dataset when seriesVersion, styleType, settings, decimals, or activeSeries updates
    //    (NOT on every live tick — preventing zoom reset & flicker!)
    LaunchedEffect(chartsViewRef, isChartReady, seriesVersion, activeSeries, settings, decimals) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isChartReady) return@LaunchedEffect

        val priceFormat = buildPriceFormat(decimals)
        val current = activeSeries
        if (current != null && activeSeriesStyle != settings.styleType) {
            activePriceLines.forEach { current.removePriceLine(it) }
            activePriceLines = emptyList()
            view.api.removeSeries(current)
            activeSeries = null
            activeSeriesStyle = null
            isCreatingSeries = false
        }

        val needsCreate = activeSeries == null
        if (needsCreate && isCreatingSeries) return@LaunchedEffect

        val preserveViewport = !seriesUpdateEvent.isReset && !needsCreate
        val shouldFit = candles.isNotEmpty() && lastFittedVersion != seriesVersion && seriesUpdateEvent.isReset
        val maxTs = candles.lastOrNull()?.timeSec ?: 0L

        fun applyViewportFraming(sizeCount: Int) {
            lastResetTimestampMs = System.currentTimeMillis()
            if (sizeCount <= 140) {
                view.api.timeScale.fitContent()
            } else {
                view.api.timeScale.scrollToRealTime()
            }
        }

        fun commitExistingSeriesWithViewportPreservation(applyData: () -> Unit) {
            if (preserveViewport) {
                // Zero-jump scroll-back & live backfill: shift visible logical range by +prependedCount
                // immediately after setData() so the camera stays 100% locked on the exact candles shown!
                val delta = seriesUpdateEvent.prependedCount.toFloat()
                val prevRange = lastVisibleLogicalRange
                applyData()
                lastLoadedMaxTimeSec = maxTs
                lastFittedVersion = seriesVersion
                if (prevRange != null) {
                    val preserved = LogicalRange(
                        from = prevRange.from + delta,
                        to = prevRange.to + delta,
                    )
                    lastVisibleLogicalRange = preserved
                    view.api.timeScale.setVisibleLogicalRange(preserved)
                }
                requestViewportSample(view, force = true)
            } else {
                applyData()
                lastLoadedMaxTimeSec = maxTs
                if (shouldFit) {
                    lastFittedVersion = seriesVersion
                    applyViewportFraming(candles.size)
                }
            }
        }

        when (settings.styleType) {
            ChartStyleType.CANDLES, ChartStyleType.HOLLOW -> {
                val options = buildCandlestickOptions(settings, priceFormat)
                val data = buildCandleDataList(candles, settings)
                if (needsCreate) {
                    isCreatingSeries = true
                    view.api.addCandlestickSeries(
                        options = options,
                        onSeriesCreated = { created ->
                            activeSeries = created
                            activeSeriesStyle = settings.styleType
                            isCreatingSeries = false
                            if (data.isNotEmpty()) {
                                created.setData(data)
                                lastLoadedMaxTimeSec = maxTs
                                lastFittedVersion = seriesVersion
                                applyViewportFraming(data.size)
                            }
                        },
                    )
                } else {
                    commitExistingSeriesWithViewportPreservation {
                        activeSeries?.applyOptions(options)
                        activeSeries?.setData(data)
                    }
                }
            }

            ChartStyleType.BARS -> {
                val upCol = parseHexSafe(settings.upBodyHex, AndroidColor.parseColor("#089981")).toIntColor()
                val downCol = parseHexSafe(settings.downBodyHex, AndroidColor.parseColor("#F23645")).toIntColor()
                val options = BarSeriesOptions(
                    upColor = if (settings.isLightCanvas && settings.upBodyHex.equals("#FFFFFF", true)) {
                        AndroidColor.parseColor("#5D606B").toIntColor()
                    } else {
                        upCol
                    },
                    downColor = downCol,
                    priceLineVisible = settings.showLastPriceLine,
                    lastValueVisible = settings.showLastPriceLabel,
                    priceFormat = priceFormat,
                )
                val data = candles.map { c ->
                    BarData(
                        time = Time.Utc(c.timeSec),
                        open = c.open,
                        high = c.high,
                        low = c.low,
                        close = c.close,
                    )
                }
                if (needsCreate) {
                    isCreatingSeries = true
                    view.api.addBarSeries(
                        options = options,
                        onSeriesCreated = { created ->
                            activeSeries = created
                            activeSeriesStyle = settings.styleType
                            isCreatingSeries = false
                            if (data.isNotEmpty()) {
                                created.setData(data)
                                lastLoadedMaxTimeSec = maxTs
                                lastFittedVersion = seriesVersion
                                applyViewportFraming(data.size)
                            }
                        },
                    )
                } else {
                    commitExistingSeriesWithViewportPreservation {
                        activeSeries?.applyOptions(options)
                        activeSeries?.setData(data)
                    }
                }
            }

            ChartStyleType.LINE -> {
                val lineColor = if (settings.isLightCanvas) {
                    AndroidColor.parseColor("#2962FF").toIntColor()
                } else {
                    AndroidColor.WHITE.toIntColor()
                }
                val options = LineSeriesOptions(
                    color = lineColor,
                    lineWidth = LineWidth.TWO,
                    priceLineVisible = settings.showLastPriceLine,
                    lastValueVisible = settings.showLastPriceLabel,
                    priceFormat = priceFormat,
                )
                val data = candles.map { c -> LineData(Time.Utc(c.timeSec), c.close) }
                if (needsCreate) {
                    isCreatingSeries = true
                    view.api.addLineSeries(
                        options = options,
                        onSeriesCreated = { created ->
                            activeSeries = created
                            activeSeriesStyle = settings.styleType
                            isCreatingSeries = false
                            if (data.isNotEmpty()) {
                                created.setData(data)
                                lastLoadedMaxTimeSec = maxTs
                                lastFittedVersion = seriesVersion
                                applyViewportFraming(data.size)
                            }
                        },
                    )
                } else {
                    commitExistingSeriesWithViewportPreservation {
                        activeSeries?.applyOptions(options)
                        activeSeries?.setData(data)
                    }
                }
            }

            ChartStyleType.AREA -> {
                val options = AreaSeriesOptions(
                    lineColor = AndroidColor.parseColor("#089981").toIntColor(),
                    topColor = IntColor(AndroidColor.argb(90, 8, 153, 129)),
                    bottomColor = IntColor(AndroidColor.argb(0, 8, 153, 129)),
                    lineWidth = LineWidth.TWO,
                    priceLineVisible = settings.showLastPriceLine,
                    lastValueVisible = settings.showLastPriceLabel,
                    priceFormat = priceFormat,
                )
                val data = candles.map { c -> LineData(Time.Utc(c.timeSec), c.close) }
                if (needsCreate) {
                    isCreatingSeries = true
                    view.api.addAreaSeries(
                        options = options,
                        onSeriesCreated = { created ->
                            activeSeries = created
                            activeSeriesStyle = settings.styleType
                            isCreatingSeries = false
                            if (data.isNotEmpty()) {
                                created.setData(data)
                                lastLoadedMaxTimeSec = maxTs
                                lastFittedVersion = seriesVersion
                                applyViewportFraming(data.size)
                            }
                        },
                    )
                } else {
                    commitExistingSeriesWithViewportPreservation {
                        activeSeries?.applyOptions(options)
                        activeSeries?.setData(data)
                    }
                }
            }
        }
    }

    // 3. Smooth flicker-free real-time WebSocket bar update via series.update()!
    LaunchedEffect(latestRealtimeBar, activeSeries, settings.styleType) {
        val pair = latestRealtimeBar ?: return@LaunchedEffect
        val series = activeSeries ?: return@LaunchedEffect
        val bar = pair.second
        // Never feed an older timestamp than the latest setData() bar into series.update()
        if (lastLoadedMaxTimeSec > 0L && bar.timeSec < lastLoadedMaxTimeSec) {
            return@LaunchedEffect
        }
        lastLoadedMaxTimeSec = bar.timeSec

        when (settings.styleType) {
            ChartStyleType.CANDLES, ChartStyleType.HOLLOW -> {
                series.update(
                    CandlestickData(
                        time = Time.Utc(bar.timeSec),
                        open = bar.open,
                        high = bar.high,
                        low = bar.low,
                        close = bar.close,
                    )
                )
            }

            ChartStyleType.BARS -> {
                series.update(
                    BarData(
                        time = Time.Utc(bar.timeSec),
                        open = bar.open,
                        high = bar.high,
                        low = bar.low,
                        close = bar.close,
                    )
                )
            }

            ChartStyleType.LINE, ChartStyleType.AREA -> {
                series.update(
                    LineData(
                        time = Time.Utc(bar.timeSec),
                        value = bar.close,
                    )
                )
            }
        }

        volumeSeries?.update(
            HistogramData(
                time = Time.Utc(bar.timeSec),
                value = bar.volume,
                color = if (bar.close >= bar.open) {
                    IntColor(AndroidColor.argb(95, 8, 153, 129))
                } else {
                    IntColor(AndroidColor.argb(95, 242, 54, 69))
                },
            )
        )
    }

    // 4. Native Price Lines (Live Bid/Ask, High/Low labels, and Price Alerts)
    LaunchedEffect(
        activeSeries,
        alerts,
        bidPrice,
        askPrice,
        settings.showBidAskLines,
        settings.showHighLowLabels,
        seriesVersion,
    ) {
        val series = activeSeries ?: return@LaunchedEffect
        activePriceLines.forEach { series.removePriceLine(it) }
        val created = mutableListOf<PriceLine>()

        if (settings.showBidAskLines) {
            bidPrice?.let { bid ->
                created.add(
                    series.createPriceLine(
                        PriceLineOptions(
                            price = bid.toFloat(),
                            color = AndroidColor.parseColor("#089981").toIntColor(),
                            lineWidth = LineWidth.ONE,
                            lineStyle = LineStyle.DOTTED,
                            axisLabelVisible = true,
                            title = "BID",
                        )
                    )
                )
            }
            askPrice?.let { ask ->
                created.add(
                    series.createPriceLine(
                        PriceLineOptions(
                            price = ask.toFloat(),
                            color = AndroidColor.parseColor("#F23645").toIntColor(),
                            lineWidth = LineWidth.ONE,
                            lineStyle = LineStyle.DOTTED,
                            axisLabelVisible = true,
                            title = "ASK",
                        )
                    )
                )
            }
        }

        if (settings.showHighLowLabels && candles.isNotEmpty()) {
            val highVal = candles.maxOf { it.high }
            val lowVal = candles.minOf { it.low }
            created.add(
                series.createPriceLine(
                    PriceLineOptions(
                        price = highVal,
                        color = AndroidColor.parseColor("#787B86").toIntColor(),
                        lineWidth = LineWidth.ONE,
                        lineStyle = LineStyle.DASHED,
                        axisLabelVisible = true,
                        title = "H",
                    )
                )
            )
            created.add(
                series.createPriceLine(
                    PriceLineOptions(
                        price = lowVal,
                        color = AndroidColor.parseColor("#787B86").toIntColor(),
                        lineWidth = LineWidth.ONE,
                        lineStyle = LineStyle.DASHED,
                        axisLabelVisible = true,
                        title = "L",
                    )
                )
            )
        }

        alerts.forEach { alert ->
            created.add(
                series.createPriceLine(
                    PriceLineOptions(
                        price = alert.targetPrice.toFloat(),
                        color = AndroidColor.parseColor("#FF9800").toIntColor(),
                        lineWidth = LineWidth.ONE,
                        lineStyle = LineStyle.DASHED,
                        axisLabelVisible = true,
                        title = if (alert.triggerAbove) "ALERT ≥" else "ALERT ≤",
                    )
                )
            )
        }

        activePriceLines = created
    }

    // 5. Native Indicators (Volume Histogram, EMA 20, EMA 50, SMA 200)
    LaunchedEffect(chartsViewRef, isChartReady, indicators, seriesVersion) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isChartReady) return@LaunchedEffect

        // Volume Histogram
        if (indicators.showVolume && candles.isNotEmpty()) {
            val volData = candles.map { c ->
                HistogramData(
                    time = Time.Utc(c.timeSec),
                    value = c.volume,
                    color = if (c.close >= c.open) {
                        IntColor(AndroidColor.argb(95, 8, 153, 129))
                    } else {
                        IntColor(AndroidColor.argb(95, 242, 54, 69))
                    },
                )
            }
            val existingVol = volumeSeries
            if (existingVol == null) {
                view.api.addHistogramSeries(
                    options = HistogramSeriesOptions(
                        priceFormat = PriceFormat.priceFormatBuiltIn(PriceFormat.Type.VOLUME, 0, 1f),
                        priceScaleId = PriceScaleId("volume_overlay"),
                        lastValueVisible = false,
                        priceLineVisible = false,
                    ),
                    onSeriesCreated = { s ->
                        volumeSeries = s
                        s.priceScale().applyOptions(
                            PriceScaleOptions(
                                scaleMargins = PriceScaleMargins(top = 0.80f, bottom = 0f),
                            )
                        )
                        s.setData(volData)
                    },
                )
            } else {
                existingVol.setData(volData)
            }
        } else {
            volumeSeries?.let { view.api.removeSeries(it) }
            volumeSeries = null
        }

        // EMA 20
        syncIndicatorLine(
            view = view,
            enabled = indicators.showEma20,
            points = if (indicators.showEma20) CandleSanitizer.computeEma(candles, 20) else emptyList(),
            colorHex = "#2962FF",
            existing = ema20Series,
            onAssign = { ema20Series = it },
        )

        // EMA 50
        syncIndicatorLine(
            view = view,
            enabled = indicators.showEma50,
            points = if (indicators.showEma50) CandleSanitizer.computeEma(candles, 50) else emptyList(),
            colorHex = "#FF9800",
            existing = ema50Series,
            onAssign = { ema50Series = it },
        )

        // SMA 200
        syncIndicatorLine(
            view = view,
            enabled = indicators.showSma200,
            points = if (indicators.showSma200) CandleSanitizer.computeSma(candles, 200) else emptyList(),
            colorHex = "#9C27B0",
            existing = sma200Series,
            onAssign = { sma200Series = it },
        )
    }

    LaunchedEffect(fitTrigger) {
        if (fitTrigger > 0 && isChartReady) {
            chartsViewRef?.api?.timeScale?.fitContent()
        }
    }
}

private fun syncIndicatorLine(
    view: ChartsView,
    enabled: Boolean,
    points: List<Pair<Long, Float>>,
    colorHex: String,
    existing: SeriesApi?,
    onAssign: (SeriesApi?) -> Unit,
) {
    if (!enabled || points.isEmpty()) {
        if (existing != null) {
            view.api.removeSeries(existing)
            onAssign(null)
        }
        return
    }
    val data = points.map { (ts, value) -> LineData(Time.Utc(ts), value) }
    if (existing == null) {
        view.api.addLineSeries(
            options = LineSeriesOptions(
                color = AndroidColor.parseColor(colorHex).toIntColor(),
                lineWidth = LineWidth.ONE,
                lastValueVisible = false,
                priceLineVisible = false,
            ),
            onSeriesCreated = { s ->
                onAssign(s)
                s.setData(data)
            },
        )
    } else {
        existing.setData(data)
    }
}

private fun buildCandleDataList(
    candles: List<CandlePoint>,
    settings: ChartSettings,
): List<CandlestickData> {
    if (!settings.colorBarsByPrevClose) {
        return candles.map { c ->
            CandlestickData(
                time = Time.Utc(c.timeSec),
                open = c.open,
                high = c.high,
                low = c.low,
                close = c.close,
            )
        }
    }
    val upFill = parseHexSafe(settings.upBodyHex, AndroidColor.WHITE).toIntColor()
    val downFill = parseHexSafe(settings.downBodyHex, AndroidColor.parseColor("#B2B5BE")).toIntColor()
    val upBorder = parseHexSafe(settings.borderUpHex, AndroidColor.parseColor("#5D606B")).toIntColor()
    val downBorder = parseHexSafe(settings.borderDownHex, AndroidColor.parseColor("#5D606B")).toIntColor()
    val upWick = parseHexSafe(settings.wickUpHex, AndroidColor.parseColor("#5D606B")).toIntColor()
    val downWick = parseHexSafe(settings.wickDownHex, AndroidColor.parseColor("#5D606B")).toIntColor()

    return candles.mapIndexed { index, c ->
        val prevClose = if (index > 0) candles[index - 1].close else c.open
        val isUp = c.close >= prevClose
        CandlestickData(
            time = Time.Utc(c.timeSec),
            open = c.open,
            high = c.high,
            low = c.low,
            close = c.close,
            color = if (isUp) upFill else downFill,
            borderColor = if (isUp) upBorder else downBorder,
            wickColor = if (isUp) upWick else downWick,
        )
    }
}

private fun buildCandlestickOptions(
    settings: ChartSettings,
    priceFormat: PriceFormat,
): CandlestickSeriesOptions {
    val isHollow = settings.styleType == ChartStyleType.HOLLOW
    val transparent = IntColor(AndroidColor.TRANSPARENT)

    val upBody = parseHexSafe(settings.upBodyHex, AndroidColor.WHITE).toIntColor()
    val downBody = parseHexSafe(settings.downBodyHex, AndroidColor.parseColor("#B2B5BE")).toIntColor()
    val borderUp = parseHexSafe(settings.borderUpHex, AndroidColor.parseColor("#5D606B")).toIntColor()
    val borderDown = parseHexSafe(settings.borderDownHex, AndroidColor.parseColor("#5D606B")).toIntColor()
    val wickUp = parseHexSafe(settings.wickUpHex, AndroidColor.parseColor("#5D606B")).toIntColor()
    val wickDown = parseHexSafe(settings.wickDownHex, AndroidColor.parseColor("#5D606B")).toIntColor()

    return CandlestickSeriesOptions(
        upColor = if (!settings.showBody || isHollow) transparent else upBody,
        downColor = if (!settings.showBody) transparent else downBody,
        borderVisible = settings.showBorders || isHollow,
        borderUpColor = borderUp,
        borderDownColor = borderDown,
        wickVisible = settings.showWicks,
        wickUpColor = wickUp,
        wickDownColor = wickDown,
        priceLineVisible = settings.showLastPriceLine,
        lastValueVisible = settings.showLastPriceLabel,
        priceFormat = priceFormat,
    )
}

private fun buildPriceFormat(decimals: Int): PriceFormat {
    val safe = decimals.coerceIn(0, 6)
    val minMove = when (safe) {
        0 -> 1f
        1 -> 0.1f
        2 -> 0.01f
        3 -> 0.001f
        4 -> 0.0001f
        5 -> 0.00001f
        else -> 0.000001f
    }
    return PriceFormat.priceFormatBuiltIn(
        type = PriceFormat.Type.PRICE,
        precision = safe,
        minMove = minMove,
    )
}

private fun parseHexSafe(hex: String, fallback: Int): Int {
    return try {
        AndroidColor.parseColor(hex)
    } catch (_: Throwable) {
        fallback
    }
}

@Composable
fun WatchlistPreviewAreaChart(
    candles: List<CandlePoint>,
    isPositive: Boolean,
    decimals: Int,
    modifier: Modifier = Modifier,
) {
    var chartsViewRef by remember { mutableStateOf<ChartsView?>(null) }
    var areaSeries by remember { mutableStateOf<SeriesApi?>(null) }
    var isReady by remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            ChartsView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(AndroidColor.BLACK)
                subscribeOnChartStateChange { state ->
                    if (state is ChartsView.State.Ready) {
                        isReady = true
                    }
                }
                chartsViewRef = this
            }
        },
    )

    LaunchedEffect(chartsViewRef, isReady) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isReady) return@LaunchedEffect

        view.api.applyOptions(
            ChartOptions(
                layout = LayoutOptions(
                    background = SolidColor(AndroidColor.BLACK.toIntColor()),
                    textColor = AndroidColor.parseColor("#787B86").toIntColor(),
                    fontSize = 11,
                ),
                grid = GridOptions(
                    vertLines = GridLineOptions(visible = false),
                    horzLines = GridLineOptions(visible = false),
                ),
                rightPriceScale = PriceScaleOptions(
                    visible = true,
                    borderVisible = false,
                ),
                timeScale = TimeScaleOptions(
                    borderVisible = false,
                    timeVisible = true,
                    secondsVisible = false,
                ),
                crosshair = CrosshairOptions(
                    mode = CrosshairMode.NORMAL,
                ),
            )
        )
    }

    LaunchedEffect(chartsViewRef, isReady, candles, isPositive, decimals) {
        val view = chartsViewRef ?: return@LaunchedEffect
        if (!isReady) return@LaunchedEffect

        val lineHex = if (isPositive) "#089981" else "#F23645"
        val topArgb = if (isPositive) {
            AndroidColor.argb(85, 8, 153, 129)
        } else {
            AndroidColor.argb(85, 242, 54, 69)
        }
        val bottomArgb = if (isPositive) {
            AndroidColor.argb(0, 8, 153, 129)
        } else {
            AndroidColor.argb(0, 242, 54, 69)
        }

        val options = AreaSeriesOptions(
            lineColor = AndroidColor.parseColor(lineHex).toIntColor(),
            topColor = IntColor(topArgb),
            bottomColor = IntColor(bottomArgb),
            lineWidth = LineWidth.TWO,
            priceFormat = buildPriceFormat(decimals),
        )
        val data = candles.map { c ->
            LineData(time = Time.Utc(c.timeSec), value = c.close)
        }

        val existing = areaSeries
        if (existing == null) {
            view.api.addAreaSeries(
                options = options,
                onSeriesCreated = { created ->
                    areaSeries = created
                    if (data.isNotEmpty()) {
                        created.setData(data)
                        view.api.timeScale.fitContent()
                    }
                },
            )
        } else {
            existing.applyOptions(options)
            if (data.isNotEmpty()) {
                existing.setData(data)
                view.api.timeScale.fitContent()
            }
        }
    }
}
