package com.arslan.customanimator.utils

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import org.json.JSONObject
import java.util.TimeZone

data class DataLimit(val megabytes: Long, val block: Boolean) {
    val bytes: Long get() = megabytes * BYTES_PER_MEGABYTE

    companion object {
        const val BYTES_PER_MEGABYTE = 1_000_000L
    }
}

class DataLimitManager(context: Context) {

    private val limitsPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val statePrefs = context.applicationContext.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)

    fun getLimits(): Map<String, DataLimit> {
        return try {
            val json = JSONObject(limitsPrefs.getString(KEY_LIMITS, "{}") ?: "{}")
            json.keys().asSequence().mapNotNull { packageName ->
                val entry = json.optJSONObject(packageName) ?: return@mapNotNull null
                val megabytes = entry.optLong(JSON_MEGABYTES).takeIf { it > 0 } ?: return@mapNotNull null
                packageName to DataLimit(megabytes, entry.optBoolean(JSON_BLOCK))
            }.toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun setLimit(packageName: String, limit: DataLimit?) {
        val current = getLimits().toMutableMap()
        if (limit == null) current.remove(packageName) else current[packageName] = limit
        val json = JSONObject()
        current.forEach { (name, value) ->
            json.put(name, JSONObject().put(JSON_MEGABYTES, value.megabytes).put(JSON_BLOCK, value.block))
        }
        limitsPrefs.edit { putString(KEY_LIMITS, json.toString()) }
    }

    fun blockedPackages(): Set<String> = statePrefs.getStringSet(KEY_BLOCKED, emptySet()).orEmpty()

    fun blockedDay(): Long = statePrefs.getLong(KEY_BLOCKED_DAY, NO_DAY)

    fun wasNotified(packageName: String, day: Long): Boolean =
        statePrefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty().contains(notifiedKey(packageName, day))

    fun markNotified(packageName: String, day: Long) {
        val today = statePrefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty()
            .filter { it.endsWith("$NOTIFIED_SEPARATOR$day") }
            .toSet()
        statePrefs.edit { putStringSet(KEY_NOTIFIED, today + notifiedKey(packageName, day)) }
    }

    fun block(packageName: String, day: Long): Boolean {
        val blocked = blockedPackages()
        if (blocked.isEmpty() && !rememberChainBaseline()) return false
        if (!ShizukuHelper.executeShellCommand(arrayOf("cmd", "connectivity", "set-chain3-enabled", "true"))) return false
        if (!setNetworking(packageName, enabled = false)) return false
        statePrefs.edit {
            putStringSet(KEY_BLOCKED, blocked + packageName)
            putLong(KEY_BLOCKED_DAY, day)
        }
        return true
    }

    fun unblock(packageName: String): Boolean {
        val blocked = blockedPackages()
        if (packageName !in blocked) return true
        if (!setNetworking(packageName, enabled = true)) return false
        val remaining = blocked - packageName
        statePrefs.edit { putStringSet(KEY_BLOCKED, remaining) }
        return remaining.isNotEmpty() || restoreChainBaseline()
    }

    fun unblockAll(): Boolean = blockedPackages().all { unblock(it) }

    fun reapplyBlocks(): Boolean = blockedPackages().all { setNetworking(it, enabled = false) } &&
        ShizukuHelper.executeShellCommand(arrayOf("cmd", "connectivity", "set-chain3-enabled", "true"))

    private fun rememberChainBaseline(): Boolean {
        val result = ShizukuHelper.executeShellCommandWithOutput(arrayOf("cmd", "connectivity", "get-chain3-enabled"))
        if (!result.isSuccess) return false
        statePrefs.edit { putBoolean(KEY_CHAIN_WAS_ENABLED, result.output.contains(CHAIN_ENABLED_OUTPUT)) }
        return true
    }

    private fun restoreChainBaseline(): Boolean {
        val wasEnabled = statePrefs.getBoolean(KEY_CHAIN_WAS_ENABLED, false)
        return wasEnabled || ShizukuHelper.executeShellCommand(arrayOf("cmd", "connectivity", "set-chain3-enabled", "false"))
    }

    private fun setNetworking(packageName: String, enabled: Boolean): Boolean =
        ShizukuHelper.executeShellCommand(
            arrayOf("cmd", "connectivity", "set-package-networking-enabled", enabled.toString(), packageName)
        )

    private fun notifiedKey(packageName: String, day: Long) = "$packageName$NOTIFIED_SEPARATOR$day"

    companion object {
        private const val PREFS_NAME = "data_limits"
        private const val STATE_PREFS_NAME = "data_limit_state"
        private const val KEY_LIMITS = "limits"
        private const val KEY_BLOCKED = "blocked_packages"
        private const val KEY_BLOCKED_DAY = "blocked_day"
        private const val KEY_NOTIFIED = "notified"
        private const val KEY_CHAIN_WAS_ENABLED = "chain_was_enabled"
        private const val JSON_MEGABYTES = "mb"
        private const val JSON_BLOCK = "block"
        private const val NOTIFIED_SEPARATOR = "@"
        private const val CHAIN_ENABLED_OUTPUT = "chain:enabled"
        private const val NO_DAY = -1L
        private const val MS_PER_DAY = 86_400_000L

        val isBlockSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        fun today(now: Long = System.currentTimeMillis()): Long =
            (now + TimeZone.getDefault().getOffset(now)) / MS_PER_DAY

        fun todayMobileUsage(): Map<String, Long>? {
            val usage = ActivityHistoryManager.dataUsage() ?: return null
            return mobileUsageOn(usage, today())
        }

        fun mobileUsageOn(usage: List<AppActivity>, day: Long): Map<String, Long> =
            usage.associate { activity ->
                activity.packageName to activity.records
                    .filter { it.key == ActivityHistoryManager.NETWORK_MOBILE && today(it.timeMs) == day }
                    .sumOf { it.bytes }
            }.filterValues { it > 0 }
    }
}
