package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.data.BestTradeCandidate
import com.example.core.data.ConnectionStatus
import com.example.core.data.DiscoveredMarket
import com.example.core.data.LiveScanResult
import com.example.core.data.MarketRegime
import com.example.core.data.PerformanceStats
import com.example.core.data.SignalDirection
import com.example.core.data.StrategyReliabilityTier
import com.example.core.data.TradingSignal
import com.example.core.data.UncertaintyLevel
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.DirectionBadge
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.EvidenceWeightBar
import com.example.ui.components.FormatUtils
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MetricCell
import com.example.ui.components.SignalDetailCard
import com.example.ui.components.TerminalCard
import com.example.ui.navigation.AppRoutes
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardBorderGold
import com.example.ui.theme.CardSurface
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber
import com.example.ui.theme.WaitAmberContainer
import java.util.Locale

// Screen 4: Unified AI Trading Command Center v3.0
@Composable
fun DashboardScreen(
    strings: AppStrings,
    connectionStatus: ConnectionStatus,
    markets: List<DiscoveredMarket>,
    liveScans: Map<String, LiveScanResult>,
    signals: List<TradingSignal>,
    bestTrade: BestTradeCandidate?,
    unreadAlertsCount: Int,
    isScanning: Boolean,
    autoScanEnabled: Boolean,
    lastScanMs: Long?,
    balance: Double,
    maxDailyLossPercent: Double,
    isVerifiedAdmin: Boolean,
    onScanNow: () -> Unit,
    onSelectMarket: (String) -> Unit,
    onNavigate: (String) -> Unit,
    rankedOpportunities: List<BestTradeCandidate> = emptyList(),
    performanceStats: PerformanceStats = PerformanceStats(),
    liveMarketPrices: Map<String, Double> = emptyMap()
) {
    val activeSignalsCount = signals.count { it.statusEnum.isActionableActive }
    val availableMarketsCount = markets.count { it.available && it.marketOpen }
    val dailyLossBudget = balance * (maxDailyLossPercent / 100.0)
    val hasStaleOpenMarket = markets.any { it.enabled && it.available && it.marketOpen && it.lastTickEpochMs != null && !it.isDataFresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.commandCenterTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = GoldBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${strings.appTitle} • ${strings.signalsOnlyBadge}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ConnectionStatusPill(connectionStatus, strings)
                IconButton(
                    onClick = { onNavigate(AppRoutes.NOTIFICATIONS) },
                    modifier = Modifier.testTag("dashboard_notifications_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadAlertsCount > 0) {
                                Badge(containerColor = SellRed) {
                                    Text(unreadAlertsCount.coerceAtMost(99).toString())
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = strings.notificationsTitle, tint = GoldBright)
                    }
                }
            }
        }

        // Hero Institutional Telemetry Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, CardBorderGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(GoldContainer.copy(alpha = 0.72f), CardSurface, MidnightNavy)
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (autoScanEnabled) strings.autoScannerActive else strings.autoScannerPaused,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (autoScanEnabled) BuyGreen else TextSecondary
                            )
                            Text(
                                text = "${strings.lastScan}: ${FormatUtils.time(lastScanMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricCell(strings.activeMarkets, "$availableMarketsCount/${markets.size}", GoldBright, Modifier.weight(1f))
                            MetricCell(strings.liveSignals, "$activeSignalsCount", BuyGreen, Modifier.weight(1f))
                            MetricCell(strings.referenceBalance, FormatUtils.currency(balance), TextPrimary, Modifier.weight(1f))
                            MetricCell(strings.dailyRiskBudget, FormatUtils.currency(dailyLossBudget), SellRed, Modifier.weight(1f))
                        }

                        GoldPrimaryButton(
                            text = if (isScanning) strings.scanning else strings.scanNow,
                            onClick = onScanNow,
                            loading = isScanning,
                            icon = Icons.Default.Refresh,
                            modifier = Modifier.testTag("dashboard_scan_now_button")
                        )
                    }
                }
            }
        }

        // Stale Data Safety Notice
        if (hasStaleOpenMarket) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WaitAmberContainer,
                    border = BorderStroke(1.dp, WaitAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.staleDataWarning,
                        style = MaterialTheme.typography.labelMedium,
                        color = WaitAmber,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // BEST TRADE OF THE DAY Hero Card
        item {
            TerminalCard(
                goldBorder = bestTrade != null,
                onClick = bestTrade?.let { cand ->
                    {
                        onSelectMarket(cand.scan.symbol)
                        onNavigate(AppRoutes.LIVE_CHARTS)
                    }
                },
                modifier = Modifier.testTag("best_trade_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                        Text(strings.bestTradeTitle, style = MaterialTheme.typography.labelLarge, color = GoldBright, fontWeight = FontWeight.Bold)
                    }
                    if (bestTrade != null) {
                        DirectionBadge(bestTrade.scan.direction, strings, compact = true)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (bestTrade == null) {
                    Text(strings.noValidOpportunity, style = MaterialTheme.typography.titleMedium, color = WaitAmber)
                    Spacer(Modifier.height(4.dp))
                    Text(strings.noValidOpportunityBody, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    val scan = bestTrade.scan
                    val livePx = liveMarketPrices[scan.symbol] ?: scan.currentPrice
                    val usePt = strings.language == AppLanguage.PT
                    Text("${scan.marketName} (${scan.symbol} • ${scan.timeframe.label})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell(strings.originalEntry, FormatUtils.price(scan.entry), GoldBright, Modifier.weight(1f))
                        MetricCell(strings.livePrice, FormatUtils.price(livePx), TextPrimary, Modifier.weight(1f))
                        MetricCell(strings.stopLoss, FormatUtils.price(scan.stopLoss), SellRed, Modifier.weight(1f))
                        MetricCell("TP1", FormatUtils.price(scan.tp1), BuyGreen, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    EvidenceWeightBar(scan.scenario.bullishWeight, scan.scenario.bearishWeight, scan.scenario.neutralWeight)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${strings.bullWeightLabel} ${scan.scenario.bullishWeight}% • ${strings.neutralWeightLabel} ${scan.scenario.neutralWeight}% • ${strings.bearWeightLabel} ${scan.scenario.bearishWeight}% (${strings.uncertaintyLabel}: ${scan.uncertaintyLevel.name})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (scan.uncertaintyLevel == UncertaintyLevel.HIGH) SellRed else TextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (usePt) bestTrade.reasonsPt else bestTrade.reasonsEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "${strings.regimeLabel}: ${if (usePt) scan.marketRegime.labelPt else scan.marketRegime.labelEn} • SMC: ${scan.smcSnapshot.latestEventLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldPrimary
                    )
                }
            }
        }

        // Market Regime & SMC Pulse Strip
        if (liveScans.isNotEmpty()) {
            item {
                val trendingCnt = liveScans.values.count { it.marketRegime == MarketRegime.TRENDING || it.marketRegime == MarketRegime.BREAKOUT }
                val rangingCnt = liveScans.values.count { it.marketRegime == MarketRegime.RANGING }
                val unstableCnt = liveScans.values.count { it.marketRegime == MarketRegime.UNSTABLE }
                val smcActiveCnt = liveScans.values.count { it.smcSnapshot.latestEventLabel != "NONE" }
                TerminalCard(contentPadding = PaddingValues(12.dp)) {
                    Text(strings.regimePulseTitle, style = MaterialTheme.typography.labelLarge, color = GoldBright)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Trend/BO", "$trendingCnt", BuyGreen, Modifier.weight(1f))
                        MetricCell("Range", "$rangingCnt", WaitAmber, Modifier.weight(1f))
                        MetricCell("Unstable", "$unstableCnt", SellRed, Modifier.weight(1f))
                        MetricCell("SMC Events", "$smcActiveCnt", GoldBright, Modifier.weight(1f))
                    }
                }
            }
        }

        // All-Market Opportunity Ranking Leaderboard
        if (rankedOpportunities.isNotEmpty()) {
            item {
                TerminalCard(contentPadding = PaddingValues(12.dp), modifier = Modifier.testTag("opportunity_ranking_card")) {
                    Text(strings.allMarketRankingTitle, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                    Spacer(Modifier.height(8.dp))
                    rankedOpportunities.take(5).forEachIndexed { idx, cand ->
                        val s = cand.scan
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSelectMarket(s.symbol)
                                    onNavigate(AppRoutes.LIVE_CHARTS)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#${idx + 1}", style = MaterialTheme.typography.labelMedium, color = GoldPrimary, modifier = Modifier.width(28.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${s.marketName} (${s.timeframe.label})", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Q:${s.score.total} • ${s.uncertaintyLevel.name} • SMC:${s.smcSnapshot.latestEventLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextTertiary
                                )
                            }
                            DirectionBadge(s.direction, strings, compact = true)
                        }
                    }
                }
            }
        }

        // Strategy Reliability Summary Strip
        if (performanceStats.strategyReliability.isNotEmpty()) {
            item {
                val usePt = strings.language == AppLanguage.PT
                TerminalCard(
                    contentPadding = PaddingValues(12.dp),
                    onClick = { onNavigate(AppRoutes.PERFORMANCE) }
                ) {
                    Text(strings.strategyReliabilityTitle, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                    Text(strings.reliabilityNote, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Spacer(Modifier.height(6.dp))
                    performanceStats.strategyReliability.take(3).forEach { rel ->
                        val tierColor = when (rel.tier) {
                            StrategyReliabilityTier.HIGH -> BuyGreen
                            StrategyReliabilityTier.MODERATE -> GoldBright
                            StrategyReliabilityTier.LOW -> SellRed
                            StrategyReliabilityTier.INSUFFICIENT_DATA -> WaitAmber
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${rel.strategyName} (n=${rel.decidedTrades})", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text(
                                if (usePt) rel.tier.labelPt else rel.tier.labelEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = tierColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Live Markets Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.activeMarkets, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    text = strings.navCharts,
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldBright,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onNavigate(AppRoutes.LIVE_CHARTS) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(markets, key = { it.symbol }) { market ->
                    val scan = liveScans[market.symbol]
                    MarketMiniCard(
                        market = market,
                        direction = scan?.direction ?: SignalDirection.WAIT,
                        confidence = scan?.score?.total,
                        strings = strings,
                        onClick = {
                            onSelectMarket(market.symbol)
                            onNavigate(AppRoutes.LIVE_CHARTS)
                        }
                    )
                }
            }
        }

        // Quick Module Grid
        item {
            Text(strings.quickTools, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickModuleTile(Icons.Default.CameraAlt, strings.screenshotTitle, Modifier.weight(1f)) {
                    onNavigate(AppRoutes.SCREENSHOT_SCANNER)
                }
                QuickModuleTile(Icons.Default.TrendingUp, strings.activeTradesTitle, Modifier.weight(1f)) {
                    onNavigate(AppRoutes.ACTIVE_TRADES)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickModuleTile(Icons.Default.Shield, strings.riskTitle, Modifier.weight(1f)) {
                    onNavigate(AppRoutes.RISK_MANAGEMENT)
                }
                QuickModuleTile(Icons.Default.History, strings.signalHistoryTitle, Modifier.weight(1f)) {
                    onNavigate(AppRoutes.SIGNAL_HISTORY)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickModuleTile(Icons.Default.Analytics, strings.performanceTitle, Modifier.weight(1f)) {
                    onNavigate(AppRoutes.PERFORMANCE)
                }
                QuickModuleTile(Icons.Default.Science, strings.backtestTitle, Modifier.weight(1f)) {
                    onNavigate(AppRoutes.BACKTESTING)
                }
            }
            Spacer(Modifier.height(10.dp))
            QuickModuleTile(
                icon = Icons.Default.PlayArrow,
                label = strings.demoTitle,
                modifier = Modifier.fillMaxWidth(),
                goldAccent = true
            ) {
                onNavigate(AppRoutes.DEMO_TRADING)
            }
            if (isVerifiedAdmin) {
                Spacer(Modifier.height(10.dp))
                QuickModuleTile(
                    icon = Icons.Default.AdminPanelSettings,
                    label = strings.adminDashboardTitle,
                    modifier = Modifier.fillMaxWidth(),
                    goldAccent = true
                ) {
                    onNavigate(AppRoutes.SUPER_ADMIN_DASHBOARD)
                }
            }
        }

        // Latest Signals
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.topOpportunities, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    text = strings.all,
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldBright,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onNavigate(AppRoutes.AI_SIGNALS) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        if (signals.isEmpty()) {
            item {
                EmptyStatePanel(Icons.Default.Radar, strings.noSignalsYet)
            }
        } else {
            items(signals.take(4), key = { it.id.ifBlank { "${it.symbol}_${it.dedupKey}" } }) { sig ->
                SignalDetailCard(
                    signal = sig,
                    strings = strings,
                    livePrice = liveMarketPrices[sig.symbol],
                    onInspectChart = {
                        onSelectMarket(sig.symbol)
                        onNavigate(AppRoutes.LIVE_CHARTS)
                    }
                )
            }
        }

        item {
            DisclaimerBanner(strings)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MarketMiniCard(
    market: DiscoveredMarket,
    direction: SignalDirection,
    confidence: Int?,
    strings: AppStrings,
    onClick: () -> Unit
) {
    val change = market.priceChangePercent
    val changeColor = when {
        change == null -> TextTertiary
        change >= 0 -> BuyGreen
        else -> SellRed
    }

    TerminalCard(
        modifier = Modifier.width(172.dp).testTag("market_card_${market.symbol}"),
        onClick = onClick,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = market.symbol,
                style = MaterialTheme.typography.labelSmall,
                color = GoldPrimary,
                fontWeight = FontWeight.Bold
            )
            DirectionBadge(direction, strings, compact = true)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = market.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = market.lastPrice?.let { FormatUtils.price(it) }
                ?: if (!market.available) strings.unavailableOnProvider else strings.noLivePriceYet,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
            color = if (market.lastPrice != null) TextPrimary else TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(FormatUtils.percent(change), style = MaterialTheme.typography.labelSmall, color = changeColor)
            Text(
                confidence?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun QuickModuleTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    goldAccent: Boolean = false,
    onClick: () -> Unit
) {
    TerminalCard(
        modifier = modifier,
        goldBorder = goldAccent,
        onClick = onClick,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(GoldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = GoldBright, modifier = Modifier.size(20.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
