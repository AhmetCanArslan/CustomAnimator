package com.arslan.customanimator.utils

import java.text.SimpleDateFormat
import java.util.Locale

data class BatteryDrain(val durationMs: Long, val percent: Int, val mah: Double?) {
    val percentPerHour: Double? get() = BatteryReportManager.perHour(percent.toDouble(), durationMs)
    val mahPerHour: Double? get() = mah?.let { BatteryReportManager.perHour(it, durationMs) }
}

data class BatteryReport(
    val unpluggedAtMs: Long?,
    val unpluggedLevel: Int?,
    val total: BatteryDrain,
    val screenOn: BatteryDrain,
    val screenOff: BatteryDrain
)

object BatteryReportManager {

    private const val HOUR_MS = 3_600_000.0
    private const val MIN_RATE_DURATION_MS = 60_000L
    private const val START_CLOCK_FORMAT = "yyyy-MM-dd-HH-mm-ss"
    private const val RESET_HISTORY_SCRIPT =
        "dumpsys batterystats --history | grep -A3 'RESET:TIME' | tail -n 4"

    private val START_CLOCK_REGEX = Regex("""Start clock time: (\d{4}-\d{2}-\d{2}-\d{2}-\d{2}-\d{2})""")
    private val TIME_ON_BATTERY_REGEX = Regex("""Time on battery: (.+?) \(""")
    private val TIME_SCREEN_OFF_REGEX = Regex("""Time on battery screen off: (.+?) \(""")
    private val HISTORY_LEVEL_REGEX = Regex("""^\s*\S+ \(\d+\) (\d{1,3}) """, RegexOption.MULTILINE)

    fun readUnplugHistory(): String =
        BatteryHealthManager.runForOutput(arrayOf("sh", "-c", RESET_HISTORY_SCRIPT))

    fun parse(raw: String, resetHistory: String): BatteryReport? {
        val onBatteryMs = durationOf(TIME_ON_BATTERY_REGEX, raw) ?: return null
        if (onBatteryMs <= 0) return null
        val screenOffMs = durationOf(TIME_SCREEN_OFF_REGEX, raw) ?: 0L
        val values = lineValues(raw)
        val screenOn = BatteryDrain(
            durationMs = (onBatteryMs - screenOffMs).coerceAtLeast(0),
            percent = intOf(values, "Amount discharged while screen on"),
            mah = mahOf(values, "Screen on discharge")
        )
        val screenOff = BatteryDrain(
            durationMs = screenOffMs,
            percent = intOf(values, "Amount discharged while screen off") +
                intOf(values, "Amount discharged while screen doze"),
            mah = sumOrNull(mahOf(values, "Screen off discharge"), mahOf(values, "Screen doze discharge"))
        )
        return BatteryReport(
            unpluggedAtMs = START_CLOCK_REGEX.find(raw)?.let { parseClock(it.groupValues[1]) },
            unpluggedLevel = HISTORY_LEVEL_REGEX.find(resetHistory)?.groupValues?.get(1)?.toIntOrNull(),
            total = BatteryDrain(onBatteryMs, screenOn.percent + screenOff.percent, mahOf(values, "Discharge")),
            screenOn = screenOn,
            screenOff = screenOff
        )
    }

    fun perHour(amount: Double, durationMs: Long): Double? =
        if (durationMs < MIN_RATE_DURATION_MS) null else amount / (durationMs / HOUR_MS)

    private fun durationOf(regex: Regex, raw: String): Long? =
        regex.find(raw)?.let { AppOpsAuditManager.parseDuration(it.groupValues[1]) }

    private fun lineValues(raw: String): Map<String, String> =
        raw.lineSequence()
            .map { it.trim() }
            .mapNotNull { line -> line.indexOf(": ").takeIf { it > 0 }?.let { line.substring(0, it) to line.substring(it + 2) } }
            .distinctBy { it.first }
            .toMap()

    private fun intOf(values: Map<String, String>, key: String): Int =
        values[key]?.trim()?.toIntOrNull() ?: 0

    private fun mahOf(values: Map<String, String>, key: String): Double? =
        values[key]?.removeSuffix("mAh")?.trim()?.toDoubleOrNull()

    private fun sumOrNull(first: Double?, second: Double?): Double? =
        if (first == null && second == null) null else (first ?: 0.0) + (second ?: 0.0)

    private fun parseClock(value: String): Long? =
        runCatching { SimpleDateFormat(START_CLOCK_FORMAT, Locale.US).parse(value)?.time }.getOrNull()
}
