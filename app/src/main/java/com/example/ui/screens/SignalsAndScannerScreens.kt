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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.app.AppConfigConstants
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Cable
import com.example.core.data.ConnectionStatus
import com.example.core.data.DerivDiagnostics
import com.example.core.data.DiscoveredMarket
import com.example.core.data.LiveScanResult
import com.example.core.data.MtfConfirmationStatus
import com.example.core.data.SignalDirection
import com.example.core.data.Timeframe
import com.example.core.data.TradingSignal
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.DirectionBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FormatUtils
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MetricCell
import com.example.ui.components.ScoreBreakdownPanel
import com.example.ui.components.SignalDetailCard
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.CardBorderGold
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber

// Screen 6: AI Signals Screen
@Composable
fun AiSignalsScreen(
    strings: AppStrings,
    connectionStatus: ConnectionStatus,
    signals: List<TradingSignal>,
    liveScans: Map<String, LiveScanResult>,
    onSelectChart: (String) -> Unit,
    onInvalidate: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var filterDir by remember { mutableStateOf<SignalDirection?>(null) }
    val filteredSignals = remember(signals, filterDir) {
        if (filterDir == null) signals else signals.filter { it.directionEnum == filterDir }
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.signalsTitle, strings, connectionStatus, onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = filterDir == null,
                            onClick = { filterDir = null },
                            label = { Text(strings.all) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            )
                        )
                    }
                    items(SignalDirection.entries) { dir ->
                        val label = when (dir) {
                            SignalDirection.BUY -> "BUY"
                            SignalDirection.SELL -> "SELL"
                            SignalDirection.WAIT -> "WAIT"
                        }
                        FilterChip(
                            selected = filterDir == dir,
                            onClick = { filterDir = dir },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            )
                        )
                    }
                }
            }

            if (liveScans.isNotEmpty()) {
                item {
                    Text(strings.scoreBreakdown, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                }
                items(
                    liveScans.values.toList().filter { filterDir == null || it.direction == filterDir },
                    key = { "live_${it.symbol}" }
                ) { scan ->
                    TerminalCard(
                        goldBorder = scan.direction != SignalDirection.WAIT,
                        onClick = { onSelectChart(scan.symbol) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(scan.marketName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                val mtfStatusLabel = when (scan.mtf.status) {
                                    MtfConfirmationStatus.ALIGNED -> strings.mtfAligned
                                    MtfConfirmationStatus.PARTIAL -> strings.mtfPartial
                                    MtfConfirmationStatus.CONFLICTING -> strings.mtfConflicting
                                }
                                Text(
                                    "${scan.timeframe.label} • ${strings.marketConditionLabel(scan.marketCondition.code)} • MTF: $mtfStatusLabel (${scan.mtf.agreementCount}/${scan.mtf.availableTimeframesCount})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (scan.mtf.status == MtfConfirmationStatus.CONFLICTING) SellRed else GoldBright
                                )
                            }
                            DirectionBadge(scan.direction, strings, compact = true)
                        }
                        Spacer(Modifier.height(6.dp))
                        // Core 5-Timeframe Matrix (M5, M15, M30, H1, H4 — strictly honest: missing TFs show "—")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Timeframe.CORE_MTF_TIMEFRAMES.forEach { tf ->
                                val bias = scan.mtf.biases[tf]
                                val color = when (bias) {
                                    SignalDirection.BUY -> BuyGreen
                                    SignalDirection.SELL -> SellRed
                                    SignalDirection.WAIT -> WaitAmber
                                    null -> TextTertiary
                                }
                                MetricCell(tf.label, bias?.name?.take(1) ?: "—", color, Modifier.weight(1f))
                            }
                        }
                        if (scan.mtf.missingTimeframes.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${strings.missingTimeframes}: ${scan.mtf.missingTimeframes.joinToString { it.label }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WaitAmber
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${strings.shortTerm}: ${scan.mtf.shortTermTrend.name} | ${strings.mediumTerm}: ${scan.mtf.mediumTermTrend.name} | ${strings.longTerm}: ${scan.mtf.longTermTrend.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        val usePt = strings.language == AppLanguage.PT
                        Text(
                            text = "${strings.regimeLabel}: ${if (usePt) scan.marketRegime.labelPt else scan.marketRegime.labelEn} • ${strings.uncertaintyLabel}: ${scan.uncertaintyLevel.name} • SMC: ${scan.smcSnapshot.latestEventLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldPrimary
                        )
                        Text(
                            text = "${strings.bullWeightLabel} ${scan.scenario.bullishWeight}% / ${strings.neutralWeightLabel} ${scan.scenario.neutralWeight}% / ${strings.bearWeightLabel} ${scan.scenario.bearishWeight}% (evidência, não prob.)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                        val conflicts = ((if (usePt) scan.mtf.conflictsPt else scan.mtf.conflictsEn) +
                            (if (usePt) scan.scenario.conflictsPt else scan.scenario.conflictsEn)).distinct()
                        if (conflicts.isNotEmpty()) {
                            Text(conflicts.first(), style = MaterialTheme.typography.bodySmall, color = SellRed)
                        }
                        if (scan.dataIsStale) {
                            Text(strings.staleDataWarning, style = MaterialTheme.typography.labelSmall, color = WaitAmber)
                        }
                        Spacer(Modifier.height(8.dp))
                        ScoreBreakdownPanel(scan.score, strings)
                    }
                }
            }

            if (filteredSignals.isEmpty()) {
                item {
                    EmptyStatePanel(Icons.Default.Radar, strings.noSignalsYet)
                }
            } else {
                items(filteredSignals, key = { it.id.ifBlank { "${it.symbol}_${it.dedupKey}" } }) { sig ->
                    SignalDetailCard(
                        signal = sig,
                        strings = strings,
                        onInspectChart = { onSelectChart(sig.symbol) },
                        onInvalidate = { onInvalidate(sig.id) }
                    )
                }
            }
        }
    }
}

// Screen 7: All-Market Scanner Screen
@Composable
fun AllMarketScannerScreen(
    strings: AppStrings,
    connectionStatus: ConnectionStatus,
    diagnostics: DerivDiagnostics,
    markets: List<DiscoveredMarket>,
    liveScans: Map<String, LiveScanResult>,
    isScanning: Boolean,
    autoScanEnabled: Boolean,
    scanIntervalSeconds: Int,
    lastScanMs: Long?,
    onScanNow: () -> Unit,
    onReconnect: () -> Unit,
    onToggleAutoScan: (Boolean) -> Unit,
    onChangeInterval: (Int) -> Unit,
    onToggleMarketEnabled: (String, Boolean) -> Unit,
    onSelectChart: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.scannerTitle, strings, connectionStatus, onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (autoScanEnabled) strings.autoScannerActive else strings.autoScannerPaused,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (autoScanEnabled) BuyGreen else WaitAmber
                            )
                            Text(
                                text = "${strings.lastScan}: ${FormatUtils.time(lastScanMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                        Switch(
                            checked = autoScanEnabled,
                            onCheckedChange = onToggleAutoScan,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = GoldPrimary,
                                checkedThumbColor = TextOnGold
                            ),
                            modifier = Modifier.testTag("scanner_auto_toggle")
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(strings.scanInterval, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AppConfigConstants.SCAN_INTERVAL_OPTIONS_SECONDS) { sec ->
                            FilterChip(
                                selected = sec == scanIntervalSeconds,
                                onClick = { onChangeInterval(sec) },
                                label = { Text("${sec}s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary,
                                    selectedLabelColor = TextOnGold
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    GoldPrimaryButton(
                        text = if (isScanning) strings.scanning else strings.scanNow,
                        onClick = onScanNow,
                        loading = isScanning,
                        icon = if (isScanning) Icons.Default.Pause else Icons.Default.Refresh,
                        modifier = Modifier.testTag("scanner_manual_scan_button")
                    )
                }
            }

            // Live Deriv Connection Diagnostic Panel
            item {
                TerminalCard(
                    modifier = Modifier.testTag("deriv_diagnostic_panel"),
                    goldBorder = diagnostics.status == ConnectionStatus.ERROR
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.diagnosticsTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = GoldBright
                            )
                            Text(
                                text = strings.diagPublicNoAuth,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                        ConnectionStatusPill(diagnostics.status, strings)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(strings.diagEndpoint, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Text(
                        text = diagnostics.endpoint,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricCell(
                            strings.diagDiscovered,
                            diagnostics.discoveredMarketsCount.toString(),
                            if (diagnostics.discoveredMarketsCount > 0) GoldBright else TextSecondary,
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            strings.diagLiveTicks,
                            diagnostics.liveTickMarketsCount.toString(),
                            if (diagnostics.liveTickMarketsCount > 0) BuyGreen else WaitAmber,
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            strings.diagLastTick,
                            FormatUtils.time(diagnostics.lastTickEpochMs),
                            if (diagnostics.lastTickEpochMs != null) TextPrimary else TextTertiary,
                            Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(strings.diagLastError, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Text(
                        text = diagnostics.lastErrorMessage?.takeIf { it.isNotBlank() } ?: strings.diagNoError,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = if (!diagnostics.lastErrorMessage.isNullOrBlank()) SellRed else BuyGreen
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onReconnect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("deriv_diag_reconnect_button"),
                        border = BorderStroke(1.dp, CardBorderGold),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldBright)
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Default.Cable,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.diagReconnect)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.discoveredSymbols, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${markets.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = GoldBright
                    )
                }
            }

            if (markets.isEmpty()) {
                item {
                    EmptyStatePanel(Icons.Default.Radar, strings.noLivePriceYet)
                }
            }

            items(markets, key = { it.symbol }) { market ->
                val scan = liveScans[market.symbol]
                TerminalCard(
                    onClick = { onSelectChart(market.symbol) },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(market.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "${market.symbol} • ${market.provider}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (market.available) TextTertiary else SellRed
                            )
                        }
                        Switch(
                            checked = market.enabled,
                            onCheckedChange = { onToggleMarketEnabled(market.symbol, it) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = BuyGreen,
                                checkedThumbColor = TextOnGold
                            )
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MetricCell(
                            strings.livePrice,
                            market.lastPrice?.let { FormatUtils.price(it) } ?: "—",
                            GoldBright,
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            strings.mtfBias,
                            if (scan != null) "${scan.mtf.agreementCount}/${scan.mtf.availableTimeframesCount} ${scan.mtf.status.name.take(5)}" else "—",
                            when (scan?.mtf?.status) {
                                MtfConfirmationStatus.ALIGNED -> BuyGreen
                                MtfConfirmationStatus.PARTIAL -> WaitAmber
                                MtfConfirmationStatus.CONFLICTING -> SellRed
                                null -> TextTertiary
                            },
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            strings.dataQuality,
                            scan?.let { "${it.dataQualityScore}%" } ?: "—",
                            if ((scan?.dataQualityScore ?: 0) >= 60) BuyGreen else WaitAmber,
                            Modifier.weight(0.75f)
                        )
                        DirectionBadge(scan?.direction ?: SignalDirection.WAIT, strings, compact = true)
                    }

                    if (scan != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${strings.marketConditionTitle}: ${strings.marketConditionLabel(scan.marketCondition.code)} • ${strings.confidence}: ${scan.score.total}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    if (!market.available || !market.marketOpen) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = market.unavailableReason ?: strings.unavailableOnProvider,
                            style = MaterialTheme.typography.bodySmall,
                            color = WaitAmber
                        )
                    } else if (!market.receivingLiveTicks && market.lastTickEpochMs == null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.noLivePriceYet,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    } else if (!market.isDataFresh()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.staleDataWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = SellRed
                        )
                    }
                }
            }
        }
    }
}
