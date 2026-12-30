package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.data.BacktestResult
import com.example.core.data.BucketStats
import com.example.core.data.DiscoveredMarket
import com.example.core.data.PerformanceStats
import com.example.core.data.StrategyReliabilityTier
import com.example.core.data.Timeframe
import com.example.core.data.UiState
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MetricCell
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.CardBorder
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber
import com.example.ui.theme.WaitAmberContainer
import java.util.Locale

// Performance Analytics Screen
@Composable
fun PerformanceTrackerScreen(
    strings: AppStrings,
    stats: PerformanceStats,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.performanceTitle, strings, onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WaitAmberContainer,
                    border = BorderStroke(1.dp, WaitAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.theoreticalNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = WaitAmber,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (stats.totalSignals == 0) {
                item { EmptyStatePanel(Icons.Default.Analytics, strings.noHistoryYet) }
            } else {
                item {
                    TerminalCard(goldBorder = true) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell(strings.liveSignals, "${stats.totalSignals}", TextPrimary, Modifier.weight(1f))
                            MetricCell(strings.winRate, String.format(Locale.US, "%.1f%%", stats.winRatePercent), if (stats.winRatePercent >= 50) BuyGreen else SellRed, Modifier.weight(1f))
                            MetricCell(strings.profitFactor, String.format(Locale.US, "%.2f", stats.profitFactor), GoldBright, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell("Wins", "${stats.winningSignals}", BuyGreen, Modifier.weight(1f))
                            MetricCell("Losses", "${stats.losingSignals}", SellRed, Modifier.weight(1f))
                            MetricCell(strings.breakeven, "${stats.breakevenSignals}", TextSecondary, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell(strings.maxDrawdown, String.format(Locale.US, "-%.2fR", stats.maxDrawdownR), SellRed, Modifier.weight(1f))
                            MetricCell(strings.avgRR, "1:${String.format(Locale.US, "%.2f", stats.averageRiskReward)}", GoldBright, Modifier.weight(1f))
                            MetricCell("Active", "${stats.activeSignals}", TextPrimary, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell(strings.missedLabel, "${stats.missedSignals}", WaitAmber, Modifier.weight(1f))
                            MetricCell(strings.cancelledLabel, "${stats.cancelledSignals}", TextSecondary, Modifier.weight(1f))
                            MetricCell(
                                strings.costAdjustedExpectancy,
                                String.format(Locale.US, "%+.2fR", stats.costAdjustedExpectancyR),
                                if (stats.costAdjustedExpectancyR >= 0.0) BuyGreen else SellRed,
                                Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Cost assumed: ${String.format(Locale.US, "%.2fR", stats.transactionCostAssumedR)} / trade",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                    }
                }

                item {
                    Text("BUY vs SELL", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BucketStatCard(stats.buyStats, BuyGreen, Modifier.weight(1f))
                        BucketStatCard(stats.sellStats, SellRed, Modifier.weight(1f))
                    }
                }

                if (stats.strategyReliability.isNotEmpty()) {
                    item {
                        Text(strings.strategyReliabilityTitle, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Text(strings.reliabilityNote, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    }
                    items(stats.strategyReliability, key = { "rel_${it.strategyName}" }) { rel ->
                        val usePt = strings.language == AppLanguage.PT
                        val tierColor = when (rel.tier) {
                            StrategyReliabilityTier.HIGH -> BuyGreen
                            StrategyReliabilityTier.MODERATE -> GoldBright
                            StrategyReliabilityTier.LOW -> SellRed
                            StrategyReliabilityTier.INSUFFICIENT_DATA -> WaitAmber
                        }
                        TerminalCard(contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(rel.strategyName, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = tierColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = if (usePt) rel.tier.labelPt else rel.tier.labelEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tierColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricCell("Decided", "${rel.decidedTrades}/${rel.sampleSize}", TextPrimary, Modifier.weight(1f))
                                MetricCell("WR", String.format(Locale.US, "%.1f%%", rel.winRatePercent), if (rel.winRatePercent >= 50) BuyGreen else SellRed, Modifier.weight(0.8f))
                                MetricCell("PF", String.format(Locale.US, "%.2f", rel.profitFactor), GoldBright, Modifier.weight(0.75f))
                                MetricCell("Exp.", String.format(Locale.US, "%+.2fR", rel.netExpectancyR), if (rel.netExpectancyR >= 0) BuyGreen else SellRed, Modifier.weight(0.9f))
                                MetricCell("DD", String.format(Locale.US, "-%.1fR", rel.maxDrawdownR), SellRed, Modifier.weight(0.75f))
                            }
                        }
                    }
                }

                if (stats.byStrategy.isNotEmpty()) {
                    item {
                        Text(strings.byStrategy, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    items(stats.byStrategy, key = { "strat_${it.key}" }) { bucket ->
                        BucketStatCard(bucket, GoldBright, Modifier.fillMaxWidth())
                    }
                }

                if (stats.byInstrument.isNotEmpty()) {
                    item {
                        Text(strings.activeMarkets, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    items(stats.byInstrument, key = { "inst_${it.key}" }) { bucket ->
                        BucketStatCard(bucket, GoldPrimary, Modifier.fillMaxWidth())
                    }
                }

                if (stats.byTimeframe.isNotEmpty()) {
                    item {
                        Text("Timeframes", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    }
                    items(stats.byTimeframe, key = { "tf_${it.key}" }) { bucket ->
                        BucketStatCard(bucket, GoldPrimary, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun BucketStatCard(bucket: BucketStats, accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    TerminalCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(bucket.key, style = MaterialTheme.typography.titleSmall, color = accent)
            Text("W:${bucket.wins} / L:${bucket.losses}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricCell("Total", "${bucket.total}", TextPrimary, Modifier.weight(1f))
            MetricCell("WR", String.format(Locale.US, "%.0f%%", bucket.winRatePercent), if (bucket.winRatePercent >= 50) BuyGreen else SellRed, Modifier.weight(1f))
            MetricCell("PF", String.format(Locale.US, "%.2f", bucket.profitFactor), GoldBright, Modifier.weight(1f))
        }
    }
}

// Walk-Forward Backtesting Engine Screen
@Composable
fun BacktestingScreen(
    strings: AppStrings,
    markets: List<DiscoveredMarket>,
    backtestState: UiState<BacktestResult>,
    onRunBacktest: (String, Timeframe, Double, Double) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedSymbol by remember { mutableStateOf(markets.firstOrNull { it.available }?.symbol ?: "R_75") }
    var selectedTf by remember { mutableStateOf(Timeframe.M15) }
    var spreadText by remember { mutableStateOf("0.5") }
    var slippageText by remember { mutableStateOf("0.2") }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.backtestTitle, strings, onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Text(strings.backtestSubtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(markets.filter { it.available || it.symbol == selectedSymbol }, key = { it.symbol }) { m ->
                            FilterChip(
                                selected = m.symbol == selectedSymbol,
                                onClick = { selectedSymbol = m.symbol },
                                label = { Text(m.symbol) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary,
                                    selectedLabelColor = TextOnGold
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(Timeframe.entries) { tf ->
                            FilterChip(
                                selected = tf == selectedTf,
                                onClick = { selectedTf = tf },
                                label = { Text(tf.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary,
                                    selectedLabelColor = TextOnGold
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = spreadText,
                            onValueChange = { spreadText = it },
                            label = { Text(strings.spreadLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = slippageText,
                            onValueChange = { slippageText = it },
                            label = { Text(strings.slippageLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    GoldPrimaryButton(
                        text = strings.runBacktest,
                        onClick = {
                            onRunBacktest(
                                selectedSymbol,
                                selectedTf,
                                spreadText.toDoubleOrNull() ?: 0.0,
                                slippageText.toDoubleOrNull() ?: 0.0
                            )
                        },
                        loading = backtestState is UiState.Loading,
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.testTag("run_backtest_button")
                    )
                }
            }

            when (backtestState) {
                is UiState.Idle -> {
                    item { EmptyStatePanel(Icons.Default.Science, strings.backtestSubtitle) }
                }
                is UiState.Loading -> {
                    item {
                        Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(color = GoldPrimary)
                        }
                    }
                }
                is UiState.Error -> {
                    item { Text(backtestState.message, color = SellRed, modifier = Modifier.padding(12.dp)) }
                }
                is UiState.Success -> {
                    val res = backtestState.data
                    if (res.insufficientEvidence) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = WaitAmberContainer,
                                border = BorderStroke(1.dp, WaitAmber.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.insufficientEvidenceWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WaitAmber,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item {
                        TerminalCard(goldBorder = true) {
                            Text("${res.symbol} • ${res.timeframe.label} (${res.candlesAnalyzed} candles)", style = MaterialTheme.typography.titleSmall, color = GoldBright)
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricCell("Trades", "${res.totalTrades}", TextPrimary, Modifier.weight(1f))
                                MetricCell(strings.winRate, String.format(Locale.US, "%.1f%%", res.winRatePercent), if (res.winRatePercent >= 50) BuyGreen else SellRed, Modifier.weight(1f))
                                MetricCell(strings.profitFactor, String.format(Locale.US, "%.2f", res.profitFactor), GoldBright, Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricCell(strings.oosWinRate, String.format(Locale.US, "%.1f%% (%d)", res.outOfSampleWinRate, res.outOfSampleTrades), BuyGreen, Modifier.weight(1f))
                                MetricCell(strings.maxDrawdown, String.format(Locale.US, "-%.2fR", res.maxDrawdownR), SellRed, Modifier.weight(1f))
                                MetricCell(strings.walkForwardScore, "${res.walkForwardPositiveWindows}/${res.walkForwardTotalWindows}", GoldBright, Modifier.weight(1f))
                            }
                        }
                    }

                    item {
                        TerminalCard {
                            Text(strings.equityCurveTitle, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                            Spacer(Modifier.height(10.dp))
                            EquityCurveCanvas(res.equityCurve, Modifier.fillMaxWidth().height(160.dp))
                        }
                    }

                    if (res.strategyComparison.isNotEmpty()) {
                        item {
                            Text(strings.strategyComparisonTitle, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        }
                        items(res.strategyComparison, key = { "bt_strat_${it.strategyName}" }) { row ->
                            val usePt = strings.language == AppLanguage.PT
                            val tierColor = when (row.reliabilityTier) {
                                StrategyReliabilityTier.HIGH -> BuyGreen
                                StrategyReliabilityTier.MODERATE -> GoldBright
                                StrategyReliabilityTier.LOW -> SellRed
                                StrategyReliabilityTier.INSUFFICIENT_DATA -> WaitAmber
                            }
                            TerminalCard(contentPadding = PaddingValues(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(row.strategyName, style = MaterialTheme.typography.titleSmall, color = GoldPrimary)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = tierColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = if (usePt) row.reliabilityTier.labelPt else row.reliabilityTier.labelEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tierColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    MetricCell("Trades", "${row.trades}", TextPrimary, Modifier.weight(0.8f))
                                    MetricCell("WR", String.format(Locale.US, "%.1f%%", row.winRatePercent), if (row.winRatePercent >= 50) BuyGreen else SellRed, Modifier.weight(1f))
                                    MetricCell("PF", String.format(Locale.US, "%.2f", row.profitFactor), GoldBright, Modifier.weight(0.8f))
                                    MetricCell("DD", String.format(Locale.US, "-%.1fR", row.maxDrawdownR), SellRed, Modifier.weight(0.8f))
                                    MetricCell("Net R", String.format(Locale.US, "%+.2fR", row.netReturnR), if (row.netReturnR >= 0.0) BuyGreen else SellRed, Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (res.assumptions.isNotEmpty()) {
                        item {
                            TerminalCard(contentPadding = PaddingValues(12.dp)) {
                                Text(strings.assumptionsTitle, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                                Spacer(Modifier.height(6.dp))
                                res.assumptions.forEach { item ->
                                    Text("• $item", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                        }
                    }

                    if (res.limitations.isNotEmpty()) {
                        item {
                            TerminalCard(contentPadding = PaddingValues(12.dp)) {
                                Text(strings.limitationsTitle, style = MaterialTheme.typography.titleSmall, color = WaitAmber)
                                Spacer(Modifier.height(6.dp))
                                res.limitations.forEach { item ->
                                    Text("• $item", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EquityCurveCanvas(points: List<Double>, modifier: Modifier = Modifier) {
    val lineColor = if ((points.lastOrNull() ?: 0.0) >= 0.0) BuyGreen else SellRed
    Canvas(
        modifier = modifier
            .background(MidnightNavy, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        if (points.size < 2) {
            drawLine(
                color = CardBorder,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2f
            )
            return@Canvas
        }
        val minV = minOf(points.minOrNull() ?: 0.0, 0.0)
        val maxV = maxOf(points.maxOrNull() ?: 1.0, 1.0)
        val span = (maxV - minV).coerceAtLeast(1e-6)

        val zeroY = size.height - (((0.0 - minV) / span) * size.height).toFloat()
        drawLine(
            color = TextTertiary.copy(alpha = 0.45f),
            start = Offset(0f, zeroY),
            end = Offset(size.width, zeroY),
            strokeWidth = 1.5f
        )

        val path = Path()
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
        points.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = size.height - (((v - minV) / span) * size.height).toFloat()
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 3.5f))
    }
}
