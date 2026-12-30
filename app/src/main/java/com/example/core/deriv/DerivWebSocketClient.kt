package com.example.core.deriv

import android.util.Log
import com.example.app.AppConfigConstants
import com.example.core.data.Candle
import com.example.core.data.ConnectionStatus
import com.example.core.data.DerivDiagnostics
import com.example.core.data.DiscoveredMarket
import com.example.core.data.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.random.Random

private const val TAG = "DerivWS"
private const val CONNECT_TIMEOUT_MS = 15_000L
private const val HEARTBEAT_INTERVAL_MS = 25_000L
private const val HEARTBEAT_STALE_MS = 65_000L
private const val DEFAULT_SEND_DELAY_MS = 280L
private const val RATE_LIMIT_SEND_DELAY_MS = 950L

class DerivWebSocketClient(
    val wsUrl: String = AppConfigConstants.DERIV_WS_URL
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var connectTimeoutJob: Job? = null
    private var heartbeatJob: Job? = null
    private var sendQueueJob: Job? = null
    private var sendChannel = Channel<JSONObject>(capacity = 256)

    @Volatile
    private var isShutDown = false
    @Volatile
    private var reconnectAttempt = 0
    private val sendDelayMs = AtomicLong(DEFAULT_SEND_DELAY_MS)
    private val lastServerResponseMs = AtomicLong(0L)
    // Reserve req_id = 1 strictly for the initial active_symbols request on open.
    private val reqCounter = AtomicInteger(2)

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastHeartbeatMs = MutableStateFlow<Long?>(null)
    val lastHeartbeatMs: StateFlow<Long?> = _lastHeartbeatMs.asStateFlow()

    private val _lastLatencyMs = MutableStateFlow<Long?>(null)
    val lastLatencyMs: StateFlow<Long?> = _lastLatencyMs.asStateFlow()

    private val _lastTickEpochMs = MutableStateFlow<Long?>(null)
    val lastTickEpochMs: StateFlow<Long?> = _lastTickEpochMs.asStateFlow()

    // Strictly populated from active_symbols returned by the live API — never fabricated or pre-assumed.
    private val _markets = MutableStateFlow<List<DiscoveredMarket>>(emptyList())
    val markets: StateFlow<List<DiscoveredMarket>> = _markets.asStateFlow()

    // Map of "symbol|TF" -> list of validated OHLC candles
    private val _candlesMap = MutableStateFlow<Map<String, List<Candle>>>(emptyMap())
    val candlesMap: StateFlow<Map<String, List<Candle>>> = _candlesMap.asStateFlow()

    private val _diagnostics = MutableStateFlow(
        DerivDiagnostics(
            status = ConnectionStatus.DISCONNECTED,
            endpoint = wsUrl
        )
    )
    val diagnostics: StateFlow<DerivDiagnostics> = _diagnostics.asStateFlow()

    private val pendingHistoryKeys = mutableMapOf<Int, Pair<String, Timeframe>>()
    private val inFlightHistoryKeys = mutableSetOf<String>()
    private val requestSentEpochMs = mutableMapOf<Int, Long>()
    private val subscribedTickSymbols = Collections.synchronizedSet(mutableSetOf<String>())
    private val pendingTickSymbols = mutableMapOf<Int, String>()
    private val subscriptionIds = mutableMapOf<String, String>()
    private val liveTickSymbols = Collections.synchronizedSet(mutableSetOf<String>())

    fun connect() {
        isShutDown = false
        val status = _connectionStatus.value
        if (status == ConnectionStatus.CONNECTED ||
            status == ConnectionStatus.SCANNING ||
            status == ConnectionStatus.CONNECTING
        ) return
        openSocket(isReconnect = false)
    }

    fun reconnectNow() {
        reconnectJob?.cancel()
        reconnectAttempt = 0
        isShutDown = false
        cleanupSocket(sendForgetAll = true, reason = "Manual reconnect")
        openSocket(isReconnect = true)
    }

    fun setScanning(active: Boolean) {
        val current = _connectionStatus.value
        if (active && current == ConnectionStatus.CONNECTED) {
            updateStatus(ConnectionStatus.SCANNING)
        } else if (!active && current == ConnectionStatus.SCANNING) {
            updateStatus(ConnectionStatus.CONNECTED)
        }
    }

    private fun openSocket(isReconnect: Boolean) {
        if (isShutDown) return
        connectTimeoutJob?.cancel()
        heartbeatJob?.cancel()
        resetSendQueue()
        clearTrackingState()
        resetLiveTickFlags()

        updateStatus(if (isReconnect) ConnectionStatus.RECONNECTING else ConnectionStatus.CONNECTING)
        _lastError.value = null
        syncDiagnostics()

        val request = try {
            Request.Builder().url(wsUrl).build()
        } catch (e: Exception) {
            val msg = "Invalid Deriv WebSocket URL: ${e.message ?: wsUrl}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            updateStatus(ConnectionStatus.ERROR)
            return
        }

        val previous = webSocket
        webSocket = null
        previous?.cancel()

        Log.d(TAG, "Opening public Deriv WebSocket (no auth): $wsUrl (reconnect=$isReconnect, attempt=$reconnectAttempt)")
        val created = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== this@DerivWebSocketClient.webSocket) return
                connectTimeoutJob?.cancel()
                reconnectAttempt = 0
                sendDelayMs.set(DEFAULT_SEND_DELAY_MS)
                val now = System.currentTimeMillis()
                lastServerResponseMs.set(now)
                _lastHeartbeatMs.value = now
                _lastError.value = null
                Log.d(TAG, "Connected to Deriv public WS (HTTP ${response.code}): $wsUrl")
                updateStatus(ConnectionStatus.CONNECTED)
                startSendQueueConsumer()
                startHeartbeatLoop()
                requestActiveSymbols()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== this@DerivWebSocketClient.webSocket) return
                val now = System.currentTimeMillis()
                lastServerResponseMs.set(now)
                _lastHeartbeatMs.value = now
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== this@DerivWebSocketClient.webSocket) return
                connectTimeoutJob?.cancel()
                heartbeatJob?.cancel()
                val httpPart = response?.let { "HTTP ${it.code} ${it.message}".trim() }
                val detail = listOfNotNull(httpPart, t.message).joinToString(" • ").ifBlank {
                    "WebSocket connection failed"
                }
                Log.e(TAG, "Deriv WS onFailure: $detail", t)
                _lastError.value = detail
                clearTrackingState()
                resetLiveTickFlags()
                updateStatus(ConnectionStatus.ERROR)
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== this@DerivWebSocketClient.webSocket) return
                connectTimeoutJob?.cancel()
                heartbeatJob?.cancel()
                Log.d(TAG, "Deriv WS onClosed: code=$code reason=$reason")
                clearTrackingState()
                resetLiveTickFlags()
                if (!isShutDown) {
                    if (code != 1000 && reason.isNotBlank()) {
                        _lastError.value = "Closed ($code): $reason"
                    }
                    updateStatus(ConnectionStatus.DISCONNECTED)
                    scheduleReconnect()
                }
            }
        })
        webSocket = created

        // Connection handshake timeout detection
        connectTimeoutJob = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            val status = _connectionStatus.value
            if (!isShutDown && webSocket === created &&
                (status == ConnectionStatus.CONNECTING || status == ConnectionStatus.RECONNECTING)
            ) {
                val msg = "Connection timeout after ${CONNECT_TIMEOUT_MS / 1000}s waiting for $wsUrl"
                Log.e(TAG, msg)
                _lastError.value = msg
                created.cancel()
                if (webSocket === created) webSocket = null
                updateStatus(ConnectionStatus.ERROR)
                scheduleReconnect()
            }
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !isShutDown) {
                delay(HEARTBEAT_INTERVAL_MS)
                val status = _connectionStatus.value
                if (status != ConnectionStatus.CONNECTED && status != ConnectionStatus.SCANNING) continue

                val lastMs = lastServerResponseMs.get()
                if (lastMs > 0L && System.currentTimeMillis() - lastMs > HEARTBEAT_STALE_MS) {
                    val msg = "Heartbeat timeout: no response from Deriv server for >${HEARTBEAT_STALE_MS / 1000}s"
                    Log.e(TAG, msg)
                    _lastError.value = msg
                    cleanupSocket(sendForgetAll = false, reason = "Heartbeat timeout")
                    updateStatus(ConnectionStatus.ERROR)
                    scheduleReconnect()
                    break
                }
                sendPing()
            }
        }
    }

    private fun resetSendQueue() {
        sendQueueJob?.cancel()
        sendChannel.close()
        sendChannel = Channel(capacity = 256)
    }

    private fun startSendQueueConsumer() {
        sendQueueJob?.cancel()
        val channel = sendChannel
        sendQueueJob = scope.launch {
            for (payload in channel) {
                if (isShutDown) break
                val ws = webSocket ?: break
                sendRaw(ws, payload)
                delay(sendDelayMs.get())
            }
        }
    }

    private fun enqueueJson(payload: JSONObject): Boolean {
        if (isShutDown || webSocket == null) return false
        return sendChannel.trySend(payload).isSuccess
    }

    private fun sendRaw(ws: WebSocket, payload: JSONObject): Boolean {
        return try {
            ws.send(payload.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed sending WS frame: ${e.message}")
            false
        }
    }

    private fun scheduleReconnect() {
        if (isShutDown) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempt++
            val expMs = min(30_000L, 1_500L * (1L shl min(reconnectAttempt, 4)))
            val jitterMs = Random.nextLong(0L, 600L)
            val backoffMs = expMs + jitterMs
            Log.d(TAG, "Scheduling Deriv WS reconnect #$reconnectAttempt in ${backoffMs}ms")
            syncDiagnostics()
            delay(backoffMs)
            if (!isShutDown) {
                openSocket(isReconnect = true)
            }
        }
    }

    private fun sendPing() {
        val ws = webSocket ?: return
        val id = reqCounter.getAndIncrement()
        synchronized(requestSentEpochMs) {
            requestSentEpochMs[id] = System.currentTimeMillis()
        }
        val req = JSONObject()
            .put("ping", 1)
            .put("req_id", id)
        sendRaw(ws, req)
    }

    fun requestActiveSymbols() {
        val ws = webSocket ?: return
        synchronized(requestSentEpochMs) {
            requestSentEpochMs[1] = System.currentTimeMillis()
        }
        val req = buildActiveSymbolsRequest()
        Log.d(TAG, "Sending active_symbols discovery: $req")
        sendRaw(ws, req)
    }

    fun requestCandles(symbol: String, timeframe: Timeframe, count: Int = 220) {
        if (symbol.isBlank()) return
        val key = candleKey(symbol, timeframe)
        synchronized(inFlightHistoryKeys) {
            if (!inFlightHistoryKeys.add(key)) return
        }
        val id = reqCounter.getAndIncrement()
        synchronized(pendingHistoryKeys) {
            pendingHistoryKeys[id] = symbol to timeframe
        }
        synchronized(requestSentEpochMs) {
            requestSentEpochMs[id] = System.currentTimeMillis()
        }
        val req = JSONObject()
            .put("ticks_history", symbol)
            .put("adjust_start_time", 1)
            .put("count", count.coerceIn(50, 500))
            .put("end", "latest")
            .put("granularity", timeframe.granularitySeconds)
            .put("style", "candles")
            .put("req_id", id)
        if (!enqueueJson(req)) {
            synchronized(inFlightHistoryKeys) { inFlightHistoryKeys.remove(key) }
            synchronized(pendingHistoryKeys) { pendingHistoryKeys.remove(id) }
            synchronized(requestSentEpochMs) { requestSentEpochMs.remove(id) }
        }
    }

    fun subscribeTicks(symbol: String) {
        if (symbol.isBlank()) return
        if (!subscribedTickSymbols.add(symbol)) return
        val id = reqCounter.getAndIncrement()
        synchronized(pendingTickSymbols) {
            pendingTickSymbols[id] = symbol
        }
        synchronized(requestSentEpochMs) {
            requestSentEpochMs[id] = System.currentTimeMillis()
        }
        val req = buildTickSubscribeRequest(symbol, id)
        if (!enqueueJson(req)) {
            subscribedTickSymbols.remove(symbol)
            synchronized(pendingTickSymbols) { pendingTickSymbols.remove(id) }
            synchronized(requestSentEpochMs) { requestSentEpochMs.remove(id) }
        }
    }

    fun unsubscribeTicks(symbol: String) {
        subscribedTickSymbols.remove(symbol)
        liveTickSymbols.remove(symbol)
        val subId = synchronized(subscriptionIds) { subscriptionIds.remove(symbol) }
        if (subId != null) {
            val req = JSONObject()
                .put("forget", subId)
                .put("req_id", reqCounter.getAndIncrement())
            enqueueJson(req)
        }
        _markets.update { list ->
            list.map { if (it.symbol == symbol) it.copy(receivingLiveTicks = false) else it }
        }
        syncDiagnostics()
    }

    fun setMarketEnabled(symbol: String, enabled: Boolean) {
        _markets.update { list ->
            list.map { if (it.symbol == symbol) it.copy(enabled = enabled) else it }
        }
        if (enabled) {
            val market = _markets.value.firstOrNull { it.symbol == symbol }
            if (market != null && market.available && market.marketOpen) {
                subscribeTicks(symbol)
                requestCandles(symbol, Timeframe.M15, 220)
            }
        } else {
            unsubscribeTicks(symbol)
        }
    }

    fun getCandles(symbol: String, timeframe: Timeframe): List<Candle> =
        _candlesMap.value[candleKey(symbol, timeframe)].orEmpty()

    fun getCandlesByTimeframe(symbol: String): Map<Timeframe, List<Candle>> =
        Timeframe.entries.associateWith { tf -> getCandles(symbol, tf) }

    fun isSymbolStale(symbol: String, maxAgeMs: Long = 120_000L): Boolean {
        val market = _markets.value.firstOrNull { it.symbol == symbol } ?: return true
        if (!market.available || !market.marketOpen || !market.receivingLiveTicks) return true
        return !market.isDataFresh(System.currentTimeMillis(), maxAgeMs)
    }

    fun getDataQualityScore(symbol: String): Int {
        val market = _markets.value.firstOrNull { it.symbol == symbol } ?: return 0
        if (!market.available || !market.marketOpen) return 0
        var score = 0
        if (market.receivingLiveTicks) {
            if (market.isDataFresh(System.currentTimeMillis(), 30_000L)) score += 35
            else if (market.isDataFresh(System.currentTimeMillis(), 120_000L)) score += 20
        }
        val loadedTfs = Timeframe.entries.count { tf -> getCandles(symbol, tf).size >= 35 }
        score += (loadedTfs * 10).coerceAtMost(60)
        val status = _connectionStatus.value
        if (status == ConnectionStatus.CONNECTED || status == ConnectionStatus.SCANNING) score += 5
        return score.coerceIn(0, 100)
    }

    internal fun parseMessageForTest(raw: String) = handleMessage(raw)

    private fun handleMessage(raw: String) {
        try {
            val json = JSONObject(raw)
            val reqId = json.optInt("req_id", -1)
            if (reqId > 0) {
                val sentAt = synchronized(requestSentEpochMs) { requestSentEpochMs.remove(reqId) }
                if (sentAt != null) {
                    _lastLatencyMs.value = (System.currentTimeMillis() - sentAt).coerceAtLeast(0L)
                }
            }

            if (json.has("error")) {
                handleApiError(json, reqId)
                return
            }

            when (json.optString("msg_type")) {
                "active_symbols" -> parseActiveSymbols(json.optJSONArray("active_symbols"))
                "candles" -> parseCandles(json, reqId)
                "tick" -> parseTick(json, reqId)
                "ping" -> {
                    Log.v(TAG, "Heartbeat pong received")
                    syncDiagnostics()
                }
                "forget", "forget_all" -> Log.v(TAG, "Subscription cleanup confirmed: ${json.optString("msg_type")}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed Deriv message ignored: ${e.message}")
        }
    }

    private fun handleApiError(json: JSONObject, reqId: Int) {
        val errObj = json.optJSONObject("error")
        val code = errObj?.optString("code").orEmpty()
        val message = errObj?.optString("message").orEmpty().ifBlank { "Unknown Deriv API error" }
        val formatted = if (code.isNotBlank()) "[$code] $message" else message

        val failedHistory = synchronized(pendingHistoryKeys) { pendingHistoryKeys.remove(reqId) }
        if (failedHistory != null) {
            synchronized(inFlightHistoryKeys) {
                inFlightHistoryKeys.remove(candleKey(failedHistory.first, failedHistory.second))
            }
        }
        val failedTickSymbol = synchronized(pendingTickSymbols) { pendingTickSymbols.remove(reqId) }
        if (failedTickSymbol != null) {
            subscribedTickSymbols.remove(failedTickSymbol)
        }

        val echoSymbol = json.optJSONObject("echo_req")?.let { echo ->
            echo.optString("ticks_history").ifBlank { echo.optString("ticks") }
        }.orEmpty()
        val targetSymbol = failedHistory?.first ?: failedTickSymbol ?: echoSymbol

        if (code.contains("RateLimit", ignoreCase = true) || message.contains("rate limit", ignoreCase = true)) {
            sendDelayMs.set(RATE_LIMIT_SEND_DELAY_MS)
            Log.w(TAG, "Rate limit detected ($formatted) — throttling outbound queue to ${RATE_LIMIT_SEND_DELAY_MS}ms")
        } else if (targetSymbol.isNotBlank()) {
            markMarketUnavailable(targetSymbol, formatted)
        }

        val fullError = if (targetSymbol.isNotBlank()) "$targetSymbol: $formatted" else formatted
        Log.e(TAG, "Deriv API error (req_id=$reqId): $fullError")
        _lastError.value = fullError
        syncDiagnostics()
    }

    private fun parseActiveSymbols(array: JSONArray?) {
        if (array == null || array.length() == 0) {
            val msg = "active_symbols returned empty list from Deriv API"
            Log.w(TAG, msg)
            _lastError.value = msg
            _markets.value = emptyList()
            syncDiagnostics()
            return
        }

        val currentEnabled = _markets.value.associate { it.symbol to it.enabled }
        val existingLiveState = _markets.value.associateBy { it.symbol }
        val discoveredList = mutableListOf<DiscoveredMarket>()
        val seenSymbols = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            // Deriv v1 public endpoint returns "underlying_symbol" & "underlying_symbol_name" & "pip_size";
            // fall back cleanly to legacy v3 names ("symbol", "display_name", "pip").
            val symbol = obj.optString("underlying_symbol")
                .ifBlank { obj.optString("symbol") }
                .trim()
            if (symbol.isBlank() || !seenSymbols.add(symbol)) continue

            val spec = AppConfigConstants.findSpec(symbol)
            val display = obj.optString("underlying_symbol_name")
                .ifBlank { obj.optString("display_name") }
                .ifBlank { spec?.displayName ?: symbol }
            val marketType = obj.optString("market_display_name")
                .ifBlank { obj.optString("market") }
                .ifBlank { spec?.category ?: "Market" }
            val submarket = obj.optString("submarket_display_name")
                .ifBlank { obj.optString("submarket") }
                .ifBlank { marketType }

            val isOpen = obj.optInt("exchange_is_open", 0) == 1
            val suspended = obj.optInt("is_trading_suspended", 0) == 1
            val rawPipSize = obj.optDouble("pip_size", Double.NaN)
                .takeIf { it.isFinite() && it > 0.0 }
                ?: obj.optDouble("pip", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                ?: spec?.defaultPipSize
                ?: 0.01

            val previous = existingLiveState[symbol]
            val enabled = currentEnabled[symbol] ?: true

            discoveredList.add(
                DiscoveredMarket(
                    symbol = symbol,
                    displayName = display,
                    marketType = marketType,
                    submarket = submarket,
                    provider = "Deriv Public WS v1",
                    available = !suspended,
                    marketOpen = isOpen && !suspended,
                    enabled = enabled,
                    pipSize = rawPipSize,
                    minStake = spec?.defaultMinStake ?: 0.35,
                    minLot = spec?.defaultMinLot ?: 0.01,
                    contractValuePerPoint = spec?.contractValuePerPoint ?: 1.0,
                    lastPrice = previous?.lastPrice,
                    previousPrice = previous?.previousPrice,
                    lastTickEpochMs = previous?.lastTickEpochMs,
                    receivingLiveTicks = previous?.receivingLiveTicks ?: false,
                    unavailableReason = when {
                        suspended -> "Trading suspended on Deriv"
                        !isOpen -> spec?.fallbackNote ?: "Market closed on Deriv"
                        else -> null
                    }
                )
            )
        }

        val sorted = discoveredList.sortedWith(
            compareBy<DiscoveredMarket>(
                { market ->
                    val idx = AppConfigConstants.PREFERRED_SYMBOL_ORDER.indexOf(market.symbol)
                    if (idx >= 0) idx else Int.MAX_VALUE
                },
                { market -> if (market.available && market.marketOpen) 0 else 1 },
                { market -> market.displayName.lowercase() }
            )
        )

        _markets.value = sorted
        Log.d(TAG, "Discovered ${sorted.size} real symbols from Deriv active_symbols (${sorted.count { it.available && it.marketOpen }} open)")
        syncDiagnostics()

        // Rate-limit safe subscription: prioritize top open enabled markets (ticks first, then M15 candles, then other TFs).
        val autoBatch = sorted
            .filter { it.available && it.marketOpen && it.enabled }
            .take(AppConfigConstants.MAX_AUTO_SUBSCRIBED_MARKETS)

        autoBatch.forEach { market ->
            subscribeTicks(market.symbol)
        }
        autoBatch.forEach { market ->
            requestCandles(market.symbol, Timeframe.M15, 220)
        }
        // Load core 5 MTF timeframes (M5, M15, M30, H1, H4) for top 5 markets automatically; remaining load lazily during scan or selection.
        autoBatch.take(5).forEach { market ->
            listOf(Timeframe.M5, Timeframe.M30, Timeframe.H1, Timeframe.H4).forEach { tf ->
                requestCandles(market.symbol, tf, 160)
            }
        }
    }

    private fun parseCandles(json: JSONObject, reqId: Int) {
        val meta = synchronized(pendingHistoryKeys) { pendingHistoryKeys.remove(reqId) }
        val symbol = meta?.first ?: json.optJSONObject("echo_req")?.optString("ticks_history").orEmpty()
        val granularity = meta?.second?.granularitySeconds
            ?: json.optJSONObject("echo_req")?.optInt("granularity", 900) ?: 900
        val timeframe = meta?.second ?: Timeframe.entries.firstOrNull { it.granularitySeconds == granularity } ?: Timeframe.M15
        if (symbol.isBlank()) return

        val key = candleKey(symbol, timeframe)
        synchronized(inFlightHistoryKeys) { inFlightHistoryKeys.remove(key) }

        val candlesJson = json.optJSONArray("candles") ?: return
        val parsed = mutableListOf<Candle>()
        var lastEpoch = 0L
        for (i in 0 until candlesJson.length()) {
            val c = candlesJson.optJSONObject(i) ?: continue
            val epoch = c.optLong("epoch", 0L)
            val candle = Candle(
                epochSeconds = epoch,
                open = c.optDouble("open", Double.NaN),
                high = c.optDouble("high", Double.NaN),
                low = c.optDouble("low", Double.NaN),
                close = c.optDouble("close", Double.NaN)
            )
            if (candle.isValid && epoch >= lastEpoch) {
                parsed.add(candle)
                lastEpoch = epoch
            }
        }
        if (parsed.isEmpty()) return

        // Update candle history only — do NOT fabricate live tick status or lastTickEpochMs from historical candles.
        _candlesMap.update { current -> current + (key to parsed) }
    }

    private fun parseTick(json: JSONObject, reqId: Int) {
        val tick = json.optJSONObject("tick") ?: return
        val symbol = tick.optString("symbol").ifBlank {
            synchronized(pendingTickSymbols) { pendingTickSymbols[reqId].orEmpty() }
        }
        synchronized(pendingTickSymbols) { pendingTickSymbols.remove(reqId) }

        val quote = tick.optDouble("quote", Double.NaN)
        val epoch = tick.optLong("epoch", 0L)
        if (symbol.isBlank() || !quote.isFinite() || quote <= 0.0 || epoch <= 0L) return

        val subId = json.optJSONObject("subscription")?.optString("id")
            ?.ifBlank { tick.optString("id") }
        if (!subId.isNullOrBlank()) {
            synchronized(subscriptionIds) {
                subscriptionIds[symbol] = subId
            }
        }

        val nowMs = System.currentTimeMillis()
        liveTickSymbols.add(symbol)
        _lastTickEpochMs.value = nowMs

        _markets.update { list ->
            list.map { m ->
                if (m.symbol == symbol) {
                    m.copy(
                        previousPrice = m.lastPrice ?: quote,
                        lastPrice = quote,
                        lastTickEpochMs = nowMs,
                        receivingLiveTicks = true
                    )
                } else m
            }
        }

        // Patch the live candle in memory for each cached timeframe of this symbol
        _candlesMap.update { current ->
            val updated = current.toMutableMap()
            Timeframe.entries.forEach { tf ->
                val key = candleKey(symbol, tf)
                val list = updated[key] ?: return@forEach
                if (list.isEmpty()) return@forEach
                val bucketEpoch = (epoch / tf.granularitySeconds) * tf.granularitySeconds
                val last = list.last()
                val newList = if (bucketEpoch > last.epochSeconds) {
                    (list + Candle(bucketEpoch, quote, quote, quote, quote)).takeLast(250)
                } else {
                    val patched = last.copy(
                        high = maxOf(last.high, quote),
                        low = minOf(last.low, quote),
                        close = quote
                    )
                    list.dropLast(1) + patched
                }
                updated[key] = newList
            }
            updated
        }
        syncDiagnostics()
    }

    private fun markMarketUnavailable(symbol: String, reason: String) {
        liveTickSymbols.remove(symbol)
        _markets.update { list ->
            list.map { m ->
                if (m.symbol == symbol) {
                    m.copy(
                        available = false,
                        marketOpen = false,
                        receivingLiveTicks = false,
                        unavailableReason = reason
                    )
                } else m
            }
        }
        syncDiagnostics()
    }

    private fun resetLiveTickFlags() {
        liveTickSymbols.clear()
        _markets.update { list ->
            if (list.none { it.receivingLiveTicks }) list
            else list.map { it.copy(receivingLiveTicks = false) }
        }
    }

    private fun clearTrackingState() {
        subscribedTickSymbols.clear()
        liveTickSymbols.clear()
        synchronized(pendingTickSymbols) { pendingTickSymbols.clear() }
        synchronized(subscriptionIds) { subscriptionIds.clear() }
        synchronized(pendingHistoryKeys) { pendingHistoryKeys.clear() }
        synchronized(inFlightHistoryKeys) { inFlightHistoryKeys.clear() }
        synchronized(requestSentEpochMs) { requestSentEpochMs.clear() }
    }

    private fun cleanupSocket(sendForgetAll: Boolean, reason: String) {
        connectTimeoutJob?.cancel()
        heartbeatJob?.cancel()
        sendQueueJob?.cancel()
        val ws = webSocket
        webSocket = null
        if (ws != null) {
            if (sendForgetAll) {
                runCatching {
                    val forget = JSONObject()
                        .put("forget_all", "ticks")
                        .put("req_id", reqCounter.getAndIncrement())
                    ws.send(forget.toString())
                }
            }
            runCatching { ws.close(1000, reason) }
        }
        clearTrackingState()
        resetLiveTickFlags()
    }

    private fun updateStatus(status: ConnectionStatus) {
        _connectionStatus.value = status
        syncDiagnostics()
    }

    private fun syncDiagnostics() {
        _diagnostics.value = DerivDiagnostics(
            status = _connectionStatus.value,
            endpoint = wsUrl,
            discoveredMarketsCount = _markets.value.size,
            liveTickMarketsCount = liveTickSymbols.size,
            lastTickEpochMs = _lastTickEpochMs.value,
            lastErrorMessage = _lastError.value,
            lastLatencyMs = _lastLatencyMs.value,
            lastHeartbeatMs = _lastHeartbeatMs.value,
            reconnectAttempt = reconnectAttempt
        )
    }

    fun disconnect() {
        isShutDown = true
        reconnectJob?.cancel()
        cleanupSocket(sendForgetAll = true, reason = "User disconnect")
        sendChannel.close()
        updateStatus(ConnectionStatus.DISCONNECTED)
    }

    companion object {
        fun candleKey(symbol: String, timeframe: Timeframe): String = "$symbol|${timeframe.name}"

        fun buildActiveSymbolsRequest(): JSONObject =
            JSONObject()
                .put("active_symbols", "brief")
                .put("req_id", 1)

        fun buildTickSubscribeRequest(symbol: String, reqId: Int = 2): JSONObject =
            JSONObject()
                .put("ticks", symbol)
                .put("subscribe", 1)
                .put("req_id", reqId)
    }
}
