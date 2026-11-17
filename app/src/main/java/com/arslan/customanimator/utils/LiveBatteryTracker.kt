package com.arslan.customanimator.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

data class ChargingSession(val pluggedAtMs: Long, val pluggedLevel: Int, val level: Int, val averageCurrentMa: Int?) {
    val durationMs: Long get() = System.currentTimeMillis() - pluggedAtMs
    val percentPerHour: Double? get() = BatteryReportManager.perHour((level - pluggedLevel).toDouble(), durationMs)
}

class LiveBatteryTracker(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun onBattery(level: Int, charging: Boolean, screenOn: Boolean, currentMa: Int) {
        val now = System.currentTimeMillis()
        val wasCharging = prefs.getBoolean(KEY_CHARGING, false)
        val known = prefs.contains(KEY_CHARGING)
        when {
            !known || charging != wasCharging -> startSession(charging, level, screenOn, now)
            charging -> addCurrentSample(currentMa)
            else -> recordDischarge(level, screenOn, now)
        }
    }

    fun onScreen(screenOn: Boolean) {
        if (prefs.getBoolean(KEY_CHARGING, true)) return
        closeSegment(System.currentTimeMillis(), prefs.getInt(KEY_SEGMENT_LEVEL, 0), screenOn)
    }

    private fun startSession(charging: Boolean, level: Int, screenOn: Boolean, now: Long) {
        prefs.edit {
            clear()
            putBoolean(KEY_CHARGING, charging)
            putLong(KEY_START_AT, now)
            putInt(KEY_START_LEVEL, level)
            putLong(KEY_SEGMENT_AT, now)
            putInt(KEY_SEGMENT_LEVEL, level)
            putBoolean(KEY_SCREEN_ON, screenOn)
        }
    }

    private fun addCurrentSample(currentMa: Int) {
        if (currentMa <= 0) return
        prefs.edit {
            putLong(KEY_CURRENT_SUM, prefs.getLong(KEY_CURRENT_SUM, 0) + currentMa)
            putInt(KEY_CURRENT_COUNT, prefs.getInt(KEY_CURRENT_COUNT, 0) + 1)
        }
    }

    private fun recordDischarge(level: Int, screenOn: Boolean, now: Long) {
        val segmentLevel = prefs.getInt(KEY_SEGMENT_LEVEL, level)
        if (level >= segmentLevel && screenOn == prefs.getBoolean(KEY_SCREEN_ON, screenOn)) return
        closeSegment(now, level, screenOn)
    }

    private fun closeSegment(now: Long, level: Int, screenOn: Boolean) {
        val wasOn = prefs.getBoolean(KEY_SCREEN_ON, screenOn)
        val timeKey = if (wasOn) KEY_ON_MS else KEY_OFF_MS
        val dropKey = if (wasOn) KEY_ON_DROP else KEY_OFF_DROP
        val drop = (prefs.getInt(KEY_SEGMENT_LEVEL, level) - level).coerceAtLeast(0)
        prefs.edit {
            putLong(timeKey, prefs.getLong(timeKey, 0) + (now - prefs.getLong(KEY_SEGMENT_AT, now)).coerceAtLeast(0))
            putInt(dropKey, prefs.getInt(dropKey, 0) + drop)
            putLong(KEY_SEGMENT_AT, now)
            putInt(KEY_SEGMENT_LEVEL, level)
            putBoolean(KEY_SCREEN_ON, screenOn)
        }
    }

    fun chargingSession(level: Int): ChargingSession? {
        if (!prefs.getBoolean(KEY_CHARGING, false)) return null
        val count = prefs.getInt(KEY_CURRENT_COUNT, 0)
        return ChargingSession(
            pluggedAtMs = prefs.getLong(KEY_START_AT, System.currentTimeMillis()),
            pluggedLevel = prefs.getInt(KEY_START_LEVEL, level),
            level = level,
            averageCurrentMa = if (count > 0) (prefs.getLong(KEY_CURRENT_SUM, 0) / count).toInt() else null
        )
    }

    fun dischargeReport(): BatteryReport? {
        if (prefs.getBoolean(KEY_CHARGING, true)) return null
        val now = System.currentTimeMillis()
        val openMs = (now - prefs.getLong(KEY_SEGMENT_AT, now)).coerceAtLeast(0)
        val screenOn = prefs.getBoolean(KEY_SCREEN_ON, false)
        val on = BatteryDrain(prefs.getLong(KEY_ON_MS, 0) + if (screenOn) openMs else 0, prefs.getInt(KEY_ON_DROP, 0), null)
        val off = BatteryDrain(prefs.getLong(KEY_OFF_MS, 0) + if (screenOn) 0 else openMs, prefs.getInt(KEY_OFF_DROP, 0), null)
        return BatteryReport(
            unpluggedAtMs = prefs.getLong(KEY_START_AT, now),
            unpluggedLevel = prefs.getInt(KEY_START_LEVEL, 0),
            total = BatteryDrain(on.durationMs + off.durationMs, on.percent + off.percent, null),
            screenOn = on,
            screenOff = off
        )
    }

    fun clear() {
        prefs.edit { clear() }
    }

    companion object {
        private const val PREFS_NAME = "battery_live_state"
        private const val KEY_CHARGING = "charging"
        private const val KEY_START_AT = "start_at"
        private const val KEY_START_LEVEL = "start_level"
        private const val KEY_SEGMENT_AT = "segment_at"
        private const val KEY_SEGMENT_LEVEL = "segment_level"
        private const val KEY_SCREEN_ON = "screen_on"
        private const val KEY_ON_MS = "screen_on_ms"
        private const val KEY_OFF_MS = "screen_off_ms"
        private const val KEY_ON_DROP = "screen_on_drop"
        private const val KEY_OFF_DROP = "screen_off_drop"
        private const val KEY_CURRENT_SUM = "current_sum"
        private const val KEY_CURRENT_COUNT = "current_count"
    }
}
