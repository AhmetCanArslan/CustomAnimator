package com.arslan.customanimator.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.os.PowerManager
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.arslan.customanimator.MainActivity
import com.arslan.customanimator.R
import com.arslan.customanimator.utils.LiveActivityManager
import com.arslan.customanimator.utils.ShizukuHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class LiveActivityService : Service() {

    companion object {
        private const val CHANNEL_ID = "live_activity_channel"
        private const val NOTIF_ID = 4204
        private const val MAX_WIDTH_FRACTION = 0.6f

        private val shutdownScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, LiveActivityService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveActivityService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager
    private var overlayView: TextView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watchJob: Job? = null

    @Volatile
    private var registered = false

    @Volatile
    private var screenOn = true

    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    private val taskStackListener = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) return super.onTransact(code, data, reply, flags)
            if (screenOn) refreshRequests.trySend(Unit)
            return true
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            screenOn = intent?.action == Intent.ACTION_SCREEN_ON
            if (screenOn) refreshRequests.trySend(Unit)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        screenOn = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!LiveActivityManager.canRun(this)) {
            shutDown()
            return START_NOT_STICKY
        }
        if (overlayView == null && !addOverlay()) {
            shutDown()
            return START_NOT_STICKY
        }
        startWatching()
        return START_STICKY
    }

    private fun shutDown() {
        LiveActivityManager.setEnabled(this, false)
        stopSelf()
    }

    private fun addOverlay(): Boolean {
        val density = resources.displayMetrics.density
        val margin = (8 * density).roundToInt()
        val view = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            maxWidth = (resources.displayMetrics.widthPixels * MAX_WIDTH_FRACTION).roundToInt()
            setPadding(margin, (4 * density).roundToInt(), margin, (4 * density).roundToInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(160, 0, 0, 0))
                cornerRadius = 8 * density
            }
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = margin
            y = margin
        }

        return runCatching { windowManager.addView(view, params) }
            .onSuccess { overlayView = view }
            .isSuccess
    }

    private fun startWatching() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            registered = withContext(Dispatchers.IO) {
                LiveActivityManager.watchTaskStack(this@LiveActivityService, taskStackListener)
            }
            if (!registered) {
                Toast.makeText(this@LiveActivityService, ShizukuHelper.failureMessage(this@LiveActivityService), Toast.LENGTH_SHORT).show()
                shutDown()
                return@launch
            }
            refreshRequests.trySend(Unit)
            for (request in refreshRequests) {
                if (!LiveActivityManager.canRun(this@LiveActivityService)) {
                    shutDown()
                    return@launch
                }
                withContext(Dispatchers.IO) { LiveActivityManager.resumedActivity() }?.let(::render)
            }
        }
    }

    private fun render(activity: ComponentName) {
        val text = getString(R.string.live_activity_value, activity.packageName, activity.shortClassName)
        overlayView?.takeIf { it.text.toString() != text }?.text = text
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.activity_manager),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setSound(null, null)
                    description = getString(R.string.live_activity_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): android.app.Notification {
        val pendingIntent = android.app.PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.live_activity_notif_title))
            .setContentText(getString(R.string.fps_overlay_notif_text))
            .setSmallIcon(R.drawable.ic_notification_fps)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onDestroy() {
        watchJob?.cancel()
        scope.cancel()
        if (registered) {
            val appContext = applicationContext
            shutdownScope.launch { LiveActivityManager.unwatchTaskStack(appContext, taskStackListener) }
        }
        runCatching { unregisterReceiver(screenReceiver) }
        overlayView?.let { view -> runCatching { windowManager.removeView(view) } }
        overlayView = null
        runCatching { NotificationManagerCompat.from(this).cancel(NOTIF_ID) }
        super.onDestroy()
    }
}
