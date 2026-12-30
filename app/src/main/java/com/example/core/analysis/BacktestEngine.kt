package com.example.core.analysis

import com.example.core.data.BacktestResult
import com.example.core.data.BacktestTrade
import com.example.core.data.Candle
import com.example.core.data.IndicatorSnapshot
import com.example.core.data.SignalDirection
import com.example.core.data.SignalStatus
import com.example.core.data.StrategyComparisonRow
import com.example.core.data.Timeframe
import kotlin.math.abs

/**
 * Walk-forward historical backtesting engine with:
 * - Zero look-ahead bias (indicators at bar i strictly inspect candles[0..i])
 * - Realistic spread and slippage deductions
 * - Conservative SL-first evaluation when both SL/TP lie within the same candle
 * - 70/30 In-Sample / Out-of-Sample validation split
 * - Multi-strategy comparison (Trend Confluence, EMA Pullback, Breakout Momentum)
 * - Explicit assumptions, limitations, and insufficient-evidence flag (< 20 trades)
 */
object BacktestEngine {

    private const val WARMUP_BARS = 45
    private const val MAX_HOLD_BARS = 24
    private const val MIN_EVIDENCE_TRADES = 20

    private enum class BacktestStrategy(val label: String) {
        TREND_CONFLUENCE("TREND_CONFLUENCE_V3"),
        EMA_PULLBACK("EMA_PULLBACK_V3"),
        BREAKOUT_MOMENTUM("BREAKOUT_MOMENTUM_V3"),
        SMC_STRUCTURE("SMC_STRUCTURE_V3")
    }

    fun runWalkForwardBacktest(
        symbol: String,
        timeframe: Timeframe,
        candles: List<Candle>,
        spread: Double = 0.0,
        slippage: Double = 0.0,
        minQualityScore: Int = 60
    ): BacktestResult {
        val validCandles = candles.filter { it.isValid }.sortedBy { it.epochSeconds }
        val safeSpread = spread.coerceAtLeast(0.0)
        val safeSlippage = slippage.coerceAtLeast(0.0)

        val defaultAssumptions = listOf(
            "Zero look-ahead bias: bar i sees only candles[0..i].",
            "Spread ($safeSpread) and slippage ($safeSlippage) deducted from entry/exit.",
            "Ambiguous intra-candle SL+TP hits always resolve conservatively as STOP_LOSS_HIT.",
            "70% In-Sample / 30% Out-of-Sample split with fixed 1:1.5 TP target."
        )
        val defaultLimitations = listOf(
            "Historical candles do not guarantee future performance.",
            "Synthetic/live broker execution latency, variable spreads, and swaps are approximated.",
            "Does not optimize strategy parameters using future bars."
        )

        if (validCandles.size <= WARMUP_BARS + 5) {
            return BacktestResult(
                symbol = symbol,
                timeframe = timeframe,
                candlesAnalyzed = validCandles.size,
                totalTrades = 0,
                inSampleTrades = 0,
                outOfSampleTrades = 0,
                wins = 0,
                losses = 0,
                winRatePercent = 0.0,
                outOfSampleWinRate = 0.0,
                profitFactor = 0.0,
                maxDrawdownR = 0.0,
                averageRR = 0.0,
                spreadAssumed = safeSpread,
                slippageAssumed = safeSlippage,
                walkForwardPositiveWindows = 0,
                walkForwardTotalWindows = 0,
                equityCurve = listOf(0.0),
                trades = emptyList(),
                insufficientEvidence = true,
                strategyComparison = emptyList(),
                assumptions = defaultAssumptions,
                limitations = defaultLimitations
            )
        }

        val primary = simulateStrategy(validCandles, BacktestStrategy.TREND_CONFLUENCE, safeSpread, safeSlippage, minQualityScore)
        val comparison = BacktestStrategy.entries.map { strategy ->
            val sim = if (strategy == BacktestStrategy.TREND_CONFLUENCE) primary
            else simulateStrategy(validCandles, strategy, safeSpread, safeSlippage, minQualityScore)
            val netR = sim.equityCurve.lastOrNull() ?: 0.0
            val expR = if (sim.trades.isNotEmpty()) netR / sim.trades.size else 0.0
            StrategyComparisonRow(
                strategyName = strategy.label,
                trades = sim.trades.size,
                winRatePercent = sim.winRatePercent,
                profitFactor = sim.profitFactor,
                maxDrawdownR = sim.maxDrawdownR,
                netReturnR = netR,
                reliabilityTier = PerformanceTracker.classifyReliabilityTier(sim.trades.size, sim.profitFactor, expR)
            )
        }

        return BacktestResult(
            symbol = symbol,
            timeframe = timeframe,
            candlesAnalyzed = validCandles.size,
            totalTrades = primary.trades.size,
            inSampleTrades = primary.inSampleCount,
            outOfSampleTrades = primary.outOfSampleCount,
            wins = primary.wins,
            losses = primary.losses,
            winRatePercent = primary.winRatePercent,
            outOfSampleWinRate = primary.outOfSampleWinRate,
            profitFactor = primary.profitFactor,
            maxDrawdownR = primary.maxDrawdownR,
            averageRR = 1.5,
            spreadAssumed = safeSpread,
            slippageAssumed = safeSlippage,
            walkForwardPositiveWindows = primary.positiveWindows,
            walkForwardTotalWindows = primary.totalWindows,
            equityCurve = primary.equityCurve,
            trades = primary.trades,
            insufficientEvidence = primary.trades.size < MIN_EVIDENCE_TRADES,
            strategyComparison = comparison,
            assumptions = defaultAssumptions,
            limitations = defaultLimitations
        )
    }

    private data class SimOutput(
        val trades: List<BacktestTrade>,
        val equityCurve: List<Double>,
        val inSampleCount: Int,
        val outOfSampleCount: Int,
        val wins: Int,
        val losses: Int,
        val winRatePercent: Double,
        val outOfSampleWinRate: Double,
        val profitFactor: Double,
        val maxDrawdownR: Double,
        val positiveWindows: Int,
        val totalWindows: Int
    )

    private fun strategyDirection(
        strategy: BacktestStrategy,
        window: List<Candle>,
        snap: IndicatorSnapshot,
        minQualityScore: Int
    ): SignalDirection {
        val rsi = snap.rsi14 ?: 50.0
        val macd = snap.macdHistogram ?: 0.0
        val dir = when (strategy) {
            BacktestStrategy.TREND_CONFLUENCE -> when {
                snap.trendBias == SignalDirection.BUY && rsi in 42.0..72.0 && macd >= 0.0 -> SignalDirection.BUY
                snap.trendBias == SignalDirection.SELL && rsi in 28.0..58.0 && macd <= 0.0 -> SignalDirection.SELL
                else -> SignalDirection.WAIT
            }
            BacktestStrategy.EMA_PULLBACK -> when {
                snap.trendBias == SignalDirection.BUY && snap.setupType == "PULLBACK_BULL" -> SignalDirection.BUY
                snap.trendBias == SignalDirection.SELL && snap.setupType == "PULLBACK_BEAR" -> SignalDirection.SELL
                else -> SignalDirection.WAIT
            }
            BacktestStrategy.BREAKOUT_MOMENTUM -> when {
                snap.setupType == "BREAKOUT_UP" && macd > 0.0 && !snap.isFalseBreakout -> SignalDirection.BUY
                snap.setupType == "BREAKOUT_DOWN" && macd < 0.0 && !snap.isFalseBreakout -> SignalDirection.SELL
                else -> SignalDirection.WAIT
            }
            BacktestStrategy.SMC_STRUCTURE -> {
                val smc = SmartMoneyEngine.analyze(window, snap.atr14)
                when {
                    smc.structuralBias == SignalDirection.BUY && (smc.nearBullishOrderBlock || smc.hasRecentBullishSweep || macd > 0.0) -> SignalDirection.BUY
                    smc.structuralBias == SignalDirection.SELL && (smc.nearBearishOrderBlock || smc.hasRecentBearishSweep || macd < 0.0) -> SignalDirection.SELL
                    else -> SignalDirection.WAIT
                }
            }
        }
        if (dir == SignalDirection.WAIT || !snap.marketCondition.isSuitableForEntry) return SignalDirection.WAIT

        var score = 45
        if (snap.marketStructure == "BULLISH_HH_HL" && dir == SignalDirection.BUY) score += 15
        if (snap.marketStructure == "BEARISH_LH_LL" && dir == SignalDirection.SELL) score += 15
        if (snap.candlestickPattern != "NONE" && snap.candlestickPattern != "DOJI") score += 10
        if (macd != 0.0) score += 10
        return if (score >= minQualityScore) dir else SignalDirection.WAIT
    }

    private fun simulateStrategy(
        validCandles: List<Candle>,
        strategy: BacktestStrategy,
        safeSpread: Double,
        safeSlippage: Double,
        minQualityScore: Int
    ): SimOutput {
        val splitIndex = (validCandles.size * 0.70).toInt().coerceIn(WARMUP_BARS, validCandles.size - 1)
        val trades = mutableListOf<BacktestTrade>()
        val equityCurve = mutableListOf(0.0)

        var i = WARMUP_BARS
        while (i < validCandles.size - 2) {
            // Strictly slice historical bars up to and including bar i (zero look-ahead)
            val window = validCandles.subList(0, i + 1)
            val snap = TechnicalIndicators.snapshot(window)
            val atr = snap.atr14 ?: run { i++; continue }
            val rawPrice = window.last().close
            if (atr <= 0.0 || rawPrice <= 0.0) { i++; continue }

            val candidateDir = strategyDirection(strategy, window, snap, minQualityScore)
            if (candidateDir == SignalDirection.WAIT) {
                i++
                continue
            }

            val slDist = maxOf(atr * 1.6, rawPrice * 0.0005)
            val costHalf = (safeSpread * 0.5) + safeSlippage
            val entryPrice = if (candidateDir == SignalDirection.BUY) rawPrice + costHalf else (rawPrice - costHalf).coerceAtLeast(0.0)
            val stopLoss = if (candidateDir == SignalDirection.BUY) (entryPrice - slDist).coerceAtLeast(0.0) else entryPrice + slDist
            val takeProfit = if (candidateDir == SignalDirection.BUY) entryPrice + slDist * 1.5 else (entryPrice - slDist * 1.5).coerceAtLeast(0.0)

            var exitBar = minOf(i + MAX_HOLD_BARS, validCandles.size - 1)
            var exitPrice = validCandles[exitBar].close
            var outcomeR = 0.0

            for (j in (i + 1)..exitBar) {
                val bar = validCandles[j]
                val hit = SignalEngine.evaluateSignalCandleConservative(candidateDir, stopLoss, takeProfit, bar)
                if (hit == SignalStatus.STOP_LOSS_HIT) {
                    exitBar = j
                    exitPrice = if (candidateDir == SignalDirection.BUY) stopLoss - safeSlippage else stopLoss + safeSlippage
                    outcomeR = -1.0 - (costHalf / slDist)
                    break
                } else if (hit == SignalStatus.TP1_HIT) {
                    exitBar = j
                    exitPrice = if (candidateDir == SignalDirection.BUY) takeProfit - safeSlippage else takeProfit + safeSlippage
                    outcomeR = 1.5 - (costHalf / slDist)
                    break
                } else if (j == exitBar) {
                    val delta = if (candidateDir == SignalDirection.BUY) (bar.close - entryPrice) else (entryPrice - bar.close)
                    outcomeR = ((delta - costHalf) / slDist).coerceIn(-2.0, 4.0)
                    exitPrice = bar.close
                }
            }

            trades.add(
                BacktestTrade(
                    entryEpoch = validCandles[i].epochSeconds,
                    exitEpoch = validCandles[exitBar].epochSeconds,
                    direction = candidateDir,
                    entryPrice = entryPrice,
                    exitPrice = exitPrice,
                    stopLoss = stopLoss,
                    takeProfit = takeProfit,
                    outcomeR = outcomeR,
                    isOutOfSample = i >= splitIndex
                )
            )
            equityCurve.add(equityCurve.last() + outcomeR)
            i = exitBar + 1
        }

        val wins = trades.count { it.outcomeR > 0.0 }
        val losses = trades.count { it.outcomeR <= 0.0 }
        val winRate = if (trades.isNotEmpty()) (wins.toDouble() / trades.size) * 100.0 else 0.0
        val inSample = trades.filter { !it.isOutOfSample }
        val outOfSample = trades.filter { it.isOutOfSample }
        val oosWins = outOfSample.count { it.outcomeR > 0.0 }
        val oosWinRate = if (outOfSample.isNotEmpty()) (oosWins.toDouble() / outOfSample.size) * 100.0 else 0.0
        val grossWinR = trades.filter { it.outcomeR > 0.0 }.sumOf { it.outcomeR }
        val grossLossR = trades.filter { it.outcomeR < 0.0 }.sumOf { abs(it.outcomeR) }
        val profitFactor = when {
            grossLossR > 0.0 -> grossWinR / grossLossR
            grossWinR > 0.0 -> grossWinR
            else -> 0.0
        }

        var peak = 0.0
        var maxDd = 0.0
        equityCurve.forEach { eq ->
            if (eq > peak) peak = eq
            val dd = peak - eq
            if (dd > maxDd) maxDd = dd
        }

        val totalWindows = if (trades.size >= 8) 4 else if (trades.size >= 2) 2 else 0
        var positiveWindows = 0
        if (totalWindows > 0) {
            val chunkSize = (trades.size / totalWindows).coerceAtLeast(1)
            for (w in 0 until totalWindows) {
                val start = w * chunkSize
                val end = if (w == totalWindows - 1) trades.size else minOf(start + chunkSize, trades.size)
                if (start < end && trades.subList(start, end).sumOf { it.outcomeR } > 0.0) {
                    positiveWindows++
                }
            }
        }

        return SimOutput(
            trades = trades,
            equityCurve = equityCurve,
            inSampleCount = inSample.size,
            outOfSampleCount = outOfSample.size,
            wins = wins,
            losses = losses,
            winRatePercent = winRate,
            outOfSampleWinRate = oosWinRate,
            profitFactor = profitFactor,
            maxDrawdownR = maxDd,
            positiveWindows = positiveWindows,
            totalWindows = totalWindows
        )
    }
}
