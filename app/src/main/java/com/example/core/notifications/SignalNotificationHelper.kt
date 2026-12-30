package com.example.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import java.util.Calendar

object SignalNotificationHelper {
    const val CHANNEL_ID = "trading_signals_channel"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Trading Signals & Smart Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-quality BUY, SELL, Entry, TP, SL, and invalidation alerts"
                enableVibration(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isInQuietHours(
        currentHour: Int,
        quietEnabled: Boolean,
        startHour: Int,
        endHour: Int
    ): Boolean {
        if (!quietEnabled) return false
        return if (startHour <= endHour) {
            currentHour in startHour until endHour
        } else {
            // Wraps past midnight e.g. 22 -> 7
            currentHour >= startHour || currentHour < endHour
        }
    }

    fun showAlert(
        context: Context,
        id: Int,
        title: String,
        body: String,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true,
        quietHoursEnabled: Boolean = false,
        quietStartHour: Int = 22,
        quietEndHour: Int = 7
    ) {
        if (!hasNotificationPermission(context)) return
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (isInQuietHours(hour, quietHoursEnabled, quietStartHour, quietEndHour)) return

        ensureChannel(context)
        var defaults = NotificationCompat.DEFAULT_LIGHTS
        if (soundEnabled) defaults = defaults or NotificationCompat.DEFAULT_SOUND
        if (vibrationEnabled) defaults = defaults or NotificationCompat.DEFAULT_VIBRATE

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(defaults)
            .setAutoCancel(true)

        if (!soundEnabled) builder.setSilent(true)

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and notify
        }
    }
}
