package com.arslan.customanimator.screenshot

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.arslan.customanimator.R
import com.arslan.customanimator.utils.NotificationChannels

object ScreenshotNotifier {

    private const val TAG = "ScreenshotNotifier"

    const val WATCHER_NOTIFICATION_ID = 4711

    fun buildWatcherNotification(context: Context): Notification =
        NotificationCompat.Builder(context, NotificationChannels.CAN_BE_DISABLED)
            .setSmallIcon(R.drawable.ic_notification_screenshot)
            .setContentTitle(context.getString(R.string.screenshot_watcher_title))
            .setContentText(context.getString(R.string.screenshot_watcher_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    fun notifyScreenshot(context: Context, item: ScreenshotItem) {
        val prefs = ScreenshotPrefs(context)
        val notifId = notificationIdFor(item)
        val preview = if (prefs.notificationShowPreview) {
            ScreenshotActions.decodePreview(context, item)
        } else {
            null
        }

        val builder = NotificationCompat.Builder(context, NotificationChannels.SCREENSHOT_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_screenshot)
            .setContentTitle(context.getString(R.string.screenshot_alert_title))
            .setContentText(item.name)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        if (prefs.notificationShowDelete) {
            builder.addAction(
                0,
                context.getString(R.string.screenshot_action_delete),
                actionPendingIntent(
                    context,
                    ScreenshotActionActivity.ACTION_DELETE,
                    item,
                    notifId
                )
            )
        }
        if (prefs.notificationShowCopy) {
            builder.addAction(
                0,
                context.getString(R.string.screenshot_action_copy_delete),
                actionPendingIntent(
                    context,
                    ScreenshotActionActivity.ACTION_COPY_DELETE,
                    item,
                    notifId
                )
            )
        }

        if (preview != null) {
            builder.setLargeIcon(preview)
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(preview))
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (e: SecurityException) {
            Log.d(TAG, "Notification permission not granted, skipping screenshot notification")
        }
    }

    fun cancel(context: Context, notifId: Int) {
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    fun notificationIdFor(item: ScreenshotItem): Int =
        (item.uri.hashCode() and 0x7FFFFFFF).coerceAtLeast(WATCHER_NOTIFICATION_ID + 1)

    private fun actionPendingIntent(
        context: Context,
        action: String,
        item: ScreenshotItem,
        notifId: Int
    ): PendingIntent {
        val intent = ScreenshotActionActivity.intent(context, action, item.uri, notifId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, action.hashCode(), intent, flags)
    }
}
