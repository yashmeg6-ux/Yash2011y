package com.example.core.analysis

import com.example.core.data.Candle
import com.example.core.data.FairValueGapZone
import com.example.core.data.OrderBlockZone
import com.example.core.data.SignalDirection
import com.example.core.data.SmcEventType
import com.example.core.data.SmcStructureEvent
import com.example.core.data.SmartMoneySnapshot
import com.example.core.data.SwingPoint
import kotlin.math.abs

/**
 * Objective Smart Money Concepts (SMC) detection engine.
 * All detections run strictly on CLOSED candles using deterministic mathematical rules:
 * - Fractal Swings: 5-bar pivot (high/low strictly exceeds 2 bars on each side).
 * - Liquidity Sweep: wick pierces prior swing high/low and candle CLOSES back inside.
 * - BOS (Break of Structure): candle CLOSES beyond prior swing in the prevailing structural direction.
 * - CHoCH (Change of Character): candle CLOSES beyond prior counter-trend swing, shifting bias.
 * - Order Block (OB): last opposing candle before a displacement bar (body >= 1.35 * ATR) breaking structure.
 * - Fair Value Gap (FVG): 3-bar imbalance (c[i-2].high < c[i].low or c[i-2].low > c[i].high) >= 0.15 * ATR.
 */
object SmartMoneyEngine {

    private const val FRACTAL_SIDE = 2
    private const val DISPLACEMENT_ATR_MULT = 1.35
    private const val MIN_FVG_ATR_MULT = 0.15

    fun analyze(candles: List<Candle>, atr: Double? = null): SmartMoneySnapshot {
        val valid = candles.filter { it.isValid }
        if (valid.size < 15) {
            return SmartMoneySnapshot(
                structuralBias = SignalDirection.WAIT,
                summaryPt = "Candles fechados insuficientes para SMC (< 15).",
                summaryEn = "Insufficient closed candles for SMC (< 15)."
            )
        }

        val resolvedAtr = (atr ?: TechnicalIndicators.calculateAtr(valid, 14) ?: 0.0)
            .coerceAtLeast(valid.last().close * 0.0005)
        val lookback = valid.takeLast(120)

        val swingHighs = mutableListOf<SwingPoint>()
        val swingLows = mutableListOf<SwingPoint>()
        for (i in FRACTAL_SIDE until lookback.size - FRACTAL_SIDE) {
            val c = lookback[i]
            val isHigh = (1..FRACTAL_SIDE).all { offset ->
                c.high > lookback[i - offset].high && c.high >= lookback[i + offset].high
            }
            val isLow = (1..FRACTAL_SIDE).all { offset ->
                c.low < lookback[i - offset].low && c.low <= lookback[i + offset].low
            }
            if (isHigh) swingHighs.add(SwingPoint(i, c.epochSeconds, c.high, isHigh = true))
            if (isLow) swingLows.add(SwingPoint(i, c.epochSeconds, c.low, isHigh = false))
        }

        // Detect BOS, CHoCH, and Liquidity Sweeps chronologically across closed bars
        val events = mutableListOf<SmcStructureEvent>()
        var bias = SignalDirection.WAIT
        var lastSwingHigh: SwingPoint? = null
        var lastSwingLow: SwingPoint? = null
        var shIdx = 0
        var slIdx = 0

        for (i in 0 until lookback.size) {
            while (shIdx < swingHighs.size && swingHighs[shIdx].index + FRACTAL_SIDE <= i) {
                lastSwingHigh = swingHighs[shIdx]
                shIdx++
            }
            while (slIdx < swingLows.size && swingLows[slIdx].index + FRACTAL_SIDE <= i) {
                lastSwingLow = swingLows[slIdx]
                slIdx++
            }

            val bar = lookback[i]
            val sh = lastSwingHigh
            val sl = lastSwingLow

            if (sh != null && i > sh.index + FRACTAL_SIDE) {
                if (bar.close > sh.price) {
                    val eventType = if (bias == SignalDirection.SELL) SmcEventType.CHOCH_BULL else SmcEventType.BOS_BULL
                    events.add(SmcStructureEvent(eventType, bar.epochSeconds, sh.price, bar.close))
                    bias = SignalDirection.BUY
                    lastSwingHigh = null // Consume broken swing so the same level isn't double-counted
                } else if (bar.high > sh.price && bar.close <= sh.price) {
                    events.add(SmcStructureEvent(SmcEventType.LIQUIDITY_SWEEP_BEAR, bar.epochSeconds, sh.price, bar.high))
                    lastSwingHigh = null
                }
            }

            if (sl != null && i > sl.index + FRACTAL_SIDE) {
                if (bar.close < sl.price) {
                    val eventType = if (bias == SignalDirection.BUY) SmcEventType.CHOCH_BEAR else SmcEventType.BOS_BEAR
                    events.add(SmcStructureEvent(eventType, bar.epochSeconds, sl.price, bar.close))
                    bias = SignalDirection.SELL
                    lastSwingLow = null
                } else if (bar.low < sl.price && bar.close >= sl.price) {
                    events.add(SmcStructureEvent(SmcEventType.LIQUIDITY_SWEEP_BULL, bar.epochSeconds, sl.price, bar.low))
                    lastSwingLow = null
                }
            }
        }

        // Detect Order Blocks (last opposing candle before a displacement bar)
        val orderBlocks = mutableListOf<OrderBlockZone>()
        for (i in 2 until lookback.size) {
            val disp = lookback[i]
            val body = abs(disp.close - disp.open)
            if (body < resolvedAtr * DISPLACEMENT_ATR_MULT) continue

            val isBullDisp = disp.close > disp.open
            val prev = lookback[i - 1]
            val matchesOpposing = if (isBullDisp) prev.close < prev.open else prev.close > prev.open
            if (!matchesOpposing) continue

            val low = minOf(prev.open, prev.close)
            val high = maxOf(prev.open, prev.close)
            // Check mitigation strictly by subsequent closed candles
            val mitigated = (i + 1 until lookback.size).any { j ->
                val later = lookback[j]
                if (isBullDisp) later.close < low else later.close > high
            }
            orderBlocks.add(
                OrderBlockZone(
                    epochSeconds = prev.epochSeconds,
                    isBullish = isBullDisp,
                    low = low,
                    high = high,
                    mitigated = mitigated
                )
            )
        }

        // Detect Fair Value Gaps (objective 3-candle imbalance >= 0.15 * ATR)
        val fvgs = mutableListOf<FairValueGapZone>()
        val minGap = resolvedAtr * MIN_FVG_ATR_MULT
        for (i in 2 until lookback.size) {
            val c0 = lookback[i - 2]
            val c2 = lookback[i]
            if (c0.high + minGap < c2.low) {
                val gapLow = c0.high
                val gapHigh = c2.low
                val mitigated = (i + 1 until lookback.size).any { j -> lookback[j].low <= gapLow }
                fvgs.add(FairValueGapZone(c2.epochSeconds, isBullish = true, low = gapLow, high = gapHigh, mitigated = mitigated))
            } else if (c0.low - minGap > c2.high) {
                val gapLow = c2.high
                val gapHigh = c0.low
                val mitigated = (i + 1 until lookback.size).any { j -> lookback[j].high >= gapHigh }
                fvgs.add(FairValueGapZone(c2.epochSeconds, isBullish = false, low = gapLow, high = gapHigh, mitigated = mitigated))
            }
        }

        val activeObs = orderBlocks.filter { !it.mitigated }.takeLast(4)
        val openFvgs = fvgs.filter { !it.mitigated }.takeLast(4)
        val recentEvents = events.takeLast(6)
        val lastEvent = recentEvents.lastOrNull()

        val lastPrice = lookback.last().close
        val nearBullOb = activeObs.any { it.isBullish && lastPrice in (it.low - resolvedAtr * 0.4)..(it.high + resolvedAtr * 0.4) }
        val nearBearOb = activeObs.any { !it.isBullish && lastPrice in (it.low - resolvedAtr * 0.4)..(it.high + resolvedAtr * 0.4) }
        val hasRecentBullSweep = recentEvents.takeLast(3).any { it.type == SmcEventType.LIQUIDITY_SWEEP_BULL }
        val hasRecentBearSweep = recentEvents.takeLast(3).any { it.type == SmcEventType.LIQUIDITY_SWEEP_BEAR }

        val eventTextPt = lastEvent?.type?.labelPt ?: "Sem quebra estrutural recente"
        val eventTextEn = lastEvent?.type?.labelEn ?: "No recent structure break"

        val summaryPt = "SMC ${bias.name} | Último: $eventTextPt | OBs ativos: ${activeObs.size} | FVGs abertos: ${openFvgs.size}" +
            (if (nearBullOb) " | Perto de OB Bull" else "") +
            (if (nearBearOb) " | Perto de OB Bear" else "") +
            (if (hasRecentBullSweep) " | Sweep Bull" else "") +
            (if (hasRecentBearSweep) " | Sweep Bear" else "")

        val summaryEn = "SMC ${bias.name} | Last: $eventTextEn | Active OBs: ${activeObs.size} | Open FVGs: ${openFvgs.size}" +
            (if (nearBullOb) " | Near Bull OB" else "") +
            (if (nearBearOb) " | Near Bear OB" else "") +
            (if (hasRecentBullSweep) " | Bull Sweep" else "") +
            (if (hasRecentBearSweep) " | Bear Sweep" else "")

        return SmartMoneySnapshot(
            structuralBias = bias,
            swingHighs = swingHighs.takeLast(5),
            swingLows = swingLows.takeLast(5),
            events = recentEvents,
            orderBlocks = activeObs,
            fairValueGaps = openFvgs,
            latestEventLabel = lastEvent?.type?.name ?: "NONE",
            nearBullishOrderBlock = nearBullOb,
            nearBearishOrderBlock = nearBearOb,
            hasRecentBullishSweep = hasRecentBullSweep,
            hasRecentBearishSweep = hasRecentBearSweep,
            summaryPt = summaryPt,
            summaryEn = summaryEn
        )
    }

    /**
     * Objective directional confluence bonus (bounded to -4..+6) for integration into the evidence score.
     */
    fun directionalBonus(direction: SignalDirection, smc: SmartMoneySnapshot): Int {
        if (direction == SignalDirection.WAIT) return 0
        var bonus = 0
        if (smc.structuralBias == direction) bonus += 2
        else if (smc.structuralBias != SignalDirection.WAIT && smc.structuralBias != direction) bonus -= 3
        if (direction == SignalDirection.BUY) {
            if (smc.hasRecentBullishSweep) bonus += 2
            if (smc.nearBullishOrderBlock) bonus += 2
            if (smc.fairValueGaps.any { it.isBullish && !it.mitigated }) bonus += 1
        } else {
            if (smc.hasRecentBearishSweep) bonus += 2
            if (smc.nearBearishOrderBlock) bonus += 2
            if (smc.fairValueGaps.any { !it.isBullish && !it.mitigated }) bonus += 1
        }
        return bonus.coerceIn(-4, 6)
    }
}
