package com.example.core.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- Enums ---

enum class SignalDirection {
    BUY, SELL, WAIT;

    companion object {
        fun fromRaw(raw: String?): SignalDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WAIT
    }
}

enum class SignalStatus {
    PROVISIONAL,
    CONFIRMED,
    WAITING_FOR_ENTRY,
    ENTRY_REACHED,
    ACTIVE,
    TP1_HIT,
    TP2_HIT,
    TP3_HIT,
    STOP_LOSS_HIT,
    CANCELLED,
    MISSED_ENTRY,
    EXPIRED,
    WAIT;

    val isTerminal: Boolean
        get() = this == TP3_HIT || this == STOP_LOSS_HIT || this == EXPIRED || this == CANCELLED || this == MISSED_ENTRY

    val isActionableActive: Boolean
        get() = this == PROVISIONAL || this == CONFIRMED || this == WAITING_FOR_ENTRY ||
            this == ENTRY_REACHED || this == ACTIVE || this == TP1_HIT || this == TP2_HIT

    val isWin: Boolean
        get() = this == TP1_HIT || this == TP2_HIT || this == TP3_HIT

    val isUnfilledClosed: Boolean
        get() = this == MISSED_ENTRY || this == CANCELLED || this == EXPIRED

    companion object {
        fun fromRaw(raw: String?): SignalStatus = when (raw?.uppercase()) {
            "ENTRY_HIT" -> ENTRY_REACHED
            "SL_HIT" -> STOP_LOSS_HIT
            "INVALIDATED" -> CANCELLED
            "MISSED" -> MISSED_ENTRY
            else -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WAIT
        }
    }
}

enum class MarketCondition(val code: String) {
    STRONG_BULLISH("STRONG_BULLISH"),
    STRONG_BEARISH("STRONG_BEARISH"),
    SIDEWAYS("SIDEWAYS"),
    CONSOLIDATION("CONSOLIDATION"),
    HIGH_VOLATILITY("HIGH_VOLATILITY"),
    LOW_VOLATILITY("LOW_VOLATILITY"),
    UNSTABLE("UNSTABLE"),
    POSSIBLE_BREAKOUT("POSSIBLE_BREAKOUT"),
    FALSE_BREAKOUT("FALSE_BREAKOUT"),
    POSSIBLE_REVERSAL("POSSIBLE_REVERSAL");

    val isSuitableForEntry: Boolean
        get() = this == STRONG_BULLISH || this == STRONG_BEARISH || this == POSSIBLE_BREAKOUT || this == POSSIBLE_REVERSAL

    companion object {
        fun fromRaw(raw: String?): MarketCondition =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SIDEWAYS
    }
}

enum class MtfConfirmationStatus {
    ALIGNED, PARTIAL, CONFLICTING
}

enum class UserRole {
    USER, SUPER_ADMIN;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: USER
    }
}

enum class Timeframe(val label: String, val granularitySeconds: Int) {
    M1("M1", 60),
    M5("M5", 300),
    M15("M15", 900),
    M30("M30", 1800),
    H1("H1", 3600),
    H4("H4", 14400);

    companion object {
        val CORE_MTF_TIMEFRAMES: List<Timeframe> = listOf(M5, M15, M30, H1, H4)
    }
}

enum class MarketRegime(val labelPt: String, val labelEn: String) {
    TRENDING("Tendência", "Trending"),
    RANGING("Lateral", "Ranging"),
    BREAKOUT("Rompimento", "Breakout"),
    REVERSAL("Reversão", "Reversal"),
    UNSTABLE("Instável", "Unstable")
}

enum class UncertaintyLevel {
    LOW, MODERATE, HIGH
}

enum class SmcEventType(val labelPt: String, val labelEn: String) {
    BOS_BULL("BOS Alta", "Bullish BOS"),
    BOS_BEAR("BOS Baixa", "Bearish BOS"),
    CHOCH_BULL("CHoCH Alta", "Bullish CHoCH"),
    CHOCH_BEAR("CHoCH Baixa", "Bearish CHoCH"),
    LIQUIDITY_SWEEP_BULL("Varredura Liquidez Alta", "Bullish Liq. Sweep"),
    LIQUIDITY_SWEEP_BEAR("Varredura Liquidez Baixa", "Bearish Liq. Sweep")
}

enum class StrategyReliabilityTier(val labelPt: String, val labelEn: String) {
    INSUFFICIENT_DATA("Dados Insuficientes", "Insufficient Data"),
    LOW("Baixa", "Low"),
    MODERATE("Moderada", "Moderate"),
    HIGH("Alta", "High")
}

enum class ConnectionStatus {
    DISCONNECTED, CONNECTING, CONNECTED, SCANNING, RECONNECTING, ERROR
}

data class DerivDiagnostics(
    val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val endpoint: String = "",
    val discoveredMarketsCount: Int = 0,
    val liveTickMarketsCount: Int = 0,
    val lastTickEpochMs: Long? = null,
    val lastErrorMessage: String? = null,
    val lastLatencyMs: Long? = null,
    val lastHeartbeatMs: Long? = null,
    val reconnectAttempt: Int = 0
)

// --- Firestore Persisted Models ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "USER",
    val active: Boolean = true,
    val language: String = "pt",
    val accountBalance: Double = 25.0,
    val riskPercent: Double = 1.0,
    val maxDailyLossPercent: Double = 5.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TradingSignal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val marketName: String = "",
    val provider: String = "Deriv Public WS v1",
    val direction: String = "WAIT",
    val entry: Double = 0.0,
    val originalEntry: Double = 0.0,
    val entryZoneLow: Double = 0.0,
    val entryZoneHigh: Double = 0.0,
    val stopLoss: Double = 0.0,
    val tp1: Double = 0.0,
    val tp2: Double = 0.0,
    val tp3: Double = 0.0,
    val riskReward: Double = 0.0,
    val confidenceScore: Long = 0L,
    val timeframe: String = "M15",
    val confirmationCandleEpoch: Long = 0L,
    val createdAtEpochMs: Long = 0L,
    val strategyVersion: String = "INTEL_3.0",
    val isProvisional: Boolean = false,
    val missedEntryReason: String = "",
    val invalidationReason: String = "",
    val smcSummary: String = "",
    val scenarioSummary: String = "",
    val uncertaintyLevel: String = "",
    val explanationSource: String = "VERIFIED_DATA_ENGINE",
    val explanationPt: String = "",
    val explanationEn: String = "",
    val status: String = "WAIT",
    val setupType: String = "ANALYSIS",
    val expiresAtEpochMs: Long = 0L,
    val dedupKey: String = "",
    val marketCondition: String = "SIDEWAYS",
    val stateHistory: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val directionEnum: SignalDirection get() = SignalDirection.fromRaw(direction)
    val statusEnum: SignalStatus get() = SignalStatus.fromRaw(status)
    val conditionEnum: MarketCondition get() = MarketCondition.fromRaw(marketCondition)
    val immutableEntry: Double get() = if (originalEntry > 0.0) originalEntry else entry
    val effectiveZoneLow: Double get() = if (entryZoneLow > 0.0) entryZoneLow else (immutableEntry * 0.9985).coerceAtLeast(0.0)
    val effectiveZoneHigh: Double get() = if (entryZoneHigh > 0.0) entryZoneHigh else immutableEntry * 1.0015
}

@Keep
@IgnoreExtraProperties
data class DemoTrade(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val marketName: String = "",
    val direction: String = "BUY",
    val entryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val lotSize: Double = 0.01,
    val contractValue: Double = 1.0,
    val status: String = "OPEN",
    val exitPrice: Double = 0.0,
    val realizedPnl: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val directionEnum: SignalDirection get() = SignalDirection.fromRaw(direction)
    val isOpen: Boolean get() = status.equals("OPEN", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class ScreenshotAnalysis(
    @DocumentId val id: String = "",
    val userId: String = "",
    val detectedSymbol: String = "UNKNOWN",
    val timeframe: String = "",
    val direction: String = "WAIT",
    val confidenceScore: Long = 0L,
    val trendBias: String = "",
    val priceStructure: String = "",
    val supportLevels: String = "",
    val resistanceLevels: String = "",
    val visibleIndicators: String = "",
    val entryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val tp1: Double = 0.0,
    val tp2: Double = 0.0,
    val tp3: Double = 0.0,
    val explanationPt: String = "",
    val explanationEn: String = "",
    val sufficientData: Boolean = false,
    val liveComparison: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val directionEnum: SignalDirection get() = SignalDirection.fromRaw(direction)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "",
    val symbol: String = "",
    val titlePt: String = "",
    val titleEn: String = "",
    val bodyPt: String = "",
    val bodyEn: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MarketInstrument(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val displayName: String = "",
    val provider: String = "Deriv WebSocket",
    val enabled: Boolean = true,
    val minStake: Double = 0.35,
    val pipSize: Double = 0.01,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "global",
    val scannerIntervalSeconds: Long = 30L,
    val minConfidenceThreshold: Long = 68L,
    val autoScanEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val target: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- Live Market & Analysis Runtime Models ---

data class Candle(
    val epochSeconds: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double
) {
    val isValid: Boolean
        get() = epochSeconds > 0 &&
            open.isFinite() && high.isFinite() && low.isFinite() && close.isFinite() &&
            open > 0 && high > 0 && low > 0 && close > 0 &&
            high >= low
}

data class DiscoveredMarket(
    val symbol: String,
    val displayName: String,
    val marketType: String,
    val submarket: String,
    val provider: String,
    val available: Boolean,
    val marketOpen: Boolean,
    val enabled: Boolean,
    val pipSize: Double,
    val minStake: Double,
    val minLot: Double,
    val contractValuePerPoint: Double,
    val lastPrice: Double? = null,
    val previousPrice: Double? = null,
    val lastTickEpochMs: Long? = null,
    val receivingLiveTicks: Boolean = false,
    val unavailableReason: String? = null
) {
    val priceChangePercent: Double?
        get() = if (lastPrice != null && previousPrice != null && previousPrice > 0) {
            ((lastPrice - previousPrice) / previousPrice) * 100.0
        } else null

    fun isDataFresh(nowMs: Long = System.currentTimeMillis(), maxAgeMs: Long = 120_000L): Boolean {
        if (!receivingLiveTicks) return false
        val tick = lastTickEpochMs ?: return false
        return (nowMs - tick) <= maxAgeMs && lastPrice != null && lastPrice > 0.0
    }
}

data class MtfAnalysis(
    val biases: Map<Timeframe, SignalDirection> = emptyMap(),
    val shortTermTrend: SignalDirection = SignalDirection.WAIT,  // M1 / M5
    val mediumTermTrend: SignalDirection = SignalDirection.WAIT, // M15 / M30
    val longTermTrend: SignalDirection = SignalDirection.WAIT,   // H1 / H4
    val status: MtfConfirmationStatus = MtfConfirmationStatus.CONFLICTING,
    val conflictsPt: List<String> = emptyList(),
    val conflictsEn: List<String> = emptyList(),
    val agreementCount: Int = 0,
    val availableTimeframesCount: Int = 0,
    val missingTimeframes: List<Timeframe> = emptyList()
)

data class IndicatorSnapshot(
    val ema9: Double? = null,
    val ema20: Double? = null,
    val ema50: Double? = null,
    val ema200: Double? = null,
    val rsi14: Double? = null,
    val macdLine: Double? = null,
    val macdSignal: Double? = null,
    val macdHistogram: Double? = null,
    val bbUpper: Double? = null,
    val bbMiddle: Double? = null,
    val bbLower: Double? = null,
    val atr14: Double? = null,
    val atrPercent: Double? = null,
    val bbBandwidth: Double? = null,
    val supportLevels: List<Double> = emptyList(),
    val resistanceLevels: List<Double> = emptyList(),
    val trendBias: SignalDirection = SignalDirection.WAIT,
    val marketStructure: String = "RANGING",
    val candlestickPattern: String = "NONE",
    val setupType: String = "NONE",
    val marketCondition: MarketCondition = MarketCondition.SIDEWAYS,
    val isFalseBreakout: Boolean = false,
    val isConsolidating: Boolean = false
)

/**
 * Transparent evidence-based Setup Quality Score (0–100).
 * NOT a win probability unless independently calibrated on sufficient out-of-sample data.
 */
data class SignalScoreBreakdown(
    val trendScore: Int = 0,        // max 20
    val momentumScore: Int = 0,     // max 15
    val structureScore: Int = 0,    // max 15
    val patternScore: Int = 0,      // max 0 (merged into structure/entry quality when unused; kept for backwards display)
    val volatilityScore: Int = 0,   // max 10
    val entryQualityScore: Int = 0, // max 15
    val riskRewardScore: Int = 0,   // max 10
    val mtfScore: Int = 0           // max 15
) {
    val total: Int
        get() = (trendScore + momentumScore + structureScore + volatilityScore + entryQualityScore + riskRewardScore + mtfScore).coerceIn(0, 100)
}

data class SwingPoint(
    val index: Int,
    val epochSeconds: Long,
    val price: Double,
    val isHigh: Boolean
)

data class SmcStructureEvent(
    val type: SmcEventType,
    val epochSeconds: Long,
    val level: Double,
    val triggerPrice: Double
)

data class OrderBlockZone(
    val epochSeconds: Long,
    val isBullish: Boolean,
    val low: Double,
    val high: Double,
    val mitigated: Boolean
)

data class FairValueGapZone(
    val epochSeconds: Long,
    val isBullish: Boolean,
    val low: Double,
    val high: Double,
    val mitigated: Boolean
)

data class SmartMoneySnapshot(
    val structuralBias: SignalDirection = SignalDirection.WAIT,
    val swingHighs: List<SwingPoint> = emptyList(),
    val swingLows: List<SwingPoint> = emptyList(),
    val events: List<SmcStructureEvent> = emptyList(),
    val orderBlocks: List<OrderBlockZone> = emptyList(),
    val fairValueGaps: List<FairValueGapZone> = emptyList(),
    val latestEventLabel: String = "NONE",
    val nearBullishOrderBlock: Boolean = false,
    val nearBearishOrderBlock: Boolean = false,
    val hasRecentBullishSweep: Boolean = false,
    val hasRecentBearishSweep: Boolean = false,
    val summaryPt: String = "",
    val summaryEn: String = ""
)

data class PredictiveScenarioSnapshot(
    val primaryScenario: String = "HIGH_UNCERTAINTY",
    val regime: MarketRegime = MarketRegime.RANGING,
    val uncertaintyLevel: UncertaintyLevel = UncertaintyLevel.HIGH,
    val bullishWeight: Int = 33,
    val bearishWeight: Int = 33,
    val neutralWeight: Int = 34,
    val regressionSlopePct: Double = 0.0,
    val regressionRSquared: Double = 0.0,
    val returnZScore: Double = 0.0,
    val volatilityPercentile: Double = 50.0,
    val expectedRangeLow: Double = 0.0,
    val expectedRangeHigh: Double = 0.0,
    val invalidationLevel: Double = 0.0,
    val horizonBars: Int = 8,
    val conflictsPt: List<String> = emptyList(),
    val conflictsEn: List<String> = emptyList(),
    val summaryPt: String = "",
    val summaryEn: String = ""
)

data class AdaptiveRiskPlan(
    val baseRiskPercent: Double = 1.0,
    val effectiveRiskPercent: Double = 1.0,
    val riskScaleFactor: Double = 1.0,
    val riskAmountUsd: Double = 0.0,
    val dailyLossCapUsd: Double = 0.0,
    val stopDistancePoints: Double = 0.0,
    val atrStopMultiplier: Double = 1.6,
    val usedLiveAtr: Boolean = false,
    val suggestedLot: Double = 0.0,
    val roundedLot: Double = 0.0,
    val minLot: Double = 0.01,
    val minStakeUsd: Double = 0.35,
    val contractValuePerPoint: Double = 1.0,
    val belowMinLot: Boolean = false,
    val belowMinStake: Boolean = false,
    val combinedActiveExposureUsd: Double = 0.0,
    val exceedsDailyCap: Boolean = false,
    val tp1Usd: Double = 0.0,
    val tp2Usd: Double = 0.0,
    val tp3Usd: Double = 0.0,
    val warningsPt: List<String> = emptyList(),
    val warningsEn: List<String> = emptyList()
)

data class StrategyReliability(
    val strategyName: String,
    val sampleSize: Int,
    val decidedTrades: Int,
    val wins: Int,
    val losses: Int,
    val missed: Int,
    val cancelled: Int,
    val winRatePercent: Double,
    val profitFactor: Double,
    val netExpectancyR: Double,
    val maxDrawdownR: Double,
    val tier: StrategyReliabilityTier
)

data class LiveScanResult(
    val symbol: String,
    val marketName: String,
    val provider: String,
    val timeframe: Timeframe,
    val direction: SignalDirection,
    val currentPrice: Double,
    val entry: Double,
    val entryZoneLow: Double = entry,
    val entryZoneHigh: Double = entry,
    val stopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val tp3: Double,
    val riskReward: Double,
    val score: SignalScoreBreakdown,
    val indicators: IndicatorSnapshot,
    val mtf: MtfAnalysis,
    val marketCondition: MarketCondition,
    val dataIsStale: Boolean,
    val dataQualityScore: Int,
    val isProvisional: Boolean = false,
    val confirmationCandleEpoch: Long = 0L,
    val strategyVersion: String = "INTEL_3.0",
    val explanationSource: String = "VERIFIED_DATA_ENGINE",
    val explanationPt: String,
    val explanationEn: String,
    val timestampMs: Long,
    val dedupKey: String,
    val smcSnapshot: SmartMoneySnapshot = SmartMoneySnapshot(),
    val scenario: PredictiveScenarioSnapshot = PredictiveScenarioSnapshot(),
    val adaptiveStopDistance: Double = 0.0,
    val marketRegime: MarketRegime = scenario.regime,
    val uncertaintyLevel: UncertaintyLevel = scenario.uncertaintyLevel
) {
    val m5Bias: SignalDirection get() = mtf.biases[Timeframe.M5] ?: SignalDirection.WAIT
    val m15Bias: SignalDirection get() = mtf.biases[Timeframe.M15] ?: SignalDirection.WAIT
    val h1Bias: SignalDirection get() = mtf.biases[Timeframe.H1] ?: SignalDirection.WAIT
}

data class BestTradeCandidate(
    val scan: LiveScanResult,
    val rankScore: Double,
    val historicalWinRate: Double?,
    val reasonsPt: String,
    val reasonsEn: String
)

data class BucketStats(
    val key: String,
    val total: Int,
    val wins: Int,
    val losses: Int,
    val winRatePercent: Double,
    val profitFactor: Double
)

data class PerformanceStats(
    val totalSignals: Int = 0,
    val winningSignals: Int = 0,
    val losingSignals: Int = 0,
    val breakevenSignals: Int = 0,
    val missedSignals: Int = 0,
    val cancelledSignals: Int = 0,
    val activeSignals: Int = 0,
    val winRatePercent: Double = 0.0,
    val profitFactor: Double = 0.0,
    val maxDrawdownR: Double = 0.0,
    val averageRiskReward: Double = 0.0,
    val transactionCostAssumedR: Double = 0.08,
    val costAdjustedExpectancyR: Double = 0.0,
    val buyStats: BucketStats = BucketStats("BUY", 0, 0, 0, 0.0, 0.0),
    val sellStats: BucketStats = BucketStats("SELL", 0, 0, 0, 0.0, 0.0),
    val byInstrument: List<BucketStats> = emptyList(),
    val byTimeframe: List<BucketStats> = emptyList(),
    val byStrategy: List<BucketStats> = emptyList(),
    val strategyReliability: List<StrategyReliability> = emptyList()
)

data class BacktestTrade(
    val entryEpoch: Long,
    val exitEpoch: Long,
    val direction: SignalDirection,
    val entryPrice: Double,
    val exitPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val outcomeR: Double,
    val isOutOfSample: Boolean
)

data class StrategyComparisonRow(
    val strategyName: String,
    val trades: Int,
    val winRatePercent: Double,
    val profitFactor: Double,
    val maxDrawdownR: Double,
    val netReturnR: Double,
    val reliabilityTier: StrategyReliabilityTier = StrategyReliabilityTier.INSUFFICIENT_DATA
)

data class BacktestResult(
    val symbol: String,
    val timeframe: Timeframe,
    val candlesAnalyzed: Int,
    val totalTrades: Int,
    val inSampleTrades: Int,
    val outOfSampleTrades: Int,
    val wins: Int,
    val losses: Int,
    val winRatePercent: Double,
    val outOfSampleWinRate: Double,
    val profitFactor: Double,
    val maxDrawdownR: Double,
    val averageRR: Double,
    val spreadAssumed: Double,
    val slippageAssumed: Double,
    val walkForwardPositiveWindows: Int,
    val walkForwardTotalWindows: Int,
    val equityCurve: List<Double>,
    val trades: List<BacktestTrade>,
    val insufficientEvidence: Boolean,
    val strategyComparison: List<StrategyComparisonRow> = emptyList(),
    val assumptions: List<String> = emptyList(),
    val limitations: List<String> = emptyList()
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
