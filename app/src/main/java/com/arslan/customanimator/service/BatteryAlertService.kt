package com.arslan.customanimator.service

import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.arslan.customanimator.utils.BatteryAlertNotifier
import com.arslan.customanimator.utils.BatteryAlertPrefs
import com.arslan.customanimator.utils.LiveBatteryState
import com.arslan.customanimator.utils.LiveBatteryTracker
import com.arslan.customanimator.utils.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

class BatteryAlertService : Service() {

    private lateinit var prefs: BatteryAlertPrefs
    private var receiver: BroadcastReceiver? = null
    private var lastLevel = -1
    private var lastIntent: Intent? = null
    private lateinit var tracker: LiveBatteryTracker
    private var screenReceiver: BroadcastReceiver? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var liveJob: Job? = null
    private var lastSampleAt = 0L

    override fun onCreate() {
        super.onCreate()
        prefs = BatteryAlertPrefs(this)
        tracker = LiveBatteryTracker(this)
        NotificationChannels.ensure(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(lastLevel.coerceAtLeast(currentLevel()))
        registerReceiver()
        syncLiveUpdates()
        return START_STICKY
    }

    private fun currentLevel(): Int {
        val bm = getSystemService(BatteryManager::class.java) ?: return 0
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun startInForeground(level: Int) {
        val notification = foregroundNotification(level)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            BatteryAlertNotifier.WATCHER_NOTIFICATION_ID,
            notification,
            type
        )
    }

    private fun foregroundNotification(level: Int): Notification {
        val intent = lastIntent
        if (!prefs.liveEnabled || intent == null) return BatteryAlertNotifier.buildWatcherNotification(this, level)
        val state = liveState(intent, level)
        return BatteryAlertNotifier.buildLiveNotification(
            this,
            state,
            tracker.chargingSession(level),
            tracker.dischargeReport()
        )
    }

    private fun liveState(intent: Intent, level: Int): LiveBatteryState {
        val currentMicroAmps = getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        return LiveBatteryState(
            level = level,
            charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
            currentMa = abs(currentMicroAmps / MICRO_PER_MILLI),
            temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / TENTHS,
            voltageV = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / MILLI_PER_UNIT
        )
    }

    private fun syncLiveUpdates() {
        if (!prefs.liveEnabled) {
            liveJob?.cancel()
            liveJob = null
            unregisterScreenReceiver()
            tracker.clear()
            return
        }
        registerScreenReceiver()
        updateLiveLoop(isScreenOn())
    }

    private fun updateLiveLoop(screenOn: Boolean) {
        if (!screenOn) {
            liveJob?.cancel()
            liveJob = null
            return
        }
        if (liveJob?.isActive == true) return
        liveJob = scope.launch {
            while (isActive) {
                sampleLive(currentLevel())
                delay(liveIntervalMs())
            }
        }
    }

    private fun liveIntervalMs(): Long = prefs.liveIntervalSeconds * MILLIS_PER_SECOND

    private fun sampleDue(): Boolean = SystemClock.elapsedRealtime() - lastSampleAt >= liveIntervalMs()

    private fun sampleLive(level: Int) {
        val intent = lastIntent ?: return
        lastSampleAt = SystemClock.elapsedRealtime()
        val state = liveState(intent, level)
        tracker.onBattery(level, state.charging, isScreenOn(), state.currentMa)
        startInForeground(level)
    }

    private fun isScreenOn(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive ?: true

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val screenOn = intent.action == Intent.ACTION_SCREEN_ON
                tracker.onScreen(screenOn)
                updateLiveLoop(screenOn)
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(this, rcv, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiver = rcv
    }

    private fun unregisterScreenReceiver() {
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
    }

    private fun registerReceiver() {
        if (receiver != null) return
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                onBatteryChanged(intent)
            }
        }
        ContextCompat.registerReceiver(
            this,
            rcv,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiver = rcv
    }

    private fun onBatteryChanged(intent: Intent) {
        val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (raw < 0 || scale <= 0) return
        val level = raw * 100 / scale
        lastIntent = intent
        if (prefs.liveEnabled && (level != lastLevel || sampleDue())) sampleLive(level)
        if (level == lastLevel) return
        lastLevel = level

        startInForeground(level)

        if (!prefs.anyEnabled) {
            stopSelf()
            return
        }

        checkThresholds(level)
    }

    private fun checkThresholds(level: Int) {
        if (prefs.lowEnabled) {
            val threshold = prefs.lowLevel
            if (level <= threshold) {
                if (!prefs.lowNotified || prefs.repeatAlerts) {
                    BatteryAlertNotifier.notifyLow(this, level, threshold)
                    prefs.lowNotified = true
                }
            } else {
                prefs.lowNotified = false
            }
        }

        if (prefs.highEnabled) {
            val threshold = prefs.highLevel
            if (level >= threshold) {
                if (!prefs.highNotified || prefs.repeatAlerts) {
                    BatteryAlertNotifier.notifyHigh(this, level, threshold)
                    prefs.highNotified = true
                }
            } else {
                prefs.highNotified = false
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterScreenReceiver()
        receiver?.let { runCatching { unregisterReceiver(it) } }
        receiver = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val MILLIS_PER_SECOND = 1000L
        private const val MICRO_PER_MILLI = 1000
        private const val TENTHS = 10f
        private const val MILLI_PER_UNIT = 1000f

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, BatteryAlertService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BatteryAlertService::class.java))
            NotificationManagerCompat.from(context).apply {
                cancel(BatteryAlertNotifier.LOW_NOTIFICATION_ID)
                cancel(BatteryAlertNotifier.HIGH_NOTIFICATION_ID)
            }
        }

        fun sync(context: Context) {
            val prefs = BatteryAlertPrefs(context)
            if (prefs.anyEnabled) start(context) else stop(context)
        }
    }
}
