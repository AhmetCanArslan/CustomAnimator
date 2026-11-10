package com.arslan.customanimator.service.watcher

import android.content.Context
import android.util.Log
import com.arslan.customanimator.utils.StandbyBucket
import com.arslan.customanimator.utils.StandbyBucketManager
import kotlinx.coroutines.CoroutineScope

object StandbyBucketWatcher : AppVisibilityWatcher {

    private const val TAG = "StandbyBucketWatcher"
    private const val BACKGROUND_GRACE_MS = 1200L

    @Volatile
    private var overrides: Map<String, StandbyBucket> = emptyMap()

    private val pendingApplies = DelayedPackageActions(BACKGROUND_GRACE_MS)

    override val isEnabled: Boolean
        get() = overrides.isNotEmpty()

    override fun refresh(context: Context) {
        overrides = StandbyBucketManager(context).getOverrides()
    }

    override fun onAppForegrounded(context: Context, packageName: String, scope: CoroutineScope) {
        pendingApplies.cancel(packageName)
    }

    override fun onAppBackgrounded(context: Context, packageName: String, scope: CoroutineScope) {
        if (packageName !in overrides) return
        pendingApplies.schedule(packageName, scope) {
            val bucket = overrides[packageName] ?: return@schedule
            val success = StandbyBucketManager.apply(packageName, bucket)
            Log.d(TAG, "Set $packageName to ${bucket.shellName} success=$success")
        }
    }

    override fun onWatchStopped(context: Context) = pendingApplies.cancelAll()
}
