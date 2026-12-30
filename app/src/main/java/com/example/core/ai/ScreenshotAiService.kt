package com.example.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.core.data.DiscoveredMarket
import com.example.core.data.LiveScanResult
import com.example.core.data.ScreenshotAnalysis
import com.example.core.data.SignalDirection
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale

private const val TAG = "ScreenshotAi"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_DIMENSION_PX = 1280

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class ScreenshotAiService {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "detectedSymbol" to Schema.string(description = "Detected chart symbol e.g. R_75, Volatility 75, XAUUSD, Step Index, or UNKNOWN"),
            "timeframe" to Schema.string(description = "Detected chart timeframe e.g. M1, M5, M15, H1, H4, or UNKNOWN"),
            "direction" to Schema.enumeration(listOf("BUY", "SELL", "WAIT"), description = "Trading signal bias"),
            "confidenceScore" to Schema.integer(description = "Confidence score from 0 to 100"),
            "trendBias" to Schema.string(description = "Short trend summary"),
            "priceStructure" to Schema.string(description = "Market structure HH/HL, LH/LL, ranging, breakout or pullback"),
            "supportLevels" to Schema.string(description = "Visible support levels as comma-separated string"),
            "resistanceLevels" to Schema.string(description = "Visible resistance levels as comma-separated string"),
            "visibleIndicators" to Schema.string(description = "Visible indicators on chart such as EMA, RSI, MACD, Bollinger Bands"),
            "entryPrice" to Schema.double(description = "Suggested entry price or 0 if insufficient data"),
            "stopLoss" to Schema.double(description = "Suggested stop loss price or 0 if insufficient data"),
            "tp1" to Schema.double(description = "Suggested TP1 price or 0 if insufficient data"),
            "tp2" to Schema.double(description = "Suggested TP2 price or 0 if insufficient data"),
            "tp3" to Schema.double(description = "Suggested TP3 price or 0 if insufficient data"),
            "sufficientData" to Schema.boolean(description = "True only if price axis and structure are legible enough for exact levels"),
            "explanationPt" to Schema.string(description = "Clear institutional technical explanation in Portuguese"),
            "explanationEn" to Schema.string(description = "Clear institutional technical explanation in English")
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun loadScaledBitmap(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: throw IllegalArgumentException("Could not decode selected image.")

        val maxSide = maxOf(raw.width, raw.height)
        val scaled = if (maxSide > MAX_DIMENSION_PX) {
            val ratio = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
            Bitmap.createScaledBitmap(
                raw,
                (raw.width * ratio).toInt().coerceAtLeast(1),
                (raw.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            raw
        }

        // Re-encode safely as JPEG to guarantee compact inline payload well under 20MB.
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 84, out)
        val bytes = out.toByteArray()
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: scaled
    }

    suspend fun analyzeChartScreenshot(
        bitmap: Bitmap,
        userId: String,
        liveMarkets: List<DiscoveredMarket>,
        liveScans: Map<String, LiveScanResult>
    ): Result<ScreenshotAnalysis> {
        return try {
            val prompt = content {
                image(bitmap)
                text(
                    """
                    You are an institutional quantitative technical analyst examining a TradingView or Deriv chart screenshot.
                    Rules:
                    - Never fabricate prices if the price scale is cropped, blurry, or unreadable; set sufficientData=false and entryPrice/stopLoss/tp1/tp2/tp3=0 in that case.
                    - Identify chart symbol, timeframe, trend bias, HH/HL or LH/LL market structure, visible support/resistance zones, visible indicators, and candlestick patterns.
                    - Return BUY only for clearly confirmed bullish structure, SELL only for clearly confirmed bearish structure, otherwise WAIT.
                    - Provide concise professional explanations in both Portuguese (explanationPt) and English (explanationEn).
                    - Never promise guaranteed profit.
                    """.trimIndent()
                )
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini Vision returned an empty response."))
            }

            val obj = JSONObject(jsonString)
            val detectedSymbol = obj.optString("detectedSymbol", "UNKNOWN").ifBlank { "UNKNOWN" }
            val direction = SignalDirection.fromRaw(obj.optString("direction", "WAIT"))
            val liveComparison = buildLiveComparison(detectedSymbol, direction, liveMarkets, liveScans)

            val analysis = ScreenshotAnalysis(
                userId = userId,
                detectedSymbol = detectedSymbol,
                timeframe = obj.optString("timeframe", "UNKNOWN"),
                direction = direction.name,
                confidenceScore = obj.optInt("confidenceScore", 0).coerceIn(0, 100).toLong(),
                trendBias = obj.optString("trendBias", ""),
                priceStructure = obj.optString("priceStructure", ""),
                supportLevels = obj.optString("supportLevels", ""),
                resistanceLevels = obj.optString("resistanceLevels", ""),
                visibleIndicators = obj.optString("visibleIndicators", ""),
                entryPrice = obj.optDouble("entryPrice", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0,
                stopLoss = obj.optDouble("stopLoss", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0,
                tp1 = obj.optDouble("tp1", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0,
                tp2 = obj.optDouble("tp2", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0,
                tp3 = obj.optDouble("tp3", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0,
                explanationPt = obj.optString("explanationPt", ""),
                explanationEn = obj.optString("explanationEn", ""),
                sufficientData = obj.optBoolean("sufficientData", false),
                liveComparison = liveComparison
            )
            Result.success(analysis)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Screenshot analysis timed out", e)
            Result.failure(Exception("AI vision analysis timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Screenshot analysis failed", e)
            Result.failure(e)
        }
    }

    private fun buildLiveComparison(
        detectedSymbol: String,
        aiDirection: SignalDirection,
        liveMarkets: List<DiscoveredMarket>,
        liveScans: Map<String, LiveScanResult>
    ): String {
        val norm = detectedSymbol.lowercase(Locale.US)
        val matchedMarket = liveMarkets.firstOrNull { m ->
            norm.contains(m.symbol.lowercase(Locale.US)) ||
                norm.contains(m.displayName.lowercase(Locale.US).substringBefore(" (")) ||
                (norm.contains("gold") && m.symbol == "frxXAUUSD") ||
                (norm.contains("xau") && m.symbol == "frxXAUUSD") ||
                (norm.contains("75") && m.symbol == "R_75") ||
                (norm.contains("25") && m.symbol == "R_25") ||
                (norm.contains("step") && m.symbol == "stpRNG")
        } ?: return "No matching live Deriv instrument found for '$detectedSymbol'."

        val livePriceText = matchedMarket.lastPrice?.let { String.format(Locale.US, "%.4f", it) } ?: "N/A"
        val scan = liveScans[matchedMarket.symbol]
            ?: return "${matchedMarket.displayName}: Live price $livePriceText (scanner awaiting candles)."

        val aligned = if (scan.direction == aiDirection) "ALIGNED" else "DIVERGENT"
        return "${matchedMarket.displayName} | Live: $livePriceText | Engine: ${scan.direction.name} (${scan.score.total}/100) vs AI Vision: ${aiDirection.name} [$aligned]"
    }
}
