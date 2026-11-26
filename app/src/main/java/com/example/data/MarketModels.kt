package com.example.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class BadgeStyle {
    INDEX_100,
    INDEX_30,
    INDEX_500,
    GOLD_BARS,
    SILVER_BARS,
    FOREX_EU_US,
    FOREX_GB_US,
    DOLLAR_INDEX,
    CRYPTO_BTC,
    GENERIC,
}

enum class LseWsEndpoint(val url: String) {
    CME("wss://cme.londonstrategicedge.com/v1/stream"),
    CHICAGO("wss://chicago-ws.londonstrategicedge.com"),
    DATA("wss://data-ws.londonstrategicedge.com"),
    LONDON("wss://london-ws.londonstrategicedge.com"),
    TSX("wss://tsx-ws.londonstrategicedge.com"),
}

enum class WsConnectionState {
    DISCONNECTED,
    CONNECTING,
    AUTHENTICATED,
    ERROR,
}

/**
 * Resolves live CME/CBOT/COMEX/NYMEX front-month contract codes (e.g., ESZ6, NQZ6, GCZ6, YMZ6, SIZ6)
 * and normalizes futures aliases so WebSocket ticks from `cme.londonstrategicedge.com/v1/stream`,
 * `chicago-ws.londonstrategicedge.com`, and `data-ws.londonstrategicedge.com` map cleanly.
 */
object FuturesContractResolver {
    private val monthCodes = charArrayOf(
        'F', 'G', 'H', 'J', 'K', 'M', 'N', 'Q', 'U', 'V', 'X', 'Z'
    )

    // Quarterly H(3), M(6), U(9), Z(12)
    private val quarterlyMonths = intArrayOf(3, 6, 9, 12)

    // COMEX Gold active months: G(2), J(4), M(6), Q(8), V(10), Z(12)
    private val goldMonths = intArrayOf(2, 4, 6, 8, 10, 12)

    // COMEX Silver active months: H(3), K(5), N(7), U(9), Z(12)
    private val silverMonths = intArrayOf(3, 5, 7, 9, 12)

    private val contractSuffixRegex = Regex("^([A-Z]{1,4})([FGHJKMNQUVXZ])(\\d{1,4})$")

    fun rootSymbol(raw: String): String {
        val cleaned = raw.uppercase(Locale.US)
            .replace("1!", "")
            .replace(".F", "")
            .replace("=F", "")
            .replace("/", "")
            .trim()
        val match = contractSuffixRegex.matchEntire(cleaned)
        return if (match != null) match.groupValues[1] else cleaned
    }

    fun frontMonthShortCode(rootRaw: String, nowMs: Long = System.currentTimeMillis()): String {
        val root = rootSymbol(rootRaw)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMs
        }
        val currentMonth = cal.get(Calendar.MONTH) + 1 // 1..12
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val currentYear = cal.get(Calendar.YEAR)

        val schedule = when (root) {
            "GC", "MGC" -> goldMonths
            "SI", "SIL" -> silverMonths
            "CL", "MCL", "NG", "RB", "HO" -> intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
            else -> quarterlyMonths
        }

        // Roll forward if we're past the 18th of an expiry month
        var chosenMonth = schedule.firstOrNull { m ->
            m > currentMonth || (m == currentMonth && currentDay <= 18)
        }
        var chosenYear = currentYear
        if (chosenMonth == null) {
            chosenMonth = schedule.first()
            chosenYear = currentYear + 1
        }
        val monthChar = monthCodes[(chosenMonth - 1).coerceIn(0, 11)]
        val yearDigit = chosenYear % 10
        return "$root$monthChar$yearDigit"
    }

    fun frontMonthDisplayLabel(rootRaw: String, nowMs: Long = System.currentTimeMillis()): String {
        val shortCode = frontMonthShortCode(rootRaw, nowMs)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMs
        }
        val decade = (cal.get(Calendar.YEAR) / 10) * 10
        val lastDigit = shortCode.last().digitToIntOrNull() ?: (cal.get(Calendar.YEAR) % 10)
        val fullYear = if (decade + lastDigit < cal.get(Calendar.YEAR)) decade + 10 + lastDigit else decade + lastDigit
        return "${shortCode.dropLast(1)}$fullYear"
    }

    /**
     * Generates the priority list of WebSocket subscription symbols for a futures instrument.
     * Example for NQ: ["NQZ6", "NQ", "NQ.F"]
     */
    fun wsSubscriptionCandidates(symbol: MarketSymbol): List<String> {
        if (!symbol.isFutures) return listOf(symbol.wsSymbol)
        val root = rootSymbol(symbol.lseSymbol)
        val frontShort = frontMonthShortCode(root)
        return linkedSetOf(
            frontShort,
            symbol.wsSymbol,
            root,
            "$root.F",
        ).filter { it.isNotBlank() }
    }
}

data class MarketSymbol(
    val id: String,
    val displayTicker: String,
    val lseMarket: String,
    val lseSymbol: String,
    val wsSymbol: String,
    val wsEndpoint: LseWsEndpoint,
    val contractLabel: String,
    val name: String,
    val exchange: String,
    val currency: String = "USD",
    val decimals: Int = 2,
    val badgeStyle: BadgeStyle = BadgeStyle.GENERIC,
    val isFlagged: Boolean = false,
    val lastPrice: Double? = null,
    val bid: Double? = null,
    val ask: Double? = null,
    val previousClose: Double? = null,
    val dayOpen: Double? = null,
    val dayHigh: Double? = null,
    val dayLow: Double? = null,
    val change: Double? = null,
    val changePercent: Double? = null,
    val lastTickDirection: Int = 0, // +1 up, -1 down, 0 neutral
    val isQuoteLoading: Boolean = false,
) {
    val isPositive: Boolean
        get() = (change ?: 0.0) >= 0.0

    val isFutures: Boolean
        get() = lseMarket.equals("futures", ignoreCase = true) ||
            lseMarket.equals("cme", ignoreCase = true) ||
            wsEndpoint == LseWsEndpoint.CME ||
            displayTicker.endsWith("1!")
}

data class CandlePoint(
    val timeSec: Long,
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val volume: Float = 0f,
)

data class RealtimeTick(
    val symbol: String,
    val price: Double,
    val bid: Double? = null,
    val ask: Double? = null,
    val volume: Double = 0.0,
    val timestampSec: Long = System.currentTimeMillis() / 1000L,
    val sourceEndpoint: LseWsEndpoint = LseWsEndpoint.DATA,
)

data class CandleSeriesResult(
    val candles: List<CandlePoint>,
    val lastPrice: Double?,
    val previousClose: Double?,
    val dayOpen: Double?,
    val dayHigh: Double?,
    val dayLow: Double?,
)

enum class TimeframeUnit(
    val suffix: String,
    val secondsMultiplier: Int,
    val displayName: String,
) {
    SECONDS("s", 1, "Seconds"),
    MINUTES("m", 60, "Minutes"),
    HOURS("h", 3600, "Hours"),
    DAYS("D", 86400, "Days"),
    WEEKS("W", 604800, "Weeks"),
    MONTHS("M", 2592000, "Months"),
}

data class ChartTimeframe(
    val value: Int,
    val unit: TimeframeUnit,
    val isCustom: Boolean = false,
) : Comparable<ChartTimeframe> {

    val id: String
        get() = "${value}${unit.suffix}"

    val name: String
        get() = id

    val label: String
        get() = id

    val shortHeader: String
        get() = when (unit) {
            TimeframeUnit.SECONDS -> "${value}s"
            TimeframeUnit.MINUTES -> "$value"
            TimeframeUnit.HOURS -> "${value * 60}"
            TimeframeUnit.DAYS -> if (value == 1) "D" else "${value}D"
            TimeframeUnit.WEEKS -> if (value == 1) "W" else "${value}W"
            TimeframeUnit.MONTHS -> if (value == 1) "M" else "${value}M"
        }

    val barDurationSeconds: Int
        get() = (value.coerceAtLeast(1) * unit.secondsMultiplier).coerceAtLeast(1)

    val isSecondsBased: Boolean
        get() = unit == TimeframeUnit.SECONDS

    /**
     * Maps any built-in or custom timeframe to the optimal native LSE Data 3.0 REST interval.
     * When [needsAggregation] is true, LseMarketRepository folds the native interval into
     * exact [barDurationSeconds] candles via CandleSanitizer.aggregateCandles.
     */
    val lseInterval: String
        get() = when (unit) {
            TimeframeUnit.SECONDS -> "${value}s"
            TimeframeUnit.MINUTES -> when {
                value in setOf(1, 3, 5, 15, 30) -> "${value}m"
                value % 30 == 0 -> "30m"
                value % 15 == 0 -> "15m"
                value % 5 == 0 -> "5m"
                else -> "1m"
            }
            TimeframeUnit.HOURS -> when {
                value in setOf(1, 4) -> "${value}h"
                value % 4 == 0 -> "4h"
                else -> "1h"
            }
            TimeframeUnit.DAYS -> "1d"
            TimeframeUnit.WEEKS -> "1w"
            TimeframeUnit.MONTHS -> "1mo"
        }

    val needsAggregation: Boolean
        get() {
            if (isSecondsBased) return false
            val nativeDur = when (lseInterval) {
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
                else -> barDurationSeconds
            }
            return barDurationSeconds != nativeDur
        }

    val lookbackDays: Int
        get() = when (unit) {
            TimeframeUnit.SECONDS -> 1
            TimeframeUnit.MINUTES -> when {
                value <= 1 -> 7
                value <= 3 -> 10
                value <= 5 -> 14
                value <= 15 -> 25
                value <= 30 -> 40
                else -> 60
            }
            TimeframeUnit.HOURS -> (value * 60).coerceIn(60, 365)
            TimeframeUnit.DAYS -> (value * 400).coerceIn(400, 1825)
            TimeframeUnit.WEEKS -> (value * 1460).coerceIn(1460, 3650)
            TimeframeUnit.MONTHS -> 3650
        }

    override fun compareTo(other: ChartTimeframe): Int =
        barDurationSeconds.compareTo(other.barDurationSeconds)

    companion object {
        val S1 = ChartTimeframe(1, TimeframeUnit.SECONDS)
        val S5 = ChartTimeframe(5, TimeframeUnit.SECONDS)
        val S15 = ChartTimeframe(15, TimeframeUnit.SECONDS)
        val S30 = ChartTimeframe(30, TimeframeUnit.SECONDS)
        val M1 = ChartTimeframe(1, TimeframeUnit.MINUTES)
        val M3 = ChartTimeframe(3, TimeframeUnit.MINUTES)
        val M5 = ChartTimeframe(5, TimeframeUnit.MINUTES)
        val M15 = ChartTimeframe(15, TimeframeUnit.MINUTES)
        val M30 = ChartTimeframe(30, TimeframeUnit.MINUTES)
        val H1 = ChartTimeframe(1, TimeframeUnit.HOURS)
        val H4 = ChartTimeframe(4, TimeframeUnit.HOURS)
        val D1 = ChartTimeframe(1, TimeframeUnit.DAYS)
        val W1 = ChartTimeframe(1, TimeframeUnit.WEEKS)
        val MO1 = ChartTimeframe(1, TimeframeUnit.MONTHS)

        val defaultTimeframes: List<ChartTimeframe> = listOf(
            S1, S5, S15, S30,
            M1, M3, M5, M15, M30,
            H1, H4,
            D1, W1, MO1,
        )

        fun fromId(raw: String, isCustom: Boolean = false): ChartTimeframe? {
            val trimmed = raw.trim()
            if (trimmed.length < 2) return null
            val unitChar = trimmed.last()
            val num = trimmed.dropLast(1).toIntOrNull()?.takeIf { it > 0 } ?: return null
            val unit = when (unitChar) {
                's', 'S' -> TimeframeUnit.SECONDS
                'm' -> TimeframeUnit.MINUTES
                'h', 'H' -> TimeframeUnit.HOURS
                'D', 'd' -> TimeframeUnit.DAYS
                'W', 'w' -> TimeframeUnit.WEEKS
                'M' -> TimeframeUnit.MONTHS
                else -> return null
            }
            return ChartTimeframe(num, unit, isCustom = isCustom)
        }
    }
}

/**
 * Carries dataset mutation metadata so Lightweight Charts knows whether to reset viewport
 * framing (symbol/timeframe switch) OR seamlessly preserve exact scroll position when
 * prepending older historical bars during infinite scroll-back!
 */
data class SeriesUpdateEvent(
    val version: Int = 0,
    val prependedCount: Int = 0,
    val isReset: Boolean = true,
)

enum class PreviewRange(
    val label: String,
    val lseInterval: String,
    val lookbackDays: Int,
) {
    D1("1D", "5m", 2),
    D5("5D", "15m", 7),
    M1("1M", "1h", 30),
    M3("3M", "1d", 90),
    YTD("YTD", "1d", 180),
    Y1("1Y", "1d", 365),
    Y5("5Y", "1w", 1825),
    ALL("All", "1mo", 3650),
}

enum class ChartStyleType {
    CANDLES,
    HOLLOW,
    BARS,
    LINE,
    AREA,
}

enum class CandleColorPreset {
    MONOCHROME,
    CLASSIC,
    CUSTOM,
}

enum class ChartScaleMode(val label: String) {
    NORMAL("Regular"),
    LOGARITHMIC("Logarithmic"),
    PERCENTAGE("Percentage"),
    INDEXED_TO_100("Indexed to 100"),
}

enum class CrosshairMagnetMode(val label: String) {
    NORMAL("Normal"),
    MAGNET("Magnet (OHLC)"),
}

enum class ChartLineStyle(val label: String) {
    SOLID("Solid"),
    DASHED("Dashed"),
    DOTTED("Dotted"),
}

enum class WatermarkMode(val label: String) {
    HIDDEN("Hidden"),
    SYMBOL("Symbol"),
    SYMBOL_INTERVAL("Symbol & Interval"),
}

enum class ChartTimezone(val label: String, val zoneId: String) {
    UTC("UTC", "UTC"),
    NEW_YORK("(UTC-5) New York", "America/New_York"),
    LONDON("(UTC+0) London", "Europe/London"),
    KOLKATA("(UTC+5:30) Kolkata", "Asia/Kolkata"),
    TOKYO("(UTC+9) Tokyo", "Asia/Tokyo"),
}

data class ChartSettings(
    // Symbol tab
    val styleType: ChartStyleType = ChartStyleType.CANDLES,
    val colorPreset: CandleColorPreset = CandleColorPreset.MONOCHROME,
    val colorBarsByPrevClose: Boolean = false,
    val showBody: Boolean = true,
    val showBorders: Boolean = true,
    val showWicks: Boolean = true,
    val upBodyHex: String = "#FFFFFF",
    val downBodyHex: String = "#B2B5BE",
    val borderUpHex: String = "#5D606B",
    val borderDownHex: String = "#5D606B",
    val wickUpHex: String = "#5D606B",
    val wickDownHex: String = "#5D606B",
    val showLastPriceLine: Boolean = true,
    val precisionOverride: Int? = null,
    val timezone: ChartTimezone = ChartTimezone.NEW_YORK,
    // Status line tab
    val showSymbolTitle: Boolean = true,
    val showMarketStatus: Boolean = true,
    val showOhlcValues: Boolean = true,
    val showBarChangeValues: Boolean = true,
    val showFloatingTooltip: Boolean = true,
    // Scales and lines tab
    val showLastPriceLabel: Boolean = true,
    val showBarCountdown: Boolean = true,
    val showHighLowLabels: Boolean = false,
    val scaleMode: ChartScaleMode = ChartScaleMode.NORMAL,
    val invertScale: Boolean = false,
    val crosshairMagnet: CrosshairMagnetMode = CrosshairMagnetMode.NORMAL,
    // Canvas tab
    val isLightCanvas: Boolean = true,
    val canvasBgHex: String = "#FFFFFF",
    val showVerticalGrid: Boolean = true,
    val showHorizontalGrid: Boolean = true,
    val gridColorHex: String = "#F0F3FA",
    val showCrosshair: Boolean = true,
    val crosshairStyle: ChartLineStyle = ChartLineStyle.DASHED,
    val watermarkMode: WatermarkMode = WatermarkMode.HIDDEN,
    val scaleFontSize: Int = 11,
    val rightOffset: Int = 8,
    val barSpacing: Int = 7,
    // Trading / Realtime & Continuity tab
    val smoothContinuousCandles: Boolean = true,
    val showBidAskLines: Boolean = true,
) {
    companion object {
        fun monochromeLight(): ChartSettings = ChartSettings(
            colorPreset = CandleColorPreset.MONOCHROME,
            isLightCanvas = true,
            canvasBgHex = "#FFFFFF",
            gridColorHex = "#F0F3FA",
            upBodyHex = "#FFFFFF",
            downBodyHex = "#B2B5BE",
            borderUpHex = "#5D606B",
            borderDownHex = "#5D606B",
            wickUpHex = "#5D606B",
            wickDownHex = "#5D606B",
        )

        fun classicLight(): ChartSettings = ChartSettings(
            colorPreset = CandleColorPreset.CLASSIC,
            isLightCanvas = true,
            canvasBgHex = "#FFFFFF",
            gridColorHex = "#F0F3FA",
            upBodyHex = "#089981",
            downBodyHex = "#F23645",
            borderUpHex = "#089981",
            borderDownHex = "#F23645",
            wickUpHex = "#089981",
            wickDownHex = "#F23645",
        )

        fun tradingViewDark(): ChartSettings = ChartSettings(
            colorPreset = CandleColorPreset.CLASSIC,
            isLightCanvas = false,
            canvasBgHex = "#131722",
            gridColorHex = "#1E222D",
            upBodyHex = "#089981",
            downBodyHex = "#F23645",
            borderUpHex = "#089981",
            borderDownHex = "#F23645",
            wickUpHex = "#089981",
            wickDownHex = "#F23645",
        )
    }
}

data class ChartIndicators(
    val showVolume: Boolean = false,
    val showEma20: Boolean = false,
    val showEma50: Boolean = false,
    val showSma200: Boolean = false,
)

enum class DrawingTool {
    CURSOR,
    CROSSHAIR,
    TREND_LINE,
    HORIZONTAL_LINE,
    HORIZONTAL_RAY,
    VERTICAL_LINE,
    RAY,
    LONG_POSITION,
    SHORT_POSITION,
    RECTANGLE,
    FIB_RETRACEMENT,
    MEASURE,
    BRUSH,
    TEXT_NOTE,
}

enum class MagnetMode(val label: String) {
    OFF("Magnet Off"),
    WEAK("Weak Magnet"),
    STRONG("Strong Magnet"),
}

enum class DrawingExtendMode(val label: String) {
    NONE("Don't extend"),
    LEFT("Extend left"),
    RIGHT("Extend right"),
    BOTH("Extend both"),
}

enum class DrawingLineEnd(val label: String) {
    NORMAL("Normal"),
    ARROW("Arrow"),
}

enum class DrawingStatsMode(val label: String) {
    HIDDEN("Hidden"),
    PRICE_RANGE("Price range"),
    BARS_DATE("Bars & Date range"),
    ALL("All stats"),
}

enum class DrawingStatsPosition(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class DrawingTextVAlign(val label: String) {
    TOP("Top"),
    MIDDLE("Middle"),
    BOTTOM("Bottom"),
}

enum class DrawingTextHAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

data class SnappedChartPoint(
    val timeSec: Long,
    val price: Double,
    val xPx: Float,
    val yPx: Float,
    val snapTag: String? = null,
)

/**
 * Exact affine viewport projection snapshot synchronized from Lightweight Charts
 * TimeScaleApi + SeriesApi so drawings stick 1:1 with candles during pan, zoom,
 * vertical price-scale drag, and timeframe switching.
 */
data class ChartViewportProjection(
    val valid: Boolean = false,
    val refLogical: Float = 0f,
    val originXPx: Float = 0f,
    val pxPerBar: Float = 10f,
    val plotRightXPx: Float = 0f,
    val plotBottomYPx: Float = 0f,
    val refPriceHigh: Double = 100.0,
    val refPriceLow: Double = 0.0,
    val refYHighPx: Float = 0f,
    val refYLowPx: Float = 100f,
    val isLogScale: Boolean = false,
) {
    fun logicalToXPx(logical: Float): Float =
        originXPx + (logical - refLogical) * pxPerBar

    fun xPxToLogical(xPx: Float): Float =
        if (abs(pxPerBar) > 0.0001f) refLogical + (xPx - originXPx) / pxPerBar else refLogical

    fun timeToLogical(
        timeSec: Long,
        candles: List<CandlePoint>,
        barDurationSec: Int,
    ): Float {
        if (candles.isEmpty()) return 0f
        val safeDur = barDurationSec.coerceAtLeast(1).toFloat()
        val firstTs = candles.first().timeSec
        val lastTs = candles.last().timeSec
        if (timeSec <= firstTs) {
            return (timeSec - firstTs).toFloat() / safeDur
        }
        if (timeSec >= lastTs) {
            return candles.lastIndex.toFloat() + (timeSec - lastTs).toFloat() / safeDur
        }
        var lo = 0
        var hi = candles.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val midTs = candles[mid].timeSec
            when {
                midTs == timeSec -> return mid.toFloat()
                midTs < timeSec -> lo = mid + 1
                else -> hi = mid - 1
            }
        }
        val leftIdx = hi.coerceIn(0, candles.lastIndex - 1)
        val rightIdx = (leftIdx + 1).coerceAtMost(candles.lastIndex)
        val t0 = candles[leftIdx].timeSec
        val t1 = candles[rightIdx].timeSec
        val span = (t1 - t0).coerceAtLeast(1L).toFloat()
        return leftIdx.toFloat() + (timeSec - t0).toFloat() / span
    }

    fun logicalToTime(
        logical: Float,
        candles: List<CandlePoint>,
        barDurationSec: Int,
    ): Long {
        if (candles.isEmpty()) return System.currentTimeMillis() / 1000L
        val safeDur = barDurationSec.coerceAtLeast(1).toDouble()
        if (logical <= 0f) {
            return candles.first().timeSec + kotlin.math.round(logical * safeDur).toLong()
        }
        if (logical >= candles.lastIndex.toFloat()) {
            val deltaBars = logical - candles.lastIndex.toFloat()
            return candles.last().timeSec + kotlin.math.round(deltaBars * safeDur).toLong()
        }
        val leftIdx = kotlin.math.floor(logical).toInt().coerceIn(0, candles.lastIndex - 1)
        val rightIdx = (leftIdx + 1).coerceAtMost(candles.lastIndex)
        val frac = (logical - leftIdx.toFloat()).coerceIn(0f, 1f).toDouble()
        val t0 = candles[leftIdx].timeSec
        val t1 = candles[rightIdx].timeSec
        return t0 + kotlin.math.round((t1 - t0) * frac).toLong()
    }

    fun timeToXPx(
        timeSec: Long,
        candles: List<CandlePoint>,
        barDurationSec: Int,
    ): Float = logicalToXPx(timeToLogical(timeSec, candles, barDurationSec))

    fun xPxToTime(
        xPx: Float,
        candles: List<CandlePoint>,
        barDurationSec: Int,
    ): Long = logicalToTime(xPxToLogical(xPx), candles, barDurationSec)

    fun priceToYPx(price: Double): Float {
        if (isLogScale && price > 0.0 && refPriceHigh > 0.0 && refPriceLow > 0.0) {
            val lnH = kotlin.math.ln(refPriceHigh)
            val lnL = kotlin.math.ln(refPriceLow)
            val denom = lnH - lnL
            if (abs(denom) < 1e-12) return refYHighPx
            val ratio = (lnH - kotlin.math.ln(price)) / denom
            return (refYHighPx + ratio * (refYLowPx - refYHighPx)).toFloat()
        }
        val denom = refPriceHigh - refPriceLow
        if (abs(denom) < 1e-12) return refYHighPx
        val ratio = (refPriceHigh - price) / denom
        return (refYHighPx + ratio * (refYLowPx - refYHighPx)).toFloat()
    }

    fun yPxToPrice(yPx: Float): Double {
        val dy = refYLowPx - refYHighPx
        if (abs(dy) < 0.0001f) return refPriceHigh
        val ratio = ((yPx - refYHighPx) / dy).toDouble()
        if (isLogScale && refPriceHigh > 0.0 && refPriceLow > 0.0) {
            val lnH = kotlin.math.ln(refPriceHigh)
            val lnL = kotlin.math.ln(refPriceLow)
            return kotlin.math.exp(lnH - ratio * (lnH - lnL))
        }
        return refPriceHigh - ratio * (refPriceHigh - refPriceLow)
    }

    /**
     * Converts touch canvas pixels into exact (timeSec, price) with TradingView Magnet snapping
     * to candle wicks (High/Low) and candle bodies (Open/Close).
     */
    fun snapWithMagnet(
        xPx: Float,
        yPx: Float,
        candles: List<CandlePoint>,
        barDurationSec: Int,
        magnetMode: MagnetMode,
        weakRadiusPx: Float,
    ): SnappedChartPoint {
        val rawTime = xPxToTime(xPx, candles, barDurationSec)
        val rawPrice = yPxToPrice(yPx)
        if (magnetMode == MagnetMode.OFF || candles.isEmpty()) {
            return SnappedChartPoint(rawTime, rawPrice, xPx, yPx, null)
        }

        val logical = xPxToLogical(xPx)
        // Allow free forward projection into future right-offset whitespace beyond last bar
        if (logical > candles.lastIndex + 0.65f || logical < -0.65f) {
            return SnappedChartPoint(rawTime, rawPrice, xPx, yPx, null)
        }

        val nearestIdx = kotlin.math.round(logical).toInt().coerceIn(0, candles.lastIndex)
        val candle = candles[nearestIdx]
        val candleX = logicalToXPx(nearestIdx.toFloat())
        val candidates = listOf(
            "H" to candle.high.toDouble(),
            "L" to candle.low.toDouble(),
            "O" to candle.open.toDouble(),
            "C" to candle.close.toDouble(),
        )
        var bestTag = "C"
        var bestPrice = candle.close.toDouble()
        var bestY = priceToYPx(bestPrice)
        var bestDist = Float.MAX_VALUE
        for ((tag, price) in candidates) {
            val py = priceToYPx(price)
            val dist = kotlin.math.hypot(xPx - candleX, yPx - py)
            if (dist < bestDist) {
                bestDist = dist
                bestTag = tag
                bestPrice = price
                bestY = py
            }
        }

        return when (magnetMode) {
            MagnetMode.STRONG -> SnappedChartPoint(
                timeSec = candle.timeSec,
                price = bestPrice,
                xPx = candleX,
                yPx = bestY,
                snapTag = bestTag,
            )

            MagnetMode.WEAK -> {
                if (bestDist <= weakRadiusPx) {
                    SnappedChartPoint(
                        timeSec = candle.timeSec,
                        price = bestPrice,
                        xPx = candleX,
                        yPx = bestY,
                        snapTag = bestTag,
                    )
                } else {
                    SnappedChartPoint(rawTime, rawPrice, xPx, yPx, null)
                }
            }

            MagnetMode.OFF -> SnappedChartPoint(rawTime, rawPrice, xPx, yPx, null)
        }
    }
}

data class ChartDrawing(
    val id: String,
    val tool: DrawingTool,
    // True chart-anchored coordinates (stays glued to candles across pan/zoom/timeframe switch)
    val startTimeSec: Long,
    val startPrice: Double,
    val endTimeSec: Long,
    val endPrice: Double,
    val stopPrice: Double? = null,
    val brushPoints: List<Pair<Long, Double>> = emptyList(),
    // Line / Border Style
    val colorHex: Long = 0xFF2962FF,
    val strokeWidth: Float = 2f,
    val lineStyle: ChartLineStyle = ChartLineStyle.SOLID,
    val leftEnd: DrawingLineEnd = DrawingLineEnd.NORMAL,
    val rightEnd: DrawingLineEnd = DrawingLineEnd.NORMAL,
    val extendMode: DrawingExtendMode = DrawingExtendMode.NONE,
    val showMiddlePoint: Boolean = false,
    val showPriceLabels: Boolean = false,
    // Trendline INFO Stats
    val statsMode: DrawingStatsMode = DrawingStatsMode.HIDDEN,
    val statsPosition: DrawingStatsPosition = DrawingStatsPosition.RIGHT,
    val alwaysShowStats: Boolean = false,
    // Rectangle Fill & Middle Line
    val showBorder: Boolean = true,
    val showFill: Boolean = true,
    val fillColorHex: Long = 0xFF2962FF,
    val fillAlpha: Float = 0.18f,
    val showMiddleLine: Boolean = false,
    // Text (Trendline, Rectangle, Text Note, Label)
    val text: String = "",
    val textColorHex: Long = 0xFFFFFFFF,
    val textSizeSp: Int = 12,
    val textBold: Boolean = false,
    val textItalic: Boolean = false,
    val textVAlign: DrawingTextVAlign = DrawingTextVAlign.TOP,
    val textHAlign: DrawingTextHAlign = DrawingTextHAlign.RIGHT,
    // Lock & Timeframe Visibility
    val isLocked: Boolean = false,
    val showOnSeconds: Boolean = true,
    val showOnMinutes: Boolean = true,
    val showOnHours: Boolean = true,
    val showOnDays: Boolean = true,
    val showOnWeeks: Boolean = true,
    val showOnMonths: Boolean = true,
) {
    fun isVisibleOn(timeframe: ChartTimeframe): Boolean = when (timeframe.unit) {
        TimeframeUnit.SECONDS -> showOnSeconds
        TimeframeUnit.MINUTES -> showOnMinutes
        TimeframeUnit.HOURS -> showOnHours
        TimeframeUnit.DAYS -> showOnDays
        TimeframeUnit.WEEKS -> showOnWeeks
        TimeframeUnit.MONTHS -> showOnMonths
    }

    fun toStyleDefaults(): DrawingStyleDefaults = DrawingStyleDefaults(
        colorHex = colorHex,
        strokeWidth = strokeWidth,
        lineStyle = lineStyle,
        leftEnd = leftEnd,
        rightEnd = rightEnd,
        extendMode = extendMode,
        showMiddlePoint = showMiddlePoint,
        showPriceLabels = showPriceLabels,
        statsMode = statsMode,
        statsPosition = statsPosition,
        alwaysShowStats = alwaysShowStats,
        showBorder = showBorder,
        showFill = showFill,
        fillColorHex = fillColorHex,
        fillAlpha = fillAlpha,
        showMiddleLine = showMiddleLine,
        textColorHex = textColorHex,
        textSizeSp = textSizeSp,
        textBold = textBold,
        textItalic = textItalic,
        textVAlign = textVAlign,
        textHAlign = textHAlign,
        showOnSeconds = showOnSeconds,
        showOnMinutes = showOnMinutes,
        showOnHours = showOnHours,
        showOnDays = showOnDays,
        showOnWeeks = showOnWeeks,
        showOnMonths = showOnMonths,
    )
}

/**
 * Persisted per-tool drawing style template so users never have to re-configure
 * their preferred Trendline / Rectangle / Line / Fib settings every time they draw.
 */
data class DrawingStyleDefaults(
    val colorHex: Long = 0xFF2962FF,
    val strokeWidth: Float = 2f,
    val lineStyle: ChartLineStyle = ChartLineStyle.SOLID,
    val leftEnd: DrawingLineEnd = DrawingLineEnd.NORMAL,
    val rightEnd: DrawingLineEnd = DrawingLineEnd.NORMAL,
    val extendMode: DrawingExtendMode = DrawingExtendMode.NONE,
    val showMiddlePoint: Boolean = false,
    val showPriceLabels: Boolean = false,
    val statsMode: DrawingStatsMode = DrawingStatsMode.HIDDEN,
    val statsPosition: DrawingStatsPosition = DrawingStatsPosition.RIGHT,
    val alwaysShowStats: Boolean = false,
    val showBorder: Boolean = true,
    val showFill: Boolean = true,
    val fillColorHex: Long = 0xFF2962FF,
    val fillAlpha: Float = 0.18f,
    val showMiddleLine: Boolean = false,
    val textColorHex: Long = 0xFFFFFFFF,
    val textSizeSp: Int = 12,
    val textBold: Boolean = false,
    val textItalic: Boolean = false,
    val textVAlign: DrawingTextVAlign = DrawingTextVAlign.TOP,
    val textHAlign: DrawingTextHAlign = DrawingTextHAlign.RIGHT,
    val showOnSeconds: Boolean = true,
    val showOnMinutes: Boolean = true,
    val showOnHours: Boolean = true,
    val showOnDays: Boolean = true,
    val showOnWeeks: Boolean = true,
    val showOnMonths: Boolean = true,
) {
    fun applyTo(base: ChartDrawing): ChartDrawing = base.copy(
        colorHex = colorHex,
        strokeWidth = strokeWidth,
        lineStyle = lineStyle,
        leftEnd = leftEnd,
        rightEnd = rightEnd,
        extendMode = extendMode,
        showMiddlePoint = showMiddlePoint,
        showPriceLabels = showPriceLabels,
        statsMode = statsMode,
        statsPosition = statsPosition,
        alwaysShowStats = alwaysShowStats,
        showBorder = showBorder,
        showFill = showFill,
        fillColorHex = fillColorHex,
        fillAlpha = fillAlpha,
        showMiddleLine = showMiddleLine,
        textColorHex = textColorHex,
        textSizeSp = textSizeSp,
        textBold = textBold,
        textItalic = textItalic,
        textVAlign = textVAlign,
        textHAlign = textHAlign,
        showOnSeconds = showOnSeconds,
        showOnMinutes = showOnMinutes,
        showOnHours = showOnHours,
        showOnDays = showOnDays,
        showOnWeeks = showOnWeeks,
        showOnMonths = showOnMonths,
    )
}

data class HoveredCandleInfo(
    val timeSec: Long,
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val volume: Float,
    val change: Float,
    val changePercent: Float,
    val touchXFrac: Float? = null,
    val touchYFrac: Float? = null,
)

data class PriceAlert(
    val id: String,
    val symbolId: String,
    val ticker: String,
    val targetPrice: Double,
    val triggerAbove: Boolean,
    val isTriggered: Boolean = false,
)

data class WatchlistGroup(
    val id: String,
    val name: String,
    val symbols: List<MarketSymbol>,
)

data class SearchSymbolCandidate(
    val lseMarket: String,
    val lseSymbol: String,
    val displayTicker: String,
    val name: String,
    val exchange: String,
    val wsEndpoint: LseWsEndpoint,
    val lastDate: String? = null,
)

enum class AppTab {
    WATCHLIST,
    CHART,
}

object PriceFormatter {
    fun formatPrice(value: Double?, decimals: Int): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "—"
        val safeDecimals = decimals.coerceIn(0, 6)
        val pattern = buildString {
            append("#,##0")
            if (safeDecimals > 0) {
                append('.')
                repeat(safeDecimals) { append('0') }
            }
        }
        val df = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        return df.format(value)
    }

    fun formatSignedChange(value: Double?, decimals: Int): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "—"
        val prefix = if (value >= 0) "+" else "−"
        return "$prefix${formatPrice(abs(value), decimals)}"
    }

    fun formatSignedPercent(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return ""
        val prefix = if (value >= 0) "+" else "−"
        val df = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
        return "$prefix${df.format(abs(value))}%"
    }

    fun formatVolume(volume: Float): String {
        val v = volume.toDouble()
        return when {
            v >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", v / 1_000_000_000)
            v >= 1_000_000 -> String.format(Locale.US, "%.2fM", v / 1_000_000)
            v >= 1_000 -> String.format(Locale.US, "%.1fK", v / 1_000)
            else -> String.format(Locale.US, "%.0f", v)
        }
    }

    fun formatTimestamp(timeSec: Long, timezone: ChartTimezone): String {
        val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone(timezone.zoneId)
        return sdf.format(Date(timeSec * 1000L))
    }
}
