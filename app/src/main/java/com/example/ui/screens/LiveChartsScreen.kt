package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.data.Candle
import com.example.core.data.ConnectionStatus
import com.example.core.data.DiscoveredMarket
import com.example.core.data.LiveScanResult
import com.example.core.data.SignalDirection
import com.example.core.data.Timeframe
import com.example.core.i18n.AppStrings
import com.example.ui.components.DirectionBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FormatUtils
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.components.MacdSubChart
import com.example.ui.components.MetricCell
import com.example.ui.components.PredictiveScenarioCard
import com.example.ui.components.RsiSubChart
import com.example.ui.components.ScoreBreakdownPanel
import com.example.ui.components.SmcAnalysisCard
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

// Screen 5: Live Charts Screen
@Composable
fun LiveChartsScreen(
    strings: AppStrings,
    connectionStatus: ConnectionStatus,
    markets: List<DiscoveredMarket>,
    selectedSymbol: String,
    selectedTimeframe: Timeframe,
    candles: List<Candle>,
    activeScan: LiveScanResult?,
    onSelectMarket: (String) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var showEma by remember { mutableStateOf(true) }
    var showBollinger by remember { mutableStateOf(false) }
    var showLevels by remember { mutableStateOf(true) }
    val selectedMarket = markets.firstOrNull { it.symbol == selectedSymbol }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(
            title = strings.chartsTitle,
            strings = strings,
            connectionStatus = connectionStatus,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Market Picker Strip
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(markets, key = { it.symbol }) { m ->
                        val selected = m.symbol == selectedSymbol
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMarket(m.symbol) },
                            label = { Text(m.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            ),
                            modifier = Modifier.testTag("chart_market_chip_${m.symbol}")
                        )
                    }
                }
            }

            // Live Price Header
            item {
                TerminalCard(goldBorder = true, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedMarket?.displayName ?: selectedSymbol,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = selectedMarket?.provider ?: "Deriv WebSocket",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = selectedMarket?.lastPrice?.let { FormatUtils.price(it) }
                                    ?: (selectedMarket?.unavailableReason ?: strings.noLivePriceYet),
                                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                                color = GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        DirectionBadge(activeScan?.direction ?: SignalDirection.WAIT, strings)
                    }
                }
            }

            // Timeframe & Overlay Toggles
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Timeframe.entries) { tf ->
                        FilterChip(
                            selected = tf == selectedTimeframe,
                            onClick = { onSelectTimeframe(tf) },
                            label = { Text(tf.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            ),
                            modifier = Modifier.testTag("chart_tf_${tf.label}")
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = showEma, onClick = { showEma = !showEma }, label = { Text("EMA") })
                    FilterChip(selected = showBollinger, onClick = { showBollinger = !showBollinger }, label = { Text("BB") })
                    FilterChip(selected = showLevels, onClick = { showLevels = !showLevels }, label = { Text(strings.showLevels) })
                }
            }

            // Candlestick Chart + Sub-charts
            item {
                if (candles.isEmpty()) {
                    EmptyStatePanel(Icons.Default.ShowChart, strings.chartEmpty)
                } else {
                    InteractiveCandlestickChart(
                        candles = candles,
                        showEma = showEma,
                        showBollinger = showBollinger,
                        showLevels = showLevels,
                        activeScan = activeScan
                    )
                    Spacer(Modifier.height(10.dp))
                    RsiSubChart(candles)
                    Spacer(Modifier.height(10.dp))
                    MacdSubChart(candles)
                }
            }

            // Active Signal Readout & Transparent Score Breakdown
            if (activeScan != null) {
                item {
                    TerminalCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricCell(strings.entry, FormatUtils.price(activeScan.entry), GoldBright, Modifier.weight(1f))
                            MetricCell(strings.stopLoss, FormatUtils.price(activeScan.stopLoss), SellRed, Modifier.weight(1f))
                            MetricCell("TP1", FormatUtils.price(activeScan.tp1), BuyGreen, Modifier.weight(1f))
                            MetricCell("TP2", FormatUtils.price(activeScan.tp2), BuyGreen, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        ScoreBreakdownPanel(activeScan.score, strings)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (strings.language.code == "pt") activeScan.explanationPt else activeScan.explanationEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                item {
                    SmcAnalysisCard(activeScan.smcSnapshot, strings)
                }
                item {
                    PredictiveScenarioCard(activeScan.scenario, strings)
                }
            }
        }
    }
}
