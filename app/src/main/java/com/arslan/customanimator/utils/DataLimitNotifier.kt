package com.arslan.customanimator.utils

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.arslan.customanimator.MainActivity
import com.arslan.customanimator.R

object DataLimitNotifier {

    private const val TAG = "DataLimitNotifier"
    private const val NOTIFICATION_ID_BASE = 5300
    private const val NOTIFICATION_ID_RANGE = 1000

    fun notifyExceeded(context: Context, packageName: String, usedBytes: Long, limit: DataLimit, blocked: Boolean) {
        NotificationChannels.ensure(context)
        val label = appLabel(context, packageName)
        val used = Formatter.formatShortFileSize(context, usedBytes)
        val allowed = Formatter.formatShortFileSize(context, limit.bytes)
        val textRes = if (blocked) R.string.data_limit_exceeded_blocked_text else R.string.data_limit_exceeded_text
        val notification = NotificationCompat.Builder(context, NotificationChannels.DATA_LIMIT_ALERTS)
            .setSmallIcon(R.drawable.ic_tile_data_usage)
            .setContentTitle(context.getString(R.string.data_limit_exceeded_title, label))
            .setContentText(context.getString(textRes, used, allowed))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(textRes, used, allowed)))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(appIntent(context))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_BASE + Math.floorMod(packageName.hashCode(), NOTIFICATION_ID_RANGE), notification)
        } catch (e: SecurityException) {
            Log.d(TAG, "Notification permission not granted, skipping data limit alert")
        }
    }

    private fun appLabel(context: Context, packageName: String): String =
        try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            packageName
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
