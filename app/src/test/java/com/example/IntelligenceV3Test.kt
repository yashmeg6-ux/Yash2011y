package com.example

import com.example.core.analysis.AdaptiveRiskEngine
import com.example.core.analysis.BacktestEngine
import com.example.core.analysis.PerformanceTracker
import com.example.core.analysis.PredictiveScenarioEngine
import com.example.core.analysis.SignalEngine
import com.example.core.analysis.SmartMoneyEngine
import com.example.core.analysis.TechnicalIndicators
import com.example.core.data.Candle
import com.example.core.data.DiscoveredMarket
import com.example.core.data.MarketRegime
import com.example.core.data.MtfAnalysis
import com.example.core.data.MtfConfirmationStatus
import com.example.core.data.SignalDirection
import com.example.core.data.SmcEventType
import com.example.core.data.StrategyReliabilityTier
import com.example.core.data.Timeframe
import com.example.core.data.TradingSignal
import com.example.core.data.UncertaintyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive verification suite for TRADING SCANNER PRO AI — VERSION 3.0
 * (AI PREDICTIVE MARKET INTELLIGENCE).
 */
class IntelligenceV3Test {

    private fun generateTrendCandles(
        count: Int = 200,
        start: Double = 1000.0,
        bullish: Boolean = true,
        granularity: Long = 900L
    ): List<Candle> {
        var price = start
        val sign = if (bullish) 1.0 else -1.0
        return (0 until count).map { idx ->
            val step = when {
                idx % 12 in 8..10 -> -1.8 * sign
                else -> 2.4 * sign
            }
            val open = price
            val close = (price + step).coerceAtLeast(10.0)
            val high = maxOf(open, close) + 1.1
            val low = minOf(open, close) - 1.1
            price = close
            Candle(1_700_000_000L + idx * granularity, open, high, low, close)
        }
    }

    @Test
    fun smartMoneyEngineDetectsBosChochSweepsOrderBlocksAndFvgs() {
        val baseEpoch = 1_700_000_000L
        // Craft a clear swing high around index 5, pullback, sweep high with close inside, then BOS break above, plus displacement & FVG
        val candles = mutableListOf(
            Candle(baseEpoch + 0 * 300, 100.0, 101.0, 99.0, 100.5),
            Candle(baseEpoch + 1 * 300, 100.5, 102.0, 100.0, 101.5),
            Candle(baseEpoch + 2 * 300, 101.5, 103.0, 101.0, 102.5),
            Candle(baseEpoch + 3 * 300, 102.5, 104.0, 102.0, 103.5),
            Candle(baseEpoch + 4 * 300, 103.5, 105.0, 103.0, 104.2),
            // Index 5: clear fractal swing high at 110.0
            Candle(baseEpoch + 5 * 300, 104.2, 110.0, 104.0, 106.0),
            Candle(baseEpoch + 6 * 300, 106.0, 107.0, 103.0, 103.5),
            Candle(baseEpoch + 7 * 300, 103.5, 104.5, 101.0, 101.5),
            // Index 8: clear fractal swing low at 98.0
            Candle(baseEpoch + 8 * 300, 101.5, 102.0, 98.0, 100.0),
            Candle(baseEpoch + 9 * 300, 100.0, 102.5, 99.5, 102.0),
            Candle(baseEpoch + 10 * 300, 102.0, 105.0, 101.5, 104.5),
            // Index 11: liquidity sweep above 110.0, close back inside at 108.5
            Candle(baseEpoch + 11 * 300, 104.5, 112.0, 104.0, 108.5),
            // Index 12: opposing bearish candle (candidate bullish OB)
            Candle(baseEpoch + 12 * 300, 108.5, 109.0, 106.0, 106.2),
            // Index 13: huge bullish displacement leaving an unmitigated FVG (109.0 < 114.0)
            Candle(baseEpoch + 13 * 300, 106.2, 116.0, 106.0, 115.5),
            Candle(baseEpoch + 14 * 300, 115.5, 118.0, 114.0, 117.0),
            Candle(baseEpoch + 15 * 300, 117.0, 119.0, 115.0, 118.2),
            // Index 16: bearish sweep & break below swing low test is separate; keep uptrend healthy
            Candle(baseEpoch + 16 * 300, 118.2, 120.0, 116.5, 119.5),
            Candle(baseEpoch + 17 * 300, 119.5, 121.0, 118.0, 120.0)
        )

        val smc = SmartMoneyEngine.analyze(candles, atr = 2.0)
        assertTrue("Expected fractal swing highs", smc.swingHighs.isNotEmpty())
        assertTrue("Expected fractal swing lows", smc.swingLows.isNotEmpty())
        assertTrue("Expected liquidity sweep or BOS event", smc.events.any {
            it.type == SmcEventType.LIQUIDITY_SWEEP_BEAR || it.type == SmcEventType.BOS_BULL
        })
        assertTrue("Expected unmitigated bullish Order Block", smc.orderBlocks.any { it.isBullish && !it.mitigated })
        assertTrue("Expected open bullish Fair Value Gap", smc.fairValueGaps.any { it.isBullish && !it.mitigated })

        val bonusBull = SmartMoneyEngine.directionalBonus(SignalDirection.BUY, smc)
        assertTrue("SMC bonus must be bounded in -4..6", bonusBull in -4..6)
    }

    @Test
    fun smartMoneyEngineDetectsChochOnStructuralBiasShift() {
        val candles = mutableListOf<Candle>()
        var price = 100.0
        // Initial rally creates fractal high & low, then breaks up (sets bias BUY)
        val moves = listOf(
            2.0, 3.0, 4.0, -3.0, -4.0, 3.0, 4.0, 5.0, 6.0, // rally breaking initial high -> BOS_BULL (bias = BUY)
            -2.0, -3.0, -4.0, -6.0, -7.0, -6.0, -5.0, -4.0, -3.0 // sharp breakdown below swing low -> CHOCH_BEAR
        )
        moves.forEachIndexed { idx, delta ->
            val open = price
            val close = price + delta
            val high = maxOf(open, close) + 1.0
            val low = minOf(open, close) - 1.0
            candles.add(Candle(1_700_000_000L + idx * 900L, open, high, low, close))
            price = close
        }
        val smc = SmartMoneyEngine.analyze(candles, atr = 2.0)
        assertTrue("Expected structural events to be captured", smc.events.isNotEmpty())
        assertEquals(SignalDirection.SELL, smc.structuralBias)
    }

    @Test
    fun predictiveScenarioWeightsSumTo100AndSurfaceConflicts() {
        val bull = generateTrendCandles(180, bullish = true)
        val snap = TechnicalIndicators.snapshot(bull)
        val smcBear = SmartMoneyEngine.analyze(generateTrendCandles(180, start = 2000.0, bullish = false))
        val conflictingMtf = MtfAnalysis(
            biases = mapOf(
                Timeframe.M5 to SignalDirection.BUY,
                Timeframe.M15 to SignalDirection.BUY,
                Timeframe.H1 to SignalDirection.SELL,
                Timeframe.H4 to SignalDirection.SELL
            ),
            shortTermTrend = SignalDirection.BUY,
            mediumTermTrend = SignalDirection.BUY,
            longTermTrend = SignalDirection.SELL,
            status = MtfConfirmationStatus.CONFLICTING,
            agreementCount = 2,
            availableTimeframesCount = 4,
            missingTimeframes = listOf(Timeframe.M30)
        )

        val scenario = PredictiveScenarioEngine.analyze(bull, snap, smcBear, conflictingMtf, horizonBars = 8)
        assertEquals(100, scenario.bullishWeight + scenario.bearishWeight + scenario.neutralWeight)
        assertTrue(scenario.regressionRSquared in 0.0..1.0)
        assertTrue(scenario.volatilityPercentile in 0.0..100.0)
        assertTrue(scenario.expectedRangeHigh > scenario.expectedRangeLow)
        assertEquals(UncertaintyLevel.HIGH, scenario.uncertaintyLevel)
        assertTrue("Should surface missing timeframe conflict", scenario.conflictsEn.any { it.contains("Missing", true) })
        assertTrue("Should surface MTF conflict", scenario.conflictsEn.any { it.contains("conflicting", true) })
        assertTrue("Should surface EMA vs SMC divergence", scenario.conflictsEn.any { it.contains("diverges", true) })
        assertTrue("Disclaimer must state NOT win prob", scenario.summaryEn.contains("not win prob", true))
    }

    @Test
    fun adaptiveRiskEngineScalesByRegimeUncertaintyAndRespectsContractSpecs() {
        val market = DiscoveredMarket(
            symbol = "R_75", displayName = "Volatility 75", marketType = "Synthetic",
            submarket = "Vol", provider = "Deriv", available = true, marketOpen = true,
            enabled = true, pipSize = 0.01, minStake = 0.35, minLot = 0.01,
            contractValuePerPoint = 1.0, lastPrice = 5000.0, lastTickEpochMs = System.currentTimeMillis()
        )

        val normalPlan = AdaptiveRiskEngine.calculate(
            accountBalanceUsd = 100.0,
            baseRiskPercent = 2.0,
            maxDailyLossPercent = 5.0,
            market = market,
            atr = 10.0,
            regime = MarketRegime.TRENDING,
            uncertainty = UncertaintyLevel.LOW,
            activeSignalsCount = 1
        )
        assertEquals(1.0, normalPlan.riskScaleFactor, 1e-6)
        assertEquals(2.0, normalPlan.riskAmountUsd, 1e-6)
        assertEquals(16.0, normalPlan.stopDistancePoints, 1e-6) // 10 * 1.6
        assertTrue(normalPlan.usedLiveAtr)
        assertEquals(0.12, normalPlan.roundedLot, 1e-6) // floor(2 / 16 = 0.125 -> 0.12)
        assertFalse(normalPlan.exceedsDailyCap)

        val unstablePlan = AdaptiveRiskEngine.calculate(
            accountBalanceUsd = 15.0,
            baseRiskPercent = 2.0,
            maxDailyLossPercent = 3.0,
            market = market,
            atr = 10.0,
            regime = MarketRegime.UNSTABLE,
            uncertainty = UncertaintyLevel.HIGH,
            activeSignalsCount = 4
        )
        assertEquals(0.5, unstablePlan.riskScaleFactor, 1e-6)
        assertEquals(1.0, unstablePlan.effectiveRiskPercent, 1e-6)
        assertEquals(25.0, unstablePlan.stopDistancePoints, 1e-6) // 10 * 2.5
        assertTrue(unstablePlan.belowMinStake)
        assertTrue(unstablePlan.belowMinLot)
        assertTrue(unstablePlan.exceedsDailyCap)
        assertTrue(unstablePlan.warningsEn.isNotEmpty())
        assertTrue(unstablePlan.warningsPt.isNotEmpty())
    }

    @Test
    fun signalEngineV3UsesCore5MtfRanksOpportunitiesAndFreezesV3SnapshotFields() {
        val bull = generateTrendCandles(200, bullish = true)
        val bear = generateTrendCandles(200, start = 5000.0, bullish = false)
        // Supply M1 as OPPOSING — must be ignored because CORE_MTF_TIMEFRAMES is M5, M15, M30, H1, H4
        val mapWithOpposingM1 = mapOf(
            Timeframe.M1 to bear,
            Timeframe.M5 to bull,
            Timeframe.M15 to bull,
            Timeframe.M30 to bull,
            Timeframe.H1 to bull,
            Timeframe.H4 to bull
        )

        val scan = checkNotNull(
            SignalEngine.analyzeMarket(
                symbol = "R_75",
                marketName = "Volatility 75",
                provider = "Deriv Public WS v1",
                timeframe = Timeframe.M15,
                candlesByTimeframe = mapWithOpposingM1,
                minConfidenceThreshold = 50,
                isDataStale = false,
                dataQualityScore = 95
            )
        )
        assertEquals("INTEL_3.0", scan.strategyVersion)
        assertEquals(5, scan.mtf.availableTimeframesCount)
        assertEquals(5, scan.mtf.agreementCount)
        assertEquals(MtfConfirmationStatus.ALIGNED, scan.mtf.status)
        assertTrue(scan.adaptiveStopDistance > 0.0)
        assertTrue(scan.scenario.bullishWeight + scan.scenario.bearishWeight + scan.scenario.neutralWeight == 100)

        val snapshot = SignalEngine.createConfirmedSnapshot(scan, userId = "u_v3")
        assertEquals("INTEL_3.0", snapshot.strategyVersion)
        assertTrue(snapshot.smcSummary.isNotBlank())
        assertTrue(snapshot.scenarioSummary.isNotBlank())
        assertTrue(snapshot.uncertaintyLevel.isNotBlank())

        // All-market opportunity ranking sorts highest quality eligible scan first and excludes WAIT
        val lowQuality = scan.copy(
            symbol = "R_25",
            marketName = "Volatility 25",
            uncertaintyLevel = UncertaintyLevel.HIGH,
            dataQualityScore = 55
        )
        val waitScan = scan.copy(symbol = "R_50", direction = SignalDirection.WAIT)
        val stats = PerformanceTracker.calculateStats(emptyList())
        val markets = listOf("R_75", "R_25", "R_50").map { sym ->
            DiscoveredMarket(
                symbol = sym, displayName = sym, marketType = "Synthetic", submarket = "Vol",
                provider = "Deriv", available = true, marketOpen = true, enabled = true,
                pipSize = 0.01, minStake = 0.35, minLot = 0.01, contractValuePerPoint = 1.0,
                lastPrice = 1200.0, lastTickEpochMs = System.currentTimeMillis(), receivingLiveTicks = true
            )
        }
        val ranked = SignalEngine.rankAllOpportunities(listOf(lowQuality, waitScan, scan), stats, markets)
        assertEquals(2, ranked.size)
        assertEquals("R_75", ranked.first().scan.symbol)
        assertEquals("R_25", ranked.last().scan.symbol)
    }

    @Test
    fun performanceTrackerClassifiesStrategyReliabilityTiersHonestly() {
        assertEquals(StrategyReliabilityTier.INSUFFICIENT_DATA, PerformanceTracker.classifyReliabilityTier(5, 2.5, 1.0))
        assertEquals(StrategyReliabilityTier.LOW, PerformanceTracker.classifyReliabilityTier(15, 1.5, 0.4))
        assertEquals(StrategyReliabilityTier.LOW, PerformanceTracker.classifyReliabilityTier(30, 0.8, -0.2))
        assertEquals(StrategyReliabilityTier.MODERATE, PerformanceTracker.classifyReliabilityTier(25, 1.2, 0.2))
        assertEquals(StrategyReliabilityTier.HIGH, PerformanceTracker.classifyReliabilityTier(45, 1.6, 0.5))

        val signals = (1..12).map { i ->
            TradingSignal(
                id = "sig_$i",
                symbol = "R_75",
                direction = "BUY",
                timeframe = "M15",
                status = if (i <= 8) "TP2_HIT" else "STOP_LOSS_HIT",
                riskReward = 2.5,
                strategyVersion = "INTEL_3.0"
            )
        }
        val stats = PerformanceTracker.calculateStats(signals)
        val rel = stats.strategyReliability.firstOrNull { it.strategyName == "INTEL_3.0" }
        assertNotNull(rel)
        assertEquals(12, rel!!.decidedTrades)
        assertEquals(StrategyReliabilityTier.LOW, rel.tier) // Honest: < 20 decided trades cannot be MODERATE/HIGH
    }

    @Test
    fun backtestEngineRunsSmcStructureV3WithZeroLookAheadAndAssignsTier() {
        // Build realistic oscillating uptrend so RSI fluctuates inside 42..72 and produces multi-window trades
        val candles = mutableListOf<Candle>()
        var price = 1000.0
        for (idx in 0 until 260) {
            val step = when (idx % 10) {
                0, 1, 2, 3, 4 -> 3.0
                5 -> 1.5
                6, 7, 8 -> -2.5
                else -> -1.0
            }
            val open = price
            val close = (price + step).coerceAtLeast(100.0)
            val high = maxOf(open, close) + 1.4
            val low = minOf(open, close) - 1.4
            candles.add(Candle(1_700_000_000L + idx * 900L, open, high, low, close))
            price = close
        }
        val res = BacktestEngine.runWalkForwardBacktest("R_75", Timeframe.M15, candles, spread = 0.3, slippage = 0.1, minQualityScore = 55)
        assertEquals(4, res.strategyComparison.size)
        val smcRow = res.strategyComparison.firstOrNull { it.strategyName == "SMC_STRUCTURE_V3" }
        assertNotNull(smcRow)
        assertNotNull(smcRow!!.reliabilityTier)
        assertEquals(res.totalTrades < 20, res.insufficientEvidence)
        assertTrue("Expected walk-forward windows on oscillating trend (trades=${res.totalTrades})", res.walkForwardTotalWindows >= 2)
        assertTrue(res.walkForwardPositiveWindows in 0..res.walkForwardTotalWindows)
    }
}
