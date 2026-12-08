package com.arslan.customanimator

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.BatteryPreset
import com.arslan.customanimator.data.BatteryTweak
import com.arslan.customanimator.service.BatteryAlertService
import com.arslan.customanimator.ui.components.BroadcastEffect
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.SliderRow
import com.arslan.customanimator.ui.components.StatusPill
import com.arslan.customanimator.ui.components.StatusTone
import com.arslan.customanimator.utils.BatteryAlertPrefs
import com.arslan.customanimator.utils.BatteryReport
import com.arslan.customanimator.utils.BatteryReportManager
import com.arslan.customanimator.utils.reportRows
import com.arslan.customanimator.utils.BatteryTweaksManager
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.LocalWriteSecureSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private const val SECTION_SAVER = "saver"
private const val SECTION_PRESETS = "presets"
private const val SECTION_ADVANCED = "advanced"
private const val SECTION_DOZE = "doze"
private const val SECTION_BACKGROUND = "background"
private const val SECTION_CHARGING = "charging"
private const val SECTION_ALERTS = "alerts"

private class BatterySettings(context: Context, resolver: ContentResolver) {
    private val mgr = BatteryTweaksManager
    val lowPower = mgr.getGlobalInt(resolver, mgr.KEY_LOW_POWER, 0) == 1
    val triggerLevel = mgr.getGlobalInt(resolver, mgr.KEY_LOW_POWER_TRIGGER, 0)
    val sticky = mgr.getGlobalInt(resolver, mgr.KEY_LOW_POWER_STICKY, 0) == 1
    val stickyAuto = mgr.getGlobalInt(resolver, mgr.KEY_STICKY_AUTO_DISABLE_ENABLED, 1) == 1
    val stickyLevel = mgr.getGlobalInt(resolver, mgr.KEY_STICKY_AUTO_DISABLE_LEVEL, 90)
    val autoMode = mgr.getGlobalInt(resolver, mgr.KEY_AUTOMATIC_POWER_SAVE_MODE, 0)
    val adaptiveBattery = mgr.getGlobalInt(resolver, mgr.KEY_ADAPTIVE_BATTERY, 1) == 1
    val autoRestriction = mgr.getGlobalInt(resolver, mgr.KEY_APP_AUTO_RESTRICTION, 1) == 1
    val freezer = mgr.getGlobalString(resolver, mgr.KEY_CACHED_APPS_FREEZER) != "disabled"
    val bleScan = mgr.getGlobalInt(resolver, mgr.KEY_BLE_SCAN_ALWAYS, 0) == 1
    val adaptiveCharging = mgr.getSecureInt(resolver, mgr.KEY_ADAPTIVE_CHARGING, 0) == 1
    val chargingSounds = mgr.getSecureInt(resolver, mgr.KEY_CHARGING_SOUNDS, 1) == 1
    val chargingVibration = mgr.getSecureInt(resolver, mgr.KEY_CHARGING_VIBRATION, 1) == 1
    val saverRaw = mgr.getGlobalString(resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS)
    val dozeRaw = mgr.getGlobalString(resolver, mgr.KEY_DEVICE_IDLE_CONSTANTS)
    val dozeValues = mgr.parseConstants(dozeRaw)
    val appliedSaver = mgr.getAppliedPreset(context, mgr.GROUP_SAVER)
    val appliedDoze = mgr.getAppliedPreset(context, mgr.GROUP_DOZE)
    val policyValues: Map<String, String> = mgr.parseConstants(saverRaw).let { current ->
        mgr.policyTweaks.associate { tweak -> tweak.key to (current[tweak.key] ?: tweakDefault(tweak)) }
    }
}

private fun tweakDefault(tweak: BatteryTweak): String = when (tweak) {
    is BatteryTweak.Toggle -> tweak.default.toString()
    is BatteryTweak.FloatRange -> tweak.default.toString()
    is BatteryTweak.Choice -> tweak.default.toString()
    is BatteryTweak.IntRange -> tweak.default.toString()
}

private fun presetMatches(raw: String, values: Map<String, String>, constants: Map<String, String>, applied: String?, id: String): Boolean =
    when {
        raw.isNotBlank() -> constants.isNotEmpty() && constants.all { values[it.key] == it.value }
        constants.isEmpty() -> applied == null || applied == id
        else -> applied == id
    }

private class BatteryLiveStatus(val level: Int, val status: Int, val temperature: Int)

@Composable
fun BatteryScreenContent(
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    onNavigateToDozeWhitelist: () -> Unit,
    onNavigateToBatteryHealth: () -> Unit,
    onNavigateToBatteryStatistics: () -> Unit,
    onNavigateToBatteryReport: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val resolver = context.contentResolver
    val mgr = BatteryTweaksManager
    val canWrite = hasShizukuPermission || LocalWriteSecureSettings.current

    var refreshToken by remember { mutableIntStateOf(0) }
    val settings = remember(refreshToken) { BatterySettings(context, resolver) }
    var live by remember { mutableStateOf<BatteryLiveStatus?>(null) }
    BroadcastEffect(Intent.ACTION_BATTERY_CHANGED) { intent ->
        live = BatteryLiveStatus(
            level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
            status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1),
            temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        )
    }

    var sinceCharge by remember { mutableStateOf<BatteryReport?>(null) }
    var sinceChargeLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(hasShizukuPermission, live?.level) {
        if (!hasShizukuPermission) return@LaunchedEffect
        sinceCharge = withContext(Dispatchers.IO) { BatteryReportManager.readReport() }
        sinceChargeLoaded = true
    }

    var collapsed by remember { mutableStateOf(setOf(SECTION_ADVANCED, SECTION_DOZE)) }
    val toggleSection: (String) -> Unit = { section ->
        collapsed = if (section in collapsed) collapsed - section else collapsed + section
    }

    val coroutineScope = rememberCoroutineScope()
    val write: (() -> Boolean) -> Unit = { action ->
        coroutineScope.launch {
            withContext(Dispatchers.IO) { action() }
            refreshToken++
        }
    }
    val writeGlobal: (String, String) -> Unit = { key, value -> write { mgr.putGlobal(context, resolver, key, value) } }
    val writeSecure: (String, String) -> Unit = { key, value -> write { mgr.putSecure(context, resolver, key, value) } }
    val writePolicy: (String, String) -> Unit = { key, value ->
        val next = settings.policyValues + (key to value)
        write {
            mgr.setAppliedPreset(context, mgr.GROUP_SAVER, "")
            mgr.putGlobal(context, resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS, mgr.serialiseConstants(next))
        }
    }
    val alertRows = rememberAlertRows(context)
    val section: LazyListScope.(String, Int, ImageVector, List<@Composable () -> Unit>) -> Unit = { key, title, icon, rows ->
        collapsibleCardSection(key, title, icon, collapsed, toggleSection, *rows.toTypedArray())
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        item { BatteryStatusCard(live, settings.lowPower, sinceChargeNote(hasShizukuPermission, sinceChargeLoaded), sinceCharge, onNavigateToBatteryReport) }
        item { Spacer(Modifier.height(16.dp)) }
        cardRows(
            {
                NavigationRow(
                    icon = Icons.Filled.BarChart,
                    title = stringResource(R.string.bt_statistics_title),
                    description = stringResource(R.string.bt_statistics_nav_desc),
                    onClick = onNavigateToBatteryStatistics
                )
            },
            {
                NavigationRow(
                    icon = Icons.Filled.BatteryChargingFull,
                    title = stringResource(R.string.bh_title),
                    description = stringResource(R.string.bh_nav_desc),
                    onClick = onNavigateToBatteryHealth
                )
            },
            {
                NavigationRow(
                    icon = Icons.Filled.Check,
                    title = stringResource(R.string.doze_whitelist),
                    description = stringResource(R.string.doze_whitelist_desc),
                    onClick = onNavigateToDozeWhitelist
                )
            }
        )
        item { Spacer(Modifier.height(16.dp)) }
        if (!canWrite) {
            item {
                Column {
                    SetupNudgeCard(message = stringResource(R.string.bt_needs_permission), onOpenSetup = openSetup)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        item {
            Column {
                InfoNote(text = stringResource(R.string.bt_info_body), dismissKey = "bt_info_note")
                Spacer(Modifier.height(8.dp))
            }
        }

        section(SECTION_SAVER, R.string.bt_section_saver, Icons.Filled.BatterySaver, saverRows(context, settings, canWrite, hasShizukuPermission, writeGlobal, write))
        presetSections(context, settings, canWrite, writePolicy, write, section)
        section(SECTION_DOZE, R.string.bt_section_doze, Icons.Filled.Bedtime, dozeRows(context, settings, canWrite, write))
        section(SECTION_BACKGROUND, R.string.bt_section_background, Icons.Filled.Block, backgroundRows(settings, canWrite, writeGlobal))
        section(SECTION_CHARGING, R.string.bt_section_charging, Icons.Filled.Power, chargingRows(settings, canWrite, writeSecure))
        section(SECTION_ALERTS, R.string.bt_section_alerts, Icons.Filled.BatteryAlert, alertRows)

        item {
            OutlinedButton(
                onClick = { write { resetBatteryTweaks(context, resolver) } },
                enabled = canWrite,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.bt_reset_all))
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun resetBatteryTweaks(context: Context, resolver: ContentResolver): Boolean {
    val mgr = BatteryTweaksManager
    var success = mgr.clearGlobal(context, resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS)
    success = mgr.clearGlobal(context, resolver, mgr.KEY_DEVICE_IDLE_CONSTANTS) || success
    success = mgr.putGlobal(context, resolver, mgr.KEY_LOW_POWER, "0") || success
    success = mgr.putGlobal(context, resolver, mgr.KEY_LOW_POWER_TRIGGER, "0") || success
    success = mgr.putGlobal(context, resolver, mgr.KEY_APP_STANDBY, "1") || success
    mgr.setAppliedPreset(context, mgr.GROUP_SAVER, "default")
    mgr.setAppliedPreset(context, mgr.GROUP_DOZE, "default")
    return success
}

private fun sinceChargeNote(hasShizukuPermission: Boolean, loaded: Boolean): Int? = when {
    !hasShizukuPermission -> R.string.bh_needs_shizuku
    loaded -> R.string.bh_empty
    else -> null
}

private fun optionalRow(show: Boolean, row: @Composable () -> Unit): (@Composable () -> Unit)? = row.takeIf { show }

private fun flag(value: Boolean): String = if (value) "1" else "0"

private fun saverRows(
    context: Context,
    settings: BatterySettings,
    canWrite: Boolean,
    hasShizukuPermission: Boolean,
    writeGlobal: (String, String) -> Unit,
    write: (() -> Boolean) -> Unit
): List<@Composable () -> Unit> {
    val mgr = BatteryTweaksManager
    return listOfNotNull<@Composable () -> Unit>(
        @Composable {
            ToggleRow(Icons.Filled.BatterySaver, stringResource(R.string.bt_low_power), stringResource(R.string.bt_low_power_desc), settings.lowPower, canWrite) {
                writeGlobal(mgr.KEY_LOW_POWER, flag(it))
            }
        },
        @Composable {
            SliderRow(
                title = stringResource(R.string.bt_trigger_level),
                description = stringResource(R.string.bt_trigger_level_desc),
                value = settings.triggerLevel.toFloat(),
                min = 0f,
                max = 75f,
                steps = 0,
                enabled = canWrite,
                display = { "${it.roundToInt()}%" }
            ) { writeGlobal(mgr.KEY_LOW_POWER_TRIGGER, it.roundToInt().toString()) }
        },
        @Composable {
            BatteryChoiceRow(
                title = stringResource(R.string.bt_auto_mode),
                description = stringResource(R.string.bt_auto_mode_desc),
                selected = settings.autoMode,
                options = listOf(stringResource(R.string.bt_auto_mode_percentage), stringResource(R.string.bt_auto_mode_routine)),
                enabled = canWrite
            ) { mode ->
                write {
                    if (hasShizukuPermission) mgr.setAdaptivePowerSaver(mode == 1)
                    mgr.putGlobal(context, context.contentResolver, mgr.KEY_AUTOMATIC_POWER_SAVE_MODE, mode.toString())
                }
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.PushPin, stringResource(R.string.bt_sticky), stringResource(R.string.bt_sticky_desc), settings.sticky, canWrite) {
                writeGlobal(mgr.KEY_LOW_POWER_STICKY, flag(it))
            }
        },
        optionalRow(settings.sticky) {
            ToggleRow(
                Icons.Filled.AutoMode,
                stringResource(R.string.bt_sticky_auto_disable),
                stringResource(R.string.bt_sticky_auto_disable_desc),
                settings.stickyAuto,
                canWrite
            ) { writeGlobal(mgr.KEY_STICKY_AUTO_DISABLE_ENABLED, flag(it)) }
        },
        optionalRow(settings.sticky && settings.stickyAuto) {
            SliderRow(
                title = stringResource(R.string.bt_sticky_level),
                description = stringResource(R.string.bt_sticky_level_desc),
                value = settings.stickyLevel.toFloat(),
                min = 10f,
                max = 100f,
                steps = 0,
                enabled = canWrite,
                display = { "${it.roundToInt()}%" }
            ) { writeGlobal(mgr.KEY_STICKY_AUTO_DISABLE_LEVEL, it.roundToInt().toString()) }
        }
    )
}

private fun presetRows(
    context: Context,
    presets: List<BatteryPreset>,
    group: String,
    constantsKey: String,
    selected: (BatteryPreset) -> Boolean,
    canWrite: Boolean,
    constantsFor: (BatteryPreset) -> Map<String, String>,
    write: (() -> Boolean) -> Unit
): List<@Composable () -> Unit> {
    val mgr = BatteryTweaksManager
    val resolver = context.contentResolver
    return presets.map<BatteryPreset, @Composable () -> Unit> { preset ->
        @Composable {
            PresetRow(stringResource(preset.titleRes), stringResource(preset.descriptionRes), selected(preset), canWrite) {
                write {
                    mgr.setAppliedPreset(context, group, preset.id)
                    if (preset.constants.isEmpty()) mgr.clearGlobal(context, resolver, constantsKey)
                    else mgr.putGlobal(context, resolver, constantsKey, mgr.serialiseConstants(constantsFor(preset)))
                }
            }
        }
    }
}

private fun LazyListScope.presetSections(
    context: Context,
    settings: BatterySettings,
    canWrite: Boolean,
    writePolicy: (String, String) -> Unit,
    write: (() -> Boolean) -> Unit,
    section: LazyListScope.(String, Int, ImageVector, List<@Composable () -> Unit>) -> Unit
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        section(SECTION_PRESETS, R.string.bt_section_presets, Icons.Filled.Tune, listOf(
            @Composable { UnsupportedCard(stringResource(R.string.bt_requires_android10, Build.VERSION.RELEASE)) }
        ))
        return
    }
    val mgr = BatteryTweaksManager
    val rows = presetRows(
        context = context,
        presets = mgr.saverPresets,
        group = mgr.GROUP_SAVER,
        constantsKey = mgr.KEY_BATTERY_SAVER_CONSTANTS,
        selected = { presetMatches(settings.saverRaw, settings.policyValues, it.constants, settings.appliedSaver, it.id) },
        canWrite = canWrite,
        constantsFor = { settings.policyValues + it.constants },
        write = write
    ) + @Composable { NoteRow(stringResource(R.string.bt_policy_note)) }
    section(SECTION_PRESETS, R.string.bt_section_presets, Icons.Filled.Tune, rows)
    section(SECTION_ADVANCED, R.string.bt_show_advanced, Icons.Filled.Science, mgr.policyTweaks.map<BatteryTweak, @Composable () -> Unit> { tweak ->
        @Composable { PolicyTweakRow(tweak, settings.policyValues[tweak.key].orEmpty(), canWrite, writePolicy) }
    })
}

@Composable
private fun PolicyTweakRow(tweak: BatteryTweak, raw: String, canWrite: Boolean, writePolicy: (String, String) -> Unit) {
    when (tweak) {
        is BatteryTweak.Toggle -> ToggleRow(
            Icons.Filled.Tune,
            stringResource(tweak.titleRes),
            stringResource(tweak.descriptionRes),
            raw.toBooleanStrictOrNull() ?: tweak.default,
            canWrite
        ) { writePolicy(tweak.key, it.toString()) }

        is BatteryTweak.FloatRange -> SliderRow(
            title = stringResource(tweak.titleRes),
            description = stringResource(tweak.descriptionRes),
            value = raw.toFloatOrNull() ?: tweak.default,
            min = tweak.min,
            max = tweak.max,
            steps = 8,
            enabled = canWrite,
            display = { String.format(Locale.US, "%.2f", it) }
        ) { writePolicy(tweak.key, String.format(Locale.US, "%.2f", it)) }

        is BatteryTweak.Choice -> BatteryChoiceRow(
            title = stringResource(tweak.titleRes),
            description = stringResource(tweak.descriptionRes),
            selected = raw.toIntOrNull() ?: tweak.default,
            options = tweak.optionLabels.map { stringResource(it) },
            enabled = canWrite
        ) { writePolicy(tweak.key, it.toString()) }

        is BatteryTweak.IntRange -> SliderRow(
            title = stringResource(tweak.titleRes),
            description = stringResource(tweak.descriptionRes),
            value = (raw.toIntOrNull() ?: tweak.default).toFloat(),
            min = tweak.min.toFloat(),
            max = tweak.max.toFloat(),
            steps = 0,
            enabled = canWrite,
            display = { it.roundToInt().toString() }
        ) { writePolicy(tweak.key, it.roundToInt().toString()) }
    }
}

private fun dozeRows(
    context: Context,
    settings: BatterySettings,
    canWrite: Boolean,
    write: (() -> Boolean) -> Unit
): List<@Composable () -> Unit> {
    val mgr = BatteryTweaksManager
    return presetRows(
        context = context,
        presets = mgr.dozePresets,
        group = mgr.GROUP_DOZE,
        constantsKey = mgr.KEY_DEVICE_IDLE_CONSTANTS,
        selected = { presetMatches(settings.dozeRaw, settings.dozeValues, it.constants, settings.appliedDoze, it.id) },
        canWrite = canWrite,
        constantsFor = { it.constants },
        write = write
    ) + @Composable { NoteRow(stringResource(R.string.bt_doze_warning), MaterialTheme.colorScheme.error) }
}

private fun backgroundRows(
    settings: BatterySettings,
    canWrite: Boolean,
    writeGlobal: (String, String) -> Unit
): List<@Composable () -> Unit> {
    val mgr = BatteryTweaksManager
    return listOf<@Composable () -> Unit>(
        @Composable {
            ToggleRow(Icons.Filled.AutoAwesome, stringResource(R.string.bt_adaptive_battery), stringResource(R.string.bt_adaptive_battery_desc), settings.adaptiveBattery, canWrite) {
                writeGlobal(mgr.KEY_ADAPTIVE_BATTERY, flag(it))
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.Block, stringResource(R.string.bt_app_auto_restriction), stringResource(R.string.bt_app_auto_restriction_desc), settings.autoRestriction, canWrite) {
                writeGlobal(mgr.KEY_APP_AUTO_RESTRICTION, flag(it))
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.AcUnit, stringResource(R.string.bt_cached_freezer), stringResource(R.string.bt_cached_freezer_desc), settings.freezer, canWrite) {
                writeGlobal(mgr.KEY_CACHED_APPS_FREEZER, if (it) "enabled" else "disabled")
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.Bluetooth, stringResource(R.string.bt_ble_scan), stringResource(R.string.bt_ble_scan_desc), settings.bleScan, canWrite) {
                writeGlobal(mgr.KEY_BLE_SCAN_ALWAYS, flag(it))
            }
        }
    )
}

private fun chargingRows(
    settings: BatterySettings,
    canWrite: Boolean,
    writeSecure: (String, String) -> Unit
): List<@Composable () -> Unit> {
    val mgr = BatteryTweaksManager
    return listOf<@Composable () -> Unit>(
        @Composable {
            ToggleRow(Icons.Filled.BatteryChargingFull, stringResource(R.string.bt_adaptive_charging), stringResource(R.string.bt_adaptive_charging_desc), settings.adaptiveCharging, canWrite) {
                writeSecure(mgr.KEY_ADAPTIVE_CHARGING, flag(it))
            }
        },
        @Composable {
            ToggleRow(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.bt_charging_sounds), stringResource(R.string.bt_charging_sounds_desc), settings.chargingSounds, canWrite) {
                writeSecure(mgr.KEY_CHARGING_SOUNDS, flag(it))
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.Vibration, stringResource(R.string.bt_charging_vibration), stringResource(R.string.bt_charging_vibration_desc), settings.chargingVibration, canWrite) {
                writeSecure(mgr.KEY_CHARGING_VIBRATION, flag(it))
            }
        }
    )
}

private class AlertState(prefs: BatteryAlertPrefs) {
    var lowEnabled by mutableStateOf(prefs.lowEnabled)
    var lowLevel by mutableIntStateOf(prefs.lowLevel)
    var highEnabled by mutableStateOf(prefs.highEnabled)
    var highLevel by mutableIntStateOf(prefs.highLevel)
    var repeat by mutableStateOf(prefs.repeatAlerts)
    var liveEnabled by mutableStateOf(prefs.liveEnabled)
    var liveInterval by mutableIntStateOf(prefs.liveIntervalSeconds)
}

@Composable
private fun rememberAlertRows(context: Context): List<@Composable () -> Unit> {
    val prefs = remember { BatteryAlertPrefs(context) }
    val state = remember { AlertState(prefs) }
    val requestNotificationPermission = rememberNotificationPermissionRequest()
    val levelRow: @Composable (Int, Int, Int, Float, Float, (Int) -> Unit) -> Unit = { title, desc, value, min, max, onChange ->
        SliderRow(
            title = stringResource(title),
            description = stringResource(desc),
            value = value.toFloat(),
            min = min,
            max = max,
            steps = 0,
            enabled = true,
            display = { "${it.roundToInt()}%" }
        ) { onChange(it.roundToInt()) }
    }
    return listOfNotNull<@Composable () -> Unit>(
        @Composable { NoteRow(stringResource(R.string.bt_alert_info)) },
        @Composable {
            ToggleRow(Icons.Filled.Notifications, stringResource(R.string.bt_live), stringResource(R.string.bt_live_desc), state.liveEnabled) { enable ->
                val apply = {
                    state.liveEnabled = enable
                    prefs.liveEnabled = enable
                    if (enable) requestNotificationPermission()
                    BatteryAlertService.sync(context)
                }
                if (enable) runWithPremiumFeature(context, R.string.bt_live, apply) else apply()
            }
        },
        optionalRow(state.liveEnabled) {
            BatteryChoiceRow(
                title = stringResource(R.string.bt_live_interval),
                description = stringResource(R.string.bt_live_interval_desc),
                selected = BatteryAlertPrefs.LIVE_INTERVALS.indexOf(state.liveInterval),
                options = BatteryAlertPrefs.LIVE_INTERVALS.map { stringResource(R.string.bt_live_interval_seconds, it) },
                enabled = true
            ) { index ->
                state.liveInterval = BatteryAlertPrefs.LIVE_INTERVALS[index]
                prefs.liveIntervalSeconds = state.liveInterval
                BatteryAlertService.sync(context)
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.BatteryAlert, stringResource(R.string.bt_alert_low), stringResource(R.string.bt_alert_low_desc), state.lowEnabled) {
                state.lowEnabled = it
                prefs.lowEnabled = it
                prefs.lowNotified = false
                if (it) requestNotificationPermission()
                BatteryAlertService.sync(context)
            }
        },
        optionalRow(state.lowEnabled) {
            levelRow(R.string.bt_alert_low_level, R.string.bt_alert_low_level_desc, state.lowLevel, 5f, 50f) {
                state.lowLevel = it
                prefs.lowLevel = it
                prefs.lowNotified = false
                BatteryAlertService.sync(context)
            }
        },
        @Composable {
            ToggleRow(Icons.Filled.BatteryFull, stringResource(R.string.bt_alert_high), stringResource(R.string.bt_alert_high_desc), state.highEnabled) {
                state.highEnabled = it
                prefs.highEnabled = it
                prefs.highNotified = false
                if (it) requestNotificationPermission()
                BatteryAlertService.sync(context)
            }
        },
        optionalRow(state.highEnabled) {
            levelRow(R.string.bt_alert_high_level, R.string.bt_alert_high_level_desc, state.highLevel, 50f, 100f) {
                state.highLevel = it
                prefs.highLevel = it
                prefs.highNotified = false
                BatteryAlertService.sync(context)
            }
        },
        optionalRow(state.lowEnabled || state.highEnabled) {
            ToggleRow(Icons.Filled.Repeat, stringResource(R.string.bt_alert_repeat), stringResource(R.string.bt_alert_repeat_desc), state.repeat) {
                state.repeat = it
                prefs.repeatAlerts = it
            }
        }
    )
}

private val STATUS_LABEL_RES = mapOf(
    BatteryManager.BATTERY_STATUS_CHARGING to R.string.bh_status_charging,
    BatteryManager.BATTERY_STATUS_DISCHARGING to R.string.bh_status_discharging,
    BatteryManager.BATTERY_STATUS_NOT_CHARGING to R.string.bh_status_not_charging,
    BatteryManager.BATTERY_STATUS_FULL to R.string.bh_status_full
)

@Composable
private fun BatteryStatusCard(live: BatteryLiveStatus?, lowPower: Boolean, sinceChargeNote: Int?, sinceCharge: BatteryReport?, onOpenReport: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    AppCard(contentPadding = 16.dp, containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = live?.level?.takeIf { it >= 0 }?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(live?.let { STATUS_LABEL_RES[it.status] } ?: R.string.bh_unknown),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    live?.temperature?.takeIf { it != Int.MIN_VALUE }?.let { temp ->
                        StatusPill(text = String.format(LocalLocale.current.platformLocale, "%.1f °C", temp / 10f))
                    }
                    if (lowPower) StatusPill(text = stringResource(R.string.bt_low_power), tone = StatusTone.WARNING)
                }
            }
            FilledTonalButton(
                onClick = { runWithPremiumFeature(context, R.string.bh_section_report, onOpenReport) },
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.SmallContentPadding
            ) {
                Icon(Icons.Filled.Insights, contentDescription = null, modifier = Modifier.size(ButtonDefaults.SmallIconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.bt_report_short))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.bt_report_since_charge),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        )
        if (sinceCharge == null && sinceChargeNote != null) {
            Text(
                text = stringResource(sinceChargeNote),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        sinceCharge?.let { report ->
            Spacer(Modifier.height(4.dp))
            reportRows(resources, report).forEach { (label, value) ->
                Row(modifier = Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteRow(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@Composable
private fun BatteryChoiceRow(
    title: String,
    description: String,
    selected: Int,
    options: List<String>,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = options.getOrElse(selected) { options.firstOrNull().orEmpty() },
                modifier = Modifier.widthIn(max = 120.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, label ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { if (index == selected) Icon(Icons.Default.Check, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    }
                )
            }
        }
    }
}

@Composable
private fun PresetRow(title: String, description: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else null,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
