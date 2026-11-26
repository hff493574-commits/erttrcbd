package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * London Strategic Edge (LSE Data 3.0) REST Market Data Repository.
 * Docs: https://londonstrategicedge.com/api-documentation/
 *
 * Key architecture guarantees:
 * - Respects LSE Free Plan 60 req/min rate limit via smart endpoint caching + 429 backoff.
 * - Uses official LSE symbology (e.g., EUR_USD for forex, BTCUSDT for crypto, NQZ6/ESZ6/GCZ6 for CME futures).
 * - Anchors historical `/v3/export` requests to LSE's actual latest available timestamp via `/v3/preview`
 *   whenever a recent calendar window returns empty (weekends, market holidays, or archive lag).
 * - Discovers live LSE markets & pairs via `/v3/markets` and `/v3/pairs` with progressive updates.
 */
class LseMarketRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 16
                maxRequestsPerHost = 6
            }
        )
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {

    private val downloadBase = "https://download.londonstrategicedge.com/v3"
    private val apiBase = "https://api.londonstrategicedge.com/v3"

    private data class ResolvedLseInstrument(
        val market: String,
        val symbol: String,
        val lastDate: String? = null,
    )

    data class CatalogSyncProgress(
        val totalSymbols: Int,
        val loadedMarkets: Int,
        val totalMarkets: Int,
        val error: String? = null,
    )

    private val resolvedMappings = ConcurrentHashMap<String, ResolvedLseInstrument>()
    private val pairsByMarket = ConcurrentHashMap<String, List<SearchSymbolCandidate>>()

    @Volatile
    private var cachedApiKey: String = ""

    @Volatile
    private var discoveredMarkets: List<String> = emptyList()

    @Volatile
    private var cachedCatalog: List<SearchSymbolCandidate> = PopularLseCatalog.all

    @Volatile
    private var workingPairsPatternIdx: Int = -1

    @Volatile
    private var rateLimitedUntilMs: Long = 0L

    fun getCachedCatalogCount(): Int = cachedCatalog.size

    fun clearSessionCaches() {
        resolvedMappings.clear()
        pairsByMarket.clear()
        discoveredMarkets = emptyList()
        cachedCatalog = PopularLseCatalog.all
        workingPairsPatternIdx = -1
        rateLimitedUntilMs = 0L
        cachedApiKey = ""
    }

    suspend fun verifyApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter your LSE API key."))
        }

        var lastError: String? = null
        val testUrls = listOf(
            "$downloadBase/markets",
            "$downloadBase/preview?market=us_stocks&symbol=AAPL&timeframe=1h",
            "$apiBase/markets",
        )

        for (url in testUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("X-API-Key", cleanKey)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = readBodySafely(response)
                    when {
                        response.isSuccessful -> {
                            return@withContext Result.success("Connected to London Strategic Edge Data 3.0")
                        }
                        response.code == 401 -> {
                            val msg = extractErrorMessage(body) ?: "Invalid LSE API key (HTTP 401)."
                            return@withContext Result.failure(IllegalStateException(msg))
                        }
                        response.code == 429 -> {
                            recordRateLimit(response.header("Retry-After"))
                            return@withContext Result.failure(
                                IllegalStateException("LSE rate limit reached (HTTP 429). Wait a few seconds and retry.")
                            )
                        }
                        else -> {
                            lastError = extractErrorMessage(body) ?: "HTTP ${response.code}"
                        }
                    }
                }
            } catch (t: Throwable) {
                lastError = t.localizedMessage ?: "Network unreachable"
            }
        }

        Result.failure(IllegalStateException(lastError ?: "Could not verify LSE API key."))
    }

    suspend fun fetchCandles(
        apiKey: String,
        symbol: MarketSymbol,
        timeframe: ChartTimeframe,
        smoothContinuous: Boolean,
    ): Result<CandleSeriesResult> {
        // Seconds-based timeframes (1s, 5s, 15s, 30s, custom Ns):
        // Try LSE native seconds export first if supported by plan; otherwise fetch lightweight recent
        // 1m reference bars so the user has exact last-price continuity while live WS ticks print Ns bars.
        if (timeframe.isSecondsBased) {
            val nativeSecRes = fetchRangeCandles(
                apiKey = apiKey,
                symbol = symbol,
                lseInterval = timeframe.lseInterval,
                lookbackDays = 1,
                smoothContinuous = smoothContinuous,
                barDurationSec = timeframe.barDurationSeconds,
                needsAggregation = false,
                fetchHtfTail = false,
            )
            if (nativeSecRes.isSuccess && nativeSecRes.getOrNull()?.candles.orEmpty().size >= 2) {
                return nativeSecRes
            }
            // Lightweight recent 1m context (last 30 bars) for immediate price anchor & continuity
            val refRes = fetchRangeCandles(
                apiKey = apiKey,
                symbol = symbol,
                lseInterval = "1m",
                lookbackDays = 2,
                smoothContinuous = smoothContinuous,
                barDurationSec = 60,
                needsAggregation = false,
                fetchHtfTail = false,
            )
            return refRes.map { series ->
                val tailContext = if (series.candles.size > 40) series.candles.takeLast(40) else series.candles
                series.copy(candles = tailContext)
            }
        }

        return fetchRangeCandles(
            apiKey = apiKey,
            symbol = symbol,
            lseInterval = timeframe.lseInterval,
            lookbackDays = timeframe.lookbackDays,
            smoothContinuous = smoothContinuous,
            barDurationSec = timeframe.barDurationSeconds,
            needsAggregation = timeframe.needsAggregation,
            fetchHtfTail = timeframe.barDurationSeconds > 60,
        )
    }

    suspend fun fetchRangeCandles(
        apiKey: String,
        symbol: MarketSymbol,
        lseInterval: String,
        lookbackDays: Int,
        smoothContinuous: Boolean,
        barDurationSec: Int = intervalToSeconds(lseInterval),
        needsAggregation: Boolean = false,
        fetchHtfTail: Boolean = false,
    ): Result<CandleSeriesResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("LSE API key is required."))
        }

        checkRateLimitWindow()?.let { waitSec ->
            return@withContext Result.failure(
                IllegalStateException("LSE rate limit cooldown (${waitSec}s remaining). Tap Retry shortly.")
            )
        }

        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        val effectiveLookback = lookbackDays.coerceAtLeast(2)
        val fromDate = formatUtcDate(nowMs - effectiveLookback.toLong() * 86_400_000L)
        val tomorrowDate = formatUtcDate(nowMs + 86_400_000L)
        val encTf = URLEncoder.encode(lseInterval, "UTF-8")

        val candidates = buildCandidatePairs(symbol)

        var primaryBars: List<CandlePoint> = emptyList()
        var winningMarket = symbol.lseMarket
        var winningSymbol = symbol.lseSymbol
        var lastError: String? = null
        var saw401 = false
        var saw429 = false

        outer@ for ((marketCandidate, symCandidate) in candidates) {
            val encMarket = URLEncoder.encode(marketCandidate, "UTF-8")
            val encSym = URLEncoder.encode(symCandidate, "UTF-8")

            // 1. Primary official bulk historical export (`/v3/export?...&format=csv`)
            val exportUrl =
                "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encTf&from=$fromDate&to=$tomorrowDate&format=csv"
            when (val exportRes = executeCandleRequest(cleanKey, exportUrl)) {
                is FetchOutcome.Success -> {
                    val normalized = if (needsAggregation && exportRes.candles.isNotEmpty()) {
                        CandleSanitizer.aggregateCandles(exportRes.candles, barDurationSec)
                    } else {
                        exportRes.candles
                    }
                    if (normalized.size >= 2) {
                        primaryBars = normalized
                        winningMarket = marketCandidate
                        winningSymbol = symCandidate
                        break@outer
                    }
                    // HTTP 200 but 0-1 bars (e.g. weekend/holiday or archive ends earlier):
                    // Query /v3/preview (date-independent!) to discover LSE's actual latest timestamp,
                    // then anchor /v3/export directly to that date!
                    val anchored = fetchAnchoredViaPreview(
                        apiKey = cleanKey,
                        market = marketCandidate,
                        sym = symCandidate,
                        lseInterval = lseInterval,
                        lookbackDays = effectiveLookback,
                        barDurationSec = barDurationSec,
                        forceAggregate = needsAggregation,
                    )
                    if (anchored.isNotEmpty()) {
                        primaryBars = anchored
                        winningMarket = marketCandidate
                        winningSymbol = symCandidate
                        break@outer
                    }
                    if (normalized.isNotEmpty()) {
                        primaryBars = normalized
                        winningMarket = marketCandidate
                        winningSymbol = symCandidate
                        break@outer
                    }
                }

                is FetchOutcome.Unauthorized -> {
                    saw401 = true
                    lastError = exportRes.message
                    break@outer
                }

                is FetchOutcome.RateLimited -> {
                    saw429 = true
                    lastError = exportRes.message
                    break@outer
                }

                is FetchOutcome.NotFound -> {
                    // For non-standard intraday intervals (3m, 30m, 4h, custom), LSE may not store pre-aggregated
                    // bars directly — try folding a native base timeframe (1m or 1h) once before rejecting!
                    val fallbackBaseTf = fallbackBaseTimeframe(lseInterval)
                    if (fallbackBaseTf != null) {
                        val encBaseTf = URLEncoder.encode(fallbackBaseTf, "UTF-8")
                        val baseExportUrl =
                            "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encBaseTf&from=$fromDate&to=$tomorrowDate&format=csv"
                        val baseRes = executeCandleRequest(cleanKey, baseExportUrl)
                        if (baseRes is FetchOutcome.Success && baseRes.candles.isNotEmpty()) {
                            primaryBars = CandleSanitizer.aggregateCandles(baseRes.candles, barDurationSec)
                            if (primaryBars.isNotEmpty()) {
                                winningMarket = marketCandidate
                                winningSymbol = symCandidate
                                break@outer
                            }
                        } else if (baseRes is FetchOutcome.RateLimited) {
                            saw429 = true
                            lastError = baseRes.message
                            break@outer
                        }
                    }
                    lastError = exportRes.message
                }

                is FetchOutcome.Error -> {
                    // If export is restricted (e.g., 403/400/500), try lightweight /v3/preview + /v3/candles fallback
                    lastError = exportRes.message
                    val previewUrl = "$downloadBase/preview?market=$encMarket&symbol=$encSym&timeframe=$encTf"
                    when (val prevRes = executeCandleRequest(cleanKey, previewUrl)) {
                        is FetchOutcome.Success -> {
                            if (prevRes.candles.isNotEmpty()) {
                                primaryBars = if (needsAggregation) {
                                    CandleSanitizer.aggregateCandles(prevRes.candles, barDurationSec)
                                } else {
                                    prevRes.candles
                                }
                                winningMarket = marketCandidate
                                winningSymbol = symCandidate
                                // Also try /v3/candles on api host for deeper history
                                val candlesUrl =
                                    "$apiBase/candles?market=$encMarket&symbol=$encSym&timeframe=$encTf&start=$fromDate&end=$tomorrowDate&limit=1000"
                                val cRes = executeCandleRequest(cleanKey, candlesUrl)
                                if (cRes is FetchOutcome.Success && cRes.candles.size > prevRes.candles.size) {
                                    primaryBars = if (needsAggregation) {
                                        CandleSanitizer.aggregateCandles(cRes.candles, barDurationSec)
                                    } else {
                                        cRes.candles
                                    }
                                }
                                break@outer
                            }
                        }
                        is FetchOutcome.RateLimited -> {
                            saw429 = true
                            lastError = prevRes.message
                            break@outer
                        }
                        is FetchOutcome.Unauthorized -> {
                            saw401 = true
                            lastError = prevRes.message
                            break@outer
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Last fallback if all /v3/export calls returned 404/empty: check /v3/preview on the first 3 candidates
        if (primaryBars.isEmpty() && !saw401 && !saw429) {
            for ((marketCandidate, symCandidate) in candidates.take(3)) {
                val anchored = fetchAnchoredViaPreview(
                    apiKey = cleanKey,
                    market = marketCandidate,
                    sym = symCandidate,
                    lseInterval = lseInterval,
                    lookbackDays = effectiveLookback,
                    barDurationSec = barDurationSec,
                    forceAggregate = needsAggregation,
                )
                if (anchored.isNotEmpty()) {
                    primaryBars = anchored
                    winningMarket = marketCandidate
                    winningSymbol = symCandidate
                    break
                }
            }
        }

        if (primaryBars.isEmpty()) {
            val errMsg = when {
                saw401 -> lastError ?: "Invalid LSE API key (HTTP 401)."
                saw429 -> lastError ?: "LSE API rate limit reached (60 req/min). Tap Retry in a few seconds."
                else -> lastError ?: "No historical data found on LSE for ${symbol.displayTicker} (${symbol.lseMarket}/${symbol.lseSymbol})."
            }
            return@withContext Result.failure(IllegalStateException(errMsg))
        }

        // Remember the winning (market, symbol) so future timeframe switches & scroll-back take 1 HTTP call!
        val maxTs = primaryBars.maxOfOrNull { it.timeSec } ?: 0L
        resolvedMappings[symbol.id] = ResolvedLseInstrument(
            market = winningMarket,
            symbol = winningSymbol,
            lastDate = if (maxTs > 0L) formatUtcDate(maxTs * 1000L) else null,
        )

        var workingBars = primaryBars

        // Catch-up pass #1: If HTF (barDurationSec > 60), ALWAYS fetch a lightweight finer-resolution tail
        // (1m / 15m) covering the current forming HTF candle and any lag after the last closed HTF bar!
        // This guarantees the currently forming HTF candle has its EXACT true intra-candle OHLCV
        // instead of printing fresh from the live WebSocket tick with a price gap.
        if (fetchHtfTail && barDurationSec > 60 && maxTs > 0L && checkRateLimitWindow() == null) {
            val finerTail = fetchRecentFinerTail(
                apiKey = cleanKey,
                market = winningMarket,
                sym = winningSymbol,
                targetBarDurationSec = barDurationSec,
                lastHtfTimeSec = maxTs,
                nowSec = nowSec,
            )
            if (finerTail.isNotEmpty()) {
                workingBars = CandleSanitizer.mergeHtfWithFinerTail(
                    htfBars = workingBars,
                    finerTailBars = finerTail,
                    targetBarDurationSec = barDurationSec,
                    smoothContinuous = smoothContinuous,
                )
            }
        } else if (maxTs > 0L && (nowSec - maxTs) > barDurationSec.toLong().coerceAtLeast(60L) && checkRateLimitWindow() == null) {
            // Catch-up pass #2 (1m / base TF): pull /v3/preview whenever export lags > 1 bar behind wall clock
            val encWinMarket = URLEncoder.encode(winningMarket, "UTF-8")
            val encWinSym = URLEncoder.encode(winningSymbol, "UTF-8")
            val previewUrl = "$downloadBase/preview?market=$encWinMarket&symbol=$encWinSym&timeframe=$encTf"
            val preview = executeCandleRequest(cleanKey, previewUrl)
            if (preview is FetchOutcome.Success && preview.candles.isNotEmpty()) {
                val tailBars = if (needsAggregation) {
                    CandleSanitizer.aggregateCandles(preview.candles, barDurationSec)
                } else {
                    preview.candles
                }
                workingBars = workingBars + tailBars
            }
        }

        val sanitizedAll = CandleSanitizer.sanitizeAndMakeContinuous(
            rawCandles = workingBars,
            smoothContinuous = smoothContinuous,
            expectedBarDurationSec = barDurationSec,
        )

        // Keep up to 1,500 initial bars (older history loads seamlessly on scroll-back!)
        val trimmed = if (sanitizedAll.size > 1500) sanitizedAll.takeLast(1500) else sanitizedAll
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No valid OHLCV rows returned for ${symbol.displayTicker}.")
            )
        }

        Result.success(buildSeriesResult(trimmed))
    }

    /**
     * Fetches a lightweight finer-resolution tail (1m for intraday HTFs up to 4h; 15m/1h + 1m preview
     * for 1D/1W/1M) so the currently forming HTF candle includes all intra-period price action that
     * occurred before the user opened the chart!
     */
    private fun fetchRecentFinerTail(
        apiKey: String,
        market: String,
        sym: String,
        targetBarDurationSec: Int,
        lastHtfTimeSec: Long,
        nowSec: Long,
    ): List<CandlePoint> {
        val encMarket = URLEncoder.encode(market, "UTF-8")
        val encSym = URLEncoder.encode(sym, "UTF-8")
        val collected = ArrayList<CandlePoint>(256)

        val tailTf = when {
            targetBarDurationSec <= 14_400 -> "1m"   // 2m..4h -> exact 1m intra-bar fidelity
            targetBarDurationSec <= 86_400 -> "15m"  // 6h..1D -> 15m covers entire forming day cleanly
            else -> "1h"                             // 1W / 1M -> 1h covers entire forming week/month
        }
        val maxSpanSec = when (tailTf) {
            "1m" -> 86_400L * 2L
            "15m" -> 86_400L * 5L
            else -> 86_400L * 35L
        }
        val currentBucketStart = (nowSec / targetBarDurationSec.toLong()) * targetBarDurationSec.toLong()
        val desiredStartSec = minOf(lastHtfTimeSec, currentBucketStart)
            .coerceAtLeast(nowSec - maxSpanSec)
        val fromDate = formatUtcDate(desiredStartSec * 1000L)
        val tomorrowDate = formatUtcDate((nowSec + 86_400L) * 1000L)
        val encTailTf = URLEncoder.encode(tailTf, "UTF-8")

        val tailExportUrl =
            "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encTailTf&from=$fromDate&to=$tomorrowDate&format=csv"
        val exportRes = executeCandleRequest(apiKey, tailExportUrl)
        if (exportRes is FetchOutcome.Success && exportRes.candles.isNotEmpty()) {
            collected.addAll(exportRes.candles)
        } else if (exportRes is FetchOutcome.RateLimited) {
            return collected
        }

        // Also check /v3/preview?timeframe=1m if our finest tail still lags > 90s behind nowSec
        val latestTailTs = collected.maxOfOrNull { it.timeSec } ?: 0L
        if ((nowSec - latestTailTs) > 90L && checkRateLimitWindow() == null) {
            val preview1mUrl = "$downloadBase/preview?market=$encMarket&symbol=$encSym&timeframe=1m"
            val prevRes = executeCandleRequest(apiKey, preview1mUrl)
            if (prevRes is FetchOutcome.Success && prevRes.candles.isNotEmpty()) {
                collected.addAll(prevRes.candles)
            }
        }
        return collected
    }

    /**
     * Fetches strictly older historical bars before [oldestTimeSec] for infinite left-scroll
     * history loading. Automatically steps across weekend/holiday gaps once before giving up.
     */
    suspend fun fetchOlderCandlesBefore(
        apiKey: String,
        symbol: MarketSymbol,
        timeframe: ChartTimeframe,
        oldestTimeSec: Long,
        smoothContinuous: Boolean,
    ): Result<List<CandlePoint>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || timeframe.isSecondsBased || oldestTimeSec <= 0L) {
            return@withContext Result.success(emptyList())
        }
        checkRateLimitWindow()?.let { waitSec ->
            return@withContext Result.failure(IllegalStateException("Rate limit cooldown (${waitSec}s)"))
        }

        val resolved = resolvedMappings[symbol.id]
        val (market, sym) = if (resolved != null) {
            resolved.market to resolved.symbol
        } else {
            buildCandidatePairs(symbol).firstOrNull() ?: (symbol.lseMarket to symbol.lseSymbol)
        }

        val baseChunkDays: Long = when {
            timeframe.barDurationSeconds <= 60 -> 10L
            timeframe.barDurationSeconds <= 300 -> 25L
            timeframe.barDurationSeconds <= 1800 -> 60L
            timeframe.barDurationSeconds <= 14_400 -> 180L
            timeframe.barDurationSeconds <= 86_400 -> 730L
            else -> 3650L
        }

        val encMarket = URLEncoder.encode(market, "UTF-8")
        val encSym = URLEncoder.encode(sym, "UTF-8")
        val primaryTf = timeframe.lseInterval
        val fallbackTf = fallbackBaseTimeframe(primaryTf)
        val encPrimaryTf = URLEncoder.encode(primaryTf, "UTF-8")

        // Try normal backward window first; if empty (holiday/weekend gap), widen once automatically
        val windowMultipliers = listOf(1L, 3L)
        var cursorEndSec = oldestTimeSec
        for (mult in windowMultipliers) {
            val spanSec = baseChunkDays * mult * 86_400L
            val windowStartSec = (cursorEndSec - spanSec).coerceAtLeast(631_152_000L) // >= 1990-01-01
            val fromDate = formatUtcDate(windowStartSec * 1000L)
            val toDate = formatUtcDate((cursorEndSec + 86_400L) * 1000L)

            val url =
                "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encPrimaryTf&from=$fromDate&to=$toDate&format=csv"
            var rawOlder: List<CandlePoint> = emptyList()
            when (val res = executeCandleRequest(cleanKey, url)) {
                is FetchOutcome.Success -> {
                    rawOlder = if (timeframe.needsAggregation) {
                        CandleSanitizer.aggregateCandles(res.candles, timeframe.barDurationSeconds)
                    } else {
                        res.candles
                    }
                }
                is FetchOutcome.NotFound -> {
                    if (fallbackTf != null) {
                        val encFb = URLEncoder.encode(fallbackTf, "UTF-8")
                        val fbUrl =
                            "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encFb&from=$fromDate&to=$toDate&format=csv"
                        val fbRes = executeCandleRequest(cleanKey, fbUrl)
                        if (fbRes is FetchOutcome.Success) {
                            rawOlder = CandleSanitizer.aggregateCandles(fbRes.candles, timeframe.barDurationSeconds)
                        } else if (fbRes is FetchOutcome.RateLimited) {
                            return@withContext Result.failure(IllegalStateException(fbRes.message))
                        }
                    }
                }
                is FetchOutcome.RateLimited -> {
                    return@withContext Result.failure(IllegalStateException(res.message))
                }
                is FetchOutcome.Unauthorized -> {
                    return@withContext Result.failure(IllegalStateException(res.message))
                }
                is FetchOutcome.Error -> {
                    return@withContext Result.failure(IllegalStateException(res.message))
                }
            }

            val strictlyOlder = rawOlder.filter { it.timeSec < oldestTimeSec }
            if (strictlyOlder.isNotEmpty()) {
                val sanitized = CandleSanitizer.sanitizeAndMakeContinuous(
                    rawCandles = strictlyOlder,
                    smoothContinuous = smoothContinuous,
                    expectedBarDurationSec = timeframe.barDurationSeconds,
                ).filter { it.timeSec < oldestTimeSec }
                return@withContext Result.success(sanitized)
            }
            cursorEndSec = windowStartSec
            if (cursorEndSec <= 631_152_000L) break
        }

        Result.success(emptyList())
    }

    /**
     * Lightweight 1-call quote preview (`/v3/preview`) for manual Watchlist refresh.
     * Uses at most 1–2 calls per symbol instead of full historical exports.
     */
    suspend fun fetchQuickQuotePreview(
        apiKey: String,
        symbol: MarketSymbol,
    ): Result<CandleSeriesResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("LSE API key is required."))
        }
        checkRateLimitWindow()?.let {
            return@withContext Result.failure(IllegalStateException("Rate limit active"))
        }

        val candidates = buildCandidatePairs(symbol).take(2)
        for ((marketCandidate, symCandidate) in candidates) {
            val encMarket = URLEncoder.encode(marketCandidate, "UTF-8")
            val encSym = URLEncoder.encode(symCandidate, "UTF-8")
            val url = "$downloadBase/preview?market=$encMarket&symbol=$encSym&timeframe=1h"
            when (val res = executeCandleRequest(cleanKey, url)) {
                is FetchOutcome.Success -> {
                    val clean = CandleSanitizer.sanitizeAndMakeContinuous(res.candles, smoothContinuous = false)
                    if (clean.isNotEmpty()) {
                        resolvedMappings.putIfAbsent(
                            symbol.id,
                            ResolvedLseInstrument(marketCandidate, symCandidate),
                        )
                        return@withContext Result.success(buildSeriesResult(clean))
                    }
                }
                is FetchOutcome.RateLimited, is FetchOutcome.Unauthorized -> {
                    return@withContext Result.failure(IllegalStateException("LSE API limit or auth error"))
                }
                else -> Unit
            }
        }
        Result.failure(IllegalStateException("Quote preview unavailable for ${symbol.displayTicker}"))
    }

    /**
     * Targeted gap-fill request triggered when live WebSocket ticks arrive ahead of the
     * latest loaded REST candle. On HTFs, fetches finer 1m/15m bars and folds them into exact
     * HTF buckets so the forming candle never loses its intra-period OHLCV!
     */
    suspend fun fetchGapBackfill(
        apiKey: String,
        symbol: MarketSymbol,
        timeframe: ChartTimeframe,
        fromTimeSec: Long,
        toTimeSec: Long,
    ): List<CandlePoint> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || timeframe.isSecondsBased || toTimeSec <= fromTimeSec || checkRateLimitWindow() != null) {
            return@withContext emptyList()
        }

        val resolved = resolvedMappings[symbol.id]
        val market = resolved?.market ?: symbol.lseMarket
        val sym = resolved?.symbol ?: symbol.lseSymbol

        // On HTFs, prefer finer tail bars folded into target HTF buckets so the forming HTF bar is complete!
        if (timeframe.barDurationSeconds > 60) {
            val finer = fetchRecentFinerTail(
                apiKey = cleanKey,
                market = market,
                sym = sym,
                targetBarDurationSec = timeframe.barDurationSeconds,
                lastHtfTimeSec = fromTimeSec,
                nowSec = toTimeSec,
            )
            if (finer.isNotEmpty()) {
                val folded = CandleSanitizer.aggregateCandles(finer, timeframe.barDurationSeconds)
                val relevant = folded.filter { it.timeSec >= fromTimeSec }
                if (relevant.isNotEmpty()) return@withContext relevant
            }
        }

        val encMarket = URLEncoder.encode(market, "UTF-8")
        val encSym = URLEncoder.encode(sym, "UTF-8")
        val encTf = URLEncoder.encode(timeframe.lseInterval, "UTF-8")
        val fromDate = formatUtcDate(fromTimeSec * 1000L)
        val toDate = formatUtcDate((toTimeSec + 86_400L) * 1000L)

        val urls = listOf(
            "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encTf&from=$fromDate&to=$toDate&format=csv",
            "$downloadBase/preview?market=$encMarket&symbol=$encSym&timeframe=$encTf",
        )
        for (url in urls) {
            val res = executeCandleRequest(cleanKey, url)
            if (res is FetchOutcome.Success && res.candles.isNotEmpty()) {
                val normalized = if (timeframe.needsAggregation) {
                    CandleSanitizer.aggregateCandles(res.candles, timeframe.barDurationSeconds)
                } else {
                    res.candles
                }
                val newer = normalized.filter { it.timeSec >= fromTimeSec }
                if (newer.isNotEmpty()) return@withContext newer
            } else if (res is FetchOutcome.RateLimited) {
                break
            }
        }
        emptyList()
    }

    /**
     * Fetches `/v3/preview` (date-independent) to discover LSE's actual latest bar timestamp
     * for [market]/[sym], then pulls a full `/v3/export` window ending at that timestamp.
     * Guarantees rich historical candles even on weekends, holidays, or when archive lags behind today.
     */
    private fun fetchAnchoredViaPreview(
        apiKey: String,
        market: String,
        sym: String,
        lseInterval: String,
        lookbackDays: Int,
        barDurationSec: Int,
        forceAggregate: Boolean = false,
    ): List<CandlePoint> {
        val encMarket = URLEncoder.encode(market, "UTF-8")
        val encSym = URLEncoder.encode(sym, "UTF-8")
        val encTf = URLEncoder.encode(lseInterval, "UTF-8")

        val previewUrl = "$downloadBase/preview?market=$encMarket&symbol=$encSym&timeframe=$encTf"
        var previewRes = executeCandleRequest(apiKey, previewUrl)
        var usedBaseTf = lseInterval

        if (previewRes !is FetchOutcome.Success || previewRes.candles.isEmpty()) {
            val fallbackTf = fallbackBaseTimeframe(lseInterval) ?: "1h"
            if (fallbackTf != lseInterval) {
                val encFallback = URLEncoder.encode(fallbackTf, "UTF-8")
                previewRes = executeCandleRequest(
                    apiKey,
                    "$downloadBase/preview?market=$encMarket&symbol=$encSym&timeframe=$encFallback",
                )
                usedBaseTf = fallbackTf
            }
        }

        if (previewRes !is FetchOutcome.Success || previewRes.candles.isEmpty()) {
            return emptyList()
        }

        val shouldAggregate = forceAggregate ||
            (usedBaseTf != lseInterval && barDurationSec > intervalToSeconds(usedBaseTf))
        val previewBars = if (shouldAggregate) {
            CandleSanitizer.aggregateCandles(previewRes.candles, barDurationSec)
        } else {
            previewRes.candles
        }

        val anchorTs = previewRes.candles.maxOfOrNull { it.timeSec } ?: return previewBars
        val anchorEndMs = (anchorTs + 86_400L) * 1000L
        val anchorStartMs = (anchorTs - lookbackDays.toLong() * 86_400L) * 1000L
        val encAnchorTf = URLEncoder.encode(usedBaseTf, "UTF-8")
        val anchoredUrl =
            "$downloadBase/export?market=$encMarket&symbol=$encSym&timeframe=$encAnchorTf&from=${formatUtcDate(anchorStartMs)}&to=${formatUtcDate(anchorEndMs)}&format=csv"

        val anchoredRes = executeCandleRequest(apiKey, anchoredUrl)
        if (anchoredRes is FetchOutcome.Success && anchoredRes.candles.isNotEmpty()) {
            val normalizedExport = if (shouldAggregate) {
                CandleSanitizer.aggregateCandles(anchoredRes.candles, barDurationSec)
            } else {
                anchoredRes.candles
            }
            return normalizedExport + previewBars
        }
        return previewBars
    }

    /**
     * Builds a compact, high-hit-rate list of (market, symbol) candidates matching LSE Data 3.0 conventions:
     * - Forex: `EUR_USD` first, then `EURUSD`, then `EUR/USD`
     * - Crypto: `BTCUSDT` first, then `BTC_USD`, then `BTCUSD`, then `BTC/USD`
     * - Futures: front-month (`NQZ6`, `ESZ6`, `GCZ6`) & root (`NQ`, `ES`, `GC`) across `futures` & `cme`
     */
    private fun buildCandidatePairs(symbol: MarketSymbol): List<Pair<String, String>> {
        val out = linkedSetOf<Pair<String, String>>()

        // 1. Cached winner from an earlier successful fetch
        resolvedMappings[symbol.id]?.let { out.add(it.market to it.symbol) }

        // 2. Match from live loaded LSE catalog (if already synced)
        findCatalogMatch(symbol)?.let { out.add(it.lseMarket to it.lseSymbol) }

        val mkt = symbol.lseMarket.lowercase(Locale.US)
        val rawSym = symbol.lseSymbol.trim()

        when {
            mkt == "forex" -> {
                if (rawSym.equals("DXY", ignoreCase = true)) {
                    out.add("indices" to "DXY")
                    out.add("forex" to "DXY")
                    out.add("indices" to "USDX")
                } else {
                    val pairParts = splitCurrencyPair(rawSym)
                    if (pairParts != null) {
                        val (base, quote) = pairParts
                        out.add("forex" to "${base}_${quote}")
                        out.add("forex" to "$base$quote")
                        out.add("forex" to "$base/$quote")
                    } else {
                        out.add("forex" to rawSym)
                    }
                }
            }

            mkt == "crypto" -> {
                val base = rawSym.uppercase(Locale.US)
                    .replace("/USDT", "")
                    .replace("/USD", "")
                    .replace("_USDT", "")
                    .replace("_USD", "")
                    .replace("USDT", "")
                    .replace("USD", "")
                    .trim()
                if (base.isNotEmpty() && base.length <= 6) {
                    out.add("crypto" to "${base}USDT")
                    out.add("crypto" to "${base}_USD")
                    out.add("crypto" to "${base}USD")
                    out.add("crypto" to "$base/USD")
                } else {
                    out.add("crypto" to rawSym)
                }
            }

            symbol.isFutures -> {
                val root = FuturesContractResolver.rootSymbol(rawSym)
                val front = FuturesContractResolver.frontMonthShortCode(root)
                out.add("futures" to root)
                out.add("futures" to front)
                out.add("cme" to front)
                out.add("cme" to root)
                out.add("futures" to "$root.F")
                // Same-price-scale commodity/index spot fallbacks ONLY if futures archive lacks the contract
                when (root) {
                    "GC" -> {
                        out.add("commodities" to "XAU_USD")
                        out.add("forex" to "XAU_USD")
                    }
                    "SI" -> {
                        out.add("commodities" to "XAG_USD")
                        out.add("forex" to "XAG_USD")
                    }
                    "CL" -> {
                        out.add("commodities" to "WTI")
                        out.add("commodities" to "USOIL")
                    }
                    "ES" -> out.add("indices" to "SPX")
                    "NQ" -> out.add("indices" to "NDX")
                    "YM" -> out.add("indices" to "DJI")
                }
            }

            else -> {
                out.add(symbol.lseMarket to rawSym)
                if (rawSym.contains("/")) {
                    out.add(symbol.lseMarket to rawSym.replace("/", "_"))
                    out.add(symbol.lseMarket to rawSym.replace("/", ""))
                }
            }
        }

        return out.toList()
    }

    private fun findCatalogMatch(symbol: MarketSymbol): SearchSymbolCandidate? {
        if (cachedCatalog.size <= PopularLseCatalog.all.size) return null
        val targetNorm = normalizeSym(symbol.lseSymbol)
        val rootNorm = if (symbol.isFutures) FuturesContractResolver.rootSymbol(symbol.lseSymbol) else targetNorm
        val frontNorm = if (symbol.isFutures) FuturesContractResolver.frontMonthShortCode(rootNorm) else ""
        return cachedCatalog.firstOrNull { item ->
            val itemNorm = normalizeSym(item.lseSymbol)
            itemNorm == targetNorm ||
                (frontNorm.isNotEmpty() && itemNorm == frontNorm) ||
                (symbol.isFutures && item.lseMarket.lowercase(Locale.US) in setOf("futures", "cme") &&
                    FuturesContractResolver.rootSymbol(item.lseSymbol) == rootNorm)
        }
    }

    private fun splitCurrencyPair(raw: String): Pair<String, String>? {
        val clean = raw.uppercase(Locale.US).replace("/", "").replace("_", "").replace("-", "").trim()
        return if (clean.length == 6 && clean.all { it.isLetter() }) {
            clean.substring(0, 3) to clean.substring(3, 6)
        } else {
            null
        }
    }

    // ---- Watchlist Symbol Catalog & Search (Rate-Limit Safe, Progressive Loading) ----

    /**
     * Loads a single market's live symbol list from LSE `/v3/pairs` on demand (1–2 calls max).
     * Used immediately when the user switches market filter tabs in Watchlist Search.
     */
    suspend fun loadMarketOnDemand(
        apiKey: String,
        market: String,
    ): Result<List<SearchSymbolCandidate>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || market == "all") {
            return@withContext Result.success(cachedCatalog)
        }
        val mktKey = market.lowercase(Locale.US)
        if (cachedApiKey == cleanKey && pairsByMarket[mktKey]?.isNotEmpty() == true) {
            return@withContext Result.success(cachedCatalog)
        }
        checkRateLimitWindow()?.let { waitSec ->
            return@withContext Result.failure(
                IllegalStateException("LSE rate limit active (${waitSec}s). Showing cached symbols.")
            )
        }

        val outcome = fetchPairsForMarket(cleanKey, mktKey)
        if (outcome.unauthorized) {
            return@withContext Result.failure(IllegalStateException(outcome.error ?: "Invalid LSE API key (HTTP 401)"))
        }
        if (outcome.rateLimited) {
            return@withContext Result.failure(IllegalStateException(outcome.error ?: "LSE rate limit (HTTP 429)"))
        }
        if (outcome.items.isNotEmpty()) {
            cachedApiKey = cleanKey
            pairsByMarket[mktKey] = outcome.items
            rebuildMergedCatalog()
            return@withContext Result.success(cachedCatalog)
        }
        if (outcome.error != null) {
            return@withContext Result.failure(IllegalStateException(outcome.error))
        }
        Result.success(cachedCatalog)
    }

    /**
     * Progressively syncs all LSE markets via `GET /v3/markets` + `GET /v3/pairs?market=<m>`.
     * Polite pacing (1 request at a time + 120ms spacing) avoids tripping LSE's 60 req/min limit.
     * Invokes [onProgress] after each market loads so Search UI updates live!
     */
    suspend fun loadFullCatalogProgressive(
        apiKey: String,
        forceRefresh: Boolean = false,
        priorityMarket: String = "all",
        onProgress: (CatalogSyncProgress) -> Unit = {},
    ): Result<List<SearchSymbolCandidate>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.success(PopularLseCatalog.all)
        }
        if (cachedApiKey != cleanKey) {
            clearSessionCaches()
            cachedApiKey = cleanKey
        }

        if (!forceRefresh && pairsByMarket.size >= 4 && cachedCatalog.size > PopularLseCatalog.all.size + 20) {
            onProgress(CatalogSyncProgress(cachedCatalog.size, pairsByMarket.size, discoveredMarkets.size.coerceAtLeast(pairsByMarket.size)))
            return@withContext Result.success(cachedCatalog)
        }

        checkRateLimitWindow()?.let { waitSec ->
            val msg = "LSE rate limit cooldown (${waitSec}s). Tap Retry Sync shortly."
            onProgress(CatalogSyncProgress(cachedCatalog.size, pairsByMarket.size, discoveredMarkets.size, msg))
            return@withContext Result.failure(IllegalStateException(msg))
        }

        // Step 1: Discover actual LSE markets (1 call, cached)
        val marketsToFetch = linkedSetOf<String>()
        if (discoveredMarkets.isEmpty() || forceRefresh) {
            val marketRes = executeRawGetWithStatus(cleanKey, "$downloadBase/markets")
            when {
                marketRes.code == 401 -> {
                    val msg = extractErrorMessage(marketRes.body) ?: "Invalid LSE API key (HTTP 401)"
                    onProgress(CatalogSyncProgress(cachedCatalog.size, 0, 0, msg))
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                marketRes.code == 429 -> {
                    val msg = "LSE rate limit reached (HTTP 429). Tap Retry Sync in a few seconds."
                    onProgress(CatalogSyncProgress(cachedCatalog.size, 0, 0, msg))
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                marketRes.isSuccess && marketRes.body != null -> {
                    val parsed = parseMarketsList(marketRes.body)
                    if (parsed.isNotEmpty()) {
                        discoveredMarkets = parsed
                    }
                }
            }
        }

        if (priorityMarket != "all") {
            marketsToFetch.add(priorityMarket.lowercase(Locale.US))
        }
        if (discoveredMarkets.isNotEmpty()) {
            marketsToFetch.addAll(discoveredMarkets)
        } else {
            marketsToFetch.addAll(
                listOf(
                    "us_stocks",
                    "forex",
                    "crypto",
                    "futures",
                    "commodities",
                    "indices",
                    "uk_stocks",
                    "ca_stocks",
                    "cme",
                )
            )
        }

        val orderedMarkets = marketsToFetch.toList()
        var loadedCount = 0
        var lastError: String? = null

        for (market in orderedMarkets) {
            val mktKey = market.lowercase(Locale.US)
            if (!forceRefresh && pairsByMarket[mktKey]?.isNotEmpty() == true) {
                loadedCount += 1
                continue
            }

            val outcome = fetchPairsForMarket(cleanKey, mktKey)
            if (outcome.unauthorized) {
                val msg = outcome.error ?: "Invalid LSE API key (HTTP 401)"
                onProgress(CatalogSyncProgress(cachedCatalog.size, loadedCount, orderedMarkets.size, msg))
                return@withContext Result.failure(IllegalStateException(msg))
            }
            if (outcome.rateLimited) {
                val msg = outcome.error ?: "LSE rate limit reached (60/min). Partial catalog loaded."
                onProgress(CatalogSyncProgress(cachedCatalog.size, loadedCount, orderedMarkets.size, msg))
                return@withContext Result.failure(IllegalStateException(msg))
            }

            if (outcome.items.isNotEmpty()) {
                pairsByMarket[mktKey] = outcome.items
                rebuildMergedCatalog()
            } else if (outcome.error != null) {
                lastError = outcome.error
            }
            loadedCount += 1
            onProgress(
                CatalogSyncProgress(
                    totalSymbols = cachedCatalog.size,
                    loadedMarkets = loadedCount,
                    totalMarkets = orderedMarkets.size,
                    error = null,
                )
            )
            // Polite spacing to respect LSE 60 req/min
            delay(120L)
        }

        val finalError = if (pairsByMarket.isEmpty()) {
            lastError ?: "Could not sync LSE symbol catalog. You can still add any symbol directly."
        } else {
            null
        }
        onProgress(CatalogSyncProgress(cachedCatalog.size, loadedCount, orderedMarkets.size, finalError))
        if (finalError != null) {
            Result.failure(IllegalStateException(finalError))
        } else {
            Result.success(cachedCatalog)
        }
    }

    /**
     * Instantaneous in-memory search across the entire synced LSE catalog + curated popular LSE instruments.
     * Zero redundant HTTP calls per keystroke (preserves LSE's 60 req/min rate limit!).
     */
    suspend fun searchSymbols(
        apiKey: String,
        query: String,
        marketFilter: String = "all",
    ): Result<List<SearchSymbolCandidate>> = withContext(Dispatchers.Default) {
        val cleanQuery = query.trim()
        val qLower = cleanQuery.lowercase(Locale.US)
        val qCompact = normalizeSym(cleanQuery)
        val catalog = cachedCatalog

        val marketScoped = if (marketFilter == "all") {
            catalog
        } else {
            catalog.filter { item ->
                val m = item.lseMarket.lowercase(Locale.US)
                when (marketFilter.lowercase(Locale.US)) {
                    "futures" -> m == "futures" || m == "cme"
                    else -> m == marketFilter.lowercase(Locale.US)
                }
            }
        }

        val matched = if (qLower.isEmpty()) {
            marketScoped.take(150)
        } else {
            marketScoped.filter { item ->
                item.displayTicker.lowercase(Locale.US).contains(qLower) ||
                    item.lseSymbol.lowercase(Locale.US).contains(qLower) ||
                    normalizeSym(item.lseSymbol).contains(qCompact) ||
                    item.name.lowercase(Locale.US).contains(qLower) ||
                    item.exchange.lowercase(Locale.US).contains(qLower) ||
                    item.lseMarket.lowercase(Locale.US).contains(qLower)
            }.sortedWith(
                compareBy<SearchSymbolCandidate>(
                    { scoreMatch(it, qLower, qCompact) },
                    { it.displayTicker.length },
                    { it.displayTicker },
                )
            ).take(150)
        }

        Result.success(matched)
    }

    private fun rebuildMergedCatalog() {
        val merged = linkedMapOf<String, SearchSymbolCandidate>()
        // Prioritize real live LSE catalog entries first (they carry exact server symbols & lastDate)
        pairsByMarket.values.forEach { list ->
            list.forEach { item ->
                val key = "${item.lseMarket.lowercase(Locale.US)}:${item.lseSymbol.uppercase(Locale.US)}"
                merged[key] = item
            }
        }
        // Keep popular curated symbols available if not yet in live map
        PopularLseCatalog.all.forEach { item ->
            val key = "${item.lseMarket.lowercase(Locale.US)}:${item.lseSymbol.uppercase(Locale.US)}"
            merged.putIfAbsent(key, item)
        }
        cachedCatalog = merged.values.toList()
    }

    private data class MarketPairsOutcome(
        val items: List<SearchSymbolCandidate>,
        val error: String? = null,
        val rateLimited: Boolean = false,
        val unauthorized: Boolean = false,
    )

    private fun fetchPairsForMarket(apiKey: String, market: String): MarketPairsOutcome {
        val encMarket = URLEncoder.encode(market, "UTF-8")
        val urlBuilders = listOf(
            "$downloadBase/pairs?market=$encMarket",
            "$downloadBase/pairs/$encMarket",
            "$downloadBase/catalog?market=$encMarket",
            "$downloadBase/catalogue?market=$encMarket",
            "$apiBase/pairs?market=$encMarket",
        )

        // If we already discovered which endpoint pattern LSE uses, try ONLY that pattern first!
        val orderedIndices = if (workingPairsPatternIdx in urlBuilders.indices) {
            listOf(workingPairsPatternIdx)
        } else {
            urlBuilders.indices.toList()
        }

        var lastError: String? = null
        for (idx in orderedIndices) {
            val url = urlBuilders[idx]
            val resp = executeRawGetWithStatus(apiKey, url)
            when {
                resp.code == 401 -> {
                    return MarketPairsOutcome(
                        items = emptyList(),
                        error = extractErrorMessage(resp.body) ?: "Invalid LSE API key (HTTP 401)",
                        unauthorized = true,
                    )
                }
                resp.code == 429 -> {
                    return MarketPairsOutcome(
                        items = emptyList(),
                        error = "LSE API rate limit reached (HTTP 429)",
                        rateLimited = true,
                    )
                }
                resp.isSuccess && !resp.body.isNullOrBlank() -> {
                    val parsed = parseSymbolsCatalog(resp.body, fallbackMarket = market)
                    if (parsed.isNotEmpty()) {
                        workingPairsPatternIdx = idx
                        return MarketPairsOutcome(items = parsed)
                    }
                }
                else -> {
                    lastError = extractErrorMessage(resp.body) ?: "HTTP ${resp.code}"
                }
            }
        }
        return MarketPairsOutcome(items = emptyList(), error = lastError)
    }

    private fun scoreMatch(item: SearchSymbolCandidate, qLower: String, qCompact: String): Int {
        val ticker = item.displayTicker.lowercase(Locale.US)
        val sym = item.lseSymbol.lowercase(Locale.US)
        val norm = normalizeSym(item.lseSymbol)
        val name = item.name.lowercase(Locale.US)
        return when {
            ticker == qLower || sym == qLower || norm == qCompact -> 0
            ticker.startsWith(qLower) || sym.startsWith(qLower) || norm.startsWith(qCompact) -> 1
            ticker.contains(qLower) || sym.contains(qLower) || norm.contains(qCompact) -> 2
            name.startsWith(qLower) -> 3
            name.contains(qLower) -> 4
            else -> 5
        }
    }

    private sealed class FetchOutcome {
        data class Success(val candles: List<CandlePoint>) : FetchOutcome()
        data class Unauthorized(val message: String) : FetchOutcome()
        data class RateLimited(val message: String) : FetchOutcome()
        data class NotFound(val message: String) : FetchOutcome()
        data class Error(val message: String) : FetchOutcome()
    }

    private data class RawHttpResponse(
        val code: Int,
        val isSuccess: Boolean,
        val body: String?,
    )

    private fun executeCandleRequest(apiKey: String, url: String): FetchOutcome {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("X-API-Key", apiKey)
                .header("Accept", "application/json, text/csv, */*")
                .build()

            client.newCall(request).execute().use { response ->
                val body = readBodySafely(response)
                when (response.code) {
                    401 -> return FetchOutcome.Unauthorized(
                        extractErrorMessage(body) ?: "Unauthorized LSE API key (HTTP 401)"
                    )
                    429 -> {
                        recordRateLimit(response.header("Retry-After"))
                        return FetchOutcome.RateLimited(
                            extractErrorMessage(body) ?: "LSE rate limit reached (HTTP 429). Wait a few seconds."
                        )
                    }
                    404 -> return FetchOutcome.NotFound(
                        extractErrorMessage(body) ?: "Symbol not found (HTTP 404)"
                    )
                }
                if (!response.isSuccessful) {
                    return FetchOutcome.Error(extractErrorMessage(body) ?: "HTTP ${response.code}")
                }

                val trimmed = body.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                if (trimmed.isEmpty()) {
                    return FetchOutcome.Success(emptyList())
                }

                // Handle async/redirect JSON export response (`{"download_url": "..."}`) if LSE returns one
                if (trimmed.startsWith("{")) {
                    val redirectUrl = extractDownloadUrl(trimmed)
                    if (redirectUrl != null) {
                        return executeCandleRequest(apiKey, redirectUrl)
                    }
                }

                val parsed = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    parseJsonCandles(trimmed)
                } else {
                    parseCsvCandles(trimmed)
                }
                FetchOutcome.Success(parsed)
            }
        } catch (t: Throwable) {
            FetchOutcome.Error(t.localizedMessage ?: "Network error")
        }
    }

    private fun executeRawGetWithStatus(apiKey: String, url: String): RawHttpResponse {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("X-API-Key", apiKey)
                .header("Accept", "application/json, text/csv, */*")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 429) {
                    recordRateLimit(resp.header("Retry-After"))
                }
                val body = readBodySafely(resp)
                RawHttpResponse(resp.code, resp.isSuccessful, body)
            }
        } catch (t: Throwable) {
            RawHttpResponse(-1, false, t.localizedMessage)
        }
    }

    private fun readBodySafely(response: okhttp3.Response): String {
        val rawBytes = response.body?.bytes() ?: return ""
        if (rawBytes.size >= 2 && rawBytes[0] == 0x1f.toByte() && rawBytes[1] == 0x8b.toByte()) {
            return try {
                GZIPInputStream(ByteArrayInputStream(rawBytes)).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: Throwable) {
                rawBytes.toString(Charsets.UTF_8)
            }
        }
        return rawBytes.toString(Charsets.UTF_8)
    }

    private fun recordRateLimit(retryAfterHeader: String?) {
        val retrySec = retryAfterHeader?.trim()?.toLongOrNull()?.coerceIn(3L, 20L) ?: 6L
        rateLimitedUntilMs = System.currentTimeMillis() + retrySec * 1000L
    }

    private fun checkRateLimitWindow(): Long? {
        val remainingMs = rateLimitedUntilMs - System.currentTimeMillis()
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L) else null
    }

    private fun extractDownloadUrl(jsonRaw: String): String? {
        return try {
            val obj = JSONObject(jsonRaw)
            val url = obj.optString("download_url")
                .ifBlank { obj.optString("file_url") }
                .ifBlank { obj.optString("url") }
                .trim()
            if (url.startsWith("http://") || url.startsWith("https://")) url else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun fallbackBaseTimeframe(lseInterval: String): String? = when (lseInterval.lowercase(Locale.US)) {
        "3m" -> "1m"
        "5m" -> "1m"
        "15m" -> "5m"
        "30m" -> "15m"
        "4h" -> "1h"
        else -> null
    }

    private fun parseMarketsList(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val markets = linkedSetOf<String>()
        try {
            when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        when (val item = arr.opt(i)) {
                            is String -> if (item.isNotBlank()) markets.add(item.trim())
                            is JSONObject -> {
                                val slug = item.optString("market")
                                    .ifBlank { item.optString("id") }
                                    .ifBlank { item.optString("slug") }
                                    .ifBlank { item.optString("code") }
                                    .ifBlank { item.optString("name") }
                                    .trim()
                                if (slug.isNotEmpty()) markets.add(slug)
                            }
                        }
                    }
                }
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    val arr = obj.optJSONArray("markets")
                        ?: obj.optJSONArray("data")
                        ?: obj.optJSONArray("items")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            when (val item = arr.opt(i)) {
                                is String -> if (item.isNotBlank()) markets.add(item.trim())
                                is JSONObject -> {
                                    val slug = item.optString("market")
                                        .ifBlank { item.optString("id") }
                                        .ifBlank { item.optString("slug") }
                                        .trim()
                                    if (slug.isNotEmpty()) markets.add(slug)
                                }
                            }
                        }
                    } else {
                        val mapObj = obj.optJSONObject("markets") ?: obj
                        val keys = mapObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            if (k !in setOf("status", "count", "total", "message", "error", "ok")) {
                                markets.add(k)
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Ignore malformed JSON
        }
        return markets.toList()
    }

    private fun buildSeriesResult(candles: List<CandlePoint>): CandleSeriesResult {
        val latest = candles.lastOrNull()
        val first = candles.firstOrNull()
        val dayHigh = candles.maxOfOrNull { it.high.toDouble() }
        val dayLow = candles.minOfOrNull { it.low.toDouble() }
        return CandleSeriesResult(
            candles = candles,
            lastPrice = latest?.close?.toDouble(),
            previousClose = first?.open?.toDouble(),
            dayOpen = first?.open?.toDouble(),
            dayHigh = dayHigh,
            dayLow = dayLow,
        )
    }

    private fun parseJsonCandles(raw: String): List<CandlePoint> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()

        val rowsArray: JSONArray? = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("rows")
                    ?: obj.optJSONArray("candles")
                    ?: obj.optJSONArray("data")
                    ?: obj.optJSONArray("bars")
                    ?: obj.optJSONArray("preview")
                    ?: obj.optJSONArray("results")
            }
            else -> null
        }

        if (rowsArray == null) return emptyList()
        val result = ArrayList<CandlePoint>(rowsArray.length())

        for (i in 0 until rowsArray.length()) {
            val item = rowsArray.opt(i) ?: continue
            when (item) {
                is JSONObject -> {
                    val timeSec = parseAnyTimestamp(
                        item.opt("time")
                            ?: item.opt("timestamp")
                            ?: item.opt("ts")
                            ?: item.opt("t")
                            ?: item.opt("datetime")
                            ?: item.opt("date")
                            ?: item.opt("bar_time")
                            ?: item.opt("ts_utc")
                            ?: item.opt("bucket")
                    ) ?: continue

                    val open = optFloat(item, "open", "o", "Open") ?: continue
                    val high = optFloat(item, "high", "h", "High") ?: continue
                    val low = optFloat(item, "low", "l", "Low", "level") ?: continue
                    val close = optFloat(item, "close", "c", "Close") ?: continue
                    val volume = optFloat(item, "volume", "v", "vol", "Volume") ?: 0f

                    result.add(CandlePoint(timeSec, open, high, low, close, volume))
                }

                is JSONArray -> {
                    if (item.length() >= 5) {
                        val timeSec = parseAnyTimestamp(item.opt(0)) ?: continue
                        val open = item.optDouble(1, Double.NaN).toFloat()
                        val high = item.optDouble(2, Double.NaN).toFloat()
                        val low = item.optDouble(3, Double.NaN).toFloat()
                        val close = item.optDouble(4, Double.NaN).toFloat()
                        val vol = if (item.length() >= 6) item.optDouble(5, 0.0).toFloat() else 0f
                        if (open.isFinite() && high.isFinite() && low.isFinite() && close.isFinite()) {
                            result.add(CandlePoint(timeSec, open, high, low, close, vol))
                        }
                    }
                }
            }
        }
        return result
    }

    private fun parseCsvCandles(rawCsv: String): List<CandlePoint> {
        val lines = rawCsv.lineSequence()
            .map { it.trim().trimStart('\uFEFF') }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 2) return emptyList()

        val delimiter = if (lines.first().contains('\t') && !lines.first().contains(',')) '\t' else ','
        val header = lines.first().split(delimiter).map {
            it.trim().trim('"').lowercase(Locale.US)
        }
        val timeIdx = header.indexOfFirst {
            it in setOf("time", "timestamp", "datetime", "date", "t", "ts", "bucket") ||
                it.contains("time") || it.contains("date") || it.startsWith("ts")
        }.takeIf { it >= 0 } ?: 0
        val openIdx = header.indexOfFirst { it in setOf("open", "o") || it.startsWith("open") }
            .takeIf { it >= 0 } ?: 1
        val highIdx = header.indexOfFirst { it in setOf("high", "h") || it.startsWith("high") }
            .takeIf { it >= 0 } ?: 2
        val lowIdx = header.indexOfFirst { it in setOf("low", "l", "level") || it.startsWith("low") }
            .takeIf { it >= 0 } ?: 3
        val closeIdx = header.indexOfFirst { it in setOf("close", "c") || it.startsWith("close") }
            .takeIf { it >= 0 } ?: 4
        val volIdx = header.indexOfFirst { it in setOf("volume", "v", "vol") || it.contains("vol") }

        val out = ArrayList<CandlePoint>(lines.size - 1)
        for (i in 1 until lines.size) {
            val cols = lines[i].split(delimiter)
            val maxNeeded = maxOf(timeIdx, openIdx, highIdx, lowIdx, closeIdx)
            if (cols.size <= maxNeeded) continue
            val timeSec = parseAnyTimestamp(cols[timeIdx].trim().trim('"')) ?: continue
            val open = cols[openIdx].trim().trim('"').toFloatOrNull() ?: continue
            val high = cols[highIdx].trim().trim('"').toFloatOrNull() ?: continue
            val low = cols[lowIdx].trim().trim('"').toFloatOrNull() ?: continue
            val close = cols[closeIdx].trim().trim('"').toFloatOrNull() ?: continue
            val vol = if (volIdx in cols.indices) cols[volIdx].trim().trim('"').toFloatOrNull() ?: 0f else 0f
            out.add(CandlePoint(timeSec, open, high, low, close, vol))
        }
        return out
    }

    private fun parseSymbolsCatalog(
        raw: String,
        fallbackMarket: String = "us_stocks",
    ): List<SearchSymbolCandidate> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val list = mutableListOf<SearchSymbolCandidate>()

        try {
            if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
                // CSV / plain-line symbol list fallback
                val lines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                val startIdx = if (lines.firstOrNull()?.lowercase(Locale.US)?.contains("symbol") == true ||
                    lines.firstOrNull()?.lowercase(Locale.US)?.contains("pair") == true
                ) 1 else 0
                for (i in startIdx until lines.size) {
                    val cols = lines[i].split(',')
                    val sym = cols.firstOrNull()?.trim()?.trim('"').orEmpty()
                    if (sym.isNotEmpty() && sym.length <= 24) {
                        val name = cols.getOrNull(1)?.trim()?.trim('"')?.ifBlank { sym } ?: sym
                        list.add(buildCandidate(fallbackMarket, sym, name, defaultExchangeForMarket(fallbackMarket)))
                    }
                }
                return list
            }

            val arr: JSONArray? = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("pairs")
                        ?: obj.optJSONArray("symbols")
                        ?: obj.optJSONArray("instruments")
                        ?: obj.optJSONArray("data")
                        ?: obj.optJSONArray("rows")
                        ?: obj.optJSONArray("items")
                        ?: obj.optJSONArray("results")
                        ?: run {
                            val mapObj = obj.optJSONObject("pairs")
                                ?: obj.optJSONObject("symbols")
                                ?: obj.optJSONObject("data")
                                ?: obj
                            val keys = mapObj.keys()
                            while (keys.hasNext()) {
                                val symKey = keys.next().trim()
                                if (symKey.isEmpty() ||
                                    symKey in setOf("status", "market", "count", "total", "message", "error", "ok")
                                ) {
                                    continue
                                }
                                val meta = mapObj.optJSONObject(symKey)
                                val mkt = meta?.optString("market")?.ifBlank { fallbackMarket } ?: fallbackMarket
                                val name = meta?.optString("name")
                                    ?.ifBlank { meta.optString("description") }
                                    ?.ifBlank { symKey } ?: symKey
                                val exch = meta?.optString("exchange")?.ifBlank { defaultExchangeForMarket(mkt) }
                                    ?: defaultExchangeForMarket(mkt)
                                val lastDate = meta?.optString("last_date")
                                    ?.ifBlank { meta.optString("end_date") }
                                    ?.ifBlank { null }
                                list.add(buildCandidate(mkt, symKey, name, exch, lastDate))
                            }
                            null
                        }
                }
                else -> null
            }

            if (arr != null) {
                for (i in 0 until arr.length()) {
                    when (val item = arr.opt(i)) {
                        is String -> {
                            val sym = item.trim()
                            if (sym.isNotEmpty()) {
                                list.add(
                                    buildCandidate(
                                        market = fallbackMarket,
                                        lseSym = sym,
                                        name = sym,
                                        exchange = defaultExchangeForMarket(fallbackMarket),
                                    )
                                )
                            }
                        }
                        is JSONObject -> {
                            val sym = item.optString("symbol")
                                .ifBlank { item.optString("pair") }
                                .ifBlank { item.optString("ticker") }
                                .ifBlank { item.optString("instrument") }
                                .ifBlank { item.optString("code") }
                                .trim()
                            if (sym.isEmpty()) continue
                            val market = item.optString("market").ifBlank { fallbackMarket }
                            val name = item.optString("name")
                                .ifBlank { item.optString("description") }
                                .ifBlank { sym }
                            val exchange = item.optString("exchange")
                                .ifBlank { defaultExchangeForMarket(market) }
                            val lastDate = item.optString("last_date")
                                .ifBlank { item.optString("end_date") }
                                .ifBlank { null }
                            list.add(buildCandidate(market, sym, name, exchange, lastDate))
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Ignore malformed response
        }
        return list
    }

    private fun buildCandidate(
        market: String,
        lseSym: String,
        name: String,
        exchange: String,
        lastDate: String? = null,
    ): SearchSymbolCandidate {
        val mktLower = market.lowercase(Locale.US)
        val ws = when (mktLower) {
            "futures", "cme" -> LseWsEndpoint.CME
            "forex" -> LseWsEndpoint.CHICAGO
            "crypto", "uk_stocks" -> LseWsEndpoint.LONDON
            "ca_stocks" -> LseWsEndpoint.TSX
            else -> LseWsEndpoint.DATA
        }
        val display = when (mktLower) {
            "forex" -> lseSym.replace("/", "").replace("_", "")
            "crypto" -> lseSym.replace("/", "").replace("_", "")
            else -> lseSym
        }
        return SearchSymbolCandidate(
            lseMarket = market,
            lseSymbol = lseSym,
            displayTicker = display,
            name = name,
            exchange = exchange,
            wsEndpoint = ws,
            lastDate = lastDate,
        )
    }

    private fun defaultExchangeForMarket(market: String): String = when (market.lowercase(Locale.US)) {
        "futures", "cme" -> "CME"
        "us_stocks" -> "US"
        "uk_stocks" -> "LSE"
        "ca_stocks" -> "TSX"
        "forex" -> "FX"
        "crypto" -> "CRYPTO"
        "commodities" -> "CMDTY"
        "indices" -> "INDEX"
        else -> market.uppercase(Locale.US)
    }

    private fun normalizeSym(raw: String): String =
        raw.lowercase(Locale.US)
            .replace("/", "")
            .replace("_", "")
            .replace("-", "")
            .replace("1!", "")
            .replace(".f", "")
            .trim()

    private fun formatUtcDate(timeMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(timeMs))
    }

    private fun intervalToSeconds(interval: String): Int = when (interval.lowercase(Locale.US)) {
        "1s" -> 1
        "5s" -> 5
        "15s" -> 15
        "30s" -> 30
        "1m" -> 60
        "3m" -> 180
        "5m" -> 300
        "15m" -> 900
        "30m" -> 1800
        "1h" -> 3600
        "4h" -> 14400
        "1d" -> 86400
        "1w" -> 604800
        "1mo" -> 2592000
        else -> 3600
    }

    private fun optFloat(obj: JSONObject, vararg keys: String): Float? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val d = obj.optDouble(k, Double.NaN)
                if (!d.isNaN() && !d.isInfinite()) return d.toFloat()
                val s = obj.optString(k).toFloatOrNull()
                if (s != null && s.isFinite()) return s
            }
        }
        return null
    }

    private fun extractErrorMessage(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(body)
            obj.optString("message").ifBlank {
                obj.optString("error").ifBlank { obj.optString("detail").ifBlank { null } }
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private val isoPatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSSXXX",
            "yyyy-MM-dd HH:mm:ssXXX",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
        )

        fun parseAnyTimestamp(raw: Any?): Long? {
            if (raw == null) return null
            when (raw) {
                is Number -> {
                    val v = raw.toLong()
                    return when {
                        v > 10_000_000_000_000_000L -> v / 1_000_000_000L
                        v > 10_000_000_000_000L -> v / 1_000_000L
                        v > 10_000_000_000L -> v / 1000L
                        else -> v
                    }
                }
                is String -> {
                    val s = raw.trim().trim('"')
                    if (s.isEmpty()) return null
                    s.toLongOrNull()?.let { return parseAnyTimestamp(it) }
                    s.toDoubleOrNull()?.let { return parseAnyTimestamp(it.toLong()) }
                    val normalized = s
                        .replace(" UTC", "Z")
                        .replace(Regex("\\.(\\d{3})\\d+"), ".$1")
                        .replace(Regex("\\+00:00$"), "Z")
                    for (pattern in isoPatterns) {
                        try {
                            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            val parsed = sdf.parse(normalized)
                            if (parsed != null) return parsed.time / 1000L
                        } catch (_: Throwable) {
                            // Try next pattern
                        }
                    }
                }
            }
            return null
        }
    }
}

object PopularLseCatalog {
    val all: List<SearchSymbolCandidate> = listOf(
        // CME / Futures
        SearchSymbolCandidate("futures", "NQ", "NQ1!", "NASDAQ 100 E-mini Futures", "CME", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "ES", "ES1!", "S&P 500 E-mini Futures", "CME", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "YM", "YM1!", "E-mini Dow Jones ($5) Futures", "CBOT", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "GC", "GC1!", "Gold Futures", "COMEX", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "SI", "SI1!", "Silver Futures", "COMEX", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "CL", "CL1!", "Crude Oil WTI Futures", "NYMEX", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "NG", "NG1!", "Natural Gas Futures", "NYMEX", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "RTY", "RTY1!", "E-mini Russell 2000 Futures", "CME", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "ZB", "ZB1!", "U.S. Treasury Bond Futures", "CBOT", LseWsEndpoint.CME),
        SearchSymbolCandidate("futures", "ZN", "ZN1!", "10-Year T-Note Futures", "CBOT", LseWsEndpoint.CME),
        // US Stocks & ETFs
        SearchSymbolCandidate("us_stocks", "AAPL", "AAPL", "Apple Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "NVDA", "NVDA", "NVIDIA Corporation", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "TSLA", "TSLA", "Tesla Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "MSFT", "MSFT", "Microsoft Corporation", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "AMZN", "AMZN", "Amazon.com Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "META", "META", "Meta Platforms Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "GOOGL", "GOOGL", "Alphabet Inc. Class A", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "AMD", "AMD", "Advanced Micro Devices Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "NFLX", "NFLX", "Netflix Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "JPM", "JPM", "JPMorgan Chase & Co.", "NYSE", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "SPY", "SPY", "SPDR S&P 500 ETF Trust", "NYSE ARCA", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "QQQ", "QQQ", "Invesco QQQ Trust", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "IWM", "IWM", "iShares Russell 2000 ETF", "NYSE ARCA", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "GLD", "GLD", "SPDR Gold Shares ETF", "NYSE ARCA", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "COIN", "COIN", "Coinbase Global Inc.", "NASDAQ", LseWsEndpoint.DATA),
        SearchSymbolCandidate("us_stocks", "PLTR", "PLTR", "Palantir Technologies Inc.", "NASDAQ", LseWsEndpoint.DATA),
        // Forex (LSE canonical underscore format)
        SearchSymbolCandidate("forex", "EUR_USD", "EURUSD", "Euro / U.S. Dollar", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "GBP_USD", "GBPUSD", "British Pound / U.S. Dollar", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "USD_JPY", "USDJPY", "U.S. Dollar / Japanese Yen", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "AUD_USD", "AUDUSD", "Australian Dollar / U.S. Dollar", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "USD_CAD", "USDCAD", "U.S. Dollar / Canadian Dollar", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "USD_CHF", "USDCHF", "U.S. Dollar / Swiss Franc", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "NZD_USD", "NZDUSD", "New Zealand Dollar / U.S. Dollar", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "EUR_GBP", "EURGBP", "Euro / British Pound", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "EUR_JPY", "EURJPY", "Euro / Japanese Yen", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "GBP_JPY", "GBPJPY", "British Pound / Japanese Yen", "FX", LseWsEndpoint.CHICAGO),
        SearchSymbolCandidate("forex", "XAU_USD", "XAUUSD", "Gold Spot / U.S. Dollar", "FX", LseWsEndpoint.DATA),
        SearchSymbolCandidate("forex", "XAG_USD", "XAGUSD", "Silver Spot / U.S. Dollar", "FX", LseWsEndpoint.DATA),
        // Crypto (LSE canonical USDT format)
        SearchSymbolCandidate("crypto", "BTCUSDT", "BTCUSD", "Bitcoin / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("crypto", "ETHUSDT", "ETHUSD", "Ethereum / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("crypto", "SOLUSDT", "SOLUSD", "Solana / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("crypto", "XRPUSDT", "XRPUSD", "XRP / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("crypto", "BNBUSDT", "BNBUSD", "BNB / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("crypto", "ADAUSDT", "ADAUSD", "Cardano / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("crypto", "DOGEUSDT", "DOGEUSD", "Dogecoin / Tether USD", "CRYPTO", LseWsEndpoint.LONDON),
        // Indices & Commodities
        SearchSymbolCandidate("indices", "DXY", "DXY", "U.S. Dollar Currency Index", "ICE", LseWsEndpoint.DATA),
        SearchSymbolCandidate("indices", "SPX", "SPX", "S&P 500 Index", "INDEX", LseWsEndpoint.DATA),
        SearchSymbolCandidate("indices", "NDX", "NDX", "NASDAQ 100 Index", "INDEX", LseWsEndpoint.DATA),
        SearchSymbolCandidate("indices", "DJI", "DJI", "Dow Jones Industrial Average", "INDEX", LseWsEndpoint.DATA),
        SearchSymbolCandidate("commodities", "XAU_USD", "XAUUSD", "Gold Spot", "CMDTY", LseWsEndpoint.DATA),
        SearchSymbolCandidate("commodities", "XAG_USD", "XAGUSD", "Silver Spot", "CMDTY", LseWsEndpoint.DATA),
        SearchSymbolCandidate("commodities", "WTI", "WTI", "WTI Crude Oil", "CMDTY", LseWsEndpoint.DATA),
        // UK & Canadian Stocks
        SearchSymbolCandidate("uk_stocks", "VOD.L", "VOD.L", "Vodafone Group Plc", "LSE", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("uk_stocks", "SHEL.L", "SHEL.L", "Shell Plc", "LSE", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("uk_stocks", "HSBA.L", "HSBA.L", "HSBC Holdings Plc", "LSE", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("uk_stocks", "AZN.L", "AZN.L", "AstraZeneca Plc", "LSE", LseWsEndpoint.LONDON),
        SearchSymbolCandidate("ca_stocks", "RY.TO", "RY.TO", "Royal Bank of Canada", "TSX", LseWsEndpoint.TSX),
        SearchSymbolCandidate("ca_stocks", "TD.TO", "TD.TO", "Toronto-Dominion Bank", "TSX", LseWsEndpoint.TSX),
        SearchSymbolCandidate("ca_stocks", "SHOP.TO", "SHOP.TO", "Shopify Inc.", "TSX", LseWsEndpoint.TSX),
    )
}
