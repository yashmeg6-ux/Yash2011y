package com.example.core.analysis

import com.example.core.data.Candle
import com.example.core.data.IndicatorSnapshot
import com.example.core.data.MarketCondition
import com.example.core.data.SignalDirection
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class BollingerBands(
    val upper: List<Double?>,
    val middle: List<Double?>,
    val lower: List<Double?>
)

data class MacdResult(
    val macdLine: List<Double?>,
    val signalLine: List<Double?>,
    val histogram: List<Double?>
)

object TechnicalIndicators {

    /**
     * Separates strictly CLOSED candles from an in-progress intrabar candle to prevent repainting.
     */
    fun closedCandlesOnly(
        candles: List<Candle>,
        granularitySeconds: Int,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): List<Candle> {
        if (candles.size <= 1 || granularitySeconds <= 0) return candles
        val last = candles.last()
        val candleCloseEpoch = last.epochSeconds + granularitySeconds
        return if (nowEpochSeconds < candleCloseEpoch) candles.dropLast(1) else candles
    }

    fun calculateEmaSeries(closes: List<Double>, period: Int): List<Double?> {
        if (closes.isEmpty() || period <= 0) return emptyList()
        val result = MutableList<Double?>(closes.size) { null }
        if (closes.size < period) return result

        var sma = 0.0
        for (i in 0 until period) sma += closes[i]
        sma /= period
        result[period - 1] = sma

        val k = 2.0 / (period + 1)
        var prev = sma
        for (i in period until closes.size) {
            val ema = (closes[i] - prev) * k + prev
            result[i] = ema
            prev = ema
        }
        return result
    }

    fun calculateRsiSeries(closes: List<Double>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(closes.size) { null }
        if (closes.size <= period) return result

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) gainSum += diff else lossSum += abs(diff)
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) abs(diff) else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return result
    }

    fun calculateMacd(
        closes: List<Double>,
        fast: Int = 12,
        slow: Int = 26,
        signal: Int = 9
    ): MacdResult {
        val emaFast = calculateEmaSeries(closes, fast)
        val emaSlow = calculateEmaSeries(closes, slow)
        val macdLine = MutableList<Double?>(closes.size) { null }
        val nonNullMacd = mutableListOf<Double>()
        val nonNullIndices = mutableListOf<Int>()

        for (i in closes.indices) {
            val f = emaFast[i]
            val s = emaSlow[i]
            if (f != null && s != null) {
                val m = f - s
                macdLine[i] = m
                nonNullMacd.add(m)
                nonNullIndices.add(i)
            }
        }

        val signalSeries = MutableList<Double?>(closes.size) { null }
        val histSeries = MutableList<Double?>(closes.size) { null }
        val compactSignal = calculateEmaSeries(nonNullMacd, signal)
        compactSignal.forEachIndexed { idx, sigVal ->
            val realIndex = nonNullIndices[idx]
            if (sigVal != null) {
                signalSeries[realIndex] = sigVal
                histSeries[realIndex] = (macdLine[realIndex] ?: 0.0) - sigVal
            }
        }
        return MacdResult(macdLine, signalSeries, histSeries)
    }

    fun calculateBollingerBands(
        closes: List<Double>,
        period: Int = 20,
        stdDevMultiplier: Double = 2.0
    ): BollingerBands {
        val upper = MutableList<Double?>(closes.size) { null }
        val middle = MutableList<Double?>(closes.size) { null }
        val lower = MutableList<Double?>(closes.size) { null }
        if (closes.size < period) return BollingerBands(upper, middle, lower)

        for (i in (period - 1) until closes.size) {
            var sum = 0.0
            for (j in (i - period + 1)..i) sum += closes[j]
            val mean = sum / period
            var variance = 0.0
            for (j in (i - period + 1)..i) variance += (closes[j] - mean).pow(2)
            val sd = sqrt(variance / period)
            middle[i] = mean
            upper[i] = mean + stdDevMultiplier * sd
            lower[i] = mean - stdDevMultiplier * sd
        }
        return BollingerBands(upper, middle, lower)
    }

    fun calculateAtr(candles: List<Candle>, period: Int = 14): Double? {
        if (candles.size <= period) return null
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = maxOf(
                cur.high - cur.low,
                abs(cur.high - prevClose),
                abs(cur.low - prevClose)
            )
            trs.add(tr)
        }
        if (trs.size < period) return null
        var atr = trs.take(period).average()
        for (i in period until trs.size) {
            atr = ((atr * (period - 1)) + trs[i]) / period
        }
        return atr
    }

    fun detectSupportResistance(candles: List<Candle>, lookback: Int = 80): Pair<List<Double>, List<Double>> {
        val slice = candles.takeLast(lookback)
        if (slice.size < 10) return emptyList<Double>() to emptyList()

        val supports = mutableListOf<Double>()
        val resistances = mutableListOf<Double>()
        for (i in 2 until slice.size - 2) {
            val c = slice[i]
            val isPivotHigh = c.high > slice[i - 1].high && c.high > slice[i - 2].high &&
                c.high > slice[i + 1].high && c.high > slice[i + 2].high
            val isPivotLow = c.low < slice[i - 1].low && c.low < slice[i - 2].low &&
                c.low < slice[i + 1].low && c.low < slice[i + 2].low
            if (isPivotHigh) resistances.add(c.high)
            if (isPivotLow) supports.add(c.low)
        }

        val lastPrice = slice.last().close
        val nearestSupports = supports.filter { it <= lastPrice }
            .sortedByDescending { it }
            .take(3)
        val nearestResistances = resistances.filter { it >= lastPrice }
            .sorted()
            .take(3)
        return nearestSupports to nearestResistances
    }

    fun detectMarketStructure(candles: List<Candle>): String {
        val slice = candles.takeLast(40)
        if (slice.size < 16) return "RANGING"
        val firstHalf = slice.take(slice.size / 2)
        val secondHalf = slice.drop(slice.size / 2)
        val hh = secondHalf.maxOf { it.high } > firstHalf.maxOf { it.high }
        val hl = secondHalf.minOf { it.low } > firstHalf.minOf { it.low }
        val lh = secondHalf.maxOf { it.high } < firstHalf.maxOf { it.high }
        val ll = secondHalf.minOf { it.low } < firstHalf.minOf { it.low }
        return when {
            hh && hl -> "BULLISH_HH_HL"
            lh && ll -> "BEARISH_LH_LL"
            else -> "RANGING"
        }
    }

    fun detectCandlestickPattern(candles: List<Candle>): String {
        if (candles.size < 3) return "NONE"
        val prev = candles[candles.size - 2]
        val curr = candles[candles.size - 1]
        val body = abs(curr.close - curr.open)
        val range = (curr.high - curr.low).coerceAtLeast(1e-9)
        val upperWick = curr.high - maxOf(curr.open, curr.close)
        val lowerWick = minOf(curr.open, curr.close) - curr.low

        // Bullish / Bearish Engulfing
        if (prev.close < prev.open && curr.close > curr.open &&
            curr.open <= prev.close && curr.close >= prev.open
        ) return "BULLISH_ENGULFING"
        if (prev.close > prev.open && curr.close < curr.open &&
            curr.open >= prev.close && curr.close <= prev.open
        ) return "BEARISH_ENGULFING"

        // Pin Bar / Hammer / Shooting Star
        if (lowerWick > body * 2.1 && upperWick < range * 0.25) return "BULLISH_HAMMER"
        if (upperWick > body * 2.1 && lowerWick < range * 0.25) return "BEARISH_SHOOTING_STAR"

        // Doji
        if (body <= range * 0.12) return "DOJI"

        return "NONE"
    }

    fun detectFalseBreakout(
        candles: List<Candle>,
        supports: List<Double>,
        resistances: List<Double>
    ): Boolean {
        if (candles.size < 5) return false
        val curr = candles.last()
        val bodyTop = maxOf(curr.open, curr.close)
        val bodyBot = minOf(curr.open, curr.close)
        // Wick swept above resistance but closed back below (bull trap)
        val sweptRes = resistances.any { res -> curr.high > res * 1.0005 && bodyTop < res }
        // Wick swept below support but closed back above (bear trap)
        val sweptSup = supports.any { sup -> curr.low < sup * 0.9995 && bodyBot > sup }
        return sweptRes || sweptSup
    }

    fun detectConsolidation(
        candles: List<Candle>,
        bbBandwidth: Double?,
        atrPercent: Double?
    ): Boolean {
        if (candles.size < 20) return false
        val window = candles.takeLast(16)
        val hi = window.maxOf { it.high }
        val lo = window.minOf { it.low }
        val mid = ((hi + lo) / 2.0).coerceAtLeast(1e-9)
        val rangePct = ((hi - lo) / mid) * 100.0
        val tightRange = rangePct in 0.05..0.95
        val tightBands = bbBandwidth != null && bbBandwidth in 0.28..1.25
        val calmAtr = atrPercent != null && atrPercent in 0.04..0.60
        return tightRange && (tightBands || calmAtr)
    }

    fun detectMarketCondition(
        candles: List<Candle>,
        ema9: Double?,
        ema20: Double?,
        ema50: Double?,
        rsi: Double?,
        atrPercent: Double?,
        bbBandwidth: Double?,
        trendBias: SignalDirection,
        structure: String,
        setupType: String,
        isFalseBreakout: Boolean = false,
        isConsolidating: Boolean = false
    ): MarketCondition {
        if (candles.size < 25) return MarketCondition.UNSTABLE
        val recent = candles.takeLast(12)
        val ranges = recent.map { (it.high - it.low).coerceAtLeast(1e-9) }
        val bodies = recent.map { abs(it.close - it.open) }
        val avgWickRatio = recent.indices.map { i -> (ranges[i] - bodies[i]) / ranges[i] }.average()
        val lastRange = ranges.last()
        val avgRange = ranges.dropLast(1).ifEmpty { ranges }.average().coerceAtLeast(1e-9)
        val rangeSpike = lastRange / avgRange

        // 1. Erratic whipsaw / extreme wicks = unstable market
        if ((avgWickRatio > 0.72 && rangeSpike > 1.8) || (atrPercent != null && atrPercent > 3.5)) {
            return MarketCondition.UNSTABLE
        }

        // 2. False breakout trap
        if (isFalseBreakout) {
            return MarketCondition.FALSE_BREAKOUT
        }

        // 3. Extreme volatility expansion
        if (atrPercent != null && atrPercent > 1.8) {
            return MarketCondition.HIGH_VOLATILITY
        }

        // 4. Tight squeeze / very low volatility
        if ((bbBandwidth != null && bbBandwidth < 0.28) || (atrPercent != null && atrPercent < 0.04)) {
            return MarketCondition.LOW_VOLATILITY
        }

        // 5. Possible breakout from structure or strong expansion candle
        if (setupType in listOf("BREAKOUT_UP", "BREAKOUT_DOWN") && rangeSpike >= 1.15) {
            return MarketCondition.POSSIBLE_BREAKOUT
        }

        // 6. Possible reversal (exhaustion RSI + strong reversal pattern)
        val pattern = detectCandlestickPattern(candles)
        if (rsi != null && (
                (rsi >= 72.0 && pattern in listOf("BEARISH_ENGULFING", "BEARISH_SHOOTING_STAR")) ||
                (rsi <= 28.0 && pattern in listOf("BULLISH_ENGULFING", "BULLISH_HAMMER"))
            )
        ) {
            return MarketCondition.POSSIBLE_REVERSAL
        }

        // 7. Tight consolidation before breakout (prevents micro EMA noise in flat ranges from faking strong trends)
        if (isConsolidating) {
            return MarketCondition.CONSOLIDATION
        }

        // 8. Strong trend confirmation
        val alignedBull = ema9 != null && ema20 != null && ema50 != null && ema9 > ema20 && ema20 > ema50
        val alignedBear = ema9 != null && ema20 != null && ema50 != null && ema9 < ema20 && ema20 < ema50
        if (alignedBull && (structure == "BULLISH_HH_HL" || trendBias == SignalDirection.BUY)) {
            return MarketCondition.STRONG_BULLISH
        }
        if (alignedBear && (structure == "BEARISH_LH_LL" || trendBias == SignalDirection.SELL)) {
            return MarketCondition.STRONG_BEARISH
        }

        // 9. Default sideways / range-bound
        return MarketCondition.SIDEWAYS
    }

    fun snapshot(candles: List<Candle>): IndicatorSnapshot {
        if (candles.size < 25) return IndicatorSnapshot()
        val closes = candles.map { it.close }
        val ema9 = calculateEmaSeries(closes, 9).lastOrNull()
        val ema20 = calculateEmaSeries(closes, 20).lastOrNull()
        val ema50 = calculateEmaSeries(closes, 50).lastOrNull()
        val ema200 = calculateEmaSeries(closes, 200).lastOrNull()
        val rsi = calculateRsiSeries(closes, 14).lastOrNull()
        val macd = calculateMacd(closes)
        val bb = calculateBollingerBands(closes)
        val atr = calculateAtr(candles, 14)
        val (supports, resistances) = detectSupportResistance(candles)
        val structure = detectMarketStructure(candles)
        val pattern = detectCandlestickPattern(candles)
        val last = closes.last()
        val bbUpper = bb.upper.lastOrNull()
        val bbMiddle = bb.middle.lastOrNull()
        val bbLower = bb.lower.lastOrNull()
        val atrPercent = if (atr != null && last > 0.0) (atr / last) * 100.0 else null
        val bbBandwidth = if (bbUpper != null && bbLower != null && bbMiddle != null && bbMiddle > 0.0) {
            ((bbUpper - bbLower) / bbMiddle) * 100.0
        } else null

        val trendBias = when {
            ema9 != null && ema20 != null && ema50 != null && ema9 > ema20 && ema20 > ema50 -> SignalDirection.BUY
            ema9 != null && ema20 != null && ema50 != null && ema9 < ema20 && ema20 < ema50 -> SignalDirection.SELL
            else -> SignalDirection.WAIT
        }

        val isFalseBreakout = detectFalseBreakout(candles, supports, resistances)
        val isConsolidating = detectConsolidation(candles, bbBandwidth, atrPercent)

        val setupType = when {
            isFalseBreakout -> "FALSE_BREAKOUT"
            resistances.isNotEmpty() && last > resistances.first() * 0.999 -> "BREAKOUT_UP"
            supports.isNotEmpty() && last < supports.first() * 1.001 -> "BREAKOUT_DOWN"
            ema20 != null && trendBias == SignalDirection.BUY && abs(last - ema20) / last < 0.004 -> "PULLBACK_BULL"
            ema20 != null && trendBias == SignalDirection.SELL && abs(last - ema20) / last < 0.004 -> "PULLBACK_BEAR"
            isConsolidating -> "CONSOLIDATION"
            else -> "CONFLUENCE"
        }

        val condition = detectMarketCondition(
            candles = candles,
            ema9 = ema9,
            ema20 = ema20,
            ema50 = ema50,
            rsi = rsi,
            atrPercent = atrPercent,
            bbBandwidth = bbBandwidth,
            trendBias = trendBias,
            structure = structure,
            setupType = setupType,
            isFalseBreakout = isFalseBreakout,
            isConsolidating = isConsolidating
        )

        return IndicatorSnapshot(
            ema9 = ema9,
            ema20 = ema20,
            ema50 = ema50,
            ema200 = ema200,
            rsi14 = rsi,
            macdLine = macd.macdLine.lastOrNull(),
            macdSignal = macd.signalLine.lastOrNull(),
            macdHistogram = macd.histogram.lastOrNull(),
            bbUpper = bbUpper,
            bbMiddle = bbMiddle,
            bbLower = bbLower,
            atr14 = atr,
            atrPercent = atrPercent,
            bbBandwidth = bbBandwidth,
            supportLevels = supports,
            resistanceLevels = resistances,
            trendBias = trendBias,
            marketStructure = structure,
            candlestickPattern = pattern,
            setupType = setupType,
            marketCondition = condition,
            isFalseBreakout = isFalseBreakout,
            isConsolidating = isConsolidating
        )
    }
}
