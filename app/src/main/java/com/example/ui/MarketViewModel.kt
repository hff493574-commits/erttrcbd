package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiKeyStore
import com.example.data.AppTab
import com.example.data.BadgeStyle
import com.example.data.CandlePoint
import com.example.data.CandleSanitizer
import com.example.data.ChartDrawing
import com.example.data.ChartIndicators
import com.example.data.ChartLineStyle
import com.example.data.ChartSettings
import com.example.data.ChartStyleType
import com.example.data.ChartTimeframe
import com.example.data.DrawingStore
import com.example.data.DrawingStyleDefaults
import com.example.data.DrawingTool
import com.example.data.HoveredCandleInfo
import com.example.data.LseMarketRepository
import com.example.data.LseRealtimeClient
import com.example.data.LseWsEndpoint
import com.example.data.MagnetMode
import com.example.data.MarketSymbol
import com.example.data.PreviewRange
import com.example.data.PriceAlert
import com.example.data.RealtimeTick
import com.example.data.SearchSymbolCandidate
import com.example.data.SeriesUpdateEvent
import com.example.data.TimeframeUnit
import com.example.data.WatchlistGroup
import com.example.data.WsConnectionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID

data class MarketUiState(
    val activeTab: AppTab = AppTab.WATCHLIST,
    // API Key & Connection
    val apiKey: String = "",
    val requiresApiKeyOnboarding: Boolean = true,
    val isApiKeyDialogOpen: Boolean = false,
    val isVerifyingApiKey: Boolean = false,
    val apiKeyError: String? = null,
    val wsConnectionState: WsConnectionState = WsConnectionState.DISCONNECTED,
    // Watchlists
    val watchlists: List<WatchlistGroup> = DefaultWatchlists.create(),
    val activeWatchlistId: String = "default_watchlist",
    val filterFlaggedOnly: Boolean = false,
    val selectedSymbolId: String = "NQ1!",
    // Chart state
    val activeTimeframe: ChartTimeframe = ChartTimeframe.M1,
    val customTimeframes: List<ChartTimeframe> = emptyList(),
    val chartCandles: List<CandlePoint> = emptyList(),
    val chartCandlesKey: String = "",
    val seriesUpdateEvent: SeriesUpdateEvent = SeriesUpdateEvent(),
    val latestRealtimeBar: Pair<Int, CandlePoint>? = null,
    val hasHistoricalData: Boolean = false,
    val isChartLoading: Boolean = false,
    val isLoadingOlderHistory: Boolean = false,
    val chartError: String? = null,
    val chartSettings: ChartSettings = ChartSettings.monochromeLight(),
    val chartIndicators: ChartIndicators = ChartIndicators(),
    val chartFitTrigger: Int = 0,
    val isFullscreen: Boolean = false,
    val barCountdownText: String = "00:00",
    // Crosshair Floating Tooltip
    val hoveredCandle: HoveredCandleInfo? = null,
    // Drawing tools (persisted locally per ticker, shared across timeframes)
    val activeDrawingTool: DrawingTool = DrawingTool.CURSOR,
    val magnetMode: MagnetMode = MagnetMode.OFF,
    val isTrendlineAngleLocked: Boolean = false,
    val activeDrawingColor: Long = 0xFF2962FF,
    val activeDrawingStrokeWidth: Float = 2f,
    val isDrawingToolbarVisible: Boolean = true,
    val areDrawingsVisible: Boolean = true,
    val drawingsBySymbol: Map<String, List<ChartDrawing>> = emptyMap(),
    val drawingDefaultsByTool: Map<DrawingTool, DrawingStyleDefaults> = emptyMap(),
    val redoStackBySymbol: Map<String, List<ChartDrawing>> = emptyMap(),
    val selectedDrawingId: String? = null,
    val editingDrawingId: String? = null,
    val editingDrawingInitialTab: Int = 0,
    // Price alerts
    val alerts: List<PriceAlert> = emptyList(),
    val isAlertsDialogOpen: Boolean = false,
    val triggeredAlertBanner: PriceAlert? = null,
    // Tablet Watchlist preview pane
    val previewRange: PreviewRange = PreviewRange.D1,
    val previewCandles: List<CandlePoint> = emptyList(),
    val isPreviewLoading: Boolean = false,
    // Modals
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchMarketFilter: String = "all",
    val searchResults: List<SearchSymbolCandidate> = emptyList(),
    val isSearching: Boolean = false,
    val isCatalogLoading: Boolean = false,
    val catalogSymbolCount: Int = 0,
    val catalogSyncStatus: String = "",
    val searchError: String? = null,
    val isSettingsOpen: Boolean = false,
    val isAddListOpen: Boolean = false,
    val isRefreshingQuotes: Boolean = false,
) {
    val activeWatchlist: WatchlistGroup
        get() = watchlists.firstOrNull { it.id == activeWatchlistId } ?: watchlists.first()

    val displayedSymbols: List<MarketSymbol>
        get() = if (filterFlaggedOnly) {
            activeWatchlist.symbols.filter { it.isFlagged }
        } else {
            activeWatchlist.symbols
        }

    val allUniqueSymbols: List<MarketSymbol>
        get() = watchlists.flatMap { it.symbols }.distinctBy { it.id }

    val selectedSymbol: MarketSymbol
        get() = activeWatchlist.symbols.firstOrNull { it.id == selectedSymbolId }
            ?: allUniqueSymbols.firstOrNull { it.id == selectedSymbolId }
            ?: activeWatchlist.symbols.firstOrNull()
            ?: DefaultWatchlists.defaultSymbols.first()

    val allAvailableTimeframes: List<ChartTimeframe>
        get() = (ChartTimeframe.defaultTimeframes + customTimeframes)
            .distinctBy { it.id }
            .sorted()

    val activeChartKey: String
        get() = "${selectedSymbol.id}_${activeTimeframe.name}"

    val activeSymbolDrawings: List<ChartDrawing>
        get() = drawingsBySymbol[selectedSymbol.id].orEmpty()

    val activeDrawings: List<ChartDrawing>
        get() = activeSymbolDrawings.filter { it.isVisibleOn(activeTimeframe) }

    val selectedDrawing: ChartDrawing?
        get() = selectedDrawingId?.let { id -> activeDrawings.firstOrNull { it.id == id } }

    val editingDrawing: ChartDrawing?
        get() = editingDrawingId?.let { id -> activeSymbolDrawings.firstOrNull { it.id == id } }

    val canUndoDrawing: Boolean
        get() = activeSymbolDrawings.isNotEmpty()

    val canRedoDrawing: Boolean
        get() = redoStackBySymbol[selectedSymbol.id].orEmpty().isNotEmpty()

    val activeSymbolAlerts: List<PriceAlert>
        get() = alerts.filter { it.symbolId == selectedSymbol.id }

    val effectiveDecimals: Int
        get() = chartSettings.precisionOverride ?: selectedSymbol.decimals
}

object DefaultWatchlists {
    val defaultSymbols: List<MarketSymbol> = listOf(
        MarketSymbol(
            id = "NQ1!",
            displayTicker = "NQ1!",
            lseMarket = "futures",
            lseSymbol = "NQ",
            wsSymbol = com.example.data.FuturesContractResolver.frontMonthShortCode("NQ"),
            wsEndpoint = LseWsEndpoint.CME,
            contractLabel = com.example.data.FuturesContractResolver.frontMonthDisplayLabel("NQ"),
            name = "NASDAQ 100 E-mini Futures",
            exchange = "CME",
            currency = "USD",
            decimals = 2,
            badgeStyle = BadgeStyle.INDEX_100,
            isFlagged = false,
        ),
        MarketSymbol(
            id = "YM1!",
            displayTicker = "YM1!",
            lseMarket = "futures",
            lseSymbol = "YM",
            wsSymbol = com.example.data.FuturesContractResolver.frontMonthShortCode("YM"),
            wsEndpoint = LseWsEndpoint.CME,
            contractLabel = com.example.data.FuturesContractResolver.frontMonthDisplayLabel("YM"),
            name = "E-mini Dow Jones ($5) Futures",
            exchange = "CBOT",
            currency = "USD",
            decimals = 0,
            badgeStyle = BadgeStyle.INDEX_30,
            isFlagged = true,
        ),
        MarketSymbol(
            id = "ES1!",
            displayTicker = "ES1!",
            lseMarket = "futures",
            lseSymbol = "ES",
            wsSymbol = com.example.data.FuturesContractResolver.frontMonthShortCode("ES"),
            wsEndpoint = LseWsEndpoint.CME,
            contractLabel = com.example.data.FuturesContractResolver.frontMonthDisplayLabel("ES"),
            name = "S&P 500 E-mini Futures",
            exchange = "CME",
            currency = "USD",
            decimals = 2,
            badgeStyle = BadgeStyle.INDEX_500,
            isFlagged = false,
        ),
        MarketSymbol(
            id = "GC1!",
            displayTicker = "GC1!",
            lseMarket = "futures",
            lseSymbol = "GC",
            wsSymbol = com.example.data.FuturesContractResolver.frontMonthShortCode("GC"),
            wsEndpoint = LseWsEndpoint.CME,
            contractLabel = com.example.data.FuturesContractResolver.frontMonthDisplayLabel("GC"),
            name = "Gold Futures",
            exchange = "COMEX",
            currency = "USD",
            decimals = 1,
            badgeStyle = BadgeStyle.GOLD_BARS,
            isFlagged = true,
        ),
        MarketSymbol(
            id = "EURUSD",
            displayTicker = "EURUSD",
            lseMarket = "forex",
            lseSymbol = "EUR_USD",
            wsSymbol = "EUR/USD",
            wsEndpoint = LseWsEndpoint.CHICAGO,
            contractLabel = "EURUSD",
            name = "Euro / U.S. Dollar",
            exchange = "FX",
            currency = "USD",
            decimals = 5,
            badgeStyle = BadgeStyle.FOREX_EU_US,
            isFlagged = false,
        ),
        MarketSymbol(
            id = "SI1!",
            displayTicker = "SI1!",
            lseMarket = "futures",
            lseSymbol = "SI",
            wsSymbol = com.example.data.FuturesContractResolver.frontMonthShortCode("SI"),
            wsEndpoint = LseWsEndpoint.CME,
            contractLabel = com.example.data.FuturesContractResolver.frontMonthDisplayLabel("SI"),
            name = "Silver Futures",
            exchange = "COMEX",
            currency = "USD",
            decimals = 3,
            badgeStyle = BadgeStyle.SILVER_BARS,
            isFlagged = false,
        ),
        MarketSymbol(
            id = "GBPUSD",
            displayTicker = "GBPUSD",
            lseMarket = "forex",
            lseSymbol = "GBP_USD",
            wsSymbol = "GBP/USD",
            wsEndpoint = LseWsEndpoint.CHICAGO,
            contractLabel = "GBPUSD",
            name = "British Pound / U.S. Dollar",
            exchange = "FX",
            currency = "USD",
            decimals = 5,
            badgeStyle = BadgeStyle.FOREX_GB_US,
            isFlagged = false,
        ),
        MarketSymbol(
            id = "DXY",
            displayTicker = "DXY",
            lseMarket = "indices",
            lseSymbol = "DXY",
            wsSymbol = "DXY",
            wsEndpoint = LseWsEndpoint.DATA,
            contractLabel = "DXY",
            name = "U.S. Dollar Currency Index",
            exchange = "ICE",
            currency = "USD",
            decimals = 3,
            badgeStyle = BadgeStyle.DOLLAR_INDEX,
            isFlagged = false,
        ),
        MarketSymbol(
            id = "BTCUSD",
            displayTicker = "BTCUSD",
            lseMarket = "crypto",
            lseSymbol = "BTCUSDT",
            wsSymbol = "BTC/USD",
            wsEndpoint = LseWsEndpoint.LONDON,
            contractLabel = "BTCUSD",
            name = "Bitcoin / U.S. Dollar",
            exchange = "CRYPTO",
            currency = "USD",
            decimals = 2,
            badgeStyle = BadgeStyle.CRYPTO_BTC,
            isFlagged = false,
        ),
    )

    fun create(): List<WatchlistGroup> = listOf(
        WatchlistGroup(
            id = "default_watchlist",
            name = "Watchlist",
            symbols = defaultSymbols,
        )
    )
}

class MarketViewModel(application: Application) : AndroidViewModel(application) {

    private val apiKeyStore = ApiKeyStore(application)
    private val drawingStore = DrawingStore(application)
    private val repository = LseMarketRepository()
    private val realtimeClient = LseRealtimeClient()

    private val _uiState = MutableStateFlow(
        MarketUiState(
            apiKey = apiKeyStore.getApiKey(),
            requiresApiKeyOnboarding = !apiKeyStore.hasApiKey(),
            drawingsBySymbol = drawingStore.loadAllDrawings(),
            drawingDefaultsByTool = drawingStore.loadAllToolDefaults(),
            customTimeframes = drawingStore.loadCustomTimeframes(),
        )
    )
    val uiState: StateFlow<MarketUiState> = _uiState.asStateFlow()

    private val candleCache = mutableMapOf<String, List<CandlePoint>>()
    private val historicalLoadedKeys = mutableSetOf<String>()
    private val reachedHistoryStartKeys = mutableSetOf<String>()
    private val attemptedGapBackfills = mutableSetOf<String>()
    private val recentTicksBySymbol = mutableMapOf<String, ArrayDeque<RealtimeTick>>()
    private var chartLoadJob: Job? = null
    private var olderHistoryJob: Job? = null
    private var gapBackfillJob: Job? = null
    private var previewLoadJob: Job? = null
    private var searchJob: Job? = null
    private var catalogLoadJob: Job? = null
    private var marketDemandJob: Job? = null
    private var realtimeUpdateCounter = 0

    init {
        observeRealtimeFeed()
        startCountdownTicker()
        if (apiKeyStore.hasApiKey()) {
            startConnectedDataFlows()
        }
    }

    override fun onCleared() {
        realtimeClient.destroy()
        super.onCleared()
    }

    // ---- API Key Onboarding & Management ----

    fun verifyAndSaveApiKey(rawKey: String, skipVerification: Boolean = false) {
        val cleanKey = rawKey.trim()
        if (cleanKey.isEmpty()) {
            _uiState.update { it.copy(apiKeyError = "API key cannot be empty.") }
            return
        }

        if (skipVerification) {
            applyNewApiKey(cleanKey)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingApiKey = true, apiKeyError = null) }
            val result = repository.verifyApiKey(cleanKey)
            result.fold(
                onSuccess = {
                    applyNewApiKey(cleanKey)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isVerifyingApiKey = false,
                            apiKeyError = err.localizedMessage ?: "Verification failed. Check key or save anyway.",
                        )
                    }
                },
            )
        }
    }

    private fun applyNewApiKey(cleanKey: String) {
        apiKeyStore.saveApiKey(cleanKey)
        candleCache.clear()
        historicalLoadedKeys.clear()
        reachedHistoryStartKeys.clear()
        repository.clearSessionCaches()
        _uiState.update {
            it.copy(
                apiKey = cleanKey,
                requiresApiKeyOnboarding = false,
                isApiKeyDialogOpen = false,
                isVerifyingApiKey = false,
                apiKeyError = null,
                hasHistoricalData = false,
                isLoadingOlderHistory = false,
                chartError = null,
            )
        }
        startConnectedDataFlows()
    }

    fun openApiKeyDialog(open: Boolean) {
        _uiState.update {
            it.copy(
                isApiKeyDialogOpen = open,
                apiKeyError = null,
                isVerifyingApiKey = false,
            )
        }
    }

    private fun startConnectedDataFlows() {
        val state = _uiState.value
        if (state.apiKey.isBlank()) return
        attemptedGapBackfills.clear()
        // 1. Live WebSockets stream real-time Watchlist + Chart ticks immediately (0 REST quota used!)
        realtimeClient.connectAndSubscribe(state.apiKey, state.allUniqueSymbols)
        // 2. Immediately fetch active chart's historical candles (1-2 REST calls — never starved!)
        loadActiveChart(forceNetwork = true)
        // 3. Do NOT flood all 9 watchlist symbols with full REST exports on startup (preserves 60/min quota!)
        viewModelScope.launch {
            delay(900L)
            if (_uiState.value.activeTab == AppTab.WATCHLIST) {
                loadPreviewChart()
            }
        }
    }

    fun retryCatalogSync() {
        preloadFullSymbolCatalog(
            forceRefresh = true,
            priorityMarket = _uiState.value.searchMarketFilter,
        )
    }

    private fun preloadFullSymbolCatalog(
        forceRefresh: Boolean = false,
        priorityMarket: String = "all",
    ) {
        val key = _uiState.value.apiKey
        if (key.isBlank()) return
        if (catalogLoadJob?.isActive == true && !forceRefresh) return

        catalogLoadJob?.cancel()
        catalogLoadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCatalogLoading = true,
                    searchError = null,
                    catalogSyncStatus = "Syncing LSE Data 3.0 markets…",
                )
            }
            val result = repository.loadFullCatalogProgressive(
                apiKey = key,
                forceRefresh = forceRefresh,
                priorityMarket = priorityMarket,
                onProgress = { progress ->
                    val statusText = when {
                        progress.error != null -> progress.error
                        progress.totalMarkets > 0 && progress.loadedMarkets < progress.totalMarkets ->
                            "Syncing LSE markets (${progress.loadedMarkets}/${progress.totalMarkets}) · %,d symbols".format(progress.totalSymbols)
                        progress.totalSymbols > 0 ->
                            "%,d LSE symbols indexed".format(progress.totalSymbols)
                        else -> "Syncing LSE symbols…"
                    }
                    _uiState.update { state ->
                        state.copy(
                            catalogSymbolCount = progress.totalSymbols,
                            catalogSyncStatus = statusText,
                            searchError = progress.error ?: state.searchError,
                        )
                    }
                    if (_uiState.value.isSearchOpen) {
                        runLiveSymbolSearch(
                            query = _uiState.value.searchQuery,
                            marketFilter = _uiState.value.searchMarketFilter,
                            debounce = false,
                        )
                    }
                },
            )
            result.fold(
                onSuccess = { loaded ->
                    _uiState.update { state ->
                        state.copy(
                            isCatalogLoading = false,
                            catalogSymbolCount = loaded.size,
                            catalogSyncStatus = "%,d LSE symbols indexed".format(loaded.size),
                            searchError = null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            isCatalogLoading = false,
                            catalogSymbolCount = repository.getCachedCatalogCount(),
                            searchError = err.localizedMessage ?: "Catalog sync incomplete",
                        )
                    }
                },
            )
            if (_uiState.value.isSearchOpen) {
                runLiveSymbolSearch(
                    query = _uiState.value.searchQuery,
                    marketFilter = _uiState.value.searchMarketFilter,
                    debounce = false,
                )
            }
        }
    }

    // ---- Realtime WebSocket Handling ----

    private fun observeRealtimeFeed() {
        viewModelScope.launch {
            realtimeClient.connectionState.collect { conn ->
                _uiState.update { it.copy(wsConnectionState = conn) }
            }
        }
        viewModelScope.launch {
            realtimeClient.ticks.collect { tick ->
                handleIncomingRealtimeTick(tick)
            }
        }
    }

    private fun handleIncomingRealtimeTick(tick: RealtimeTick) {
        var triggeredAlert: PriceAlert? = null
        var pendingGapBackfill: Triple<MarketSymbol, ChartTimeframe, Pair<Long, Long>>? = null

        // Buffer recent ticks per symbol for instant seconds timeframes (1s/5s/15s/30s) & zero-gap HTF switching
        val matchingIds = _uiState.value.allUniqueSymbols
            .filter { matchesSymbol(it, tick.symbol) }
            .map { it.id }
        for (symId in matchingIds) {
            val deque = recentTicksBySymbol.getOrPut(symId) { ArrayDeque(512) }
            deque.addLast(tick)
            while (deque.size > 3000) {
                deque.removeFirst()
            }
        }

        _uiState.update { state ->
            // 1. Update Watchlist Quotes + tick flash direction
            val updatedLists = state.watchlists.map { list ->
                list.copy(
                    symbols = list.symbols.map { sym ->
                        if (matchesSymbol(sym, tick.symbol)) {
                            val prevPrice = sym.lastPrice
                            val direction = when {
                                prevPrice == null -> 0
                                tick.price > prevPrice -> 1
                                tick.price < prevPrice -> -1
                                else -> 0
                            }
                            val baseClose = sym.previousClose ?: sym.dayOpen ?: tick.price
                            val diff = tick.price - baseClose
                            val pct = if (baseClose != 0.0) (diff / baseClose) * 100.0 else 0.0
                            val high = sym.dayHigh?.let { maxOf(it, tick.price) } ?: tick.price
                            val low = sym.dayLow?.let { minOf(it, tick.price) } ?: tick.price
                            sym.copy(
                                lastPrice = tick.price,
                                bid = tick.bid ?: sym.bid,
                                ask = tick.ask ?: sym.ask,
                                dayHigh = high,
                                dayLow = low,
                                change = diff,
                                changePercent = pct,
                                lastTickDirection = direction,
                            )
                        } else {
                            sym
                        }
                    }
                )
            }

            // 2. Check active Price Alerts
            val updatedAlerts = state.alerts.map { alert ->
                if (!alert.isTriggered &&
                    (normalizeSymKey(alert.ticker) == normalizeSymKey(tick.symbol) ||
                        normalizeSymKey(alert.symbolId) == normalizeSymKey(tick.symbol) ||
                        com.example.data.FuturesContractResolver.rootSymbol(alert.ticker) ==
                        com.example.data.FuturesContractResolver.rootSymbol(tick.symbol))
                ) {
                    val hit = if (alert.triggerAbove) {
                        tick.price >= alert.targetPrice
                    } else {
                        tick.price <= alert.targetPrice
                    }
                    if (hit) {
                        val fired = alert.copy(isTriggered = true)
                        triggeredAlert = fired
                        fired
                    } else {
                        alert
                    }
                } else {
                    alert
                }
            }

            // 3. Smoothly merge tick into active chart candle (ZERO gap & flicker-free series.update!)
            val activeSym = state.selectedSymbol
            val matchesActive = matchesSymbol(activeSym, tick.symbol)

            var newCandles = state.chartCandles
            var newCandlesKey = state.chartCandlesKey
            var newRealtimePair = state.latestRealtimeBar
            var newHasHist = state.hasHistoricalData

            if (matchesActive) {
                val activeKey = state.activeChartKey
                val tf = state.activeTimeframe
                val baseCandles = if (state.chartCandlesKey == activeKey) state.chartCandles else emptyList()
                val durSec = tf.barDurationSeconds.toLong()
                val lastExisting = baseCandles.lastOrNull()
                val tickBucketSec = (tick.timestampSec / durSec) * durSec

                // If live tick opens a new bucket ahead of the latest REST candle on non-seconds timeframes,
                // immediately backfill missing bars (and finer 1m/15m intra-bar OHLCV for HTF forming candles!).
                if (!tf.isSecondsBased && lastExisting != null && tickBucketSec > lastExisting.timeSec) {
                    val backfillKey = "${activeKey}_${lastExisting.timeSec}_$tickBucketSec"
                    if (attemptedGapBackfills.add(backfillKey)) {
                        pendingGapBackfill = Triple(
                            activeSym,
                            tf,
                            lastExisting.timeSec to tick.timestampSec,
                        )
                    }
                }

                val merged = CandleSanitizer.mergeRealtimeTick(
                    existing = baseCandles,
                    tickPrice = tick.price,
                    tickVolume = tick.volume,
                    tickTimeSec = tick.timestampSec,
                    barDurationSec = tf.barDurationSeconds,
                    smoothContinuous = state.chartSettings.smoothContinuousCandles,
                )
                if (merged != null) {
                    newCandles = merged.first
                    newCandlesKey = activeKey
                    realtimeUpdateCounter += 1
                    newRealtimePair = realtimeUpdateCounter to merged.second
                    if (tf.isSecondsBased && newCandles.isNotEmpty()) {
                        newHasHist = true
                    }
                    if (historicalLoadedKeys.contains(activeKey)) {
                        candleCache[activeKey] = newCandles
                    }
                }
            }

            state.copy(
                watchlists = updatedLists,
                alerts = updatedAlerts,
                triggeredAlertBanner = triggeredAlert ?: state.triggeredAlertBanner,
                chartCandles = newCandles,
                chartCandlesKey = newCandlesKey,
                latestRealtimeBar = newRealtimePair,
                hasHistoricalData = newHasHist,
            )
        }

        // If a gap existed between the last REST bar and live WS tick (or an HTF candle needs intra-bar history),
        // fetch missing bars and splice cleanly without moving the viewport or losing live ticks!
        pendingGapBackfill?.let { (sym, tf, range) ->
            triggerGapBackfill(sym, tf, range.first, range.second)
        }
    }

    private fun triggerGapBackfill(
        symbol: MarketSymbol,
        timeframe: ChartTimeframe,
        fromTimeSec: Long,
        toTimeSec: Long,
    ) {
        val key = _uiState.value.apiKey
        if (key.isBlank() || timeframe.isSecondsBased) return

        gapBackfillJob?.cancel()
        gapBackfillJob = viewModelScope.launch {
            val missing = repository.fetchGapBackfill(
                apiKey = key,
                symbol = symbol,
                timeframe = timeframe,
                fromTimeSec = fromTimeSec,
                toTimeSec = toTimeSec,
            )
            if (missing.isEmpty()) return@launch

            _uiState.update { state ->
                if (state.selectedSymbol.id != symbol.id || state.activeTimeframe != timeframe) {
                    return@update state
                }
                val withMissing = CandleSanitizer.mergeHistoricalWithLiveTail(
                    historical = state.chartCandles.filter { it.timeSec <= fromTimeSec } + missing,
                    existingWithLive = state.chartCandles,
                    barDurationSec = timeframe.barDurationSeconds,
                    smoothContinuous = state.chartSettings.smoothContinuousCandles,
                )
                val buffered = recentTicksBySymbol[symbol.id]?.toList().orEmpty()
                val finalCandles = CandleSanitizer.foldBufferedTicks(
                    baseCandles = withMissing,
                    ticks = buffered,
                    barDurationSec = timeframe.barDurationSeconds,
                    smoothContinuous = state.chartSettings.smoothContinuousCandles,
                )
                if (finalCandles == state.chartCandles) return@update state
                val cacheKey = "${symbol.id}_${timeframe.name}"
                candleCache[cacheKey] = finalCandles
                state.copy(
                    chartCandles = finalCandles,
                    seriesUpdateEvent = SeriesUpdateEvent(
                        version = state.seriesUpdateEvent.version + 1,
                        prependedCount = 0,
                        isReset = false,
                    ),
                    latestRealtimeBar = null,
                )
            }
        }
    }

    private fun matchesSymbol(sym: MarketSymbol, incomingRaw: String): Boolean {
        val incomingNorm = normalizeSymKey(incomingRaw)
        if (incomingNorm.isEmpty()) return false
        if (normalizeSymKey(sym.wsSymbol) == incomingNorm ||
            normalizeSymKey(sym.lseSymbol) == incomingNorm ||
            normalizeSymKey(sym.displayTicker) == incomingNorm ||
            normalizeSymKey(sym.contractLabel) == incomingNorm
        ) {
            return true
        }
        if (sym.isFutures) {
            val symRoot = com.example.data.FuturesContractResolver.rootSymbol(sym.lseSymbol)
            val tickRoot = com.example.data.FuturesContractResolver.rootSymbol(incomingRaw)
            if (symRoot.isNotEmpty() && symRoot == tickRoot) return true
        }
        return false
    }

    private fun normalizeSymKey(raw: String): String =
        raw.uppercase()
            .replace("/", "")
            .replace("-", "")
            .replace("_", "")
            .replace("1!", "")
            .replace(".F", "")
            .replace("=F", "")
            .trim()

    private fun startCountdownTicker() {
        viewModelScope.launch {
            while (isActive) {
                val tf = _uiState.value.activeTimeframe
                val nowSec = System.currentTimeMillis() / 1000L
                val dur = tf.barDurationSeconds.toLong()
                val remaining = (dur - (nowSec % dur)).coerceAtLeast(0L)
                val formatted = if (remaining >= 3600L) {
                    val h = remaining / 3600L
                    val m = (remaining % 3600L) / 60L
                    val s = remaining % 60L
                    "%02d:%02d:%02d".format(h, m, s)
                } else {
                    val m = remaining / 60L
                    val s = remaining % 60L
                    "%02d:%02d".format(m, s)
                }
                _uiState.update { it.copy(barCountdownText = formatted) }
                delay(1000L)
            }
        }
    }

    // ---- Navigation & Selection ----

    fun selectTab(tab: AppTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                isFullscreen = if (tab == AppTab.WATCHLIST) false else it.isFullscreen,
            )
        }
        if (tab == AppTab.CHART && _uiState.value.chartCandles.isEmpty() && _uiState.value.apiKey.isNotBlank()) {
            loadActiveChart(forceNetwork = true)
        }
    }

    fun selectSymbolFromWatchlist(symbolId: String, openChartImmediately: Boolean) {
        val changed = _uiState.value.selectedSymbolId != symbolId
        _uiState.update {
            it.copy(
                selectedSymbolId = symbolId,
                activeTab = if (openChartImmediately) AppTab.CHART else it.activeTab,
                hoveredCandle = null,
                selectedDrawingId = if (changed) null else it.selectedDrawingId,
                editingDrawingId = if (changed) null else it.editingDrawingId,
            )
        }
        if (changed) {
            loadActiveChart(forceNetwork = false)
            loadPreviewChart()
        } else if (openChartImmediately && _uiState.value.chartCandles.isEmpty()) {
            loadActiveChart(forceNetwork = true)
        }
    }

    fun selectSymbolInChart(symbolId: String) {
        if (_uiState.value.selectedSymbolId == symbolId) return
        _uiState.update {
            it.copy(
                selectedSymbolId = symbolId,
                hoveredCandle = null,
                selectedDrawingId = null,
                editingDrawingId = null,
            )
        }
        loadActiveChart(forceNetwork = false)
        loadPreviewChart()
    }

    fun selectTimeframe(timeframe: ChartTimeframe) {
        if (_uiState.value.activeTimeframe == timeframe) return
        _uiState.update {
            it.copy(
                activeTimeframe = timeframe,
                hoveredCandle = null,
                isLoadingOlderHistory = false,
            )
        }
        loadActiveChart(forceNetwork = false)
    }

    fun addCustomTimeframe(value: Int, unit: TimeframeUnit) {
        val clamped = when (unit) {
            TimeframeUnit.SECONDS -> value.coerceIn(1, 59)
            TimeframeUnit.MINUTES -> value.coerceIn(1, 1440)
            TimeframeUnit.HOURS -> value.coerceIn(1, 24)
            TimeframeUnit.DAYS -> value.coerceIn(1, 365)
            TimeframeUnit.WEEKS -> value.coerceIn(1, 52)
            TimeframeUnit.MONTHS -> value.coerceIn(1, 12)
        }
        val candidate = ChartTimeframe(value = clamped, unit = unit, isCustom = true)
        val existingDefault = ChartTimeframe.defaultTimeframes.firstOrNull { it.id == candidate.id }
        if (existingDefault != null) {
            selectTimeframe(existingDefault)
            return
        }
        var updatedCustomList: List<ChartTimeframe>? = null
        _uiState.update { state ->
            val nextCustom = (state.customTimeframes.filterNot { it.id == candidate.id } + candidate).sorted()
            updatedCustomList = nextCustom
            state.copy(
                customTimeframes = nextCustom,
                activeTimeframe = candidate,
                hoveredCandle = null,
                isLoadingOlderHistory = false,
            )
        }
        updatedCustomList?.let { drawingStore.saveCustomTimeframes(it) }
        loadActiveChart(forceNetwork = false)
    }

    fun removeCustomTimeframe(timeframe: ChartTimeframe) {
        if (!timeframe.isCustom) return
        var updatedCustomList: List<ChartTimeframe>? = null
        var needReload = false
        _uiState.update { state ->
            val nextCustom = state.customTimeframes.filterNot { it.id == timeframe.id }
            updatedCustomList = nextCustom
            val nextActive = if (state.activeTimeframe.id == timeframe.id) {
                needReload = true
                ChartTimeframe.M1
            } else {
                state.activeTimeframe
            }
            state.copy(
                customTimeframes = nextCustom,
                activeTimeframe = nextActive,
                hoveredCandle = if (needReload) null else state.hoveredCandle,
            )
        }
        updatedCustomList?.let { drawingStore.saveCustomTimeframes(it) }
        if (needReload) {
            loadActiveChart(forceNetwork = false)
        }
    }

    fun selectPreviewRange(range: PreviewRange) {
        if (_uiState.value.previewRange == range) return
        _uiState.update { it.copy(previewRange = range) }
        loadPreviewChart()
    }

    // ---- Historical Data Loading (LSE Data 3.0) ----

    fun refreshAllQuotes(silent: Boolean = false) {
        val key = _uiState.value.apiKey
        if (key.isBlank()) return

        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isRefreshingQuotes = true) }
            }
            val symbols = _uiState.value.activeWatchlist.symbols
            val updates = mutableMapOf<String, com.example.data.CandleSeriesResult?>()
            // Polite sequential lightweight 1-call /v3/preview fetches so we never hit 60 req/min!
            for (sym in symbols) {
                val res = repository.fetchQuickQuotePreview(apiKey = key, symbol = sym)
                updates[sym.id] = res.getOrNull()
                delay(140L)
            }

            _uiState.update { state ->
                val updatedLists = state.watchlists.map { list ->
                    list.copy(
                        symbols = list.symbols.map { sym ->
                            val data = updates[sym.id]
                            if (data != null && data.lastPrice != null) {
                                val prev = data.previousClose ?: sym.previousClose ?: data.lastPrice
                                val diff = data.lastPrice - prev
                                val pct = if (prev != 0.0) (diff / prev) * 100.0 else 0.0
                                sym.copy(
                                    lastPrice = data.lastPrice,
                                    previousClose = prev,
                                    dayOpen = data.dayOpen ?: sym.dayOpen,
                                    dayHigh = data.dayHigh ?: sym.dayHigh,
                                    dayLow = data.dayLow ?: sym.dayLow,
                                    change = diff,
                                    changePercent = pct,
                                    isQuoteLoading = false,
                                )
                            } else {
                                sym.copy(isQuoteLoading = false)
                            }
                        }
                    )
                }
                state.copy(
                    watchlists = updatedLists,
                    isRefreshingQuotes = false,
                )
            }
        }
    }

    fun loadActiveChart(forceNetwork: Boolean = false) {
        val state = _uiState.value
        val key = state.apiKey
        if (key.isBlank()) return

        val symbol = state.selectedSymbol
        val tf = state.activeTimeframe
        val cacheKey = "${symbol.id}_${tf.name}"

        if (forceNetwork) {
            reachedHistoryStartKeys.remove(cacheKey)
        }

        // Seconds-based timeframes (1s, 5s, 15s, 30s, custom seconds) build live from buffered WebSocket ticks!
        if (tf.isSecondsBased) {
            chartLoadJob?.cancel()
            olderHistoryJob?.cancel()
            val bufferedTicks = recentTicksBySymbol[symbol.id]?.toList().orEmpty()
            val tickCandles = CandleSanitizer.aggregateTicksToCandles(
                ticks = bufferedTicks,
                barDurationSec = tf.barDurationSeconds,
                smoothContinuous = state.chartSettings.smoothContinuousCandles,
            )
            val fallbackSeed = if (tickCandles.isEmpty() && symbol.lastPrice != null) {
                val nowSec = System.currentTimeMillis() / 1000L
                val bucket = (nowSec / tf.barDurationSeconds.toLong()) * tf.barDurationSeconds.toLong()
                val p = symbol.lastPrice.toFloat()
                listOf(CandlePoint(bucket, p, p, p, p, 0f))
            } else {
                tickCandles
            }
            _uiState.update {
                it.copy(
                    chartCandles = fallbackSeed,
                    chartCandlesKey = cacheKey,
                    seriesUpdateEvent = SeriesUpdateEvent(
                        version = it.seriesUpdateEvent.version + 1,
                        prependedCount = 0,
                        isReset = true,
                    ),
                    latestRealtimeBar = null,
                    hasHistoricalData = fallbackSeed.isNotEmpty(),
                    isChartLoading = false,
                    isLoadingOlderHistory = false,
                    chartError = null,
                )
            }
            return
        }

        val hasCachedHistory = historicalLoadedKeys.contains(cacheKey) && !candleCache[cacheKey].isNullOrEmpty()

        if (!forceNetwork && hasCachedHistory) {
            val cached = candleCache[cacheKey].orEmpty()
            val bufferedTicks = recentTicksBySymbol[symbol.id]?.toList().orEmpty()
            val withLiveTicks = CandleSanitizer.foldBufferedTicks(
                baseCandles = cached,
                ticks = bufferedTicks,
                barDurationSec = tf.barDurationSeconds,
                smoothContinuous = state.chartSettings.smoothContinuousCandles,
            )
            candleCache[cacheKey] = withLiveTicks
            _uiState.update {
                it.copy(
                    chartCandles = withLiveTicks,
                    chartCandlesKey = cacheKey,
                    seriesUpdateEvent = SeriesUpdateEvent(
                        version = it.seriesUpdateEvent.version + 1,
                        prependedCount = 0,
                        isReset = true,
                    ),
                    latestRealtimeBar = null,
                    hasHistoricalData = withLiveTicks.size >= 2,
                    isChartLoading = false,
                    isLoadingOlderHistory = false,
                    chartError = null,
                )
            }
            return
        }

        chartLoadJob?.cancel()
        olderHistoryJob?.cancel()
        chartLoadJob = viewModelScope.launch {
            _uiState.update {
                val preserveExisting = it.chartCandlesKey == cacheKey
                it.copy(
                    chartCandles = if (preserveExisting) it.chartCandles else emptyList(),
                    chartCandlesKey = cacheKey,
                    latestRealtimeBar = null,
                    hasHistoricalData = if (preserveExisting) it.hasHistoricalData else false,
                    isChartLoading = true,
                    isLoadingOlderHistory = false,
                    chartError = null,
                )
            }
            val result = repository.fetchCandles(
                apiKey = key,
                symbol = symbol,
                timeframe = tf,
                smoothContinuous = _uiState.value.chartSettings.smoothContinuousCandles,
            )
            result.fold(
                onSuccess = { series ->
                    val mergedCandles = if (series.candles.isNotEmpty()) {
                        val currentState = _uiState.value
                        val existingForActive = if (currentState.chartCandlesKey == cacheKey) {
                            currentState.chartCandles
                        } else {
                            emptyList()
                        }
                        val withExistingTail = CandleSanitizer.mergeHistoricalWithLiveTail(
                            historical = series.candles,
                            existingWithLive = existingForActive,
                            barDurationSec = tf.barDurationSeconds,
                            smoothContinuous = currentState.chartSettings.smoothContinuousCandles,
                        )
                        val bufferedTicks = recentTicksBySymbol[symbol.id]?.toList().orEmpty()
                        CandleSanitizer.foldBufferedTicks(
                            baseCandles = withExistingTail,
                            ticks = bufferedTicks,
                            barDurationSec = tf.barDurationSeconds,
                            smoothContinuous = currentState.chartSettings.smoothContinuousCandles,
                        )
                    } else {
                        emptyList()
                    }
                    if (mergedCandles.isNotEmpty()) {
                        candleCache[cacheKey] = mergedCandles
                        historicalLoadedKeys.add(cacheKey)
                    }
                    val latestPrice = mergedCandles.lastOrNull()?.close?.toDouble() ?: series.lastPrice
                    updateSymbolQuoteFromSeries(
                        symbol.id,
                        latestPrice,
                        series.previousClose,
                        series.dayOpen,
                        series.dayHigh,
                        series.dayLow,
                    )
                    _uiState.update {
                        if (it.activeChartKey != cacheKey) return@update it
                        it.copy(
                            chartCandles = mergedCandles,
                            chartCandlesKey = cacheKey,
                            seriesUpdateEvent = SeriesUpdateEvent(
                                version = it.seriesUpdateEvent.version + 1,
                                prependedCount = 0,
                                isReset = true,
                            ),
                            latestRealtimeBar = null,
                            hasHistoricalData = mergedCandles.isNotEmpty(),
                            isChartLoading = false,
                            chartError = if (mergedCandles.isEmpty()) {
                                "No LSE historical data returned for ${symbol.displayTicker} (${tf.label})"
                            } else {
                                null
                            },
                        )
                    }
                },
                onFailure = { error ->
                    val hasHist = historicalLoadedKeys.contains(cacheKey) && !candleCache[cacheKey].isNullOrEmpty()
                    _uiState.update {
                        if (it.activeChartKey != cacheKey) return@update it
                        val liveCandles = if (it.chartCandlesKey == cacheKey) it.chartCandles else emptyList()
                        it.copy(
                            chartCandles = if (hasHist) candleCache[cacheKey].orEmpty() else liveCandles,
                            chartCandlesKey = cacheKey,
                            hasHistoricalData = hasHist,
                            isChartLoading = false,
                            chartError = if (hasHist) null else (error.localizedMessage ?: "Historical data error"),
                        )
                    }
                },
            )
        }
    }

    /**
     * Infinite Scroll-Back Pagination: called automatically when user pans near the left edge
     * of loaded bars. Fetches an older LSE `/v3/export` window, prepends strictly older candles,
     * and emits a viewport-preserving [SeriesUpdateEvent] (isReset = false, prependedCount = N)
     * so Lightweight Charts shifts VisibleLogicalRange by +N without moving or resetting the view!
     */
    fun loadOlderHistoricalData() {
        val state = _uiState.value
        val key = state.apiKey
        if (key.isBlank()) return
        if (state.isChartLoading || state.isLoadingOlderHistory) return
        if (olderHistoryJob?.isActive == true) return

        val symbol = state.selectedSymbol
        val tf = state.activeTimeframe
        if (tf.isSecondsBased) return

        val cacheKey = state.activeChartKey
        if (reachedHistoryStartKeys.contains(cacheKey)) return

        val currentCandles = state.chartCandles
        val oldestTimeSec = currentCandles.firstOrNull()?.timeSec ?: return

        olderHistoryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlderHistory = true) }
            val result = repository.fetchOlderCandlesBefore(
                apiKey = key,
                symbol = symbol,
                timeframe = tf,
                oldestTimeSec = oldestTimeSec,
                smoothContinuous = state.chartSettings.smoothContinuousCandles,
            )
            result.fold(
                onSuccess = { olderBars ->
                    if (olderBars.isEmpty()) {
                        reachedHistoryStartKeys.add(cacheKey)
                        _uiState.update { it.copy(isLoadingOlderHistory = false) }
                        return@fold
                    }
                    _uiState.update { latest ->
                        if (latest.activeChartKey != cacheKey) {
                            return@update latest.copy(isLoadingOlderHistory = false)
                        }
                        val (merged, prependedCount) = CandleSanitizer.prependOlderHistory(
                            olderBars = olderBars,
                            existingBars = latest.chartCandles,
                            barDurationSec = tf.barDurationSeconds,
                            smoothContinuous = latest.chartSettings.smoothContinuousCandles,
                        )
                        if (prependedCount <= 0) {
                            reachedHistoryStartKeys.add(cacheKey)
                            return@update latest.copy(isLoadingOlderHistory = false)
                        }
                        candleCache[cacheKey] = merged
                        latest.copy(
                            chartCandles = merged,
                            seriesUpdateEvent = SeriesUpdateEvent(
                                version = latest.seriesUpdateEvent.version + 1,
                                prependedCount = prependedCount,
                                isReset = false,
                            ),
                            isLoadingOlderHistory = false,
                        )
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingOlderHistory = false) }
                },
            )
        }
    }

    private fun loadPreviewChart() {
        val state = _uiState.value
        val key = state.apiKey
        if (key.isBlank()) return

        val symbol = state.selectedSymbol
        val range = state.previewRange
        val cacheKey = "preview_${symbol.id}_${range.name}"

        val cached = candleCache[cacheKey]
        if (!cached.isNullOrEmpty()) {
            _uiState.update { it.copy(previewCandles = cached, isPreviewLoading = false) }
        }

        previewLoadJob?.cancel()
        previewLoadJob = viewModelScope.launch {
            if (cached.isNullOrEmpty()) {
                _uiState.update { it.copy(isPreviewLoading = true) }
            }
            val result = repository.fetchRangeCandles(
                apiKey = key,
                symbol = symbol,
                lseInterval = range.lseInterval,
                lookbackDays = range.lookbackDays,
                smoothContinuous = _uiState.value.chartSettings.smoothContinuousCandles,
            )
            result.fold(
                onSuccess = { series ->
                    if (series.candles.isNotEmpty()) {
                        candleCache[cacheKey] = series.candles
                    }
                    updateSymbolQuoteFromSeries(
                        symbol.id,
                        series.lastPrice,
                        series.previousClose,
                        series.dayOpen,
                        series.dayHigh,
                        series.dayLow,
                    )
                    _uiState.update {
                        it.copy(previewCandles = series.candles, isPreviewLoading = false)
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isPreviewLoading = false) }
                },
            )
        }
    }

    private fun updateSymbolQuoteFromSeries(
        symbolId: String,
        lastPrice: Double?,
        previousClose: Double?,
        dayOpen: Double?,
        dayHigh: Double?,
        dayLow: Double?,
    ) {
        if (lastPrice == null) return
        _uiState.update { state ->
            val updatedLists = state.watchlists.map { list ->
                list.copy(
                    symbols = list.symbols.map { sym ->
                        if (sym.id == symbolId) {
                            val prev = previousClose ?: sym.previousClose ?: lastPrice
                            val diff = lastPrice - prev
                            val pct = if (prev != 0.0) (diff / prev) * 100.0 else 0.0
                            sym.copy(
                                lastPrice = lastPrice,
                                previousClose = prev,
                                dayOpen = dayOpen ?: sym.dayOpen,
                                dayHigh = dayHigh ?: sym.dayHigh,
                                dayLow = dayLow ?: sym.dayLow,
                                change = diff,
                                changePercent = pct,
                            )
                        } else {
                            sym
                        }
                    }
                )
            }
            state.copy(watchlists = updatedLists)
        }
    }

    // ---- Crosshair Floating Tooltip ----

    fun updateHoveredCandle(timeSec: Long?) {
        if (timeSec == null) {
            if (_uiState.value.hoveredCandle != null) {
                _uiState.update { it.copy(hoveredCandle = null) }
            }
            return
        }
        val candles = _uiState.value.chartCandles
        if (candles.isEmpty()) return
        val idx = candles.indexOfFirst { it.timeSec == timeSec }
            .takeIf { it >= 0 }
            ?: candles.indices.minByOrNull { kotlin.math.abs(candles[it].timeSec - timeSec) }
            ?: return
        publishHoveredCandleIndex(candles, idx, null, null)
    }

    fun updateHoveredCandleByScrub(timeSec: Long?, xFrac: Float?, yFrac: Float?) {
        if (xFrac == null && timeSec == null) {
            dismissHoveredCandle()
            return
        }
        val candles = _uiState.value.chartCandles
        if (candles.isEmpty()) return
        val globalIdx = if (timeSec != null) {
            candles.indices.minByOrNull { kotlin.math.abs(candles[it].timeSec - timeSec) } ?: return
        } else {
            val visibleWindow = if (candles.size > 120) candles.takeLast(120) else candles
            val idxInWindow = ((xFrac ?: 0.5f).coerceIn(0f, 1f) * (visibleWindow.size - 1)).toInt()
                .coerceIn(0, visibleWindow.lastIndex)
            (candles.size - visibleWindow.size) + idxInWindow
        }
        publishHoveredCandleIndex(candles, globalIdx, xFrac?.coerceIn(0f, 1f), yFrac?.coerceIn(0f, 1f))
    }

    fun dismissHoveredCandle() {
        if (_uiState.value.hoveredCandle != null) {
            _uiState.update { it.copy(hoveredCandle = null) }
        }
    }

    private fun publishHoveredCandleIndex(
        candles: List<CandlePoint>,
        idx: Int,
        touchXFrac: Float?,
        touchYFrac: Float?,
    ) {
        val bar = candles[idx]
        val prevClose = if (idx > 0) candles[idx - 1].close else bar.open
        val diff = bar.close - prevClose
        val pct = if (prevClose != 0f) (diff / prevClose) * 100f else 0f
        _uiState.update {
            it.copy(
                hoveredCandle = HoveredCandleInfo(
                    timeSec = bar.timeSec,
                    open = bar.open,
                    high = bar.high,
                    low = bar.low,
                    close = bar.close,
                    volume = bar.volume,
                    change = diff,
                    changePercent = pct,
                    touchXFrac = touchXFrac,
                    touchYFrac = touchYFrac,
                )
            )
        }
    }

    // ---- Drawing Tools (Persisted Locally Per Ticker) ----

    fun selectDrawingTool(tool: DrawingTool) {
        _uiState.update { state ->
            val savedDefaults = state.drawingDefaultsByTool[tool]
            state.copy(
                activeDrawingTool = tool,
                activeDrawingColor = savedDefaults?.colorHex ?: state.activeDrawingColor,
                activeDrawingStrokeWidth = savedDefaults?.strokeWidth ?: state.activeDrawingStrokeWidth,
                selectedDrawingId = if (tool != DrawingTool.CURSOR) null else state.selectedDrawingId,
                hoveredCandle = if (tool != DrawingTool.CROSSHAIR && tool != DrawingTool.CURSOR) null else state.hoveredCandle,
            )
        }
    }

    fun cycleMagnetMode() {
        _uiState.update { state ->
            val next = when (state.magnetMode) {
                MagnetMode.OFF -> MagnetMode.WEAK
                MagnetMode.WEAK -> MagnetMode.STRONG
                MagnetMode.STRONG -> MagnetMode.OFF
            }
            state.copy(magnetMode = next)
        }
    }

    fun toggleTrendlineAngleLock() {
        _uiState.update { it.copy(isTrendlineAngleLocked = !it.isTrendlineAngleLocked) }
    }

    fun selectDrawingColor(colorHex: Long) {
        var toolToSave: DrawingTool? = null
        var defaultsToSave: DrawingStyleDefaults? = null
        _uiState.update { state ->
            val tool = state.activeDrawingTool
            val updatedDefaultsMap = if (tool != DrawingTool.CURSOR && tool != DrawingTool.CROSSHAIR) {
                val base = state.drawingDefaultsByTool[tool] ?: DrawingStyleDefaults(
                    colorHex = colorHex,
                    fillColorHex = colorHex,
                    strokeWidth = state.activeDrawingStrokeWidth,
                )
                val nextDef = base.copy(
                    colorHex = colorHex,
                    fillColorHex = if (tool == DrawingTool.RECTANGLE) base.fillColorHex else colorHex,
                )
                toolToSave = tool
                defaultsToSave = nextDef
                state.drawingDefaultsByTool + (tool to nextDef)
            } else {
                state.drawingDefaultsByTool
            }
            state.copy(
                activeDrawingColor = colorHex,
                drawingDefaultsByTool = updatedDefaultsMap,
            )
        }
        if (toolToSave != null && defaultsToSave != null) {
            drawingStore.saveToolDefaults(toolToSave!!, defaultsToSave!!)
        }
    }

    fun cycleDrawingStrokeWidth() {
        var toolToSave: DrawingTool? = null
        var defaultsToSave: DrawingStyleDefaults? = null
        _uiState.update { state ->
            val next = when {
                state.activeDrawingStrokeWidth < 1.5f -> 2f
                state.activeDrawingStrokeWidth < 2.5f -> 3f
                state.activeDrawingStrokeWidth < 3.5f -> 4f
                else -> 1f
            }
            val tool = state.activeDrawingTool
            val updatedDefaultsMap = if (tool != DrawingTool.CURSOR && tool != DrawingTool.CROSSHAIR) {
                val base = state.drawingDefaultsByTool[tool] ?: DrawingStyleDefaults(
                    colorHex = state.activeDrawingColor,
                    fillColorHex = state.activeDrawingColor,
                    strokeWidth = next,
                )
                val nextDef = base.copy(strokeWidth = next)
                toolToSave = tool
                defaultsToSave = nextDef
                state.drawingDefaultsByTool + (tool to nextDef)
            } else {
                state.drawingDefaultsByTool
            }
            state.copy(
                activeDrawingStrokeWidth = next,
                drawingDefaultsByTool = updatedDefaultsMap,
            )
        }
        if (toolToSave != null && defaultsToSave != null) {
            drawingStore.saveToolDefaults(toolToSave!!, defaultsToSave!!)
        }
    }

    fun toggleDrawingToolbarVisible() {
        _uiState.update {
            val next = !it.isDrawingToolbarVisible
            it.copy(
                isDrawingToolbarVisible = next,
                activeDrawingTool = if (!next) DrawingTool.CURSOR else it.activeDrawingTool,
            )
        }
    }

    fun toggleDrawingsVisible() {
        _uiState.update {
            val next = !it.areDrawingsVisible
            it.copy(
                areDrawingsVisible = next,
                selectedDrawingId = if (!next) null else it.selectedDrawingId,
            )
        }
    }

    fun selectDrawing(drawingId: String?) {
        _uiState.update { it.copy(selectedDrawingId = drawingId) }
    }

    fun openDrawingSettings(drawingId: String, initialTab: Int = 0) {
        _uiState.update {
            it.copy(
                selectedDrawingId = drawingId,
                editingDrawingId = drawingId,
                editingDrawingInitialTab = initialTab,
            )
        }
    }

    fun closeDrawingSettings() {
        _uiState.update { it.copy(editingDrawingId = null) }
    }

    fun addDrawing(drawing: ChartDrawing) {
        var persistedTicker: String? = null
        var persistedList: List<ChartDrawing>? = null
        val defaults = drawing.toStyleDefaults()
        _uiState.update { state ->
            val tickerKey = state.selectedSymbol.id
            val updated = state.drawingsBySymbol[tickerKey].orEmpty() + drawing
            persistedTicker = tickerKey
            persistedList = updated
            state.copy(
                drawingsBySymbol = state.drawingsBySymbol + (tickerKey to updated),
                drawingDefaultsByTool = state.drawingDefaultsByTool + (drawing.tool to defaults),
                redoStackBySymbol = state.redoStackBySymbol + (tickerKey to emptyList()),
                // Keep BRUSH active for multi-stroke sketching; auto-return to CURSOR & select structured drawing
                activeDrawingTool = if (drawing.tool == DrawingTool.BRUSH) DrawingTool.BRUSH else DrawingTool.CURSOR,
                selectedDrawingId = if (drawing.tool == DrawingTool.BRUSH) null else drawing.id,
            )
        }
        if (persistedTicker != null && persistedList != null) {
            drawingStore.saveDrawingsForTicker(persistedTicker!!, persistedList!!)
        }
        drawingStore.saveToolDefaults(drawing.tool, defaults)
    }

    fun updateDrawingLive(updatedDrawing: ChartDrawing) {
        _uiState.update { state ->
            val tickerKey = state.selectedSymbol.id
            val current = state.drawingsBySymbol[tickerKey].orEmpty()
            val updated = current.map { if (it.id == updatedDrawing.id) updatedDrawing else it }
            state.copy(drawingsBySymbol = state.drawingsBySymbol + (tickerKey to updated))
        }
    }

    fun commitDrawingUpdate(updatedDrawing: ChartDrawing, closeDialog: Boolean = false) {
        var persistedTicker: String? = null
        var persistedList: List<ChartDrawing>? = null
        val rememberedDefaults = updatedDrawing.toStyleDefaults()
        _uiState.update { state ->
            val tickerKey = state.selectedSymbol.id
            val current = state.drawingsBySymbol[tickerKey].orEmpty()
            val updated = current.map { if (it.id == updatedDrawing.id) updatedDrawing else it }
            persistedTicker = tickerKey
            persistedList = updated
            state.copy(
                drawingsBySymbol = state.drawingsBySymbol + (tickerKey to updated),
                drawingDefaultsByTool = state.drawingDefaultsByTool + (updatedDrawing.tool to rememberedDefaults),
                activeDrawingColor = if (state.activeDrawingTool == updatedDrawing.tool) {
                    rememberedDefaults.colorHex
                } else {
                    state.activeDrawingColor
                },
                activeDrawingStrokeWidth = if (state.activeDrawingTool == updatedDrawing.tool) {
                    rememberedDefaults.strokeWidth
                } else {
                    state.activeDrawingStrokeWidth
                },
                editingDrawingId = if (closeDialog) null else state.editingDrawingId,
            )
        }
        if (persistedTicker != null && persistedList != null) {
            drawingStore.saveDrawingsForTicker(persistedTicker!!, persistedList!!)
        }
        drawingStore.saveToolDefaults(updatedDrawing.tool, rememberedDefaults)
    }

    fun updateSelectedDrawingColor(colorHex: Long) {
        val sel = _uiState.value.selectedDrawing ?: return
        val updated = if (sel.tool == DrawingTool.RECTANGLE) {
            sel.copy(colorHex = colorHex, fillColorHex = colorHex)
        } else {
            sel.copy(colorHex = colorHex)
        }
        commitDrawingUpdate(updated)
    }

    fun cycleSelectedDrawingWidth() {
        val sel = _uiState.value.selectedDrawing ?: return
        val nextW = when {
            sel.strokeWidth < 1.5f -> 2f
            sel.strokeWidth < 2.5f -> 3f
            sel.strokeWidth < 3.5f -> 4f
            else -> 1f
        }
        commitDrawingUpdate(sel.copy(strokeWidth = nextW))
    }

    fun cycleSelectedDrawingLineStyle() {
        val sel = _uiState.value.selectedDrawing ?: return
        val nextStyle = when (sel.lineStyle) {
            ChartLineStyle.SOLID -> ChartLineStyle.DASHED
            ChartLineStyle.DASHED -> ChartLineStyle.DOTTED
            ChartLineStyle.DOTTED -> ChartLineStyle.SOLID
        }
        commitDrawingUpdate(sel.copy(lineStyle = nextStyle))
    }

    fun toggleLockSelectedDrawing() {
        val sel = _uiState.value.selectedDrawing ?: return
        commitDrawingUpdate(sel.copy(isLocked = !sel.isLocked))
    }

    fun deleteSelectedDrawing() {
        val sel = _uiState.value.selectedDrawing ?: return
        var persistedTicker: String? = null
        var persistedList: List<ChartDrawing>? = null
        _uiState.update { state ->
            val tickerKey = state.selectedSymbol.id
            val current = state.drawingsBySymbol[tickerKey].orEmpty()
            val updated = current.filterNot { it.id == sel.id }
            val redo = state.redoStackBySymbol[tickerKey].orEmpty() + sel
            persistedTicker = tickerKey
            persistedList = updated
            state.copy(
                drawingsBySymbol = state.drawingsBySymbol + (tickerKey to updated),
                redoStackBySymbol = state.redoStackBySymbol + (tickerKey to redo),
                selectedDrawingId = null,
                editingDrawingId = if (state.editingDrawingId == sel.id) null else state.editingDrawingId,
            )
        }
        if (persistedTicker != null && persistedList != null) {
            drawingStore.saveDrawingsForTicker(persistedTicker!!, persistedList!!)
        }
    }

    fun undoDrawing() {
        var persistedTicker: String? = null
        var persistedList: List<ChartDrawing>? = null
        _uiState.update { state ->
            val tickerKey = state.selectedSymbol.id
            val current = state.drawingsBySymbol[tickerKey].orEmpty()
            if (current.isEmpty()) return@update state
            val removed = current.last()
            val updated = current.dropLast(1)
            val redo = state.redoStackBySymbol[tickerKey].orEmpty() + removed
            persistedTicker = tickerKey
            persistedList = updated
            state.copy(
                drawingsBySymbol = state.drawingsBySymbol + (tickerKey to updated),
                redoStackBySymbol = state.redoStackBySymbol + (tickerKey to redo),
                selectedDrawingId = if (state.selectedDrawingId == removed.id) null else state.selectedDrawingId,
            )
        }
        if (persistedTicker != null && persistedList != null) {
            drawingStore.saveDrawingsForTicker(persistedTicker!!, persistedList!!)
        }
    }

    fun redoDrawing() {
        var persistedTicker: String? = null
        var persistedList: List<ChartDrawing>? = null
        _uiState.update { state ->
            val tickerKey = state.selectedSymbol.id
            val redo = state.redoStackBySymbol[tickerKey].orEmpty()
            if (redo.isEmpty()) return@update state
            val restored = redo.last()
            val updated = state.drawingsBySymbol[tickerKey].orEmpty() + restored
            persistedTicker = tickerKey
            persistedList = updated
            state.copy(
                drawingsBySymbol = state.drawingsBySymbol + (tickerKey to updated),
                redoStackBySymbol = state.redoStackBySymbol + (tickerKey to redo.dropLast(1)),
            )
        }
        if (persistedTicker != null && persistedList != null) {
            drawingStore.saveDrawingsForTicker(persistedTicker!!, persistedList!!)
        }
    }

    fun clearAllDrawingsForActiveChart() {
        val tickerKey = _uiState.value.selectedSymbol.id
        drawingStore.clearDrawingsForTicker(tickerKey)
        _uiState.update { state ->
            state.copy(
                drawingsBySymbol = state.drawingsBySymbol + (tickerKey to emptyList()),
                redoStackBySymbol = state.redoStackBySymbol + (tickerKey to emptyList()),
                activeDrawingTool = DrawingTool.CURSOR,
                selectedDrawingId = null,
                editingDrawingId = null,
            )
        }
    }

    // ---- Indicators ----

    fun updateIndicators(transform: (ChartIndicators) -> ChartIndicators) {
        _uiState.update { it.copy(chartIndicators = transform(it.chartIndicators)) }
    }

    // ---- Price Alerts ----

    fun openAlertsDialog(open: Boolean) {
        _uiState.update { it.copy(isAlertsDialogOpen = open) }
    }

    fun addPriceAlert(targetPrice: Double, triggerAbove: Boolean) {
        val sym = _uiState.value.selectedSymbol
        val alert = PriceAlert(
            id = "alert_${UUID.randomUUID().toString().take(8)}",
            symbolId = sym.id,
            ticker = sym.displayTicker,
            targetPrice = targetPrice,
            triggerAbove = triggerAbove,
        )
        _uiState.update { it.copy(alerts = it.alerts + alert) }
    }

    fun removePriceAlert(alertId: String) {
        _uiState.update { it.copy(alerts = it.alerts.filterNot { a -> a.id == alertId }) }
    }

    fun dismissTriggeredAlertBanner() {
        _uiState.update { it.copy(triggeredAlertBanner = null) }
    }

    // ---- Watchlist Management ----

    fun toggleFlagFilter() {
        _uiState.update { it.copy(filterFlaggedOnly = !it.filterFlaggedOnly) }
    }

    fun toggleSymbolFlag(symbolId: String) {
        _uiState.update { state ->
            val updated = state.watchlists.map { list ->
                if (list.id == state.activeWatchlistId) {
                    list.copy(
                        symbols = list.symbols.map { sym ->
                            if (sym.id == symbolId) sym.copy(isFlagged = !sym.isFlagged) else sym
                        }
                    )
                } else {
                    list
                }
            }
            state.copy(watchlists = updated)
        }
    }

    fun removeSymbolFromActiveWatchlist(symbolId: String) {
        _uiState.update { state ->
            val updated = state.watchlists.map { list ->
                if (list.id == state.activeWatchlistId) {
                    list.copy(symbols = list.symbols.filterNot { it.id == symbolId })
                } else {
                    list
                }
            }
            val activeList = updated.firstOrNull { it.id == state.activeWatchlistId }
            val nextSelected = if (state.selectedSymbolId == symbolId) {
                activeList?.symbols?.firstOrNull()?.id ?: state.selectedSymbolId
            } else {
                state.selectedSymbolId
            }
            state.copy(watchlists = updated, selectedSymbolId = nextSelected)
        }
    }

    fun selectWatchlist(watchlistId: String) {
        _uiState.update { state ->
            val target = state.watchlists.firstOrNull { it.id == watchlistId } ?: return@update state
            val nextSymbol = target.symbols.firstOrNull()?.id ?: state.selectedSymbolId
            state.copy(
                activeWatchlistId = watchlistId,
                selectedSymbolId = nextSymbol,
                filterFlaggedOnly = false,
            )
        }
        refreshAllQuotes()
        loadPreviewChart()
    }

    fun openAddListDialog(open: Boolean) {
        _uiState.update { it.copy(isAddListOpen = open) }
    }

    fun createWatchlist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val newId = "list_${UUID.randomUUID().toString().take(8)}"
        val starter = DefaultWatchlists.defaultSymbols.take(3)
        _uiState.update { state ->
            state.copy(
                watchlists = state.watchlists + WatchlistGroup(
                    id = newId,
                    name = clean,
                    symbols = starter,
                ),
                activeWatchlistId = newId,
                isAddListOpen = false,
            )
        }
        refreshAllQuotes()
    }

    // ---- Chart Settings ----

    fun openSettings(open: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = open) }
    }

    fun updateChartSettings(settings: ChartSettings) {
        val smoothChanged = settings.smoothContinuousCandles != _uiState.value.chartSettings.smoothContinuousCandles
        _uiState.update { state ->
            val reprocessed = if (smoothChanged && state.chartCandles.isNotEmpty()) {
                CandleSanitizer.sanitizeAndMakeContinuous(
                    state.chartCandles,
                    settings.smoothContinuousCandles,
                    state.activeTimeframe.barDurationSeconds,
                )
            } else {
                state.chartCandles
            }
            state.copy(
                chartSettings = settings,
                chartCandles = reprocessed,
                seriesUpdateEvent = if (smoothChanged) {
                    SeriesUpdateEvent(
                        version = state.seriesUpdateEvent.version + 1,
                        prependedCount = 0,
                        isReset = false,
                    )
                } else {
                    state.seriesUpdateEvent
                },
                isSettingsOpen = false,
            )
        }
    }

    fun updateChartStyle(styleType: ChartStyleType) {
        _uiState.update { it.copy(chartSettings = it.chartSettings.copy(styleType = styleType)) }
    }

    fun triggerFitChart() {
        _uiState.update { it.copy(chartFitTrigger = it.chartFitTrigger + 1) }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    // ---- Symbol Search (Full Dynamic LSE Catalog) ----

    fun openSearch(open: Boolean) {
        _uiState.update {
            it.copy(
                isSearchOpen = open,
                searchQuery = if (!open) "" else it.searchQuery,
                searchError = null,
            )
        }
        if (open) {
            runLiveSymbolSearch(
                query = _uiState.value.searchQuery,
                marketFilter = _uiState.value.searchMarketFilter,
                debounce = false,
            )
            if (_uiState.value.apiKey.isNotBlank()) {
                preloadFullSymbolCatalog(
                    forceRefresh = false,
                    priorityMarket = _uiState.value.searchMarketFilter,
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        runLiveSymbolSearch(query = query, marketFilter = _uiState.value.searchMarketFilter, debounce = true)
    }

    fun updateSearchMarketFilter(market: String) {
        _uiState.update { it.copy(searchMarketFilter = market) }
        runLiveSymbolSearch(query = _uiState.value.searchQuery, marketFilter = market, debounce = false)
        // Immediately load that specific LSE market on demand if not yet synced
        val key = _uiState.value.apiKey
        if (market != "all" && key.isNotBlank()) {
            marketDemandJob?.cancel()
            marketDemandJob = viewModelScope.launch {
                val res = repository.loadMarketOnDemand(key, market)
                res.fold(
                    onSuccess = {
                        _uiState.update { st ->
                            st.copy(
                                catalogSymbolCount = repository.getCachedCatalogCount(),
                                searchError = null,
                            )
                        }
                        runLiveSymbolSearch(
                            query = _uiState.value.searchQuery,
                            marketFilter = _uiState.value.searchMarketFilter,
                            debounce = false,
                        )
                    },
                    onFailure = { err ->
                        _uiState.update { st ->
                            st.copy(searchError = err.localizedMessage)
                        }
                    },
                )
            }
        }
    }

    private fun runLiveSymbolSearch(
        query: String,
        marketFilter: String,
        debounce: Boolean = false,
    ) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounce && query.isNotBlank()) {
                delay(60L)
            }
            val result = repository.searchSymbols(
                apiKey = _uiState.value.apiKey,
                query = query,
                marketFilter = marketFilter,
            )
            result.fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            searchResults = list,
                            catalogSymbolCount = maxOf(it.catalogSymbolCount, repository.getCachedCatalogCount()),
                            isSearching = false,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchError = err.localizedMessage ?: "Search unavailable",
                        )
                    }
                },
            )
        }
    }

    fun addSearchedSymbol(candidate: SearchSymbolCandidate, openChart: Boolean = false) {
        val mktLower = candidate.lseMarket.lowercase()
        val isFutures = mktLower == "futures" || mktLower == "cme"
        val decimals = when (mktLower) {
            "forex" -> if (candidate.lseSymbol.contains("JPY", ignoreCase = true)) 3 else 5
            else -> 2
        }
        val resolvedWsSymbol = if (isFutures) {
            com.example.data.FuturesContractResolver.frontMonthShortCode(candidate.lseSymbol)
        } else {
            candidate.lseSymbol
        }
        val resolvedContractLabel = if (isFutures) {
            com.example.data.FuturesContractResolver.frontMonthDisplayLabel(candidate.lseSymbol)
        } else {
            candidate.displayTicker
        }
        val newSymbol = MarketSymbol(
            id = "${candidate.lseMarket}_${candidate.lseSymbol}",
            displayTicker = candidate.displayTicker,
            lseMarket = candidate.lseMarket,
            lseSymbol = candidate.lseSymbol,
            wsSymbol = resolvedWsSymbol,
            wsEndpoint = if (isFutures) LseWsEndpoint.CME else candidate.wsEndpoint,
            contractLabel = resolvedContractLabel,
            name = candidate.name,
            exchange = candidate.exchange,
            currency = "USD",
            decimals = decimals,
            badgeStyle = BadgeStyle.GENERIC,
            isFlagged = false,
        )
        _uiState.update { state ->
            val updatedLists = state.watchlists.map { list ->
                if (list.id == state.activeWatchlistId) {
                    if (list.symbols.any {
                            it.lseSymbol.equals(newSymbol.lseSymbol, ignoreCase = true) &&
                                it.lseMarket.equals(newSymbol.lseMarket, ignoreCase = true)
                        }
                    ) {
                        list
                    } else {
                        list.copy(symbols = list.symbols + newSymbol)
                    }
                } else {
                    list
                }
            }
            state.copy(
                watchlists = updatedLists,
                selectedSymbolId = if (openChart) newSymbol.id else state.selectedSymbolId,
                activeTab = if (openChart) AppTab.CHART else state.activeTab,
                isSearchOpen = if (openChart) false else state.isSearchOpen,
            )
        }
        val updatedState = _uiState.value
        if (updatedState.apiKey.isNotBlank()) {
            realtimeClient.connectAndSubscribe(updatedState.apiKey, updatedState.allUniqueSymbols)
            if (openChart) {
                loadActiveChart(forceNetwork = true)
            } else {
                viewModelScope.launch {
                    val quick = repository.fetchQuickQuotePreview(updatedState.apiKey, newSymbol).getOrNull()
                    if (quick != null) {
                        updateSymbolQuoteFromSeries(
                            newSymbol.id,
                            quick.lastPrice,
                            quick.previousClose,
                            quick.dayOpen,
                            quick.dayHigh,
                            quick.dayLow,
                        )
                    }
                }
            }
        }
    }
}
