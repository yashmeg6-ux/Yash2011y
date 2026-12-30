package com.example.core.analysis

import com.example.core.data.AdaptiveRiskPlan
import com.example.core.data.DiscoveredMarket
import com.example.core.data.MarketRegime
import com.example.core.data.UncertaintyLevel
import java.util.Locale
import kotlin.math.floor

/**
 * Adaptive Risk Management Engine driven by ATR, market regime, uncertainty level,
 * and Deriv/broker instrument contract specifications.
 */
object AdaptiveRiskEngine {

    fun atrStopMultiplierForRegime(regime: MarketRegime): Double = when (regime) {
        MarketRegime.TRENDING -> 1.6
        MarketRegime.RANGING -> 1.5
        MarketRegime.BREAKOUT -> 1.8
        MarketRegime.REVERSAL -> 2.0
        MarketRegime.UNSTABLE -> 2.5
    }

    fun riskScaleFactor(regime: MarketRegime, uncertainty: UncertaintyLevel): Double {
        if (regime == MarketRegime.UNSTABLE || uncertainty == UncertaintyLevel.HIGH) return 0.5
        if (regime == MarketRegime.REVERSAL || uncertainty == UncertaintyLevel.MODERATE) return 0.75
        return 1.0
    }

    fun calculate(
        accountBalanceUsd: Double,
        baseRiskPercent: Double,
        maxDailyLossPercent: Double,
        market: DiscoveredMarket?,
        atr: Double?,
        manualStopDistancePoints: Double? = null,
        regime: MarketRegime = MarketRegime.TRENDING,
        uncertainty: UncertaintyLevel = UncertaintyLevel.LOW,
        activeSignalsCount: Int = 0
    ): AdaptiveRiskPlan {
        val safeBalance = accountBalanceUsd.coerceAtLeast(1.0)
        val safeBaseRiskPct = baseRiskPercent.coerceIn(0.1, 10.0)
        val safeDailyPct = maxDailyLossPercent.coerceIn(0.5, 30.0)

        val scale = riskScaleFactor(regime, uncertainty)
        val effectiveRiskPct = (safeBaseRiskPct * scale).coerceAtLeast(0.1)
        val riskAmount = safeBalance * (effectiveRiskPct / 100.0)
        val dailyLossCap = safeBalance * (safeDailyPct / 100.0)

        val atrMult = atrStopMultiplierForRegime(regime)
        val contractValue = market?.contractValuePerPoint?.takeIf { it > 0.0 } ?: 1.0
        val minLot = market?.minLot?.takeIf { it > 0.0 } ?: 0.01
        val minStake = market?.minStake?.takeIf { it > 0.0 } ?: 0.35
        val pipSize = market?.pipSize?.takeIf { it > 0.0 } ?: 0.01

        val atrStopDist = atr?.takeIf { it > 0.0 }?.let { it * atrMult }
        val rawStopDist = manualStopDistancePoints?.takeIf { it > 0.0 }
            ?: atrStopDist
            ?: (pipSize * 50.0).coerceAtLeast(0.01)
        val usedAtr = manualStopDistancePoints == null && atrStopDist != null

        val rawLot = riskAmount / (rawStopDist * contractValue).coerceAtLeast(1e-9)
        // Conservative floor rounding to minLot step so risk never quietly exceeds intended budget
        val lotSteps = floor((rawLot / minLot) + 1e-9)
        val roundedLot = (lotSteps * minLot).coerceAtLeast(0.0)

        val belowMinLot = rawLot < minLot
        val belowMinStake = riskAmount < minStake

        val combinedExposure = riskAmount * activeSignalsCount.coerceAtLeast(0)
        val exceedsDailyCap = combinedExposure > dailyLossCap

        val warningsPt = mutableListOf<String>()
        val warningsEn = mutableListOf<String>()

        if (scale < 1.0) {
            warningsPt.add("Risco reduzido automaticamente para ${String.format(Locale.US, "%.2f%%", effectiveRiskPct)} (regime ${regime.labelPt} / incerteza ${uncertainty.name}).")
            warningsEn.add("Risk auto-scaled to ${String.format(Locale.US, "%.2f%%", effectiveRiskPct)} (${regime.labelEn} regime / ${uncertainty.name} uncertainty).")
        }
        if (exceedsDailyCap) {
            warningsPt.add("RISCO EXCESSIVO: exposição combinada (${fmtUsd(combinedExposure)}) excede limite diário (${fmtUsd(dailyLossCap)}).")
            warningsEn.add("EXCESSIVE RISK: combined exposure (${fmtUsd(combinedExposure)}) exceeds daily cap (${fmtUsd(dailyLossCap)}).")
        }
        if (belowMinLot || belowMinStake) {
            warningsPt.add("Risco calculado (${fmtUsd(riskAmount)}) abaixo do lote/stake mínimo (${minLot} / ${fmtUsd(minStake)}).")
            warningsEn.add("Calculated risk (${fmtUsd(riskAmount)}) is below minimum lot/stake (${minLot} / ${fmtUsd(minStake)}).")
        }

        return AdaptiveRiskPlan(
            baseRiskPercent = safeBaseRiskPct,
            effectiveRiskPercent = effectiveRiskPct,
            riskScaleFactor = scale,
            riskAmountUsd = riskAmount,
            dailyLossCapUsd = dailyLossCap,
            stopDistancePoints = rawStopDist,
            atrStopMultiplier = atrMult,
            usedLiveAtr = usedAtr,
            suggestedLot = rawLot,
            roundedLot = roundedLot,
            minLot = minLot,
            minStakeUsd = minStake,
            contractValuePerPoint = contractValue,
            belowMinLot = belowMinLot,
            belowMinStake = belowMinStake,
            combinedActiveExposureUsd = combinedExposure,
            exceedsDailyCap = exceedsDailyCap,
            tp1Usd = riskAmount * 1.5,
            tp2Usd = riskAmount * 2.5,
            tp3Usd = riskAmount * 4.0,
            warningsPt = warningsPt,
            warningsEn = warningsEn
        )
    }

    private fun fmtUsd(v: Double): String = String.format(Locale.US, "$%.2f", v)
}
