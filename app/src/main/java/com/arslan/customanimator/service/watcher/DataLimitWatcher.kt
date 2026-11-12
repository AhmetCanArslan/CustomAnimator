package com.arslan.customanimator.service.watcher

import android.content.Context
import android.util.Log
import com.arslan.customanimator.utils.DataLimit
import com.arslan.customanimator.utils.DataLimitManager
import com.arslan.customanimator.utils.DataLimitNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object DataLimitWatcher : AppVisibilityWatcher {

    private const val TAG = "DataLimitWatcher"
    private const val CHECK_INTERVAL_MS = 5 * 60 * 1000L

    @Volatile
    private var limits: Map<String, DataLimit> = emptyMap()

    private val checks = mutableMapOf<String, Job>()

    override val isEnabled: Boolean
        get() = limits.isNotEmpty()

    override fun refresh(context: Context) {
        limits = DataLimitManager(context).getLimits()
    }

    override fun onAppForegrounded(context: Context, packageName: String, scope: CoroutineScope) {
        releaseIfNewDay(context)
        if (packageName !in limits) return
        synchronized(checks) {
            if (checks[packageName]?.isActive == true) return
            checks[packageName] = scope.launch(Dispatchers.IO) {
                while (isActive && !checkLimit(context, packageName)) {
                    delay(CHECK_INTERVAL_MS)
                }
            }
        }
    }

    override fun onAppBackgrounded(context: Context, packageName: String, scope: CoroutineScope) {
        synchronized(checks) { checks.remove(packageName)?.cancel() }
    }

    override fun onWatchStopped(context: Context) {
        synchronized(checks) {
            checks.values.forEach { it.cancel() }
            checks.clear()
        }
    }

    override fun recoverStaleState(context: Context) {
        val manager = DataLimitManager(context)
        if (manager.blockedPackages().isEmpty()) return
        val success = if (manager.blockedDay() == DataLimitManager.today()) manager.reapplyBlocks() else manager.unblockAll()
        Log.d(TAG, "Recovered blocks success=$success")
    }

    private fun releaseIfNewDay(context: Context) {
        val manager = DataLimitManager(context)
        if (manager.blockedPackages().isEmpty() || manager.blockedDay() == DataLimitManager.today()) return
        Log.d(TAG, "New day, released blocks success=${manager.unblockAll()}")
    }

    private fun checkLimit(context: Context, packageName: String): Boolean {
        val limit = limits[packageName] ?: return true
        val used = DataLimitManager.todayMobileUsage()?.get(packageName) ?: 0L
        if (used < limit.bytes) return false
        val manager = DataLimitManager(context)
        val day = DataLimitManager.today()
        val blocked = limit.block && DataLimitManager.isBlockSupported && manager.block(packageName, day)
        if (!manager.wasNotified(packageName, day)) {
            DataLimitNotifier.notifyExceeded(context, packageName, used, limit, blocked)
            manager.markNotified(packageName, day)
        }
        return true
    }
}
