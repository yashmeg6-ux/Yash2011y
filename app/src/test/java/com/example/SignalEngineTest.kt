package com.example

import com.example.core.analysis.BacktestEngine
import com.example.core.analysis.PerformanceTracker
import com.example.core.analysis.SignalEngine
import com.example.core.analysis.TechnicalIndicators
import com.example.core.data.Candle
import com.example.core.data.DiscoveredMarket
import com.example.core.data.MarketCondition
import com.example.core.data.MtfConfirmationStatus
import com.example.core.data.SignalDirection
import com.example.core.data.SignalStatus
import com.example.core.data.Timeframe
import com.example.core.data.TradingSignal
import com.example.core.notifications.SignalNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalEngineTest {

    private fun generateWaveUptrend(count: Int = 220, start: Double = 1000.0): List<Candle> {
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
            Candle(1_700_000_000L + idx * 900L, open, high, low, close)
        }
    }

    private fun generateWaveDowntrend(count: Int = 220, start: Double = 2000.0): List<Candle> {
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
            Candle(1_700_000_000L + idx * 900L, open, high, low, close)
        }
    }

    private fun allTfMap(candles: List<Candle>): Map<Timeframe, List<Candle>> =
        Timeframe.entries.associateWith { candles }

    @Test
    fun indicatorsComputeValidEmaRsiMacdBollingerAtrAndCondition() {
        val candles = generateWaveUptrend(220, 1000.0)
        val snap = TechnicalIndicators.snapshot(candles)
        assertNotNull(snap.ema9)
        assertNotNull(snap.ema20)
        assertNotNull(snap.ema50)
        assertNotNull(snap.ema200)
        assertTrue((snap.ema9 ?: 0.0) > (snap.ema20 ?: 0.0))
        assertTrue((snap.ema20 ?: 0.0) > (snap.ema50 ?: 0.0))
        assertTrue((snap.ema50 ?: 0.0) > (snap.ema200 ?: 0.0))
        assertNotNull(snap.rsi14)
        assertNotNull(snap.macdHistogram)
        assertNotNull(snap.bbUpper)
        assertNotNull(snap.atr14)
        assertNotNull(snap.atrPercent)
        assertNotNull(snap.bbBandwidth)
        assertEquals(SignalDirection.BUY, snap.trendBias)
        assertEquals(MarketCondition.STRONG_BULLISH, snap.marketCondition)
    }

    @Test
    fun signalEngineProducesBullishLevelsWithValidRiskReward() {
        val bull = generateWaveUptrend()
        val result = SignalEngine.analyzeMarket(
            symbol = "R_75",
            marketName = "Volatility 75",
            provider = "Deriv WebSocket",
            timeframe = Timeframe.M15,
            candlesByTimeframe = allTfMap(bull),
            minConfidenceThreshold = 55,
            isDataStale = false,
            dataQualityScore = 95
        )
        assertNotNull(result)
        val scan = checkNotNull(result)
        assertEquals(SignalDirection.BUY, scan.direction)
        assertEquals(MtfConfirmationStatus.ALIGNED, scan.mtf.status)
        assertEquals(5, scan.mtf.agreementCount)
        assertTrue(scan.stopLoss < scan.entry)
        assertTrue(scan.tp1 > scan.entry)
        assertTrue(scan.tp2 > scan.tp1)
        assertTrue(scan.tp3 > scan.tp2)
        assertTrue(scan.score.total >= 55)
    }

    @Test
    fun staleDataStrictlyBlocksActionableSignals() {
        val bull = generateWaveUptrend()
        val result = SignalEngine.analyzeMarket(
            symbol = "R_75",
            marketName = "Volatility 75",
            provider = "Deriv WebSocket",
            timeframe = Timeframe.M15,
            candlesByTimeframe = allTfMap(bull),
            minConfidenceThreshold = 55,
            isDataStale = true,
            dataQualityScore = 20
        )
        assertNotNull(result)
        assertEquals(SignalDirection.WAIT, result?.direction)
        assertTrue(result?.explanationEn?.contains("stale", ignoreCase = true) == true)
    }

    @Test
    fun conflictingMtfForcesWaitSignal() {
        val bull = generateWaveUptrend()
        val bear = generateWaveDowntrend()
        val mixed = mapOf(
            Timeframe.M1 to bull,
            Timeframe.M5 to bull,
            Timeframe.M15 to bull,
            Timeframe.M30 to bear,
            Timeframe.H1 to bear,
            Timeframe.H4 to bear
        )
        val result = SignalEngine.analyzeMarket(
            symbol = "R_25",
            marketName = "Volatility 25",
            provider = "Deriv WebSocket",
            timeframe = Timeframe.M15,
            candlesByTimeframe = mixed,
            minConfidenceThreshold = 55
        )
        assertNotNull(result)
        assertEquals(MtfConfirmationStatus.CONFLICTING, result?.mtf?.status)
        assertEquals(SignalDirection.WAIT, result?.direction)
    }

    @Test
    fun bestTradeReturnsNullWhenNoValidOpportunityExists() {
        val bull = generateWaveUptrend()
        val waitScan = checkNotNull(
            SignalEngine.analyzeMarket(
                symbol = "R_75",
                marketName = "Volatility 75",
                provider = "Deriv WebSocket",
                timeframe = Timeframe.M15,
                candlesByTimeframe = allTfMap(bull),
                isDataStale = true
            )
        )
        val market = DiscoveredMarket(
            symbol = "R_75", displayName = "Volatility 75", marketType = "Synthetic",
            submarket = "Vol", provider = "Deriv", available = true, marketOpen = true,
            enabled = true, pipSize = 0.01, minStake = 0.35, minLot = 0.001,
            contractValuePerPoint = 1.0, lastPrice = 1200.0, lastTickEpochMs = System.currentTimeMillis()
        )
        val stats = PerformanceTracker.calculateStats(emptyList())
        assertNull(SignalEngine.rankBestTrade(listOf(waitScan), stats, listOf(market)))
    }

    @Test
    fun lifecycle9StateAndConservativeAmbiguousCandleEvaluation() {
        val buySignal = TradingSignal(
            id = "sig1",
            symbol = "R_75",
            direction = "BUY",
            entry = 100.0,
            stopLoss = 95.0,
            tp1 = 107.5,
            tp2 = 112.5,
            tp3 = 120.0,
            status = "WAITING_FOR_ENTRY",
            expiresAtEpochMs = System.currentTimeMillis() + 60_000L
        )
        assertEquals(SignalStatus.ENTRY_REACHED, SignalEngine.evaluateSignalLifecycle(buySignal, 100.05, System.currentTimeMillis()))
        assertEquals(SignalStatus.STOP_LOSS_HIT, SignalEngine.evaluateSignalLifecycle(buySignal, 94.0, System.currentTimeMillis()))
        // Unfilled signal jumping far past entry zone without filling must be marked MISSED_ENTRY (never chase price)
        assertEquals(SignalStatus.MISSED_ENTRY, SignalEngine.evaluateSignalLifecycle(buySignal, 108.0, System.currentTimeMillis()))

        val activeBuy = buySignal.copy(status = "ACTIVE")
        assertEquals(SignalStatus.TP1_HIT, SignalEngine.evaluateSignalLifecycle(activeBuy, 108.0, System.currentTimeMillis()))
        assertEquals(SignalStatus.TP3_HIT, SignalEngine.evaluateSignalLifecycle(activeBuy, 121.0, System.currentTimeMillis()))

        // Ambiguous candle touching both SL (95) and TP1 (107.5) must resolve conservatively as STOP_LOSS_HIT
        val ambiguousCandle = Candle(1_700_000_000L, open = 100.0, high = 110.0, low = 90.0, close = 106.0)
        assertEquals(
            SignalStatus.STOP_LOSS_HIT,
            SignalEngine.evaluateSignalCandleConservative(SignalDirection.BUY, 95.0, 107.5, ambiguousCandle)
        )
    }

    @Test
    fun performanceTrackerIncludesLossesAndCalculatesMetrics() {
        val signals = listOf(
            TradingSignal(id = "1", symbol = "R_75", direction = "BUY", timeframe = "M15", status = "TP2_HIT", riskReward = 2.5),
            TradingSignal(id = "2", symbol = "R_75", direction = "BUY", timeframe = "M15", status = "STOP_LOSS_HIT", riskReward = 2.5),
            TradingSignal(id = "3", symbol = "R_25", direction = "SELL", timeframe = "H1", status = "TP1_HIT", riskReward = 2.5),
            TradingSignal(id = "4", symbol = "R_25", direction = "SELL", timeframe = "H1", status = "EXPIRED", riskReward = 2.5)
        )
        val rawStats = PerformanceTracker.calculateStats(signals, transactionCostR = 0.0)
        assertEquals(4, rawStats.totalSignals)
        assertEquals(2, rawStats.winningSignals)
        assertEquals(1, rawStats.losingSignals)
        assertEquals(1, rawStats.breakevenSignals)
        assertEquals(66.666, rawStats.winRatePercent, 0.1)
        assertEquals(4.0, rawStats.profitFactor, 0.01) // (2.5 + 1.5) / 1.0 = 4.0
        assertEquals(1.0, rawStats.maxDrawdownR, 0.01)

        val costStats = PerformanceTracker.calculateStats(signals) // default 0.08R cost/trade
        assertTrue(costStats.profitFactor < rawStats.profitFactor)
        assertEquals(1.08, costStats.maxDrawdownR, 0.01)
    }

    @Test
    fun backtestFlagsInsufficientEvidenceAndRespectsCosts() {
        val bull = generateWaveUptrend(90)
        val res = BacktestEngine.runWalkForwardBacktest("R_75", Timeframe.M15, bull, spread = 0.5, slippage = 0.2)
        assertTrue(res.insufficientEvidence)
        assertEquals(0.5, res.spreadAssumed, 0.001)
        assertEquals(0.2, res.slippageAssumed, 0.001)
        assertTrue(res.equityCurve.isNotEmpty())
    }

    @Test
    fun quietHoursOvernightWrapWorksCorrectly() {
        assertTrue(SignalNotificationHelper.isInQuietHours(23, quietEnabled = true, startHour = 22, endHour = 7))
        assertTrue(SignalNotificationHelper.isInQuietHours(3, quietEnabled = true, startHour = 22, endHour = 7))
        assertFalse(SignalNotificationHelper.isInQuietHours(12, quietEnabled = true, startHour = 22, endHour = 7))
        assertFalse(SignalNotificationHelper.isInQuietHours(23, quietEnabled = false, startHour = 22, endHour = 7))
    }
}
