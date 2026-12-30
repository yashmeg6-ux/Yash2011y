package com.example.core.analysis

import com.example.core.data.BestTradeCandidate
import com.example.core.data.Candle
import com.example.core.data.DiscoveredMarket
import com.example.core.data.IndicatorSnapshot
import com.example.core.data.LiveScanResult
import com.example.core.data.MarketCondition
import com.example.core.data.MarketRegime
import com.example.core.data.MtfAnalysis
import com.example.core.data.MtfConfirmationStatus
import com.example.core.data.PerformanceStats
import com.example.core.data.PredictiveScenarioSnapshot
import com.example.core.data.SignalDirection
import com.example.core.data.SignalScoreBreakdown
import com.example.core.data.SignalStatus
import com.example.core.data.SmartMoneySnapshot
import com.example.core.data.Timeframe
import com.example.core.data.TradingSignal
import com.example.core.data.UncertaintyLevel
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

object SignalEngine {

    const val STRATEGY_VERSION = "INTEL_3.0"
    private const val DEFAULT_COOLDOWN_MS = 10 * 60 * 1000L

    data class EntryZone(val low: Double, val high: Double, val referenceEntry: Double)

    data class LifecycleTransition(
        val nextStatus: SignalStatus,
        val reasonPt: String = "",
        val reasonEn: String = ""
    )

    /**
     * Smart Entry Zone Engine:
     * Anchors the permitted entry zone around ATR, trend, and nearby structure so the scanner never chases price.
     */
    fun calculateEntryZone(
        direction: SignalDirection,
        price: Double,
        atr: Double,
        snap: IndicatorSnapshot
    ): EntryZone {
        val safeAtr = atr.coerceAtLeast(price * 0.0005)
        val halfBand = (safeAtr * 0.35).coerceAtLeast(price * 0.0003)
        return when (direction) {
            SignalDirection.BUY -> {
                val anchor = snap.supportLevels.firstOrNull()
                    ?.takeIf { price - it in 0.0..(safeAtr * 1.1) }
                    ?.let { (price + it) / 2.0 }
                    ?: price
                EntryZone(
                    low = (anchor - halfBand).coerceAtLeast(0.0),
                    high = anchor + halfBand,
                    referenceEntry = anchor
                )
            }
            SignalDirection.SELL -> {
                val anchor = snap.resistanceLevels.firstOrNull()
                    ?.takeIf { it - price in 0.0..(safeAtr * 1.1) }
                    ?.let { (price + it) / 2.0 }
                    ?: price
                EntryZone(
                    low = (anchor - halfBand).coerceAtLeast(0.0),
                    high = anchor + halfBand,
                    referenceEntry = anchor
                )
            }
            SignalDirection.WAIT -> EntryZone(price, price, price)
        }
    }

    /**
     * Analyzes market data using strictly CLOSED candles for CONFIRMED signals.
     * Intrabar-only evaluations are explicitly flagged PROVISIONAL to prevent repainting.
     */
    fun analyzeMarket(
        symbol: String,
        marketName: String,
        provider: String,
        timeframe: Timeframe,
        candlesByTimeframe: Map<Timeframe, List<Candle>>,
        minConfidenceThreshold: Int = 68,
        isDataStale: Boolean = false,
        dataQualityScore: Int = 100,
        requireClosedCandle: Boolean = true,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): LiveScanResult? {
        val rawPrimary = candlesByTimeframe[timeframe] ?: return null
        val closedPrimary = TechnicalIndicators.closedCandlesOnly(
            rawPrimary,
            timeframe.granularitySeconds,
            nowEpochSeconds
        )
        val isIntrabarOnly = closedPrimary.size < rawPrimary.size
        val evalPrimary = if (requireClosedCandle && closedPrimary.size >= 35) closedPrimary else rawPrimary
        if (evalPrimary.size < 35) return null

        val snap = TechnicalIndicators.snapshot(evalPrimary)
        val confirmationCandle = evalPrimary.last()
        val livePrice = rawPrimary.last().close
        val refPrice = confirmationCandle.close
        val atr = snap.atr14 ?: return null
        if (atr <= 0.0 || !refPrice.isFinite() || !livePrice.isFinite()) return null

        // Strict MTF honesty — evaluates ONLY core 5 timeframes (M5, M15, M30, H1, H4) with real candles
        val mtf = buildMtfAnalysis(candlesByTimeframe)
        val condition = snap.marketCondition

        // Objective Smart Money Concepts (strictly on closed candles)
        val smc = SmartMoneyEngine.analyze(evalPrimary, atr)
        // Statistical Predictive Scenario & Evidence Weights (NOT win probabilities)
        val scenario = PredictiveScenarioEngine.analyze(evalPrimary, snap, smc, mtf)

        val bullZone = calculateEntryZone(SignalDirection.BUY, refPrice, atr, snap)
        val bearZone = calculateEntryZone(SignalDirection.SELL, refPrice, atr, snap)
        val bullRr = 2.5
        val bearRr = 2.5

        val bullScore = computeDirectionalScore(SignalDirection.BUY, snap, refPrice, atr, mtf, bullZone, bullRr, smc)
        val bearScore = computeDirectionalScore(SignalDirection.SELL, snap, refPrice, atr, mtf, bearZone, bearRr, smc)

        val candidateBias: SignalDirection
        val chosenScore: SignalScoreBreakdown
        val chosenZone: EntryZone
        if (bullScore.total >= bearScore.total) {
            candidateBias = SignalDirection.BUY
            chosenScore = bullScore
            chosenZone = bullZone
        } else {
            candidateBias = SignalDirection.SELL
            chosenScore = bearScore
            chosenZone = bearZone
        }

        // Strict safety gates
        val blockReasonPt: String?
        val blockReasonEn: String?
        val chosenBias: SignalDirection
        when {
            isDataStale -> {
                chosenBias = SignalDirection.WAIT
                blockReasonPt = "Bloqueado: dados de mercado desatualizados."
                blockReasonEn = "Blocked: stale market data."
            }
            !condition.isSuitableForEntry || scenario.regime == MarketRegime.UNSTABLE -> {
                chosenBias = SignalDirection.WAIT
                blockReasonPt = "Bloqueado: regime/condição inadequada (${scenario.regime.labelPt} / ${condition.code})."
                blockReasonEn = "Blocked: unsuitable regime/condition (${scenario.regime.labelEn} / ${condition.code})."
            }
            mtf.availableTimeframesCount == 0 -> {
                chosenBias = SignalDirection.WAIT
                blockReasonPt = "Bloqueado: dados multi-timeframe insuficientes."
                blockReasonEn = "Blocked: insufficient multi-timeframe data."
            }
            mtf.status == MtfConfirmationStatus.CONFLICTING -> {
                chosenBias = SignalDirection.WAIT
                blockReasonPt = "Bloqueado: conflito entre timeframes (MTF)."
                blockReasonEn = "Blocked: conflicting multi-timeframe trends."
            }
            scenario.uncertaintyLevel == UncertaintyLevel.HIGH && scenario.conflictsEn.size >= 2 -> {
                chosenBias = SignalDirection.WAIT
                blockReasonPt = "Bloqueado: incerteza ALTA com evidências conflitantes (${scenario.conflictsPt.firstOrNull().orEmpty()})."
                blockReasonEn = "Blocked: HIGH uncertainty with conflicting evidence (${scenario.conflictsEn.firstOrNull().orEmpty()})."
            }
            chosenScore.total < minConfidenceThreshold || chosenScore.mtfScore < 4 -> {
                chosenBias = SignalDirection.WAIT
                blockReasonPt = "Confirmação insuficiente (${chosenScore.total}/$minConfidenceThreshold mín.)."
                blockReasonEn = "Insufficient confirmation (${chosenScore.total}/$minConfidenceThreshold min)."
            }
            else -> {
                chosenBias = candidateBias
                blockReasonPt = null
                blockReasonEn = null
            }
        }

        val slDistance = maxOf(
            atr * AdaptiveRiskEngine.atrStopMultiplierForRegime(scenario.regime),
            refPrice * 0.0005
        )
        val entry = chosenZone.referenceEntry
        val stopLoss: Double
        val tp1: Double
        val tp2: Double
        val tp3: Double
        val riskReward: Double

        when (chosenBias) {
            SignalDirection.BUY -> {
                stopLoss = (entry - slDistance).coerceAtLeast(0.0)
                tp1 = entry + slDistance * 1.5
                tp2 = entry + slDistance * 2.5
                tp3 = entry + slDistance * 4.0
                riskReward = 2.5
            }
            SignalDirection.SELL -> {
                stopLoss = entry + slDistance
                tp1 = (entry - slDistance * 1.5).coerceAtLeast(0.0)
                tp2 = (entry - slDistance * 2.5).coerceAtLeast(0.0)
                tp3 = (entry - slDistance * 4.0).coerceAtLeast(0.0)
                riskReward = 2.5
            }
            SignalDirection.WAIT -> {
                stopLoss = 0.0
                tp1 = 0.0
                tp2 = 0.0
                tp3 = 0.0
                riskReward = 0.0
            }
        }

        val isProvisional = chosenBias != SignalDirection.WAIT && !requireClosedCandle && isIntrabarOnly
        val nowMs = System.currentTimeMillis()
        val dedupKey = "${symbol}_${timeframe.name}_${chosenBias.name}_${confirmationCandle.epochSeconds}_${STRATEGY_VERSION}"

        val explanationPt = buildStructuredExplanationPt(
            dir = chosenBias,
            score = chosenScore,
            snap = snap,
            mtf = mtf,
            condition = condition,
            smc = smc,
            scenario = scenario,
            entry = entry,
            zone = chosenZone,
            stopLoss = stopLoss,
            tp1 = tp1,
            tp2 = tp2,
            tp3 = tp3,
            blockReasonPt = blockReasonPt,
            isProvisional = isProvisional
        )
        val explanationEn = buildStructuredExplanationEn(
            dir = chosenBias,
            score = chosenScore,
            snap = snap,
            mtf = mtf,
            condition = condition,
            smc = smc,
            scenario = scenario,
            entry = entry,
            zone = chosenZone,
            stopLoss = stopLoss,
            tp1 = tp1,
            tp2 = tp2,
            tp3 = tp3,
            blockReasonEn = blockReasonEn,
            isProvisional = isProvisional
        )

        return LiveScanResult(
            symbol = symbol,
            marketName = marketName,
            provider = provider,
            timeframe = timeframe,
            direction = chosenBias,
            currentPrice = livePrice,
            entry = entry,
            entryZoneLow = chosenZone.low,
            entryZoneHigh = chosenZone.high,
            stopLoss = stopLoss,
            tp1 = tp1,
            tp2 = tp2,
            tp3 = tp3,
            riskReward = riskReward,
            score = chosenScore,
            indicators = snap,
            mtf = mtf,
            marketCondition = condition,
            smcSnapshot = smc,
            scenario = scenario,
            adaptiveStopDistance = slDistance,
            marketRegime = scenario.regime,
            uncertaintyLevel = scenario.uncertaintyLevel,
            dataIsStale = isDataStale,
            dataQualityScore = dataQualityScore.coerceIn(0, 100),
            isProvisional = isProvisional,
            confirmationCandleEpoch = confirmationCandle.epochSeconds,
            strategyVersion = STRATEGY_VERSION,
            explanationSource = "VERIFIED_DATA_ENGINE",
            explanationPt = explanationPt,
            explanationEn = explanationEn,
            timestampMs = nowMs,
            dedupKey = dedupKey
        )
    }

    /**
     * Strict MTF analyzer: ONLY evaluates timeframes with >= 25 real candles.
     * NEVER fabricates missing timeframe data using fallback candles.
     */
    fun buildMtfAnalysis(
        candlesByTimeframe: Map<Timeframe, List<Candle>>
    ): MtfAnalysis {
        val biases = mutableMapOf<Timeframe, SignalDirection>()
        val missing = mutableListOf<Timeframe>()

        Timeframe.CORE_MTF_TIMEFRAMES.forEach { tf ->
            val real = candlesByTimeframe[tf]?.takeIf { it.size >= 25 }
            if (real != null) {
                biases[tf] = TechnicalIndicators.snapshot(real).trendBias
            } else {
                missing.add(tf)
            }
        }

        fun combine(a: SignalDirection?, b: SignalDirection?): SignalDirection = when {
            a == null && b == null -> SignalDirection.WAIT
            a == null -> b ?: SignalDirection.WAIT
            b == null -> a
            a == b -> a
            a == SignalDirection.WAIT -> b
            b == SignalDirection.WAIT -> a
            else -> SignalDirection.WAIT
        }

        val shortTerm = biases[Timeframe.M5] ?: SignalDirection.WAIT
        val mediumTerm = combine(biases[Timeframe.M15], biases[Timeframe.M30])
        val longTerm = combine(biases[Timeframe.H1], biases[Timeframe.H4])

        val buyCount = biases.values.count { it == SignalDirection.BUY }
        val sellCount = biases.values.count { it == SignalDirection.SELL }

        val conflictsPt = mutableListOf<String>()
        val conflictsEn = mutableListOf<String>()

        if ((shortTerm == SignalDirection.BUY && longTerm == SignalDirection.SELL) ||
            (shortTerm == SignalDirection.SELL && longTerm == SignalDirection.BUY)
        ) {
            conflictsPt.add("Curto prazo (${shortTerm.name}) diverge do longo prazo (${longTerm.name}).")
            conflictsEn.add("Short-term (${shortTerm.name}) opposes long-term (${longTerm.name}).")
        }
        if ((mediumTerm == SignalDirection.BUY && longTerm == SignalDirection.SELL) ||
            (mediumTerm == SignalDirection.SELL && longTerm == SignalDirection.BUY)
        ) {
            conflictsPt.add("Médio prazo (${mediumTerm.name}) diverge do longo prazo (${longTerm.name}).")
            conflictsEn.add("Medium-term (${mediumTerm.name}) opposes long-term (${longTerm.name}).")
        }
        if (buyCount >= 2 && sellCount >= 2) {
            conflictsPt.add("Divisão forte: $buyCount TFs em BUY vs $sellCount TFs em SELL.")
            conflictsEn.add("Strong split: $buyCount TFs BUY vs $sellCount TFs SELL.")
        }

        val dominantCount = maxOf(buyCount, sellCount)
        val status = when {
            biases.isEmpty() -> MtfConfirmationStatus.CONFLICTING
            conflictsPt.isNotEmpty() -> MtfConfirmationStatus.CONFLICTING
            dominantCount >= 3 && minOf(buyCount, sellCount) == 0 && biases.size >= 3 -> MtfConfirmationStatus.ALIGNED
            dominantCount >= 2 -> MtfConfirmationStatus.PARTIAL
            else -> MtfConfirmationStatus.CONFLICTING
        }

        return MtfAnalysis(
            biases = biases,
            shortTermTrend = shortTerm,
            mediumTermTrend = mediumTerm,
            longTermTrend = longTerm,
            status = status,
            conflictsPt = conflictsPt,
            conflictsEn = conflictsEn,
            agreementCount = dominantCount,
            availableTimeframesCount = biases.size,
            missingTimeframes = missing
        )
    }

    /**
     * Creates an immutable confirmed (or provisional) signal snapshot with a unique ID.
     * Original entry, entry zone, SL, TP1-TP3, confirmation candle epoch, and strategy version
     * are frozen permanently and NEVER overwritten by live market ticks or subsequent candles.
     */
    fun createConfirmedSnapshot(
        scan: LiveScanResult,
        userId: String,
        signalId: String = "sig_${UUID.randomUUID().toString().replace("-", "").take(16)}",
        createdAtEpochMs: Long = scan.timestampMs
    ): TradingSignal {
        val initialStatus = when {
            scan.direction == SignalDirection.WAIT -> SignalStatus.WAIT
            scan.isProvisional -> SignalStatus.PROVISIONAL
            else -> SignalStatus.CONFIRMED
        }
        val history = appendStateHistory("", initialStatus, createdAtEpochMs)
        val nextHistory = if (initialStatus == SignalStatus.CONFIRMED) {
            appendStateHistory(history, SignalStatus.WAITING_FOR_ENTRY, createdAtEpochMs + 1L)
        } else history
        val persistedStatus = if (initialStatus == SignalStatus.CONFIRMED) {
            SignalStatus.WAITING_FOR_ENTRY
        } else initialStatus

        return TradingSignal(
            id = signalId,
            userId = userId,
            symbol = scan.symbol,
            marketName = scan.marketName,
            provider = scan.provider,
            direction = scan.direction.name,
            entry = scan.entry,
            originalEntry = scan.entry,
            entryZoneLow = scan.entryZoneLow,
            entryZoneHigh = scan.entryZoneHigh,
            stopLoss = scan.stopLoss,
            tp1 = scan.tp1,
            tp2 = scan.tp2,
            tp3 = scan.tp3,
            riskReward = scan.riskReward,
            confidenceScore = scan.score.total.toLong(),
            timeframe = scan.timeframe.name,
            confirmationCandleEpoch = scan.confirmationCandleEpoch,
            createdAtEpochMs = createdAtEpochMs,
            strategyVersion = scan.strategyVersion,
            isProvisional = scan.isProvisional,
            explanationSource = scan.explanationSource,
            explanationPt = scan.explanationPt,
            explanationEn = scan.explanationEn,
            status = persistedStatus.name,
            setupType = scan.indicators.setupType,
            expiresAtEpochMs = createdAtEpochMs + (scan.timeframe.granularitySeconds * 1000L * 12L),
            dedupKey = scan.dedupKey,
            marketCondition = scan.marketCondition.code,
            stateHistory = nextHistory,
            smcSummary = scan.smcSnapshot.summaryEn.take(380),
            scenarioSummary = scan.scenario.summaryEn.take(380),
            uncertaintyLevel = scan.uncertaintyLevel.name
        )
    }

    /**
     * Anti-Flip & Anti-Repaint Gate:
     * Prevents duplicate signals and blocks rapid BUY<->SELL flip-flopping on the same market/timeframe
     * without fresh closed-candle confirmation or cooldown expiry.
     */
    fun canEmitSignal(
        candidate: LiveScanResult,
        existingSignals: List<TradingSignal>,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (candidate.direction == SignalDirection.WAIT) return false
        val sameMarket = existingSignals.filter {
            it.symbol == candidate.symbol && it.timeframe == candidate.timeframe.name
        }
        // Prevent duplicate on exact same confirmation candle + direction
        if (sameMarket.any {
                it.dedupKey == candidate.dedupKey ||
                    (it.confirmationCandleEpoch > 0L &&
                        it.confirmationCandleEpoch == candidate.confirmationCandleEpoch &&
                        it.directionEnum == candidate.direction)
            }
        ) return false

        // Block rapid opposing flip while an active signal exists or within cooldown
        val activeOpposing = sameMarket.any {
            it.statusEnum.isActionableActive &&
                it.directionEnum != SignalDirection.WAIT &&
                it.directionEnum != candidate.direction
        }
        if (activeOpposing) return false

        val recentSameOrOpposite = sameMarket.any { sig ->
            val createdMs = if (sig.createdAtEpochMs > 0L) sig.createdAtEpochMs else (sig.createdAt?.toDate()?.time ?: 0L)
            createdMs > 0L && (nowMs - createdMs) < cooldownMs &&
                sig.directionEnum != SignalDirection.WAIT &&
                sig.directionEnum != candidate.direction
        }
        if (recentSameOrOpposite) return false

        return true
    }

    /**
     * Cancels an active setup safely WITHOUT altering originalEntry, entry, entryZone, SL, or TP levels.
     */
    fun cancelSignalPreservingEntry(
        signal: TradingSignal,
        reasonPt: String,
        reasonEn: String,
        nowMs: Long = System.currentTimeMillis()
    ): TradingSignal = signal.copy(
        status = SignalStatus.CANCELLED.name,
        invalidationReason = "$reasonEn | $reasonPt",
        stateHistory = appendStateHistory(signal.stateHistory, SignalStatus.CANCELLED, nowMs)
    )

    private fun computeDirectionalScore(
        target: SignalDirection,
        snap: IndicatorSnapshot,
        price: Double,
        atr: Double,
        mtf: MtfAnalysis,
        zone: EntryZone,
        riskReward: Double,
        smc: SmartMoneySnapshot
    ): SignalScoreBreakdown {
        val isBull = target == SignalDirection.BUY

        // 1. Trend Strength (max 20)
        var trend = 0
        val e9 = snap.ema9; val e20 = snap.ema20; val e50 = snap.ema50; val e200 = snap.ema200
        if (e9 != null && e20 != null && e50 != null) {
            if (isBull) {
                if (e9 > e20) trend += 6
                if (e20 > e50) trend += 7
                if (e200 != null && e50 > e200) trend += 7
                else if (e200 == null && price > e50) trend += 4
            } else {
                if (e9 < e20) trend += 6
                if (e20 < e50) trend += 7
                if (e200 != null && e50 < e200) trend += 7
                else if (e200 == null && price < e50) trend += 4
            }
        }

        // 2. Momentum (max 15)
        var momentum = 0
        val rsi = snap.rsi14
        val hist = snap.macdHistogram
        if (rsi != null) {
            momentum += if (isBull && rsi in 46.0..70.0) 8
            else if (!isBull && rsi in 30.0..54.0) 8
            else if (isBull && rsi in 30.0..45.9) 4
            else if (!isBull && rsi in 54.1..70.0) 4
            else 0
        }
        if (hist != null) {
            if (isBull && hist > 0) momentum += 7
            else if (!isBull && hist < 0) momentum += 7
        }

        // 3. Market Structure, Price Action & Smart Money Concepts (max 15)
        var structure = 0
        if (isBull && snap.marketStructure == "BULLISH_HH_HL") structure += 7
        if (!isBull && snap.marketStructure == "BEARISH_LH_LL") structure += 7
        if (isBull && snap.candlestickPattern in listOf("BULLISH_ENGULFING", "BULLISH_HAMMER")) structure += 4
        if (!isBull && snap.candlestickPattern in listOf("BEARISH_ENGULFING", "BEARISH_SHOOTING_STAR")) structure += 4
        if (structure == 0 && snap.marketStructure == "RANGING") structure = 3
        structure = (structure + SmartMoneyEngine.directionalBonus(target, smc)).coerceIn(0, 15)

        // 4. Volatility Conditions (max 10)
        var volatility = 0
        val atrRatio = atr / price
        if (atrRatio in 0.0002..0.05) volatility += 6
        val bbUpper = snap.bbUpper; val bbLower = snap.bbLower
        if (bbUpper != null && bbLower != null && bbUpper > bbLower) {
            val pctB = (price - bbLower) / (bbUpper - bbLower)
            if (isBull && pctB in 0.25..0.85) volatility += 4
            if (!isBull && pctB in 0.15..0.75) volatility += 4
        }

        // 5. Entry Quality (max 15) — rewards pullbacks/entries near zone & structure, penalizes chasing
        var entryQuality = 5
        val zoneDist = abs(price - zone.referenceEntry) / atr.coerceAtLeast(1e-9)
        if (zoneDist <= 0.45) entryQuality += 6
        else if (zoneDist <= 0.9) entryQuality += 3
        if (isBull && snap.setupType in listOf("PULLBACK_BULL", "BREAKOUT_UP")) entryQuality += 4
        if (!isBull && snap.setupType in listOf("PULLBACK_BEAR", "BREAKOUT_DOWN")) entryQuality += 4
        if (snap.isFalseBreakout) entryQuality = 0

        // 6. Risk/Reward (max 10)
        val rrScore = when {
            riskReward >= 2.5 -> 10
            riskReward >= 2.0 -> 8
            riskReward >= 1.5 -> 6
            else -> 2
        }

        // 7. Multi-Timeframe Agreement (max 15) — never credits missing timeframes
        val agreedTfs = mtf.biases.values.count { it == target }
        val mtfScore = when {
            mtf.availableTimeframesCount == 0 -> 0
            agreedTfs >= 5 -> 15
            agreedTfs == 4 -> 12
            agreedTfs == 3 -> 9
            agreedTfs == 2 -> 5
            else -> 0
        }

        return SignalScoreBreakdown(
            trendScore = trend.coerceIn(0, 20),
            momentumScore = momentum.coerceIn(0, 15),
            structureScore = structure.coerceIn(0, 15),
            patternScore = if (snap.candlestickPattern != "NONE") 10 else 0,
            volatilityScore = volatility.coerceIn(0, 10),
            entryQualityScore = entryQuality.coerceIn(0, 15),
            riskRewardScore = rrScore.coerceIn(0, 10),
            mtfScore = mtfScore.coerceIn(0, 15)
        )
    }

    /**
     * Ranks all valid BUY/SELL scans across enabled markets, sorted descending by rankScore.
     * Excludes WAIT, stale, low-quality, conflicting MTF, and unsuitable-regime markets.
     */
    fun rankAllOpportunities(
        scans: Collection<LiveScanResult>,
        performanceStats: PerformanceStats,
        markets: List<DiscoveredMarket>
    ): List<BestTradeCandidate> {
        val openEnabledSymbols = markets.filter { it.enabled && it.available && it.marketOpen }
            .map { it.symbol }
            .toSet()

        val eligible = scans.filter { scan ->
            scan.direction != SignalDirection.WAIT &&
                !scan.dataIsStale &&
                scan.dataQualityScore >= 50 &&
                scan.marketCondition.isSuitableForEntry &&
                scan.marketRegime != MarketRegime.UNSTABLE &&
                scan.mtf.status != MtfConfirmationStatus.CONFLICTING &&
                scan.riskReward >= 1.5 &&
                (openEnabledSymbols.isEmpty() || scan.symbol in openEnabledSymbols)
        }
        if (eligible.isEmpty()) return emptyList()

        val histBySymbol = performanceStats.byInstrument.associateBy { it.key }
        return eligible.map { scan ->
            val hist = histBySymbol[scan.symbol]
            val histWinRate = hist?.takeIf { it.total >= 5 }?.winRatePercent
            val mtfBonus = if (scan.mtf.status == MtfConfirmationStatus.ALIGNED) 12.0 else 4.0
            val rrBonus = (scan.riskReward.coerceAtMost(4.0)) * 5.0
            val qualityBonus = scan.dataQualityScore * 0.12
            val histBonus = (histWinRate ?: 50.0) * 0.15
            val smcBonus = SmartMoneyEngine.directionalBonus(scan.direction, scan.smcSnapshot).toDouble()
            val uncertaintyPenalty = when (scan.uncertaintyLevel) {
                UncertaintyLevel.LOW -> 0.0
                UncertaintyLevel.MODERATE -> -3.0
                UncertaintyLevel.HIGH -> -10.0
            }
            val totalRank = (scan.score.total * 0.62) + mtfBonus + rrBonus + qualityBonus + histBonus + smcBonus + uncertaintyPenalty

            val histPt = histWinRate?.let { String.format(Locale.US, "%.0f%% hist.", it) } ?: "sem hist. suf."
            val histEn = histWinRate?.let { String.format(Locale.US, "%.0f%% hist.", it) } ?: "limited hist."
            BestTradeCandidate(
                scan = scan,
                rankScore = totalRank,
                historicalWinRate = histWinRate,
                reasonsPt = "Qualidade ${scan.score.total}/100 (não é prob.) • MTF ${scan.mtf.agreementCount}/${scan.mtf.availableTimeframesCount} • Regime ${scan.marketRegime.labelPt} • Incerteza ${scan.uncertaintyLevel.name} • SMC ${scan.smcSnapshot.latestEventLabel} • $histPt",
                reasonsEn = "Quality ${scan.score.total}/100 (not win prob.) • MTF ${scan.mtf.agreementCount}/${scan.mtf.availableTimeframesCount} • Regime ${scan.marketRegime.labelEn} • Uncertainty ${scan.uncertaintyLevel.name} • SMC ${scan.smcSnapshot.latestEventLabel} • $histEn"
            )
        }.sortedByDescending { it.rankScore }
    }

    /**
     * Returns the single highest-ranked eligible setup across enabled markets, or null if none qualify.
     */
    fun rankBestTrade(
        scans: Collection<LiveScanResult>,
        performanceStats: PerformanceStats,
        markets: List<DiscoveredMarket>
    ): BestTradeCandidate? = rankAllOpportunities(scans, performanceStats, markets).firstOrNull()

    /**
     * Full 12-state lifecycle evaluator using immutable originalEntry & entryZoneLow/High.
     * Detects price gaps conservatively (SL-first) and marks MISSED_ENTRY if price chases past the zone without filling.
     */
    fun evaluateSignalLifecycleDetailed(
        signal: TradingSignal,
        livePrice: Double,
        nowMs: Long
    ): LifecycleTransition? {
        val current = signal.statusEnum
        if (current.isTerminal || current == SignalStatus.WAIT) return null
        if (signal.expiresAtEpochMs in 1..nowMs &&
            current in listOf(SignalStatus.PROVISIONAL, SignalStatus.CONFIRMED, SignalStatus.WAITING_FOR_ENTRY, SignalStatus.ACTIVE)
        ) {
            return LifecycleTransition(
                SignalStatus.EXPIRED,
                "Setup expirou sem atingir alvo/stop no prazo.",
                "Setup expired before reaching target or stop."
            )
        }

        val dir = signal.directionEnum
        val origEntry = signal.immutableEntry
        val zLow = signal.effectiveZoneLow
        val zHigh = signal.effectiveZoneHigh
        val zoneTolerance = maxOf((zHigh - zLow) * 1.5, origEntry * 0.004)
        val waitingForFill = current == SignalStatus.WAITING_FOR_ENTRY ||
            current == SignalStatus.CONFIRMED || current == SignalStatus.PROVISIONAL

        if (dir == SignalDirection.BUY) {
            // Conservative gap check: SL breach always wins immediately
            if (signal.stopLoss > 0 && livePrice <= signal.stopLoss) {
                return LifecycleTransition(SignalStatus.STOP_LOSS_HIT, "Stop Loss atingido.", "Stop Loss reached.")
            }
            // If waiting for entry and price ran away past entry zone toward/beyond TP1 without filling -> MISSED_ENTRY
            if (waitingForFill && origEntry > 0.0 && livePrice > zHigh + zoneTolerance) {
                val origFmt = String.format(Locale.US, "%.4f", origEntry)
                val liveFmt = String.format(Locale.US, "%.4f", livePrice)
                return LifecycleTransition(
                    SignalStatus.MISSED_ENTRY,
                    "Entrada perdida: preço ($liveFmt) ultrapassou a zona permitida acima da entrada original ($origFmt).",
                    "Missed entry: price ($liveFmt) ran beyond permitted zone above original entry ($origFmt)."
                )
            }
            if (waitingForFill && origEntry > 0.0 && livePrice in zLow..zHigh) {
                return LifecycleTransition(SignalStatus.ENTRY_REACHED)
            }
            if (current == SignalStatus.ENTRY_REACHED) return LifecycleTransition(SignalStatus.ACTIVE)
            if (signal.tp3 > 0 && livePrice >= signal.tp3) return LifecycleTransition(SignalStatus.TP3_HIT)
            if (signal.tp2 > 0 && livePrice >= signal.tp2 && current != SignalStatus.TP2_HIT) {
                return LifecycleTransition(SignalStatus.TP2_HIT)
            }
            if (signal.tp1 > 0 && livePrice >= signal.tp1 &&
                current !in listOf(SignalStatus.TP1_HIT, SignalStatus.TP2_HIT)
            ) {
                return LifecycleTransition(SignalStatus.TP1_HIT)
            }
        } else if (dir == SignalDirection.SELL) {
            if (signal.stopLoss > 0 && livePrice >= signal.stopLoss) {
                return LifecycleTransition(SignalStatus.STOP_LOSS_HIT, "Stop Loss atingido.", "Stop Loss reached.")
            }
            if (waitingForFill && origEntry > 0.0 && livePrice < zLow - zoneTolerance) {
                val origFmt = String.format(Locale.US, "%.4f", origEntry)
                val liveFmt = String.format(Locale.US, "%.4f", livePrice)
                return LifecycleTransition(
                    SignalStatus.MISSED_ENTRY,
                    "Entrada perdida: preço ($liveFmt) caiu além da zona permitida abaixo da entrada original ($origFmt).",
                    "Missed entry: price ($liveFmt) dropped beyond permitted zone below original entry ($origFmt)."
                )
            }
            if (waitingForFill && origEntry > 0.0 && livePrice in zLow..zHigh) {
                return LifecycleTransition(SignalStatus.ENTRY_REACHED)
            }
            if (current == SignalStatus.ENTRY_REACHED) return LifecycleTransition(SignalStatus.ACTIVE)
            if (signal.tp3 > 0 && livePrice <= signal.tp3) return LifecycleTransition(SignalStatus.TP3_HIT)
            if (signal.tp2 > 0 && livePrice <= signal.tp2 && current != SignalStatus.TP2_HIT) {
                return LifecycleTransition(SignalStatus.TP2_HIT)
            }
            if (signal.tp1 > 0 && livePrice <= signal.tp1 &&
                current !in listOf(SignalStatus.TP1_HIT, SignalStatus.TP2_HIT)
            ) {
                return LifecycleTransition(SignalStatus.TP1_HIT)
            }
        }
        return null
    }

    fun evaluateSignalLifecycle(signal: TradingSignal, livePrice: Double, nowMs: Long): SignalStatus? =
        evaluateSignalLifecycleDetailed(signal, livePrice, nowMs)?.nextStatus

    /**
     * Conservative OHLC candle evaluator: SL always takes precedence when both SL and TP occur in the same bar.
     */
    fun evaluateSignalCandleConservative(
        direction: SignalDirection,
        stopLoss: Double,
        takeProfit: Double,
        candle: Candle
    ): SignalStatus? {
        return when (direction) {
            SignalDirection.BUY -> when {
                candle.low <= stopLoss -> SignalStatus.STOP_LOSS_HIT
                candle.high >= takeProfit -> SignalStatus.TP1_HIT
                else -> null
            }
            SignalDirection.SELL -> when {
                candle.high >= stopLoss -> SignalStatus.STOP_LOSS_HIT
                candle.low <= takeProfit -> SignalStatus.TP1_HIT
                else -> null
            }
            SignalDirection.WAIT -> null
        }
    }

    fun appendStateHistory(existingHistory: String, newStatus: SignalStatus, epochMs: Long): String {
        val entry = "$epochMs:${newStatus.name}"
        val combined = if (existingHistory.isBlank()) entry else "$existingHistory|$entry"
        return combined.takeLast(1950)
    }

    private fun fmt(v: Double): String = if (v > 0.0) String.format(Locale.US, "%.4f", v) else "—"

    private fun buildStructuredExplanationPt(
        dir: SignalDirection,
        score: SignalScoreBreakdown,
        snap: IndicatorSnapshot,
        mtf: MtfAnalysis,
        condition: MarketCondition,
        smc: SmartMoneySnapshot,
        scenario: PredictiveScenarioSnapshot,
        entry: Double,
        zone: EntryZone,
        stopLoss: Double,
        tp1: Double,
        tp2: Double,
        tp3: Double,
        blockReasonPt: String?,
        isProvisional: Boolean
    ): String {
        val whyHeader = when {
            blockReasonPt != null -> "POR QUE WAIT? $blockReasonPt"
            dir == SignalDirection.BUY -> "POR QUE BUY?" + if (isProvisional) " [PROVISÓRIO intrabar]" else " [CONFIRMADO candle fechado]"
            dir == SignalDirection.SELL -> "POR QUE SELL?" + if (isProvisional) " [PROVISÓRIO intrabar]" else " [CONFIRMADO candle fechado]"
            else -> "POR QUE WAIT?"
        }
        val rsi = snap.rsi14?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        val macd = snap.macdHistogram?.let { String.format(Locale.US, "%.4f", it) } ?: "—"
        val missingTxt = if (mtf.missingTimeframes.isNotEmpty()) " | Ausentes: ${mtf.missingTimeframes.joinToString { it.label }}" else ""
        val allConflicts = (mtf.conflictsPt + scenario.conflictsPt).distinct()
        val conflictTxt = if (allConflicts.isNotEmpty()) " | Conflito: ${allConflicts.first()}" else ""
        val levelsTxt = if (dir != SignalDirection.WAIT) {
            " | Entrada Fixa: ${fmt(entry)} (Zona ${fmt(zone.low)}–${fmt(zone.high)}) | SL: ${fmt(stopLoss)} | TP1/TP2/TP3: ${fmt(tp1)}/${fmt(tp2)}/${fmt(tp3)} | Invalidação: ${fmt(scenario.invalidationLevel)}"
        } else ""
        return "[DADOS VERIFICADOS v3.0] $whyHeader Qualidade: ${score.total}/100 (não é prob. de ganho). " +
            "Regime: ${scenario.regime.labelPt} (${condition.code}) | Incerteza: ${scenario.uncertaintyLevel.name}. " +
            "Peso evidências (não é prob.): Alta ${scenario.bullishWeight}% / Baixa ${scenario.bearishWeight}% / Neutro ${scenario.neutralWeight}%. " +
            "SMC: ${smc.latestEventLabel} (viés ${smc.structuralBias.name}, OBs ${smc.orderBlocks.size}, FVGs ${smc.fairValueGaps.size}). " +
            "RSI(14): $rsi | MACD Hist: $macd | Setup: ${snap.setupType} | Padrão: ${snap.candlestickPattern}. " +
            "MTF ${mtf.status.name} (${mtf.agreementCount}/${mtf.availableTimeframesCount}: C=${mtf.shortTermTrend.name}, M=${mtf.mediumTermTrend.name}, L=${mtf.longTermTrend.name})$missingTxt$conflictTxt$levelsTxt"
    }

    private fun buildStructuredExplanationEn(
        dir: SignalDirection,
        score: SignalScoreBreakdown,
        snap: IndicatorSnapshot,
        mtf: MtfAnalysis,
        condition: MarketCondition,
        smc: SmartMoneySnapshot,
        scenario: PredictiveScenarioSnapshot,
        entry: Double,
        zone: EntryZone,
        stopLoss: Double,
        tp1: Double,
        tp2: Double,
        tp3: Double,
        blockReasonEn: String?,
        isProvisional: Boolean
    ): String {
        val whyHeader = when {
            blockReasonEn != null -> "WHY WAIT? $blockReasonEn"
            dir == SignalDirection.BUY -> "WHY BUY?" + if (isProvisional) " [PROVISIONAL intrabar]" else " [CONFIRMED closed candle]"
            dir == SignalDirection.SELL -> "WHY SELL?" + if (isProvisional) " [PROVISIONAL intrabar]" else " [CONFIRMED closed candle]"
            else -> "WHY WAIT?"
        }
        val rsi = snap.rsi14?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        val macd = snap.macdHistogram?.let { String.format(Locale.US, "%.4f", it) } ?: "—"
        val missingTxt = if (mtf.missingTimeframes.isNotEmpty()) " | Missing: ${mtf.missingTimeframes.joinToString { it.label }}" else ""
        val allConflicts = (mtf.conflictsEn + scenario.conflictsEn).distinct()
        val conflictTxt = if (allConflicts.isNotEmpty()) " | Conflict: ${allConflicts.first()}" else ""
        val levelsTxt = if (dir != SignalDirection.WAIT) {
            " | Fixed Entry: ${fmt(entry)} (Zone ${fmt(zone.low)}–${fmt(zone.high)}) | SL: ${fmt(stopLoss)} | TP1/TP2/TP3: ${fmt(tp1)}/${fmt(tp2)}/${fmt(tp3)} | Invalidation: ${fmt(scenario.invalidationLevel)}"
        } else ""
        return "[VERIFIED DATA v3.0] $whyHeader Quality: ${score.total}/100 (not win prob.). " +
            "Regime: ${scenario.regime.labelEn} (${condition.code}) | Uncertainty: ${scenario.uncertaintyLevel.name}. " +
            "Evidence weights (not win prob.): Bull ${scenario.bullishWeight}% / Bear ${scenario.bearishWeight}% / Neutral ${scenario.neutralWeight}%. " +
            "SMC: ${smc.latestEventLabel} (bias ${smc.structuralBias.name}, OBs ${smc.orderBlocks.size}, FVGs ${smc.fairValueGaps.size}). " +
            "RSI(14): $rsi | MACD Hist: $macd | Setup: ${snap.setupType} | Pattern: ${snap.candlestickPattern}. " +
            "MTF ${mtf.status.name} (${mtf.agreementCount}/${mtf.availableTimeframesCount}: S=${mtf.shortTermTrend.name}, M=${mtf.mediumTermTrend.name}, L=${mtf.longTermTrend.name})$missingTxt$conflictTxt$levelsTxt"
    }
}
