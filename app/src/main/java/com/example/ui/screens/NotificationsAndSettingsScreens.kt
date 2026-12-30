package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.data.AppNotification
import com.example.core.data.ConnectionStatus
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppStrings
import com.example.core.i18n.LocalPreferences
import com.example.core.notifications.SignalNotificationHelper
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.DisclaimerBanner
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FormatUtils
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.TerminalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.navigation.AppRoutes
import com.example.ui.theme.BuyGreen
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextOnGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

// Screen 12: Notifications & Alert Settings Screen
@Composable
fun NotificationsScreen(
    strings: AppStrings,
    notifications: List<AppNotification>,
    preferences: LocalPreferences,
    onTogglePreferences: (Boolean, Boolean, Boolean) -> Unit,
    onUpdateSmartAlerts: (Boolean, Boolean, Boolean, Int, Int, Int) -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: (List<String>) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(SignalNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    val unreadIds = notifications.filter { !it.read && it.id.isNotBlank() }.map { it.id }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(
            title = strings.notificationsTitle,
            strings = strings,
            onBack = onBack,
            actions = {
                if (unreadIds.isNotEmpty()) {
                    IconButton(onClick = { onMarkAllRead(unreadIds) }) {
                        Icon(Icons.Default.DoneAll, contentDescription = strings.markAllRead, tint = GoldBright)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.enableSystemAlerts, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = if (hasPermission) strings.alertPermissionGranted else strings.alertPermissionDenied,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasPermission) BuyGreen else TextTertiary
                            )
                        }
                        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            IconButton(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.testTag("request_notif_permission_button")
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = GoldBright)
                            }
                        } else if (hasPermission) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BuyGreen)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    ToggleRow("BUY / SELL", preferences.notifyBuySell) {
                        onTogglePreferences(it, preferences.notifyWaitChanges, preferences.notifyTargetsSl)
                    }
                    ToggleRow("WAIT", preferences.notifyWaitChanges) {
                        onTogglePreferences(preferences.notifyBuySell, it, preferences.notifyTargetsSl)
                    }
                    ToggleRow("Entry / TP1-3 / SL", preferences.notifyTargetsSl) {
                        onTogglePreferences(preferences.notifyBuySell, preferences.notifyWaitChanges, it)
                    }
                    ToggleRow(strings.soundAlerts, preferences.soundEnabled) {
                        onUpdateSmartAlerts(it, preferences.vibrationEnabled, preferences.quietHoursEnabled, preferences.quietStartHour, preferences.quietEndHour, preferences.alertQualityThreshold)
                    }
                    ToggleRow(strings.vibrationAlerts, preferences.vibrationEnabled) {
                        onUpdateSmartAlerts(preferences.soundEnabled, it, preferences.quietHoursEnabled, preferences.quietStartHour, preferences.quietEndHour, preferences.alertQualityThreshold)
                    }
                    ToggleRow("${strings.quietHours} (${preferences.quietStartHour}:00–${preferences.quietEndHour}:00)", preferences.quietHoursEnabled) {
                        onUpdateSmartAlerts(preferences.soundEnabled, preferences.vibrationEnabled, it, preferences.quietStartHour, preferences.quietEndHour, preferences.alertQualityThreshold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("${strings.alertThreshold}: ${preferences.alertQualityThreshold}%", style = MaterialTheme.typography.labelMedium, color = GoldBright)
                    Slider(
                        value = preferences.alertQualityThreshold.toFloat(),
                        onValueChange = {
                            onUpdateSmartAlerts(preferences.soundEnabled, preferences.vibrationEnabled, preferences.quietHoursEnabled, preferences.quietStartHour, preferences.quietEndHour, it.toInt())
                        },
                        valueRange = 50f..95f,
                        colors = SliderDefaults.colors(thumbColor = GoldBright, activeTrackColor = GoldPrimary)
                    )
                }
            }

            if (notifications.isEmpty()) {
                item { EmptyStatePanel(Icons.Default.Notifications, strings.noNotifications) }
            } else {
                items(notifications, key = { it.id.ifBlank { "${it.symbol}_${it.createdAt}" } }) { notif ->
                    val usePt = strings.language == AppLanguage.PT
                    TerminalCard(
                        goldBorder = !notif.read,
                        onClick = { if (!notif.read && notif.id.isNotBlank()) onMarkRead(notif.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (usePt) notif.titlePt else notif.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (!notif.read) GoldBright else TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = FormatUtils.dateTime(notif.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (usePt) notif.bodyPt else notif.bodyEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

// Screen 13: Settings Screen
@Composable
fun SettingsScreen(
    strings: AppStrings,
    userEmail: String,
    currentLanguage: AppLanguage,
    connectionStatus: ConnectionStatus,
    onReconnectDeriv: () -> Unit,
    onNavigate: (String) -> Unit,
    onSignOut: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.settingsTitle, strings, connectionStatus, onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TerminalCard(goldBorder = true) {
                    Text(strings.appTitle, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Text(userEmail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.providerStatus, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        ConnectionStatusPill(connectionStatus, strings)
                    }
                    Spacer(Modifier.height(10.dp))
                    GoldPrimaryButton(
                        text = strings.retry,
                        onClick = onReconnectDeriv,
                        icon = Icons.Default.Refresh
                    )
                }
            }

            item {
                SettingsRowItem(
                    icon = Icons.Default.Language,
                    title = strings.languageTitle,
                    subtitle = "${currentLanguage.flagLabel} • ${currentLanguage.nativeName}",
                    onClick = { onNavigate(AppRoutes.LANGUAGE_SELECTION) },
                    testTag = "settings_language_row"
                )
            }
            item {
                SettingsRowItem(
                    icon = Icons.Default.Shield,
                    title = strings.riskTitle,
                    subtitle = strings.riskSubtitle,
                    onClick = { onNavigate(AppRoutes.RISK_MANAGEMENT) },
                    testTag = "settings_risk_row"
                )
            }
            item {
                SettingsRowItem(
                    icon = Icons.Default.Notifications,
                    title = strings.notificationsTitle,
                    subtitle = "BUY / SELL / TP / SL",
                    onClick = { onNavigate(AppRoutes.NOTIFICATIONS) },
                    testTag = "settings_notifications_row"
                )
            }
            item {
                SettingsRowItem(
                    icon = Icons.Default.AdminPanelSettings,
                    title = strings.adminPanelLink,
                    subtitle = strings.adminLoginSubtitle,
                    onClick = { onNavigate(AppRoutes.ADMIN_LOGIN) },
                    testTag = "settings_admin_row"
                )
            }
            item {
                SettingsRowItem(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    title = strings.signOut,
                    subtitle = userEmail,
                    isDanger = true,
                    onClick = onSignOut,
                    testTag = "settings_sign_out_row"
                )
            }

            item {
                DisclaimerBanner(strings)
                Spacer(Modifier.height(6.dp))
                Text(strings.version, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
            }
        }
    }
}

// Screen 14: Language Selection Screen
@Composable
fun LanguageSelectionScreen(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onBack: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TerminalTopBar(strings.languageTitle, strings, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.languageSubtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(4.dp))

            AppLanguage.entries.forEach { lang ->
                val selected = lang == currentLanguage
                TerminalCard(
                    goldBorder = selected,
                    onClick = { onSelectLanguage(lang) },
                    modifier = Modifier.testTag("language_option_${lang.code}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(lang.nativeName, style = MaterialTheme.typography.titleMedium, color = if (selected) GoldBright else TextPrimary)
                            Text(
                                text = if (lang == AppLanguage.PT) "Idioma padrão do terminal" else "Full English terminal translation",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextTertiary
                            )
                        }
                        if (selected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GoldBright)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = GoldPrimary, checkedThumbColor = TextOnGold)
        )
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDanger: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    TerminalCard(
        modifier = Modifier.testTag(testTag),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDanger) SellRed else GoldBright,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = if (isDanger) SellRed else TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextTertiary, maxLines = 1)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextTertiary)
        }
    }
}
