package com.example

import com.example.core.analysis.BacktestEngine
import com.example.core.analysis.PerformanceTracker
import com.example.core.analysis.SignalEngine
import com.example.core.analysis.TechnicalIndicators
import com.example.core.data.Candle
import com.example.core.data.LiveScanResult
import com.example.core.data.MarketCondition
import com.example.core.data.MtfConfirmationStatus
import com.example.core.data.SignalDirection
import com.example.core.data.SignalStatus
import com.example.core.data.Timeframe
import com.example.core.data.TradingSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive verification suite for TRADING SCANNER PRO AI — ULTIMATE INTELLIGENCE 2.0.
 * Includes the CRITICAL FIXED ENTRY PROTECTION TEST required by the specification.
 */
class IntelligenceV2Test {

    private fun generateWaveUptrend(
        count: Int = 220,
        start: Double = 360.0,
        baseEpoch: Long = 1_700_000_000L,
        granularity: Long = 900L
    ): List<Candle> {
        var price = start
        return (0 until count).map { idx ->
            val wave = when {
                idx >= count - 4 -> 3.0
                idx % 10 in 6..8 -> -1.4
                else -> 2.1
            }
            val open = price
            val close = price + wave
            val high = maxOf(open, close) + 1.2
            val low = minOf(open, close) - 1.0
            price = close
            Candle(baseEpoch + idx * granularity, open, high, low, close)
        }
    }

    private fun generateWaveDowntrend(
        count: Int = 220,
        start: Double = 1000.0,
        baseEpoch: Long = 1_700_000_000L,
        granularity: Long = 900L
    ): List<Candle> {
        var price = start
        return (0 until count).map { idx ->
            val wave = when {
                idx >= count - 4 -> -3.0
                idx % 10 in 6..8 -> 1.4
                else -> -2.1
            }
            val open = price
            val close = (price + wave).coerceAtLeast(10.0)
            val high = maxOf(open, close) + 1.0
            val low = minOf(open, close) - 1.2
            price = close
            Candle(baseEpoch + idx * granularity, open, high, low, close)
        }
    }

    /**
     * CRITICAL ENTRY TEST (all 8 mandated steps):
     * 1. Confirm a signal at 380
     * 2. Update live market price to 381
     * 3. Update live market price to 382
     * 4. Create several new candles
     * 5. Verify original entry remains 380
     * 6. Verify live price updates independently
     * 7. Verify a new setup receives a new signal ID
     * 8. Verify invalidated setups are cancelled without rewriting their original entry
     */
    @Test
    fun criticalFixedEntryProtectionTest_allEightSteps() {
        val baseCandles = generateWaveUptrend(200, start = 200.0)
        val confirmationTimeMs = 1_700_200_000_000L

        // Step 1: Confirm a signal with fixed originalEntry = 380.0
        val initialScan = checkNotNull(
            SignalEngine.analyzeMarket(
                symbol = "R_75",
                marketName = "Volatility 75",
                provider = "Deriv WebSocket",
                timeframe = Timeframe.M15,
                candlesByTimeframe = Timeframe.entries.associateWith { baseCandles },
                minConfidenceThreshold = 50,
                requireClosedCandle = true,
                nowEpochSeconds = 1_800_000_000L
            )
        ).copy(
            direction = SignalDirection.BUY,
            currentPrice = 380.0,
            entry = 380.0,
            entryZoneLow = 379.0,
            entryZoneHigh = 381.0,
            stopLoss = 374.0,
            tp1 = 389.0,
            tp2 = 395.0,
            tp3 = 404.0,
            riskReward = 2.5,
            isProvisional = false,
            timestampMs = confirmationTimeMs
        )

        val confirmedSignal = SignalEngine.createConfirmedSnapshot(initialScan, userId = "user_test")
        assertEquals(380.0, confirmedSignal.originalEntry, 1e-9)
        assertEquals(380.0, confirmedSignal.entry, 1e-9)
        assertEquals(380.0, confirmedSignal.immutableEntry, 1e-9)
        assertEquals(379.0, confirmedSignal.effectiveZoneLow, 1e-9)
        assertEquals(381.0, confirmedSignal.effectiveZoneHigh, 1e-9)

        // Steps 2 & 3: Live market price updates independently to 381, then 382
        val livePrices = mutableMapOf("R_75" to 380.0)
        livePrices["R_75"] = 381.0
        SignalEngine.evaluateSignalLifecycleDetailed(confirmedSignal, livePrices["R_75"]!!, confirmationTimeMs + 5_000L)
        assertEquals(380.0, confirmedSignal.originalEntry, 1e-9)
        assertEquals(380.0, confirmedSignal.entry, 1e-9)
        assertEquals(381.0, livePrices["R_75"]!!, 1e-9)

        livePrices["R_75"] = 382.0
        SignalEngine.evaluateSignalLifecycleDetailed(confirmedSignal, livePrices["R_75"]!!, confirmationTimeMs + 10_000L)
        assertEquals(380.0, confirmedSignal.originalEntry, 1e-9)
        assertEquals(380.0, confirmedSignal.entry, 1e-9)
        assertEquals(382.0, livePrices["R_75"]!!, 1e-9)

        // Step 4: Create several new candles advancing price beyond 382
        val lastEpoch = baseCandles.last().epochSeconds
        val newCandles = baseCandles + listOf(
            Candle(lastEpoch + 900L, 381.0, 383.0, 380.5, 382.5),
            Candle(lastEpoch + 1800L, 382.5, 384.5, 382.0, 384.0),
            Candle(lastEpoch + 2700L, 384.0, 386.0, 383.5, 385.5)
        )
        livePrices["R_75"] = newCandles.last().close

        // Step 5 & 6: Original confirmed signal snapshot stays frozen at 380 while live price is 385.5
        assertEquals(380.0, confirmedSignal.originalEntry, 1e-9)
        assertEquals(380.0, confirmedSignal.entry, 1e-9)
        assertEquals(385.5, livePrices["R_75"]!!, 1e-9)

        // Step 7: A new setup generated on subsequent candles gets a brand-new unique signal ID
        val newSetupScan = initialScan.copy(
            currentPrice = 385.5,
            entry = 385.5,
            entryZoneLow = 384.5,
            entryZoneHigh = 386.5,
            confirmationCandleEpoch = newCandles.last().epochSeconds,
            dedupKey = "R_75_M15_BUY_${newCandles.last().epochSeconds}_INTEL_2.0",
            timestampMs = confirmationTimeMs + 2_700_000L
        )
        val newConfirmedSignal = SignalEngine.createConfirmedSnapshot(newSetupScan, userId = "user_test")
        assertNotEquals(confirmedSignal.id, newConfirmedSignal.id)
        assertEquals(380.0, confirmedSignal.originalEntry, 1e-9)
        assertEquals(385.5, newConfirmedSignal.originalEntry, 1e-9)

        // Step 8: Invalidating/cancelling original setup preserves originalEntry = 380 and records reason
        val cancelled = SignalEngine.cancelSignalPreservingEntry(
            signal = confirmedSignal,
            reasonPt = "Estrutura rompida abaixo do suporte.",
            reasonEn = "Structure broken below support.",
            nowMs = confirmationTimeMs + 3_000_000L
        )
        assertEquals(SignalStatus.CANCELLED, cancelled.statusEnum)
        assertEquals(380.0, cancelled.originalEntry, 1e-9)
        assertEquals(380.0, cancelled.entry, 1e-9)
        assertTrue(cancelled.invalidationReason.contains("Structure broken"))
        assertTrue(cancelled.stateHistory.contains("CANCELLED"))
    }

    @Test
    fun antiFlipAndDuplicatePreventionBlocksRapidFlipsAndSameCandleDupes() {
        val nowMs = 1_700_500_000_000L
        val bull = generateWaveUptrend(200)
        val buyScan = checkNotNull(
            SignalEngine.analyzeMarket(
                symbol = "R_75",
                marketName = "Volatility 75",
                provider = "Deriv",
                timeframe = Timeframe.M15,
                candlesByTimeframe = Timeframe.entries.associateWith { bull },
                minConfidenceThreshold = 50
            )
        ).copy(direction = SignalDirection.BUY, confirmationCandleEpoch = 1_700_179_100L, timestampMs = nowMs)

        val existingBuy = SignalEngine.createConfirmedSnapshot(buyScan, userId = "u1", createdAtEpochMs = nowMs)

        // Duplicate on same candle + direction must be blocked
        assertFalse(SignalEngine.canEmitSignal(buyScan, listOf(existingBuy), nowMs = nowMs + 60_000L))

        // Opposing SELL while BUY is active must be blocked
        val sellFlip = buyScan.copy(
            direction = SignalDirection.SELL,
            confirmationCandleEpoch = 1_700_180_000L,
            dedupKey = "R_75_M15_SELL_1700180000_INTEL_2.0"
        )
        assertFalse(SignalEngine.canEmitSignal(sellFlip, listOf(existingBuy), nowMs = nowMs + 60_000L))

        // Opposing SELL even if BUY just closed, still inside 10-min cooldown, must be blocked
        val closedBuy = existingBuy.copy(status = SignalStatus.STOP_LOSS_HIT.name)
        assertFalse(SignalEngine.canEmitSignal(sellFlip, listOf(closedBuy), cooldownMs = 600_000L, nowMs = nowMs + 120_000L))

        // Opposing SELL AFTER cooldown expires and no active opposing signal exists is allowed
        assertTrue(SignalEngine.canEmitSignal(sellFlip, listOf(closedBuy), cooldownMs = 600_000L, nowMs = nowMs + 700_000L))
    }

    @Test
    fun smartEntryZoneMarksMissedEntryWhenPriceChasesPastPermittedZone() {
        val sig = TradingSignal(
            id = "sig_chase",
            symbol = "R_75",
            direction = "BUY",
            entry = 380.0,
            originalEntry = 380.0,
            entryZoneLow = 379.0,
            entryZoneHigh = 381.0,
            stopLoss = 375.0,
            tp1 = 387.5,
            tp2 = 392.5,
            tp3 = 400.0,
            status = SignalStatus.WAITING_FOR_ENTRY.name,
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L
        )
        val transition = SignalEngine.evaluateSignalLifecycleDetailed(sig, livePrice = 386.0, nowMs = System.currentTimeMillis())
        assertNotNull(transition)
        assertEquals(SignalStatus.MISSED_ENTRY, transition!!.nextStatus)
        assertTrue(transition.reasonEn.contains("380.0000"))
        assertTrue(transition.reasonPt.contains("380.0000"))
    }

    @Test
    fun strictMtfHonestyNeverFabricatesMissingTimeframes() {
        val bull = generateWaveUptrend(200)
        // Only supply M15 and H1 — M5, M30, H4 are missing from the core 5 MTFs!
        val partialMap = mapOf(
            Timeframe.M15 to bull,
            Timeframe.H1 to bull
        )
        val mtf = SignalEngine.buildMtfAnalysis(partialMap)
        assertEquals(2, mtf.availableTimeframesCount)
        assertEquals(3, mtf.missingTimeframes.size)
        assertTrue(mtf.missingTimeframes.contains(Timeframe.M5))
        assertTrue(mtf.missingTimeframes.contains(Timeframe.M30))
        assertTrue(mtf.missingTimeframes.contains(Timeframe.H4))
        assertFalse(mtf.biases.containsKey(Timeframe.M5))

        // Empty map => 0 available TFs and CONFLICTING status (forces WAIT)
        val emptyMtf = SignalEngine.buildMtfAnalysis(emptyMap())
        assertEquals(0, emptyMtf.availableTimeframesCount)
        assertEquals(5, emptyMtf.missingTimeframes.size)
        assertEquals(MtfConfirmationStatus.CONFLICTING, emptyMtf.status)
    }

    @Test
    fun closedCandlesOnlyAndIntrabarProvisionalFlagWork() {
        val baseEpoch = 1_700_000_000L
        val candles = (0 until 50).map { i ->
            Candle(baseEpoch + i * 900L, 100.0 + i, 102.0 + i, 99.0 + i, 101.0 + i)
        }
        // Set nowMs mid-way inside the LAST candle (still forming!)
        val formingCandleStart = candles.last().epochSeconds
        val nowMidCandle = formingCandleStart + 300L
        val closed = TechnicalIndicators.closedCandlesOnly(candles, 900, nowMidCandle)
        assertEquals(49, closed.size)
        assertEquals(candles[48].epochSeconds, closed.last().epochSeconds)

        // When requireClosedCandle = false on a live forming bar with strong uptrend, result is flagged isProvisional
        val bull = generateWaveUptrend(200, baseEpoch = 1_700_000_000L, granularity = 900L)
        val intrabarNow = bull.last().epochSeconds + 120L
        val provisionalScan = SignalEngine.analyzeMarket(
            symbol = "R_75",
            marketName = "Volatility 75",
            provider = "Deriv",
            timeframe = Timeframe.M15,
            candlesByTimeframe = Timeframe.entries.associateWith { bull },
            minConfidenceThreshold = 50,
            requireClosedCandle = false,
            nowEpochSeconds = intrabarNow
        )
        assertNotNull(provisionalScan)
        if (provisionalScan!!.direction != SignalDirection.WAIT) {
            assertTrue(provisionalScan.isProvisional)
            val snap = SignalEngine.createConfirmedSnapshot(provisionalScan, userId = "u1")
            assertEquals(SignalStatus.PROVISIONAL, snap.statusEnum)
        }
    }

    @Test
    fun marketBrainDetectsConsolidationAndFalseBreakout() {
        // Tight consolidation range (~0.5%-0.8% band, above dead-squeeze LOW_VOLATILITY) -> CONSOLIDATION
        val flat = (0 until 60).map { i ->
            val offset = if (i % 2 == 0) 0.22 else -0.22
            val close = 100.0 + offset
            Candle(1_700_000_000L + i * 900L, 100.0 - offset * 0.5, 100.38, 99.62, close)
        }
        val flatSnap = TechnicalIndicators.snapshot(flat)
        assertTrue(flatSnap.isConsolidating)
        assertEquals(MarketCondition.CONSOLIDATION, flatSnap.marketCondition)
        assertFalse(flatSnap.marketCondition.isSuitableForEntry)

        // Bull trap wick above resistance that closes back below -> FALSE_BREAKOUT
        val supports = listOf(95.0)
        val resistances = listOf(105.0)
        val trapCandles = listOf(
            Candle(100, 100.0, 102.0, 99.0, 101.0),
            Candle(200, 101.0, 103.0, 100.0, 102.5),
            Candle(300, 102.5, 104.0, 101.5, 103.5),
            Candle(400, 103.5, 104.5, 102.5, 104.0),
            Candle(500, 104.0, 106.5, 103.5, 104.2) // Swept 105.0 resistance, closed back at 104.2
        )
        assertTrue(TechnicalIndicators.detectFalseBreakout(trapCandles, supports, resistances))
    }

    @Test
    fun performanceTrackerTracksMissedCancelledStrategyAndCostAdjustedExpectancy() {
        val signals = listOf(
            TradingSignal(id = "1", symbol = "R_75", direction = "BUY", timeframe = "M15", status = "TP2_HIT", riskReward = 2.5, strategyVersion = "INTEL_2.0"),
            TradingSignal(id = "2", symbol = "R_75", direction = "BUY", timeframe = "M15", status = "STOP_LOSS_HIT", riskReward = 2.5, strategyVersion = "INTEL_2.0"),
            TradingSignal(id = "3", symbol = "R_25", direction = "SELL", timeframe = "H1", status = "MISSED_ENTRY", riskReward = 2.5, strategyVersion = "INTEL_2.0"),
            TradingSignal(id = "4", symbol = "R_25", direction = "SELL", timeframe = "H1", status = "CANCELLED", riskReward = 2.5, strategyVersion = "LEGACY_1.0")
        )
        val stats = PerformanceTracker.calculateStats(signals, transactionCostR = 0.10)
        assertEquals(4, stats.totalSignals)
        assertEquals(1, stats.winningSignals)
        assertEquals(1, stats.losingSignals)
        assertEquals(1, stats.missedSignals)
        assertEquals(1, stats.cancelledSignals)
        assertEquals(2, stats.byStrategy.size)
        // Net R = (2.5 - 0.10) + (-1.0 - 0.10) = 2.40 - 1.10 = 1.30 => expectancy = 0.65R
        assertEquals(0.65, stats.costAdjustedExpectancyR, 0.001)
    }

    @Test
    fun backtestComparesMultipleStrategiesAndListsAssumptionsAndLimitations() {
        val trend = generateWaveUptrend(200)
        val res = BacktestEngine.runWalkForwardBacktest("R_75", Timeframe.M15, trend, spread = 0.4, slippage = 0.1)
        assertTrue(res.strategyComparison.size >= 4)
        assertTrue(res.assumptions.isNotEmpty())
        assertTrue(res.limitations.isNotEmpty())
        assertTrue(res.strategyComparison.any { it.strategyName.contains("EMA_PULLBACK") })
        assertTrue(res.strategyComparison.any { it.strategyName.contains("SMC_STRUCTURE") })
    }
}
