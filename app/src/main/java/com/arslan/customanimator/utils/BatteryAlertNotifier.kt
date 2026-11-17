package com.arslan.customanimator.utils

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.arslan.customanimator.MainActivity
import com.arslan.customanimator.R

data class LiveBatteryState(
    val level: Int,
    val charging: Boolean,
    val currentMa: Int,
    val temperatureC: Float,
    val voltageV: Float
)

object BatteryAlertNotifier {

    private const val TAG = "BatteryAlertNotifier"

    const val WATCHER_NOTIFICATION_ID = 5120
    const val LOW_NOTIFICATION_ID = 5121
    const val HIGH_NOTIFICATION_ID = 5122

    fun buildWatcherNotification(context: Context, level: Int): Notification =
        NotificationCompat.Builder(context, NotificationChannels.CAN_BE_DISABLED)
            .setSmallIcon(R.drawable.ic_notification_battery)
            .setContentTitle(context.getString(R.string.bt_alert_watcher_title))
            .setContentText(context.getString(R.string.bt_alert_watcher_text, level))
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(appIntent(context))
            .build()

    fun buildLiveNotification(
        context: Context,
        state: LiveBatteryState,
        charging: ChargingSession?,
        report: BatteryReport?
    ): Notification {
        val title = context.getString(
            if (state.charging) R.string.bt_live_title_charging else R.string.bt_live_title_discharging,
            state.level,
            state.currentMa
        )
        val details = String.format(Locale.getDefault(), "%.1f °C · %.2f V", state.temperatureC, state.voltageV)
        val lines = listOf(details) + chargingLines(context, charging) + reportLines(context, report)
        return NotificationCompat.Builder(context, NotificationChannels.BATTERY_LIVE)
            .setSmallIcon(R.drawable.ic_notification_battery)
            .setContentTitle(title)
            .setContentText(lines.drop(1).firstOrNull() ?: details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(appIntent(context))
            .build()
    }

    private fun chargingLines(context: Context, session: ChargingSession?): List<String> {
        if (session == null) return emptyList()
        val since = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(session.pluggedAtMs))
        return listOfNotNull(
            context.getString(R.string.bt_live_charging_since, since, session.pluggedLevel, formatHoursMinutes(context.resources, session.durationMs)),
            session.averageCurrentMa?.let { context.getString(R.string.bt_live_charging_average, it) },
            session.percentPerHour?.let { context.getString(R.string.bt_live_charging_speed, formatPercentPerHour(it)) }
        )
    }

    private fun reportLines(context: Context, report: BatteryReport?): List<String> =
        report?.let { reportRows(context.resources, it) }.orEmpty().map { (label, value) -> "$label: $value" }

    fun notifyLow(context: Context, level: Int, threshold: Int) {
        notify(
            context,
            LOW_NOTIFICATION_ID,
            context.getString(R.string.bt_alert_low_title, threshold),
            context.getString(R.string.bt_alert_low_text, level)
        )
    }

    fun notifyHigh(context: Context, level: Int, threshold: Int) {
        notify(
            context,
            HIGH_NOTIFICATION_ID,
            context.getString(R.string.bt_alert_high_title, threshold),
            context.getString(R.string.bt_alert_high_text, level)
        )
    }

    private fun notify(context: Context, id: Int, title: String, text: String) {
        val notification = NotificationCompat.Builder(context, NotificationChannels.BATTERY_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_battery)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(appIntent(context))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            Log.d(TAG, "Notification permission not granted, skipping battery alert")
        }
    }

    private fun appIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
