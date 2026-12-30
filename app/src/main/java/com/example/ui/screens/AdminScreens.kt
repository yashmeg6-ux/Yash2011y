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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.app.AppConfigConstants
import com.example.core.data.AppConfig
import com.example.core.data.AuditLog
import com.example.core.data.ConnectionStatus
import com.example.core.data.DiscoveredMarket
import com.example.core.data.TradingSignal
import com.example.core.data.UiState
import com.example.core.data.UserProfile
import com.example.core.i18n.AppStrings
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.FormatUtils
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.MetricCell
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.navigation.AppRoutes
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.BuyGreenContainer
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.SellRedContainer
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

// Screen 15: Admin Login / Role Verification Gate (No hardcoded passwords, zero self-escalation)
@Composable
fun AdminLoginScreen(
    strings: AppStrings,
    userEmail: String,
    isVerifiedAdmin: Boolean,
    onOpenAdminDashboard: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.adminLoginTitle, strings, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TerminalCard(goldBorder = isVerifiedAdmin) {
                Icon(
                    imageVector = if (isVerifiedAdmin) Icons.Default.VerifiedUser else Icons.Default.Block,
                    contentDescription = null,
                    tint = if (isVerifiedAdmin) BuyGreen else SellRed,
                    modifier = Modifier.size(42.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(strings.adminLoginTitle, style = MaterialTheme.typography.headlineMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                Text(strings.adminLoginSubtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Text("Account: $userEmail", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Spacer(Modifier.height(12.dp))

                if (isVerifiedAdmin) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = BuyGreenContainer,
                        border = BorderStroke(1.dp, BuyGreen.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.adminAuthorizedBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = BuyGreen,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    GoldPrimaryButton(
                        text = strings.openAdminDashboard,
                        onClick = onOpenAdminDashboard,
                        icon = Icons.Default.AdminPanelSettings,
                        modifier = Modifier.testTag("open_admin_dashboard_button")
                    )
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SellRedContainer,
                        border = BorderStroke(1.dp, SellRed.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${strings.adminDeniedMsg}\nConfigured Super Admin: ${AppConfigConstants.SUPER_ADMIN_EMAIL}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SellRed,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

// Screen 16: Super Admin Dashboard
@Composable
fun SuperAdminDashboardScreen(
    strings: AppStrings,
    isVerifiedAdmin: Boolean,
    connectionStatus: ConnectionStatus,
    apiLatencyMs: Long? = null,
    lastHeartbeatMs: Long? = null,
    markets: List<DiscoveredMarket>,
    globalConfig: AppConfig?,
    usersState: UiState<List<UserProfile>>,
    signalsState: UiState<List<TradingSignal>>,
    auditLogsState: UiState<List<AuditLog>>,
    onStartAdminMonitoring: () -> Unit,
    onToggleMarket: (DiscoveredMarket, Boolean) -> Unit,
    onSaveGlobalConfig: (Int, Int, Boolean, Boolean) -> Unit,
    onNavigate: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    LaunchedEffect(isVerifiedAdmin) {
        if (isVerifiedAdmin) onStartAdminMonitoring()
    }

    var intervalSec by remember(globalConfig) { mutableIntStateOf(globalConfig?.scannerIntervalSeconds?.toInt() ?: 30) }
    var minConf by remember(globalConfig) { mutableIntStateOf(globalConfig?.minConfidenceThreshold?.toInt() ?: 68) }
    var autoScan by remember(globalConfig) { mutableStateOf(globalConfig?.autoScanEnabled ?: true) }
    var maintenance by remember(globalConfig) { mutableStateOf(globalConfig?.maintenanceMode ?: false) }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.adminDashboardTitle, strings, connectionStatus, onBack)

        if (!isVerifiedAdmin) {
            Column(Modifier.padding(20.dp)) {
                Text(strings.adminDeniedMsg, color = SellRed)
            }
            return@Column
        }

        val usersCount = (usersState as? UiState.Success)?.data?.size ?: 0
        val signalsCount = (signalsState as? UiState.Success)?.data?.size ?: 0
        val logs = (auditLogsState as? UiState.Success)?.data.orEmpty()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Telemetry Overview
            item {
                TerminalCard(goldBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.adminAuthorizedBadge, style = MaterialTheme.typography.labelSmall, color = BuyGreen)
                        ConnectionStatusPill(connectionStatus, strings)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell(strings.totalUsers, "$usersCount", GoldBright, Modifier.weight(1f))
                        MetricCell(strings.totalSignalsMonitored, "$signalsCount", BuyGreen, Modifier.weight(1f))
                        MetricCell(strings.activeMarkets, "${markets.count { it.enabled }}/${markets.size}", TextPrimary, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    GoldPrimaryButton(
                        text = strings.userManagementTitle,
                        onClick = { onNavigate(AppRoutes.USER_MANAGEMENT) },
                        icon = Icons.Default.Group,
                        modifier = Modifier.testTag("admin_open_users_button")
                    )
                }
            }

            // Backend & API Health Telemetry
            item {
                val staleCount = markets.count { it.enabled && it.available && it.marketOpen && !it.isDataFresh() }
                TerminalCard {
                    Text(strings.backendHealth, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Latency", apiLatencyMs?.let { "${it}ms" } ?: "—", if ((apiLatencyMs ?: 9999) < 800) BuyGreen else GoldBright, Modifier.weight(1f))
                        MetricCell("Heartbeat", FormatUtils.time(lastHeartbeatMs), TextPrimary, Modifier.weight(1f))
                        MetricCell("Stale Feeds", "$staleCount", if (staleCount == 0) BuyGreen else SellRed, Modifier.weight(1f))
                    }
                }
            }

            // Global Scanner Controls
            item {
                TerminalCard {
                    Text(strings.globalScannerConfig, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.autoScannerActive, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = autoScan, onCheckedChange = { autoScan = it }, colors = SwitchDefaults.colors(checkedTrackColor = GoldPrimary, checkedThumbColor = TextOnGold))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.maintenanceMode, color = SellRed, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = maintenance, onCheckedChange = { maintenance = it }, colors = SwitchDefaults.colors(checkedTrackColor = SellRed))
                    }
                    Text("${strings.scanInterval}: ${intervalSec}s | ${strings.minConfidence}: $minConf%", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    GoldPrimaryButton(
                        text = strings.save,
                        onClick = { onSaveGlobalConfig(intervalSec, minConf, autoScan, maintenance) }
                    )
                }
            }

            // Global Markets Management
            item {
                Text(strings.globalMarketsControl, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            items(markets, key = { it.symbol }) { m ->
                TerminalCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${m.symbol} • ${m.provider}", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                        }
                        Switch(
                            checked = m.enabled,
                            onCheckedChange = { onToggleMarket(m, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = BuyGreen, checkedThumbColor = TextOnGold)
                        )
                    }
                }
            }

            // Audit Logs
            item {
                Text(strings.auditLogsTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            items(logs.take(15), key = { it.id.ifBlank { "${it.action}_${it.createdAt}" } }) { log ->
                TerminalCard(contentPadding = PaddingValues(12.dp)) {
                    Text("${log.action} • ${log.target}", style = MaterialTheme.typography.labelMedium, color = GoldBright)
                    Text("${log.actorEmail} • ${FormatUtils.dateTime(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Text(log.details, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
    }
}

// Screen 17: User Management Screen
@Composable
fun UserManagementScreen(
    strings: AppStrings,
    isVerifiedAdmin: Boolean,
    usersState: UiState<List<UserProfile>>,
    onToggleUserActive: (String, Boolean) -> Unit,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.userManagementTitle, strings, onBack = onBack)

        if (!isVerifiedAdmin) {
            Text(strings.adminDeniedMsg, color = SellRed, modifier = Modifier.padding(20.dp))
            return@Column
        }

        when (usersState) {
            is UiState.Loading, UiState.Idle -> {
                Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = GoldPrimary)
                }
            }
            is UiState.Error -> {
                Text(usersState.message, color = SellRed, modifier = Modifier.padding(20.dp))
            }
            is UiState.Success -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(usersState.data, key = { it.userId.ifBlank { it.id } }) { user ->
                        val uid = user.userId.ifBlank { user.id }
                        val isSelfAdmin = user.email.equals(AppConfigConstants.SUPER_ADMIN_EMAIL, ignoreCase = true)
                        TerminalCard(goldBorder = isSelfAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(user.email, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    Text(
                                        "${user.role} • ${user.language.uppercase()} • ${if (user.active) strings.enabled else strings.disabled}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (user.active) BuyGreen else SellRed
                                    )
                                }
                                if (!isSelfAdmin) {
                                    Button(
                                        onClick = { onToggleUserActive(uid, !user.active) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (user.active) SellRed else BuyGreen,
                                            contentColor = TextOnGold
                                        )
                                    ) {
                                        Text(if (user.active) strings.deactivate else strings.activate)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
