package com.arslan.customanimator.service.watcher

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.arslan.customanimator.AppPermission
import com.arslan.customanimator.isPermissionGranted
import com.arslan.customanimator.utils.DataLimit
import com.arslan.customanimator.utils.DataLimitManager
import com.arslan.customanimator.utils.DataLimitNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object DataLimitWatcher : AppVisibilityWatcher {

    private const val TAG = "DataLimitWatcher"
    private const val NOT_EVALUATED = Long.MIN_VALUE

    @Volatile
    private var limits: Map<String, DataLimit> = emptyMap()

    @Volatile
    private var evaluatedDay = NOT_EVALUATED

    private var usageCallback: NetworkStatsManager.UsageCallback? = null

    private val evaluator = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override val isEnabled: Boolean
        get() = limits.isNotEmpty()

    override fun refresh(context: Context) {
        val current = DataLimitManager(context).getLimits()
        if (current == limits && evaluatedDay == DataLimitManager.today()) return
        limits = current
        if (current.isEmpty()) disarm(context) else scheduleEvaluation(context)
    }

    override fun onAppForegrounded(context: Context, packageName: String, scope: CoroutineScope) {
        if (evaluatedDay != DataLimitManager.today()) scheduleEvaluation(context)
    }

    override fun onAppBackgrounded(context: Context, packageName: String, scope: CoroutineScope) = Unit

    override fun recoverStaleState(context: Context) {
        val manager = DataLimitManager(context)
        if (manager.blockedPackages().isEmpty() || manager.blockedDay() != DataLimitManager.today()) return
        Log.d(TAG, "Recovered blocks success=${manager.reapplyBlocks()}")
    }

    private fun scheduleEvaluation(context: Context) {
        val appContext = context.applicationContext
        evaluator.launch { evaluate(appContext) }
    }

    private fun evaluate(context: Context) {
        val manager = DataLimitManager(context)
        val day = DataLimitManager.today()
        if (manager.blockedPackages().isNotEmpty() && manager.blockedDay() != day) {
            Log.d(TAG, "New day, released blocks success=${manager.unblockAll()}")
        }
        if (!isPermissionGranted(context, AppPermission.USAGE_ACCESS)) return
        val usage = DataLimitManager.todayMobileUsage() ?: return
        val remaining = limits.mapNotNull { (packageName, limit) ->
            val used = usage[packageName] ?: 0L
            if (used >= limit.bytes) enforce(context, manager, packageName, used, limit, day)
            (limit.bytes - used).takeIf { it > 0 }
        }
        evaluatedDay = day
        val threshold = remaining.minOrNull()
        if (threshold == null) disarm(context) else arm(context, threshold)
    }

    private fun enforce(context: Context, manager: DataLimitManager, packageName: String, used: Long, limit: DataLimit, day: Long) {
        val blocked = limit.block && DataLimitManager.isBlockSupported &&
            (packageName in manager.blockedPackages() || manager.block(packageName, day))
        if (manager.wasNotified(packageName, day)) return
        DataLimitNotifier.notifyExceeded(context, packageName, used, limit, blocked)
        manager.markNotified(packageName, day)
    }

    @Synchronized
    private fun arm(context: Context, thresholdBytes: Long) {
        disarm(context)
        val callback = object : NetworkStatsManager.UsageCallback() {
            override fun onThresholdReached(networkType: Int, subscriberId: String?) = scheduleEvaluation(context)
        }
        statsManager(context).registerUsageCallback(
            ConnectivityManager.TYPE_MOBILE,
            null,
            thresholdBytes,
            callback,
            Handler(Looper.getMainLooper())
        )
        usageCallback = callback
    }

    @Synchronized
    private fun disarm(context: Context) {
        usageCallback?.let { statsManager(context).unregisterUsageCallback(it) }
        usageCallback = null
    }

    private fun statsManager(context: Context): NetworkStatsManager =
        context.getSystemService(NetworkStatsManager::class.java)
}
