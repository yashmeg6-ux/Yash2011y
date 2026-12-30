package com.example.core.analysis

import com.example.core.data.Candle
import com.example.core.data.IndicatorSnapshot
import com.example.core.data.MarketCondition
import com.example.core.data.MarketRegime
import com.example.core.data.MtfAnalysis
import com.example.core.data.MtfConfirmationStatus
import com.example.core.data.PredictiveScenarioSnapshot
import com.example.core.data.SignalDirection
import com.example.core.data.SmartMoneySnapshot
import com.example.core.data.UncertaintyLevel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Predictive Market Scenario Engine combining statistical metrics and technical/SMC evidence.
 *
 * IMPORTANT TRANSPARENCY RULE:
 * Outputs relative evidence weights summing to 100 (bullish + bearish + neutral) alongside
 * explicit uncertainty levels and conflicting evidence. These are NOT win probabilities.
 */
object PredictiveScenarioEngine {

    private const val REG_WINDOW = 30
    private const val VOL_RANK_WINDOW = 60

    fun classifyRegime(
        condition: MarketCondition,
        rSquared: Double,
        volatilityPercentile: Double
    ): MarketRegime = when (condition) {
        MarketCondition.UNSTABLE, MarketCondition.HIGH_VOLATILITY -> MarketRegime.UNSTABLE
        MarketCondition.POSSIBLE_BREAKOUT -> MarketRegime.BREAKOUT
        MarketCondition.POSSIBLE_REVERSAL, MarketCondition.FALSE_BREAKOUT -> MarketRegime.REVERSAL
        MarketCondition.SIDEWAYS, MarketCondition.CONSOLIDATION, MarketCondition.LOW_VOLATILITY -> MarketRegime.RANGING
        MarketCondition.STRONG_BULLISH, MarketCondition.STRONG_BEARISH -> {
            if (volatilityPercentile >= 95.0 && rSquared < 0.25) MarketRegime.UNSTABLE
            else if (rSquared < 0.20) MarketRegime.RANGING
            else MarketRegime.TRENDING
        }
    }

    fun analyze(
        closedCandles: List<Candle>,
        indicators: IndicatorSnapshot,
        smc: SmartMoneySnapshot,
        mtf: MtfAnalysis,
        horizonBars: Int = 8
    ): PredictiveScenarioSnapshot {
        val valid = closedCandles.filter { it.isValid }
        if (valid.size < 25) {
            return PredictiveScenarioSnapshot(
                primaryScenario = "HIGH_UNCERTAINTY",
                regime = MarketRegime.UNSTABLE,
                uncertaintyLevel = UncertaintyLevel.HIGH,
                conflictsPt = listOf("Histórico insuficiente de candles fechados (< 25)."),
                conflictsEn = listOf("Insufficient closed-candle history (< 25)."),
                summaryPt = "Cenário indisponível: dados históricos insuficientes.",
                summaryEn = "Scenario unavailable: insufficient historical data."
            )
        }

        val closes = valid.map { it.close }
        val lastPrice = closes.last()
        val atr = (indicators.atr14 ?: TechnicalIndicators.calculateAtr(valid, 14) ?: (lastPrice * 0.002))
            .coerceAtLeast(lastPrice * 0.0001)

        // 1. Linear regression slope (normalized per bar as % of mean) and R² goodness of fit
        val regCloses = closes.takeLast(REG_WINDOW.coerceAtMost(closes.size))
        val (slopePctPerBar, rSquared) = linearRegressionSlopeAndR2(regCloses)

        // 2. Last closed bar return Z-score relative to recent bar returns
        val returns = regCloses.zipWithNext { a, b -> (b - a) / a.coerceAtLeast(1e-9) }
        val returnZScore = if (returns.size >= 5) {
            val mean = returns.average()
            val variance = returns.map { (it - mean) * (it - mean) }.average()
            val std = sqrt(variance).coerceAtLeast(1e-9)
            (returns.last() - mean) / std
        } else 0.0

        // 3. Volatility percentile (rolling true-range % rank over lookback window)
        val trPercents = valid.takeLast(VOL_RANK_WINDOW + 1).zipWithNext { prev, cur ->
            val tr = maxOf(cur.high - cur.low, abs(cur.high - prev.close), abs(cur.low - prev.close))
            (tr / cur.close.coerceAtLeast(1e-9)) * 100.0
        }
        val currentAtrPct = (atr / lastPrice) * 100.0
        val volPercentile = if (trPercents.isNotEmpty()) {
            (trPercents.count { it <= currentAtrPct }.toDouble() / trPercents.size) * 100.0
        } else 50.0

        // 4. Expected 1-sigma price band over horizonBars (Brownian scaling: ATR * sqrt(N))
        val expectedMove = atr * sqrt(horizonBars.toDouble().coerceAtLeast(1.0))
        val rangeLow = (lastPrice - expectedMove).coerceAtLeast(0.0)
        val rangeHigh = lastPrice + expectedMove

        // 5. Evidence tally (Bull vs Bear vs Neutral — normalized to 100%, NOT win probabilities)
        var bullEvidence = 10.0
        var bearEvidence = 10.0
        var neutralEvidence = 12.0

        // Trend & Regression
        if (indicators.trendBias == SignalDirection.BUY) bullEvidence += 16.0
        else if (indicators.trendBias == SignalDirection.SELL) bearEvidence += 16.0
        else neutralEvidence += 14.0

        if (rSquared >= 0.45) {
            if (slopePctPerBar > 0.0) bullEvidence += 14.0 * rSquared
            else if (slopePctPerBar < 0.0) bearEvidence += 14.0 * rSquared
        } else {
            neutralEvidence += 12.0
        }

        // Momentum
        val rsi = indicators.rsi14
        val macdHist = indicators.macdHistogram
        if (rsi != null) {
            when {
                rsi in 52.0..70.0 -> bullEvidence += 10.0
                rsi in 30.0..48.0 -> bearEvidence += 10.0
                rsi > 74.0 -> { bearEvidence += 5.0; neutralEvidence += 6.0 }
                rsi < 26.0 -> { bullEvidence += 5.0; neutralEvidence += 6.0 }
                else -> neutralEvidence += 6.0
            }
        }
        if (macdHist != null) {
            if (macdHist > 0.0) bullEvidence += 8.0
            else if (macdHist < 0.0) bearEvidence += 8.0
            else neutralEvidence += 4.0
        }

        // Smart Money Concepts
        when (smc.structuralBias) {
            SignalDirection.BUY -> bullEvidence += 14.0
            SignalDirection.SELL -> bearEvidence += 14.0
            SignalDirection.WAIT -> neutralEvidence += 8.0
        }
        if (smc.hasRecentBullishSweep) bullEvidence += 6.0
        if (smc.hasRecentBearishSweep) bearEvidence += 6.0
        if (smc.nearBullishOrderBlock) bullEvidence += 5.0
        if (smc.nearBearishOrderBlock) bearEvidence += 5.0

        // Multi-timeframe confirmation (strictly real loaded TFs)
        val mtfBuy = mtf.biases.values.count { it == SignalDirection.BUY }
        val mtfSell = mtf.biases.values.count { it == SignalDirection.SELL }
        if (mtf.availableTimeframesCount > 0) {
            bullEvidence += (mtfBuy.toDouble() / mtf.availableTimeframesCount) * 18.0
            bearEvidence += (mtfSell.toDouble() / mtf.availableTimeframesCount) * 18.0
            if (mtf.status == MtfConfirmationStatus.CONFLICTING) neutralEvidence += 16.0
        } else {
            neutralEvidence += 20.0
        }

        // Regime & False breakout penalties
        val regime = classifyRegime(indicators.marketCondition, rSquared, volPercentile)
        if (regime == MarketRegime.UNSTABLE || regime == MarketRegime.RANGING) neutralEvidence += 16.0
        if (indicators.isFalseBreakout) neutralEvidence += 14.0

        val total = (bullEvidence + bearEvidence + neutralEvidence).coerceAtLeast(1.0)
        val bullW = ((bullEvidence / total) * 100.0).toInt().coerceIn(0, 100)
        val bearW = ((bearEvidence / total) * 100.0).toInt().coerceIn(0, 100 - bullW)
        val neutW = (100 - bullW - bearW).coerceIn(0, 100)

        // 6. Conflicting Evidence & Uncertainty Assessment
        val conflictsPt = mutableListOf<String>()
        val conflictsEn = mutableListOf<String>()

        if (mtf.missingTimeframes.isNotEmpty()) {
            val missing = mtf.missingTimeframes.joinToString { it.label }
            conflictsPt.add("Timeframes ausentes na confirmação: $missing.")
            conflictsEn.add("Missing timeframes in confirmation: $missing.")
        }
        if (mtf.status == MtfConfirmationStatus.CONFLICTING) {
            conflictsPt.add("Timeframes principais em conflito direcional.")
            conflictsEn.add("Core timeframes are directionally conflicting.")
        }
        if (indicators.trendBias != SignalDirection.WAIT &&
            smc.structuralBias != SignalDirection.WAIT &&
            indicators.trendBias != smc.structuralBias
        ) {
            conflictsPt.add("Tendência EMA (${indicators.trendBias.name}) diverge da estrutura SMC (${smc.structuralBias.name}).")
            conflictsEn.add("EMA trend (${indicators.trendBias.name}) diverges from SMC structure (${smc.structuralBias.name}).")
        }
        if (abs(returnZScore) >= 2.2) {
            val zFmt = String.format(Locale.US, "%.2f", returnZScore)
            conflictsPt.add("Movimento esticado (Z-score=$zFmt): risco de retração.")
            conflictsEn.add("Stretched bar move (Z-score=$zFmt): pullback risk.")
        }
        if (indicators.isFalseBreakout) {
            conflictsPt.add("Sinal de falso rompimento detectado no candle recente.")
            conflictsEn.add("False breakout signature detected on recent candle.")
        }
        if (regime == MarketRegime.UNSTABLE) {
            conflictsPt.add("Regime instável / volatilidade extrema (${String.format(Locale.US, "%.0f", volPercentile)}º percentil).")
            conflictsEn.add("Unstable regime / elevated volatility (${String.format(Locale.US, "%.0f", volPercentile)}th percentile).")
        }
        if (rSquared < 0.25 && indicators.trendBias != SignalDirection.WAIT) {
            conflictsPt.add("Baixa linearidade da tendência (R²=${String.format(Locale.US, "%.2f", rSquared)}).")
            conflictsEn.add("Low trend linearity (R²=${String.format(Locale.US, "%.2f", rSquared)}).")
        }

        val uncertainty = when {
            mtf.status == MtfConfirmationStatus.CONFLICTING ||
                regime == MarketRegime.UNSTABLE ||
                conflictsEn.size >= 3 ||
                neutW >= 42 -> UncertaintyLevel.HIGH
            conflictsEn.isNotEmpty() || neutW >= 28 || mtf.missingTimeframes.isNotEmpty() -> UncertaintyLevel.MODERATE
            else -> UncertaintyLevel.LOW
        }

        val primaryScenario = when {
            uncertainty == UncertaintyLevel.HIGH && regime == MarketRegime.UNSTABLE -> "HIGH_UNCERTAINTY"
            regime == MarketRegime.REVERSAL -> "REVERSAL_RISK"
            regime == MarketRegime.BREAKOUT -> "BREAKOUT_EXPANSION"
            regime == MarketRegime.RANGING -> "RANGE_ROTATION"
            bullW >= bearW + 12 && bullW >= neutW -> "BULLISH_CONTINUATION"
            bearW >= bullW + 12 && bearW >= neutW -> "BEARISH_CONTINUATION"
            else -> "HIGH_UNCERTAINTY"
        }

        val invalidationLevel = when {
            bullW >= bearW -> smc.swingLows.lastOrNull()?.price ?: (lastPrice - atr * 1.6).coerceAtLeast(0.0)
            else -> smc.swingHighs.lastOrNull()?.price ?: (lastPrice + atr * 1.6)
        }

        val summaryPt = "Peso de evidências (não é prob.): Alta $bullW% | Baixa $bearW% | Neutro $neutW%. " +
            "Regime: ${regime.labelPt}. Incerteza: ${uncertainty.name}. " +
            "Faixa 1σ (${horizonBars}b): ${fmt(rangeLow)}–${fmt(rangeHigh)}."
        val summaryEn = "Evidence weight (not win prob.): Bull $bullW% | Bear $bearW% | Neutral $neutW%. " +
            "Regime: ${regime.labelEn}. Uncertainty: ${uncertainty.name}. " +
            "1σ range (${horizonBars}b): ${fmt(rangeLow)}–${fmt(rangeHigh)}."

        return PredictiveScenarioSnapshot(
            primaryScenario = primaryScenario,
            regime = regime,
            uncertaintyLevel = uncertainty,
            bullishWeight = bullW,
            bearishWeight = bearW,
            neutralWeight = neutW,
            regressionSlopePct = slopePctPerBar,
            regressionRSquared = rSquared,
            returnZScore = returnZScore,
            volatilityPercentile = volPercentile,
            expectedRangeLow = rangeLow,
            expectedRangeHigh = rangeHigh,
            invalidationLevel = invalidationLevel,
            horizonBars = horizonBars,
            conflictsPt = conflictsPt,
            conflictsEn = conflictsEn,
            summaryPt = summaryPt,
            summaryEn = summaryEn
        )
    }

    private fun linearRegressionSlopeAndR2(values: List<Double>): Pair<Double, Double> {
        val n = values.size
        if (n < 5) return 0.0 to 0.0
        val meanX = (n - 1) / 2.0
        val meanY = values.average().coerceAtLeast(1e-9)
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = i - meanX
            val dy = values[i] - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 1e-12 || syy <= 1e-12) return 0.0 to 0.0
        val slope = sxy / sxx
        val r2 = ((sxy * sxy) / (sxx * syy)).coerceIn(0.0, 1.0)
        val slopePct = (slope / meanY) * 100.0
        return slopePct to r2
    }

    private fun fmt(v: Double): String = if (v > 0.0) String.format(Locale.US, "%.4f", v) else "—"
}
