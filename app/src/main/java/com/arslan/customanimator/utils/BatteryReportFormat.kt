package com.arslan.customanimator.utils

import android.content.res.Resources
import com.arslan.customanimator.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun formatMah(value: Double): String = String.format(Locale.getDefault(), "%.1f mAh", value)

private const val REPORT_SEPARATOR = " · "
private const val MINUTE_MS = 60_000L

fun formatHoursMinutes(resources: Resources, millis: Long): String {
    val minutes = millis / MINUTE_MS
    return resources.getString(R.string.bh_report_duration, (minutes / 60).toInt(), (minutes % 60).toInt())
}

fun formatPercentPerHour(value: Double): String = String.format(Locale.getDefault(), "%.1f%%/h", value)

private fun drainAmount(drain: BatteryDrain): String =
    listOfNotNull("${drain.percent}%", drain.mah?.let(::formatMah)).joinToString(REPORT_SEPARATOR)

private fun drainUsage(resources: Resources, drain: BatteryDrain): String =
    formatHoursMinutes(resources, drain.durationMs) + REPORT_SEPARATOR + drainAmount(drain)

private fun drainRate(drain: BatteryDrain): String? =
    listOfNotNull(
        drain.percentPerHour?.let(::formatPercentPerHour),
        drain.mahPerHour?.let { String.format(Locale.getDefault(), "%.0f mAh/h", it) }
    ).joinToString(REPORT_SEPARATOR).ifEmpty { null }

private fun unpluggedSummary(report: BatteryReport): String? =
    listOfNotNull(
        report.unpluggedAtMs?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) },
        report.unpluggedLevel?.let { "$it%" }
    ).joinToString(REPORT_SEPARATOR).ifEmpty { null }

fun reportRows(resources: Resources, report: BatteryReport): List<Pair<String, String>> =
    listOf(
        R.string.bh_report_unplugged to unpluggedSummary(report),
        R.string.bh_report_elapsed to report.unpluggedAtMs?.let { formatHoursMinutes(resources, System.currentTimeMillis() - it) },
        R.string.bh_time_on_battery to formatHoursMinutes(resources, report.total.durationMs),
        R.string.bh_report_used to drainAmount(report.total),
        R.string.bh_report_average to drainRate(report.total),
        R.string.bh_report_screen_on to drainUsage(resources, report.screenOn),
        R.string.bh_report_screen_on_rate to drainRate(report.screenOn),
        R.string.bh_report_screen_off to drainUsage(resources, report.screenOff),
        R.string.bh_report_screen_off_rate to drainRate(report.screenOff)
    ).mapNotNull { (label, value) -> value?.let { resources.getString(label) to it } }
