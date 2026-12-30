package com.example.core.i18n

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.app.AppConfigConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "trading_scanner_prefs"
)

data class LocalPreferences(
    val language: AppLanguage = AppLanguage.PT,
    val scanIntervalSeconds: Int = AppConfigConstants.DEFAULT_SCAN_INTERVAL_SECONDS,
    val minConfidenceThreshold: Int = AppConfigConstants.DEFAULT_MIN_CONFIDENCE,
    val alertQualityThreshold: Int = 70,
    val autoScanEnabled: Boolean = true,
    val notifyBuySell: Boolean = true,
    val notifyWaitChanges: Boolean = false,
    val notifyTargetsSl: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val accountBalance: Double = AppConfigConstants.DEFAULT_BALANCE,
    val riskPercent: Double = AppConfigConstants.DEFAULT_RISK_PERCENT,
    val maxDailyLossPercent: Double = AppConfigConstants.DEFAULT_MAX_DAILY_LOSS_PERCENT
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val SCAN_INTERVAL = intPreferencesKey("scan_interval_seconds")
        val MIN_CONFIDENCE = intPreferencesKey("min_confidence")
        val ALERT_QUALITY = intPreferencesKey("alert_quality_threshold")
        val AUTO_SCAN = booleanPreferencesKey("auto_scan_enabled")
        val NOTIFY_BUY_SELL = booleanPreferencesKey("notify_buy_sell")
        val NOTIFY_WAIT = booleanPreferencesKey("notify_wait_changes")
        val NOTIFY_TARGETS = booleanPreferencesKey("notify_targets_sl")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val QUIET_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START = intPreferencesKey("quiet_start_hour")
        val QUIET_END = intPreferencesKey("quiet_end_hour")
        val BALANCE = doublePreferencesKey("account_balance")
        val RISK_PERCENT = doublePreferencesKey("risk_percent")
        val MAX_DAILY_LOSS = doublePreferencesKey("max_daily_loss_percent")
    }

    val preferencesFlow: Flow<LocalPreferences> = context.appSettingsDataStore.data.map { prefs ->
        LocalPreferences(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            scanIntervalSeconds = prefs[Keys.SCAN_INTERVAL] ?: AppConfigConstants.DEFAULT_SCAN_INTERVAL_SECONDS,
            minConfidenceThreshold = prefs[Keys.MIN_CONFIDENCE] ?: AppConfigConstants.DEFAULT_MIN_CONFIDENCE,
            alertQualityThreshold = prefs[Keys.ALERT_QUALITY] ?: 70,
            autoScanEnabled = prefs[Keys.AUTO_SCAN] ?: true,
            notifyBuySell = prefs[Keys.NOTIFY_BUY_SELL] ?: true,
            notifyWaitChanges = prefs[Keys.NOTIFY_WAIT] ?: false,
            notifyTargetsSl = prefs[Keys.NOTIFY_TARGETS] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_ENABLED] ?: false,
            quietStartHour = prefs[Keys.QUIET_START] ?: 22,
            quietEndHour = prefs[Keys.QUIET_END] ?: 7,
            accountBalance = prefs[Keys.BALANCE] ?: AppConfigConstants.DEFAULT_BALANCE,
            riskPercent = prefs[Keys.RISK_PERCENT] ?: AppConfigConstants.DEFAULT_RISK_PERCENT,
            maxDailyLossPercent = prefs[Keys.MAX_DAILY_LOSS] ?: AppConfigConstants.DEFAULT_MAX_DAILY_LOSS_PERCENT
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.appSettingsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setScanInterval(seconds: Int) {
        context.appSettingsDataStore.edit { it[Keys.SCAN_INTERVAL] = seconds.coerceIn(15, 300) }
    }

    suspend fun setMinConfidence(score: Int) {
        context.appSettingsDataStore.edit { it[Keys.MIN_CONFIDENCE] = score.coerceIn(40, 95) }
    }

    suspend fun setAutoScanEnabled(enabled: Boolean) {
        context.appSettingsDataStore.edit { it[Keys.AUTO_SCAN] = enabled }
    }

    suspend fun setNotificationToggles(buySell: Boolean, waitChanges: Boolean, targetsSl: Boolean) {
        context.appSettingsDataStore.edit {
            it[Keys.NOTIFY_BUY_SELL] = buySell
            it[Keys.NOTIFY_WAIT] = waitChanges
            it[Keys.NOTIFY_TARGETS] = targetsSl
        }
    }

    suspend fun setSmartAlertSettings(
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        quietHoursEnabled: Boolean,
        quietStartHour: Int,
        quietEndHour: Int,
        alertQualityThreshold: Int
    ) {
        context.appSettingsDataStore.edit {
            it[Keys.SOUND_ENABLED] = soundEnabled
            it[Keys.VIBRATION_ENABLED] = vibrationEnabled
            it[Keys.QUIET_ENABLED] = quietHoursEnabled
            it[Keys.QUIET_START] = quietStartHour.coerceIn(0, 23)
            it[Keys.QUIET_END] = quietEndHour.coerceIn(0, 23)
            it[Keys.ALERT_QUALITY] = alertQualityThreshold.coerceIn(50, 95)
        }
    }

    suspend fun setRiskDefaults(balance: Double, riskPercent: Double, maxDailyLossPercent: Double) {
        context.appSettingsDataStore.edit {
            it[Keys.BALANCE] = balance.coerceIn(1.0, 1_000_000.0)
            it[Keys.RISK_PERCENT] = riskPercent.coerceIn(0.1, 10.0)
            it[Keys.MAX_DAILY_LOSS] = maxDailyLossPercent.coerceIn(0.5, 30.0)
        }
    }
}
