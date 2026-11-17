package com.arslan.customanimator.utils

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.arslan.customanimator.R
import java.util.concurrent.atomic.AtomicBoolean

object NotificationChannels {

    const val CAN_BE_DISABLED = "can_be_disabled"
    const val BATTERY_ALERTS = "battery_alert"
    const val BATTERY_LIVE = "battery_live"
    const val DATA_LIMIT_ALERTS = "data_limit_alert"
    const val SCREENSHOT_ALERTS = "screenshot_actions_alert"
    const val LIVE_UPDATES = "live_updates"
    const val TEST_NOTIFICATIONS = "notify_test_channel"

    private const val LEGACY_GROUP_ID = "notify_listener_service_group"

    private val LEGACY_CHANNEL_IDS = listOf(
        "auto_force_stop_channel",
        "per_app_width_channel",
        "per_app_refresh_rate_channel",
        "app_threading_channel",
        "foreground_app_watcher_channel",
        "power_button_channel",
        "fps_overlay_channel",
        "live_activity_channel",
        "boost_widget_channel",
        "game_mode_widget_channel",
        "compile_booster_channel",
        "notify_listener_channel",
        "battery_alert_watcher",
        "screenshot_actions_watcher"
    )

    private val ensured = AtomicBoolean(false)

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !ensured.compareAndSet(false, true)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        LEGACY_CHANNEL_IDS.forEach(manager::deleteNotificationChannel)
        manager.deleteNotificationChannelGroup(LEGACY_GROUP_ID)
        manager.createNotificationChannels(channels(context))
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun channels(context: Context): List<NotificationChannel> = listOfNotNull(
        NotificationChannel(
            CAN_BE_DISABLED,
            context.getString(R.string.notification_channel_can_be_disabled),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = context.getString(R.string.notification_channel_can_be_disabled_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        },
        NotificationChannel(
            BATTERY_ALERTS,
            context.getString(R.string.bt_alert_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = context.getString(R.string.bt_alert_channel_alert_desc) },
        NotificationChannel(
            BATTERY_LIVE,
            context.getString(R.string.bt_live_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.bt_live_channel_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        },
        NotificationChannel(
            DATA_LIMIT_ALERTS,
            context.getString(R.string.data_limit_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = context.getString(R.string.data_limit_channel_desc) },
        NotificationChannel(
            SCREENSHOT_ALERTS,
            context.getString(R.string.screenshot_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = context.getString(R.string.screenshot_channel_alert_desc) },
        NotificationChannel(
            TEST_NOTIFICATIONS,
            context.getString(R.string.pn_test_notification_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.pn_test_notification_channel_desc)
            enableVibration(true)
        },
        liveUpdatesChannel(context)
    )

    @RequiresApi(Build.VERSION_CODES.O)
    private fun liveUpdatesChannel(context: Context): NotificationChannel? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return null
        return NotificationChannel(
            LIVE_UPDATES,
            context.getString(R.string.live_updates),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
    }
}
