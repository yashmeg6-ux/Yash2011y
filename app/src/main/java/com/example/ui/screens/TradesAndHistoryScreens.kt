package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.data.ConnectionStatus
import com.example.core.data.DiscoveredMarket
import com.example.core.data.SignalStatus
import com.example.core.data.TradingSignal
import com.example.core.i18n.AppStrings
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FormatUtils
import com.example.ui.components.MetricCell
import com.example.ui.components.SignalDetailCard
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import java.util.Locale

// Screen 9: Active Trades Monitor (Signal Tracking Only — No Execution)
@Composable
fun ActiveTradesMonitorScreen(
    strings: AppStrings,
    connectionStatus: ConnectionStatus,
    signals: List<TradingSignal>,
    markets: List<DiscoveredMarket>,
    onSelectChart: (String) -> Unit,
    onInvalidate: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val active = remember(signals) { signals.filter { it.statusEnum.isActionableActive } }
    val priceBySymbol = remember(markets) { markets.associate { it.symbol to it.lastPrice } }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.activeTradesTitle, strings, connectionStatus, onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (active.isEmpty()) {
                item { EmptyStatePanel(Icons.Default.TrendingUp, strings.noActiveTrades) }
            } else {
                items(active, key = { it.id.ifBlank { it.dedupKey } }) { sig ->
                    val livePrice = priceBySymbol[sig.symbol]
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (livePrice != null) {
                            TerminalCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MetricCell(strings.livePrice, FormatUtils.price(livePrice), GoldBright)
                                    MetricCell(strings.originalEntry, FormatUtils.price(sig.immutableEntry), TextPrimary)
                                    MetricCell("Status", sig.status, BuyGreen)
                                }
                            }
                        }
                        SignalDetailCard(
                            signal = sig,
                            strings = strings,
                            livePrice = livePrice,
                            onInspectChart = { onSelectChart(sig.symbol) },
                            onInvalidate = { onInvalidate(sig.id) }
                        )
                    }
                }
            }
        }
    }
}

// Screen 10: Signal History Screen
@Composable
fun SignalHistoryScreen(
    strings: AppStrings,
    signals: List<TradingSignal>,
    onSelectChart: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var statusFilter by remember { mutableStateOf<String?>(null) }
    val closed = remember(signals) { signals.filter { it.statusEnum.isTerminal || it.statusEnum == SignalStatus.WAIT } }
    val filtered = remember(closed, statusFilter) {
        if (statusFilter == null) closed else closed.filter { it.status == statusFilter }
    }

    val wins = closed.count { it.statusEnum.isWin }
    val losses = closed.count { it.statusEnum == SignalStatus.STOP_LOSS_HIT }
    val hitRate = if (wins + losses > 0) (wins * 100.0) / (wins + losses) else 0.0
    val avgRr = closed.filter { it.riskReward > 0 }.map { it.riskReward }.average().takeIf { it.isFinite() } ?: 0.0

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.signalHistoryTitle, strings, onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricCell(strings.totalClosed, "${closed.size}", TextPrimary, Modifier.weight(1f))
                        MetricCell(
                            strings.winRate,
                            if (wins + losses > 0) String.format(Locale.US, "%.1f%%", hitRate) else "—",
                            if (hitRate >= 50.0) BuyGreen else SellRed,
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            strings.avgRR,
                            if (avgRr > 0) "1:${String.format(Locale.US, "%.1f", avgRr)}" else "—",
                            GoldBright,
                            Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text(strings.all) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            )
                        )
                    }
                    items(
                        listOf(
                            "TP3_HIT", "TP2_HIT", "TP1_HIT",
                            "STOP_LOSS_HIT", "MISSED_ENTRY",
                            "EXPIRED", "CANCELLED",
                            "PROVISIONAL", "CONFIRMED"
                        )
                    ) { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text(st) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            )
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item { EmptyStatePanel(Icons.Default.History, strings.noHistoryYet) }
            } else {
                items(filtered, key = { it.id.ifBlank { it.dedupKey } }) { sig ->
                    SignalDetailCard(
                        signal = sig,
                        strings = strings,
                        onInspectChart = { onSelectChart(sig.symbol) }
                    )
                }
            }
        }
    }
}
