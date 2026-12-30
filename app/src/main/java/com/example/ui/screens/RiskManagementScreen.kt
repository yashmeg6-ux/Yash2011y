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
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.analysis.AdaptiveRiskEngine
import com.example.core.data.DiscoveredMarket
import com.example.core.data.LiveScanResult
import com.example.core.data.MarketRegime
import com.example.core.data.UncertaintyLevel
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.FormatUtils
import com.example.ui.components.GoldPrimaryButton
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
import com.example.ui.theme.WaitAmber
import com.example.ui.theme.WaitAmberContainer
import java.util.Locale

// Screen 11: Adaptive Risk Management Calculator (ATR + regime + contract specs)
@Composable
fun RiskManagementScreen(
    strings: AppStrings,
    markets: List<DiscoveredMarket>,
    activeSignalsCount: Int = 0,
    initialBalance: Double,
    initialRiskPercent: Double,
    initialMaxDailyLossPercent: Double,
    onSaveRiskProfile: (Double, Double, Double) -> Unit,
    onBack: (() -> Unit)? = null,
    liveScans: Map<String, LiveScanResult> = emptyMap()
) {
    var balanceText by remember(initialBalance) { mutableStateOf(String.format(Locale.US, "%.2f", initialBalance)) }
    var riskPercent by remember(initialRiskPercent) { mutableDoubleStateOf(initialRiskPercent.coerceIn(0.25, 5.0)) }
    var maxDailyLoss by remember(initialMaxDailyLossPercent) { mutableDoubleStateOf(initialMaxDailyLossPercent.coerceIn(1.0, 15.0)) }
    var stopDistanceText by remember { mutableStateOf("20.0") }
    var useAutoAtrStop by remember { mutableStateOf(true) }
    var selectedMarketSymbol by remember { mutableStateOf(markets.firstOrNull()?.symbol ?: "R_75") }

    val selectedMarket = markets.firstOrNull { it.symbol == selectedMarketSymbol } ?: markets.firstOrNull()
    val liveScan = liveScans[selectedMarket?.symbol ?: selectedMarketSymbol]
    val liveAtr = liveScan?.indicators?.atr14
    val regime = liveScan?.marketRegime ?: MarketRegime.RANGING
    val uncertainty = liveScan?.uncertaintyLevel ?: UncertaintyLevel.MODERATE
    val balance = balanceText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: initialBalance
    val manualStop = if (useAutoAtrStop && liveAtr != null && liveAtr > 0.0) {
        null
    } else {
        stopDistanceText.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 20.0
    }

    val plan = remember(balance, riskPercent, maxDailyLoss, selectedMarket, liveAtr, manualStop, regime, uncertainty, activeSignalsCount) {
        AdaptiveRiskEngine.calculate(
            accountBalanceUsd = balance,
            baseRiskPercent = riskPercent,
            maxDailyLossPercent = maxDailyLoss,
            market = selectedMarket,
            atr = liveAtr,
            manualStopDistancePoints = manualStop,
            regime = regime,
            uncertainty = uncertainty,
            activeSignalsCount = activeSignalsCount
        )
    }
    val usePt = strings.language == AppLanguage.PT
    val planWarnings = if (usePt) plan.warningsPt else plan.warningsEn

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.riskTitle, strings, onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Text(strings.riskSubtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))

                    // Reference balance presets $10-$50
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10.0, 20.0, 25.0, 50.0).forEach { amt ->
                            FilterChip(
                                selected = kotlin.math.abs(balance - amt) < 0.01,
                                onClick = { balanceText = String.format(Locale.US, "%.2f", amt) },
                                label = { Text("$${amt.toInt()}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary,
                                    selectedLabelColor = TextOnGold
                                ),
                                modifier = Modifier.testTag("risk_preset_${amt.toInt()}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text(strings.accountBalanceLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("risk_balance_input")
                    )

                    Spacer(Modifier.height(12.dp))
                    Text("${strings.riskPerTradeLabel}: ${String.format(Locale.US, "%.2f%%", riskPercent)}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Slider(
                        value = riskPercent.toFloat(),
                        onValueChange = { riskPercent = it.toDouble() },
                        valueRange = 0.25f..5.0f,
                        colors = SliderDefaults.colors(thumbColor = GoldBright, activeTrackColor = GoldPrimary)
                    )

                    Spacer(Modifier.height(8.dp))
                    Text("${strings.maxDailyLossLabel}: ${String.format(Locale.US, "%.1f%%", maxDailyLoss)}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Slider(
                        value = maxDailyLoss.toFloat(),
                        onValueChange = { maxDailyLoss = it.toDouble() },
                        valueRange = 1.0f..15.0f,
                        colors = SliderDefaults.colors(thumbColor = SellRed, activeTrackColor = SellRed)
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.autoAtrStopLabel, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = if (liveAtr != null && liveAtr > 0.0) {
                                    "ATR=${FormatUtils.price(liveAtr)} × ${String.format(Locale.US, "%.1f", plan.atrStopMultiplier)} (${if (usePt) regime.labelPt else regime.labelEn})"
                                } else {
                                    if (usePt) "Aguardando ATR ao vivo (usando manual)" else "Awaiting live ATR (using manual)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = useAutoAtrStop,
                            onCheckedChange = { useAutoAtrStop = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = GoldPrimary, checkedThumbColor = TextOnGold)
                        )
                    }

                    if (!useAutoAtrStop || liveAtr == null || liveAtr <= 0.0) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = stopDistanceText,
                            onValueChange = { stopDistanceText = it },
                            label = { Text(strings.stopDistanceLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                Text(strings.activeMarkets, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(markets, key = { it.symbol }) { m ->
                        FilterChip(
                            selected = m.symbol == selectedMarketSymbol,
                            onClick = { selectedMarketSymbol = m.symbol },
                            label = { Text(m.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = TextOnGold
                            )
                        )
                    }
                }
            }

            item {
                TerminalCard(goldBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricCell(strings.riskAmount, FormatUtils.currency(plan.riskAmountUsd), GoldBright, Modifier.weight(1f))
                        MetricCell(strings.maxDailyLossAmount, FormatUtils.currency(plan.dailyLossCapUsd), SellRed, Modifier.weight(1f))
                        MetricCell(strings.riskScaledNote, "${(plan.riskScaleFactor * 100).toInt()}%", if (plan.riskScaleFactor < 1.0) WaitAmber else BuyGreen, Modifier.weight(0.9f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricCell(
                            strings.suggestedSize,
                            String.format(Locale.US, "%.4f lot", plan.roundedLot),
                            BuyGreen,
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            "Stop Distance",
                            FormatUtils.price(plan.stopDistancePoints),
                            GoldBright,
                            Modifier.weight(0.9f)
                        )
                        MetricCell(
                            "Min Lot / Stake",
                            "${plan.minLot} / $${String.format(Locale.US, "%.2f", plan.minStakeUsd)}",
                            TextPrimary,
                            Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell(
                            strings.activeExposure,
                            "${FormatUtils.currency(plan.combinedActiveExposureUsd)} ($activeSignalsCount)",
                            if (plan.exceedsDailyCap) SellRed else BuyGreen,
                            Modifier.weight(1f)
                        )
                        MetricCell(
                            "Eff. Risk %",
                            String.format(Locale.US, "%.2f%%", plan.effectiveRiskPercent),
                            if (plan.riskScaleFactor < 1.0) WaitAmber else TextPrimary,
                            Modifier.weight(1f)
                        )
                    }

                    if (planWarnings.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        planWarnings.forEach { warn ->
                            val isSevere = plan.exceedsDailyCap && warn.contains("RISCO EXCESSIVO", ignoreCase = true) ||
                                warn.contains("EXCESSIVE RISK", ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSevere) SellRed.copy(alpha = 0.14f) else WaitAmberContainer,
                                border = BorderStroke(1.dp, (if (isSevere) SellRed else WaitAmber).copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            ) {
                                Text(
                                    text = warn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSevere) SellRed else WaitAmber,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "✓ ${strings.contractSpecVerified} (${selectedMarket?.symbol})",
                            style = MaterialTheme.typography.bodySmall,
                            color = BuyGreen
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(strings.potentialTargets, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricCell("TP1 (1.5R)", "+${FormatUtils.currency(plan.tp1Usd)}", BuyGreen, Modifier.weight(1f))
                        MetricCell("TP2 (2.5R)", "+${FormatUtils.currency(plan.tp2Usd)}", BuyGreen, Modifier.weight(1f))
                        MetricCell("TP3 (4.0R)", "+${FormatUtils.currency(plan.tp3Usd)}", BuyGreen, Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(14.dp))
                    GoldPrimaryButton(
                        text = strings.saveRiskProfile,
                        onClick = { onSaveRiskProfile(balance, riskPercent, maxDailyLoss) },
                        icon = Icons.Default.Save,
                        modifier = Modifier.testTag("save_risk_profile_button")
                    )
                }
            }

            item { DisclaimerBanner(strings) }
        }
    }
}
