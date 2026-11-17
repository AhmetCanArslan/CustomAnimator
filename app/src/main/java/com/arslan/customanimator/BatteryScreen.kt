package com.arslan.customanimator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.arslan.customanimator.ui.components.SliderRow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.BatteryTweak
import com.arslan.customanimator.service.BatteryAlertService
import com.arslan.customanimator.ui.theme.Motion
import com.arslan.customanimator.utils.BatteryAlertPrefs
import com.arslan.customanimator.utils.BatteryTweaksManager
import kotlin.math.roundToInt
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.LocalWriteSecureSettings
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.AppSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BatteryScreenContent(
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    onNavigateToDozeWhitelist: () -> Unit,
    onNavigateToBatteryHealth: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val openSetup = LocalOpenSetupGuide.current
    val resolver = context.contentResolver
    val mgr = BatteryTweaksManager

    val canWrite = hasShizukuPermission || LocalWriteSecureSettings.current

    var refreshToken by remember { mutableIntStateOf(0) }

    val lowPower = remember(refreshToken) { mgr.getGlobalInt(resolver, mgr.KEY_LOW_POWER, 0) == 1 }
    val triggerLevel = remember(refreshToken) { mgr.getGlobalInt(resolver, mgr.KEY_LOW_POWER_TRIGGER, 0) }
    val sticky = remember(refreshToken) { mgr.getGlobalInt(resolver, mgr.KEY_LOW_POWER_STICKY, 0) == 1 }
    val stickyAuto = remember(refreshToken) {
        mgr.getGlobalInt(resolver, mgr.KEY_STICKY_AUTO_DISABLE_ENABLED, 1) == 1
    }
    val stickyLevel = remember(refreshToken) {
        mgr.getGlobalInt(resolver, mgr.KEY_STICKY_AUTO_DISABLE_LEVEL, 90)
    }
    val autoMode = remember(refreshToken) {
        mgr.getGlobalInt(resolver, mgr.KEY_AUTOMATIC_POWER_SAVE_MODE, 0)
    }
    val adaptiveBattery = remember(refreshToken) {
        mgr.getGlobalInt(resolver, mgr.KEY_ADAPTIVE_BATTERY, 1) == 1
    }
    val autoRestriction = remember(refreshToken) {
        mgr.getGlobalInt(resolver, mgr.KEY_APP_AUTO_RESTRICTION, 1) == 1
    }
    val freezer = remember(refreshToken) {
        mgr.getGlobalString(resolver, mgr.KEY_CACHED_APPS_FREEZER) != "disabled"
    }
    val bleScan = remember(refreshToken) { mgr.getGlobalInt(resolver, mgr.KEY_BLE_SCAN_ALWAYS, 0) == 1 }
    val adaptiveCharging = remember(refreshToken) {
        mgr.getSecureInt(resolver, mgr.KEY_ADAPTIVE_CHARGING, 0) == 1
    }
    val chargingSounds = remember(refreshToken) {
        mgr.getSecureInt(resolver, mgr.KEY_CHARGING_SOUNDS, 1) == 1
    }
    val chargingVibration = remember(refreshToken) {
        mgr.getSecureInt(resolver, mgr.KEY_CHARGING_VIBRATION, 1) == 1
    }

    val saverRaw = remember(refreshToken) {
        mgr.getGlobalString(resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS)
    }
    val dozeRaw = remember(refreshToken) {
        mgr.getGlobalString(resolver, mgr.KEY_DEVICE_IDLE_CONSTANTS)
    }
    val dozeValues = remember(dozeRaw) { mgr.parseConstants(dozeRaw) }
    val appliedSaver = remember(refreshToken) { mgr.getAppliedPreset(context, mgr.GROUP_SAVER) }
    val appliedDoze = remember(refreshToken) { mgr.getAppliedPreset(context, mgr.GROUP_DOZE) }

    val policyValues = remember(refreshToken) {
        val current = mgr.parseConstants(saverRaw)
        val merged = mutableMapOf<String, String>()
        mgr.policyTweaks.forEach { tweak ->
            merged[tweak.key] = current[tweak.key] ?: when (tweak) {
                is BatteryTweak.Toggle -> tweak.default.toString()
                is BatteryTweak.FloatRange -> tweak.default.toString()
                is BatteryTweak.Choice -> tweak.default.toString()
                is BatteryTweak.IntRange -> tweak.default.toString()
            }
        }
        merged
    }

    var advancedOpen by remember { mutableStateOf(false) }

    val alertPrefs = remember { BatteryAlertPrefs(context) }
    var alertLowEnabled by remember { mutableStateOf(alertPrefs.lowEnabled) }
    var alertLowLevel by remember { mutableIntStateOf(alertPrefs.lowLevel) }
    var alertHighEnabled by remember { mutableStateOf(alertPrefs.highEnabled) }
    var alertHighLevel by remember { mutableIntStateOf(alertPrefs.highLevel) }
    var alertRepeat by remember { mutableStateOf(alertPrefs.repeatAlerts) }
    var liveEnabled by remember { mutableStateOf(alertPrefs.liveEnabled) }
    var liveInterval by remember { mutableIntStateOf(alertPrefs.liveIntervalSeconds) }

    val requestNotificationPermission = rememberNotificationPermissionRequest()

    val policySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    val coroutineScope = rememberCoroutineScope()

    fun write(action: () -> Boolean) {
        coroutineScope.launch {
            withContext(Dispatchers.IO) { action() }
            refreshToken++
        }
    }

    fun writeGlobal(key: String, value: String) = write { mgr.putGlobal(context, resolver, key, value) }

    fun writeSecure(key: String, value: String) = write { mgr.putSecure(context, resolver, key, value) }

    fun writePolicy(key: String, value: String) {
        val next = policyValues.toMutableMap()
        next[key] = value
        write {
            mgr.setAppliedPreset(context, mgr.GROUP_SAVER, "")
            mgr.putGlobal(context, resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS, mgr.serialiseConstants(next))
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AppCard(contentPadding = 0.dp) {
                NavigationRow(
                    icon = Icons.Filled.BatteryChargingFull,
                    title = stringResource(R.string.bh_title),
                    description = stringResource(R.string.bh_nav_desc),
                    onClick = onNavigateToBatteryHealth
                )
            }
        }

        if (!canWrite) {
            item {
                SetupNudgeCard(
                    message = stringResource(R.string.bt_needs_permission),
                    onOpenSetup = openSetup
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.bt_info_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.bt_info_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (hasShizukuPermission) {
                            stringResource(R.string.bt_info_shizuku_active)
                        } else {
                            stringResource(R.string.bt_info_shizuku_missing)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasShizukuPermission) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }

        item { LabelSectionTitle(stringResource(R.string.bt_section_saver)) }
        item {
            AppCard(contentPadding = 0.dp) {
                Column {
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_low_power),
                        description = stringResource(R.string.bt_low_power_desc),
                        checked = lowPower,
                        enabled = canWrite
                    ) { writeGlobal(mgr.KEY_LOW_POWER, if (it) "1" else "0") }

                    HorizontalDivider()
                    SliderRow(
                        title = stringResource(R.string.bt_trigger_level),
                        description = stringResource(R.string.bt_trigger_level_desc),
                        value = triggerLevel.toFloat(),
                        min = 0f,
                        max = 75f,
                        steps = 0,
                        enabled = canWrite,
                        display = { "${it.roundToInt()}%" }
                    ) { writeGlobal(mgr.KEY_LOW_POWER_TRIGGER, it.roundToInt().toString()) }

                    HorizontalDivider()
                    BatteryChoiceRow(
                        title = stringResource(R.string.bt_auto_mode),
                        description = stringResource(R.string.bt_auto_mode_desc),
                        selected = autoMode,
                        options = listOf(
                            stringResource(R.string.bt_auto_mode_percentage),
                            stringResource(R.string.bt_auto_mode_routine)
                        ),
                        enabled = canWrite
                    ) { mode ->
                        write {
                            if (hasShizukuPermission) mgr.setAdaptivePowerSaver(mode == 1)
                            mgr.putGlobal(context, resolver, mgr.KEY_AUTOMATIC_POWER_SAVE_MODE, mode.toString())
                        }
                    }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_sticky),
                        description = stringResource(R.string.bt_sticky_desc),
                        checked = sticky,
                        enabled = canWrite
                    ) { writeGlobal(mgr.KEY_LOW_POWER_STICKY, if (it) "1" else "0") }

                    if (sticky) {
                        HorizontalDivider()
                        BatteryToggleRow(
                            title = stringResource(R.string.bt_sticky_auto_disable),
                            description = stringResource(R.string.bt_sticky_auto_disable_desc),
                            checked = stickyAuto,
                            enabled = canWrite
                        ) { writeGlobal(mgr.KEY_STICKY_AUTO_DISABLE_ENABLED, if (it) "1" else "0") }
                    }

                    if (sticky && stickyAuto) {
                        HorizontalDivider()
                        SliderRow(
                            title = stringResource(R.string.bt_sticky_level),
                            description = stringResource(R.string.bt_sticky_level_desc),
                            value = stickyLevel.toFloat(),
                            min = 10f,
                            max = 100f,
                            steps = 0,
                            enabled = canWrite,
                            display = { "${it.roundToInt()}%" }
                        ) { writeGlobal(mgr.KEY_STICKY_AUTO_DISABLE_LEVEL, it.roundToInt().toString()) }
                    }
                }
            }
        }

        item { LabelSectionTitle(stringResource(R.string.bt_section_presets)) }

        if (!policySupported) {
            item {
                UnsupportedCard(stringResource(R.string.bt_requires_android10, Build.VERSION.RELEASE))
            }
        }

        if (policySupported) items(mgr.saverPresets.size) { index ->
            val preset = mgr.saverPresets[index]
            val matches = if (saverRaw.isNotBlank()) {
                preset.constants.isNotEmpty() &&
                    preset.constants.all { policyValues[it.key] == it.value }
            } else {
                if (preset.constants.isEmpty()) appliedSaver == null || appliedSaver == preset.id
                else appliedSaver == preset.id
            }
            PresetRow(
                title = stringResource(preset.titleRes),
                description = stringResource(preset.descriptionRes),
                selected = matches,
                enabled = canWrite
            ) {
                val next = policyValues.toMutableMap()
                next.putAll(preset.constants)
                write {
                    mgr.setAppliedPreset(context, mgr.GROUP_SAVER, preset.id)
                    if (preset.constants.isEmpty()) {
                        mgr.clearGlobal(context, resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS)
                    } else {
                        mgr.putGlobal(context, resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS, mgr.serialiseConstants(next))
                    }
                }
            }
        }

        if (policySupported) item {
            InfoNote(text = stringResource(R.string.bt_policy_note), dismissKey = "bt_policy_note")
        }

        if (policySupported) item {
            ExpandHeader(
                title = stringResource(R.string.bt_show_advanced),
                expanded = advancedOpen
            ) { advancedOpen = !advancedOpen }
        }

        if (policySupported && advancedOpen) {
            items(mgr.policyTweaks.size) { index ->
                val tweak = mgr.policyTweaks[index]
                val raw = policyValues[tweak.key] ?: ""
                AppCard(contentPadding = 0.dp) {
                    when (tweak) {
                        is BatteryTweak.Toggle -> BatteryToggleRow(
                            title = stringResource(tweak.titleRes),
                            description = stringResource(tweak.descriptionRes),
                            checked = raw.toBooleanStrictOrNull() ?: tweak.default,
                            enabled = canWrite
                        ) { writePolicy(tweak.key, it.toString()) }

                        is BatteryTweak.FloatRange -> SliderRow(
                            title = stringResource(tweak.titleRes),
                            description = stringResource(tweak.descriptionRes),
                            value = raw.toFloatOrNull() ?: tweak.default,
                            min = tweak.min,
                            max = tweak.max,
                            steps = 8,
                            enabled = canWrite,
                            display = { String.format(java.util.Locale.US, "%.2f", it) }
                        ) {
                            writePolicy(tweak.key, String.format(java.util.Locale.US, "%.2f", it))
                        }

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
            }
        }

        item { LabelSectionTitle(stringResource(R.string.bt_section_doze)) }
        items(mgr.dozePresets.size) { index ->
            val preset = mgr.dozePresets[index]
            val matches = if (dozeRaw.isNotBlank()) {
                preset.constants.isNotEmpty() &&
                    preset.constants.all { dozeValues[it.key] == it.value }
            } else {
                if (preset.constants.isEmpty()) appliedDoze == null || appliedDoze == preset.id
                else appliedDoze == preset.id
            }
            PresetRow(
                title = stringResource(preset.titleRes),
                description = stringResource(preset.descriptionRes),
                selected = matches,
                enabled = canWrite
            ) {
                write {
                    mgr.setAppliedPreset(context, mgr.GROUP_DOZE, preset.id)
                    if (preset.constants.isEmpty()) {
                        mgr.clearGlobal(context, resolver, mgr.KEY_DEVICE_IDLE_CONSTANTS)
                    } else {
                        mgr.putGlobal(context, resolver, mgr.KEY_DEVICE_IDLE_CONSTANTS, mgr.serialiseConstants(preset.constants))
                    }
                }
            }
        }

        item {
            AppCard(contentPadding = 0.dp) {
                NavigationRow(
                    icon = Icons.Filled.Check,
                    title = stringResource(R.string.doze_whitelist),
                    description = stringResource(R.string.doze_whitelist_desc),
                    onClick = onNavigateToDozeWhitelist
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.bt_doze_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        item { LabelSectionTitle(stringResource(R.string.bt_section_background)) }
        item {
            AppCard(contentPadding = 0.dp) {
                Column {
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_adaptive_battery),
                        description = stringResource(R.string.bt_adaptive_battery_desc),
                        checked = adaptiveBattery,
                        enabled = canWrite
                    ) { writeGlobal(mgr.KEY_ADAPTIVE_BATTERY, if (it) "1" else "0") }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_app_auto_restriction),
                        description = stringResource(R.string.bt_app_auto_restriction_desc),
                        checked = autoRestriction,
                        enabled = canWrite
                    ) { writeGlobal(mgr.KEY_APP_AUTO_RESTRICTION, if (it) "1" else "0") }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_cached_freezer),
                        description = stringResource(R.string.bt_cached_freezer_desc),
                        checked = freezer,
                        enabled = canWrite
                    ) { writeGlobal(mgr.KEY_CACHED_APPS_FREEZER, if (it) "enabled" else "disabled") }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_ble_scan),
                        description = stringResource(R.string.bt_ble_scan_desc),
                        checked = bleScan,
                        enabled = canWrite
                    ) { writeGlobal(mgr.KEY_BLE_SCAN_ALWAYS, if (it) "1" else "0") }
                }
            }
        }

        item { LabelSectionTitle(stringResource(R.string.bt_section_charging)) }
        item {
            AppCard(contentPadding = 0.dp) {
                Column {
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_adaptive_charging),
                        description = stringResource(R.string.bt_adaptive_charging_desc),
                        checked = adaptiveCharging,
                        enabled = canWrite
                    ) {
                        writeSecure(mgr.KEY_ADAPTIVE_CHARGING, if (it) "1" else "0")
                    }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_charging_sounds),
                        description = stringResource(R.string.bt_charging_sounds_desc),
                        checked = chargingSounds,
                        enabled = canWrite
                    ) {
                        writeSecure(mgr.KEY_CHARGING_SOUNDS, if (it) "1" else "0")
                    }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_charging_vibration),
                        description = stringResource(R.string.bt_charging_vibration_desc),
                        checked = chargingVibration,
                        enabled = canWrite
                    ) {
                        writeSecure(mgr.KEY_CHARGING_VIBRATION, if (it) "1" else "0")
                    }
                }
            }
        }

        item { LabelSectionTitle(stringResource(R.string.bt_section_alerts)) }
        item {
            AppCard(contentPadding = 0.dp) {
                Column {
                    Text(
                        text = stringResource(R.string.bt_alert_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)
                    )

                    BatteryToggleRow(
                        title = stringResource(R.string.bt_live),
                        description = stringResource(R.string.bt_live_desc),
                        checked = liveEnabled,
                        enabled = true
                    ) { enable ->
                        val apply = {
                            liveEnabled = enable
                            alertPrefs.liveEnabled = enable
                            if (enable) requestNotificationPermission()
                            BatteryAlertService.sync(context)
                        }
                        if (enable) runWithPremiumFeature(context, R.string.bt_live, apply) else apply()
                    }

                    AnimatedVisibility(
                        visible = liveEnabled,
                        enter = Motion.expandIn(),
                        exit = Motion.collapseOut()
                    ) {
                        Column {
                            HorizontalDivider()
                            BatteryChoiceRow(
                                title = stringResource(R.string.bt_live_interval),
                                description = stringResource(R.string.bt_live_interval_desc),
                                selected = BatteryAlertPrefs.LIVE_INTERVALS.indexOf(liveInterval),
                                options = BatteryAlertPrefs.LIVE_INTERVALS.map { stringResource(R.string.bt_live_interval_seconds, it) },
                                enabled = true
                            ) { index ->
                                liveInterval = BatteryAlertPrefs.LIVE_INTERVALS[index]
                                alertPrefs.liveIntervalSeconds = liveInterval
                                BatteryAlertService.sync(context)
                            }
                        }
                    }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_alert_low),
                        description = stringResource(R.string.bt_alert_low_desc),
                        checked = alertLowEnabled,
                        enabled = true
                    ) {
                        alertLowEnabled = it
                        alertPrefs.lowEnabled = it
                        alertPrefs.lowNotified = false
                        if (it) requestNotificationPermission()
                        BatteryAlertService.sync(context)
                    }

                    AnimatedVisibility(
                        visible = alertLowEnabled,
                        enter = Motion.expandIn(),
                        exit = Motion.collapseOut()
                    ) {
                        Column {
                            HorizontalDivider()
                            SliderRow(
                                title = stringResource(R.string.bt_alert_low_level),
                                description = stringResource(R.string.bt_alert_low_level_desc),
                                value = alertLowLevel.toFloat(),
                                min = 5f,
                                max = 50f,
                                steps = 0,
                                enabled = true,
                                display = { "${it.roundToInt()}%" }
                            ) {
                                alertLowLevel = it.roundToInt()
                                alertPrefs.lowLevel = alertLowLevel
                                alertPrefs.lowNotified = false
                                BatteryAlertService.sync(context)
                            }
                        }
                    }

                    HorizontalDivider()
                    BatteryToggleRow(
                        title = stringResource(R.string.bt_alert_high),
                        description = stringResource(R.string.bt_alert_high_desc),
                        checked = alertHighEnabled,
                        enabled = true
                    ) {
                        alertHighEnabled = it
                        alertPrefs.highEnabled = it
                        alertPrefs.highNotified = false
                        if (it) requestNotificationPermission()
                        BatteryAlertService.sync(context)
                    }

                    AnimatedVisibility(
                        visible = alertHighEnabled,
                        enter = Motion.expandIn(),
                        exit = Motion.collapseOut()
                    ) {
                        Column {
                            HorizontalDivider()
                            SliderRow(
                                title = stringResource(R.string.bt_alert_high_level),
                                description = stringResource(R.string.bt_alert_high_level_desc),
                                value = alertHighLevel.toFloat(),
                                min = 50f,
                                max = 100f,
                                steps = 0,
                                enabled = true,
                                display = { "${it.roundToInt()}%" }
                            ) {
                                alertHighLevel = it.roundToInt()
                                alertPrefs.highLevel = alertHighLevel
                                alertPrefs.highNotified = false
                                BatteryAlertService.sync(context)
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = alertLowEnabled || alertHighEnabled,
                        enter = Motion.expandIn(),
                        exit = Motion.collapseOut()
                    ) {
                        Column {
                            HorizontalDivider()
                            BatteryToggleRow(
                                title = stringResource(R.string.bt_alert_repeat),
                                description = stringResource(R.string.bt_alert_repeat_desc),
                                checked = alertRepeat,
                                enabled = true
                            ) {
                                alertRepeat = it
                                alertPrefs.repeatAlerts = it
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = {
                    write {
                        var success = mgr.clearGlobal(context, resolver, mgr.KEY_BATTERY_SAVER_CONSTANTS)
                        success = mgr.clearGlobal(context, resolver, mgr.KEY_DEVICE_IDLE_CONSTANTS) || success
                        success = mgr.putGlobal(context, resolver, mgr.KEY_LOW_POWER, "0") || success
                        success = mgr.putGlobal(context, resolver, mgr.KEY_LOW_POWER_TRIGGER, "0") || success
                        success = mgr.putGlobal(context, resolver, mgr.KEY_APP_STANDBY, "1") || success
                        mgr.setAppliedPreset(context, mgr.GROUP_SAVER, "default")
                        mgr.setAppliedPreset(context, mgr.GROUP_DOZE, "default")
                        success
                    }
                },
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

@Composable
private fun BatteryToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall,)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AppSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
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
                Text(text = title, style = MaterialTheme.typography.titleSmall,)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = options.getOrElse(selected) { options.firstOrNull() ?: "" },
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
                    leadingIcon = {
                        if (index == selected) {
                            Icon(Icons.Default.Check, contentDescription = null)
                        }
                    },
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
private fun PresetRow(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            ),
        border = border,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else null
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExpandHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null
        )
    }
}
