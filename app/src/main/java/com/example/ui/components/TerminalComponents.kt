package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.auth.onGoogleSignInClicked
import com.example.core.data.ConnectionStatus
import com.example.core.data.PredictiveScenarioSnapshot
import com.example.core.data.SignalDirection
import com.example.core.data.SignalScoreBreakdown
import com.example.core.data.SmartMoneySnapshot
import com.example.core.data.TradingSignal
import com.example.core.data.UncertaintyLevel
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.BuyGreenContainer
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardBorderGold
import com.example.ui.theme.CardSurface
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SellRed
import com.example.ui.theme.SellRedContainer
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber
import com.example.ui.theme.WaitAmberContainer
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    fun price(value: Double?): String {
        if (value == null || !value.isFinite() || value <= 0.0) return "—"
        return when {
            value >= 10_000 -> String.format(Locale.US, "%,.2f", value)
            value >= 100 -> String.format(Locale.US, "%.2f", value)
            value >= 10 -> String.format(Locale.US, "%.3f", value)
            else -> String.format(Locale.US, "%.5f", value)
        }
    }

    fun currency(value: Double): String = String.format(Locale.US, "$%.2f", value)

    fun percent(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        val prefix = if (value > 0) "+" else ""
        return "$prefix${String.format(Locale.US, "%.2f%%", value)}"
    }

    fun time(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        return fmt.format(Date(epochMs))
    }

    fun dateTime(timestamp: Timestamp?): String {
        val ms = timestamp?.toDate()?.time ?: return "—"
        val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.US)
        return fmt.format(Date(ms))
    }
}

@Composable
fun TerminalCard(
    modifier: Modifier = Modifier,
    goldBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(1.dp, if (goldBorder) CardBorderGold else CardBorder)
    if (onClick != null) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick),
            shape = MaterialTheme.shapes.medium,
            color = CardSurface,
            border = border,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = CardSurface,
            border = border,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun ConnectionStatusPill(
    status: ConnectionStatus,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val (label, dotColor, bgColor) = when (status) {
        ConnectionStatus.CONNECTED -> Triple(strings.statusConnected, BuyGreen, BuyGreenContainer)
        ConnectionStatus.SCANNING -> Triple(strings.statusScanning, GoldBright, GoldContainer)
        ConnectionStatus.CONNECTING -> Triple(strings.statusConnecting, WaitAmber, WaitAmberContainer)
        ConnectionStatus.RECONNECTING -> Triple(strings.statusReconnecting, WaitAmber, WaitAmberContainer)
        ConnectionStatus.DISCONNECTED -> Triple(strings.statusDisconnected, TextTertiary, CardSurface)
        ConnectionStatus.ERROR -> Triple(strings.statusError, SellRed, SellRedContainer)
    }

    val pulseTransition = rememberInfiniteTransition(label = "live_pulse")
    val shouldPulse = status == ConnectionStatus.CONNECTED || status == ConnectionStatus.SCANNING || status == ConnectionStatus.CONNECTING || status == ConnectionStatus.RECONNECTING
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (shouldPulse) 0.35f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    val animatedBg by animateColorAsState(bgColor, label = "pill_bg")

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50.dp),
        color = animatedBg,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DirectionBadge(
    direction: SignalDirection,
    strings: AppStrings,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val (text, fg, bg, icon) = when (direction) {
        SignalDirection.BUY -> Quad(if (compact) "BUY" else strings.buy, BuyGreen, BuyGreenContainer, Icons.Default.ArrowUpward)
        SignalDirection.SELL -> Quad(if (compact) "SELL" else strings.sell, SellRed, SellRedContainer, Icons.Default.ArrowDownward)
        SignalDirection.WAIT -> Quad(if (compact) "WAIT" else strings.wait, WaitAmber, WaitAmberContainer, Icons.Default.HourglassTop)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = fg,
                modifier = Modifier.size(if (compact) 12.dp else 14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun GoldPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = GoldPrimary,
            contentColor = TextOnGold,
            disabledContainerColor = GoldPrimary.copy(alpha = 0.35f),
            disabledContentColor = TextOnGold.copy(alpha = 0.55f)
        )
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = TextOnGold,
                strokeWidth = 2.dp
            )
        } else {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GoogleSignInButton(
    label: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }

    GoldPrimaryButton(
        text = label,
        onClick = {
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                onAuthCancelled = {
                    isLoading = false
                }
            )
        },
        loading = isLoading,
        icon = Icons.Default.VerifiedUser,
        modifier = modifier.testTag("google_sign_in_button")
    )
}

@Composable
fun TerminalTopBar(
    title: String,
    strings: AppStrings,
    connectionStatus: ConnectionStatus? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    Surface(
        color = MidnightNavy,
        tonalElevation = 2.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("topbar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = GoldBright
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (connectionStatus != null) {
                    ConnectionStatusPill(connectionStatus, strings)
                    Spacer(Modifier.width(4.dp))
                }
                actions()
            }
            HorizontalDivider(color = CardBorder, thickness = 1.dp)
        }
    }
}

@Composable
fun DisclaimerBanner(strings: AppStrings, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = GoldContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, CardBorderGold.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = GoldBright,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = strings.disclaimerShort,
                style = MaterialTheme.typography.bodySmall,
                color = GoldBright.copy(alpha = 0.92f)
            )
        }
    }
}

@Composable
fun MetricCell(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SignalDetailCard(
    signal: TradingSignal,
    strings: AppStrings,
    modifier: Modifier = Modifier,
    livePrice: Double? = null,
    onInspectChart: (() -> Unit)? = null,
    onInvalidate: (() -> Unit)? = null
) {
    val dir = signal.directionEnum
    val explanation = if (strings.language == AppLanguage.PT) signal.explanationPt else signal.explanationEn
    val accent = when (dir) {
        SignalDirection.BUY -> BuyGreen
        SignalDirection.SELL -> SellRed
        SignalDirection.WAIT -> WaitAmber
    }

    TerminalCard(
        modifier = modifier.testTag("signal_card_${signal.symbol}"),
        goldBorder = signal.confidenceScore >= 75L && dir != SignalDirection.WAIT,
        onClick = onInspectChart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = signal.marketName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${signal.symbol} • ${signal.timeframe} • ${signal.strategyVersion.ifBlank { "INTEL_3.0" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (signal.isProvisional || signal.status == "PROVISIONAL") {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = WaitAmberContainer,
                        border = BorderStroke(1.dp, WaitAmber.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = strings.provisionalBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = WaitAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
                DirectionBadge(dir, strings, compact = true)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricCell(strings.originalEntry, FormatUtils.price(signal.immutableEntry), GoldBright, Modifier.weight(1f))
            MetricCell(strings.stopLoss, FormatUtils.price(signal.stopLoss), SellRed, Modifier.weight(1f))
            MetricCell("R:R", if (signal.riskReward > 0) "1:${String.format(Locale.US, "%.1f", signal.riskReward)}" else "—", GoldBright, Modifier.weight(0.75f))
            MetricCell(strings.confidence, "${signal.confidenceScore}/100", accent, Modifier.weight(0.85f))
        }

        if (dir != SignalDirection.WAIT) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val zLow = signal.effectiveZoneLow
                val zHigh = signal.effectiveZoneHigh
                Text(
                    text = "${strings.entryZone}: ${FormatUtils.price(zLow)} – ${FormatUtils.price(zHigh)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = TextSecondary
                )
                if (livePrice != null && livePrice > 0.0) {
                    Text(
                        text = "${strings.livePrice}: ${FormatUtils.price(livePrice)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = GoldBright
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MidnightNavy)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCell("TP1", FormatUtils.price(signal.tp1), BuyGreen, Modifier.weight(1f))
                MetricCell("TP2", FormatUtils.price(signal.tp2), BuyGreen, Modifier.weight(1f))
                MetricCell("TP3", FormatUtils.price(signal.tp3), BuyGreen, Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = GoldContainer.copy(alpha = 0.45f)
        ) {
            Text(
                text = strings.verifiedDataBadge,
                style = MaterialTheme.typography.labelSmall,
                color = GoldBright,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = explanation,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        if (signal.missedEntryReason.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${strings.missedEntryReason}: ${signal.missedEntryReason}",
                style = MaterialTheme.typography.bodySmall,
                color = WaitAmber
            )
        }
        if (signal.invalidationReason.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${strings.invalidationReason}: ${signal.invalidationReason}",
                style = MaterialTheme.typography.bodySmall,
                color = SellRed
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "${strings.marketConditionTitle}: ${strings.marketConditionLabel(signal.marketCondition)}" +
                if (signal.uncertaintyLevel.isNotBlank()) " • ${strings.uncertaintyLabel}: ${signal.uncertaintyLevel}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = GoldBright.copy(alpha = 0.85f)
        )
        if (signal.smcSummary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = signal.smcSummary,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        if (signal.scenarioSummary.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = signal.scenarioSummary,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val steps = signal.stateHistory.split("|").filter { it.isNotBlank() }.size
            Text(
                text = "${signal.status} • ${FormatUtils.dateTime(signal.createdAt)}" + if (steps > 1) " ($steps steps)" else "",
                style = MaterialTheme.typography.labelSmall,
                color = GoldPrimary
            )
            if (onInvalidate != null && signal.statusEnum.isActionableActive) {
                Text(
                    text = strings.invalidateSignal,
                    style = MaterialTheme.typography.labelSmall,
                    color = SellRed,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onInvalidate)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun ScoreBreakdownPanel(
    score: SignalScoreBreakdown,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "${strings.scoreBreakdown} (${score.total}/100)",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright
        )
        Text(
            text = strings.notWinProbability,
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
        )
        ScoreRow(strings.scoreTrend, score.trendScore, 20)
        ScoreRow(strings.scoreMomentum, score.momentumScore, 15)
        ScoreRow(strings.scoreStructure, score.structureScore, 15)
        ScoreRow(strings.scoreVolatility, score.volatilityScore, 10)
        ScoreRow(strings.scoreEntryQuality, score.entryQualityScore, 15)
        ScoreRow(strings.scoreRiskReward, score.riskRewardScore, 10)
        ScoreRow(strings.scoreMtf, score.mtfScore, 15)
    }
}

@Composable
private fun ScoreRow(label: String, value: Int, max: Int) {
    val progress = (value.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    val tint = when {
        progress >= 0.7f -> BuyGreen
        progress >= 0.4f -> WaitAmber
        else -> SellRed
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                "$value/$max",
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
        Spacer(Modifier.height(2.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = tint,
            trackColor = MidnightNavy
        )
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier
) {
    TerminalCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(GoldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = GoldBright, modifier = Modifier.size(26.dp))
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun EvidenceWeightBar(
    bullWeight: Int,
    bearWeight: Int,
    neutralWeight: Int,
    modifier: Modifier = Modifier
) {
    val total = (bullWeight + bearWeight + neutralWeight).coerceAtLeast(1).toFloat()
    val bullF = (bullWeight / total).coerceAtLeast(0.02f)
    val neutF = (neutralWeight / total).coerceAtLeast(0.02f)
    val bearF = (bearWeight / total).coerceAtLeast(0.02f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MidnightNavy)
    ) {
        if (bullWeight > 0) {
            Box(Modifier.weight(bullF).height(8.dp).background(BuyGreen))
        }
        if (neutralWeight > 0) {
            Box(Modifier.weight(neutF).height(8.dp).background(WaitAmber.copy(alpha = 0.8f)))
        }
        if (bearWeight > 0) {
            Box(Modifier.weight(bearF).height(8.dp).background(SellRed))
        }
    }
}

@Composable
fun SmcAnalysisCard(
    smc: SmartMoneySnapshot,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val usePt = strings.language == AppLanguage.PT
    TerminalCard(modifier = modifier.testTag("smc_analysis_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.smcTitle, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                Text(strings.smcSubtitle, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
            }
            DirectionBadge(smc.structuralBias, strings, compact = true)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricCell(strings.smcBiasLabel, smc.structuralBias.name, when (smc.structuralBias) {
                SignalDirection.BUY -> BuyGreen
                SignalDirection.SELL -> SellRed
                SignalDirection.WAIT -> WaitAmber
            }, Modifier.weight(1f))
            MetricCell(strings.smcOrderBlocks, "${smc.orderBlocks.size}", GoldBright, Modifier.weight(0.9f))
            MetricCell(strings.smcFvgs, "${smc.fairValueGaps.size}", TextPrimary, Modifier.weight(0.9f))
        }
        if (smc.events.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            smc.events.takeLast(3).reversed().forEach { ev ->
                val label = if (usePt) ev.type.labelPt else ev.type.labelEn
                val evColor = if (ev.type.name.contains("BULL")) BuyGreen else SellRed
                Text(
                    text = "• $label @ ${FormatUtils.price(ev.level)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = evColor
                )
            }
        } else {
            Spacer(Modifier.height(6.dp))
            Text(strings.smcNoEvents, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
        }
        if (smc.hasRecentBullishSweep || smc.hasRecentBearishSweep || smc.nearBullishOrderBlock || smc.nearBearishOrderBlock) {
            Spacer(Modifier.height(6.dp))
            val tags = buildList {
                if (smc.hasRecentBullishSweep) add(if (usePt) "Sweep Alta" else "Bull Sweep")
                if (smc.hasRecentBearishSweep) add(if (usePt) "Sweep Baixa" else "Bear Sweep")
                if (smc.nearBullishOrderBlock) add(if (usePt) "Perto OB Alta" else "Near Bull OB")
                if (smc.nearBearishOrderBlock) add(if (usePt) "Perto OB Baixa" else "Near Bear OB")
            }
            Text(tags.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = GoldPrimary)
        }
    }
}

@Composable
fun PredictiveScenarioCard(
    scenario: PredictiveScenarioSnapshot,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val usePt = strings.language == AppLanguage.PT
    val uncColor = when (scenario.uncertaintyLevel) {
        UncertaintyLevel.LOW -> BuyGreen
        UncertaintyLevel.MODERATE -> WaitAmber
        UncertaintyLevel.HIGH -> SellRed
    }
    val conflicts = if (usePt) scenario.conflictsPt else scenario.conflictsEn
    val regimeText = if (usePt) scenario.regime.labelPt else scenario.regime.labelEn

    TerminalCard(
        modifier = modifier.testTag("predictive_scenario_card"),
        goldBorder = scenario.uncertaintyLevel == UncertaintyLevel.LOW
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.scenarioTitle, style = MaterialTheme.typography.titleSmall, color = GoldBright)
                Text(strings.evidenceWeightDisclaimer, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = uncColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, uncColor.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "${strings.uncertaintyLabel}: ${scenario.uncertaintyLevel.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = uncColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        EvidenceWeightBar(scenario.bullishWeight, scenario.bearishWeight, scenario.neutralWeight)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${strings.bullWeightLabel} ${scenario.bullishWeight}%", style = MaterialTheme.typography.labelSmall, color = BuyGreen)
            Text("${strings.neutralWeightLabel} ${scenario.neutralWeight}%", style = MaterialTheme.typography.labelSmall, color = WaitAmber)
            Text("${strings.bearWeightLabel} ${scenario.bearishWeight}%", style = MaterialTheme.typography.labelSmall, color = SellRed)
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricCell(strings.regimeLabel, regimeText, GoldBright, Modifier.weight(1f))
            MetricCell("R²", String.format(Locale.US, "%.2f", scenario.regressionRSquared), TextPrimary, Modifier.weight(0.7f))
            MetricCell("Z-Score", String.format(Locale.US, "%+.2f", scenario.returnZScore), TextPrimary, Modifier.weight(0.8f))
            MetricCell("Vol %", String.format(Locale.US, "%.0f%%", scenario.volatilityPercentile), TextSecondary, Modifier.weight(0.75f))
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricCell(
                "${strings.expectedRange} (${scenario.horizonBars}b)",
                "${FormatUtils.price(scenario.expectedRangeLow)} – ${FormatUtils.price(scenario.expectedRangeHigh)}",
                TextPrimary,
                Modifier.weight(1.4f)
            )
            MetricCell(
                strings.invalidationLevel,
                FormatUtils.price(scenario.invalidationLevel),
                SellRed,
                Modifier.weight(1f)
            )
        }

        if (conflicts.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(strings.conflictingEvidence, style = MaterialTheme.typography.labelSmall, color = WaitAmber, fontWeight = FontWeight.SemiBold)
            conflicts.take(3).forEach { msg ->
                Text("• $msg", style = MaterialTheme.typography.bodySmall, color = WaitAmber.copy(alpha = 0.9f))
            }
        }
    }
}

