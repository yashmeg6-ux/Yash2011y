package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.data.ScreenshotAnalysis
import com.example.core.data.UiState
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.ui.components.DirectionBadge
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FormatUtils
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MetricCell
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.CardBorder
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.SellRedContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.WaitAmber
import com.example.ui.theme.WaitAmberContainer

// Screen 8: Gemini Vision Screenshot Scanner
@Composable
fun ScreenshotScannerScreen(
    strings: AppStrings,
    selectedBitmap: Bitmap?,
    aiState: UiState<ScreenshotAnalysis>,
    history: List<ScreenshotAnalysis>,
    onImagePicked: (Uri) -> Unit,
    onAnalyzeClicked: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    // Zero-permission Android Photo Picker (Google Play compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImagePicked(uri)
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.screenshotTitle, strings, onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Text(strings.screenshotSubtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(12.dp))

                    if (selectedBitmap != null) {
                        Image(
                            bitmap = selectedBitmap.asImageBitmap(),
                            contentDescription = strings.screenshotTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MidnightNavy)
                        )
                        Spacer(Modifier.height(12.dp))
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MidnightNavy),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(34.dp))
                                Text("TradingView / Deriv", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, GoldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_screenshot_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(strings.selectScreenshot, color = GoldBright)
                    }

                    Spacer(Modifier.height(10.dp))

                    GoldPrimaryButton(
                        text = if (aiState is UiState.Loading) strings.analyzingChart else strings.analyzeChart,
                        onClick = onAnalyzeClicked,
                        enabled = selectedBitmap != null && aiState !is UiState.Loading,
                        loading = aiState is UiState.Loading,
                        icon = Icons.Default.AutoAwesome,
                        modifier = Modifier.testTag("analyze_screenshot_button")
                    )
                }
            }

            when (aiState) {
                is UiState.Loading -> {
                    item {
                        TerminalCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = GoldPrimary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                Text(strings.analyzingChart, style = MaterialTheme.typography.bodyMedium, color = GoldBright)
                            }
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = SellRedContainer,
                            border = BorderStroke(1.dp, SellRed.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = SellRed,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    item {
                        ScreenshotResultCard(aiState.data, strings, highlight = true)
                    }
                }
                UiState.Idle -> Unit
            }

            item {
                Text(strings.screenshotHistory, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }

            if (history.isEmpty()) {
                item {
                    EmptyStatePanel(Icons.Default.AutoAwesome, strings.screenshotSubtitle)
                }
            } else {
                items(history, key = { it.id.ifBlank { "${it.detectedSymbol}_${it.createdAt}" } }) { item ->
                    ScreenshotResultCard(item, strings, highlight = false)
                }
            }

            item { DisclaimerBanner(strings) }
        }
    }
}

@Composable
private fun ScreenshotResultCard(
    analysis: ScreenshotAnalysis,
    strings: AppStrings,
    highlight: Boolean
) {
    val explanation = if (strings.language == AppLanguage.PT) analysis.explanationPt else analysis.explanationEn

    TerminalCard(goldBorder = highlight) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(analysis.detectedSymbol, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    "${analysis.timeframe.ifBlank { "—" }} • ${strings.confidence}: ${analysis.confidenceScore}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }
            DirectionBadge(analysis.directionEnum, strings, compact = true)
        }

        if (!analysis.sufficientData) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WaitAmberContainer,
                border = BorderStroke(1.dp, WaitAmber.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.insufficientDataWarning,
                    style = MaterialTheme.typography.bodySmall,
                    color = WaitAmber,
                    modifier = Modifier.padding(8.dp)
                )
            }
        } else if (analysis.entryPrice > 0.0) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCell(strings.entry, FormatUtils.price(analysis.entryPrice), GoldBright, Modifier.weight(1f))
                MetricCell(strings.stopLoss, FormatUtils.price(analysis.stopLoss), SellRed, Modifier.weight(1f))
                MetricCell("TP1", FormatUtils.price(analysis.tp1), BuyGreen, Modifier.weight(1f))
                MetricCell("TP2", FormatUtils.price(analysis.tp2), BuyGreen, Modifier.weight(1f))
            }
        }

        if (analysis.priceStructure.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("${strings.priceStructure}: ${analysis.priceStructure}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        if (analysis.visibleIndicators.isNotBlank()) {
            Text("${strings.visibleIndicators}: ${analysis.visibleIndicators}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        if (analysis.supportLevels.isNotBlank()) {
            Text("${strings.supportLevels}: ${analysis.supportLevels}", style = MaterialTheme.typography.bodySmall, color = BuyGreen)
        }
        if (analysis.resistanceLevels.isNotBlank()) {
            Text("${strings.resistanceLevels}: ${analysis.resistanceLevels}", style = MaterialTheme.typography.bodySmall, color = SellRed)
        }

        Spacer(Modifier.height(8.dp))
        Text(explanation, style = MaterialTheme.typography.bodySmall, color = TextPrimary)

        if (analysis.liveComparison.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = GoldContainer,
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.CompareArrows, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${strings.compareWithLive}: ${analysis.liveComparison}",
                        style = MaterialTheme.typography.bodySmall,
                        color = GoldBright
                    )
                }
            }
        }
    }
}
