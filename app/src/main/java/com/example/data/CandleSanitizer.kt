package com.example.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Ensures candlestick time series are strictly ascending, free of bad prints,
 * properly aggregated across timeframes, and seamlessly continuous across historical
 * REST data and real-time WebSocket updates.
 */
object CandleSanitizer {

    fun sanitizeAndMakeContinuous(
        rawCandles: List<CandlePoint>,
        smoothContinuous: Boolean,
        expectedBarDurationSec: Int = 0,
    ): List<CandlePoint> {
        if (rawCandles.isEmpty()) return emptyList()

        // 1. Filter invalid bars and deduplicate timestamps (keeping latest valid bar per timestamp)
        val deduped = linkedMapOf<Long, CandlePoint>()
        for (bar in rawCandles) {
            if (bar.timeSec <= 0L) continue
            if (!bar.open.isFinite() || !bar.high.isFinite() || !bar.low.isFinite() || !bar.close.isFinite()) continue
            if (bar.open <= 0f || bar.high <= 0f || bar.low <= 0f || bar.close <= 0f) continue
            val cleanHigh = maxOf(bar.open, bar.high, bar.low, bar.close)
            val cleanLow = minOf(bar.open, bar.high, bar.low, bar.close)
            deduped[bar.timeSec] = bar.copy(
                high = cleanHigh,
                low = cleanLow,
                volume = if (bar.volume.isFinite() && bar.volume >= 0f) bar.volume else 0f,
            )
        }

        val sorted = deduped.values.sortedBy { it.timeSec }
        if (sorted.isEmpty()) return emptyList()

        // 2. Reject single-bar spike glitches (> 35% single-bar outlier vs neighbor median)
        val filtered = ArrayList<CandlePoint>(sorted.size)
        for (i in sorted.indices) {
            val curr = sorted[i]
            if (filtered.isNotEmpty() && i < sorted.lastIndex) {
                val prevClose = filtered.last().close
                val nextClose = sorted[i + 1].close
                val ref = (prevClose + nextClose) * 0.5f
                if (ref > 0f) {
                    val deviation = abs(curr.close - ref) / ref
                    if (deviation > 0.35f) continue
                }
            }
            filtered.add(curr)
        }

        if (!smoothContinuous || filtered.size <= 1) return filtered

        // 3. Enforce smooth continuous close->open chaining across bars so the chart is never disjointed
        val continuous = ArrayList<CandlePoint>(filtered.size)
        continuous.add(filtered.first())
        for (i in 1 until filtered.size) {
            val prev = continuous.last()
            val curr = filtered[i]
            val pctJump = if (prev.close > 0f) abs(curr.open - prev.close) / prev.close else 0f
            if (pctJump <= 0.12f) {
                val bridgedOpen = prev.close
                val bridgedHigh = maxOf(curr.high, bridgedOpen, curr.close)
                val bridgedLow = minOf(curr.low, bridgedOpen, curr.close)
                continuous.add(
                    curr.copy(
                        open = bridgedOpen,
                        high = bridgedHigh,
                        low = bridgedLow,
                    )
                )
            } else {
                continuous.add(curr)
            }
        }
        return continuous
    }

    /**
     * Folds finer candles (e.g., 1m or 5m bars) into ANY target timeframe bucket (>= 1s)
     * so custom intervals and forming HTF candles always have true intra-candle OHLCV.
     */
    fun aggregateCandles(
        rawBars: List<CandlePoint>,
        targetBarDurationSec: Int,
    ): List<CandlePoint> {
        if (rawBars.isEmpty() || targetBarDurationSec <= 0) return rawBars
        val dur = targetBarDurationSec.toLong()
        val sorted = rawBars
            .filter { it.timeSec > 0L && it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() && it.close > 0f }
            .sortedBy { it.timeSec }
        if (sorted.isEmpty()) return emptyList()
        val grouped = linkedMapOf<Long, CandlePoint>()
        for (bar in sorted) {
            val bucket = (bar.timeSec / dur) * dur
            val existing = grouped[bucket]
            if (existing == null) {
                grouped[bucket] = bar.copy(timeSec = bucket)
            } else {
                grouped[bucket] = existing.copy(
                    high = max(existing.high, bar.high),
                    low = min(existing.low, bar.low),
                    close = bar.close,
                    volume = existing.volume + bar.volume,
                )
            }
        }
        return grouped.values.toList()
    }

    /**
     * Combines Higher Timeframe (HTF) bars with finer-resolution recent tail bars (e.g., 1m/15m)
     * so the currently forming HTF candle has its EXACT true open, high, low, close, and volume
     * from earlier in the period instead of starting blank from the current live WebSocket tick!
     */
    fun mergeHtfWithFinerTail(
        htfBars: List<CandlePoint>,
        finerTailBars: List<CandlePoint>,
        targetBarDurationSec: Int,
        smoothContinuous: Boolean,
    ): List<CandlePoint> {
        if (finerTailBars.isEmpty()) {
            return sanitizeAndMakeContinuous(htfBars, smoothContinuous, targetBarDurationSec)
        }
        val foldedTail = aggregateCandles(finerTailBars, targetBarDurationSec)
        if (foldedTail.isEmpty()) {
            return sanitizeAndMakeContinuous(htfBars, smoothContinuous, targetBarDurationSec)
        }
        if (htfBars.isEmpty()) {
            return sanitizeAndMakeContinuous(foldedTail, smoothContinuous, targetBarDurationSec)
        }

        val dur = targetBarDurationSec.coerceAtLeast(1).toLong()
        val byBucket = linkedMapOf<Long, CandlePoint>()
        for (bar in htfBars.sortedBy { it.timeSec }) {
            val bucket = (bar.timeSec / dur) * dur
            val existing = byBucket[bucket]
            byBucket[bucket] = if (existing == null) {
                bar.copy(timeSec = bucket)
            } else {
                existing.copy(
                    high = max(existing.high, bar.high),
                    low = min(existing.low, bar.low),
                    close = bar.close,
                    volume = max(existing.volume, bar.volume),
                )
            }
        }

        val latestHtfBucket = byBucket.keys.maxOrNull() ?: 0L
        for (tailBar in foldedTail) {
            if (tailBar.timeSec < latestHtfBucket) continue
            val existing = byBucket[tailBar.timeSec]
            byBucket[tailBar.timeSec] = if (existing == null) {
                tailBar
            } else {
                existing.copy(
                    high = max(existing.high, tailBar.high),
                    low = min(existing.low, tailBar.low),
                    close = tailBar.close,
                    volume = max(existing.volume, tailBar.volume),
                )
            }
        }

        return sanitizeAndMakeContinuous(
            rawCandles = byBucket.values.toList(),
            smoothContinuous = smoothContinuous,
            expectedBarDurationSec = targetBarDurationSec,
        )
    }

    /**
     * Builds exact OHLCV candles from buffered real-time ticks (essential for seconds-based
     * timeframes like 1s, 5s, 15s, 30s and custom Ns intervals).
     */
    fun aggregateTicksToCandles(
        ticks: List<RealtimeTick>,
        barDurationSec: Int,
        seedPrevClose: Float? = null,
        smoothContinuous: Boolean = true,
    ): List<CandlePoint> {
        if (ticks.isEmpty()) return emptyList()
        val dur = barDurationSec.coerceAtLeast(1).toLong()
        val sorted = ticks
            .filter { it.price.isFinite() && it.price > 0.0 && it.timestampSec > 0L }
            .sortedBy { it.timestampSec }
        if (sorted.isEmpty()) return emptyList()

        val grouped = linkedMapOf<Long, CandlePoint>()
        var prevClose = seedPrevClose?.takeIf { it.isFinite() && it > 0f }
        for (t in sorted) {
            val p = t.price.toFloat()
            val v = if (t.volume.isFinite() && t.volume > 0.0) t.volume.toFloat() else 0f
            val bucket = (t.timestampSec / dur) * dur
            val existing = grouped[bucket]
            if (existing == null) {
                val open = if (smoothContinuous && prevClose != null) {
                    val pct = abs(p - prevClose) / prevClose
                    if (pct <= 0.12f) prevClose else p
                } else {
                    p
                }
                val created = CandlePoint(
                    timeSec = bucket,
                    open = open,
                    high = max(open, p),
                    low = min(open, p),
                    close = p,
                    volume = v,
                )
                grouped[bucket] = created
                prevClose = p
            } else {
                val updated = existing.copy(
                    high = max(existing.high, p),
                    low = min(existing.low, p),
                    close = p,
                    volume = existing.volume + v,
                )
                grouped[bucket] = updated
                prevClose = p
            }
        }
        return grouped.values.toList()
    }

    /**
     * Folds buffered real-time session ticks on top of a historical candle list so switching
     * timeframes never loses live price action already received during the session.
     */
    fun foldBufferedTicks(
        baseCandles: List<CandlePoint>,
        ticks: List<RealtimeTick>,
        barDurationSec: Int,
        smoothContinuous: Boolean,
    ): List<CandlePoint> {
        if (ticks.isEmpty()) return baseCandles
        val lastBaseTs = baseCandles.lastOrNull()?.timeSec ?: 0L
        val relevantTicks = ticks.filter { it.timestampSec >= lastBaseTs }
        if (relevantTicks.isEmpty()) return baseCandles

        var working = baseCandles
        for (tick in relevantTicks.sortedBy { it.timestampSec }) {
            val merged = mergeRealtimeTick(
                existing = working,
                tickPrice = tick.price,
                tickVolume = tick.volume,
                tickTimeSec = tick.timestampSec,
                barDurationSec = barDurationSec,
                smoothContinuous = smoothContinuous,
            )
            if (merged != null) {
                working = merged.first
            }
        }
        return working
    }

    /**
     * Prepends strictly older historical bars before [existingBars] for infinite scroll-back
     * without disturbing any existing candle's OHLCV or index alignment, returning the exact
     * number of prepended bars so Lightweight Charts shifts VisibleLogicalRange by +prependedCount.
     */
    fun prependOlderHistory(
        olderBars: List<CandlePoint>,
        existingBars: List<CandlePoint>,
        barDurationSec: Int,
        smoothContinuous: Boolean,
        maxTotalBars: Int = 12_000,
    ): Pair<List<CandlePoint>, Int> {
        if (olderBars.isEmpty()) return existingBars to 0
        if (existingBars.isEmpty()) {
            val clean = sanitizeAndMakeContinuous(olderBars, smoothContinuous, barDurationSec)
            return clean to clean.size
        }
        val oldestExistingTs = existingBars.first().timeSec
        val strictlyOlderRaw = olderBars.filter { it.timeSec < oldestExistingTs }
        if (strictlyOlderRaw.isEmpty()) return existingBars to 0

        val cleanOlder = sanitizeAndMakeContinuous(strictlyOlderRaw, smoothContinuous, barDurationSec)
            .filter { it.timeSec < oldestExistingTs }
        if (cleanOlder.isEmpty()) return existingBars to 0

        val remainingBudget = (maxTotalBars - existingBars.size).coerceAtLeast(0)
        if (remainingBudget == 0) return existingBars to 0
        val toPrepend = if (cleanOlder.size > remainingBudget) {
            cleanOlder.takeLast(remainingBudget)
        } else {
            cleanOlder
        }

        // Bridge the splice seam cleanly without shifting existing timestamps or counts
        val result = ArrayList<CandlePoint>(toPrepend.size + existingBars.size)
        result.addAll(toPrepend)
        if (smoothContinuous) {
            val lastOld = toPrepend.last()
            val firstExisting = existingBars.first()
            val pctJump = if (lastOld.close > 0f) abs(firstExisting.open - lastOld.close) / lastOld.close else 0f
            if (pctJump <= 0.12f) {
                result.add(
                    firstExisting.copy(
                        open = lastOld.close,
                        high = maxOf(firstExisting.high, lastOld.close, firstExisting.close),
                        low = minOf(firstExisting.low, lastOld.close, firstExisting.close),
                    )
                )
                for (i in 1 until existingBars.size) {
                    result.add(existingBars[i])
                }
            } else {
                result.addAll(existingBars)
            }
        } else {
            result.addAll(existingBars)
        }
        return result to toPrepend.size
    }

    /**
     * Merges a newly fetched historical/backfill series with any live WebSocket bars
     * already received so no recent ticks are lost when backfill completes.
     */
    fun mergeHistoricalWithLiveTail(
        historical: List<CandlePoint>,
        existingWithLive: List<CandlePoint>,
        barDurationSec: Int,
        smoothContinuous: Boolean,
    ): List<CandlePoint> {
        if (historical.isEmpty()) return existingWithLive
        val lastHistTs = historical.maxOf { it.timeSec }
        val byTime = linkedMapOf<Long, CandlePoint>()
        for (h in historical.sortedBy { it.timeSec }) {
            byTime[h.timeSec] = h
        }
        for (live in existingWithLive.filter { it.timeSec >= lastHistTs }.sortedBy { it.timeSec }) {
            val existing = byTime[live.timeSec]
            byTime[live.timeSec] = if (existing == null) {
                live
            } else {
                existing.copy(
                    high = max(existing.high, live.high),
                    low = min(existing.low, live.low),
                    close = live.close,
                    volume = max(existing.volume, live.volume),
                )
            }
        }
        return sanitizeAndMakeContinuous(
            rawCandles = byTime.values.toList(),
            smoothContinuous = smoothContinuous,
            expectedBarDurationSec = barDurationSec,
        )
    }

    /**
     * Merges a real-time WebSocket tick seamlessly into the candle list:
     * - Clamps tick timestamp to >= last bar timestamp so Lightweight Charts never rejects updates.
     * - Chains new bar open cleanly from previousBar.close when smoothContinuous is enabled
     *   (keeping candles visually continuous without price gaps).
     * - Returns the updated list plus the single mutated/appended bar for flicker-free series.update().
     */
    fun mergeRealtimeTick(
        existing: List<CandlePoint>,
        tickPrice: Double,
        tickVolume: Double,
        tickTimeSec: Long,
        barDurationSec: Int,
        smoothContinuous: Boolean,
    ): Pair<List<CandlePoint>, CandlePoint>? {
        if (!tickPrice.isFinite() || tickPrice <= 0.0) return null
        val price = tickPrice.toFloat()
        val vol = if (tickVolume.isFinite() && tickVolume > 0.0) tickVolume.toFloat() else 0f
        val dur = barDurationSec.coerceAtLeast(1).toLong()
        val bucketSec = (tickTimeSec / dur) * dur

        if (existing.isEmpty()) {
            val firstBar = CandlePoint(
                timeSec = bucketSec,
                open = price,
                high = price,
                low = price,
                close = price,
                volume = vol,
            )
            return listOf(firstBar) to firstBar
        }

        val last = existing.last()
        val pctMove = if (last.close > 0f) abs(price - last.close) / last.close else 0f

        // Guard only against extreme corrupt WebSocket prints (>50% single-tick glitch)
        if (pctMove > 0.50f) {
            return null
        }

        val effectiveBucket = max(bucketSec, last.timeSec)
        val mutable = existing.toMutableList()

        return if (effectiveBucket == last.timeSec) {
            val updated = last.copy(
                high = max(last.high, price),
                low = min(last.low, price),
                close = price,
                volume = last.volume + vol,
            )
            mutable[mutable.lastIndex] = updated
            mutable to updated
        } else {
            val openPrice = if (smoothContinuous && pctMove <= 0.12f) last.close else price
            val newBar = CandlePoint(
                timeSec = effectiveBucket,
                open = openPrice,
                high = max(openPrice, price),
                low = min(openPrice, price),
                close = price,
                volume = vol,
            )
            mutable.add(newBar)
            mutable to newBar
        }
    }

    fun computeEma(candles: List<CandlePoint>, period: Int): List<Pair<Long, Float>> {
        if (candles.size < period || period <= 1) return emptyList()
        val k = 2f / (period + 1f)
        val result = ArrayList<Pair<Long, Float>>(candles.size)
        var ema = candles.take(period).map { it.close }.average().toFloat()
        result.add(candles[period - 1].timeSec to ema)
        for (i in period until candles.size) {
            ema = candles[i].close * k + ema * (1f - k)
            result.add(candles[i].timeSec to ema)
        }
        return result
    }

    fun computeSma(candles: List<CandlePoint>, period: Int): List<Pair<Long, Float>> {
        if (candles.size < period || period <= 1) return emptyList()
        val result = ArrayList<Pair<Long, Float>>(candles.size)
        var runningSum = 0.0
        for (i in candles.indices) {
            runningSum += candles[i].close
            if (i >= period) {
                runningSum -= candles[i - period].close
            }
            if (i >= period - 1) {
                result.add(candles[i].timeSec to (runningSum / period).toFloat())
            }
        }
        return result
    }
}
