package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.analysis.TechnicalIndicators
import com.example.core.data.Candle
import com.example.core.data.LiveScanResult
import com.example.core.data.SignalDirection
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.ChartCrosshair
import com.example.ui.theme.ChartGridLine
import com.example.ui.theme.GoldBright
import com.example.ui.theme.IndicatorBollinger
import com.example.ui.theme.IndicatorEma20
import com.example.ui.theme.IndicatorEma200
import com.example.ui.theme.IndicatorEma50
import com.example.ui.theme.IndicatorEma9
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber
import java.util.Locale
import kotlin.math.abs

@Composable
fun InteractiveCandlestickChart(
    candles: List<Candle>,
    showEma: Boolean,
    showBollinger: Boolean,
    showLevels: Boolean,
    activeScan: LiveScanResult?,
    modifier: Modifier = Modifier
) {
    var visibleCount by remember { mutableIntStateOf(55) }
    var scrollOffset by remember { mutableFloatStateOf(0f) }
    var crosshairIndex by remember { mutableStateOf<Int?>(null) }

    val closes = remember(candles) { candles.map { it.close } }
    val ema9 = remember(closes) { TechnicalIndicators.calculateEmaSeries(closes, 9) }
    val ema20 = remember(closes) { TechnicalIndicators.calculateEmaSeries(closes, 20) }
    val ema50 = remember(closes) { TechnicalIndicators.calculateEmaSeries(closes, 50) }
    val ema200 = remember(closes) { TechnicalIndicators.calculateEmaSeries(closes, 200) }
    val bb = remember(closes) { TechnicalIndicators.calculateBollingerBands(closes) }

    val count = visibleCount.coerceIn(20, maxOf(20, candles.size))
    val maxScroll = (candles.size - count).coerceAtLeast(0)
    val startIdx = (maxScroll - scrollOffset.toInt()).coerceIn(0, maxScroll)
    val endIdx = (startIdx + count).coerceAtMost(candles.size)
    val visibleCandles = if (candles.isNotEmpty()) candles.subList(startIdx, endIdx) else emptyList()

    val inspectedCandle = crosshairIndex?.let { idx -> visibleCandles.getOrNull(idx) } ?: visibleCandles.lastOrNull()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MidnightNavy)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // OHLC Readout bar
        if (inspectedCandle != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OhlcTag("O", FormatUtils.price(inspectedCandle.open), TextSecondary)
                OhlcTag("H", FormatUtils.price(inspectedCandle.high), BuyGreen)
                OhlcTag("L", FormatUtils.price(inspectedCandle.low), SellRed)
                OhlcTag(
                    "C",
                    FormatUtils.price(inspectedCandle.close),
                    if (inspectedCandle.close >= inspectedCandle.open) BuyGreen else SellRed
                )
            }
        }

        // Main Candlestick Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .pointerInput(candles.size) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) {
                            visibleCount = (visibleCount / zoom).toInt().coerceIn(20, maxOf(25, candles.size))
                        }
                        if (abs(pan.x) > 0.5f) {
                            scrollOffset = (scrollOffset + pan.x / 12f).coerceIn(0f, maxScroll.toFloat())
                        }
                    }
                }
                .pointerInput(visibleCandles.size) {
                    detectDragGestures(
                        onDragEnd = { crosshairIndex = null },
                        onDragCancel = { crosshairIndex = null },
                        onDrag = { change, _ ->
                            if (visibleCandles.isNotEmpty() && size.width > 0) {
                                val chartWidth = size.width * 0.86f
                                val ratio = (change.position.x / chartWidth).coerceIn(0f, 0.999f)
                                crosshairIndex = (ratio * visibleCandles.size).toInt()
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (visibleCandles.isEmpty()) return@Canvas
                val chartW = size.width * 0.86f
                val chartH = size.height
                val topPad = 14f
                val bottomPad = 14f
                val usableH = chartH - topPad - bottomPad

                var minPrice = visibleCandles.minOf { it.low }
                var maxPrice = visibleCandles.maxOf { it.high }

                if (showLevels && activeScan != null && activeScan.direction != SignalDirection.WAIT) {
                    if (activeScan.stopLoss > 0) {
                        minPrice = minOf(minPrice, activeScan.stopLoss)
                        maxPrice = maxOf(maxPrice, activeScan.stopLoss)
                    }
                    if (activeScan.tp2 > 0) {
                        minPrice = minOf(minPrice, activeScan.tp2)
                        maxPrice = maxOf(maxPrice, activeScan.tp2)
                    }
                }

                val priceRange = (maxPrice - minPrice).coerceAtLeast(minPrice * 0.0005)
                fun yFor(price: Double): Float {
                    val norm = ((price - minPrice) / priceRange).toFloat()
                    return topPad + usableH * (1f - norm)
                }

                // Grid lines
                for (i in 0..4) {
                    val y = topPad + (usableH / 4f) * i
                    drawLine(ChartGridLine, Offset(0f, y), Offset(chartW, y), strokeWidth = 1f)
                }

                val step = chartW / visibleCandles.size.toFloat()
                val bodyW = (step * 0.64f).coerceAtLeast(2.5f)

                // Draw Bollinger Bands
                if (showBollinger) {
                    drawIndicatorLine(bb.upper, startIdx, endIdx, step, ::yFor, IndicatorBollinger.copy(alpha = 0.6f), 1.5f)
                    drawIndicatorLine(bb.middle, startIdx, endIdx, step, ::yFor, IndicatorBollinger.copy(alpha = 0.35f), 1.2f)
                    drawIndicatorLine(bb.lower, startIdx, endIdx, step, ::yFor, IndicatorBollinger.copy(alpha = 0.6f), 1.5f)
                }

                // Draw Candles
                visibleCandles.forEachIndexed { i, c ->
                    val cx = i * step + step / 2f
                    val isBull = c.close >= c.open
                    val color = if (isBull) BuyGreen else SellRed
                    val yHigh = yFor(c.high)
                    val yLow = yFor(c.low)
                    val yOpen = yFor(c.open)
                    val yClose = yFor(c.close)

                    drawLine(color, Offset(cx, yHigh), Offset(cx, yLow), strokeWidth = 1.6f)
                    val topY = minOf(yOpen, yClose)
                    val bodyH = abs(yClose - yOpen).coerceAtLeast(2f)
                    drawRect(
                        color = color,
                        topLeft = Offset(cx - bodyW / 2f, topY),
                        size = Size(bodyW, bodyH)
                    )
                }

                // Draw EMAs
                if (showEma) {
                    drawIndicatorLine(ema9, startIdx, endIdx, step, ::yFor, IndicatorEma9, 2f)
                    drawIndicatorLine(ema20, startIdx, endIdx, step, ::yFor, IndicatorEma20, 2f)
                    drawIndicatorLine(ema50, startIdx, endIdx, step, ::yFor, IndicatorEma50, 2f)
                    drawIndicatorLine(ema200, startIdx, endIdx, step, ::yFor, IndicatorEma200, 2.2f)
                }

                // Draw Entry, SL, TP1, TP2, TP3
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                if (showLevels && activeScan != null && activeScan.direction != SignalDirection.WAIT) {
                    if (activeScan.entry > 0) drawLevelLine(yFor(activeScan.entry), chartW, GoldBright, dash)
                    if (activeScan.stopLoss > 0) drawLevelLine(yFor(activeScan.stopLoss), chartW, SellRed, dash)
                    if (activeScan.tp1 > 0) drawLevelLine(yFor(activeScan.tp1), chartW, BuyGreen.copy(alpha = 0.7f), dash)
                    if (activeScan.tp2 > 0) drawLevelLine(yFor(activeScan.tp2), chartW, BuyGreen.copy(alpha = 0.85f), dash)
                    if (activeScan.tp3 > 0) drawLevelLine(yFor(activeScan.tp3), chartW, BuyGreen, dash)
                }

                // Current live price line
                val lastClose = visibleCandles.last().close
                val liveY = yFor(lastClose)
                drawLine(
                    color = GoldBright.copy(alpha = 0.65f),
                    start = Offset(0f, liveY),
                    end = Offset(size.width, liveY),
                    strokeWidth = 1.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )

                // Crosshair
                crosshairIndex?.let { idx ->
                    val c = visibleCandles.getOrNull(idx) ?: return@let
                    val cx = idx * step + step / 2f
                    val cy = yFor(c.close)
                    drawLine(ChartCrosshair, Offset(cx, 0f), Offset(cx, chartH), strokeWidth = 1.2f)
                    drawLine(ChartCrosshair, Offset(0f, cy), Offset(chartW, cy), strokeWidth = 1.2f)
                    drawCircle(ChartCrosshair, radius = 5f, center = Offset(cx, cy))
                }
            }

            // Right side price scale labels
            val last = visibleCandles.lastOrNull()
            if (last != null) {
                val maxP = visibleCandles.maxOf { it.high }
                val minP = visibleCandles.minOf { it.low }
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(248.dp)
                        .padding(end = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(FormatUtils.price(maxP), style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Text(
                        FormatUtils.price(last.close),
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldBright,
                        fontWeight = FontWeight.Bold
                    )
                    Text(FormatUtils.price(minP), style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                }
            }
        }

        // EMA Legend
        if (showEma) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendDot("EMA 9", IndicatorEma9)
                LegendDot("EMA 20", IndicatorEma20)
                LegendDot("EMA 50", IndicatorEma50)
                LegendDot("EMA 200", IndicatorEma200)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIndicatorLine(
    series: List<Double?>,
    startIdx: Int,
    endIdx: Int,
    step: Float,
    yFor: (Double) -> Float,
    color: Color,
    strokeWidth: Float
) {
    val path = Path()
    var started = false
    for (i in startIdx until endIdx) {
        val v = series.getOrNull(i) ?: continue
        val x = (i - startIdx) * step + step / 2f
        val y = yFor(v)
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    if (started) drawPath(path, color = color, style = Stroke(width = strokeWidth))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLevelLine(
    y: Float,
    width: Float,
    color: Color,
    effect: PathEffect
) {
    drawLine(color = color, start = Offset(0f, y), end = Offset(width, y), strokeWidth = 1.6f, pathEffect = effect)
}

@Composable
fun RsiSubChart(candles: List<Candle>, modifier: Modifier = Modifier) {
    val rsiSeries = remember(candles) {
        TechnicalIndicators.calculateRsiSeries(candles.map { it.close }, 14).takeLast(60)
    }
    val latest = rsiSeries.lastOrNull()
    val rsiColor = when {
        latest != null && latest >= 70 -> SellRed
        latest != null && latest <= 30 -> BuyGreen
        else -> WaitAmber
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MidnightNavy)
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("RSI (14)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                latest?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = rsiColor,
                fontWeight = FontWeight.Bold
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(top = 6.dp)
        ) {
            val y70 = size.height * 0.3f
            val y30 = size.height * 0.7f
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            drawLine(SellRed.copy(alpha = 0.4f), Offset(0f, y70), Offset(size.width, y70), 1f, pathEffect = dash)
            drawLine(BuyGreen.copy(alpha = 0.4f), Offset(0f, y30), Offset(size.width, y30), 1f, pathEffect = dash)

            if (rsiSeries.isEmpty()) return@Canvas
            val step = size.width / rsiSeries.size.toFloat()
            val path = Path()
            var started = false
            rsiSeries.forEachIndexed { idx, v ->
                if (v == null) return@forEachIndexed
                val x = idx * step + step / 2f
                val y = size.height * (1f - (v.toFloat() / 100f).coerceIn(0f, 1f))
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else {
                    path.lineTo(x, y)
                }
            }
            if (started) drawPath(path, GoldBright, style = Stroke(width = 2.2f))
        }
    }
}

@Composable
fun MacdSubChart(candles: List<Candle>, modifier: Modifier = Modifier) {
    val macd = remember(candles) {
        TechnicalIndicators.calculateMacd(candles.map { it.close })
    }
    val hist = macd.histogram.takeLast(55)
    val line = macd.macdLine.takeLast(55)
    val sig = macd.signalLine.takeLast(55)
    val lastHist = hist.lastOrNull()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MidnightNavy)
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("MACD (12, 26, 9)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                lastHist?.let { String.format(Locale.US, "%.4f", it) } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = if ((lastHist ?: 0.0) >= 0) BuyGreen else SellRed,
                fontWeight = FontWeight.Bold
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(top = 6.dp)
        ) {
            val allVals = (hist + line + sig).filterNotNull()
            if (allVals.isEmpty()) return@Canvas
            val maxAbs = allVals.maxOf { abs(it) }.coerceAtLeast(1e-6)
            val zeroY = size.height / 2f
            drawLine(ChartGridLine, Offset(0f, zeroY), Offset(size.width, zeroY), 1f)

            val step = size.width / hist.size.toFloat()
            hist.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                val barH = ((abs(v) / maxAbs).toFloat() * (size.height * 0.45f)).coerceAtLeast(1f)
                val x = i * step + step * 0.2f
                val topY = if (v >= 0) zeroY - barH else zeroY
                drawRect(
                    color = if (v >= 0) BuyGreen.copy(alpha = 0.7f) else SellRed.copy(alpha = 0.7f),
                    topLeft = Offset(x, topY),
                    size = Size((step * 0.6f).coerceAtLeast(2f), barH)
                )
            }

            fun drawSeries(values: List<Double?>, color: Color) {
                val p = Path()
                var started = false
                values.forEachIndexed { i, v ->
                    if (v == null) return@forEachIndexed
                    val x = i * step + step / 2f
                    val y = zeroY - ((v / maxAbs).toFloat() * (size.height * 0.45f))
                    if (!started) {
                        p.moveTo(x, y)
                        started = true
                    } else {
                        p.lineTo(x, y)
                    }
                }
                if (started) drawPath(p, color, style = Stroke(width = 1.8f))
            }
            drawSeries(line, IndicatorEma9)
            drawSeries(sig, IndicatorEma20)
        }
    }
}

@Composable
private fun OhlcTag(label: String, value: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = color,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(2.dp))
                .background(color)
                .height(3.dp)
                .padding(horizontal = 5.dp)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    }
}
