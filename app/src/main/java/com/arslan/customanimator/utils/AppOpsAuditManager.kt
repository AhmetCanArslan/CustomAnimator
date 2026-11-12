package com.arslan.customanimator.utils

import android.os.Build
import androidx.annotation.StringRes
import com.arslan.customanimator.R

enum class AppOp(val shellName: String, @StringRes val labelRes: Int, val sensitive: Boolean, val minSdk: Int) {
    CAMERA("CAMERA", R.string.app_op_camera, true, Build.VERSION_CODES.M),
    RECORD_AUDIO("RECORD_AUDIO", R.string.app_op_microphone, true, Build.VERSION_CODES.M),
    FINE_LOCATION("FINE_LOCATION", R.string.app_op_fine_location, true, Build.VERSION_CODES.M),
    COARSE_LOCATION("COARSE_LOCATION", R.string.app_op_coarse_location, true, Build.VERSION_CODES.M),
    READ_CLIPBOARD("READ_CLIPBOARD", R.string.app_op_clipboard, true, Build.VERSION_CODES.M),
    RUN_IN_BACKGROUND("RUN_IN_BACKGROUND", R.string.app_op_run_in_background, false, Build.VERSION_CODES.N),
    RUN_ANY_IN_BACKGROUND("RUN_ANY_IN_BACKGROUND", R.string.app_op_run_any_in_background, false, Build.VERSION_CODES.P),
    WAKE_LOCK("WAKE_LOCK", R.string.app_op_wake_lock, false, Build.VERSION_CODES.M),
    SYSTEM_ALERT_WINDOW("SYSTEM_ALERT_WINDOW", R.string.app_op_overlay, false, Build.VERSION_CODES.M);

    companion object {
        val available: List<AppOp> get() = entries.filter { Build.VERSION.SDK_INT >= it.minSdk }

        fun fromShellName(name: String): AppOp? = entries.firstOrNull { it.shellName == name }
    }
}

enum class AppOpMode(
    val shellName: String,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    val minSdk: Int
) {
    ALLOW("allow", R.string.app_op_mode_allow, R.string.app_op_mode_allow_desc, Build.VERSION_CODES.M),
    FOREGROUND("foreground", R.string.app_op_mode_foreground, R.string.app_op_mode_foreground_desc, Build.VERSION_CODES.Q),
    IGNORE("ignore", R.string.app_op_mode_ignore, R.string.app_op_mode_ignore_desc, Build.VERSION_CODES.M),
    DEFAULT("default", R.string.app_op_mode_default, R.string.app_op_mode_default_desc, Build.VERSION_CODES.M);

    companion object {
        val available: List<AppOpMode> get() = entries.filter { Build.VERSION.SDK_INT >= it.minSdk }

        fun fromShellName(name: String): AppOpMode? = entries.firstOrNull { it.shellName == name }
    }
}

data class AppOpState(
    val op: String,
    val mode: String,
    val lastAccessAgoMs: Long?,
    val running: Boolean,
    val uidScoped: Boolean
)

data class AppOpAccess(
    val packageName: String,
    val op: AppOp,
    val agoMs: Long,
    val running: Boolean
)

object AppOpsAuditManager {
    private const val MAX_RECENT = 30
    private const val SCAN_MAX_LINES = 4000
    private const val PACKAGE_MARKER = "#"
    private const val RUNNING_MARKER = "(running)"
    private const val UID_MODE_PREFIX = "Uid mode: "
    private val OP_LINE_REGEX = Regex("""^([A-Z][A-Z0-9_]+): ([a-z]+)(.*)$""")
    private val TIME_REGEX = Regex("""(?:^|; )time=\+(\S+) ago""")
    private val DURATION_PART_REGEX = Regex("""(\d+)(ms|d|h|m|s)""")
    private val PACKAGE_NAME_REGEX = Regex("""^[A-Za-z0-9_.]+$""")
    private val DURATION_UNIT_MS = mapOf(
        "d" to 86_400_000L,
        "h" to 3_600_000L,
        "m" to 60_000L,
        "s" to 1_000L,
        "ms" to 1L
    )

    fun recentAccess(packages: Collection<String>): List<AppOpAccess> {
        val result = ShizukuHelper.executeShellCommandWithOutput(
            arrayOf("sh", "-c", scanScript(packages)),
            maxLines = SCAN_MAX_LINES
        )
        if (!result.isSuccess) return emptyList()
        return parseRecent(result.output)
    }

    fun scanScript(packages: Collection<String>): String {
        val names = packages.filter { PACKAGE_NAME_REGEX.matches(it) }.joinToString(" ")
        val ops = AppOp.entries.filter { it.sensitive }.joinToString("|") { it.shellName }
        return "for p in $names; do echo \"$PACKAGE_MARKER\$p\"; appops get \"\$p\" | grep -E '^($ops): .*time=' || true; done"
    }

    fun parseRecent(output: String): List<AppOpAccess> {
        var packageName: String? = null
        val accesses = mutableListOf<AppOpAccess>()
        output.lineSequence().map { it.trim() }.forEach { line ->
            if (line.startsWith(PACKAGE_MARKER)) {
                packageName = line.removePrefix(PACKAGE_MARKER)
            } else {
                packageName?.let { name -> parseAccess(name, line)?.let(accesses::add) }
            }
        }
        return accesses.sortedBy { it.agoMs }.take(MAX_RECENT)
    }

    private fun parseAccess(packageName: String, line: String): AppOpAccess? {
        val state = parseOpLine(line, uidScoped = false) ?: return null
        val op = AppOp.fromShellName(state.op)?.takeIf { it.sensitive } ?: return null
        val ago = state.lastAccessAgoMs ?: return null
        return AppOpAccess(packageName, op, ago, state.running)
    }

    fun packageOps(packageName: String): List<AppOpState>? {
        val result = ShizukuHelper.executeShellCommandWithOutput(arrayOf("appops", "get", packageName))
        if (!result.isSuccess) return null
        return parsePackageOps(result.output)
    }

    fun parsePackageOps(output: String): List<AppOpState> {
        val lines = output.lineSequence().map { it.trim() }.toList()
        val uidModes = lines.filter { it.startsWith(UID_MODE_PREFIX) }
            .mapNotNull { parseOpLine(it.removePrefix(UID_MODE_PREFIX), uidScoped = true) }
            .associateBy { it.op }
        val packageModes = lines.filterNot { it.startsWith(UID_MODE_PREFIX) }
            .mapNotNull { parseOpLine(it, uidScoped = false) }
            .associateBy { it.op }
        return (uidModes.keys + packageModes.keys).map { op -> mergeStates(uidModes[op], packageModes[op]) }
    }

    private fun mergeStates(uid: AppOpState?, pkg: AppOpState?): AppOpState {
        val base = uid ?: requireNotNull(pkg)
        return base.copy(
            lastAccessAgoMs = pkg?.lastAccessAgoMs,
            running = pkg?.running == true
        )
    }

    private fun parseOpLine(line: String, uidScoped: Boolean): AppOpState? {
        val match = OP_LINE_REGEX.find(line) ?: return null
        val details = match.groupValues[3]
        return AppOpState(
            op = match.groupValues[1],
            mode = match.groupValues[2],
            lastAccessAgoMs = TIME_REGEX.find(details)?.let { parseDuration(it.groupValues[1]) },
            running = details.contains(RUNNING_MARKER),
            uidScoped = uidScoped
        )
    }

    fun parseDuration(text: String): Long =
        DURATION_PART_REGEX.findAll(text).sumOf { part ->
            part.groupValues[1].toLong() * DURATION_UNIT_MS.getValue(part.groupValues[2])
        }

    fun setMode(packageName: String, op: String, mode: AppOpMode, uidScoped: Boolean): Boolean {
        val command = if (uidScoped) {
            arrayOf("appops", "set", "--uid", packageName, op, mode.shellName)
        } else {
            arrayOf("appops", "set", packageName, op, mode.shellName)
        }
        return ShizukuHelper.executeShellCommand(command)
    }

    fun reset(packageName: String): Boolean =
        ShizukuHelper.executeShellCommand(arrayOf("appops", "reset", packageName))
}
