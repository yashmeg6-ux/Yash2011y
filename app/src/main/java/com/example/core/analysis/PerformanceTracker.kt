package com.example.core.analysis

import com.example.core.data.BucketStats
import com.example.core.data.PerformanceStats
import com.example.core.data.SignalDirection
import com.example.core.data.SignalStatus
import com.example.core.data.StrategyReliability
import com.example.core.data.StrategyReliabilityTier
import com.example.core.data.TradingSignal

/**
 * Computes transparent, theoretical signal performance metrics.
 * Never deletes or filters out losing signals.
 * Separates MISSED_ENTRY / CANCELLED / EXPIRED from decided wins/losses and accounts for assumed transaction costs.
 */
object PerformanceTracker {

    const val DEFAULT_TRANSACTION_COST_R = 0.08

    fun calculateStats(
        signals: List<TradingSignal>,
        transactionCostR: Double = DEFAULT_TRANSACTION_COST_R
    ): PerformanceStats {
        if (signals.isEmpty()) return PerformanceStats(transactionCostAssumedR = transactionCostR)

        val safeCost = transactionCostR.coerceAtLeast(0.0)
        val actionable = signals.filter { it.directionEnum != SignalDirection.WAIT }
        val activeCount = actionable.count { it.statusEnum.isActionableActive }

        val wins = actionable.filter { it.statusEnum.isWin }
        val losses = actionable.filter { it.statusEnum == SignalStatus.STOP_LOSS_HIT }
        val missed = actionable.filter { it.statusEnum == SignalStatus.MISSED_ENTRY }
        val cancelled = actionable.filter { it.statusEnum == SignalStatus.CANCELLED }
        val breakevens = actionable.filter { it.statusEnum == SignalStatus.EXPIRED }

        val decidedCount = wins.size + losses.size
        val winRate = if (decidedCount > 0) (wins.size.toDouble() / decidedCount) * 100.0 else 0.0

        val chronological = actionable
            .filter { it.statusEnum.isWin || it.statusEnum == SignalStatus.STOP_LOSS_HIT }
            .sortedBy { if (it.createdAtEpochMs > 0L) it.createdAtEpochMs else (it.createdAt?.toDate()?.time ?: 0L) }

        var grossWinR = 0.0
        var grossLossR = 0.0
        var equity = 0.0
        var peak = 0.0
        var maxDrawdown = 0.0

        chronological.forEach { sig ->
            val rawR = realizedRForSignal(sig)
            val netR = rawR - safeCost
            if (netR >= 0.0) grossWinR += netR else grossLossR += -netR
            equity += netR
            if (equity > peak) peak = equity
            val dd = peak - equity
            if (dd > maxDrawdown) maxDrawdown = dd
        }

        val expectancyR = if (decidedCount > 0) equity / decidedCount else 0.0
        val profitFactor = when {
            grossLossR > 0.0 -> grossWinR / grossLossR
            grossWinR > 0.0 -> grossWinR
            else -> 0.0
        }

        val avgRR = actionable
            .map { it.riskReward }
            .filter { it > 0.0 }
            .ifEmpty { listOf(0.0) }
            .average()

        val buyStats = computeBucket("BUY", actionable.filter { it.directionEnum == SignalDirection.BUY }, safeCost)
        val sellStats = computeBucket("SELL", actionable.filter { it.directionEnum == SignalDirection.SELL }, safeCost)

        val byInstrument = actionable
            .groupBy { it.symbol }
            .map { (sym, list) -> computeBucket(sym, list, safeCost) }
            .sortedByDescending { it.total }

        val byTimeframe = actionable
            .groupBy { it.timeframe }
            .map { (tf, list) -> computeBucket(tf, list, safeCost) }
            .sortedByDescending { it.total }

        val byStrategy = actionable
            .groupBy { it.strategyVersion.ifBlank { "LEGACY" } }
            .map { (ver, list) -> computeBucket(ver, list, safeCost) }
            .sortedByDescending { it.total }

        val strategyReliability = actionable
            .groupBy { it.strategyVersion.ifBlank { "LEGACY" } }
            .map { (ver, list) -> computeReliability(ver, list, safeCost) }
            .sortedByDescending { it.decidedTrades }

        return PerformanceStats(
            totalSignals = actionable.size,
            winningSignals = wins.size,
            losingSignals = losses.size,
            breakevenSignals = breakevens.size,
            missedSignals = missed.size,
            cancelledSignals = cancelled.size,
            activeSignals = activeCount,
            winRatePercent = winRate,
            profitFactor = profitFactor,
            maxDrawdownR = maxDrawdown,
            averageRiskReward = avgRR,
            transactionCostAssumedR = safeCost,
            costAdjustedExpectancyR = expectancyR,
            buyStats = buyStats,
            sellStats = sellStats,
            byInstrument = byInstrument,
            byTimeframe = byTimeframe,
            byStrategy = byStrategy,
            strategyReliability = strategyReliability
        )
    }

    fun classifyReliabilityTier(decidedTrades: Int, profitFactor: Double, netExpectancyR: Double): StrategyReliabilityTier = when {
        decidedTrades < 10 -> StrategyReliabilityTier.INSUFFICIENT_DATA
        profitFactor < 1.0 || netExpectancyR <= 0.0 -> StrategyReliabilityTier.LOW
        decidedTrades >= 40 && profitFactor >= 1.3 -> StrategyReliabilityTier.HIGH
        decidedTrades >= 20 && profitFactor >= 1.0 -> StrategyReliabilityTier.MODERATE
        else -> StrategyReliabilityTier.LOW
    }

    private fun computeReliability(strategyName: String, list: List<TradingSignal>, costR: Double): StrategyReliability {
        val wins = list.filter { it.statusEnum.isWin }
        val losses = list.filter { it.statusEnum == SignalStatus.STOP_LOSS_HIT }
        val missed = list.count { it.statusEnum == SignalStatus.MISSED_ENTRY }
        val cancelled = list.count { it.statusEnum == SignalStatus.CANCELLED }
        val decided = (wins + losses).sortedBy {
            if (it.createdAtEpochMs > 0L) it.createdAtEpochMs else (it.createdAt?.toDate()?.time ?: 0L)
        }
        var winR = 0.0
        var lossR = 0.0
        var equity = 0.0
        var peak = 0.0
        var maxDd = 0.0
        decided.forEach { sig ->
            val net = realizedRForSignal(sig) - costR
            if (net >= 0.0) winR += net else lossR += -net
            equity += net
            if (equity > peak) peak = equity
            val dd = peak - equity
            if (dd > maxDd) maxDd = dd
        }
        val wr = if (decided.isNotEmpty()) (wins.size.toDouble() / decided.size) * 100.0 else 0.0
        val pf = when {
            lossR > 0.0 -> winR / lossR
            winR > 0.0 -> winR
            else -> 0.0
        }
        val exp = if (decided.isNotEmpty()) equity / decided.size else 0.0
        return StrategyReliability(
            strategyName = strategyName,
            sampleSize = list.size,
            decidedTrades = decided.size,
            wins = wins.size,
            losses = losses.size,
            missed = missed,
            cancelled = cancelled,
            winRatePercent = wr,
            profitFactor = pf,
            netExpectancyR = exp,
            maxDrawdownR = maxDd,
            tier = classifyReliabilityTier(decided.size, pf, exp)
        )
    }

    private fun computeBucket(key: String, list: List<TradingSignal>, costR: Double): BucketStats {
        val wins = list.filter { it.statusEnum.isWin }
        val losses = list.filter { it.statusEnum == SignalStatus.STOP_LOSS_HIT }
        val decided = wins.size + losses.size
        val wr = if (decided > 0) (wins.size.toDouble() / decided) * 100.0 else 0.0
        val winR = wins.sumOf { (realizedRForSignal(it) - costR).coerceAtLeast(0.0) }
        val lossR = losses.sumOf { kotlin.math.abs(realizedRForSignal(it) - costR) }
        val pf = when {
            lossR > 0.0 -> winR / lossR
            winR > 0.0 -> winR
            else -> 0.0
        }
        return BucketStats(
            key = key,
            total = list.size,
            wins = wins.size,
            losses = losses.size,
            winRatePercent = wr,
            profitFactor = pf
        )
    }

    fun realizedRForSignal(sig: TradingSignal): Double = when (sig.statusEnum) {
        SignalStatus.TP3_HIT -> 4.0
        SignalStatus.TP2_HIT -> 2.5
        SignalStatus.TP1_HIT -> 1.5
        SignalStatus.STOP_LOSS_HIT -> -1.0
        else -> 0.0
    }
}
