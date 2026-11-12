package com.arslan.customanimator.utils

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ActivityRecord(
    val key: String,
    val timeMs: Long,
    val durationMs: Long? = null,
    val count: Int = 1,
    val bytes: Long = 0L,
    val backgroundBytes: Long = 0L
)

data class AppActivity(val packageName: String, val records: List<ActivityRecord>, val total: Int) {
    val lastTimeMs: Long get() = records.maxOf { it.timeMs }
    val keys: List<String> get() = records.map { it.key }.distinct()
    val bytes: Long get() = records.sumOf { it.bytes }
}

object ActivityHistoryManager {
    private const val MAX_RECORDS_PER_APP = 300
    private const val HISTORY_MAX_LINES = 20_000
    private const val HISTORY_MAX_CHARS = 1_500_000
    private const val SYSTEM_PACKAGE = "android"
    private const val FIRST_APP_UID = 10_000
    private const val DAY_MS = 86_400_000L
    private const val IGNORED_STATUS_PREFIX = "ignored"
    private const val NULL_PACKAGE = "null"
    private const val APP_ID_RANGE = 100_000
    private const val SECONDS_PER_DAY = 86_400L
    private const val MS_PER_SECOND = 1_000L
    private const val BACKGROUND_SET = "B"
    const val NETWORK_MOBILE = "MOBILE"
    const val NETWORK_WIFI = "WIFI"
    const val TETHERING_ENTRY = "@tethering"
    const val REMOVED_APPS_ENTRY = "@removed"
    private val SPECIAL_DATA_UIDS = mapOf(-4 to REMOVED_APPS_ENTRY, -5 to TETHERING_ENTRY)

    private const val PRIVACY_SCRIPT =
        "dumpsys appops --include-discrete 0 | sed -n '/^Discrete accesses:/,\$p' | " +
            "grep -v -e 'pers-s]' -e 'Device:' -e 'Attribution:' || true"
    private const val VIBRATION_SCRIPT = "dumpsys vibrator_manager | grep ' usage: ' || true"
    private const val ALARM_SCRIPT = "dumpsys alarm | sed -n '/^  Alarm Stats:/,\$p'"
    private const val SENSOR_SCRIPT =
        "pm list packages -U; dumpsys sensorservice | sed -n '/^Previous Registrations:/,\$p' | grep 'result=OK' || true"

    private val PACKAGE_LINE = Regex("""^\s*Package: (\S+)\s*$""")
    private val OP_LINE = Regex("""^\s*([A-Z][A-Z0-9_]+)\s*$""")
    private val ACCESS_LINE = Regex(
        """^\s*Access \[[^\]]*] at (\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})(?: for (\d+) milliseconds)?"""
    )
    private val VIBRATION_DURATION = Regex("""^duration:\s*(-?\d+)ms$""")
    private val VIBRATION_OWNER = Regex("""^(\S+) \(uid=(\d+)""")
    private val ALARM_PACKAGE_HEADER = Regex("""^\s*[^\s:]+:(\S+) \+\S+ running, \d+ wakeups:\s*$""")
    private val ALARM_STAT_LINE = Regex("""^\s*\+\S+ (\d+) wakes \d+ alarms, last (-\S+):\s*$""")
    private val ALARM_TAG_LINE = Regex("""^\s*\*\w+\*:(.+?)\s*$""")
    private val WHITESPACE_RUN = Regex("""\s+""")
    private val DATA_USAGE_LINE = Regex("""^usage (-?\d+) ($NETWORK_MOBILE|$NETWORK_WIFI) ([FB]) (-?\d+) (\d+)$""")
    private val UID_PACKAGE_LINE = Regex("""^package:(\S+) uid:(\d+)""")
    private val SENSOR_LINE = Regex(
        """^(\d{2}):(\d{2}):(\d{2}) \+ .*?uid=\s*(\d+) .*\(sensor, package\): \((.+?)\s*,"""
    )

    fun privacy(): List<AppActivity>? = run(PRIVACY_SCRIPT)?.let(::parsePrivacy)

    fun vibrations(): List<AppActivity>? = run(VIBRATION_SCRIPT)?.let { parseVibrations(it, System.currentTimeMillis()) }

    fun alarms(): List<AppActivity>? = run(ALARM_SCRIPT)?.let { parseAlarms(it, System.currentTimeMillis()) }

    fun sensors(): List<AppActivity>? = run(SENSOR_SCRIPT)?.let { parseSensors(it, System.currentTimeMillis()) }

    fun dataUsage(): List<AppActivity>? {
        val offsetSeconds = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / MS_PER_SECOND
        return run(dataUsageScript(offsetSeconds))?.let { parseDataUsage(it, offsetSeconds) }
    }

    fun dataUsageScript(offsetSeconds: Long): String =
        "pm list packages -U; dumpsys netstats --full --uid | awk -v off=$offsetSeconds '$DATA_USAGE_AWK'"

    private val DATA_USAGE_AWK = """
        /^UID stats:/ { f = 1; next }
        /^[A-Za-z]/ { f = 0 }
        f && /ident=\[/ {
          k = 0
          if (${'$'}0 ~ /ident=\[\{type=0,/) t = "$NETWORK_MOBILE"; else if (${'$'}0 ~ /ident=\[\{type=1,/) t = "$NETWORK_WIFI"; else next
          if (${'$'}0 !~ / set=(DEFAULT|FOREGROUND) / || ${'$'}0 !~ / tag=0x0( |${'$'})/) next
          u = ${'$'}0; sub(/.* uid=/, "", u); sub(/ .*/, "", u)
          s = (${'$'}0 ~ / set=FOREGROUND /) ? "F" : "$BACKGROUND_SET"
          k = 1; next
        }
        f && k && /^ +st=/ { a[u " " t " " s " " int((substr(${'$'}1, 4) + off) / $SECONDS_PER_DAY)] += substr(${'$'}2, 4) + substr(${'$'}4, 4) }
        END { for (x in a) printf "usage %s %.0f\n", x, a[x] }
    """.trimIndent()

    fun parseDataUsage(output: String, offsetSeconds: Long): List<AppActivity> {
        val lines = output.lines()
        val packages = uidPackages(lines)
        val usage = lines.mapNotNull { DATA_USAGE_LINE.find(it)?.destructured }
            .mapNotNull { (uid, network, set, day, bytes) ->
                val packageName = dataEntryForUid(uid.toInt(), packages) ?: return@mapNotNull null
                val background = if (set == BACKGROUND_SET) bytes.toLong() else 0L
                Triple(packageName, network to day.toLong(), bytes.toLong() to background)
            }
        return usage.groupBy { it.first }
            .map { (packageName, entries) -> AppActivity(packageName, dailyRecords(entries, offsetSeconds), entries.size) }
            .sortedByDescending { it.bytes }
    }

    private fun dailyRecords(
        entries: List<Triple<String, Pair<String, Long>, Pair<Long, Long>>>,
        offsetSeconds: Long
    ): List<ActivityRecord> =
        entries.groupBy({ it.second }, { it.third })
            .map { (networkDay, amounts) ->
                ActivityRecord(
                    key = networkDay.first,
                    timeMs = (networkDay.second * SECONDS_PER_DAY - offsetSeconds) * MS_PER_SECOND,
                    count = 0,
                    bytes = amounts.sumOf { it.first },
                    backgroundBytes = amounts.sumOf { it.second }
                )
            }
            .sortedWith(compareByDescending<ActivityRecord> { it.timeMs }.thenBy { it.key })

    private fun uidPackages(lines: List<String>): Map<Int, String> =
        lines.mapNotNull { UID_PACKAGE_LINE.find(it) }
            .associate { it.groupValues[2].toInt() to it.groupValues[1] }

    private fun dataEntryForUid(uid: Int, packages: Map<Int, String>): String? =
        if (uid < 0) SPECIAL_DATA_UIDS[uid] else packageForUid(uid % APP_ID_RANGE, packages)

    private fun packageForUid(appId: Int, packages: Map<Int, String>): String? =
        if (appId < FIRST_APP_UID) SYSTEM_PACKAGE else packages[appId]

    private fun run(script: String): String? {
        val result = ShizukuHelper.executeShellCommandWithOutput(
            arrayOf("sh", "-c", script),
            maxLines = HISTORY_MAX_LINES,
            maxChars = HISTORY_MAX_CHARS
        )
        return result.output.takeIf { result.isSuccess }
    }

    fun parsePrivacy(output: String): List<AppActivity> {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val records = mutableListOf<Pair<String, ActivityRecord>>()
        var packageName = ""
        var op = ""
        output.lineSequence().forEach { line ->
            val packageMatch = PACKAGE_LINE.find(line)
            val opMatch = OP_LINE.find(line)
            if (packageMatch != null) {
                packageName = packageMatch.groupValues[1]
                op = ""
            } else if (opMatch != null) {
                op = opMatch.groupValues[1]
            } else {
                parseAccess(line, format, op)?.let { records += packageName to it }
            }
        }
        return group(records.filter { it.first.isNotEmpty() }) { list ->
            list.groupBy { it.key to it.timeMs }.values.map { same -> same.maxBy { it.durationMs ?: -1L } }
        }
    }

    private fun parseAccess(line: String, format: SimpleDateFormat, op: String): ActivityRecord? {
        if (op.isEmpty()) return null
        val access = ACCESS_LINE.find(line) ?: return null
        val time = parseTime(format, access.groupValues[1]) ?: return null
        return ActivityRecord(op, time, access.groupValues[2].toLongOrNull())
    }

    fun parseVibrations(output: String, now: Long): List<AppActivity> {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val year = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR)
        val records = output.lineSequence()
            .mapNotNull { parseVibration(it, format, year, now) }
            .toList()
        return group(records) { list -> list.distinct() }
    }

    private fun parseVibration(line: String, format: SimpleDateFormat, year: Int, now: Long): Pair<String, ActivityRecord>? {
        val fields = line.split("|").map { it.trim() }
        if (fields.size < 3 || fields[2].startsWith(IGNORED_STATUS_PREFIX)) return null
        val owner = fields.firstNotNullOfOrNull { VIBRATION_OWNER.find(it) } ?: return null
        val usage = fields.firstOrNull { it.startsWith("usage:") }?.removePrefix("usage:")?.trim() ?: return null
        val time = parseTime(format, "$year-${fields[0]}")?.let { if (it > now + DAY_MS) shiftYear(it, -1) else it } ?: return null
        val duration = fields.firstNotNullOfOrNull { VIBRATION_DURATION.find(it) }?.groupValues?.get(1)?.toLong()
        val packageName = ownerPackage(owner.groupValues[1], owner.groupValues[2].toInt())
        return packageName to ActivityRecord(usage, time, duration?.takeIf { it > 0 })
    }

    private fun ownerPackage(name: String, uid: Int): String =
        if (name == NULL_PACKAGE || uid < FIRST_APP_UID) SYSTEM_PACKAGE else name

    fun parseAlarms(output: String, now: Long): List<AppActivity> {
        val records = mutableListOf<Pair<String, ActivityRecord>>()
        var packageName = ""
        var pending: ActivityRecord? = null
        output.lineSequence().forEach { line ->
            val header = ALARM_PACKAGE_HEADER.find(line)
            val stat = ALARM_STAT_LINE.find(line)
            val tag = ALARM_TAG_LINE.find(line)?.groupValues?.get(1)
            if (header != null) {
                packageName = header.groupValues[1]
                pending = null
            } else if (stat != null) {
                val ago = AppOpsAuditManager.parseDuration(stat.groupValues[2])
                pending = ActivityRecord("", now - ago, count = stat.groupValues[1].toInt())
            } else if (tag != null) {
                pending?.takeIf { it.count > 0 && packageName.isNotEmpty() }?.let { records += packageName to it.copy(key = tag) }
                pending = null
            }
        }
        return group(records) { it }.sortedByDescending { it.total }
    }

    fun parseSensors(output: String, now: Long): List<AppActivity> {
        val lines = output.lines()
        val uidPackages = uidPackages(lines)
        val records = lines.mapNotNull { line ->
            val match = SENSOR_LINE.find(line) ?: return@mapNotNull null
            val (hour, minute, second, uidText, sensor) = match.destructured
            val uid = uidText.toInt()
            val packageName = packageForUid(uid, uidPackages) ?: return@mapNotNull null
            packageName to ActivityRecord(sensor.replace(WHITESPACE_RUN, " "), clockTime(now, hour.toInt(), minute.toInt(), second.toInt()))
        }
        return group(records) { it }
    }

    private fun clockTime(now: Long, hour: Int, minute: Int, second: Int): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }
        return if (calendar.timeInMillis > now) calendar.timeInMillis - DAY_MS else calendar.timeInMillis
    }

    private fun group(
        records: List<Pair<String, ActivityRecord>>,
        reduce: (List<ActivityRecord>) -> List<ActivityRecord>
    ): List<AppActivity> =
        records.groupBy({ it.first }, { it.second })
            .map { (packageName, list) ->
                val reduced = reduce(list)
                AppActivity(
                    packageName = packageName,
                    records = reduced.sortedByDescending { it.timeMs }.take(MAX_RECORDS_PER_APP),
                    total = reduced.sumOf { it.count }
                )
            }
            .sortedByDescending { it.lastTimeMs }

    private fun parseTime(format: SimpleDateFormat, text: String): Long? =
        try {
            format.parse(text)?.time
        } catch (e: ParseException) {
            null
        }

    private fun shiftYear(timeMs: Long, years: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = timeMs
            add(Calendar.YEAR, years)
        }.timeInMillis
}
