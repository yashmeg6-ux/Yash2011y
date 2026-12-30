package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.app.AppConfigConstants
import com.example.core.ai.ScreenshotAiService
import com.example.core.analysis.BacktestEngine
import com.example.core.analysis.PerformanceTracker
import com.example.core.analysis.SignalEngine
import com.example.core.data.AppConfig
import com.example.core.data.AppNotification
import com.example.core.data.AuditLog
import com.example.core.data.BacktestResult
import com.example.core.data.BestTradeCandidate
import com.example.core.data.Candle
import com.example.core.data.ConnectionStatus
import com.example.core.data.DemoTrade
import com.example.core.data.DerivDiagnostics
import com.example.core.data.DiscoveredMarket
import com.example.core.data.FirestoreRepository
import com.example.core.data.LiveScanResult
import com.example.core.data.MarketInstrument
import com.example.core.data.PerformanceStats
import com.example.core.data.ScreenshotAnalysis
import com.example.core.data.SignalDirection
import com.example.core.data.SignalStatus
import com.example.core.data.Timeframe
import com.example.core.data.TradingSignal
import com.example.core.data.UiState
import com.example.core.data.UserProfile
import com.example.core.deriv.DerivWebSocketClient
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalPreferences
import com.example.core.i18n.PreferencesStore
import com.example.core.notifications.SignalNotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val TAG = "TradingVM"
private const val STOP_TIMEOUT_MS = 5000L

class TradingViewModel(
    private val appContext: Application,
    private val repository: FirestoreRepository,
    private val prefsStore: PreferencesStore,
    val currentUserId: String,
    private val derivClient: DerivWebSocketClient = DerivWebSocketClient(),
    private val screenshotAi: ScreenshotAiService = ScreenshotAiService()
) : ViewModel() {

    // --- Connection & Market Streams ---
    val connectionStatus: StateFlow<ConnectionStatus> = derivClient.connectionStatus
    val derivError: StateFlow<String?> = derivClient.lastError
    val lastHeartbeatMs: StateFlow<Long?> = derivClient.lastHeartbeatMs
    val apiLatencyMs: StateFlow<Long?> = derivClient.lastLatencyMs
    val diagnostics: StateFlow<DerivDiagnostics> = derivClient.diagnostics
    val markets: StateFlow<List<DiscoveredMarket>> = derivClient.markets
    val candlesMap: StateFlow<Map<String, List<Candle>>> = derivClient.candlesMap

    // Decoupled live market prices stream — strictly separate from immutable confirmed signal snapshots.
    val liveMarketPrices: StateFlow<Map<String, Double>> = markets
        .map { list -> list.mapNotNull { m -> m.lastPrice?.takeIf { it > 0.0 && it.isFinite() }?.let { m.symbol to it } }.toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    // --- Preferences ---
    val preferences: StateFlow<LocalPreferences> = prefsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LocalPreferences())

    // --- Firestore User Streams (Two-tier CancellationException unwrapping) ---
    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> emit(unwrapStreamError("profile", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val signalsState: StateFlow<UiState<List<TradingSignal>>> = repository.observeUserSignals(currentUserId)
        .map<List<TradingSignal>, UiState<List<TradingSignal>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapStreamError("signals", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val demoTradesState: StateFlow<UiState<List<DemoTrade>>> = repository.observeDemoTrades(currentUserId)
        .map<List<DemoTrade>, UiState<List<DemoTrade>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapStreamError("demoTrades", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val performanceStats: StateFlow<PerformanceStats> = signalsState
        .map { state ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            PerformanceTracker.calculateStats(list)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PerformanceStats())

    val screenshotHistoryState: StateFlow<UiState<List<ScreenshotAnalysis>>> =
        repository.observeScreenshotAnalyses(currentUserId)
            .map<List<ScreenshotAnalysis>, UiState<List<ScreenshotAnalysis>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError("screenshotAnalyses", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId)
            .map<List<AppNotification>, UiState<List<AppNotification>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError("notifications", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val globalMarketsState: StateFlow<UiState<List<MarketInstrument>>> =
        repository.observeMarkets(currentUserId)
            .map<List<MarketInstrument>, UiState<List<MarketInstrument>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError("markets", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val globalConfigState: StateFlow<UiState<AppConfig?>> =
        repository.observeAppConfig(currentUserId)
            .map<AppConfig?, UiState<AppConfig?>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError("app_config", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    // --- Scanner Runtime State ---
    private val _selectedSymbol = MutableStateFlow("R_75")
    val selectedSymbol: StateFlow<String> = _selectedSymbol.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(Timeframe.M15)
    val selectedTimeframe: StateFlow<Timeframe> = _selectedTimeframe.asStateFlow()

    private val _liveScans = MutableStateFlow<Map<String, LiveScanResult>>(emptyMap())
    val liveScans: StateFlow<Map<String, LiveScanResult>> = _liveScans.asStateFlow()

    val rankedOpportunities: StateFlow<List<BestTradeCandidate>> = combine(
        _liveScans,
        performanceStats,
        markets
    ) { scansMap, stats, marketList ->
        SignalEngine.rankAllOpportunities(scansMap.values, stats, marketList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val bestTrade: StateFlow<BestTradeCandidate?> = rankedOpportunities
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastScanMs = MutableStateFlow<Long?>(null)
    val lastScanMs: StateFlow<Long?> = _lastScanMs.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    // --- Backtest State ---
    private val _backtestState = MutableStateFlow<UiState<BacktestResult>>(UiState.Idle)
    val backtestState: StateFlow<UiState<BacktestResult>> = _backtestState.asStateFlow()

    // --- Screenshot AI State ---
    private val _selectedBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedBitmap: StateFlow<Bitmap?> = _selectedBitmap.asStateFlow()

    private val _screenshotAiState = MutableStateFlow<UiState<ScreenshotAnalysis>>(UiState.Idle)
    val screenshotAiState: StateFlow<UiState<ScreenshotAnalysis>> = _screenshotAiState.asStateFlow()

    // --- Admin State (activated only when verified super admin opens admin screens) ---
    val isVerifiedAdmin: Boolean get() = repository.isCurrentUserVerifiedAdmin()

    private val _adminUsers = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Idle)
    val adminUsers: StateFlow<UiState<List<UserProfile>>> = _adminUsers.asStateFlow()

    private val _adminSignals = MutableStateFlow<UiState<List<TradingSignal>>>(UiState.Idle)
    val adminSignals: StateFlow<UiState<List<TradingSignal>>> = _adminSignals.asStateFlow()

    private val _adminAuditLogs = MutableStateFlow<UiState<List<AuditLog>>>(UiState.Idle)
    val adminAuditLogs: StateFlow<UiState<List<AuditLog>>> = _adminAuditLogs.asStateFlow()

    private var scannerJob: Job? = null
    private var tickMonitorJob: Job? = null
    private var adminListenersJob: Job? = null
    private val emittedDedupKeys = mutableSetOf<String>()
    private val notifiedStatusKeys = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val prefs = prefsStore.preferencesFlow.first()
            repository.ensureUserProfile(
                language = prefs.language.code,
                balance = prefs.accountBalance,
                riskPercent = prefs.riskPercent,
                maxDailyLossPercent = prefs.maxDailyLossPercent
            )
        }
        derivClient.connect()
        startAutoScannerLoop()
        startActiveSignalsMonitor()
    }

    private fun unwrapStreamError(label: String, error: Throwable): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error [$label]", root)
        return UiState.Error(root.message ?: "Error loading $label")
    }

    // --- Market Selection & Charting ---

    fun selectChartMarket(symbol: String) {
        _selectedSymbol.value = symbol
        val tf = _selectedTimeframe.value
        derivClient.subscribeTicks(symbol)
        derivClient.requestCandles(symbol, tf, 220)
    }

    fun selectChartTimeframe(timeframe: Timeframe) {
        _selectedTimeframe.value = timeframe
        derivClient.requestCandles(_selectedSymbol.value, timeframe, 220)
    }

    fun reconnectDeriv() {
        derivClient.reconnectNow()
    }

    fun toggleMarketEnabled(symbol: String, enabled: Boolean) {
        derivClient.setMarketEnabled(symbol, enabled)
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    // --- Preferences & Language ---

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsStore.setLanguage(language)
            repository.updateUserPreferences(currentUserId, language = language.code)
        }
    }

    fun setScanInterval(seconds: Int) {
        viewModelScope.launch { prefsStore.setScanInterval(seconds) }
    }

    fun setMinConfidence(score: Int) {
        viewModelScope.launch { prefsStore.setMinConfidence(score) }
    }

    fun setAutoScanEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoScanEnabled(enabled) }
    }

    fun setNotificationToggles(buySell: Boolean, waitChanges: Boolean, targetsSl: Boolean) {
        viewModelScope.launch { prefsStore.setNotificationToggles(buySell, waitChanges, targetsSl) }
    }

    fun setSmartAlertSettings(
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        quietHoursEnabled: Boolean,
        quietStartHour: Int,
        quietEndHour: Int,
        alertQualityThreshold: Int
    ) {
        viewModelScope.launch {
            prefsStore.setSmartAlertSettings(
                soundEnabled = soundEnabled,
                vibrationEnabled = vibrationEnabled,
                quietHoursEnabled = quietHoursEnabled,
                quietStartHour = quietStartHour,
                quietEndHour = quietEndHour,
                alertQualityThreshold = alertQualityThreshold
            )
        }
    }

    fun saveRiskProfile(balance: Double, riskPercent: Double, maxDailyLossPercent: Double) {
        viewModelScope.launch {
            prefsStore.setRiskDefaults(balance, riskPercent, maxDailyLossPercent)
            val result = repository.updateUserPreferences(
                currentUserId,
                balance = balance,
                riskPercent = riskPercent,
                maxDailyLossPercent = maxDailyLossPercent
            )
            _bannerMessage.value = if (result.isSuccess) {
                if (preferences.value.language == AppLanguage.PT) "Perfil de risco salvo." else "Risk profile saved."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed saving risk profile"
            }
        }
    }

    // --- Scanner Loop & Signal Generation ---

    private fun startAutoScannerLoop() {
        scannerJob?.cancel()
        scannerJob = viewModelScope.launch {
            delay(4_500L) // Allow initial Deriv symbol discovery + candles
            while (isActive) {
                val prefs = preferences.value
                val remoteConfig = (globalConfigState.value as? UiState.Success)?.data
                val autoEnabled = prefs.autoScanEnabled && (remoteConfig?.autoScanEnabled ?: true)
                val intervalSec = (remoteConfig?.scannerIntervalSeconds?.toInt() ?: prefs.scanIntervalSeconds)
                    .coerceIn(15, 300)

                if (autoEnabled && connectionStatus.value == ConnectionStatus.CONNECTED) {
                    runAllMarketScan(manual = false)
                }
                delay(intervalSec * 1000L)
            }
        }
    }

    fun runAllMarketScan(manual: Boolean = true) {
        if (_isScanning.value) return
        val currentStatus = connectionStatus.value
        if (currentStatus == ConnectionStatus.DISCONNECTED || currentStatus == ConnectionStatus.ERROR) {
            if (manual) {
                derivClient.reconnectNow()
                _bannerMessage.value = if (preferences.value.language == AppLanguage.PT)
                    "Reconectando à API pública da Deriv..." else "Reconnecting to Deriv public API..."
            }
            return
        }
        if (currentStatus == ConnectionStatus.CONNECTING || currentStatus == ConnectionStatus.RECONNECTING) {
            if (manual) {
                _bannerMessage.value = if (preferences.value.language == AppLanguage.PT)
                    "Aguardando conexão WebSocket e descoberta de ativos..." else "Waiting for WebSocket connection and symbol discovery..."
            }
            return
        }

        viewModelScope.launch {
            _isScanning.value = true
            derivClient.setScanning(true)
            try {
                val prefs = preferences.value
                val remoteConfig = (globalConfigState.value as? UiState.Success)?.data
                val minConf = remoteConfig?.minConfidenceThreshold?.toInt() ?: prefs.minConfidenceThreshold
                val tf = _selectedTimeframe.value

                val activeMarkets = markets.value
                    .filter { it.enabled && it.available && it.marketOpen }
                    .take(AppConfigConstants.MAX_AUTO_SUBSCRIBED_MARKETS)

                // Ensure selected chart market exists in discovered symbols
                if (activeMarkets.isNotEmpty() && markets.value.none { it.symbol == _selectedSymbol.value }) {
                    _selectedSymbol.value = activeMarkets.first().symbol
                }

                val updatedScans = _liveScans.value.toMutableMap()

                for (market in activeMarkets) {
                    // Ensure live ticks are subscribed before running technical analysis
                    if (!market.receivingLiveTicks) {
                        derivClient.subscribeTicks(market.symbol)
                    }
                    val candlesByTf = derivClient.getCandlesByTimeframe(market.symbol)
                    val primary = candlesByTf[tf]?.takeIf { it.size >= 35 }
                        ?: candlesByTf[Timeframe.M15]?.takeIf { it.size >= 35 }

                    // Progressively hydrate missing core 5 timeframes (M5, M15, M30, H1, H4)
                    for (coreTf in Timeframe.CORE_MTF_TIMEFRAMES) {
                        if ((candlesByTf[coreTf]?.size ?: 0) < 35) {
                            derivClient.requestCandles(market.symbol, coreTf, 220)
                        }
                    }

                    if (primary == null) {
                        if (tf !in Timeframe.CORE_MTF_TIMEFRAMES) {
                            derivClient.requestCandles(market.symbol, tf, 220)
                        }
                        continue
                    }

                    // Do not run technical analysis until at least one valid live tick has arrived
                    if (!market.receivingLiveTicks || market.lastPrice == null || market.lastPrice <= 0.0) {
                        continue
                    }

                    val stale = derivClient.isSymbolStale(market.symbol)
                    val quality = derivClient.getDataQualityScore(market.symbol)

                    val result = SignalEngine.analyzeMarket(
                        symbol = market.symbol,
                        marketName = market.displayName,
                        provider = market.provider,
                        timeframe = tf,
                        candlesByTimeframe = candlesByTf,
                        minConfidenceThreshold = minConf,
                        isDataStale = stale,
                        dataQualityScore = quality,
                        requireClosedCandle = true
                    ) ?: continue

                    updatedScans[market.symbol] = result

                    val existingSignals = (signalsState.value as? UiState.Success)?.data.orEmpty()
                    val isActionableCandidate = result.direction != SignalDirection.WAIT
                    val canPersistActionable = isActionableCandidate &&
                        SignalEngine.canEmitSignal(
                            candidate = result,
                            existingSignals = existingSignals,
                            nowMs = result.timestampMs
                        )
                    val canPersistWait = !isActionableCandidate && manual && result.score.total >= 50

                    if ((canPersistActionable || canPersistWait) && emittedDedupKeys.add(result.dedupKey)) {
                        // Freeze immutable snapshot with unique ID, originalEntry, entryZone, SL, TP1-TP3 & strategyVersion
                        val signalDoc = SignalEngine.createConfirmedSnapshot(
                            scan = result,
                            userId = currentUserId,
                            createdAtEpochMs = result.timestampMs
                        )
                        val saveRes = repository.saveSignal(signalDoc)
                        if (saveRes.isSuccess) {
                            maybeDispatchNewSignalAlert(result, prefs)
                        } else {
                            emittedDedupKeys.remove(result.dedupKey)
                        }
                    }
                }
                _liveScans.value = updatedScans
                _lastScanMs.value = System.currentTimeMillis()
                if (manual && activeMarkets.isEmpty()) {
                    _bannerMessage.value = if (preferences.value.language == AppLanguage.PT)
                        "Aguardando símbolos reais da API active_symbols..." else "Awaiting real symbols from active_symbols API..."
                }
            } finally {
                derivClient.setScanning(false)
                _isScanning.value = false
            }
        }
    }

    private fun startActiveSignalsMonitor() {
        tickMonitorJob?.cancel()
        tickMonitorJob = viewModelScope.launch {
            markets.collect { marketList ->
                val priceMap = marketList.mapNotNull { m -> m.lastPrice?.let { m.symbol to it } }.toMap()
                val activeSignals = (signalsState.value as? UiState.Success)?.data
                    ?.filter { it.statusEnum.isActionableActive }
                    .orEmpty()
                if (activeSignals.isEmpty()) return@collect

                val nowMs = System.currentTimeMillis()
                val prefs = preferences.value
                for (sig in activeSignals) {
                    val livePrice = priceMap[sig.symbol] ?: continue
                    val transition = SignalEngine.evaluateSignalLifecycleDetailed(sig, livePrice, nowMs) ?: continue
                    val nextStatus = transition.nextStatus
                    val transitionKey = "${sig.id}_${nextStatus.name}"
                    if (!notifiedStatusKeys.add(transitionKey)) continue

                    val updatedHistory = SignalEngine.appendStateHistory(sig.stateHistory, nextStatus, nowMs)
                    val missedReason = if (nextStatus == SignalStatus.MISSED_ENTRY) {
                        "${transition.reasonEn} | ${transition.reasonPt}"
                    } else null
                    val invReason = if (nextStatus == SignalStatus.CANCELLED) {
                        "${transition.reasonEn} | ${transition.reasonPt}"
                    } else null

                    val res = repository.updateSignalStatus(
                        userId = currentUserId,
                        signalId = sig.id,
                        newStatus = nextStatus,
                        newStateHistory = updatedHistory,
                        missedEntryReason = missedReason,
                        invalidationReason = invReason,
                        isProvisional = if (nextStatus == SignalStatus.CONFIRMED) false else null
                    )
                    if (res.isSuccess && prefs.notifyTargetsSl) {
                        val titlePt = "${sig.marketName} • ${nextStatus.name}"
                        val titleEn = "${sig.marketName} • ${nextStatus.name}"
                        val priceFmt = String.format(Locale.US, "%.4f", livePrice)
                        val origFmt = String.format(Locale.US, "%.4f", sig.immutableEntry)
                        val bodyPt = if (transition.reasonPt.isNotBlank()) {
                            "${transition.reasonPt} (Live: $priceFmt | Entrada fixa: $origFmt)"
                        } else {
                            "Sinal ${sig.direction} (${sig.timeframe}) live $priceFmt -> ${nextStatus.name} (Entrada fixa: $origFmt)."
                        }
                        val bodyEn = if (transition.reasonEn.isNotBlank()) {
                            "${transition.reasonEn} (Live: $priceFmt | Fixed entry: $origFmt)"
                        } else {
                            "${sig.direction} signal (${sig.timeframe}) live $priceFmt -> ${nextStatus.name} (Fixed entry: $origFmt)."
                        }
                        repository.saveNotification(
                            AppNotification(
                                userId = currentUserId,
                                eventType = nextStatus.name,
                                symbol = sig.symbol,
                                titlePt = titlePt,
                                titleEn = titleEn,
                                bodyPt = bodyPt,
                                bodyEn = bodyEn
                            )
                        )
                        val usePt = prefs.language == AppLanguage.PT
                        SignalNotificationHelper.showAlert(
                            context = appContext,
                            id = transitionKey.hashCode(),
                            title = if (usePt) titlePt else titleEn,
                            body = if (usePt) bodyPt else bodyEn,
                            soundEnabled = prefs.soundEnabled,
                            vibrationEnabled = prefs.vibrationEnabled,
                            quietHoursEnabled = prefs.quietHoursEnabled,
                            quietStartHour = prefs.quietStartHour,
                            quietEndHour = prefs.quietEndHour
                        )
                    }
                }

                // Also evaluate open virtual demo trades against live prices for SL/TP hits
                val openDemos = (demoTradesState.value as? UiState.Success)?.data
                    ?.filter { it.isOpen }
                    .orEmpty()
                for (demo in openDemos) {
                    val livePrice = priceMap[demo.symbol] ?: continue
                    val isBuy = demo.directionEnum == SignalDirection.BUY
                    val hitSl = demo.stopLoss > 0 && (if (isBuy) livePrice <= demo.stopLoss else livePrice >= demo.stopLoss)
                    val hitTp = demo.takeProfit > 0 && (if (isBuy) livePrice >= demo.takeProfit else livePrice <= demo.takeProfit)
                    if (hitSl || hitTp) {
                        val demoKey = "demo_${demo.id}"
                        if (notifiedStatusKeys.add(demoKey)) {
                            val diff = if (isBuy) (livePrice - demo.entryPrice) else (demo.entryPrice - livePrice)
                            val pnl = diff * demo.lotSize * demo.contractValue
                            repository.closeDemoTrade(
                                userId = currentUserId,
                                tradeId = demo.id,
                                exitPrice = livePrice,
                                realizedPnl = pnl,
                                status = if (hitSl) "SL_HIT" else "TP_HIT"
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun maybeDispatchNewSignalAlert(result: LiveScanResult, prefs: LocalPreferences) {
        val isWait = result.direction == SignalDirection.WAIT
        if (isWait && !prefs.notifyWaitChanges) return
        if (!isWait && !prefs.notifyBuySell) return
        if (!isWait && result.score.total < prefs.alertQualityThreshold) return

        val titlePt = "NOVO ${result.direction.name} • ${result.marketName}"
        val titleEn = "NEW ${result.direction.name} • ${result.marketName}"
        val entryFmt = String.format(Locale.US, "%.4f", result.entry)
        val bodyPt = "${result.timeframe} | Entrada: $entryFmt | Qualidade: ${result.score.total}/100"
        val bodyEn = "${result.timeframe} | Entry: $entryFmt | Quality: ${result.score.total}/100"

        repository.saveNotification(
            AppNotification(
                userId = currentUserId,
                eventType = "NEW_${result.direction.name}",
                symbol = result.symbol,
                titlePt = titlePt,
                titleEn = titleEn,
                bodyPt = bodyPt,
                bodyEn = bodyEn
            )
        )
        val usePt = prefs.language == AppLanguage.PT
        SignalNotificationHelper.showAlert(
            context = appContext,
            id = result.dedupKey.hashCode(),
            title = if (usePt) titlePt else titleEn,
            body = if (usePt) bodyPt else bodyEn,
            soundEnabled = prefs.soundEnabled,
            vibrationEnabled = prefs.vibrationEnabled,
            quietHoursEnabled = prefs.quietHoursEnabled,
            quietStartHour = prefs.quietStartHour,
            quietEndHour = prefs.quietEndHour
        )
    }

    fun invalidateSignal(
        signalId: String,
        reasonPt: String = "Cancelado manualmente pelo usuário.",
        reasonEn: String = "Manually cancelled by user."
    ) {
        viewModelScope.launch {
            val sig = (signalsState.value as? UiState.Success)?.data?.firstOrNull { it.id == signalId }
            val cancelled = if (sig != null) {
                SignalEngine.cancelSignalPreservingEntry(sig, reasonPt, reasonEn, System.currentTimeMillis())
            } else null
            val updatedHist = cancelled?.stateHistory
                ?: SignalEngine.appendStateHistory("", SignalStatus.CANCELLED, System.currentTimeMillis())
            val reason = cancelled?.invalidationReason ?: "$reasonEn | $reasonPt"
            repository.updateSignalStatus(
                userId = currentUserId,
                signalId = signalId,
                newStatus = SignalStatus.CANCELLED,
                newStateHistory = updatedHist,
                invalidationReason = reason
            )
        }
    }

    // --- Backtesting Engine ---

    fun runBacktest(symbol: String, timeframe: Timeframe, spread: Double, slippage: Double) {
        viewModelScope.launch {
            _backtestState.value = UiState.Loading
            var candles = derivClient.getCandles(symbol, timeframe)
            if (candles.size < 60) {
                derivClient.requestCandles(symbol, timeframe, 300)
                delay(1800L)
                candles = derivClient.getCandles(symbol, timeframe)
            }
            val result = withContext(Dispatchers.Default) {
                BacktestEngine.runWalkForwardBacktest(
                    symbol = symbol,
                    timeframe = timeframe,
                    candles = candles,
                    spread = spread,
                    slippage = slippage
                )
            }
            _backtestState.value = UiState.Success(result)
        }
    }

    // --- Virtual Demo Trading Simulator (Strictly Isolated) ---

    fun openDemoTrade(
        market: DiscoveredMarket,
        direction: SignalDirection,
        lotSize: Double,
        slPoints: Double,
        tpPoints: Double
    ) {
        val livePrice = market.lastPrice ?: run {
            _bannerMessage.value = if (preferences.value.language == AppLanguage.PT)
                "Aguardando preço real da Deriv para simular." else "Awaiting live Deriv price to simulate."
            return
        }
        if (direction == SignalDirection.WAIT) return
        val sl = if (direction == SignalDirection.BUY) (livePrice - slPoints).coerceAtLeast(0.0) else livePrice + slPoints
        val tp = if (direction == SignalDirection.BUY) livePrice + tpPoints else (livePrice - tpPoints).coerceAtLeast(0.0)

        viewModelScope.launch {
            val res = repository.openDemoTrade(
                DemoTrade(
                    userId = currentUserId,
                    symbol = market.symbol,
                    marketName = market.displayName,
                    direction = direction.name,
                    entryPrice = livePrice,
                    stopLoss = sl,
                    takeProfit = tp,
                    lotSize = lotSize.coerceAtLeast(market.minLot),
                    contractValue = market.contractValuePerPoint
                )
            )
            _bannerMessage.value = if (res.isSuccess) {
                if (preferences.value.language == AppLanguage.PT) "Posição DEMO virtual aberta." else "Virtual DEMO position opened."
            } else {
                res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun closeDemoTrade(trade: DemoTrade) {
        val market = markets.value.firstOrNull { it.symbol == trade.symbol }
        val livePrice = market?.lastPrice ?: trade.entryPrice
        val isBuy = trade.directionEnum == SignalDirection.BUY
        val diff = if (isBuy) (livePrice - trade.entryPrice) else (trade.entryPrice - livePrice)
        val pnl = diff * trade.lotSize * trade.contractValue
        viewModelScope.launch {
            repository.closeDemoTrade(currentUserId, trade.id, livePrice, pnl, "CLOSED")
        }
    }

    // --- Notifications ---

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(currentUserId, notificationId)
        }
    }

    fun markAllNotificationsRead(ids: List<String>) {
        viewModelScope.launch {
            repository.markAllNotificationsRead(currentUserId, ids)
        }
    }

    // --- Screenshot AI ---

    fun onScreenshotPicked(uri: Uri) {
        viewModelScope.launch {
            try {
                val bmp = screenshotAi.loadScaledBitmap(appContext, uri)
                _selectedBitmap.value = bmp
                _screenshotAiState.value = UiState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _screenshotAiState.value = UiState.Error(e.localizedMessage ?: "Failed to load image.")
            }
        }
    }

    fun analyzeSelectedScreenshot() {
        val bmp = _selectedBitmap.value ?: return
        viewModelScope.launch {
            _screenshotAiState.value = UiState.Loading
            val res = screenshotAi.analyzeChartScreenshot(
                bitmap = bmp,
                userId = currentUserId,
                liveMarkets = markets.value,
                liveScans = _liveScans.value
            )
            if (res.isSuccess) {
                val analysis = res.getOrThrow()
                repository.saveScreenshotAnalysis(analysis)
                _screenshotAiState.value = UiState.Success(analysis)
            } else {
                _screenshotAiState.value = UiState.Error(
                    res.exceptionOrNull()?.localizedMessage ?: "Gemini Vision analysis failed."
                )
            }
        }
    }

    // --- Super Admin ---

    fun startAdminMonitoring() {
        if (!isVerifiedAdmin) return
        adminListenersJob?.cancel()
        adminListenersJob = viewModelScope.launch {
            launch {
                _adminUsers.value = UiState.Loading
                repository.observeAllUsers(currentUserId)
                    .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
                    .catch { emit(unwrapStreamError("admin_users", it)) }
                    .collect { _adminUsers.value = it }
            }
            launch {
                _adminSignals.value = UiState.Loading
                repository.observeAllSignalsAdmin(currentUserId)
                    .map<List<TradingSignal>, UiState<List<TradingSignal>>> { UiState.Success(it) }
                    .catch { emit(unwrapStreamError("admin_signals", it)) }
                    .collect { _adminSignals.value = it }
            }
            launch {
                _adminAuditLogs.value = UiState.Loading
                repository.observeAuditLogs(currentUserId)
                    .map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
                    .catch { emit(unwrapStreamError("audit_logs", it)) }
                    .collect { _adminAuditLogs.value = it }
            }
        }
    }

    fun adminToggleUserActive(targetUserId: String, active: Boolean) {
        if (!isVerifiedAdmin) return
        viewModelScope.launch {
            val res = repository.adminSetUserActive(targetUserId, active)
            if (res.isFailure) {
                _bannerMessage.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun adminToggleMarket(market: DiscoveredMarket, enabled: Boolean) {
        if (!isVerifiedAdmin) return
        viewModelScope.launch {
            derivClient.setMarketEnabled(market.symbol, enabled)
            repository.adminUpsertMarket(
                symbol = market.symbol,
                displayName = market.displayName,
                provider = market.provider,
                enabled = enabled,
                minStake = market.minStake,
                pipSize = market.pipSize
            )
        }
    }

    fun adminSaveGlobalConfig(intervalSec: Int, minConf: Int, autoScan: Boolean, maintenance: Boolean) {
        if (!isVerifiedAdmin) return
        viewModelScope.launch {
            val res = repository.adminSaveAppConfig(intervalSec, minConf, autoScan, maintenance)
            _bannerMessage.value = if (res.isSuccess) {
                if (preferences.value.language == AppLanguage.PT) "Configuração global atualizada." else "Global config updated."
            } else {
                res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        scannerJob?.cancel()
        tickMonitorJob?.cancel()
        adminListenersJob?.cancel()
        derivClient.disconnect()
    }
}
