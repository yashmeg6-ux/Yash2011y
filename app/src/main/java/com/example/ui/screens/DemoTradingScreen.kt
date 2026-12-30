package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.data.ConnectionStatus
import com.example.core.data.DemoTrade
import com.example.core.data.DiscoveredMarket
import com.example.core.data.SignalDirection
import com.example.core.i18n.AppStrings
import com.example.ui.components.DirectionBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FormatUtils
import com.example.ui.components.MetricCell
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber
import com.example.ui.theme.WaitAmberContainer
import java.util.Locale

private const val STARTING_VIRTUAL_BALANCE = 100.0

// Strictly Isolated Virtual Demo Trading Simulator
@Composable
fun DemoTradingScreen(
    strings: AppStrings,
    connectionStatus: ConnectionStatus,
    markets: List<DiscoveredMarket>,
    demoTrades: List<DemoTrade>,
    onOpenDemoTrade: (DiscoveredMarket, SignalDirection, Double, Double, Double) -> Unit,
    onCloseDemoTrade: (DemoTrade) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedSymbol by remember { mutableStateOf(markets.firstOrNull { it.available && it.lastPrice != null }?.symbol ?: "R_75") }
    var lotText by remember { mutableStateOf("0.01") }
    var slPointsText by remember { mutableStateOf("25.0") }
    var tpPointsText by remember { mutableStateOf("50.0") }

    val selectedMarket = markets.firstOrNull { it.symbol == selectedSymbol } ?: markets.firstOrNull()
    val priceMap = remember(markets) { markets.associate { it.symbol to it.lastPrice } }

    val openTrades = demoTrades.filter { it.isOpen }
    val closedTrades = demoTrades.filter { !it.isOpen }
    val totalRealized = closedTrades.sumOf { it.realizedPnl }
    val totalFloating = openTrades.sumOf { trade ->
        val lp = priceMap[trade.symbol] ?: trade.entryPrice
        val diff = if (trade.directionEnum == SignalDirection.BUY) (lp - trade.entryPrice) else (trade.entryPrice - lp)
        diff * trade.lotSize * trade.contractValue
    }
    val equity = STARTING_VIRTUAL_BALANCE + totalRealized + totalFloating

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.demoTitle, strings, connectionStatus, onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WaitAmberContainer,
                    border = BorderStroke(1.dp, WaitAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.demoBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = WaitAmber,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            item {
                TerminalCard(goldBorder = true) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell(strings.virtualBalance, FormatUtils.currency(STARTING_VIRTUAL_BALANCE + totalRealized), GoldBright, Modifier.weight(1f))
                        MetricCell(strings.floatingPnl, String.format(Locale.US, "%+.2f$", totalFloating), if (totalFloating >= 0) BuyGreen else SellRed, Modifier.weight(1f))
                        MetricCell("Equity", FormatUtils.currency(equity), TextPrimary, Modifier.weight(1f))
                    }
                }
            }

            item {
                TerminalCard {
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
                    Text(
                        text = "${selectedMarket?.displayName ?: selectedSymbol} • ${strings.livePrice}: ${selectedMarket?.lastPrice?.let { FormatUtils.price(it) } ?: strings.noLivePriceYet}",
                        style = MaterialTheme.typography.titleSmall,
                        color = GoldBright
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lotText,
                            onValueChange = { lotText = it },
                            label = { Text("Lot") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = slPointsText,
                            onValueChange = { slPointsText = it },
                            label = { Text("SL pts") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tpPointsText,
                            onValueChange = { tpPointsText = it },
                            label = { Text("TP pts") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (selectedMarket != null) {
                                    onOpenDemoTrade(
                                        selectedMarket,
                                        SignalDirection.BUY,
                                        lotText.toDoubleOrNull() ?: 0.01,
                                        slPointsText.toDoubleOrNull() ?: 25.0,
                                        tpPointsText.toDoubleOrNull() ?: 50.0
                                    )
                                }
                            },
                            enabled = selectedMarket?.lastPrice != null,
                            colors = ButtonDefaults.buttonColors(containerColor = BuyGreen, contentColor = TextOnGold),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("demo_buy_button")
                        ) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text(strings.simulateBuy, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                if (selectedMarket != null) {
                                    onOpenDemoTrade(
                                        selectedMarket,
                                        SignalDirection.SELL,
                                        lotText.toDoubleOrNull() ?: 0.01,
                                        slPointsText.toDoubleOrNull() ?: 25.0,
                                        tpPointsText.toDoubleOrNull() ?: 50.0
                                    )
                                }
                            },
                            enabled = selectedMarket?.lastPrice != null,
                            colors = ButtonDefaults.buttonColors(containerColor = SellRed, contentColor = TextOnGold),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("demo_sell_button")
                        ) {
                            Icon(Icons.Default.TrendingDown, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text(strings.simulateSell, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Text(strings.openDemoPositions, style = MaterialTheme.typography.titleMedium, color = GoldBright)
            }

            if (openTrades.isEmpty()) {
                item { EmptyStatePanel(Icons.Default.TrendingUp, strings.noDemoTrades) }
            } else {
                items(openTrades, key = { it.id.ifBlank { "${it.symbol}_${it.entryPrice}" } }) { trade ->
                    val lp = priceMap[trade.symbol] ?: trade.entryPrice
                    val diff = if (trade.directionEnum == SignalDirection.BUY) (lp - trade.entryPrice) else (trade.entryPrice - lp)
                    val pnl = diff * trade.lotSize * trade.contractValue
                    TerminalCard(goldBorder = true) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(trade.marketName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("Lot ${trade.lotSize} • ${trade.symbol}", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                            }
                            DirectionBadge(trade.directionEnum, strings, compact = true)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell(strings.entry, FormatUtils.price(trade.entryPrice), TextPrimary, Modifier.weight(1f))
                            MetricCell(strings.livePrice, FormatUtils.price(lp), GoldBright, Modifier.weight(1f))
                            MetricCell("P&L", String.format(Locale.US, "%+.2f$", pnl), if (pnl >= 0) BuyGreen else SellRed, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onCloseDemoTrade(trade) },
                            colors = ButtonDefaults.buttonColors(containerColor = SellRed, contentColor = TextOnGold),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(strings.closeDemoTrade)
                        }
                    }
                }
            }

            if (closedTrades.isNotEmpty()) {
                item {
                    Text(strings.demoHistory, style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                }
                items(closedTrades.take(20), key = { "closed_${it.id}" }) { trade ->
                    TerminalCard(contentPadding = PaddingValues(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("${trade.marketName} • ${trade.direction}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("${trade.status} • Exit ${FormatUtils.price(trade.exitPrice)}", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                            }
                            Text(
                                text = String.format(Locale.US, "%+.2f$", trade.realizedPnl),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (trade.realizedPnl >= 0) BuyGreen else SellRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
